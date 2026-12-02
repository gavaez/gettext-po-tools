package com.nikitin.poedit

import org.junit.Assert.assertEquals
import java.io.File

/** GNU gettext command line tools, if installed; tests that compare with them are skipped otherwise. */
object GettextTools {
    fun find(name: String): File? =
        listOf("/opt/homebrew/bin", "/usr/local/bin", "/usr/bin").map { File(it, name) }.firstOrNull { it.canExecute() }

    /** Runs a tool, asserting success; returns its output, or null if the tool is not installed. */
    fun run(name: String, vararg args: String): String? {
        val tool = find(name) ?: return null
        val process = ProcessBuilder(tool.path, *args).redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader().readText()
        assertEquals(output, 0, process.waitFor())
        return output
    }

    fun assertValidForMsgfmt(text: String, extension: String = ".po") {
        val file = File.createTempFile("catalog", extension).apply { writeText(text); deleteOnExit() }
        run("msgfmt", "--check-format", "-o", "/dev/null", file.path)
    }
}
