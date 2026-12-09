package com.nikitin.poedit.editor

import com.intellij.openapi.editor.Document
import com.nikitin.poedit.model.PoCatalogParser
import com.nikitin.poedit.model.PoWriter

/** In-place edits of a PO document that touch only the message being changed or added. */
object PoDocumentEdits {

    /**
     * Sets translations and the fuzzy flag of the message with the given key. Must run inside a write command.
     * @return false if the message wasn't found or nothing changed.
     */
    fun setTranslation(document: Document, key: String, translations: List<String>, fuzzy: Boolean): Boolean {
        // Re-read the document so offsets are exact even if it was edited elsewhere meanwhile.
        val msg = PoCatalogParser.parse(document.immutableCharSequence)[key] ?: return false
        val newTranslations = if (msg.isPlural) translations else translations.take(1)
        val newFlags = msg.flags.filter { it != "fuzzy" }.let { if (fuzzy) listOf("fuzzy") + it else it }
        if (msg.msgstr == newTranslations && msg.flags == newFlags) return false

        // Edit from the end of the entry backwards so earlier offsets stay valid.
        val block = PoWriter.msgstrBlock(newTranslations, msg.isPlural)
        val msgstrRange = msg.msgstrRange
        if (msgstrRange != null) document.replaceString(msgstrRange.startOffset, msgstrRange.endOffset, block)
        else document.insertString(msg.range.endOffset, "\n" + block)

        // Like Poedit/msgmerge: the previous source text is only meaningful while the translation needs review.
        val previousRange = msg.previousRange
        if (!fuzzy && previousRange != null) {
            document.deleteString(previousRange.startOffset, minOf(previousRange.endOffset + 1, document.textLength))
        }

        if (msg.flags != newFlags) {
            val flagsRange = msg.flagsRange
            when {
                flagsRange != null && newFlags.isEmpty() ->
                    document.deleteString(flagsRange.startOffset, minOf(flagsRange.endOffset + 1, document.textLength))
                flagsRange != null -> document.replaceString(flagsRange.startOffset, flagsRange.endOffset, PoWriter.flagsLine(newFlags))
                else -> document.insertString(msg.flagsInsertOffset, PoWriter.flagsLine(newFlags) + "\n")
            }
        }
        return true
    }

    /**
     * Adds an untranslated message after the last one (before obsolete `#~` entries). Must run inside a write command.
     * @return false if the catalog already has a message with this context and msgid.
     */
    fun addMessage(document: Document, msgctxt: String?, msgid: String, msgidPlural: String?): Boolean {
        val catalog = PoCatalogParser.parse(document.immutableCharSequence)
        if (catalog.find(msgid, msgctxt) != null) return false
        val forms = if (msgidPlural != null) catalog.pluralCount else 1
        val entry = PoWriter.entry(msgctxt, msgid, msgidPlural, List(forms) { "" })
        val last = catalog.messages.lastOrNull()
        if (last != null) {
            document.insertString(last.range.endOffset, "\n\n" + entry)
        } else {
            val text = document.immutableCharSequence
            val separator = when {
                text.isBlank() -> ""
                text.endsWith("\n\n") -> ""
                text.endsWith("\n") -> "\n"
                else -> "\n\n"
            }
            document.insertString(text.length, separator + entry + "\n")
        }
        return true
    }

    /**
     * Deletes the message with the given key together with its comments and the blank line after it.
     * Must run inside a write command.
     * @return false if the message wasn't found.
     */
    fun deleteMessage(document: Document, key: String): Boolean {
        val msg = PoCatalogParser.parse(document.immutableCharSequence)[key] ?: return false
        val text = document.immutableCharSequence
        var start = msg.range.startOffset
        var end = msg.range.endOffset
        while (end < text.length && text[end] == '\n') end++
        // The last entry of the file: drop the blank line before it instead, keeping the final line break.
        if (end == text.length) {
            while (start >= 2 && text[start - 1] == '\n' && text[start - 2] == '\n') start--
        }
        document.deleteString(start, end)
        return true
    }
}
