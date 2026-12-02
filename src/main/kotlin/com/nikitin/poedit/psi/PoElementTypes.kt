package com.nikitin.poedit.psi

import com.intellij.psi.tree.IElementType
import com.intellij.psi.tree.IFileElementType
import com.nikitin.poedit.lang.PoLanguage

class PoElementType(debugName: String) : IElementType(debugName, PoLanguage)

object PoElementTypes {
    @JvmField val FILE = IFileElementType(PoLanguage)
    @JvmField val ENTRY = PoElementType("ENTRY")
    @JvmField val FIELD = PoElementType("FIELD")
}
