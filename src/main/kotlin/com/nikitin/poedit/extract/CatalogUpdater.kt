package com.nikitin.poedit.extract

import com.nikitin.poedit.model.PoCatalogParser
import com.nikitin.poedit.model.PoMessage
import com.nikitin.poedit.model.PoWriter

/** A message found in source code. */
data class ExtractedMessage(
    val msgctxt: String?,
    val msgid: String,
    val msgidPlural: String?,
    val references: List<String>,
    val extractedComments: List<String>,
    val flags: List<String>,
) {
    val key: String get() = PoMessage.key(msgctxt, msgid)
}

/**
 * Creates or updates a catalog from extracted messages, like `xgettext` + `msgmerge`:
 * translations of kept messages are preserved, new messages are added untranslated,
 * translated messages that disappeared from the code become obsolete (`#~`) and are revived when they come back.
 */
object CatalogUpdater {

    data class Result(val text: String, val total: Int, val added: Int, val obsoleted: Int, val fuzzyMatched: Int = 0)

    /** Header parameters used only when the catalog is created from scratch. */
    data class NewHeader(val project: String, val language: String?, val date: String)

    /**
     * @param fuzzyMatching give new messages the translation of a similar message that disappeared from the code
     *   (marked fuzzy, with the old source text in `#|` lines), like msgmerge does
     */
    fun update(
        oldText: String,
        messages: List<ExtractedMessage>,
        template: Boolean,
        newHeader: NewHeader,
        fuzzyMatching: Boolean = true,
    ): Result {
        val old = PoCatalogParser.parse(oldText)
        val obsoleteBlocks = obsoleteBlocks(oldText)
        val revivable = obsoleteBlocks.associate { (key, message, _) -> key to message }
        val pluralCount = if (template) 2 else old.pluralCount.takeIf { old.pluralForms != null }
            ?: PluralForms.forLanguage(newHeader.language.orEmpty()).let { Regex("""nplurals=(\d+)""").find(it)!!.groupValues[1].toInt() }

        val extractedKeys = messages.mapTo(HashSet()) { it.key }
        val exact = messages.associate { msg -> msg.key to (old[msg.key] ?: revivable[msg.key]) }
        val gone = old.messages.filter { !it.isHeader && it.key !in extractedKeys && it.msgstr.any(String::isNotEmpty) }
        val fuzzy = if (fuzzyMatching && !template) FuzzyMatcher.match(messages.filter { exact[it.key] == null }, gone) else emptyMap()

        val parts = ArrayList<String>()
        parts += old.header?.let { header ->
            oldText.substring(header.range.startOffset, header.range.endOffset)
                .replace(Regex("""("POT-Creation-Date: )[^\\"]*(\\n")"""), "$1${newHeader.date}$2")
        } ?: header(newHeader, template)

        var added = 0
        for (msg in messages) {
            val match = fuzzy[msg.key]
            val previous = exact[msg.key] ?: match
            if (exact[msg.key] == null) added++
            val translations = when {
                template -> List(if (msg.msgidPlural != null) 2 else 1) { "" }
                previous == null -> List(if (msg.msgidPlural != null) pluralCount else 1) { "" }
                msg.msgidPlural == null -> listOf(previous.msgstr.firstOrNull().orEmpty())
                else -> List(maxOf(pluralCount, previous.msgstr.size)) { previous.msgstr.getOrNull(it).orEmpty() }
            }
            val keptFlags = previous?.flags.orEmpty().filter { !it.endsWith("-format") }.filter { !template || it != "fuzzy" }
            val flags = (if (match != null) listOf("fuzzy") + keptFlags else keptFlags) + msg.flags
            parts += PoWriter.entry(
                msg.msgctxt, msg.msgid, msg.msgidPlural, translations,
                translatorComments = previous?.translatorComments.orEmpty(),
                extractedComments = msg.extractedComments,
                references = msg.references,
                flags = flags.distinct(),
                previous = when {
                    match != null -> PoMessage.Previous(match.msgctxt, match.msgid, match.msgidPlural)
                    previous != null && previous.isFuzzy && !template -> previous.previous
                    else -> null
                },
            )
        }

        var obsoleted = 0
        if (!template) {
            val reused = fuzzy.values.toSet()
            for (msg in gone) {
                if (msg in reused) continue
                obsoleted++
                parts += PoWriter.entry(
                    msg.msgctxt, msg.msgid, msg.msgidPlural, msg.msgstr,
                    translatorComments = msg.translatorComments, flags = msg.flags, obsolete = true,
                )
            }
            obsoleteBlocks.filter { (key, _, _) -> key !in extractedKeys }.forEach { (_, _, text) -> parts += text }
        }

        return Result(parts.joinToString("\n\n") + "\n", messages.size, added - fuzzy.size, obsoleted, fuzzy.size)
    }

    private fun header(h: NewHeader, template: Boolean): String {
        val fields = buildList {
            add("Project-Id-Version: ${h.project}")
            add("Report-Msgid-Bugs-To: ")
            add("POT-Creation-Date: ${h.date}")
            add("PO-Revision-Date: ${if (template) "YEAR-MO-DA HO:MI+ZONE" else h.date}")
            add("Last-Translator: ")
            add("Language-Team: ")
            if (!template) add("Language: ${h.language.orEmpty()}")
            add("MIME-Version: 1.0")
            add("Content-Type: text/plain; charset=UTF-8")
            add("Content-Transfer-Encoding: 8bit")
            add("Plural-Forms: " + if (template) "nplurals=INTEGER; plural=EXPRESSION;" else PluralForms.forLanguage(h.language.orEmpty()))
            add("X-Generator: Gettext PO Tools")
        }
        val title = if (template) "# Translation template for ${h.project}." else "# ${h.language} translation for ${h.project}."
        return title + "\n" + (if (template) "#, fuzzy\n" else "") +
            "msgid \"\"\nmsgstr \"\"\n" + fields.joinToString("\n") { "\"$it\\n\"" }
    }

    /** Existing `#~` entries: their key, the message parsed from them, and the original text. */
    private fun obsoleteBlocks(text: String): List<Triple<String, PoMessage, String>> =
        text.split(Regex("""\n\s*\n""")).mapNotNull { block ->
            val lines = block.trim('\n').lines()
            if (lines.none { it.startsWith("#~") } || lines.any { !it.startsWith("#") }) return@mapNotNull null
            val unwrapped = lines.joinToString("\n") { if (it.startsWith("#~")) it.removePrefix("#~").removePrefix(" ") else it }
            val message = PoCatalogParser.parse(unwrapped).messages.firstOrNull() ?: return@mapNotNull null
            Triple(message.key, message, block.trim('\n'))
        }
}

