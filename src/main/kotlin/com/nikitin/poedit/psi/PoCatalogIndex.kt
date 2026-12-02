package com.nikitin.poedit.psi

import com.intellij.openapi.project.Project
import com.intellij.psi.PsiManager
import com.intellij.psi.search.FileTypeIndex
import com.intellij.psi.search.GlobalSearchScope
import com.intellij.psi.util.CachedValueProvider
import com.intellij.psi.util.CachedValuesManager
import com.intellij.psi.util.PsiModificationTracker
import com.nikitin.poedit.lang.PoFileType
import com.nikitin.poedit.model.PoMessage

/** Project-wide lookup of PO entries by msgid, cached until any PO file changes. */
object PoCatalogIndex {

    /** All .po and .pot files in project content. */
    fun catalogs(project: Project): List<PoFile> = CachedValuesManager.getManager(project).getCachedValue(project) {
        val psiManager = PsiManager.getInstance(project)
        val files = FileTypeIndex.getFiles(PoFileType, GlobalSearchScope.projectScope(project))
            .mapNotNull { psiManager.findFile(it) as? PoFile }
            .sortedBy { it.virtualFile.path }
        CachedValueProvider.Result.create(files, PsiModificationTracker.getInstance(project))
    }

    /** Translation catalogs only (.po, not .pot templates). */
    fun translations(project: Project): List<PoFile> = catalogs(project).filter { it.virtualFile?.extension.equals("po", true) }

    fun find(project: Project, msgid: String, msgctxt: String?): List<PoEntry> {
        val key = PoMessage.key(msgctxt, msgid)
        return catalogs(project).flatMap { it.entriesByKey[key].orEmpty() }
    }

    /** All entries with the given context (null = no context), excluding headers. */
    fun allEntries(project: Project, msgctxt: String?): List<PoEntry> =
        catalogs(project).flatMap { file -> file.entriesByKey.values.flatten() }
            .filter { !it.isHeader && it.msgctxt == msgctxt }
}
