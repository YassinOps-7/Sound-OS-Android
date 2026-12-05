package com.soundos.dave.pipeline

import com.soundos.dave.audio.AudioCaptureSession
import com.soundos.dave.audio.AudioMath
import com.soundos.dave.audio.AudioPipeline
import com.soundos.dave.executor.AccessibilityController
import com.soundos.dave.executor.AndroidExecutor
import com.soundos.dave.executor.AppLaunchStatus
import com.soundos.dave.executor.AppLauncher
import com.soundos.dave.executor.AudioController
import com.soundos.dave.executor.BrightnessController
import com.soundos.dave.executor.FileOpResult
import com.soundos.dave.executor.FileSandbox
import com.soundos.dave.executor.MediaLauncher
import com.soundos.dave.executor.MessageLauncher
import com.soundos.dave.executor.NetworkChecker
import com.soundos.dave.executor.WebLauncher
import com.soundos.dave.nlp.IntentRules
import com.soundos.dave.safety.SafetyLayer
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * End-to-end pipeline test with injected text (no microphone needed) + AudioPipeline RMS VAD test.
 */
class PipelineE2ETest {

    private fun createPipeline(
        openedApps: MutableList<String> = mutableListOf(),
        volumeUpCount: IntArray = intArrayOf(0),
        deletedFiles: MutableList<String> = mutableListOf(),
        nowMs: LongArray = longArrayOf(1000L),
        dynamicAllowedApps: Set<String> = emptySet()
    ): CommandPipeline {
        val executor = AndroidExecutor(
            audio = object : AudioController {
                override fun adjustVolumeUp(): Boolean { volumeUpCount[0]++; return true }
                override fun adjustVolumeDown() = true
                override fun mute() = true
            },
            brightness = object : BrightnessController {
                override fun canWriteSettings() = true
                override fun adjustBrightnessUp() = true
                override fun adjustBrightnessDown() = true
            },
            appLauncher = object : AppLauncher {
                override fun launchApp(canonicalName: String, packageCandidates: List<String>): AppLaunchStatus {
                    openedApps.add(canonicalName)
                    return AppLaunchStatus.LAUNCHED
                }
            },
            webLauncher = object : WebLauncher {
                override fun searchWeb(query: String) = true
            },
            mediaLauncher = object : MediaLauncher {
                override fun playMedia(query: String?) = true
            },
            fileSandbox = object : FileSandbox {
                override fun createFile(name: String) = FileOpResult(true, name)
                override fun deleteFile(name: String): FileOpResult {
                    deletedFiles.add(name)
                    return FileOpResult(true, name)
                }
                override fun openFolder(folder: String) = FileOpResult(true, folder)
            },
            messageLauncher = object : MessageLauncher {
                override fun sendMessage(recipient: String?, message: String?) = true
            },
            accessibility = object : AccessibilityController {
                override fun isServiceEnabled() = false
                override fun performHome() = false
                override fun performPowerDialog() = false
            },
            networkChecker = object : NetworkChecker {
                override fun isOnline() = true
            }
        )
        val safety = SafetyLayer(
            clockMs = { nowMs[0] },
            dynamicAllowedAppsProvider = { dynamicAllowedApps }
        )
        return CommandPipeline(safety, executor, clockMs = { nowMs[0] })
    }

    @Test
    fun `compound arabic text executes both actions end to end`() = runTest {
        val opened = mutableListOf<String>()
        val volUp = intArrayOf(0)
        val pipeline = createPipeline(openedApps = opened, volumeUpCount = volUp)

        val results = pipeline.processText("افتح المتصفح وعلي الصوت")
        assertEquals(2, results.size)
        assertTrue(results.all { it.execution.success })
        assertEquals(listOf("firefox"), opened)
        assertEquals(1, volUp[0])
    }

    @Test
    fun `dangerous command cancels without approval and runs when confirmed`() = runTest {
        val deleted = mutableListOf<String>()
        val nowMs = longArrayOf(1000L)
        val pipeline = createPipeline(deletedFiles = deleted, nowMs = nowMs)

        val denied = pipeline.processText("امسح ملف secret.txt", confirmDangerous = { _, _ -> false })
        assertEquals(1, denied.size)
        assertFalse(denied[0].execution.success)
        assertTrue(deleted.isEmpty())

        val approved = pipeline.processText("امسح ملف secret.txt", confirmDangerous = { _, _ -> true })
        assertEquals(1, approved.size)
        assertTrue(approved[0].execution.success)
        assertEquals(listOf("secret.txt"), deleted)
    }

    @Test
    fun `repeat open_app within 60s prompts to close`() = runTest {
        val opened = mutableListOf<String>()
        val nowMs = longArrayOf(1000L)
        val pipeline = createPipeline(openedApps = opened, nowMs = nowMs)

        val first = pipeline.processText("افتح كروم")
        assertTrue(first[0].execution.success)
        assertEquals("open_app", first[0].parsed.intent)

        nowMs[0] += 5000L
        val second = pipeline.processText("افتح كروم", confirmRepeatClose = { _, _ -> true })
        assertEquals("close_app", second[0].parsed.intent)
    }

    @Test
    fun `audio pipeline RMS VAD stops after silence and closes session`() = runTest {
        var closed = false
        var frameIdx = 0
        val speechFrame = ShortArray(AudioMath.SAMPLES_PER_FRAME) { 1200 }
        val quietFrame = ShortArray(AudioMath.SAMPLES_PER_FRAME) { 10 }
        val fakeSession = object : AudioCaptureSession {
            override fun readFrame(buffer: ShortArray): Int {
                val src = if (frameIdx < 3) speechFrame else quietFrame
                src.copyInto(buffer)
                frameIdx++
                return buffer.size
            }
            override fun close() {
                closed = true
            }
        }
        val audio = AudioPipeline(
            sessionFactory = { fakeSession },
            rmsThreshold = 350.0,
            silenceFramesToStop = 3
        )
        val samples = audio.recordUtterance(maxSeconds = 3.0)
        assertTrue(closed)
        assertEquals(6 * AudioMath.SAMPLES_PER_FRAME, samples.size)
        assertTrue(AudioMath.computeRms(speechFrame) > 350.0)
        assertFalse(AudioMath.isSpeechFrame(AudioMath.computeRms(quietFrame), 350.0))
    }

    @Test
    fun `dynamic installed app alias opens whatsapp through pipeline`() = runTest {
        IntentRules.setDynamicApps(
            mapOf("whatsapp" to listOf("whatsapp", "واتس", "واتساب", "الواتساب"))
        )
        try {
            val opened = mutableListOf<String>()
            val pipeline = createPipeline(
                openedApps = opened,
                dynamicAllowedApps = setOf("whatsapp")
            )
            val res = pipeline.processText("افتح واتساب")
            assertEquals(1, res.size)
            assertEquals("open_app", res[0].parsed.intent)
            assertEquals(listOf("whatsapp"), opened)
            assertTrue(res[0].execution.success)
        } finally {
            IntentRules.setDynamicApps(emptyMap())
        }
    }
}
