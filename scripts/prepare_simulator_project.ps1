# Refresh the throwaway miniprogram copy used by the native simulator suite.
#
# The copy is what the WeChat devtools opens for automation, and its config is rewritten
# to point at the local isolated backend so the simulator never talks to a production
# address. The real miniprogram/utils/config.js is left untouched for the developer's own
# LAN or server address.
#
# Only files whose content differs are written, so re-running this does not force the open
# devtools project to reload. Keep this file ASCII-only: Windows PowerShell 5.1 reads a
# BOM-less script as ANSI, which would corrupt non-ASCII literals written into the copy.
param([int]$Port = 18080)
$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
$source = Join-Path $projectRoot 'miniprogram'
$target = Join-Path $projectRoot 'target/miniprogram-acceptance'
$skip = Join-Path $source 'utils/config.js'

if (-not (Test-Path -LiteralPath $target)) {
    New-Item -ItemType Directory -Path $target -Force | Out-Null
}

$copied = 0
$skipped = 0
Get-ChildItem -LiteralPath $source -Recurse -File | ForEach-Object {
    if ($_.FullName -eq $skip) { return }
    $relative = $_.FullName.Substring($source.Length + 1)
    $destination = Join-Path $target $relative
    $same = $false
    if (Test-Path -LiteralPath $destination) {
        $same = (Get-FileHash -LiteralPath $_.FullName).Hash -eq (Get-FileHash -LiteralPath $destination).Hash
    }
    if ($same) { $script:skipped++ } else {
        $directory = Split-Path -Parent $destination
        if (-not (Test-Path -LiteralPath $directory)) { New-Item -ItemType Directory -Path $directory -Force | Out-Null }
        Copy-Item -LiteralPath $_.FullName -Destination $destination -Force
        $script:copied++
    }
}

$config = Join-Path $target 'utils/config.js'
$configText = @(
    '/* Simulator acceptance copy: points only at the local isolated test backend. */'
    ('module.exports = { baseUrl: "http://127.0.0.1:' + $Port + '" };')
) -join "`n"
$existing = ''
if (Test-Path -LiteralPath $config) {
    $existing = ((Get-Content -LiteralPath $config -Raw) -replace "`r`n", "`n").TrimEnd()
}
$configState = 'already correct'
if ($existing -ne $configText) {
    # Write without a BOM: UTF8Encoding($false) avoids the byte-order mark that
    # Set-Content -Encoding UTF8 would add to a JS file.
    [System.IO.File]::WriteAllText($config, $configText, (New-Object System.Text.UTF8Encoding($false)))
    $configState = 'updated'
}

Write-Output ('Simulator test copy ready: ' + $target)
Write-Output ('  synced {0} file(s), {1} already current, config.js {2}' -f $copied, $skipped, $configState)
Write-Output ('  baseUrl -> http://127.0.0.1:' + $Port)
Write-Output '  Next: cli auto --project <this path> --auto-port 9420 (then run verify-all -WithSimulator)'
