# Save My Car: implementation and demonstration guide

Spott stores one explicitly confirmed parked-car position per app installation. The position is private local data. Drafts remain unpublished notes in their existing table. Community reports remain a separate planned domain concept.

## Architecture

```mermaid
flowchart TD
  UI[Compose map and sheets] -->|user actions| VM[SavedCarViewModel]
  GPS[Foreground fused location] -->|candidate only| MAP[ParkingMapViewModel]
  SEARCH[Geoapify search / map long press / dragging] -->|candidate only| MAP
  MAP -->|selection StateFlow| UI
  VM -->|confirmed writes| REPO[SavedCarRepository]
  REPO --> DAO[SavedCarDao]
  DAO --> DB[(Room: saved_car_location)]
  DB -->|observable query Flow| REPO
  REPO -->|observable position| VM
  VM -->|StateFlow collected with lifecycle| UI
  UI --> NATIVE[NativeParkingMap: synchronize car annotation]
  DRAFT[ParkingDraftRepository] --> DDAO[DraftDao]
  DDAO --> DDB[(Room: parking_report_drafts)]
```

Compose renders observable state and sends user actions to ViewModels. ViewModels launch asynchronous repository operations in `viewModelScope`. Repositories translate persisted entities into domain values; DAOs contain parameterized SQL. Room runs suspend operations asynchronously and invalidates query Flows after committed writes. Lifecycle-aware collection pauses UI observation when appropriate. The saved-car ViewModel retains its observation for its navigation-entry lifetime.

`SpottApplication` creates one lazy database and injects its DAOs into two independent repositories. There is no dependency-injection framework. Both repositories use the same database file, `spott-drafts.db`, but operate on separate tables. Saving, adjusting, or clearing a car never calls draft persistence.

`GeoPoint` validates finite, legal coordinates. `SavedCarLocation` contains the point, `confirmedAt`, and `updatedAt`, in epoch milliseconds. `Clock` is injectable for deterministic tests. A new parking save sets both timestamps. Adjusting preserves the original confirmation and monotonically advances modification time, even if the device clock moves backward. These local timestamps are not the planned server-time report expiration policy.

`SavedCarDao.save` always writes primary-key slot 1. Replacement saves overwrite that slot. `update` changes only an existing slot and returns whether it existed; it cannot recreate a cleared car. `observe` returns a nullable Flow, and `clear` removes the record. The singleton identifier is a storage detail, not a fictional account.

The v1-to-v2 migration creates only `saved_car_location`; it leaves every draft column and row intact. `DraftDatabase` exports both schema versions under `android/app/schemas/`. Fresh database creation uses Room's generated schema. The migration additionally checks that slot equals 1. Public DAO writes use slot 1 on both database paths.

## Source walkthrough

Paths below are relative to `android/app/src/main/`, unless stated otherwise.

| File | Main responsibilities and connections |
| --- | --- |
| `java/com/example/spott/car/SavedCarLocation.kt` | `SavedCarLocation` is the private domain value; `SavedCarRepository` defines observable read, save, update, and clear boundaries. Uses the existing `GeoPoint`. |
| `java/com/example/spott/car/SavedCarStorage.kt` | `SavedCarEntity`, `SavedCarDao`, and `RoomSavedCarRepository` implement slot-1 storage, SQL writes, Flow mapping, and injected time. |
| `java/com/example/spott/car/SavedCarViewModel.kt` | `SavedCarState` holds saved position, loading/error/write state, selection intent and details visibility. `begin`, `cancel`, `confirm`, `clear`, and `retry` implement the user actions. `write` handles duplicate-tap protection and recoverable errors. `writeRevision` survives recreation so completed writes clear temporary map selections even after navigation. |
| `java/com/example/spott/drafts/DraftDatabase.kt` | Registers the additional entity and DAO, bumps the schema to 2, and exposes `MIGRATION_1_2`. Existing draft DAO behavior is retained. |
| `java/com/example/spott/SpottApplication.kt` | Owns one lazy Room instance, registers migration, and supplies both repositories alongside existing geocoding/search services. |
| `java/com/example/spott/map/ParkingMapViewModel.kt` | Existing selection, reverse geocoding, search debounce, draft observation and camera handling remain. `MapUiState` gains renderer inputs `savedCar` and `selectingCar`; the route supplies these from the car ViewModel. |
| `java/com/example/spott/ui/drafts/SpottApp.kt` | Navigation and dependency composition. `ParkingMapRoute` combines map and car state, consumes write revisions, coordinates selection intent, and supplies callbacks. Optional `carRepository` injection supports isolated UI tests. Draft picking can reuse the saved-car position without modifying it. |
| `java/com/example/spott/ui/map/ParkingMapScreen.kt` | Shared contextual bottom sheet: idle, draft selection, car selection/review, or parked-car details. Includes GPS/search entry points, confirmation, cancel, adjustment and clear dialog. The accessible My parked car control also centers the camera. |
| `java/com/example/spott/ui/map/NativeParkingMap.kt` | Owns MapLibre lifecycle and synchronizes draft, temporary and parked-car annotations. Car annotation position comes from repository-backed state. Marker taps route to car details; selection can still be dragged. Camera movement checks Android animation settings. |
| `java/com/example/spott/ui/map/PlaceSearchDialog.kt` | Combines attribution links into one compact footer so search results retain space above the keyboard on small phones and with larger text. |
| `java/com/example/spott/ui/map/DeviceLocationButton.kt` | Reused permission and fused-location boundary, with compact and labeled variants. Requests a current high-accuracy reading, accepts approximate foreground permission, disallows cached readings, times out after 15 seconds, cancels requests on coroutine completion and explains denial/unavailability. The result is only a candidate. |
| `res/drawable/ic_parked_car.xml` | Scalable car silhouette used inside the native map's bordered teal marker. Distinguishes the car from plain draft dots. |
| `java/com/example/spott/ui/theme/DesignSystem.kt` | Shared spacing tokens, Material shapes, `SpottStatus` and `SpottSection` surfaces. |
| `java/com/example/spott/ui/theme/Theme.kt` | Consistent semantic surfaces and text colors for light/dark mode; applies shared shapes. Keeps the existing teal identity and optional dynamic-color support. |
| `java/com/example/spott/ui/theme/Type.kt` | Stronger heading weights, restrained tracking, clear title/body/label hierarchy using the native font. No remote font download. |
| `java/com/example/spott/ui/drafts/DraftScreens.kt` | Shared icon back navigation, spacious draft cards, unpublished status, improved form introduction/map action, grouped notes and timestamps. Existing validation, advanced coordinates, delete confirmation, and CRUD actions remain. |
| `android/app/build.gradle.kts` | Adds exported schema files to instrumentation-test assets, enabling migration tests against the actual v1 definition. |
| `android/app/schemas/com.example.spott.drafts.DraftDatabase/2.json` | KSP-generated v2 schema and identity hash. Version 1 remains available. |

The existing removal of comments in `ParkingReportDraft.kt` predates this implementation. Existing Word documents were not edited.

## Design system and journey

The visual direction adapts map-first contextual interaction and clear floating controls into Android's Material 3 components. Spacious surfaces, restrained depth, consistent corners and typography provide refinement without copying any proprietary screens or branding.

| Foundation | Implementation |
| --- | --- |
| Accent | Existing deep teal `#006B60`, with mint `#8BD9C8` in dark mode. |
| Light surfaces | Near-white `#FCFDFB`, white section cards, pale neutral containers. |
| Dark surfaces | Deep green-black `#101917`, raised surfaces `#19241F` and `#23302B`. |
| Type | Native sans-serif; 30sp bold main headings, 22sp semibold titles, 16sp body, 14sp secondary copy. |
| Rhythm | 8dp small gaps, 16dp groups, 24dp content gutters, 32dp major sections. |
| Shapes | 8/12/20/28/32dp shape scale; rounded fields, cards, buttons and sheet surfaces. |
| Depth | Opaque surfaces, 2dp search elevation; no gradients. |
| Icons | Rounded Material vectors; AutoMirrored back arrow. Decorative icons beside text have null descriptions; standalone actions are labeled. |
| Targets | At least 48dp for map controls; major car actions 56dp minimum. |
| Status | Text and icon badges identify private car locations and unpublished drafts without relying on color alone. |
| Motion | Native sheet transitions and camera animation; camera jumps when Android animations are disabled. |

Previously, cards and forms relied mostly on default typography and compact spacing. Drafts now have a clear heading, status badge, roomy cards and grouped details. Forms foreground the map picker and keep coordinates behind the existing advanced toggle. Destructive actions use error color and confirmation. Search floats over the map with quieter elevation. The floating-control group leaves a dedicated gap above the attribution, and map padding follows the visible sheet height. Short windows use a single horizontal map-control row and a compact search dialog. The car's primary action lives in the contextual sheet, while drafts stay available from the header and secondary floating action.

Loading uses progress indicators. Empty draft lists provide a concise next action. Permission denial and device-location failures offer manual selection. Persistence errors keep the old car and candidate available for retry. Saving is explicit; sheet dismissal/cancellation cannot publish or silently persist anything. Error and disabled states use native Material semantics and feedback.

## End-to-end workflow

1. **Open Spott.** `SpottApp` starts at the map. `ParkingMapRoute` creates the existing map ViewModel and `SavedCarViewModel`. Room emits drafts and the optional saved car independently. Their state reaches `NativeParkingMap`, which creates the matching annotations.
2. **Select Parked here.** `onBeginCar(false)` clears an unrelated temporary selection and calls `SavedCarViewModel.begin`. This records intent in `SavedStateHandle`; it does not write Room.
3. **Choose GPS.** `DeviceLocationButton` requests foreground fine/coarse permission as needed, then requests a fresh fused-device location. `onSelectPoint` calls `ParkingMapViewModel.selectPoint`, which centers the map, shows a temporary car pin and resolves an address if possible. No usable reading means an error and manual alternatives, never an invented point.
4. **Choose manually.** Search uses the existing Geoapify session and `chooseSuggestion`/`setSelection`. Long press or dragging uses `selectPoint`. These share the existing selection model with the draft picker. Timisoara is only the initial viewport, never a fabricated device reading.
5. **Review.** The car sheet shows the selected address or map-position label, coordinates, a privacy note and the confirmation action. Dragging or long pressing changes only the candidate. Cancel calls `cancel` and `clearSelection`; a previously parked car stays stored.
6. **Confirm.** `confirm(point)` snapshots adjustment intent and sets busy state. A new save calls `SavedCarRepository.save`; an adjustment calls `update`. On failure the selection and previous record remain. Successful writes advance `writeRevision` and end selection intent.
7. **See the marker.** Room invalidates `SavedCarDao.observe`; the repository maps the row, the car ViewModel emits a new position, Compose recomposes and `NativeMapController.syncMarkers` creates or moves its car annotation. The temporary selection is cleared through the persisted write revision.
8. **View/center.** Tap the car marker or My parked car. The route clears unrelated selection, calls `showDetails` and `centerOn`. The sheet shows coordinates, confirmation time and adjustment time where applicable. A text-labeled control provides access without precision map tapping.
9. **Adjust.** `begin(true)` seeds the existing saved position as a candidate. Search, drag or long press corrects it. `Confirm adjustment` updates the existing row and preserves the confirmation timestamp; Cancel leaves it untouched.
10. **Clear.** `Clear location` first opens a dialog. Keep location does nothing. Confirmation calls `clear`; Room emits null, so `syncMarkers` removes the car annotation. Drafts remain unchanged.
11. **Reopen.** A new Activity/ViewModel reads the same Room database. A saved car reappears; a cleared car stays absent. A process-restored unconfirmed candidate is still only a candidate and requires confirmation.

## Demonstration script

1. Launch the app and point out the map, search, draft access and Parked here action.
2. Create a draft with a map position and notes. Explain that it is unpublished.
3. Tap Parked here and deny location permission; show the manual alternative.
4. Search an address (requires the local Geoapify key) or long press the map; drag the car pin.
5. Cancel, demonstrating that no car is saved. Repeat and explicitly confirm.
6. Show the distinct car marker alongside the draft. Tap My parked car to center and inspect the confirmation time.
7. Adjust the position, first cancel, then confirm a correction. Explain preserved confirmation time versus modification time.
8. Relaunch the app and show both persisted car and draft.
9. Clear the car, first keeping it in the dialog, then confirming deletion. Open drafts to show they remain.
10. Change Android appearance to dark mode and repeat the main interactions. With permission granted and location services enabled, demonstrate the real foreground-location path.

## Professor questions and answers

1. **Why a separate car entity?** A car is one private current position; a draft is a collection of editable unpublished observations. Separate tables prevent one operation from accidentally acquiring the other's meaning.
2. **Why Room rather than Compose state?** Compose state is an in-memory rendering mechanism. Room survives process death and relaunch and provides consistent reactive storage.
3. **What enforces one active car?** The DAO's save SQL always uses primary-key slot 1, replacing it on a new parking save. Adjustment updates the same slot.
4. **What happens when permission is denied?** The location component shows an explanation. Search and map selection remain available; nothing is persisted.
5. **Does saving publish availability?** No. Only the local car DAO is called; no community report is created.
6. **How does the map update?** Room invalidates its observable query, the repository maps entities, the ViewModel emits StateFlow, Compose recomposes and the native controller synchronizes its annotation.
7. **Why two timestamps?** `confirmedAt` identifies the parking confirmation. `updatedAt` records corrections without losing that original event.
8. **Why inject a clock?** Tests can assert exact times without sleeps or real-time dependence. The update SQL also prevents modification time going backward.
9. **How are drafts preserved during upgrade?** The migration adds one table without dropping or rewriting `parking_report_drafts`. The migration test constructs a real v1 database from its exported schema and checks all legacy fields after upgrade.
10. **How is confirmation enforced?** Choosing a point only changes selection state. `SavedCarViewModel.confirm` requires active choosing intent before calling the repository. UI clear has a separate confirmation dialog.
11. **What prevents double saves?** The ViewModel synchronously sets busy before launching the write; subsequent confirmation calls are ignored while busy.
12. **What if adjustment races with deletion?** The SQL update returns zero rows instead of inserting a new car. The repository returns false and the ViewModel shows a recoverable failure.
13. **How are location requests cleaned up?** The Compose coroutine scope cancels when its component leaves composition; `finally` cancels the Google cancellation token. Requests also have a bounded timeout.
14. **How do light/dark themes remain consistent?** Semantic Material color roles and shared shapes/typography are applied globally; screen components consume those roles instead of defining separate palettes.
15. **Is the initial map center a GPS reading?** No. It is an initial viewport. Only an actual location-service result or an explicit manual choice can become a candidate.

## Verification and implementation report

See [verification results](SAVE_MY_CAR_VERIFICATION.md) for exact executed checks, review findings, remaining limitations and next steps.

Tests are in `android/app/src/test/java/com/example/spott/car/` and `android/app/src/androidTest/java/com/example/spott/car/`. `SavedCarViewModelTest` covers confirmation intent, cancellation, marker-state updates, errors and completion restoration. `SavedCarRepositoryTest` uses real Room for save/read/replacement/update/clear, reopening, draft isolation and v1 migration. `SavedCarUiTest` exercises navigation, confirmation, adjustment cancellation, clear dialog and light/dark themes with a fake external places service and real Room.

Suggested commit message: `feat: save private parked-car location and refine Spott UI`

No commit or push is part of this implementation.
