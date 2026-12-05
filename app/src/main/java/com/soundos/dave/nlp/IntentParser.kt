package com.soundos.dave.nlp

/**
 * 1:1 pure Kotlin port of `intent_parser/rules.py#parse` and `intent_parser/compound.py`.
 * Zero Android imports. Never raises.
 */
object IntentParser {

    private val CLAUSE_SPLIT = Regex("[\u060c,.\u061f?!;\u061b]+")

    private val CONJUNCTION_PATTERNS = listOf(
        Regex("\\s+(?:ثم|وبعدين|بعدين|وبعدها|بعدها|وكمان|كمان|وبعد ذلك)\\s+"),
        Regex("\\s+(?:and then|then|and also)\\s+"),
        Regex("\\s+و(?!(?:اتس|اطي|ريني|ثائق|احد|سط)\\b)(?=[\u0621-\u064A])"),
        Regex("\\s+و\\s+"),
        Regex("\\s+and\\s+")
    )

    fun parse(text: String?, lang: String? = null, fuzzyEnabled: Boolean = true): ParsedCommand {
        return try {
            val raw = text ?: ""
            val detectedLang = IntentRules.detectLang(raw, lang)
            if (IntentRules.NEGATED.containsMatchIn(ArabicNormalizer.normalize(raw))) {
                return ParsedCommand(intent = "unknown", params = emptyMap(), lang = detectedLang, rawText = raw)
            }
            val prepared = IntentRules.prepare(raw)
            for (rule in IntentRules.RULES) {
                val hit = rule(prepared)
                if (hit != null) {
                    return ParsedCommand(intent = hit.first, params = hit.second, lang = detectedLang, rawText = raw)
                }
            }
            if (fuzzyEnabled) {
                val fuzzyHit = fuzzyHit(prepared)
                if (fuzzyHit != null) {
                    return ParsedCommand(intent = fuzzyHit.first, params = fuzzyHit.second, lang = detectedLang, rawText = raw)
                }
            }
            val clauseHit = firstClauseHit(raw, fuzzyEnabled)
            if (clauseHit != null) {
                return ParsedCommand(intent = clauseHit.first, params = clauseHit.second, lang = detectedLang, rawText = raw)
            }
            ParsedCommand(intent = "unknown", params = emptyMap(), lang = detectedLang, rawText = raw)
        } catch (_: Exception) {
            ParsedCommand(intent = "unknown", params = emptyMap(), lang = lang ?: "en", rawText = text ?: "")
        }
    }

    fun parseYesNo(text: String?): Boolean? = IntentRules.parseYesNo(text)

    private fun firstClauseHit(raw: String, fuzzyEnabled: Boolean): Pair<String, Map<String, String>>? {
        val clauses = CLAUSE_SPLIT.split(raw).map { it.trim() }.filter { it.isNotEmpty() }
        if (clauses.size < 2) return null
        val first = parse(clauses[0], fuzzyEnabled = fuzzyEnabled)
        if (first.intent == "unknown" || first.intent in IntentRules.DANGEROUS) return null
        return first.intent to first.params
    }

    private fun fuzzyHit(t: String): Pair<String, Map<String, String>>? {
        return try {
            for (alt in FuzzyMatcher.variants(t)) {
                for (rule in IntentRules.RULES) {
                    val hit = rule(alt)
                    if (hit != null) {
                        if (hit.first !in IntentRules.DANGEROUS) {
                            return hit
                        }
                        break
                    }
                }
            }
            val fixed = FuzzyMatcher.repairOpenVerb(t)
            if (fixed != null) {
                val alts = listOf(fixed) + FuzzyMatcher.variants(fixed)
                for (alt in alts) {
                    for (rule in IntentRules.RULES) {
                        val hit = rule(alt)
                        if (hit != null) {
                            if (hit.first in setOf("open_app", "open_folder")) {
                                return hit
                            }
                            break
                        }
                    }
                }
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    fun splitCompound(text: String?): List<String> {
        return try {
            if (text == null) return listOf("")
            val clean = text.trim()
            if (clean.isEmpty()) return listOf("")
            for (pat in CONJUNCTION_PATTERNS) {
                val parts = pat.split(clean)
                if (parts.size > 1) {
                    val subparts = parts.map { it.trim() }.filter { it.isNotEmpty() }
                    if (subparts.size > 1) {
                        var valid = true
                        val collected = ArrayList<String>()
                        for (sp in subparts) {
                            val subResolved = if (CONJUNCTION_PATTERNS.any { it.containsMatchIn(sp) }) {
                                splitCompound(sp)
                            } else {
                                listOf(sp)
                            }
                            for (item in subResolved) {
                                val parsed = parse(item)
                                if (parsed.intent == "unknown") {
                                    valid = false
                                    break
                                }
                                collected.add(item)
                            }
                            if (!valid) break
                        }
                        if (valid && collected.size > 1) {
                            return collected
                        }
                    }
                }
            }
            listOf(clean)
        } catch (_: Exception) {
            listOf(text ?: "")
        }
    }

    fun parsePipeline(text: String?, lang: String? = null): List<ParsedCommand> {
        return try {
            val parts = splitCompound(text)
            if (parts.isEmpty()) listOf(parse(text, lang)) else parts.map { parse(it, lang) }
        } catch (_: Exception) {
            listOf(parse(text, lang))
        }
    }
}
