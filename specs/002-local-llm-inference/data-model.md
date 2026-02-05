# Data Model: On-Device LLM Inference

**Feature**: 002-local-llm-inference
**Date**: 2026-02-03

## Entities

### LocalModel

Represents a downloaded or imported on-device GGUF model.

| Field | Type | Constraints | Notes |
|-------|------|-------------|-------|
| id | String | Primary key, UUID | Stable identifier |
| name | String | Not blank | Display name (e.g., "SmolVLM2 2.2B") |
| parameterCount | String | Not blank | Human-readable (e.g., "2.2B") |
| quantization | String | Not blank | e.g., "Q4_K_M" |
| modelFileName | String | Not blank | GGUF filename on disk |
| projectorFileName | String | Not blank | mmproj GGUF filename on disk |
| modelSizeBytes | Long | > 0 | Size of model file |
| projectorSizeBytes | Long | > 0 | Size of projector file |
| downloadStatus | DownloadStatus | Enum | See state machine below |
| downloadedBytes | Long | >= 0 | Progress tracking for resume |
| sourceUrl | String? | Nullable | Null for imported models |
| projectorSourceUrl | String? | Nullable | Null for imported models |
| isImported | Boolean | | True if user-imported via file picker |

**Storage**: DataStore (JSON-serialized list). Not Room — model count is small (< 10) and no relational queries needed.

### DownloadStatus (Enum)

| Value | Description |
|-------|-------------|
| NOT_DOWNLOADED | Registry entry, not yet downloaded |
| DOWNLOADING | Download in progress |
| COMPLETE | Both model and projector files verified on disk |
| FAILED | Download failed (retryable) |

### State Transitions

```
NOT_DOWNLOADED → DOWNLOADING (user taps download)
DOWNLOADING → COMPLETE (both files downloaded + validated)
DOWNLOADING → FAILED (network error, storage full, corruption)
DOWNLOADING → NOT_DOWNLOADED (user cancels)
FAILED → DOWNLOADING (user retries)
COMPLETE → NOT_DOWNLOADED (user deletes model files)
```

### InferenceProviderConfig

Extends the existing `ServerConfig` preferences to include provider selection.

| Field | Type | Default | Notes |
|-------|------|---------|-------|
| providerType | ProviderType | REMOTE | Active inference method |
| activeLocalModelId | String? | null | ID of selected LocalModel |

**Storage**: Added to existing `ServerConfigDataStore` preferences.

### ProviderType (Enum)

| Value | Description |
|-------|-------------|
| REMOTE | Use configured remote LLM server (existing behavior) |
| LOCAL | Use on-device model via llama.cpp (vision inference) |
| OCR_LLM | ML Kit OCR followed by text-only local LLM |

### ModelRegistryEntry

Hardcoded list of recommended models. Not persisted — defined in code.

| Field | Type | Notes |
|-------|------|-------|
| id | String | Stable identifier matching LocalModel.id convention |
| name | String | Display name |
| description | String | Short description of model capabilities |
| parameterCount | String | e.g., "2.2B" |
| quantization | String | e.g., "Q4_K_M" |
| modelDownloadUrl | String | Hugging Face CDN URL |
| projectorDownloadUrl | String | Hugging Face CDN URL |
| modelSizeBytes | Long | For storage check and progress display |
| projectorSizeBytes | Long | For storage check and progress display |
| minimumRamMb | Int | Minimum device RAM for this model |

## Relationships

```
ModelRegistryEntry (hardcoded)
    ↓ user downloads
LocalModel (persisted in DataStore)
    ↓ user selects
InferenceProviderConfig.activeLocalModelId (persisted in DataStore)
    ↓ read by
NutritionExtractor → InferenceProvider (local or remote)
```

## New Interface

### InferenceProvider

```
interface InferenceProvider {
    suspend fun extractNutrition(imageData: ByteArray, prompt: String): NutritionExtraction
}
```

- `RemoteInferenceProvider`: Wraps existing `LlmApiClient`. Accepts image as data URL (converts from ByteArray internally). Uses server config for baseUrl/apiKey/model/timeout.
- `LocalInferenceProvider`: Wraps JNI bindings to llama.cpp + mtmd. Accepts raw image bytes. Uses loaded model path.
- `OcrLlmProvider`: Runs ML Kit Text Recognition on the image, then feeds recognized text to `LlmEngine.inferText()` for text-only LLM structuring. Shares the same `LlmEngine` singleton as `LocalInferenceProvider`.

All return the same `NutritionExtraction` data class. All throw `ExtractionException` subtypes on failure.

## Impact on Existing Entities

### ServerConfigDataStore

**Modified**: Add `providerType` and `activeLocalModelId` fields to stored preferences. Existing fields (baseUrl, model, timeoutSeconds, hasApiKey) remain unchanged and are only used when `providerType == REMOTE`.

### NutritionExtractor

**Modified**: Constructor changes from `NutritionExtractor(llmApiClient)` to `NutritionExtractor(provider: InferenceProvider)`. The `extract()` method delegates to `provider.extractNutrition()` instead of directly calling `llmApiClient`.

### AppContainer

**Modified**: Constructs the appropriate `InferenceProvider` based on `providerType` config. Holds a reference to the `LocalInferenceProvider` singleton for model lifecycle management (load/unload on memory pressure).

### CaptureViewModel

**Modified**: Passes raw image bytes (not data URL) to `NutritionExtractor`. The `ImageCompressor` output changes from base64 data URL to compressed JPEG bytes — the `RemoteInferenceProvider` handles base64 encoding internally.
