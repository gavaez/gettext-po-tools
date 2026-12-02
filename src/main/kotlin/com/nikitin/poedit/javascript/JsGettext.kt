package com.nikitin.poedit.javascript

import com.intellij.lang.javascript.psi.JSArgumentList
import com.intellij.lang.javascript.psi.JSCallExpression
import com.intellij.lang.javascript.psi.JSLiteralExpression
import com.intellij.lang.javascript.psi.JSReferenceExpression
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.lang.javascript.JavascriptLanguage
import com.nikitin.poedit.settings.PoSettings
import com.nikitin.poedit.usage.GettextCall
import com.nikitin.poedit.usage.GettextCallDetector
import com.nikitin.poedit.usage.GettextInspection
import com.nikitin.poedit.usage.GettextReferenceContributor

/** `t("text")`, `i18n.t("text")` and other configured functions in JavaScript and TypeScript. */
object JsGettextDetector : GettextCallDetector {
    override fun isApplicable(file: PsiFile) = file.language.isKindOf(JavascriptLanguage)

    override fun detect(element: PsiElement): GettextCall? {
        val literal = element as? JSLiteralExpression ?: return null
        if (!literal.isQuotedLiteral) return null
        val argumentList = literal.parent as? JSArgumentList ?: return null
        val call = argumentList.parent as? JSCallExpression ?: return null
        val function = (call.methodExpression as? JSReferenceExpression)?.referenceName ?: return null
        if (function !in PoSettings.instance().jsFunctionNames) return null
        return GettextCall.create(literal, function, argumentList.arguments.toList()) { arg ->
            (arg as? JSLiteralExpression)?.takeIf { it.isQuotedLiteral }?.stringValue
        }
    }
}

class JsGettextReferenceContributor : GettextReferenceContributor(JSLiteralExpression::class.java, JsGettextDetector)

class JsGettextInspection : GettextInspection(JsGettextDetector)

/** Extension point entry: extension classes need a public constructor. */
class JsGettextDetectorExtension : GettextCallDetector by JsGettextDetector
