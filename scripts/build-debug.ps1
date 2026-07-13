$ErrorActionPreference = "Stop"

function Resolve-JavaHome {
    if ($env:JAVA_HOME -and (Test-Path (Join-Path $env:JAVA_HOME "bin\java.exe"))) {
        return $env:JAVA_HOME
    }
    $java = Get-Command java -ErrorAction SilentlyContinue
    if ($java) {
        return Split-Path (Split-Path $java.Source -Parent) -Parent
    }
    throw "JDK 17 not found. Set JAVA_HOME or add java to PATH."
}

function Resolve-AndroidSdk {
    $localSdk = if ($env:LOCALAPPDATA) {
        Join-Path $env:LOCALAPPDATA "Android\Sdk"
    } else {
        $null
    }
    foreach ($candidate in @($env:ANDROID_HOME, $env:ANDROID_SDK_ROOT, $localSdk)) {
        if ($candidate -and (Test-Path (Join-Path $candidate "platforms\android-35\android.jar"))) {
            return $candidate
        }
    }
    throw "Android SDK platform 35 not found. Set ANDROID_HOME or ANDROID_SDK_ROOT."
}

$jdkHome = Resolve-JavaHome
$sdkHome = Resolve-AndroidSdk
$env:JAVA_HOME = $jdkHome
$env:ANDROID_HOME = $sdkHome
$env:ANDROID_SDK_ROOT = $sdkHome
$env:Path = "$jdkHome\bin;$sdkHome\platform-tools;$env:Path"

Push-Location (Resolve-Path "$PSScriptRoot\..")
try {
    .\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
    if ($LASTEXITCODE -ne 0) {
        throw "Gradle build failed with exit code $LASTEXITCODE"
    }
    & "$PSScriptRoot\verify-test-chain.ps1"
    & "$PSScriptRoot\verify-ui-navigation.ps1"
    & "$PSScriptRoot\verify-schedule-chain.ps1"
    Write-Host ""
    Write-Host "APK:"
    Write-Host (Resolve-Path ".\app\build\outputs\apk\debug\attendance-assistant-0.6.0-debug.apk")
} finally {
    Pop-Location
}
