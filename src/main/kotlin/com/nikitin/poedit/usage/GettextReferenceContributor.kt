package com.nikitin.poedit.usage

import com.intellij.codeInsight.lookup.LookupElementBuilder
import com.intellij.patterns.PlatformPatterns
import com.intellij.psi.ElementManipulators
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiElementResolveResult
import com.intellij.psi.PsiPolyVariantReferenceBase
import com.intellij.psi.PsiReference
import com.intellij.psi.PsiReferenceContributor
import com.intellij.psi.PsiReferenceProvider
import com.intellij.psi.PsiReferenceRegistrar
import com.intellij.psi.ResolveResult
import com.intellij.util.ProcessingContext
import com.nikitin.poedit.lang.PoIcons
import com.nikitin.poedit.psi.PoCatalogIndex
import com.nikitin.poedit.psi.PoEntry
import com.nikitin.poedit.psi.PoFile

/** Links string literals of gettext calls to the matching entries of all .po/.pot files of the project (Ctrl+Click, completion). */
abstract class GettextReferenceContributor(
    private val literalClass: Class<out PsiElement>,
    private val detector: GettextCallDetector,
) : PsiReferenceContributor() {
    override fun registerReferenceProviders(registrar: PsiReferenceRegistrar) {
        registrar.registerReferenceProvider(PlatformPatterns.psiElement(literalClass), object : PsiReferenceProvider() {
            override fun getReferencesByElement(element: PsiElement, context: ProcessingContext): Array<PsiReference> {
                val call = detector.detect(element) ?: return PsiReference.EMPTY_ARRAY
                return arrayOf(GettextReference(call))
            }
        })
    }
}

class GettextReference(val call: GettextCall) :
    PsiPolyVariantReferenceBase<PsiElement>(call.literal, ElementManipulators.getValueTextRange(call.literal), true) {

    override fun multiResolve(incompleteCode: Boolean): Array<ResolveResult> =
        PoCatalogIndex.find(element.project, call.msgid, call.context)
            .map { PsiElementResolveResult(it) }.toTypedArray()

    /** Writes the new msgid into the literal; plural-form arguments are left alone, they only point at the entry. */
    override fun handleElementRename(newElementName: String): PsiElement =
        if (call.role == GettextCall.Role.MSGID) setValue(newElementName) else element

    /** Replaces the value of the string literal, escaping it for the literal's quotes. */
    fun setValue(value: String): PsiElement {
        // Some manipulators (JavaScript) escape the content themselves, others (Python) insert it verbatim:
        // try the escaped text first and fall back to the raw one if it ended up escaped twice.
        val quote = element.text.firstOrNull { it == '"' || it == '\'' || it == '`' } ?: '"'
        val escaped = buildString {
            for (c in value) when (c) {
                '\\' -> append("\\\\")
                quote -> append('\\').append(c)
                '\n' -> append("\\n")
                '\t' -> append("\\t")
                else -> append(c)
            }
        }
        val result = ElementManipulators.handleContentChange(element, rangeInElement, escaped)
        if (escaped == value || call.valueOf(result) == value) return result
        return ElementManipulators.handleContentChange(result, ElementManipulators.getValueTextRange(result), value)
    }

    override fun getVariants(): Array<Any> {
        if (call.role != GettextCall.Role.MSGID) return emptyArray()
        return PoCatalogIndex.allEntries(element.project, call.context)
            .groupBy { it.msgid.orEmpty() }
            .filterKeys { it.isNotEmpty() && '\n' !in it }
            .map { (msgid, entries) ->
                val translation = entries.firstNotNullOfOrNull { e -> e.msgstr.firstOrNull()?.takeIf { it.isNotEmpty() } }
                LookupElementBuilder.create(msgid)
                    .withIcon(PoIcons.FILE)
                    .withTypeText(translation?.let { PoEntry.shorten(it, 40) } ?: (entries.first().containingFile as PoFile).name, true)
            }.toTypedArray()
    }
}
