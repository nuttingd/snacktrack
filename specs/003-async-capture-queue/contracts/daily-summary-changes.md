# Contract: Daily Summary Changes

**Feature**: 003-async-capture-queue

## Overview

The daily summary screen is minimally changed. Entries with `extractionState != null` show status indicators and action buttons (retry, reprocess, edit). Enriched entries look like normal food log entries. The main layout, totals card, and meal grouping are unchanged.

## DailySummaryScreen Changes

### Entry Row States

Each `EntryRow` composable now handles extraction state:

| extractionState | Visual Treatment |
|-----------------|-----------------|
| null | Normal entry row (unchanged — manual entries) |
| QUEUED | Thumbnail + "Waiting..." text + subtle spinner. Macros area shows placeholder. |
| EXTRACTING | Thumbnail + "Extracting..." text + progress indicator. Live tok/s if local provider. |
| ENRICHED | Normal entry row with macros displayed. Thumbnail visible. "Edit" and "Reprocess" actions available. |
| FAILED | Thumbnail + error message + red indicator. "Retry" button with provider dropdown. |

### Action Buttons

- **Edit** (on ENRICHED entries): Opens ReviewScreen prefilled with entry data + captured image.
- **Reprocess** (on ENRICHED entries): Shows provider dropdown → requeues entry.
- **Retry** (on FAILED entries): Shows provider dropdown → requeues entry.
- **Delete** (on any entry with image): Deletes entry + image file. If EXTRACTING, cancels extraction first.
- **View Image** (on any entry with image): Opens full-screen image viewer.

### Provider Dropdown

Shown on retry/reprocess. Lists available providers:
- Remote Server
- On-Device Model (only if local model downloaded)

Default selection: the entry's current `extractionProvider`, or the global default if null.

When a provider is selected for retry/reprocess, the ViewModel resolves the current model name from global config (`ServerConfig.model` for remote, `LocalModelStore.getById(activeLocalModelId).name` for local) and passes it to `requeueEntry`.

## DailySummaryViewModel Changes

```kotlin
data class DailySummaryUiState(
    val selectedDate: LocalDate = LocalDate.now(),
    val dailyTotals: DailyTotals = DailyTotals(0, 0.0, 0.0, 0.0),
    val entriesByMeal: Map<Meal, List<FoodEntryEntity>> = emptyMap(),
    val isEmpty: Boolean = true,
    // New: no new fields needed — extraction state is on FoodEntryEntity itself
)
```

### New Actions

```kotlin
fun retryEntry(entryId: Long, provider: ProviderType)   // resolves model name from config internally
fun deleteEntry(entryId: Long)  // existing, extended to clean up image file
```

Note: `retryEntry` internally resolves the current model name via `resolveCurrentModelName(provider)` and passes it to `foodEntryDao.requeueEntry()`. The `DailySummaryViewModel` now takes `serverConfigDataStore` and `localModelStore` as constructor dependencies.

### Delete Behavior

When deleting an entry with an image:
1. If `extractionState == EXTRACTING`, cancel via `ExtractionProcessor.cancelCurrent()`
2. Delete image file from `capturesDir`
3. Delete entry from Room

## Totals Card

**No change.** Un-enriched entries have `calories = 0`, `proteinGrams = 0.0`, etc. They contribute zero to totals. As entries are enriched, the `getDailyTotals` Flow re-emits with updated sums.

## Sequence: Entry Lifecycle in Daily Summary

```
1. Entry appears (QUEUED) → thumbnail + "Waiting..." + 0 macros in totals
2. Entry starts extracting (EXTRACTING) → thumbnail + progress indicator
3a. Extraction succeeds (ENRICHED) → normal entry row + macros update totals
3b. Extraction fails (FAILED) → error message + retry button
4. User taps Edit → ReviewScreen with prefilled data
5. User taps Reprocess → provider dropdown → entry reverts to QUEUED
6. User taps Delete → entry + image removed
```
