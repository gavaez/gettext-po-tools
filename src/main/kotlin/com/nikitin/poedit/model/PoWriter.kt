package com.nikitin.poedit.model

import com.nikitin.poedit.lang.PoStrings

/** Renders PO fragments the way gettext tools do (wrapping at 79 columns). */
object PoWriter {
    private const val WIDTH = 79

    fun field(keyword: String, value: String): String {
        val escaped = PoStrings.escape(value)
        val single = "$keyword \"$escaped\""
        val newlineInside = value.indexOf('\n').let { it >= 0 && it < value.length - 1 }
        if (!newlineInside && single.length <= WIDTH) return single

        val lines = ArrayList<String>()
        lines += "$keyword \"\""
        for (chunk in splitAfterNewlines(value)) {
            wrap(PoStrings.escape(chunk), WIDTH - 2).forEach { lines += "\"$it\"" }
        }
        return lines.joinToString("\n")
    }

    /** The msgstr block for a message: either `msgstr "..."` or the `msgstr[n]` forms. */
    fun msgstrBlock(translations: List<String>, plural: Boolean): String =
        if (!plural) field("msgstr", translations.firstOrNull() ?: "")
        else translations.withIndex().joinToString("\n") { (i, s) -> field("msgstr[$i]", s) }

    fun flagsLine(flags: List<String>): String = "#, " + flags.joinToString(", ")

    /** A complete entry. Obsolete entries keep translator comments and flags, their fields are prefixed with `#~`. */
    fun entry(
        msgctxt: String?,
        msgid: String,
        msgidPlural: String?,
        msgstr: List<String>,
        translatorComments: List<String> = emptyList(),
        extractedComments: List<String> = emptyList(),
        references: List<String> = emptyList(),
        flags: List<String> = emptyList(),
        obsolete: Boolean = false,
        previous: PoMessage.Previous? = null,
    ): String {
        val lines = ArrayList<String>()
        translatorComments.forEach { lines += if (it.isEmpty()) "#" else "# $it" }
        if (!obsolete) {
            extractedComments.forEach { lines += "#. $it" }
            wrapWords(references, WIDTH - 3).forEach { lines += "#: $it" }
        }
        if (flags.isNotEmpty()) lines += flagsLine(flags)
        if (previous != null && !obsolete) {
            val prev = ArrayList<String>()
            previous.msgctxt?.let { prev += field("msgctxt", it) }
            prev += field("msgid", previous.msgid)
            previous.msgidPlural?.let { prev += field("msgid_plural", it) }
            lines += prev.joinToString("\n").lines().map { "#| $it" }
        }

        val body = ArrayList<String>()
        msgctxt?.let { body += field("msgctxt", it) }
        body += field("msgid", msgid)
        msgidPlural?.let { body += field("msgid_plural", it) }
        val forms = if (msgidPlural != null && msgstr.size < 2) msgstr + List(2 - msgstr.size) { "" } else msgstr.ifEmpty { listOf("") }
        body += msgstrBlock(forms, msgidPlural != null)
        val bodyLines = body.joinToString("\n").lines()
        lines += if (obsolete) bodyLines.map { "#~ $it" } else bodyLines
        return lines.joinToString("\n")
    }

    private fun wrapWords(words: List<String>, width: Int): List<String> {
        val result = ArrayList<String>()
        val line = StringBuilder()
        for (word in words) {
            if (line.isNotEmpty() && line.length + 1 + word.length > width) {
                result += line.toString(); line.clear()
            }
            if (line.isNotEmpty()) line.append(' ')
            line.append(word)
        }
        if (line.isNotEmpty()) result += line.toString()
        return result
    }

    private fun splitAfterNewlines(value: String): List<String> {
        val result = ArrayList<String>()
        var from = 0
        while (from < value.length) {
            val nl = value.indexOf('\n', from)
            val to = if (nl < 0) value.length else nl + 1
            result += value.substring(from, to)
            from = to
        }
        return result
    }

    /** Wraps an already escaped string after spaces so that each piece fits [width]; never splits escapes. */
    private fun wrap(escaped: String, width: Int): List<String> {
        if (escaped.length <= width) return listOf(escaped)
        val result = ArrayList<String>()
        var rest = escaped
        while (rest.length > width) {
            var cut = rest.lastIndexOf(' ', width - 1)
            if (cut <= 0) cut = rest.indexOf(' ', width)
            if (cut <= 0) break
            result += rest.substring(0, cut + 1)
            rest = rest.substring(cut + 1)
        }
        if (rest.isNotEmpty()) result += rest
        return result
    }
}
