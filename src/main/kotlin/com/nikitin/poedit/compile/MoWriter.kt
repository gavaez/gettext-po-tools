package com.nikitin.poedit.compile

import com.nikitin.poedit.model.PoCatalog
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.Charset

/**
 * Writes GNU gettext binary catalogs (.mo), equivalent to `msgfmt` without `--use-fuzzy`:
 * fuzzy and untranslated messages are skipped, the header is always kept.
 */
object MoWriter {
    private const val MAGIC = 0x950412de.toInt()

    fun compile(catalog: PoCatalog, charset: Charset = Charsets.UTF_8, includeFuzzy: Boolean = false): ByteArray {
        val pairs = catalog.messages
            .filter { it.isHeader || it.isUsable(includeFuzzy) }
            .map { msg ->
                val key = msg.key + msg.msgidPlural?.let { "\u0000$it" }.orEmpty()
                key.toByteArray(charset) to msg.msgstr.joinToString("\u0000").toByteArray(charset)
            }
            .sortedWith { a, b -> compareBytes(a.first, b.first) }

        val n = pairs.size
        val headerSize = 28
        val originalsTable = headerSize
        val translationsTable = originalsTable + n * 8
        var dataOffset = translationsTable + n * 8

        val table = ByteBuffer.allocate(headerSize + n * 16).order(ByteOrder.LITTLE_ENDIAN)
        table.putInt(MAGIC).putInt(0).putInt(n).putInt(originalsTable).putInt(translationsTable).putInt(0).putInt(dataOffset)

        val data = ByteArrayOutputStream()
        val offsets = IntArray(n * 4)
        for ((i, pair) in pairs.withIndex()) {
            offsets[i * 2] = pair.first.size
            offsets[i * 2 + 1] = dataOffset + data.size()
            data.write(pair.first); data.write(0)
        }
        for ((i, pair) in pairs.withIndex()) {
            offsets[n * 2 + i * 2] = pair.second.size
            offsets[n * 2 + i * 2 + 1] = dataOffset + data.size()
            data.write(pair.second); data.write(0)
        }
        offsets.forEach { table.putInt(it) }

        return table.array() + data.toByteArray()
    }

    private fun compareBytes(a: ByteArray, b: ByteArray): Int {
        for (i in 0 until minOf(a.size, b.size)) {
            val d = (a[i].toInt() and 0xff) - (b[i].toInt() and 0xff)
            if (d != 0) return d
        }
        return a.size - b.size
    }
}
