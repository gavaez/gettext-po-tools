package com.nikitin.poedit

import com.nikitin.poedit.compile.JsonExporter
import com.nikitin.poedit.compile.JsonFormat
import com.nikitin.poedit.compile.MoWriter
import com.nikitin.poedit.model.PoCatalogParser
import com.nikitin.poedit.model.PoMessage
import com.nikitin.poedit.model.PoWriter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PoModelTest {
    private val text = javaClass.getResource("/sample.po")!!.readText()
    private val catalog = PoCatalogParser.parse(text)

    @Test
    fun parsesMessages() {
        assertEquals(6, catalog.translatable.size)
        assertEquals("ru", catalog.language)
        assertEquals(3, catalog.pluralCount)

        val hello = catalog.find("Hello, %(name)s!")!!
        assertEquals(listOf("Привет, %(name)s!"), hello.msgstr)
        assertEquals(listOf("python-format"), hello.flags)
        assertEquals(listOf("Shown on the home page"), hello.extractedComments)
        assertEquals(listOf("app/views.py:10"), hello.references)

        assertNotNull(catalog.find("Open", "menu"))
        assertNull(catalog.find("Open"))
        assertEquals(PoMessage.Status.FUZZY, catalog.find("Close")!!.status)
        assertEquals(PoMessage.Status.UNTRANSLATED, catalog.find("Untranslated")!!.status)

        val plural = catalog.find("{count} file")!!
        assertEquals("{count} files", plural.msgidPlural)
        assertEquals(3, plural.msgstr.size)

        val long = catalog.find("A long message that spans several lines.\nSecond line.")!!
        assertEquals("Длинное сообщение.\nВторая строка с \"кавычками\".", long.msgstr.single())

        assertNull(catalog.find("Obsolete"))
        assertEquals(PoCatalogParser.parse(text).stats(), catalog.stats())
        assertEquals(4, catalog.stats().translated)
    }

    @Test
    fun rangesPointAtSource() {
        val close = catalog.find("Close")!!
        assertEquals("#, fuzzy", text.substring(close.flagsRange!!.startOffset, close.flagsRange.endOffset))
        assertEquals("msgstr \"Закрыть окно\"", text.substring(close.msgstrRange!!.startOffset, close.msgstrRange.endOffset))
        assertTrue(text.substring(close.flagsInsertOffset).startsWith("#| msgid"))
        assertTrue(text.substring(close.range.startOffset).startsWith("#: app/views.py:30"))
    }

    @Test
    fun writesFields() {
        assertEquals("msgstr \"a \\\"b\\\"\"", PoWriter.field("msgstr", "a \"b\""))
        assertEquals("msgstr \"\"\n\"one\\n\"\n\"two\"", PoWriter.field("msgstr", "one\ntwo"))
        val long = "word ".repeat(30).trim()
        val rendered = PoWriter.field("msgstr", long)
        assertTrue(rendered.lines().all { it.length <= 79 })
        assertEquals(long, PoCatalogParser.parse("msgid \"x\"\n$rendered").find("x")!!.msgstr.single())
        assertEquals("msgstr[0] \"a\"\nmsgstr[1] \"b\"", PoWriter.msgstrBlock(listOf("a", "b"), plural = true))
    }

    @Test
    fun compilesMoReadableByGettext() {
        val bytes = MoWriter.compile(catalog)
        val mo = File.createTempFile("test", ".mo").apply { writeBytes(bytes); deleteOnExit() }
        val output = GettextTools.run("msgunfmt", mo.path) ?: return // gettext tools are not installed

        val decompiled = PoCatalogParser.parse(output)
        assertEquals("Привет, %(name)s!", decompiled.find("Hello, %(name)s!")!!.msgstr.single())
        assertEquals("Открыть", decompiled.find("Open", "menu")!!.msgstr.single())
        assertEquals(3, decompiled.find("{count} file")!!.msgstr.size)
        assertNull("fuzzy messages are skipped", decompiled.find("Close"))
        assertNull("untranslated messages are skipped", decompiled.find("Untranslated"))
        assertEquals("ru", decompiled.language)
    }

    @Test
    fun exportsJson() {
        val flat = JsonExporter.export(catalog, JsonFormat.FLAT, "messages")
        assertTrue(flat, flat.contains("\"Hello, %(name)s!\": \"Привет, %(name)s!\""))
        assertTrue(flat, flat.contains("\"menu\\u0004Open\": \"Открыть\""))
        assertTrue(flat, flat.contains("\"{count} file\": [\"{count} файл\", \"{count} файла\", \"{count} файлов\"]"))
        assertTrue(flat, !flat.contains("Close"))

        val jed = JsonExporter.export(catalog, JsonFormat.JED, "messages")
        assertTrue(jed, jed.contains("\"plural_forms\": \"nplurals=3;"))
        assertTrue(jed, jed.contains("\"Hello, %(name)s!\": [\"Привет, %(name)s!\"]"))

        val grouped = JsonExporter.export(catalog, JsonFormat.NESTED_CONTEXT, "messages")
        assertTrue(grouped, grouped.contains("\"menu\": {\n    \"Open\": \"Открыть\"\n  }"))
    }

    @Test
    fun messageAtOffset() {
        val text = "msgid \"\"\nmsgstr \"\"\n\n#: a.py:1\nmsgid \"One\"\nmsgstr \"\"\n\nmsgid \"Two\"\nmsgstr \"\"\n"
        val catalog = PoCatalogParser.parse(text)
        assertTrue(catalog.messageAt(0)!!.isHeader)
        assertEquals("One", catalog.messageAt(text.indexOf("#: a.py"))!!.msgid)
        assertEquals("One", catalog.messageAt(text.indexOf("msgid \"Two\"") - 1)!!.msgid)
        assertEquals("Two", catalog.messageAt(text.length)!!.msgid)
    }
}
