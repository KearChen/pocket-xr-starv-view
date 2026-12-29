package com.hayeco.flipspaces.core.spatial

import java.util.Locale

/**
 * Unreleased (spatial keyboard Chinese input): the pinyin lookup the keyboard asks for candidates. The app loads a
 * bundled dictionary from its assets ([com.hayeco.flipspaces.spatial.AssetPinyinLexicon]); tests pass a tiny one.
 */
fun interface PinyinLexicon {
    /** Chinese candidates for [pinyin] (lower-case letters only, as typed), best first, at most [limit]. */
    fun candidates(pinyin: String, limit: Int): List<String>

    /** A candidate was committed to the text field; lets the lexicon learn the user's word frequency. */
    fun chosen(word: String) {}

    companion object {
        const val MAX_CANDIDATES = 36
        const val PAGE_SIZE = 9
    }
}

/** Optional user/settings hooks for [SimplePinyinLexicon]. */
class PinyinLexiconHooks(
    val boost: (String) -> Int = { 0 },
    val onChosen: (String) -> Unit = {},
    /** Initials shorthand (`nh` -> 你好, `zg` -> 中国). */
    val abbreviations: () -> Boolean = { true },
    /** Common fuzzy pinyin (zh/z, ch/c, sh/s, in/ing, en/eng, an/ang, n/l). */
    val fuzzy: () -> Boolean = { true },
)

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
    private val boost: (String) -> Int = { 0 },
    private val onChosen: (String) -> Unit = {},
    private val abbreviations: () -> Boolean = { true },
    private val fuzzy: () -> Boolean = { true },
) : PinyinLexicon {
    /** Small in-memory maps (tests, callers with a handful of phrases). */
    constructor(chars: Map<String, String>, phrases: Map<String, List<String>>) :
        this(chars, MapPinyinPhraseIndex(phrases))

    constructor(chars: Map<String, String>, phrases: PinyinPhraseIndex, hooks: PinyinLexiconHooks) :
        this(chars, phrases, hooks.boost, hooks.onChosen, hooks.abbreviations, hooks.fuzzy)

    private val chars: Map<String, String> = chars

    override fun chosen(word: String) {
        if (word.isEmpty()) return
        // Only learn Chinese words, not punctuation or raw pinyin.
        if (word.any { it.code !in 0x3400..0x9FFF && it.code !in 0x20000..0x2FA1F }) return
        onChosen(word)
    }

    private data class Ranked(val word: String, val priority: Int, val order: Int)

    override fun candidates(pinyin: String, limit: Int): List<String> {
        val s = pinyin.lowercase(Locale.ROOT).filter { it in 'a'..'z' }.take(MAX_LETTERS)
        if (s.isEmpty() || limit <= 0) return emptyList()
        val pool = maxOf(limit, PinyinLexicon.MAX_CANDIDATES)
        val ranked = LinkedHashMap<String, Ranked>()

        fun add(words: List<String>, base: Int) {
            words.forEachIndexed { i, word ->
                val p = base - i * 10
                val old = ranked[word]
                if (old == null || p > old.priority) {
                    ranked[word] = Ranked(word, p, ranked.size)
                }
            }
        }

        add(lookup(s, pool), 100_000)
        if (fuzzy()) {
            // Fuzzy matches sit just under the exact top candidates (interleaved by rank, not dumped after the
            // whole exact list), so a spelling like zongguo still shows 中国 within the first pages.
            for ((vi, variant) in fuzzyVariants(s).withIndex()) {
                add(lookup(variant, pool), 99_900 - vi * 150)
            }
        }

        val sorted = ranked.values.sortedWith(
            compareByDescending<Ranked> { it.priority + boost(it.word) }.thenBy { it.order }
        )
        return sorted.asSequence().map { it.word }.take(limit).toList()
    }

    /** All lookup strategies for one exact spelling (no fuzzy expansion). */
    private fun lookup(s: String, limit: Int): List<String> {
        val out = LinkedHashSet<String>()

        // 1. The whole buffer is a known word (nihao -> 你好, shijian -> 时间, 实践, 事件).
        phrases.exact(s)?.let { words -> addWhileRoom(out, words, limit) }

        // 2. The whole buffer is one syllable (ni -> 你, 呢, 泥...).
        if (s.length <= MAX_SYLLABLE) addChars(out, s, limit)

        // 3. A partial word: nih -> 你好; zhongg -> 中国. Shorter keys first, since they are the likelier word.
        addPrefixWords(out, s, limit)

        // 4. Pinyin initials: nh -> 你好, zg -> 中国, wsm -> 为什么.
        if (abbreviations() && s.length in 2..12) {
            for (word in phrases.abbreviation(s, limit)) {
                if (out.size >= limit) break
                out.add(word)
            }
        }

        // 5. Split into syllables, preferring whole dictionary words where possible:
        //    woaibeijing -> wo + ai + beijing -> 我爱北京; nihao -> ni + hao -> 你好, 你号, ...
        for (text in compose(s, limit)) if (out.size < limit) out.add(text)

        return out.toList()
    }

    private fun addWhileRoom(out: MutableSet<String>, words: List<String>, limit: Int) {
        for (word in words) {
            if (out.size >= limit) return
            out.add(word)
        }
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
     * extends the best paths before it. Dictionary words are scored by their stored rime-ice frequency weights, with
     * smaller tie-breakers for syllable count and rank. Returns distinct candidate strings, best first.
     */
    private fun compose(s: String, limit: Int): List<String> {
        val n = s.length
        if (n < 2) return emptyList()
        val states = Array(n + 1) { mutableListOf<Path>() }
        states[0].add(Path("", 0))
        val topPerState = maxOf(limit * 2, 24)
        for (i in 0 until n) {
            val from = states[i]
            if (from.isEmpty()) continue
            for (j in i + 1..minOf(n, i + MAX_KEY_LETTERS)) {
                val key = s.substring(i, j)
                // Whole-word options use the stored dictionary score; a longer common word beats spelling it out.
                val scored = phrases.exactScored(key, 3)
                for ((rank, sw) in scored.withIndex()) {
                    val score = sw.score + PHRASE_BONUS + key.length * 3 - rank * 8
                    extend(from, states[j], sw.word, score, topPerState)
                }
                if (key.length <= MAX_SYLLABLE) {
                    val list = chars[key]
                    if (list != null) {
                        val take = minOf(list.length, 4)
                        for (rank in 0 until take) {
                            val score = CHAR_BASE - rank * 6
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

    /** Common fuzzy-pinyin alternatives for the whole buffer, e.g. zongguo -> zhongguo, si -> shi. */
    private fun fuzzyVariants(s: String, max: Int = MAX_FUZZY_VARIANTS): List<String> {
        val out = LinkedHashSet<String>()
        val queue = ArrayDeque<String>()
        queue.add(s)
        out.add(s)
        val pairs = listOf(
            "zh" to "z", "z" to "zh", "ch" to "c", "c" to "ch", "sh" to "s", "s" to "sh",
            "ing" to "in", "in" to "ing", "eng" to "en", "en" to "eng", "ang" to "an", "an" to "ang",
            "n" to "l", "l" to "n",
        )
        while (queue.isNotEmpty() && out.size <= max) {
            val cur = queue.removeFirst()
            for ((from, to) in pairs) {
                var at = cur.indexOf(from)
                while (at >= 0 && out.size <= max) {
                    if (from.length == 1 && (from == "n" || from == "l")) {
                        // Only at a syllable start: start of buffer or a vowel before and a vowel after.
                        val prev = cur.getOrNull(at - 1)
                        val next = cur.getOrNull(at + 1)
                        val vowel = { c: Char -> c in "aeiou" }
                        if (!(at == 0 || (prev != null && vowel(prev) && next != null && vowel(next)))) {
                            at = cur.indexOf(from, at + 1)
                            continue
                        }
                    }
                    val next = cur.substring(0, at) + to + cur.substring(at + from.length)
                    if (next.length <= MAX_LETTERS && out.add(next)) queue.add(next)
                    at = cur.indexOf(from, at + 1)
                }
            }
        }
        return out.filter { it != s }.take(max)
    }

    companion object {
        const val MAX_LETTERS = 24
        const val MAX_SYLLABLE = 6
        const val MAX_KEY_LETTERS = 24
        const val MAX_FUZZY_VARIANTS = 4
        private const val PHRASE_BONUS = 30
        private const val CHAR_BASE = 55
        private const val MAX_PREFIX_WORDS = 4
    }
}