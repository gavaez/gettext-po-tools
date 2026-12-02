package com.nikitin.poedit.editor

/** Word-level diff (LCS over words, whitespace and punctuation) for showing how a source text changed. */
object WordDiff {
    enum class Op { SAME, REMOVED, ADDED }
    data class Chunk(val op: Op, val text: String)

    private val TOKEN = Regex("""\w+|\s+|[^\w\s]""")

    fun diff(old: String, new: String): List<Chunk> {
        val a = TOKEN.findAll(old).map { it.value }.toList()
        val b = TOKEN.findAll(new).map { it.value }.toList()
        // lcs[i][j] = length of the LCS of a[i..] and b[j..]
        val lcs = Array(a.size + 1) { IntArray(b.size + 1) }
        for (i in a.indices.reversed()) for (j in b.indices.reversed()) {
            lcs[i][j] = if (a[i] == b[j]) lcs[i + 1][j + 1] + 1 else maxOf(lcs[i + 1][j], lcs[i][j + 1])
        }
        val result = ArrayList<Chunk>()
        fun add(op: Op, text: String) {
            val last = result.lastOrNull()
            if (last != null && last.op == op) result[result.lastIndex] = Chunk(op, last.text + text) else result += Chunk(op, text)
        }
        var i = 0
        var j = 0
        while (i < a.size || j < b.size) {
            when {
                i < a.size && j < b.size && a[i] == b[j] -> { add(Op.SAME, a[i]); i++; j++ }
                // Prefer removals first, so a replaced word reads "old → new".
                i < a.size && (j == b.size || lcs[i + 1][j] >= lcs[i][j + 1]) -> { add(Op.REMOVED, a[i]); i++ }
                else -> { add(Op.ADDED, b[j]); j++ }
            }
        }
        return result
    }
}
