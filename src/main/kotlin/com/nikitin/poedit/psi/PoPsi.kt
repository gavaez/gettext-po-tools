package com.nikitin.poedit.psi

import com.intellij.extapi.psi.ASTWrapperPsiElement
import com.intellij.extapi.psi.PsiFileBase
import com.intellij.icons.AllIcons
import com.intellij.lang.ASTNode
import com.intellij.navigation.ItemPresentation
import com.intellij.psi.FileViewProvider
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFileFactory
import com.intellij.psi.PsiNameIdentifierOwner
import com.intellij.psi.tree.IElementType
import com.intellij.psi.util.CachedValueProvider
import com.intellij.psi.util.CachedValuesManager
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.util.IncorrectOperationException
import com.nikitin.poedit.lang.PoFileType
import com.nikitin.poedit.lang.PoLanguage
import com.nikitin.poedit.lang.PoStrings
import com.nikitin.poedit.lang.PoTokenTypes
import com.nikitin.poedit.model.PoCatalog
import com.nikitin.poedit.model.PoCatalogParser
import com.nikitin.poedit.model.PoMessage
import com.nikitin.poedit.model.PoWriter
import javax.swing.Icon

class PoFile(viewProvider: FileViewProvider) : PsiFileBase(viewProvider, PoLanguage) {
    override fun getFileType() = PoFileType
    override fun toString() = "PO file"

    val entries: List<PoEntry> get() = PsiTreeUtil.getChildrenOfTypeAsList(this, PoEntry::class.java)

    /** Parsed catalog, cached until the file changes. */
    val catalog: PoCatalog
        get() = CachedValuesManager.getCachedValue(this) {
            CachedValueProvider.Result.create(PoCatalogParser.parse(text), this)
        }

    /** Entries by `msgctxt\u0004msgid` key, cached until the file changes. */
    val entriesByKey: Map<String, List<PoEntry>>
        get() = CachedValuesManager.getCachedValue(this) {
            CachedValueProvider.Result.create(entries.filter { it.msgid != null }.groupBy { it.key }, this)
        }

    /** Locale of the catalog: the `Language` header, or guessed from the path (`locale/ru/LC_MESSAGES/x.po`, `ru.po`). */
    val locale: String
        get() {
            catalog.language?.let { return it }
            val vf = virtualFile ?: originalFile.virtualFile ?: return name
            if (vf.parent?.name == "LC_MESSAGES") vf.parent.parent?.name?.let { return it }
            return vf.nameWithoutExtension
        }
}

class PoEntry(node: ASTNode) : ASTWrapperPsiElement(node), PsiNameIdentifierOwner {
    val fields: List<PoField> get() = PsiTreeUtil.getChildrenOfTypeAsList(this, PoField::class.java)

    private fun field(type: IElementType) = fields.firstOrNull { it.keywordType == type }

    val msgctxt: String? get() = field(PoTokenTypes.MSGCTXT)?.value
    val msgid: String? get() = field(PoTokenTypes.MSGID)?.value
    val msgidPlural: String? get() = field(PoTokenTypes.MSGID_PLURAL)?.value
    val msgstrFields: List<PoField> get() = fields.filter { it.keywordType == PoTokenTypes.MSGSTR }
    val msgstr: List<String> get() = msgstrFields.sortedBy { it.index }.map { it.value }
    val msgidField: PoField? get() = field(PoTokenTypes.MSGID)
    val msgidPluralField: PoField? get() = field(PoTokenTypes.MSGID_PLURAL)

    val flags: List<String>
        get() = node.getChildren(null).filter { it.elementType == PoTokenTypes.FLAGS }.flatMap { PoMessage.parseFlags(it.text) }

    val key: String get() = PoMessage.key(msgctxt, msgid.orEmpty())
    val isHeader: Boolean get() = msgid == "" && msgctxt == null
    val isFuzzy: Boolean get() = "fuzzy" in flags

    val status: PoMessage.Status get() = PoMessage.Status.of(msgstr, isFuzzy)

    val extractedComments: List<String>
        get() = node.getChildren(null).filter { it.elementType == PoTokenTypes.EXTRACTED_COMMENT }.map { it.text.drop(2).trim() }

    override fun getName(): String? = msgid
    /** Replaces the msgid; translations, context and comments are kept. */
    override fun setName(name: String): PsiElement {
        replaceField(msgidField ?: throw IncorrectOperationException("Entry has no msgid"),
            PoWriter.field("msgid", name) + "\nmsgstr \"\"\n")
        return this
    }

    /** Replaces the msgid_plural; translations are kept. */
    fun setMsgidPlural(value: String) {
        replaceField(msgidPluralField ?: throw IncorrectOperationException("Entry has no msgid_plural"),
            "msgid \"\"\n" + PoWriter.field("msgid_plural", value) + "\nmsgstr[0] \"\"\n")
    }

    /** Replaces [field] with the field of the same keyword parsed from [entryText]. */
    private fun replaceField(field: PoField, entryText: String) {
        val dummy = PsiFileFactory.getInstance(project).createFileFromText("dummy.po", PoFileType, entryText) as PoFile
        val newField = dummy.entries.first().fields.firstOrNull { it.keywordType == field.keywordType }
            ?: throw IncorrectOperationException("Cannot create ${field.keywordType}")
        field.replace(newField)
    }

    /** The first string of `msgid`: placing the caret there targets this entry, e.g. for Find Usages. */
    override fun getNameIdentifier(): PsiElement? = msgidField?.strings?.firstOrNull()
    override fun getTextOffset(): Int = nameIdentifier?.textOffset ?: super.getTextOffset()

    override fun getPresentation(): ItemPresentation = object : ItemPresentation {
        override fun getPresentableText(): String {
            val id = if (isHeader) "[header]" else shorten(msgid.orEmpty())
            return msgctxt?.let { "[$it] $id" } ?: id
        }
        override fun getLocationString(): String? =
            if (isHeader) null else msgstr.firstOrNull()?.takeIf { it.isNotEmpty() }?.let { "→ " + shorten(it) }
        override fun getIcon(unused: Boolean): Icon = statusIcon(status)
    }

    companion object {
        fun shorten(s: String, max: Int = 60): String {
            val oneLine = s.replace('\n', '⏎')
            return if (oneLine.length <= max) oneLine else oneLine.take(max - 1) + "…"
        }

        fun statusIcon(status: PoMessage.Status): Icon = when (status) {
            PoMessage.Status.TRANSLATED -> AllIcons.RunConfigurations.TestPassed
            PoMessage.Status.FUZZY -> AllIcons.General.Warning
            PoMessage.Status.UNTRANSLATED -> AllIcons.RunConfigurations.TestIgnored
        }
    }
}

class PoField(node: ASTNode) : ASTWrapperPsiElement(node) {
    val keywordType: IElementType? get() = node.firstChildNode?.elementType

    val index: Int get() = node.findChildByType(PoTokenTypes.NUMBER)?.text?.toIntOrNull() ?: 0

    val strings: List<PsiElement>
        get() = node.getChildren(null).filter { it.elementType == PoTokenTypes.STRING }.map { it.psi }

    val value: String get() = strings.joinToString("") { PoStrings.unquote(it.text) }
}
