<#
.SYNOPSIS
    Compiles Nest.apk, pushes releases/Nest.apk to GitHub (permanent direct .apk URL),
    and publishes version.json + Web PWA to Firebase Hosting.
.EXAMPLE
    .\distribute-android.ps1 -Build -ReleaseNotes "Novedades v0.2.5"
#>
param(
    [switch]$Build,
    [string]$ApkPath = "",
    [string]$ReleaseNotes = "Nueva actualización de Nest"
)

$ErrorActionPreference = "Stop"

if ($Build) {
    $jbr = "$env:USERPROFILE\.jdks\jbr-17.0.14"
    $gradle = Get-ChildItem -Path "$env:USERPROFILE\.gradle\wrapper\dists" -Filter "gradle.bat" -Recurse -ErrorAction SilentlyContinue | Select-Object -First 1 -ExpandProperty FullName
    if (-not (Test-Path $jbr)) { Write-Error "No se encontró JDK 17 en $jbr"; exit 1 }
    if (-not $gradle) { Write-Error "No se encontró gradle.bat en $env:USERPROFILE\.gradle\wrapper\dists"; exit 1 }

    $env:JAVA_HOME = $jbr
    $env:Path = "$jbr\bin;$env:Path"
    Write-Host "Compilando assembleDebug con $jbr..." -ForegroundColor Cyan
    & $gradle assembleDebug
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

    if (Test-Path "app\build\outputs\apk\debug\app-debug.apk") {
        Move-Item -Path "app\build\outputs\apk\debug\app-debug.apk" -Destination "app\build\outputs\apk\debug\Nest.apk" -Force
    }
}

if (-not $ApkPath) {
    $candidates = @(
        "app\build\outputs\apk\debug\Nest.apk",
        "app\build\outputs\apk\release\app-release.apk",
        "app\build\outputs\apk\debug\app-debug.apk"
    )
    $ApkPath = $candidates | Where-Object { Test-Path $_ } | Select-Object -First 1
}

if (-not $ApkPath -or -not (Test-Path $ApkPath)) {
    Write-Error "No se encontró ningún APK compilado. Ejecuta con -Build o genera el APK en Android Studio."
    exit 1
}

$gradleText = Get-Content "app\build.gradle.kts" -Raw
$vCode = if ($gradleText -match 'versionCode\s*=\s*(\d+)') { [int]$Matches[1] } else { 1 }
$vName = if ($gradleText -match 'versionName\s*=\s*"([^"]+)"') { $Matches[1] } else { "0.1.0" }

# Copy APK to releases/Nest.apk and push to GitHub for permanent direct .apk download
New-Item -ItemType Directory -Force -Path "releases" | Out-Null
Copy-Item -Path $ApkPath -Destination "releases\Nest.apk" -Force

git add -A
git commit -m "Release v$vName ($vCode): $ReleaseNotes" 2>$null
Write-Host "Subiendo Nest.apk v$vName ($vCode) a GitHub..." -ForegroundColor Cyan
git push -u origin main
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

$directApkUrl = "https://raw.githubusercontent.com/ikerfc02/Nest/main/releases/Nest.apk"

# Publish version.json + Web PWA to Firebase Hosting
$androidHostingDir = "web\public\android"
New-Item -ItemType Directory -Force -Path $androidHostingDir | Out-Null
Remove-Item "$androidHostingDir\Nest.apk" -ErrorAction SilentlyContinue

$versionPayload = @{
    versionCode = $vCode
    versionName = $vName
    apkUrl = $directApkUrl
    notes = $ReleaseNotes
} | ConvertTo-Json
[System.IO.File]::WriteAllText("$PWD\$androidHostingDir\version.json", $versionPayload, [System.Text.UTF8Encoding]::new($false))

Write-Host "Publicando version.json (v$vName / $vCode) en Firebase Hosting..." -ForegroundColor Cyan
Push-Location web
npm run build
if ($LASTEXITCODE -ne 0) { Pop-Location; exit $LASTEXITCODE }
firebase deploy --only hosting --project nest-cuentas
$deployCode = $LASTEXITCODE
Pop-Location
if ($deployCode -ne 0) { exit $deployCode }

Write-Host "Actualización v$vName ($vCode) lista para descarga directa en: $directApkUrl" -ForegroundColor Green
