package com.nikitin.poedit.editor

import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.DialogWrapper
import com.intellij.openapi.ui.ValidationInfo
import com.intellij.ui.DocumentAdapter
import com.intellij.ui.components.JBCheckBox
import com.intellij.ui.components.JBTextArea
import com.intellij.ui.components.JBTextField
import com.intellij.ui.dsl.builder.AlignX
import com.intellij.ui.dsl.builder.panel
import com.intellij.ui.layout.selected
import com.intellij.util.ui.JBUI
import com.nikitin.poedit.model.PoCatalog
import javax.swing.JComponent
import javax.swing.event.DocumentEvent

/** Asks for the source text of a new message: optional context, msgid and optional plural form. */
class AddMessageDialog(project: Project, private val catalog: PoCatalog, otherCatalogs: Int) : DialogWrapper(project) {

    private val contextField = JBTextField()
    private val sourceArea = textArea()
    private val pluralBox = JBCheckBox("Plural form")
    private val pluralArea = textArea()
    private val allCatalogsBox = JBCheckBox("Also add to the other $otherCatalogs catalog(s) of the project").apply {
        isVisible = otherCatalogs > 0
    }

    val msgctxt: String? get() = contextField.text.takeIf { it.isNotEmpty() }
    val msgid: String get() = sourceArea.text
    val msgidPlural: String? get() = pluralArea.text.takeIf { pluralBox.isSelected }
    val addToAllCatalogs: Boolean get() = allCatalogsBox.isVisible && allCatalogsBox.isSelected

    /** Fields the user has typed into: an empty field is reported only after that, though OK stays disabled. */
    private val touched = HashSet<JComponent>()

    init {
        title = "Add Message"
        for (area in listOf(sourceArea, pluralArea)) {
            area.document.addDocumentListener(object : DocumentAdapter() {
                override fun textChanged(e: DocumentEvent) {
                    touched += area
                }
            })
        }
        init()
        initValidation()
    }

    override fun createCenterPanel(): JComponent = panel {
        row("Context:") { cell(contextField).align(AlignX.FILL).comment("Optional msgctxt, for the same text with different meanings") }
        row("Source text:") { scrollCell(sourceArea).align(AlignX.FILL) }
        row { cell(pluralBox) }
        row("Plural:") { scrollCell(pluralArea).align(AlignX.FILL) }.enabledIf(pluralBox.selected)
        row { cell(allCatalogsBox) }
    }.apply { preferredSize = JBUI.size(480, preferredSize.height) }

    override fun getPreferredFocusedComponent(): JComponent = sourceArea

    /** DialogWrapper validates a UI DSL panel only once by default; re-run [doValidate] as the user types. */
    override fun continuousValidation() = true

    override fun doValidate(): ValidationInfo? = when {
        msgid.isEmpty() -> empty("Source text must not be empty", sourceArea)
        pluralBox.isSelected && pluralArea.text.isEmpty() -> empty("Plural source text must not be empty", pluralArea)
        catalog.find(msgid, msgctxt) != null -> ValidationInfo("The catalog already has this message", sourceArea)
        else -> null
    }

    /** Disables OK; the message is shown only once the user has edited the field. */
    private fun empty(message: String, field: JComponent) =
        if (field in touched) ValidationInfo(message, field) else ValidationInfo("")

    private fun textArea() = JBTextArea(3, 40).apply {
        lineWrap = true
        wrapStyleWord = true
    }
}
