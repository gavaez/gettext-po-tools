package com.nikitin.poedit.usage

import com.intellij.openapi.extensions.ExtensionPointName
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile

/**
 * A string literal used as an argument of a gettext-style call, e.g. `_("Hello")`, `pgettext("menu", "Open")` or `t("Hello")`.
 * Language-specific code finds the call; the argument roles are derived from the function name:
 * names containing `pgettext` take a context first, names containing `ngettext` take a plural form after the msgid.
 */
class GettextCall(
    val literal: PsiElement,
    val function: String,
    val role: Role,
    /** The singular msgid this literal belongs to. */
    val msgid: String,
    /** msgctxt for `pgettext` family; null when the call has no context. */
    val context: String?,
    /** Value of a string literal of this language, null for other elements. */
    val valueOf: (PsiElement) -> String?,
) {
    enum class Role { MSGID, PLURAL }

    companion object {
        /**
         * @param args all positional arguments of the call
         * @param stringValue value of an argument if it is a plain string literal, null otherwise
         */
        fun create(literal: PsiElement, function: String, args: List<PsiElement>, stringValue: (PsiElement) -> String?): GettextCall? {
            val index = args.indexOf(literal)
            if (index < 0) return null

            val hasContext = "pgettext" in function
            val hasPlural = "ngettext" in function
            val msgidIndex = if (hasContext) 1 else 0
            val role = when (index) {
                msgidIndex -> Role.MSGID
                msgidIndex + 1 -> if (hasPlural) Role.PLURAL else return null
                else -> return null
            }
            val msgid = args.getOrNull(msgidIndex)?.let(stringValue) ?: return null
            val context = if (hasContext) args.getOrNull(0)?.let(stringValue) ?: return null else null
            return GettextCall(literal, function, role, msgid, context, stringValue)
        }
    }
}

/** Recognizes gettext calls in one language. Implementations are registered via the `gettextCallDetector` extension point. */
interface GettextCallDetector {
    /** Whether files of this kind can contain calls recognized by [detect]. */
    fun isApplicable(file: PsiFile): Boolean

    fun detect(element: PsiElement): GettextCall?

    /** Format flags (`python-format`, …) that xgettext would put on an extracted message. */
    fun formatFlags(msgid: String): List<String> = emptyList()

    companion object {
        val EP_NAME = ExtensionPointName.create<GettextCallDetector>("com.nikitin.poedit.gettextCallDetector")
    }
}
