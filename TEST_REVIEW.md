# Selfie Mirror — Test Suite Review

**Date:** 2026-12-05  
**Revision reviewed:** `c0c9db2` (`dev`)  
**Scope:** `app/src/test`, `app/src/androidTest`, build configuration, README and git history  
**Purpose:** Decide whether the current tests are *good* tests, and propose concrete new or rewritten tests.

This document complements `RECOMMENDATIONS.md` (performance/resource/security review). It does not
change application code.

---

## 1. Executive summary

The suite is **not bad, but it is uneven and gives a misleading sense of safety**.

- 14 test files, **69 test methods**, all green.
- Roughly **50 tests exercise genuine production behaviour** (mostly pure geometry, planning and
  serialization logic).
- Roughly **18 tests are low-value or misleading**: tautologies (`assertEquals(1000, MAX_LOGS)`),
  tests that re-implement production logic instead of calling it, tests with no assertions, and
  tests that only exercise the `database == null` early-return path.
- At least one test is **stale and contradicts production**: `testPollingBackoffSequence` expects a
  30 s cap while `PrintQueueManager` now caps at 3 s.
- Several tests were added in the same commit as a fix but **do not exercise the fix** (error-log
  pruning, Room indices, camera-resolution caching, `SENT` recovery).
- **Huge areas have no tests at all:** capture/save/EXIF pipeline, `PrintQueueManager` print flow,
  `PrintQueueRepository` with a real/fake database, DataStore, all Compose UI, navigation.
- `app/src/androidTest` is **empty** even though Compose UI Test, Espresso and AndroidJUnit are
  declared.
- There is **no CI**, no coverage tool, no Robolectric, no `kotlinx-coroutines-test`, no Room
  testing, and no mocking/faking library.

**Verdict:** keep the good pure-logic tests, delete or rewrite the fake ones, then invest in
repository/queue/DB tests and a small number of high-value UI tests. The single highest-value
change is to stop testing *copies of the logic* and start testing *the production functions*.

---

## 2. What the project is (from README)

Selfie Mirror is a kiosk-style Android tablet app that:

1. shows a cover image;
2. runs a countdown;
3. captures a photo with CameraX;
4. optionally applies a decoration/border;
5. saves the JPEG to a user-selected destination (SAF or MediaStore);
6. optionally queues and prints the photo using one of three built-in A4 templates.

The README TODO list also mentions future/partially-implemented features: front camera support,
configurable tap count / password for the config screen, localisation (English/Portuguese),
automatic return to the welcome screen, and metadata on saved files. None of these have tests.

---

## 3. How the tests run today

Command (from README):

```sh
JAVA_HOME=/opt/android-studio/jbr ./gradlew testDebugUnitTest --console=plain
```

Result at `c0c9db2`:

```
BUILD SUCCESSFUL in 51s
69 tests, 0 failures, 0 errors, 0 skipped
```

Per-file result:

| Test file | Tests | Verdict |
|---|---:|---|
| `AppConfigTest` | 2 | Mixed: 1 useful default check, 1 tautological enum-name check |
| `CameraResolutionHelperTest` | 7 | **Good** pure-logic tests; some edge cases missing |
| `ConfigSessionStateTest` | 4 | Adequate basics; important fallback/saved-state cases missing |
| `CameraExecutorTest` | 1 | Real but thin: checks thread name only |
| `CameraResolutionRepositoryTest` | 2 | **Weak**: only null cache + clear; does not test caching or IO |
| `AppDatabaseMigrationTest` | 2 | **Declaration-only**: asserts version numbers, not migration behaviour |
| `ErrorLoggerTest` | 2 | **Weak**: constant + no-crash; does not test pruning or logging |
| `ImageGeometryHelperTest` | 11 | **Good**; edge cases and one weak assertion |
| `ImageFitTest` | 6 | **Good**; invalid inputs and canvas drawing untested |
| `PrinterInfoHelperTest` | 3 | Thin: only three `formatPrinterName` cases |
| `PrintQueueTest` | 24 | **Mixed**: strong planner/snapshot tests, several fake/no-assert tests |
| `TemplateRendererTest` | 1 | **Weak/duplicate**: slot counts, no rendering |
| `TemplateTest` | 3 | **Good** geometry; missing template invariants |
| `AppIconsTest` | 1 | Low value: count + viewport only |
| **Total** | **69** | |

Test-to-production ratio: **1,064 test lines vs 9,122 main lines (~12%)**, but the ratio is
misleading because most production lines are UI and the tested lines are concentrated in a few
pure helpers.

---

## 4. What the current suite does well

These are worth keeping and extending:

1. **`PagePlanner` tests are real behaviour tests.** They cover filling a page, spilling into a
   new page, switching templates without mixing them, and reflowing slots after deletion
   (`PrintQueueTest.kt:51-165`, `PagePlanner.kt:16-117`).
2. **Geometry tests are concrete and non-trivial.** `ImageGeometryHelperTest` and `ImageFitTest`
   verify crop/fit/rotation maths with explicit expected values, including portrait/landscape and
   auto-rotate cases.
3. **`CameraResolutionHelperTest` covers parsing, aspect detection, native filtering and size
   estimation** with both happy and invalid inputs.
4. **Template geometry tests** verify the 2 mm gaps and edge-touching slots
   (`TemplateTest.kt:22-72`), which is exactly the kind of domain rule that should be tested.
5. **Snapshot round-trip tests** check serialization, custom DPI, default DPI fallback, unknown
   top-level fields, unknown slot fields, and lazy caching (`PrintQueueTest.kt:167-261`). The
   unknown-field rejection is a thoughtful compatibility guarantee.
6. **`CameraExecutorTest`** does verify that work runs on the named single camera thread, which is
   the actual contract of that object.
7. **`ConfigSessionStateTest`** checks the basic "dirty state" behaviour, including reverting a
   value back to its original.
8. The suite is fast, deterministic enough to run locally, and uses plain JUnit with no brittle
   mocking framework.

---

## 5. Findings

### F1 — High: Several tests never call the production code they claim to test

These tests re-implement logic inside the test body, so they pass even if production changes:

| Test | What it actually does | Production logic it should cover |
|---|---|---|
| `PrintQueueTest.testSentPrintedAndCanceledPagesSelectionAndSelectAllBehavior` (`:263-288`) | Builds a list and filters it with predicates copied into the test | `QueueManagementScreen.kt:139-143` (select-all = READY only) and `:532-537` (individual selectable statuses) |
| `PrintQueueTest.testBitmapCacheKeyGeneration` (`:290-297`) | Builds `"${uri}_${w}x${h}"` and asserts the literal | `PrintQueueManager.kt:358` (`decodeBitmapFromUri` cache key) |
| `PrintQueueTest.testPollingBackoffSequence` (`:326-338`) | Re-runs a local `delayMs * 2` loop | `PrintQueueManager.kt:283-311` print-job polling |
| `PrintQueueTest.testSupervisorJobPreventsScopeCancellationOnFailure` (`:316-324`) | Tests `kotlinx.coroutines` `SupervisorJob` itself | No app code at all |

**Impact:** false confidence. A regression in any of these behaviours would not fail the suite.

**Recommendation:** delete the library-behaviour test; extract the other three behaviours into
small testable production functions (see §7.5) and test those, or test them through a fake
repository/UI test.

---

### F2 — High: A test encodes an obsolete backoff policy

`PrintQueueTest.testPollingBackoffSequence` expects:

```text
1000, 2000, 4000, 8000, 16000, 30000, 30000
```

But production currently does (`PrintQueueManager.kt:309`):

```kotlin
delayMs = (delayMs * 2).coerceAtMost(3000L)
```

Commit `617d9f3` introduced a 30 s cap and added this test; commit `419b569` later changed the
production cap to 3 s **without updating the test**. The test still passes because it duplicates
the old arithmetic instead of invoking production.

**Impact:** the suite actively documents the wrong behaviour. This is the clearest example of why
"copy the formula into the test" is dangerous.

**Recommendation:** extract the polling policy into a pure class/object and assert its real
values. Add a comment/commit link explaining the 3 s cap if it is intentional.

---

### F3 — High: Tests added with fixes do not exercise the fix

Git history shows a repeated pattern: a fix lands together with a test that only touches a
surface-level fact.

| Fix commit | Added test | What is missing |
|---|---|---|
| `f327523` "limit number of error logs" | `ErrorLoggerTest` asserts `MAX_LOGS == 1000` and calls `log/prune` without assertion | Does not verify that pruning keeps only the newest N rows, or that insert stores the right fields |
| `9354be2` "handle db errors when logging" | `testLoggingUninitializedDoesNotCrash` | Does not verify that a failing DAO call does not cancel the scope / future logs |
| `419b569` "use index in db" | `AppDatabaseMigrationTest` asserts `startVersion/endVersion` | Does not verify that `CREATE INDEX` ran, that the schema matches Room, or that data survives |
| `43df4fe` "move getNativeSizes out of the main thread" | `CameraResolutionRepositoryTest` checks null cache and `clearCache` | Does not verify caching after load, IO dispatch, or max-resolution fallback |
| `1eb757b` "move status update in print job" | `testResetInFlightPagesHandlesNullDatabaseGracefully`, `testPrintQueueManagerInitWithContextRunsResetInFlightPages` | Does not exercise the `SENT` recovery path at all; repository returns early because `pageDao == null` |
| `cc80e98` "unify print queue count" | `testGetQueueCountsFlowWithNullDatabase` | Does not test the new single `GROUP BY status` mapping, especially `FAILED` + `CANCELED -> failed` |

**Impact:** the most important recent fixes are effectively untested.

**Recommendation:** for every fix, write a test that fails before the fix. See §7.3 for concrete
cases.

---

### F4 — High: Core queue/database/print-manager behaviour is untested

`PrintQueueRepository` (411 lines) is tested only through its `database == null` branches. That
means the following are completely unverified:

- `enqueuePhotos` transaction, slot filling, `sequence` allocation, page creation and the
  `INCOMPLETE -> READY` transition (`PrintQueueRepository.kt:45-112`).
- Status mapping for every `PrintPageStatus`/`PrintItemStatus` pair (`:186-211`).
- `updatePageSentJob`, `updatePagesPrinted`, `deletePages`, `clearQueue` (`:223-304`).
- `syncSentJobs` branches: completed, failed, canceled, still-active, job disappeared, legacy null
  job (`:306-354`).
- `resetInFlightPagesToReadyOrIncomplete` partial/complete logic (`:356-371`).
- `mapToDomainPage` fallback for unknown status strings (`:373-410`).
- `getQueueCountsFlow` aggregation, `catch`, `distinctUntilChanged` (`:114-137`).
- `getPagesByFilterFlow` filter routing and limit (`:139-153`).

`PrintQueueManager` (531 lines) is tested only by constructing it. Untested:

- `enqueuePhoto` blank-URI guard and active-template resolution (`:69-78`).
- `retryFailedPages` READY/INCOMPLETE decision (`:89-104`).
- `printPages` eligibility rules, `allowPartial`, invalid snapshot -> FAILED, empty items skip,
  grouping by print attributes, `MAX_BATCH_PAGES` batching, decode failure -> FAILED,
  `print()` throwing/null -> FAILED, `SENT` write after a non-null job, polling
  (`:106-327`).
- Mutex serialisation of concurrent `printPages` calls.
- `calculateInSampleSizeFromSize` sampling maths (`:450-465`).

**Impact:** this is the most complex and most failure-prone part of the app, and it has almost no
behavioural coverage.

---

### F5 — Medium: No-assertion and coroutine-leaking tests

Examples:

- `ErrorLoggerTest.testLoggingUninitializedDoesNotCrash` — no assertion. It launches work on
  `Dispatchers.IO` and returns; the test can finish before the coroutine runs. It also mutates a
  process-wide singleton (`ErrorLogger.database`).
- `PrintQueueTest.testResetInFlightPagesHandlesNullDatabaseGracefully` — no assertion; early
  return because `pageDao` is null.
- `PrintQueueTest.testSyncSentJobsHandlesNullDatabaseGracefully` — no assertion; early return.
- `PrintQueueTest.testPrintQueueManagerInitWithContextRunsResetInFlightPages` — despite the name,
  passes `context = null`; only asserts `manager != null`. The manager's `init` launches a
  coroutine (`PrintQueueManager.kt:59-63`) that can outlive the test.
- `CameraExecutorTest` uses a 2 s latch on a process-wide executor; if another test/daemon task
  occupies the thread, it can flake. It also does not verify serialisation/FIFO.

**Impact:** flakiness and tests that can never fail.

**Recommendation:** use `runTest` + `TestScope`/`StandardTestDispatcher`, assert side effects via
fakes, add `@After` reset hooks, and replace static singletons with injectable dependencies.

---

### F6 — Medium: Tautological tests inflate the suite

These assert facts guaranteed by the Kotlin compiler or by the declaration itself:

- `AppConfigTest.testEnumValues` (`:29-46`) — enum `name` strings. A rename breaks compilation,
  not runtime behaviour; enum order is irrelevant.
- `PrintQueueTest.testPrintPageStatusEnumValues` (`:19-30`) — statuses exist.
- `ErrorLoggerTest.testMaxLogsConstant` (`:8-11`) — `MAX_LOGS == 1000`.
- `AppIconsTest` (`:9-33`) — count and viewport size only; no path/rendering validation.
- `TemplateRendererTest` (`:10-24`) — slot counts and `PageSize` defaults, duplicating
  `TemplateTest`.

**Impact:** higher test count, lower signal. These should be deleted or replaced with meaningful
assertions (e.g. icon `defaultWidth/defaultHeight` and non-empty path data, renderer output).

---

### F7 — Medium: The hand-rolled JSON snapshot parser is under-tested

`PrintTemplateSnapshot` is a custom serializer + parser (`:26-290`). Current tests cover round-trip,
DPI fallback, and unknown keys. Missing:

- Escaping of `"` and `\` (only these are escaped in `escapeJson`, `:119-121`); newlines, tabs,
  control characters and Unicode are not escaped. A description containing a newline produces
  JSON that the custom parser may accept but standard parsers reject.
- Malformed JSON: truncated input, missing colon/comma, trailing content, duplicate keys, wrong
  value types, missing `id`, `slots` not a list, slot missing a field, `NaN`/`Infinity` literals.
- Slot bounds: negative/zero width/height, `left + width > 1`, `top + height > 1` (the
  `PhotoSlot` constructor enforces this, but deserialization does not test it).
- `mediaSize` vs `pageType` precedence and unknown values.
- `ColorMode.fromString` variants (`color`, `COLOR`, `grayscale`, `greyscale`, `monochrome`,
  unknown).
- Very large integers/doubles, exponent notation, Unicode `\uXXXX` escapes.
- `PrintPage.getTemplateSnapshot()` when JSON is blank (should fall back to `DefaultTemplates`).

**Impact:** snapshot compatibility is a data-integrity feature; a parser bug could mark pages
unprintable (`printPages` turns an invalid snapshot into `FAILED`).

---

### F8 — Medium: The capture/save/EXIF pipeline has no tests

All of these are private top-level functions in `CaptureScreen.kt` and are untested:

- `saveBitmapToDestination` (`:1298-1473`): SAF vs MediaStore vs pre-Q file path, JPEG quality 95,
  `fsync`, temp-file rename, cleanup on failure, `IS_PENDING` handling.
- `writeExifMetadata` / `applyExifAttributes` (`:1475-1558`): copied tags, orientation reset,
  image width/height, default datetimes.
- `checkDestinationWritable` (`:1560-1604`): content URI existence/writability, pre-Q directory
  creation.
- `decodeFor` (`:1618-1659`): sample-size calculation and stream fallbacks.
- `getDisplayRotation` (`:1606-1616`).

These are exactly the functions where regressions cause lost photos or corrupt files.

**Recommendation:** extract pure helpers (relative-path resolution, EXIF tag list, sample-size
calculation) and test them; use Robolectric/instrumentation for the actual file/MediaStore paths.

---

### F9 — Medium: UI is untested and `androidTest` is empty

- `app/src/androidTest` contains **0 files**, despite declared dependencies:
  `androidx.compose.ui.test.junit4`, `androidx.test.espresso`, `androidx.test.ext:junit`.
- No Compose UI tests for:
  - `SecretSettingsButton` (5 taps, 8 s reset, navigate) — `:24-46`.
  - `CaptureScreen` countdown/capture/print-button visibility.
  - `ConfigurationScreen` validation/save/cancel/dirty-state.
  - `QueueManagementScreen` select-all/individual selection/delete/clear/filter.
  - `ErrorHistoryScreen` list/clear.
  - `EnforceAppOrientation` mapping (`OrientationHandler.kt:20-33`).
- `showErrorToast` duration/wrapping behaviour (`ErrorToast.kt:22-78`) is untested.
- `findActivity` (`MainActivity.kt:126-133`) is untested.

**Impact:** the kiosk's user-visible behaviour is only verified manually.

---

### F10 — Medium: Missing test infrastructure and automation

`app/build.gradle.kts` only declares `testImplementation(libs.junit)`. There is:

- no `testOptions { unitTests.isIncludeAndroidResources = true }`;
- no Robolectric / `androidx.test:core`;
- no `kotlinx-coroutines-test`;
- no `androidx.room:room-testing` (or `MigrationTestHelper`);
- no Turbine, MockK/Mockito, Truth/AssertJ;
- no Kover/JaCoCo;
- no CI workflow (0 `.yml`/`.yaml` files);
- no lint/test gate.

**Impact:** the tests that *could* cover Android-dependent code are hard to write, and nothing
forces the suite to run on changes.

---

### F11 — Low: Organisation and naming

- `PrintQueueTest` is a 360-line grab bag mixing model, planner, snapshot, repository, manager and
  coroutine-library tests. Failures are hard to localise.
- Mixed naming: `testXxx` vs `xxx_doesYyy`.
- No parameterised tests for enum/status matrices.
- Hard-coded Spanish UI strings (`"Página 2 - Plantilla 3 - 3/4 fotos - Incompleta"`,
  `TemplateTest` descriptions) make tests brittle if labels change; acceptable for now, but
  consider asserting `PrintPageStatus.labelSpanish` separately.
- `ImageGeometryHelperTest.testCoverCrop_odd_sizes` (`:44-50`) asserts only
  `height <= 1001`, which is almost always true; it does not pin the actual crop.

---

### F12 — Low: Concurrency/thread-safety is not verified

- `CameraExecutor` is tested for thread name, not serialisation.
- `CameraResolutionRepository.cachedNativeSizes` is `@Volatile` but cache-hit/miss and concurrent
  callers are untested.
- `PrintQueueManager`'s `Mutex` is untested.
- `UserActionTracker` uses `AtomicReference` but has no test.

---

## 6. Coverage gaps by area

| Area | Main lines | Current coverage | Risk |
|---|---:|---|---|
| `CaptureScreen` (capture/save/EXIF) | 1,659 | 0 direct tests | **High** |
| `ConfigurationScreen` | 1,334 | only `ConfigSessionState` model | Medium |
| `QueueManagementScreen` | 790 | 0 (selection logic copied into a test) | High |
| `PrintQueueManager` | 531 | constructor smoke only | **High** |
| `PrintQueueRepository` | 411 | null-DB paths only | **High** |
| `MainActivity` / navigation | 310 | 0 | Medium |
| `PrinterInfoHelper` | 303 | 1 pure function, 3 cases | Low–Medium |
| `TemplateConfigScreen` / `PrinterConfigScreen` / `PrintingScreen` | 841 | 0 | Medium |
| `PrintTemplateSnapshot` | 291 | partial round-trip/unknown fields | **High** |
| `ErrorHistoryScreen` | 220 | 0 | Low |
| `CameraResolutionHelper` | 188 | good pure logic; Android path 0 | Medium |
| `ImageGeometryHelper` | 166 | good, edge cases missing | Low |
| `ConfigDataStore` | 134 | 0 | **High** |
| `PagePlanner` | 118 | good | Low |
| `ImageFit` / `TemplateRenderer` | 104 / 86 | geometry good; rendering 0 | Medium |
| DAOs / `AppDatabase` | ~204 | version numbers only | **High** |
| `ErrorLogger` | 50 | constant + no-crash | Medium |
| `CameraExecutor` | 22 | thread name | Low |
| `UserActionTracker` | 22 | 0 | Low |

---

## 7. Recommendations

### 7.1 Immediate cleanup (delete or rewrite)

1. **Delete** `PrintQueueTest.testSupervisorJobPreventsScopeCancellationOnFailure` — it tests the
   coroutines library, not the app.
2. **Delete** `AppConfigTest.testEnumValues` and `PrintQueueTest.testPrintPageStatusEnumValues` —
   compiler-guaranteed facts.
3. **Replace** `PrintQueueTest.testPollingBackoffSequence` with a test of an extracted
   `PrintJobPollingPolicy` (real 3 s cap and 5 min max wait).
4. **Replace** `testSentPrintedAndCanceledPagesSelectionAndSelectAllBehavior` with either:
   - unit tests of extracted `PrintPageSelection` predicates, or
   - a Compose UI test of `QueueManagementScreen`.
5. **Replace** `testBitmapCacheKeyGeneration` with a test of an extracted
   `bitmapCacheKey(uri, width, height)` function.
6. **Replace** the three null-DB smoke tests with fake-DAO tests that assert status transitions.
7. **Replace** `AppDatabaseMigrationTest` with `MigrationTestHelper` tests in `androidTest`
   (see §7.4).
8. **Rewrite** `ErrorLoggerTest` with an in-memory Room database: insert + read fields, prune to N,
   and a failing DAO that must not cancel subsequent logging.
9. **Rewrite** `CameraResolutionRepositoryTest` with an injectable resolver/fake: cache miss ->
   load -> cache hit; `getMaxResolutionCached` fallback; `clearCache`.
10. **Delete or extend** `TemplateRendererTest` and `AppIconsTest`; if kept, assert actual
    rendering/path data, not counts.

### 7.2 Test infrastructure to add

In `gradle/libs.versions.toml` + `app/build.gradle.kts`:

```kotlin
testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:<version>")
testImplementation("org.robolectric:robolectric:<version>")
testImplementation("androidx.test:core:<version>")
testImplementation("androidx.room:room-testing:<version>")
testImplementation("app.cash.turbine:turbine:<version>")
// optional, if fakes become cumbersome:
testImplementation("io.mockk:mockk:<version>")

androidTestImplementation("androidx.room:room-testing:<version>")
androidTestImplementation("androidx.test:runner:<version>")
androidTestImplementation("androidx.test:rules:<version>")
```

Add:

```kotlin
android {
    testOptions {
        unitTests.isIncludeAndroidResources = true
        // Do NOT set returnDefaultValues = true: silent Android stubs hide bugs.
    }
}
```

Also:

- Add `@After` reset hooks for `ErrorLogger`, `CameraResolutionRepository`, `CameraExecutor` (or
  make them injectable) to avoid cross-test state leaks.
- Use `runTest`/`StandardTestDispatcher` instead of `runBlocking` for new coroutine tests.
- Prefer hand-written fakes over heavy mocking; this codebase's interfaces are small.
- Add Kover (or JaCoCo) and a modest threshold for the non-UI packages.
- Add a CI workflow that runs `./gradlew testDebugUnitTest lint` on push/PR; optionally a nightly
  emulator job for `connectedDebugAndroidTest`.

### 7.3 New unit tests (priority order)

#### P0 — Core queue and persistence

**`PrintQueueRepositoryTest`** (in-memory Room + fake `ConfigDataStore`/`PrintManager`):

- `enqueuePhotos`:
  - 1 copy into 4-slot template -> one INCOMPLETE page with 1 item;
  - 4 copies -> READY page, `readyAt` set;
  - 5 copies -> 2 pages (READY + INCOMPLETE), contiguous `slotIndex`, monotonic `sequence`;
  - existing incomplete page is filled before a new page is created;
  - template version change does not reuse an old incomplete page;
  - insert failure rolls the transaction back (no orphan items/pages).
- `updatePageStatuses`: table-driven test for all `PrintPageStatus` values -> expected
  `PrintItemStatus`; `statusMessage` persisted; empty list is a no-op.
- `getQueueCountsFlow`: `READY`, `INCOMPLETE`, `PRINTED`, `FAILED`, `CANCELED` counts; total
  includes all; `FAILED + CANCELED -> failed`; empty DB -> zeroes.
- `syncSentJobs`:
  - job completed -> PRINTED + `printedAt`;
  - job failed -> FAILED + message;
  - job canceled -> CANCELED + message;
  - job still active -> remains SENT;
  - job ID no longer in `PrintManager` -> PRINTED (Android purged it);
  - legacy null job ID -> READY if full/partial, INCOMPLETE otherwise.
- `resetInFlightPages`: PRINTING full/partial -> READY; not full -> INCOMPLETE.
- `mapToDomainPage`: unknown status strings fall back safely; items sorted by `slotIndex`.
- `getPagesByFilterFlow`: each filter routes to the right DAO query and applies the limit.

**`PrintQueueManagerTest`** (fake repository + fake renderer + fake `PrintManager`/poller):

- blank URI is rejected;
- `printPages([])` -> false; ineligible statuses are skipped;
- `INCOMPLETE` is skipped unless `allowPartial`; with `allowPartial` it is marked partial;
- invalid/blank snapshot -> page FAILED, no job started;
- page with no items is skipped;
- pages grouped by media size/DPI/colour and sorted by `createdAt`, `pageNumber`, `id`;
- more than `MAX_BATCH_PAGES` pages produce multiple PDFs;
- decode failure -> FAILED with message;
- renderer throwing -> FAILED;
- `PrintManager` unavailable -> FAILED;
- `print()` returning null/throwing -> FAILED, not SENT;
- successful `print()` -> SENT only after a non-null job, job ID persisted;
- two concurrent `printPages` calls do not print the same page twice (Mutex).

**`PrintTemplateSnapshotTest`** (split out of `PrintQueueTest`):

- round-trip every field and every `MediaSize`/`ColorMode`;
- escaping: `"`, `\`, newline, tab, control char, Unicode;
- malformed/truncated/trailing JSON -> null, never crash;
- unknown top-level/slot keys -> null;
- missing `id` -> null; wrong types -> null;
- empty slots list -> valid template with 0 slots;
- out-of-range slot values -> rejected by `PhotoSlot` or parser (decide and document);
- duplicate keys -> documented behaviour;
- `mediaSize` vs `pageType` precedence;
- blank JSON in `PrintPage.getTemplateSnapshot()` falls back to `DefaultTemplates.getById`;
- caching returns the same instance.

**`DefaultTemplatesTest`**:

- IDs are unique; `ALL_TEMPLATES` is non-empty;
- `getById(unknown)` and `getById(null)` return the single-photo default;
- every slot is within `[0,1]`, has positive size, and does not overlap another slot;
- slots cover the expected page area / preserve the documented 2 mm gaps;
- default DPI/media/colour values.

**`MediaSizeTest` / `ColorModeTest` / `PhotoSlotTest`**:

- `fromString(null/blank/lowercase/enum name/label/unknown)` for both enums;
- `PhotoSlot` throws for negative/zero/overflow bounds; accepts exact 0.0 and 1.0 boundaries.

#### P1 — State, config and pure helpers

**`ConfigSessionStateTest`** (expand):

- `isSaved = true` -> `hasChanges()` false regardless of edits;
- invalid countdown/max-print strings -> `hasChanges()` compares against initial fallback, and
  `toAppConfig()` falls back to `3`/`0` (document whether that is intended);
- `pictureResolution` uses `defaultResKey` when config has no value;
- every individual field triggers dirty state;
- `wasResetToZero` semantics: remains true even if `printReq` is changed back (test current
  behaviour, then decide if it is a bug);
- `toAppConfig()` round-trips all fields.

**`ConfigDataStoreTest`** (Robolectric/temp file):

- defaults when empty;
- save/load round-trip for all fields, including null removal;
- invalid enum strings fall back to defaults;
- `incrementPrintReq` accumulates;
- active template set/get/flow;
- corrupted DataStore file -> `AppConfig()` fallback.

**`ImageGeometryHelperTest` / `ImageFitTest`** (extend):

- zero/negative dimensions and non-positive aspect return empty/zero safely;
- `FILL` with invalid `screenAspect`;
- portrait frame into landscape target and vice versa;
- exact crop for odd sizes (replace the weak `height <= 1001` assertion);
- `formatAspectRatio` fallback for large coprime sizes and negative inputs;
- `ImageFit`: square image, `autoRotate = false`, exact-fit, rounding invariants
  (`scaled <= slot`, aspect preserved);
- Robolectric test for `drawFittedBitmap`: white background, correct slot placement, null/recycled
  photos skipped, rotation applied.

**`CameraResolutionHelperTest`** (extend):

- empty list, single size, all-landscape inputs, duplicate sizes;
- native-aspect tolerance boundary (just inside/outside 2%);
- `is9To16`/`is3To4` tolerance boundary (just inside/outside 0.05);
- `parseResolution` with whitespace, `+` sign, negative, extra separators, leading zeros;
- `estimateFileSize` custom `bytesPerPixel`.

**`PrinterInfoHelperTest`** (extend):

- single `#` separator;
- `#d#` followed by `/`;
- leading/trailing `?`, space, `:`, tab, newline trimming;
- blank input falls back to raw ID;
- multiple separators.

**`ErrorLoggerTest`** (rewrite with Room):

- `log` inserts `timestamp`, `buildCommit`, `lastAction`, `currentScreen`, `errorMessage`;
- `prune(N)` keeps the newest N and deletes older rows;
- `init` prunes on startup;
- a DAO exception does not cancel the scope; a subsequent log still inserts;
- concurrent logs do not lose rows.

**`UserActionTrackerTest`**:

- defaults are `"Unknown"`/`"None"`;
- updates are visible immediately;
- concurrent updates are safe (smoke).

**`CameraExecutorTest`** (extend):

- two tasks run serially (no overlapping counters);
- FIFO order;
- thread name is `selfie-camera-executor`;
- task exceptions do not kill the executor for later tasks.

**`findActivityTest`** (Robolectric):

- unwraps `ContextWrapper` chains;
- returns null when no `Activity` is present.

#### P2 — Non-functional

- **Sampling maths**: extract `calculateInSampleSizeFromSize` and property-test
  `sampledWidth >= reqWidth`, `sampledHeight >= reqHeight`, and no unnecessary extra halving.
- **Concurrency**: parallel `PrintQueueManager.printPages` and parallel
  `CameraResolutionRepository.getNativeSizes` calls.
- **Fuzz/property**: random strings into `PrintTemplateSnapshot.deserialize` never throw; valid
  serialize/deserialize round-trip preserves fields.
- **Performance guard**: a large queue (e.g. 500 pages) maps/filters within a sane time budget
  (optional, non-gating).

### 7.4 New instrumentation / UI tests (`app/src/androidTest`)

Create the missing source set and add:

1. **`AppDatabaseMigrationTest`** with `MigrationTestHelper`:
   - create v8, insert pages/items, migrate to v11, assert data preserved and `printer_configs`
     / `print_templates` dropped;
   - create v9, migrate to v10, assert the three indices exist
     (`index_print_items_pageId`, `index_print_pages_status`,
     `index_print_pages_templateId_templateVersion_status`);
   - assert the final schema matches Room's generated schema.
   - Note: `fallbackToDestructiveMigration` (`AppDatabase.kt:66`) can mask a broken migration in
     production; the migration test is the only guard.
2. **`QueueManagementScreenTest`** (Compose):
   - "select all" selects READY only;
   - individual selection rules (READY/FAILED/CANCELED/SENT/PRINTED/INCOMPLETE-with-items);
   - long-press requirement for SENT/PRINTED/CANCELED/INCOMPLETE;
   - delete/clear/clear-printed dialogs and empty states;
   - filter tabs.
3. **`SecretSettingsButtonTest`** (Compose + test clock):
   - 4 taps do nothing; 5th navigates;
   - timeout resets the counter;
   - counter resets after navigation.
4. **`ConfigurationScreenTest`** (Compose):
   - dirty-state indicator, save/cancel, invalid countdown/max-print handling;
   - destination path display;
   - future password/tap-count settings (when implemented).
5. **`CaptureScreenTest`** (Compose/Robolectric):
   - countdown display and print-button visibility from config;
   - splash until image ready;
   - error toast shown on failed save (inject a failing saver).
6. **`OrientationHandlerTest`**:
   - PORTRAIT/LANDSCAPE/AUTO map to the correct `ActivityInfo` constants and are applied on
     resume.
7. **`TemplateRendererTest`** (Robolectric/golden):
   - white A4 page, slots at expected pixel coordinates, null slots remain white, rotation is
     applied, 2 mm gaps preserved, no cropping.
8. **`ErrorHistoryScreenTest`**:
   - list order (newest first), clear action, empty state, long messages wrap.

### 7.5 Refactors that make the above tests possible

Small, low-risk extractions:

| Current location | Extract to | Why |
|---|---|---|
| `PrintQueueManager.kt:283-311` | `PrintJobPollingPolicy` (`initialDelayMs`, `maxDelayMs`, `maxWaitMs`, `nextDelay`) | Test real backoff without sleeping |
| `PrintQueueManager.kt:358` | `bitmapCacheKey(uri, width, height)` | Test key format |
| `PrintQueueManager.kt:450-465` | `BitmapSampling.calculateInSampleSize(...)` | Pure, memory-critical |
| `QueueManagementScreen.kt:139-143, 532-537` | `PrintPageSelection` predicates | Test selection without Compose |
| `CaptureScreen.kt:1362-1370` | `destinationRelativePath(destinationPath)` | Pure, testable |
| `CaptureScreen.kt:1506-1558` | `ExifTagCopier` / tag list | Test tag copying |
| `CaptureScreen.kt:1618-1659` | `ImageDecoding.decodeSampled(...)` | Test sampling/stream fallback |
| `ErrorLogger` singleton | `ErrorLogRepository` interface injected into `ErrorLogger` | Test DB errors/pruning |
| `PrintQueueManager` | inject a `PrintJobPoller`/`PrintManager` facade | Test print flow |
| `ConfigDataStore` | accept `DataStore<Preferences>` | Test with temp/in-memory store |
| `CameraResolutionRepository` | inject a `NativeSizeProvider` | Test cache/IO without CameraManager |

Use `internal` + `@VisibleForTesting` for pure helpers, and keep them in the same package so tests
can reach them.

### 7.6 CI and coverage

Add `.github/workflows/tests.yml` (or the equivalent CI) with:

```yaml
- run: ./gradlew testDebugUnitTest lint --console=plain
```

Optionally:

- a nightly `connectedDebugAndroidTest` job on an emulator;
- Kover XML/HTML reports uploaded as artifacts;
- a threshold (e.g. 60% line coverage for `data/`, `printing/model/`, `printing/queue/`,
  `printing/template/`, excluding Compose UI).

Do not gate on coverage for UI until UI tests exist; gate on the pure/core packages first.

---

## 8. Suggested target test layout

```text
app/src/test/java/ar/mimbi/selfie/
├── data/
│   ├── AppConfigTest.kt
│   ├── CameraExecutorTest.kt
│   ├── CameraResolutionHelperTest.kt
│   ├── CameraResolutionRepositoryTest.kt
│   ├── ConfigDataStoreTest.kt
│   ├── ConfigSessionStateTest.kt
│   ├── ErrorLoggerTest.kt
│   ├── ImageGeometryHelperTest.kt
│   ├── UserActionTrackerTest.kt
│   └── db/
│       └── (no migration tests here; see androidTest)
├── printing/
│   ├── model/
│   │   ├── DefaultTemplatesTest.kt
│   │   ├── MediaSizeTest.kt
│   │   ├── ColorModeTest.kt
│   │   ├── PhotoSlotTest.kt
│   │   └── PrintTemplateSnapshotTest.kt
│   ├── queue/
│   │   ├── PagePlannerTest.kt
│   │   ├── PrintQueueRepositoryTest.kt
│   │   ├── PrintQueueManagerTest.kt
│   │   └── PrintJobPollingPolicyTest.kt
│   ├── template/
│   │   ├── ImageFitTest.kt
│   │   └── TemplateRendererTest.kt   (Robolectric)
│   └── printer/
│       └── PrinterInfoHelperTest.kt
└── ui/
    ├── icons/AppIconsTest.kt
    └── ... (pure UI logic only)

app/src/androidTest/java/ar/mimbi/selfie/
├── data/db/AppDatabaseMigrationTest.kt
├── printing/template/TemplateRendererTest.kt
└── ui/
    ├── QueueManagementScreenTest.kt
    ├── SecretSettingsButtonTest.kt
    ├── ConfigurationScreenTest.kt
    ├── CaptureScreenTest.kt
    └── OrientationHandlerTest.kt
```

Split `PrintQueueTest` into `PagePlannerTest`, `PrintTemplateSnapshotTest`,
`PrintQueueRepositoryTest` and `PrintQueueManagerTest`. Keep `PrintQueueTest` only if a shared
fixture is useful.

---

## 9. Priority roadmap

### Short term (1–2 days)

- Delete the fake/tautological tests listed in §7.1 (items 1, 2 and 10).
- Fix the stale backoff test by extracting `PrintJobPollingPolicy`.
- Rewrite `ErrorLoggerTest` and `CameraResolutionRepositoryTest` with real dependencies.
- Add `PrintTemplateSnapshotTest` escaping/malformed cases.
- Add `DefaultTemplatesTest` invariants and `PhotoSlotTest`.
- Add `testOptions` and the coroutines-test/Robolectric/Room-testing dependencies.

### Medium term (1 week)

- Build `PrintQueueRepositoryTest` with in-memory Room (enqueue, status mapping, counts, sync,
  reset).
- Build `PrintQueueManagerTest` with fakes (eligibility, grouping, batching, failures, SENT
  timing).
- Move migrations to `MigrationTestHelper` in `androidTest`.
- Add `ConfigDataStoreTest` and expanded `ConfigSessionStateTest`.
- Extract the pure helpers in §7.5.
- Add the first Compose tests (`QueueManagementScreen`, `SecretSettingsButton`).

### Long term (ongoing)

- Cover the capture/save/EXIF pipeline with Robolectric/instrumentation and fakes.
- Add renderer golden tests.
- Add CI, coverage reporting and a lint gate.
- Add property/fuzz tests for the JSON parser and geometry.
- Keep every bug fix paired with a regression test that fails before the fix.

---

## Appendix A — Current test inventory (verdict per test)

| Test | Verdict | Note |
|---|---|---|
| `AppConfigTest.testAppConfigDefaultValues` | Good | Pins defaults; brittle to intentional changes |
| `AppConfigTest.testEnumValues` | **Delete** | Tautology |
| `CameraResolutionHelperTest` (7) | Good | Add edge/tolerance cases |
| `ConfigSessionStateTest` (4) | Adequate | Add saved/invalid/fallback cases |
| `CameraExecutorTest` | Thin | Add serialisation/FIFO |
| `CameraResolutionRepositoryTest` (2) | **Rewrite** | Only null cache/clear |
| `AppDatabaseMigrationTest` (2) | **Replace** | Version numbers only |
| `ErrorLoggerTest` (2) | **Rewrite** | Constant + no-crash |
| `ImageGeometryHelperTest` (11) | Good | Fix weak odd-size assertion; add invalid inputs |
| `ImageFitTest` (6) | Good | Add invalid inputs and `drawFittedBitmap` |
| `PrinterInfoHelperTest` (3) | Thin | Add separators/trim/blank |
| `PrintQueueTest` (24) | **Split/clean** | 8–10 low-value tests inside |
| `TemplateRendererTest` | **Rewrite** | No rendering tested |
| `TemplateTest` (3) | Good | Add invariants |
| `AppIconsTest` | Low | Add path/default-size checks or drop |

## Appendix B — Evidence

- Test run: `BUILD SUCCESSFUL in 51s`, 69 tests, 0 failures/errors/skips.
- `app/src/androidTest`: 0 files.
- `app/src/test`: 14 files, 1,064 lines.
- `app/src/main`: 9,122 Kotlin lines.
- CI workflows: 0.
- Test dependencies: only `junit` for unit tests.
- Backoff mismatch: `PrintQueueManager.kt:309` (`coerceAtMost(3000L)`) vs
  `PrintQueueTest.kt:329` (`30000L`).
- Selection duplication: `QueueManagementScreen.kt:139-143, 532-537` vs
  `PrintQueueTest.kt:274-287`.
- Cache-key duplication: `PrintQueueManager.kt:358` vs `PrintQueueTest.kt:295-296`.
- Migration declaration-only: `AppDatabase.kt:41-55` vs `AppDatabaseMigrationTest.kt:8-18`.
- Prune implementation: `ErrorLogger.kt:23-31` vs `ErrorLoggerTest.kt:8-18`.
- `SENT` recovery implementation: `PrintQueueRepository.kt:306-371` vs the null-DB tests at
  `PrintQueueTest.kt:299-314`.
