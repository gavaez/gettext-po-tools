package com.nikitin.poedit.lang

import com.intellij.lang.cacheBuilder.WordsScanner
import com.intellij.lang.findUsages.FindUsagesProvider
import com.intellij.psi.PsiElement
import com.nikitin.poedit.psi.PoEntry

class PoFindUsagesProvider : FindUsagesProvider {
    override fun getWordsScanner(): WordsScanner? = null
    override fun canFindUsagesFor(element: PsiElement) = element is PoEntry && !element.isHeader && element.msgid != null
    override fun getHelpId(element: PsiElement): String? = null
    override fun getType(element: PsiElement) = "gettext message"
    override fun getDescriptiveName(element: PsiElement) = (element as? PoEntry)?.let { e ->
        e.msgctxt?.let { "[$it] ${e.msgid}" } ?: e.msgid
    }.orEmpty()
    override fun getNodeText(element: PsiElement, useFullName: Boolean) =
        (element as? PoEntry)?.msgid?.let { PoEntry.shorten(it) }.orEmpty()
}
