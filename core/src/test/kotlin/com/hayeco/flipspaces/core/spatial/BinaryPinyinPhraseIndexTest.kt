package com.hayeco.flipspaces.core.spatial

import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BinaryPinyinPhraseIndexTest {
    @Test
    fun exactFindsKeysAcrossBlocksAndRejectsMissingOnes() {
        val entries = listOf(
            "abalaqiya" to listOf("阿巴拉契亚"),
            "ai" to listOf("爱", "哎"),
            "shijian" to listOf("时间", "事件", "实践"),
            "weixin" to listOf("微信", "威信"),
            "zhongguo" to listOf("中国"),
        )
        val index = BinaryPinyinPhraseIndex(buildPhrases(entries, blockSize = 2))
        assertEquals(5, index.keyCount)
        assertEquals(listOf("阿巴拉契亚"), index.exact("abalaqiya"))
        assertEquals(listOf("爱", "哎"), index.exact("ai"))
        assertEquals(listOf("时间", "事件", "实践"), index.exact("shijian"))
        assertEquals(listOf("微信", "威信"), index.exact("weixin"))
        assertEquals(listOf("中国"), index.exact("zhongguo"))
        assertNull(index.exact("aa"))
        assertNull(index.exact("shij"))
        assertNull(index.exact("zzz"))
        assertNull(index.exact(""))
    }

    @Test
    fun prefixSkipExactKeyAndRanksScannedKeysByScore() {
        val entries = listOf(
            "shi" to listOf("是"),
            "shijian" to listOf("时间", "事件", "实践"),
            "shijie" to listOf("世界"),
            "zhonggai" to listOf("中盖"),
            "zhongguo" to listOf("中国"),
        )
        val scores = mapOf("shi" to 200, "shijian" to 150, "shijie" to 145, "zhonggai" to 53, "zhongguo" to 205)
        val index = BinaryPinyinPhraseIndex(buildPhrases(entries, scores = scores, blockSize = 2))
        assertEquals(listOf("时间", "事件", "实践", "世界"), index.prefix("shi", 8))
        assertEquals(listOf("时间"), index.prefix("shi", 1))
        // Longer than four letters: scanned and sorted by the stored score, not lexicographic key order.
        assertEquals(listOf("中国", "中盖"), index.prefix("zhongg", 8))
        assertTrue(index.prefix("zz", 8).isEmpty())
    }

    @Test
    fun preRankedTableDrivesShortPrefixesAndLongerOnesStillScan() {
        val entries = listOf(
            "shijian" to listOf("时间", "事件", "实践"),
            "weixin" to listOf("微信", "威信"),
            "zhongguo" to listOf("中国"),
        )
        val table = buildPrefix(
            listOf(
                "shi" to listOf("时间", "事件"),
                "wei" to listOf("微信"),
            ),
        )
        val index = BinaryPinyinPhraseIndex(buildPhrases(entries, blockSize = 2), table)
        assertEquals(listOf("时间", "事件"), index.prefix("shi", 8))
        assertEquals(listOf("微信"), index.prefix("wei", 8))
        // Five letters exceed the table's 4-letter limit and fall through to the phrase scan.
        assertEquals(listOf("中国"), index.prefix("zhong", 8))
        assertTrue(index.prefix("zzz", 8).isEmpty())
    }

    @Test
    fun decoderUsesBinaryIndexForWholeWordsCompletionsAndComposition() {
        val entries = listOf(
            "nihao" to listOf("你好"),
            "shijian" to listOf("时间", "事件", "实践"),
            "weixin" to listOf("微信"),
            "woaibeijing" to listOf("我爱北京"),
            "zhongguo" to listOf("中国"),
        )
        val table = buildPrefix(listOf("weix" to listOf("微信"), "zhong" to listOf("中国")))
        val lex = SimplePinyinLexicon(
            chars = mapOf("ni" to "你", "hao" to "好", "wo" to "我", "ai" to "爱", "bei" to "北", "jing" to "京"),
            phrases = BinaryPinyinPhraseIndex(buildPhrases(entries, blockSize = 2), table),
        )
        assertEquals("你好", lex.candidates("nihao", 8).first())
        assertEquals(listOf("时间", "事件", "实践"), lex.candidates("shijian", 8))
        assertEquals("微信", lex.candidates("weix", 8).first())
        assertEquals("中国", lex.candidates("zhongg", 8).first())
        assertTrue(lex.candidates("woaibeijing", 8).contains("我爱北京"))
    }

    @Test
    fun storedScoresAndAbbreviationTableDriveTheDecoder() {
        val entries = listOf(
            "nage" to listOf("那个"),
            "dongxi" to listOf("东西"),
            "shijian" to listOf("时间", "事件", "实践"),
        )
        val abbr = buildPrefix(listOf("nh" to listOf("你好"), "zg" to listOf("中国")))
        val heavy = BinaryPinyinPhraseIndex(
            buildPhrases(entries, scores = mapOf("nage" to 200, "dongxi" to 200, "shijian" to 150), blockSize = 2),
            abbrData = abbr,
        )
        assertEquals(listOf(ScoredWord("时间", 150), ScoredWord("事件", 144), ScoredWord("实践", 138)), heavy.exactScored("shijian", 3))
        assertEquals(listOf("你好"), heavy.abbreviation("nh", 8))
        assertEquals(listOf("中国"), heavy.abbreviation("zg", 8))
        assertTrue(heavy.abbreviation("zz", 8).isEmpty())

        val chars = mapOf("na" to "拿", "ge" to "个", "dong" to "东", "xi" to "西")
        val heavyLex = SimplePinyinLexicon(chars, heavy)
        // Both two-syllable words have high stored weights: the whole-word path wins over character-by-character.
        assertEquals("那个东西", heavyLex.candidates("nagedongxi", 8).first())

        val light = BinaryPinyinPhraseIndex(
            buildPhrases(entries, scores = mapOf("nage" to 10, "dongxi" to 10), blockSize = 2),
        )
        val lightLex = SimplePinyinLexicon(chars, light)
        // With low stored weights the same input falls back to the higher-scoring character path.
        assertEquals("拿个东西", lightLex.candidates("nagedongxi", 8).first())
    }

    private fun buildPhrases(
        entries: List<Pair<String, List<String>>>,
        scores: Map<String, Int> = emptyMap(),
        blockSize: Int = 2,
    ): ByteArray {
        val sorted = entries.sortedBy { it.first }
        val encoded = sorted.map { (key, words) -> entry(key, words, scores[key] ?: 128, withScore = true) }
        val blockCount = (sorted.size + blockSize - 1) / blockSize
        val headerSize = 20 + (blockCount + 1) * 4
        val offsets = ArrayList<Int>(blockCount + 1)
        offsets.add(headerSize)
        var pos = headerSize
        for (blockStart in sorted.indices step blockSize) {
            for (i in blockStart until minOf(blockStart + blockSize, sorted.size)) pos += encoded[i].size
            offsets.add(pos)
        }
        val out = ByteArrayOutputStream()
        out.write("PXPH".toByteArray(Charsets.US_ASCII))
        out.u32(1)
        out.u32(blockSize)
        out.u32(blockCount)
        out.u32(sorted.size)
        offsets.forEach { out.u32(it) }
        encoded.forEach { out.write(it) }
        return out.toByteArray()
    }

    private fun buildPrefix(entries: List<Pair<String, List<String>>>): ByteArray {
        val sorted = entries.sortedBy { it.first }
        val encoded = sorted.map { (prefix, words) -> entry(prefix, words, 0, withScore = false) }
        val headerSize = 12 + (sorted.size + 1) * 4
        val offsets = ArrayList<Int>(sorted.size + 1)
        offsets.add(headerSize)
        var pos = headerSize
        for (item in encoded) {
            pos += item.size
            offsets.add(pos)
        }
        val out = ByteArrayOutputStream()
        out.write("PXPF".toByteArray(Charsets.US_ASCII))
        out.u32(1)
        out.u32(sorted.size)
        offsets.forEach { out.u32(it) }
        encoded.forEach { out.write(it) }
        return out.toByteArray()
    }

    private fun entry(
        key: String,
        words: List<String>,
        storedScore: Int,
        withScore: Boolean,
    ): ByteArray {
        val out = ByteArrayOutputStream()
        val keyBytes = key.toByteArray(Charsets.US_ASCII)
        out.write(keyBytes.size)
        out.write(keyBytes)
        if (withScore) out.write(storedScore and 0xFF)
        out.write(words.size)
        for (word in words) {
            val wordBytes = word.toByteArray(Charsets.UTF_8)
            out.write(wordBytes.size)
            out.write(wordBytes)
        }
        return out.toByteArray()
    }

    private fun ByteArrayOutputStream.u32(value: Int) {
        write(value and 0xFF)
        write((value ushr 8) and 0xFF)
        write((value ushr 16) and 0xFF)
        write((value ushr 24) and 0xFF)
    }
}