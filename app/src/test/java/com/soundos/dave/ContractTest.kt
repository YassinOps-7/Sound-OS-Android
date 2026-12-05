package com.soundos.dave

import com.soundos.dave.nlp.IntentParser
import com.soundos.dave.safety.SafetyDecision
import com.soundos.dave.safety.SafetyLayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 1:1 JUnit port of `tests/test_contract.py` and `tests/test_hardening.py`.
 */
class ContractTest {

    @Test
    fun `parser output always has valid contract fields`() {
        val inputs = listOf(
            "افتح فايرفوكس",
            "open settings",
            "علي الصوت",
            "امسح ملف notes.txt",
            "",
            "   ",
            "كلام غير مفهوم بالمرة"
        )
        for (input in inputs) {
            val out = IntentParser.parse(input)
            assertTrue(out.intent.isNotEmpty())
            assertTrue(out.lang == "ar" || out.lang == "en")
            assertEquals(input, out.rawText)
        }
    }

    @Test
    fun `safety check is non-throwing and localized`() {
        val safety = SafetyLayer()
        val arUnknown = IntentParser.parse("هاتلي كوباية شاي")
        val arRes = safety.check(arUnknown)
        assertEquals(SafetyDecision.BLOCK, arRes.decision)
        assertEquals("مفهمتش.", arRes.message)

        val enUnknown = IntentParser.parse("tell me a story")
        val enRes = safety.check(enUnknown)
        assertEquals(SafetyDecision.BLOCK, enRes.decision)
        assertEquals("I did not understand.", enRes.message)
    }

    @Test
    fun `hardening extreme inputs never crash parser or safety`() {
        val safety = SafetyLayer()
        val extremes = listOf(
            null,
            "",
            "\u0000\u200f\u202e",
            "x".repeat(10_000),
            "امسح ملف ../../etc/passwd",
            "افتح " + "و ".repeat(100) + "كروم"
        )
        for (item in extremes) {
            val parsed = IntentParser.parse(item)
            val res = safety.check(parsed)
            assertTrue(res.decision in SafetyDecision.entries)
        }
    }
}
