# Tasks: Async Capture Queue

**Input**: Design documents from `/specs/003-async-capture-queue/`
**Prerequisites**: plan.md, spec.md, data-model.md, contracts/, research.md, quickstart.md

**Tests**: Not explicitly requested in the feature spec. Test tasks omitted.

**Organization**: Tasks are grouped by user story to enable independent implementation and testing.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies)
- **[Story]**: Which user story this task belongs to (e.g., US1, US2)
- Include exact file paths in descriptions

---

## Phase 1: Setup

**Purpose**: Project initialization — no code changes, just preparation

- [ ] T001 Create `captures/` directory helper and nearest-meal heuristic utility in `app/src/main/java/dev/nutting/snacktrack/util/CaptureUtils.kt` — `nearestMeal(): Meal` function (before 11→BREAKFAST, 11–14→LUNCH, 14–17→SNACK, after 17→DINNER) and `capturesDir(context): File` helper that returns `getExternalFilesDir("captures")`

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: Data layer changes that ALL user stories depend on. No user story work can begin until this phase is complete.

**⚠️ CRITICAL**: These tasks modify the Room database schema and DAO — all UI/domain work depends on them.

- [ ] T002 Extend `FoodEntryEntity` with 5 new fields in `app/src/main/java/dev/nutting/snacktrack/data/local/entity/FoodEntryEntity.kt` — add `imagePath: String? = null`, `extractionState: String? = null`, `extractionError: String? = null`, `extractionProvider: String? = null`, `extractionAttempts: Int = 0`. Add `@ColumnInfo` annotations with defaults. Add index on `extractionState`.
- [ ] T003 Add Room migration (1 → 2) in `app/src/main/java/dev/nutting/snacktrack/data/local/SnackTrackDatabase.kt` — bump version to 2, add `MIGRATION_1_2` with ALTER TABLE ADD COLUMN for all 5 new columns plus CREATE INDEX on extractionState. Wire migration into `Room.databaseBuilder().addMigrations()`.
- [ ] T004 Add new DAO queries to `app/src/main/java/dev/nutting/snacktrack/data/local/dao/FoodEntryDao.kt` — add `getQueuedEntries(): Flow<List<FoodEntryEntity>>`, `getExtractingCount(): Int`, `resetStuckExtractions()`, `enrichEntry(...)`, `failEntry(...)`, `markExtracting(...)`, `requeueEntry(...)` per data-model.md.
- [ ] T005 Create `ExtractionProcessor` in `app/src/main/java/dev/nutting/snacktrack/domain/ExtractionProcessor.kt` — application-scoped coroutine processor per contracts/extraction-processor.md. Constructor takes `FoodEntryDao`, `nutritionExtractorFactory: (ProviderType) -> NutritionExtractor`, `capturesDir: File`, `defaultProvider: () -> ProviderType`. Exposes `currentEntryId: StateFlow<Long?>`, `start(scope)`, `cancelCurrent()`. On start: reset stuck extractions, then collect queued entries and process them (read image → extract → enrich or fail). Enforce sequential processing for LOCAL/OCR_LLM providers.
- [ ] T006 Wire `ExtractionProcessor` into `AppContainer` and start it in `app/src/main/java/dev/nutting/snacktrack/SnackTrackApp.kt` — construct `ExtractionProcessor` with DAO, extractor factory, captures dir, and default provider lambda. Call `extractionProcessor.start(applicationScope)` in `onCreate()`. Create an application-level `CoroutineScope(SupervisorJob() + Dispatchers.Default)`.

**Checkpoint**: Data layer complete. Entries can be created with extraction state, processor runs in background. `./gradlew assembleDebug` must succeed.

---

## Phase 3: User Story 1 — Rapid Multi-Item Capture (Priority: P1) 🎯 MVP

**Goal**: Users can take multiple photos in rapid succession. Each photo durably creates a food log entry. Entries appear in the daily summary with extraction state indicators.

**Independent Test**: Open camera, take 3+ photos, go back. Verify each appears in daily summary and progresses through Queued → Extracting → Enriched.

### Implementation for User Story 1

- [ ] T007 [US1] Simplify `CaptureViewModel` in `app/src/main/java/dev/nutting/snacktrack/ui/capture/CaptureViewModel.kt` — replace current extraction-based UiState with `CaptureUiState(selectedDate, selectedMeal, captureCount, lastCaptureTimestamp, errorMessage)`. Remove all extraction/model-loading/progress logic. Add `setDate(LocalDate)`, `setMeal(Meal)`. Rewrite `onImageCaptured(uri)` to: save JPEG to capturesDir, insert FoodEntryEntity with imagePath + extractionState=QUEUED + selected day/meal + source=LABEL_SCAN + zero macros, increment captureCount. Constructor deps: `FoodEntryDao`, `capturesDir: File`.
- [ ] T008 [US1] Update `CaptureScreen` in `app/src/main/java/dev/nutting/snacktrack/ui/capture/CaptureScreen.kt` — add day/meal selector overlay at top of camera preview: date chip (default today, tap opens picker with today/yesterday/2-days-ago), meal chip (default nearest meal, tap opens dropdown with BREAKFAST/LUNCH/DINNER/SNACK). Remove extraction progress UI, processing spinner, and review-screen navigation. Add capture count badge and haptic feedback on shutter. Keep CameraX viewfinder and shutter button.
- [ ] T009 [US1] Update `DailySummaryScreen` entry rows in `app/src/main/java/dev/nutting/snacktrack/ui/dailysummary/DailySummaryScreen.kt` — modify `EntryRow` composable to handle `extractionState`: null → existing behavior; QUEUED → show image thumbnail + "Waiting..." + subtle spinner; EXTRACTING → show thumbnail + "Extracting..." + progress indicator; ENRICHED → normal entry row with macros + thumbnail; FAILED → thumbnail + error text + red indicator. Add small image thumbnail to left of entry row when `imagePath != null`. Use M3 `AssistChip` or `Badge` for state indicators. Ensure 48dp touch targets and contentDescription on all new elements.
- [ ] T010 [US1] Update navigation in `app/src/main/java/dev/nutting/snacktrack/ui/navigation/SnackTrackNavigation.kt` — update CaptureScreen construction to use simplified CaptureViewModel (FoodEntryDao + capturesDir only). Remove navigation from CaptureScreen to ReviewScreen (no longer needed from capture flow). CaptureScreen back button returns to DailySummary.

**Checkpoint**: MVP complete. Users can rapid-capture photos, entries appear in daily summary, extraction runs in background. `./gradlew assembleDebug` must succeed. Deploy and test per quickstart.md "Rapid Capture" test.

---

## Phase 4: User Story 2 — Retry Failed Extraction (Priority: P1)

**Goal**: Users can retry failed extractions with optional provider switching.

**Independent Test**: Photograph something that isn't a nutrition label, wait for failure, tap retry with a different provider, verify it reprocesses.

### Implementation for User Story 2

- [ ] T011 [US2] Add retry and provider dropdown UI to `DailySummaryScreen` in `app/src/main/java/dev/nutting/snacktrack/ui/dailysummary/DailySummaryScreen.kt` — for FAILED entries: show "Retry" button. On tap, show provider `DropdownMenu` listing available providers (Remote Server always; On-Device Model and OCR+On-Device only if local model is downloaded). Default selection is the entry's `extractionProvider` or global default. On provider selected: call `viewModel.retryEntry(entryId, provider)`.
- [ ] T012 [US2] Add `retryEntry` action to `DailySummaryViewModel` in `app/src/main/java/dev/nutting/snacktrack/ui/dailysummary/DailySummaryViewModel.kt` — `fun retryEntry(entryId: Long, provider: ProviderType)` calls `foodEntryDao.requeueEntry(id, provider.name, System.currentTimeMillis())`. The ExtractionProcessor will pick up the re-queued entry automatically.

**Checkpoint**: Failed entries can be retried with provider switching. Deploy and test per quickstart.md "Retry Failed" test.

---

## Phase 5: User Story 5 — Edit Extracted Items (Priority: P1)

**Goal**: Users can edit enriched entries via the existing review screen.

**Independent Test**: Successfully extract an entry, tap Edit, change a macro value, save, verify it updates.

### Implementation for User Story 5

- [ ] T013 [US5] Update `ReviewViewModel` to accept entry ID in `app/src/main/java/dev/nutting/snacktrack/ui/review/ReviewViewModel.kt` — add constructor parameter `entryId: Long?`. When entryId is provided, load `FoodEntryEntity` from Room via `foodEntryDao.getEntryById(entryId)` and prefill all form fields (productName, servingSize, calories, protein, carbs, fat, date, meal). On save: call `foodEntryDao.updateEntry()` instead of `insertEntry()` when editing an existing entry.
- [ ] T014 [US5] Add "Edit" action button on enriched entries in `app/src/main/java/dev/nutting/snacktrack/ui/dailysummary/DailySummaryScreen.kt` — for ENRICHED entries: show "Edit" button (M3 `TextButton` or `IconButton` with edit icon). On tap: navigate to ReviewScreen with `entryId` parameter.
- [ ] T015 [US5] Update navigation for Edit flow in `app/src/main/java/dev/nutting/snacktrack/ui/navigation/SnackTrackNavigation.kt` — add route parameter `entryId: Long?` to ReviewScreen route. When navigating from daily summary Edit action, pass the entry ID. Update ReviewScreen composable to construct ReviewViewModel with entryId. Ensure ReviewScreen shows captured image when entry has imagePath.

**Checkpoint**: Enriched entries can be edited via review screen. Deploy and test per quickstart.md "Edit" test.

---

## Phase 6: User Story 3 — Reprocess Successful Items (Priority: P2)

**Goal**: Users can reprocess enriched entries with optional provider switching. Previous macros remain visible during reprocessing.

**Independent Test**: Successfully extract an entry, tap Reprocess, select a different provider, verify previous macros stay visible, verify new macros replace them on completion.

### Implementation for User Story 3

- [ ] T016 [US3] Add "Reprocess" button and provider dropdown on enriched entries in `app/src/main/java/dev/nutting/snacktrack/ui/dailysummary/DailySummaryScreen.kt` — for ENRICHED entries: show "Reprocess" button alongside Edit. On tap, show provider dropdown (same component as retry dropdown from T011). On provider selected: call `viewModel.reprocessEntry(entryId, provider)`. For entries in EXTRACTING state that still have macros (reprocessing): show previous macros with a "Reprocessing..." overlay indicator.
- [ ] T017 [US3] Add `reprocessEntry` action to `DailySummaryViewModel` in `app/src/main/java/dev/nutting/snacktrack/ui/dailysummary/DailySummaryViewModel.kt` — `fun reprocessEntry(entryId: Long, provider: ProviderType)` calls `foodEntryDao.requeueEntry(id, provider.name, System.currentTimeMillis())`. Same as retry — the ExtractionProcessor handles it identically.

**Checkpoint**: Enriched entries can be reprocessed. Previous macros remain visible during reprocessing. Deploy and test per quickstart.md "Reprocess" test.

---

## Phase 7: User Story 4 — View and Manage Captured Image (Priority: P2)

**Goal**: Users can view the full captured image for any entry and delete entries (with image cleanup).

**Independent Test**: Capture a photo, tap on the entry to view the full image. Delete an entry and verify the image file is also removed.

### Implementation for User Story 4

- [ ] T018 [US4] Add image viewer to `app/src/main/java/dev/nutting/snacktrack/ui/dailysummary/DailySummaryScreen.kt` — tapping on an entry's image thumbnail (or the entry row itself for entries with images) opens a full-screen image dialog/bottom sheet showing the captured photo loaded from `capturesDir/imagePath`. Use `AsyncImage` (Coil) or `BitmapFactory` to load from file path. Add dismiss action.
- [ ] T019 [US4] Add delete action with image cleanup to `DailySummaryViewModel` in `app/src/main/java/dev/nutting/snacktrack/ui/dailysummary/DailySummaryViewModel.kt` — update or add `fun deleteEntry(entryId: Long)` that: (1) loads entry to get imagePath, (2) if extractionState == EXTRACTING, calls `extractionProcessor.cancelCurrent()`, (3) deletes image file from `capturesDir` if imagePath is not null, (4) calls `foodEntryDao.deleteEntry(entryId)`. Add confirmation dialog in DailySummaryScreen before delete.
- [ ] T020 [US4] Wire `ExtractionProcessor` into `DailySummaryViewModel` in `app/src/main/java/dev/nutting/snacktrack/ui/dailysummary/DailySummaryViewModel.kt` — add `ExtractionProcessor` as constructor dependency so `deleteEntry` can call `cancelCurrent()`. Update ViewModel construction in SnackTrackNavigation.kt to pass `extractionProcessor`.

**Checkpoint**: Full image viewing and entry deletion with image cleanup work. Deploy and test per quickstart.md "View Image" and delete tests.

---

## Phase 8: Polish & Cross-Cutting Concerns

**Purpose**: Recovery, accessibility, and cleanup

- [ ] T021 Implement app-launch recovery in `app/src/main/java/dev/nutting/snacktrack/SnackTrackApp.kt` — `ExtractionProcessor.start()` already calls `resetStuckExtractions()`. Verify this works by testing the app-kill scenario from quickstart.md. Ensure `applicationScope` uses `SupervisorJob` so individual extraction failures don't cancel the scope.
- [ ] T022 [P] Accessibility pass on all new UI elements — verify all image thumbnails have `contentDescription` ("Captured nutrition label"), all status indicators have `contentDescription` ("Extraction queued"/"Extracting"/"Extraction failed: {error}"), all action buttons meet 48dp minimum touch targets, day/meal selector chips are keyboard/TalkBack navigable. Files: `CaptureScreen.kt`, `DailySummaryScreen.kt`.
- [ ] T023 [P] Clean up unused code from old capture flow — remove extraction progress UI state fields, model-loading logic, inference phase display, and review-screen navigation from `CaptureViewModel.kt` and `CaptureScreen.kt` that are no longer used after simplification in T007/T008. Remove unused constructor parameters from navigation wiring. Ensure `./gradlew assembleDebug` and `./gradlew lintDebug` pass with zero errors.
- [ ] T024 Run full quickstart.md validation — execute all 6 manual test scenarios from `specs/003-async-capture-queue/quickstart.md` on a device: Rapid Capture, Retry Failed, Reprocess, Edit, App Kill Recovery, Day/Meal Selection.

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: No dependencies — can start immediately
- **Foundational (Phase 2)**: Depends on Phase 1 (T001). BLOCKS all user stories.
- **User Stories (Phases 3–7)**: All depend on Phase 2 completion
  - US1 (Phase 3): Core MVP, no story dependencies
  - US2 (Phase 4): Depends on US1 (needs FAILED entries to exist in UI)
  - US5 (Phase 5): Depends on US1 (needs ENRICHED entries to exist in UI)
  - US3 (Phase 6): Depends on US2 (reuses provider dropdown) and US5 (needs edit pattern)
  - US4 (Phase 7): Depends on US1 (needs entries with images in UI)
- **Polish (Phase 8)**: Depends on all story phases being complete

### User Story Dependencies

- **US1 (P1)**: Foundation only — MVP target
- **US2 (P1)**: Requires US1 (FAILED state entries visible in daily summary)
- **US5 (P1)**: Requires US1 (ENRICHED entries visible in daily summary)
- **US3 (P2)**: Requires US2 (reuses provider dropdown component) + US5 (reuses edit concept)
- **US4 (P2)**: Requires US1 (entries with images exist)

### Within Each User Story

- Data layer tasks before domain tasks
- Domain tasks before UI tasks
- ViewModel actions before screen composables
- Navigation changes last

### Parallel Opportunities

- T002, T003, T004 can be partially parallelized (entity, migration, DAO are related but in different files)
- T011 and T012 can run in parallel (screen vs viewmodel)
- T016 and T017 can run in parallel (screen vs viewmodel)
- T018, T019, T020 within US4 are sequential (depend on each other)
- T022 and T023 in Polish phase can run in parallel

---

## Parallel Example: User Story 2

```
# These two tasks modify different files and can run in parallel:
Task T011: Retry UI + provider dropdown in DailySummaryScreen.kt
Task T012: retryEntry action in DailySummaryViewModel.kt
```

---

## Implementation Strategy

### MVP First (User Story 1 Only)

1. Complete Phase 1: Setup (T001)
2. Complete Phase 2: Foundational (T002–T006)
3. Complete Phase 3: User Story 1 (T007–T010)
4. **STOP and VALIDATE**: Test rapid capture end-to-end on device
5. Deploy/demo if ready — this is the core value

### Incremental Delivery

1. Setup + Foundational → Data layer ready
2. Add US1 → Rapid capture + background extraction → **MVP!**
3. Add US2 → Retry failed extractions → Critical usability
4. Add US5 → Edit enriched entries → Correction workflow
5. Add US3 → Reprocess with provider switch → Power user feature
6. Add US4 → Image viewing + deletion → Cleanup and verification
7. Polish → Recovery, accessibility, cleanup

---

## Phase 9: Model-on-Entry, Combined Capture Selector, Slim Settings

**Purpose**: Store the selected model on each entry so the processor reads all extraction args from the entry. Replace separate provider chip with combined provider+model dropdown. Move provider/model/OCR selection out of settings into capture. Show extraction metadata in editor.

- [x] T025 Add `remoteModelList` to `ServerConfigDataStore` — add `REMOTE_MODEL_LIST` preferences key, `remoteModelList: List<String>` to `ServerConfig`, `saveRemoteModelList()` method. Persist on settings connect.
- [x] T026 Add `extractionModel` column to `FoodEntryEntity` — `@ColumnInfo(defaultValue = "NULL") val extractionModel: String? = null`. Bump DB version to 4, add `MIGRATION_3_4`. Register migration in `AppContainer`.
- [x] T027 Update DAO `markExtracting` and `requeueEntry` — add `model: String?` parameter to both, SET `extractionModel = :model`.
- [x] T028 Update `ExtractionProcessor` to read model from entry — resolve `entry.extractionModel` by name in `LocalModelStore.models`, fall back to global `activeLocalModelId` for backward compat. Pass model name to `markExtracting()`.
- [x] T029 Combined provider+model capture selector — add `ProviderModelOption` data class, `localModelStore` dep to `CaptureViewModel`, build options from `remoteModelList` + downloaded local models, pre-select from sticky config. Replace separate provider chip in `CaptureScreen` with combined grouped dropdown. Persist selection via `setProviderModel()`. Store `extractionModel` on captured entries.
- [x] T030 Slim down Settings — remove provider radio buttons and OCR toggle from `SettingsScreen`. Remove `setProviderType()`/`setOcrEnabled()` from `SettingsViewModel`. Remote server and local model sections always visible.
- [x] T031 Editor extraction metadata — replace `modelName` with `extractionModel` + `ocrPreprocessed` from entity in `ReviewUiState`. Remove `loadModelName()`. Show metadata card (provider, model, OCR) in `EditorContent`. Update `ExtractionInfoCard`.
- [x] T032 Requeue callers pass model — `ReviewViewModel.reprocessEntry()` and `DailySummaryViewModel.retryEntry()` resolve current model name from config before calling `requeueEntry()`. Add `serverConfigDataStore` + `localModelStore` deps to `DailySummaryViewModel`.
- [x] T033 Navigation wiring — pass `localModelStore` to `CaptureViewModel`, pass `serverConfigDataStore` + `localModelStore` to `DailySummaryViewModel`.

**Checkpoint**: Combined provider+model selector works, model stored on entry, settings slimmed, extraction metadata visible in editor. `./gradlew assembleDebug` passes.

---

## Phase 10: GPU Offload & Capture Resolution Settings

**Purpose**: Add per-capture GPU offload and image resolution settings. Images saved at full camera resolution; resolution setting controls on-the-fly downscaling at extraction time.

- [x] T034 Add `gpuOffloadPercent` column to `FoodEntryEntity` — `@ColumnInfo(defaultValue = "NULL") val gpuOffloadPercent: Int? = null`. Bump DB version to 5, add `MIGRATION_4_5`. Register migration in `AppContainer`. Store on entry at capture time (LOCAL provider only). Display in `ExtractionInfoCard` on review screen.
- [x] T035 Add GPU offload chip to capture screen — add `gpuOffloadPercent` to `CaptureUiState`, load from `ServerConfig`, add `setGpuOffloadPercent()` to `CaptureViewModel` (persists to DataStore). Add GPU offload `AssistChip` with dropdown (50–100%) to `CaptureOverlaySelector`, visible only when LOCAL provider is selected. Add `saveGpuOffloadPercent()` to `ServerConfigDataStore`.
- [x] T036 Add `captureResolution` field to `ServerConfigDataStore` — add `CAPTURE_RESOLUTION` preferences key, `captureResolution: Int = 1024` to `ServerConfig`, read in flow mapping, add `saveCaptureResolution()` method.
- [x] T037 Add `captureResolution` column to `FoodEntryEntity` — `@ColumnInfo(defaultValue = "NULL") val captureResolution: Int? = null`. Bump DB version to 6, add `MIGRATION_5_6`. Register migration in `AppContainer`.
- [x] T038 Add capture resolution chip and on-the-fly downscaling — add `captureResolution` to `CaptureUiState`, load from `ServerConfig`, add `setCaptureResolution()` to `CaptureViewModel`. Add resolution `AssistChip` with dropdown (512/768/1024px) to `CaptureOverlaySelector`. Save images at full camera resolution at capture time. In `ExtractionProcessor.processEntry()`, downscale via `ImageCompressor.downscaleBytes()` using `entry.captureResolution` before sending to LLM. Add `downscaleBytes()` method to `ImageCompressor`.
- [x] T039 Display capture resolution in review screen — add `captureResolution: Int?` to `ReviewUiState`, map from entry in `loadEntry()`, preserve in `save()`. Show "Resolution: Npx" in `ExtractionInfoCard`.

**Checkpoint**: GPU offload and capture resolution chips work on capture screen, values stored per-entry, displayed in review metadata. Full-res images saved, downscaled on-the-fly at extraction time. `./gradlew assembleDebug` passes.

---

## Notes

- [P] tasks = different files, no dependencies
- [Story] label maps task to specific user story
- No test tasks generated (not requested in spec)
- Total: 39 tasks across 10 phases
- US1 is the MVP — everything after is incremental
- The ExtractionProcessor (T005) is the key architectural piece — it decouples capture from extraction
- Phase 9 (T025–T033) completed: model stored per-entry, combined capture selector, slimmed settings
- Phase 10 (T034–T039) completed: GPU offload per-entry, configurable capture resolution with on-the-fly downscaling
