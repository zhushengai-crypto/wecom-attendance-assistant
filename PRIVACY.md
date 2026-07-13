# Privacy

## Data processed

The app stores the following data locally on the Android device:

- configured base times, enable states, jitter range and dates marked as rest days
- a randomly generated local seed used to keep each day's jitter result stable
- recently delivered schedule tokens used to prevent duplicate execution after a clock rollback
- automation stage and audit logs

The accessibility service observes only the Enterprise WeChat package configured in `accessibility_service_config.xml`. It looks for known navigation, normal punch and explicit success labels needed by the workflow.

## Data not collected

The app does not declare the Android network permission and contains no telemetry, analytics, advertising SDK or remote server integration. It does not upload schedules, logs, screenshots, accessibility trees or account data.

Unknown Enterprise WeChat pages are logged only as an unrecognized state. Arbitrary visible page text is not copied into the audit log. Some known punch-related labels and screen coordinates may be stored locally for troubleshooting.

## Storage and deletion

Data is held in app-private `SharedPreferences`. Android application backup is disabled. Users can clear audit logs from the app, or remove all locally stored data by clearing app storage/uninstalling the app.

Before posting an issue, remove names, company names, locations, attendance records and any other personal information from logs, screenshots and recordings.
