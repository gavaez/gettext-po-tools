package com.nikitin.poedit

import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.editor.EditorFactory
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.nikitin.poedit.editor.PoDocumentEdits

class PoDocumentEditsTest : BasePlatformTestCase() {
    private val source = """
        |# comment
        |#: a.py:1
        |msgid "One"
        |msgstr ""
        |
        |#: a.py:2
        |#, fuzzy, python-format
        |#| msgid "Old %s"
        |msgid "Two %s"
        |msgstr "Два %s"
        |
        |msgid "file"
        |msgid_plural "files"
        |msgstr[0] ""
        |msgstr[1] ""
        |
        |msgid "Three"
        |msgstr "Три"
        |""".trimMargin()

    private fun edit(key: String, translations: List<String>, fuzzy: Boolean): String {
        val document = EditorFactory.getInstance().createDocument(source)
        WriteCommandAction.runWriteCommandAction(project) {
            PoDocumentEdits.setTranslation(document, key, translations, fuzzy)
        }
        return document.text
    }

    fun testTranslateAndMarkFuzzy() {
        assertEquals(
            source.replace("#: a.py:1\nmsgid \"One\"\nmsgstr \"\"", "#: a.py:1\n#, fuzzy\nmsgid \"One\"\nmsgstr \"Один\""),
            edit("One", listOf("Один"), fuzzy = true),
        )
    }

    fun testClearFuzzyKeepsOtherFlagsAndDropsPreviousSource() {
        assertEquals(
            source.replace("#, fuzzy, python-format\n#| msgid \"Old %s\"\nmsgid \"Two %s\"\nmsgstr \"Два %s\"",
                "#, python-format\nmsgid \"Two %s\"\nmsgstr \"Два: %s\""),
            edit("Two %s", listOf("Два: %s"), fuzzy = false),
        )
    }

    fun testRemoveFlagsLine() {
        val document = EditorFactory.getInstance().createDocument("#, fuzzy\nmsgid \"a\"\nmsgstr \"b\"\n")
        WriteCommandAction.runWriteCommandAction(project) { PoDocumentEdits.setTranslation(document, "a", listOf("c"), false) }
        assertEquals("msgid \"a\"\nmsgstr \"c\"\n", document.text)
    }

    fun testPluralAndMultiline() {
        assertEquals(
            source.replace("msgstr[0] \"\"\nmsgstr[1] \"\"", "msgstr[0] \"файл\"\nmsgstr[1] \"\"\n\"файла\\n\"\n\"!\"\nmsgstr[2] \"файлов\""),
            edit("file", listOf("файл", "файла\n!", "файлов"), fuzzy = false),
        )
    }

    fun testNoChange() {
        assertEquals(source, edit("Three", listOf("Три"), fuzzy = false))
    }

    private fun add(text: String, msgctxt: String?, msgid: String, msgidPlural: String?): Pair<Boolean, String> {
        val document = EditorFactory.getInstance().createDocument(text)
        var added = false
        WriteCommandAction.runWriteCommandAction(project) {
            added = PoDocumentEdits.addMessage(document, msgctxt, msgid, msgidPlural)
        }
        return added to document.text
    }

    fun testAddMessageBeforeObsoleteEntries() {
        val text = "msgid \"\"\nmsgstr \"Plural-Forms: nplurals=3; plural=(n%10==1);\\n\"\n\nmsgid \"One\"\nmsgstr \"\"\n\n#~ msgid \"Old\"\n#~ msgstr \"\"\n"
        val (added, result) = add(text, "menu", "Open", null)
        assertTrue(added)
        assertEquals(text.replace("msgid \"One\"\nmsgstr \"\"\n", "msgid \"One\"\nmsgstr \"\"\n\nmsgctxt \"menu\"\nmsgid \"Open\"\nmsgstr \"\"\n"), result)
    }

    fun testAddPluralMessageUsesCatalogPluralCount() {
        val text = "msgid \"\"\nmsgstr \"Plural-Forms: nplurals=3; plural=(n%10==1);\\n\"\n"
        val (_, result) = add(text, null, "%d file", "%d files")
        assertEquals(text + "\nmsgid \"%d file\"\nmsgid_plural \"%d files\"\nmsgstr[0] \"\"\nmsgstr[1] \"\"\nmsgstr[2] \"\"\n", result)
    }

    fun testAddToEmptyCatalogAndRejectDuplicate() {
        val (_, result) = add("", null, "Hello", null)
        assertEquals("msgid \"Hello\"\nmsgstr \"\"\n", result)
        assertFalse(add(result, null, "Hello", null).first)
        assertTrue(add(result, "greeting", "Hello", null).first)
    }

    private fun delete(text: String, key: String): String {
        val document = EditorFactory.getInstance().createDocument(text)
        WriteCommandAction.runWriteCommandAction(project) { assertTrue(PoDocumentEdits.deleteMessage(document, key)) }
        return document.text
    }

    fun testDeleteMessageWithComments() {
        assertEquals(source.replace("#: a.py:2\n#, fuzzy, python-format\n#| msgid \"Old %s\"\nmsgid \"Two %s\"\nmsgstr \"Два %s\"\n\n", ""),
            delete(source, "Two %s"))
    }

    fun testDeleteLastAndFirstMessage() {
        assertEquals(source.removeSuffix("\nmsgid \"Three\"\nmsgstr \"Три\"\n"), delete(source, "Three"))
        assertEquals(source.substringAfter("msgstr \"\"\n\n"), delete(source, "One"))
    }

    fun testDeleteKeepsObsoleteEntries() {
        val text = "msgid \"A\"\nmsgstr \"\"\n\nmsgid \"B\"\nmsgstr \"\"\n\n#~ msgid \"Old\"\n#~ msgstr \"\"\n"
        assertEquals("msgid \"A\"\nmsgstr \"\"\n\n#~ msgid \"Old\"\n#~ msgstr \"\"\n", delete(text, "B"))
    }
}
