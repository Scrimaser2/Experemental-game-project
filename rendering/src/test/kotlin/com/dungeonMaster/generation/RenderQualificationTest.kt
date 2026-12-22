package com.dungeonMaster.generation

import com.badlogic.gdx.files.FileHandle
import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.graphics.PixmapIO
import com.badlogic.gdx.utils.GdxNativesLoader
import com.badlogic.gdx.utils.JsonReader
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import java.io.File
import java.security.MessageDigest

/**
 * Immutable native-Pixmap render qualification. Every case renders through the real
 * production [TileResolver] path with real generated world inputs and the tracked
 * terrain atlas, then hashes canonical decoded RGBA values. Full source-sized maps
 * and small real-domain fixtures are pinned in `render-qualification-plan.json`,
 * which is captured from the untouched baseline before any structural change.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class RenderQualificationTest {
    @BeforeAll
    fun loadNatives() {
        GdxNativesLoader.load()
    }

    @Test
    fun `native CPU render corpus matches the immutable qualification plan`() {
        val atlas = loadAtlas()
        try {
            val results = allCases().map { renderCase(it, atlas) }
            if (captureMode()) {
                val plan = buildPlan(atlas, results)
                File(outputDir(), "cases.json").writeText(plan, Charsets.UTF_8)
                println("RENDER_QUALIFICATION_CAPTURED cases=${results.size} plan=${File(outputDir(), "cases.json").absolutePath}")
            } else {
                verifyAgainstPlan(results)
            }
        } finally {
            atlas.dispose()
        }
    }

    @Test
    fun `small fixtures are deterministic and renderer leaves domain state untouched`() {
        val atlas = loadAtlas()
        try {
            for (case in smallWorldCases()) {
                val first = renderCase(case, atlas)
                val second = renderCase(case, atlas)
                assertEquals(first.rgbaSha256, second.rgbaSha256, "same seed must render identical pixels for ${case.id}")
                assertEquals(first.worldInputSha256, second.worldInputSha256, "world inputs must stay stable for ${case.id}")
            }
        } finally {
            atlas.dispose()
        }
    }

    @Test
    fun `pixel comparator rejects mutations, missing captures and stale receipts`() {
        val atlas = loadAtlas()
        try {
            val case = smallWorldCases().first()
            val world = WorldModelGenerator(case.size!!).generate(WorldSeed(case.seed))
            val map = TileResolver.resolvePixmap(atlas, world.fields, world.biomes, world.hydrology, world.seed)
            try {
                val width = map.width
                val height = map.height
                val canonical = CanonicalPixelDigest().canonicalBytes(map)
                val reference = CanonicalPixelDigest().digestCanonical(canonical, width, height)
                assertEquals(reference, canonicalPixelDigest(map))

                // N01: one channel mutation is rejected.
                val mutation = canonical.copyOf()
                mutation[(height / 2 * width + width / 2) * 4 + 1] =
                    (mutation[(height / 2 * width + width / 2) * 4 + 1].toInt() xor 0x01).toByte()
                assertNotEquals(reference, CanonicalPixelDigest().digestCanonical(mutation, width, height), "one-pixel mutation must be rejected")

                // N02: swapped rows are rejected.
                val swapped = canonical.copyOf()
                val rowBytes = width * 4
                for (i in 0 until rowBytes) {
                    val a = swapped[i]
                    swapped[i] = swapped[rowBytes + i]
                    swapped[rowBytes + i] = a
                }
                assertNotEquals(reference, CanonicalPixelDigest().digestCanonical(swapped, width, height), "swapped rows must be rejected")

                // N03: wrong resolution and wrong seed are rejected.
                assertNotEquals(reference, CanonicalPixelDigest().digestCanonical(swapped.copyOf(swapped.size - rowBytes), width - 1, height), "wrong resolution must be rejected")
                val otherWorld = WorldModelGenerator(case.size).generate(WorldSeed(case.seed + 1))
                val otherMap = TileResolver.resolvePixmap(atlas, otherWorld.fields, otherWorld.biomes, otherWorld.hydrology, otherWorld.seed)
                try {
                    assertNotEquals(reference, canonicalPixelDigest(otherMap), "wrong seed must be rejected")
                } finally {
                    otherMap.dispose()
                }

                // N04/N05: the comparator rejects a missing capture, a stale receipt and mutated pixels.
                val expected = listOf(PlanEntry(case.id, reference, "png-$reference", "world-$reference"))
                val actual = listOf(PlanEntry(case.id, reference, "png-$reference", "world-$reference"))
                assertTrue(compareEntries(expected, actual).isEmpty())
                assertTrue(compareEntries(expected, emptyList()).isNotEmpty(), "missing capture must be rejected")
                assertTrue(compareEntries(expected, listOf(actual[0].copy(pngSha256 = "stale"))).isNotEmpty(), "stale receipt must be rejected")
                assertTrue(compareEntries(expected, listOf(actual[0].copy(rgbaSha256 = "mutated"))).isNotEmpty(), "mutated pixels must be rejected")
            } finally {
                map.dispose()
            }
        } finally {
            atlas.dispose()
        }
    }

    private fun renderCase(case: RenderCase, atlas: Pixmap): CaseResult {
        val world = case.size?.let { WorldModelGenerator(it).generate(WorldSeed(case.seed)) }
            ?: WorldGenerationPipeline().generateWorld(WorldSeed(case.seed))
        val worldBefore = worldInputDigest(world)
        val atlasBefore = canonicalPixelDigest(atlas)
        val map = TileResolver.resolvePixmap(atlas, world.fields, world.biomes, world.hydrology, world.seed)
        try {
            val rgba = canonicalPixelDigest(map)
            val png = File(outputDir(), case.id + ".png")
            png.parentFile.mkdirs()
            PixmapIO.writePNG(FileHandle(png), map)
            val pngBytes = png.readBytes()
            val decoded = Pixmap(pngBytes, 0, pngBytes.size)
            val decodedDigest = try {
                canonicalPixelDigest(decoded)
            } finally {
                decoded.dispose()
            }
            assertEquals(rgba, decodedDigest, "written PNG must decode to the same canonical pixels for ${case.id}")
            assertEquals(worldBefore, worldInputDigest(world), "renderer must not mutate world inputs for ${case.id}")
            assertEquals(atlasBefore, canonicalPixelDigest(atlas), "renderer must not mutate the borrowed atlas for ${case.id}")
            return CaseResult(
                case = case,
                width = map.width,
                height = map.height,
                rgbaSha256 = rgba,
                pngSha256 = sha256(pngBytes),
                worldInputSha256 = worldBefore,
                features = featureCounts(world)
            )
        } finally {
            map.dispose()
        }
    }

    private fun buildPlan(atlas: Pixmap, results: List<CaseResult>): String {
        val builder = StringBuilder()
        builder.appendLine("{")
        builder.appendLine("  \"schema\": \"render-qualification-plan/1\",")
        builder.appendLine("  \"planId\": \"phase3b4a55-render-qualification-v1\",")
        builder.appendLine("  \"environment\": {")
        builder.appendLine("    \"os\": \"${jsonEscape(System.getProperty("os.name"))}\",")
        builder.appendLine("    \"arch\": \"${jsonEscape(System.getProperty("os.arch"))}\",")
        builder.appendLine("    \"jvm\": \"${jsonEscape(System.getProperty("java.version"))}\",")
        builder.appendLine("    \"gdx\": \"${jsonEscape(com.badlogic.gdx.Version.VERSION)}\"")
        builder.appendLine("  },")
        builder.appendLine("  \"atlas\": {")
        builder.appendLine("    \"sha256\": \"${sha256(atlasFile().readBytes())}\",")
        builder.appendLine("    \"width\": ${atlas.width},")
        builder.appendLine("    \"height\": ${atlas.height},")
        builder.appendLine("    \"rgbaSha256\": \"${canonicalPixelDigest(atlas)}\"")
        builder.appendLine("  },")
        builder.appendLine("  \"cases\": [")
        results.forEachIndexed { index, result ->
            val suffix = if (index == results.lastIndex) "" else ","
            builder.appendLine("    {")
            builder.appendLine("      \"id\": \"${result.case.id}\",")
            builder.appendLine("      \"kind\": \"${if (result.case.size == null) "full-map" else "small-world"}\",")
            builder.appendLine("      \"size\": ${result.case.size ?: 175},")
            builder.appendLine("      \"seed\": ${result.case.seed},")
            builder.appendLine("      \"width\": ${result.width},")
            builder.appendLine("      \"height\": ${result.height},")
            builder.appendLine("      \"rgbaSha256\": \"${result.rgbaSha256}\",")
            builder.appendLine("      \"pngSha256\": \"${result.pngSha256}\",")
            builder.appendLine("      \"worldInputSha256\": \"${result.worldInputSha256}\",")
            builder.appendLine("      \"features\": {")
            result.features.entries.sortedBy { it.key }.forEachIndexed { featureIndex, entry ->
                val comma = if (featureIndex == result.features.size - 1) "" else ","
                builder.appendLine("        \"${entry.key}\": ${entry.value}$comma")
            }
            builder.appendLine("      }")
            builder.appendLine("    }$suffix")
        }
        builder.appendLine("  ]")
        builder.appendLine("}")
        return builder.toString()
    }

    private fun verifyAgainstPlan(results: List<CaseResult>) {
        val resource = javaClass.classLoader.getResource("render-qualification-plan.json")
            ?: throw IllegalStateException("Missing pinned render-qualification-plan.json")
        val plan = JsonReader().parse(File(resource.toURI()).readText())
        val atlasNode = plan.get("atlas")
        val loadedAtlas = loadAtlas()
        try {
            assertEquals(atlasNode.getString("sha256"), sha256(atlasFile().readBytes()))
            assertEquals(atlasNode.getInt("width"), loadedAtlas.width)
            assertEquals(atlasNode.getInt("height"), loadedAtlas.height)
            assertEquals(atlasNode.getString("rgbaSha256"), canonicalPixelDigest(loadedAtlas))
        } finally {
            loadedAtlas.dispose()
        }
        val expected = plan.get("cases").map { node ->
            PlanEntry(
                id = node.getString("id"),
                rgbaSha256 = node.getString("rgbaSha256"),
                pngSha256 = node.getString("pngSha256"),
                worldInputSha256 = node.getString("worldInputSha256")
            )
        }
        val actual = results.map { PlanEntry(it.case.id, it.rgbaSha256, it.pngSha256, it.worldInputSha256) }
        val problems = compareEntries(expected, actual)
        if (problems.isNotEmpty()) throw IllegalStateException(problems.joinToString("\n"))
        println("RENDER_QUALIFICATION_VERIFIED cases=${results.size}")
    }

    private data class PlanEntry(val id: String, val rgbaSha256: String, val pngSha256: String, val worldInputSha256: String? = null)

    private fun compareEntries(expected: List<PlanEntry>, actual: List<PlanEntry>): List<String> {
        val problems = mutableListOf<String>()
        val actualById = actual.groupBy { it.id }
        for (plan in expected) {
            val matches = actualById[plan.id].orEmpty()
            if (matches.isEmpty()) {
                problems += "missing capture for ${plan.id}"
                continue
            }
            if (matches.size > 1) problems += "duplicate capture for ${plan.id}"
            val capture = matches.first()
            if (capture.rgbaSha256 != plan.rgbaSha256) problems += "RGBA mismatch for ${plan.id}: expected ${plan.rgbaSha256} actual ${capture.rgbaSha256}"
            if (capture.pngSha256 != plan.pngSha256) problems += "stale PNG receipt for ${plan.id}: expected ${plan.pngSha256} actual ${capture.pngSha256}"
            if (plan.worldInputSha256 != null && capture.worldInputSha256 != plan.worldInputSha256) problems += "world input mismatch for ${plan.id}"
        }
        val expectedIds = expected.map { it.id }.toSet()
        actual.filter { it.id !in expectedIds }.forEach { problems += "unexpected capture for ${it.id}" }
        return problems
    }

    private data class RenderCase(val id: String, val size: Int?, val seed: Long)

    private data class CaseResult(
        val case: RenderCase,
        val width: Int,
        val height: Int,
        val rgbaSha256: String,
        val pngSha256: String,
        val worldInputSha256: String,
        val features: Map<String, Int>
    )

    private fun allCases(): List<RenderCase> = smallWorldCases() + fullMapCases()

    private fun fullMapCases(): List<RenderCase> = listOf(
        RenderCase("full-map-seed-24301", null, 24301L),
        RenderCase("full-map-seed-285101", null, 285101L),
        RenderCase("full-map-seed-229668", null, 229668L),
        RenderCase("full-map-seed-57808", null, 0xE1D0L)
    )

    private fun smallWorldCases(): List<RenderCase> =
        listOf(3, 8, 16, 32, 48).flatMap { size -> listOf(1L, 7L, 42L).map { seed -> RenderCase("small-world-${size}-seed-$seed", size, seed) } }

    private fun atlasFile(): File =
        setting("renderQualification.atlas", "RENDER_QUALIFICATION_ATLAS")?.let(::File) ?: File("../assets/sprites/terrain_atlas.png")

    private fun loadAtlas(): Pixmap {
        val bytes = atlasFile().readBytes()
        return Pixmap(bytes, 0, bytes.size)
    }

    private fun outputDir(): File =
        File(setting("renderQualification.output", "RENDER_QUALIFICATION_OUTPUT") ?: "build/render-qualification").apply { mkdirs() }

    private fun captureMode(): Boolean = setting("renderQualification.capture", "RENDER_QUALIFICATION_CAPTURE") == "true"

    private fun setting(name: String, environment: String): String? = System.getProperty(name) ?: System.getenv(environment)

    private fun featureCounts(world: GeneratedWorld): Map<String, Int> {
        val counts = linkedMapOf<String, Int>()
        world.biomes.flatten().groupingBy { it.name }.eachCount().toSortedMap().forEach { (key, value) -> counts[key] = value }
        counts["lakeCells"] = world.hydrology.lakeIds.count { it >= 0 }
        counts["lakes"] = world.hydrology.lakes.size
        counts["riverPaths"] = world.hydrology.riverPaths.size
        counts["riverCells"] = world.hydrology.riverMask.count { it }
        return counts
    }

    /** Hashes every renderer-relevant immutable domain input in a fixed order. */
    private fun worldInputDigest(world: GeneratedWorld): String {
        val writer = DigestWriter()
        writer.int(world.size)
        writer.long(world.seed.value)
        writer.floatGrid(world.fields.height)
        writer.floatGrid(world.fields.temperature)
        writer.floatGrid(world.fields.moisture)
        writer.floatGrid(world.fields.precipitationMmPerYear)
        writer.floatGrid(world.fields.evaporationMmPerYear)
        writer.floatGrid(world.fields.infiltrationMmPerYear)
        writer.floatGrid(world.fields.landness)
        writer.booleanGrid(world.fields.landMask)
        for (row in world.biomes) for (biome in row) writer.int(biome.ordinal)
        val hydrology = world.hydrology
        writer.int(hydrology.gridSize)
        writer.float(hydrology.riverThreshold)
        writer.intArray(hydrology.downstream)
        writer.floatArray(hydrology.accumulation)
        writer.floatArray(hydrology.localRunoffM3PerYear)
        writer.floatArray(hydrology.filledHeight)
        writer.intArray(hydrology.watershedIds)
        writer.intArray(hydrology.depressionIds)
        writer.intArray(hydrology.lakeIds)
        writer.booleanArray(hydrology.riverMask)
        writer.int(hydrology.riverPaths.size)
        for (path in hydrology.riverPaths) writer.intArray(path)
        writer.int(hydrology.lakes.size)
        for (lake in hydrology.lakes) {
            writer.int(lake.id)
            writer.int(lake.basinId)
            writer.int(lake.areaCells)
            writer.intArray(lake.cells)
        }
        writer.int(hydrology.basins.size)
        for (basin in hydrology.basins) {
            writer.int(basin.id)
            writer.intArray(basin.cells)
        }
        return writer.finish()
    }

    private class DigestWriter {
        private val md = MessageDigest.getInstance("SHA-256")
        private val scratch = ByteArray(4)

        fun int(value: Int) {
            scratch[0] = (value ushr 24).toByte()
            scratch[1] = (value ushr 16).toByte()
            scratch[2] = (value ushr 8).toByte()
            scratch[3] = value.toByte()
            md.update(scratch)
        }

        fun long(value: Long) {
            int((value ushr 32).toInt())
            int(value.toInt())
        }

        fun float(value: Float) = int(value.toRawBits())

        fun floatArray(values: FloatArray) {
            int(values.size)
            for (value in values) float(value)
        }

        fun intArray(values: IntArray) {
            int(values.size)
            for (value in values) int(value)
        }

        fun booleanArray(values: BooleanArray) {
            int(values.size)
            for (value in values) int(if (value) 1 else 0)
        }

        fun floatGrid(grid: Array<FloatArray>) {
            int(grid.size)
            for (row in grid) floatArray(row)
        }

        fun booleanGrid(grid: Array<BooleanArray>) {
            int(grid.size)
            for (row in grid) booleanArray(row)
        }

        fun finish(): String = md.digest().hex()
    }
}

/** Canonical row-major RGBA digest independent of the native byte order. */
private class CanonicalPixelDigest {
    fun digest(pixmap: Pixmap): String = digestCanonical(canonicalBytes(pixmap), pixmap.width, pixmap.height)

    fun canonicalBytes(pixmap: Pixmap): ByteArray {
        val buffer = pixmap.pixels
        val width = pixmap.width
        val height = pixmap.height
        val order = channelOrder(pixmap)
        val output = ByteArray(width * height * 4)
        var out = 0
        for (index in 0 until width * height * 4 step 4) {
            output[out++] = buffer.get(index + order[0])
            output[out++] = buffer.get(index + order[1])
            output[out++] = buffer.get(index + order[2])
            output[out++] = buffer.get(index + order[3])
        }
        return output
    }

    fun digestCanonical(canonical: ByteArray, width: Int, height: Int): String {
        val md = MessageDigest.getInstance("SHA-256")
        md.update("w=$width,h=$height;".toByteArray(Charsets.US_ASCII))
        md.update(canonical)
        return md.digest().hex()
    }

    private fun channelOrder(pixmap: Pixmap): IntArray {
        val buffer = pixmap.pixels
        var direct = true
        var reversed = true
        val samples = 64
        for (sample in 0 until samples) {
            val x = (sample * 37) % pixmap.width
            val y = (sample * 53) % pixmap.height
            val color = pixmap.getPixel(x, y)
            val r = (color ushr 24) and 255
            val g = (color ushr 16) and 255
            val b = (color ushr 8) and 255
            val a = color and 255
            val index = (y * pixmap.width + x) * 4
            val b0 = buffer.get(index).toInt() and 255
            val b1 = buffer.get(index + 1).toInt() and 255
            val b2 = buffer.get(index + 2).toInt() and 255
            val b3 = buffer.get(index + 3).toInt() and 255
            if (b0 != r || b1 != g || b2 != b || b3 != a) direct = false
            if (b0 != a || b1 != b || b2 != g || b3 != r) reversed = false
        }
        if (direct) return intArrayOf(0, 1, 2, 3)
        if (reversed) return intArrayOf(3, 2, 1, 0)
        throw IllegalStateException("Unrecognized native Pixmap channel layout")
    }
}

private fun canonicalPixelDigest(pixmap: Pixmap): String = CanonicalPixelDigest().digest(pixmap)

private fun jsonEscape(value: String?): String = value.orEmpty().replace("\\", "\\\\").replace("\"", "\\\"")

private fun ByteArray.hex(): String = joinToString("") { "%02x".format(it) }

private fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).hex()
