package com.nikitin.poedit

import com.nikitin.poedit.editor.WordDiff
import com.nikitin.poedit.editor.WordDiff.Chunk
import com.nikitin.poedit.editor.WordDiff.Op
import com.nikitin.poedit.extract.CatalogUpdater
import com.nikitin.poedit.extract.ExtractedMessage
import com.nikitin.poedit.extract.FuzzyMatcher
import com.nikitin.poedit.model.PoCatalogParser
import com.nikitin.poedit.model.PoMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FuzzyMatchingTest {
    private val header = CatalogUpdater.NewHeader("Demo", "ru", "2026-11-10 12:00+0000")

    private val old = """
        |msgid ""
        |msgstr ""
        |"Language: ru\n"
        |"Content-Type: text/plain; charset=UTF-8\n"
        |"Plural-Forms: nplurals=3; plural=(n%10==1 && n%100!=11 ? 0 : n%10>=2 && n%10<=4 && (n%100<10 || n%100>=20) ? 1 : 2);\n"
        |
        |#. note
        |#, python-format
        |msgid "Proceed to chekout, %(name)s"
        |msgstr "Перейти к оформлению, %(name)s"
        |
        |msgid "Open"
        |msgstr "Открыть"
        |
        |msgctxt "menu"
        |msgid "Save file"
        |msgstr "Сохранить файл"
        |
        |msgid "Completely different text"
        |msgstr "Совсем другой текст"
        |""".trimMargin()

    private fun msg(msgid: String, ctxt: String? = null, flags: List<String> = emptyList()) =
        ExtractedMessage(ctxt, msgid, null, listOf("a.py:1"), emptyList(), flags)

    @Test
    fun typoFixKeepsTranslationAsFuzzy() {
        val result = CatalogUpdater.update(old, listOf(
            msg("Proceed to checkout, %(name)s", flags = listOf("python-format")),
            msg("Open file"),                // too different from "Open"
            msg("Save files"),               // similar to "Save file", but different context
            msg("Brand new message"),
        ), false, header)
        val catalog = PoCatalogParser.parse(result.text)

        val fixed = catalog.find("Proceed to checkout, %(name)s")!!
        assertEquals(listOf("Перейти к оформлению, %(name)s"), fixed.msgstr)
        assertEquals(listOf("fuzzy", "python-format"), fixed.flags)
        assertEquals(PoMessage.Previous(null, "Proceed to chekout, %(name)s", null), fixed.previous)
        assertTrue(result.text, result.text.contains("#, fuzzy, python-format\n#| msgid \"Proceed to chekout, %(name)s\"\nmsgid \"Proceed to checkout, %(name)s\""))

        assertEquals(listOf(""), catalog.find("Open file")!!.msgstr)
        assertEquals(listOf(""), catalog.find("Save files")!!.msgstr)
        assertFalse("matched message is not obsoleted", result.text.contains("#~ msgid \"Proceed to chekout"))
        assertTrue(result.text.contains("#~ msgid \"Open\""))
        assertTrue(result.text.contains("#~ msgctxt \"menu\"\n#~ msgid \"Save file\""))

        assertEquals(1, result.fuzzyMatched)
        assertEquals(3, result.added)
        assertEquals(3, result.obsoleted)
        GettextTools.assertValidForMsgfmt(result.text)
    }

    @Test
    fun canBeDisabled() {
        val result = CatalogUpdater.update(old, listOf(msg("Proceed to checkout, %(name)s")), false, header, fuzzyMatching = false)
        assertEquals(listOf(""), PoCatalogParser.parse(result.text).find("Proceed to checkout, %(name)s")!!.msgstr)
        assertEquals(0, result.fuzzyMatched)
    }

    @Test
    fun previousTextSurvivesNextUpdateWhileFuzzy() {
        val first = CatalogUpdater.update(old, listOf(msg("Proceed to checkout, %(name)s")), false, header).text
        val second = PoCatalogParser.parse(CatalogUpdater.update(first, listOf(msg("Proceed to checkout, %(name)s")), false, header).text)
        assertEquals("Proceed to chekout, %(name)s", second.find("Proceed to checkout, %(name)s")!!.previous!!.msgid)
    }

    @Test
    fun bestPairsWin() {
        val candidates = PoCatalogParser.parse("msgid \"Delete item\"\nmsgstr \"a\"\n\nmsgid \"Delete items\"\nmsgstr \"b\"\n").messages
        val matches = FuzzyMatcher.match(listOf(msg("Delete itemz"), msg("Delete items!")), candidates)
        assertEquals("Delete item", matches["Delete itemz"]!!.msgid)
        assertEquals("Delete items", matches["Delete items!"]!!.msgid)
        assertTrue(FuzzyMatcher.similarity("Open", "Open file") < FuzzyMatcher.THRESHOLD)
    }

    @Test
    fun parsesPreviousFields() {
        val m = PoCatalogParser.parse("#, fuzzy\n#| msgctxt \"a\"\n#| msgid \"\"\n#| \"Old \"\n#| \"text\"\nmsgctxt \"a\"\nmsgid \"New text\"\nmsgstr \"x\"\n").messages.single()
        assertEquals(PoMessage.Previous("a", "Old text", null), m.previous)
        assertNull(PoCatalogParser.parse("msgid \"a\"\nmsgstr \"b\"\n").messages.single().previous)
    }

    @Test
    fun wordDiff() {
        assertEquals(
            listOf(Chunk(Op.SAME, "Proceed to "), Chunk(Op.REMOVED, "chekout"), Chunk(Op.ADDED, "checkout"), Chunk(Op.SAME, " now")),
            WordDiff.diff("Proceed to chekout now", "Proceed to checkout now"),
        )
        assertEquals(listOf(Chunk(Op.SAME, "Save"), Chunk(Op.ADDED, " all")), WordDiff.diff("Save", "Save all"))
    }
}
