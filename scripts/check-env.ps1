$ErrorActionPreference = "Continue"

Write-Host "Android Attendance Assistant environment check"
Write-Host ""

$java = Get-Command java -ErrorAction SilentlyContinue
$gradleWrapper = Resolve-Path "$PSScriptRoot\..\gradlew.bat" -ErrorAction SilentlyContinue
$localSdk = if ($env:LOCALAPPDATA) {
    Join-Path $env:LOCALAPPDATA "Android\Sdk"
} else {
    $null
}
$sdkCandidates = @($env:ANDROID_HOME, $env:ANDROID_SDK_ROOT, $localSdk) |
    Where-Object { $_ } | Select-Object -Unique
$sdk = $sdkCandidates | Where-Object {
    Test-Path (Join-Path $_ "platforms\android-35\android.jar")
} | Select-Object -First 1

if ($env:JAVA_HOME -and (Test-Path (Join-Path $env:JAVA_HOME "bin\java.exe"))) {
    Write-Host "[OK] JAVA_HOME:" $env:JAVA_HOME
} elseif ($java) {
    Write-Host "[OK] java:" $java.Source
    java -version
} else {
    Write-Host "[MISS] JDK 17 not found; set JAVA_HOME or add java to PATH"
}

if ($gradleWrapper) {
    Write-Host "[OK] Gradle wrapper:" $gradleWrapper
} else {
    Write-Host "[MISS] gradlew.bat not found"
}

if ($sdk) {
    Write-Host "[OK] Android SDK platform 35:" $sdk
} else {
    Write-Host "[MISS] Android SDK platform 35; set ANDROID_HOME or ANDROID_SDK_ROOT"
}

Write-Host ""
Write-Host "Open this repository root in Android Studio if command-line setup is incomplete:"
Write-Host (Resolve-Path "$PSScriptRoot\..")
