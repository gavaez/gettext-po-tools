package com.nikitin.poedit.model

import com.intellij.openapi.util.TextRange
import com.nikitin.poedit.lang.PoLexer
import com.nikitin.poedit.lang.PoStrings
import com.nikitin.poedit.lang.PoTokenTypes as T

/** Builds a [PoCatalog] from PO text. Lenient: malformed parts are skipped, obsolete (`#~`) entries are ignored. */
object PoCatalogParser {

    fun parse(text: CharSequence): PoCatalog {
        val lexer = PoLexer()
        lexer.start(text, 0, text.length, 0)
        val messages = ArrayList<PoMessage>()
        var entry = EntryBuilder()

        fun finish() {
            entry.build()?.let(messages::add)
            entry = EntryBuilder()
        }

        while (lexer.tokenType != null) {
            val type = lexer.tokenType
            val start = lexer.tokenStart
            val end = lexer.tokenEnd
            when (type) {
                T.WHITE_SPACE, T.BAD_CHARACTER -> lexer.advance()
                in T.COMMENTS -> {
                    if (entry.hasKeywords) finish()
                    entry.comment(type!!, text.subSequence(start, end).toString(), start, end)
                    lexer.advance()
                }
                in T.KEYWORDS -> {
                    if (type == T.MSGCTXT && entry.hasKeywords) finish()
                    if (type == T.MSGID && entry.msgid != null) finish()
                    lexer.advance()
                    var index = 0
                    skipWhitespace(lexer)
                    if (lexer.tokenType == T.LBRACKET) {
                        lexer.advance()
                        if (lexer.tokenType == T.NUMBER) {
                            index = lexer.tokenText.toIntOrNull() ?: 0
                            lexer.advance()
                        }
                        if (lexer.tokenType == T.RBRACKET) lexer.advance()
                    }
                    val value = StringBuilder()
                    var valueEnd = lexer.tokenStart
                    skipWhitespace(lexer)
                    while (lexer.tokenType == T.STRING) {
                        value.append(PoStrings.unquote(lexer.tokenText))
                        valueEnd = lexer.tokenEnd
                        lexer.advance()
                        skipWhitespace(lexer)
                    }
                    entry.field(type!!, index, value.toString(), start, maxOf(valueEnd, start))
                }
                else -> lexer.advance()
            }
        }
        finish()
        return PoCatalog(messages)
    }

    private fun skipWhitespace(lexer: PoLexer) {
        while (lexer.tokenType == T.WHITE_SPACE) lexer.advance()
    }

    private val com.intellij.lexer.Lexer.tokenText: String get() = bufferSequence.subSequence(tokenStart, tokenEnd).toString()

    private class EntryBuilder {
        var start = -1
        var end = -1
        var msgctxt: String? = null
        var msgid: String? = null
        var msgidPlural: String? = null
        val msgstr = sortedMapOf<Int, String>()
        val translatorComments = ArrayList<String>()
        val extractedComments = ArrayList<String>()
        val references = ArrayList<String>()
        val flags = ArrayList<String>()
        var flagsRange: TextRange? = null
        var previousStart = -1
        var previousEnd = -1
        val previousLines = ArrayList<String>()
        var keywordsStart = -1
        var msgstrStart = -1
        var msgstrEnd = -1
        val hasKeywords get() = keywordsStart >= 0

        private fun extend(s: Int, e: Int) {
            if (start < 0) start = s
            end = maxOf(end, e)
        }

        fun comment(type: com.intellij.psi.tree.IElementType, line: String, s: Int, e: Int) {
            extend(s, e)
            val body = line.drop(2).trim()
            when (type) {
                T.COMMENT -> translatorComments += line.drop(1).removePrefix(" ")
                T.EXTRACTED_COMMENT -> extractedComments += body
                T.REFERENCE -> references += body.split(Regex("\\s+")).filter { it.isNotEmpty() }
                T.FLAGS -> {
                    flags += PoMessage.parseFlags(line)
                    if (flagsRange == null) flagsRange = TextRange(s, e)
                }
                T.PREVIOUS -> {
                    if (previousStart < 0) previousStart = s
                    previousEnd = e
                    previousLines += line.removePrefix("#|").removePrefix(" ")
                }
            }
        }

        fun field(type: com.intellij.psi.tree.IElementType, index: Int, value: String, s: Int, e: Int) {
            extend(s, e)
            if (keywordsStart < 0) keywordsStart = s
            when (type) {
                T.MSGCTXT -> msgctxt = value
                T.MSGID -> msgid = value
                T.MSGID_PLURAL -> msgidPlural = value
                T.MSGSTR -> {
                    msgstr[index] = value
                    if (msgstrStart < 0) msgstrStart = s
                    msgstrEnd = e
                }
            }
        }

        fun build(): PoMessage? {
            val id = msgid ?: return null
            val count = if (msgstr.isEmpty()) 0 else msgstr.lastKey() + 1
            return PoMessage(
                msgctxt, id, msgidPlural,
                List(count) { msgstr[it] ?: "" },
                translatorComments, extractedComments, references, flags,
                TextRange(start, end),
                flagsRange,
                if (previousStart in 0 until keywordsStart) previousStart else keywordsStart,
                if (msgstrStart >= 0) TextRange(msgstrStart, msgstrEnd) else null,
                previousLines.takeIf { it.isNotEmpty() }
                    ?.let { parse(it.joinToString("\n")).messages.firstOrNull() }
                    ?.let { PoMessage.Previous(it.msgctxt, it.msgid, it.msgidPlural) },
                if (previousStart >= 0) TextRange(previousStart, previousEnd) else null,
            )
        }
    }
}
