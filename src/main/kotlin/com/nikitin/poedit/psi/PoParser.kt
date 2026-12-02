package com.nikitin.poedit.psi

import com.intellij.lang.ASTNode
import com.intellij.lang.PsiBuilder
import com.intellij.lang.PsiParser
import com.intellij.psi.tree.IElementType
import com.nikitin.poedit.lang.PoTokenTypes as T

/**
 * File := Entry*
 * Entry := Comment* [msgctxt] msgid [msgid_plural] msgstr+
 * Field := Keyword ['[' NUMBER ']'] STRING+
 */
class PoParser : PsiParser {
    override fun parse(root: IElementType, builder: PsiBuilder): ASTNode {
        val file = builder.mark()
        while (!builder.eof()) parseEntry(builder)
        file.done(root)
        return builder.treeBuilt
    }

    private fun parseEntry(builder: PsiBuilder) {
        val entry = builder.mark()
        var hasKeyword = false
        var hasMsgid = false
        var hasMsgstr = false
        var consumed = false
        loop@ while (!builder.eof()) {
            val type = builder.tokenType
            when {
                T.COMMENTS.contains(type) -> {
                    if (hasKeyword) break@loop
                    builder.advanceLexer()
                }
                type == T.MSGCTXT -> {
                    if (hasKeyword) break@loop
                    parseField(builder)
                }
                type == T.MSGID -> {
                    if (hasMsgid) break@loop
                    parseField(builder)
                    hasMsgid = true
                }
                type == T.MSGID_PLURAL || type == T.MSGSTR -> {
                    if (type == T.MSGID_PLURAL && hasMsgstr) break@loop
                    if (!hasMsgid) builder.error("msgid expected")
                    parseField(builder)
                    if (type == T.MSGSTR) hasMsgstr = true
                }
                else -> {
                    if (consumed && hasKeyword) break@loop
                    val error = builder.mark()
                    builder.advanceLexer()
                    error.error("Unexpected token")
                }
            }
            consumed = true
            if (T.KEYWORDS.contains(type)) hasKeyword = true
        }
        if (hasMsgid && !hasMsgstr) builder.error("msgstr expected")
        entry.done(PoElementTypes.ENTRY)
    }

    private fun parseField(builder: PsiBuilder) {
        val field = builder.mark()
        builder.advanceLexer()
        if (builder.tokenType == T.LBRACKET) {
            builder.advanceLexer()
            if (builder.tokenType == T.NUMBER) builder.advanceLexer() else builder.error("Index expected")
            if (builder.tokenType == T.RBRACKET) builder.advanceLexer() else builder.error("']' expected")
        }
        if (builder.tokenType != T.STRING) builder.error("String expected")
        while (builder.tokenType == T.STRING) builder.advanceLexer()
        field.done(PoElementTypes.FIELD)
    }
}
