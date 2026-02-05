# Contract: ExtractionProcessor

**Feature**: 003-async-capture-queue

## Overview

Application-scoped coroutine processor that watches for food log entries with `extractionState = QUEUED` and processes them through the extraction pipeline. Not a service or WorkManager job — just a long-lived coroutine tied to the app's lifetime.

## Interface

```kotlin
class ExtractionProcessor(
    private val foodEntryDao: FoodEntryDao,
    private val nutritionExtractorFactory: (ProviderType) -> NutritionExtractor,
    private val capturesDir: File,
    private val defaultProvider: suspend () -> ProviderType,
    private val localInferenceProvider: LocalInferenceProvider,
    private val ocrPreprocessor: OcrPreprocessor,
    private val localModelStore: LocalModelStore,
    private val serverConfigDataStore: ServerConfigDataStore,
    private val apkPath: String,
) {
    /** ID of the entry currently being processed. */
    val currentEntryId: StateFlow<Long?>

    /** Start watching for queued entries and processing them. Call once from Application. */
    fun start(scope: CoroutineScope)

    /** Cancel processing of a specific entry. */
    fun cancelEntry(entryId: Long)
}
```

## Processing Loop

```
On start(scope):
    resetStuckExtractions()  // EXTRACTING → QUEUED for entries stuck from app kill
    Collect foodEntryDao.getQueuedEntries() as Flow:
        For each queued entry (oldest first):
            If entry.extractionProvider is set → use that provider
            Else → use defaultProvider()

            Resolve model:
                modelName = entry.extractionModel
                If provider is LOCAL:
                    If modelName != null → find by name in localModelStore.models
                    Else → fall back to serverConfigDataStore.activeLocalModelId (backward compat)
                    Ensure model is loaded via localInferenceProvider.ensureModelLoaded()

            markExtracting(entry.id, provider, modelName)
            currentEntryId = entry.id

            Read raw image bytes from capturesDir / entry.imagePath
            Downscale to entry.captureResolution (default 1024) via ImageCompressor.downscaleBytes()

            If entry.ocrPreprocessed != 0:
                ocrText = ocrPreprocessor.extractText(imageBytes)
                Call nutritionExtractor.extractFromText(ocrText)
            Else:
                Call nutritionExtractor.extract(imageBytes)

            On success:
                enrichEntry(entry.id, result.productName, result.servingSize, ...)
            On failure:
                failEntry(entry.id, exception.message)

            currentEntryId = null
```

## Concurrency Rules

- **On-device provider (LOCAL)**: Sequential — only one extraction at a time. The LlmEngine state machine enforces this (Inferring state blocks new inferences).
- **Remote provider (REMOTE)**: MAY process concurrently. Multiple entries can be EXTRACTING simultaneously if all use REMOTE.
- **Mixed**: If some entries use LOCAL and others REMOTE, remote entries can proceed while a local extraction is running.
- **OCR pre-processing**: When `entry.ocrPreprocessed != 0`, text is extracted from the image via `OcrPreprocessor` first, then sent to the LLM as text instead of an image.

## Lifecycle

- **Created in**: `AppContainer`
- **Started by**: `SnackTrackApp.onCreate()` via `extractionProcessor.start(applicationScope)`
- **Survives**: Configuration changes, navigation between screens
- **Dies on**: App process death. On next launch, `resetStuckExtractions()` handles recovery.

## Error Handling

- Image file not found → FAILED with "Captured image not found"
- ExtractionException → FAILED with exception message
- Unexpected exception → FAILED with "Extraction failed unexpectedly", logged at ERROR

## Sequence: Capture → Extract → Enrich

```
User taps shutter
    → CaptureScreen saves JPEG to capturesDir
    → CaptureScreen inserts FoodEntryEntity:
        date = selected date
        meal = selected meal
        imagePath = filename
        extractionState = "QUEUED"
        extractionProvider = selected provider
        extractionModel = selected model name
        ocrPreprocessed = 1 if OCR enabled, else 0
        captureResolution = selected resolution (512, 768, or 1024)
        gpuOffloadPercent = selected GPU offload % (if LOCAL provider, else null)
        productName = ""
        calories = 0, proteinGrams = 0.0, carbsGrams = 0.0, fatGrams = 0.0
        source = "LABEL_SCAN"
    → Camera stays open for next shot

ExtractionProcessor (running in background):
    → Observes new QUEUED entry via Flow
    → Resolves model from entry.extractionModel (falls back to global config)
    → If LOCAL: ensures correct model is loaded
    → markExtracting(id, provider, modelName)
    → Reads raw image bytes from capturesDir/imagePath
    → Downscales to entry.captureResolution via ImageCompressor.downscaleBytes()
    → If ocrPreprocessed: extract text via OCR, then extractFromText()
    → Else: extract(imageBytes)
    → On success: enrichEntry(id, macros...)
    → On failure: failEntry(id, error)

DailySummaryScreen (observing via Flow):
    → Entry appears immediately with extractionState indicators
    → Totals update reactively as entries are enriched
```

## Sequence: Retry Failed Entry

```
User taps retry on failed entry
    → Optionally selects different provider
    → ViewModel resolves current model name from config
    → ViewModel calls foodEntryDao.requeueEntry(id, provider, modelName)
    → ExtractionProcessor picks up QUEUED entry
    → Same extraction flow as above
```

## Sequence: Reprocess Enriched Entry

```
User taps reprocess on enriched entry
    → Optionally selects different provider
    → ViewModel resolves current model name from config
    → ViewModel calls foodEntryDao.requeueEntry(id, provider, modelName)
    → ExtractionProcessor picks up QUEUED entry
    → Previous macros remain visible (entry still has old values)
    → On success: enrichEntry overwrites macros in-place
    → UI updates reactively
```
