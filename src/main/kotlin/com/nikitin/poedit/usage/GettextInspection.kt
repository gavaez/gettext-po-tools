package com.nikitin.poedit.usage

import com.intellij.codeInspection.LocalInspectionTool
import com.intellij.codeInspection.ProblemHighlightType
import com.intellij.codeInspection.ProblemsHolder
import com.intellij.psi.ElementManipulators
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiElementVisitor
import com.nikitin.poedit.model.PoMessage
import com.nikitin.poedit.psi.PoCatalogIndex

/** Reports gettext messages in code that are missing from the catalogs or not translated in some of them. */
abstract class GettextInspection(private val detector: GettextCallDetector) : LocalInspectionTool() {
    override fun buildVisitor(holder: ProblemsHolder, isOnTheFly: Boolean): PsiElementVisitor {
        val project = holder.project
        if (PoCatalogIndex.catalogs(project).isEmpty()) return PsiElementVisitor.EMPTY_VISITOR

        return object : PsiElementVisitor() {
            override fun visitElement(element: PsiElement) {
                val call = detector.detect(element) ?: return
                if (call.role != GettextCall.Role.MSGID || call.msgid.isEmpty()) return
                val range = ElementManipulators.getValueTextRange(call.literal)

                val entries = PoCatalogIndex.find(project, call.msgid, call.context)
                if (entries.isEmpty()) {
                    holder.registerProblem(element, "Message is not present in any .po/.pot catalog", ProblemHighlightType.WEAK_WARNING, range)
                    return
                }
                val notTranslated = PoCatalogIndex.translations(project).filter { file ->
                    val entry = file.entriesByKey[entries.first().key]?.firstOrNull()
                    entry == null || entry.status != PoMessage.Status.TRANSLATED
                }.map { it.locale }.distinct()
                if (notTranslated.isNotEmpty()) {
                    holder.registerProblem(element, "Not translated (or fuzzy) in: ${notTranslated.joinToString()}", ProblemHighlightType.WEAK_WARNING, range)
                }
            }
        }
    }
}
