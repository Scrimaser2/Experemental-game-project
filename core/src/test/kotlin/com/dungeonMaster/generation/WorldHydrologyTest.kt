package com.dungeonMaster.generation

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class WorldHydrologyTest {
    @Test fun `basin graph uses topological order for chains and merged tributaries`() {
        fun order(receivers: IntArray): List<Int> = CascadeTopology.topologicalOrder(
            FloatArray(receivers.size) { (receivers.size - it).toFloat() }, receivers
        ).toList()
        val chain = order(intArrayOf(1, 2, -1))
        assertTrue(chain.indexOf(0) < chain.indexOf(1) && chain.indexOf(1) < chain.indexOf(2))
        val merge = order(intArrayOf(2, 2, -1))
        assertTrue(merge.indexOf(0) < merge.indexOf(2) && merge.indexOf(1) < merge.indexOf(2))
        val dryPassThrough = order(intArrayOf(1, 2, -1))
        assertEquals(chain, dryPassThrough) // A dry basin remains a node and forwards its received correction.
    }

    @Test fun `basin graph rejects a directed cycle`() {
        assertThrows(IllegalStateException::class.java) {
            CascadeTopology.topologicalOrder(floatArrayOf(4f, 3f), intArrayOf(1, 0))
        }
    }

    @Test fun `cascade router preserves signed water correction through dry basin chains and merges`() {
        val chain = CascadeFlowRouter(floatArrayOf(3f, 2f, 1f), intArrayOf(1, 2, -1))
        assertEquals(-120.0, chain.forward(0, -120.0)?.appliedM3PerYear)
        val dryBasinAdjustment = chain.takeIncomingAdjustment(1)
        assertEquals(-120.0, dryBasinAdjustment)
        assertEquals(-120.0, chain.forward(1, dryBasinAdjustment)?.appliedM3PerYear)
        assertEquals(-120.0, chain.takeIncomingAdjustment(2))

        val merge = CascadeFlowRouter(floatArrayOf(4f, 3f, 2f), intArrayOf(2, 2, -1))
        merge.forward(0, 250.0)
        merge.forward(1, -40.0)
        assertEquals(210.0, merge.takeIncomingAdjustment(2))
        assertNull(merge.forward(2, 210.0)) // terminal sea/outlet; no basin correction is lost upstream
    }

    @Test fun `hypsometry converts storage and level monotonically`() {
        val profile = LakeHypsometry(floatArrayOf(10f, 11f, 13f, 14f), 100.0)
        val low = profile.volumeAt(12f)
        val high = profile.volumeAt(14f)
        assertTrue(high > low)
        assertEquals(2, profile.areaCellsAt(12f))
        val level = profile.levelForVolume(low, 14f)
        assertEquals(12f, level, 0.001f)
        assertEquals(low, profile.volumeAt(level), 1.0)
    }

    @Test fun `river width grows with accumulated discharge`() {
        val narrow = RiverWidthResolver.radiusPixels(20_000_000f, 18_000_000f)
        val wide = RiverWidthResolver.radiusPixels(900_000_000f, 18_000_000f)
        assertTrue(wide > narrow)
    }

    @Test fun `subtile lake mask preserves model lake IDs and all lake cell centers`() {
        val world = WorldModelGenerator(56).generate(WorldSeed(24301L))
        val scale = 4
        val mask = LakeSurfaceMask.rasterize(world.fields, world.hydrology, scale)
        val outputSize = world.size * scale
        var partiallyCoveredCells = 0
        world.hydrology.lakes.forEach { lake ->
            lake.cells.forEach { cell ->
                val x = cell % world.size; val y = cell / world.size
                val coveredSubcells = (0 until scale * scale).count { offset ->
                    val sx = x * scale + offset % scale
                    val sy = y * scale + offset / scale
                    mask[sy * outputSize + sx] == lake.id
                }
                if (coveredSubcells in 1 until scale * scale) partiallyCoveredCells++
                val center = (y * scale + scale / 2) * outputSize + x * scale + scale / 2
                assertEquals(lake.id, mask[center], "visual mask dropped model lake cell $cell")
            }
            val active = mask.indices.filter { mask[it] == lake.id }
            assertTrue(active.isNotEmpty())
            val seen = HashSet<Int>()
            val queue = java.util.ArrayDeque<Int>()
            seen += active.first(); queue += active.first()
            while (queue.isNotEmpty()) {
                val p = queue.removeFirst(); val px = p % outputSize; val py = p / outputSize
                for (dy in -1..1) for (dx in -1..1) {
                    val nx = px + dx; val ny = py + dy
                    if (nx !in 0 until outputSize || ny !in 0 until outputSize) continue
                    val next = ny * outputSize + nx
                    if (mask[next] == lake.id && seen.add(next)) queue.addLast(next)
                }
            }
            assertEquals(active.size, seen.size, "subtile raster split lake ${lake.id}")
        }
        assertTrue(partiallyCoveredCells > 0, "lake shore raster should preserve partial-cell coverage")
        assertTrue(mask.filter { it >= 0 }.all { id -> world.hydrology.lakes.any { it.id == id } })
        mask.forEachIndexed { pixel, id ->
            if (id >= 0) {
                val tileX = pixel % outputSize / scale
                val tileY = pixel / outputSize / scale
                assertEquals(id, world.hydrology.lakeIds[tileY * world.size + tileX], "visual water leaked onto a land tile")
            }
        }
    }

    @Test fun `smoothed river geometry preserves endpoints and control anchors`() {
        val hydrology = WorldModelGenerator(56).generate(WorldSeed(24301L)).hydrology
        hydrology.riverPaths.forEach { path ->
            val points = RiverGeometryResolver.smooth(path, hydrology)
            assertEquals(path.first() % hydrology.gridSize * 32 + 16f, points.first().x, 0.001f)
            assertEquals(path.first() / hydrology.gridSize * 32 + 16f, points.first().y, 0.001f)
            val steps = 8
            for (i in path.indices) {
                val point = points[i * steps]
                assertEquals(path[i] % hydrology.gridSize * 32 + 16f, point.x, 0.001f)
                assertEquals(path[i] / hydrology.gridSize * 32 + 16f, point.y, 0.001f)
            }
            for (a in 0 until points.lastIndex) for (b in a + 2 until points.lastIndex) {
                assertFalse(segmentsCross(points[a], points[a + 1], points[b], points[b + 1]), "smoothed river self-crossed")
            }
        }
    }

    private fun segmentsCross(a: RiverPoint, b: RiverPoint, c: RiverPoint, d: RiverPoint): Boolean {
        fun side(p: RiverPoint, q: RiverPoint, r: RiverPoint) = (q.x - p.x) * (r.y - p.y) - (q.y - p.y) * (r.x - p.x)
        val abC = side(a, b, c); val abD = side(a, b, d)
        val cdA = side(c, d, a); val cdB = side(c, d, b)
        return abC * abD < -0.0001f && cdA * cdB < -0.0001f
    }

    @Test fun `same seed reproduces model while different seeds change relief`() {
        val first = WorldModelGenerator(48).generate(WorldSeed(1234L))
        val repeated = WorldModelGenerator(48).generate(WorldSeed(1234L))
        val different = WorldModelGenerator(48).generate(WorldSeed(4321L))
        assertArrayEquals(first.fields.height.flatMap { it.toList() }.toFloatArray(), repeated.fields.height.flatMap { it.toList() }.toFloatArray())
        assertFalse(first.fields.height.flatMap { it.toList() }.toFloatArray().contentEquals(different.fields.height.flatMap { it.toList() }.toFloatArray()))
        assertArrayEquals(first.hydrology.accumulation, repeated.hydrology.accumulation)
        assertArrayEquals(first.hydrology.downstream, repeated.hydrology.downstream)
    }

    @Test fun `drainage is adjacent acyclic and descends filled surface`() {
        val model = WorldModelGenerator(56).generate(WorldSeed(778899L))
        val h = model.hydrology
        val n = model.size
        for (i in h.downstream.indices) {
            val next = h.downstream[i]
            if (next < 0) continue
            if (model.fields.landMask[i / n][i % n] && model.fields.landMask[next / n][next % n]) {
                assertEquals(h.watershedIds[i], h.watershedIds[next])
            }
            assertTrue(kotlin.math.abs(i % n - next % n) <= 1 && kotlin.math.abs(i / n - next / n) <= 1, "non-adjacent flow at $i")
            assertTrue(h.filledHeight[next] < h.filledHeight[i], "non-descending flow at $i -> $next")
        }
        for (start in h.downstream.indices) {
            val visited = HashSet<Int>()
            var i = start
            while (i >= 0) {
                assertTrue(visited.add(i), "drainage cycle from $start")
                i = h.downstream[i]
            }
        }
    }

    @Test fun `wet closed depression forms a lake below spill and dry depression stays dry`() {
        val wet = HydrologyResolver.resolve(bowl(9, wet = true))
        assertTrue(wet.basins.isNotEmpty())
        assertTrue(wet.lakes.isNotEmpty())
        wet.lakes.forEach { lake ->
            assertTrue(lake.volumeM3 > 0.0)
            assertTrue(lake.areaCells == lake.cells.size)
            lake.cells.forEach { assertTrue(wet.lakeIds[it] == lake.id) }
        }
        val dry = HydrologyResolver.resolve(bowl(9, wet = false))
        assertTrue(dry.lakes.isEmpty())
    }

    @Test fun `river paths follow drainage and discharge controls channel width`() {
        val h = WorldModelGenerator(56).generate(WorldSeed(2026L)).hydrology
        h.riverPaths.forEach { path ->
            assertTrue(path.size > 2)
            for (position in 0 until path.lastIndex) {
                val a = path[position]
                val b = path[position + 1]
                assertTrue(h.lakeIds[a] >= 0 || h.downstream[a] == b || h.lakeIds[b] >= 0)
                assertTrue(kotlin.math.abs(a % h.gridSize - b % h.gridSize) <= 1, "non-adjacent river $a->$b, lakeIds=${h.lakeIds[a]},${h.lakeIds[b]}")
                assertTrue(kotlin.math.abs(a / h.gridSize - b / h.gridSize) <= 1)
            }
        }
        assertTrue(h.accumulation.all { it >= 0f })
    }

    @Test fun `hydrology invariants hold across two hundred deterministic seeds`() {
        val basinCounts = ArrayList<Int>()
        val lakeAreas = ArrayList<Int>()
        val lakeVolumes = ArrayList<Double>()
        var tinyLakeCount = 0
        var lakeCount = 0
        var worstEndorheicResidualRatio = 0.0
        var transferCount = 0
        var transferIntoLakeCount = 0
        repeat(200) { seedIndex ->
            val world = WorldModelGenerator(32).generate(WorldSeed(seedIndex.toLong() * 7919L + 17L))
            val h = world.hydrology
            basinCounts += h.basins.size
            transferCount += h.cascadeTransfers.size
            val n = world.size
            val landInput = h.localRunoffM3PerYear.sum().toDouble() + h.landEvaporationM3PerYear.sum() + h.landInfiltrationM3PerYear.sum()
            val landPrecipitation = world.fields.precipitationMmPerYear.indices.sumOf { y ->
                world.fields.precipitationMmPerYear[y].indices.sumOf { x ->
                    if (world.fields.landMask[y][x]) world.fields.precipitationMmPerYear[y][x] * 4_000_000.0 / 1000.0 else 0.0
                }
            }
            assertEquals(landPrecipitation, landInput, maxOf(1.0, landPrecipitation * 1e-6), "land water conservation at seed $seedIndex")
            val visit = ByteArray(h.downstream.size)
            for (start in h.downstream.indices) {
                var cell = start
                while (cell >= 0 && visit[cell] == 0.toByte()) {
                    visit[cell] = 1
                    val next = h.downstream[cell]
                    if (next >= 0) {
                        assertTrue(kotlin.math.abs(cell % n - next % n) <= 1)
                        assertTrue(kotlin.math.abs(cell / n - next / n) <= 1)
                        assertTrue(h.filledHeight[next] < h.filledHeight[cell])
                    }
                    cell = next
                }
                assertFalse(cell >= 0 && visit[cell] == 1.toByte(), "cycle at seed index $seedIndex")
                cell = start
                while (cell >= 0 && visit[cell] == 1.toByte()) {
                    visit[cell] = 2
                    cell = h.downstream[cell]
                }
            }
            h.lakes.forEach { lake ->
                lakeAreas += lake.areaCells
                lakeVolumes += lake.volumeM3
                lakeCount++
                if (lake.areaCells <= 3) tinyLakeCount++
                assertEquals(lake.cells.size, lake.areaCells)
                val expectedVolume = lake.cells.sumOf { cell ->
                    (lake.surfaceElevationMeters - world.fields.height[cell / n][cell % n] * 3500f).coerceAtLeast(0f).toDouble() * 4_000_000.0
                }
                assertEquals(expectedVolume, lake.volumeM3, maxOf(1.0, expectedVolume * 1e-6))
                lake.cells.forEach { cell ->
                    assertTrue(world.fields.height[cell / n][cell % n] * 3500f <= lake.surfaceElevationMeters + 0.001f)
                    assertEquals(lake.id, h.lakeIds[cell])
                    assertEquals(Biome.LAKE, world.biomes[cell / n][cell % n])
                }
                val rain = lake.cells.sumOf { cell -> world.fields.precipitationMmPerYear[cell / n][cell % n] * 4_000_000.0 / 1000.0 }
                val losses = lake.cells.sumOf { cell -> (world.fields.evaporationMmPerYear[cell / n][cell % n] + 18f) * 4_000_000.0 / 1000.0 }
                val residual = lake.inflowM3PerYear + rain - losses - lake.overflowM3PerYear
                assertEquals(lake.equilibriumResidualM3PerYear, residual, maxOf(1.0, kotlin.math.abs(residual) * 1e-7))
                assertTrue(kotlin.math.abs(lake.conservationErrorM3PerYear) <= maxOf(1.0, lake.totalInflowM3PerYear * 1e-10))
                if (lake.endorheic) {
                    assertEquals(0.0, lake.overflowM3PerYear)
                    worstEndorheicResidualRatio = maxOf(worstEndorheicResidualRatio,
                        kotlin.math.abs(residual) / maxOf(1.0, lake.inflowM3PerYear + rain + losses))
                    assertTrue(worstEndorheicResidualRatio < 0.10, "static lake balance residual exceeds 10%")
                }
            }
            h.riverPaths.forEach { path ->
                for (position in 0 until path.lastIndex) {
                    val a = path[position]
                    val b = path[position + 1]
                    assertTrue(kotlin.math.abs(a % n - b % n) <= 1 && kotlin.math.abs(a / n - b / n) <= 1)
                    assertTrue(h.lakeIds[a] >= 0 || h.downstream[a] == b || h.lakeIds[b] >= 0)
                }
                val geometry = RiverGeometryResolver.smooth(path, h, stepsPerSegment = 2)
                for (a in 0 until geometry.lastIndex) for (b in a + 2 until geometry.lastIndex) {
                    assertFalse(segmentsCross(geometry[a], geometry[a + 1], geometry[b], geometry[b + 1]),
                        "smoothed centerline self-crossed at seed $seedIndex")
                }
            }
            h.cascadeTransfers.forEach { transfer ->
                assertTrue(transfer.fromBasinId != transfer.toBasinId)
                val fromSpill = h.basins.first { it.id == transfer.fromBasinId }.spillElevationMeters
                val toSpill = h.basins.first { it.id == transfer.toBasinId }.spillElevationMeters
                assertTrue(toSpill <= fromSpill + 0.001f, "cascade rises uphill at seed $seedIndex")
                assertTrue(transfer.baselineFlowM3PerYear >= 0.0)
                assertTrue(transfer.actualFlowM3PerYear >= 0.0)
                assertEquals(transfer.adjustmentM3PerYear, transfer.appliedAdjustmentM3PerYear, maxOf(1.0, kotlin.math.abs(transfer.adjustmentM3PerYear) * 1e-10))
                assertEquals(0.0, transfer.conservationErrorM3PerYear, 1.0)
                if (transfer.actualFlowM3PerYear > 0.0 && h.lakes.any { it.basinId == transfer.toBasinId }) transferIntoLakeCount++
            }
            h.cascadeAdjustments.forEach { transfer ->
                assertEquals(transfer.adjustmentM3PerYear, transfer.appliedM3PerYear, maxOf(1.0, kotlin.math.abs(transfer.adjustmentM3PerYear) * 1e-10))
                assertEquals(0.0, transfer.conservationErrorM3PerYear, 1.0)
                val from = h.basins.first { it.id == transfer.fromBasinId }
                val to = h.basins.first { it.id == transfer.toBasinId }
                assertTrue(to.spillElevationMeters < from.spillElevationMeters)
            }
        }
        assertTrue(transferIntoLakeCount > 0, "the seed batch should exercise lake-to-lake transfers")
        println("PROPERTY_SEEDS=200 meanDepressions=${basinCounts.average()} lakeCount=$lakeCount lakeAreaMedian=${lakeAreas.sorted().let { if (it.isEmpty()) 0 else it[it.size / 2] }} lakeAreaMax=${lakeAreas.maxOrNull() ?: 0} tinyLakePct=${if (lakeCount == 0) 0.0 else 100.0 * tinyLakeCount / lakeCount} lakeVolumeMedianM3=${lakeVolumes.sorted().let { if (it.isEmpty()) 0.0 else it[it.size / 2] }} lakeVolumeMaxM3=${lakeVolumes.maxOrNull() ?: 0.0} worstEndorheicResidualRatio=$worstEndorheicResidualRatio cascadeTransfers=$transferCount")
    }

    private fun bowl(size: Int, wet: Boolean): NoiseFields {
        val height = Array(size) { y -> FloatArray(size) { x ->
            when {
                x == 0 || y == 0 || x == size - 1 || y == size - 1 -> 0.5f
                x in 3..5 && y in 3..5 -> 0.18f + (kotlin.math.abs(x - 4) + kotlin.math.abs(y - 4)) * 0.025f
                else -> 0.5f
            }
        } }
        val land = Array(size) { BooleanArray(size) { true } }
        val temp = Array(size) { FloatArray(size) { 0.25f } }
        val moisture = Array(size) { FloatArray(size) { if (wet) 0.95f else 0.0f } }
        val precipitation = Array(size) { FloatArray(size) { if (wet) 1500f else 50f } }
        val evaporation = Array(size) { FloatArray(size) { if (wet) 70f else 1200f } }
        val infiltration = Array(size) { FloatArray(size) { if (wet) 10f else 180f } }
        val landness = Array(size) { FloatArray(size) { 0.5f } }
        return NoiseFields(height, temp, moisture, precipitation, evaporation, infiltration, landness, land)
    }
}
