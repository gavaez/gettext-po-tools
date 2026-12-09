package com.nikitin.poedit.usage

import com.intellij.openapi.application.QueryExecutorBase
import com.intellij.psi.PsiReference
import com.intellij.psi.search.UsageSearchContext
import com.intellij.psi.search.searches.ReferencesSearch
import com.intellij.util.Processor
import com.nikitin.poedit.psi.PoEntry

/**
 * Finds `_("text")` calls referring to a PO entry. Python string literals are found through the word index
 * by the longest word of the msgid; [GettextReference.isReferenceTo] then checks the exact msgid and context.
 */
class GettextReferencesSearcher : QueryExecutorBase<PsiReference, ReferencesSearch.SearchParameters>(true) {
    override fun processQuery(params: ReferencesSearch.SearchParameters, consumer: Processor<in PsiReference>) {
        val entry = params.elementToSearch as? PoEntry ?: return
        val msgid = entry.msgid?.takeIf { it.isNotEmpty() } ?: return
        val word = longestWord(msgid) ?: return
        params.optimizer.searchWord(word, params.effectiveSearchScope, UsageSearchContext.IN_STRINGS, true, entry)
    }
}

private val WORD_SEPARATORS = Regex("[^\\p{L}\\p{N}_]+")

/** The longest word of [text], used to find string literals containing it through the word index. */
internal fun longestWord(text: String): String? = WORD_SEPARATORS.split(text).maxByOrNull { it.length }?.takeIf { it.isNotEmpty() }
