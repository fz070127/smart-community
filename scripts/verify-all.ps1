param(
    # Reuse an already built target/smart-community-1.0.0.jar instead of rebuilding.
    [switch]$SkipBuild,
    # Also run the native WeChat simulator suite. Needs the devtools automation port
    # (default 9420) open, i.e. `cli auto --project <test copy> --auto-port 9420`.
    [switch]$WithSimulator,
    # Also dump the isolated test databases and restore them into new databases.
    [switch]$WithBackupRestore
)
$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
Set-Location -LiteralPath $projectRoot

# target/ is a build directory that may be absent in a fresh checkout; every suite writes
# its logs and result files there.
if (-not (Test-Path -LiteralPath (Join-Path $projectRoot 'target'))) {
    New-Item -ItemType Directory -Path (Join-Path $projectRoot 'target') -Force | Out-Null
}

$baseUrl = 'http://127.0.0.1:18080'
$mysqlBin = 'C:\Program Files\MySQL\MySQL Server 8.0\bin'
$edgeCandidates = @(
    'C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe',
    'C:\Program Files\Microsoft\Edge\Application\msedge.exe'
)
$suites = New-Object System.Collections.ArrayList
$backend = $null
$edge = $null

function Add-Result {
    param([string]$Suite, [string]$Status, [string]$Detail)
    [void]$suites.Add([pscustomobject]@{ suite = $Suite; status = $Status; detail = $Detail })
    $colour = switch ($Status) { 'PASS' { 'Green' } 'FAIL' { 'Red' } default { 'Yellow' } }
    Write-Host ('[{0}] {1} :: {2}' -f $Status, $Suite, $Detail) -ForegroundColor $colour
}

function Invoke-Suite {
    param([string]$Name, [scriptblock]$Body, [string]$LogName, [string]$Artifact)
    Write-Host ''
    Write-Host ('=== ' + $Name + ' ===') -ForegroundColor Cyan
    $log = Join-Path $projectRoot ('target/' + $LogName)
    # Windows PowerShell 5.1 turns a native command's stderr into a terminating error
    # while $ErrorActionPreference is 'Stop', which would truncate the log and hide the
    # real exit code. Relax it for the duration of the suite.
    $previous = $ErrorActionPreference
    $code = 1
    if ($Artifact) { Remove-Item -LiteralPath (Join-Path $projectRoot $Artifact) -Force -ErrorAction SilentlyContinue }
    try {
        $ErrorActionPreference = 'Continue'
        # Assign the GLOBAL automatic variable: a local $LASTEXITCODE would shadow it and
        # hide the child process exit code.
        $global:LASTEXITCODE = 0
        & $Body *> $log
        $code = $global:LASTEXITCODE
        if ($null -eq $code) { $code = 0 }
    } catch {
        ($_ | Out-String) | Add-Content -LiteralPath $log
        $code = 1
    } finally {
        $ErrorActionPreference = $previous
    }
    if ($code -eq 0 -and $Artifact -and -not (Test-Path -LiteralPath (Join-Path $projectRoot $Artifact))) {
        $code = 1
        Add-Content -LiteralPath $log -Value ('Suite reported success but produced no ' + $Artifact)
    }
    $tail = (Get-Content -LiteralPath $log -Tail 2 -ErrorAction SilentlyContinue) -join ' | '
    Add-Result $Name $(if ($code -eq 0) { 'PASS' } else { 'FAIL' }) $tail
    return $code
}

$script:PythonCmd = $null
function Initialize-Python {
    if ($script:PythonCmd) { return }
    foreach ($candidate in @('py', 'python')) {
        $cmd = Get-Command $candidate -ErrorAction SilentlyContinue
        if (-not $cmd) { continue }
        $parts = @($cmd.Source)
        if ($candidate -eq 'py') { $parts += '-3.12' }
        $head = $parts[0]
        $rest = @()
        if ($parts.Length -gt 1) { $rest = $parts[1..($parts.Length - 1)] }
        & $head @rest -c 'import sys;raise SystemExit(0 if sys.version_info[0]==3 else 1)' 2>$null | Out-Null
        if ($LASTEXITCODE -eq 0) { $script:PythonCmd = $parts; return }
    }
    throw 'Python 3 is required to run the data-level acceptance suites.'
}
function Invoke-Python {
    param([Parameter(ValueFromRemainingArguments = $true)][string[]]$PythonArgs)
    $head = $script:PythonCmd[0]
    $rest = @()
    if ($script:PythonCmd.Length -gt 1) { $rest = $script:PythonCmd[1..($script:PythonCmd.Length - 1)] }
    & $head @rest @PythonArgs
}

function Get-JavaExe {
    if ($env:JAVA_HOME) {
        $candidate = Join-Path $env:JAVA_HOME 'bin/java.exe'
        if (Test-Path -LiteralPath $candidate) { return $candidate }
    }
    $command = Get-Command java -ErrorAction SilentlyContinue
    if ($command) { return $command.Source }
    throw 'Java was not found on PATH; install a JDK 11+ or add it to PATH.'
}

function Stop-IsolatedBackends {
    # Stop only a leftover test instance of THIS project: the command line must contain
    # both the built jar and the generated acceptance config. The config appears as the
    # relative path it was launched with, so match on the file name rather than an
    # absolute path. Never stop java processes by name, which would kill unrelated Java
    # applications the user is running.
    Get-CimInstance Win32_Process -Filter "name='java.exe'" -ErrorAction SilentlyContinue |
        Where-Object { $_.CommandLine -and $_.CommandLine.Contains('smart-community-1.0.0.jar') -and $_.CommandLine.Contains('acceptance.yml') } |
        ForEach-Object { Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue }
}

function Test-PortOpen {
    param([int]$Port, [int]$TimeoutMs = 1200)
    try {
        $client = New-Object System.Net.Sockets.TcpClient
        $open = $client.ConnectAsync('127.0.0.1', $Port).Wait($TimeoutMs)
        $client.Close()
        return $open
    } catch {
        return $false
    }
}

function Wait-ForHealth {
    param([string]$Url, [int]$Attempts = 40)
    for ($i = 0; $i -lt $Attempts; $i++) {
        try {
            $health = Invoke-RestMethod -Uri ($Url + '/api/health') -TimeoutSec 3
            if ($health.data.ok) { return $true }
        } catch { }
        Start-Sleep -Seconds 1
    }
    return $false
}

function Wait-ForCdp {
    # Edge can take a while to open its debugging port; a fixed sleep makes the web suite
    # fail intermittently with ECONNREFUSED.
    param([string]$Endpoint = 'http://127.0.0.1:19222/json/version', [int]$Attempts = 60)
    for ($i = 0; $i -lt $Attempts; $i++) {
        try {
            $response = Invoke-WebRequest -Uri $Endpoint -TimeoutSec 2 -UseBasicParsing
            if ($response.StatusCode -eq 200) { return $true }
        } catch { }
        Start-Sleep -Milliseconds 500
    }
    return $false
}

Write-Host 'Smart community verification: isolated test instance only.' -ForegroundColor Cyan
Initialize-Python

if (-not $SkipBuild) {
    Invoke-Suite 'build + unit tests (scripts/build.ps1)' { & (Join-Path $projectRoot 'scripts/build.ps1') } 'verify-build.log' | Out-Null
    if ($suites[-1].status -eq 'FAIL') {
        Write-Host 'Build failed - stopping before any database work.' -ForegroundColor Red
        exit 1
    }
} else {
    Add-Result 'build + unit tests' 'SKIP' '-SkipBuild was requested'
}

if (-not (Test-Path -LiteralPath (Join-Path $projectRoot 'target/smart-community-1.0.0.jar'))) {
    throw 'target/smart-community-1.0.0.jar is missing; run without -SkipBuild.'
}

Invoke-Suite 'isolated database preparation' { Invoke-Python 'scripts/prepare_acceptance.py' } 'verify-prepare.log' | Out-Null
if ($suites[-1].status -eq 'FAIL') { exit 1 }

$javaExe = Get-JavaExe
Stop-IsolatedBackends
Start-Sleep -Seconds 2
if (Test-PortOpen -Port 18080) {
    # Refuse to run against whatever already owns the port instead of starting a second
    # instance that cannot bind and would produce confusing health-check failures.
    Add-Result 'isolated backend startup' 'FAIL' 'port 18080 is already in use; stop that process and retry'
    exit 1
}
# A unique stdin file per run: a leftover process holding a fixed name would otherwise
# block the next run with a sharing violation.
$stdinFile = Join-Path $projectRoot ('target/verify-stdin-' + (Get-Date -Format 'HHmmss') + '.txt')
Set-Content -LiteralPath $stdinFile -Value ''
# Relax the SMS send limits for the isolated test instance: the acceptance suites send
# several codes within the same minute. Production defaults stay as configured.
# Keep this file ASCII-only: Windows PowerShell 5.1 reads a BOM-less script as ANSI.
$backend = Start-Process -FilePath $javaExe -ArgumentList @(
    '-Dcommunity.sms.ip-minute-limit=300',
    '-Dcommunity.sms.ip-hourly-limit=300',
    '-Dcommunity.sms.phone-hourly-limit=50',
    '-Dcommunity.sms.phone-daily-limit=50',
    '-jar', 'target/smart-community-1.0.0.jar', '--spring.config.additional-location=file:target/acceptance.yml'
) -PassThru -WindowStyle Hidden -WorkingDirectory $projectRoot -RedirectStandardInput $stdinFile `
    -RedirectStandardOutput (Join-Path $projectRoot 'target/acceptance-server.log') `
    -RedirectStandardError (Join-Path $projectRoot 'target/acceptance-server-error.log')

try {
    if (-not (Wait-ForHealth -Url $baseUrl)) {
        Add-Result 'isolated backend startup' 'FAIL' 'health check did not pass; see target/acceptance-server.log'
        exit 1
    }
    Add-Result 'isolated backend startup' 'PASS' $baseUrl

    Invoke-Suite 'business, permission and concurrency API acceptance' {
        Invoke-Python 'scripts/acceptance_test.py' '--base-url' $baseUrl
    } 'verify-api.log' 'target/acceptance-results.json' | Out-Null

    if ($suites[-1].status -eq 'PASS') {
        Invoke-Suite 'SMS verification-code acceptance' {
            Invoke-Python 'scripts/sms_acceptance.py' '--base-url' $baseUrl
        } 'verify-sms.log' 'target/sms-results.json' | Out-Null
    } else {
        Add-Result 'SMS verification-code acceptance' 'SKIP' 'API acceptance failed first'
    }

    if ($suites[-1].status -eq 'PASS') {
        $edgePath = $edgeCandidates | Where-Object { Test-Path -LiteralPath $_ } | Select-Object -First 1
        if (-not $edgePath) {
            Add-Result 'web page interaction acceptance' 'SKIP' 'Microsoft Edge was not found'
        } else {
            try {
                $edge = Start-Process -FilePath $edgePath -ArgumentList @(
                    # This browser suite needs an environment where Edge can create its
                    # mojo IPC channels (named pipes). A confined DSH sandbox denies that
                    # with 0x5 (access denied) and the run must be escalated.
                    '--headless=new', '--disable-gpu', '--no-first-run',
                    '--remote-debugging-port=19222',
                    ('--user-data-dir=' + (Join-Path $projectRoot 'target/edge-acceptance')),
                    'about:blank'
                ) -PassThru -WindowStyle Hidden `
                    -RedirectStandardOutput (Join-Path $projectRoot 'target/edge.log') `
                    -RedirectStandardError (Join-Path $projectRoot 'target/edge-error.log')
                if (-not (Wait-ForCdp)) {
                    Add-Result 'web page interaction acceptance (3 roles + mobile widths)' 'FAIL' 'Edge debugging endpoint 19222 never became ready'
                } else {
                    $env:TEST_BASE_URL = $baseUrl
                    Invoke-Suite 'web page interaction acceptance (3 roles + mobile widths)' {
                        & node 'scripts/browser_acceptance.mjs'
                    } 'verify-browser.log' 'target/browser-results.json' | Out-Null
                }
            } finally {
                # Stop ONLY the browser process this script started, by its PID.
                # Do not sweep Edge by process name or executable path: the user's own
                # browser windows run from the same msedge.exe, so a sweep closes them.
                if ($edge) { Stop-Process -Id $edge.Id -Force -ErrorAction SilentlyContinue }
            }
        }

        Invoke-Suite 'miniprogram compiler + page/API acceptance' {
            & node 'scripts/miniprogram_acceptance.mjs'
        } 'verify-miniprogram.log' 'target/miniprogram-results.json' | Out-Null
    } else {
        Add-Result 'web page interaction acceptance' 'SKIP' 'API acceptance failed first'
        Add-Result 'miniprogram compiler + page/API acceptance' 'SKIP' 'API acceptance failed first'
    }

    Invoke-Suite 'legacy data upgrade migration' {
        Invoke-Python 'scripts/legacy_migration_test.py' '--defaults-file' 'target/acceptance-client.cnf' '--mysql-bin' $mysqlBin
    } 'verify-legacy.log' 'target/legacy-results.json' | Out-Null

    if ($WithSimulator) {
        # The devtools project copy is prepared either way; it is harmless to refresh and is
        # validated by its own step even when the automation port is closed.
        Invoke-Suite 'simulator test project preparation' {
            & (Join-Path $projectRoot 'scripts/prepare_simulator_project.ps1') -Port 18080
        } 'verify-simulator-prep.log' | Out-Null

        $automationReady = $false
        try {
            $probe = New-Object System.Net.Sockets.TcpClient
            $probe.Connect('127.0.0.1', 9420)
            $automationReady = $probe.Connected
            $probe.Close()
        } catch { $automationReady = $false }
        if ($automationReady) {
            Invoke-Suite 'native WeChat simulator acceptance' { & node 'scripts/wechat_simulator_acceptance.js' } 'verify-simulator.log' 'target/wechat-simulator-results.json' | Out-Null
        } else {
            Add-Result 'native WeChat simulator acceptance' 'SKIP' 'devtools automation port 9420 is closed; open the devtools service port and run cli auto to include this suite'
        }
    }
} finally {
    if ($backend) { Stop-Process -Id $backend.Id -Force -ErrorAction SilentlyContinue }
    Stop-IsolatedBackends
    Remove-Item Env:TEST_BASE_URL -ErrorAction SilentlyContinue
}

# Backup and restore run after the test instance has stopped, so the row counts taken
# at backup time describe a quiescent database and can be compared exactly.
if ($WithBackupRestore) {
    $backupDirectory = 'target/backup-verify'
    if (Test-Path -LiteralPath $backupDirectory) {
        $stamp = (Get-Date).ToString('HHmmss')
        $backupDirectory = 'target/backup-verify-' + $stamp
    }
    Invoke-Suite 'backup of isolated databases' {
        $databases = (Get-Content -LiteralPath 'target/acceptance-databases.json' | ConvertFrom-Json)
        Invoke-Python 'scripts/backup_restore.py' 'backup' '--mysql-bin' $mysqlBin `
            '--defaults-file' 'target/acceptance-client.cnf' '--directory' $backupDirectory `
            '--uploads' 'target/acceptance-uploads' '--databases' $databases.admin $databases.property $databases.resident
    } 'verify-backup.log' | Out-Null
    if ($suites[-1].status -eq 'PASS') {
        Invoke-Suite 'restore into new databases + row checks' {
            Invoke-Python 'scripts/verify_restore.py' '--mysql-bin' $mysqlBin '--backup-directory' $backupDirectory
        } 'verify-restore.log' 'target/restore-results.json' | Out-Null
    } else {
        Add-Result 'restore into new databases + row checks' 'SKIP' 'backup failed first'
    }
}

Write-Host ''
Write-Host '=== Summary ===' -ForegroundColor Cyan
$suites | Format-Table -AutoSize | Out-String | Write-Host
$failed = @($suites | Where-Object { $_.status -eq 'FAIL' })
$summary = [pscustomobject]@{
    finishedAt = (Get-Date).ToString('s')
    baseUrl    = $baseUrl
    passed     = @($suites | Where-Object { $_.status -eq 'PASS' }).Count
    failed     = $failed.Count
    skipped    = @($suites | Where-Object { $_.status -eq 'SKIP' }).Count
    suites     = $suites
}
$summary | ConvertTo-Json -Depth 4 | Set-Content -LiteralPath 'target/verify-all-results.json' -Encoding UTF8
Write-Host ('Result: {0} passed, {1} failed, {2} skipped. Report: target/verify-all-results.json' -f $summary.passed, $summary.failed, $summary.skipped)
Write-Host 'Isolated test databases were used; no real community data was modified.' -ForegroundColor Cyan
if ($failed.Count -gt 0) { exit 1 }
