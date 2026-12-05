package com.soundos.dave.executor

import com.soundos.dave.nlp.ParsedCommand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 1:1 unit tests for AndroidExecutor with fakes (no Android device required).
 */
class AndroidExecutorTest {

    private class FakeAudio : AudioController {
        var upCount = 0
        var downCount = 0
        var muteCount = 0
        override fun adjustVolumeUp(): Boolean { upCount++; return true }
        override fun adjustVolumeDown(): Boolean { downCount++; return true }
        override fun mute(): Boolean { muteCount++; return true }
    }

    private class FakeBrightness(var granted: Boolean = true) : BrightnessController {
        var upCount = 0
        var downCount = 0
        override fun canWriteSettings(): Boolean = granted
        override fun adjustBrightnessUp(): Boolean { upCount++; return true }
        override fun adjustBrightnessDown(): Boolean { downCount++; return true }
    }

    private class FakeAppLauncher(var status: AppLaunchStatus = AppLaunchStatus.LAUNCHED) : AppLauncher {
        var lastApp: String? = null
        override fun launchApp(canonicalName: String, packageCandidates: List<String>): AppLaunchStatus {
            lastApp = canonicalName
            return status
        }
    }

    private class FakeWeb : WebLauncher {
        var lastQuery: String? = null
        override fun searchWeb(query: String): Boolean { lastQuery = query; return true }
    }

    private class FakeMedia : MediaLauncher {
        var called = false
        var lastQuery: String? = null
        override fun playMedia(query: String?): Boolean { called = true; lastQuery = query; return true }
    }

    private class FakeFiles : FileSandbox {
        val created = mutableListOf<String>()
        val deleted = mutableListOf<String>()
        val opened = mutableListOf<String>()
        override fun createFile(name: String): FileOpResult { created.add(name); return FileOpResult(true, name) }
        override fun deleteFile(name: String): FileOpResult { deleted.add(name); return FileOpResult(true, name) }
        override fun openFolder(folder: String): FileOpResult { opened.add(folder); return FileOpResult(true, folder) }
    }

    private class FakeMessages : MessageLauncher {
        var lastRecipient: String? = null
        var lastMessage: String? = null
        override fun sendMessage(recipient: String?, message: String?): Boolean {
            lastRecipient = recipient
            lastMessage = message
            return true
        }
    }

    private class FakeAccessibility(var enabled: Boolean = false) : AccessibilityController {
        var homeCalled = false
        var powerCalled = false
        override fun isServiceEnabled(): Boolean = enabled
        override fun performHome(): Boolean { homeCalled = true; return true }
        override fun performPowerDialog(): Boolean { powerCalled = true; return true }
    }

    private class FakeNetwork(var online: Boolean = true) : NetworkChecker {
        override fun isOnline(): Boolean = online
    }

    private fun buildExecutor(
        audio: FakeAudio = FakeAudio(),
        brightness: FakeBrightness = FakeBrightness(),
        apps: FakeAppLauncher = FakeAppLauncher(),
        web: FakeWeb = FakeWeb(),
        media: FakeMedia = FakeMedia(),
        files: FakeFiles = FakeFiles(),
        messages: FakeMessages = FakeMessages(),
        a11y: FakeAccessibility = FakeAccessibility(),
        net: FakeNetwork = FakeNetwork(),
        dryRun: Boolean = false
    ) = AndroidExecutor(audio, brightness, apps, web, media, files, messages, a11y, net, dryRun)

    @Test
    fun `open_app launches mapped package`() {
        val apps = FakeAppLauncher()
        val exec = buildExecutor(apps = apps)
        val res = exec.execute(ParsedCommand("open_app", mapOf("app" to "calculator"), "ar", "افتح الحاسبة"))
        assertTrue(res.success)
        assertEquals("calculator", apps.lastApp)
    }

    @Test
    fun `volume and mute controls work`() {
        val audio = FakeAudio()
        val exec = buildExecutor(audio = audio)
        assertTrue(exec.execute(ParsedCommand("volume_up", emptyMap(), "ar", "علي الصوت")).success)
        assertTrue(exec.execute(ParsedCommand("volume_down", emptyMap(), "en", "volume down")).success)
        assertTrue(exec.execute(ParsedCommand("mute", emptyMap(), "ar", "اكتم الصوت")).success)
        assertEquals(1, audio.upCount)
        assertEquals(1, audio.downCount)
        assertEquals(1, audio.muteCount)
    }

    @Test
    fun `brightness requires WRITE_SETTINGS when not granted`() {
        val bri = FakeBrightness(granted = false)
        val exec = buildExecutor(brightness = bri)
        val res = exec.execute(ParsedCommand("brightness_up", emptyMap(), "ar", "علي السطوع"))
        assertFalse(res.success)
        assertTrue(res is ExecutionResult.NeedsPermission)
        assertEquals(PermissionType.WRITE_SETTINGS, (res as ExecutionResult.NeedsPermission).permission)
    }

    @Test
    fun `brightness succeeds when granted`() {
        val bri = FakeBrightness(granted = true)
        val exec = buildExecutor(brightness = bri)
        assertTrue(exec.execute(ParsedCommand("brightness_down", emptyMap(), "en", "dim")).success)
        assertEquals(1, bri.downCount)
    }

    @Test
    fun `web_search checks internet connectivity`() {
        val net = FakeNetwork(online = false)
        val exec = buildExecutor(net = net)
        val offlineRes = exec.execute(ParsedCommand("web_search", mapOf("query" to "cairo"), "en", "search cairo"))
        assertFalse(offlineRes.success)

        net.online = true
        val web = FakeWeb()
        val exec2 = buildExecutor(web = web, net = net)
        assertTrue(exec2.execute(ParsedCommand("web_search", mapOf("query" to "cairo"), "en", "search cairo")).success)
        assertEquals("cairo", web.lastQuery)
    }

    @Test
    fun `file operations and path traversal protection`() {
        val files = FakeFiles()
        val exec = buildExecutor(files = files)
        assertTrue(exec.execute(ParsedCommand("create_file", emptyMap(), "en", "create file")).success)
        assertEquals(listOf("new_file.txt"), files.created)

        assertTrue(exec.execute(ParsedCommand("delete_file", mapOf("name" to "notes.txt"), "en", "delete file notes.txt")).success)
        assertEquals(listOf("notes.txt"), files.deleted)

        val bad = exec.execute(ParsedCommand("delete_file", mapOf("name" to "../secret.txt"), "en", "delete"))
        assertFalse(bad.success)

        assertTrue(exec.execute(ParsedCommand("open_folder", mapOf("folder" to "downloads"), "en", "open downloads")).success)
        assertEquals(listOf("downloads"), files.opened)
    }

    @Test
    fun `play_media and send_message work`() {
        val media = FakeMedia()
        val messages = FakeMessages()
        val exec = buildExecutor(media = media, messages = messages)
        assertTrue(exec.execute(ParsedCommand("play_media", mapOf("query" to "quran"), "ar", "شغل قران")).success)
        assertTrue(media.called)
        assertEquals("quran", media.lastQuery)

        assertTrue(exec.execute(ParsedCommand("send_message", mapOf("recipient" to "ali", "message" to "hi"), "en", "send")).success)
        assertEquals("ali", messages.lastRecipient)
        assertEquals("hi", messages.lastMessage)
    }

    @Test
    fun `close_app and shutdown are partial by design via accessibility`() {
        val a11yDisabled = FakeAccessibility(enabled = false)
        val execDisabled = buildExecutor(a11y = a11yDisabled)
        assertTrue(execDisabled.execute(ParsedCommand("close_app", mapOf("app" to "current"), "ar", "اقفل")).let { !it.success && it is ExecutionResult.Unsupported })
        assertTrue(execDisabled.execute(ParsedCommand("shutdown", emptyMap(), "en", "shutdown")).let { !it.success && it is ExecutionResult.Unsupported })

        val a11yEnabled = FakeAccessibility(enabled = true)
        val execEnabled = buildExecutor(a11y = a11yEnabled)
        assertTrue(execEnabled.execute(ParsedCommand("close_app", mapOf("app" to "current"), "en", "close")).success)
        assertTrue(a11yEnabled.homeCalled)
        assertTrue(execEnabled.execute(ParsedCommand("shutdown", emptyMap(), "en", "shutdown")).success)
        assertTrue(a11yEnabled.powerCalled)
    }

    @Test
    fun `dryRun never calls OS adapters`() {
        val audio = FakeAudio()
        val exec = buildExecutor(audio = audio, dryRun = true)
        val res = exec.execute(ParsedCommand("volume_up", emptyMap(), "ar", "علي الصوت"))
        assertTrue(res.success)
        assertTrue(res.message.contains("[تجربة]"))
        assertEquals(0, audio.upCount)
    }
}
