# Quickstart: Label-Scanning Nutrition Tracker

**Branch**: `001-barcode-nutrition-tracker`

## Prerequisites

- JDK 21
- Android SDK 36
- Android device or emulator (API 28+) with camera
- An OpenAI-compatible LLM server with a vision model (e.g., Ollama with `llava`, OpenAI API with `gpt-4o`)

## Build & Run

```sh
git checkout 001-barcode-nutrition-tracker
./gradlew assembleDebug
# Install on device/emulator via Android Studio or:
adb install app/build/outputs/apk/debug/app-debug.apk
```

## First Use

1. Open the app → you'll see an empty daily summary.
2. Go to **Settings** → enter your LLM server base URL (e.g., `http://192.168.1.100:11434/v1` for Ollama).
3. Optionally enter an API key if your server requires one.
4. Tap **Connect** → select a vision-capable model from the list.
5. Return to the daily summary → tap the **Capture** button.
6. Photograph a nutrition label → review the extracted values → select a meal → save.

## Test

```sh
./gradlew test           # Unit tests (JUnit 4 + Robolectric)
./gradlew lintDebug      # Lint checks
```

## Key Files

| File | Purpose |
|------|---------|
| `data/local/entity/FoodEntryEntity.kt` | Room entity for logged food |
| `data/local/dao/FoodEntryDao.kt` | Room DAO for CRUD + totals queries |
| `data/remote/LlmApiClient.kt` | OpenAI-compatible vision API client |
| `data/remote/model/NutritionExtraction.kt` | JSON schema for LLM response |
| `domain/NutritionExtractor.kt` | Image → LLM → parsed extraction |
| `ui/dailysummary/DailySummaryScreen.kt` | Home screen with totals + entry list |
| `ui/capture/CaptureScreen.kt` | CameraX viewfinder + capture |
| `ui/review/ReviewScreen.kt` | Review/edit extracted values before save |
| `ui/settings/SettingsScreen.kt` | LLM server configuration |

## Dependencies Added (beyond template)

| Dependency | Purpose |
|------------|---------|
| Room 2.8.4 | Local persistence |
| CameraX 1.5.1 + camera-compose | Image capture with Compose |
| Tink (tink-android) | Encrypted API key storage |
| DataStore Preferences 1.2.0 | Server configuration |
| kotlinx-serialization-json 1.8.0 | LLM response parsing |
| Navigation Compose | Screen navigation |
| KSP | Room annotation processing |
