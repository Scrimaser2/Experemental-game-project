package com.dungeonMaster.terrainresearch

import java.io.File
import java.io.OutputStreamWriter
import java.util.zip.GZIPOutputStream

/** Streaming CSV sink with optional gzip and the original 8192-row flush cadence. */
internal class ReplayCsvSink(file: File, header: String) : AutoCloseable {
    private val writer = if (file.name.endsWith(".csv.gz"))
        OutputStreamWriter(GZIPOutputStream(file.outputStream().buffered()), Charsets.UTF_8).buffered()
    else file.bufferedWriter()
    private var rowsWritten = 0

    init {
        writer.append(header)
        writer.newLine()
    }

    operator fun plusAssign(row: String) {
        writer.append(row)
        writer.newLine()
        if (++rowsWritten % 8192 == 0) writer.flush()
    }

    override fun close() = writer.close()
}

/** CSV token quoting shared by every replay artifact row. */
internal object ReplayCsv {
    fun quote(value: String): String = "\"${value.replace("\"", "\"\"")}\""
}
