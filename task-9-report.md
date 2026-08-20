# Task 9 report

Implemented the Home reminder overview and wired it to the real application route.

## Delivered

- Fresh-clock home subscriptions driven by an injected ticker; plans sort by nearest next occurrence.
- Next-reminder hero with member, local time, medicine, and dosage.
- Warm reminder cards with frequency summary and accessible “暂停今日提醒” switches.
- Serialized pause/resume actions with duplicate-tap guards and visible operation errors.
- Persistent priority permission banner: notifications, exact alarms, then full-screen; lifecycle resume refreshes the system check.
- Empty state with one add action; populated state has prominent add and card-to-editor navigation.
- Home route uses the application repository/coordinator and opens Android app settings from the permission action.
- Unit and Compose instrumentation coverage for sorting, hero, pause/resume, errors, ticker refresh, permission priority, empty/add, edit, and pause labels.

## Verification

- `./gradlew testDebugUnitTest` — PASS
- `./gradlew lintDebug` — PASS
- `./gradlew assembleDebug` — PASS
- `./gradlew assembleRelease` — PASS
- `./gradlew compileDebugAndroidTestKotlin` — PASS
- `./gradlew connectedDebugAndroidTest` — NOT RUN: no connected devices
- `rg -n 'android.permission.INTERNET' app/src/main/AndroidManifest.xml` — no matches
- `git diff --check` — PASS

The release build reports the existing non-fatal native-symbol stripping notice for `libandroidx.graphics.path.so`.

## Fix round 1

- The hero now selects the first card with a non-null next occurrence and is hidden when all plans are paused/ended.
- Permission CTA mapping now routes notifications, exact alarms, and API 34+ full-screen access directly, with app-details fallback when unsupported.
- Home refreshes the zone through an injected provider on each ticker/resume action; repository queries, pause dates, sorting state, and display formatting share that zone.
- A pending pause/resume disables the card click target as well as its switch, preventing accidental edit navigation.

Fix-round verification: focused and full unit tests PASS; lint PASS; debug/release packaging PASS; Android-test source compilation PASS; no-INTERNET and diff checks PASS. `connectedDebugAndroidTest` packages successfully but cannot execute because no device is connected.
