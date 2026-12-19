param(
    [Parameter(Mandatory)]
    [string] $NginxPath
)

$ErrorActionPreference = 'Stop'
$runtime = Join-Path $PSScriptRoot 'runtime'
$nginx = (Resolve-Path $NginxPath).Path
$nginxPidFile = Join-Path $runtime 'logs/nginx.pid'
$javaPidFile = Join-Path $runtime 'logs/backend.pid'

if (Test-Path $nginxPidFile) {
    $nginxId = [int](Get-Content $nginxPidFile -Raw)
    $process = Get-CimInstance Win32_Process -Filter "ProcessId=$nginxId"
    if ($process.ExecutablePath -eq $nginx -and $process.CommandLine -match '\bconf/nginx\.conf\b') {
        Push-Location $runtime
        try { & $nginx -p ./ -c conf/nginx.conf -s quit } finally { Pop-Location }
    }
}

if (Test-Path $javaPidFile) {
    $javaId = [int](Get-Content $javaPidFile -Raw)
    $process = Get-CimInstance Win32_Process -Filter "ProcessId=$javaId"
    $deployedJar = Join-Path $runtime 'lvyinji.jar'
    if ($process.Name -eq 'java.exe' -and
        $process.CommandLine -like "*$deployedJar*" -and
        $process.CommandLine -match '--server\.port=18088\b') {
        Stop-Process -Id $javaId
    }
}
