package com.nikitin.poedit.python

import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.jetbrains.python.psi.PyFile
import com.nikitin.poedit.lang.PoFormat
import com.jetbrains.python.psi.PyArgumentList
import com.jetbrains.python.psi.PyCallExpression
import com.jetbrains.python.psi.PyReferenceExpression
import com.jetbrains.python.psi.PyStringLiteralExpression
import com.nikitin.poedit.settings.PoSettings
import com.nikitin.poedit.usage.GettextCall
import com.nikitin.poedit.usage.GettextCallDetector
import com.nikitin.poedit.usage.GettextInspection
import com.nikitin.poedit.usage.GettextReferenceContributor

/** `_("text")`, `gettext(...)`, `pgettext("ctx", "text")`, `translation.ngettext(...)` and other configured functions. */
object PyGettextDetector : GettextCallDetector {
    override fun isApplicable(file: PsiFile) = file is PyFile

    override fun formatFlags(msgid: String): List<String> = when {
        PoFormat.placeholders(msgid, listOf("python-format")).isNotEmpty() -> listOf("python-format")
        PoFormat.placeholders(msgid, listOf("python-brace-format")).isNotEmpty() -> listOf("python-brace-format")
        else -> emptyList()
    }

    override fun detect(element: PsiElement): GettextCall? {
        val literal = element as? PyStringLiteralExpression ?: return null
        val argumentList = literal.parent as? PyArgumentList ?: return null
        val call = argumentList.parent as? PyCallExpression ?: return null
        val function = (call.callee as? PyReferenceExpression)?.referencedName ?: return null
        if (function !in PoSettings.instance().pythonFunctionNames) return null
        return GettextCall.create(literal, function, argumentList.arguments.toList()) { (it as? PyStringLiteralExpression)?.stringValue }
    }
}

class PyGettextReferenceContributor : GettextReferenceContributor(PyStringLiteralExpression::class.java, PyGettextDetector)

class PyGettextInspection : GettextInspection(PyGettextDetector)

/** Extension point entry: extension classes need a public constructor. */
class PyGettextDetectorExtension : GettextCallDetector by PyGettextDetector
