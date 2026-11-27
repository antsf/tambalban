# Public discovery UX acceptance record

Date: 2026-10-20
Final branch: `feat/public-discovery-ux` (created in the existing checkout without stashing or changing base).
Base: `797f5d3a7c1df3a43075ddc7a42aa7f09139d33c`, plus pre-existing local auth/repository WIP retained.

## Scope

Improve public workshop-list recovery and truthful discovery cards. No auth/backend/ViewModel changes were made by this task. No commit, push, release, or deploy was performed. User explicitly approved installing/updating the debug APK and short physical-device UI testing, then approved an additional instrumentation APK. No data-clear command was issued; however, failed Gradle connected-test cleanup removed the target package. It was reinstalled, and preservation of earlier app data/login cannot be guaranteed. The user was informed.

Changes distinguish loading, results, empty database, no matching search, and request errors. Empty/error views have retry; unmatched search has a clear-search action. Pagination failures leave existing items visible. A 160ms loading-to-content reveal respects system animator scale zero, and shimmer stops on pause. Public nearby/list cards no longer show unsupported rating/current-open claims or missing-distance placeholders. Existing detail-screen status behavior is outside this patch.

## Executed verification

- Baseline `compileDebugKotlin`: exit 0.
- Test-first RED: 5 expected failing assertions before implementation. Review regressions then produced 2 expected failures among 9 tests; final 9 presentation tests pass.
- Implementation agent `testDebugUnitTest compileDebugKotlin assembleDebug lintDebug`: exit 0.
- Parent independently repeated the same Gradle tasks, then repeated after review corrections: exit 0, final `BUILD SUCCESSFUL in 21s`.
- Parent parsed final actual JUnit XML: 132 tests, 0 failures, 0 errors, 0 skipped.
- Parent parsed actual lint XML: 172 warnings, 0 errors. No baseline warning comparison; these are not claimed all pre-existing.
- Static integration checks and task-only reverse patch validation passed. Parent independently compared `initial.diff` with the current diff excluding the nine owned source/test paths: no unrelated tracked WIP changed.
- Parent `git diff --check`: exit 0.

## Physical-device smoke test

Actual connected device: `982c457b7d78`.

1. Parent verified the built APK size and SHA-256, then ran `adb install -r`: Success. No uninstall or data clearing.
2. Readback confirmed package update time and the running `WorkshopListActivity`.
3. Launched the app using exported `SplashActivity`. Searching Jakarta on the map produced an actual public workshop result and exposed `Lihat Semua`.
4. Opened `Lihat Semua`: real workshop rows displayed. The public discovery cards did not show rating/open-status claims.
5. Searched `zzzxqvnomatch987654`: actual no-match state and `Hapus pencarian` appeared.
6. Tapped `Hapus pencarian`: query cleared and real rows returned, including `Tambal Ban Patanjung`.
7. Captured and visually inspected results and no-match screenshots; no visible clipping of the recovery heading, explanatory text, or CTA on this device.
8. Repeated the complete smoke path on the final APK after both review corrections. Also entered three spaces as a query: `Hapus pencarian` appeared, and clearing restored the real list. Location access was denied during the fresh permission prompt; discovery/search still worked as a guest.

Independent review identified a whitespace-search mismatch and an unguarded paused-state reveal. Both are corrected: presentation follows the existing nonempty-query request semantics, and reveal requires an explicit resumed-lifecycle flag supplied by the Activity. A focused independent re-review accepted both corrections (A1/A4). Earlier independent review accepted A2/A3/A5; no blocking scoped findings remain. Lifecycle runtime instrumentation remains unverified as documented below.

The attempted real-device lifecycle regression did not produce a passing test: Gradle's installer twice reported `INSTALL_FAILED_USER_RESTRICTED`; direct streamed installation succeeded, but the direct instrumentation run stalled and was stopped. The unverified test was removed rather than shipped as a passing test. Lifecycle correction is verified by policy tests and source review, not a successful lifecycle instrumentation run.

The initial exploratory automation used a nonexistent guessed selector, and direct shell attempts to launch non-exported activities were rejected. The successful smoke path used the application's public UI through the exported launcher. These failures are not counted as passing test cases. Avoid an extra `hideKeyboard` after IME Enter on this device: it can navigate back when the keyboard has already closed.

## APK and evidence

APK: `app/build/outputs/apk/debug/app-debug.apk`
Size: 16,861,640 bytes
SHA-256: `1c4a9db1e87759821f2c1d3167822d421bb89d6253db4e77f4860420d6dddeba`

Machine-local evidence directory:
`C:/Users/atgpg/AppData/Local/hermes/cache/scratch/android-discovery-ux/`

Includes saved pre-task files, task-only patch, build/test/lint evidence, and `device/results.png`, `device/no-match.png`, `device/recovered.png`. Scratch artifacts are local and temporary, not repository fixtures.

## Limits

No network toggling or fault injection was performed on the user's device; request-error and pagination behavior are covered by unit/static review rather than an offline-device smoke test. Motion-disabled behavior is covered by tests and implementation review, not visual measurement under modified system settings. TalkBack, large-font layouts, other devices, inherited detail-screen status assertions, and adoption/retention measurement remain unverified. Real device data included missing photos/addresses; coverage and data quality are not improved by this UI patch.
