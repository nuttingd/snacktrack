# Data Model: Product/Item Entity Separation

**Feature Branch**: `005-product-entity-separation`
**Date**: 2026-02-04

## Entities

### ProductEntity

Represents a reusable food product record. Contains all nutrition, image, and extraction data.

| Field | Type | Constraints | Description |
|-------|------|-------------|-------------|
| id | Long | PK, auto-generate | Unique product identifier |
| productName | String | NOT NULL | Product name (from extraction or manual entry) |
| servingSize | String? | nullable | Serving size description (e.g., "1 cup (240ml)") |
| calories | Int | NOT NULL | Calories per serving |
| proteinGrams | Double | NOT NULL | Protein grams per serving |
| carbsGrams | Double | NOT NULL | Carbs grams per serving |
| fatGrams | Double | NOT NULL | Fat grams per serving |
| upc | String? | nullable, UNIQUE index | UPC barcode (null for non-barcoded products) |
| productImagePath | String? | nullable | Filename of front-of-package photo in captures dir |
| nutritionImagePath | String? | nullable | Filename of nutrition label photo in captures dir (was `imagePath`) |
| source | String | NOT NULL | Origin: "LABEL_SCAN" or "MANUAL" |
| extractionState | String? | nullable, indexed | "QUEUED", "EXTRACTING", "ENRICHED", "FAILED", or null |
| extractionError | String? | nullable | Error message when extractionState is FAILED |
| extractionProvider | String? | nullable | "REMOTE" or "LOCAL" |
| extractionModel | String? | nullable | Model name used for extraction |
| extractionAttempts | Int | NOT NULL, default 0 | Number of extraction attempts |
| ocrPreprocessed | Int | NOT NULL, default 0 | Whether OCR preprocessing was used (0/1) |
| gpuOffloadPercent | Int? | nullable | GPU offload percentage for local inference |
| captureResolution | Int? | nullable | Image capture resolution setting |
| createdAt | Long | NOT NULL | Creation timestamp (epoch millis) |
| updatedAt | Long | NOT NULL | Last update timestamp (epoch millis) |

**Indices**:
- UNIQUE index on `upc` (where not null)
- Index on `extractionState`

**State transitions** for `extractionState`:
```
null → (manual entry, no extraction needed)
QUEUED → EXTRACTING → ENRICHED
QUEUED → EXTRACTING → FAILED
FAILED → QUEUED (reprocess)
EXTRACTING → QUEUED (reset stuck)
```

### FoodItemEntity

Represents a single consumption instance — a user eating a product on a specific date and meal.

| Field | Type | Constraints | Description |
|-------|------|-------------|-------------|
| id | Long | PK, auto-generate | Unique item identifier |
| productId | Long | NOT NULL, FK → products.id (CASCADE) | Reference to product |
| date | String | NOT NULL, indexed | Date string (ISO format, e.g., "2026-02-04") |
| meal | String | NOT NULL | "BREAKFAST", "LUNCH", "DINNER", or "SNACK" |
| servings | Double | NOT NULL, default 1.0 | Number of servings consumed |
| createdAt | Long | NOT NULL | Creation timestamp (epoch millis) |
| updatedAt | Long | NOT NULL | Last update timestamp (epoch millis) |

**Indices**:
- Index on `date`
- Composite index on `(date, meal)`
- Index on `productId`

**Foreign Key**: `productId` → `products.id`, onDelete = CASCADE

### FoodItemWithProduct (Read Model)

A combined view for display. Not a database table — a Room `@Relation` class.

| Field | Source | Description |
|-------|--------|-------------|
| item | FoodItemEntity (@Embedded) | The consumption entry |
| product | ProductEntity (@Relation on productId→id) | The associated product |

**Computed display values** (in ViewModel/UI, not stored):
- Displayed calories = `product.calories * item.servings`
- Displayed protein = `product.proteinGrams * item.servings`
- Displayed carbs = `product.carbsGrams * item.servings`
- Displayed fat = `product.fatGrams * item.servings`

## Relationships

```
ProductEntity (1) ──── (many) FoodItemEntity
     │                          │
     │ id ◄─────────── productId│
     │                          │
     └─ CASCADE DELETE ─────────┘
```

- One product can have many food items (different dates, meals, servings).
- Deleting a product cascades to delete all its food items.
- Each food item references exactly one product.

## Migration: v7 → v8

### Step 1: Create `products` table

Full schema as defined above.

### Step 2: Populate `products` from `food_entries`

**Entries with UPC** (deduplicated):
- Group by UPC
- For each group, pick the best entry: prefer ENRICHED, then most recently updated
- Insert one product per unique UPC

**Entries without UPC**:
- Each entry becomes its own product

### Step 3: Create `food_items` table

Full schema as defined above, with foreign key to `products`.

### Step 4: Populate `food_items` from `food_entries`

- Map each entry to its product (by UPC match for UPC entries, by 1:1 mapping for non-UPC entries)
- Copy date, meal, servings, timestamps

### Step 5: Drop `food_entries`

### Step 6: Create indices on both new tables

## Validation Rules

- `productName` must not be blank (enforced in ViewModel for manual entry)
- `calories` must be >= 0 (enforced in ViewModel)
- `proteinGrams`, `carbsGrams`, `fatGrams` must be >= 0 (enforced in ViewModel)
- `servings` must be > 0 (enforced in ViewModel, default 1.0)
- `upc` uniqueness enforced at database level (UNIQUE index)
- `productId` foreign key enforced at database level
