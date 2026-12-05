# Technical Decisions Log (`DECISIONS.md`)

Every architectural decision for **Sound-OS-Android** is recorded below in the format:
`Decision | Choice | Evidence | Reason | Alternative Rejected`

---

## 1. Speech-to-Text (STT) Engine
- **Choice:** `SttEngine` interface with `AndroidSpeechRecognizerEngine` as default + `FakeSttEngine` / text-injection path for offline/automated testing.
- **Evidence:** `Sound-OS/stt/stt.py` uses `faster-whisper` (Python/CTranslate2) which is not natively available on Android without bundling 40–80+ MB native binaries; `CONTRACT.md` §1 defines `transcribe(wav_path, lang_hint)` returning `{text, lang, confidence}`.
- **Reason:** Using Android's built-in `SpeechRecognizer` behind `SttEngine` keeps the APK lightweight (~5–10 MB), supports `ar-EG` and `en-US` natively (including offline language packs when downloaded on-device), and allows plugging in `whisper.cpp` or `sherpa-onnx` later without changing any pipeline code.
- **Alternative Rejected:** Bundling `whisper.cpp` + Whisper `small` model (~250 MB) inside the APK directly, which would bloat APK size and fail GitHub/device limits.

## 2. Dave Display Mode
- **Choice:** In-app Jetpack Compose `Canvas` screen (`DaveCharacterCanvas`) as primary UI; no `SYSTEM_ALERT_WINDOW` floating bubble by default.
- **Evidence:** `Sound-OS/ui_tts/dave_character.py` defines a self-contained 420×300 drawing space with moods, blinking, sparkles, and lip-sync; `SYSTEM_ALERT_WINDOW` on Android 10+ requires special user settings navigation and aggressive OEM battery exemptions.
- **Reason:** Full in-app Compose screen works reliably on all Android 8.0–15 devices without special overlay permissions, supports RTL + dark/light Material 3 themes, and keeps the permission onboarding clean.
- **Alternative Rejected:** Always-on floating overlay bubble (`SYSTEM_ALERT_WINDOW`), which complicates permissions and OEM background restrictions.

## 3. SDK Versions (minSdk / targetSdk / compileSdk)
- **Choice:** `minSdk = 26` (Android 8.0), `targetSdk = 35` (Android 15), `compileSdk = 35`.
- **Evidence:** Android 8.0+ provides `NotificationChannel`, `AudioFocusRequest`, and modern `TextToSpeech` `UtteranceProgressListener` APIs; Android 15 (`targetSdk = 35`) requires `FOREGROUND_SERVICE_MICROPHONE` declaration in `AndroidManifest.xml`.
- **Reason:** Covers >96% of active Android devices while meeting modern Play Store / Android 15 foreground service and runtime permission requirements.
- **Alternative Rejected:** `minSdk = 21` (requires legacy notification/audio compatibility boilerplate) or `targetSdk = 33` (outdated foreground service rules).

## 4. Dependency Injection (DI) Approach
- **Choice:** Manual constructor injection via a lightweight `AppContainer` (`ServiceLocator` / `ViewModelProvider.Factory`).
- **Evidence:** The codebase has ~8 core components (`IntentParser`, `SafetyLayer`, `AndroidExecutor`, `AudioPipeline`, `SttEngine`, `TtsManager`, `DaveStateMachine`, `DaveViewModel`).
- **Reason:** Zero KAPT/KSP annotation-processing overhead, faster Gradle builds, trivial unit testing with fakes, and no Hilt/Dagger version-compatibility friction.
- **Alternative Rejected:** Hilt / Koin (unnecessary build-time complexity for a focused single-module app).

## 5. Wake-Word Handling
- **Choice:** Push-to-Talk / Tap-to-Listen button + Continuous RMS VAD listening mode inside `DaveListeningService` (`ForegroundService`), with a `WakeWordDetector` interface supporting keyword/energy trigger and explicit text-injection bypass.
- **Evidence:** `Sound-OS/audio/wakeword.py` uses desktop `openwakeword` / `webrtcvad` / `sounddevice`, which have no direct pure-Kotlin Android equivalent without native ONNX/TFLite models.
- **Reason:** Providing both Tap-to-Listen and RMS-VAD continuous listening (with Echo-Guard) gives immediate reliability on all devices while keeping a clean `WakeWordDetector` interface for future Porcupine/ONNX wake-word integration.
- **Alternative Rejected:** Bundling unverified third-party native wake-word `.so` libraries that could break on ARMv7/x86_64.

## 6. Storage & Build Environment on Host PC
- **Choice:** All project files, JDK 17, Android SDK, and Gradle caches (`GRADLE_USER_HOME`) placed on `D:\` (`D:\Sound-OS-Android`, `D:\DevTools\`).
- **Evidence:** Host `C:` drive has only `0.03 GB` free while `D:` has `561.77 GB` free.
- **Reason:** Prevents disk-full build failures on `C:` and keeps `C:\Users\ya524\.gemini\antigravity\scratch\Sound-OS` 100% untouched.
- **Alternative Rejected:** Building in `C:\Users\ya524\.gemini\antigravity\scratch\`.

## 7. Contract vs. Code Mismatch Log
- **Mismatch Found:** `send_message` intent exists in `intent_parser/rules.py`, `safety/safety_layer.py`, and `executor/__init__.py` (with `recipient` and `message` params), even though `CONTRACT.md` §2 table does not list `send_message`.
- **Resolution:** Per Sources of Truth order, `CONTRACT.md` is #1 for behavior rules, and Python code details are ported in full. `send_message` is included in `IntentParser`, `SafetyLayer`, and `AndroidExecutor` (via `Intent.ACTION_SENDTO` / `sms:` or share intent) and tracked in `REQUIREMENTS_TRACE.md`.
