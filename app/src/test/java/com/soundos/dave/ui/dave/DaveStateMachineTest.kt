package com.soundos.dave.ui.dave

import com.soundos.dave.tts.EchoGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DaveStateMachineTest {

    @Test
    fun `state transitions follow wake heard done and auto-return to idle`() {
        val dave = DaveStateMachine(initialNowSec = 0.0)
        assertEquals(DaveMood.IDLE, dave.state)

        dave.onWake(1.0)
        assertEquals(DaveMood.LISTENING, dave.state)

        dave.onHeard("افتح الحاسبة", 2.0)
        assertEquals(DaveMood.HEARD, dave.state)
        assertEquals("افتح الحاسبة", dave.heardText)

        dave.onDone(success = true, nowSec = 3.0)
        val okFrame = dave.step(3.2)
        assertEquals(DaveMood.OK, okFrame.mood)
        assertEquals(DaveColors.GREEN, okFrame.accentHex)
        assertTrue(okFrame.hopOffsetY < 0f)

        val backToIdle = dave.step(5.5)
        assertEquals(DaveMood.IDLE, backToIdle.mood)
    }

    @Test
    fun `fail mood shakes and returns to idle after RESULT_SECONDS`() {
        val dave = DaveStateMachine(initialNowSec = 0.0)
        dave.onDone(success = false, nowSec = 10.0)
        val failFrame = dave.step(10.45)
        assertEquals(DaveMood.FAIL, failFrame.mood)
        assertEquals(DaveColors.RED, failFrame.accentHex)

        val afterCooldown = dave.step(12.5)
        assertEquals(DaveMood.IDLE, afterCooldown.mood)
    }

    @Test
    fun `mouth level opens during speech and closes automatically after silence`() {
        val dave = DaveStateMachine(0.0)
        dave.setMouth(0.9f, 1.0)
        val mid = dave.step(1.1, speaking = true)
        assertTrue(mid.mouthLevel > 0.1f)

        var decayed = mid
        for (i in 1..20) {
            decayed = dave.step(1.5 + i * 0.05, speaking = false)
        }
        assertTrue(decayed.mouthLevel < 0.05f)
    }

    @Test
    fun `echo guard strips own speech from transcript`() {
        val guard = EchoGuard()
        guard.recordSpoken("تم فتح الحاسبة")
        assertEquals("", guard.stripOwnSpeech("تم فتح الحاسبة"))
        assertEquals("علي الصوت", guard.stripOwnSpeech("تم فتح الحاسبة علي الصوت"))
    }
}
