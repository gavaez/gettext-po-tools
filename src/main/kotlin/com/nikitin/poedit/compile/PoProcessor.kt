package com.nikitin.poedit.compile

import com.intellij.execution.configurations.GeneralCommandLine
import com.intellij.execution.util.ExecUtil
import com.intellij.notification.Notification
import com.intellij.notification.NotificationGroupManager
import com.intellij.notification.NotificationType
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.application.runReadActionBlocking
import com.intellij.openapi.application.WriteAction
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.progress.Task
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.SystemInfo
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.util.EnvironmentUtil
import com.intellij.openapi.vfs.VirtualFile
import com.nikitin.poedit.model.PoCatalog
import com.nikitin.poedit.model.PoCatalogParser
import com.nikitin.poedit.settings.MoCompiler
import com.nikitin.poedit.settings.PoSettings
import java.io.File

/** Compiles .po files to .mo and exports them to .json, writing the results next to the source file. */
object PoProcessor {

    fun isCatalog(file: VirtualFile) = !file.isDirectory && file.extension.equals("po", ignoreCase = true)

    fun compile(project: Project?, files: List<VirtualFile>, notifySuccess: Boolean) {
        val settings = PoSettings.get()
        if (settings.compiler == MoCompiler.MSGFMT) {
            compileWithMsgfmt(project, files, notifySuccess)
            return
        }
        writeAll(project, files, "mo", if (notifySuccess) "Compiled" else null) { file, catalog ->
            MoWriter.compile(catalog, file.charset, settings.includeFuzzy)
        }
    }

    fun exportJson(project: Project?, files: List<VirtualFile>, notifySuccess: Boolean) {
        val settings = PoSettings.get()
        writeAll(project, files, "json", if (notifySuccess) "Exported" else null) { file, catalog ->
            JsonExporter.export(catalog, settings.jsonFormat, file.nameWithoutExtension, settings.includeFuzzy).toByteArray(Charsets.UTF_8)
        }
    }

    /** Converts each catalog and writes the result next to it; [verb] != null reports what was written. */
    private fun writeAll(
        project: Project?, files: List<VirtualFile>, extension: String, verb: String?,
        convert: (VirtualFile, PoCatalog) -> ByteArray,
    ) {
        val written = files.mapNotNull { file ->
            val catalog = readCatalog(file) ?: return@mapNotNull null
            writeSibling(file, extension, convert(file, catalog))
            "${file.nameWithoutExtension}.$extension (${catalog.stats().translated} translated)"
        }
        if (verb != null && written.isNotEmpty()) notify(project, "$verb: " + written.joinToString(), NotificationType.INFORMATION)
    }

    fun readCatalog(file: VirtualFile): PoCatalog? = runReadActionBlocking {
        if (!file.isValid) return@runReadActionBlocking null
        val text = FileDocumentManager.getInstance().getCachedDocument(file)?.immutableCharSequence
            ?: String(file.contentsToByteArray(), file.charset)
        PoCatalogParser.parse(text)
    }

    private fun writeSibling(file: VirtualFile, extension: String, bytes: ByteArray) {
        val write = Runnable {
            WriteAction.run<Exception> {
                val dir = file.parent ?: return@run
                val target = dir.findOrCreateChildData(PoProcessor, "${file.nameWithoutExtension}.$extension")
                target.setBinaryContent(bytes)
            }
        }
        val app = ApplicationManager.getApplication()
        if (app.isDispatchThread) write.run() else app.invokeAndWait(write)
    }

    private fun compileWithMsgfmt(project: Project?, files: List<VirtualFile>, notifySuccess: Boolean) {
        val fdm = FileDocumentManager.getInstance()
        files.mapNotNull { fdm.getCachedDocument(it) }.forEach(fdm::saveDocument)
        val includeFuzzy = PoSettings.get().includeFuzzy
        val msgfmt = resolveExecutable(PoSettings.get().msgfmtPath.orEmpty().ifBlank { "msgfmt" })

        object : Task.Backgroundable(project, "Compiling .po files", true) {
            override fun run(indicator: ProgressIndicator) {
                val ok = ArrayList<String>()
                for (file in files) {
                    indicator.text = file.name
                    val output = File(file.parent.path, "${file.nameWithoutExtension}.mo")
                    val cmd = GeneralCommandLine(msgfmt, "--check-format")
                        .apply { if (includeFuzzy) addParameter("--use-fuzzy") }
                        .withParameters("-o", output.path, file.path)
                        .withWorkingDirectory(File(file.parent.path).toPath())
                    val result = runCatching { ExecUtil.execAndGetOutput(cmd) }
                    val processOutput = result.getOrElse {
                        notify(project, "Cannot run msgfmt (${it.message}). Check the path in Settings | Tools | Gettext PO.", NotificationType.ERROR)
                        return
                    }
                    if (processOutput.exitCode != 0) {
                        notify(project, "msgfmt failed for ${file.name}:<br/><pre>${processOutput.stderr.escapeHtml()}</pre>", NotificationType.ERROR)
                    } else {
                        ok += output.name
                    }
                    LocalFileSystem.getInstance().refreshAndFindFileByIoFile(output)
                }
                if (notifySuccess && ok.isNotEmpty()) notify(project, "Compiled with msgfmt: " + ok.joinToString(), NotificationType.INFORMATION)
            }
        }.queue()
    }

    /** Finds a bare command name on PATH, including common Homebrew locations missing from GUI app environments. */
    fun resolveExecutable(command: String): String {
        if (command.contains('/') || command.contains('\\')) return command
        val dirs = EnvironmentUtil.getValue("PATH").orEmpty().split(File.pathSeparatorChar).filter { it.isNotEmpty() } +
            listOf("/opt/homebrew/bin", "/usr/local/bin", "/usr/bin")
        val names = if (SystemInfo.isWindows) listOf("$command.exe", "$command.cmd", "$command.bat", command) else listOf(command)
        return dirs.asSequence().flatMap { dir -> names.asSequence().map { File(dir, it) } }
            .firstOrNull { it.isFile && it.canExecute() }?.path ?: command
    }

    fun notify(project: Project?, content: String, type: NotificationType, title: String = "", configure: Notification.() -> Unit = {}) {
        NotificationGroupManager.getInstance().getNotificationGroup("Gettext PO")
            .createNotification(title, content, type).apply(configure).notify(project)
    }

    private fun String.escapeHtml() = replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
}
