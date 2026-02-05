# Tasks: Label-Scanning Nutrition Tracker

**Input**: Design documents from `/specs/001-barcode-nutrition-tracker/`
**Prerequisites**: plan.md (required), spec.md (required), research.md, data-model.md, contracts/

**Tests**: Tests included per constitution principle VI (BDD Spec-Driven Development).

**Organization**: Tasks are grouped by user story to enable independent implementation and testing of each story.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies)
- **[Story]**: Which user story this task belongs to (e.g., US1, US2, US3)
- Include exact file paths in descriptions

## Path Conventions

- Android single module: `app/src/main/java/dev/nutting/macros/`
- Tests: `app/src/test/java/dev/nutting/macros/`

---

## Phase 1: Setup (Shared Infrastructure)

**Purpose**: Rename template to Macros, add all new dependencies, create base project structure.

- [X] T001 Rename package from `dev.nutting.template` to `dev.nutting.snacktrack` across all source files, `app/build.gradle.kts` (namespace + applicationId), and `AndroidManifest.xml`
- [X] T002 Update `settings.gradle.kts` to set project name to `macros`
- [X] T003 Add new dependencies to `app/build.gradle.kts`: Room 2.8.4 (runtime, ktx, compiler via KSP), CameraX 1.5.1 (core, camera2, lifecycle, view, compose), Tink (tink-android 1.8.0), DataStore Preferences 1.2.0, kotlinx-serialization-json 1.8.0, Navigation Compose 2.9.0-alpha06
- [X] T004 Add KSP plugin to project-level `build.gradle.kts` and apply in `app/build.gradle.kts`
- [X] T005 Add kotlin-serialization plugin to project-level `build.gradle.kts` and apply in `app/build.gradle.kts`
- [X] T006 Add `CAMERA` permission to `app/src/main/AndroidManifest.xml`
- [X] T007 Create package directory structure under `app/src/main/java/dev/nutting/macros/`: `data/local/dao/`, `data/local/entity/`, `data/preferences/`, `data/remote/model/`, `domain/`, `ui/dailysummary/`, `ui/capture/`, `ui/review/`, `ui/settings/`, `ui/navigation/`, `util/`

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: Core infrastructure that MUST be complete before ANY user story can be implemented.

**⚠️ CRITICAL**: No user story work can begin until this phase is complete.

- [X] T008 Create `Meal` enum (BREAKFAST, LUNCH, DINNER, SNACK) and `EntrySource` enum (LABEL_SCAN, MANUAL) in `app/src/main/java/dev/nutting/macros/data/local/entity/FoodEntryEntity.kt`
- [X] T009 Create `FoodEntryEntity` Room entity with all fields per data-model.md (id, date, meal, productName, servingSize, servings, calories, proteinGrams, carbsGrams, fatGrams, source, createdAt, updatedAt) with indexes on (date) and (date, meal) in `app/src/main/java/dev/nutting/macros/data/local/entity/FoodEntryEntity.kt`
- [X] T010 Create `DailyTotals` data class (totalCalories: Int, totalProtein: Double, totalCarbs: Double, totalFat: Double) in `app/src/main/java/dev/nutting/macros/data/local/dao/FoodEntryDao.kt`
- [X] T011 Create `FoodEntryDao` Room DAO with queries: getEntriesByDate (Flow), getDailyTotals (Flow with SUM*servings), insertEntry, updateEntry, deleteEntry in `app/src/main/java/dev/nutting/macros/data/local/dao/FoodEntryDao.kt`
- [X] T012 Create `SnackTrackDatabase` Room database class (version 1, entity: FoodEntryEntity) in `app/src/main/java/dev/nutting/macros/data/local/SnackTrackDatabase.kt`
- [X] T013 [P] Create `NutritionExtraction` serializable data class per contracts/llm-extraction.md (all fields nullable) in `app/src/main/java/dev/nutting/macros/data/remote/model/NutritionExtraction.kt`
- [X] T014 [P] Create OpenAI chat completion request/response models (ChatCompletionRequest, ChatCompletionResponse, ContentPart sealed interface with TextPart and ImagePart) adapted from Pocket LLM in `app/src/main/java/dev/nutting/macros/data/remote/model/ChatRequest.kt` and `app/src/main/java/dev/nutting/macros/data/remote/model/ChatResponse.kt`
- [X] T015 [P] Create `ApiException` sealed class (NetworkUnavailable, ConnectionRefused, Unauthorized, RateLimited, ServerError, RequestTimeout, EmptyResponse) adapted from Pocket LLM in `app/src/main/java/dev/nutting/macros/data/remote/ApiException.kt`
- [X] T016 [P] Create `ImageCompressor` utility (resize to max 1024px, JPEG 85% quality, base64 data URL encoding) adapted from Pocket LLM in `app/src/main/java/dev/nutting/macros/util/ImageCompressor.kt`
- [X] T017 Create `LlmApiClient` with Ktor+OkHttp: single `extractNutrition(imageBase64: String)` suspend function that sends vision chat completion request per contracts/llm-extraction.md, parses response, strips markdown fences, returns `NutritionExtraction`. Include `fetchModels()` suspend function for `/v1/models`. Include `retryWithBackoff()`. Adapted from Pocket LLM in `app/src/main/java/dev/nutting/macros/data/remote/LlmApiClient.kt`
- [X] T018 [P] Create `ServerConfigDataStore` using Jetpack DataStore Preferences (server_base_url, server_model, server_timeout_seconds, server_has_api_key) with Flow-based reads in `app/src/main/java/dev/nutting/macros/data/preferences/ServerConfigDataStore.kt`
- [X] T019 [P] Create `EncryptedDataStore` for API key storage using Tink (AES256-GCM), adapted from Pocket LLM in `app/src/main/java/dev/nutting/macros/data/preferences/EncryptedDataStore.kt`
- [X] T020 Create `NutritionExtractor` domain class that orchestrates: takes compressed image base64 → calls LlmApiClient.extractNutrition → returns Result<NutritionExtraction> with error mapping in `app/src/main/java/dev/nutting/macros/domain/NutritionExtractor.kt`
- [X] T021 Create `SnackTrackApp` Application subclass with `AppContainer` providing: SnackTrackDatabase, FoodEntryDao, ServerConfigDataStore, EncryptedDataStore, LlmApiClient, NutritionExtractor. Register in `AndroidManifest.xml` in `app/src/main/java/dev/nutting/macros/SnackTrackApp.kt`
- [X] T022 Update `Theme.kt` to rename `TemplateTheme` to `SnackTrackTheme` in `app/src/main/java/dev/nutting/macros/ui/theme/Theme.kt`
- [X] T023 Create `SnackTrackNavigation` with NavHost and routes for: DailySummary (start), Capture, Review, ManualEntry, Settings in `app/src/main/java/dev/nutting/macros/ui/navigation/SnackTrackNavigation.kt`
- [X] T024 Update `MainActivity.kt` to use `SnackTrackTheme`, set up `SnackTrackNavigation` as content, remove template Hello World UI in `app/src/main/java/dev/nutting/macros/MainActivity.kt`

**Checkpoint**: Foundation ready — Room database, API client, navigation, and AppContainer all in place. User story implementation can begin.

---

## Phase 3: User Story 3 — Configure LLM Server (Priority: P1) 🔧

**Goal**: User can configure a server URL, API key, and select a model — prerequisite for label scanning.

**Independent Test**: Enter a valid server URL, verify connection succeeds, select a model from the fetched list.

### Tests for User Story 3

- [X] T025 [US3] Write BDD tests for SettingsViewModel: `given no server configured when user enters valid url and connects then models are fetched`, `given invalid url when user connects then error is displayed`, `given server configured when user selects model then model is persisted` in `app/src/test/java/dev/nutting/macros/ui/settings/SettingsViewModelTest.kt`

### Implementation for User Story 3

- [X] T026 [US3] Create `SettingsViewModel` with UiState (baseUrl, apiKey, modelList, selectedModel, connectionStatus, errorMessage). Actions: connect (fetches models), selectModel, saveApiKey. Reads/writes ServerConfigDataStore and EncryptedDataStore in `app/src/main/java/dev/nutting/macros/ui/settings/SettingsViewModel.kt`
- [X] T027 [US3] Create `SettingsScreen` Compose UI: text field for base URL, optional API key field (obscured), Connect button, model dropdown (populated after connect), timeout setting. Show connection status and errors via Snackbar. Accessibility: contentDescription on all inputs, 48dp touch targets in `app/src/main/java/dev/nutting/macros/ui/settings/SettingsScreen.kt`

**Checkpoint**: Server configuration works. User can connect to an LLM and select a model. Label scanning can now proceed.

---

## Phase 4: User Story 2 — View Daily Nutrition Summary (Priority: P1) 🎯 MVP

**Goal**: Home screen shows today's totals (cal, protein, carbs, fat) with entries grouped by meal.

**Independent Test**: Log two items via DAO (in test), verify totals are correct and entries appear grouped by meal.

### Tests for User Story 2

- [X] T028 [US2] Write BDD tests for DailySummaryViewModel: `given three entries today when summary loads then totals are correct`, `given entries across two meals when summary loads then entries grouped by meal`, `given no entries today when summary loads then zeroed totals and empty state shown` in `app/src/test/java/dev/nutting/macros/ui/dailysummary/DailySummaryViewModelTest.kt`
- [X] T029 [P] [US2] Write BDD tests for FoodEntryDao: `given entries for date when queried then returns correct entries`, `given entries when daily totals queried then sums are correct including serving multiplier` in `app/src/test/java/dev/nutting/macros/data/local/dao/FoodEntryDaoTest.kt`

### Implementation for User Story 2

- [X] T030 [US2] Create `DailySummaryViewModel` with UiState (selectedDate, dailyTotals, entriesByMeal: Map<Meal, List<FoodEntryEntity>>, isEmpty). Observes FoodEntryDao flows for selected date in `app/src/main/java/dev/nutting/macros/ui/dailysummary/DailySummaryViewModel.kt`
- [X] T031 [US2] Create `DailySummaryScreen` Compose UI: top card with daily totals (cal, protein, carbs, fat), LazyColumn with meal section headers (Breakfast, Lunch, Dinner, Snack — only shown if entries exist), entry rows showing product name + macros. FAB for capture, secondary action for manual entry. Empty state with "Scan your first label" prompt. TopAppBar with settings icon. Accessibility: contentDescription on totals, semantics on entry rows, 48dp touch targets in `app/src/main/java/dev/nutting/macros/ui/dailysummary/DailySummaryScreen.kt`

**Checkpoint**: Home screen displays daily totals and grouped entries. App opens to a functional daily view.

---

## Phase 5: User Story 1 — Photograph a Nutrition Label to Log Food (Priority: P1) 🎯 MVP

**Goal**: User photographs a nutrition label, LLM extracts data, user reviews/edits and saves to today's log.

**Independent Test**: Photograph a label, verify extracted data appears in review screen, edit a value, select meal, save, and confirm entry appears in daily summary.

### Tests for User Story 1

- [X] T032 [US1] Write BDD tests for NutritionExtractor: `given valid image when extraction called then json parsed correctly`, `given llm returns malformed json when extraction called then result is failure`, `given llm returns all null fields when extraction called then result indicates no data found`, `given markdown-fenced json when extraction called then fences stripped and parsed` in `app/src/test/java/dev/nutting/macros/domain/NutritionExtractorTest.kt`
- [X] T033 [P] [US1] Write BDD tests for ReviewViewModel: `given extracted data when user adjusts servings to 2 then displayed values double`, `given extracted data when user edits protein field then new value is preserved`, `given all required fields filled when user saves then entry inserted to dao` in `app/src/test/java/dev/nutting/macros/ui/review/ReviewViewModelTest.kt`

### Implementation for User Story 1

- [X] T034 [US1] Create `CaptureViewModel` with UiState (capturedImageUri, isProcessing, errorMessage, extractionResult). Actions: onImageCaptured (compresses image, calls NutritionExtractor), retryExtraction (reuses preserved image). Check server configured before proceeding — if not, emit navigate-to-settings event in `app/src/main/java/dev/nutting/macros/ui/capture/CaptureViewModel.kt`
- [X] T035 [US1] Create `CaptureScreen` Compose UI: CameraX viewfinder using camera-compose `CameraXViewfinder`, capture button (shutter). On capture: show loading overlay while LLM processes. On success: navigate to ReviewScreen with extraction result. On failure: show error Snackbar with "Retry" and "Enter manually" actions. Preserve captured image URI for retry. Accessibility: contentDescription on shutter button, loading state announced in `app/src/main/java/dev/nutting/macros/ui/capture/CaptureScreen.kt`
- [X] T036 [US1] Create `ReviewViewModel` with UiState (productName, servingSize, servings, calories, protein, carbs, fat, meal, source, isValid, validationErrors). Pre-filled from NutritionExtraction (or blank for manual entry). Actions: updateField, selectMeal, save (validates, inserts via FoodEntryDao, navigates back to daily summary). Serving scaling: display values = per-serving * servings in `app/src/main/java/dev/nutting/macros/ui/review/ReviewViewModel.kt`
- [X] T037 [US1] Create `ReviewScreen` Compose UI: editable text fields for product name, serving size, servings, calories, protein, carbs, fat. Meal selector (segmented button or dropdown for Breakfast/Lunch/Dinner/Snack). Save button (disabled until valid). Show validation errors inline. Fields pre-filled from LLM extraction with null fields highlighted. Accessibility: field labels, error announcements, 48dp targets in `app/src/main/java/dev/nutting/macros/ui/review/ReviewScreen.kt`

**Checkpoint**: Full label-scan-to-log flow works. User can photograph a label, review extracted data, edit values, select meal, save, and see the entry in the daily summary. **This is the MVP.**

---

## Phase 6: User Story 4 — Manual Food Entry (Priority: P2)

**Goal**: User can manually enter food item data without photographing a label.

**Independent Test**: Tap manual entry, fill fields, select meal, save, verify entry appears in daily summary.

### Implementation for User Story 4

- [X] T038 [US4] Add manual entry navigation route from DailySummaryScreen to ReviewScreen with source=MANUAL (no extraction data, all fields blank). Update `SnackTrackNavigation` to pass source parameter in `app/src/main/java/dev/nutting/macros/ui/navigation/SnackTrackNavigation.kt`
- [X] T039 [US4] Update `ReviewViewModel` to handle manual entry mode: all fields start empty, source set to MANUAL, validation requires at minimum productName and calories in `app/src/main/java/dev/nutting/macros/ui/review/ReviewViewModel.kt`
- [X] T040 [US4] Update `ReviewScreen` to show appropriate header ("Manual Entry" vs "Review Scan") based on source in `app/src/main/java/dev/nutting/macros/ui/review/ReviewScreen.kt`

**Checkpoint**: Manual entry works. Users can log food without a label.

---

## Phase 7: User Story 5 — View Past Days (Priority: P2)

**Goal**: User can navigate between dates to view historical daily summaries.

**Independent Test**: Log items on two different dates, navigate between dates, verify correct data per day.

### Implementation for User Story 5

- [X] T041 [US5] Add date navigation to `DailySummaryViewModel`: previous/next day actions, date selection. Update DAO query to use selectedDate in `app/src/main/java/dev/nutting/macros/ui/dailysummary/DailySummaryViewModel.kt`
- [X] T042 [US5] Add date navigation UI to `DailySummaryScreen`: left/right arrows flanking the date in the TopAppBar, tap date to open date picker dialog. Disable "next" arrow when on today's date. Accessibility: date announced on change, arrow buttons labeled in `app/src/main/java/dev/nutting/macros/ui/dailysummary/DailySummaryScreen.kt`

**Checkpoint**: Date navigation works. Users can browse their history.

---

## Phase 8: User Story 6 — Edit or Delete a Logged Entry (Priority: P3)

**Goal**: User can edit any field of a logged entry or delete it, with totals recalculating immediately.

**Independent Test**: Edit an entry's serving count, verify totals update. Delete an entry, verify it's removed and totals recalculate.

### Implementation for User Story 6

- [X] T043 [US6] Add entry tap navigation from `DailySummaryScreen` to `ReviewScreen` in edit mode, passing entry ID. Update `SnackTrackNavigation` to support edit route with entry ID parameter in `app/src/main/java/dev/nutting/macros/ui/navigation/SnackTrackNavigation.kt`
- [X] T044 [US6] Update `ReviewViewModel` to support edit mode: load existing entry by ID from DAO, pre-fill all fields, save updates via updateEntry. Add delete action with confirmation in `app/src/main/java/dev/nutting/macros/ui/review/ReviewViewModel.kt`
- [X] T045 [US6] Update `ReviewScreen` to show "Edit Entry" header in edit mode, add delete button (icon in TopAppBar) with confirmation dialog. Accessibility: delete button labeled, confirmation dialog announced in `app/src/main/java/dev/nutting/macros/ui/review/ReviewScreen.kt`

**Checkpoint**: Edit and delete work. Users can correct mistakes.

---

## Phase 9: Polish & Cross-Cutting Concerns

**Purpose**: Quality, accessibility, and final validation.

- [X] T046 [P] Add Log.e at all catch sites in LlmApiClient, NutritionExtractor, and ViewModels per constitution principle VIII. Add Log.d for LLM request start/end and key state transitions in `app/src/main/java/dev/nutting/macros/data/remote/LlmApiClient.kt`, `app/src/main/java/dev/nutting/macros/domain/NutritionExtractor.kt`
- [X] T047 [P] Verify all screens have proper loading, empty, and error states per constitution principle VII. Ensure edge-to-edge layout with correct inset handling in all screens
- [X] T048 [P] Run TalkBack verification on all screens: DailySummary, Capture, Review, Settings. Verify contentDescription, focus order, touch targets per constitution principle V
- [X] T049 Run `./gradlew assembleDebug`, `./gradlew test`, `./gradlew lintDebug` and fix any failures per constitution quality gates
- [X] T050 Run quickstart.md validation: full end-to-end flow from first launch through server config, label scan, review, save, and daily summary verification

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: No dependencies — can start immediately
- **Foundational (Phase 2)**: Depends on Setup completion — BLOCKS all user stories
- **US3 Server Config (Phase 3)**: Depends on Foundational — should be done first as it's a prerequisite for US1
- **US2 Daily Summary (Phase 4)**: Depends on Foundational — can run in parallel with US3
- **US1 Label Scan (Phase 5)**: Depends on Foundational + US3 (needs server configured) + US2 (needs daily summary to navigate back to)
- **US4 Manual Entry (Phase 6)**: Depends on US1 (reuses ReviewScreen)
- **US5 Past Days (Phase 7)**: Depends on US2 (extends DailySummaryScreen)
- **US6 Edit/Delete (Phase 8)**: Depends on US1 (reuses ReviewScreen in edit mode)
- **Polish (Phase 9)**: Depends on all user stories being complete

### User Story Dependencies

- **US3 (P1)**: Can start after Foundational — no story dependencies. **Do this first.**
- **US2 (P1)**: Can start after Foundational — no story dependencies. **Can run in parallel with US3.**
- **US1 (P1)**: Depends on US3 (server must be configurable) and US2 (daily summary must exist for post-save navigation).
- **US4 (P2)**: Depends on US1 (reuses ReviewScreen/ViewModel).
- **US5 (P2)**: Depends on US2 (extends DailySummaryScreen/ViewModel).
- **US6 (P3)**: Depends on US1 (reuses ReviewScreen in edit mode).

### Within Each User Story

- Tests written FIRST, verify they FAIL before implementation
- Models/data before ViewModels
- ViewModels before Screens
- Core implementation before integration

### Parallel Opportunities

- T013, T014, T015, T016 (Phase 2 models/utilities) can all run in parallel
- T018, T019 (DataStore classes) can run in parallel
- US3 and US2 can be implemented in parallel after Phase 2
- T028, T029 (US2 tests) can run in parallel
- T032, T033 (US1 tests) can run in parallel
- T046, T047, T048 (Polish) can run in parallel

---

## Parallel Example: Phase 2 Foundation

```text
# These can all run in parallel (different files, no dependencies):
T013: NutritionExtraction data class
T014: ChatRequest/ChatResponse models
T015: ApiException sealed class
T016: ImageCompressor utility
T018: ServerConfigDataStore
T019: EncryptedDataStore
```

## Parallel Example: US3 + US2

```text
# After Phase 2 completes, these two stories can start simultaneously:
Developer A: T025 → T026 → T027 (US3: Settings)
Developer B: T028 → T029 → T030 → T031 (US2: Daily Summary)
```

---

## Implementation Strategy

### MVP First (US3 + US2 + US1)

1. Complete Phase 1: Setup
2. Complete Phase 2: Foundational (CRITICAL — blocks all stories)
3. Complete Phase 3: US3 — Server Config (must be first — US1 depends on it)
4. Complete Phase 4: US2 — Daily Summary (can overlap with US3)
5. Complete Phase 5: US1 — Label Scan (the core flow)
6. **STOP and VALIDATE**: Full scan-to-log flow works end-to-end
7. Deploy/demo if ready — this is the MVP

### Incremental Delivery

1. Setup + Foundational → Foundation ready
2. US3 + US2 → Server config + daily view (functional but no data input yet)
3. US1 → Label scanning works → **MVP!**
4. US4 → Manual entry adds flexibility
5. US5 → History browsing adds long-term value
6. US6 → Edit/delete adds trust in data accuracy
7. Polish → Quality and accessibility pass

---

## Notes

- [P] tasks = different files, no dependencies
- [Story] label maps task to specific user story for traceability
- Each user story should be independently completable and testable
- Verify tests fail before implementing
- Commit after each task or logical group using conventional commits
- Stop at any checkpoint to validate story independently
- The ReviewScreen serves triple duty: label-scan review (US1), manual entry (US4), and edit (US6)
