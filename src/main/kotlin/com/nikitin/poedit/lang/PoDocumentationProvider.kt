package com.nikitin.poedit.lang

import com.intellij.lang.documentation.AbstractDocumentationProvider
import com.intellij.lang.documentation.DocumentationMarkup
import com.intellij.psi.PsiElement
import com.nikitin.poedit.psi.PoCatalogIndex
import com.nikitin.poedit.psi.PoEntry
import com.nikitin.poedit.psi.PoFile

/** Shows the translations of a message in every catalog of the project, e.g. when hovering `_("text")` in Python. */
class PoDocumentationProvider : AbstractDocumentationProvider() {
    override fun generateDoc(element: PsiElement?, originalElement: PsiElement?): String? {
        val entry = element as? PoEntry ?: return null
        val msgid = entry.msgid ?: return null
        val sb = StringBuilder()
        sb.append(DocumentationMarkup.DEFINITION_START)
        entry.msgctxt?.let { sb.append("<i>").append(esc(it)).append("</i> ") }
        sb.append(esc(msgid))
        entry.msgidPlural?.let { sb.append("<br/>").append(esc(it)) }
        sb.append(DocumentationMarkup.DEFINITION_END)

        sb.append(DocumentationMarkup.SECTIONS_START)
        for (file in PoCatalogIndex.translations(entry.project)) {
            val match = file.entriesByKey[entry.key]?.firstOrNull()
            val text = when {
                match == null -> "<i>missing</i>"
                match.msgstr.all { it.isEmpty() } -> "<i>untranslated</i>"
                else -> match.msgstr.joinToString("<br/>") { esc(it) } + if (match.isFuzzy) " <i>(fuzzy)</i>" else ""
            }
            sb.append(DocumentationMarkup.SECTION_HEADER_START).append(esc(file.locale)).append(":")
                .append(DocumentationMarkup.SECTION_SEPARATOR).append(text).append(DocumentationMarkup.SECTION_END)
        }
        sb.append(DocumentationMarkup.SECTIONS_END)

        val comments = entry.extractedComments
        if (comments.isNotEmpty()) {
            sb.append(DocumentationMarkup.CONTENT_START).append(comments.joinToString("<br/>") { esc(it) }).append(DocumentationMarkup.CONTENT_END)
        }
        return sb.toString()
    }

    override fun getQuickNavigateInfo(element: PsiElement?, originalElement: PsiElement?): String? {
        val entry = element as? PoEntry ?: return null
        val file = entry.containingFile as? PoFile ?: return null
        return "${esc(file.locale)}: ${esc(entry.msgstr.firstOrNull().orEmpty())}"
    }

    private fun esc(s: String) = PoStrings.toHtml(s)
}
