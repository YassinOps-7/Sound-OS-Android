# Improvement Ideas (`IMPROVEMENTS.md`)

Prioritized post-release ideas (not implemented in the initial port):

1. **Offline `whisper.cpp` / `sherpa-onnx` STT Plugin (High Priority)**
   - **Benefit:** 100% offline Egyptian Arabic STT without depending on Google Speech Services or network.
   - **Effort:** Medium–High (NDK/JNI packaging + ~40–80 MB quantized model download on first run).
   - **Risk:** Increases APK/storage footprint and battery usage during inference.

2. **On-Device Wake-Word Model ("يا ديف" / "Hey Dave") (High Priority)**
   - **Benefit:** Hands-free activation while screen is on or in background service.
   - **Effort:** Medium (train/bundle lightweight TFLite/ONNX keyword spotter behind `WakeWordDetector`).
   - **Risk:** False triggers in noisy environments and higher standby battery drain.

3. **Floating Overlay Bubble (`SYSTEM_ALERT_WINDOW`) (Medium Priority)**
   - **Benefit:** Keep Dave visible over other apps (YouTube, WhatsApp, Chrome).
   - **Effort:** Medium (`WindowManager` overlay service + drag gesture).
   - **Risk:** Requires special user permission and OEM battery-optimization exemptions.

4. **Dynamic Installed-App Alias Discovery (Medium Priority)**
   - **Benefit:** Automatically map Arabic/English names of any installed app (WhatsApp, Spotify, Telegram) without hardcoding package lists.
   - **Effort:** Low–Medium (query `PackageManager` labels at startup and cache in `IntentRules`).
   - **Risk:** Needs careful fuzzy threshold tuning to avoid false matches.

5. **Instrumented Compose UI Tests (`androidTest`) (Low Priority)**
   - **Benefit:** Automated UI verification on Android emulator in CI.
   - **Effort:** Low–Medium.
   - **Risk:** Slower CI runs due to emulator boot time.
