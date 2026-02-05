# Contract: Capture Flow

**Feature**: 003-async-capture-queue

## Overview

The capture flow changes from "take photo → wait for extraction → review → save" to "take photo → entry created instantly → camera stays open." The CaptureScreen becomes a rapid-fire capture tool with a day/meal selector and a combined provider+model selector.

## CaptureScreen Changes

### Day/Meal/Provider+Model Selector Overlay

```kotlin
@Composable
fun CaptureScreen(
    viewModel: CaptureViewModel,
    onNavigateBack: () -> Unit,
)
```

**Overlay at top of camera preview** (single `Row` of chips):
- **Date chip**: Shows selected date (default: today). Tapping opens date picker (today, yesterday, 2 days ago).
- **Meal chip**: Shows selected meal (default: nearest meal). Tapping opens dropdown (BREAKFAST, LUNCH, DINNER, SNACK).
- **Provider+Model chip**: Shows e.g. "Remote: gemini-2.0-flash" or "Local: Gemma 3 4B". Tapping opens a grouped dropdown with remote and local models. Unconfigured providers shown as disabled placeholders.
- **OCR chip**: FilterChip toggling OCR pre-processing on/off.
- **Resolution chip**: AssistChip showing current capture resolution (e.g., "1024px"). Tapping opens dropdown with 512/768/1024 options. Controls the max dimension used when downscaling images for LLM input at extraction time.
- All selections persist between snaps within the same capture session. Provider/model/OCR/resolution selections are also persisted to DataStore for stickiness across sessions.

**Nearest meal heuristic**:
```
Before 11:00 → BREAKFAST
11:00–14:00  → LUNCH
14:00–17:00  → SNACK
After 17:00  → DINNER
```

### Combined Provider+Model Dropdown

The dropdown groups options by provider type with section headers:

```
┌─────────────────────────┐
│ Remote Server           │  ← section header (disabled, label only)
│   gemini-2.0-flash      │
│   gpt-4o                │
│ ─────────────────────── │  ← divider
│ On-Device Model         │  ← section header (disabled, label only)
│   Gemma 3 4B            │
│   Gemma 3 1B            │
└─────────────────────────┘
```

If a provider is not configured:
- Remote with no server: shows "Remote (not configured)" as disabled
- Local with no downloaded models: shows "On-Device (no models)" as disabled

Options are built from:
- **Remote**: `ServerConfig.remoteModelList` (persisted on Settings → Connect)
- **Local**: `LocalModelStore.models` filtered to `downloadStatus == COMPLETE`

### Shutter Behavior

On shutter tap:
1. CameraX captures photo → saves as JPEG to `capturesDir` with filename `capture_${System.currentTimeMillis()}.jpg`
2. Save image at full camera resolution (JPEG-compressed, rotation-corrected via `ImageCompressor`). Downscaling to the configured `captureResolution` happens at extraction time.
3. Insert `FoodEntryEntity` into Room:
   ```kotlin
   FoodEntryEntity(
       date = selectedDate.format(DateTimeFormatter.ISO_LOCAL_DATE),
       meal = selectedMeal.name,
       productName = "",
       servingSize = null,
       servings = 1.0,
       calories = 0,
       proteinGrams = 0.0,
       carbsGrams = 0.0,
       fatGrams = 0.0,
       source = EntrySource.LABEL_SCAN.name,
       imagePath = filename,
       extractionState = "QUEUED",
       extractionProvider = selectedProvider?.name,
       extractionModel = selectedModel.ifEmpty { null },
       ocrPreprocessed = if (ocrEnabled) 1 else 0,
       captureResolution = captureResolution,
       createdAt = System.currentTimeMillis(),
       updatedAt = System.currentTimeMillis(),
   )
   ```
4. Brief confirmation feedback (haptic + count badge)
5. Camera remains active for next shot

### No More Extraction Waiting

The CaptureScreen no longer:
- Shows a processing spinner
- Waits for extraction to complete
- Displays extraction results
- Navigates to the review screen

All extraction happens in the background via `ExtractionProcessor`.

## CaptureViewModel

```kotlin
data class ProviderModelOption(
    val provider: ProviderType,
    val modelName: String,        // display name shown in dropdown
    val modelId: String?,         // local model ID (null for remote)
    val enabled: Boolean = true,  // false if provider not configured
)

data class CaptureUiState(
    val selectedDate: LocalDate = LocalDate.now(),
    val selectedMeal: Meal = nearestMeal(),
    val selectedProvider: ProviderType? = null,
    val selectedModel: String = "",
    val selectedModelId: String? = null,
    val ocrEnabled: Boolean = false,
    val gpuOffloadPercent: Int = 80,
    val captureResolution: Int = 1024,
    val captureCount: Int = 0,
    val lastCaptureTimestamp: Long? = null,
    val errorMessage: String? = null,
    val providerModelOptions: List<ProviderModelOption> = emptyList(),
)

class CaptureViewModel(
    private val foodEntryDao: FoodEntryDao,
    private val capturesDir: File,
    private val serverConfigDataStore: ServerConfigDataStore,
    private val localModelStore: LocalModelStore,
) : ViewModel() {

    fun setDate(date: LocalDate)
    fun setMeal(meal: Meal)
    fun setProviderModel(option: ProviderModelOption)  // persists to DataStore
    fun setOcrEnabled(enabled: Boolean)                // persists to DataStore
    fun setGpuOffloadPercent(percent: Int)              // persists to DataStore
    fun setCaptureResolution(resolution: Int)           // persists to DataStore
    fun onImageCaptured(uri: Uri, appContext: Context)
}
```

**Init behavior**: On creation, loads `ServerConfig` and `LocalModelStore.models` to build the `providerModelOptions` list. Pre-selects from the sticky config (matching `config.providerType` + `config.model` or `config.activeLocalModelId`).

**`setProviderModel`**: Updates UI state and persists to DataStore (`saveProviderType`, `saveModel` for remote, `saveActiveLocalModelId` for local).

## Navigation Changes

- Camera FAB on DailySummaryScreen → navigates to CaptureScreen (same as before)
- CaptureScreen back button → navigates back to DailySummaryScreen (entries already visible via Flow)
- No more navigation to ReviewScreen from CaptureScreen
- ReviewScreen is reached only via "Edit" action on an enriched entry in the daily summary

## Settings Changes

Settings no longer contains provider/model/OCR selection. It only has:
- **Remote Server**: URL, API key, Connect button, model picker (after connect — persists model list for capture selector)
- **Local Model**: Manage Models button (navigate to model management screen)

Provider/model/OCR selection has moved to the capture screen overlay.
