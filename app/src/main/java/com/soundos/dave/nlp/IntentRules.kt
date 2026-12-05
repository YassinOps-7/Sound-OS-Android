package com.soundos.dave.nlp

/**
 * 1:1 pure Kotlin port of `intent_parser/rules.py`.
 * Zero Android imports.
 */
object IntentRules {

    private val vocab = LinkedHashSet<String>()
    private val verbs = LinkedHashSet<String>()

    fun vocabSnapshot(): Set<String> = vocab.toSet()

    fun W(vararg words: String): Regex {
        val norm = words.map { ArabicNormalizer.normalize(it) }.filter { it.isNotEmpty() }
        vocab.addAll(norm)
        val alts = norm.toSet().sortedByDescending { it.length }.map { Regex.escape(it) }
        return Regex("\\b(?:" + alts.joinToString("|") + ")(?:ي|لي|ليا|لنا|ه|ها|هم)?\\b")
    }

    fun V(vararg words: String): Regex {
        for (w in words) {
            val n = ArabicNormalizer.normalize(w)
            if (n.isNotEmpty()) {
                verbs.add(n)
                for (tok in n.split(" ")) {
                    if (tok.length >= 3) verbs.add(tok)
                }
            }
        }
        return W(*words)
    }

    fun has(pattern: Regex, t: String): Boolean = pattern.containsMatchIn(t)

    private fun aliasRegex(alias: String): Regex =
        Regex("\\b(?:ال)?" + Regex.escape(ArabicNormalizer.normalize(alias)) + "\\b")

    private fun findAlias(table: Map<String, List<String>>, t: String): String? {
        var bestStart = Int.MAX_VALUE
        var bestNegLen = Int.MAX_VALUE
        var bestKey: String? = null
        for ((key, aliases) in table) {
            for (a in aliases) {
                val m = aliasRegex(a).find(t) ?: continue
                val start = m.range.first
                val negLen = -a.length
                if (start < bestStart || (start == bestStart && negLen < bestNegLen)) {
                    bestStart = start
                    bestNegLen = negLen
                    bestKey = key
                }
            }
        }
        return bestKey
    }

    private fun stripLead(text: String, stop: Set<String>): String {
        val toks = text.split(" ").filter { it.isNotEmpty() }.toMutableList()
        while (toks.isNotEmpty() && (toks[0] in stop || toks[0].removePrefix("ال") in stop)) {
            toks.removeAt(0)
        }
        return toks.joinToString(" ").trim(' ', '.')
    }

    private fun standalone(m: MatchResult, t: String): Boolean {
        val start = m.range.first
        val end = m.range.last + 1
        val before = if (start > 0) t[start - 1].toString() else ""
        val after = if (end < t.length) t[end].toString() else ""
        return (before == "" || before == " ") && (after == "" || after == " ")
    }

    @Volatile
    var dynamicApps: Map<String, List<String>> = emptyMap()
        private set

    fun setDynamicApps(apps: Map<String, List<String>>) {
        dynamicApps = apps
        FuzzyMatcher.clearFuzzyCache()
    }

    val APPS: Map<String, List<String>> = mapOf(
        "firefox" to listOf(
            "فايرفوكس", "فيرفوكس", "فيرفكس", "فايرفكس", "فاير فوكس", "فاير فكس", "firefox", "mozilla", "موزيلا",
            "متصفح", "متصف", "مبصف", "لما تصف", "browser", "web browser", "براوزر", "البراوزر"
        ),
        "chrome" to listOf("كروم", "chrome", "chromium", "جوجل كروم", "جوجل", "google"),
        "terminal" to listOf(
            "تيرمينال", "ترمينال", "تيرمنال", "تيرمينل", "ترمنال", "ترمنل", "طرفيه",
            "terminal", "console", "command line"
        ),
        "files" to listOf("مدير الملفات", "مدير ملفات", "ملفات", "فايلات", "file manager", "files", "thunar", "explorer"),
        "calculator" to listOf(
            "حاسبه", "الاله الحاسبه", "اله حاسبه", "كالكيوليتر", "كالكولاتور", "كالكوليتر", "كالكوليتور",
            "calculator", "calc", "كلكيوليتر", "كالكو ليتر", "بنكا لكو ليتر"
        ),
        "editor" to listOf("محرر النصوص", "محرر نصوص", "محرر", "نوت باد", "نوتباد", "text editor", "editor", "notepad", "gedit", "mousepad"),
        "vlc" to listOf("vlc", "فلك", "في ال سي", "مشغل الفيديو", "مشغل الميديا", "media player"),
        "settings" to listOf("اعدادات", "اعدادات النظام", "سيتنجز", "سيتنغز", "settings", "preferences")
    )

    val FOLDERS: Map<String, List<String>> = mapOf(
        "home" to listOf("بيت", "هوم", "home", "رئيسيه"),
        "downloads" to listOf("تحميلات", "تنزيلات", "داونلودز", "داونلود", "downloads", "download", "down loads"),
        "documents" to listOf("مستندات", "مستنداتي", "وثائق", "دوكيومنتس", "دوكيومنت", "documents", "document", "docs"),
        "desktop" to listOf("سطح المكتب", "ديسكتوب", "desktop"),
        "pictures" to listOf("صور", "pictures", "photos", "images"),
        "music" to listOf("موسيقي", "موسيقا", "music"),
        "videos" to listOf("فيديوهات", "فيديوهاتي", "videos")
    )

    val NOISE = W(
        "ممكن", "لو سمحت", "من فضلك", "يا ريت", "بالله عليك", "لو تكرمت", "عايز", "عاوز", "عايزه",
        "نفسي", "اريد", "محتاج", "يا ساوند", "يا ديف", "يا عم ديف", "ياعم ديف", "بعد اذنك", "لو سمحتلي",
        "عايزك", "عاوزك", "محتاجك", "يا ريس", "يا باشا",
        "بقي", "طيب", "طب", "يلا", "دلوقتي", "حالا", "بسرعه", "كده", "خلاص", "كفايه", "لو مش مشغول",
        "هل يمكنك", "هل تستطيع", "ارجوك", "رجاء", "تفضل",
        "please", "can you", "could you", "would you",
        "hey sound", "ok sound", "sound os", "hey dave", "ok dave", "dave",
        "i want you to", "i want to", "i need you to",
        "i would like to", "i'd like to", "i wanna", "kindly", "now"
    )

    val OPEN_ANY = V(
        "افتح", "فتح", "تفتح", "شغل", "تشغل", "وريني", "ودني", "وديني", "روح", "هات", "طلعلي",
        "ابدا", "ادخل علي", "اعرض", "اظهر", "open", "oven", "launch", "start", "run", "show", "bring up"
    )

    val OPEN_NAV = V(
        "افتح", "فتح", "تفتح", "وريني", "ودني", "وديني", "روح", "هات", "طلعلي", "ادخل علي", "اعرض", "اظهر",
        "open", "opening", "show", "go to", "take me to", "browse"
    )

    val CLOSE = V(
        "اقفل", "قفل", "تقفل", "سكر", "تسكر", "اغلق", "تغلق", "وقف", "اخرج من", "اطفي", "طفي", "تطفي", "انهي",
        "اغلاق", "انهاء", "اقفال", "سيب", "اطلع من", "close", "quit", "exit", "kill", "stop", "terminate"
    )

    val PLAY = V("شغل", "تشغل", "اسمع", "سمعني", "تسمعني", "play", "put on", "listen to")
    val SEARCH = V("ابحث", "تبحث", "دور", "تدور", "سيرش", "بحث", "search", "google", "look up", "lookup")
    val SEND_MSG = W("ارسل", "ارسللي", "ابعت", "ابعتلي", "ابعث", "ابعثلي", "وصل", "send", "message", "text")
    val MAKE = W(
        "اعمل", "اعملي", "اعمللي", "عمل", "تعمل", "انشي", "انشاء", "كريت", "اصنع", "جهز",
        "create", "make", "new", "generate"
    )
    val DEL = W("امسح", "احذف", "حذف", "مسح", "شيل", "ازل", "تمسح", "تحذف", "delete", "remove", "erase", "trash")
    val FILE = Regex("\\b(?:ال)?(?:ملف|فايل|file)\\b")
    val FOLDER_WORD = W("مجلد", "فولدر", "folder", "directory")
    val DEVICE = W(
        "جهاز", "الجهاز", "كمبيوتر", "الكمبيوتر", "لابتوب", "اللابتوب", "حاسوب", "الحاسوب",
        "السيستم", "سيستم", "النظام", "computer", "pc", "laptop", "system", "machine"
    )
    val MEDIA = listOf(
        "اغنيه", "اغاني", "اغنيات", "موسيقي", "موسيقا", "ميوزك", "فيديو", "فيديوهات", "فيلم", "افلام",
        "مسلسل", "قران", "بلايليست", "song", "songs", "music", "video", "videos", "movie", "playlist",
        "track", "tracks", "podcast"
    )
    val MEDIA_NOUN = Regex(
        "\\b(?:ال)?(?:" + MEDIA.map { Regex.escape(ArabicNormalizer.normalize(it)) }
            .distinct().sortedByDescending { it.length }.joinToString("|") + ")\\b"
    )

    val VOL_OBJ = W("الصوت", "صوت", "فوليوم", "الفوليوم", "السماعات", "السماعه", "volume", "sound", "audio")
    val BRI_OBJ = W(
        "السطوع", "سطوع", "الاضاءه", "اضاءه", "الشاشه", "شاشه", "النور",
        "brightness", "backlight", "screen", "display"
    )
    val UP_WORDS = arrayOf(
        "علي", "اعلي", "ارفع", "رفع", "زود", "زيد", "زياده", "كبر", "اكتر", "اكثر", "عالي", "اعلا",
        "عليلي", "ارفعلي", "زودلي", "شد", "قوي", "كتر", "اكبر",
        "up", "raise", "increase", "louder", "higher", "more", "boost", "bump", "crank"
    )
    val DOWN_WORDS = arrayOf(
        "وطي", "واطي", "اوطي", "اخفض", "خفض", "قلل", "نزل", "انقص", "نقص", "اقل", "خفف", "خففلي", "هدي", "هديلي", "اخفضلي",
        "down", "lower", "decrease", "reduce", "quieter", "softer", "less", "drop"
    )

    private val COMMON_LEAD = setOf("لي", "ليا", "for", "me", "the", "a", "an", "my", "some", "this", "that", "it", "شويه", "حاجه", "اي")
    private val NAME_LEAD = COMMON_LEAD + listOf(
        "اسمه", "اسمها", "باسم", "اسم", "ده", "دا", "دي", "اللي", "جديد",
        "جديده", "فاضي", "فاضيه", "نصي", "نصيه", "named", "called", "name",
        "new", "empty", "text"
    ).map { ArabicNormalizer.normalize(it) }
    private val SEARCH_LEAD = COMMON_LEAD + setOf(
        "عن", "علي", "في", "جوجل", "google", "انترنت", "نت", "ويب", "web", "internet", "online", "for", "about", "on"
    )
    private val PLAY_LEAD = COMMON_LEAD + MEDIA.map { ArabicNormalizer.normalize(it) } + setOf("by", "of", "something")

    private val MAKE_IT = W("خلي", "يبقي", "خليه")
    private val SHUTDOWN_NAME = W("شات داون", "shutdown", "shut down", "power off", "poweroff")
    private val SHUTDOWN_VERB = W(
        "اقفل", "قفل", "تقفل", "اطفي", "طفي", "تطفي", "اغلق", "سكر", "اوقف",
        "اطفاء", "اغلاق", "ايقاف تشغيل", "turn off", "switch off", "power down"
    )
    private val MUTE_NAME = W("اكتم", "كتم", "تكتم", "اسكت", "mute", "silence", "من غير صوت", "بدون صوت")
    private val MUTE_VERB = W("اقفل", "قفل", "تقفل", "سكر", "طفي", "اطفي", "وقف", "stop", "turn off", "switch off")
    val DANGEROUS = setOf("shutdown", "delete_file")

    private data class AdjustSpec(
        val obj: Regex,
        val up: Regex,
        val down: Regex,
        val tooHigh: Regex,
        val tooLow: Regex,
        val standUp: Regex,
        val standDown: Regex
    )

    private val VOL = AdjustSpec(
        obj = VOL_OBJ,
        up = V(*UP_WORDS),
        down = V(*DOWN_WORDS),
        tooHigh = W("عالي", "عاليه", "مرتفع", "جامد", "قوي"),
        tooLow = W("واطي", "واطيه", "ضعيف", "خافت", "هادي", "هاديه"),
        standUp = Regex(W("مش سامع", "مش سامعه").pattern + "|\\blouder\\b|\\btoo (?:quiet|soft|low)\\b|\\bcan ?t hear\\b"),
        standDown = Regex("\\bquieter\\b|\\bsofter\\b|\\btoo (?:loud|noisy|high)\\b")
    )

    private val BRI = AdjustSpec(
        obj = BRI_OBJ,
        up = V(*UP_WORDS, "نور", "brighter"),
        down = V(*DOWN_WORDS, "ظلم", "عتم", "اعتم", "خفف", "dim", "dimmer"),
        tooHigh = W("منوره", "ساطعه", "مبهره", "عالي", "عاليه", "جامده"),
        tooLow = W("ضلمه", "مضلمه", "معتمه", "ضعيفه", "خافته", "خافت"),
        standUp = Regex("\\bbrighter\\b|\\btoo (?:dark|dim)\\b"),
        standDown = Regex("\\bdimmer\\b|\\btoo bright\\b")
    )

    private fun cleanName(rest: String): String {
        val replaced = Regex("\\s*\\b(?:dot|نقطه)\\b\\s*").replace(rest, ".")
        return stripLead(replaced, NAME_LEAD)
    }

    private fun adjust(t: String, c: AdjustSpec): String? {
        if (has(c.standUp, t)) return "up"
        if (has(c.standDown, t)) return "down"
        if (!has(c.obj, t)) return null
        if (!has(MAKE_IT, t)) {
            if (has(Regex(c.obj.pattern + "\\s+(?:\\S+\\s+)?" + c.tooHigh.pattern), t)) return "down"
            if (has(Regex(c.obj.pattern + "\\s+(?:\\S+\\s+)?" + c.tooLow.pattern), t)) return "up"
        }
        val u = c.up.find(t)
        val d = c.down.find(t)
        if (u != null && d != null) {
            return if (u.range.first < d.range.first) "up" else "down"
        }
        return when {
            u != null -> "up"
            d != null -> "down"
            else -> null
        }
    }

    private fun rWebSearch(t: String): Pair<String, Map<String, String>>? {
        for (m in SEARCH.findAll(t)) {
            if (standalone(m, t)) {
                val q = stripLead(t.substring(m.range.last + 1), SEARCH_LEAD)
                if (q.isNotEmpty()) return "web_search" to mapOf("query" to q)
                return null
            }
        }
        return null
    }

    private fun rShutdown(t: String): Pair<String, Map<String, String>>? {
        if (has(SHUTDOWN_NAME, t) ||
            has(Regex(SHUTDOWN_VERB.pattern + ".*" + DEVICE.pattern), t) ||
            has(Regex("\\bturn (?:the )?(?:computer|pc|laptop|system|machine) off\\b"), t)
        ) {
            return "shutdown" to emptyMap()
        }
        return null
    }

    private fun rDeleteFile(t: String): Pair<String, Map<String, String>>? {
        val m = Regex(DEL.pattern + ".*?" + FILE.pattern).find(t) ?: return null
        val name = cleanName(t.substring(m.range.last + 1))
        return if (name.isNotEmpty()) "delete_file" to mapOf("name" to name) else null
    }

    private fun rMute(t: String): Pair<String, Map<String, String>>? {
        if (has(MUTE_NAME, t) || has(Regex(MUTE_VERB.pattern + "\\s+(?:\\S+\\s+)?" + VOL_OBJ.pattern), t)) {
            return "mute" to emptyMap()
        }
        return null
    }

    private fun rBrightness(t: String): Pair<String, Map<String, String>>? {
        val d = adjust(t, BRI) ?: return null
        return "brightness_$d" to emptyMap()
    }

    private fun rVolume(t: String): Pair<String, Map<String, String>>? {
        val d = adjust(t, VOL) ?: return null
        return "volume_$d" to emptyMap()
    }

    private fun rCreateFile(t: String): Pair<String, Map<String, String>>? {
        val m = Regex(MAKE.pattern + ".*?" + FILE.pattern).find(t) ?: return null
        val name = cleanName(t.substring(m.range.last + 1))
        return "create_file" to (if (name.isNotEmpty()) mapOf("name" to name) else emptyMap())
    }

    private fun rOpenFolder(t: String): Pair<String, Map<String, String>>? {
        if (!has(OPEN_NAV, t)) {
            for ((key, names) in FOLDERS) {
                if (key != "home" && names.any { a ->
                        Regex("(?:the |my |ال)?" + Regex.escape(ArabicNormalizer.normalize(a))).matches(t)
                    }
                ) {
                    return "open_folder" to mapOf("folder" to key)
                }
            }
            return null
        }
        findAlias(FOLDERS, t)?.let { return "open_folder" to mapOf("folder" to it) }
        val m = FOLDER_WORD.find(t)
        if (m != null) {
            val name = stripLead(t.substring(m.range.last + 1), NAME_LEAD)
            if (name.isNotEmpty()) return "open_folder" to mapOf("folder" to name)
        }
        return null
    }

    private fun rPlayMedia(t: String): Pair<String, Map<String, String>>? {
        val m = PLAY.find(t) ?: return null
        val noun = has(MEDIA_NOUN, t)
        if ((findAlias(APPS, t) != null || findAlias(dynamicApps, t) != null) && !noun) return null
        val q = stripLead(t.substring(m.range.last + 1), PLAY_LEAD)
        if (!noun && q.isEmpty()) return null
        return "play_media" to (if (q.isNotEmpty()) mapOf("query" to q) else emptyMap())
    }

    private val CURRENT_NOUN = Regex(
        "\\b(?:تطبيق|التطبيق|البرنامج|برنامج|الابلكيشن|ابلكيشن|النافذه|نافذه|الويندو|ويندو|" +
            "الصفحه|صفحه|app|application|the app|the application|program|the program|current|this)\\b" +
            "|(?<!\\bthe )\\bwindow\\b"
    )
    private const val CLOSE_VERB_STR =
        "(?:اقفل|اقفلي|قفل|سكر|سكري|اغلق|اغلقي|انهي|طفي|close|quit|exit|kill|terminate)(?:لي|ليا|لنا|ه|ها)?"
    private const val POINTING_STR =
        "(?:ده|دا|دي|ديه|هذا|هذه|الحالي|الحاليه|الشغال|المفتوح|المفتوحه|(?:اللي|الي) (?:شغال|قدامي|فاتح|مفتوح|معايا)|it|that|this one|that one|this)"

    private val ALL_APP_ALIASES: List<String> by lazy {
        APPS.values.flatten().sortedByDescending { it.length }.map { Regex.escape(ArabicNormalizer.normalize(it)) }
    }

    private fun rCloseApp(t: String): Pair<String, Map<String, String>>? {
        if (!has(CLOSE, t)) return null
        val explicitRe = Regex("$CLOSE_VERB_STR\\s+(?:ال)?\\s*(${ALL_APP_ALIASES.joinToString("|")})\\b")
        val explicitMatch = explicitRe.find(t)
        if (explicitMatch != null) {
            val matched = explicitMatch.groupValues[1]
            for ((key, aliases) in APPS) {
                if (aliases.any { aliasRegex(it).matches(matched) }) {
                    return "close_app" to mapOf("app" to key)
                }
            }
        }
        findAlias(APPS, t)?.let { return "close_app" to mapOf("app" to it) }
        val fullPointing = Regex("$CLOSE_VERB_STR(?:\\s+$POINTING_STR)?")
        if (has(CURRENT_NOUN, t) || fullPointing.matches(t.trim())) {
            return "close_app" to mapOf("app" to "current")
        }
        return null
    }

    private fun rSendMessage(t: String): Pair<String, Map<String, String>>? {
        if (!(has(SEND_MSG, t) && has(Regex("\\b(?:رساله|رسائل|مسج|message|msg)\\b"), t))) return null
        val params = LinkedHashMap<String, String>()
        val mEn = Regex("\\b(?:to)\\s+([a-z0-9_-]+)(?:\\s+(?:saying|with text|that)\\s+(.+))?$", RegexOption.IGNORE_CASE).find(t)
        if (mEn != null) {
            val recipient = mEn.groupValues[1].trim()
            val body = mEn.groupValues[2].trim()
            if (recipient.isNotEmpty()) params["recipient"] = recipient
            if (body.isNotEmpty()) params["message"] = body
        } else {
            val mEnBody = Regex("\\b(?:saying|with text)\\s+(.+)$", RegexOption.IGNORE_CASE).find(t)
            if (mEnBody != null) params["message"] = mEnBody.groupValues[1].trim()
        }
        if (params.isEmpty()) {
            val mAr = Regex("\\b(?:ل|الي|لي)\\s+([^\\s]+)(?:\\s+(?:بتقول|نصها|فيها|محتواها|ان|انو|انه)\\s+(.+))?$").find(t)
            if (mAr != null) {
                val recipient = mAr.groupValues[1].trim()
                val body = mAr.groupValues[2].trim()
                if (recipient.isNotEmpty() && recipient !in setOf("بتقول", "نصها", "فيها", "محتواها")) {
                    params["recipient"] = recipient
                }
                if (body.isNotEmpty()) params["message"] = body
            } else {
                val mArPrefix = Regex("\\bل([^\\s]{3,})(?:\\s+(?:بتقول|نصها|فيها|محتواها|ان|انو|انه)\\s+(.+))?$").find(t)
                if (mArPrefix != null) {
                    val cand = mArPrefix.groupValues[1].trim()
                    if (cand !in setOf("ازم", "كن", "كل", "حد", "احد")) {
                        params["recipient"] = cand
                        val body = mArPrefix.groupValues[2].trim()
                        if (body.isNotEmpty()) params["message"] = body
                    }
                }
            }
            if ("message" !in params) {
                val mArBody = Regex("\\b(?:بتقول|نصها|فيها|محتواها)\\s+(.+)$").find(t)
                if (mArBody != null) params["message"] = mArBody.groupValues[1].trim()
            }
        }
        return "send_message" to params
    }

    private val BARE_FILLER = setOf("the", "a", "an", "ya", "يا")

    private fun onlyEntity(t: String, table: Map<String, List<String>>): String? {
        var bestStart = Int.MAX_VALUE
        var bestNegLen = Int.MAX_VALUE
        var bestKey: String? = null
        var bestMatch: MatchResult? = null
        for ((key, aliases) in table) {
            for (a in aliases) {
                val m = aliasRegex(a).find(t) ?: continue
                val start = m.range.first
                val negLen = -ArabicNormalizer.normalize(a).length
                if (start < bestStart || (start == bestStart && negLen < bestNegLen)) {
                    bestStart = start
                    bestNegLen = negLen
                    bestKey = key
                    bestMatch = m
                }
            }
        }
        val m = bestMatch ?: return null
        val rest = (t.substring(0, m.range.first) + " " + t.substring(m.range.last + 1))
            .split(" ").filter { it.isNotEmpty() }
        return if (rest.all { it in BARE_FILLER }) bestKey else null
    }

    private fun rOpenApp(t: String): Pair<String, Map<String, String>>? {
        if (has(CLOSE, t)) return null
        val app = findAlias(APPS, t) ?: findAlias(dynamicApps, t)
        if (app != null && (has(OPEN_ANY, t) || t.split(" ").filter { it.isNotEmpty() }.size <= 3)) {
            return "open_app" to mapOf("app" to app)
        }
        val bare = onlyEntity(t, APPS) ?: onlyEntity(t, dynamicApps)
        if (bare != null) return "open_app" to mapOf("app" to bare)
        return null
    }

    val RULES: List<(String) -> Pair<String, Map<String, String>>?> = listOf(
        ::rWebSearch,
        ::rShutdown,
        ::rDeleteFile,
        ::rMute,
        ::rBrightness,
        ::rVolume,
        ::rCreateFile,
        ::rOpenFolder,
        ::rPlayMedia,
        ::rSendMessage,
        ::rCloseApp,
        ::rOpenApp
    )

    fun prepare(raw: String): String {
        var t = ArabicNormalizer.normalize(raw)
        t = Regex("\\bgoogle chrome\\b").replace(t, "chrome")
        t = Regex("\\bجوجل كروم\\b").replace(t, "كروم")
        t = Regex("\\b(?:او\\s*بنكا|او\\s*بن|اوبن)\\b").replace(t, "open")
        t = Regex("\\b(?:لكو\\s*ليتر|كالكو\\s*ليتر|كلكوليتر|كالكيوليتر)\\b").replace(t, "calculator")
        t = Regex("\\b(?:براوزر|البراوزر)\\b").replace(t, "browser")
        t = NOISE.replace(t, " ")
        return Regex("\\s+").replace(t, " ").trim()
    }

    fun detectLang(raw: String, hint: String? = null): String {
        val words = Regex("[A-Za-z]+|[\u0600-\u06FF]+").findAll(raw).map { it.value }.toList()
        if (words.isEmpty()) return hint ?: "en"
        val ar = words.count { it[0] in '\u0600'..'\u06FF' }
        val la = words.size - ar
        if (ar != la) return if (ar > la) "ar" else "en"
        return if (words[0][0] in '\u0600'..'\u06FF') "ar" else "en"
    }

    val NEGATED = Regex(
        "(?U)\\bما ?ت\\w+ش\\b|\\bمت\\w+ش\\b|\\bلا ?ت\\w+\\b|\\bبلاش\\b|\\bمش (?:عايز|عاوز|محتاج)\\b|" +
            "\\b(?:don ?t|do not|never|no need to)\\b"
    )

    val YES = W(
        "ايوه", "ايوا", "اه", "اكيد", "تمام", "ماشي", "موافق", "اوكي", "نعم",
        "طبعا", "نفذ", "كمل", "اوكيه", "صح", "ايوه متاكد",
        "yes", "yeah", "yep", "sure", "ok", "okay", "confirm", "go ahead"
    )

    val NO = W(
        "لا", "لاء", "الغي", "الغاء", "بلاش", "مش عايز", "مش عاوز", "متعملش", "ماتعملش", "مش دلوقتي",
        "cancel", "no", "nope", "stop", "don't", "abort", "never mind"
    )

    const val MAX_ANSWER_WORDS = 4

    fun parseYesNo(text: String?): Boolean? {
        val t = ArabicNormalizer.normalize(text ?: "")
        val toks = t.split(" ").filter { it.isNotEmpty() }
        if (toks.size > MAX_ANSWER_WORDS) return null
        val y = has(YES, t)
        val n = has(NO, t)
        return when {
            y && !n -> true
            n && !y -> false
            else -> null
        }
    }
}
