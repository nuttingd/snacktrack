# Implementation Plan: Label-Scanning Nutrition Tracker

**Branch**: `001-barcode-nutrition-tracker` | **Date**: 2026-02-03 | **Spec**: [spec.md](spec.md)
**Input**: Feature specification from `/specs/001-barcode-nutrition-tracker/spec.md`

## Summary

Build a nutrition tracking Android app that photographs nutrition labels, sends them to a user-configured OpenAI-compatible LLM server for structured JSON extraction, and logs the data locally. The app displays daily totals grouped by meal (breakfast, lunch, dinner, snack). Networking, image compression, and server configuration patterns are adapted from Pocket LLM. No third-party food database — the label is the source of truth.

## Technical Context

**Language/Version**: Kotlin (managed by Kotlin Gradle Plugin 2.2.10)
**Primary Dependencies**:
- Jetpack Compose (BOM 2026.01.00) + Material 3
- Ktor Client 3.4.0 + OkHttp engine (OpenAI-compatible API)
- kotlinx-serialization-json (JSON parsing for LLM responses)
- Room 2.8.x (local persistence)
- CameraX (image capture)
- Google Tink 1.13.0 (encrypted API key storage)
- Jetpack DataStore Preferences (server configuration)
**Storage**: Room (SQLite) for food entries; DataStore for server config; encrypted DataStore for API key
**Testing**: JUnit 4 + Robolectric (local JVM); BDD-style test names
**Target Platform**: Android (compileSdk 36, minSdk 28, targetSdk 36)
**Project Type**: Mobile — single Gradle module (`app/`)
**Performance Goals**: Label extraction < 10s (LLM-dependent); UI at 60fps; daily summary loads instantly from local DB
**Constraints**: Offline-capable for viewing/manual entry; LLM extraction requires network; single `app/` module; no DI framework
**Scale/Scope**: Single user, local-only, ~5 screens (daily summary, capture, review/edit, manual entry, settings)

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Principle | Status | Notes |
|-----------|--------|-------|
| I. MVVM-Compose Single Module | PASS | Single `app/` module, Compose UI, UiState per ViewModel |
| II. Simplicity & No Premature Abstraction | PASS | No DI framework. Manual construction via AppContainer. Repository only where needed (FoodEntryRepository serves ViewModel + potential export). |
| III. Test Coverage — Value Over Volume | PASS | Tests target: JSON parsing, macro arithmetic, serving scaling, date grouping. No trivial tests. |
| IV. Conventional Commits & Semantic Release | PASS | Existing CI pipeline. All commits follow convention. |
| V. Accessibility-First | PASS | contentDescription on all non-text elements, 48dp touch targets, dynamic font scaling, WCAG AA contrast. |
| VI. BDD Spec-Driven Development | PASS | 6 user stories with Given/When/Then scenarios drive implementation and tests. |
| VII. Polished Material Design UX | PASS | M3 components, proper loading/empty/error states, edge-to-edge, TopAppBar + FAB. |
| VIII. Debuggable Error Handling | PASS | Log.e at catch sites, Log.d for LLM request lifecycle. No silent swallowing. |

No violations. Complexity Tracking table not needed.

## Project Structure

### Documentation (this feature)

```text
specs/001-barcode-nutrition-tracker/
├── plan.md              # This file
├── research.md          # Phase 0 output
├── data-model.md        # Phase 1 output
├── quickstart.md        # Phase 1 output
├── contracts/           # Phase 1 output
│   └── llm-extraction.md
└── tasks.md             # Phase 2 output (/speckit.tasks)
```

### Source Code (repository root)

```text
app/src/main/java/dev/nutting/macros/
├── MainActivity.kt
├── SnackTrackApp.kt                    # AppContainer, manual DI
├── data/
│   ├── local/
│   │   ├── SnackTrackDatabase.kt       # Room database
│   │   ├── dao/
│   │   │   └── FoodEntryDao.kt
│   │   └── entity/
│   │       └── FoodEntryEntity.kt
│   ├── preferences/
│   │   ├── ServerConfigDataStore.kt # Server URL, model, timeout
│   │   └── EncryptedDataStore.kt    # API key (Tink-encrypted)
│   └── remote/
│       ├── LlmApiClient.kt         # OpenAI-compatible vision API
│       └── model/
│           ├── ChatRequest.kt       # OpenAI chat completion models
│           ├── ChatResponse.kt
│           └── NutritionExtraction.kt  # JSON schema for extraction result
├── domain/
│   └── NutritionExtractor.kt       # Orchestrates image → LLM → parsed result
├── ui/
│   ├── dailysummary/
│   │   ├── DailySummaryScreen.kt
│   │   └── DailySummaryViewModel.kt
│   ├── capture/
│   │   ├── CaptureScreen.kt        # CameraX viewfinder + capture
│   │   └── CaptureViewModel.kt
│   ├── review/
│   │   ├── ReviewScreen.kt         # Edit extracted/manual values before save
│   │   └── ReviewViewModel.kt
│   ├── settings/
│   │   ├── SettingsScreen.kt
│   │   └── SettingsViewModel.kt
│   ├── navigation/
│   │   └── SnackTrackNavigation.kt
│   └── theme/
│       └── Theme.kt
└── util/
    └── ImageCompressor.kt           # Resize + JPEG compress + base64 encode

app/src/test/java/dev/nutting/macros/
├── data/
│   ├── local/dao/
│   │   └── FoodEntryDaoTest.kt
│   └── remote/
│       └── LlmApiClientTest.kt
├── domain/
│   └── NutritionExtractorTest.kt    # JSON parsing, error handling
└── ui/
    └── dailysummary/
        └── DailySummaryViewModelTest.kt  # Macro arithmetic, grouping
```

**Structure Decision**: Single Android module (`app/`), feature separation via packages. Follows constitution principle I (single module) and II (no unnecessary abstraction). The `data/remote` package adapts Pocket LLM's networking patterns. The `domain/` package contains the extraction orchestrator — the only non-trivial business logic beyond CRUD.

## Complexity Tracking

> No violations detected. Table not needed.
