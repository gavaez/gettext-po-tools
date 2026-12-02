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
}
