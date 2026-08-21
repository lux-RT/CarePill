# Task 16: Release signing strict-parser fix

Applied the round 1 ruling from `49e955c`. `scripts/check-release.sh` now only checks that `keystore.properties` exists before invoking Gradle; it does not parse or preflight signing values. It verifies the signed `app-release.apk` with SDK `apksigner` and prints SHA-256 only after verification succeeds.

`app/build.gradle.kts` now owns the strict parser. It accepts blank/comment lines, uses the first `=` delimiter, preserves the complete value after that delimiter, and rejects malformed lines, unknown keys, duplicate keys, missing keys, and blank required values. Relative `storeFile` paths resolve from the project root and must be regular files. Error messages identify keys/line numbers without printing values.

`docs/RELEASE.md` documents the exact unique four-key format and the guard/Gradle validation boundary. No real keystore or secret was created; all temporary fixtures used dummy values and were removed.

Verification:

- Missing-keystore guard: exit 1 with exactly `Missing keystore.properties` before Gradle.
- Temporary Gradle fixtures: missing key, blank value, duplicate key, and malformed line each failed during configuration with the expected key/line message.
- Temporary fixture with password values containing `=` and spaces configured successfully.
- `bash -n scripts/check-release.sh`, `git diff --check`, no-INTERNET permission scan, and schema JSON validation passed.
- `./gradlew clean testDebugUnitTest lintRelease assembleDebug`: `BUILD SUCCESSFUL`.
- `./gradlew assembleRelease` without a keystore: `BUILD SUCCESSFUL`, producing only `app-release-unsigned.apk`; it is not a deliverable.
- `shellcheck` was unavailable in this environment.
