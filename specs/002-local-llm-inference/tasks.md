# Tasks: On-Device LLM Inference via llama.cpp

**Input**: Design documents from `/specs/002-local-llm-inference/`
**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/

**Tests**: Included per constitution (Principle III & VI — BDD spec-driven, value over volume).

**Organization**: Tasks are grouped by user story to enable independent implementation and testing of each story.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies)
- **[Story]**: Which user story this task belongs to (e.g., US1, US2, US3)
- Include exact file paths in descriptions

---

## Phase 1: Setup

**Purpose**: Add llama.cpp submodule, create the `llm` Gradle module, and verify the native build compiles.

- [ ] T001 Add llama.cpp as a git submodule at external/llama.cpp and pin to a known-good commit (post-SmolVLM2 support)
- [ ] T002 Create llm/ Gradle library module with build.gradle.kts containing NDK config, CMake external native build (arm64-v8a only), and llama.cpp CMake flags per research.md
- [ ] T003 Create llm/src/main/cpp/CMakeLists.txt that builds llama + common + mtmd from the submodule with correct include paths and target_link_libraries
- [ ] T004 Add `include(":llm")` to settings.gradle.kts and add `implementation(project(":llm"))` to app/build.gradle.kts
- [ ] T005 Create a minimal JNI smoke test: llm/src/main/cpp/llm_jni.cpp with a single `nativeSystemInfo()` function and llm/src/main/java/dev/nutting/snacktrack/llm/LlmEngine.kt with the corresponding external declaration. Verify `./gradlew assembleDebug` succeeds and the .so files are included in the APK.

**Checkpoint**: Native build compiles. llama.cpp .so libraries are bundled in the debug APK.

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: Extract the InferenceProvider interface, refactor NutritionExtractor, and add shared data types. All user stories depend on these.

**⚠️ CRITICAL**: No user story work can begin until this phase is complete.

- [ ] T006 [P] Create InferenceProvider interface in app/src/main/java/dev/nutting/snacktrack/domain/InferenceProvider.kt with `suspend fun extractNutrition(imageBytes: ByteArray, prompt: String): NutritionExtraction`
- [ ] T007 [P] Extract ExtractionException sealed class from NutritionExtractor.kt into its own file at app/src/main/java/dev/nutting/snacktrack/domain/ExtractionException.kt
- [ ] T008 [P] Create RemoteInferenceProvider in app/src/main/java/dev/nutting/snacktrack/domain/RemoteInferenceProvider.kt wrapping LlmApiClient — move the existing extraction logic (API call, error mapping, JSON parsing) from NutritionExtractor into this class. Write BDD test in app/src/test/java/dev/nutting/snacktrack/domain/RemoteInferenceProviderTest.kt covering: given API error when extractNutrition called then ExtractionException thrown; given valid response when extractNutrition called then NutritionExtraction returned
- [ ] T009 Refactor NutritionExtractor in app/src/main/java/dev/nutting/snacktrack/domain/NutritionExtractor.kt to accept InferenceProvider instead of LlmApiClient. The extract() method delegates to provider.extractNutrition() and handles the all-null check
- [ ] T010 Add `compressToBytes(context: Context, uri: Uri): ByteArray?` method to app/src/main/java/dev/nutting/snacktrack/util/ImageCompressor.kt (returns compressed JPEG bytes instead of base64 data URL)
- [ ] T011 Update CaptureViewModel in app/src/main/java/dev/nutting/snacktrack/ui/capture/CaptureViewModel.kt to pass image bytes (from compressToBytes) to NutritionExtractor instead of data URL
- [ ] T012 Add ProviderType enum (REMOTE, LOCAL), providerType, and activeLocalModelId fields to ServerConfigDataStore in app/src/main/java/dev/nutting/snacktrack/data/preferences/ServerConfigDataStore.kt with save/read methods
- [ ] T014 Update AppContainer in app/src/main/java/dev/nutting/snacktrack/SnackTrackApp.kt to construct RemoteInferenceProvider and pass it to NutritionExtractor. Existing behavior must be preserved — all existing tests must still pass.
- [ ] T015 Update existing NutritionExtractorTest in app/src/test/java/dev/nutting/snacktrack/domain/NutritionExtractorTest.kt to use a fake InferenceProvider instead of overriding LlmApiClient

**Checkpoint**: Existing remote extraction flow works exactly as before through the new InferenceProvider abstraction. All existing tests pass. `./gradlew test` green.

---

## Phase 3: User Story 1 — Download and Set Up an On-Device Vision Model (Priority: P1) 🎯 MVP

**Goal**: User can browse recommended models, download one (with resume support and cellular warning), and it becomes the active on-device provider.

**Independent Test**: Navigate to settings → select On-Device Model → see model list → download SmolVLM2 → verify it appears as active provider.

### Tests for User Story 1

- [ ] T016 [P] [US1] Write BDD test for ModelManagementViewModel in app/src/test/java/dev/nutting/snacktrack/ui/modelmanagement/ModelManagementViewModelTest.kt — test: given registry has models when screen loads then models displayed with sizes and RAM requirements
- [ ] T017 [P] [US1] Write BDD test for LocalModelStore in app/src/test/java/dev/nutting/snacktrack/data/local/model/LocalModelStoreTest.kt — test: given model saved when read then correct fields returned; given model deleted when read then not found

### Implementation for User Story 1

- [ ] T018 [P] [US1] Create LocalModel data class and DownloadStatus enum in app/src/main/java/dev/nutting/snacktrack/data/local/model/LocalModel.kt per data-model.md (id, name, parameterCount, quantization, modelFileName, projectorFileName, sizes, downloadStatus, sourceUrl, isImported)
- [ ] T019 [P] [US1] Create ModelRegistryEntry data class and hardcoded ModelRegistry object in app/src/main/java/dev/nutting/snacktrack/data/local/model/ModelRegistry.kt with SmolVLM2-2.2B-Instruct entry (download URLs, sizes, minimum RAM from research.md)
- [ ] T020 [P] [US1] Create LocalModelStore in app/src/main/java/dev/nutting/snacktrack/data/local/model/LocalModelStore.kt using DataStore for CRUD operations on LocalModel list (save, getAll as Flow, delete, getById, updateStatus)
- [ ] T021 [US1] Create ModelDownloader in app/src/main/java/dev/nutting/snacktrack/util/ModelDownloader.kt using OkHttp with HTTP Range headers for resumable downloads — downloads both model GGUF and projector GGUF (sequentially), returns Flow<Progress> with combined progress, writes to getExternalFilesDir(), supports cancel(). Handle storage-full (IOException) by preserving partial download for resume and surfacing a clear error
- [ ] T022 [US1] Create ModelManagementViewModel in app/src/main/java/dev/nutting/snacktrack/ui/modelmanagement/ModelManagementViewModel.kt with UiState (registryModels, downloadedModels, downloadProgress, isDownloading, errorMessage), downloadModel(), checkStorage(), checkConnectivity() for cellular warning (dialog must show download size). After download completes, validate model integrity by attempting a quick load before marking status COMPLETE — if validation fails, mark FAILED and prompt re-download
- [ ] T023 [US1] Create ModelManagementScreen in app/src/main/java/dev/nutting/snacktrack/ui/modelmanagement/ModelManagementScreen.kt — list recommended models with name/size/RAM, download button, LinearProgressIndicator during download, storage check, cellular warning dialog. Show warning badge on models where device RAM is below minimumRamMb. Include accessibility from initial implementation: contentDescription on all non-text elements, 48dp touch targets, dynamic font scaling support
- [ ] T024 [US1] Add provider toggle (Remote Server / On-Device Model) to SettingsScreen in app/src/main/java/dev/nutting/snacktrack/ui/settings/SettingsScreen.kt and SettingsViewModel in app/src/main/java/dev/nutting/snacktrack/ui/settings/SettingsViewModel.kt — selecting On-Device navigates to model management. Include accessibility from initial implementation: contentDescription on toggle elements, 48dp touch targets
- [ ] T025 [US1] Add model management route to SnackTrackNavigation in app/src/main/java/dev/nutting/snacktrack/ui/navigation/SnackTrackNavigation.kt with navigation from settings to model management screen
- [ ] T026 [US1] Add LocalModelStore to AppContainer in app/src/main/java/dev/nutting/snacktrack/SnackTrackApp.kt and wire into ModelManagementViewModel construction in SnackTrackNavigation

**Checkpoint**: User can open settings, see provider toggle, navigate to model management, see SmolVLM2 in the list, download it with progress, and see it marked as complete. Cellular warning works. Storage check works.

---

## Phase 4: User Story 2 — Analyze a Nutrition Label On-Device (Priority: P1)

**Goal**: With a downloaded model, capture a nutrition label and extract data entirely on-device. Two-phase progress indicator (Loading model… / Analyzing…). Model stays loaded between extractions.

**Independent Test**: Download a model, enable airplane mode, photograph a nutrition label, verify extraction completes and data appears in review screen.

### Tests for User Story 2

- [ ] T027 [P] [US2] Write BDD test for LocalInferenceProvider in app/src/test/java/dev/nutting/snacktrack/domain/LocalInferenceProviderTest.kt — test with a fake LlmEngine: given model loaded when extractNutrition called then JSON parsed to NutritionExtraction; given model not loaded when extractNutrition called then model loads first

### Implementation for User Story 2

- [ ] T028 [US2] Implement full JNI bindings in llm/src/main/cpp/llm_jni.cpp: model load (llama_model_load_from_file), mtmd init (mtmd_init_from_file), multimodal inference (mtmd_helper_bitmap_init_from_buf, mtmd_tokenize, mtmd_helper_eval_chunks, token sampling loop), model unload, cancel flag, and state reporting
- [ ] T029 [US2] Implement LlmEngine Kotlin wrapper in llm/src/main/java/dev/nutting/snacktrack/llm/LlmEngine.kt with State sealed class (Unloaded/Loading/Ready/Inferring/Error), StateFlow, loadModel(), infer(), cancel(), unload(), isReady() — all native calls dispatched to Dispatchers.Default
- [ ] T030 [US2] Create LocalInferenceProvider in app/src/main/java/dev/nutting/snacktrack/domain/LocalInferenceProvider.kt — wraps LlmEngine, transparently loads model if not ready (handles OS memory reclaim between scans), calls infer() with the nutrition extraction system prompt, parses JSON response to NutritionExtraction, maps errors to ExtractionException. On OutOfMemoryError or native OOM signal, throw a specific ExtractionException subtype that the UI can use to suggest trying a smaller model and offer manual entry fallback
- [ ] T031 [US2] Update AppContainer in app/src/main/java/dev/nutting/snacktrack/SnackTrackApp.kt to create LlmEngine singleton, construct LocalInferenceProvider, and select the active InferenceProvider based on providerType from ServerConfigDataStore
- [ ] T032 [US2] Register ComponentCallbacks2 in SnackTrackApp.kt to call LlmEngine.unload() on TRIM_MEMORY_RUNNING_LOW or higher, implementing the keep-loaded-unload-on-pressure strategy
- [ ] T033 [US2] Update CaptureViewModel in app/src/main/java/dev/nutting/snacktrack/ui/capture/CaptureViewModel.kt to observe LlmEngine.state for two-phase progress: show "Loading model…" during Loading state, "Analyzing… Xs" with elapsed time during Inferring state
- [ ] T034 [US2] Update CaptureScreen in app/src/main/java/dev/nutting/snacktrack/ui/capture/CaptureScreen.kt to display two-phase progress text and elapsed time counter, support cancel button during on-device inference, and show OOM-specific error message suggesting a smaller model with manual entry fallback

**Checkpoint**: End-to-end on-device extraction works: capture photo → model loads → image analyzed → nutrition data displayed in review screen. Two-phase progress indicator visible. Cancel works. Model stays loaded for subsequent scans.

---

## Phase 5: User Story 3 — Manage Downloaded Models (Priority: P2)

**Goal**: User can view downloaded models with sizes, delete models to reclaim storage, and download additional models.

**Independent Test**: Download two models, verify both appear in list with sizes, delete one, verify storage reclaimed and model removed from list.

### Implementation for User Story 3

- [ ] T035 [US3] Add delete functionality to ModelManagementViewModel in app/src/main/java/dev/nutting/snacktrack/ui/modelmanagement/ModelManagementViewModel.kt — deleteModel() removes files from getExternalFilesDir() and updates LocalModelStore
- [ ] T036 [US3] Add downloaded models section to ModelManagementScreen in app/src/main/java/dev/nutting/snacktrack/ui/modelmanagement/ModelManagementScreen.kt — show each downloaded model with name, size on disk, and delete button with confirmation dialog
- [ ] T037 [US3] Handle active model deletion: when deleting the currently active model, reset providerType to REMOTE in ServerConfigDataStore and show a snackbar prompting the user to select another provider

**Checkpoint**: Model management screen shows both recommended and downloaded models. Delete works with confirmation. Active model deletion handled gracefully.

---

## Phase 6: User Story 4 — Seamless Switching Between Local and Remote Providers (Priority: P2)

**Goal**: User can toggle between local and remote providers in settings, and the capture flow uses whichever is active.

**Independent Test**: Configure both a local model and remote server, switch between them, verify capture uses the selected provider each time.

### Implementation for User Story 4

- [ ] T038 [US4] Update provider toggle in SettingsScreen/SettingsViewModel to show current active provider with visual indicator (checkmark or radio), enable switching only when both providers are available (remote server configured, local model downloaded)
- [ ] T039 [US4] Update AppContainer provider selection in app/src/main/java/dev/nutting/snacktrack/SnackTrackApp.kt to dynamically resolve the active InferenceProvider when providerType changes (observe config changes or re-resolve on each extraction)
- [ ] T040 [US4] Update CaptureViewModel server config check in app/src/main/java/dev/nutting/snacktrack/ui/capture/CaptureViewModel.kt — when providerType is LOCAL, check that a model is downloaded instead of checking baseUrl/model; navigate to model management if no model available

**Checkpoint**: Toggling provider in settings changes extraction behavior. Capture screen correctly gates on provider availability.

---

## Phase 7: User Story 5 — Import a Custom GGUF Model (Priority: P3)

**Goal**: Power user can import a GGUF model + projector file pair via file picker.

**Independent Test**: Import a valid GGUF pair, verify it appears in model list, select it, verify inference works.

### Implementation for User Story 5

- [ ] T041 [US5] Add "Import Model" button to ModelManagementScreen that launches SAF file picker (ACTION_OPEN_DOCUMENT) for .gguf files — first pick is model, second pick is projector
- [ ] T042 [US5] Add importModel() to ModelManagementViewModel that copies selected files to getExternalFilesDir(), validates them (attempt a quick mtmd_init + free), and creates a LocalModel entry with isImported=true
- [ ] T043 [US5] Handle import validation failure: if files are invalid or incompatible, show error message and do not add to model list. Clean up copied files on failure.

**Checkpoint**: Custom model import works. Invalid files rejected with clear error. Imported model usable for inference.

---

## Phase 8: Polish & Cross-Cutting Concerns

**Purpose**: Quality gates, accessibility, and final validation.

- [ ] T044 Verify (audit) all new screens (ModelManagementScreen, updated SettingsScreen) meet accessibility requirements already implemented in T023/T024: contentDescription on all non-text elements, 48dp touch targets, dynamic font scaling support. Fix any gaps found. Test with TalkBack enabled per constitution quality gates
- [ ] T045 Run `./gradlew assembleDebug` and verify zero errors
- [ ] T046 Run `./gradlew test` and verify all unit tests pass (existing + new)
- [ ] T047 Run `./gradlew lintDebug` and verify zero lint errors
- [ ] T048 Manual on-device test: full end-to-end flow on a physical ARM64 device with 6+ GB RAM — download SmolVLM2, photograph a nutrition label, verify extraction completes within 60 seconds, review and save entry

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: No dependencies — can start immediately
- **Foundational (Phase 2)**: Depends on Phase 1 completion — BLOCKS all user stories
- **US1 (Phase 3)**: Depends on Phase 2
- **US2 (Phase 4)**: Depends on Phase 2 + Phase 3 (needs a downloaded model to test)
- **US3 (Phase 5)**: Depends on Phase 3 (needs downloaded models to manage)
- **US4 (Phase 6)**: Depends on Phase 2 + Phase 3 (needs both providers available)
- **US5 (Phase 7)**: Depends on Phase 2 (needs InferenceProvider + LlmEngine)
- **Polish (Phase 8)**: Depends on all desired user stories being complete

### User Story Dependencies

- **US1 (Download Model)**: After Foundational — no other story dependencies
- **US2 (On-Device Extraction)**: After US1 (needs a model to test with)
- **US3 (Manage Models)**: After US1 (needs downloaded models to manage)
- **US4 (Provider Switching)**: After US1 + US2 (needs both providers working)
- **US5 (Custom Import)**: After Foundational — independent of other stories (only needs LlmEngine)

### Within Each User Story

- Tests written first (where included)
- Data models before services
- Services before ViewModels
- ViewModels before Screens
- Navigation wiring last

### Parallel Opportunities

- T006, T007, T008 can run in parallel (different files, no dependencies)
- T018, T019, T020 can run in parallel (different new files)
- T016, T017 can run in parallel (different test files)
- T027 can run in parallel with T028-T029 (test uses fake)
- US5 (Phase 7) can run in parallel with US3 (Phase 5) after US1 completes

---

## Parallel Example: Phase 2 Foundational

```
# These tasks create independent new files:
Task T006: "Create InferenceProvider interface"
Task T007: "Extract ExtractionException sealed class"
Task T008: "Create RemoteInferenceProvider"

# Then sequentially:
Task T009: "Refactor NutritionExtractor" (depends on T006, T007, T008)
```

## Parallel Example: User Story 1

```
# These tasks create independent new files:
Task T018: "Create LocalModel data class"
Task T019: "Create ModelRegistry with SmolVLM2 entry"
Task T020: "Create LocalModelStore"

# Then sequentially:
Task T021: "Create ModelDownloader" (independent but logically next)
Task T022: "Create ModelManagementViewModel" (depends on T018-T021)
Task T023: "Create ModelManagementScreen" (depends on T022)
```

---

## Implementation Strategy

### MVP First (US1 + US2)

1. Complete Phase 1: Setup (native build compiles)
2. Complete Phase 2: Foundational (InferenceProvider refactor, all existing tests green)
3. Complete Phase 3: US1 (model download works)
4. Complete Phase 4: US2 (on-device extraction works)
5. **STOP and VALIDATE**: Test full flow on physical device
6. Ship MVP

### Incremental Delivery

1. Setup + Foundational → existing app unchanged, native build ready
2. Add US1 → model download and management
3. Add US2 → on-device extraction end-to-end (MVP!)
4. Add US3 → model deletion and storage management
5. Add US4 → provider switching UX
6. Add US5 → custom model import (power users)
7. Each story adds value without breaking previous stories

---

## Notes

- [P] tasks = different files, no dependencies
- [Story] label maps task to specific user story for traceability
- JNI/native code (T028-T029) cannot be unit tested with Robolectric — requires manual on-device testing (T048)
- The LlmEngine interface allows LocalInferenceProvider to be unit tested with a fake engine
- Model download sizes (~1.7 GB) make automated testing impractical — manual verification required
