param(
    [string]$Server = "192.168.1.150",
    [string]$User = "lito",
    [string]$Remote = "/home/lito/brief",
    [switch]$SkipRestart
)

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
$meta = Join-Path $root "public\download\brief-update.json"
$app = Join-Path $root "app.py"

$info = Get-Content $meta -Raw -Encoding UTF8 | ConvertFrom-Json
$apk = Join-Path $root ("public\download\" + $info.apk)

foreach ($file in @($apk, $meta, $app)) {
    if (-not (Test-Path $file)) { throw "Missing file: $file" }
}

$target = "$User@$Server"

Write-Host "Uploading app.py ..."
scp $app "${target}:$Remote/app.py"
if ($LASTEXITCODE -ne 0) { throw "scp app.py failed" }

Write-Host "Uploading update files ..."
ssh "${target}" "mkdir -p '$Remote/public/download'"
if ($LASTEXITCODE -ne 0) { throw "ssh mkdir failed" }
scp $apk $meta "${target}:$Remote/public/download/"
if ($LASTEXITCODE -ne 0) { throw "scp download files failed" }

if (-not $SkipRestart) {
    Write-Host "Restarting brief service (sudo password may be requested) ..."
    ssh -t "${target}" "sudo systemctl restart brief"
    if ($LASTEXITCODE -ne 0) { throw "service restart failed" }
}

Start-Sleep -Seconds 2
try {
    $response = Invoke-RestMethod -Uri "http://${Server}:8080/api/update" -TimeoutSec 15
    if (-not $response.ok) { throw "api/update not ok" }
    Write-Host "Server now reports version $($response.version_name) ($($response.version_code))"
    Write-Host "APK URL: $($response.url)"
} catch {
    Write-Warning "Could not verify /api/update: $($_.Exception.Message)"
}
