$ErrorActionPreference = "Stop"

$root = Resolve-Path "$PSScriptRoot\.."
$files = @{
    Main = Join-Path $root "app\src\main\java\cn\daoer\attendanceassistant\MainActivity.java"
    ScheduleUi = Join-Path $root "app\src\main\java\cn\daoer\attendanceassistant\ScheduleActivity.java"
    Scheduler = Join-Path $root "app\src\main\java\cn\daoer\attendanceassistant\core\AttendanceScheduler.java"
    Plan = Join-Path $root "app\src\main\java\cn\daoer\attendanceassistant\core\SchedulePlanPolicy.java"
    JitterPolicy = Join-Path $root "app\src\main\java\cn\daoer\attendanceassistant\core\DeterministicJitterPolicy.java"
    OccurrencePolicy = Join-Path $root "app\src\main\java\cn\daoer\attendanceassistant\core\JitteredOccurrencePolicy.java"
    EnvelopePolicy = Join-Path $root "app\src\main\java\cn\daoer\attendanceassistant\core\AlarmEnvelopePolicy.java"
    Store = Join-Path $root "app\src\main\java\cn\daoer\attendanceassistant\core\ScheduleStore.java"
    RestCodec = Join-Path $root "app\src\main\java\cn\daoer\attendanceassistant\core\RestDayCodec.java"
    RestCalendar = Join-Path $root "app\src\main\java\cn\daoer\attendanceassistant\ui\MonthlyRestCalendarView.java"
    Receiver = Join-Path $root "app\src\main\java\cn\daoer\attendanceassistant\receiver\AttendanceAlarmReceiver.java"
    Restore = Join-Path $root "app\src\main\java\cn\daoer\attendanceassistant\receiver\BootReceiver.java"
    Manifest = Join-Path $root "app\src\main\AndroidManifest.xml"
    TestUi = Join-Path $root "app\src\main\java\cn\daoer\attendanceassistant\TestActivity.java"
}

function Assert-Contains([string]$file, [string]$value, [string]$label) {
    $content = Get-Content -Raw -Encoding UTF8 $file
    if (!$content.Contains($value)) {
        throw "Schedule-chain verification failed at ${label}: missing '$value'"
    }
}

Assert-Contains $files.ScheduleUi "showTimeDialog(null)" "add time"
Assert-Contains $files.ScheduleUi "schedule.add" "multi-time add"
Assert-Contains $files.ScheduleUi "schedule.replace" "multi-time edit and toggle"
Assert-Contains $files.ScheduleUi "schedule.remove" "multi-time delete"
Assert-Contains $files.ScheduleUi "ScheduleSpacingPolicy.isAllowed" "overlap guard"
Assert-Contains $files.ScheduleUi "jitterEnabled.setOnCheckedChangeListener" "jitter switch"
Assert-Contains $files.ScheduleUi "showJitterRangeDialog" "jitter range selector"
Assert-Contains $files.ScheduleUi "MonthlyRestCalendarView" "monthly rest-day calendar"
Assert-Contains $files.ScheduleUi "saveRestDaysAndReschedule" "rest-day save and immediate replan"
Assert-Contains $files.ScheduleUi "registration.isReconciled()" "observable alarm registration result"
Assert-Contains $files.ScheduleUi "ScheduleSpacingPolicy.isScheduleAllowed" "jitter window overlap guard"
Assert-Contains $files.ScheduleUi "canScheduleExactAlarms" "exact alarm gate"
Assert-Contains $files.Scheduler "for (DailyTime time : schedule.getTimes())" "schedule every entry"
Assert-Contains $files.Scheduler "AlarmIdentityPolicy.requestCode" "stable alarm identity"
Assert-Contains $files.Scheduler "cancelLegacy" "legacy alarm migration"
Assert-Contains $files.Scheduler "EXTRA_MINUTE_OF_DAY" "slot identity extra"
Assert-Contains $files.Scheduler "ScheduleRegistrationResult" "registration success/failure reporting"
Assert-Contains $files.Plan "JitteredOccurrencePolicy.occurrenceForNominalDate" "stable jitter planning"
Assert-Contains $files.Plan "ScheduleCollisionPolicy.resolve" "concrete alarm collision guard"
Assert-Contains $files.Plan "excludedDates.contains(nominalDateKey)" "nominal rest-day filtering"
Assert-Contains $files.Scheduler "SchedulePlanPolicy.upcoming" "resolve before future filtering"
Assert-Contains $files.Scheduler "EXTRA_NOMINAL_DATE_KEY" "nominal date envelope"
Assert-Contains $files.Scheduler "EXTRA_EFFECTIVE_TRIGGER_AT" "effective trigger envelope"
Assert-Contains $files.Scheduler "EXTRA_JITTER_OFFSET_MINUTES" "jitter offset envelope"
Assert-Contains $files.Scheduler "EXTRA_SAFETY_DELAY_MINUTES" "DST collision delay envelope"
Assert-Contains $files.Scheduler "EXTRA_SCHEDULE_FINGERPRINT" "schedule fingerprint envelope"
Assert-Contains $files.Scheduler "!manager.canScheduleExactAlarms()" "exact alarm requirement"
Assert-Contains $files.Scheduler "AlarmIdentityPolicy.requestCode(minuteOfDay)" "request code uses base minute"
Assert-Contains $files.Scheduler "AlarmIdentityPolicy.action(minuteOfDay)" "action uses base minute"
Assert-Contains $files.Receiver "expectedAction.equals" "stale broadcast action guard"
Assert-Contains $files.Receiver "schedule.find(minuteOfDay)" "slot still active guard"
Assert-Contains $files.Receiver "scheduleNext(minuteOfDay)" "rolling daily rearm"
Assert-Contains $files.Receiver "AlarmEnvelopePolicy.isValid" "stale jitter alarm guard"
Assert-Contains $files.Receiver "restDays.isRestDay(nominalDateKey)" "receiver rest-day guard"
Assert-Contains $files.Receiver "markConsumed" "clock rollback duplicate guard"
Assert-Contains $files.Receiver "AutomationRunMode.SCHEDULED" "proven scheduled chain"
Assert-Contains $files.Restore "rescheduleAll" "restore every alarm"
Assert-Contains $files.Store "SCHEMA_VERSION = 4" "v4 rest-day migration marker"
Assert-Contains $files.Store "KEY_JITTER_SEED" "persisted jitter seed"
Assert-Contains $files.Store "KEY_REST_DATES" "persisted nominal rest dates"
Assert-Contains $files.Store "saveRestDays" "atomic rest-date revision update"
Assert-Contains $files.Store "KEY_REST_DATES_CHECKSUM" "rest-calendar integrity marker"
Assert-Contains $files.Store "RestDayIntegrityPolicy.checksum" "atomic v4 rest-calendar checksum"
Assert-Contains $files.Store '!prefs.contains(KEY_REST_DATES)' "missing v4 rest calendar fails closed"
Assert-Contains $files.Store "KEY_REVISION" "configuration revision"
Assert-Contains $files.Store "LEGACY_MODERN_SNAPSHOT_SEEN" "lost-modern-prefs resurrection guard"
Assert-Contains $files.Store "modernSnapshotPreviouslySeen" "fail-closed migration decision"
Assert-Contains $files.Store "SchedulePersistencePolicy.restore" "behavioral schedule restore policy"
Assert-Contains $files.Store "ScheduleMigrationPolicy.fromLegacy" "legacy migration policy"
Assert-Contains $files.Manifest "android.intent.action.TIMEZONE_CHANGED" "timezone recovery"
Assert-Contains $files.Manifest "SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED" "exact permission recovery"
Assert-Contains $files.Main "schedule.activeCount()" "dashboard multi-time summary"
Assert-Contains $files.Main "new AttendanceScheduler(this).rescheduleAll()" "cold start reconciliation"
Assert-Contains $files.TestUi "ACTION_RUN_TEST" "test chain unchanged"
Assert-Contains $files.RestCodec "invalid or duplicate rest date" "strict fail-closed rest-date codec"
Assert-Contains $files.RestCalendar "onRestDayChanged" "calendar click callback"

$legacyRule = Join-Path $root "app\src\main\java\cn\daoer\attendanceassistant\core\ScheduleRule.java"
if (Test-Path $legacyRule) {
    throw "Schedule-chain verification failed: singleton ScheduleRule.java still exists"
}

$scheduleUi = Get-Content -Raw -Encoding UTF8 $files.ScheduleUi
if ($scheduleUi.Contains("updated = updated.withEnabled(true)")) {
    throw "Schedule-chain verification failed: adding a time must not silently enable the master switch"
}

$schedulerAndReceiver = (Get-Content -Raw -Encoding UTF8 $files.Scheduler) +
    (Get-Content -Raw -Encoding UTF8 $files.Receiver)
foreach ($forbidden in @("new Random(", "Math.random(")) {
    if ($schedulerAndReceiver.Contains($forbidden)) {
        throw "Schedule-chain verification failed: runtime rescheduling must not reroll via '$forbidden'"
    }
}

$receiverContent = Get-Content -Raw -Encoding UTF8 $files.Receiver
$restIndex = $receiverContent.IndexOf("restDays.isRestDay(nominalDateKey)")
$validateIndex = $receiverContent.IndexOf("AlarmEnvelopePolicy.isValid")
$consumeIndex = $receiverContent.IndexOf("markConsumed")
$launchIndex = $receiverContent.IndexOf("startForegroundService")
if ($restIndex -lt 0 -or $validateIndex -le $restIndex -or
        $consumeIndex -le $validateIndex -or $launchIndex -le $consumeIndex) {
    throw "Schedule-chain verification failed: expected REST_GUARD -> VALIDATE -> CONSUME -> START_SERVICE order"
}

$planContent = Get-Content -Raw -Encoding UTF8 $files.Plan
$excludeIndex = $planContent.IndexOf("excludedDates.contains(nominalDateKey)")
$collisionIndex = $planContent.IndexOf("ScheduleCollisionPolicy.resolve")
if ($excludeIndex -lt 0 -or $collisionIndex -le $excludeIndex) {
    throw "Schedule-chain verification failed: rest dates must be removed before collision resolution"
}

foreach ($testName in @(
    "DeterministicJitterPolicyTest.java",
    "JitteredOccurrencePolicyTest.java",
    "AlarmEnvelopePolicyTest.java",
    "SchedulePersistencePolicyTest.java",
    "OccurrenceTokenPolicyTest.java",
    "ScheduleCollisionPolicyTest.java",
    "SchedulePlanPolicyTest.java",
    "RestDayCalendarModelTest.java",
    "RestDayCodecTest.java",
    "ScheduleFingerprintPolicyTest.java",
    "ScheduleRegistrationResultTest.java"
)) {
    $testPath = Join-Path $root "app\src\test\java\cn\daoer\attendanceassistant\core\$testName"
    if (!(Test-Path $testPath)) {
        throw "Schedule-chain verification failed: missing jitter test $testName"
    }
}

Write-Host "Schedule-chain verification: PASS"
Write-Host "LIST -> STORE_V4 -> REST_DAY_FILTER -> STABLE_JITTER -> UNIQUE_ALARMS -> VALIDATE_ENVELOPE -> SCHEDULED_CHAIN -> REARM"
