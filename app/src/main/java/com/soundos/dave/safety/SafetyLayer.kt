package com.soundos.dave.safety

import com.soundos.dave.nlp.ParsedCommand

enum class SafetyDecision {
    ALLOW,
    CONFIRM,
    BLOCK
}

data class SafetyResult(
    val decision: SafetyDecision,
    val message: String,
    val approved: Boolean = decision == SafetyDecision.ALLOW,
    val reason: String = message
)

/**
 * 1:1 pure Kotlin port of `safety/safety_layer.py`.
 * Zero Android imports. Never throws.
 */
class SafetyLayer(
    private val minConfidence: Double = 0.65,
    var confirmationTimeoutSec: Double = 5.0,
    var cooldownSeconds: Double = 30.0,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val dynamicAllowedAppsProvider: () -> Set<String> = { emptySet() }
) {
    private val safeIntents = setOf(
        "open_app", "close_app", "volume_up", "volume_down", "mute",
        "brightness_up", "brightness_down", "create_file", "open_folder",
        "web_search", "play_media", "send_message"
    )
    private val dangerousIntents = setOf("shutdown", "delete_file")
    private val allowedIntents = safeIntents + dangerousIntents

    private val allowedApps = setOf(
        "firefox", "chrome", "terminal", "files", "calculator", "editor", "vlc", "settings",
        "google-chrome", "gnome-calculator", "kcalc", "nautilus", "thunar", "gedit",
        "mousepad", "code", "gnome-terminal", "xfce4-terminal", "x-terminal-emulator",
        "konsole", "mpv", "xfce4-settings-manager"
    )

    private val canonicalFolders = setOf(
        "home", "downloads", "documents", "desktop", "pictures", "music", "videos",
        "الرئيسية", "التنزيلات", "التحميلات", "المستندات", "سطح المكتب", "الصور", "الموسيقى", "الفيديوهات"
    )

    private val yesWords = setOf(
        "نعم", "ايوه", "أيوة", "ايوا", "اه", "آه", "طبعا", "اكيد", "أكيد",
        "موافق", "نفذ", "تمام", "yes", "yeah", "yep", "sure", "confirm", "ok"
    )
    private val noWords = setOf(
        "لا", "لأ", "لأه", "الغاء", "إلغاء", "كنسل", "وقف", "بلاش",
        "no", "nope", "cancel", "stop", "abort"
    )

    private val lastDangerousTimeMs = HashMap<String, Long>()

    fun notifyConfirmed(intent: String) {
        if (intent in dangerousIntents) {
            lastDangerousTimeMs[intent] = clockMs()
        }
    }

    fun isSafePath(targetPath: String?): Boolean {
        if (targetPath.isNullOrBlank()) return false
        val trimmed = targetPath.trim()
        if (".." in trimmed || "\\" in trimmed) return false
        if ("/" !in trimmed && !trimmed.startsWith("~")) return true
        if (trimmed.lowercase() in canonicalFolders) return true
        return false
    }

    private fun validateParams(intent: String, params: Map<String, String>): Pair<Boolean, String> {
        if (intent in setOf("open_app", "close_app")) {
            val app = (params["app"] ?: "").trim().lowercase()
            if (app.isEmpty()) return false to "Missing 'app' parameter for intent '$intent'."
            val dynamicApps = dynamicAllowedAppsProvider()
            if (app != "current" && app !in allowedApps && app !in dynamicApps && !app.startsWith("pkg:")) {
                return false to "App '$app' is blocked (not in allowed_apps)."
            }
        } else if (intent in setOf("create_file", "delete_file", "open_folder")) {
            var rawPath = (params["name"] ?: params["path"] ?: params["folder"] ?: params["filename"] ?: "").trim()
            if (rawPath.isEmpty() && intent == "create_file") {
                rawPath = "new_file.txt"
            }
            if (rawPath.isEmpty()) return false to "Missing name/path parameter for intent '$intent'."
            if (!isSafePath(rawPath)) {
                return false to "Security violation: Path '$rawPath' is outside safe directories."
            }
        }
        return true to "Parameters are valid and safe."
    }

    fun check(
        parsedCommand: ParsedCommand,
        listenYesNoFn: ((Double) -> String?)? = null
    ): SafetyResult {
        return try {
            val intent = parsedCommand.intent.trim()
            val lang = parsedCommand.lang.trim().ifEmpty { "en" }
            val rawText = parsedCommand.rawText.trim()
            val confidence = parsedCommand.confidence

            if (rawText.isNotEmpty() && rawText.length < 2) {
                return SafetyResult(SafetyDecision.BLOCK, "Accidental wake word trigger (empty or noise input).")
            }
            if (confidence < minConfidence) {
                return SafetyResult(
                    SafetyDecision.BLOCK,
                    "Low confidence score (${"%.2f".format(confidence)} < $minConfidence). Possible misheard speech."
                )
            }
            if (intent == "unknown") {
                val msg = if (lang == "en") "I did not understand." else "مفهمتش."
                return SafetyResult(SafetyDecision.BLOCK, msg)
            }
            if (intent !in allowedIntents) {
                return SafetyResult(SafetyDecision.BLOCK, "Unauthorized intent '$intent' (not in allowlist).")
            }

            val (validParams, paramMsg) = validateParams(intent, parsedCommand.params)
            if (!validParams) {
                return SafetyResult(SafetyDecision.BLOCK, paramMsg)
            }

            if (intent in dangerousIntents) {
                val nowMs = clockMs()
                val lastMs = lastDangerousTimeMs[intent]
                val cooldownMs = (cooldownSeconds * 1000.0).toLong()
                if (lastMs != null && (nowMs - lastMs) < cooldownMs) {
                    val waitLeft = ((cooldownMs - (nowMs - lastMs)) / 1000L).coerceAtLeast(1L)
                    return SafetyResult(
                        SafetyDecision.BLOCK,
                        "Cooldown active for dangerous intent '$intent'. Try again in ${waitLeft}s."
                    )
                }

                if (parsedCommand.approved) {
                    lastDangerousTimeMs[intent] = nowMs
                    return SafetyResult(SafetyDecision.ALLOW, "Approved.")
                }

                if (listenYesNoFn != null) {
                    val t0 = clockMs()
                    val response = try {
                        listenYesNoFn(confirmationTimeoutSec)
                    } catch (e: Exception) {
                        return SafetyResult(SafetyDecision.BLOCK, "Confirmation failed: ${e.message}")
                    }
                    val elapsedSec = (clockMs() - t0) / 1000.0
                    if (elapsedSec > confirmationTimeoutSec) {
                        return SafetyResult(SafetyDecision.BLOCK, "Confirmation timed out.")
                    }
                    if (response.isNullOrBlank()) {
                        return SafetyResult(SafetyDecision.BLOCK, "No confirmation heard. Command cancelled.")
                    }
                    val reply = response.trim().lowercase()
                    val tokens = reply.split(Regex("\\s+")).filter { it.isNotEmpty() }.toSet()
                    if (tokens.size > 4) {
                        return SafetyResult(SafetyDecision.BLOCK, "Ambiguous confirmation response (too long).")
                    }
                    if (tokens.intersect(noWords).isNotEmpty()) {
                        return SafetyResult(SafetyDecision.BLOCK, "User explicitly rejected dangerous command '$intent'.")
                    }
                    if (tokens.intersect(yesWords).isNotEmpty()) {
                        lastDangerousTimeMs[intent] = clockMs()
                        return SafetyResult(SafetyDecision.ALLOW, "User confirmed dangerous command '$intent'.")
                    }
                    return SafetyResult(SafetyDecision.BLOCK, "Ambiguous confirmation response '$reply'.")
                } else {
                    val prompt = if (lang == "en") "Are you sure?" else "متأكد؟"
                    return SafetyResult(SafetyDecision.CONFIRM, prompt, approved = false)
                }
            }

            SafetyResult(SafetyDecision.ALLOW, "Allowed.")
        } catch (e: Exception) {
            SafetyResult(SafetyDecision.BLOCK, "Safety check error: ${e.message}")
        }
    }
}
