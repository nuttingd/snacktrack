# Research: On-Device LLM Inference via llama.cpp

**Feature**: 002-local-llm-inference
**Date**: 2026-02-03

## Decision 1: Native Library Integration Approach

**Decision**: Build custom JNI bindings extending the official `examples/llama.android` from the llama.cpp repo, added as a git submodule. Include `mtmd` (multimodal) library for vision support.

**Rationale**: The official example provides a production-quality Kotlin+JNI foundation with proper CMake integration, dynamic backend loading, and ARM64 CPU variant auto-detection. It is text-only, but adding mtmd bindings is straightforward — add `mtmd` to `target_link_libraries` and expose 3-4 additional JNI functions. The Ai-Core AAR (only third-party option with multimodal) has hardcoded paths, no version pinning, and only 24 GitHub stars — not production-ready.

**Alternatives considered**:
- **Ai-Core AAR**: Has mtmd support but immature (v0.1, hardcoded build paths, pre-built binaries). Useful as a reference for JNI method signatures only.
- **Kotlin-LlamaCpp / llama-cpp-kt**: Text-only wrappers, no multimodal support.
- **React Native (llama.rn)**: Wrong platform.

## Decision 2: Default Recommended Model

**Decision**: SmolVLM2-2.2B-Instruct with Q4_K_M quantization as the primary recommended model.

**Rationale**: Officially supported by llama.cpp (ggml-org maintains the GGUF files). Apache 2.0 license. Total download: ~1.7 GB (1.11 GB model + 593 MB mmproj). Runs on devices with 4-6 GB available RAM. Good general vision capability for nutrition label OCR.

**Files**:
- Model: `SmolVLM2-2.2B-Instruct-Q4_K_M.gguf` (1.11 GB)
- Projector: `mmproj-SmolVLM2-2.2B-Instruct-Q8_0.gguf` (593 MB) — no Q4_K_M mmproj available; Q8_0 is the smallest
- Download base: `https://huggingface.co/ggml-org/SmolVLM2-2.2B-Instruct-GGUF/resolve/main/`

**Alternatives considered**:
- **MiniCPM-V 2.0** (2B): Superior OCR but community GGUF only (no official ggml-org files). Could be added later.
- **Qwen2.5-VL-3B**: Stronger vision but ~2 GB larger, needs 8+ GB RAM.
- **SmolVLM2-256M/500M**: Too small for reliable nutrition label text extraction.

## Decision 3: Multimodal API Surface

**Decision**: Use llama.cpp's `mtmd` (libmtmd) C API via JNI. The lifecycle is: load text model → init mtmd context with mmproj → create bitmap from image bytes → tokenize (prompt + image) → eval chunks → sample tokens in a loop.

**Rationale**: mtmd is the official first-party multimodal library in llama.cpp. It handles the image encoder, projector, and text-image interleaving. The helper functions (`mtmd_helper_bitmap_init_from_buf`, `mtmd_helper_eval_chunks`) simplify the integration to ~50 lines of C.

**Key API functions needed via JNI**:
1. `mtmd_init_from_file(mmproj_path, text_model, params)` → init multimodal context
2. `mtmd_helper_bitmap_init_from_buf(ctx, image_bytes, len)` → load image from JPEG/PNG bytes
3. `mtmd_tokenize(ctx, chunks, text, bitmaps, n_bitmaps)` → tokenize prompt + images
4. `mtmd_helper_eval_chunks(ctx, llama_ctx, chunks, ...)` → evaluate all chunks
5. Standard llama.cpp sampling loop for token generation (already in official example)
6. `mtmd_free(ctx)` → cleanup

## Decision 4: CMake Build Configuration

**Decision**: llama.cpp as a git submodule at `external/llama.cpp`. A new Gradle library module (`llm/`) wraps the JNI bindings and CMake build. The app module depends on `llm`.

**Rationale**: Follows the official example's two-module architecture (lib + app). Keeps native build isolated from the app module. The submodule pins to a specific llama.cpp commit for reproducibility.

**Critical CMake flags**:
- `-DGGML_NATIVE=OFF` — no host CPU features (cross-compiling)
- `-DGGML_BACKEND_DL=ON` — dynamic backend loading from .so files
- `-DGGML_CPU_ALL_VARIANTS=ON` — build all ARM64 CPU variants (NEON, dotprod, i8mm, SVE)
- `-DBUILD_SHARED_LIBS=ON` — shared libraries for JNI
- `-DLLAMA_BUILD_COMMON=ON` — build the common helper library
- `-DGGML_LLAMAFILE=OFF` — not needed
- `-DLLAMA_OPENSSL=OFF` — not needed

**ABI filter**: `arm64-v8a` only (per clarification).

## Decision 5: Model Download Strategy

**Decision**: OkHttp with HTTP Range headers for resumable downloads, writing to `getExternalFilesDir()`. Cellular download warning via ConnectivityManager check before starting.

**Rationale**: OkHttp is already a dependency (via Ktor OkHttp engine). Range headers enable resume-from-interruption. `getExternalFilesDir()` requires no permissions, supports mmap, and survives app updates. No need for a third-party download library — the download logic is simple (one file at a time, write to known path).

**Alternatives considered**:
- **Android DownloadManager**: Cannot write to app-private storage, single-stream only, unpredictable start time.
- **SteadyFetch library**: Adds a dependency for a simple use case. OkHttp with Range is sufficient.
- **WorkManager**: Good for background scheduling but overkill — a foreground service with notification is simpler for user-initiated downloads.

## Decision 6: Model Memory Lifecycle

**Decision**: Keep model loaded in memory after first use. Unload when OS signals memory pressure via `ComponentCallbacks2.onTrimMemory()`. Reload transparently on next extraction if unloaded.

**Rationale**: Loading a 2B model takes several seconds. Users scanning multiple items in a meal need fast back-to-back inference. Android's memory pressure callbacks provide a clean signal to release. The two-phase UI ("Loading model…" / "Analyzing…") communicates reload state to the user.

## Decision 7: Architecture Integration Pattern

**Decision**: Extract an `InferenceProvider` interface from the existing `NutritionExtractor`. The remote path becomes `RemoteInferenceProvider` (wrapping `LlmApiClient`), and the local path becomes `LocalInferenceProvider` (wrapping the JNI bindings). `NutritionExtractor` delegates to whichever provider is active.

**Rationale**: The constitution mandates interfaces only when they serve more than one consumer or isolate a testable boundary (Principle II). Here the interface serves two implementations (remote + local) and isolates a critical testable boundary (extraction logic vs. inference backend). `CaptureViewModel` and the rest of the UI remain unchanged.

**Alternatives considered**:
- **Subclass LlmApiClient**: `LlmApiClient` is already `open class`, so `LocalLlmClient` could override `extractNutrition()`. But this mixes HTTP client semantics with local inference, and the constructor/config paths diverge too much.
- **No interface, just swap in AppContainer**: Would work but makes testing harder and requires the container to know about both implementations' details.
