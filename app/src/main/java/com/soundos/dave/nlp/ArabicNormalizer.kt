package com.soundos.dave.nlp

import java.text.Normalizer

/**
 * 1:1 pure Kotlin port of `intent_parser/normalize.py`.
 * Zero Android imports.
 */
object ArabicNormalizer {

    private val MARKS = Regex("[\u0610-\u061A\u064B-\u065F\u0670\u06D6-\u06ED\u0640]")
    private val INVISIBLE = Regex("[\u200b-\u200f\u202a-\u202e\u2066-\u2069\ufeff]")
    private val STRETCH = Regex("([\u0621-\u064A])\\1{2,}")
    private val NON_WORD = Regex("[^\\p{L}\\p{N}_\\s.\\-/]")
    private val MULTI_SPACE = Regex("\\s+")

    private val CHAR_MAP: Map<Char, Char> = mapOf(
        // Arabic-Indic & Extended Arabic-Indic digits
        '٠' to '0', '١' to '1', '٢' to '2', '٣' to '3', '٤' to '4',
        '٥' to '5', '٦' to '6', '٧' to '7', '٨' to '8', '٩' to '9',
        '۰' to '0', '۱' to '1', '۲' to '2', '۳' to '3', '۴' to '4',
        '۵' to '5', '۶' to '6', '۷' to '7', '۸' to '8', '۹' to '9',
        // Arabic letter folding
        'أ' to 'ا', 'إ' to 'ا', 'آ' to 'ا', 'ٱ' to 'ا',
        'ة' to 'ه', 'ى' to 'ي', 'ؤ' to 'و', 'ئ' to 'ي',
        // Persian / Urdu / extended letters Whisper sometimes emits
        'ک' to 'ك', 'ی' to 'ي', 'ې' to 'ي', 'ڤ' to 'ف',
        'پ' to 'ب', 'گ' to 'ج', 'ھ' to 'ه', 'ە' to 'ه'
    )

    fun normalize(text: String?): String {
        if (text.isNullOrEmpty()) return ""
        var t = Normalizer.normalize(text, Normalizer.Form.NFKC).lowercase()
        t = INVISIBLE.replace(t, "")
        t = MARKS.replace(t, "")
        val sb = StringBuilder(t.length)
        for (ch in t) {
            sb.append(CHAR_MAP[ch] ?: ch)
        }
        t = sb.toString()
        t = STRETCH.replace(t, "$1")
        t = NON_WORD.replace(t, " ")
        t = MULTI_SPACE.replace(t, " ")
        return t.trim(' ', '.', '-', '_', '/')
    }
}
