# Data Model: Label-Scanning Nutrition Tracker

**Date**: 2026-02-03
**Branch**: `001-barcode-nutrition-tracker`

## Entities

### FoodEntryEntity

Persisted in Room. One row per logged food item.

| Field | Type | Constraints | Notes |
|-------|------|-------------|-------|
| id | Long | PK, auto-generate | |
| date | String | NOT NULL, indexed | ISO format `YYYY-MM-DD` |
| meal | String | NOT NULL | Enum: `BREAKFAST`, `LUNCH`, `DINNER`, `SNACK` |
| productName | String | NOT NULL | User-editable |
| servingSize | String | nullable | As-is from label (e.g., "1 cup", "28g") |
| servings | Double | NOT NULL, default 1.0 | Number of servings |
| calories | Int | NOT NULL | Whole number |
| proteinGrams | Double | NOT NULL | One decimal place |
| carbsGrams | Double | NOT NULL | One decimal place |
| fatGrams | Double | NOT NULL | One decimal place |
| source | String | NOT NULL | Enum: `LABEL_SCAN`, `MANUAL` |
| createdAt | Long | NOT NULL | Epoch millis |
| updatedAt | Long | NOT NULL | Epoch millis |

**Indexes**: `(date)` for daily queries, `(date, meal)` for grouped queries.

**Notes**:
- Calories, protein, carbs, fat store the **per-serving** values. Display multiplies by `servings`.
- The data model does not preclude adding micronutrient fields later (new columns with nullable defaults).

### Server Configuration

Persisted in DataStore Preferences. Single configuration, not a Room entity.

| Key | Type | Default | Notes |
|-----|------|---------|-------|
| server_base_url | String | empty | e.g., `http://192.168.1.100:11434` |
| server_model | String | empty | Selected model ID |
| server_timeout_seconds | Int | 120 | Request timeout |
| server_has_api_key | Boolean | false | Whether a key is stored |

**API Key**: Stored separately in Tink-encrypted DataStore under key `api_key`.

## Computed Values (not persisted)

### Daily Log Totals

Computed at query time via Room `@Query`:

| Value | Computation |
|-------|-------------|
| totalCalories | `SUM(calories * servings)` for date |
| totalProtein | `SUM(proteinGrams * servings)` for date |
| totalCarbs | `SUM(carbsGrams * servings)` for date |
| totalFat | `SUM(fatGrams * servings)` for date |

### Meal Group Totals

Same computation filtered by `(date, meal)`.

## DAO Queries

```text
getEntriesByDate(date: String) → Flow<List<FoodEntryEntity>>
getEntriesByDateAndMeal(date: String, meal: String) → Flow<List<FoodEntryEntity>>
getDailyTotals(date: String) → Flow<DailyTotals>  // computed via SUM query
insertEntry(entry: FoodEntryEntity) → Long
updateEntry(entry: FoodEntryEntity)
deleteEntry(id: Long)
```

## State Transitions

FoodEntryEntity has no explicit state machine. Lifecycle:
1. **Created** — via label scan review or manual entry (INSERT)
2. **Updated** — user edits servings or any field (UPDATE)
3. **Deleted** — user confirms deletion (DELETE)

## Validation Rules

- `calories` ≥ 0
- `proteinGrams` ≥ 0.0
- `carbsGrams` ≥ 0.0
- `fatGrams` ≥ 0.0
- `servings` > 0.0
- `productName` is not blank
- `meal` is one of: BREAKFAST, LUNCH, DINNER, SNACK
- `date` matches `YYYY-MM-DD` format
