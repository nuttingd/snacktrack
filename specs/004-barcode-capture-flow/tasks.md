# Tasks: Barcode-First Multi-Step Capture Flow

**Input**: Design documents from `/specs/004-barcode-capture-flow/`
**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/

**Tests**: Included — the plan specifies unit tests for critical logic (state machine, barcode lookup, document preprocessor, migration).

**Organization**: Tasks are grouped by user story to enable independent implementation and testing of each story.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies)
- **[Story]**: Which user story this task belongs to (e.g., US1, US2, US3)
- Include exact file paths in descriptions

---

## Phase 1: Setup

**Purpose**: Add ML Kit barcode scanning dependency and prepare the build

- [x] T001 Add ML Kit barcode scanning dependency (`com.google.mlkit:barcode-scanning:17.3.0`) in `app/build.gradle.kts`
- [x] T002 Verify debug build succeeds with `./gradlew assembleDebug`

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: Database schema changes and shared types that ALL user stories depend on

**⚠️ CRITICAL**: No user story work can begin until this phase is complete

- [x] T003 Add `upc` and `productImagePath` columns to `FoodEntryEntity` with `@ColumnInfo(defaultValue = "NULL")`, add `Index(value = ["upc"])` to indices in `app/src/main/java/dev/nutting/snacktrack/data/local/entity/FoodEntryEntity.kt`
- [x] T004 Add `getLatestEnrichedByUpc(upc: String): FoodEntryEntity?` query to `app/src/main/java/dev/nutting/snacktrack/data/local/dao/FoodEntryDao.kt`
- [x] T005 Add `MIGRATION_6_7` (ALTER TABLE + CREATE INDEX) and bump database version to 7 in `app/src/main/java/dev/nutting/snacktrack/data/local/SnackTrackDatabase.kt`
- [x] T006 Register `MIGRATION_6_7` in the Room database builder in `app/src/main/java/dev/nutting/snacktrack/SnackTrackApp.kt`
- [x] T007 Add `CaptureStep` enum (`BARCODE_SCAN`, `PRODUCT_IMAGE`, `NUTRITION_IMAGE`) and `CaptureSession` data class to `app/src/main/java/dev/nutting/snacktrack/ui/capture/CaptureViewModel.kt`, add `captureSession` field to `CaptureUiState`
- [x] T008 Add migration 6→7 test to `app/src/test/java/dev/nutting/snacktrack/data/local/MigrationTest.kt`
- [x] T009 Verify build and tests pass: `./gradlew assembleDebug && ./gradlew test`

**Checkpoint**: Database schema, shared types, and migration ready — user story implementation can begin

---

## Phase 3: User Story 1 — Barcode Scan with Known Product (Priority: P1) 🎯 MVP

**Goal**: Scan a barcode for a previously logged product → instantly create a pre-filled ENRICHED entry with no image capture or extraction needed

**Independent Test**: Manually create an enriched entry with a UPC via the existing flow, then scan the same barcode — a new entry appears immediately in the daily summary with the same nutrition data

### Tests for User Story 1

- [x] T010 [P] [US1] Write barcode lookup tests in `app/src/test/java/dev/nutting/snacktrack/ui/capture/BarcodeLookupTest.kt`: given enriched entry with UPC exists, when `getLatestEnrichedByUpc` is called, then entry is returned; given multiple enriched entries with same UPC, when queried, then most recently updated is returned; given no enriched entry with UPC, when queried, then null is returned; given QUEUED/FAILED entries with UPC, when queried, then null is returned

### Implementation for User Story 1

- [x] T011 [P] [US1] Create `BarcodeAnalyzer` class implementing `ImageAnalysis.Analyzer` in `app/src/main/java/dev/nutting/snacktrack/ui/capture/BarcodeAnalyzer.kt` — configure ML Kit scanner for UPC-A/UPC-E/EAN-8/EAN-13 only, call `onBarcodeDetected(rawValue, format)` callback, always close `imageProxy` in `addOnCompleteListener`
- [x] T012 [US1] Add `onBarcodeDetected(rawValue, format)` method to `CaptureViewModel` in `app/src/main/java/dev/nutting/snacktrack/ui/capture/CaptureViewModel.kt` — set `isProcessing = true` to debounce, call `foodEntryDao.getLatestEnrichedByUpc(rawValue)`, if found: create short-circuit entry (copy nutrition data, set `extractionState = "ENRICHED"`, `upc = rawValue`, no image paths), increment capture count, signal navigate back; if not found: store `scannedUpc` in session and advance to `PRODUCT_IMAGE` step
- [x] T013 [US1] Modify `CaptureScreen` in `app/src/main/java/dev/nutting/snacktrack/ui/capture/CaptureScreen.kt` to show step-based UI: when `captureSession.step == BARCODE_SCAN`, bind `Preview + ImageAnalysis` with `BarcodeAnalyzer`, show viewfinder overlay with semi-transparent background and clear rectangular window, show step indicator (1/3), show "Point camera at barcode" instruction text, hide shutter FAB
- [x] T014 [US1] Add CameraX use case rebinding logic to `CaptureScreen` — when step changes, call `cameraProvider.unbindAll()` and rebind appropriate use cases (`Preview + ImageAnalysis` for BARCODE_SCAN, `Preview + ImageCapture` for image steps)
- [x] T015 [US1] Verify barcode lookup tests pass: `./gradlew test --tests "*BarcodeLookupTest*"`

**Checkpoint**: Scanning a known barcode creates an instant ENRICHED entry. The BARCODE_SCAN step UI is functional with viewfinder overlay.

---

## Phase 4: User Story 2 — Barcode Scan with New Product (Priority: P1)

**Goal**: Scan an unknown barcode → capture product front image → capture nutrition facts image → create a QUEUED entry with UPC, both image paths, and extraction settings

**Independent Test**: Scan a barcode not previously logged → advance through product image and nutrition image steps → entry appears in daily summary with QUEUED state and both images saved

### Tests for User Story 2

- [x] T016 [P] [US2] Write capture flow state machine tests in `app/src/test/java/dev/nutting/snacktrack/ui/capture/CaptureFlowStateTest.kt`: given BARCODE_SCAN step with unknown barcode, when `onBarcodeDetected` called, then step advances to PRODUCT_IMAGE with scannedUpc set; given PRODUCT_IMAGE step, when image captured, then step advances to NUTRITION_IMAGE with productImageFilename set; given NUTRITION_IMAGE step, when image captured, then entry is created with both images and UPC; given mid-flow cancel, when back pressed, then session is discarded and no entry is created; given PRODUCT_IMAGE step, when back pressed, then step returns to BARCODE_SCAN and product image file is deleted

### Implementation for User Story 2

- [x] T017 [US2] Add `onProductImageCaptured(uri, context)` method to `CaptureViewModel` in `app/src/main/java/dev/nutting/snacktrack/ui/capture/CaptureViewModel.kt` — save image as `product_{timestamp}.jpg` to captures dir using `ImageCompressor.compressToBytes()`, store filename in `captureSession.productImageFilename`, advance step to `NUTRITION_IMAGE`
- [x] T018 [US2] Add `onNutritionImageCaptured(uri, context)` method to `CaptureViewModel` in `app/src/main/java/dev/nutting/snacktrack/ui/capture/CaptureViewModel.kt` — save image as `capture_{timestamp}.jpg`, create `FoodEntryEntity` with `upc = session.scannedUpc`, `productImagePath = session.productImageFilename`, `imagePath = nutritionFilename`, `extractionState = "QUEUED"` plus current provider/model/OCR/resolution settings, insert entry, increment capture count, reset session to BARCODE_SCAN
- [x] T019 [US2] Modify `CaptureScreen` in `app/src/main/java/dev/nutting/snacktrack/ui/capture/CaptureScreen.kt` to handle `PRODUCT_IMAGE` step: show step indicator (2/3), show "Take photo of product front" instruction text, show shutter FAB, bind `Preview + ImageCapture`, on shutter tap call `viewModel.onProductImageCaptured(uri, context)`
- [x] T020 [US2] Modify `CaptureScreen` to handle `NUTRITION_IMAGE` step: show step indicator (3/3), show "Take photo of nutrition facts" instruction text, show shutter FAB, on shutter tap call `viewModel.onNutritionImageCaptured(uri, context)`
- [x] T021 [US2] Add back navigation handling to `CaptureViewModel` — `onBackPressed()` method: if `NUTRITION_IMAGE`, revert to `PRODUCT_IMAGE`; if `PRODUCT_IMAGE`, delete product image file and revert to `BARCODE_SCAN`; if `BARCODE_SCAN`, signal navigate back to daily summary. Add `cancelSession()` for mid-flow cancel that deletes all captured image files from current session
- [x] T022 [US2] Modify `ExtractionProcessor.processEntry()` in `app/src/main/java/dev/nutting/snacktrack/domain/ExtractionProcessor.kt` to handle dual-image entries: if `productImagePath` is non-null, send product image to LLM with product-name-only prompt, then send nutrition image with existing nutrition prompt, merge results (product name from first, nutrition from second); if only `imagePath` exists, use existing single-image behavior
- [x] T023 [US2] Verify state machine tests pass: `./gradlew test --tests "*CaptureFlowStateTest*"`

**Checkpoint**: Full 3-step capture flow works for new products. Dual-image extraction produces both product name and nutrition data.

---

## Phase 5: User Story 3 — Skip Barcode (Priority: P2)

**Goal**: Skip the barcode step when no barcode is available → proceed directly to product image → nutrition image → create entry without UPC

**Independent Test**: Tap Skip on the barcode step → capture two photos → entry appears in daily summary with QUEUED state and no UPC

### Implementation for User Story 3

- [x] T024 [US3] Add `onSkipBarcode()` method to `CaptureViewModel` in `app/src/main/java/dev/nutting/snacktrack/ui/capture/CaptureViewModel.kt` — set `scannedUpc = null` in session, advance step to `PRODUCT_IMAGE`
- [x] T025 [US3] Add "Skip" button to the BARCODE_SCAN step UI in `app/src/main/java/dev/nutting/snacktrack/ui/capture/CaptureScreen.kt` — position at bottom of screen, 48dp minimum touch target, contentDescription "Skip barcode scanning", calls `viewModel.onSkipBarcode()` on tap

**Checkpoint**: Users without barcodes can complete the two-image capture flow. Entries created without UPC.

---

## Phase 6: User Story 4 — Document Scanner Pre-Processing (Priority: P2)

**Goal**: Automatically apply perspective correction and edge cropping to captured product and nutrition label images before saving

**Independent Test**: Capture a nutrition label at an angle → check logcat for "Detected quad with confidence..." → verify saved image is corrected (or raw if edges not detected)

### Tests for User Story 4

- [x] T026 [P] [US4] Write document preprocessor tests in `app/src/test/java/dev/nutting/snacktrack/domain/DocumentPreprocessorTest.kt`: given a bitmap with a clear rectangular region, when `detectQuad` called, then quadrilateral returned with confidence > 0.5; given a bitmap with no clear edges, when `detectQuad` called, then null returned; given a detected quad, when `correctPerspective` called, then output dimensions match expected rectangle; given an exception during preprocessing, when `preprocess` called, then original bitmap returned

### Implementation for User Story 4

- [x] T027 [US4] Create `DocumentPreprocessor` object in `app/src/main/java/dev/nutting/snacktrack/domain/DocumentPreprocessor.kt` — implement `preprocess(source: Bitmap): Bitmap` that calls `detectQuad()` then `correctPerspective()` if quad found, otherwise returns source; implement `detectQuad()` with grayscale conversion, downscale to ~500px, Sobel-like edge detection, quadrilateral finding, confidence scoring (area 10-90% of image, angles 60-120°, convex); implement `correctPerspective()` using `Matrix.setPolyToPoly()` per contract; log at DEBUG level for all outcomes, catch and log exceptions at ERROR level and fall back to raw image
- [x] T028 [US4] Integrate `DocumentPreprocessor` into image capture methods in `app/src/main/java/dev/nutting/snacktrack/ui/capture/CaptureViewModel.kt` — in `onProductImageCaptured()` and `onNutritionImageCaptured()`, after loading the raw bitmap with `ImageCompressor`, call `DocumentPreprocessor.preprocess(bitmap)` before writing to file
- [x] T029 [US4] Verify preprocessor tests pass: `./gradlew test --tests "*DocumentPreprocessorTest*"`

**Checkpoint**: Captured images are automatically perspective-corrected when edges are detected. Graceful fallback to raw image otherwise.

---

## Phase 7: Polish & Cross-Cutting Concerns

**Purpose**: Cleanup, deletion handling, accessibility, and final validation

- [x] T030 Update `productImagePath` deletion logic in `DailySummaryViewModel` or `ReviewViewModel` — when deleting a `FoodEntryEntity`, also delete the `productImagePath` file from captures dir if non-null, in `app/src/main/java/dev/nutting/snacktrack/ui/dailysummary/DailySummaryViewModel.kt` and `app/src/main/java/dev/nutting/snacktrack/ui/review/ReviewViewModel.kt`
- [x] T031 Remove the old single-capture `onImageCaptured(uri, context)` method from `CaptureViewModel` and its corresponding shutter button from `CaptureScreen` (FR-013: new flow fully replaces old flow) in `app/src/main/java/dev/nutting/snacktrack/ui/capture/CaptureViewModel.kt` and `app/src/main/java/dev/nutting/snacktrack/ui/capture/CaptureScreen.kt`
- [x] T032 Add step transition animations (shared axis) between capture steps in `app/src/main/java/dev/nutting/snacktrack/ui/capture/CaptureScreen.kt` — use `AnimatedContent` with `slideInHorizontally`/`slideOutHorizontally` for step transitions
- [x] T033 Verify accessibility: all new UI elements (step indicator, Skip button, viewfinder overlay, instruction text) have `contentDescription`, skip button meets 48dp minimum touch target, in `app/src/main/java/dev/nutting/snacktrack/ui/capture/CaptureScreen.kt`
- [x] T034 Run full lint check: `./gradlew lintDebug` — fix any new lint errors
- [x] T035 Run full test suite: `./gradlew test` — verify all tests pass
- [ ] T036 Run quickstart.md manual verification (requires device) checklist (known product short-circuit, new product flow, skip barcode, cancel mid-flow, document pre-processing, TalkBack)

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: No dependencies — can start immediately
- **Foundational (Phase 2)**: Depends on Setup completion — BLOCKS all user stories
- **User Story 1 (Phase 3)**: Depends on Foundational (Phase 2)
- **User Story 2 (Phase 4)**: Depends on User Story 1 (Phase 3) — reuses BarcodeAnalyzer, CaptureScreen step UI, and CameraX rebinding from US1
- **User Story 3 (Phase 5)**: Depends on User Story 2 (Phase 4) — adds Skip to existing step UI
- **User Story 4 (Phase 6)**: Depends on User Story 2 (Phase 4) — integrates into image capture methods from US2
- **Polish (Phase 7)**: Depends on all user stories being complete

### User Story Dependencies

- **US1 (P1)**: Depends only on Phase 2. Introduces BarcodeAnalyzer, barcode step UI, CameraX rebinding, known-product short-circuit.
- **US2 (P1)**: Depends on US1. Adds product image + nutrition image steps, dual-image capture, back navigation, ExtractionProcessor dual-image support.
- **US3 (P2)**: Depends on US2. Adds skip button to existing barcode step — small addition.
- **US4 (P2)**: Can run in parallel with US3 (after US2 is complete). Adds DocumentPreprocessor and integrates into capture methods.

### Parallel Opportunities per Phase

- **Phase 2**: T003 and T004 can be edited in parallel (different files). T007 depends on T003 (same file). T005+T006 depend on T003.
- **Phase 3**: T010 and T011 can run in parallel (different files).
- **Phase 4**: T016 can run in parallel with implementation tasks (different file).
- **Phase 5 and Phase 6**: Can run in parallel with each other (US3 touches CaptureScreen/CaptureViewModel, US4 touches new DocumentPreprocessor and different methods in CaptureViewModel).

---

## Parallel Example: Phase 3 (User Story 1)

```bash
# These can run in parallel (different files):
Task T010: "Write barcode lookup tests in app/src/test/.../BarcodeLookupTest.kt"
Task T011: "Create BarcodeAnalyzer in app/src/main/.../BarcodeAnalyzer.kt"
```

## Parallel Example: Phase 5 + Phase 6

```bash
# These phases can run in parallel after US2 is complete:
Phase 5 (US3): T024-T025 — Skip button (CaptureViewModel + CaptureScreen)
Phase 6 (US4): T026-T029 — DocumentPreprocessor (new file + CaptureViewModel methods)
# Note: T025 and T028 both touch CaptureViewModel/CaptureScreen — coordinate if running in parallel
```

---

## Implementation Strategy

### MVP First (User Stories 1 + 2)

1. Complete Phase 1: Setup (add ML Kit dependency)
2. Complete Phase 2: Foundational (schema + migration + types)
3. Complete Phase 3: US1 — Known product short-circuit via barcode
4. Complete Phase 4: US2 — Full 3-step capture for new products
5. **STOP and VALIDATE**: Test both flows end-to-end
6. Deploy/demo if ready — core feature is complete

### Incremental Delivery

1. Setup + Foundational → Schema ready
2. Add US1 → Barcode scanning + known product short-circuit (MVP!)
3. Add US2 → Full 3-step capture for new products
4. Add US3 + US4 in parallel → Skip button + document pre-processing
5. Polish → Cleanup, animations, accessibility, final validation

---

## Notes

- [P] tasks = different files, no dependencies
- [Story] label maps task to specific user story for traceability
- US1 and US2 are both P1 priority but US2 depends on US1's infrastructure
- US3 and US4 are both P2 and can be worked in parallel after US2
- The existing single-capture flow is removed in Phase 7 (T031) after all new capture paths are verified
- Commit after each task or logical group following Conventional Commits
