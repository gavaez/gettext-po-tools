package com.nikitin.poedit.editor

import com.intellij.icons.AllIcons
import com.intellij.find.FindManager
import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.DefaultActionGroup
import com.intellij.openapi.actionSystem.IdeActions
import com.intellij.openapi.actionSystem.Separator
import com.intellij.openapi.editor.Document
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.ScrollType
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.fileEditor.TextEditor
import com.intellij.openapi.wm.IdeFocusManager
import com.intellij.openapi.fileEditor.OpenFileDescriptor
import com.intellij.openapi.fileEditor.impl.text.TextEditorProvider
import com.intellij.openapi.project.DumbAwareAction
import com.intellij.psi.PsiDocumentManager
import com.intellij.psi.PsiManager
import com.intellij.refactoring.rename.PsiElementRenameHandler
import com.intellij.ui.PopupHandler
import com.nikitin.poedit.psi.PoCatalogIndex
import com.nikitin.poedit.psi.PoFile
import com.nikitin.poedit.usage.PluralSourceEditing
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import javax.swing.SwingUtilities
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.editor.event.DocumentEvent
import com.intellij.openapi.editor.event.DocumentListener
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.fileEditor.FileEditor
import com.intellij.openapi.fileEditor.FileEditorState
import com.intellij.openapi.application.runReadActionBlocking
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.ThrowableComputable
import com.intellij.openapi.ui.ComboBox
import com.intellij.openapi.ui.Messages
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.util.UserDataHolderBase
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.ui.ColorUtil
import com.intellij.ui.ColoredTableCellRenderer
import com.intellij.ui.DocumentAdapter
import com.intellij.ui.JBColor
import com.intellij.ui.JBSplitter
import com.intellij.ui.SearchTextField
import com.intellij.ui.SimpleTextAttributes
import com.intellij.ui.components.JBCheckBox
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBScrollPane
import com.intellij.ui.components.JBTabbedPane
import com.intellij.ui.components.JBTextArea
import com.intellij.ui.table.JBTable
import com.intellij.util.Alarm
import com.intellij.util.ui.JBUI
import com.intellij.util.ui.UIUtil
import com.nikitin.poedit.lang.PoStrings
import com.nikitin.poedit.model.PoCatalog
import com.nikitin.poedit.model.PoCatalogParser
import com.nikitin.poedit.model.PoMessage
import com.nikitin.poedit.psi.PoEntry
import java.awt.BorderLayout
import java.awt.FlowLayout
import java.awt.event.ActionEvent
import java.awt.event.FocusAdapter
import java.awt.event.FocusEvent
import java.beans.PropertyChangeListener
import javax.swing.AbstractAction
import javax.swing.Icon
import javax.swing.JButton
import javax.swing.JEditorPane
import javax.swing.JComponent
import javax.swing.JPanel
import javax.swing.JTable
import javax.swing.KeyStroke
import javax.swing.ListSelectionModel
import javax.swing.event.DocumentEvent as SwingDocumentEvent
import javax.swing.table.AbstractTableModel

/**
 * Table of messages plus source/translation panes, editing the underlying document in place.
 * Only the `msgstr` block and the `#,` flags line of an edited message are rewritten, the rest of the file is untouched.
 */
class PoTranslationEditor(private val project: Project, private val file: VirtualFile) : UserDataHolderBase(), FileEditor {

    private enum class Filter(val title: String, val accepts: (PoMessage) -> Boolean) {
        ALL("All", { true }),
        NOT_DONE("Untranslated & fuzzy", { it.status != PoMessage.Status.TRANSLATED }),
        UNTRANSLATED("Untranslated", { it.status == PoMessage.Status.UNTRANSLATED }),
        FUZZY("Fuzzy", { it.status == PoMessage.Status.FUZZY }),
        TRANSLATED("Translated", { it.status == PoMessage.Status.TRANSLATED });

        override fun toString() = title
    }

    private val document = FileDocumentManager.getInstance().getDocument(file)
        ?: error("No document for ${file.path}")
    private val disposable = Disposer.newDisposable("PoTranslationEditor")
    private val applyAlarm = Alarm(Alarm.ThreadToUse.SWING_THREAD, disposable)
    private val reparseAlarm = Alarm(Alarm.ThreadToUse.SWING_THREAD, disposable)

    private var catalog: PoCatalog = PoCatalogParser.parse(document.immutableCharSequence)
    private var rows: List<PoMessage> = emptyList()
    private var selectedKey: String? = null

    /** Set while this editor writes into the document, so its own changes don't trigger a full reload. */
    private var applying = false
    /** Set while texts are pushed into the Swing components, so they aren't treated as user edits. */
    private var loading = false
    /** Set while the table is refreshed, so selection events are ignored. */
    private var refreshing = false

    private val tableModel = object : AbstractTableModel() {
        override fun getRowCount() = rows.size
        override fun getColumnCount() = 2
        override fun getColumnName(column: Int) = if (column == 0) "Source text" else "Translation"
        override fun getValueAt(row: Int, column: Int): Any = rows[row]
    }
    private val table = JBTable(tableModel)
    private val search = SearchTextField(false)
    private val filter = ComboBox(Filter.entries.toTypedArray())
    private val stats = JBLabel()

    private val sourceArea = textArea(editable = false)
    private val pluralSourceArea = textArea(editable = false)
    private val sourceTabs = JBTabbedPane()
    private val sourceHolder = JPanel(BorderLayout())
    private val translationHolder = JPanel(BorderLayout())
    private val translationAreas = ArrayList<JBTextArea>()
    private val fuzzyBox = JBCheckBox("Needs work (fuzzy)")
    private val copySourceButton = JButton("Copy Source", AllIcons.Actions.Copy)
    private val addAction = object : DumbAwareAction("Add Message…", "Add a new message", AllIcons.General.Add) {
        override fun getActionUpdateThread() = ActionUpdateThread.EDT
        override fun update(e: AnActionEvent) {
            e.presentation.isEnabled = document.isWritable
        }
        override fun actionPerformed(e: AnActionEvent) = addMessage()
    }
    private val deleteAction = object : DumbAwareAction("Delete Message…", "Delete the selected message", AllIcons.General.Remove) {
        override fun getActionUpdateThread() = ActionUpdateThread.EDT
        override fun update(e: AnActionEvent) {
            e.presentation.isEnabled = document.isWritable && currentMessage() != null
        }
        override fun actionPerformed(e: AnActionEvent) = deleteMessage()
    }
    private val notes = JBLabel().apply {
        setCopyable(true)
        verticalAlignment = JBLabel.TOP
        foreground = UIUtil.getContextHelpForeground()
        border = JBUI.Borders.empty(4, 6)
    }
    private val previousPane = JEditorPane("text/html", "").apply {
        isEditable = false
        isOpaque = false
        putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, true)
        font = JBUI.Fonts.label()
    }
    private val previousPanel = JPanel(BorderLayout()).apply {
        border = JBUI.Borders.emptyTop(6)
        add(JBLabel("Previous source text (the translation was made for it):").apply {
            foreground = UIUtil.getContextHelpForeground()
            border = JBUI.Borders.emptyBottom(2)
        }, BorderLayout.NORTH)
        add(previousPane, BorderLayout.CENTER)
        isVisible = false
    }
    private val root: JComponent = buildUi()

    init {
        document.addDocumentListener(object : DocumentListener {
            override fun documentChanged(event: DocumentEvent) {
                if (applying) return
                reparseAlarm.cancelAllRequests()
                reparseAlarm.addRequest({ reparse(selfInitiated = false) }, 300)
            }
        }, disposable)
        refilter()
        if (rows.isNotEmpty()) table.selectionModel.setSelectionInterval(0, 0)
    }

    // region UI

    private fun buildUi(): JComponent {
        table.setShowGrid(false)
        table.selectionModel.selectionMode = ListSelectionModel.SINGLE_SELECTION
        table.tableHeader.reorderingAllowed = false
        table.setDefaultRenderer(Any::class.java, MessageRenderer())
        table.selectionModel.addListSelectionListener { e ->
            if (!e.valueIsAdjusting && !refreshing) onSelectionChanged()
        }
        installContextMenu()

        search.textEditor.emptyText.text = "Search source, translation or context"
        search.addDocumentListener(object : DocumentAdapter() {
            override fun textChanged(e: SwingDocumentEvent) = refilter()
        })
        filter.addActionListener { refilter() }

        val topBar = JPanel(BorderLayout(JBUI.scale(8), 0)).apply {
            border = JBUI.Borders.empty(4, 6)
            add(search, BorderLayout.CENTER)
            add(JPanel(FlowLayout(FlowLayout.RIGHT, JBUI.scale(8), 0)).apply {
                add(ActionManager.getInstance().createActionToolbar("GettextTranslations", DefaultActionGroup(addAction, deleteAction), true).apply {
                    targetComponent = table
                    component.border = JBUI.Borders.empty()
                }.component)
                add(filter)
                add(stats)
            }, BorderLayout.EAST)
        }
        val listPanel = JPanel(BorderLayout()).apply {
            add(topBar, BorderLayout.NORTH)
            add(JBScrollPane(table), BorderLayout.CENTER)
        }

        fuzzyBox.addActionListener { applyNow() }
        copySourceButton.addActionListener {
            val msg = currentMessage() ?: return@addActionListener
            translationAreas.forEachIndexed { i, area ->
                area.text = if (msg.isPlural && i > 0) msg.msgidPlural.orEmpty() else msg.msgid
            }
        }

        val sourceContent = JPanel(BorderLayout()).apply {
            add(sourceHolder, BorderLayout.CENTER)
            add(previousPanel, BorderLayout.SOUTH)
        }
        val sourcePanel = section("Source text", sourceContent)
        val translationHeader = JPanel(FlowLayout(FlowLayout.RIGHT, JBUI.scale(8), 0)).apply {
            add(copySourceButton)
            add(fuzzyBox)
        }
        val translationPanel = section("Translation", translationHolder, translationHeader)

        val details = JBSplitter(true, 0.4f).apply {
            firstComponent = sourcePanel
            secondComponent = translationPanel
        }
        val bottom = JPanel(BorderLayout()).apply {
            add(details, BorderLayout.CENTER)
            add(notes, BorderLayout.SOUTH)
        }

        return JBSplitter(true, 0.55f).apply {
            firstComponent = listPanel
            secondComponent = bottom
        }
    }

    private fun installContextMenu() {
        // Right click selects the row under the cursor before the menu opens.
        table.addMouseListener(object : MouseAdapter() {
            override fun mousePressed(e: MouseEvent) {
                if (!SwingUtilities.isRightMouseButton(e)) return
                val row = table.rowAtPoint(e.point)
                if (row >= 0 && row != table.selectedRow) table.selectionModel.setSelectionInterval(row, row)
            }
        })
        val actionManager = ActionManager.getInstance()
        val findUsages = entryAction("Find Usages", AllIcons.Actions.Find) { entry ->
            FindManager.getInstance(project).findUsages(entry)
        }
        val rename = entryAction("Rename Message…", null) { entry ->
            PsiElementRenameHandler.invoke(entry, project, entry, null)
        }
        val editPlural = entryAction("Edit Plural Source…", null, enabled = { it.isPlural }) { entry ->
            PluralSourceEditing.edit(project, entry)
        }
        val showInText = entryAction("Show in Text Editor", AllIcons.FileTypes.Text) { entry ->
            FileEditorManager.getInstance(project).setSelectedEditor(file, TextEditorProvider.getInstance().editorTypeId)
            OpenFileDescriptor(project, file, entry.textOffset).navigate(true)
        }
        findUsages.registerCustomShortcutSet(actionManager.getAction(IdeActions.ACTION_FIND_USAGES).shortcutSet, table)
        rename.registerCustomShortcutSet(actionManager.getAction(IdeActions.ACTION_RENAME).shortcutSet, table)
        addAction.registerCustomShortcutSet(actionManager.getAction(IdeActions.ACTION_NEW_ELEMENT).shortcutSet, table)
        deleteAction.registerCustomShortcutSet(actionManager.getAction(IdeActions.ACTION_DELETE).shortcutSet, table)
        PopupHandler.installPopupMenu(table, DefaultActionGroup(addAction, deleteAction, Separator.getInstance(), findUsages, rename, editPlural, Separator.getInstance(), showInText), "GettextTranslationsTable")
    }

    private fun entryAction(
        text: String, icon: Icon?, enabled: (PoMessage) -> Boolean = { true }, perform: (PoEntry) -> Unit,
    ) = object : DumbAwareAction(text, null, icon) {
        override fun getActionUpdateThread() = ActionUpdateThread.EDT
        override fun update(e: AnActionEvent) {
            e.presentation.isEnabled = currentMessage()?.let(enabled) == true
        }
        override fun actionPerformed(e: AnActionEvent) {
            selectedEntry()?.let(perform)
        }
    }

    /** PSI of the selected message, after pending edits are written and the document is committed. */
    private fun selectedEntry(): PoEntry? {
        flushPendingEdits()
        val key = selectedKey ?: return null
        PsiDocumentManager.getInstance(project).commitDocument(document)
        val psiFile = PsiManager.getInstance(project).findFile(file) as? PoFile ?: return null
        return psiFile.entriesByKey[key]?.firstOrNull()
    }

    private fun section(title: String, content: JComponent, extra: JComponent? = null) = JPanel(BorderLayout()).apply {
        border = JBUI.Borders.empty(4, 6)
        add(JPanel(BorderLayout()).apply {
            add(JBLabel(title).apply { font = JBUI.Fonts.label().asBold() }, BorderLayout.WEST)
            extra?.let { add(it, BorderLayout.EAST) }
            border = JBUI.Borders.emptyBottom(4)
        }, BorderLayout.NORTH)
        add(content, BorderLayout.CENTER)
    }

    private fun textArea(editable: Boolean) = JBTextArea().apply {
        lineWrap = true
        wrapStyleWord = true
        isEditable = editable
        font = JBUI.Fonts.label(JBUI.Fonts.label().size2D + 1)
        border = JBUI.Borders.empty(4)
    }

    private fun createTranslationArea(): JBTextArea = textArea(editable = true).apply {
        document.addDocumentListener(object : DocumentAdapter() {
            override fun textChanged(e: SwingDocumentEvent) {
                if (loading) return
                // Like Poedit: editing a translation clears the "needs work" state.
                if (fuzzyBox.isSelected) fuzzyBox.isSelected = false
                applyAlarm.cancelAllRequests()
                applyAlarm.addRequest(::applyNow, 400)
            }
        })
        addFocusListener(object : FocusAdapter() {
            override fun focusLost(e: FocusEvent) = flushPendingEdits()
        })
        bindKey(this, "control DOWN", "nextMessage") { moveSelection(+1) }
        bindKey(this, "control UP", "previousMessage") { moveSelection(-1) }
    }

    private fun bindKey(component: JComponent, stroke: String, name: String, action: () -> Unit) {
        component.inputMap.put(KeyStroke.getKeyStroke(stroke), name)
        component.actionMap.put(name, object : AbstractAction() {
            override fun actionPerformed(e: ActionEvent) = action()
        })
    }

    private fun moveSelection(delta: Int) {
        val next = table.selectedRow + delta
        if (next in rows.indices) {
            table.selectionModel.setSelectionInterval(next, next)
            table.scrollRectToVisible(table.getCellRect(next, 0, true))
            translationAreas.firstOrNull()?.requestFocusInWindow()
        }
    }

    // endregion

    // region model <-> UI

    private fun currentMessage(): PoMessage? = selectedKey?.let { catalog[it] }

    private fun refilter() {
        val query = search.text.trim()
        val mode = filter.item ?: Filter.ALL
        rows = catalog.translatable.filter { msg ->
            mode.accepts(msg) && (query.isEmpty() || listOfNotNull(msg.msgid, msg.msgidPlural, msg.msgctxt).plus(msg.msgstr)
                .any { it.contains(query, ignoreCase = true) })
        }
        refreshTable()
        updateStats()
    }

    private fun refreshTable() {
        refreshing = true
        try {
            tableModel.fireTableDataChanged()
            val index = rows.indexOfFirst { it.key == selectedKey }
            if (index >= 0) table.selectionModel.setSelectionInterval(index, index)
        } finally {
            refreshing = false
        }
    }

    private fun updateStats() {
        val s = catalog.stats()
        val percent = if (s.total == 0) 100 else s.translated * 100 / s.total
        stats.text = "$percent% translated · ${s.fuzzy} fuzzy · ${s.untranslated} untranslated · ${s.total} total"
    }

    private fun onSelectionChanged() {
        val newKey = rows.getOrNull(table.selectedRow)?.key
        if (newKey == selectedKey) return
        flushPendingEdits()
        selectedKey = newKey
        refreshTable()
        loadSelection(force = true)
    }

    /** Pushes the selected message into the source/translation panes. Without [force], only changed texts are replaced. */
    private fun loadSelection(force: Boolean) {
        loading = true
        try {
            val msg = currentMessage()
            val editable = msg != null && document.isWritable
            copySourceButton.isEnabled = editable
            fuzzyBox.isEnabled = editable

            val formCount = when {
                msg == null -> 1
                msg.isPlural -> maxOf(catalog.pluralCount, msg.msgstr.size)
                else -> 1
            }
            if (force || translationAreas.size != formCount) rebuildEditors(msg, formCount)

            sourceArea.setTextIfChanged(msg?.msgid.orEmpty())
            pluralSourceArea.setTextIfChanged(msg?.msgidPlural.orEmpty())
            translationAreas.forEachIndexed { i, area ->
                area.isEditable = editable
                area.setTextIfChanged(msg?.msgstr?.getOrNull(i).orEmpty())
            }
            fuzzyBox.isSelected = msg?.isFuzzy == true
            updatePrevious(msg)
            notes.text = msg?.let(::notesHtml).orEmpty()
        } finally {
            loading = false
        }
    }

    private fun rebuildEditors(msg: PoMessage?, formCount: Int) {
        sourceHolder.removeAll()
        if (msg?.isPlural == true) {
            sourceTabs.removeAll()
            sourceTabs.addTab("Singular", JBScrollPane(sourceArea))
            sourceTabs.addTab("Plural", JBScrollPane(pluralSourceArea))
            sourceHolder.add(sourceTabs, BorderLayout.CENTER)
        } else {
            sourceHolder.add(JBScrollPane(sourceArea), BorderLayout.CENTER)
        }

        translationHolder.removeAll()
        if (translationAreas.size != formCount) {
            translationAreas.clear()
            repeat(formCount) { translationAreas += createTranslationArea() }
        }
        if (msg?.isPlural == true) {
            val tabs = JBTabbedPane()
            translationAreas.forEachIndexed { i, area -> tabs.addTab("Form $i", JBScrollPane(area)) }
            translationHolder.add(tabs, BorderLayout.CENTER)
        } else {
            translationHolder.add(JBScrollPane(translationAreas.first()), BorderLayout.CENTER)
        }
        sourceHolder.revalidate(); sourceHolder.repaint()
        translationHolder.revalidate(); translationHolder.repaint()
    }

    /** Shows what changed in the source since the (fuzzy) translation was made: removed words struck out, added ones highlighted. */
    private fun updatePrevious(msg: PoMessage?) {
        val previous = msg?.previous?.takeIf { msg.isFuzzy }
        previousPanel.isVisible = previous != null
        if (previous == null) return
        val lines = ArrayList<String>()
        lines += diffHtml(previous.msgid, msg.msgid)
        if (msg.msgidPlural != null || previous.msgidPlural != null) {
            lines += diffHtml(previous.msgidPlural.orEmpty(), msg.msgidPlural.orEmpty())
        }
        if (previous.msgctxt != msg.msgctxt) lines += "<i>Context:</i> " + diffHtml(previous.msgctxt.orEmpty(), msg.msgctxt.orEmpty())
        previousPane.text = "<html><body>" + lines.joinToString("<br/>") + "</body></html>"
    }

    private fun diffHtml(old: String, new: String): String = WordDiff.diff(old, new).joinToString("") { chunk ->
        val text = PoStrings.toHtml(chunk.text)
        when (chunk.op) {
            WordDiff.Op.SAME -> text
            WordDiff.Op.REMOVED -> "<span style='background-color:${ColorUtil.toHtmlColor(REMOVED_COLOR)}'><s>$text</s></span>"
            WordDiff.Op.ADDED -> "<span style='background-color:${ColorUtil.toHtmlColor(ADDED_COLOR)}'>$text</span>"
        }
    }

    private fun notesHtml(msg: PoMessage): String {
        val parts = ArrayList<String>()
        msg.msgctxt?.let { parts += "<b>Context:</b> ${PoStrings.toHtml(it)}" }
        if (msg.extractedComments.isNotEmpty()) parts += "<b>Notes for translators:</b> " + msg.extractedComments.joinToString("<br/>") { PoStrings.toHtml(it) }
        if (msg.translatorComments.isNotEmpty()) parts += "<b>Comment:</b> " + msg.translatorComments.joinToString("<br/>") { PoStrings.toHtml(it) }
        if (msg.references.isNotEmpty()) parts += "<b>References:</b> " + PoStrings.toHtml(msg.references.take(8).joinToString(" ")) + if (msg.references.size > 8) " …" else ""
        val formats = msg.flags.filter { it != "fuzzy" }
        if (formats.isNotEmpty()) parts += "<b>Flags:</b> " + PoStrings.toHtml(formats.joinToString(", "))
        return if (parts.isEmpty()) "" else "<html>" + parts.joinToString("<br/>") + "</html>"
    }

    private fun reparse(selfInitiated: Boolean) {
        val oldIndex = catalog.messages.indexOf(currentMessage())
        catalog = PoCatalogParser.parse(document.immutableCharSequence)
        // The selected message was renamed or deleted (here or in the text): select the message at the same position.
        if (oldIndex >= 0 && currentMessage() == null) {
            (catalog.messages.getOrNull(oldIndex) ?: catalog.messages.lastOrNull())?.takeIf { !it.isHeader }?.let { selectedKey = it.key }
        }
        refilter()
        if (!selfInitiated) loadSelection(force = false)
    }

    // endregion

    // region writing

    /** Asks for a new message and adds it untranslated to this catalog and, optionally, to the other catalogs of the project. */
    private fun addMessage() {
        flushPendingEdits()
        val others = ProgressManager.getInstance().runProcessWithProgressSynchronously(ThrowableComputable {
            runReadActionBlocking { PoCatalogIndex.catalogs(project).mapNotNull { it.virtualFile }.filter { it != file } }
        }, "Looking for catalogs", true, project)
        val dialog = AddMessageDialog(project, catalog, others.size)
        if (!dialog.showAndGet()) return

        if (!editCatalogs("Add Message", if (dialog.addToAllCatalogs) others else emptyList()) {
                PoDocumentEdits.addMessage(it, dialog.msgctxt, dialog.msgid, dialog.msgidPlural)
            }) return
        selectMessage(PoMessage.key(dialog.msgctxt, dialog.msgid))
        translationAreas.firstOrNull()?.requestFocusInWindow()
    }

    /** Deletes the selected message from this catalog and, if confirmed, from the other catalogs that have it. */
    private fun deleteMessage() {
        flushPendingEdits()
        val msg = currentMessage() ?: return
        val others = ProgressManager.getInstance().runProcessWithProgressSynchronously(ThrowableComputable {
            runReadActionBlocking {
                PoCatalogIndex.find(project, msg.msgid, msg.msgctxt).mapNotNull { it.containingFile.virtualFile }.filter { it != file }.distinct()
            }
        }, "Looking for catalogs", true, project)

        val options = if (others.isEmpty()) arrayOf("Delete", "Cancel") else arrayOf("Delete", "Delete from All ${others.size + 1} Catalogs", "Cancel")
        val choice = Messages.showDialog(
            project, "Delete message \"${PoEntry.shorten(msg.msgid)}\" and its translations?",
            "Delete Message", options, 0, Messages.getQuestionIcon(),
        )
        if (choice < 0 || choice == options.lastIndex) return
        editCatalogs("Delete Message", if (choice == 1) others else emptyList()) { PoDocumentEdits.deleteMessage(it, msg.key) }
        // reparse() moved the selection to the message that took the deleted one's place.
        loadSelection(force = true)
        table.requestFocusInWindow()
    }

    /**
     * Applies [edit] to this catalog and to [others] in one command, undoable at once, then reloads the table.
     * @return false if this catalog is read-only.
     */
    private fun editCatalogs(name: String, others: List<VirtualFile>, edit: (Document) -> Unit): Boolean {
        val fdm = FileDocumentManager.getInstance()
        val targets = (listOf(document) + others.mapNotNull(fdm::getDocument)).filter { fdm.requestWriting(it, project) }
        if (document !in targets) return false
        applying = true
        try {
            WriteCommandAction.writeCommandAction(project).withName(name)
                .apply { if (targets.size > 1) withGlobalUndo() }
                .run<RuntimeException> { targets.forEach(edit) }
        } finally {
            applying = false
        }
        reparse(selfInitiated = true)
        return true
    }

    private fun flushPendingEdits() {
        if (applyAlarm.activeRequestCount > 0) applyNow()
    }

    private fun applyNow() {
        applyAlarm.cancelAllRequests()
        if (loading) return
        val key = selectedKey ?: return
        val translations = translationAreas.map { it.text }
        val fuzzy = fuzzyBox.isSelected

        if (!FileDocumentManager.getInstance().requestWriting(document, project)) return

        applying = true
        try {
            WriteCommandAction.writeCommandAction(project).withName("Edit Translation").withGroupId("po.translation.${key.hashCode()}").run<RuntimeException> {
                PoDocumentEdits.setTranslation(document, key, translations, fuzzy)
            }
        } finally {
            applying = false
        }
        reparse(selfInitiated = true)
    }

    // endregion

    private fun JBTextArea.setTextIfChanged(value: String) {
        if (text != value) {
            text = value
            caretPosition = 0
        }
    }

    private inner class MessageRenderer : ColoredTableCellRenderer() {
        override fun customizeCellRenderer(table: JTable, value: Any?, selected: Boolean, hasFocus: Boolean, row: Int, column: Int) {
            val msg = value as? PoMessage ?: return
            border = JBUI.Borders.empty(1, 4)
            if (column == 0) {
                icon = PoEntry.statusIcon(msg.status)
                msg.msgctxt?.let { append("[$it] ", SimpleTextAttributes.GRAYED_ATTRIBUTES) }
                val style = if (msg.status == PoMessage.Status.UNTRANSLATED) SimpleTextAttributes.REGULAR_BOLD_ATTRIBUTES else SimpleTextAttributes.REGULAR_ATTRIBUTES
                append(PoEntry.shorten(msg.msgid, 200), style)
            } else {
                val text = msg.msgstr.firstOrNull().orEmpty()
                when (msg.status) {
                    PoMessage.Status.FUZZY -> append(PoEntry.shorten(text, 200), SimpleTextAttributes(SimpleTextAttributes.STYLE_ITALIC, FUZZY_COLOR))
                    else -> append(PoEntry.shorten(text, 200))
                }
            }
        }
    }

    // region FileEditor

    override fun getComponent() = root
    override fun getPreferredFocusedComponent(): JComponent = table
    override fun getName() = "Translations"
    override fun getFile() = file
    override fun setState(state: FileEditorState) {}
    override fun isModified() = false
    override fun isValid() = file.isValid
    override fun addPropertyChangeListener(listener: PropertyChangeListener) {}
    override fun removePropertyChangeListener(listener: PropertyChangeListener) {}

    override fun selectNotify() {
        // The text tab may have changed the document while this tab was hidden.
        reparseAlarm.cancelAllRequests()
        reparse(selfInitiated = false)
        // Select the message under the caret of the text tab and focus it in the table.
        textEditor()?.let { catalog.messageAt(it.caretModel.offset) }?.takeIf { !it.isHeader }?.let { selectMessage(it.key) }
        IdeFocusManager.getInstance(project).requestFocus(table, true)
    }

    override fun deselectNotify() {
        flushPendingEdits()
        // Put the caret of the text tab on the selected message.
        val msg = currentMessage() ?: return
        val editor = textEditor() ?: return
        val offset = MSGID_LINE.find(document.immutableCharSequence.subSequence(msg.range.startOffset, msg.range.endOffset))
            ?.let { msg.range.startOffset + it.range.first } ?: msg.range.startOffset
        editor.caretModel.moveToOffset(offset)
        editor.selectionModel.removeSelection()
        editor.scrollingModel.scrollToCaret(ScrollType.CENTER)
    }

    private fun textEditor(): Editor? =
        FileEditorManager.getInstance(project).getEditors(file).filterIsInstance<TextEditor>().firstOrNull()?.editor

    /** Selects the message, resetting the search and filter if they hide it, and scrolls the table to it. */
    private fun selectMessage(key: String) {
        if (key != selectedKey) {
            flushPendingEdits()
            selectedKey = key
            if (rows.none { it.key == key }) {
                search.text = ""
                filter.item = Filter.ALL
            }
            refreshTable()
            loadSelection(force = true)
        }
        val row = rows.indexOfFirst { it.key == key }
        if (row >= 0) table.scrollRectToVisible(table.getCellRect(row, 0, true))
    }

    override fun dispose() = Disposer.dispose(disposable)

    // endregion

    private companion object {
        val FUZZY_COLOR = JBColor(0xB86E00, 0xE0A040)
        val REMOVED_COLOR = JBColor(0xFFD7D5, 0x5E3333)
        val ADDED_COLOR = JBColor(0xC9F2D0, 0x2E5238)
        val MSGID_LINE = Regex("^msgid ", RegexOption.MULTILINE)
    }
}
