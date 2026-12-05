package com.soundos.dave.nlp

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 1:1 JUnit port of `tests/test_compound.py`.
 */
class CompoundSplitterTest {

    @Test
    fun `arabic compound actions`() {
        val cases = listOf(
            "افتح المتصفح وعلي الصوت" to listOf("افتح المتصفح", "علي الصوت"),
            "افتح فايرفوكس وافتح الاله الحاسبه" to listOf("افتح فايرفوكس", "افتح الاله الحاسبه"),
            "افتح المتصفح وبعدين شغل موسيقى" to listOf("افتح المتصفح", "شغل موسيقى"),
            "علي الصوت ووطي السطوع" to listOf("علي الصوت", "وطي السطوع"),
            "اكتم الصوت واقفل الكروم" to listOf("اكتم الصوت", "اقفل الكروم"),
            "افتح الترمينال ثم افتح الملفات" to listOf("افتح الترمينال", "افتح الملفات")
        )
        for ((text, expected) in cases) {
            assertEquals("Failed on $text", expected, IntentParser.splitCompound(text))
        }
    }

    @Test
    fun `english compound actions`() {
        val cases = listOf(
            "open the browser and turn up the volume" to listOf("open the browser", "turn up the volume"),
            "open terminal and open calculator" to listOf("open terminal", "open calculator"),
            "mute and close firefox" to listOf("mute", "close firefox"),
            "open files and then play music" to listOf("open files", "play music"),
            "turn down brightness and increase volume" to listOf("turn down brightness", "increase volume")
        )
        for ((text, expected) in cases) {
            assertEquals("Failed on $text", expected, IntentParser.splitCompound(text))
        }
    }

    @Test
    fun `search queries are never split`() {
        val queries = listOf(
            "ابحث عن القطط والكلاب",
            "search for Tom and Jerry",
            "دور على توم وجيري",
            "ابحث عن احمد ومحمد"
        )
        for (q in queries) {
            assertEquals(listOf(q), IntentParser.splitCompound(q))
            assertEquals("web_search", IntentParser.parse(q).intent)
        }
    }

    @Test
    fun `single commands remain intact`() {
        val singles = listOf("افتح المتصفح", "علي الصوت", "open the browser", "mute", "اقفل الجهاز")
        for (s in singles) {
            assertEquals(listOf(s), IntentParser.splitCompound(s))
        }
    }

    @Test
    fun `parse pipeline produces both intents`() {
        val res = IntentParser.parsePipeline("افتح المتصفح وعلي الصوت")
        assertEquals(2, res.size)
        assertEquals("open_app", res[0].intent)
        assertEquals("firefox", res[0].params["app"])
        assertEquals("volume_up", res[1].intent)
    }
}
