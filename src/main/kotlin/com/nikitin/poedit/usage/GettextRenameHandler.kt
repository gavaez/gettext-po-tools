package com.nikitin.poedit.usage

import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.actionSystem.DataContext
import com.intellij.openapi.actionSystem.impl.SimpleDataContext
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.project.Project
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.refactoring.rename.PsiElementRenameHandler
import com.intellij.refactoring.rename.RenameHandler
import com.nikitin.poedit.psi.PoEntry

/**
 * Rename (Shift+F6) on the string of `_("text")` / `t("text")` renames the message itself:
 * the entry in every catalog and all gettext calls, exactly like renaming from a .po file.
 */
class GettextRenameHandler : RenameHandler {

    override fun isAvailableOnDataContext(dataContext: DataContext) = targetEntry(dataContext) != null

    override fun invoke(project: Project, editor: Editor?, file: PsiFile?, dataContext: DataContext) {
        val entry = targetEntry(dataContext) ?: return
        val context = SimpleDataContext.builder().setParent(dataContext).add(CommonDataKeys.PSI_ELEMENT, entry).build()
        PsiElementRenameHandler().invoke(project, arrayOf<PsiElement>(entry), context)
    }

    override fun invoke(project: Project, elements: Array<out PsiElement>, dataContext: DataContext) =
        invoke(project, CommonDataKeys.EDITOR.getData(dataContext), CommonDataKeys.PSI_FILE.getData(dataContext), dataContext)

    /** The catalog entry referenced by the msgid literal under the caret. */
    private fun targetEntry(dataContext: DataContext): PoEntry? {
        val editor = CommonDataKeys.EDITOR.getData(dataContext) ?: return null
        val file = CommonDataKeys.PSI_FILE.getData(dataContext) ?: return null
        val offset = editor.caretModel.offset
        val leaf = file.findElementAt(offset) ?: file.findElementAt(offset - 1) ?: return null

        var element: PsiElement? = leaf
        repeat(3) {
            val current = element ?: return null
            for (ref in current.references) {
                if (ref !is GettextReference || ref.call.role != GettextCall.Role.MSGID) continue
                if (!ref.absoluteRange.containsOffset(offset)) continue
                return ref.multiResolve(false).mapNotNull { it.element as? PoEntry }.firstOrNull()
            }
            element = current.parent
        }
        return null
    }
}
