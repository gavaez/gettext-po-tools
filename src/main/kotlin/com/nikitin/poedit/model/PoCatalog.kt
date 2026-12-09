package com.nikitin.poedit.model

import com.intellij.openapi.util.TextRange

/** A single message of a PO catalog together with the text ranges it occupies in the source document. */
class PoMessage(
    val msgctxt: String?,
    val msgid: String,
    val msgidPlural: String?,
    val msgstr: List<String>,
    val translatorComments: List<String>,
    val extractedComments: List<String>,
    val references: List<String>,
    val flags: List<String>,
    /** Whole entry, from the first comment to the end of the last msgstr string. */
    val range: TextRange,
    /** The `#,` line, if present. */
    val flagsRange: TextRange?,
    /** Where a `#,` line has to be inserted when the entry has none. */
    val flagsInsertOffset: Int,
    /** From the first `msgstr` keyword to the end of the last msgstr string; null if the entry has no msgstr. */
    val msgstrRange: TextRange?,
    /** Source text before the last change (`#| msgid ...`), written by msgmerge or fuzzy matching. */
    val previous: Previous? = null,
    /** The `#|` lines, if present. */
    val previousRange: TextRange? = null,
) {
    data class Previous(val msgctxt: String?, val msgid: String, val msgidPlural: String?)

    val key: String get() = key(msgctxt, msgid)
    val isHeader: Boolean get() = msgid.isEmpty() && msgctxt == null
    val isPlural: Boolean get() = msgidPlural != null
    val isFuzzy: Boolean get() = "fuzzy" in flags

    val status: Status get() = Status.of(msgstr, isFuzzy)

    /** Whether the translation goes into compiled/exported output (fuzzy ones only on request). */
    fun isUsable(includeFuzzy: Boolean) = status == Status.TRANSLATED || includeFuzzy && status == Status.FUZZY

    enum class Status {
        TRANSLATED, FUZZY, UNTRANSLATED;

        companion object {
            fun of(msgstr: List<String>, fuzzy: Boolean) = when {
                msgstr.isEmpty() || msgstr.any { it.isEmpty() } -> UNTRANSLATED
                fuzzy -> FUZZY
                else -> TRANSLATED
            }
        }
    }

    companion object {
        /** Catalog key of a message: gettext joins context and msgid with EOT. */
        fun key(msgctxt: String?, msgid: String) = if (msgctxt == null) msgid else "$msgctxt\u0004$msgid"

        /** Flags of a `#, fuzzy, python-format` comment line. */
        fun parseFlags(line: CharSequence): List<String> =
            line.drop(2).split(',').map { it.trim() }.filter { it.isNotEmpty() }

        /** Format flags such as `python-format`, `python-brace-format`, `c-format` (not `no-c-format`). */
        fun formatFlags(flags: List<String>) = flags.filter { it.endsWith("-format") && !it.startsWith("no-") }
    }
}

class PoCatalog(val messages: List<PoMessage>) {
    val header: PoMessage? = messages.firstOrNull { it.isHeader }
    val translatable: List<PoMessage> get() = messages.filter { !it.isHeader }

    val headers: Map<String, String> by lazy {
        val text = header?.msgstr?.firstOrNull() ?: return@lazy emptyMap()
        text.lines().mapNotNull { line ->
            val colon = line.indexOf(':')
            if (colon <= 0) null else line.substring(0, colon).trim() to line.substring(colon + 1).trim()
        }.toMap()
    }

    val language: String? get() = headers["Language"]?.takeIf { it.isNotBlank() }
    val pluralForms: String? get() = headers["Plural-Forms"]

    val pluralCount: Int
        get() {
            val fromHeader = pluralForms?.let { NPLURALS.find(it)?.groupValues?.get(1)?.toIntOrNull() }
            return fromHeader ?: messages.filter { it.isPlural }.maxOfOrNull { it.msgstr.size } ?: 2
        }

    private val byKey: Map<String, PoMessage> by lazy {
        messages.filter { !it.isHeader }.reversed().associateBy { it.key }
    }

    /** First non-header message with this key. */
    operator fun get(key: String): PoMessage? = byKey[key]

    fun find(msgid: String, msgctxt: String? = null): PoMessage? = byKey[PoMessage.key(msgctxt, msgid)]

    /** The message whose text contains [offset], or the nearest one before it (in a blank line between messages). */
    fun messageAt(offset: Int): PoMessage? = messages.lastOrNull { it.range.startOffset <= offset }

    data class Stats(val total: Int, val translated: Int, val fuzzy: Int, val untranslated: Int)

    fun stats(): Stats {
        val list = translatable
        return Stats(
            list.size,
            list.count { it.status == PoMessage.Status.TRANSLATED },
            list.count { it.status == PoMessage.Status.FUZZY },
            list.count { it.status == PoMessage.Status.UNTRANSLATED },
        )
    }

    companion object {
        private val NPLURALS = Regex("""nplurals\s*=\s*(\d+)""")
    }
}
