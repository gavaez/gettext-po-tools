package com.nikitin.poedit

import com.intellij.psi.PsiPolyVariantReference
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.nikitin.poedit.javascript.JsGettextInspection
import com.nikitin.poedit.psi.PoEntry
import com.nikitin.poedit.psi.PoFile

class GettextJsTest : BasePlatformTestCase() {
    override fun setUp() {
        super.setUp()
        myFixture.addFileToProject("locale/ru.po", "msgid \"Hello\"\nmsgstr \"Привет\"\n\nmsgid \"Bye\"\nmsgstr \"\"\n")
    }

    private fun resolveAtCaret(fileName: String, text: String): List<PoEntry> {
        myFixture.configureByText(fileName, text)
        val ref = myFixture.getReferenceAtCaretPosition() as? PsiPolyVariantReference ?: return emptyList()
        return ref.multiResolve(false).map { it.element as PoEntry }
    }

    fun testJavaScript() {
        assertEquals("Hello", resolveAtCaret("app.js", "t('Hel<caret>lo');").single().msgid)
        assertEquals("Hello", resolveAtCaret("app2.js", "i18n.t(\"Hel<caret>lo\");").single().msgid)
        assertEmpty(resolveAtCaret("app3.js", "console.log('Hel<caret>lo');"))
    }

    fun testTypeScriptAndTsx() {
        assertEquals("Hello", resolveAtCaret("app.ts", "const s: string = t('Hel<caret>lo');").single().msgid)
        assertEquals("Hello", resolveAtCaret("App.tsx", "export const A = () => <div>{t('Hel<caret>lo')}</div>;").single().msgid)
    }

    fun testCompletion() {
        myFixture.configureByText("app.ts", "t('<caret>');")
        myFixture.completeBasic()
        assertContainsElements(myFixture.lookupElementStrings.orEmpty(), "Hello", "Bye")
    }

    fun testInspection() {
        myFixture.enableInspections(JsGettextInspection())
        myFixture.configureByText(
            "app.ts",
            """
            t('Hello');
            t('<weak_warning descr="Not translated (or fuzzy) in: ru">Bye</weak_warning>');
            t('<weak_warning descr="Message is not present in any .po/.pot catalog">Missing</weak_warning>');
            """.trimIndent()
        )
        myFixture.checkHighlighting(false, false, true)
    }

    fun testFindUsagesAcrossLanguages() {
        myFixture.addFileToProject("web/app.ts", "t('Hello');\nt('Hello again');\n")
        myFixture.addFileToProject("web/old.js", "i18n.t(\"Hello\");\n")
        myFixture.addFileToProject("views.py", "_(\"Hello\")\n")
        myFixture.configureFromTempProjectFile("locale/ru.po")
        val entry = (myFixture.file as PoFile).entriesByKey.getValue("Hello").single()
        assertSameElements(myFixture.findUsages(entry).map { it.file!!.name }, "app.ts", "old.js", "views.py")
    }
}
