package com.nikitin.poedit.lang

import com.intellij.icons.AllIcons
import com.intellij.ide.structureView.StructureViewBuilder
import com.intellij.ide.structureView.StructureViewModel
import com.intellij.ide.structureView.StructureViewModelBase
import com.intellij.ide.structureView.StructureViewTreeElement
import com.intellij.ide.structureView.TreeBasedStructureViewBuilder
import com.intellij.ide.util.treeView.smartTree.TreeElement
import com.intellij.navigation.ItemPresentation
import com.intellij.pom.Navigatable
import com.intellij.lang.Commenter
import com.intellij.lang.PsiStructureViewFactory
import com.intellij.lang.folding.FoldingBuilderEx
import com.intellij.lang.folding.FoldingDescriptor
import com.intellij.openapi.editor.Document
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.util.TextRange
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.util.PsiTreeUtil
import com.nikitin.poedit.psi.PoEntry
import com.nikitin.poedit.psi.PoField
import com.nikitin.poedit.psi.PoFile

class PoCommenter : Commenter {
    override fun getLineCommentPrefix() = "# "
    override fun getBlockCommentPrefix(): String? = null
    override fun getBlockCommentSuffix(): String? = null
    override fun getCommentedBlockCommentPrefix(): String? = null
    override fun getCommentedBlockCommentSuffix(): String? = null
}

/** Folds multi-line strings (`msgid ""` followed by continuation lines) to a one-line preview. */
class PoFoldingBuilder : FoldingBuilderEx() {
    override fun buildFoldRegions(root: PsiElement, document: Document, quick: Boolean): Array<FoldingDescriptor> =
        PsiTreeUtil.findChildrenOfType(root, PoField::class.java)
            .filter { it.strings.size > 1 }
            .map { field ->
                val strings = field.strings
                FoldingDescriptor(field.node, TextRange(strings.first().textRange.startOffset, strings.last().textRange.endOffset))
            }.toTypedArray()

    override fun getPlaceholderText(node: com.intellij.lang.ASTNode): String {
        val value = (node.psi as? PoField)?.value ?: return "\"…\""
        return "\"" + PoEntry.shorten(value, 50) + "\""
    }

    override fun isCollapsedByDefault(node: com.intellij.lang.ASTNode) = false
}

class PoStructureViewFactory : PsiStructureViewFactory {
    override fun getStructureViewBuilder(psiFile: PsiFile): StructureViewBuilder? {
        if (psiFile !is PoFile) return null
        return object : TreeBasedStructureViewBuilder() {
            override fun createStructureViewModel(editor: Editor?): StructureViewModel =
                object : StructureViewModelBase(psiFile, editor, FileElement(psiFile)), StructureViewModel.ElementInfoProvider {
                    override fun isAlwaysShowsPlus(element: StructureViewTreeElement) = false
                    override fun isAlwaysLeaf(element: StructureViewTreeElement) = element is EntryElement
                }.withSuitableClasses(PoEntry::class.java)
        }
    }

    private abstract class PsiElement<T : com.intellij.psi.PsiElement>(val psi: T) : StructureViewTreeElement, ItemPresentation {
        override fun getValue(): Any = psi
        override fun getPresentation(): ItemPresentation = this
        override fun navigate(requestFocus: Boolean) = (psi as? Navigatable)?.navigate(requestFocus) ?: Unit
        override fun canNavigate() = (psi as? Navigatable)?.canNavigate() == true
        override fun canNavigateToSource() = (psi as? Navigatable)?.canNavigateToSource() == true
    }

    private class FileElement(file: PoFile) : PsiElement<PoFile>(file) {
        override fun getChildren(): Array<TreeElement> =
            psi.entries.filter { it.msgid != null }.map(::EntryElement).toTypedArray()
        override fun getPresentableText() = psi.name
        override fun getIcon(open: Boolean) = PoIcons.FILE
    }

    private class EntryElement(entry: PoEntry) : PsiElement<PoEntry>(entry) {
        override fun getChildren(): Array<TreeElement> = emptyArray()
        override fun getPresentableText() = psi.presentation.presentableText
        override fun getLocationString() = psi.presentation.locationString
        override fun getIcon(open: Boolean) = psi.presentation.getIcon(open) ?: AllIcons.Nodes.Tag
    }
}
