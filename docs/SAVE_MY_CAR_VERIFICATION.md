# Save My Car verification and delivery report

## Completed functionality

- One private saved-car position per installation, separate from drafts and community reports.
- Room entity, DAO, repository interface/implementation and nullable observable Flow.
- Additive v1-to-v2 migration with preserved draft data and generated v2 schema.
- Actual foreground fused-location request, fine/coarse permission handling, fresh-reading requirement, bounded timeout, cancellation and manual fallback.
- Existing Geoapify search, map long press and draggable selection reused for car candidates.
- Explicit save/adjust confirmation, cancellation preserving the previous record and guarded writes.
- Distinct car annotation synchronized with Room; details, recentering, adjustment and confirmed clearing.
- Shared light/dark design foundations and updated map, draft list, editor and details.
- Educational architecture/source walkthrough, end-to-end explanation, demonstration script and 15 questions with answers in [SAVE_MY_CAR.md](SAVE_MY_CAR.md).

## Executed checks

Environment: Windows, connected Medium Phone API 37 emulator, 1080 x 2400 pixels at 420dpi (approximately 411 x 914dp).

| Check | Result |
| --- | --- |
| Baseline unit tests and debug APK | Passed before feature integration. |
| Final `:app:testDebugUnitTest` | Passed: 20 tests, including 5 saved-car ViewModel tests. |
| Final `:app:assembleDebug` | Passed. APK: `android/app/build/outputs/apk/debug/app-debug.apk`. |
| Final `:app:lintDebug` | Passed with 0 errors and 21 warnings. Warnings cover existing dependency versions/resources/manifest label and bitmap KTX suggestions. MapLibre annotation APIs also produce deprecation compiler warnings. |
| Final full `:app:connectedDebugAndroidTest` | Passed: 21 tests, including existing CRUD/search/navigation tests, 3 saved-car Room tests, 3 saved-car UI tests and 1 native renderer test. |
| Saved-car light/dark UI tests | Passed after correcting a dialog selector that originally matched both the dialog and underlying sheet action. |
| Native MapLibre/Room test | Passed with a local offline style: actual annotation creation, position change and removal. |
| New Show-on-map navigation regression | Failed before the fix and passed afterward in the final full emulator run. |
| Small-phone saved-car UI suite | Passed: 3 tests at 360 x 720dp with font scale 1.3, covering light/dark confirmation, cancellation, clearing and draft navigation. |
| Short-window saved-car UI rerun | Passed after compact map/search layout changes. |
| `git diff --check` | Passed. |

The final full emulator run includes the `carModel.cancel()` fix when consuming `focusDraftId`. This closes the old car context before displaying the requested draft. The new regression test covers that navigation path. Final unit/build/lint checks also include this fix.

The migration test creates a version-1 SQLite file from the repository's exported schema, inserts a legacy draft, upgrades using the production migration and opens it through Room. Room validates the upgraded schema; the test checks every draft field and then saves a car. Reopening tests check persistent updates and clearing. Repository tests also verify replacement saves and draft isolation.

`NativeCarMarkerTest` uses real Room and the actual MapLibre `MapView`. Its injected local style removes network dependencies. It inspects actual annotations on the Android main thread, rather than only asserting that a Compose control is visible.

## Review

Baseline: `HEAD`, with staged/unstaged changes and new implementation files included. Pre-existing comment removals in three Kotlin files and untracked Word documents were identified before editing and preserved. The user request supplies the specification; AGENTS.md supplies repository standards.

### Standards

Two concrete findings were identified and fixed: composition-local completion cleanup could retain a stale candidate after navigation; car-marker taps in the draft picker opened hidden car state. Persisted write revisions now coordinate cleanup, and picker taps select the saved car position. The standards reviewer rechecked both fixes and reported no remaining concrete findings.

### Spec

The reviewer identified draft-marker taps hidden by existing car details, the picker issue above, and missing direct native-annotation coverage. These were fixed and the native test passed. A follow-up found the related Show-on-map return path; it is now fixed and has a regression test. The specification reviewer rechecked the final source fix and reported no remaining findings.

## Remaining verification limits

- An intermediate rerun was interrupted by an unresponsive emulator. Restarting it with retained data and software graphics restored connectivity; the final full suite passed.
- The 360dp/1.3-font saved-car journeys passed and the live map was visually inspected. Largest font settings, TalkBack traversal and reduced-motion behavior still need a device accessibility audit. Source uses scrolling, keyboard insets, minimum touch targets, lifecycle collection and animation preference checks, but those do not replace that audit.
- Actual physical GPS precision, permission denial/permanent denial and unavailable-location behavior have not been verified on a physical device. No synthetic reading is used by production code.
- Native annotation synchronization is automated and live OpenFreeMap tiles were visually inspected on the emulator. Physical marker taps and dragging still need a manual device pass.
- External search tests use the external-service fake or existing provider tests. A live Geoapify key/network check remains environment dependent.

## Next steps

1. Repeat the final checks on a physical Android device as part of release preparation.
2. Run the demonstration script on a physical phone, checking real GPS, manual dragging, marker taps, relaunch and migration from an installed v1 app.
3. Inspect 360dp portrait, landscape, large text, TalkBack and Android animation scale zero in both themes.
4. Consider migrating existing MapLibre annotations to a supported symbol/layer API as a separate scoped change.

## Files and delivery

Created: `car/SavedCarLocation.kt`, `car/SavedCarStorage.kt`, `car/SavedCarViewModel.kt`, `ui/theme/DesignSystem.kt`, `res/drawable/ic_parked_car.xml`, exported schema `2.json`, JVM `SavedCarViewModelTest.kt`, instrumentation `SavedCarRepositoryTest.kt`, `SavedCarUiTest.kt`, `NativeCarMarkerTest.kt`, and the two implementation/verification documents.

Modified: `SpottApplication.kt`, `DraftDatabase.kt`, `ParkingMapViewModel.kt`, `SpottApp.kt`, `DraftScreens.kt`, `ParkingMapScreen.kt`, `NativeParkingMap.kt`, `DeviceLocationButton.kt`, `PlaceSearchDialog.kt`, `Theme.kt`, `Type.kt`, app Gradle configuration, root README and UML README. Android source paths are under `android/app/src/main/java/com/example/spott/`; test paths follow the existing JVM/instrumentation source sets.

No commit or push was performed. Suggested commit message:

```text
feat: save private parked-car location and refine Spott UI
```
