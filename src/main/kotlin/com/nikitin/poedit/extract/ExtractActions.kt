package com.nikitin.poedit.extract

import com.intellij.notification.NotificationType
import com.intellij.openapi.actionSystem.ActionPlaces
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.fileChooser.FileChooserDescriptorFactory
import com.intellij.openapi.fileEditor.OpenFileDescriptor
import com.intellij.openapi.observable.properties.PropertyGraph
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.progress.Task
import com.intellij.openapi.project.DumbAwareAction
import com.intellij.openapi.project.Project
import com.intellij.openapi.project.guessProjectDir
import com.intellij.openapi.ui.DialogWrapper
import com.intellij.openapi.ui.ValidationInfo
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.ui.dsl.builder.AlignX
import com.intellij.ui.dsl.builder.bindText
import com.intellij.ui.dsl.builder.columns
import com.intellij.ui.dsl.builder.panel
import com.nikitin.poedit.actions.PoFilesAction
import com.nikitin.poedit.compile.PoProcessor
import java.io.File
import javax.swing.JComponent

/** Scans the code for gettext calls and creates a new .po/.pot catalog (or merges into an existing one). */
class CreateCatalogFromCodeAction : DumbAwareAction() {
    override fun getActionUpdateThread() = ActionUpdateThread.BGT

    override fun update(e: AnActionEvent) {
        val file = e.getData(CommonDataKeys.VIRTUAL_FILE)
        e.presentation.isEnabledAndVisible = e.project != null && (file == null || file.isDirectory || e.place == ActionPlaces.MAIN_MENU)
    }

    override fun actionPerformed(e: AnActionEvent) {
        val project = e.project ?: return
        val selected = e.getData(CommonDataKeys.VIRTUAL_FILE)?.takeIf { it.isDirectory }
        val dialog = CreateCatalogDialog(project, selected ?: project.guessProjectDir())
        if (!dialog.showAndGet()) return
        val sourceRoot = LocalFileSystem.getInstance().findFileByPath(dialog.sourcePath) ?: return
        ExtractAndWrite.run(project, sourceRoot, dialog.outputPath, dialog.language)
    }
}

/** Re-scans the code and merges the messages into the selected catalogs. */
class UpdateFromCodeAction : PoFilesAction(includeTemplates = true) {
    override fun actionPerformed(e: AnActionEvent) {
        val project = e.project ?: return
        val root = project.guessProjectDir() ?: return
        for (file in files(e)) {
            val language = PoProcessor.readCatalog(file)?.language
            ExtractAndWrite.run(project, root, file.path, language)
        }
    }
}

internal object ExtractAndWrite {
    fun run(project: Project, sourceRoot: VirtualFile, outputPath: String, language: String?) {
        object : Task.Backgroundable(project, "Extracting gettext messages", true) {
            override fun run(indicator: ProgressIndicator) {
                val messages = GettextExtractor.extract(project, sourceRoot)
                ApplicationManager.getApplication().invokeLater {
                    if (project.isDisposed) return@invokeLater
                    val outcome = CatalogGenerator.write(project, outputPath, messages, language, sourceRoot.fileSystem)
                    OpenFileDescriptor(project, outcome.file).navigate(true)
                    val r = outcome.result
                    PoProcessor.notify(
                        project,
                        "${outcome.file.name}: ${r.total} messages from code, ${r.added} new" +
                            (if (r.fuzzyMatched > 0) ", ${r.fuzzyMatched} fuzzy-matched" else "") +
                            (if (r.obsoleted > 0) ", ${r.obsoleted} moved to obsolete" else ""),
                        NotificationType.INFORMATION,
                    )
                }
            }
        }.queue()
    }
}

class CreateCatalogDialog(project: Project, sourceDir: VirtualFile?) : DialogWrapper(project) {
    private val graph = PropertyGraph()
    private val source = graph.property(sourceDir?.path.orEmpty())
    private val languageProperty = graph.property("")
    private val domain = graph.property("messages")
    private val output = graph.lazyProperty { suggestOutput() }

    val sourcePath: String get() = source.get().trim()
    val outputPath: String get() = output.get().trim()
    val language: String? get() = languageProperty.get().trim().ifEmpty { null }

    init {
        title = "Create Catalog from Code"
        output.dependsOn(source, ::suggestOutput)
        output.dependsOn(languageProperty, ::suggestOutput)
        output.dependsOn(domain, ::suggestOutput)
        init()
    }

    private fun suggestOutput(): String {
        val lang = languageProperty.get().trim()
        val base = "${source.get().trim()}/locale"
        return if (lang.isEmpty()) "$base/${domain.get().trim()}.pot" else "$base/$lang/LC_MESSAGES/${domain.get().trim()}.po"
    }

    override fun createCenterPanel(): JComponent = panel {
        row("Scan sources in:") {
            textFieldWithBrowseButton(FileChooserDescriptorFactory.singleDir().withTitle("Source Folder"))
                .bindText(source).align(AlignX.FILL)
        }
        row("Language:") {
            textField().bindText(languageProperty).columns(10)
                .comment("Code such as <code>ru</code>, <code>de</code>, <code>pt_BR</code>. Leave empty to create a .pot template.")
        }
        row("Domain:") { textField().bindText(domain).columns(10) }
        row("Catalog file:") {
            textFieldWithBrowseButton(FileChooserDescriptorFactory.singleFile().withTitle("Catalog File"))
                .bindText(output).align(AlignX.FILL)
                .comment("If the file exists it is updated: translations are kept, new messages are added, " +
                    "messages no longer used in code become obsolete.")
        }
    }.apply { preferredSize = java.awt.Dimension(620, preferredSize.height) }

    override fun doValidate(): ValidationInfo? = when {
        !File(sourcePath).isDirectory -> ValidationInfo("Source folder does not exist")
        !outputPath.endsWith(".po") && !outputPath.endsWith(".pot") -> ValidationInfo("Catalog must be a .po or .pot file")
        else -> null
    }
}
