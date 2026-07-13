$ErrorActionPreference = "Stop"

$root = Resolve-Path "$PSScriptRoot\.."
$files = @{
    Main = Join-Path $root "app\src\main\java\cn\daoer\attendanceassistant\MainActivity.java"
    Test = Join-Path $root "app\src\main\java\cn\daoer\attendanceassistant\TestActivity.java"
    Foreground = Join-Path $root "app\src\main\java\cn\daoer\attendanceassistant\service\AttendanceForegroundService.java"
    Wakeup = Join-Path $root "app\src\main\java\cn\daoer\attendanceassistant\WakeupActivity.java"
    Accessibility = Join-Path $root "app\src\main\java\cn\daoer\attendanceassistant\service\AttendanceAccessibilityService.java"
    Navigator = Join-Path $root "app\src\main\java\cn\daoer\attendanceassistant\automation\WeComAttendanceNavigator.java"
    ResultPolicy = Join-Path $root "app\src\main\java\cn\daoer\attendanceassistant\automation\AttendanceResultPolicy.java"
    AccessibilityConfig = Join-Path $root "app\src\main\res\xml\accessibility_service_config.xml"
}

function Assert-Contains([string]$file, [string]$value, [string]$label) {
    $content = Get-Content -Raw -Encoding UTF8 $file
    if (!$content.Contains($value)) {
        throw "Test-chain verification failed at ${label}: missing '$value'"
    }
}

Assert-Contains $files.Main "TestActivity.class" "dashboard-to-test navigation"
Assert-Contains $files.Test "ACTION_RUN_TEST" "button-to-service action"
Assert-Contains $files.Test "EXTRA_REQUEST_ID" "test request id"
Assert-Contains $files.Foreground "AutomationRunMode.TEST" "foreground test routing"
Assert-Contains $files.Foreground "putExtra(AppConfig.EXTRA_REQUEST_ID" "service-to-wakeup request id"
Assert-Contains $files.Wakeup "startAutomation(this, runMode, requestId)" "wakeup-to-session context"
Assert-Contains $files.Accessibility "registerSessionListener" "event-independent scanner start"
Assert-Contains $files.Accessibility "dispatchGesture" "coordinate gesture"
Assert-Contains $files.Navigator "findBestNormalPunchTarget" "button target selection"
Assert-Contains $files.Navigator "MAX_PUNCH_ATTEMPTS = 2" "bounded retry"
Assert-Contains $files.Navigator "callback.onPunchRequested" "final punch uses coordinate callback"
Assert-Contains $files.Navigator "activateNavigationNode" "navigation action with gesture fallback"
Assert-Contains $files.Navigator "clickableNode.performAction" "clickable parent ACTION_CLICK path"
Assert-Contains $files.Navigator "NORMAL_PAGE_STABLE_MS = 2500L" "normal page settle delay"
Assert-Contains $files.Navigator "ratio=(0.50," "normal-page coordinate fallback"
Assert-Contains $files.ResultPolicy "public static boolean isSuccessLabel" "real-device success policy"
Assert-Contains $files.AccessibilityConfig "flagIncludeNotImportantViews" "WebView accessibility nodes"

$navigator = Get-Content -Raw -Encoding UTF8 $files.Navigator
if ($navigator.Contains("OUTSIDE_TAB_TEXT")) {
    throw "Test-chain verification failed: outside-attendance tab must not gate normal punch scanning"
}

Write-Host "Test-chain verification: PASS"
Write-Host "BUTTON -> FOREGROUND_SERVICE -> WAKEUP -> SESSION -> ACCESSIBILITY -> ACTION_CLICK -> GESTURE_FALLBACK -> CONFIRMATION"
