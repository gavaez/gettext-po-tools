package com.nikitin.poedit.usage

import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.actionSystem.DataContext
import com.intellij.openapi.application.runReadActionBlocking
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.Messages
import com.intellij.openapi.ui.NonEmptyInputValidator
import com.intellij.openapi.util.ThrowableComputable
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.search.GlobalSearchScope
import com.intellij.psi.search.PsiSearchHelper
import com.intellij.psi.search.UsageSearchContext
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.refactoring.rename.RenameHandler
import com.nikitin.poedit.lang.PoTokenTypes
import com.nikitin.poedit.psi.PoCatalogIndex
import com.nikitin.poedit.psi.PoEntry
import com.nikitin.poedit.psi.PoField

/**
 * Changes the plural source text (`msgid_plural`) of a message in every catalog of the project
 * and in the plural argument of `ngettext`-style calls. Translations are kept.
 */
object PluralSourceEditing {

    /** Asks for the new plural text of [entry] and applies it. */
    fun edit(project: Project, entry: PoEntry) {
        val msgid = entry.msgid ?: return
        val old = entry.msgidPlural ?: return
        val new = Messages.showMultilineInputDialog(
            project, "Plural source text of \"${PoEntry.shorten(msgid)}\":", "Edit Plural Source", old, null, NonEmptyInputValidator(),
        ) ?: return
        if (new != old) apply(project, msgid, entry.msgctxt, old, new)
    }

    fun apply(project: Project, msgid: String, msgctxt: String?, old: String, new: String) {
        val (entries, literals) = ProgressManager.getInstance().runProcessWithProgressSynchronously(ThrowableComputable {
            runReadActionBlocking {
                PoCatalogIndex.find(project, msgid, msgctxt).filter { it.msgidPluralField != null } to
                    pluralReferences(project, msgid, msgctxt, old)
            }
        }, "Looking for usages", true, project)
        val files = (entries.map { it.containingFile } + literals.map { it.element.containingFile }).distinct()
        WriteCommandAction.writeCommandAction(project, *files.toTypedArray()).withName("Edit Plural Source").run<RuntimeException> {
            entries.forEach { it.setMsgidPlural(new) }
            literals.forEach { it.setValue(new) }
        }
    }

    /** Plural arguments of calls with the given msgid and context, found by the longest word of the current plural text. */
    private fun pluralReferences(project: Project, msgid: String, msgctxt: String?, plural: String): List<GettextReference> {
        val word = longestWord(plural) ?: return emptyList()
        val found = LinkedHashMap<PsiElement, GettextReference>()
        PsiSearchHelper.getInstance(project).processElementsWithWord({ element, _ ->
            generateSequence(element) { it.parent }.take(3)
                .flatMap { it.references.asSequence() }
                .filterIsInstance<GettextReference>()
                .filter { it.call.role == GettextCall.Role.PLURAL && it.call.msgid == msgid && it.call.context == msgctxt }
                .forEach { found.putIfAbsent(it.element, it) }
            true
        }, GlobalSearchScope.projectScope(project), word, UsageSearchContext.IN_STRINGS, true)
        return found.values.toList()
    }
}

/** Rename (Shift+F6) on `msgid_plural` in a catalog, or on the plural argument of `ngettext("file", "files", n)`, edits the plural source. */
class PluralSourceRenameHandler : RenameHandler {

    override fun isAvailableOnDataContext(dataContext: DataContext) = targetEntry(dataContext) != null

    override fun invoke(project: Project, editor: Editor?, file: PsiFile?, dataContext: DataContext) {
        targetEntry(dataContext)?.let { PluralSourceEditing.edit(project, it) }
    }

    override fun invoke(project: Project, elements: Array<out PsiElement>, dataContext: DataContext) =
        invoke(project, CommonDataKeys.EDITOR.getData(dataContext), CommonDataKeys.PSI_FILE.getData(dataContext), dataContext)

    private fun targetEntry(dataContext: DataContext): PoEntry? {
        gettextReferenceAt(dataContext, GettextCall.Role.PLURAL)?.let { ref ->
            return ref.multiResolve(false).mapNotNull { it.element as? PoEntry }.firstOrNull { it.msgidPluralField != null }
        }
        val editor = CommonDataKeys.EDITOR.getData(dataContext) ?: return null
        val file = CommonDataKeys.PSI_FILE.getData(dataContext) ?: return null
        val offset = editor.caretModel.offset
        val leaf = file.findElementAt(offset) ?: file.findElementAt(offset - 1) ?: return null
        val field = PsiTreeUtil.getParentOfType(leaf, PoField::class.java)?.takeIf { it.keywordType == PoTokenTypes.MSGID_PLURAL }
        return field?.parent as? PoEntry
    }
}
