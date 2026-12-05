package com.soundos.dave.executor

import com.soundos.dave.nlp.ParsedCommand

/**
 * Android command executor implementing CONTRACT.md §2 intents + send_message.
 * All OS interactions are delegated to injected interfaces so unit tests run with fakes.
 * Never throws exceptions.
 */
class AndroidExecutor(
    private val audio: AudioController,
    private val brightness: BrightnessController,
    private val appLauncher: AppLauncher,
    private val webLauncher: WebLauncher,
    private val mediaLauncher: MediaLauncher,
    private val fileSandbox: FileSandbox,
    private val messageLauncher: MessageLauncher,
    private val accessibility: AccessibilityController,
    private val networkChecker: NetworkChecker,
    private val dryRun: Boolean = false
) {
    private val appPackageMap: Map<String, List<String>> = mapOf(
        "firefox" to listOf("org.mozilla.firefox", "org.mozilla.fenix"),
        "chrome" to listOf("com.android.chrome", "com.chrome.beta", "org.chromium.chrome"),
        "terminal" to listOf("com.termux"),
        "files" to listOf("com.google.android.documentsui", "com.android.documentsui", "com.sec.android.app.myfiles"),
        "calculator" to listOf("com.google.android.calculator", "com.android.calculator2", "com.sec.android.app.popupcalculator"),
        "editor" to listOf("com.google.android.keep", "com.simplemobiletools.notes.pro"),
        "vlc" to listOf("org.videolan.vlc"),
        "settings" to listOf("com.android.settings")
    )

    fun execute(parsed: ParsedCommand): ExecutionResult {
        val lang = if (parsed.lang == "ar") "ar" else "en"
        return try {
            val params = parsed.params
            when (parsed.intent) {
                "open_app" -> handleOpenApp(params["app"], lang)
                "close_app" -> handleCloseApp(params["app"], lang)
                "volume_up" -> handleVolumeUp(lang)
                "volume_down" -> handleVolumeDown(lang)
                "mute" -> handleMute(lang)
                "brightness_up" -> handleBrightness(up = true, lang = lang)
                "brightness_down" -> handleBrightness(up = false, lang = lang)
                "create_file" -> handleCreateFile(params["name"], lang)
                "delete_file" -> handleDeleteFile(params["name"], lang)
                "open_folder" -> handleOpenFolder(params["folder"], lang)
                "web_search" -> handleWebSearch(params["query"], lang)
                "play_media" -> handlePlayMedia(params["query"], lang)
                "send_message" -> handleSendMessage(params["recipient"], params["message"], lang)
                "shutdown" -> handleShutdown(lang)
                else -> ExecutionResult.Unsupported(
                    if (lang == "ar") "الأمر '${parsed.intent}' غير مدعوم." else "Intent '${parsed.intent}' is not supported."
                )
            }
        } catch (e: Exception) {
            ExecutionResult.Failed(
                if (lang == "ar") "حصل خطأ أثناء التنفيذ: ${e.message}" else "Execution error: ${e.message}"
            )
        }
    }

    private fun handleOpenApp(app: String?, lang: String): ExecutionResult {
        val canonical = app?.trim()?.lowercase().orEmpty()
        if (canonical.isEmpty()) {
            return ExecutionResult.Failed(if (lang == "ar") "لم يتم تحديد التطبيق." else "No application specified.")
        }
        val candidates = appPackageMap[canonical] ?: listOf(canonical)
        if (dryRun) {
            return ExecutionResult.Success(
                if (lang == "ar") "[تجربة] فتح تطبيق $canonical" else "[DRY-RUN] Opening $canonical"
            )
        }
        return when (appLauncher.launchApp(canonical, candidates)) {
            AppLaunchStatus.LAUNCHED -> ExecutionResult.Success(
                if (lang == "ar") "تم فتح $canonical." else "Opened $canonical."
            )
            AppLaunchStatus.NOT_INSTALLED -> ExecutionResult.Failed(
                if (lang == "ar") "تطبيق $canonical غير مثبت على الهاتف." else "$canonical is not installed on this device."
            )
            AppLaunchStatus.FAILED -> ExecutionResult.Failed(
                if (lang == "ar") "فشل فتح $canonical." else "Failed to open $canonical."
            )
        }
    }

    private fun handleCloseApp(app: String?, lang: String): ExecutionResult {
        val target = app?.trim()?.lowercase().orEmpty().ifEmpty { "current" }
        if (dryRun) {
            return ExecutionResult.Success(
                if (lang == "ar") "[تجربة] إغلاق $target" else "[DRY-RUN] Closing $target"
            )
        }
        if (!accessibility.isServiceEnabled()) {
            return ExecutionResult.Unsupported(
                if (lang == "ar") {
                    "أندرويد لا يسمح بإغلاق التطبيقات الأخرى مباشرة. فعّل خدمة إمكانية الوصول للرجوع للشاشة الرئيسية."
                } else {
                    "Android does not allow killing other apps directly. Enable Accessibility Service to return Home."
                }
            )
        }
        return if (accessibility.performHome()) {
            ExecutionResult.Success(
                if (lang == "ar") "تم الرجوع للشاشة الرئيسية." else "Returned to Home screen."
            )
        } else {
            ExecutionResult.Failed(
                if (lang == "ar") "تعذر الرجوع للشاشة الرئيسية." else "Failed to perform Home action."
            )
        }
    }

    private fun handleVolumeUp(lang: String): ExecutionResult {
        if (dryRun) return ExecutionResult.Success(if (lang == "ar") "[تجربة] رفع الصوت" else "[DRY-RUN] Volume up")
        return if (audio.adjustVolumeUp()) {
            ExecutionResult.Success(if (lang == "ar") "تم رفع الصوت." else "Volume increased.")
        } else {
            ExecutionResult.Failed(if (lang == "ar") "فشل رفع الصوت." else "Failed to increase volume.")
        }
    }

    private fun handleVolumeDown(lang: String): ExecutionResult {
        if (dryRun) return ExecutionResult.Success(if (lang == "ar") "[تجربة] خفض الصوت" else "[DRY-RUN] Volume down")
        return if (audio.adjustVolumeDown()) {
            ExecutionResult.Success(if (lang == "ar") "تم خفض الصوت." else "Volume decreased.")
        } else {
            ExecutionResult.Failed(if (lang == "ar") "فشل خفض الصوت." else "Failed to decrease volume.")
        }
    }

    private fun handleMute(lang: String): ExecutionResult {
        if (dryRun) return ExecutionResult.Success(if (lang == "ar") "[تجربة] كتم الصوت" else "[DRY-RUN] Mute")
        return if (audio.mute()) {
            ExecutionResult.Success(if (lang == "ar") "تم كتم الصوت." else "Audio muted.")
        } else {
            ExecutionResult.Failed(if (lang == "ar") "فشل كتم الصوت." else "Failed to mute audio.")
        }
    }

    private fun handleBrightness(up: Boolean, lang: String): ExecutionResult {
        if (dryRun) {
            val dirAr = if (up) "رفع" else "خفض"
            val dirEn = if (up) "up" else "down"
            return ExecutionResult.Success(if (lang == "ar") "[تجربة] $dirAr السطوع" else "[DRY-RUN] Brightness $dirEn")
        }
        if (!brightness.canWriteSettings()) {
            return ExecutionResult.NeedsPermission(
                PermissionType.WRITE_SETTINGS,
                if (lang == "ar") "مطلوب صلاحية تعديل إعدادات النظام لتغيير السطوع." else "WRITE_SETTINGS permission is required to adjust brightness."
            )
        }
        val ok = if (up) brightness.adjustBrightnessUp() else brightness.adjustBrightnessDown()
        return if (ok) {
            ExecutionResult.Success(
                if (lang == "ar") (if (up) "تم رفع السطوع." else "تم خفض السطوع.")
                else (if (up) "Brightness increased." else "Brightness decreased.")
            )
        } else {
            ExecutionResult.Failed(if (lang == "ar") "فشل تغيير السطوع." else "Failed to adjust brightness.")
        }
    }

    private fun handleCreateFile(name: String?, lang: String): ExecutionResult {
        val fileName = name?.trim().takeUnless { it.isNullOrEmpty() } ?: "new_file.txt"
        if (hasPathTraversal(fileName)) {
            return ExecutionResult.Failed(if (lang == "ar") "اسم الملف غير آمن." else "Unsafe file name.")
        }
        if (dryRun) {
            return ExecutionResult.Success(if (lang == "ar") "[تجربة] إنشاء ملف $fileName" else "[DRY-RUN] Create file $fileName")
        }
        val res = fileSandbox.createFile(fileName)
        return if (res.ok) {
            ExecutionResult.Success(if (lang == "ar") "تم إنشاء الملف $fileName." else "Created file $fileName.")
        } else {
            ExecutionResult.Failed(if (lang == "ar") "فشل إنشاء الملف: ${res.detail}" else "Failed to create file: ${res.detail}")
        }
    }

    private fun handleDeleteFile(name: String?, lang: String): ExecutionResult {
        val fileName = name?.trim().orEmpty()
        if (fileName.isEmpty() || hasPathTraversal(fileName)) {
            return ExecutionResult.Failed(if (lang == "ar") "اسم الملف غير صالح." else "Invalid file name.")
        }
        if (dryRun) {
            return ExecutionResult.Success(if (lang == "ar") "[تجربة] حذف ملف $fileName" else "[DRY-RUN] Delete file $fileName")
        }
        val res = fileSandbox.deleteFile(fileName)
        return if (res.ok) {
            ExecutionResult.Success(if (lang == "ar") "تم حذف الملف $fileName." else "Deleted file $fileName.")
        } else {
            ExecutionResult.Failed(if (lang == "ar") "فشل حذف الملف: ${res.detail}" else "Failed to delete file: ${res.detail}")
        }
    }

    private fun handleOpenFolder(folder: String?, lang: String): ExecutionResult {
        val target = folder?.trim().takeUnless { it.isNullOrEmpty() } ?: "home"
        if (hasPathTraversal(target)) {
            return ExecutionResult.Failed(if (lang == "ar") "اسم المجلد غير آمن." else "Unsafe folder name.")
        }
        if (dryRun) {
            return ExecutionResult.Success(if (lang == "ar") "[تجربة] فتح مجلد $target" else "[DRY-RUN] Open folder $target")
        }
        val res = fileSandbox.openFolder(target)
        return if (res.ok) {
            ExecutionResult.Success(if (lang == "ar") "تم فتح مجلد $target." else "Opened folder $target.")
        } else {
            ExecutionResult.Failed(if (lang == "ar") "فشل فتح المجلد: ${res.detail}" else "Failed to open folder: ${res.detail}")
        }
    }

    private fun handleWebSearch(query: String?, lang: String): ExecutionResult {
        val q = query?.trim().orEmpty()
        if (q.isEmpty()) {
            return ExecutionResult.Failed(if (lang == "ar") "لم يتم تحديد كلمة البحث." else "Missing search query.")
        }
        if (!networkChecker.isOnline()) {
            return ExecutionResult.Failed(if (lang == "ar") "لا يوجد اتصال بالإنترنت للبحث." else "No internet connection for web search.")
        }
        if (dryRun) {
            return ExecutionResult.Success(if (lang == "ar") "[تجربة] بحث عن: $q" else "[DRY-RUN] Web search: $q")
        }
        return if (webLauncher.searchWeb(q)) {
            ExecutionResult.Success(if (lang == "ar") "جاري البحث عن $q." else "Searching for $q.")
        } else {
            ExecutionResult.Failed(if (lang == "ar") "فشل فتح المتصفح للبحث." else "Failed to launch web search.")
        }
    }

    private fun handlePlayMedia(query: String?, lang: String): ExecutionResult {
        if (dryRun) {
            return ExecutionResult.Success(if (lang == "ar") "[تجربة] تشغيل الميديا" else "[DRY-RUN] Play media")
        }
        return if (mediaLauncher.playMedia(query?.trim()?.takeIf { it.isNotEmpty() })) {
            ExecutionResult.Success(if (lang == "ar") "تم تشغيل الميديا." else "Playing media.")
        } else {
            ExecutionResult.Failed(if (lang == "ar") "فشل تشغيل الميديا." else "Failed to play media.")
        }
    }

    private fun handleSendMessage(recipient: String?, message: String?, lang: String): ExecutionResult {
        if (dryRun) {
            return ExecutionResult.Success(if (lang == "ar") "[تجربة] إرسال رسالة" else "[DRY-RUN] Send message")
        }
        return if (messageLauncher.sendMessage(recipient, message)) {
            ExecutionResult.Success(if (lang == "ar") "تم فتح تطبيق الرسائل." else "Opened messaging app.")
        } else {
            ExecutionResult.Failed(if (lang == "ar") "فشل فتح تطبيق الرسائل." else "Failed to open messaging app.")
        }
    }

    private fun handleShutdown(lang: String): ExecutionResult {
        if (dryRun) {
            return ExecutionResult.Success(if (lang == "ar") "[تجربة] إغلاق الجهاز" else "[DRY-RUN] Shutdown")
        }
        if (!accessibility.isServiceEnabled()) {
            return ExecutionResult.Unsupported(
                if (lang == "ar") {
                    "أندرويد لا يسمح بإطفاء الهاتف برمجيًا. فعّل خدمة إمكانية الوصول لفتح قائمة الطاقة."
                } else {
                    "Android does not allow apps to power off the device. Enable Accessibility Service to open the Power Menu."
                }
            )
        }
        return if (accessibility.performPowerDialog()) {
            ExecutionResult.Success(if (lang == "ar") "تم فتح قائمة الطاقة." else "Opened Power Menu.")
        } else {
            ExecutionResult.Failed(if (lang == "ar") "تعذر فتح قائمة الطاقة." else "Failed to open Power Menu.")
        }
    }

    private fun hasPathTraversal(value: String): Boolean =
        ".." in value || "/" in value || "\\" in value
}
