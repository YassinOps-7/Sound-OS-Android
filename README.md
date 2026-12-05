# Sound-OS & Dave — Native Android App

Bilingual (Egyptian Arabic `ar-EG` + English `en-US`) voice command assistant with an animated character (**Dave**), ported to native **Kotlin + Jetpack Compose (Material 3)**.

> **Isolation:** This repository is standalone on `D:\Sound-OS-Android`. The original Python/Linux `Sound-OS` repository is untouched.

---

## Build & Run

### Prerequisites
- **JDK 17**
- **Android SDK** (`compileSdk = 35`, `minSdk = 26`, `targetSdk = 35`)

### Commands (Windows PowerShell with `D:\DevTools`)
```powershell
$env:JAVA_HOME = "D:\DevTools\jdk-17"
$env:ANDROID_HOME = "D:\DevTools\Android\Sdk"
$env:GRADLE_USER_HOME = "D:\DevTools\gradle-home"

# Run all JVM unit tests
.\gradlew.bat testDebugUnitTest --no-daemon

# Run Android Lint
.\gradlew.bat lint --no-daemon

# Build Debug APK
.\gradlew.bat assembleDebug --no-daemon
```

APK output:
`D:\Sound-OS-Android\app\build\outputs\apk\debug\app-debug.apk`

---

## Install on Phone

### Option A: USB + ADB
```powershell
D:\DevTools\Android\Sdk\platform-tools\adb.exe install -r D:\Sound-OS-Android\app\build\outputs\apk\debug\app-debug.apk
```

### Option B: Direct APK Transfer
1. Copy `app-debug.apk` to your Android phone.
2. Tap it in the Files app, allow **Install unknown apps**, and install.

---

## Permissions
- **`RECORD_AUDIO`**: Required for live voice commands. (The in-app **Text Command Bar** works without it.)
- **`POST_NOTIFICATIONS`**: Required on Android 13+ for the background listening `ForegroundService` notification.
- **`WRITE_SETTINGS`**: Required for `brightness_up` / `brightness_down` (opened via onboarding).
- **`AccessibilityService`** (Optional): Enables `close_app` (`GLOBAL_ACTION_HOME`) and `shutdown` (`GLOBAL_ACTION_POWER_DIALOG`). Without it, Dave returns a clear bilingual explanation.

---

## How to Test Each Intent (via Text Command Bar or Voice)
| Intent | Arabic Example | English Example |
| :--- | :--- | :--- |
| `open_app` | `افتح الحاسبة` | `open calculator` |
| `close_app` | `اقفل التطبيق` | `close this app` |
| `volume_up` | `علي الصوت` | `turn up the volume` |
| `volume_down` | `وطي الصوت` | `volume down` |
| `mute` | `اكتم الصوت` | `mute` |
| `brightness_up` | `علي السطوع` | `brightness up` |
| `brightness_down` | `وطي الإضاءة` | `dim the screen` |
| `web_search` | `ابحث عن طقس القاهرة` | `search for cairo weather` |
| `play_media` | `شغل قران` | `play music` |
| `create_file` | `اعمل ملف notes.txt` | `create file notes.txt` |
| `delete_file` | `امسح ملف notes.txt` | `delete file notes.txt` |
| `open_folder` | `افتح التحميلات` | `open downloads` |
| `send_message` | `ابعت رساله ل احمد بتقول سلام` | `send message to ahmed saying hi` |
| `shutdown` | `اقفل الجهاز` | `shut down` |
