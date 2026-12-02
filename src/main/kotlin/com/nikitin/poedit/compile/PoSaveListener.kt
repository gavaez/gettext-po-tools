package com.nikitin.poedit.compile

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.project.ProjectLocator
import com.intellij.openapi.vfs.newvfs.BulkFileListener
import com.intellij.openapi.vfs.newvfs.events.VFileContentChangeEvent
import com.intellij.openapi.vfs.newvfs.events.VFileEvent
import com.nikitin.poedit.settings.PoSettings

/** Recompiles .mo / re-exports .json whenever a .po file is written to disk (by the IDE or an external tool like Poedit). */
class PoSaveListener : BulkFileListener {
    override fun after(events: List<VFileEvent>) {
        val settings = PoSettings.get()
        if (!settings.compileOnSave && !settings.exportJsonOnSave) return
        val files = events.filterIsInstance<VFileContentChangeEvent>().map { it.file }.filter(PoProcessor::isCatalog)
        if (files.isEmpty()) return

        ApplicationManager.getApplication().invokeLater {
            for ((project, group) in files.filter { it.isValid }.groupBy { ProjectLocator.getInstance().guessProjectForFile(it) }) {
                if (project?.isDisposed == true) continue
                if (settings.compileOnSave) PoProcessor.compile(project, group, notifySuccess = false)
                if (settings.exportJsonOnSave) PoProcessor.exportJson(project, group, notifySuccess = false)
            }
        }
    }
}
