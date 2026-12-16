package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.generation.*

import java.io.File
import java.security.MessageDigest
import kotlin.math.roundToInt

/** Shared constants and small format helpers for the terrain baseline collector. */
internal object TerrainResearchCommon {
    const val CELL_METERS = 2_000.0
    const val SIZE = 175
    const val RESULT_SCHEMA = 5
    const val PAIRED_HEADER =
        "schema_version,seed,raw_length_m,smoothed_length_m,raw_axis_anisotropy,smoothed_axis_anisotropy,raw_route_sinuosity,smoothed_route_sinuosity,raw_self_intersections,smoothed_self_intersections,path_count,path_endpoint_count"
    val DIRECTIONS = listOf("E", "SE", "S", "SW", "W", "NW", "N", "NE")

    fun q(v: List<Double>, p: Double) = v[((v.size - 1) * p).roundToInt()]

    fun writeTable(file: File, head: String, rows: List<String>) {
        file.parentFile.mkdirs()
        file.writeText(head + "\n" + rows.joinToString("\n") + if (rows.isEmpty()) "" else "\n")
    }

    fun csv(value: String) =
        if (value.any { it == ',' || it == '"' || it == '\n' }) "\"${value.replace("\"", "\"\"")}\"" else value

    fun json(value: String) =
        "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "\\r") + "\""

    fun sha256(s: String) = MessageDigest.getInstance("SHA-256").digest(s.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }

    fun parseCsv(line: String): List<String> {
        val cells = mutableListOf<String>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            if (c == '"') {
                if (quoted && i + 1 < line.length && line[i + 1] == '"') {
                    cell.append('"')
                    i++
                } else {
                    quoted = !quoted
                }
            } else if (c == ',' && !quoted) {
                cells += cell.toString()
                cell.setLength(0)
            } else {
                cell.append(c)
            }
            i++
        }
        cells += cell.toString()
        return cells
    }
}
