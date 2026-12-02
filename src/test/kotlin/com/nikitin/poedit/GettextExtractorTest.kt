package com.nikitin.poedit

import com.intellij.testFramework.PlatformTestUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.nikitin.poedit.extract.CatalogGenerator
import com.nikitin.poedit.extract.GettextExtractor
import com.nikitin.poedit.model.PoCatalogParser

class GettextExtractorTest : BasePlatformTestCase() {

    fun testExtractsFromPythonAndTypeScript() {
        myFixture.addFileToProject("app/views.py", """
            |from django.utils.translation import gettext as _, ngettext, pgettext
            |
            |# Translators: greeting on the home page
            |hello = _("Hello, %(name)s!")
            |files = ngettext("{n} file", "{n} files", n)
            |menu = pgettext("menu", "Open")
            |dynamic = _(some_variable)
            |again = _("Hello, %(name)s!")
            |""".trimMargin())
        myFixture.addFileToProject("web/app.ts", "// regular comment\nconst a = t('Hello, %(name)s!');\nconst b = i18n.t(\"Log out\");\n")

        val messages = GettextExtractor.extract(project, myFixture.tempDirFixture.getFile(".")!!)
        val byId = messages.associateBy { it.key }

        assertEquals(listOf("Hello, %(name)s!", "{n} file", "menu\u0004Open", "Log out"), messages.map { it.key })
        val hello = byId.getValue("Hello, %(name)s!")
        assertEquals(listOf("app/views.py:4", "app/views.py:8", "web/app.ts:2"), hello.references)
        assertEquals(listOf("Translators: greeting on the home page"), hello.extractedComments)
        assertEquals(listOf("python-format"), hello.flags)
        assertEquals("{n} files", byId.getValue("{n} file").msgidPlural)
        assertEquals(listOf("python-brace-format"), byId.getValue("{n} file").flags)
        assertEquals("menu", byId.getValue("menu\u0004Open").msgctxt)
        assertEmpty(byId.getValue("Log out").flags)
    }

    fun testCreatesAndUpdatesCatalog() {
        myFixture.addFileToProject("views.py", "_(\"One\")\n")
        val root = myFixture.tempDirFixture.getFile(".")!!
        val path = root.path + "/locale/de/LC_MESSAGES/messages.po"

        val created = CatalogGenerator.write(project, path, GettextExtractor.extract(project, root), "de", root.fileSystem)
        assertEquals(1, created.result.added)
        var catalog = PoCatalogParser.parse(String(created.file.contentsToByteArray()))
        assertEquals("de", catalog.language)
        assertEquals("nplurals=2; plural=(n != 1);", catalog.pluralForms)

        // Translate, change the code, update again.
        val translated = String(created.file.contentsToByteArray()).replace("msgid \"One\"\nmsgstr \"\"", "msgid \"One\"\nmsgstr \"Eins\"")
        com.intellij.openapi.application.WriteAction.run<Exception> { created.file.setBinaryContent(translated.toByteArray()) }
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
        myFixture.addFileToProject("more.py", "_(\"Two\")\n_(\"One\")\n")

        val updated = CatalogGenerator.write(project, path, GettextExtractor.extract(project, root), null, root.fileSystem)
        catalog = PoCatalogParser.parse(String(root.fileSystem.findFileByPath(path)!!.contentsToByteArray()))
        assertEquals(listOf("Eins"), catalog.find("One")!!.msgstr)
        assertEquals(listOf("more.py:2", "views.py:1"), catalog.find("One")!!.references)
        assertEquals(listOf(""), catalog.find("Two")!!.msgstr)
        assertEquals(1, updated.result.added)
    }
}
