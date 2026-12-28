package com.hayeco.flipspaces.core.spatial

import java.util.Locale

/**
 * Unreleased (spatial keyboard Chinese input): the pinyin lookup the keyboard asks for candidates. The app loads a
 * bundled dictionary from its assets ([com.hayeco.flipspaces.spatial.AssetPinyinLexicon]); tests pass a tiny one.
 */
fun interface PinyinLexicon {
    /** Chinese candidates for [pinyin] (lower-case letters only, as typed), best first, at most [limit]. */
    fun candidates(pinyin: String, limit: Int): List<String>

    companion object {
        const val MAX_CANDIDATES = 8
    }
}

/**
 * A small offline pinyin decoder: exact phrases, single characters and syllable-by-syllable composition.
 *
 * [chars] maps a tone-less syllable (`ni`) to its characters in frequency order (`你呢泥...`). [phrases] maps a
 * tone-less, concatenated pinyin key (`nihao`) to whole words in frequency order (`你好,...`). Input is lower-case
 * `a`-`z` (`v` stands for `ü`); no tones, no apostrophes needed.
 */
class SimplePinyinLexicon(
    chars: Map<String, String>,
    private val phrases: PinyinPhraseIndex,
) : PinyinLexicon {
    /** Small in-memory maps (tests, callers with a handful of phrases). */
    constructor(chars: Map<String, String>, phrases: Map<String, List<String>>) :
        this(chars, MapPinyinPhraseIndex(phrases))

    private val chars: Map<String, String> = chars

    override fun candidates(pinyin: String, limit: Int): List<String> {
        val s = pinyin.lowercase(Locale.ROOT).filter { it in 'a'..'z' }.take(MAX_LETTERS)
        if (s.isEmpty() || limit <= 0) return emptyList()
        val out = LinkedHashSet<String>()

        // 1. The whole buffer is a known word (nihao -> 你好, shijian -> 时间, 实践, 事件).
        phrases.exact(s)?.let { words -> for (w in words) if (out.size < limit) out.add(w) }

        // 2. The whole buffer is one syllable (ni -> 你, 呢, 泥...).
        if (s.length <= MAX_SYLLABLE) addChars(out, s, limit)

        // 3. A partial word: nih -> 你好; zhongg -> 中国. Shorter keys first, since they are the likelier word.
        addPrefixWords(out, s, limit)

        // 4. Split into syllables, preferring whole dictionary words where possible:
        //    woaibeijing -> wo + ai + beijing -> 我爱北京; nihao -> ni + hao -> 你好, 你号, ...
        for (text in compose(s, limit)) if (out.size < limit) out.add(text)

        return out.toList()
    }

    private fun addChars(out: MutableSet<String>, syllable: String, limit: Int) {
        val list = chars[syllable] ?: return
        for (ch in list) {
            if (out.size >= limit) return
            out.add(ch.toString())
        }
    }

    private fun addPrefixWords(out: MutableSet<String>, prefix: String, limit: Int) {
        val remaining = minOf(MAX_PREFIX_WORDS, limit - out.size)
        if (remaining <= 0) return
        for (word in phrases.prefix(prefix, remaining)) {
            if (out.size >= limit) return
            out.add(word)
        }
    }

    private class Path(val text: String, val score: Int)

    /**
     * Top-K paths across [s]: at each position, every substring that is a dictionary phrase or a single syllable
     * extends the best paths before it. Words score far above single characters, so `beijing` wins over `bei` + `jing`
     * and fewer syllables make a cleaner candidate. Returns distinct candidate strings, best first.
     */
    private fun compose(s: String, limit: Int): List<String> {
        val n = s.length
        if (n < 2) return emptyList()
        val states = Array(n + 1) { mutableListOf<Path>() }
        states[0].add(Path("", 0))
        val topPerState = maxOf(limit * 2, 16)
        for (i in 0 until n) {
            val from = states[i]
            if (from.isEmpty()) continue
            for (j in i + 1..minOf(n, i + MAX_KEY_LETTERS)) {
                val key = s.substring(i, j)
                // Whole-word options win over spelling it out syllable by syllable.
                phrases.exact(key)?.let { words ->
                    val take = minOf(words.size, 3)
                    for (rank in 0 until take) {
                        val score = PHRASE_WEIGHT * key.length + (100 - rank * 7)
                        extend(from, states[j], words[rank], score, topPerState)
                    }
                }
                if (key.length <= MAX_SYLLABLE) {
                    val list = chars[key]
                    if (list != null) {
                        val take = minOf(list.length, 4)
                        for (rank in 0 until take) {
                            val score = CHAR_WEIGHT * key.length + (100 - rank * 7)
                            extend(from, states[j], list[rank].toString(), score, topPerState)
                        }
                    }
                }
            }
        }
        val end = states[n]
        if (end.isEmpty()) return emptyList()
        return end.sortedWith(compareByDescending<Path> { it.score }.thenBy { it.text }).map { it.text }.distinct().take(limit)
    }

    private fun extend(from: List<Path>, to: MutableList<Path>, piece: String, addScore: Int, cap: Int) {
        // Only the best few complete candidates per position are kept; two syllables never need more.
        for (p in from) {
            val text = p.text + piece
            val score = p.score + addScore
            var merged = false
            for (k in to.indices) {
                if (to[k].text == text) {
                    if (score > to[k].score) to[k] = Path(text, score)
                    merged = true
                    break
                }
            }
            if (!merged) to.add(Path(text, score))
        }
        if (to.size > cap * 2) {
            to.sortWith(compareByDescending<Path> { it.score }.thenBy { it.text })
            while (to.size > cap) to.removeAt(to.size - 1)
        }
    }

    companion object {
        const val MAX_LETTERS = 24
        const val MAX_SYLLABLE = 6
        const val MAX_KEY_LETTERS = 24
        private const val PHRASE_WEIGHT = 1000
        private const val CHAR_WEIGHT = 100
        private const val MAX_PREFIX_WORDS = 4
    }
}