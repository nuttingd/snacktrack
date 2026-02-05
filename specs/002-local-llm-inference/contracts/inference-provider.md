# Contract: InferenceProvider

**Feature**: 002-local-llm-inference

## Interface

```kotlin
interface InferenceProvider {
    /**
     * Extract nutrition data from an image of a nutrition label.
     *
     * @param imageBytes Raw JPEG/PNG image bytes
     * @param prompt System prompt instructing extraction format
     * @return Parsed nutrition extraction
     * @throws ExtractionException on any failure
     */
    suspend fun extractNutrition(imageBytes: ByteArray, prompt: String): NutritionExtraction
}
```

## Implementations

### RemoteInferenceProvider

Wraps the existing `LlmApiClient`. Converts `imageBytes` to a base64 data URL internally.

**Constructor dependencies**:
- `LlmApiClient`
- `ServerConfigDataStore` (for baseUrl, model, timeout)
- `ApiKeyStore` (for API key)

**Error mapping**: Existing `ApiException` → `ExtractionException` mapping (unchanged from current `NutritionExtractor`).

### LocalInferenceProvider

Wraps JNI bindings to llama.cpp + mtmd for vision (multimodal) inference.

**Constructor dependencies**:
- `LlmEngine` (JNI wrapper singleton)
- `modelsDir: File`

**Lifecycle**:
- `ensureModelLoaded(model: LocalModel, apkPath: String)` — calls `LlmEngine.init()` + `loadModel()` if not already ready
- `cancel()` — cancels in-progress inference
- `unload()` — releases model memory
- `inferenceProgress` — delegates to `LlmEngine.progress`
- `deviceInfo` — delegates to `LlmEngine.deviceInfo`

**Error mapping**:
- Model not loaded → `ExtractionException.ServerUnreachable`
- Native crash (caught by signal guard) → `RuntimeException` → caught by `LlmEngine`, state → `Error`
- JSON parse failure → `ExtractionException.ParseFailure`

### OcrLlmProvider

Runs ML Kit Text Recognition followed by text-only local LLM inference.

**Constructor dependencies**:
- `LlmEngine` (shared singleton with `LocalInferenceProvider`)
- `modelsDir: File`

**Sequence**: ML Kit OCR → text-only LLM inference via `LlmEngine.inferText()` → JSON parse

**Lifecycle**: Delegates `ensureModelLoaded()`, `cancel()`, `unload()`, `inferenceProgress`, `deviceInfo` to the shared `LlmEngine` — identical to `LocalInferenceProvider`.

**Error mapping**:
- ML Kit returns empty text → `ExtractionException.NoDataFound` with message "Could not read label text. Try the Vision LLM provider or enter manually."
- LLM inference failure → same mapping as `LocalInferenceProvider`

## Contract: LlmEngine (JNI Wrapper)

```kotlin
class LlmEngine {
    sealed class State {
        data object Unloaded : State()
        data object Loading : State()
        data object Ready : State()
        data object Inferring : State()
        data class Error(val message: String) : State()
    }

    data class InferenceProgress(val phase: String, val tokensGenerated: Int, val tokenText: String = "")

    val state: StateFlow<State>
    val progress: SharedFlow<InferenceProgress>  // includes tok/s encoded in phase string as "generating:12.3"
    var deviceInfo: String                        // GPU status string, updated after init() and loadModel()

    /** Initialize ggml backends by scanning the APK for libggml-*.so libraries. Must be called before loadModel(). */
    fun init(apkPath: String)

    /** Load text model and multimodal projector. Auto-unloads if in Error state. Suspends until ready. */
    suspend fun loadModel(modelPath: String, projectorPath: String, nThreads: Int = 0)

    /** Run multimodal inference: image + text prompt → generated text. */
    suspend fun infer(imageBytes: ByteArray, prompt: String, maxTokens: Int = 2048): String

    /** Run text-only inference: prompt → generated text (no image/vision encoder). */
    suspend fun inferText(prompt: String, maxTokens: Int = 2048): String

    /** Cancel in-progress inference. */
    fun cancel()

    /** Unload model and free memory. Clears poisoned state after native crash. */
    fun unload()

    /** True if a model is currently loaded and ready. */
    fun isReady(): Boolean

    // JNI callbacks (called from native code, not by Kotlin consumers)
    fun onNativeProgress(phase: String, tokens: Int, tokenText: String)

    // Diagnostic JNI methods (public for debug UI)
    fun nativeSystemInfo(): String
    fun nativeDeviceInfo(): String
    fun nativePerfInfo(): String
}
```

### Native Crash Guard

The JNI layer installs `SIGSEGV` and `SIGBUS` signal handlers during `init()` to prevent native crashes (e.g. Vulkan driver faults) from killing the app process. The guard uses `sigsetjmp`/`siglongjmp` with a thread-local jump buffer:

- **Guarded functions**: `nativeInfer`, `nativeInferText`. Both set `g_in_guarded_section = true` before entering llama.cpp code and clear it on normal exit.
- **On crash**: The signal handler jumps back to the `sigsetjmp` point. The JNI code nulls out all native global pointers (model, context, mtmd) without calling their destructors (accepting the memory leak since heap state is suspect), sets a `g_poisoned` flag, and throws a `RuntimeException` to the Kotlin layer.
- **Recovery**: `nativeUnload()` clears the poisoned flag. `LlmEngine.loadModel()` auto-calls `unload()` when in `Error` state, so the next inference attempt transparently reloads the model.
- **Handler chaining**: If the crash occurs outside a guarded section, the handler chains to the previous handler (ART's) so normal Android crash reporting is preserved.

### Grammar-Constrained Generation

Both `nativeInfer` and `nativeInferText` constrain token generation using a JSON schema grammar derived from the `NutritionExtraction` data class:

```json
{
  "type": "object",
  "properties": {
    "productName":  { "type": ["string", "null"] },
    "servingSize":  { "type": ["string", "null"] },
    "calories":     { "type": ["integer", "null"] },
    "proteinGrams": { "type": ["number", "null"] },
    "carbsGrams":   { "type": ["number", "null"] },
    "fatGrams":     { "type": ["number", "null"] }
  },
  "required": ["productName", "servingSize", "calories", "proteinGrams", "carbsGrams", "fatGrams"],
  "additionalProperties": false
}
```

The schema is converted to a GBNF grammar via `json_schema_to_grammar()`. If the grammar rejects the very first token (indicating the model's output distribution is incompatible with the constraint), the generate function returns a `grammar_failed_at_start` flag. The caller then retries generation without the grammar, relying on lenient JSON parsing on the Kotlin side.

### GGUF Sampling Metadata

Before generation, sampling parameters are read from the model's GGUF metadata keys: `top_k`, `top_p`, `min_p`, `temperature`, `repeat_penalty`. If present, these override the defaults in `common_params_sampling`. This allows each model to ship its recommended sampling configuration.

### Memory Pressure Handling

The `SnackTrackApp` registers a `ComponentCallbacks2` listener. When `onTrimMemory` is called at level `TRIM_MEMORY_RUNNING_LOW` or higher (or `onLowMemory`), it calls `localInferenceProvider.unload()` which calls `LlmEngine.unload()` to release the native model from memory. The next extraction transparently reloads the model.

## Contract: ModelDownloader

```kotlin
interface ModelDownloader {
    data class Progress(
        val bytesDownloaded: Long,
        val totalBytes: Long,
    )

    /**
     * Download a file with resume support.
     * Emits progress updates. Completes when file is fully written.
     * Throws on network error or storage full.
     */
    fun download(url: String, destinationFile: File): Flow<Progress>

    /** Cancel an in-progress download. */
    fun cancel()
}
```

## Sequence: On-Device Vision Label Extraction

```
User taps capture
    → CaptureViewModel.onImageCaptured(uri)
    → ImageCompressor.compressToBytes(context, uri) → ByteArray
    → NutritionExtractor.extract(imageBytes)
    → provider is LocalInferenceProvider
        → LlmEngine.state == Ready?
            YES → LlmEngine.infer(imageBytes, prompt) → raw text
            NO  → LlmEngine.loadModel(...) → LlmEngine.infer(...)
        → Parse raw text as JSON → NutritionExtraction
    → CaptureViewModel updates UI with result
```

## Sequence: OCR + LLM Label Extraction

```
User taps capture
    → CaptureViewModel.onImageCaptured(uri)
    → ImageCompressor.compressToBytes(context, uri) → ByteArray
    → NutritionExtractor.extract(imageBytes)
    → provider is OcrLlmProvider
        → ML Kit TextRecognition.process(inputImage) → recognized text
        → If text is empty → throw ExtractionException.NoDataFound
        → Build text-only prompt with OCR text
        → LlmEngine.state == Ready?
            YES → LlmEngine.inferText(prompt) → raw text
            NO  → LlmEngine.loadModel(...) → LlmEngine.inferText(...)
        → Parse raw text as JSON → NutritionExtraction
    → CaptureViewModel updates UI with result
```

## Sequence: Model Download

```
User selects model in settings
    → ModelManagementViewModel.downloadModel(registryEntry)
    → Check connectivity (warn if cellular)
    → Check storage (abort if insufficient)
    → ModelDownloader.download(modelUrl, modelFile) → emit Progress
    → ModelDownloader.download(projectorUrl, projectorFile) → emit Progress
    → Validate both files (attempt mtmd_init, check non-zero)
    → Update LocalModel.downloadStatus = COMPLETE
    → Update InferenceProviderConfig.activeLocalModelId
```
