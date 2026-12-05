package com.soundos.dave.nlp

/**
 * Pure Kotlin representation of CONTRACT.md §2 parser output:
 * {"intent": ..., "params": {...}, "lang": "ar"|"en", "raw_text": ...} + confidence.
 */
data class ParsedCommand(
    val intent: String,
    val params: Map<String, String> = emptyMap(),
    val lang: String = "en",
    val rawText: String = "",
    val confidence: Double = 1.0,
    val approved: Boolean = false
)
