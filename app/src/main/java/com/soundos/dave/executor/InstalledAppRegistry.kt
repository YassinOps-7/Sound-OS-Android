package com.soundos.dave.executor

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.soundos.dave.nlp.ArabicNormalizer

/**
 * Discovers all launchable apps on the device and merges them with a bilingual
 * Arabic + English mobile app alias map so Dave can open any installed app.
 */
data class DynamicAppEntry(
    val canonicalKey: String,
    val packageNames: List<String>,
    val aliases: List<String>
)

class InstalledAppRegistry(private val context: Context) {

    private val bilingualMobileApps: List<DynamicAppEntry> = listOf(
        DynamicAppEntry(
            canonicalKey = "browser",
            packageNames = listOf("com.android.chrome", "org.mozilla.firefox", "com.sec.android.app.sbrowser", "com.microsoft.emmx", "com.opera.browser", "com.brave.browser"),
            aliases = listOf("browser", "web browser", "متصفح", "المتصفح", "براوزر", "البراوزر", "انترنت", "النت")
        ),
        DynamicAppEntry(
            canonicalKey = "youtube",
            packageNames = listOf("com.google.android.youtube", "app.revanced.android.youtube"),
            aliases = listOf("youtube", "يوتيوب", "اليوتيوب", "يو تيوب")
        ),
        DynamicAppEntry(
            canonicalKey = "whatsapp",
            packageNames = listOf("com.whatsapp", "com.whatsapp.w4b"),
            aliases = listOf("whatsapp", "whats", "واتس", "واتساب", "الواتس", "الواتساب", "واتس اب")
        ),
        DynamicAppEntry(
            canonicalKey = "telegram",
            packageNames = listOf("org.telegram.messenger", "org.telegram.messenger.web"),
            aliases = listOf("telegram", "تليجرام", "تيليجرام", "التليجرام", "تليغرام")
        ),
        DynamicAppEntry(
            canonicalKey = "instagram",
            packageNames = listOf("com.instagram.android"),
            aliases = listOf("instagram", "insta", "انستجرام", "انستا", "انستغرام", "الانستا")
        ),
        DynamicAppEntry(
            canonicalKey = "facebook",
            packageNames = listOf("com.facebook.katana", "com.facebook.lite"),
            aliases = listOf("facebook", "fb", "فيسبوك", "فيس بوك", "الفيس", "الفيسبوك")
        ),
        DynamicAppEntry(
            canonicalKey = "messenger",
            packageNames = listOf("com.facebook.orca", "com.facebook.mlite"),
            aliases = listOf("messenger", "ماسنجر", "الماسنجر")
        ),
        DynamicAppEntry(
            canonicalKey = "tiktok",
            packageNames = listOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill"),
            aliases = listOf("tiktok", "tik tok", "تيك توك", "تيكتوك")
        ),
        DynamicAppEntry(
            canonicalKey = "camera",
            packageNames = listOf("com.android.camera", "com.android.camera2", "com.google.android.GoogleCamera", "com.sec.android.app.camera", "com.huawei.camera", "com.oplus.camera"),
            aliases = listOf("camera", "cam", "كاميرا", "الكاميرا", "كاميره")
        ),
        DynamicAppEntry(
            canonicalKey = "gallery",
            packageNames = listOf("com.google.android.apps.photos", "com.sec.android.gallery3d", "com.miui.gallery", "com.android.gallery3d", "com.coloros.gallery3d"),
            aliases = listOf("gallery", "photos", "معرض الصور", "المعرض", "جاليري", "الجاليري", "الصور")
        ),
        DynamicAppEntry(
            canonicalKey = "maps",
            packageNames = listOf("com.google.android.apps.maps"),
            aliases = listOf("maps", "google maps", "خرائط", "الخرائط", "خرايط", "جوجل مابس", "مابس")
        ),
        DynamicAppEntry(
            canonicalKey = "phone",
            packageNames = listOf("com.google.android.dialer", "com.android.dialer", "com.samsung.android.dialer"),
            aliases = listOf("phone", "dialer", "call", "الهاتف", "التليفون", "الموبايل", "مكالمات", "الاتصال")
        ),
        DynamicAppEntry(
            canonicalKey = "contacts",
            packageNames = listOf("com.google.android.contacts", "com.android.contacts", "com.samsung.android.app.contacts"),
            aliases = listOf("contacts", "جهات الاتصال", "الاسماء", "ارقام")
        ),
        DynamicAppEntry(
            canonicalKey = "messages",
            packageNames = listOf("com.google.android.apps.messaging", "com.android.mms", "com.samsung.android.messaging"),
            aliases = listOf("messages", "sms", "الرسائل", "رسايل", "رسائل")
        ),
        DynamicAppEntry(
            canonicalKey = "clock",
            packageNames = listOf("com.google.android.deskclock", "com.android.deskclock", "com.sec.android.app.clockpackage"),
            aliases = listOf("clock", "alarm", "timer", "الساعه", "ساعه", "المنبه", "منبه")
        ),
        DynamicAppEntry(
            canonicalKey = "calendar",
            packageNames = listOf("com.google.android.calendar", "com.android.calendar", "com.samsung.android.calendar"),
            aliases = listOf("calendar", "التقويم", "تقويم", "النتيجه")
        ),
        DynamicAppEntry(
            canonicalKey = "gmail",
            packageNames = listOf("com.google.android.gm"),
            aliases = listOf("gmail", "mail", "email", "جيميل", "الايميل", "البريد")
        ),
        DynamicAppEntry(
            canonicalKey = "playstore",
            packageNames = listOf("com.android.vending"),
            aliases = listOf("play store", "google play", "store", "متجر", "متجر بلاي", "بلاي ستور", "جوجل بلاي")
        ),
        DynamicAppEntry(
            canonicalKey = "spotify",
            packageNames = listOf("com.spotify.music"),
            aliases = listOf("spotify", "سبوتيفاي")
        ),
        DynamicAppEntry(
            canonicalKey = "calculator",
            packageNames = listOf("com.google.android.calculator", "com.android.calculator2", "com.sec.android.app.popupcalculator", "com.miui.calculator"),
            aliases = listOf("calculator", "calc", "حاسبه", "الاله الحاسبه", "اله حاسبه", "كالكيوليتر")
        ),
        DynamicAppEntry(
            canonicalKey = "settings",
            packageNames = listOf("com.android.settings"),
            aliases = listOf("settings", "اعدادات", "الاعدادات", "الضبط", "ضبط")
        )
    )

    @Volatile
    private var cachedInstalledMap: Map<String, String> = emptyMap() // normalized alias -> packageName

    @Volatile
    private var cachedComponentsByPkg: Map<String, ComponentName> = emptyMap() // packageName -> ComponentName

    @Volatile
    private var cachedDynamicAliases: Map<String, List<String>> = emptyMap() // canonicalKey -> aliases

    fun refresh(): Map<String, List<String>> {
        val pkgByNormAlias = LinkedHashMap<String, String>()
        val compByPkg = LinkedHashMap<String, ComponentName>()
        val dynamicTable = LinkedHashMap<String, MutableList<String>>()
        val pm = context.packageManager

        val activities = runCatching {
            val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(mainIntent, PackageManager.ResolveInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(mainIntent, 0)
            }
        }.getOrDefault(emptyList())

        // 1. Register all installed launcher apps dynamically by label & package short name
        for (ri in activities) {
            val actInfo = ri.activityInfo ?: continue
            val pkg = actInfo.packageName ?: continue
            compByPkg.putIfAbsent(pkg, ComponentName(pkg, actInfo.name))
            val rawLabel = runCatching { ri.loadLabel(pm).toString().trim() }.getOrDefault("")
            val normLabel = ArabicNormalizer.normalize(rawLabel)
            if (normLabel.length >= 2) {
                pkgByNormAlias.putIfAbsent(normLabel, pkg)
                val key = "pkg:$pkg"
                val list = dynamicTable.getOrPut(key) { mutableListOf() }
                if (normLabel !in list) list.add(normLabel)
            }
        }

        // 2. Register curated bilingual mobile apps
        for (entry in bilingualMobileApps) {
            val installedPkg = entry.packageNames.firstOrNull { pkg ->
                compByPkg.containsKey(pkg) || runCatching { pm.getLaunchIntentForPackage(pkg) != null }.getOrDefault(false)
            }
            val list = dynamicTable.getOrPut(entry.canonicalKey) { mutableListOf() }
            for (alias in entry.aliases) {
                val norm = ArabicNormalizer.normalize(alias)
                if (norm.isNotEmpty() && norm !in list) list.add(norm)
                if (installedPkg != null) {
                    pkgByNormAlias[norm] = installedPkg
                }
            }
            if (installedPkg != null) {
                pkgByNormAlias[entry.canonicalKey] = installedPkg
            }
        }

        cachedInstalledMap = pkgByNormAlias
        cachedComponentsByPkg = compByPkg
        cachedDynamicAliases = dynamicTable
        return dynamicTable
    }

    fun resolveComponentFor(packageName: String): ComponentName? {
        if (cachedComponentsByPkg.isEmpty()) refresh()
        return cachedComponentsByPkg[packageName]
    }

    fun resolvePackageFor(canonicalOrAlias: String): String? {
        if (cachedInstalledMap.isEmpty()) refresh()
        val norm = ArabicNormalizer.normalize(canonicalOrAlias)
        if (norm.startsWith("pkg:")) return canonicalOrAlias.removePrefix("pkg:")
        cachedInstalledMap[norm]?.let { return it }
        val clean = norm.removePrefix("ال")
        cachedInstalledMap[clean]?.let { return it }
        return cachedInstalledMap.entries.firstOrNull { (alias, _) ->
            alias == clean || (clean.length >= 3 && alias.contains(clean))
        }?.value
    }

    fun dynamicAliases(): Map<String, List<String>> {
        if (cachedDynamicAliases.isEmpty()) refresh()
        return cachedDynamicAliases
    }
}
