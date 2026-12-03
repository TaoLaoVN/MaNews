# Builds the self-updating ("direct") release APK and its update manifest, and optionally uploads both.
#   .\tools\publish-apk.ps1 -Notes "What is new"             build only, nothing leaves this machine
#   .\tools\publish-apk.ps1 -Notes "What is new" -Upload     build, then upload to downloads.mahung.space
# Bump versionCode and versionName in android/app/build.gradle.kts first.
param(
    [string]$Notes = "",
    [switch]$Upload,
    [string]$WranglerDir = "E:\MaSpace"
)
$ErrorActionPreference = "Stop"

$android = Join-Path $PSScriptRoot "..\android"
$out = Join-Path $android "app\build\outputs\apk\direct\release"

Push-Location $android
try {
    # clean: an incremental build may keep stale BuildConfig constants
    & .\gradlew.bat clean :app:testDirectDebugUnitTest :app:assembleDirectRelease --no-build-cache
    if ($LASTEXITCODE -ne 0) { throw "Gradle build failed" }
} finally { Pop-Location }

$meta = (Get-Content (Join-Path $out "output-metadata.json") -Raw | ConvertFrom-Json).elements[0]
$apkName = "MaNews-$($meta.versionName).apk"
$apk = Join-Path $out $apkName
Copy-Item (Join-Path $out $meta.outputFile) $apk -Force

$manifest = [ordered]@{
    versionCode = $meta.versionCode
    versionName = $meta.versionName
    url         = "https://downloads.mahung.space/$apkName"
    sha256      = (Get-FileHash $apk -Algorithm SHA256).Hash.ToLower()
    size        = (Get-Item $apk).Length
    notes       = $Notes
}
$manifestPath = Join-Path $out "MaNews-update.json"
[IO.File]::WriteAllText($manifestPath, ($manifest | ConvertTo-Json), (New-Object Text.UTF8Encoding $false))
Write-Host "APK:      $apk"
Write-Host "Manifest: $manifestPath"
Get-Content $manifestPath -Encoding UTF8

if (-not $Upload) { return }

# APK first, manifest last: the manifest must never announce a file that is not there yet.
# Never GET a new file name before it is uploaded: Cloudflare caches the 404 for hours.
Push-Location $WranglerDir
try {
    npx wrangler r2 object put "mapass-downloads/$apkName" --file $apk --content-type "application/vnd.android.package-archive" --remote
    if ($LASTEXITCODE -ne 0) { throw "APK upload failed; manifest not touched" }
    npx wrangler r2 object put "mapass-downloads/MaNews-update.json" --file $manifestPath --content-type "application/json" --cache-control "no-cache" --remote
    if ($LASTEXITCODE -ne 0) { throw "Manifest upload failed" }
} finally { Pop-Location }
Write-Host "Uploaded. Now update the download link in $WranglerDir\lib\apps\manews.ts and deploy the site."
