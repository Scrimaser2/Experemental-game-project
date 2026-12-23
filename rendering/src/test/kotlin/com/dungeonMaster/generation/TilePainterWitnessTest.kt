package com.dungeonMaster.generation

import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.utils.GdxNativesLoader
import com.badlogic.gdx.utils.JsonReader
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import java.io.File
import java.security.MessageDigest

/**
 * R12 pixel witnesses: seven rendering groups with an addressed observation each.
 *
 * A witness is selected only by a predicate over the immutable world inputs or by
 * real pass attribution (a blank-map run of the public painting passes, a
 * river-free hydrology render for the river pass, or the lake mask itself), never
 * from the final candidate pixel. The expected RGBA and the 8x8 local digest are
 * pinned from the immutable baseline in `render-witness-plan.json`; this test
 * re-renders and compares. Capture mode (`RENDER_WITNESS_CAPTURE=true`) writes a
 * fresh plan for review and never overwrites the pinned resource.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class TilePainterWitnessTest {
    @BeforeAll
    fun loadNatives() {
        GdxNativesLoader.load()
    }

    private data class Case(val id: String, val size: Int, val seed: Long)
    private data class Witness(
        val group: String,
        val caseId: String,
        val seed: Long,
        val size: Int,
        val cellX: Int,
        val cellY: Int,
        val pixelX: Int,
        val pixelY: Int,
        val features: String,
        val layer: String,
        val expectedRGBA: String,
        val localDigest: String
    )

    private val cases = listOf(
        Case("small-world-16-seed-1", 16, 1),
        Case("small-world-32-seed-1", 32, 1),
        Case("small-world-48-seed-7", 48, 7)
    )

    @Test
    fun `R12 witnesses match the pinned baseline pixels`() {
        val witnesses = collectWitnesses()
        if (captureMode()) {
            val target = File(outputDir(), "render-witness-plan.json")
            target.writeText(renderPlan(witnesses), Charsets.UTF_8)
            println("R12_WITNESS_CAPTURED count=${witnesses.size} plan=${target.absolutePath}")
            return
        }
        val resource = javaClass.classLoader.getResource("render-witness-plan.json")
        assertNotNull(resource, "Missing pinned render-witness-plan.json")
        val plan = JsonReader().parse(File(resource!!.toURI()).readText())
        val atlasNode = plan.get("atlas")
        assertEquals(sha256(atlasFile().readBytes()), atlasNode.getString("sha256"), "atlas bytes drifted")
        val expected = plan.get("witnesses").map { node ->
            Witness(
                group = node.getString("group"),
                caseId = node.getString("caseId"),
                seed = node.getLong("seed"),
                size = node.getInt("size"),
                cellX = node.getInt("cellX"),
                cellY = node.getInt("cellY"),
                pixelX = node.getInt("pixelX"),
                pixelY = node.getInt("pixelY"),
                features = node.getString("features"),
                layer = node.getString("layer"),
                expectedRGBA = node.getString("expectedRGBA"),
                localDigest = node.getString("localDigest")
            )
        }
        val actualByGroup = witnesses.associateBy { it.group }
        assertEquals(expected.map { it.group }, witnesses.map { it.group }, "witness group set/order drifted")
        for (pin in expected) {
            val actual = actualByGroup.getValue(pin.group)
            assertEquals(pin.caseId, actual.caseId, "${pin.group}: case")
            assertEquals(pin.cellX to pin.cellY, actual.cellX to actual.cellY, "${pin.group}: selected cell")
            assertEquals(pin.pixelX to pin.pixelY, actual.pixelX to actual.pixelY, "${pin.group}: selected pixel")
            assertEquals(pin.expectedRGBA, actual.expectedRGBA, "${pin.group}: RGBA at (${pin.pixelX},${pin.pixelY})")
            assertEquals(pin.localDigest, actual.localDigest, "${pin.group}: 8x8 local digest")
            assertEquals(pin.features, actual.features, "${pin.group}: attributed features")
        }
        println("R12_WITNESSES_VERIFIED groups=${expected.size}")
    }

    private fun collectWitnesses(): List<Witness> {
        val found = LinkedHashMap<String, Witness>()
        val atlas = loadAtlas()
        try {
            for (case in cases) {
                val world = WorldModelGenerator(case.size).generate(WorldSeed(case.seed))
                val map = TileResolver.resolvePixmap(atlas, world.fields, world.biomes, world.hydrology, world.seed)
                try {
                    for (witness in witnessesFor(case, world, map, atlas)) {
                        if (witness.group !in found) found[witness.group] = witness
                    }
                } finally {
                    map.dispose()
                }
                if (found.keys.containsAll(REQUIRED_GROUPS)) break
            }
        } finally {
            atlas.dispose()
        }
        val missing = REQUIRED_GROUPS - found.keys
        check(missing.isEmpty()) { "witness groups not found in the fixed case list: $missing" }
        return REQUIRED_GROUPS.sortedBy { ORDER.indexOf(it) }.map { found.getValue(it) }
    }

    private fun witnessesFor(case: Case, world: GeneratedWorld, map: Pixmap, atlas: Pixmap): List<Witness> {
        val size = world.size
        val tile = TERRAIN_TILE
        val width = map.width
        val height = map.height
        val result = mutableListOf<Witness>()
        fun witness(group: String, cellX: Int, cellY: Int, pixelX: Int, pixelY: Int, features: String, layer: String) {
            result += Witness(group, case.id, case.seed, case.size, cellX, cellY, pixelX, pixelY,
                features, layer, rgba(map, pixelX, pixelY), localDigest(map, pixelX, pixelY))
        }

        // Base material blend: a PLAINS cell whose weights leave the opaque default.
        var material: Triple<Int, Int, TerrainMaterialResolver.Weights>? = null
        for (y in 0 until size) {
            if (material != null) break
            for (x in 0 until size) {
                if (world.biomes[y][x] != Biome.PLAINS) continue
                val weights = TerrainMaterialResolver.resolve(world.fields, world.biomes, x, y, world.seed)
                if (weights.dirt >= 0.05f || weights.dryGrass >= 0.05f || weights.forestFloor >= 0.05f) {
                    material = Triple(x, y, weights)
                    break
                }
            }
        }
        material?.let { (x, y, w) ->
            witness("material", x, y, x * tile + tile / 2, y * tile + tile / 2,
                "biome=PLAINS grass=${w.grass} dry=${w.dryGrass} dirt=${w.dirt} forest=${w.forestFloor}",
                "base layer / MaterialTilePainter bilinear blend")
        }

        // Atlas variants: two cells of the same biome whose 32x32 tiles differ.
        val firstByBiome = HashMap<Biome, Pair<Int, Int>>()
        var variantA: Pair<Int, Int>? = null
        var variantB: Pair<Int, Int>? = null
        var variantBiome: Biome? = null
        for (y in 0 until size) {
            if (variantA != null) break
            for (x in 0 until size) {
                val biome = world.biomes[y][x]
                if (biome.water) continue
                val previous = firstByBiome.putIfAbsent(biome, x to y)
                if (previous != null && tileDigest(map, previous.first, previous.second) != tileDigest(map, x, y)) {
                    variantA = previous
                    variantB = x to y
                    variantBiome = biome
                    break
                }
            }
        }
        if (variantA != null && variantB != null) {
            witness("variants-a", variantA.first, variantA.second,
                variantA.first * tile + tile / 2, variantA.second * tile + tile / 2,
                "biome=${variantBiome!!.name} tile=${tileDigest(map, variantA.first, variantA.second).take(16)}",
                "base layer / atlas variant blit")
            witness("variants-b", variantB.first, variantB.second,
                variantB.first * tile + tile / 2, variantB.second * tile + tile / 2,
                "biome=${variantBiome.name} tile=${tileDigest(map, variantB.first, variantB.second).take(16)}",
                "base layer / atlas variant blit")
        }

        // Pass attribution on blank maps: only pixels a pass really paints count.
        val transition = paintedPixels(width, height) { blank -> TerrainTilePainter.drawTransitions(blank, atlas, world.biomes) }
        val variants = Array(size) { IntArray(size) }
        val coast = paintedPixels(width, height) { blank ->
            TerrainTilePainter.drawCoastlines(blank, atlas, world.fields, world.biomes, variants)
        }
        val lakeScale = 4
        val lakeMask = LakeSurfaceMask.rasterize(world.fields, world.hydrology, lakeScale)
        val lakeOutputSize = size * lakeScale
        val lake = BooleanArray(width * height) { index ->
            val x = index % width
            val y = index / width
            lakeMask[(y / (tile / lakeScale)) * lakeOutputSize + x / (tile / lakeScale)] >= 0
        }
        val river = riverPixels(world, atlas, map)
        val passes = listOf("transition" to transition, "coast" to coast, "lake" to lake, "river" to river)

        fun first(set: BooleanArray, predicate: (Int) -> Boolean = { true }): Int? {
            for (index in set.indices) if (set[index] && predicate(index)) return index
            return null
        }
        first(transition)?.let { index ->
            val x = index % width; val y = index / width
            witness("transition", x / tile, y / tile, x, y,
                "biome=${world.biomes[y / tile][x / tile].name} pixel attributed by drawTransitions on a blank map",
                "biome transition pass (rows 14..22 over base)")
        }
        first(coast)?.let { index ->
            val x = index % width; val y = index / width
            val gx = x / tile + (x % tile + 0.5f) / tile
            val gy = y / tile + (y % tile + 0.5f) / tile
            witness("coast", x / tile, y / tile, x, y,
                "landness=${TileResolver.sampleLandness(world.fields.landness, gx, gy)} pixel attributed by drawCoastlines on a blank map",
                "coastline shelf pass")
        }
        first(lake)?.let { index ->
            val x = index % width; val y = index / width
            val maskX = x / (tile / lakeScale)
            val maskY = y / (tile / lakeScale)
            witness("lake", x / tile, y / tile, x, y,
                "lakeId=${lakeMask[maskY * lakeOutputSize + maskX]} subcell=${maskX % lakeScale},${maskY % lakeScale} from LakeSurfaceMask",
                "lake surface pass (4x subcell mask)")
        }
        first(river)?.let { index ->
            val x = index % width; val y = index / width
            val cell = (y / tile) * size + (x / tile)
            witness("river", x / tile, y / tile, x, y,
                "riverMask=${world.hydrology.riverMask[cell]} riverPaths=${world.hydrology.riverPaths.size} pixel differs from river-free render",
                "river stroke layers")
        }
        var overlap: Int? = null
        for (index in 0 until width * height) {
            if (passes.count { (_, set) -> set[index] } >= 2) { overlap = index; break }
        }
        overlap?.let { index ->
            val x = index % width; val y = index / width
            val names = passes.filter { (_, set) -> set[index] }.map { it.first }
            witness("overlap", x / tile, y / tile, x, y,
                "passes=${names.joinToString("+")} (attributed independently)", "multiple layers")
        }
        var noOverlap: Int? = null
        for (index in 0 until width * height) {
            if (passes.any { (_, set) -> set[index] }) continue
            val x = index % width
            val y = index / width
            if (world.hydrology.lakeIds[(y / tile) * size + x / tile] < 0) {
                noOverlap = index
                break
            }
        }
        noOverlap?.let { index ->
            val x = index % width; val y = index / width
            witness("no-overlap", x / tile, y / tile, x, y,
                "passes=none; base layer only", "base layer only")
        }
        witness("edge", size - 1, size - 1, width - 1, height - 1,
            "bottom-right map corner ${width}x${height}", "base layer at map border")
        return result
    }

    /** Pixels painted by the river strokes: a render with an empty river path list is the control. */
    private fun riverPixels(world: GeneratedWorld, atlas: Pixmap, normal: Pixmap): BooleanArray {
        val withoutRivers = TileResolver.resolvePixmap(
            atlas, world.fields, world.biomes, world.hydrology.copy(riverPaths = emptyList()), world.seed)
        try {
            val width = normal.width
            val height = normal.height
            return BooleanArray(width * height) { index ->
                normal.getPixel(index % width, index / width) != withoutRivers.getPixel(index % width, index / width)
            }
        } finally {
            withoutRivers.dispose()
        }
    }

    private fun paintedPixels(width: Int, height: Int, paint: (Pixmap) -> Unit): BooleanArray {
        val map = Pixmap(width, height, Pixmap.Format.RGBA8888)
        try {
            map.setColor(1f / 255f, 2f / 255f, 3f / 255f, 4f / 255f)
            map.fill()
            paint(map)
            return BooleanArray(width * height) { index -> map.getPixel(index % width, index / width) != SENTINEL }
        } finally {
            map.dispose()
        }
    }

    private fun rgba(map: Pixmap, x: Int, y: Int): String = "%08x".format(map.getPixel(x, y))

    private fun localDigest(map: Pixmap, x: Int, y: Int): String {
        val md = MessageDigest.getInstance("SHA-256")
        for (dy in -4..3) for (dx in -4..3) {
            val px = (x + dx).coerceIn(0, map.width - 1)
            val py = (y + dy).coerceIn(0, map.height - 1)
            md.update("%08x".format(map.getPixel(px, py)).toByteArray(Charsets.US_ASCII))
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    private fun tileDigest(map: Pixmap, cellX: Int, cellY: Int): String {
        val md = MessageDigest.getInstance("SHA-256")
        for (py in 0 until TERRAIN_TILE) for (px in 0 until TERRAIN_TILE) {
            md.update("%08x".format(map.getPixel(cellX * TERRAIN_TILE + px, cellY * TERRAIN_TILE + py))
                .toByteArray(Charsets.US_ASCII))
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun atlasFile(): File =
        setting("renderQualification.atlas", "RENDER_QUALIFICATION_ATLAS")?.let(::File)
            ?: File("../assets/sprites/terrain_atlas.png")

    private fun loadAtlas(): Pixmap {
        val bytes = atlasFile().readBytes()
        return Pixmap(bytes, 0, bytes.size)
    }

    private fun outputDir(): File =
        File(setting("renderQualification.output", "RENDER_QUALIFICATION_OUTPUT") ?: "build/render-qualification")
            .apply { mkdirs() }

    private fun captureMode(): Boolean = setting("renderWitness.capture", "RENDER_WITNESS_CAPTURE") == "true"

    private fun setting(name: String, environment: String): String? =
        System.getProperty(name) ?: System.getenv(environment)

    private fun renderPlan(witnesses: List<Witness>): String {
        val builder = StringBuilder()
        builder.appendLine("{")
        builder.appendLine("  \"schema\": \"render-witness-plan/1\",")
        builder.appendLine("  \"planId\": \"phase3b4a55-r12-pixel-witnesses-v1\",")
        builder.appendLine("  \"atlas\": {\"sha256\": \"${sha256(atlasFile().readBytes())}\"},")
        builder.appendLine("  \"witnesses\": [")
        witnesses.forEachIndexed { index, w ->
            val comma = if (index == witnesses.lastIndex) "" else ","
            builder.appendLine("    {")
            builder.appendLine("      \"group\": \"${escape(w.group)}\",")
            builder.appendLine("      \"caseId\": \"${escape(w.caseId)}\",")
            builder.appendLine("      \"seed\": ${w.seed},")
            builder.appendLine("      \"size\": ${w.size},")
            builder.appendLine("      \"cellX\": ${w.cellX},")
            builder.appendLine("      \"cellY\": ${w.cellY},")
            builder.appendLine("      \"pixelX\": ${w.pixelX},")
            builder.appendLine("      \"pixelY\": ${w.pixelY},")
            builder.appendLine("      \"features\": \"${escape(w.features)}\",")
            builder.appendLine("      \"layer\": \"${escape(w.layer)}\",")
            builder.appendLine("      \"expectedRGBA\": \"${w.expectedRGBA}\",")
            builder.appendLine("      \"localDigest\": \"${w.localDigest}\"")
            builder.appendLine("    }$comma")
        }
        builder.appendLine("  ]")
        builder.appendLine("}")
        return builder.toString()
    }

    private fun escape(value: String): String =
        value.replace("\\", "\\\\").replace("\"", "\\\"")

    private companion object {
        const val SENTINEL = 0x01020304
        val ORDER = listOf("material", "variants-a", "variants-b", "transition", "coast", "lake", "river",
            "overlap", "no-overlap", "edge")
        val REQUIRED_GROUPS = ORDER.toSet()
    }
}
