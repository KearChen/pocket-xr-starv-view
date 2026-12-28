package com.hayeco.flipspaces.core.spatial

/**
 * Whole-word phrase lookup used by [SimplePinyinLexicon]. Keys are lower-case, tone-less pinyin with vowels only
 * (`a`-`z`, `v` for `ü`). The app uses [BinaryPinyinPhraseIndex] over the bundled assets; tests can use a small map.
 */
interface PinyinPhraseIndex {
    /** Whole words whose concatenated pinyin is exactly [key], best first, or null when the key is absent. */
    fun exact(key: String): List<String>?

    /**
     * Whole-word completions whose key starts with [prefix] and is longer than [prefix], best first, at most [limit]
     * distinct words. Used while the user is still typing (`weix` -> 微信, `zhongg` -> 中国).
     */
    fun prefix(prefix: String, limit: Int): List<String>
}

/** In-memory phrase index used by tests and other small callers. */
internal class MapPinyinPhraseIndex(private val phrases: Map<String, List<String>>) : PinyinPhraseIndex {
    private val keys: Array<String> = phrases.keys.sorted().toTypedArray()

    override fun exact(key: String): List<String>? = phrases[key]

    override fun prefix(prefix: String, limit: Int): List<String> {
        if (prefix.isEmpty() || limit <= 0) return emptyList()
        var i = lowerBound(prefix)
        var scanned = 0
        val out = ArrayList<String>(minOf(limit, 8))
        val seen = HashSet<String>()
        while (i < keys.size && scanned < MAX_PREFIX_SCAN) {
            val key = keys[i++]
            if (!key.startsWith(prefix)) break
            scanned++
            if (key.length == prefix.length) continue // already handled by exact()
            val words = phrases[key] ?: continue
            for (word in words) {
                if (seen.add(word)) {
                    out.add(word)
                    if (out.size >= limit) return out
                }
            }
        }
        return out
    }

    private fun lowerBound(prefix: String): Int {
        var lo = 0
        var hi = keys.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (keys[mid] < prefix) lo = mid + 1 else hi = mid
        }
        return lo
    }

    private companion object {
        const val MAX_PREFIX_SCAN = 160
    }
}