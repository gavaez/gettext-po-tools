package com.nikitin.poedit.settings

import com.intellij.openapi.components.BaseState
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.SimplePersistentStateComponent
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage
import com.intellij.openapi.components.service
import com.nikitin.poedit.compile.JsonFormat

enum class MoCompiler(val title: String) {
    BUILTIN("Built-in"),
    MSGFMT("GNU msgfmt");

    override fun toString() = title
}

class PoSettingsState : BaseState() {
    /** Path to Poedit executable or .app bundle; empty means "find automatically". */
    var poeditPath by string("")
    var compiler by enum(MoCompiler.BUILTIN)
    var msgfmtPath by string("msgfmt")
    var compileOnSave by property(false)
    var includeFuzzy by property(false)
    var jsonFormat by enum(JsonFormat.FLAT)
    var exportJsonOnSave by property(false)
    /** "Update from Code": reuse translations of similar messages that disappeared from the code (as fuzzy). */
    var fuzzyMatching by property(true)
    /** Comma-separated names of Python gettext functions whose string arguments are treated as msgids. */
    var gettextFunctions by string(DEFAULT_FUNCTIONS)
    /** The same for JavaScript and TypeScript. */
    var jsGettextFunctions by string(DEFAULT_JS_FUNCTIONS)

    companion object {
        const val DEFAULT_FUNCTIONS = "_, _l, _lazy, N_, gettext, ngettext, pgettext, npgettext, " +
            "gettext_lazy, ngettext_lazy, pgettext_lazy, npgettext_lazy, gettext_noop, " +
            "ugettext, ungettext, ugettext_lazy, ungettext_lazy, lazy_gettext, lazy_ngettext, lazy_pgettext"
        const val DEFAULT_JS_FUNCTIONS = "t"
    }
}

@Service(Service.Level.APP)
@State(name = "GettextPoSettings", storages = [Storage("gettext-po.xml")])
class PoSettings : SimplePersistentStateComponent<PoSettingsState>(PoSettingsState()) {
    val pythonFunctionNames: Set<String> get() = names(state.gettextFunctions)
    val jsFunctionNames: Set<String> get() = names(state.jsGettextFunctions)

    private fun names(list: String?) = list.orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()

    companion object {
        fun get(): PoSettingsState = service<PoSettings>().state
        fun instance(): PoSettings = service()
    }
}
