<p align="center">
  <img src="app/src/main/ic_launcher-playstore.png" width="128" alt="SnackTrack icon" />
</p>

# SnackTrack

A nutrition tracking app for Android. Photograph a nutrition label, extract the data with an LLM (on-device or remote), and log what you eat.

## Features

- **Label scanning** — Point your camera at a nutrition facts panel and let an LLM extract calories, protein, carbs, fat, and serving size automatically
- **On-device inference** — Run a vision model locally via llama.cpp with no network dependency (ARM64, 6 GB+ RAM)
- **Remote server support** — Connect to any OpenAI-compatible LLM server (Ollama, llama.cpp server, etc.) for faster extraction
- **Model management** — Browse recommended models, download with resume support, import custom GGUF files, or delete to reclaim storage
- **Daily summary** — View today's totals and entries grouped by meal (breakfast, lunch, dinner, snack)
- **Review and edit** — Check extracted values before saving; adjust servings or correct fields as needed
- **Provider switching** — Toggle between on-device and remote inference in settings
- **Material 3** — Dynamic color, light/dark theme, edge-to-edge display

## Building

Requires JDK 21+ and Android SDK 36. Min SDK is 28 (Android 9).

```sh
git submodule update --init --recursive
./gradlew assembleDebug
```

For a signed release build, copy `keystore.properties.example` to `keystore.properties` and fill in your keystore details, then:

```sh
./gradlew assembleRelease
```

## Testing

```sh
./gradlew test
```

## License

[MIT](LICENSE)
