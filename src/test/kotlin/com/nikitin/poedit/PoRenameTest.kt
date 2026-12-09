package com.nikitin.poedit

import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.actionSystem.impl.SimpleDataContext
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.nikitin.poedit.psi.PoFile
import com.intellij.refactoring.rename.RenameHandlerRegistry
import com.nikitin.poedit.settings.PoSettings
import com.nikitin.poedit.usage.GettextRenameHandler
import com.nikitin.poedit.usage.PluralSourceEditing
import com.nikitin.poedit.usage.PluralSourceRenameHandler

class PoRenameTest : BasePlatformTestCase() {

    fun testRenameUpdatesAllCatalogsAndCode() {
        val ru = myFixture.addFileToProject("locale/ru.po", """
            |#: views.py:1
            |msgid "Hello"
            |msgstr "Привет"
            |
            |msgctxt "menu"
            |msgid "Hello"
            |msgstr "Здравствуйте"
            |
            |msgid "Hello world"
            |msgid_plural "Hello worlds"
            |msgstr[0] "x"
            |""".trimMargin())
        val de = myFixture.addFileToProject("locale/de.po", "msgid \"Hello\"\nmsgstr \"Hallo\"\n")
        val py = myFixture.addFileToProject("views.py", "_(\"Hello\")\npgettext(\"menu\", \"Hello\")\n")
        val ts = myFixture.addFileToProject("app.ts", "t('Hello');\n")

        val entry = (ru as PoFile).entriesByKey.getValue("Hello").single()
        myFixture.renameElement(entry, "Hi, \"friend\"'s")

        assertEquals("""
            |#: views.py:1
            |msgid "Hi, \"friend\"'s"
            |msgstr "Привет"
            |
            |msgctxt "menu"
            |msgid "Hello"
            |msgstr "Здравствуйте"
            |
            |msgid "Hello world"
            |msgid_plural "Hello worlds"
            |msgstr[0] "x"
            |""".trimMargin(), ru.text)
        assertEquals("msgid \"Hi, \\\"friend\\\"'s\"\nmsgstr \"Hallo\"\n", de.text)
        assertEquals("_(\"Hi, \\\"friend\\\"'s\")\npgettext(\"menu\", \"Hello\")\n", py.text)
        assertEquals("t('Hi, \"friend\"\\'s');\n", ts.text)
    }

    fun testPluralArgumentIsNotRewritten() {
        val po = myFixture.addFileToProject("ru.po", "msgid \"file\"\nmsgid_plural \"files\"\nmsgstr[0] \"файл\"\n")
        val py = myFixture.addFileToProject("a.py", "ngettext(\"file\", \"files\", n)\n")
        myFixture.renameElement((po as PoFile).entriesByKey.getValue("file").single(), "document")
        assertEquals("ngettext(\"document\", \"files\", n)\n", py.text)
        assertTrue(po.text.startsWith("msgid \"document\"\nmsgid_plural \"files\""))
    }

    fun testRenameFromPythonCode() {
        val ru = myFixture.addFileToProject("locale/ru.po", "msgid \"Log out\"\nmsgstr \"Выйти\"\n")
        val de = myFixture.addFileToProject("locale/de.po", "msgid \"Log out\"\nmsgstr \"Abmelden\"\n")
        val ts = myFixture.addFileToProject("web/app.ts", "t('Log out');\n")
        myFixture.configureByText("views.py", "a = _(\"Log o<caret>ut\")\nb = _(\"Log out\")\n")

        myFixture.renameElementAtCaretUsingHandler("Sign out")

        myFixture.checkResult("a = _(\"Sign out\")\nb = _(\"Sign out\")\n")
        assertEquals("msgid \"Sign out\"\nmsgstr \"Выйти\"\n", ru.text)
        assertEquals("msgid \"Sign out\"\nmsgstr \"Abmelden\"\n", de.text)
        assertEquals("t('Sign out');\n", ts.text)
    }

    fun testRenameFromTypeScriptCode() {
        val ru = myFixture.addFileToProject("locale/ru.po", "msgctxt \"menu\"\nmsgid \"Open\"\nmsgstr \"Открыть\"\n\nmsgid \"Open\"\nmsgstr \"Открыто\"\n")
        val py = myFixture.addFileToProject("views.py", "pgettext(\"menu\", \"Open\")\n_(\"Open\")\n")
        myFixture.configureByText("App.tsx", "export const A = () => <b>{t('Op<caret>en')}</b>;\n")

        myFixture.renameElementAtCaretUsingHandler("Opened")

        myFixture.checkResult("export const A = () => <b>{t('Opened')}</b>;\n")
        assertEquals("msgctxt \"menu\"\nmsgid \"Open\"\nmsgstr \"Открыть\"\n\nmsgid \"Opened\"\nmsgstr \"Открыто\"\n", ru.text)
        assertEquals("pgettext(\"menu\", \"Open\")\n_(\"Opened\")\n", py.text)
    }

    fun testNotAvailableForUnknownMessage() {
        myFixture.addFileToProject("locale/ru.po", "msgid \"Known\"\nmsgstr \"\"\n")
        myFixture.configureByText("views.py", "_(\"Unk<caret>nown\")\n")
        val context = SimpleDataContext.builder()
            .add(CommonDataKeys.EDITOR, myFixture.editor)
            .add(CommonDataKeys.PSI_FILE, myFixture.file)
            .build()
        assertFalse(GettextRenameHandler().isAvailableOnDataContext(context))
    }

    fun testEditPluralSourceUpdatesAllCatalogsAndCode() {
        val ru = myFixture.addFileToProject("locale/ru.po", """
            |msgid "%d file"
            |msgid_plural "%d files"
            |msgstr[0] "%d файл"
            |msgstr[1] "%d файла"
            |
            |msgctxt "disk"
            |msgid "%d file"
            |msgid_plural "%d files"
            |msgstr[0] "%d файл"
            |""".trimMargin())
        val pot = myFixture.addFileToProject("locale/messages.pot", "msgid \"%d file\"\nmsgid_plural \"%d files\"\nmsgstr[0] \"\"\nmsgstr[1] \"\"\n")
        val py = myFixture.addFileToProject("views.py", "ngettext(\"%d file\", \"%d files\", n)\nnpgettext(\"disk\", \"%d file\", \"%d files\", n)\n")
        val ts = myFixture.addFileToProject("app.ts", "ngettext('%d file', '%d files', n);\n")
        val settings = PoSettings.get()
        val jsFunctions = settings.jsGettextFunctions
        settings.jsGettextFunctions = "t, ngettext"
        try {
            PluralSourceEditing.apply(project, "%d file", null, "%d files", "%d \"files\"")
        } finally {
            settings.jsGettextFunctions = jsFunctions
        }

        assertEquals("""
            |msgid "%d file"
            |msgid_plural "%d \"files\""
            |msgstr[0] "%d файл"
            |msgstr[1] "%d файла"
            |
            |msgctxt "disk"
            |msgid "%d file"
            |msgid_plural "%d files"
            |msgstr[0] "%d файл"
            |""".trimMargin(), ru.text)
        assertEquals("msgid \"%d file\"\nmsgid_plural \"%d \\\"files\\\"\"\nmsgstr[0] \"\"\nmsgstr[1] \"\"\n", pot.text)
        assertEquals("ngettext(\"%d file\", \"%d \\\"files\\\"\", n)\nnpgettext(\"disk\", \"%d file\", \"%d files\", n)\n", py.text)
        assertEquals("ngettext('%d file', '%d \"files\"', n);\n", ts.text)
    }

    fun testPluralRenameHandlerTargets() {
        myFixture.addFileToProject("locale/ru.po", "msgid \"file\"\nmsgid_plural \"files\"\nmsgstr[0] \"\"\n")
        val handler = PluralSourceRenameHandler()

        myFixture.configureByText("a.py", "ngettext(\"file\", \"fi<caret>les\", n)\n")
        assertTrue(handler.isAvailableOnDataContext(caretContext()))
        assertFalse(GettextRenameHandler().isAvailableOnDataContext(caretContext()))

        myFixture.configureByText("b.py", "ngettext(\"fi<caret>le\", \"files\", n)\n")
        assertFalse(handler.isAvailableOnDataContext(caretContext()))

        myFixture.configureByText("x.po", "msgid \"file\"\nmsgid_plural \"fi<caret>les\"\nmsgstr[0] \"\"\n")
        assertTrue(handler.isAvailableOnDataContext(caretContext()))
        assertSame(handler.javaClass, RenameHandlerRegistry.getInstance().getRenameHandler(caretContext())?.javaClass)

        myFixture.configureByText("y.po", "msgid \"fi<caret>le\"\nmsgid_plural \"files\"\nmsgstr[0] \"\"\n")
        assertFalse(handler.isAvailableOnDataContext(caretContext()))
    }

    private fun caretContext() = SimpleDataContext.builder()
        .add(CommonDataKeys.PROJECT, project)
        .add(CommonDataKeys.EDITOR, myFixture.editor)
        .add(CommonDataKeys.PSI_FILE, myFixture.file)
        .build()
}
