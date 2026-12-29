package com.hayeco.flipspaces.spatial

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.hayeco.flipspaces.core.spatial.BinaryPinyinPhraseIndex
import com.hayeco.flipspaces.core.spatial.PinyinLexicon
import com.hayeco.flipspaces.core.spatial.SimplePinyinLexicon

/**
 * Unreleased (spatial keyboard Chinese input): the bundled offline pinyin dictionary, loaded once in the background
 * when the Space first needs it. The files are built by tools/pinyin/build_pinyin_lexicon.py from rime-ice.
 */
object PinyinLexicons {
    private const val TAG = "FlipSpaces/Pinyin"
    private const val CHARS_ASSET = "pinyin/chars.tsv"
    private const val PHRASES_ASSET = "pinyin/phrases.bin"
    private const val PREFIX_ASSET = "pinyin/prefix.bin"
    private const val ABBR_ASSET = "pinyin/abbr.bin"

    @Volatile private var loaded: PinyinLexicon? = null
    @Volatile private var loading = false
    private val pending = ArrayList<(PinyinLexicon) -> Unit>()
    private val main = Handler(Looper.getMainLooper())

    /** The lexicon if it is already loaded, else null; the keyboard opens with pinyin composition until it arrives. */
    fun cached(): PinyinLexicon? = loaded

    /** Calls [then] on the main thread once the dictionary is parsed (right away when it already is). */
    fun ensureLoaded(context: Context, then: (PinyinLexicon) -> Unit = {}) {
        loaded?.let { then(it); return }
        synchronized(this) {
            loaded?.let { main.post { then(it) }; return }
            pending += then
            if (loading) return
            loading = true
        }
        val app = context.applicationContext
        Thread({
            val t0 = SystemClock.uptimeMillis()
            val lex = runCatching { load(app) }.fold(onSuccess = { it }, onFailure = {
                android.util.Log.w(TAG, "pinyin lexicon could not be read: ${it.javaClass.simpleName}: ${it.message}")
                null
            })
            main.post {
                synchronized(this) {
                    loading = false
                    if (lex != null) loaded = lex
                    val callbacks = pending.toList()
                    pending.clear()
                    if (lex != null) callbacks.forEach { it(lex) }
                }
            }
        }, "pinyin-lexicon").start()
    }

    /** Loads the dictionary on the calling thread (used by the Robolectric tests as well as the background load). */
    internal fun loadNow(context: Context): PinyinLexicon = load(context.applicationContext)

    private fun load(context: Context): PinyinLexicon {
        val start = SystemClock.uptimeMillis()
        val chars = HashMap<String, String>(512)
        context.assets.open(CHARS_ASSET).bufferedReader(Charsets.UTF_8).useLines { lines ->
            for (line in lines) {
                if (line.isEmpty() || line.startsWith("#")) continue
                val tab = line.indexOf('\t')
                if (tab <= 0 || tab >= line.length - 1) continue
                chars[line.substring(0, tab)] = line.substring(tab + 1)
            }
        }
        val phraseBytes = context.assets.open(PHRASES_ASSET).use { it.readBytes() }
        val prefixBytes = context.assets.open(PREFIX_ASSET).use { it.readBytes() }
        val abbrBytes = runCatching { context.assets.open(ABBR_ASSET).use { it.readBytes() } }.getOrNull()
        val phrases = BinaryPinyinPhraseIndex(phraseBytes, prefixBytes, abbrBytes)
        val store = SpaceStore(context)
        val user = PinyinUserStore.get(context)
        val ms = SystemClock.uptimeMillis() - start
        android.util.Log.i(
            TAG,
            "pinyin lexicon loaded: ${chars.size} syllables, ${phrases.keyCount} pinyin keys, " +
                "abbr=${abbrBytes?.size ?: 0}B, $ms ms",
        )
        return SimplePinyinLexicon(
            chars = chars,
            phrases = phrases,
            boost = user::boost,
            onChosen = user::chosen,
            abbreviations = { store.spatialKeyboardAbbreviations },
            fuzzy = { store.spatialKeyboardFuzzy },
        )
    }
}