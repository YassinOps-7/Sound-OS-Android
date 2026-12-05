package com.soundos.dave.executor

import android.app.DownloadManager
import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.provider.MediaStore
import android.provider.Settings
import android.view.KeyEvent
import androidx.core.content.FileProvider
import com.soundos.dave.accessibility.DaveAccessibilityService
import java.io.File

class AndroidAudioController(private val context: Context) : AudioController {
    private val audioManager: AudioManager
        get() = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    override fun adjustVolumeUp(): Boolean {
        audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
        return true
    }

    override fun adjustVolumeDown(): Boolean {
        audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
        return true
    }

    override fun mute(): Boolean {
        audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, AudioManager.FLAG_SHOW_UI)
        return true
    }
}

class AndroidBrightnessController(private val context: Context) : BrightnessController {
    override fun canWriteSettings(): Boolean = Settings.System.canWrite(context)

    override fun adjustBrightnessUp(): Boolean = adjustBy(26)

    override fun adjustBrightnessDown(): Boolean = adjustBy(-26)

    private fun adjustBy(delta: Int): Boolean {
        if (!canWriteSettings()) return false
        return try {
            Settings.System.putInt(
                context.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
            )
            val current = Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)
            val updated = (current + delta).coerceIn(10, 255)
            Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, updated)
            true
        } catch (_: Exception) {
            false
        }
    }
}

class AndroidAppLauncher(
    private val context: Context,
    private val appRegistry: InstalledAppRegistry = InstalledAppRegistry(context)
) : AppLauncher {

    private fun startSafely(intent: Intent): Boolean {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    private fun launchDefaultBrowser(): Boolean {
        val selector = runCatching {
            Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_BROWSER)
        }.getOrNull()
        if (selector != null && startSafely(selector)) return true
        val viewGoogle = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com"))
            .addCategory(Intent.CATEGORY_BROWSABLE)
        return startSafely(viewGoogle)
    }

    private fun launchCategoryApp(category: String): Boolean {
        val selector = runCatching {
            Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, category)
        }.getOrNull()
        return selector != null && startSafely(selector)
    }

    override fun launchApp(canonicalName: String, packageCandidates: List<String>): AppLaunchStatus {
        val pm = context.packageManager
        val key = canonicalName.trim().lowercase()

        // 1. Direct package candidates (if passed or discovered)
        val allCandidates = LinkedHashSet<String>()
        if (key.startsWith("pkg:")) {
            allCandidates.add(canonicalName.removePrefix("pkg:"))
        }
        allCandidates.addAll(packageCandidates)
        appRegistry.resolvePackageFor(key)?.let { allCandidates.add(it) }

        for (pkg in allCandidates) {
            val launchIntent = runCatching { pm.getLaunchIntentForPackage(pkg) }.getOrNull()
            if (launchIntent != null && startSafely(launchIntent)) {
                return AppLaunchStatus.LAUNCHED
            }
            val comp = appRegistry.resolveComponentFor(pkg)
            if (comp != null && startSafely(Intent.makeMainActivity(comp))) {
                return AppLaunchStatus.LAUNCHED
            }
        }

        // 2. Reliable Android system / category intents (works across all OEMs)
        val systemFallbackOk = when (key) {
            "settings" -> startSafely(Intent(Settings.ACTION_SETTINGS))
            "browser", "firefox", "chrome" -> launchDefaultBrowser()
            "calculator" -> launchCategoryApp(Intent.CATEGORY_APP_CALCULATOR)
            "gallery" -> launchCategoryApp(Intent.CATEGORY_APP_GALLERY)
            "contacts" -> launchCategoryApp(Intent.CATEGORY_APP_CONTACTS)
            "messages" -> launchCategoryApp(Intent.CATEGORY_APP_MESSAGING)
            "calendar" -> launchCategoryApp(Intent.CATEGORY_APP_CALENDAR)
            "gmail" -> launchCategoryApp(Intent.CATEGORY_APP_EMAIL)
            "maps" -> launchCategoryApp(Intent.CATEGORY_APP_MAPS) || startSafely(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0")))
            "camera" -> startSafely(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)) || startSafely(Intent(MediaStore.ACTION_IMAGE_CAPTURE))
            "phone" -> startSafely(Intent(Intent.ACTION_DIAL))
            "files" -> startSafely(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS))
            "vlc" -> launchCategoryApp(Intent.CATEGORY_APP_MUSIC)
            "playstore" -> startSafely(Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=")))
            else -> false
        }
        if (systemFallbackOk) return AppLaunchStatus.LAUNCHED

        // 3. Final fallback: search launcher activity labels
        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(mainIntent, 0)
        val match = apps.firstOrNull {
            it.loadLabel(pm).toString().lowercase().contains(key)
        }
        if (match != null) {
            val intent = pm.getLaunchIntentForPackage(match.activityInfo.packageName)
            if (intent != null && startSafely(intent)) {
                return AppLaunchStatus.LAUNCHED
            }
        }
        return AppLaunchStatus.NOT_INSTALLED
    }
}

class AndroidWebLauncher(private val context: Context) : WebLauncher {
    override fun searchWeb(query: String): Boolean {
        val uri = Uri.parse("https://www.google.com/search?q=${Uri.encode(query)}")
        val browserIntent = Intent(Intent.ACTION_VIEW, uri)
            .addCategory(Intent.CATEGORY_BROWSABLE)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (runCatching { context.startActivity(browserIntent); true }.getOrDefault(false)) {
            return true
        }
        val webSearchIntent = Intent(Intent.ACTION_WEB_SEARCH).apply {
            putExtra(SearchManager.QUERY, query)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { context.startActivity(webSearchIntent); true }.getOrDefault(false)
    }
}

class AndroidMediaLauncher(private val context: Context) : MediaLauncher {
    override fun playMedia(query: String?): Boolean {
        if (!query.isNullOrBlank()) {
            val searchIntent = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).apply {
                putExtra(SearchManager.QUERY, query)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (runCatching { context.startActivity(searchIntent); true }.getOrDefault(false)) {
                return true
            }
            val ytIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://www.youtube.com/results?search_query=${Uri.encode(query)}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { context.startActivity(ytIntent); true }.getOrDefault(false)) {
                return true
            }
        }
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY))
        audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PLAY))
        val musicSelector = runCatching {
            Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }.getOrNull()
        if (musicSelector != null) {
            runCatching { context.startActivity(musicSelector) }
        }
        return true
    }
}

class AndroidFileSandbox(private val context: Context) : FileSandbox {
    private val baseDir: File
        get() = File(context.getExternalFilesDir(null) ?: context.filesDir, "SoundOS_Files").apply {
            if (!exists()) mkdirs()
        }

    override fun createFile(name: String): FileOpResult {
        return try {
            val target = File(baseDir, name)
            if (target.canonicalPath.startsWith(baseDir.canonicalPath)) {
                if (!target.exists()) target.createNewFile()
                FileOpResult(true, target.name)
            } else {
                FileOpResult(false, "Outside sandbox")
            }
        } catch (e: Exception) {
            FileOpResult(false, e.message ?: "error")
        }
    }

    override fun deleteFile(name: String): FileOpResult {
        return try {
            val target = File(baseDir, name)
            if (!target.canonicalPath.startsWith(baseDir.canonicalPath)) {
                return FileOpResult(false, "Outside sandbox")
            }
            if (!target.exists()) return FileOpResult(false, "File not found")
            FileOpResult(target.delete(), target.name)
        } catch (e: Exception) {
            FileOpResult(false, e.message ?: "error")
        }
    }

    override fun openFolder(folder: String): FileOpResult {
        val key = folder.trim().lowercase()
        val intent: Intent? = when (key) {
            "downloads" -> Intent(DownloadManager.ACTION_VIEW_DOWNLOADS)
            "pictures", "photos" -> runCatching {
                Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_GALLERY)
            }.getOrNull()
            "music" -> runCatching {
                Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC)
            }.getOrNull()
            else -> {
                val target = if (key == "home") baseDir else File(baseDir, folder).apply { if (!exists()) mkdirs() }
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", target)
                Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, "*/*")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            }
        }
        val launched = intent != null && runCatching {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        }.getOrDefault(false)

        return if (launched) {
            FileOpResult(true, folder)
        } else {
            FileOpResult(true, baseDir.absolutePath)
        }
    }
}

class AndroidMessageLauncher(private val context: Context) : MessageLauncher {
    override fun sendMessage(recipient: String?, message: String?): Boolean {
        val intent = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("smsto:${Uri.encode(recipient ?: "")}")
            if (!message.isNullOrBlank()) putExtra("sms_body", message)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { context.startActivity(intent); true }.getOrDefault(false)
    }
}

class AndroidAccessibilityController : AccessibilityController {
    override fun isServiceEnabled(): Boolean = DaveAccessibilityService.isRunning()
    override fun performHome(): Boolean = DaveAccessibilityService.performHomeAction()
    override fun performPowerDialog(): Boolean = DaveAccessibilityService.performPowerDialogAction()
}

class AndroidNetworkChecker(private val context: Context) : NetworkChecker {
    override fun isOnline(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}
