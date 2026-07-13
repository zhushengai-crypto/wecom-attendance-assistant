$ErrorActionPreference = "Stop"

$root = Resolve-Path "$PSScriptRoot\.."
$main = Get-Content -Raw -Encoding UTF8 (Join-Path $root "app\src\main\java\cn\daoer\attendanceassistant\MainActivity.java")
$schedule = Get-Content -Raw -Encoding UTF8 (Join-Path $root "app\src\main\java\cn\daoer\attendanceassistant\ScheduleActivity.java")
$manifest = Get-Content -Raw -Encoding UTF8 (Join-Path $root "app\src\main\AndroidManifest.xml")
$uiKit = Get-Content -Raw -Encoding UTF8 (Join-Path $root "app\src\main\java\cn\daoer\attendanceassistant\ui\UiKit.java")

if ($main.Contains("TimePicker")) {
    throw "UI verification failed: MainActivity must not contain a persistent TimePicker"
}

$entries = @("ScheduleActivity.class", "TestActivity.class", "PermissionsActivity.class", "LogsActivity.class")
foreach ($entry in $entries) {
    if (!$main.Contains($entry)) {
        throw "UI verification failed: dashboard entry missing $entry"
    }
}

$activities = @(".ScheduleActivity", ".TestActivity", ".PermissionsActivity", ".LogsActivity")
foreach ($activity in $activities) {
    if (!$manifest.Contains($activity)) {
        throw "UI verification failed: manifest activity missing $activity"
    }
}

if (!$schedule.Contains("TimePickerDialog") -or $schedule.Contains("new TimePicker(")) {
    throw "UI verification failed: schedule time must use a compact dialog"
}

if (!$uiKit.Contains("new ScrollView(activity)") -or !$uiKit.Contains("setFillViewport(true)")) {
    throw "UI verification failed: shared screen must provide a scrollable small-screen container"
}

Write-Host "UI navigation verification: PASS"
Write-Host "Dashboard -> Schedule / Test / Permissions / Logs; no persistent home TimePicker"
