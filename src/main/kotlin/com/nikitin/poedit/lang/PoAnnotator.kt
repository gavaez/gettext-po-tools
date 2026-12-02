package com.nikitin.poedit.lang

import com.intellij.lang.annotation.AnnotationHolder
import com.intellij.lang.annotation.Annotator
import com.intellij.lang.annotation.HighlightSeverity
import com.intellij.psi.PsiElement
import com.nikitin.poedit.model.PoMessage
import com.nikitin.poedit.psi.PoEntry
import com.nikitin.poedit.psi.PoField

/**
 * Highlights escapes and format placeholders inside strings, reports unterminated strings
 * and placeholders that differ between the source text and its translation.
 */
class PoAnnotator : Annotator {
    override fun annotate(element: PsiElement, holder: AnnotationHolder) {
        when (element) {
            is PoField -> annotateField(element, holder)
            is PoEntry -> annotateEntry(element, holder)
        }
    }

    private fun annotateField(field: PoField, holder: AnnotationHolder) {
        val formats = PoMessage.formatFlags((field.parent as? PoEntry)?.flags.orEmpty())
        for (string in field.strings) {
            val text = string.text
            val offset = string.textRange.startOffset
            if (!PoStrings.isTerminated(text)) {
                holder.newAnnotation(HighlightSeverity.ERROR, "Unterminated string").range(string).create()
            }
            for (r in PoFormat.escapes(text)) {
                holder.newSilentAnnotation(HighlightSeverity.INFORMATION).range(r.shiftRight(offset)).textAttributes(PoColors.ESCAPE).create()
            }
            if (formats.isNotEmpty()) {
                for (r in PoFormat.placeholderRanges(text, formats)) {
                    holder.newSilentAnnotation(HighlightSeverity.INFORMATION).range(r.shiftRight(offset)).textAttributes(PoColors.PLACEHOLDER).create()
                }
            }
        }
    }

    private fun annotateEntry(entry: PoEntry, holder: AnnotationHolder) {
        val formats = PoMessage.formatFlags(entry.flags)
        if (formats.isEmpty() || entry.isFuzzy) return
        val msgid = entry.msgid ?: return
        val plural = entry.msgidPlural
        val source = PoFormat.placeholders(msgid, formats) + plural?.let { PoFormat.placeholders(it, formats) }.orEmpty()
        val sourceSet = source.toSet()

        for (field in entry.msgstrFields) {
            val value = field.value
            if (value.isEmpty()) continue
            val target = PoFormat.placeholders(value, formats)
            val unknown = target.filter { it !in sourceSet }.distinct()
            if (unknown.isNotEmpty()) {
                holder.newAnnotation(HighlightSeverity.ERROR, "Placeholder not present in the source text: ${unknown.joinToString()}")
                    .range(field).create()
                continue
            }
            // A singular form of a plural message may legitimately omit the count placeholder.
            if (plural == null) {
                val missing = PoFormat.placeholders(msgid, formats).filter { it !in target }.distinct()
                if (missing.isNotEmpty()) {
                    holder.newAnnotation(HighlightSeverity.WARNING, "Translation is missing placeholder(s): ${missing.joinToString()}")
                        .range(field).create()
                }
            }
        }
    }
}
