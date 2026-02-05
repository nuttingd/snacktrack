# Quickstart: On-Device LLM Inference

**Feature**: 002-local-llm-inference

## Prerequisites

- Android Studio with NDK 28+ installed
- JDK 21
- CMake 3.22.1+ (installed via Android Studio SDK Manager)
- ~4 GB free disk space (for llama.cpp build artifacts)

## Setup

### 1. Add llama.cpp submodule

```bash
git submodule add https://github.com/ggml-org/llama.cpp.git external/llama.cpp
git submodule update --init
```

Pin to a known-good commit (post-SmolVLM2 support, post-b5028 segfault fix):
```bash
cd external/llama.cpp
git checkout <commit-hash>  # determine during implementation
cd ../..
```

### 2. Create the `llm` library module

Add to `settings.gradle.kts`:
```kotlin
include(":llm")
```

Create `llm/build.gradle.kts` with NDK configuration and CMake external native build pointing to `llm/src/main/cpp/CMakeLists.txt`.

### 3. Build

```bash
./gradlew assembleDebug
```

First build compiles llama.cpp from source (~2-5 minutes depending on machine). Subsequent builds are incremental.

### 4. Test with a model

Download test model files to device:
```bash
# On host machine
wget https://huggingface.co/ggml-org/SmolVLM2-2.2B-Instruct-GGUF/resolve/main/SmolVLM2-2.2B-Instruct-Q4_K_M.gguf
wget https://huggingface.co/ggml-org/SmolVLM2-2.2B-Instruct-GGUF/resolve/main/mmproj-SmolVLM2-2.2B-Instruct-Q8_0.gguf

# Push to device app storage (debug only)
adb push SmolVLM2-2.2B-Instruct-Q4_K_M.gguf /data/local/tmp/
adb push mmproj-SmolVLM2-2.2B-Instruct-Q8_0.gguf /data/local/tmp/
```

### 5. Verify

- Open app → Settings → Select "On-Device Model"
- Select the SmolVLM2 model
- Return to capture screen
- Photograph a nutrition label
- Verify extraction completes (expect 15-60 seconds on first run)

## Project Structure (new files)

```
macros/
├── external/
│   └── llama.cpp/              # git submodule
├── llm/                        # new Gradle module
│   ├── build.gradle.kts
│   └── src/main/
│       ├── cpp/
│       │   ├── CMakeLists.txt
│       │   └── llm_jni.cpp     # JNI bindings (text + mtmd)
│       └── java/dev/nutting/macros/llm/
│           └── LlmEngine.kt    # Kotlin JNI wrapper
├── app/
│   └── src/main/java/dev/nutting/macros/
│       ├── domain/
│       │   ├── InferenceProvider.kt      # new interface
│       │   ├── LocalInferenceProvider.kt # new
│       │   ├── RemoteInferenceProvider.kt # new (wraps LlmApiClient)
│       │   └── NutritionExtractor.kt     # modified
│       ├── data/
│       │   ├── local/
│       │   │   └── model/
│       │   │       ├── LocalModel.kt         # new entity
│       │   │       └── ModelRegistry.kt      # new hardcoded list
│       │   └── preferences/
│       │       └── ServerConfigDataStore.kt  # modified (add provider fields)
│       ├── ui/
│       │   ├── settings/
│       │   │   ├── SettingsViewModel.kt      # modified (provider toggle)
│       │   │   └── SettingsScreen.kt         # modified (provider toggle UI)
│       │   └── modelmanagement/
│       │       ├── ModelManagementViewModel.kt # new
│       │       └── ModelManagementScreen.kt    # new
│       ├── util/
│       │   ├── ImageCompressor.kt            # modified (return bytes)
│       │   └── ModelDownloader.kt            # new
│       └── SnackTrackApp.kt                      # modified (provider wiring)
└── settings.gradle.kts                       # modified (include :llm)
```

## Key Technical Notes

- **First build is slow**: llama.cpp compiles ~500 C/C++ files. Budget 2-5 minutes. Incremental builds are fast.
- **APK size increase**: ~15-25 MB for the ARM64 native libraries.
- **Testing on emulator**: On-device inference requires ARM64 hardware. Use the remote server provider for emulator testing. JNI loading will fail on x86_64 emulators.
- **Memory**: The 2.2B Q4_K_M model uses ~2-3 GB RAM when loaded. Test on devices with 6+ GB total RAM.
