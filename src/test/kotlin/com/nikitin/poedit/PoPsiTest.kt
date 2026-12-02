package com.nikitin.poedit

import com.intellij.psi.PsiErrorElement
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.nikitin.poedit.psi.PoFile

class PoPsiTest : BasePlatformTestCase() {
    private val sample = javaClass.getResource("/sample.po")!!.readText()

    fun testParsesWithoutErrors() {
        val file = myFixture.configureByText("ru.po", sample) as PoFile
        assertEmpty(PsiTreeUtil.findChildrenOfType(file, PsiErrorElement::class.java).map { it.errorDescription })
        val entries = file.entries.filter { it.msgid != null }
        assertEquals(7, entries.size)
        assertEquals("ru", file.locale)
        val plural = file.entriesByKey["{count} file"]!!.single()
        assertEquals(listOf("{count} файл", "{count} файла", "{count} файлов"), plural.msgstr)
        assertTrue(file.entriesByKey["Close"]!!.single().isFuzzy)
    }

    fun testReportsSyntaxErrors() {
        val file = myFixture.configureByText("bad.po", "msgid \"a\"\nmsgid \"b\"\nmsgstr \"c\"\n")
        assertNotEmpty(PsiTreeUtil.findChildrenOfType(file, PsiErrorElement::class.java))
    }

    fun testPlaceholderMismatchIsHighlighted() {
        myFixture.configureByText(
            "ru.po",
            """
            #, python-format
            msgid "Hello, %(name)s!"
            <error descr="Placeholder not present in the source text: %(user)s">msgstr "Привет, %(user)s!"</error>
            """.trimIndent()
        )
        myFixture.checkHighlighting(true, false, false)
    }
}
