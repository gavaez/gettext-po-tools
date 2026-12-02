package com.nikitin.poedit

import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.actionSystem.impl.SimpleDataContext
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.nikitin.poedit.psi.PoFile
import com.nikitin.poedit.usage.GettextRenameHandler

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
}
