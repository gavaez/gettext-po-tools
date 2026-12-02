package com.nikitin.poedit.editor

import com.intellij.openapi.fileEditor.FileEditor
import com.intellij.openapi.fileEditor.FileEditorPolicy
import com.intellij.openapi.fileEditor.FileEditorProvider
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.nikitin.poedit.lang.PoFileType

/** Adds a Poedit-like "Translations" tab next to the text editor of .po/.pot files. */
class PoTranslationEditorProvider : FileEditorProvider, DumbAware {
    override fun accept(project: Project, file: VirtualFile) = file.fileType == PoFileType
    override fun createEditor(project: Project, file: VirtualFile): FileEditor = PoTranslationEditor(project, file)
    override fun getEditorTypeId() = "gettext-po-translations"
    override fun getPolicy() = FileEditorPolicy.PLACE_AFTER_DEFAULT_EDITOR
}
