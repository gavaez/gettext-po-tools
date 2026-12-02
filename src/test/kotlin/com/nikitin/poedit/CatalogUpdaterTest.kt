package com.nikitin.poedit

import com.nikitin.poedit.extract.CatalogUpdater
import com.nikitin.poedit.extract.ExtractedMessage
import com.nikitin.poedit.model.PoCatalogParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogUpdaterTest {
    private val header = CatalogUpdater.NewHeader("Demo", "ru", "2026-11-10 12:00+0000")

    private fun msg(msgid: String, plural: String? = null, ctxt: String? = null, refs: List<String> = listOf("a.py:1"), flags: List<String> = emptyList()) =
        ExtractedMessage(ctxt, msgid, plural, refs, emptyList(), flags)

    @Test
    fun createsNewTranslation() {
        val result = CatalogUpdater.update("", listOf(msg("Hello, %(name)s!", flags = listOf("python-format")), msg("%d file", "%d files"), msg("Open", ctxt = "menu")), false, header)
        val catalog = PoCatalogParser.parse(result.text)
        assertEquals("ru", catalog.language)
        assertEquals(3, catalog.pluralCount)
        assertEquals(3, catalog.find("%d file")!!.msgstr.size)
        assertEquals(listOf("python-format"), catalog.find("Hello, %(name)s!")!!.flags)
        assertEquals(listOf("a.py:1"), catalog.find("Open", "menu")!!.references)
        assertEquals(3, result.added)
        GettextTools.assertValidForMsgfmt(result.text)
    }

    @Test
    fun createsTemplate() {
        val result = CatalogUpdater.update("", listOf(msg("%d file", "%d files")), true, header)
        assertTrue(result.text.contains("\"Plural-Forms: nplurals=INTEGER; plural=EXPRESSION;\\n\""))
        assertTrue(result.text.contains("msgstr[0] \"\"\nmsgstr[1] \"\""))
        GettextTools.assertValidForMsgfmt(result.text, ".pot")
    }

    @Test
    fun mergesIntoExistingCatalog() {
        val old = """
            |# Russian.
            |msgid ""
            |msgstr ""
            |"Language: ru\n"
            |"POT-Creation-Date: 2020-01-01 00:00+0000\n"
            |"Plural-Forms: nplurals=3; plural=(n%10==1 && n%100!=11 ? 0 : n%10>=2 && n%10<=4 && (n%100<10 || n%100>=20) ? 1 : 2);\n"
            |
            |# keep this comment
            |#: old.py:5
            |#, fuzzy
            |msgid "Kept"
            |msgstr "Сохранено"
            |
            |msgid "Removed but translated"
            |msgstr "Удалено"
            |
            |msgid "Removed untranslated"
            |msgstr ""
            |
            |#~ msgid "Revived"
            |#~ msgstr "Возрождено"
            |
            |#~ msgid "Long gone"
            |#~ msgstr "Давно удалено"
            |""".trimMargin()
        val result = CatalogUpdater.update(old, listOf(msg("Kept", refs = listOf("new.py:7")), msg("Brand new"), msg("Revived")), false, header)
        val text = result.text
        val catalog = PoCatalogParser.parse(text)

        assertTrue(text, text.startsWith("# Russian.\nmsgid \"\""))
        assertTrue(text, text.contains("\"POT-Creation-Date: 2026-11-10 12:00+0000\\n\""))
        val kept = catalog.find("Kept")!!
        assertEquals(listOf("Сохранено"), kept.msgstr)
        assertEquals(listOf("new.py:7"), kept.references)
        assertEquals(listOf("keep this comment"), kept.translatorComments)
        assertTrue(kept.isFuzzy)
        assertEquals(listOf(""), catalog.find("Brand new")!!.msgstr)
        assertEquals(listOf("Возрождено"), catalog.find("Revived")!!.msgstr)

        assertNull(catalog.find("Removed but translated"))
        assertTrue(text, text.contains("#~ msgid \"Removed but translated\"\n#~ msgstr \"Удалено\""))
        assertTrue(text, text.contains("#~ msgid \"Long gone\""))
        assertTrue(text, !text.contains("Removed untranslated"))
        assertEquals(1, text.split("Revived").size - 1)

        assertEquals(3, result.total)
        assertEquals(1, result.added)
        assertEquals(1, result.obsoleted)
    }

    @Test
    fun singularBecomesPlural() {
        val old = "msgid \"\"\nmsgstr \"\"\n\"Plural-Forms: nplurals=2; plural=(n != 1);\\n\"\n\nmsgid \"%d file\"\nmsgstr \"%d Datei\"\n"
        val catalog = PoCatalogParser.parse(CatalogUpdater.update(old, listOf(msg("%d file", "%d files")), false, header).text)
        assertEquals(listOf("%d Datei", ""), catalog.find("%d file")!!.msgstr)
    }
}
