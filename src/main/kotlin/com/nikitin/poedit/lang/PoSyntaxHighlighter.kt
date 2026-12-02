package com.nikitin.poedit.lang

import com.intellij.openapi.editor.DefaultLanguageHighlighterColors as D
import com.intellij.openapi.editor.HighlighterColors
import com.intellij.openapi.editor.colors.TextAttributesKey
import com.intellij.openapi.editor.colors.TextAttributesKey.createTextAttributesKey
import com.intellij.openapi.fileTypes.SyntaxHighlighterBase
import com.intellij.openapi.fileTypes.SyntaxHighlighterFactory
import com.intellij.openapi.options.colors.AttributesDescriptor
import com.intellij.openapi.options.colors.ColorDescriptor
import com.intellij.openapi.options.colors.ColorSettingsPage
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.tree.IElementType
import com.nikitin.poedit.lang.PoTokenTypes as T

object PoColors {
    @JvmField val KEYWORD = createTextAttributesKey("PO_KEYWORD", D.KEYWORD)
    @JvmField val STRING = createTextAttributesKey("PO_STRING", D.STRING)
    @JvmField val ESCAPE = createTextAttributesKey("PO_ESCAPE", D.VALID_STRING_ESCAPE)
    @JvmField val PLACEHOLDER = createTextAttributesKey("PO_PLACEHOLDER", D.INSTANCE_FIELD)
    @JvmField val COMMENT = createTextAttributesKey("PO_COMMENT", D.LINE_COMMENT)
    @JvmField val EXTRACTED_COMMENT = createTextAttributesKey("PO_EXTRACTED_COMMENT", D.DOC_COMMENT)
    @JvmField val REFERENCE = createTextAttributesKey("PO_REFERENCE", D.DOC_COMMENT_TAG)
    @JvmField val FLAGS = createTextAttributesKey("PO_FLAGS", D.METADATA)
    @JvmField val PREVIOUS = createTextAttributesKey("PO_PREVIOUS", D.BLOCK_COMMENT)
    @JvmField val OBSOLETE = createTextAttributesKey("PO_OBSOLETE", D.BLOCK_COMMENT)
    @JvmField val NUMBER = createTextAttributesKey("PO_NUMBER", D.NUMBER)
    @JvmField val BRACKETS = createTextAttributesKey("PO_BRACKETS", D.BRACKETS)
    @JvmField val BAD_CHARACTER = createTextAttributesKey("PO_BAD_CHARACTER", HighlighterColors.BAD_CHARACTER)
}

class PoSyntaxHighlighter : SyntaxHighlighterBase() {
    override fun getHighlightingLexer() = PoLexer()

    override fun getTokenHighlights(tokenType: IElementType?): Array<TextAttributesKey> = pack(
        when (tokenType) {
            T.MSGCTXT, T.MSGID, T.MSGID_PLURAL, T.MSGSTR -> PoColors.KEYWORD
            T.STRING -> PoColors.STRING
            T.COMMENT -> PoColors.COMMENT
            T.EXTRACTED_COMMENT -> PoColors.EXTRACTED_COMMENT
            T.REFERENCE -> PoColors.REFERENCE
            T.FLAGS -> PoColors.FLAGS
            T.PREVIOUS -> PoColors.PREVIOUS
            T.OBSOLETE -> PoColors.OBSOLETE
            T.NUMBER -> PoColors.NUMBER
            T.LBRACKET, T.RBRACKET -> PoColors.BRACKETS
            T.BAD_CHARACTER -> PoColors.BAD_CHARACTER
            else -> null
        }
    )
}

class PoSyntaxHighlighterFactory : SyntaxHighlighterFactory() {
    override fun getSyntaxHighlighter(project: Project?, virtualFile: VirtualFile?) = PoSyntaxHighlighter()
}

class PoColorSettingsPage : ColorSettingsPage {
    override fun getIcon() = PoIcons.FILE
    override fun getHighlighter() = PoSyntaxHighlighter()
    override fun getDisplayName() = "Gettext PO"
    override fun getColorDescriptors(): Array<ColorDescriptor> = ColorDescriptor.EMPTY_ARRAY
    override fun getAdditionalHighlightingTagToDescriptorMap() = mapOf("esc" to PoColors.ESCAPE, "ph" to PoColors.PLACEHOLDER)

    override fun getAttributeDescriptors() = arrayOf(
        AttributesDescriptor("Keyword", PoColors.KEYWORD),
        AttributesDescriptor("String", PoColors.STRING),
        AttributesDescriptor("String//Escape sequence", PoColors.ESCAPE),
        AttributesDescriptor("String//Format placeholder", PoColors.PLACEHOLDER),
        AttributesDescriptor("Comments//Translator comment", PoColors.COMMENT),
        AttributesDescriptor("Comments//Extracted comment", PoColors.EXTRACTED_COMMENT),
        AttributesDescriptor("Comments//Reference", PoColors.REFERENCE),
        AttributesDescriptor("Comments//Flags", PoColors.FLAGS),
        AttributesDescriptor("Comments//Previous msgid", PoColors.PREVIOUS),
        AttributesDescriptor("Comments//Obsolete entry", PoColors.OBSOLETE),
        AttributesDescriptor("Plural index", PoColors.NUMBER),
        AttributesDescriptor("Brackets", PoColors.BRACKETS),
        AttributesDescriptor("Bad character", PoColors.BAD_CHARACTER),
    )

    override fun getDemoText() = """
        # Translator comment
        #. Comment extracted from source code
        #: app/views.py:42 app/models.py:7
        #, fuzzy, python-format
        #| msgid "Hello, %(name)s"
        msgctxt "greeting"
        msgid "Hello, <ph>%(user)s</ph>!<esc>\n</esc>"
        msgstr "Привет, <ph>%(user)s</ph>!<esc>\n</esc>"

        msgid "<ph>{count}</ph> file"
        msgid_plural "<ph>{count}</ph> files"
        msgstr[0] "<ph>{count}</ph> файл"
        msgstr[1] "<ph>{count}</ph> файла"
        msgstr[2] "<ph>{count}</ph> файлов"

        #~ msgid "Obsolete"
        #~ msgstr "Устаревшее"
    """.trimIndent()
}
