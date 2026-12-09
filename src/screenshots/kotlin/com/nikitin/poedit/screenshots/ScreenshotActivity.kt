package com.nikitin.poedit.screenshots

import com.intellij.codeInsight.codeVision.settings.CodeVisionSettings
import com.intellij.find.FindManager
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.application.EDT
import com.intellij.openapi.diagnostic.logger
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.fileEditor.OpenFileDescriptor
import com.intellij.openapi.project.DumbService
import com.intellij.openapi.project.Project
import com.intellij.openapi.startup.ProjectActivity
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.openapi.wm.ToolWindowId
import com.intellij.openapi.wm.ToolWindowManager
import com.intellij.openapi.wm.WindowManager
import com.intellij.psi.PsiDocumentManager
import com.intellij.psi.PsiManager
import com.intellij.psi.PsiNameIdentifierOwner
import com.intellij.psi.util.parentOfType
import com.intellij.ui.EditorNotificationPanel
import com.intellij.ui.table.JBTable
import com.intellij.util.ui.UIUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.awt.Frame
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import javax.swing.JFrame

/**
 * Takes the README / Marketplace screenshots of the demo project and exits the IDE.
 * Active only when the `poedit.screenshots.dir` system property is set (see the `screenshots` Gradle task).
 */
class ScreenshotActivity : ProjectActivity {

    override suspend fun execute(project: Project) {
        val outDir = System.getProperty("poedit.screenshots.dir")?.let(::File) ?: return
        outDir.mkdirs()
        try {
            while (DumbService.isDumb(project)) delay(500)
            delay(3000)
            withContext(Dispatchers.EDT) { prepareFrame(project) }
            delay(1500)

            // 1. Translations tab on a fuzzy message: the previous source text is shown as a word diff.
            withContext(Dispatchers.EDT) { openTranslations(project, "locale/de/LC_MESSAGES/messages.po", "msgid \"%(count)d item in your cart\"") }
            delay(2500)
            withContext(Dispatchers.EDT) { focusFrame(project) }
            delay(1000)
            withContext(Dispatchers.EDT) { capture(project, File(outDir, "translations.png")) }

            // 2. A plural message with its forms.
            withContext(Dispatchers.EDT) { openTranslations(project, "locale/ru/LC_MESSAGES/messages.po", "msgid \"%(count)d item in your cart\"") }
            delay(2500)
            withContext(Dispatchers.EDT) { focusFrame(project) }
            delay(1000)
            withContext(Dispatchers.EDT) { capture(project, File(outDir, "plural.png")) }

            // 3. Python code with inspections, and Find Usages of a message.
            withContext(Dispatchers.EDT) { openCodeWithUsages(project) }
            delay(5000)
            withContext(Dispatchers.EDT) { focusFrame(project) }
            delay(1000)
            withContext(Dispatchers.EDT) { capture(project, File(outDir, "code.png")) }
        } catch (e: Throwable) {
            LOG.error("Screenshots failed", e)
        } finally {
            withContext(Dispatchers.EDT) { ApplicationManager.getApplication().exit(true, true, false) }
        }
    }

    private fun prepareFrame(project: Project) {
        val frame = WindowManager.getInstance().getFrame(project) ?: error("No frame")
        frame.extendedState = Frame.NORMAL
        frame.setBounds(40, 40, WIDTH, HEIGHT)
        ToolWindowManager.getInstance(project).getToolWindow(ToolWindowId.PROJECT_VIEW)?.hide()
        // Git author hints above every function only add noise.
        CodeVisionSettings.getInstance().codeVisionEnabled = false
    }

    private fun file(project: Project, path: String): VirtualFile =
        LocalFileSystem.getInstance().refreshAndFindFileByPath("${project.basePath}/$path") ?: error("No $path")

    /** Opens the catalog with the caret on [anchor], then switches to the Translations tab, which selects that message. */
    private fun openTranslations(project: Project, path: String, anchor: String) {
        val manager = FileEditorManager.getInstance(project)
        manager.openFiles.forEach(manager::closeFile)
        val vf = file(project, path)
        val offset = String(vf.contentsToByteArray(), vf.charset).indexOf(anchor).coerceAtLeast(0)
        manager.openTextEditor(OpenFileDescriptor(project, vf, offset), true)
        manager.setSelectedEditor(vf, "gettext-po-translations")
    }

    private fun openCodeWithUsages(project: Project) {
        val manager = FileEditorManager.getInstance(project)
        manager.openFiles.forEach(manager::closeFile)
        val code = file(project, "app/views.py")
        manager.openTextEditor(OpenFileDescriptor(project, code, 0), true)

        val catalog = file(project, "locale/ru/LC_MESSAGES/messages.po")
        val psi = PsiManager.getInstance(project).findFile(catalog) ?: error("No PSI for catalog")
        PsiDocumentManager.getInstance(project).commitAllDocuments()
        val offset = psi.text.indexOf("msgid \"Hello, %(name)s!\"") + "msgid \"".length
        val entry = psi.findElementAt(offset)?.parentOfType<PsiNameIdentifierOwner>() ?: error("No entry")
        FindManager.getInstance(project).findUsages(entry)
    }

    /** Brings the window to front and hides editor banners such as "No Python interpreter configured". */
    private fun focusFrame(project: Project) {
        val frame = WindowManager.getInstance().getFrame(project) as JFrame
        UIUtil.findComponentsOfType(frame.rootPane, EditorNotificationPanel::class.java).forEach { it.isVisible = false }
        frame.toFront()
        frame.requestFocus()
        // An unfocused table paints no selection.
        UIUtil.findComponentOfType(frame.rootPane, JBTable::class.java)?.takeIf { it.isShowing }?.requestFocusInWindow()
    }

    /**
     * Paints the IDE frame at 2x into a PNG. Unlike a screen capture, it can't pick up other windows or overlays
     * of the desktop, and needs no screen-recording permission.
     */
    private fun capture(project: Project, target: File) {
        val root = (WindowManager.getInstance().getFrame(project) as JFrame).rootPane
        val image = BufferedImage(root.width * SCALE, root.height * SCALE, BufferedImage.TYPE_INT_RGB)
        val g = image.createGraphics()
        try {
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
            g.scale(SCALE.toDouble(), SCALE.toDouble())
            root.paint(g)  // not printAll(): tables skip painting the selection when printing
        } finally {
            g.dispose()
        }
        ImageIO.write(image, "png", target)
        LOG.warn("Screenshot saved: $target")
    }

    private companion object {
        val LOG = logger<ScreenshotActivity>()
        const val WIDTH = 1200
        const val HEIGHT = 760
        const val SCALE = 2
    }
}
