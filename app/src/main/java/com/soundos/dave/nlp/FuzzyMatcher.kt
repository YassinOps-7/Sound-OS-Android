package com.soundos.dave.nlp

/**
 * 1:1 pure Kotlin port of `intent_parser/fuzzy.py`.
 * Uses Ratcliff/Obershelp similarity (matching Python `difflib.SequenceMatcher.ratio()`).
 * Zero Android imports.
 */
object FuzzyMatcher {

    const val TOKEN_CUTOFF = 0.80
    const val SLOT_CUTOFF = 0.70
    const val SLOT_MARGIN = 0.12
    const val PAIR_CUTOFF = 0.75
    const val MIN_LEN = 4
    const val OPEN_VERB_CUTOFF = 0.60

    val STOP = setOf(
        "اللي", "الي", "ده", "دا", "دي", "ديه", "هذا", "هذه", "كل", "بتاع", "بتاعت", "بتاعه",
        "علي", "على", "في", "من", "الحالي", "الحاليه", "شغال", "قدامي", "فاتح", "مفتوح", "معايا",
        "the", "this", "that", "one", "all", "every", "current", "open"
    )

    private val EN_STOPWORDS = setOf(
        "what", "when", "where", "which", "while", "whose", "whom",
        "that", "this", "then", "than", "them", "they", "there",
        "have", "does", "done", "dont", "into", "with", "from",
        "some", "your", "here", "how", "who", "why", "tell", "good",
        "time", "just", "also", "only", "very", "much", "many", "more",
        "been", "will", "want", "make", "like", "know", "think", "look",
        "came", "come", "said", "says", "find", "show", "help", "need"
    )

    private val PHON_MAP = mapOf(
        'ص' to 'س', 'ث' to 'س', 'ذ' to 'ز', 'ظ' to 'ز',
        'ض' to 'د', 'ط' to 'ت', 'ق' to 'ك'
    )

    private val CLOSE_OPEN_MAP = mapOf(
        "افتح" to "اقفل", "افتحي" to "اقفلي", "تفتح" to "تقفل",
        "افتحلي" to "اقفلي", "افتحها" to "اقفلها",
        "open" to "close", "opening" to "closing", "openit" to "closeit"
    )

    data class VocabTables(
        val words: Set<String>,
        val aliases: Map<String, String>
    )

    @Volatile
    private var cachedTables: VocabTables? = null

    fun clearFuzzyCache() {
        cachedTables = null
    }

    fun tables(): VocabTables {
        cachedTables?.let { return it }
        val phrases = LinkedHashSet<String>()
        phrases.addAll(IntentRules.vocabSnapshot())

        val aliases = LinkedHashMap<String, String>()
        for (table in listOf(IntentRules.APPS, IntentRules.FOLDERS, IntentRules.dynamicApps)) {
            for ((key, names) in table) {
                for (a in names) {
                    val n = ArabicNormalizer.normalize(a)
                    phrases.add(n)
                    val core = core(n.replace(" ", ""))
                    if (core.length >= MIN_LEN - 1) {
                        aliases.putIfAbsent(core, key)
                    }
                }
            }
        }
        for (w in IntentRules.MEDIA) {
            phrases.add(ArabicNormalizer.normalize(w))
        }

        val words = LinkedHashSet<String>()
        for (p in phrases) {
            for (rawTok in p.split(" ")) {
                if (rawTok.isEmpty()) continue
                val tok = core(rawTok)
                if (tok.length >= 3 && tok.all { it.isLetter() }) {
                    words.add(tok)
                }
            }
        }
        return VocabTables(words, aliases).also { cachedTables = it }
    }

    private fun core(tok: String): String =
        if (tok.startsWith("ال") && tok.length > 4) tok.substring(2) else tok

    private fun phon(s: String): String {
        val sb = StringBuilder(s.length)
        for (c in s) sb.append(PHON_MAP[c] ?: c)
        return sb.toString()
    }

    /** Exact Ratcliff/Obershelp ratio matching Python `difflib.SequenceMatcher(None, a, b).ratio()`. */
    fun sequenceRatio(a: String, b: String): Double {
        if (a.isEmpty() && b.isEmpty()) return 1.0
        if (a.isEmpty() || b.isEmpty()) return 0.0
        val matches = countMatches(a, 0, a.length, b, 0, b.length)
        return (2.0 * matches) / (a.length + b.length)
    }

    private fun countMatches(a: String, alo: Int, ahi: Int, b: String, blo: Int, bhi: Int): Int {
        var bestI = alo
        var bestJ = blo
        var bestSize = 0
        val j2len = HashMap<Int, Int>()
        for (i in alo until ahi) {
            val newJ2len = HashMap<Int, Int>()
            for (j in blo until bhi) {
                if (a[i] == b[j]) {
                    val k = (j2len[j - 1] ?: 0) + 1
                    newJ2len[j] = k
                    if (k > bestSize) {
                        bestI = i - k + 1
                        bestJ = j - k + 1
                        bestSize = k
                    }
                }
            }
            j2len.clear()
            j2len.putAll(newJ2len)
        }
        if (bestSize == 0) return 0
        var total = bestSize
        if (alo < bestI && blo < bestJ) {
            total += countMatches(a, alo, bestI, b, blo, bestJ)
        }
        if (bestI + bestSize < ahi && bestJ + bestSize < bhi) {
            total += countMatches(a, bestI + bestSize, ahi, b, bestJ + bestSize, bhi)
        }
        return total
    }

    fun sim(a: String, b: String): Double {
        var r = sequenceRatio(a, b)
        val pa = phon(a)
        val pb = phon(b)
        if (pa != a || pb != b) {
            r = maxOf(r, sequenceRatio(pa, pb))
        }
        return r
    }

    private fun known(tok: String, words: Set<String>): Boolean =
        tok in words || core(tok) in words

    fun repairToken(tok: String, words: Set<String> = tables().words): String {
        if (tok.length < MIN_LEN || known(tok, words) || !tok.all { it.isLetter() }) {
            return tok
        }
        if (tok.lowercase() in EN_STOPWORDS) {
            return tok
        }
        CLOSE_OPEN_MAP[tok]?.let { mapped ->
            if (mapped in words || core(mapped) in words) return mapped
        }
        val tokCore = core(tok)
        var best: String? = null
        var bestR = TOKEN_CUTOFF
        val near = words.filter { kotlin.math.abs(it.length - tokCore.length) <= 2 }.sorted()
        for (w in near) {
            val r = sim(tokCore, w)
            if (r > bestR) {
                best = w
                bestR = r
            }
        }
        return best ?: tok
    }

    fun repairTokens(toks: List<String>): List<String> {
        val words = tables().words
        return toks.map { repairToken(it, words) }
    }

    private data class AliasHit(
        val key: String,
        val alias: String,
        val score: Double,
        val margin: Double
    )

    private fun bestAlias(spanCore: String, aliases: Map<String, String>): AliasHit? {
        val scored = HashMap<String, Pair<Double, String>>()
        for ((alias, key) in aliases) {
            if (kotlin.math.abs(alias.length - spanCore.length) > 3) continue
            val r = sim(spanCore, alias)
            val prev = scored[key]?.first ?: 0.0
            if (r > prev) {
                scored[key] = r to alias
            }
        }
        if (scored.isEmpty()) return null
        val ranked = scored.entries.sortedByDescending { it.value.first }
        val (key, top) = ranked[0]
        val second = if (ranked.size > 1) ranked[1].value.first else 0.0
        return AliasHit(key, top.second, top.first, top.first - second)
    }

    fun repairSlot(toks: List<String>): List<String> {
        val (words, aliases) = tables()
        val text = toks.joinToString(" ")
        if (!(IntentRules.has(IntentRules.OPEN_ANY, text) || IntentRules.has(IntentRules.CLOSE, text))) {
            return emptyList()
        }
        val out = ArrayList<String>()
        for (i in toks.indices) {
            for (n in listOf(1, 2)) {
                if (i + n > toks.size) continue
                val span = toks.subList(i, i + n)
                if (n == 2 && span.all { it.all { c -> c.isLetter() } }) {
                    val glued = span.joinToString("")
                    if (core(glued) in aliases) {
                        out.add((toks.subList(0, i) + listOf(glued) + toks.subList(i + n, toks.size)).joinToString(" "))
                        continue
                    }
                }
                if (span.any { it.length < 3 || it in STOP || known(it, words) || !it.all { c -> c.isLetter() } }) {
                    continue
                }
                val joined = if (n == 2) core(span.joinToString("")) else core(span[0])
                val hit = bestAlias(joined, aliases)
                val cutoff = if (n == 2) PAIR_CUTOFF else SLOT_CUTOFF
                if (hit != null && hit.score >= cutoff && hit.margin >= SLOT_MARGIN) {
                    out.add((toks.subList(0, i) + listOf(hit.alias) + toks.subList(i + n, toks.size)).joinToString(" "))
                }
            }
        }
        return out
    }

    fun variants(t: String): List<String> {
        val toks = t.split(" ").filter { it.isNotEmpty() }
        if (toks.isEmpty()) return emptyList()
        val seen = HashSet<String>().apply { add(t) }
        val out = ArrayList<String>()
        val repaired = repairTokens(toks)
        val candidates = ArrayList<String>()
        candidates.add(repaired.joinToString(" "))
        candidates.addAll(repairSlot(repaired))
        candidates.addAll(repairSlot(toks))
        for (alt in candidates) {
            if (seen.add(alt)) out.add(alt)
        }
        return out
    }

    fun repairOpenVerb(t: String): String? {
        val toks = t.split(" ").filter { it.isNotEmpty() }
        if (toks.size < 2 || IntentRules.has(IntentRules.OPEN_ANY, t) || IntentRules.has(IntentRules.CLOSE, t)) {
            return null
        }
        val first = toks[0]
        if (first.length < 3 || !first.all { it.code < 128 && it.isLetter() } || first in STOP) {
            return null
        }
        val best = maxOf(sim(first, "open"), sim(first, "opening"))
        if (best < OPEN_VERB_CUTOFF) return null
        return (listOf("open") + toks.drop(1)).joinToString(" ")
    }
}
