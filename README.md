# Labs AI

Native Android app prototype built with Kotlin and Jetpack Compose.

## UI included
- Black chat home screen with Labs header and new-chat action
- Sidebar: New Chat, Images, Models, Recent Chats, Settings
- Composer with model selector
- Lab Mini — Gemma 3 4B
- Lab Images — Stable Diffusion 1.5

## Prototype scope
This commit is UI-only. Model downloads, chat inference, image generation, saved conversations, attachments and API integrations are not implemented yet.

## Build
Open this repository in Android Studio. Use JDK 17 and Android SDK 35, allow Gradle sync, then run the app on an Android device or emulator.


## Offline voice assistant foundation

A separate **Voice Chat** screen is being added as the first integration milestone.

### Current implementation
- Opens from the Labs sidebar without replacing the existing chat UI.
- Imports a user-selected GGUF file through Android's Storage Access Framework.
- Validates the GGUF magic header before storing the model in app-private storage.
- Keeps the model out of the APK; users choose and import it on-device.
- Does not add Internet permission for this feature.

### Important implementation status
This milestone is **not yet a working voice chatbot**. GGUF import is implemented, but Gemma inference, offline speech recognition, voice activity detection, and offline speech synthesis still need their native runtimes and compatible speech model assets. The voice action remains disabled until those engines are integrated and tested. No cloud speech service or Android online speech-recognition fallback is used.

### Planned engine integration
- LLM: llama.cpp Android JNI, Gemma 3 4B IT Q4_K_M GGUF.
- Speech recognition / VAD / TTS: sherpa-onnx Android native libraries and compatible local Hindi/English models.
- Conversation storage: Room / SQLite.
- Voice interaction: streaming token output, speech turn detection, and interruption handling.

### Device note
Gemma 3 4B Q4_K_M is a large model. Importing it does not guarantee that it will run smoothly on every 8 GB device. Runtime memory, thermal behaviour, and tokens/second must be measured on the target phone before enabling live chat.
