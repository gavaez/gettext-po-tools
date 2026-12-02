package com.nikitin.poedit.editor

import com.intellij.openapi.editor.Document
import com.nikitin.poedit.model.PoCatalogParser
import com.nikitin.poedit.model.PoWriter

/** In-place edits of a PO document that rewrite only the `msgstr` block and the `#,` line of one message. */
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
}
