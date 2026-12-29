package com.hayeco.flipspaces.core.spatial

/**
 * Read-only index over the compact pinyin phrase asset built by `tools/pinyin/build_pinyin_lexicon.py`.
 *
 * Keeping the rime-ice data (775k+ keys, 870k+ candidates) in a flat sorted byte buffer avoids building a huge
 * `HashMap<String, List<String>>` at startup: the buffer is searched in place and costs one byte array.
 *
 * `phrases.bin` layout (little-endian):
 *  - magic "PXPH", version u32 = 1, blockSize u32, blockCount u32, keyCount u32
 *  - blockCount + 1 absolute u32 offsets; each block has up to blockSize sorted entries
 *  - entry: keyLen u8, key ASCII bytes, score u8 (log2(weight) * 8), candCount u8,
 *           then candCount times: wordLen u8, word UTF-8 bytes
 *
 * `prefix.bin` (optional) holds pre-ranked completions for every 1-4 letter prefix:
 *  - magic "PXPF", version u32 = 1, count u32, count + 1 absolute u32 offsets
 *  - entry: prefixLen u8, prefix ASCII bytes, candCount u8, then wordLen u8 + word UTF-8 bytes
 *
 * Short prefixes need the pre-ranked table because with 770k keys the lexicographically first keys under `weix`
 * or `zhongg` are long-tail words (维系... before 微信, 中盖... before 中国). Longer prefixes have at most a few
 * thousand matching keys, so they are scanned and ranked by the stored score in memory.
 */
class BinaryPinyinPhraseIndex(
    private val data: ByteArray,
    prefixData: ByteArray? = null,
    abbrData: ByteArray? = null,
) : PinyinPhraseIndex {
    private val blockSize: Int
    private val blockCount: Int
    val keyCount: Int
    private val offsetsStart = HEADER_SIZE
    private val prefixTable: PrefixTable? = prefixData?.let { PrefixTable(it) }
    private val abbrTable: PrefixTable? = abbrData?.let { PrefixTable(it) }

    init {
        require(data.size >= HEADER_SIZE) { "phrases.bin is truncated" }
        require(data[0] == MAGIC[0] && data[1] == MAGIC[1] && data[2] == MAGIC[2] && data[3] == MAGIC[3]) {
            "phrases.bin has a bad magic"
        }
        val version = intAt(4)
        require(version == FORMAT_VERSION) { "unsupported phrases.bin version $version" }
        blockSize = intAt(8)
        blockCount = intAt(12)
        keyCount = intAt(16)
        require(blockSize in 1..255) { "bad block size $blockSize" }
        require(blockCount >= 0 && keyCount >= 0) { "bad phrase index header" }
        val offsetsBytes = (blockCount.toLong() + 1L) * 4L
        require(HEADER_SIZE.toLong() + offsetsBytes <= data.size.toLong()) { "phrases.bin offset table is truncated" }
        require(blockCount == 0 || keyCount > 0) { "phrases.bin key count is inconsistent" }
        var prev = offsetAt(0)
        require(prev == HEADER_SIZE + offsetsBytes.toInt()) { "phrases.bin data does not follow its header" }
        for (i in 1..blockCount) {
            val off = offsetAt(i)
            require(off >= prev && off <= data.size) { "phrases.bin block offsets are not monotonic" }
            prev = off
        }
        require(prev == data.size) { "phrases.bin has trailing bytes or a truncated last block" }
    }

    override fun exact(key: String): List<String>? {
        if (key.isEmpty() || blockCount == 0) return null
        val block = findBlock(key)
        if (block < 0) return null
        var p = offsetAt(block)
        val end = offsetAt(block + 1)
        while (p < end) {
            val cmp = compareKey(p, key)
            if (cmp == 0) return readPhraseWords(p, Int.MAX_VALUE)
            if (cmp > 0) return null
            p = nextPhraseEntry(p)
        }
        return null
    }

    override fun exactScored(key: String, limit: Int): List<ScoredWord> {
        if (key.isEmpty() || blockCount == 0 || limit <= 0) return emptyList()
        val block = findBlock(key)
        if (block < 0) return emptyList()
        var p = offsetAt(block)
        val end = offsetAt(block + 1)
        while (p < end) {
            val cmp = compareKey(p, key)
            if (cmp == 0) {
                val stored = scoreAt(p)
                return readPhraseWords(p, limit).mapIndexed { rank, word -> ScoredWord(word, stored - rank * 6) }
            }
            if (cmp > 0) return emptyList()
            p = nextPhraseEntry(p)
        }
        return emptyList()
    }

    override fun prefix(prefix: String, limit: Int): List<String> {
        if (prefix.isEmpty() || limit <= 0 || blockCount == 0) return emptyList()
        val table = prefixTable
        if (table != null && prefix.length <= table.maxPrefixLength) return table.lookup(prefix, limit)
        return scanPrefix(prefix, limit)
    }

    override fun abbreviation(key: String, limit: Int): List<String> {
        if (key.isEmpty() || limit <= 0) return emptyList()
        return abbrTable?.lookup(key, limit) ?: emptyList()
    }

    /** Scan sorted entries starting at the lower bound; used for prefixes longer than the pre-ranked table. */
    private fun scanPrefix(prefix: String, limit: Int): List<String> {
        var block = findBlock(prefix)
        if (block < 0) block = 0
        val best = HashMap<String, Int>(32)
        var scanned = 0
        var done = false
        while (block < blockCount && !done) {
            var p = offsetAt(block)
            val end = offsetAt(block + 1)
            while (p < end) {
                val cmp = compareKey(p, prefix)
                if (cmp < 0) {
                    p = nextPhraseEntry(p)
                    continue
                }
                if (!startsWithPrefix(p, prefix)) {
                    done = true // keys are sorted: nothing after this one can start with prefix
                    break
                }
                val keyLen = keyLength(p)
                if (keyLen > prefix.length) {
                    scanned++
                    val score = scoreAt(p)
                    val count = minOf(candidateCount(p), 4)
                    var wp = candidateStart(p)
                    for (rank in 0 until count) {
                        val wordLen = data[wp].toInt() and 0xFF
                        val word = String(data, wp + 1, wordLen, Charsets.UTF_8)
                        // Weight (score byte) dominates; shorter keys and earlier ranks break ties.
                        val priority = score * 1024 - minOf(keyLen, 120) * 4 - rank * 2
                        val old = best[word]
                        if (old == null || priority > old) best[word] = priority
                        wp += 1 + wordLen
                    }
                    if (scanned >= MAX_SCAN_KEYS) {
                        done = true
                        break
                    }
                }
                p = nextPhraseEntry(p)
            }
            block++
        }
        if (best.isEmpty()) return emptyList()
        return best.entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .take(limit)
            .map { it.key }
    }

    private fun findBlock(key: String): Int {
        var lo = 0
        var hi = blockCount - 1
        var answer = -1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (compareKey(offsetAt(mid), key) <= 0) {
                answer = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        return answer
    }

    private fun compareKey(entryOffset: Int, key: String): Int {
        val klen = keyLength(entryOffset)
        val base = entryOffset + 1
        val n = minOf(klen, key.length)
        for (i in 0 until n) {
            val b = data[base + i].toInt() and 0xFF
            val c = key[i].code
            if (b != c) return if (b < c) -1 else 1
        }
        return klen - key.length
    }

    private fun startsWithPrefix(entryOffset: Int, prefix: String): Boolean {
        val klen = keyLength(entryOffset)
        if (klen < prefix.length) return false
        val base = entryOffset + 1
        for (i in prefix.indices) {
            if ((data[base + i].toInt() and 0xFF) != prefix[i].code) return false
        }
        return true
    }

    private fun keyLength(entryOffset: Int): Int = data[entryOffset].toInt() and 0xFF

    private fun keyEnd(entryOffset: Int): Int = entryOffset + 1 + keyLength(entryOffset)

    private fun scoreAt(entryOffset: Int): Int = data[keyEnd(entryOffset)].toInt() and 0xFF

    private fun candidateCount(entryOffset: Int): Int = data[keyEnd(entryOffset) + 1].toInt() and 0xFF

    private fun candidateStart(entryOffset: Int): Int = keyEnd(entryOffset) + 2

    private fun nextPhraseEntry(entryOffset: Int): Int {
        var p = candidateStart(entryOffset)
        repeat(candidateCount(entryOffset)) {
            val wordLen = data[p].toInt() and 0xFF
            p += 1 + wordLen
        }
        return p
    }

    private fun readPhraseWords(entryOffset: Int, limit: Int): List<String> {
        val count = minOf(candidateCount(entryOffset), limit)
        val out = ArrayList<String>(count)
        var p = candidateStart(entryOffset)
        for (i in 0 until count) {
            val wordLen = data[p].toInt() and 0xFF
            out.add(String(data, p + 1, wordLen, Charsets.UTF_8))
            p += 1 + wordLen
        }
        return out
    }

    private fun intAt(offset: Int): Int =
        (data[offset].toInt() and 0xFF) or
            ((data[offset + 1].toInt() and 0xFF) shl 8) or
            ((data[offset + 2].toInt() and 0xFF) shl 16) or
            ((data[offset + 3].toInt() and 0xFF) shl 24)

    private fun offsetAt(index: Int): Int = intAt(offsetsStart + index * 4)

    /** Pre-ranked short-prefix table; entries have no score byte. */
    private class PrefixTable(private val bytes: ByteArray) {
        private val count: Int
        private val offsetsStart = 12
        val maxPrefixLength = 4

        init {
            require(bytes.size >= 12) { "prefix.bin is truncated" }
            require(bytes[0] == 'P'.code.toByte() && bytes[1] == 'X'.code.toByte() &&
                bytes[2] == 'P'.code.toByte() && bytes[3] == 'F'.code.toByte()) { "prefix.bin has a bad magic" }
            val version = intAt(4)
            require(version == FORMAT_VERSION) { "unsupported prefix.bin version $version" }
            count = intAt(8)
            require(count >= 0) { "bad prefix.bin count" }
            val tableBytes = (count.toLong() + 1L) * 4L
            require(12L + tableBytes <= bytes.size.toLong()) { "prefix.bin offset table is truncated" }
            var prev = offsetAt(0)
            require(prev == 12 + tableBytes.toInt()) { "prefix.bin data does not follow its header" }
            for (i in 1..count) {
                val off = offsetAt(i)
                require(off >= prev && off <= bytes.size) { "prefix.bin offsets are not monotonic" }
                prev = off
            }
            require(prev == bytes.size) { "prefix.bin has trailing bytes or a truncated last entry" }
        }

        fun lookup(prefix: String, limit: Int): List<String> {
            if (count == 0) return emptyList()
            var lo = 0
            var hi = count - 1
            while (lo <= hi) {
                val mid = (lo + hi) ushr 1
                val entry = offsetAt(mid)
                val cmp = compareKey(entry, prefix)
                if (cmp == 0) return readWords(entry, limit)
                if (cmp < 0) lo = mid + 1 else hi = mid - 1
            }
            return emptyList()
        }

        private fun compareKey(entryOffset: Int, key: String): Int {
            val klen = bytes[entryOffset].toInt() and 0xFF
            val base = entryOffset + 1
            val n = minOf(klen, key.length)
            for (i in 0 until n) {
                val b = bytes[base + i].toInt() and 0xFF
                val c = key[i].code
                if (b != c) return if (b < c) -1 else 1
            }
            return klen - key.length
        }

        private fun readWords(entryOffset: Int, limit: Int): List<String> {
            val klen = bytes[entryOffset].toInt() and 0xFF
            var p = entryOffset + 1 + klen
            val total = bytes[p].toInt() and 0xFF
            p++
            val n = minOf(total, limit)
            val out = ArrayList<String>(n)
            for (i in 0 until n) {
                val wordLen = bytes[p].toInt() and 0xFF
                out.add(String(bytes, p + 1, wordLen, Charsets.UTF_8))
                p += 1 + wordLen
            }
            return out
        }

        private fun intAt(offset: Int): Int =
            (bytes[offset].toInt() and 0xFF) or
                ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
                ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
                ((bytes[offset + 3].toInt() and 0xFF) shl 24)

        private fun offsetAt(index: Int): Int = intAt(offsetsStart + index * 4)
    }

    private companion object {
        const val HEADER_SIZE = 20
        const val FORMAT_VERSION = 1
        const val MAX_SCAN_KEYS = 12_000
        val MAGIC = byteArrayOf('P'.code.toByte(), 'X'.code.toByte(), 'P'.code.toByte(), 'H'.code.toByte())
    }
}