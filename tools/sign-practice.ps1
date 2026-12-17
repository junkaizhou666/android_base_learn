# Windows only. Sign the separate practice variant, never the normal application ID.
param(
    [string]$UnsignedApk = "$PSScriptRoot\..\app\build\outputs\apk\release\app-release-unsigned.apk",
    [string]$Sdk = $env:ANDROID_HOME
)
$ErrorActionPreference = 'Stop'
if (-not $Sdk) { $Sdk = "$env:LOCALAPPDATA\Android\Sdk" }
$tools = Join-Path $Sdk 'build-tools\36.0.0'
$root = Split-Path -Parent $PSScriptRoot
$unsigned = (Resolve-Path -LiteralPath $UnsignedApk).Path
$output = Join-Path $root 'build\practice'
$signed = Join-Path $output 'articles-practice-release.apk'

function Assert-ToolSuccess([string]$operation) {
    if ($LASTEXITCODE -ne 0) { throw "$operation failed ($LASTEXITCODE)" }
}

$info = & "$tools\aapt2.exe" dump badging $unsigned
Assert-ToolSuccess 'Inspect APK'
if (-not ($info -match "^package: name='com\.example\.myapplication\.practice' ") -or
    ($info -match '^application-debuggable')) {
    throw 'Expected a non-debuggable APK built with -PpracticeRelease=true.'
}
& "$tools\zipalign.exe" -c -P 16 4 $unsigned
Assert-ToolSuccess 'Alignment check'

# Keep the training key outside the Git checkout. Windows DPAPI protects its password.
$keyDir = Join-Path (Split-Path -Parent $root) '.android-learning-signing'
$store = Join-Path $keyDir 'articles-practice.p12'
$passwordFile = Join-Path $keyDir 'articles-practice.dpapi'
if ((Test-Path -LiteralPath $store) -ne (Test-Path -LiteralPath $passwordFile)) {
    throw 'Incomplete practice key pair. Restore the missing file before signing.'
}
$null = New-Item -ItemType Directory -Force -Path $output, $keyDir
$previous = $env:ARTICLES_PRACTICE_KEY_PASS
try {
    if (-not (Test-Path -LiteralPath $store)) {
        $bytes = New-Object byte[] 32
        $rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
        try { $rng.GetBytes($bytes) } finally { $rng.Dispose() }
        $env:ARTICLES_PRACTICE_KEY_PASS = [Convert]::ToBase64String($bytes)
        $protected = ConvertTo-SecureString $env:ARTICLES_PRACTICE_KEY_PASS -AsPlainText -Force
        $encrypted = ConvertFrom-SecureString $protected
        & keytool -genkeypair -storetype PKCS12 -keystore $store -alias practice -keyalg RSA -keysize 3072 -validity 3650 -dname 'CN=Android Article Practice' -storepass:env ARTICLES_PRACTICE_KEY_PASS
        Assert-ToolSuccess 'Generate practice key'
        Set-Content -LiteralPath $passwordFile -Value $encrypted -Encoding ascii
    } else {
        $protected = ConvertTo-SecureString (Get-Content -LiteralPath $passwordFile -Raw).Trim()
        $env:ARTICLES_PRACTICE_KEY_PASS = [System.Net.NetworkCredential]::new('', $protected).Password
    }
    & "$tools\apksigner.bat" sign --ks $store --ks-key-alias practice --ks-pass env:ARTICLES_PRACTICE_KEY_PASS --out $signed $unsigned
    Assert-ToolSuccess 'Sign APK'
} finally {
    $env:ARTICLES_PRACTICE_KEY_PASS = $previous
}
& "$tools\apksigner.bat" verify --verbose --print-certs $signed
Assert-ToolSuccess 'Verify signature'
& "$tools\zipalign.exe" -c -P 16 4 $signed
Assert-ToolSuccess 'Verify signed APK alignment'
Get-FileHash -Algorithm SHA256 -LiteralPath $signed | Format-List Path, Hash
