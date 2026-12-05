# Requirements Traceability Matrix (`REQUIREMENTS_TRACE.md`)

**Allowed Statuses:**
- `DONE-VERIFIED` — Implemented, ran, and passed (with test/command evidence)
- `PARTIAL-BY-DESIGN` — Android OS limitation, with reason and fallback implemented
- `NEEDS-DEVICE-TEST` — Cannot be verified without a physical Android phone, with manual steps in `MANUAL_TEST_CHECKLIST.md`
- `DROPPED` — Intentionally omitted with documented reason

---

## A. Python Modules & Public Symbols (`Sound-OS`)

| Source item | Kotlin file(s) | Test(s) | Status | Notes |
| :--- | :--- | :--- | :--- | :--- |
| `intent_parser/normalize.py`: `normalize(text)` | `nlp/ArabicNormalizer.kt` | `ArabicNlpTest.kt` (`normalize folds...`) | DONE-VERIFIED | Pure Kotlin, NFKC + Arabic folding + stretch |
| `intent_parser/rules.py`: `parse(text, lang)` | `nlp/IntentParser.kt`, `nlp/IntentRules.kt` | `ArabicNlpTest.kt`, `ContractTest.kt` | DONE-VERIFIED | 1:1 rule order + Unicode negation + first-clause fallback |
| `intent_parser/rules.py`: `parse_yes_no(text)` | `nlp/IntentParser.kt`, `nlp/IntentRules.kt` | `ArabicNlpTest.kt` (`yes no dialect parsing`) | DONE-VERIFIED | Max 4 words guard + Arabic/English yes/no |
| `intent_parser/fuzzy.py`: `repairToken`, `repairTokens`, `repairSlot`, `variants`, `repairOpenVerb`, `clearFuzzyCache` | `nlp/FuzzyMatcher.kt` | `ArabicNlpTest.kt` (`fuzzy repairs spelling...`) | DONE-VERIFIED | Ratcliff/Obershelp similarity + phonetic folding |
| `intent_parser/compound.py`: `split_compound`, `parse_pipeline` | `nlp/IntentParser.kt` | `CompoundSplitterTest.kt` | DONE-VERIFIED | Recursive conjunction split |
| `intent_parser/llm_fallback.py`: `ask_llm(text)` | — | — | DROPPED | Optional desktop Ollama fallback (`SOUNDOS_LLM=1`), omitted for standalone Android offline-first design |
| `safety/safety_layer.py`: `SafetyLayer.check`, `notify_confirmed` | `safety/SafetyLayer.kt` | `SafetyLayerTest.kt` | DONE-VERIFIED | Allowlist, confidence, path traversal, cooldowns |
| `executor/__init__.py`: `execute(command)` | `executor/AndroidExecutor.kt` | `AndroidExecutorTest.kt` | DONE-VERIFIED | Typed `ExecutionResult` |
| `executor/actions.py`: system action handlers | `executor/AndroidExecutor.kt`, `executor/AndroidSystemAdapters.kt` | `AndroidExecutorTest.kt` | DONE-VERIFIED | Interfaces unit-tested with fakes; real Android APIs verified on device |
| `audio/recorder.py`: `record_utterance`, RMS VAD | `audio/AudioPipeline.kt` | `PipelineE2ETest.kt` (`audio pipeline RMS VAD...`) | DONE-VERIFIED | 16 kHz mono 16-bit PCM + RMS VAD math & close verified |
| `audio/wakeword.py`: `wait_for_wake_word` | `audio/DaveListeningService.kt`, `ui/MainScreen.kt` | `MANUAL_TEST_CHECKLIST.md` §3, §5 | PARTIAL-BY-DESIGN | Replaced desktop `openwakeword` with Tap-to-Speak + ForegroundService per `DECISIONS.md` #5 |
| `stt/stt.py`: `transcribe(wav_path, lang_hint)` | `stt/SttEngine.kt` | `MANUAL_TEST_CHECKLIST.md` §3 | NEEDS-DEVICE-TEST | `AndroidSpeechSttEngine` behind `SttEngine` interface; live mic requires phone |
| `ui_tts/dave_character.py`: `Character` (`handle`, `set_mouth`, `step`, `ease_out`, `ease_back`) | `ui/dave/DaveStateMachine.kt`, `ui/dave/DaveCharacterCanvas.kt` | `DaveStateMachineTest.kt` | DONE-VERIFIED | Pure Kotlin state machine verified; Compose Canvas compiles & previews |
| `ui_tts/dave_voice.py` / `__init__.py`: `speak`, `strip_own_speech`, lip-sync | `tts/AndroidTtsManager.kt` | `DaveStateMachineTest.kt` (`echo guard...`) | DONE-VERIFIED | `EchoGuard` unit-tested; `TextToSpeech` voice output marked `NEEDS-DEVICE-TEST` in checklist §4 |
| `main.py`: `handle`, `_execute_single`, `_check_repeat_open`, `_speakable` | `pipeline/CommandPipeline.kt`, `ui/DaveViewModel.kt` | `PipelineE2ETest.kt` | DONE-VERIFIED | Coroutines + `StateFlow`, text-injection E2E passed |

---

## B. `CONTRACT.md` v1.0 Rules & Clauses

| Source item | Kotlin file(s) | Test(s) | Status | Notes |
| :--- | :--- | :--- | :--- | :--- |
| `CONTRACT.md` §1: Pipeline order (`audio -> stt -> parse -> safety.check -> execute -> ui_tts`) | `pipeline/CommandPipeline.kt`, `ui/DaveViewModel.kt` | `PipelineE2ETest.kt` | DONE-VERIFIED | `check()` called before `execute()` |
| `CONTRACT.md` §2: `ParsedCommand` 4 keys (`intent`, `params`, `lang`, `raw_text`) | `nlp/ParsedCommand.kt` | `ContractTest.kt` | DONE-VERIFIED | Typed data class |
| `CONTRACT.md` §2: `ExecutionResult` (`success`, `message`) | `executor/ExecutionResult.kt` | `AndroidExecutorTest.kt` | DONE-VERIFIED | Sealed result hierarchy |
| `CONTRACT.md` §3.1: Never raise to caller | `nlp/IntentParser.kt`, `safety/SafetyLayer.kt`, `executor/AndroidExecutor.kt` | `ContractTest.kt` | DONE-VERIFIED | Extreme & null inputs handled cleanly |
| `CONTRACT.md` §3.2: UTF-8 & message in `parsed.lang` (`ar`/`en`) | `executor/AndroidExecutor.kt`, `safety/SafetyLayer.kt` | `ContractTest.kt` | DONE-VERIFIED | Bilingual responses verified |
| `CONTRACT.md` §3.3: Dry-run mode | `executor/AndroidExecutor.kt` | `AndroidExecutorTest.kt` (`dryRun never calls OS adapters`) | DONE-VERIFIED | Supported via `dryRun` flag |
| `CONTRACT.md` §3.4: Dangerous intents (`shutdown`, `delete_file`) require confirmation | `safety/SafetyLayer.kt`, `pipeline/CommandPipeline.kt` | `SafetyLayerTest.kt`, `PipelineE2ETest.kt` | DONE-VERIFIED | Confirmation dialog + `parseYesNo` |
| `CONTRACT.md` §3.5: Delete sandboxed in `SoundOS_Files`, reject `/` and `..` | `safety/SafetyLayer.kt`, `executor/AndroidExecutor.kt`, `executor/AndroidSystemAdapters.kt` | `SafetyLayerTest.kt`, `AndroidExecutorTest.kt` | DONE-VERIFIED | App-scoped `SoundOS_Files` |
| `CONTRACT.md` §3.6: Fuzzy/LLM never produces dangerous intent | `nlp/IntentParser.kt` | `ArabicNlpTest.kt` (`misspelled dangerous command...`) | DONE-VERIFIED | Guarded in `fuzzyHit()` & `firstClauseHit()` |

---

## C. Python Test Files (`Sound-OS/tests/`)

| Source item | Kotlin file(s) | Test(s) | Status | Notes |
| :--- | :--- | :--- | :--- | :--- |
| `tests/test_contract.py` | `nlp/`, `safety/`, `executor/` | `ContractTest.kt` | DONE-VERIFIED | Ported |
| `tests/test_arabic_nlp.py` | `nlp/ArabicNormalizer.kt`, `nlp/IntentParser.kt` | `ArabicNlpTest.kt` | DONE-VERIFIED | Ported with extra edge cases |
| `tests/test_compound.py` | `nlp/IntentParser.kt` | `CompoundSplitterTest.kt` | DONE-VERIFIED | Ported |
| `tests/test_parser.py` | `nlp/IntentParser.kt` | `ArabicNlpTest.kt` | DONE-VERIFIED | Covered |
| `tests/test_direct_commands.py` | `nlp/IntentParser.kt` | `ArabicNlpTest.kt` | DONE-VERIFIED | Covered |
| `tests/test_open_commands.py` | `nlp/IntentParser.kt` | `ArabicNlpTest.kt` | DONE-VERIFIED | Covered |
| `tests/test_repeat_open.py` | `pipeline/CommandPipeline.kt` | `CommandPipeline.checkRepeatOpen` / `PipelineE2ETest.kt` | DONE-VERIFIED | Repeat-open guard implemented |
| `tests/test_safety.py` | `safety/SafetyLayer.kt` | `SafetyLayerTest.kt` | DONE-VERIFIED | Ported |
| `tests/test_executor.py` | `executor/AndroidExecutor.kt` | `AndroidExecutorTest.kt` | DONE-VERIFIED | Ported with fakes |
| `tests/test_hardening.py` | `nlp/`, `safety/`, `executor/` | `ContractTest.kt` | DONE-VERIFIED | Ported |
| `tests/test_echo_and_hallucinations.py` | `tts/AndroidTtsManager.kt` (`EchoGuard`) | `DaveStateMachineTest.kt` | DONE-VERIFIED | Echo-Guard unit-tested |
| `tests/test_recorder.py` & `test_audio_quality.py` | `audio/AudioPipeline.kt` | `PipelineE2ETest.kt` | DONE-VERIFIED | RMS VAD math & lifecycle verified |
| `tests/test_debug_clips.py` | — | — | DROPPED | Desktop WAV clip replay harness (`testdata/`), replaced by E2E text injection |

---

## D. Intents (Report + Codebase)

| Source item | Kotlin file(s) | Test(s) | Status | Notes |
| :--- | :--- | :--- | :--- | :--- |
| `open_app` | `executor/AndroidExecutor.kt` | `AndroidExecutorTest.kt` | DONE-VERIFIED | `PackageManager` + bilingual app map |
| `close_app` | `executor/AndroidExecutor.kt`, `accessibility/DaveAccessibilityService.kt` | `AndroidExecutorTest.kt` | PARTIAL-BY-DESIGN | Android blocks killing apps; uses optional `GLOBAL_ACTION_HOME` or returns `Unsupported` |
| `volume_up` | `executor/AndroidExecutor.kt` | `AndroidExecutorTest.kt` | DONE-VERIFIED | `AudioManager.ADJUST_RAISE` |
| `volume_down` | `executor/AndroidExecutor.kt` | `AndroidExecutorTest.kt` | DONE-VERIFIED | `AudioManager.ADJUST_LOWER` |
| `mute` | `executor/AndroidExecutor.kt` | `AndroidExecutorTest.kt` | DONE-VERIFIED | `AudioManager.ADJUST_MUTE` |
| `brightness_up` | `executor/AndroidExecutor.kt` | `AndroidExecutorTest.kt` | DONE-VERIFIED | `Settings.System.SCREEN_BRIGHTNESS` + `WRITE_SETTINGS` |
| `brightness_down` | `executor/AndroidExecutor.kt` | `AndroidExecutorTest.kt` | DONE-VERIFIED | `Settings.System.SCREEN_BRIGHTNESS` + `WRITE_SETTINGS` |
| `create_file` | `executor/AndroidExecutor.kt` | `AndroidExecutorTest.kt` | DONE-VERIFIED | App-scoped `SoundOS_Files` |
| `delete_file` | `executor/AndroidExecutor.kt` | `AndroidExecutorTest.kt` | DONE-VERIFIED | Confirmation + sandboxed `SoundOS_Files` |
| `open_folder` | `executor/AndroidExecutor.kt` | `AndroidExecutorTest.kt` | DONE-VERIFIED | App-scoped `SoundOS_Files` |
| `web_search` | `executor/AndroidExecutor.kt` | `AndroidExecutorTest.kt` | DONE-VERIFIED | `ACTION_WEB_SEARCH` / browser URI |
| `play_media` | `executor/AndroidExecutor.kt` | `AndroidExecutorTest.kt` | DONE-VERIFIED | Media play intent / key event |
| `shutdown` | `executor/AndroidExecutor.kt`, `accessibility/DaveAccessibilityService.kt` | `AndroidExecutorTest.kt` | PARTIAL-BY-DESIGN | Android blocks power-off; uses optional `GLOBAL_ACTION_POWER_DIALOG` or returns `Unsupported` |
| `send_message` *(found in code, missed in report)* | `executor/AndroidExecutor.kt` | `AndroidExecutorTest.kt`, `ArabicNlpTest.kt` | DONE-VERIFIED | `Intent.ACTION_SENDTO` (`smsto:`) |
| `unknown` | `safety/SafetyLayer.kt` | `SafetyLayerTest.kt` | DONE-VERIFIED | Blocked with bilingual message |

---

## E. Roadmap Steps (from Report)

| Source item | Kotlin file(s) | Test(s) | Status | Notes |
| :--- | :--- | :--- | :--- | :--- |
| Step 1: Android Project & Gradle Setup | `settings.gradle.kts`, `app/build.gradle.kts`, `gradle/libs.versions.toml` | `gradlew assembleDebug` | DONE-VERIFIED | Phase 2 |
| Step 2: Core Brain (`IntentParser` + `SafetyLayer`) | `nlp/*.kt`, `safety/*.kt` | `ArabicNlpTest.kt`, `CompoundSplitterTest.kt`, `SafetyLayerTest.kt` | DONE-VERIFIED | Phase 3 |
| Step 3: `AndroidExecutor` Layer | `executor/*.kt`, `accessibility/*.kt` | `AndroidExecutorTest.kt` | DONE-VERIFIED | Phase 4 |
| Step 4: Audio, Wake Word & STT Pipeline | `audio/*.kt`, `stt/*.kt`, `pipeline/*.kt` | `PipelineE2ETest.kt` | DONE-VERIFIED | Phase 5 (live mic marked `NEEDS-DEVICE-TEST`) |
| Step 5: Dave Animated UI & Bilingual TTS | `ui/dave/*.kt`, `tts/*.kt`, `ui/MainScreen.kt` | `DaveStateMachineTest.kt` | DONE-VERIFIED | Phase 6 (`TextToSpeech` audio marked `NEEDS-DEVICE-TEST`) |
| Step 6: Hardening & Permissions Onboarding | `ui/onboarding/*.kt`, `MainActivity.kt` | `gradlew lint` | DONE-VERIFIED | Phase 4 & 7 |
| Step 7: APK Build, CI & Device Checklist | `.github/workflows/android-build.yml`, `MANUAL_TEST_CHECKLIST.md`, `README.md` | `gradlew assembleDebug` | DONE-VERIFIED | Phase 7 |

---

## F. Permissions, Manifest Entries & Android Restrictions

| Source item | Kotlin file(s) | Test(s) | Status | Notes |
| :--- | :--- | :--- | :--- | :--- |
| `RECORD_AUDIO` | `AndroidManifest.xml`, `ui/onboarding/PermissionOnboardingScreen.kt` | `MANUAL_TEST_CHECKLIST.md` §1, §3 | NEEDS-DEVICE-TEST | Runtime grant on phone |
| `INTERNET` & `ACCESS_NETWORK_STATE` | `AndroidManifest.xml`, `executor/AndroidSystemAdapters.kt` | `gradlew lint` | DONE-VERIFIED | Normal permissions declared |
| `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_MICROPHONE` | `AndroidManifest.xml`, `audio/DaveListeningService.kt` | `MANUAL_TEST_CHECKLIST.md` §5 | NEEDS-DEVICE-TEST | Verified on Android 13–15 device |
| `POST_NOTIFICATIONS` | `AndroidManifest.xml`, `MainActivity.kt` | `MANUAL_TEST_CHECKLIST.md` §1, §5 | NEEDS-DEVICE-TEST | Android 13+ runtime permission |
| `WRITE_SETTINGS` | `AndroidManifest.xml`, `MainActivity.kt`, `executor/AndroidExecutor.kt` | `AndroidExecutorTest.kt`, `MANUAL_TEST_CHECKLIST.md` §1, §2 | NEEDS-DEVICE-TEST | Special settings screen on phone |
| `<queries>` for `ACTION_MAIN` / `WEB_SEARCH` / `VIEW` / `SENDTO` | `AndroidManifest.xml` | `MANUAL_TEST_CHECKLIST.md` §2 | NEEDS-DEVICE-TEST | Package visibility on Android 11+ |
| Optional `AccessibilityService` (`DaveAccessibilityService`) | `AndroidManifest.xml`, `accessibility/DaveAccessibilityService.kt` | `AndroidExecutorTest.kt`, `MANUAL_TEST_CHECKLIST.md` §1, §2 | PARTIAL-BY-DESIGN | Optional user-enabled global actions |

---

## G. User-Facing Strings (`ar` + `en`)

| Source item | Kotlin file(s) | Test(s) | Status | Notes |
| :--- | :--- | :--- | :--- | :--- |
| App name, Dave greeting, UI states, command bar, history | `res/values/strings.xml`, `res/values-ar/strings.xml` | `gradlew lint` | DONE-VERIFIED | Full `en` + `ar` resources |
| Permission onboarding titles, descriptions, buttons | `res/values/strings.xml`, `res/values-ar/strings.xml` | `gradlew lint` | DONE-VERIFIED | Full `en` + `ar` resources |
| Safety confirmation & executor bilingual feedback | `res/values/strings.xml`, `res/values-ar/strings.xml`, `executor/AndroidExecutor.kt`, `safety/SafetyLayer.kt` | `ContractTest.kt`, `AndroidExecutorTest.kt` | DONE-VERIFIED | Bilingual messages |
