package com.nikitin.poedit.compile

import com.nikitin.poedit.model.PoCatalog

enum class JsonFormat(val title: String) {
    /** `{"msgid": "msgstr", "ctx\u0004msgid": "...", "plural msgid": ["form0", "form1"]}` */
    FLAT("Flat key → translation"),
    /** Jed 1.x / gettext.js locale data, as used by WordPress and many JS gettext libraries. */
    JED("Jed / gettext.js"),
    /** `{"context": {"msgid": "msgstr"}}`, messages without context go under `""`. */
    NESTED_CONTEXT("Grouped by context");

    override fun toString() = title
}

/** Converts a PO catalog to JSON. Fuzzy and untranslated messages are omitted unless requested. */
object JsonExporter {

    fun export(catalog: PoCatalog, format: JsonFormat, domain: String, includeFuzzy: Boolean = false): String {
        val messages = catalog.translatable.filter { it.isUsable(includeFuzzy) }
        val json = Json()
        when (format) {
            JsonFormat.FLAT -> json.obj {
                for (msg in messages) {
                    key(msg.key)
                    if (msg.isPlural) array(msg.msgstr) else string(msg.msgstr.first())
                }
            }
            JsonFormat.JED -> json.obj {
                key("domain"); string(domain)
                key("locale_data"); obj {
                    key(domain); obj {
                        key(""); obj {
                            key("domain"); string(domain)
                            key("lang"); string(catalog.language.orEmpty())
                            key("plural_forms"); string(catalog.pluralForms ?: "nplurals=2; plural=(n != 1);")
                        }
                        for (msg in messages) {
                            key(msg.key); array(msg.msgstr)
                        }
                    }
                }
            }
            JsonFormat.NESTED_CONTEXT -> json.obj {
                for ((context, group) in messages.groupBy { it.msgctxt.orEmpty() }) {
                    key(context); obj {
                        for (msg in group) {
                            key(msg.msgid)
                            if (msg.isPlural) array(msg.msgstr) else string(msg.msgstr.first())
                        }
                    }
                }
            }
        }
        return json.toString() + "\n"
    }

    /** Minimal pretty-printing JSON writer. */
    private class Json {
        private val sb = StringBuilder()
        private var indent = 0
        private val firstInScope = ArrayDeque<Boolean>()

        fun obj(body: Json.() -> Unit) {
            sb.append('{'); indent++; firstInScope.addLast(true)
            body()
            indent--
            if (!firstInScope.removeLast()) newline()
            sb.append('}')
        }

        fun key(name: String) {
            if (!firstInScope.last()) sb.append(',')
            firstInScope[firstInScope.lastIndex] = false
            newline(); quote(name); sb.append(": ")
        }

        fun string(value: String) = quote(value)

        fun array(values: List<String>) {
            sb.append('[')
            values.forEachIndexed { i, v -> if (i > 0) sb.append(", "); quote(v) }
            sb.append(']')
        }

        private fun newline() {
            sb.append('\n'); repeat(indent) { sb.append("  ") }
        }

        private fun quote(s: String) {
            sb.append('"')
            for (c in s) when {
                c == '"' -> sb.append("\\\"")
                c == '\\' -> sb.append("\\\\")
                c == '\n' -> sb.append("\\n")
                c == '\r' -> sb.append("\\r")
                c == '\t' -> sb.append("\\t")
                c < ' ' -> sb.append(String.format("\\u%04x", c.code))
                else -> sb.append(c)
            }
            sb.append('"')
        }

        override fun toString() = sb.toString()
    }
}
