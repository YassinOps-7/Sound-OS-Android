package com.soundos.dave.pipeline

import com.soundos.dave.executor.AndroidExecutor
import com.soundos.dave.executor.ExecutionResult
import com.soundos.dave.nlp.IntentParser
import com.soundos.dave.nlp.ParsedCommand
import com.soundos.dave.safety.SafetyDecision
import com.soundos.dave.safety.SafetyLayer

data class PipelineItemResult(
    val parsed: ParsedCommand,
    val execution: ExecutionResult
)

/**
 * Full Sound-OS pipeline:
 * rawText -> splitCompound -> parse -> SafetyLayer.check -> (confirm) -> AndroidExecutor.execute.
 * Includes repeat-open protection (if the same app was opened within 60s).
 */
class CommandPipeline(
    private val safetyLayer: SafetyLayer,
    private val executor: AndroidExecutor,
    private val repeatWindowMs: Long = 60_000L,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val ensureReady: () -> Unit = {}
) {
    private val recentOpenMs = HashMap<String, Long>()

    fun stripSpeakableTags(msg: String): String =
        Regex("\\[(?:DRY-RUN|تجربة)\\]\\s*").replace(msg, "").trim()

    fun checkRepeatOpen(parsed: ParsedCommand): Boolean {
        if (parsed.intent != "open_app") return false
        val app = parsed.params["app"] ?: return false
        val last = recentOpenMs[app] ?: return false
        return (clockMs() - last) <= repeatWindowMs
    }

    private fun rememberResult(parsed: ParsedCommand, ok: Boolean) {
        val app = parsed.params["app"] ?: return
        if (parsed.intent == "open_app" && ok) {
            recentOpenMs[app] = clockMs()
        } else if (parsed.intent == "close_app") {
            recentOpenMs.remove(app)
        }
    }

    /**
     * Runs a single text utterance (which may be compound) through the full pipeline.
     * [confirmDangerous] is called when SafetyLayer returns CONFIRM (dangerous intent).
     * [confirmRepeatClose] is called if an app was just opened and might be a close mishearing.
     */
    suspend fun processText(
        text: String,
        langHint: String? = null,
        confidence: Double = 1.0,
        confirmDangerous: suspend (prompt: String, lang: String) -> Boolean = { _, _ -> false },
        confirmRepeatClose: suspend (app: String, lang: String) -> Boolean? = { _, _ -> false }
    ): List<PipelineItemResult> {
        ensureReady()
        val parts = IntentParser.splitCompound(text)
        val results = ArrayList<PipelineItemResult>(parts.size)

        for (part in parts) {
            var parsed = IntentParser.parse(part, lang = langHint).copy(confidence = confidence)
            val lang = if (parsed.lang == "ar") "ar" else "en"

            if (checkRepeatOpen(parsed)) {
                val app = parsed.params["app"].orEmpty()
                val shouldClose = confirmRepeatClose(app, lang)
                if (shouldClose == true) {
                    parsed = parsed.copy(intent = "close_app")
                } else if (shouldClose == null) {
                    results.add(
                        PipelineItemResult(
                            parsed,
                            ExecutionResult.Success(if (lang == "ar") "تم التجاهل." else "Skipped.")
                        )
                    )
                    continue
                }
            }

            val safety = safetyLayer.check(parsed)
            val execResult = when (safety.decision) {
                SafetyDecision.BLOCK -> ExecutionResult.Failed(safety.message)
                SafetyDecision.CONFIRM -> {
                    val approved = confirmDangerous(safety.message, lang)
                    if (!approved) {
                        ExecutionResult.Failed(if (lang == "ar") "تم الإلغاء." else "Cancelled.")
                    } else {
                        safetyLayer.notifyConfirmed(parsed.intent)
                        executor.execute(parsed.copy(approved = true))
                    }
                }
                SafetyDecision.ALLOW -> executor.execute(parsed)
            }

            rememberResult(parsed, execResult.success)
            results.add(PipelineItemResult(parsed, execResult))
        }
        return results
    }
}
