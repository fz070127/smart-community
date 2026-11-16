param([switch]$SkipTests)
$ErrorActionPreference='Stop'
$projectRoot=Split-Path -Parent $PSScriptRoot
$installed=Get-Command mvn -ErrorAction SilentlyContinue
$maven=if($installed){$installed.Source}else{Join-Path $projectRoot '.tools/apache-maven-3.9.9/bin/mvn.cmd'}
if(!(Test-Path -LiteralPath $maven)) {
    $toolsRoot=Join-Path $projectRoot '.tools'
    New-Item -ItemType Directory -Path $toolsRoot -Force | Out-Null
    $archive=Join-Path $toolsRoot 'maven-3.9.9.zip'
    $url='https://repo.maven.apache.org/maven2/org/apache/maven/apache-maven/3.9.9/apache-maven-3.9.9-bin.zip'
    # -UseBasicParsing avoids Windows PowerShell 5.1's dependency on the IE engine, which
    # fails with "Windows PowerShell is in NonInteractive mode" on a fresh machine or in CI.
    Invoke-WebRequest -Uri $url -OutFile $archive -UseBasicParsing
    $expected=(Invoke-WebRequest -Uri ($url+'.sha512') -UseBasicParsing).Content.Trim()
    if((Get-FileHash -LiteralPath $archive -Algorithm SHA512).Hash.ToLowerInvariant() -ne $expected.ToLowerInvariant()){throw 'Maven archive checksum mismatch'}
    Expand-Archive -LiteralPath $archive -DestinationPath $toolsRoot -Force
}
Push-Location $projectRoot
try {
    $arguments=@('package')
    if($SkipTests){$arguments+= '-DskipTests'}
    & $maven @arguments
    if($LASTEXITCODE -ne 0){throw 'Project build failed'}
    Write-Output 'Build complete: target/smart-community-1.0.0.jar'
} finally { Pop-Location }
