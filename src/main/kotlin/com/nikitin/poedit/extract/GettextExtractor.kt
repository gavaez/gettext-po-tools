package com.nikitin.poedit.extract

import com.intellij.openapi.application.runReadActionBlocking
import com.intellij.openapi.editor.Document
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.roots.ProjectFileIndex
import com.intellij.openapi.util.TextRange
import com.intellij.openapi.vfs.VfsUtilCore
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiDocumentManager
import com.intellij.psi.PsiFile
import com.intellij.psi.PsiManager
import com.intellij.psi.PsiRecursiveElementWalkingVisitor
import com.intellij.psi.PsiElement
import com.nikitin.poedit.model.PoMessage
import com.nikitin.poedit.usage.GettextCall
import com.nikitin.poedit.usage.GettextCallDetector

/** Collects gettext messages from the source files under a directory, in order of appearance (like xgettext). */
object GettextExtractor {

    fun extract(project: Project, sourceRoot: VirtualFile): List<ExtractedMessage> {
        val detectors = GettextCallDetector.EP_NAME.extensionList
        if (detectors.isEmpty()) return emptyList()

        val files = runReadActionBlocking {
            val result = ArrayList<VirtualFile>()
            ProjectFileIndex.getInstance(project).iterateContentUnderDirectory(sourceRoot) { file ->
                if (!file.isDirectory) result += file
                true
            }
            result.sortedBy { it.path }
        }

        val builders = LinkedHashMap<String, Builder>()
        val indicator = ProgressManager.getInstance().progressIndicator
        for ((index, file) in files.withIndex()) {
            indicator?.checkCanceled()
            indicator?.fraction = index.toDouble() / files.size
            runReadActionBlocking {
                val psiFile = PsiManager.getInstance(project).findFile(file) ?: return@runReadActionBlocking
                val detector = detectors.firstOrNull { it.isApplicable(psiFile) } ?: return@runReadActionBlocking
                val path = VfsUtilCore.getRelativePath(file, sourceRoot) ?: file.path
                collect(psiFile, detector, path, builders)
            }
        }
        return builders.values.map { it.build() }
    }

    private fun collect(file: PsiFile, detector: GettextCallDetector, path: String, builders: MutableMap<String, Builder>) {
        val document = PsiDocumentManager.getInstance(file.project).getDocument(file) ?: return
        file.accept(object : PsiRecursiveElementWalkingVisitor() {
            override fun visitElement(element: PsiElement) {
                val call = detector.detect(element)
                if (call == null) {
                    super.visitElement(element)
                    return
                }
                if (call.msgid.isEmpty()) return
                val key = PoMessage.key(call.context, call.msgid)
                val builder = builders.getOrPut(key) { Builder(call.context, call.msgid) }
                when (call.role) {
                    GettextCall.Role.PLURAL -> builder.plural = builder.plural ?: call.valueOf(call.literal)
                    GettextCall.Role.MSGID -> {
                        val line = document.getLineNumber(element.textRange.startOffset)
                        builder.references += "$path:${line + 1}"
                        builder.comments += translatorNotes(document, line)
                        builder.flags += detector.formatFlags(call.msgid)
                    }
                }
            }
        })
    }

    /** Comment lines right above the call, starting from the one that mentions "Translators:" (xgettext `--add-comments`). */
    private fun translatorNotes(document: Document, line: Int): List<String> {
        val comments = ArrayList<String>()
        var current = line - 1
        while (current >= 0) {
            val text = document.getText(TextRange(document.getLineStartOffset(current), document.getLineEndOffset(current))).trim()
            val body = COMMENT.matchEntire(text)?.groupValues?.get(1) ?: break
            comments.add(0, body.trim())
            current--
        }
        val start = comments.indexOfFirst { it.contains("translators:", ignoreCase = true) }
        return if (start < 0) emptyList() else comments.drop(start)
    }

    private val COMMENT = Regex("""(?:#|//|/\*+|\*)\s?(.*?)(?:\*/)?""")

    private class Builder(val msgctxt: String?, val msgid: String) {
        var plural: String? = null
        val references = ArrayList<String>()
        val comments = LinkedHashSet<String>()
        val flags = LinkedHashSet<String>()

        fun build() = ExtractedMessage(msgctxt, msgid, plural, references.distinct(), comments.toList(), flags.toList())
    }
}
