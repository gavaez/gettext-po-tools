package com.nikitin.poedit.lang

import com.intellij.psi.TokenType
import com.intellij.psi.tree.IElementType
import com.intellij.psi.tree.TokenSet

class PoTokenType(debugName: String) : IElementType(debugName, PoLanguage)

object PoTokenTypes {
    @JvmField val COMMENT = PoTokenType("COMMENT")                   // "# translator comment"
    @JvmField val EXTRACTED_COMMENT = PoTokenType("EXTRACTED_COMMENT") // "#. comment for translators"
    @JvmField val REFERENCE = PoTokenType("REFERENCE")               // "#: file.py:12"
    @JvmField val FLAGS = PoTokenType("FLAGS")                       // "#, fuzzy, python-format"
    @JvmField val PREVIOUS = PoTokenType("PREVIOUS")                 // "#| msgid ..."
    @JvmField val OBSOLETE = PoTokenType("OBSOLETE")                 // "#~ msgid ..."

    @JvmField val MSGCTXT = PoTokenType("msgctxt")
    @JvmField val MSGID = PoTokenType("msgid")
    @JvmField val MSGID_PLURAL = PoTokenType("msgid_plural")
    @JvmField val MSGSTR = PoTokenType("msgstr")

    @JvmField val LBRACKET = PoTokenType("[")
    @JvmField val RBRACKET = PoTokenType("]")
    @JvmField val NUMBER = PoTokenType("NUMBER")
    @JvmField val STRING = PoTokenType("STRING")

    @JvmField val WHITE_SPACE: IElementType = TokenType.WHITE_SPACE
    @JvmField val BAD_CHARACTER: IElementType = TokenType.BAD_CHARACTER

    @JvmField val COMMENTS = TokenSet.create(COMMENT, EXTRACTED_COMMENT, REFERENCE, FLAGS, PREVIOUS, OBSOLETE)
    @JvmField val KEYWORDS = TokenSet.create(MSGCTXT, MSGID, MSGID_PLURAL, MSGSTR)
    @JvmField val STRINGS = TokenSet.create(STRING)
}
