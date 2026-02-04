# Implementation Plan: Product/Item Entity Separation

**Branch**: `005-product-entity-separation` | **Date**: 2026-02-04 | **Spec**: [spec.md](spec.md)
**Input**: Feature specification from `/specs/005-product-entity-separation/spec.md`

## Summary

Split the monolithic `FoodEntryEntity` into two entities: `ProductEntity` (reusable product record with nutrition, images, extraction state) and `FoodItemEntity` (consumption instance with date, meal, servings, foreign key to product). This enables instant re-logging of known products via barcode, shared product editing that propagates to all consumption entries, and a product picker for manual entry. Requires a v7→v8 Room migration with UPC-based deduplication, refactoring the ExtractionProcessor to operate on products, and new UI screens for product editing, item detail, and product picking.

**Image/UPC Editing Enhancement (added 2026-02-04)**: The ProductScreen now supports editable UPC barcodes and camera-based image capture for both product photos and nutrition labels. Users can add, replace, or remove images from any product (including manually created ones). This makes manual products fully equivalent to captured products.

## Technical Context

**Language/Version**: Kotlin (managed by Kotlin Gradle Plugin 2.2.10)
**Primary Dependencies**: Jetpack Compose, Material 3, Room (SQLite), CameraX, ML Kit Barcode Scanning, Coil (image loading), Ktor, DataStore, FileProvider (for camera intents)
**Storage**: Room SQLite (local database), `getExternalFilesDir("captures")` for JPEG images
**Testing**: JUnit 4 + Robolectric (local JVM tests)
**Target Platform**: Android (minSdk 28, targetSdk 36, compileSdk 36)
**Project Type**: Single-module Android app (`app/`)
**Performance Goals**: Barcode re-scan instant (<1s), daily log renders without lag
**Constraints**: Offline-capable (all data local), migration must be lossless
**Scale/Scope**: Single-user app, hundreds of products/entries typical

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Principle | Status | Notes |
|-----------|--------|-------|
| I. MVVM-Compose Single Module | PASS | All UI in Compose, single `app/` module, state via UiState data classes, new ViewModels follow same pattern |
| II. Simplicity & No Premature Abstraction | PASS | No DI framework, manual AppContainer, no Repository layer (DAOs used directly), no new abstractions introduced |
| III. Test Coverage — Value Over Volume | PASS | Tests target migration correctness, DAO queries, ViewModel state transitions — all real failure modes |
| IV. Conventional Commits & Semantic Release | PASS | Will follow conventional commits throughout |
| V. Accessibility-First | PASS | New screens will include contentDescription, semantics blocks, 48dp touch targets |
| VI. BDD Spec-Driven Development | PASS | Implementation driven by spec acceptance scenarios, tests named as specifications |
| VII. Polished Material Design UX | PASS | New screens use M3 components (TopAppBar, Card, FilterChip, FAB, OutlinedTextField), proper loading/empty/error states |
| VIII. Debuggable Error Handling | PASS | All catch blocks log with Log.e(), extraction errors logged before emitting, no silent swallowing |

**Pre-design gate**: PASSED — no violations.

## Project Structure

### Documentation (this feature)

```text
specs/005-product-entity-separation/
├── spec.md
├── plan.md              # This file
├── research.md          # Phase 0 output
├── data-model.md        # Phase 1 output
├── quickstart.md        # Phase 1 output
├── contracts/
│   └── README.md        # DAO contract definitions
├── checklists/
│   └── requirements.md  # Spec quality checklist
└── tasks.md             # Phase 2 output (/speckit.tasks)
```

### Source Code (repository root)

```text
app/src/main/java/dev/nutting/snacktrack/
├── data/
│   └── local/
│       ├── entity/
│       │   ├── ProductEntity.kt          # NEW
│       │   ├── FoodItemEntity.kt         # NEW
│       │   └── FoodItemWithProduct.kt    # NEW
│       ├── dao/
│       │   ├── ProductDao.kt             # NEW
│       │   └── FoodItemDao.kt            # NEW
│       └── SnackTrackDatabase.kt         # MODIFIED (v8, new entities/DAOs, MIGRATION_7_8)
├── domain/
│   └── ExtractionProcessor.kt            # MODIFIED (ProductDao instead of FoodEntryDao)
├── ui/
│   ├── capture/
│   │   └── CaptureViewModel.kt           # MODIFIED (create Product + FoodItem)
│   ├── dailysummary/
│   │   ├── DailySummaryViewModel.kt      # MODIFIED (FoodItemDao, FoodItemWithProduct)
│   │   └── DailySummaryScreen.kt         # MODIFIED (product images, FoodItemWithProduct)
│   ├── product/
│   │   ├── ProductViewModel.kt           # NEW (includes updateUpc, updateProductImage, updateNutritionImage, removeProductImage, removeNutritionImage)
│   │   └── ProductScreen.kt              # NEW (ImageSlot composable, camera launchers via FileProvider)
│   ├── itemdetail/
│   │   ├── ItemDetailViewModel.kt        # NEW
│   │   └── ItemDetailScreen.kt           # NEW
│   ├── productpicker/
│   │   ├── ProductPickerViewModel.kt     # NEW
│   │   └── ProductPickerScreen.kt        # NEW
│   └── navigation/
│       └── SnackTrackNavigation.kt       # MODIFIED (new routes, new VMs, capturesDir wiring for product_create)
└── SnackTrackApp.kt                      # MODIFIED (AppContainer wiring)

app/src/main/res/xml/
└── file_paths.xml                        # NEW (FileProvider paths for camera intents)

app/src/main/AndroidManifest.xml          # MODIFIED (FileProvider registration)

app/src/test/java/dev/nutting/snacktrack/
├── data/local/
│   ├── Migration7To8Test.kt              # NEW
│   └── dao/
│       ├── ProductDaoTest.kt             # NEW
│       └── FoodItemDaoTest.kt            # NEW
├── ui/
│   ├── capture/
│   │   └── BarcodeLookupTest.kt          # MODIFIED
│   ├── dailysummary/
│   │   └── DailySummaryViewModelTest.kt  # MODIFIED
│   ├── product/
│   │   └── ProductViewModelTest.kt       # NEW
│   └── itemdetail/
│       └── ItemDetailViewModelTest.kt    # NEW
```

**Files to DELETE**:
- `app/src/main/java/dev/nutting/snacktrack/data/local/entity/FoodEntryEntity.kt`
- `app/src/main/java/dev/nutting/snacktrack/data/local/dao/FoodEntryDao.kt`
- `app/src/main/java/dev/nutting/snacktrack/ui/review/ReviewViewModel.kt`
- `app/src/main/java/dev/nutting/snacktrack/ui/review/ReviewScreen.kt`
- `app/src/test/java/dev/nutting/snacktrack/data/local/dao/FoodEntryDaoTest.kt`
- `app/src/test/java/dev/nutting/snacktrack/ui/review/ReviewViewModelTest.kt`

**Structure Decision**: Single-module Android app. New features are organized by package within `app/src/main/`. This matches the existing project structure and constitution principle I (single Gradle module, feature separation through packages).

## Complexity Tracking

| Deviation | Justification | Simpler Alternative Rejected Because |
|-----------|---------------|-------------------------------------|
| `ProductViewModel.updateProductImage(uri, context)` receives Context parameter | Context is passed per-call from composable, not held as a field. Required for `ImageCompressor.loadBitmap()` which needs ContentResolver. | Using Application context from AppContainer would require plumbing it through the ViewModel constructor for a single use case. Per-call passing is cleaner and doesn't violate the spirit of constitution I (no held references). |

All other design decisions follow existing patterns with no violations.

## Implementation Phases

### Phase 1: Data Layer — Entities, DAOs, Migration

**Spec stories**: US-7 (migration), US-1/US-2 (data foundation)

1. Create `ProductEntity.kt` with all product/extraction fields
2. Create `FoodItemEntity.kt` with productId FK, date, meal, servings
3. Create `FoodItemWithProduct.kt` with @Embedded + @Relation
4. Create `ProductDao.kt` with all queries from contracts
5. Create `FoodItemDao.kt` with all queries from contracts (including DailyTotals JOIN)
6. Update `SnackTrackDatabase.kt`: bump to v8, register new entities/DAOs, add `MIGRATION_7_8`
7. Write `Migration7To8Test.kt` — test dedup logic, data preservation, index creation
8. Write `ProductDaoTest.kt` — test UPC uniqueness, search, extraction state queries
9. Write `FoodItemDaoTest.kt` — test daily query, totals, cascade delete

### Phase 2: Domain Layer — ExtractionProcessor Refactor

**Spec stories**: US-2 (extraction runs on product)

1. Refactor `ExtractionProcessor.kt`: replace `FoodEntryDao` with `ProductDao`, process products not entries
2. Rename `currentEntryId` → `currentProductId`, `cancelEntry()` → `cancelProduct()`
3. Update `AppContainer` in `SnackTrackApp.kt`: add `productDao`, `foodItemDao`, update ExtractionProcessor wiring
4. Delete `FoodEntryDao.kt` and `FoodEntryEntity.kt`

### Phase 3: Product Screen with Image/UPC Editing

**Spec stories**: US-4 (edit product nutrition, UPC, and images — scenarios 1-7)

1. Create `file_paths.xml` for FileProvider camera URI support
2. Register FileProvider in `AndroidManifest.xml`
3. Create `ProductViewModel.kt`: load product by ID, edit fields (including UPC), save, reprocess, delete
   - Add `updateUpc(upc: String)` for editable UPC field
   - Add `updateProductImage(uri: Uri, context: Context)` — load, preprocess, compress, save, delete old
   - Add `updateNutritionImage(uri: Uri, context: Context)` — same flow
   - Add `removeProductImage()` / `removeNutritionImage()` — clear state, delete file
   - Update `save()` to persist UPC and image paths in both create and update paths
4. Create `ProductScreen.kt`: editable nutrition fields, editable UPC field, two `ImageSlot` composables, extraction metadata, reprocess button
   - `ImageSlot`: clickable card with image or placeholder, camera overlay, remove button
   - Two `rememberLauncherForActivityResult(TakePicture)` launchers
   - `createTempUri()` using FileProvider
5. Write `ProductViewModelTest.kt`

### Phase 4: Item Detail Screen

**Spec stories**: US-5 (item detail with editable consumption fields)

1. Create `ItemDetailViewModel.kt`: load item with product, edit date/meal/servings, save
2. Create `ItemDetailScreen.kt`: editable consumption fields, read-only product display, "View Product" button
3. Write `ItemDetailViewModelTest.kt`

### Phase 5: Daily Summary Refactor

**Spec stories**: US-3 (daily log displays product-based entries)

1. Update `DailySummaryViewModel.kt`: use `FoodItemDao`, `FoodItemWithProduct`, product-level operations
2. Update `DailySummaryScreen.kt`: display product images, adapt to `FoodItemWithProduct` structure
3. Update `DailySummaryViewModelTest.kt`

### Phase 6: Capture Flow Update

**Spec stories**: US-1 (instant re-logging), US-2 (new product capture)

1. Update `CaptureViewModel.kt`: use `ProductDao` for UPC lookup, create `ProductEntity` + `FoodItemEntity`
2. Update `BarcodeLookupTest.kt`

### Phase 7: Manual Entry + Product Picker + Navigation

**Spec stories**: US-6 (manual entry via product picker — scenarios 1-5)

1. Create `ProductPickerViewModel.kt`: search products, select existing
2. Create `ProductPickerScreen.kt`: searchable list, "Create New" option
3. Update `SnackTrackNavigation.kt`:
   - New routes (item_detail, product, product_picker, manual_item)
   - Remove old routes (review, edit)
   - Pass `capturesDir` to ProductViewModel in `product_create` route (for image capture on new products)
4. Delete `ReviewViewModel.kt`, `ReviewScreen.kt`, old test files

### Phase 8: Polish & Verification

1. Delete old `FoodEntryDaoTest.kt`, `ReviewViewModelTest.kt`
2. Run `./gradlew assembleDebug` — verify zero errors
3. Run `./gradlew test` — verify all tests pass
4. Run `./gradlew lintDebug` — verify zero errors

## Post-Design Constitution Re-Check

| Principle | Status | Notes |
|-----------|--------|-------|
| I. MVVM-Compose Single Module | PASS | All new code in `app/` module, new VMs follow UiState pattern |
| II. Simplicity & No Premature Abstraction | PASS | DAOs used directly by VMs, no Repository layer, no new interfaces beyond Room DAOs. Image processing reuses existing `ImageCompressor` and `DocumentPreprocessor` utilities. |
| III. Test Coverage — Value Over Volume | PASS | Migration test (critical), DAO tests (data integrity), VM tests (state logic) — all protect real failure modes |
| IV. Conventional Commits & Semantic Release | PASS | Will use `feat(data):`, `refactor(domain):`, `feat(ui):` scopes |
| V. Accessibility-First | PASS | New screens will include semantics from initial implementation. ImageSlot has contentDescription for label and remove button. |
| VI. BDD Spec-Driven Development | PASS | Each phase maps to spec user stories, tests trace to acceptance scenarios |
| VII. Polished Material Design UX | PASS | ProductScreen and ItemDetailScreen use M3 components, loading/empty/error states. ImageSlot uses Card with proper tap targets. |
| VIII. Debuggable Error Handling | PASS | ExtractionProcessor already logs thoroughly, pattern maintained in refactor. Image processing failures return null (graceful degradation). |

**Post-design gate**: PASSED — no violations.
