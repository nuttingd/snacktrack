# Quickstart: Product/Item Entity Separation

**Feature Branch**: `005-product-entity-separation`

## Prerequisites

- JDK 21
- Android SDK 36
- Android device/emulator (API 28+)

## Build & Test

```sh
# Build debug APK
./gradlew assembleDebug

# Run unit tests (includes migration tests)
./gradlew test

# Run lint
./gradlew lintDebug
```

## Key Implementation Areas

### Data Layer (Phase 1)

New files to create:
- `app/src/main/java/dev/nutting/snacktrack/data/local/entity/ProductEntity.kt`
- `app/src/main/java/dev/nutting/snacktrack/data/local/entity/FoodItemEntity.kt`
- `app/src/main/java/dev/nutting/snacktrack/data/local/entity/FoodItemWithProduct.kt`
- `app/src/main/java/dev/nutting/snacktrack/data/local/dao/ProductDao.kt`
- `app/src/main/java/dev/nutting/snacktrack/data/local/dao/FoodItemDao.kt`

Files to modify:
- `app/src/main/java/dev/nutting/snacktrack/data/local/SnackTrackDatabase.kt` (v7→v8, new entities/DAOs)

### Domain Layer (Phase 2)

Files to modify:
- `app/src/main/java/dev/nutting/snacktrack/domain/ExtractionProcessor.kt` (ProductDao instead of FoodEntryDao)
- `app/src/main/java/dev/nutting/snacktrack/SnackTrackApp.kt` (AppContainer wiring)

### UI Layer (Phases 3-7)

New files:
- `app/src/main/java/dev/nutting/snacktrack/ui/product/ProductViewModel.kt`
- `app/src/main/java/dev/nutting/snacktrack/ui/product/ProductScreen.kt`
- `app/src/main/java/dev/nutting/snacktrack/ui/itemdetail/ItemDetailViewModel.kt`
- `app/src/main/java/dev/nutting/snacktrack/ui/itemdetail/ItemDetailScreen.kt`
- `app/src/main/java/dev/nutting/snacktrack/ui/productpicker/ProductPickerViewModel.kt`
- `app/src/main/java/dev/nutting/snacktrack/ui/productpicker/ProductPickerScreen.kt`

Files to modify:
- `app/src/main/java/dev/nutting/snacktrack/ui/capture/CaptureViewModel.kt`
- `app/src/main/java/dev/nutting/snacktrack/ui/dailysummary/DailySummaryViewModel.kt`
- `app/src/main/java/dev/nutting/snacktrack/ui/dailysummary/DailySummaryScreen.kt`
- `app/src/main/java/dev/nutting/snacktrack/ui/navigation/SnackTrackNavigation.kt`

Files to delete:
- `app/src/main/java/dev/nutting/snacktrack/data/local/entity/FoodEntryEntity.kt`
- `app/src/main/java/dev/nutting/snacktrack/data/local/dao/FoodEntryDao.kt`
- `app/src/main/java/dev/nutting/snacktrack/ui/review/ReviewViewModel.kt`
- `app/src/main/java/dev/nutting/snacktrack/ui/review/ReviewScreen.kt`

### Tests

New test files:
- `app/src/test/java/dev/nutting/snacktrack/data/local/Migration7To8Test.kt`
- `app/src/test/java/dev/nutting/snacktrack/data/local/dao/ProductDaoTest.kt`
- `app/src/test/java/dev/nutting/snacktrack/data/local/dao/FoodItemDaoTest.kt`

Files to modify:
- `app/src/test/java/dev/nutting/snacktrack/data/local/MigrationTest.kt` (may merge or extend)
- `app/src/test/java/dev/nutting/snacktrack/ui/capture/BarcodeLookupTest.kt`
- `app/src/test/java/dev/nutting/snacktrack/ui/dailysummary/DailySummaryViewModelTest.kt`
- `app/src/test/java/dev/nutting/snacktrack/ui/review/ReviewViewModelTest.kt` (replace with new VM tests)

## Verification Steps

1. `./gradlew assembleDebug` — zero errors
2. `./gradlew test` — all tests pass
3. `./gradlew lintDebug` — zero errors
4. Manual: Install on device with existing data, verify migration preserves entries
5. Manual: Scan known barcode → instant entry creation
6. Manual: Scan new barcode → capture flow → extraction → daily log update
7. Manual: Edit product → changes reflected in all referencing entries
8. Manual: Manual entry → product picker → select → entry created
