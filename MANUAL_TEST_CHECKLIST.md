# Manual Device Test Checklist (`MANUAL_TEST_CHECKLIST.md`)

Everything marked `NEEDS-DEVICE-TEST` in `REQUIREMENTS_TRACE.md` must be verified on a physical Android phone following these steps:

## 1. Installation & Permissions Onboarding
- [ ] Install `app-debug.apk` on an Android phone (Android 8.0+).
- [ ] Tap the Shield/Security icon in the top bar to open **Permissions Setup**.
- [ ] Grant **Microphone Access** (`RECORD_AUDIO`).
- [ ] Grant **Notifications** (`POST_NOTIFICATIONS` on Android 13+).
- [ ] Grant **Modify System Settings** (`WRITE_SETTINGS`) and verify status changes to **Granted**.
- [ ] (Optional) Enable **Sound-OS & Dave** in Accessibility Settings.

## 2. Silent Text Simulation Mode
- [ ] Type `افتح الحاسبة وعلي الصوت` and tap Send -> Calculator opens, media volume increases, Dave hops (`OK` mood) with sparkles and speaks Arabic confirmation.
- [ ] Type `brightness up` -> screen brightness increases.
- [ ] Type `ابحث عن طقس القاهرة` -> browser/search opens with query.
- [ ] Type `اعمل ملف test.txt` then `امسح ملف test.txt` -> Safety confirmation dialog appears; tap **Cancel** (file remains), repeat and tap **Yes, Continue** (file deleted).
- [ ] Type `اقفل التطبيق` -> returns Home if Accessibility Service is enabled, or shows clear `Unsupported` message if disabled.

## 3. Live Microphone, STT & Language Switching
- [ ] Tap **Tap to Speak** with `AR` selected and say `"افتح الإعدادات"` -> Settings opens.
- [ ] Tap the `AR`/`EN` chip to switch to `EN`, tap **Tap to Speak**, and say `"volume down"` -> volume decreases.
- [ ] Test offline/airplane mode to verify clean error message when STT has no offline model/network.

## 4. TTS Lip-Sync & Echo-Guard
- [ ] Watch Dave's mouth animate while `TextToSpeech` (`ar-EG` / `en-US`) speaks a response.
- [ ] Verify Dave does not re-trigger on his own spoken response.

## 5. Background ForegroundService
- [ ] Tap **BG** button -> persistent notification `"Listening for voice commands"` appears.
- [ ] Minimize the app and verify the notification stays active; tap **Stop Listening** to cleanly stop the service.
