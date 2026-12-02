package com.nikitin.poedit.actions

import com.intellij.execution.configurations.GeneralCommandLine
import com.intellij.notification.NotificationAction
import com.intellij.notification.NotificationType
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.options.ShowSettingsUtil
import com.intellij.openapi.project.DumbAwareAction
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.SystemInfo
import com.intellij.openapi.vfs.VirtualFile
import com.nikitin.poedit.compile.PoProcessor
import com.nikitin.poedit.settings.PoConfigurable
import com.nikitin.poedit.settings.PoSettings
import java.io.File

abstract class PoFilesAction(private val includeTemplates: Boolean) : DumbAwareAction() {
    override fun getActionUpdateThread() = ActionUpdateThread.BGT

    protected fun files(e: AnActionEvent): List<VirtualFile> =
        e.getData(CommonDataKeys.VIRTUAL_FILE_ARRAY).orEmpty().filter { file ->
            !file.isDirectory && (PoProcessor.isCatalog(file) || includeTemplates && file.extension.equals("pot", true))
        }

    override fun update(e: AnActionEvent) {
        e.presentation.isEnabledAndVisible = files(e).isNotEmpty()
    }
}

class CompileMoAction : PoFilesAction(includeTemplates = false) {
    override fun actionPerformed(e: AnActionEvent) = PoProcessor.compile(e.project, files(e), notifySuccess = true)
}

class ExportJsonAction : PoFilesAction(includeTemplates = false) {
    override fun actionPerformed(e: AnActionEvent) = PoProcessor.exportJson(e.project, files(e), notifySuccess = true)
}

class OpenInPoeditAction : PoFilesAction(includeTemplates = true) {
    override fun actionPerformed(e: AnActionEvent) {
        val fdm = FileDocumentManager.getInstance()
        for (file in files(e)) {
            fdm.getCachedDocument(file)?.let(fdm::saveDocument)
            ApplicationManager.getApplication().executeOnPooledThread { launch(e.project, file) }
        }
    }

    private fun launch(project: Project?, file: VirtualFile) {
        val configured = PoSettings.get().poeditPath.orEmpty().trim()
        val cmd = when {
            SystemInfo.isMac && (configured.isEmpty() || configured.endsWith(".app")) ->
                GeneralCommandLine("open", "-a", configured.ifEmpty { "Poedit" }, file.path)
            configured.isNotEmpty() -> GeneralCommandLine(configured, file.path)
            SystemInfo.isWindows -> GeneralCommandLine(findWindowsPoedit() ?: "poedit.exe", file.path)
            else -> GeneralCommandLine(PoProcessor.resolveExecutable("poedit"), file.path)
        }
        try {
            val process = cmd.createProcess()
            // `open` reports a missing application only through its exit code.
            if (SystemInfo.isMac && cmd.exePath == "open" && process.waitFor() != 0) {
                failed(project, process.errorStream.bufferedReader().readText().trim())
            }
        } catch (ex: Exception) {
            failed(project, ex.message.orEmpty())
        }
    }

    private fun findWindowsPoedit(): String? =
        listOf(System.getenv("ProgramFiles(x86)"), System.getenv("ProgramFiles"), System.getenv("LOCALAPPDATA")?.let { "$it\\Programs" })
            .filterNotNull()
            .map { File(it, "Poedit\\Poedit.exe") }
            .firstOrNull { it.exists() }?.path

    private fun failed(project: Project?, details: String) {
        PoProcessor.notify(project, details.ifEmpty { "Poedit was not found." }, NotificationType.ERROR, "Cannot start Poedit") {
            addAction(NotificationAction.createSimpleExpiring("Configure path…") {
                ShowSettingsUtil.getInstance().showSettingsDialog(project, PoConfigurable::class.java)
            })
        }
    }
}
