package com.soundos.dave.executor

interface AudioController {
    fun adjustVolumeUp(): Boolean
    fun adjustVolumeDown(): Boolean
    fun mute(): Boolean
}

interface BrightnessController {
    fun canWriteSettings(): Boolean
    fun adjustBrightnessUp(): Boolean
    fun adjustBrightnessDown(): Boolean
}

interface AppLauncher {
    fun launchApp(canonicalName: String, packageCandidates: List<String>): AppLaunchStatus
}

enum class AppLaunchStatus {
    LAUNCHED,
    NOT_INSTALLED,
    FAILED
}

interface WebLauncher {
    fun searchWeb(query: String): Boolean
}

interface MediaLauncher {
    fun playMedia(query: String?): Boolean
}

interface FileSandbox {
    fun createFile(name: String): FileOpResult
    fun deleteFile(name: String): FileOpResult
    fun openFolder(folder: String): FileOpResult
}

data class FileOpResult(val ok: Boolean, val detail: String)

interface MessageLauncher {
    fun sendMessage(recipient: String?, message: String?): Boolean
}

interface AccessibilityController {
    fun isServiceEnabled(): Boolean
    fun performHome(): Boolean
    fun performPowerDialog(): Boolean
}

interface NetworkChecker {
    fun isOnline(): Boolean
}
