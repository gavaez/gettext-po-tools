package com.nikitin.poedit.lang

import com.intellij.lexer.LexerBase
import com.intellij.psi.tree.IElementType
import com.nikitin.poedit.lang.PoTokenTypes as T

/** Hand-written lexer for gettext PO files. Stateless: every token can be restarted from initial state. */
class PoLexer : LexerBase() {
    private var buffer: CharSequence = ""
    private var endOffset = 0
    private var tokenStart = 0
    private var tokenEnd = 0
    private var tokenType: IElementType? = null

    override fun start(buffer: CharSequence, startOffset: Int, endOffset: Int, initialState: Int) {
        this.buffer = buffer
        this.endOffset = endOffset
        this.tokenEnd = startOffset
        advance()
    }

    override fun getState() = 0
    override fun getTokenType() = tokenType
    override fun getTokenStart() = tokenStart
    override fun getTokenEnd() = tokenEnd
    override fun getBufferSequence() = buffer
    override fun getBufferEnd() = endOffset

    override fun advance() {
        tokenStart = tokenEnd
        if (tokenStart >= endOffset) {
            tokenType = null
            return
        }
        var i = tokenStart
        val c = buffer[i]
        when {
            c.isWhitespace() -> {
                while (i < endOffset && buffer[i].isWhitespace()) i++
                tokenType = T.WHITE_SPACE
            }
            c == '#' -> {
                tokenType = when (if (i + 1 < endOffset) buffer[i + 1] else ' ') {
                    '.' -> T.EXTRACTED_COMMENT
                    ':' -> T.REFERENCE
                    ',' -> T.FLAGS
                    '|' -> T.PREVIOUS
                    '~' -> T.OBSOLETE
                    else -> T.COMMENT
                }
                i = lineEnd(i)
            }
            c == '"' -> {
                i++
                while (i < endOffset) {
                    val ch = buffer[i]
                    if (ch == '\\' && i + 1 < endOffset && buffer[i + 1] != '\n') i += 2
                    else if (ch == '"') { i++; break }
                    else if (ch == '\n') break
                    else i++
                }
                tokenType = T.STRING
            }
            c == '[' -> { i++; tokenType = T.LBRACKET }
            c == ']' -> { i++; tokenType = T.RBRACKET }
            c.isDigit() -> {
                while (i < endOffset && buffer[i].isDigit()) i++
                tokenType = T.NUMBER
            }
            c.isLetter() || c == '_' -> {
                while (i < endOffset && (buffer[i].isLetterOrDigit() || buffer[i] == '_')) i++
                tokenType = when (buffer.subSequence(tokenStart, i).toString()) {
                    "msgctxt" -> T.MSGCTXT
                    "msgid" -> T.MSGID
                    "msgid_plural" -> T.MSGID_PLURAL
                    "msgstr" -> T.MSGSTR
                    else -> T.BAD_CHARACTER
                }
            }
            else -> { i++; tokenType = T.BAD_CHARACTER }
        }
        tokenEnd = i
    }

    private fun lineEnd(from: Int): Int {
        var i = from
        while (i < endOffset && buffer[i] != '\n') i++
        return i
    }
}
