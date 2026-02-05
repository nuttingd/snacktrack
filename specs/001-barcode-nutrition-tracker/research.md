# Research: Label-Scanning Nutrition Tracker

**Date**: 2026-02-03
**Branch**: `001-barcode-nutrition-tracker`

## 1. Local Persistence — Room

**Decision**: Room 2.8.4 with KSP
**Rationale**: Standard Jetpack persistence, Kotlin-first with Flow support, works with Robolectric. Already used in Pocket LLM. KSP required (KAPT deprecated).
**Alternatives considered**:
- SQLDelight: More SQL-centric, less ecosystem alignment with Jetpack.
- Raw SQLite: No reason to avoid Room for this schema complexity.

**Dependencies**:
```kotlin
val roomVersion = "2.8.4"
implementation("androidx.room:room-runtime:$roomVersion")
implementation("androidx.room:room-ktx:$roomVersion")
ksp("androidx.room:room-compiler:$roomVersion")
```
**KSP plugin**: `com.google.devtools.ksp` — version must match Kotlin prefix (2.2.x for Kotlin 2.2.10).

## 2. Camera — CameraX with Compose

**Decision**: CameraX 1.5.1 with camera-compose 1.5.1
**Rationale**: Native Compose integration via `CameraXViewfinder` composable — no AndroidView wrapper needed. Stable since September 2025. Handles camera lifecycle, preview, and image capture.
**Alternatives considered**:
- Camera2 API directly: Too low-level, CameraX wraps it.
- Third-party camera libs: Unnecessary given CameraX Compose support.

**Dependencies**:
```kotlin
val cameraxVersion = "1.5.1"
implementation("androidx.camera:camera-core:$cameraxVersion")
implementation("androidx.camera:camera-camera2:$cameraxVersion")
implementation("androidx.camera:camera-lifecycle:$cameraxVersion")
implementation("androidx.camera:camera-view:$cameraxVersion")
implementation("androidx.camera:camera-compose:$cameraxVersion")
```

**Note**: Requires `CAMERA` permission in manifest.

## 3. Encrypted Storage — Tink

**Decision**: Google Tink (tink-android) for API key encryption
**Rationale**: EncryptedSharedPreferences is deprecated as of 2026. Tink + DataStore is the recommended pattern. Already used in Pocket LLM. Platform-independent encryption, no Android Keystore fragmentation issues.
**Alternatives considered**:
- EncryptedSharedPreferences (Jetpack Security): Deprecated.
- Android Keystore directly: Fragmented behavior across devices.

**Dependencies**:
```kotlin
implementation("com.google.crypto.tink:tink-android:1.8.0")
```

## 4. Server Configuration — DataStore Preferences

**Decision**: Jetpack DataStore Preferences 1.2.0
**Rationale**: Async, coroutine-friendly, replaces SharedPreferences. Stores server URL, selected model, timeout. API key stored separately via Tink-encrypted DataStore.
**Alternatives considered**:
- Room: Overkill for a single config record.
- SharedPreferences: Deprecated pattern.

**Dependencies**:
```kotlin
implementation("androidx.datastore:datastore-preferences:1.2.0")
```

## 5. JSON Serialization — kotlinx-serialization

**Decision**: kotlinx-serialization-json 1.8.0 (compatible with Kotlin 2.2.10)
**Rationale**: Already used by Ktor for content negotiation. Parses LLM JSON responses into typed data classes. Compiler plugin, no reflection.
**Alternatives considered**:
- Gson: Reflection-based, slower, less Kotlin-idiomatic.
- Moshi: Good but kotlinx-serialization already in the stack via Ktor.

**Note**: kotlinx-serialization 1.10.0 targets Kotlin 2.3.0. Use 1.8.0 to match Kotlin 2.2.10. Upgrade when Kotlin is bumped.

**Dependencies**:
```kotlin
// Plugin (project-level)
id("org.jetbrains.kotlin.plugin.serialization") version "2.2.10" apply false

// Dependency
implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.0")
```

## 6. Navigation — Jetpack Navigation Compose

**Decision**: Navigation Compose 2.9.0-alpha06
**Rationale**: Mature, well-documented, type-safe routes via Kotlin Serialization. Navigation3 is too new (alpha) for production use despite being Compose-first. Standard Navigation Compose is stable and sufficient for 5 screens.
**Alternatives considered**:
- Navigation3: Alpha, limited documentation and community patterns.
- Manual navigation with state: Viable for 5 screens but loses deep linking and back stack management.

**Dependencies**:
```kotlin
implementation("androidx.navigation:navigation-compose:2.9.0-alpha06")
```

## 7. Image Compression — Adapted from Pocket LLM

**Decision**: Reuse Pocket LLM's `ImageCompressor` utility (adapted)
**Rationale**: Pocket LLM already compresses images for LLM vision APIs. Same pattern: resize to max 1024px, JPEG at 85% quality, encode to base64 data URL. No new dependency needed — uses Android Bitmap APIs.
**Alternatives considered**:
- Sending full-resolution images: Wastes bandwidth/tokens, slower LLM response.

## 8. LLM API Client — Adapted from Pocket LLM

**Decision**: Adapt Pocket LLM's `OpenAiApiClient` (simplified — no streaming, no tool calling)
**Rationale**: Pocket LLM has a production-tested Ktor + OkHttp client for OpenAI-compatible APIs with vision support. For Macros, we only need a single non-streaming chat completion call with an image attachment. Strip streaming, tool calling, and conversation management. Keep: image content parts, error handling (`ApiException` sealed class), retry logic.
**Alternatives considered**:
- OpenAI official SDK: Heavier, less control, not needed for one endpoint.
- Retrofit: Could work but Ktor is already in the stack.

**Reuse from Pocket LLM**:
- `OpenAiApiClient.kt` → simplified to `LlmApiClient.kt`
- `model/ChatCompletionRequest.kt`, `ChatCompletionResponse.kt`, `ContentPart.kt`
- `ApiException.kt` sealed class
- `ImageCompressor.kt`
- `EncryptedDataStore.kt`
- `retryWithBackoff()` utility
