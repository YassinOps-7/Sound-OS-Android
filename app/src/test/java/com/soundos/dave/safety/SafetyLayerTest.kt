package com.soundos.dave.safety

import com.soundos.dave.nlp.ParsedCommand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 1:1 JUnit port of `tests/test_safety.py`.
 */
class SafetyLayerTest {

    @Test
    fun `safe intents are allowed`() {
        val safety = SafetyLayer()
        val safeCommands = listOf(
            ParsedCommand("open_app", mapOf("app" to "firefox"), "en", "open firefox"),
            ParsedCommand("close_app", mapOf("app" to "firefox"), "en", "close firefox"),
            ParsedCommand("volume_up", emptyMap(), "en", "volume up"),
            ParsedCommand("volume_down", emptyMap(), "ar", "خفض الصوت"),
            ParsedCommand("mute", emptyMap(), "ar", "اكتم الصوت"),
            ParsedCommand("brightness_up", emptyMap(), "en", "brightness up"),
            ParsedCommand("create_file", mapOf("name" to "hello.txt"), "en", "create file"),
            ParsedCommand("open_folder", mapOf("folder" to "downloads"), "en", "open downloads"),
            ParsedCommand("web_search", mapOf("query" to "weather"), "en", "search weather"),
            ParsedCommand("play_media", mapOf("query" to "music"), "ar", "شغل موسيقى"),
            ParsedCommand("send_message", mapOf("recipient" to "ahmed", "message" to "hi"), "en", "send message")
        )
        for (cmd in safeCommands) {
            val res = safety.check(cmd)
            assertEquals("Failed for ${cmd.intent}: ${res.message}", SafetyDecision.ALLOW, res.decision)
            assertTrue(res.approved)
        }
    }

    @Test
    fun `dangerous intents require confirmation`() {
        val safety = SafetyLayer()
        for (intent in listOf("shutdown", "delete_file")) {
            val cmd = ParsedCommand(intent, mapOf("name" to "test.txt"), "en", "do $intent")
            val res = safety.check(cmd)
            assertEquals(SafetyDecision.CONFIRM, res.decision)
            assertFalse(res.approved)
        }
    }

    @Test
    fun `unknown intent is blocked with localized message`() {
        val safety = SafetyLayer()
        val res = safety.check(ParsedCommand("unknown", emptyMap(), "ar", "كلام مش مفهوم"))
        assertEquals(SafetyDecision.BLOCK, res.decision)
        assertTrue(res.message.contains("مفهمتش"))
    }

    @Test
    fun `unauthorized intent and app are blocked`() {
        val safety = SafetyLayer()
        assertEquals(
            SafetyDecision.BLOCK,
            safety.check(ParsedCommand("format_disk", emptyMap(), "en", "format disk")).decision
        )
        assertEquals(
            SafetyDecision.BLOCK,
            safety.check(ParsedCommand("open_app", mapOf("app" to "malicious_tool"), "en", "open tool")).decision
        )
    }

    @Test
    fun `path traversal is blocked`() {
        val safety = SafetyLayer()
        val res = safety.check(ParsedCommand("delete_file", mapOf("name" to "../../etc/shadow"), "en", "delete shadow"))
        assertEquals(SafetyDecision.BLOCK, res.decision)
    }

    @Test
    fun `low confidence is blocked`() {
        val safety = SafetyLayer()
        val res = safety.check(ParsedCommand("volume_up", emptyMap(), "en", "volume up", confidence = 0.40))
        assertEquals(SafetyDecision.BLOCK, res.decision)
    }

    @Test
    fun `interactive confirmation yes and no`() {
        val safety = SafetyLayer(cooldownSeconds = 0.1)
        val cmd = ParsedCommand("shutdown", emptyMap(), "ar", "اطفي الجهاز")
        val yesRes = safety.check(cmd) { "أيوة تمام" }
        assertTrue(yesRes.approved)
        assertEquals(SafetyDecision.ALLOW, yesRes.decision)

        val safety2 = SafetyLayer(cooldownSeconds = 0.1)
        val noRes = safety2.check(cmd) { "لا بلاش" }
        assertFalse(noRes.approved)
        assertEquals(SafetyDecision.BLOCK, noRes.decision)
    }

    @Test
    fun `dangerous intent cooldown blocks immediate repeat`() {
        var nowMs = 1000L
        val safety = SafetyLayer(cooldownSeconds = 30.0, clockMs = { nowMs })
        val cmd = ParsedCommand("delete_file", mapOf("name" to "a.txt"), "en", "delete file a.txt", approved = true)
        assertEquals(SafetyDecision.ALLOW, safety.check(cmd).decision)
        nowMs += 5000L
        assertEquals(SafetyDecision.BLOCK, safety.check(cmd).decision)
        nowMs += 30000L
        assertEquals(SafetyDecision.ALLOW, safety.check(cmd).decision)
    }
}
