# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project Overview

Template Android app using Jetpack Compose and Material 3. Clone and build to get a working app immediately.

## Build & Test Commands

```sh
./gradlew assembleDebug          # debug build
./gradlew assembleRelease        # signed release (needs keystore.properties)
./gradlew test                   # unit tests
./gradlew connectedAndroidTest   # instrumented tests (needs device/emulator)
./gradlew lintDebug              # lint checks
```

Requires JDK 21 and Android SDK 36. Min SDK is 28.

## Architecture

Single-module Android app (`app/`) using MVVM with Jetpack Compose.

**Package:** `dev.nutting.snacktrack`

## Key Patterns

- State flows through a single `UiState` data class in the ViewModel
- No DI framework; manual/singleton pattern
- Material 3 with dynamic color support (light/dark)

## Release Pipeline

Uses semantic-release on the `main` branch with Conventional Commits. CI (GitHub Actions) builds a signed APK and creates a GitHub release. Version codes follow `MAJOR*10000 + MINOR*100 + PATCH` (managed by `scripts/set-version.sh`).

## Active Technologies
- Kotlin (managed by Kotlin Gradle Plugin 2.2.10) (001-barcode-nutrition-tracker)
- Room (SQLite) for food entries; DataStore for server config; encrypted DataStore for API key (001-barcode-nutrition-tracker)
- Kotlin (Kotlin Gradle Plugin managed) + C/C++ (llama.cpp via NDK) + llama.cpp (git submodule, C/C++), mtmd (multimodal library within llama.cpp), OkHttp (model downloads), existing Ktor/Room/DataStore/CameraX stack (002-local-llm-inference)
- DataStore for model metadata and provider config; `getExternalFilesDir()` for GGUF model files (002-local-llm-inference)
- Kotlin (Kotlin Gradle Plugin managed), existing C/C++ via NDK (no changes to native layer) + Room (schema migration), CameraX (existing), existing Ktor/DataStore/Compose stack. No new libraries. (003-async-capture-queue)
- Room SQLite (extended FoodEntryEntity), `getExternalFilesDir("captures")` for JPEG images (003-async-capture-queue)
- Kotlin (Kotlin Gradle Plugin managed), existing C/C++ via NDK (no changes to native layer) + ML Kit Barcode Scanning (NEW: `com.google.mlkit:barcode-scanning:17.3.0`), Room (schema migration), CameraX (existing), existing Ktor/DataStore/Compose stack (004-barcode-capture-flow)
- Room SQLite (extended FoodEntryEntity with `upc` + `productImagePath` columns), `getExternalFilesDir("captures")` for JPEG images (004-barcode-capture-flow)
- Kotlin (managed by Kotlin Gradle Plugin 2.2.10) + Jetpack Compose, Material 3, Room (SQLite), CameraX, ML Kit Barcode Scanning, Coil (image loading), Ktor, DataStore (005-product-entity-separation)
- Room SQLite (local database), `getExternalFilesDir("captures")` for JPEG images (005-product-entity-separation)
- Kotlin (managed by Kotlin Gradle Plugin 2.2.10) + Jetpack Compose, Material 3, Room (SQLite), CameraX, ML Kit Barcode Scanning, Coil (image loading), Ktor, DataStore, FileProvider (for camera intents) (005-product-entity-separation)

## Recent Changes
- 001-barcode-nutrition-tracker: Added Kotlin (managed by Kotlin Gradle Plugin 2.2.10)
