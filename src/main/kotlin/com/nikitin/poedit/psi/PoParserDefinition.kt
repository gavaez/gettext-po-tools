package com.nikitin.poedit.psi

import com.intellij.extapi.psi.ASTWrapperPsiElement
import com.intellij.lang.ASTNode
import com.intellij.lang.ParserDefinition
import com.intellij.openapi.project.Project
import com.intellij.psi.FileViewProvider
import com.intellij.psi.PsiElement
import com.intellij.psi.tree.TokenSet
import com.nikitin.poedit.lang.PoLexer
import com.nikitin.poedit.lang.PoTokenTypes

class PoParserDefinition : ParserDefinition {
    override fun createLexer(project: Project?) = PoLexer()
    override fun createParser(project: Project?) = PoParser()
    override fun getFileNodeType() = PoElementTypes.FILE
    override fun getCommentTokens(): TokenSet = TokenSet.EMPTY
    override fun getStringLiteralElements(): TokenSet = PoTokenTypes.STRINGS
    override fun createFile(viewProvider: FileViewProvider) = PoFile(viewProvider)

    override fun createElement(node: ASTNode): PsiElement = when (node.elementType) {
        PoElementTypes.ENTRY -> PoEntry(node)
        PoElementTypes.FIELD -> PoField(node)
        else -> ASTWrapperPsiElement(node)
    }
}
