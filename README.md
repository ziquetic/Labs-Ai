# Labs AI

Native Android app (Kotlin + Jetpack Compose) by ZIQUETIC.

## What works
- **Lab Mini** — Gemma 4 E2B running fully on-device (LiteRT-LM, GPU with CPU fallback). Streaming replies, photo understanding, text/code file attachments, Hindi / English / Hinglish.
- **Lab Images** — free online image generation (Pollinations) and **photo editing**: pick your own photo with the photo button, write what to change, and the photo is edited.
  - Your Hindi/Hinglish request is first rewritten into a precise English prompt by Lab Mini (can be switched off in Settings). The final prompt is shown under the result.
- Model download with pause / resume / cancel, foreground notification, and the model file survives an uninstall (stored in `Android/media`).
- Saved chats (rename, delete), image gallery with save/share, settings (processor, creativity, system prompt, optional Pollinations token).

## Notes
- Lab Images needs internet. Free Pollinations limits apply (about one image at a time, with a wait between images). For photo editing the photo is uploaded to a temporary public link so the image model can read it.
- Debug APKs from CI are signed with a different key on every run, so uninstall the old app before installing a new build. To keep one key, add the repo secrets `LABS_KEYSTORE_BASE64`, `LABS_KEYSTORE_PASSWORD`, `LABS_KEY_ALIAS`, `LABS_KEY_PASSWORD`.

## Build
Open in Android Studio (JDK 17, Android SDK 35) and run, or let GitHub Actions build the APK (`Labs-AI-debug-apk` artifact).
