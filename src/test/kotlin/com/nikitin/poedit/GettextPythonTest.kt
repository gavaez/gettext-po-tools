package com.nikitin.poedit

import com.intellij.psi.PsiPolyVariantReference
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.nikitin.poedit.psi.PoEntry
import com.nikitin.poedit.psi.PoFile
import com.nikitin.poedit.python.PyGettextInspection

class GettextPythonTest : BasePlatformTestCase() {
    override fun setUp() {
        super.setUp()
        myFixture.addFileToProject("locale/ru/LC_MESSAGES/messages.po", PO.replace("%T", "Привет"))
        myFixture.addFileToProject("locale/de/LC_MESSAGES/messages.po", PO.replace("%T", ""))
    }

    fun testResolvesToAllCatalogs() {
        myFixture.configureByText("app.py", "from gettext import gettext as _\nprint(_(\"Hel<caret>lo\"))\n")
        val ref = myFixture.getReferenceAtCaretPosition() as PsiPolyVariantReference
        val targets = ref.multiResolve(false).map { it.element as PoEntry }
        assertEquals(2, targets.size)
        assertTrue(targets.all { it.msgid == "Hello" })
    }

    fun testContextIsRespected() {
        myFixture.configureByText("app.py", "pgettext(\"menu\", \"Op<caret>en\")\n")
        val ref = myFixture.getReferenceAtCaretPosition() as PsiPolyVariantReference
        assertEquals(2, ref.multiResolve(false).size)

        myFixture.configureByText("app2.py", "gettext(\"Op<caret>en\")\n")
        assertEmpty((myFixture.getReferenceAtCaretPosition() as PsiPolyVariantReference).multiResolve(false))
    }

    fun testFindUsagesFromCatalog() {
        myFixture.addFileToProject("views.py", "from django.utils.translation import gettext_lazy as _\nA = _(\"Hello\")\nB = _(\"Hello, world\")\n")
        myFixture.addFileToProject("menu.py", "pgettext(\"menu\", \"Open\")\ngettext(\"Open\")\n")
        myFixture.configureFromTempProjectFile("locale/ru/LC_MESSAGES/messages.po")

        val hello = (myFixture.file as PoFile).entriesByKey.getValue("Hello").single()
        val usages = myFixture.findUsages(hello)
        assertEquals(listOf("views.py:\"Hello\""), usages.map { "${it.file!!.name}:${it.element!!.text}" })

        val open = (myFixture.file as PoFile).entriesByKey.getValue("menu\u0004Open").single()
        assertEquals(listOf("menu.py:\"Open\""), myFixture.findUsages(open).map { "${it.file!!.name}:${it.element!!.text}" })
    }

    fun testFindUsagesTargetAtCaret() {
        myFixture.addFileToProject("views.py", "_(\"Bye\")\n")
        myFixture.configureByText("en.po", "msgid \"B<caret>ye\"\nmsgstr \"\"\n")
        val target = com.intellij.codeInsight.TargetElementUtil.findTargetElement(
            myFixture.editor, com.intellij.codeInsight.TargetElementUtil.getInstance().allAccepted
        )
        assertInstanceOf(target, PoEntry::class.java)
        assertEquals(1, myFixture.findUsages(target!!).size)
    }

    fun testCompletionOffersMsgids() {
        myFixture.configureByText("app.py", "_(\"<caret>\")\n")
        myFixture.completeBasic()
        assertContainsElements(myFixture.lookupElementStrings.orEmpty(), "Hello", "Bye")
    }

    fun testInspection() {
        myFixture.enableInspections(PyGettextInspection())
        myFixture.configureByText(
            "app.py",
            """
            _("<weak_warning descr="Not translated (or fuzzy) in: de">Hello</weak_warning>")
            _("<weak_warning descr="Message is not present in any .po/.pot catalog">Missing</weak_warning>")
            _("Bye")
            print("not gettext")
            """.trimIndent()
        )
        myFixture.checkHighlighting(false, false, true)
    }

    private companion object {
        val PO = """
            msgid "Hello"
            msgstr "%T"

            msgid "Bye"
            msgstr "Tschüss"

            msgctxt "menu"
            msgid "Open"
            msgstr "Open"
        """.trimIndent()
    }
}
