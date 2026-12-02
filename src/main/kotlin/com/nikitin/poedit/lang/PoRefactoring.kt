package com.nikitin.poedit.lang

import com.intellij.lang.refactoring.NamesValidator
import com.intellij.lang.refactoring.RefactoringSupportProvider
import com.intellij.openapi.project.Project
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiReference
import com.intellij.psi.search.SearchScope
import com.intellij.refactoring.rename.RenamePsiElementProcessor
import com.nikitin.poedit.psi.PoCatalogIndex
import com.nikitin.poedit.psi.PoEntry

/** Any non-empty text is a valid msgid. */
class PoNamesValidator : NamesValidator {
    override fun isKeyword(name: String, project: Project?) = false
    override fun isIdentifier(name: String, project: Project?) = name.isNotEmpty()
}

/** In-place rename would edit the quoted literal directly, so the rename dialog is always used. */
class PoRefactoringSupportProvider : RefactoringSupportProvider() {
    override fun isInplaceRenameAvailable(element: PsiElement, context: PsiElement?) = false
    override fun isMemberInplaceRenameAvailable(element: PsiElement, context: PsiElement?) = false
}

/**
 * Renaming a msgid renames the same message (same msgid and msgctxt) in every catalog of the project
 * and updates the string literals of gettext calls in code. Translations are kept.
 */
class PoEntryRenameProcessor : RenamePsiElementProcessor() {
    override fun canProcessElement(element: PsiElement) = element is PoEntry && !element.isHeader

    override fun prepareRenaming(element: PsiElement, newName: String, allRenames: MutableMap<PsiElement, String>) {
        for (other in sameMessage(element as PoEntry)) {
            if (other != element) allRenames[other] = newName
        }
    }

    override fun findReferences(element: PsiElement, searchScope: SearchScope, searchInCommentsAndStrings: Boolean): Collection<PsiReference> {
        // Code references resolve to the entries of all catalogs at once: collect them for one entry only, or they'd be renamed twice.
        val all = sameMessage(element as PoEntry)
        if (all.isNotEmpty() && all.first() != element && element in all) return emptyList()
        return super.findReferences(element, searchScope, false)
    }

    override fun isToSearchInComments(element: PsiElement) = false
    override fun isToSearchForTextOccurrences(element: PsiElement) = false

    private fun sameMessage(entry: PoEntry): List<PoEntry> {
        val msgid = entry.msgid ?: return emptyList()
        return PoCatalogIndex.find(entry.project, msgid, entry.msgctxt)
    }
}
