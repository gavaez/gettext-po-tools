package com.nikitin.poedit.settings

import com.intellij.openapi.fileChooser.FileChooserDescriptorFactory
import com.intellij.openapi.options.BoundConfigurable
import com.intellij.openapi.ui.DialogPanel
import com.intellij.ui.dsl.builder.AlignX
import com.intellij.ui.dsl.builder.bindItem
import com.intellij.ui.dsl.builder.bindSelected
import com.intellij.ui.dsl.builder.bindText
import com.intellij.ui.dsl.builder.panel
import com.nikitin.poedit.compile.JsonFormat

class PoConfigurable : BoundConfigurable("Gettext PO") {
    override fun createPanel(): DialogPanel {
        val s = PoSettings.get()
        return panel {
            group("Poedit") {
                row("Poedit executable:") {
                    textFieldWithBrowseButton(FileChooserDescriptorFactory.singleFileOrDir().withTitle("Select Poedit"))
                        .bindText({ s.poeditPath.orEmpty() }, { s.poeditPath = it })
                        .align(AlignX.FILL)
                        .comment("Leave empty to locate Poedit automatically. On macOS an .app bundle can be selected.")
                }
            }
            group("Compilation to .mo") {
                row("Compiler:") {
                    comboBox(MoCompiler.entries).bindItem({ s.compiler }, { s.compiler = it ?: MoCompiler.BUILTIN })
                }
                row("msgfmt executable:") {
                    textFieldWithBrowseButton(FileChooserDescriptorFactory.singleFile().withTitle("Select msgfmt"))
                        .bindText({ s.msgfmtPath.orEmpty() }, { s.msgfmtPath = it })
                        .align(AlignX.FILL)
                }
                row { checkBox("Compile .mo when a .po file is saved").bindSelected({ s.compileOnSave }, { s.compileOnSave = it }) }
                row { checkBox("Include fuzzy translations").bindSelected({ s.includeFuzzy }, { s.includeFuzzy = it }) }
            }
            group("JSON export") {
                row("Format:") {
                    comboBox(JsonFormat.entries).bindItem({ s.jsonFormat }, { s.jsonFormat = it ?: JsonFormat.FLAT })
                }
                row { checkBox("Export .json when a .po file is saved").bindSelected({ s.exportJsonOnSave }, { s.exportJsonOnSave = it }) }
            }
            group("Update from Code") {
                row {
                    checkBox("Fuzzy matching").bindSelected({ s.fuzzyMatching }, { s.fuzzyMatching = it })
                        .comment("When a message in code is slightly changed (typo fix, rewording), keep its old translation " +
                            "marked as fuzzy, with the previous source text shown in the Translations tab.")
                }
            }
            group("Python") {
                row("Gettext functions:") {
                    expandableTextField().bindText({ s.gettextFunctions.orEmpty() }, { s.gettextFunctions = it })
                        .align(AlignX.FILL)
                        .comment("Comma-separated. String arguments of these calls are linked to .po entries.")
                }
            }
            group("JavaScript / TypeScript") {
                row("Gettext functions:") {
                    expandableTextField().bindText({ s.jsGettextFunctions.orEmpty() }, { s.jsGettextFunctions = it })
                        .align(AlignX.FILL)
                        .comment("Comma-separated, e.g. <code>t, \$t, __, pgettext</code>. Names containing <code>pgettext</code> " +
                            "take a context first, names containing <code>ngettext</code> take a plural form after the message.")
                }
            }
        }
    }
}
