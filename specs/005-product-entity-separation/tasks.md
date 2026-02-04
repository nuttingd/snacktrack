# Tasks: Product/Item Entity Separation

**Input**: Design documents from `/specs/005-product-entity-separation/`
**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/

**Tests**: Included for data layer (migration, DAOs) and ViewModel state logic per constitution principles III (value-driven coverage) and VI (BDD spec-driven).

**Organization**: Tasks are grouped by user story to enable independent implementation and testing of each story.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies)
- **[Story]**: Which user story this task belongs to (e.g., US1, US2, US3)
- Include exact file paths in descriptions

---

## Phase 1: Setup

**Purpose**: No new project setup needed — this is an existing app. This phase is intentionally empty.

---

## Phase 2: Foundational (Data Layer — Entities, DAOs, Migration)

**Purpose**: Create the new two-entity data model, DAOs, and migration. ALL user stories depend on this phase completing first.

**CRITICAL**: No user story work can begin until this phase is complete.

### Entities

- [X] T001 [P] Create ProductEntity with all product/extraction fields per data-model.md in `app/src/main/java/dev/nutting/snacktrack/data/local/entity/ProductEntity.kt`
- [X] T002 [P] Create FoodItemEntity with productId FK, date, meal, servings per data-model.md in `app/src/main/java/dev/nutting/snacktrack/data/local/entity/FoodItemEntity.kt`
- [X] T003 [P] Create FoodItemWithProduct @Relation read model per data-model.md in `app/src/main/java/dev/nutting/snacktrack/data/local/entity/FoodItemWithProduct.kt`

### DAOs

- [X] T004 [P] Create ProductDao interface with all queries per contracts/README.md in `app/src/main/java/dev/nutting/snacktrack/data/local/dao/ProductDao.kt`
- [X] T005 [P] Create FoodItemDao interface with all queries (including DailyTotals JOIN) per contracts/README.md in `app/src/main/java/dev/nutting/snacktrack/data/local/dao/FoodItemDao.kt`

### Database & Migration

- [X] T006 Update SnackTrackDatabase to v8: register ProductEntity + FoodItemEntity, add productDao() + foodItemDao(), write MIGRATION_7_8 with UPC dedup logic per data-model.md migration steps in `app/src/main/java/dev/nutting/snacktrack/data/local/SnackTrackDatabase.kt`

### Tests

- [X] T007 [P] Write Migration7To8Test: test UPC dedup (ENRICHED preferred), non-UPC entries get own product, metadata preserved, image paths preserved, indices created in `app/src/test/java/dev/nutting/snacktrack/data/local/Migration7To8Test.kt`
- [X] T008 [P] Write ProductDaoTest: test insertProduct, UPC uniqueness constraint, getProductByUpc, searchProducts LIKE query, getQueuedProducts, enrichProduct, failProduct, requeueProduct in `app/src/test/java/dev/nutting/snacktrack/data/local/dao/ProductDaoTest.kt`
- [X] T009 [P] Write FoodItemDaoTest: test insertItem, getItemsWithProductByDate returns FoodItemWithProduct, getDailyTotals computes SUM(nutrition * servings), cascade delete when product deleted in `app/src/test/java/dev/nutting/snacktrack/data/local/dao/FoodItemDaoTest.kt`

### Domain & Wiring

- [X] T010 Refactor ExtractionProcessor to use ProductDao instead of FoodEntryDao: replace FoodEntryDao parameter with ProductDao, change processEntry to processProduct, rename currentEntryId to currentProductId, rename cancelEntry to cancelProduct, update all DAO calls in `app/src/main/java/dev/nutting/snacktrack/domain/ExtractionProcessor.kt`
- [X] T011 Update AppContainer: add productDao and foodItemDao properties, update ExtractionProcessor wiring to use productDao, add MIGRATION_7_8 to database builder in `app/src/main/java/dev/nutting/snacktrack/SnackTrackApp.kt`
- [X] T012 Delete old FoodEntryEntity.kt (`app/src/main/java/dev/nutting/snacktrack/data/local/entity/FoodEntryEntity.kt`) and FoodEntryDao.kt (`app/src/main/java/dev/nutting/snacktrack/data/local/dao/FoodEntryDao.kt`) — move Meal and EntrySource enums to a shared location or into ProductEntity.kt before deleting

**Checkpoint**: Foundation ready. `./gradlew test` should pass for data layer tests. User story implementation can now begin.

---

## Phase 3: User Story 7 — Data Migration Preserves Existing Entries (Priority: P1) 🎯 MVP

**Goal**: Existing users upgrade without losing any data. Migration deduplicates products by UPC.

**Independent Test**: Create a v7 database with known entries (shared UPCs, non-UPC entries, various extraction states), run migration, verify all entries preserved with correct product references.

**Note**: This story is fully implemented by Phase 2 (T006, T007). The migration code and tests are foundational. This phase validates the acceptance scenarios are covered.

- [X] T013 [US7] Verify Migration7To8Test covers all acceptance scenarios: (1) shared UPC with ENRICHED+FAILED picks ENRICHED, (2) non-UPC entries each get own product, (3) extraction metadata preserved on product, (4) image paths preserved, (5) daily log shows same data post-migration in `app/src/test/java/dev/nutting/snacktrack/data/local/Migration7To8Test.kt`

**Checkpoint**: Migration is verified. Existing users can safely upgrade.

---

## Phase 4: User Story 2 — New Product Capture and Consumption Logging (Priority: P1)

**Goal**: User scans new barcode (or skips), captures images, system creates product + item, extraction runs on product.

**Independent Test**: Scan a new barcode, capture product and nutrition images, verify product created with QUEUED state, item references it, extraction enriches the product, daily log updates.

### Implementation

- [X] T014 [US2] Update CaptureViewModel to create ProductEntity + FoodItemEntity on nutrition image capture: insert ProductEntity with extraction fields, then insert FoodItemEntity referencing productId, for both new UPC and skip-barcode flows in `app/src/main/java/dev/nutting/snacktrack/ui/capture/CaptureViewModel.kt`
- [X] T015 [US2] Update CaptureViewModel barcode detection: use productDao.getProductByUpc() instead of foodEntryDao.getLatestEnrichedByUpc(), only match ENRICHED products in `app/src/main/java/dev/nutting/snacktrack/ui/capture/CaptureViewModel.kt`
- [X] T016 [US2] Write CaptureFlowStateTest for new product flow: given new UPC, when nutrition image captured, then ProductEntity inserted with QUEUED state and FoodItemEntity references it in `app/src/test/java/dev/nutting/snacktrack/ui/capture/CaptureFlowStateTest.kt`

**Checkpoint**: New products can be created via capture flow. Extraction processes them at the product level.

---

## Phase 5: User Story 1 — Instant Re-logging of Known Products via Barcode (Priority: P1)

**Goal**: Scanning a known enriched product's barcode instantly creates a consumption entry with no capture flow.

**Independent Test**: Scan a barcode for a previously enriched product, verify new FoodItemEntity is created referencing existing product, navigates back immediately.

**Note**: Depends on T015 (barcode lookup refactor from Phase 4).

### Implementation

- [X] T017 [US1] Update CaptureViewModel known-product short-circuit: when productDao.getProductByUpc returns ENRICHED product, create FoodItemEntity referencing product.id (not copying fields), navigate back in `app/src/main/java/dev/nutting/snacktrack/ui/capture/CaptureViewModel.kt`
- [X] T018 [US1] Update BarcodeLookupTest: given enriched product exists for UPC, when barcode detected, then FoodItemEntity created with correct productId and no capture flow launched; given FAILED product exists, then treated as new product in `app/src/test/java/dev/nutting/snacktrack/ui/capture/BarcodeLookupTest.kt`

**Checkpoint**: Known products can be instantly re-logged via barcode scan.

---

## Phase 6: User Story 3 — Daily Log Displays Product-Based Entries (Priority: P1)

**Goal**: Daily summary screen shows entries with product data (name, image, macros * servings) from the joined FoodItemWithProduct model.

**Independent Test**: Navigate to a date with entries, verify product names, product images as thumbnails, serving-adjusted macros, and correct daily totals.

### Implementation

- [X] T019 [US3] Update DailySummaryViewModel to use FoodItemDao: replace foodEntryDao calls with foodItemDao.getItemsWithProductByDate and foodItemDao.getDailyTotals, adapt UiState to use FoodItemWithProduct, update delete/retry/reprocess to operate on products via productDao in `app/src/main/java/dev/nutting/snacktrack/ui/dailysummary/DailySummaryViewModel.kt`
- [X] T020 [US3] Update DailySummaryScreen to use FoodItemWithProduct: change EntryRow to accept FoodItemWithProduct, display product.productImagePath as thumbnail, show product.productName, compute macros as product.calories * item.servings, show product.extractionState for status indicators in `app/src/main/java/dev/nutting/snacktrack/ui/dailysummary/DailySummaryScreen.kt`
- [X] T021 [US3] Update DailySummaryViewModelTest: adapt tests to use FoodItemWithProduct, verify daily totals computed as SUM(product.nutrition * item.servings) in `app/src/test/java/dev/nutting/snacktrack/ui/dailysummary/DailySummaryViewModelTest.kt`

**Checkpoint**: Daily log correctly displays product-based entries with serving-adjusted nutrition.

---

## Phase 7: User Story 4 — Edit Product Nutrition, UPC, and Images (Priority: P2)

**Goal**: User can view and edit product nutrition, UPC barcode, and images. The product screen shows two image slots (product photo and nutrition label) that can be added, replaced, or removed via the device camera. Changes propagate to all consumption entries referencing that product.

**Independent Test**: Edit a product's calories, UPC, and images on the product screen, return to daily log, verify all entries for that product show updated values and that the images and UPC persist after save.

### Infrastructure (FileProvider)

- [X] T022a [P] [US4] Create file_paths.xml for FileProvider camera URI support in `app/src/main/res/xml/file_paths.xml`
- [X] T022b [P] [US4] Register FileProvider in AndroidManifest.xml with authorities="${applicationId}.fileprovider" in `app/src/main/AndroidManifest.xml`

### Implementation

- [X] T022 [P] [US4] Create ProductViewModel: load product by ID via productDao.getProductByIdFlow, edit fields (name, servingSize, calories, protein, carbs, fat), validate, save via productDao.updateProduct, support reprocess via productDao.requeueProduct, support delete via productDao.deleteProduct in `app/src/main/java/dev/nutting/snacktrack/ui/product/ProductViewModel.kt`
- [X] T022c [US4] Add updateUpc(upc: String) to ProductViewModel for editable UPC field in `app/src/main/java/dev/nutting/snacktrack/ui/product/ProductViewModel.kt`
- [X] T022d [US4] Add updateProductImage(uri: Uri, context: Context) and updateNutritionImage(uri: Uri, context: Context) to ProductViewModel — load via ImageCompressor, preprocess via DocumentPreprocessor, compress, save to capturesDir, delete old file in `app/src/main/java/dev/nutting/snacktrack/ui/product/ProductViewModel.kt`
- [X] T022e [US4] Add removeProductImage() and removeNutritionImage() to ProductViewModel — clear state, delete file from disk in `app/src/main/java/dev/nutting/snacktrack/ui/product/ProductViewModel.kt`
- [X] T022f [US4] Update ProductViewModel save() to persist upc and image paths in both create and update paths in `app/src/main/java/dev/nutting/snacktrack/ui/product/ProductViewModel.kt`
- [X] T023 [P] [US4] Create ProductScreen: Scaffold with TopAppBar (back, delete), editable OutlinedTextFields for nutrition, product/nutrition image display via AsyncImage, ExtractionInfoCard showing provider/model/OCR/GPU, ReprocessButton for re-queuing, save Button in `app/src/main/java/dev/nutting/snacktrack/ui/product/ProductScreen.kt`
- [X] T023a [US4] Add editable UPC OutlinedTextField to ProductScreen (always visible, not gated on state.upc != null) in `app/src/main/java/dev/nutting/snacktrack/ui/product/ProductScreen.kt`
- [X] T023b [US4] Create ImageSlot composable: clickable Card with image or placeholder, camera overlay icon, remove (X) button in `app/src/main/java/dev/nutting/snacktrack/ui/product/ProductScreen.kt`
- [X] T023c [US4] Add two rememberLauncherForActivityResult(TakePicture) launchers and createTempUri() using FileProvider to ProductScreen in `app/src/main/java/dev/nutting/snacktrack/ui/product/ProductScreen.kt`
- [X] T023d [US4] Replace single image display with Row of two ImageSlot composables (Product Photo, Nutrition Label) in ProductEditorContent in `app/src/main/java/dev/nutting/snacktrack/ui/product/ProductScreen.kt`
- [X] T024 [US4] Write ProductViewModelTest: given product loaded, when calories updated and saved, then productDao.updateProduct called; given reprocess triggered, then productDao.requeueProduct called in `app/src/test/java/dev/nutting/snacktrack/ui/product/ProductViewModelTest.kt`

**Checkpoint**: Products can be viewed and edited including UPC and images. Changes propagate via the JOIN to all referencing entries. Old image files are deleted when replaced or removed.

---

## Phase 8: User Story 5 — Item Detail with Editable Consumption Fields (Priority: P2)

**Goal**: User taps a daily log entry and can edit date, meal, servings while viewing product info read-only. "View Product" navigates to product screen.

**Independent Test**: Tap entry, change servings from 1 to 2, save, verify daily log shows doubled nutrition values.

### Implementation

- [X] T025 [P] [US5] Create ItemDetailViewModel: load FoodItemEntity by ID, load associated ProductEntity via productDao, expose editable date/meal/servings, save via foodItemDao.updateItem, expose navigation to product screen in `app/src/main/java/dev/nutting/snacktrack/ui/itemdetail/ItemDetailViewModel.kt`
- [X] T026 [P] [US5] Create ItemDetailScreen: Scaffold with TopAppBar (back), read-only product info Card (name, image, nutrition), editable OutlinedTextFields for servings, FilterChips for meal, date display, "View Product" TextButton, save Button in `app/src/main/java/dev/nutting/snacktrack/ui/itemdetail/ItemDetailScreen.kt`
- [X] T027 [US5] Write ItemDetailViewModelTest: given item loaded, when servings changed and saved, then foodItemDao.updateItem called with new servings; product data remains unchanged in `app/src/test/java/dev/nutting/snacktrack/ui/itemdetail/ItemDetailViewModelTest.kt`

**Checkpoint**: Consumption entries can be edited independently of product data.

---

## Phase 9: User Story 6 — Manual Entry via Product Picker (Priority: P3)

**Goal**: User can manually create a consumption entry by searching existing products or creating a new one.

**Independent Test**: Tap manual entry, search for product, select it, choose meal and servings, verify entry appears in daily log.

### Implementation

- [X] T028 [P] [US6] Create ProductPickerViewModel: observe productDao.searchProducts(query) as user types, expose selected product, support "Create New" action in `app/src/main/java/dev/nutting/snacktrack/ui/productpicker/ProductPickerViewModel.kt`
- [X] T029 [P] [US6] Create ProductPickerScreen: Scaffold with TopAppBar (back), SearchBar/OutlinedTextField for query, LazyColumn of product results showing name + macros, "Create New Product" button at bottom, on select navigates with productId in `app/src/main/java/dev/nutting/snacktrack/ui/productpicker/ProductPickerScreen.kt`
- [X] T030 [US6] Update ProductViewModel to support create mode: when no productId passed, start with empty fields and source=MANUAL, on save insert new ProductEntity via productDao.insertProduct, return new productId in `app/src/main/java/dev/nutting/snacktrack/ui/product/ProductViewModel.kt`
- [X] T030a [US6] Wire capturesDir to ProductViewModel in product_create route so camera capture works for new products in `app/src/main/java/dev/nutting/snacktrack/ui/navigation/SnackTrackNavigation.kt`

**Checkpoint**: Manual entry flow works end-to-end — search, select or create product (with optional images via camera), create consumption entry.

---

## Phase 10: Navigation & Cleanup

**Purpose**: Wire all new screens into navigation, remove old routes and files.

### Navigation

- [X] T031 Update SnackTrackNavigation: add routes for item/{itemId}, product/{productId}, product_picker, and manual_item/{productId}; create ViewModels with container dependencies; remove old review/{source} and edit/{entryId} routes in `app/src/main/java/dev/nutting/snacktrack/ui/navigation/SnackTrackNavigation.kt`
- [X] T032 Update DailySummaryScreen navigation callbacks: change onNavigateToEntry(entryId) to navigate to item/{itemId}, change onNavigateToManualEntry to navigate to product_picker in `app/src/main/java/dev/nutting/snacktrack/ui/dailysummary/DailySummaryScreen.kt`

### Cleanup Notes

> **Note**: ReviewViewModel.kt and ReviewScreen.kt are retained — still used by manual_item and edit legacy routes; will be removed when those routes are fully migrated.
>
> **Note**: FoodEntryDaoTest.kt already deleted; ReviewViewModelTest.kt retained (tests still-existing ReviewViewModel with new ProductDao/FoodItemDao).

---

## Phase 11: Polish & Verification

**Purpose**: Build verification, lint, final checks.

- [X] T035 Run `./gradlew assembleDebug` and fix any compilation errors
- [X] T036 Run `./gradlew test` and fix any failing tests
- [X] T037 Run `./gradlew lintDebug` and fix any lint errors
- [ ] T038 Run quickstart.md manual verification steps: barcode re-scan, new product capture, product edit propagation, manual entry via picker
- [ ] T039 Manual verification of image/UPC editing (US4 scenarios 4-7): create new product → set UPC, take product photo, take nutrition label → save → all persisted; edit existing product → change UPC, replace images → old files deleted, new paths saved; tap remove (X) on image → image cleared; product with no images → placeholder cards shown with "Add photo" prompt
- [ ] T040 TalkBack verification of new screens per constitution Quality Gates: enable TalkBack, navigate ProductScreen (verify image slots, UPC field, nutrition fields, reprocess button are announced), navigate ItemDetailScreen (verify servings field, meal chips, View Product button), navigate ProductPickerScreen (verify search field, product list items, Create New button)

---

## Dependencies & Execution Order

### Phase Dependencies

- **Phase 2 (Foundational)**: No dependencies — start immediately. BLOCKS all user stories.
- **Phase 3 (US7 - Migration)**: Depends on Phase 2 (T006, T007). Validates migration coverage.
- **Phase 4 (US2 - New Capture)**: Depends on Phase 2. Creates products via capture flow.
- **Phase 5 (US1 - Instant Re-log)**: Depends on Phase 4 (T015 barcode lookup refactor).
- **Phase 6 (US3 - Daily Log)**: Depends on Phase 2. Can run in parallel with Phases 4/5.
- **Phase 7 (US4 - Product Edit)**: Depends on Phase 2. Can run in parallel with Phases 4/5/6.
- **Phase 8 (US5 - Item Detail)**: Depends on Phase 2. Can run in parallel with Phases 4/5/6/7.
- **Phase 9 (US6 - Product Picker)**: Depends on Phase 7 (T022 ProductViewModel for create mode).
- **Phase 10 (Navigation)**: Depends on all user story phases completing.
- **Phase 11 (Polish)**: Depends on Phase 10.

### User Story Dependencies

- **US7 (Migration)**: Fully covered by Phase 2 foundational tasks. No story dependencies.
- **US2 (New Capture)**: Depends only on Phase 2 foundation.
- **US1 (Instant Re-log)**: Depends on US2 (barcode lookup refactor in CaptureViewModel).
- **US3 (Daily Log)**: Depends only on Phase 2 foundation.
- **US4 (Product Edit)**: Depends only on Phase 2 foundation.
- **US5 (Item Detail)**: Depends only on Phase 2 foundation.
- **US6 (Product Picker)**: Depends on US4 (ProductViewModel create mode).

### Parallel Opportunities

Within Phase 2:
- T001, T002, T003 (entities) can run in parallel
- T004, T005 (DAOs) can run in parallel
- T007, T008, T009 (tests) can run in parallel

Across user story phases (after Phase 2):
- Phase 4 (US2), Phase 6 (US3), Phase 7 (US4), Phase 8 (US5) can all start in parallel
- Phase 5 (US1) waits for Phase 4
- Phase 9 (US6) waits for Phase 7

---

## Parallel Example: Phase 2 Foundation

```
# Launch all entity files together:
Task: "Create ProductEntity in entity/ProductEntity.kt"
Task: "Create FoodItemEntity in entity/FoodItemEntity.kt"
Task: "Create FoodItemWithProduct in entity/FoodItemWithProduct.kt"

# Then launch both DAOs together:
Task: "Create ProductDao in dao/ProductDao.kt"
Task: "Create FoodItemDao in dao/FoodItemDao.kt"

# Then launch all tests together:
Task: "Write Migration7To8Test"
Task: "Write ProductDaoTest"
Task: "Write FoodItemDaoTest"
```

## Parallel Example: After Foundation

```
# Launch independent user story phases in parallel:
Task: Phase 4 (US2 - Capture Flow)
Task: Phase 6 (US3 - Daily Log)
Task: Phase 7 (US4 - Product Edit)
Task: Phase 8 (US5 - Item Detail)
```

---

## Implementation Strategy

### MVP First (US7 + US2 + US1 + US3)

1. Complete Phase 2: Foundational (entities, DAOs, migration, ExtractionProcessor, wiring)
2. Complete Phase 3: Validate migration (US7)
3. Complete Phase 4: New product capture (US2)
4. Complete Phase 5: Instant barcode re-log (US1)
5. Complete Phase 6: Daily log display (US3)
6. **STOP and VALIDATE**: All P1 stories functional, app is usable end-to-end

### Incremental Delivery

1. Foundation + US7 → Migration safe, data layer works
2. Add US2 + US1 → Capture and barcode flows work
3. Add US3 → Daily log works → **App is fully usable (MVP!)**
4. Add US4 → Product editing adds quality-of-life
5. Add US5 → Item detail adds consumption editing
6. Add US6 → Manual entry via picker adds convenience
7. Navigation + Polish → Full feature complete

---

## Notes

- [P] tasks = different files, no dependencies
- [Story] label maps task to specific user story for traceability
- Each user story should be independently completable and testable
- Commit after each task or logical group using conventional commits
- Stop at any checkpoint to validate story independently
- The Meal and EntrySource enums currently live in FoodEntryEntity.kt — T012 must relocate them before deletion
- **Image/UPC Editing (added 2026-02-04)**: Tasks T022a-T022f, T023a-T023d, T030a cover the new image/UPC editing capabilities per spec FR-016/FR-017 and US4 scenarios 4-7, US6 scenario 5. These tasks are marked complete as the implementation is done.
