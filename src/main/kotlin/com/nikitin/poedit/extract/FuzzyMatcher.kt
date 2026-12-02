package com.nikitin.poedit.extract

import com.nikitin.poedit.model.PoMessage

/**
 * Pairs new messages with similar messages that disappeared from the code, so a typo fix or a small rewording
 * keeps its translation (as fuzzy). Each old message is used at most once; best pairs are assigned first.
 */
object FuzzyMatcher {
    const val THRESHOLD = 0.75

    fun match(newMessages: List<ExtractedMessage>, candidates: List<PoMessage>): Map<String, PoMessage> {
        if (newMessages.isEmpty() || candidates.isEmpty()) return emptyMap()
        data class Pair(val new: ExtractedMessage, val old: PoMessage, val score: Double)

        val pairs = ArrayList<Pair>()
        for (new in newMessages) for (old in candidates) {
            if (new.msgctxt != old.msgctxt) continue
            val score = similarity(new.msgid, old.msgid)
            if (score >= THRESHOLD) pairs += Pair(new, old, score)
        }
        val result = LinkedHashMap<String, PoMessage>()
        val used = HashSet<PoMessage>()
        for (pair in pairs.sortedByDescending { it.score }) {
            if (pair.new.key in result || pair.old in used) continue
            result[pair.new.key] = pair.old
            used += pair.old
        }
        return result
    }

    /** 1 − (Levenshtein distance / length of the longer string), case-insensitive. */
    fun similarity(a: String, b: String): Double {
        val longer = maxOf(a.length, b.length)
        if (longer == 0) return 1.0
        // The distance is at least the length difference: skip hopeless pairs without computing it.
        if (1.0 - (longer - minOf(a.length, b.length)).toDouble() / longer < THRESHOLD) return 0.0
        return 1.0 - levenshtein(a.lowercase(), b.lowercase()).toDouble() / longer
    }

    private fun levenshtein(a: String, b: String): Int {
        var previous = IntArray(b.length + 1) { it }
        var current = IntArray(b.length + 1)
        for (i in 1..a.length) {
            current[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                current[j] = minOf(previous[j] + 1, current[j - 1] + 1, previous[j - 1] + cost)
            }
            val swap = previous; previous = current; current = swap
        }
        return previous[b.length]
    }
}
