# Feature Specification: On-Device LLM Inference via llama.cpp

**Feature Branch**: `002-local-llm-inference`
**Created**: 2026-02-03
**Status**: Draft
**Input**: User description: "Add support for local LLMs via llama.cpp on device"

## User Scenarios & Testing *(mandatory)*

### User Story 1 — Download and Set Up an On-Device Vision Model (Priority: P1)

A user wants to analyze nutrition labels without relying on a remote server. They open settings and choose "On-Device Model" as their inference provider. The app presents a curated list of recommended vision-capable models with their sizes and device compatibility. The user selects a model, sees how much storage it requires versus what's available, and taps download. A progress indicator shows download status. Once complete, the model is ready to use — the user returns to the capture flow and photographs a label, with all processing happening locally.

**Why this priority**: Without a downloaded model, on-device inference cannot happen. This is the prerequisite for the entire feature.

**Independent Test**: Can be fully tested by navigating to settings, selecting a recommended model, downloading it, and verifying it appears as the active inference provider.

**Acceptance Scenarios**:

1. **Given** the user opens the inference provider settings, **When** they select "On-Device Model", **Then** the app displays a list of recommended vision models with name, parameter count, download size, and minimum RAM requirement.
2. **Given** the user selects a model to download, **When** the device has sufficient storage, **Then** the download begins with a progress indicator showing percentage and bytes transferred.
3. **Given** a download is in progress, **When** the user leaves the settings screen or the app, **Then** the download continues in the background and completes without intervention.
4. **Given** a download is interrupted (network loss, app killed), **When** the user returns to the download screen, **Then** the download resumes from where it left off rather than restarting.
5. **Given** a model has been downloaded, **When** the user returns to the capture screen and photographs a label, **Then** the extraction runs entirely on-device using the local model.
6. **Given** the user's device has insufficient storage for the selected model, **When** they attempt to download, **Then** the app shows a clear message about how much additional space is needed.
7. **Given** the user is on a cellular connection, **When** they tap download on a model, **Then** the app warns about the download size and requires confirmation before proceeding.

---

### User Story 2 — Analyze a Nutrition Label On-Device (Priority: P1)

A user photographs a nutrition label while in airplane mode or without any server configured. The app processes the image entirely on-device using the downloaded vision model, extracts nutrition facts, and presents them for review — the same flow as the remote server path. The user may notice it takes longer than a remote server, so the app shows inference progress.

**Why this priority**: This is the core value delivered by on-device inference — nutrition label analysis without any network dependency.

**Independent Test**: Can be tested by enabling airplane mode, capturing a nutrition label photo, and verifying that extraction completes successfully with correct data.

**Acceptance Scenarios**:

1. **Given** the user has a local model downloaded and is offline, **When** they photograph a nutrition label, **Then** the app extracts nutrition data locally and displays it for review.
2. **Given** the user triggers on-device extraction, **When** the model is processing, **Then** the app shows a progress indicator that communicates the inference is actively running (not stuck).
3. **Given** the on-device model cannot read the image (blurry, not a nutrition label), **When** extraction fails, **Then** the user sees a clear error and can retry or enter data manually.
4. **Given** the user has both a local model and a remote server configured, **When** they capture a label, **Then** the app uses whichever provider is currently selected in settings.
5. **Given** the model is not yet loaded in memory, **When** the user triggers on-device extraction, **Then** the app shows "Loading model…" followed by "Analyzing…" with an elapsed time counter once inference begins.

---

### User Story 3 — Manage Downloaded Models (Priority: P2)

A user wants to free up storage or try a different model. They open the model management screen to see all downloaded models with their sizes. They can delete a model they no longer need or download an additional one.

**Why this priority**: Multi-gigabyte models consume significant storage. Users need visibility and control over what's on their device.

**Independent Test**: Can be tested by downloading a model, verifying it appears in the management list with correct size, then deleting it and confirming storage is reclaimed.

**Acceptance Scenarios**:

1. **Given** the user has one or more models downloaded, **When** they open model management, **Then** they see each model's name, size on disk, and a delete option.
2. **Given** the user deletes a downloaded model, **When** the deletion completes, **Then** the storage is reclaimed and the model no longer appears in the list.
3. **Given** the user deletes the currently active model, **When** they return to capture, **Then** the app prompts them to select another provider (download a new model or configure a remote server).
4. **Given** the user wants a different model, **When** they download a second model, **Then** both models appear in the management list and either can be selected as active.

---

### User Story 4 — Seamless Switching Between Local and Remote Providers (Priority: P2)

A user has both a local model and a remote Ollama server. At home on Wi-Fi, they prefer the remote server for faster extraction. On the go, they switch to the local model. The settings screen makes it easy to toggle between providers, and the capture flow works identically regardless of which is active.

**Why this priority**: Users should not be locked into one inference method. Flexibility between local and remote keeps the app useful in all contexts.

**Independent Test**: Can be tested by configuring both a local model and a remote server, switching between them, and verifying both produce extraction results through the same capture flow.

**Acceptance Scenarios**:

1. **Given** the user has both a local model and a remote server configured, **When** they open inference settings, **Then** they see both options and can select which to use.
2. **Given** the user switches from remote to local, **When** they capture a label, **Then** the extraction runs on-device without any network call.
3. **Given** the user switches from local to remote, **When** they capture a label, **Then** the extraction runs against the configured server as before.

---

### User Story 5 — OCR + On-Device Model (Priority: P2)

A user wants faster on-device label analysis. They select "OCR + On-Device Model" in settings. When scanning a label, the app first runs ML Kit OCR (~100ms), then feeds the recognized text to the local LLM as a text-only prompt — skipping the expensive vision encoder entirely.

**Why this priority**: Vision inference is slow due to image encoding. OCR+LLM eliminates the vision encoder bottleneck, delivering significantly faster on-device extraction for clearly printed labels.

**Independent Test**: Can be tested by downloading a model, selecting "OCR + On-Device Model" as the provider, and scanning a nutrition label. The extraction should complete faster than the Vision LLM provider and produce correct results.

**Acceptance Scenarios**:

1. **Given** the user selects "OCR + On-Device Model" as their provider, **When** they photograph a nutrition label, **Then** the app runs ML Kit OCR followed by text-only LLM inference (no vision encoder).
2. **Given** the OCR step returns readable text, **When** the LLM processes it, **Then** the extraction result matches the same JSON schema as other providers.
3. **Given** the OCR step returns empty or unreadable text, **When** extraction is attempted, **Then** the app shows an error: "Could not read label text. Try the Vision LLM provider or enter manually."
4. **Given** the user has no local model downloaded, **When** they select "OCR + On-Device Model", **Then** the app navigates to model management to download one.

---

### User Story 6 — Import a Custom GGUF Model (Priority: P3)

A power user has a GGUF model file they obtained outside the app (fine-tuned model, newer release, different architecture). They use a file picker to import the model and its multimodal projector file into the app. The imported model becomes available for selection alongside downloaded models.

**Why this priority**: Power users and developers want flexibility beyond the curated list. This is a niche but high-value capability.

**Independent Test**: Can be tested by importing a valid GGUF model pair via the file picker and verifying it appears in the model list and can be selected for inference.

**Acceptance Scenarios**:

1. **Given** the user taps "Import Model", **When** they select a valid GGUF file and its corresponding projector file, **Then** the model is copied to app storage and appears in the model list.
2. **Given** the user imports an invalid or incompatible file, **When** the app attempts to validate it, **Then** the user sees a clear error message and the file is not added.
3. **Given** the user has imported a custom model, **When** they select it as active and capture a label, **Then** inference runs using the imported model.

---

### Edge Cases

- What happens when the device runs out of RAM during inference? The app catches the failure, displays a message suggesting a smaller model, and offers manual entry as a fallback.
- What happens when inference takes an extremely long time (60+ seconds on a low-end device)? The user can cancel the operation and fall back to manual entry. The captured image is preserved for retry.
- What happens when the user's device does not meet the minimum RAM for any recommended model? The model list shows a warning next to incompatible models and recommends the remote server option.
- What happens when download storage fills up mid-download? The partial download is preserved for resumption. The user sees a clear storage-full error.
- What happens when the model file is corrupted (incomplete download, disk error)? The app validates the model file before loading. If invalid, it prompts the user to re-download.
- What happens when a model update is available? Out of scope for this feature. Users manually manage model versions.
- What happens when the device gets hot during inference? This is expected behavior for on-device ML workloads. The app does not throttle or warn — the OS manages thermal regulation.
- What happens when the OS reclaims the model's memory between scans? The next extraction transparently reloads the model before running inference. The user may see a brief loading phase.
- What happens when OCR returns empty/unreadable text? The app falls back to error with "Could not read label text. Try the Vision LLM provider or enter manually."
- What happens when the label is in a non-Latin script? ML Kit's bundled model supports Latin text only. Non-Latin labels should use the Vision LLM provider.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: System MUST support running vision-capable LLM inference entirely on-device using GGUF-format models, with no network dependency for extraction.
- **FR-002**: System MUST present a curated list of recommended vision models appropriate for mobile devices, showing model name, parameter count, quantization level, download size, and minimum RAM requirement for each.
- **FR-003**: System MUST download model files from a remote repository with progress indication, background execution, and automatic resume after interruption.
- **FR-004**: System MUST verify available device storage before starting a download and show a clear message if space is insufficient.
- **FR-005**: System MUST validate downloaded model files for integrity before making them available for inference.
- **FR-006**: System MUST store downloaded models in app-managed storage that does not require special permissions from the user.
- **FR-007**: System MUST allow users to delete downloaded models and reclaim storage.
- **FR-008**: System MUST allow users to select between on-device inference and remote server inference as their active provider.
- **FR-009**: System MUST use the same capture-review-save flow regardless of whether inference is local or remote — the provider choice is transparent to the capture experience.
- **FR-010**: System MUST display a two-phase progress indicator during on-device extraction: "Loading model…" while the model initializes, then "Analyzing…" with an elapsed time counter during inference.
- **FR-011**: System MUST allow the user to cancel an in-progress on-device extraction and fall back to manual entry, preserving the captured image.
- **FR-012**: System MUST allow users to import custom GGUF model files (with a paired multimodal projector file) via a file picker.
- **FR-013**: System MUST support multimodal (vision + text) inference, accepting an image and a text prompt and returning structured nutrition data.
- **FR-014**: System MUST run inference on a background thread and not block the main application interface.
- **FR-015**: System MUST handle inference failures gracefully (out of memory, corrupt model, unsupported format) with clear error messages and a fallback to manual entry.
- **FR-016**: System MUST warn the user before starting a model download on a cellular (non-Wi-Fi) connection, showing the download size and requiring confirmation to proceed.
- **FR-017**: System MUST keep a loaded model in memory between extractions for fast repeat scans, and release it when the operating system signals memory pressure.
- **FR-018**: System MUST read model-recommended sampling parameters (temperature, top_p, top_k, min_p, repeat_penalty) from GGUF metadata.
- **FR-019**: System MUST constrain local inference output using JSON schema grammar when supported, falling back to unconstrained generation if grammar fails at first token.
- **FR-020**: System MUST display GPU/device status, model name, and live tok/s during on-device inference.
- **FR-021**: System MUST support parallel model downloads with per-model progress tracking and resume.
- **FR-022**: System MUST show download rate in both notification and in-app progress.
- **FR-023**: System MUST support an OCR+LLM extraction strategy that uses ML Kit Text Recognition followed by text-only local LLM inference.

### Key Entities

- **Local Model**: A downloaded or imported on-device GGUF model. Includes model name, parameter count, quantization level, file size on disk, file path, associated multimodal projector file path, download source URL, download status (pending, downloading, complete, failed), and whether it is the currently active provider.
- **Inference Provider**: The user's selected method for nutrition extraction — either "on-device" (referencing a specific local model) or "remote server" (referencing the existing server configuration). Only one provider is active at a time.
- **Model Registry Entry**: A curated entry in the recommended models list. Includes model name, description, parameter count, quantization, download size, minimum RAM, download URL for the model file, and download URL for the multimodal projector file.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: Users can download a recommended model and complete their first on-device label extraction within 5 minutes of starting setup (excluding download transfer time on slow networks).
- **SC-002**: On-device extraction produces usable nutrition data (product name and at least calories, protein, carbs, fat) from a clearly photographed standard nutrition label on devices with 6+ GB RAM.
- **SC-003**: On-device extraction completes within 60 seconds on a mid-range 2024+ device with a recommended 2B-parameter model.
- **SC-004**: Users can switch between local and remote providers in 2 taps or fewer from the settings screen.
- **SC-005**: Interrupted model downloads resume without re-downloading previously completed portions.
- **SC-006**: The app remains responsive (scrollable, navigable, cancelable) throughout the entire on-device inference process.

## Assumptions

- The primary use case is nutrition label OCR, so only vision-capable (multimodal) models are relevant. Text-only models are out of scope for the recommended list, though users may import any GGUF via the custom import path.
- The recommended model list includes SmolVLM2 2.2B (default, ~1.7 GB), Gemma 3 4B (~3.3 GB), and Qwen3-VL 4B (~2.9 GB). All have first-party GGUF files on Hugging Face.
- GPU acceleration via Vulkan is supported and enabled by default (`n_gpu_layers = -1`). All transformer layers are offloaded when a Vulkan-capable GPU is available. CPU fallback is automatic. The Vulkan backend adds ~54 MB to APK size.
- Model files are downloaded from Hugging Face's public CDN. No authentication is required for the recommended models.
- The existing capture, review, and save flows from feature 001 are reused without modification. This feature adds a new inference provider that plugs into the existing extraction pipeline.
- Minimum device requirements for on-device inference: ARM64 processor, Android 9+ (API 28+), 6 GB RAM. Devices below these specs can still use the remote server provider.
- The app bundles the llama.cpp inference engine as a native library (ARM64 only) with Vulkan GPU backend. x86_64 is not supported for on-device inference; emulator users should use the remote server provider. Only model files are downloaded separately.
- Multimodal inference requires two files per model: the main model GGUF and a multimodal projector GGUF. Both must be present for vision tasks.
- On-device inference will be slower than remote server inference. Users should expect 15-60 seconds for image analysis depending on device capability and model size. The spec for feature 001 (SC-001: "within 10 seconds") applies only to the remote server path.

## Clarifications

### Session 2026-02-03

- Q: Should the app restrict model downloads to Wi-Fi or warn before downloading on cellular? → A: Warn before cellular download, but allow if user confirms.
- Q: Should the model be kept loaded in memory between extractions or unloaded after each? → A: Keep loaded, unload on memory pressure. Fast repeat scans; release when the OS signals low memory.
- Q: What should the progress indicator communicate during on-device extraction? → A: Two-phase indicator — "Loading model…" then "Analyzing…" with elapsed time counter.
- Q: Should the APK bundle the native inference engine for ARM64 only or also x86_64? → A: ARM64 only. All target physical devices are ARM64; developers use the remote server path in emulators.
