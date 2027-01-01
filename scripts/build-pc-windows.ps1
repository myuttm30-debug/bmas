$ErrorActionPreference = "Stop"

$RootDir = Split-Path -Parent (Split-Path -Parent $MyInvocation.MyCommand.Path)
$DesktopDir = Join-Path $RootDir "desktop"
$OutDir = Join-Path $RootDir "PC_DOWNLOAD"

Write-Host "==> Installing Windows PC Desktop dependencies..."
Push-Location $DesktopDir
try {
    npm ci
    Write-Host "==> Running desktop unit tests..."
    npm test
    Write-Host "==> Building renderer & TypeScript bundle..."
    npm run build
    Write-Host "==> Packaging Windows NSIS installer (BMAS-PC-Setup.exe)..."
    npx electron-builder --win nsis --x64 --publish never

    New-Item -ItemType Directory -Force -Path $OutDir | Out-Null
    $SetupExe = Get-ChildItem -Path (Join-Path $DesktopDir "release") -Filter "BMAS-PC-Setup*.exe" | Select-Object -First 1
    if (-not $SetupExe) {
        throw "Expected installer .exe not found under desktop/release"
    }
    $TargetPath = Join-Path $OutDir "BMAS-PC-Setup.exe"
    Copy-Item -Path $SetupExe.FullName -Destination $TargetPath -Force
    Write-Host "==> Windows installer ready: $TargetPath"
}
finally {
    Pop-Location
}
