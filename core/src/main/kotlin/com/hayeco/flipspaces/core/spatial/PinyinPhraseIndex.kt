package com.hayeco.flipspaces.core.spatial

/** A dictionary word with its stored frequency weight (8 * log2(weight), 0..255). */
data class ScoredWord(val word: String, val score: Int)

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

    /**
     * Whole-word completions by pinyin initials (`nh` -> 你好, `zg` -> 中国, `wsm` -> 为什么), best first.
     * Indexes that do not have a separate abbreviation table return an empty list.
     */
    fun abbreviation(key: String, limit: Int): List<String> = emptyList()

    /**
     * Whole words for [key] together with their stored frequency weights. The default implementation gives a
     * descending synthetic weight for indexes that only keep ordered words.
     */
    fun exactScored(key: String, limit: Int): List<ScoredWord> =
        exact(key)?.take(limit)?.mapIndexed { rank, word -> ScoredWord(word, 200 - rank * 8) }.orEmpty()
}

/** In-memory phrase index used by tests and other small callers. */
internal class MapPinyinPhraseIndex(
    private val phrases: Map<String, List<String>>,
    private val abbreviations: Map<String, List<String>> = emptyMap(),
) : PinyinPhraseIndex {
    private val keys: Array<String> = phrases.keys.sorted().toTypedArray()

    override fun exact(key: String): List<String>? = phrases[key]

    override fun abbreviation(key: String, limit: Int): List<String> =
        abbreviations[key]?.take(limit) ?: emptyList()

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