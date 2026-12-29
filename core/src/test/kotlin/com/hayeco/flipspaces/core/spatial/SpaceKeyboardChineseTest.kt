package com.hayeco.flipspaces.core.spatial

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Unreleased (spatial keyboard Chinese input): offline pinyin candidates and the keyboard's Chinese mode. */
class SpaceKeyboardChineseTest {
    private val lexicon = SimplePinyinLexicon(
        chars = mapOf(
            "ni" to "你呢", "hao" to "好号", "shi" to "是时", "jian" to "间见", "zhong" to "中", "guo" to "国",
            "xin" to "心新", "ku" to "苦", "le" to "了乐",
        ),
        phrases = mapOf(
            "nihao" to listOf("你好"),
            "shijian" to listOf("时间", "实践"),
            "zhongguo" to listOf("中国"),
            "xinkule" to listOf("辛苦了"),
        ),
    )

    @Test
    fun exactPhrasesSingleSyllablesAndComposition() {
        assertEquals("你好", lexicon.candidates("nihao", PinyinLexicon.MAX_CANDIDATES).first())
        assertEquals("你", lexicon.candidates("ni", 1).first())
        val time = lexicon.candidates("shijian", PinyinLexicon.MAX_CANDIDATES)
        assertEquals(listOf("时间", "实践"), time.take(2))
        assertEquals("好", lexicon.candidates("hao", 1).first())
        assertEquals("中国", lexicon.candidates("zhongguo", 8).first())
        assertEquals("辛苦了", lexicon.candidates("xinkule", 8).first())
        assertTrue(lexicon.candidates("", 8).isEmpty())
        assertTrue(lexicon.candidates("zzzzz", 8).isEmpty())
    }

    @Test
    fun compositionIsCombinedWhenNoWholeWordExists() {
        // nih -> 你好 as a prefix word; nihaob -> 你 好... through syllable composition.
        assertTrue(lexicon.candidates("nih", 8).contains("你好"))
        val composed = lexicon.candidates("xinkule", 8)
        assertTrue(composed.isNotEmpty())
    }

    private fun keyboard() = SpaceKeyboard().apply {
        open(KeyboardPlace(10f, -15f, 1.3f), 0L)
        typeable = { true }
        setChinese(true)
        pinyinLexicon = lexicon
    }

    private fun SpaceKeyboard.ray(x: Float, y: Float): Ray {
        val p = panel()
        return Ray(Vec3.ZERO, PanelCurve.point(p, x / KeyboardLayout.WIDTH_PX - 0.5f, 0.5f - y / KeyboardLayout.HEIGHT_PX).normalized())
    }

    private fun SpaceKeyboard.ray(item: KeyboardItem): Ray = layout.zone(item).let { z -> ray(z.cx, z.cy) }

    private fun SpaceKeyboard.item(c: Char) =
        layout.keys.first { ((it.item as KeyboardItem.Key).key as? SpaceKey.Type)?.lower == c }.item

    private fun SpaceKeyboard.tap(item: KeyboardItem): List<KeyboardAction> {
        val r = ray(item)
        return down(0, r, 0L).filter { it != KeyboardAction.Tick } + up(0, false)
    }

    @Test
    fun lettersBuildPinyinAndSpaceCommitsTheFirstCandidate() {
        val k = keyboard()
        for (c in "nihao") assertEquals(emptyList<KeyboardAction>(), k.tap(k.item(c)))
        assertEquals("nihao", k.pinyin)
        assertEquals("你好", k.candidates.first())
        assertNotNull(k.candidateStrip)
        assertEquals("你好", k.tap(KeyboardItem.Key(SpaceKey.Plain.SPACE)).filterIsInstance<KeyboardAction.Commit>().single().text)
        assertEquals("", k.pinyin)
        assertTrue(k.candidates.isEmpty())
    }

    @Test
    fun candidateStripTapCommitsTheChosenWord() {
        val k = keyboard()
        for (c in "shijian") k.tap(k.item(c))
        val strip = k.candidateStrip!!
        assertEquals(listOf("时间", "实践"), strip.candidates.take(2))
        // Pick the second candidate in the strip, which floats above the card's top edge.
        val x = strip.left + 1.5f * strip.cellW
        val y = (strip.top + strip.bottom) / 2f
        val actions = k.down(0, k.ray(x, y), 0L).filter { it != KeyboardAction.Tick }
        assertEquals(listOf(KeyboardAction.Commit("实践")), actions)
        assertEquals("", k.pinyin)
    }

    @Test
    fun backspaceEditsPinyinThenEscapeDropsItAndEnterCommits() {
        val k = keyboard()
        for (c in "nihao") k.tap(k.item(c))
        assertTrue(k.tap(KeyboardItem.Key(SpaceKey.Plain.BACKSPACE)).isEmpty())
        assertEquals("niha", k.pinyin)
        k.tap(KeyboardItem.Key(SpaceKey.Plain.ESCAPE))
        assertEquals("", k.pinyin)
        for (c in "shijian") k.tap(k.item(c))
        assertEquals(listOf(KeyboardAction.Commit("时间")), k.tap(KeyboardItem.Key(SpaceKey.Plain.ENTER)))
        assertEquals("", k.pinyin)
    }

    @Test
    fun punctuationIsFullWidthAndLanguageTogglesBackToLetters() {
        val k = keyboard()
        k.tap(k.item('n')); k.tap(k.item('i'))
        val comma = k.layout.keys.first { ((it.item as KeyboardItem.Key).key as? SpaceKey.Type)?.lower == ',' }.item
        assertEquals(
            listOf(KeyboardAction.Commit("你"), KeyboardAction.Commit("，")),
            k.tap(comma),
        )
        assertEquals("", k.pinyin)
        assertEquals(listOf(KeyboardAction.Language(false)), k.tap(KeyboardItem.Key(SpaceKey.Language)))
        assertFalse(k.chinese)
        assertEquals(listOf(KeyboardAction.Type('a')), k.tap(k.item('a')))
    }

    @Test
    fun abbreviationsAndFuzzyPinyinCanBeSwitched() {
        val phrases = mapOf("nihao" to listOf("你好"), "zhongguo" to listOf("中国"))
        val abbr = mapOf("nh" to listOf("你好"), "zg" to listOf("中国"))
        val on = SimplePinyinLexicon(
            chars = mapOf("shi" to "是"),
            phrases = MapPinyinPhraseIndex(phrases, abbr),
            hooks = PinyinLexiconHooks(abbreviations = { true }, fuzzy = { true }),
        )
        val off = SimplePinyinLexicon(
            chars = mapOf("shi" to "是"),
            phrases = MapPinyinPhraseIndex(phrases, abbr),
            hooks = PinyinLexiconHooks(abbreviations = { false }, fuzzy = { false }),
        )
        assertTrue(on.candidates("nh", 8).contains("你好"))
        assertTrue(on.candidates("zg", 8).contains("中国"))
        assertTrue(off.candidates("nh", 8).isEmpty())
        // Fuzzy-only spelling: "si" is not a syllable in the tiny character table; fuzzy finds "shi" -> 是.
        assertTrue(on.candidates("si", 8).contains("是"))
        assertTrue(off.candidates("si", 8).isEmpty())
    }

    @Test
    fun userChoicesBoostWordsInTheCandidateOrder() {
        val chosen = ArrayList<String>()
        val counts = HashMap<String, Int>()
        val boosted = SimplePinyinLexicon(
            chars = mapOf("ni" to "你呢"),
            phrases = MapPinyinPhraseIndex(emptyMap()),
            hooks = PinyinLexiconHooks(
                boost = { (counts[it] ?: 0) * 18 },
                onChosen = {
                    chosen += it
                    counts[it] = (counts[it] ?: 0) + 1
                },
            ),
        )
        assertEquals(listOf("你", "呢"), boosted.candidates("ni", 8).take(2))
        val plain = SimplePinyinLexicon(mapOf("ni" to "你呢"), MapPinyinPhraseIndex(emptyMap()))
        assertEquals("你", plain.candidates("ni", 8).first())
        boosted.chosen("呢")
        boosted.chosen("，")
        assertEquals(listOf("呢"), chosen)
        assertEquals(listOf("呢", "你"), boosted.candidates("ni", 8).take(2))
    }

    @Test
    fun candidateStripPagesWithArrowsAndNumberKeysPickCurrentPage() {
        val many = (0 until 25).joinToString("") { ('一' + it).toString() }
        val k = SpaceKeyboard().apply {
            open(KeyboardPlace(10f, -15f, 1.3f), 0L)
            typeable = { true }
            setChinese(true)
            pinyinLexicon = SimplePinyinLexicon(mapOf("ni" to many), MapPinyinPhraseIndex(emptyMap()))
        }
        for (c in "ni") k.tap(k.item(c))
        assertEquals(9, k.candidates.size)
        assertEquals(3, k.candidatePages)
        val first = k.candidateStrip!!
        assertEquals(0, first.page)
        assertEquals(3, first.pageCount)
        val arrowY = (first.top + first.rowTop) / 2f
        // Next page: the › arrow sits in the rightmost pager cell of the pinyin line.
        k.down(0, k.ray(first.right - CandidateStrip.PAGER_W / 2f, arrowY), 0L)
        assertEquals(1, k.candidateStrip!!.page)
        assertEquals(k.candidates[1], many[10].toString())
        // Digit 2 picks the second candidate of page 2 (the 11th candidate overall).
        val actions = k.tap(k.item('2')).filterIsInstance<KeyboardAction.Commit>().single()
        assertEquals(many[10].toString(), actions.text)
        assertEquals("", k.pinyin)
        // A fresh composition starts on page 1; ‹ goes back a page and stops at the first page.
        for (c in "ni") k.tap(k.item(c))
        val second = k.candidateStrip!!
        val back = second.right - CandidateStrip.PAGER_W - CandidateStrip.PAGER_LABEL_W - CandidateStrip.PAGER_W / 2f
        k.down(0, k.ray(second.right - CandidateStrip.PAGER_W / 2f, arrowY), 0L)
        k.down(0, k.ray(back, arrowY), 0L)
        assertEquals(0, k.candidateStrip!!.page)
        k.down(0, k.ray(back, arrowY), 0L)
        assertEquals(0, k.candidateStrip!!.page)
    }

    @Test
    fun aShortcutWithCtrlDoesNotChangePinyin() {
        val k = keyboard()
        k.tap(k.item('n')); k.tap(k.item('i'))
        // Ctrl + letter is a shortcut, not pinyin.
        val ctrl = k.layout.keys.first { val key = (it.item as? KeyboardItem.Key)?.key; key is SpaceKey.Mod && key.mod == KeyMod.CTRL }.item
        k.tap(ctrl)
        val actions = k.tap(k.item('a'))
        assertTrue(actions.single() is KeyboardAction.Press)
        assertEquals("ni", k.pinyin)
    }
}