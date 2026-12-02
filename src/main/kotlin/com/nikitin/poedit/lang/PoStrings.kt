package com.nikitin.poedit.lang

import com.intellij.openapi.util.text.StringUtil

/** Escaping rules for PO string literals (C-style). */
object PoStrings {
    /** Converts a `"..."` literal token (with quotes) into its value. Tolerates a missing closing quote. */
    fun unquote(literal: CharSequence): String {
        var end = literal.length
        if (isTerminated(literal)) end--
        return unescape(literal.subSequence(if (literal.startsWith("\"")) 1 else 0, end))
    }

    fun unescape(s: CharSequence): String {
        val sb = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c != '\\' || i + 1 >= s.length) { sb.append(c); i++; continue }
            val n = s[i + 1]
            i += 2
            when (n) {
                'n' -> sb.append('\n')
                't' -> sb.append('\t')
                'r' -> sb.append('\r')
                'a' -> sb.append('\u0007')
                'b' -> sb.append('\b')
                'f' -> sb.append('\u000c')
                'v' -> sb.append('\u000b')
                'x' -> {
                    var j = i
                    while (j < s.length && j < i + 2 && s[j].isHexDigit()) j++
                    if (j > i) { sb.append(s.substring(i, j).toInt(16).toChar()); i = j } else sb.append("\\x")
                }
                in '0'..'7' -> {
                    var j = i - 1
                    while (j < s.length && j < i + 2 && s[j] in '0'..'7') j++
                    sb.append(s.substring(i - 1, j).toInt(8).toChar()); i = j
                }
                else -> sb.append(n)
            }
        }
        return sb.toString()
    }

    /** Whether a `"..."` literal token has its closing quote. */
    fun isTerminated(literal: CharSequence) =
        literal.length >= 2 && literal[literal.length - 1] == '"' && !isEscaped(literal, literal.length - 1)

    /** Text for HTML UI (documentation, labels): escaped, with visible line breaks. */
    fun toHtml(s: String): String = StringUtil.escapeXmlEntities(s).replace("\n", "↵<br/>")

    fun escape(s: String): String {
        val sb = StringBuilder(s.length + 8)
        for (c in s) when (c) {
            '\\' -> sb.append("\\\\")
            '"' -> sb.append("\\\"")
            '\n' -> sb.append("\\n")
            '\t' -> sb.append("\\t")
            '\r' -> sb.append("\\r")
            else -> sb.append(c)
        }
        return sb.toString()
    }

    private fun Char.isHexDigit() = this in '0'..'9' || this in 'a'..'f' || this in 'A'..'F'

    private fun isEscaped(s: CharSequence, index: Int): Boolean {
        var backslashes = 0
        var i = index - 1
        while (i >= 0 && s[i] == '\\') { backslashes++; i-- }
        return backslashes % 2 == 1
    }
}
