# SPDX-License-Identifier: GPL-3.0-only
# Sign a release APK locally with a developer-owned keystore. Passwords are prompted by apksigner.
param(
    [Parameter(Mandatory=$true)][string]$UnsignedApk,
    [Parameter(Mandatory=$true)][string]$Keystore,
    [string]$Alias = "zyvix",
    [string]$BuildTools = "",
    [string]$Output = "ZYVIX-release.apk"
)
$ErrorActionPreference = "Stop"
if (-not (Test-Path -LiteralPath $UnsignedApk -PathType Leaf)) { throw "Unsigned APK not found." }
if (-not (Test-Path -LiteralPath $Keystore -PathType Leaf)) { throw "Keystore not found. Create it locally first; see SIGNING.md." }
if (-not $BuildTools) {
    $sdk = $env:ANDROID_HOME
    if (-not $sdk) { $sdk = Join-Path $env:LOCALAPPDATA "Android\Sdk" }
    $dirs = Get-ChildItem (Join-Path $sdk "build-tools") -Directory | Where-Object { $_.Name -match '^\d+\.\d+\.\d+$' } | Sort-Object { [version]$_.Name } -Descending
    if (-not $dirs) { throw "Install Android SDK Build Tools in Android Studio." }
    $BuildTools = $dirs[0].FullName
}
$zipalign = Join-Path $BuildTools "zipalign.exe"
$apksigner = Join-Path $BuildTools "apksigner.bat"
if (-not (Test-Path $zipalign) -or -not (Test-Path $apksigner)) { throw "Build Tools not found." }
if (Test-Path -LiteralPath $Output) { throw "Output already exists; choose another file name." }
$temp = Join-Path ([System.IO.Path]::GetTempPath()) ("zyvix-align-"+[guid]::NewGuid()+".apk")
try {
    & $zipalign -p -f 4 $UnsignedApk $temp
    if ($LASTEXITCODE -ne 0) { throw "zipalign failed." }
    & $apksigner sign --ks $Keystore --ks-key-alias $Alias --out $Output $temp
    if ($LASTEXITCODE -ne 0) { throw "APK signing failed." }
    & $apksigner verify --verbose --print-certs $Output
    if ($LASTEXITCODE -ne 0) { throw "APK signature verification failed." }
    Get-FileHash -LiteralPath $Output -Algorithm SHA256
} finally {
    Remove-Item -LiteralPath $temp -Force -ErrorAction SilentlyContinue
}
