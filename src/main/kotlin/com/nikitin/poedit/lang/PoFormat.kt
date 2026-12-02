package com.nikitin.poedit.lang

import com.intellij.openapi.util.TextRange

/** Placeholders and escape sequences inside PO string literals. */
object PoFormat {
    // %(name)s, %-5.2f, %%, {name}, {0}, {name!r:>10}
    private val PRINTF = Regex("""%(?:\([^)]*\))?[#0 +\-]*(?:\*|\d+)?(?:\.(?:\*|\d+))?[hlLqjzt]*[diouxXeEfFgGcrsa%]""")
    private val BRACE = Regex("""\{[A-Za-z_0-9.\[\]]*(?:![rsa])?(?::[^{}]*)?}""")
    private val ESCAPE = Regex("""\\(?:[ntrabfv"\\]|x[0-9a-fA-F]{1,2}|[0-7]{1,3})""")

    fun escapes(literal: CharSequence): Sequence<TextRange> =
        ESCAPE.findAll(literal).map { TextRange(it.range.first, it.range.last + 1) }

    fun placeholderRanges(literal: CharSequence, formats: Collection<String>): Sequence<TextRange> =
        regexes(formats).flatMap { r -> r.findAll(literal).filter { it.value != "%%" } }
            .map { TextRange(it.range.first, it.range.last + 1) }

    fun placeholders(value: String, formats: Collection<String>): List<String> =
        regexes(formats).flatMap { r -> r.findAll(value).map { it.value } }.filter { it != "%%" && it != "{{" }.toList()

    private fun regexes(formats: Collection<String>): Sequence<Regex> = sequence {
        val brace = formats.any { it.contains("brace") }
        val printf = formats.any { !it.contains("brace") }
        if (printf || formats.isEmpty()) yield(PRINTF)
        if (brace) yield(BRACE)
    }
}
