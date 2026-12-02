package com.nikitin.poedit.extract

import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.openapi.vfs.VirtualFileSystem
import com.nikitin.poedit.settings.PoSettings
import java.io.File
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/** Writes a catalog built from extracted messages, creating the file or merging into the existing one. Runs on EDT. */
object CatalogGenerator {

    class Outcome(val file: VirtualFile, val result: CatalogUpdater.Result)

    fun write(
        project: Project,
        outputPath: String,
        messages: List<ExtractedMessage>,
        language: String?,
        fileSystem: VirtualFileSystem = LocalFileSystem.getInstance(),
    ): Outcome {
        val ioFile = File(outputPath)
        val template = ioFile.extension.equals("pot", ignoreCase = true)
        val existing = fileSystem.refreshAndFindFileByPath(outputPath)
        val document = existing?.let { FileDocumentManager.getInstance().getDocument(it) }
        val header = CatalogUpdater.NewHeader(project.name, language?.takeIf { it.isNotBlank() }, now())
        val result = CatalogUpdater.update(document?.text.orEmpty(), messages, template, header, PoSettings.get().fuzzyMatching)

        lateinit var file: VirtualFile
        WriteCommandAction.writeCommandAction(project).withName("Update Catalog from Code").run<Exception> {
            file = existing ?: createDirectories(fileSystem, ioFile.parentFile).createChildData(this, ioFile.name)
            val doc = FileDocumentManager.getInstance().getDocument(file) ?: error("Cannot open ${file.path}")
            doc.setText(result.text)
            FileDocumentManager.getInstance().saveDocument(doc)
        }
        return Outcome(file, result)
    }

    private fun createDirectories(fileSystem: VirtualFileSystem, dir: File): VirtualFile {
        fileSystem.refreshAndFindFileByPath(dir.path)?.let { return it }
        val parent = createDirectories(fileSystem, dir.parentFile ?: error("Cannot create $dir"))
        return parent.findChild(dir.name) ?: parent.createChildDirectory(this, dir.name)
    }

    fun now(): String = ZonedDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mmZ"))
}
