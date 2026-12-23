param(
    [Parameter(Mandatory)]
    [string] $NginxPath,
    [switch] $Build
)

$ErrorActionPreference = 'Stop'
$project = (Resolve-Path (Join-Path $PSScriptRoot '../..')).Path
$backend = Join-Path $project 'backend'
$frontend = Join-Path $project 'frontend'
$runtime = Join-Path $PSScriptRoot 'runtime'
$logs = Join-Path $runtime 'logs'
$nginx = (Resolve-Path $NginxPath).Path
$mimeTypes = Join-Path (Split-Path $nginx) 'conf/mime.types'

if ($Build) {
    Push-Location $frontend
    try {
        pnpm.cmd build
        if ($LASTEXITCODE) { throw '前端构建失败。' }
    } finally { Pop-Location }
    Push-Location $backend
    try {
        mvn.cmd package
        if ($LASTEXITCODE) { throw '后端构建失败。' }
    } finally { Pop-Location }
}

foreach ($port in 8088, 18088) {
    if (Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue) {
        throw "端口 $port 已占用。若上次已部署，先运行 stop.ps1。"
    }
}

$jar = Join-Path $backend 'target/lvyinji-backend-0.1.0-SNAPSHOT-exec.jar'
$dist = Join-Path $frontend 'dist'
if (!(Test-Path (Join-Path $dist 'index.html')) -or !(Test-Path $jar)) { throw '请使用 -Build 先生成部署文件。' }

New-Item -ItemType Directory -Force -Path $logs,(Join-Path $runtime 'www'),(Join-Path $runtime 'conf'),(Join-Path $runtime 'temp') | Out-Null
Copy-Item (Join-Path $dist '*') (Join-Path $runtime 'www') -Recurse -Force
Copy-Item (Join-Path $PSScriptRoot 'nginx.conf'),$mimeTypes (Join-Path $runtime 'conf') -Force
$amapLocal = Join-Path $PSScriptRoot 'amap.local.conf'
$amapRuntime = Join-Path $runtime 'conf/amap.conf'
if (Test-Path $amapLocal) {
    Copy-Item $amapLocal $amapRuntime -Force
} else {
    Set-Content -LiteralPath $amapRuntime -Value '# 高德地图代理未启用。'
}
Copy-Item $jar (Join-Path $runtime 'lvyinji.jar') -Force

Push-Location $runtime
try {
    & $nginx -p ./ -c conf/nginx.conf -t
    if ($LASTEXITCODE) { throw 'Nginx 配置检查失败。' }
} finally { Pop-Location }

# 独立的部署进程使用同一份本机数据库配置。只从本机接受 Nginx 转发。
$deployedJar = Join-Path $runtime 'lvyinji.jar'
$java = (Get-Command java.exe).Source
$javaProcess = Start-Process $java -ArgumentList @('-jar',('"' + $deployedJar + '"'),'--server.address=127.0.0.1','--server.port=18088') `
    -WorkingDirectory $backend -WindowStyle Hidden -PassThru `
    -RedirectStandardOutput (Join-Path $logs 'backend.log') -RedirectStandardError (Join-Path $logs 'backend-error.log')
$javaProcess.Id | Set-Content (Join-Path $logs 'backend.pid')
try {
    $ready = $false
    for ($attempt = 0; $attempt -lt 30; $attempt++) {
        if ($javaProcess.HasExited) { break }
        try {
            Invoke-RestMethod 'http://127.0.0.1:18088/api/catalog/categories' -TimeoutSec 2 | Out-Null
            $ready = $true
            break
        } catch { Start-Sleep -Milliseconds 400 }
    }
    if (!$ready) { throw "后端启动失败，查看 $logs\backend.log。" }
    Start-Process $nginx -ArgumentList '-p','./','-c','conf/nginx.conf' -WorkingDirectory $runtime -WindowStyle Hidden
    Invoke-WebRequest 'http://127.0.0.1:8088/' -TimeoutSec 10 | Out-Null
    Invoke-RestMethod 'http://127.0.0.1:8088/api/catalog/products' -TimeoutSec 10 | Out-Null
    Write-Output '绿茵集已部署到 http://127.0.0.1:8088/'
} catch {
    & (Join-Path $PSScriptRoot 'stop.ps1') -NginxPath $nginx
    throw
}
