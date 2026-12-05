package com.soundos.dave.nlp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 1:1 JUnit port of `tests/test_arabic_nlp.py` + `tests/test_direct_commands.py` + `tests/test_open_commands.py` + edge cases.
 */
class ArabicNlpTest {

    @Test
    fun `normalize folds diacritics, alef variants, taa marbuta, stretch, and invisible marks`() {
        val cases = listOf(
            "أَطْفِئ الشَّاشَةَ، ٣ مرّات!" to "اطفي الشاشه 3 مرات",
            "افتح\u200fالمتصفح" to "افتحالمتصفح",
            "عاااالي الصوت اوووي" to "عالي الصوت اوي",
            "مرة" to "مره",
            "کروم" to "كروم",
            "ڤي ال سي" to "في ال سي",
            "افتح notes.txt" to "افتح notes.txt",
            "" to ""
        )
        for ((raw, want) in cases) {
            assertEquals("Failed for: $raw", want, ArabicNormalizer.normalize(raw))
        }
    }

    @Test
    fun `normalize keeps digits after stretch rule`() {
        assertEquals("الصوت 1000", ArabicNormalizer.normalize("الصوت 1000"))
    }

    @Test
    fun `real whisper outputs for open browser`() {
        val heard = listOf(
            "افتح المتصفح، افتح المتصفح،",
            "افتح المبصف",
            "افتح لما تصف",
            "افتح المتصف",
            "إفتح المبصف"
        )
        for (h in heard) {
            val out = IntentParser.parse(h)
            assertEquals("open_app", out.intent)
            assertEquals(mapOf("app" to "firefox"), out.params)
        }
    }

    @Test
    fun `fuzzy repairs spelling in Arabic and English`() {
        val cases = listOf(
            Triple("افتح الكرم", "open_app", mapOf("app" to "chrome")),
            Triple("افتح الكالكوليتير", "open_app", mapOf("app" to "calculator")),
            Triple("اقفل التيرمنل", "close_app", mapOf("app" to "terminal")),
            Triple("افتح مدير الملقات", "open_app", mapOf("app" to "files")),
            Triple("open the brouser", "open_app", mapOf("app" to "firefox")),
            Triple("close firefx", "close_app", mapOf("app" to "firefox")),
            Triple("open calculater", "open_app", mapOf("app" to "calculator"))
        )
        for ((phrase, intent, params) in cases) {
            val out = IntentParser.parse(phrase)
            assertEquals("Intent mismatch for: $phrase", intent, out.intent)
            assertEquals("Params mismatch for: $phrase", params, out.params)
        }
    }

    @Test
    fun `fuzzy never changes a sentence exact rules understand`() {
        assertEquals(mapOf("app" to "chrome"), IntentParser.parse("افتح كروم").params)
        assertEquals("web_search", IntentParser.parse("ابحث عن فايرفكس").intent)
    }

    @Test
    fun `no false positives on everyday sentences`() {
        val notCommands = listOf(
            "الساعه كام", "احكيلي نكته", "عامل ايه", "ايه الاخبار", "افتح الباب", "افتح الحساب", "افتح الشباك",
            "اقفل الباب", "اقفل الشباك", "اقفل النور", "شكرا ليك", "صباح الخير", "انا جعان", "هو فين",
            "what time is it", "tell me a joke", "open the door", "close the window", "how are you",
            "good morning", "thank you", "where is my phone", "what is the capital of france"
        )
        for (phrase in notCommands) {
            assertEquals("False positive on: $phrase", "unknown", IntentParser.parse(phrase).intent)
        }
    }

    @Test
    fun `misspelled dangerous command is never executed`() {
        val dangerousTypos = listOf("اطفي الجهار", "اقفل الجهار", "اطفي الجهز", "shut dwn", "امسح ملف", "امسح الملف")
        for (phrase in dangerousTypos) {
            assertEquals("Dangerous typo triggered on: $phrase", "unknown", IntentParser.parse(phrase).intent)
        }
    }

    @Test
    fun `exact dangerous commands still work`() {
        assertEquals("shutdown", IntentParser.parse("اقفل الجهاز").intent)
        assertEquals("shutdown", IntentParser.parse("اطفاء الجهاز").intent)
        assertEquals("delete_file", IntentParser.parse("امسح ملف test.txt").intent)
    }

    @Test
    fun `fuzzy can be switched off`() {
        assertEquals("open_app", IntentParser.parse("open the brouser", fuzzyEnabled = true).intent)
        assertEquals("unknown", IntentParser.parse("open the brouser", fuzzyEnabled = false).intent)
        assertEquals("open_app", IntentParser.parse("افتح فايرفوكس", fuzzyEnabled = false).intent)
    }

    @Test
    fun `fuzzy tables contain متصفح mapped to firefox`() {
        val (_, aliases) = FuzzyMatcher.tables()
        assertEquals("firefox", aliases["متصفح"])
    }

    @Test
    fun `parser stays under 50ms per call`() {
        IntentParser.parse("الساعه كام")
        val phrases = listOf("الساعه كام", "what time is it", "افتح الباب", "good morning")
        val t0 = System.nanoTime()
        for (p in phrases) IntentParser.parse(p)
        val perCallMs = (System.nanoTime() - t0) / 1_000_000.0 / phrases.size
        assertTrue("Too slow: $perCallMs ms", perCallMs < 50.0)
    }

    @Test
    fun `parser never raises on garbage, empty, and very long input`() {
        val junk = listOf("", "   ", null, "؟؟؟", "\u200f\u200f", "a".repeat(5000), "افتح " + "ب".repeat(3000))
        for (j in junk) {
            val out = IntentParser.parse(j)
            assertTrue(out.lang == "ar" || out.lang == "en")
        }
    }

    @Test
    fun `egyptian dialect commands`() {
        val cases = listOf(
            "يلا افتح المتصفح بقى" to "open_app",
            "طيب اقفل الكروم" to "close_app",
            "اقفل تطبيق" to "close_app",
            "اقفل التطبيق" to "close_app",
            "اقفلي التطبيق" to "close_app",
            "اقفل البرنامج" to "close_app",
            "اقفلي المتصفح" to "close_app",
            "طفي المتصفح" to "close_app",
            "اقفل تطبيق المتصفح" to "close_app",
            "اقفلي تطبيق كروم" to "close_app",
            "اوطي الصوت شوية" to "volume_down",
            "كتر الصوت" to "volume_up",
            "نقص الصوت" to "volume_down",
            "اعرض الصور" to "open_folder",
            "اظهر سطح المكتب" to "open_folder",
            "ايقاف تشغيل الجهاز" to "shutdown"
        )
        for ((phrase, expected) in cases) {
            assertEquals("Failed on: $phrase", expected, IntentParser.parse(phrase).intent)
        }
    }

    @Test
    fun `yes no dialect parsing`() {
        assertEquals(true, IntentParser.parseYesNo("ايوه"))
        assertEquals(true, IntentParser.parseYesNo("اكيد"))
        assertEquals(true, IntentParser.parseYesNo("طبعا"))
        assertEquals(true, IntentParser.parseYesNo("نفذ"))
        assertEquals(true, IntentParser.parseYesNo("yes"))

        assertEquals(false, IntentParser.parseYesNo("لا"))
        assertEquals(false, IntentParser.parseYesNo("الغي"))
        assertEquals(false, IntentParser.parseYesNo("مش عايز"))
        assertEquals(false, IntentParser.parseYesNo("متعملش"))
        assertEquals(false, IntentParser.parseYesNo("no"))

        assertNull(IntentParser.parseYesNo("لا تمام"))
        assertNull(IntentParser.parseYesNo("ممكن"))
        assertNull(IntentParser.parseYesNo(""))
        assertNull(IntentParser.parseYesNo("banana"))
    }

    @Test
    fun `close current program`() {
        val phrases = listOf(
            "سكره", "اقفله", "اقفلها", "اغلقه", "قفله", "اقفل ده", "اقفل دا", "اقفل دي", "اقفل ده بقى",
            "اقفل النافذة", "اقفل النافذه دي", "اقفل الويندو", "اقفل الصفحة دي", "اقفل البرنامج ده",
            "اقفل البرنامج اللي شغال", "اقفل اللي شغال", "اقفل اللي قدامي", "اقفل اللي فاتح",
            "اقفل التطبيق الحالي", "سكر التطبيق ده", "اغلاق التطبيق", "اغلاق البرنامج", "اغلاق النافذه",
            "انهاء البرنامج", "خلاص اقفل", "كفايه كده اقفل", "يلا اقفل", "ممكن تقفل البرنامج",
            "close this", "close it", "close window", "close current window", "close this window", "kill the app", "quit"
        )
        for (p in phrases) {
            val out = IntentParser.parse(p)
            assertEquals("Failed on: $p", "close_app", out.intent)
            assertEquals(mapOf("app" to "current"), out.params)
        }
    }

    @Test
    fun `close named program`() {
        val cases = listOf(
            "سكر المتصفح" to "firefox",
            "لو سمحت اقفل المتصفح" to "firefox",
            "اغلاق المتصفح" to "firefox",
            "انهاء المتصفح" to "firefox",
            "اقفل الفيرفوكس" to "firefox",
            "اقفل المتصف" to "firefox",
            "اقفل الكرم" to "chrome",
            "اخرج من الكروم" to "chrome",
            "انهي الكروم" to "chrome",
            "وقف الكروم" to "chrome",
            "نفسي اقفل الترمينال" to "terminal",
            "اقفل الترمينال ده" to "terminal",
            "اقفل الحاسبه دي" to "calculator"
        )
        for ((phrase, app) in cases) {
            val out = IntentParser.parse(phrase)
            assertEquals("Failed on: $phrase", "close_app", out.intent)
            assertEquals(mapOf("app" to app), out.params)
        }
    }

    @Test
    fun `negated commands return unknown`() {
        val negated = listOf("متفتحش الكروم", "ما تفتحش فايرفوكس", "بلاش تقفل", "don't open chrome", "do not shut down")
        for (n in negated) {
            assertEquals("Negated command should be unknown: $n", "unknown", IntentParser.parse(n).intent)
        }
    }

    @Test
    fun `mixed Arabic-English and send_message intent`() {
        val mixed = IntentParser.parse("open الحاسبة")
        assertEquals("open_app", mixed.intent)
        assertEquals("calculator", mixed.params["app"])

        val msgEn = IntentParser.parse("send message to ahmed saying hello")
        assertEquals("send_message", msgEn.intent)
        assertEquals("ahmed", msgEn.params["recipient"])
        assertEquals("hello", msgEn.params["message"])
    }
}
