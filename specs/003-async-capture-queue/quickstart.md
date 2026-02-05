# Quickstart: Async Capture Queue

**Feature**: 003-async-capture-queue
**Branch**: `003-async-capture-queue`

## Prerequisites

- JDK 21
- Android SDK 36
- Device or emulator with camera (for capture testing)
- A downloaded local model (for on-device extraction testing) — see feature 002

## Build

```sh
./gradlew assembleDebug
```

## What Changed

### Data Layer
- `FoodEntryEntity` extended with 7 new columns: `imagePath`, `extractionState`, `extractionError`, `extractionProvider`, `extractionAttempts`, `ocrPreprocessed`, `extractionModel`
- Room migrations 1→2 (base capture columns), 2→3 (ocrPreprocessed), 3→4 (extractionModel)
- DAO queries: `getQueuedEntries()`, `resetStuckExtractions()`, `enrichEntry()`, `failEntry()`, `markExtracting(id, provider, model)`, `requeueEntry(id, provider, model)`
- `ServerConfigDataStore`: added `remoteModelList` field (persisted on connect, used by capture selector)

### Domain Layer
- `ExtractionProcessor`: Application-scoped coroutine that watches for QUEUED entries and processes them. Resolves model from `entry.extractionModel` (falls back to global config for backward compat). Handles OCR pre-processing when `ocrPreprocessed` flag is set.

### UI Layer
- `CaptureScreen`: Simplified to rapid-fire capture with day/meal selector, combined provider+model dropdown, and OCR toggle. No more extraction waiting.
- `CaptureViewModel`: Builds provider+model options from `remoteModelList` + downloaded local models. Stores `extractionModel` on each captured entry. Persists selection to DataStore.
- `DailySummaryScreen`: Entry rows show extraction state indicators, retry/reprocess/edit actions
- `DailySummaryViewModel`: `retryEntry` resolves current model name from config before requeueing. Takes `serverConfigDataStore` + `localModelStore` as new dependencies.
- `ReviewScreen`: Shows extraction metadata card (provider, model, OCR) in editor view. Updated progress info card to use `extractionModel` from entity instead of global config.
- `ReviewViewModel`: Replaced `modelName` (from global config) with `extractionModel` + `ocrPreprocessed` (from entity). `reprocessEntry` resolves model name before requeueing.
- `SettingsScreen`: Removed provider radio buttons and OCR toggle. Always shows Remote Server config + Local Model management.
- `SettingsViewModel`: Removed `setProviderType`/`setOcrEnabled`. Persists remote model list on connect.

### Navigation
- Camera FAB → CaptureScreen (rapid capture with provider+model selector) → back to DailySummary
- Edit action on entry → ReviewScreen (prefilled with extracted data + image + metadata)
- `CaptureViewModel` wired with `localModelStore`; `DailySummaryViewModel` wired with `serverConfigDataStore` + `localModelStore`

## Testing

### Manual Test: Rapid Capture
1. Open app → tap camera FAB
2. Verify day/meal selector shows today + nearest meal
3. Verify combined provider+model chip shows current selection (e.g., "Remote: gemini-2.0-flash")
4. Take 3+ photos of nutrition labels in quick succession
5. Tap back
6. Verify all 3 entries appear in daily summary with QUEUED/EXTRACTING states
7. Wait for extraction to complete — entries should show macros
8. Verify daily totals update as entries are enriched

### Manual Test: Provider+Model Selection
1. Open camera → tap the provider+model chip
2. Verify dropdown groups by "Remote Server" and "On-Device Model"
3. Verify unconfigured providers show disabled placeholders
4. Select a different model → take a photo
5. Tap back → tap entry to edit → verify metadata card shows the selected model
6. Close and reopen camera → verify selection is sticky

### Manual Test: Retry Failed
1. Take a photo of something that isn't a nutrition label
2. Wait for extraction to fail
3. Verify entry shows "Failed" state with error message
4. Tap retry → select a different provider
5. Verify entry requeues and processes

### Manual Test: Reprocess
1. Successfully extract an entry
2. Tap reprocess → select a different provider
3. Verify previous macros remain visible during reprocessing
4. Verify macros update when reprocessing completes

### Manual Test: Edit
1. Successfully extract an entry
2. Tap edit → verify review screen shows extracted data + image + metadata card (provider, model, OCR)
3. Change a value → save
4. Verify entry in daily summary reflects the change

### Manual Test: App Kill Recovery
1. Take a photo, wait for EXTRACTING state
2. Force-kill the app
3. Reopen → verify entry is back in QUEUED state and reprocesses

### Manual Test: Day/Meal Selection
1. Open camera → change meal to DINNER
2. Take a photo
3. Change meal to BREAKFAST, take another photo
4. Go back → verify first entry is under DINNER, second under BREAKFAST

### Manual Test: Settings (Slimmed)
1. Open Settings → verify no provider radio buttons or OCR toggle
2. Verify Remote Server section (URL, API key, Connect) is always visible
3. Verify Local Model section (Manage Models) is always visible
4. Connect to a server → verify model list appears
5. Open camera → verify remote models appear in the provider+model dropdown
