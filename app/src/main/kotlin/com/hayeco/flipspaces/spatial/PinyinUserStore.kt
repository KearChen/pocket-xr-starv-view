package com.hayeco.flipspaces.spatial

import android.content.Context
import android.content.SharedPreferences
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.min

/**
 * User pinyin dictionary learning: counts the words the user picks from the candidate strip and boosts them in
 * later candidate lists. Stored in SharedPreferences so the frequency survives restarts.
 */
class PinyinUserStore private constructor(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val counts = ConcurrentHashMap<String, Int>()

    init {
        for ((key, value) in prefs.all) {
            if (key.startsWith(PREFIX) && value is Int && value > 0) {
                counts[key.substring(PREFIX.length)] = value
            }
        }
    }

    /** How much a saved word is promoted: 18 per selection, capped so ordinary dictionary order still matters. */
    fun boost(word: String): Int = min(MAX_BOOST, (counts[word] ?: 0) * 18)

    /** Records a committed Chinese word. */
    fun chosen(word: String) {
        val key = word.trim()
        if (key.isEmpty() || key.length > 8) return
        if (key.any { it.code !in 0x3400..0x9FFF && it.code !in 0x20000..0x2FA1F }) return
        val next = (counts[key] ?: 0) + 1
        counts[key] = next
        prefs.edit().putInt(PREFIX + key, next).apply()
        if (counts.size > MAX_WORDS) trim()
    }

    /** Forget leftovers when the table grows too large; lowest counts go first. */
    private fun trim() {
        val keep = counts.entries.sortedWith(
            compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key }
        ).take(MAX_WORDS)
        counts.clear()
        val editor = prefs.edit().clear()
        for ((word, count) in keep) {
            counts[word] = count
            editor.putInt(PREFIX + word, count)
        }
        editor.apply()
    }

    companion object {
        private const val PREFS_NAME = "pinyin_user_lexicon"
        private const val PREFIX = "w:"
        private const val MAX_BOOST = 180
        private const val MAX_WORDS = 600

        @Volatile private var instance: PinyinUserStore? = null

        fun get(context: Context): PinyinUserStore =
            instance ?: synchronized(this) {
                instance ?: PinyinUserStore(context).also { instance = it }
            }
    }
}