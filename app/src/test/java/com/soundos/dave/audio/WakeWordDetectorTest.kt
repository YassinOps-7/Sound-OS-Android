package com.soundos.dave.audio

import com.soundos.dave.nlp.IntentParser
import com.soundos.dave.nlp.IntentRules
import com.soundos.dave.safety.SafetyDecision
import com.soundos.dave.safety.SafetyLayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WakeWordDetectorTest {

    @Test
    fun `detects Arabic and English wake words and strips trailing command`() {
        val r1 = WakeWordDetector.detect("يا ديف افتح المتصفح")
        assertTrue(r1.detected)
        assertEquals("افتح المتصفح", r1.trailingCommand)

        val r2 = WakeWordDetector.detect("Hey Dave, turn up the volume")
        assertTrue(r2.detected)
        assertEquals("turn up the volume", r2.trailingCommand)

        val r3 = WakeWordDetector.detect("يا ديف")
        assertTrue(r3.detected)
        assertEquals("", r3.trailingCommand)

        val r4 = WakeWordDetector.detect("افتح الحاسبة")
        assertFalse(r4.detected)
    }

    @Test
    fun `dynamic installed apps are parsed and allowed by safety`() {
        try {
            IntentRules.setDynamicApps(
                mapOf(
                    "whatsapp" to listOf("whatsapp", "واتساب", "واتس"),
                    "youtube" to listOf("youtube", "يوتيوب")
                )
            )
            val parsedWa = IntentParser.parse("افتح واتساب")
            assertEquals("open_app", parsedWa.intent)
            assertEquals("whatsapp", parsedWa.params["app"])

            val parsedYt = IntentParser.parse("open youtube")
            assertEquals("open_app", parsedYt.intent)
            assertEquals("youtube", parsedYt.params["app"])

            val safety = SafetyLayer(dynamicAllowedAppsProvider = { setOf("whatsapp", "youtube") })
            assertEquals(SafetyDecision.ALLOW, safety.check(parsedWa).decision)
            assertEquals(SafetyDecision.ALLOW, safety.check(parsedYt).decision)
        } finally {
            IntentRules.setDynamicApps(emptyMap())
        }
    }
}
