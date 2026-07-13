# Contributing

Contributions are welcome when they preserve the project's authorized-use and privacy boundaries.

## Development

1. Install JDK 17 and Android SDK Platform 35.
2. Run `./gradlew testDebugUnitTest assembleDebug` (or `scripts/build-debug.ps1` on Windows).
3. Keep pure scheduling logic covered by JUnit tests.
4. Run the three scripts in `scripts/verify-*.ps1` before submitting a change.

## Pull requests

- Explain the user-visible behavior and failure mode.
- Include tests for scheduling, migration, stale alarms or click policy changes.
- Do not include APKs, build directories, signing keys, device recordings or real attendance data.
- Do not weaken the explicit-success requirement that controls when the app leaves Enterprise WeChat.
- Never log arbitrary accessibility page text.

By contributing, you agree that your contribution is licensed under the repository's MIT License.
