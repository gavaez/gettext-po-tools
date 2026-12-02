package com.nikitin.poedit.lang

import com.intellij.lang.Language
import com.intellij.openapi.fileTypes.LanguageFileType
import com.intellij.openapi.util.IconLoader
import com.intellij.openapi.vfs.VirtualFile
import java.nio.charset.Charset
import javax.swing.Icon

object PoLanguage : Language("PO") {
    private fun readResolve(): Any = PoLanguage
    override fun getDisplayName() = "Gettext PO"
}

object PoIcons {
    @JvmField
    val FILE: Icon = IconLoader.getIcon("/icons/po.svg", PoIcons::class.java)
}

object PoFileType : LanguageFileType(PoLanguage) {
    override fun getName() = "Gettext PO"
    override fun getDescription() = "Gettext translation catalog"
    override fun getDefaultExtension() = "po"
    override fun getIcon() = PoIcons.FILE

    override fun extractCharsetFromFileContent(project: com.intellij.openapi.project.Project?, file: VirtualFile?, content: CharSequence): Charset? {
        val match = CHARSET.find(content.subSequence(0, minOf(content.length, 4096))) ?: return null
        return runCatching { Charset.forName(match.groupValues[1]) }.getOrNull()
    }

    private val CHARSET = Regex("""charset=([\w.:-]+)""")
}
