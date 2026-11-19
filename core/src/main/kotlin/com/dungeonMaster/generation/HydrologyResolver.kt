package com.dungeonMaster.generation

import java.util.PriorityQueue
import kotlin.math.max
import kotlin.math.min

/**
 * Approximate physical scale. One tile is cellSizeMeters square; one normalized height unit is
 * elevationRangeMeters. Climate inputs and soil infiltration capacity are mm/year; flows and
 * storage are converted to m³/year and m³ using cellAreaM2.
 */
data class HydrologyConfig(
    val cellSizeMeters: Float = 2_000f,
    val elevationRangeMeters: Float = 3_500f,
    val depressionMinDepthMeters: Float = 5f,
    val minimumLakeAreaCells: Int = 3,
    val minimumLakeDepthMeters: Float = 0.5f,
    val lakeInfiltrationMmPerYear: Float = 18f,
    val minimumRiverDischargeM3PerYear: Float = 18_000_000f,
    val maximumRiverSources: Int = 24
) {
    init {
        require(cellSizeMeters > 0f && elevationRangeMeters > 0f)
        require(depressionMinDepthMeters >= 0f && lakeInfiltrationMmPerYear >= 0f)
        require(minimumLakeAreaCells >= 1 && minimumLakeDepthMeters >= 0f)
        require(minimumRiverDischargeM3PerYear >= 0f && maximumRiverSources > 0)
    }
    val cellAreaM2: Double get() = cellSizeMeters.toDouble() * cellSizeMeters
}

internal data class DepressionBasin(
    val id: Int,
    val cells: IntArray,
    val spillCell: Int,
    val outletCell: Int,
    val spillElevationMeters: Float,
    val maximumVolumeM3: Double,
    val catchmentAreaCells: Float
)

internal data class Lake(
    val id: Int,
    val basinId: Int,
    val cells: IntArray,
    val surfaceElevationMeters: Float,
    val volumeM3: Double,
    val areaCells: Int,
    val inflowM3PerYear: Double,
    val precipitationM3PerYear: Double,
    val evaporationLossM3PerYear: Double,
    val infiltrationLossM3PerYear: Double,
    val overflowM3PerYear: Double,
    val outletCell: Int,
    val endorheic: Boolean,
    val equilibriumResidualM3PerYear: Double
) {
    val totalInflowM3PerYear get() = inflowM3PerYear + precipitationM3PerYear
    /** Residual is the implied annual storage change for this static snapshot. */
    val storageChangeM3PerYear get() = equilibriumResidualM3PerYear
    val conservationErrorM3PerYear get() = totalInflowM3PerYear - evaporationLossM3PerYear - infiltrationLossM3PerYear - overflowM3PerYear - storageChangeM3PerYear
}

/** Difference between the unmodified terrain flow and the flow that leaves a lake basin. */
internal data class CascadeTransfer(
    val fromBasinId: Int,
    val toBasinId: Int,
    val baselineFlowM3PerYear: Double,
    val actualFlowM3PerYear: Double,
    val appliedAdjustmentM3PerYear: Double
) {
    val adjustmentM3PerYear get() = actualFlowM3PerYear - baselineFlowM3PerYear
    val conservationErrorM3PerYear get() = baselineFlowM3PerYear + appliedAdjustmentM3PerYear - actualFlowM3PerYear
}

/** Drainage directions and accumulated runoff derived only from the generated height field. */
internal data class Hydrology(
    val downstream: IntArray,
    val accumulation: FloatArray,
    val localRunoffM3PerYear: FloatArray,
    val landEvaporationM3PerYear: FloatArray,
    val landInfiltrationM3PerYear: FloatArray,
    val landConservationErrorM3PerYear: Double,
    val filledHeight: FloatArray,
    val watershedIds: IntArray,
    val depressionIds: IntArray,
    val basins: List<DepressionBasin>,
    val lakes: List<Lake>,
    val cascadeTransfers: List<CascadeTransfer>,
    val cascadeAdjustments: List<CascadeAdjustmentTransfer>,
    val lakeIds: IntArray,
    val riverMask: BooleanArray,
    val riverThreshold: Float,
    val riverPaths: List<IntArray>,
    val gridSize: Int,
    val cellSizeMeters: Float,
    val elevationRangeMeters: Float
)

/** Priority-Flood drainage, depression inventory, static lake balance and river tracing. */
internal object HydrologyResolver {
    private data class LakeBuildResult(
        val lakes: List<Lake>,
        val transfers: List<CascadeTransfer>,
        val adjustments: List<CascadeAdjustmentTransfer>
    )
    private data class FloodNode(val index: Int, val elevation: Float) : Comparable<FloodNode> {
        override fun compareTo(other: FloodNode): Int = elevation.compareTo(other.elevation)
    }
    private data class Neighbor(val dx: Int, val dy: Int, val distance: Float)
    private data class HypsometryCell(val index: Int, val elevationM: Float, val netRateM3PerYear: Double)
    private val neighbors = arrayOf(
        Neighbor(-1, -1, 1.4142135f), Neighbor(0, -1, 1f), Neighbor(1, -1, 1.4142135f),
        Neighbor(-1, 0, 1f), Neighbor(1, 0, 1f),
        Neighbor(-1, 1, 1.4142135f), Neighbor(0, 1, 1f), Neighbor(1, 1, 1.4142135f)
    )
    private const val FLAT_EPSILON = 0.00001f

    fun resolve(
        fields: NoiseFields,
        config: HydrologyConfig = HydrologyConfig(),
        timingsNanos: MutableMap<String, Long>? = null
    ): Hydrology {
        val size = fields.size
        require(size >= 3 && fields.height.all { it.size == size }) { "Hydrology fields must be square and at least 3x3" }
        var stageStart = if (timingsNanos != null) System.nanoTime() else 0L
        val total = size * size
        val filled = FloatArray(total) { Float.POSITIVE_INFINITY }
        val parent = IntArray(total) { -1 }
        val visited = BooleanArray(total)
        val queue = PriorityQueue<FloodNode>()

        // Sea cells and map edges are outlets. This also drains continuous continents at the map boundary.
        for (y in 0 until size) for (x in 0 until size) {
            val index = y * size + x
            if (!fields.landMask[y][x] || x == 0 || y == 0 || x == size - 1 || y == size - 1) {
                visited[index] = true
                filled[index] = fields.height[y][x]
                queue += FloodNode(index, filled[index])
            }
        }

        // Priority-Flood computes the minimum escape surface; original terrain heights remain unchanged.
        while (queue.isNotEmpty()) {
            val current = queue.remove()
            val x = current.index % size; val y = current.index / size
            for (d in neighbors) {
                val nx = x + d.dx; val ny = y + d.dy
                if (nx !in 0 until size || ny !in 0 until size) continue
                val next = ny * size + nx
                if (visited[next] || !fields.landMask[ny][nx]) continue
                visited[next] = true
                filled[next] = max(fields.height[ny][nx], current.elevation + FLAT_EPSILON)
                parent[next] = current.index
                queue += FloodNode(next, filled[next])
            }
        }
        if (timingsNanos != null) { timingsNanos["priorityFlood"] = System.nanoTime() - stageStart; stageStart = System.nanoTime() }

        val downstream = parent.copyOf()
        for (y in 1 until size - 1) for (x in 1 until size - 1) {
            if (!fields.landMask[y][x]) continue
            val index = y * size + x
            var bestSlope = 0f; var best = -1
            for (d in neighbors) {
                val nx = x + d.dx; val ny = y + d.dy
                val next = ny * size + nx
                val slope = (filled[index] - filled[next]) / d.distance
                if (slope > bestSlope) { bestSlope = slope; best = next }
            }
            if (best >= 0) downstream[index] = best
        }
        if (timingsNanos != null) { timingsNanos["d8FlowDirection"] = System.nanoTime() - stageStart; stageStart = System.nanoTime() }

        val runoff = FloatArray(total)
        val landEvaporation = FloatArray(total)
        val landInfiltration = FloatArray(total)
        val accumulation = FloatArray(total)
        val landCells = ArrayList<Int>(total)
        for (y in 0 until size) for (x in 0 until size) if (fields.landMask[y][x]) {
            val index = y * size + x
            // Cap actual evaporation and infiltration by available annual precipitation, so the land budget closes.
            val precipitationMm = fields.precipitationMmPerYear[y][x]
            val evaporationMm = min(precipitationMm, fields.evaporationMmPerYear[y][x] * 0.35f)
            val infiltrationMm = min(fields.infiltrationMmPerYear[y][x], precipitationMm - evaporationMm)
            val runoffMm = (precipitationMm - evaporationMm - infiltrationMm).coerceAtLeast(0f)
            runoff[index] = (runoffMm * config.cellAreaM2 / 1000.0).toFloat()
            landEvaporation[index] = (evaporationMm * config.cellAreaM2 / 1000.0).toFloat()
            landInfiltration[index] = (infiltrationMm * config.cellAreaM2 / 1000.0).toFloat()
            accumulation[index] = runoff[index]
            landCells += index
        }
        var landConservationError = 0.0
        for (index in landCells) {
            val precipitation = fields.precipitationMmPerYear[index / size][index % size] * config.cellAreaM2 / 1000.0
            landConservationError += precipitation - runoff[index] - landEvaporation[index] - landInfiltration[index]
        }
        landCells.sortWith(compareByDescending { filled[it] })
        for (index in landCells) {
            val next = downstream[index]
            if (next >= 0) accumulation[next] += accumulation[index]
        }
        if (timingsNanos != null) { timingsNanos["flowAccumulation"] = System.nanoTime() - stageStart; stageStart = System.nanoTime() }

        val watershedIds = IntArray(total) { -1 }
        var nextWatershedId = 0
        for (index in landCells.asReversed()) {
            val next = downstream[index]
            watershedIds[index] = if (next < 0 || watershedIds[next] < 0) nextWatershedId++ else watershedIds[next]
        }
        if (timingsNanos != null) { timingsNanos["watersheds"] = System.nanoTime() - stageStart; stageStart = System.nanoTime() }

        val depressionIds = labelDepressions(fields, filled, config)
        val basins = buildBasins(fields, depressionIds, downstream, accumulation, runoff, filled, config)
        if (timingsNanos != null) { timingsNanos["depressionsAndBasins"] = System.nanoTime() - stageStart; stageStart = System.nanoTime() }
        val lakeIds = IntArray(total) { -1 }
        val lakeBuild = buildLakes(fields, depressionIds, basins, downstream, accumulation, runoff, lakeIds, config)
        val lakes = lakeBuild.lakes
        val cascadeTransfers = lakeBuild.transfers
        if (timingsNanos != null) { timingsNanos["lakeBalanceAndCascades"] = System.nanoTime() - stageStart; stageStart = System.nanoTime() }
        val riverThreshold = config.minimumRiverDischargeM3PerYear
        val (riverMask, riverPaths) = traceRiverNetwork(fields, downstream, accumulation, filled, lakes, lakeIds,
            riverThreshold, config.maximumRiverSources)
        if (timingsNanos != null) { timingsNanos["riverNetwork"] = System.nanoTime() - stageStart }

        return Hydrology(downstream, accumulation, runoff, landEvaporation, landInfiltration, landConservationError,
            filled, watershedIds, depressionIds, basins, lakes, cascadeTransfers, lakeBuild.adjustments, lakeIds,
            riverMask, riverThreshold, riverPaths, size, config.cellSizeMeters, config.elevationRangeMeters)
    }

    private fun labelDepressions(fields: NoiseFields, filled: FloatArray, config: HydrologyConfig): IntArray {
        val size = fields.size
        val ids = IntArray(size * size) { -1 }
        val visited = BooleanArray(size * size)
        val threshold = config.depressionMinDepthMeters / config.elevationRangeMeters
        val queue = IntArray(size * size)
        var basinId = 0
        for (y in 0 until size) for (x in 0 until size) {
            val start = y * size + x
            if (!fields.landMask[y][x] || visited[start] || filled[start] - fields.height[y][x] <= 0.000001f) continue
            var head = 0; var tail = 0
            var maximumDepth = 0f
            val component = ArrayList<Int>()
            queue[tail++] = start; visited[start] = true
            while (head < tail) {
                val current = queue[head++]
                component += current
                val cx = current % size; val cy = current / size
                maximumDepth = max(maximumDepth, filled[current] - fields.height[cy][cx])
                for (d in neighbors) {
                    val nx = cx + d.dx; val ny = cy + d.dy
                    if (nx !in 0 until size || ny !in 0 until size) continue
                    val next = ny * size + nx
                    if (!fields.landMask[ny][nx] || visited[next] || filled[next] - fields.height[ny][nx] <= 0.000001f) continue
                    visited[next] = true; queue[tail++] = next
                }
            }
            if (maximumDepth > threshold) {
                component.forEach { ids[it] = basinId }
                basinId++
            }
        }
        return ids
    }

    private fun buildBasins(
        fields: NoiseFields,
        basinIds: IntArray,
        downstream: IntArray,
        accumulation: FloatArray,
        runoff: FloatArray,
        filled: FloatArray,
        config: HydrologyConfig
    ): List<DepressionBasin> {
        val size = fields.size
        val count = (basinIds.maxOrNull() ?: -1) + 1
        if (count <= 0) return emptyList()
        val members = Array(count) { ArrayList<Int>() }
        basinIds.forEachIndexed { index, id -> if (id >= 0) members[id] += index }
        return members.mapIndexed { id, cells ->
            var spillCell = cells.firstOrNull() ?: -1
            var outletCell = -1
            var spillSurface = Float.POSITIVE_INFINITY
            var catchmentFlow = 0.0
            var basinRunoff = 0.0
            for (cell in cells) {
                basinRunoff += runoff[cell]
                val next = downstream[cell]
                if (next >= 0 && basinIds[next] != id) {
                    catchmentFlow += accumulation[cell]
                    val rim = max(fields.height[cell / size][cell % size], fields.height[next / size][next % size])
                    if (rim < spillSurface) { spillSurface = rim; spillCell = cell; outletCell = next }
                }
            }
            if (!spillSurface.isFinite()) {
                spillSurface = cells.minOf { filled[it] }
                spillCell = cells.minByOrNull { filled[it] } ?: spillCell
                outletCell = downstream[spillCell]
                catchmentFlow = accumulation[spillCell].toDouble()
            }
            val spillMeters = spillSurface * config.elevationRangeMeters
            val maxVolume = cells.sumOf { cell ->
                val depth = (spillMeters - fields.height[cell / size][cell % size] * config.elevationRangeMeters).coerceAtLeast(0f)
                depth.toDouble() * config.cellAreaM2
            }
            val meanRunoff = if (cells.isEmpty()) 0.0 else basinRunoff / cells.size
            val catchmentCells = if (meanRunoff > 0.0) max(0.0, catchmentFlow - basinRunoff) / meanRunoff else 0.0
            DepressionBasin(id, cells.toIntArray(), spillCell, outletCell, spillMeters, maxVolume, catchmentCells.toFloat())
        }
    }

    private fun buildLakes(
        fields: NoiseFields,
        basinIds: IntArray,
        basins: List<DepressionBasin>,
        downstream: IntArray,
        accumulation: FloatArray,
        runoff: FloatArray,
        lakeIds: IntArray,
        config: HydrologyConfig
    ): LakeBuildResult {
        val size = fields.size
        val lakes = ArrayList<Lake>()
        val transfers = ArrayList<CascadeTransfer>()
        val adjustments = ArrayList<CascadeAdjustmentTransfer>()
        val spillById = FloatArray(basins.size) { Float.POSITIVE_INFINITY }
        basins.forEach { spillById[it.id] = it.spillElevationMeters }
        val receiverById = IntArray(basins.size) { -1 }
        basins.forEach { basin -> receiverById[basin.id] = findReceiverBasin(basin, spillById, basinIds, downstream, size) }
        val flowRouter = CascadeFlowRouter(spillById, receiverById)
        val basinById = basins.associateBy { it.id }
        val orderedBasins = flowRouter.topologicalOrder.map { basinId -> basinById.getValue(basinId) }
        for (basin in orderedBasins) {
            val receiver = receiverById[basin.id]
            fun passThrough(adjustment: Double): Double {
                if (receiver >= 0 && receiver != basin.id && adjustment != 0.0) {
                    val transfer = flowRouter.forward(basin.id, adjustment)
                    if (transfer != null) adjustments += transfer
                    return transfer?.appliedM3PerYear ?: 0.0
                }
                return 0.0
            }
            val incomingAdjustment = flowRouter.takeIncomingAdjustment(basin.id)
            val spill = basin.spillElevationMeters
            val hypsometry = basin.cells.asSequence().filter { cell ->
                fields.height[cell / size][cell % size] * config.elevationRangeMeters < spill
            }.map { cell ->
                val x = cell % size; val y = cell / size
                val directRain = fields.precipitationMmPerYear[y][x] * config.cellAreaM2 / 1000.0
                val losses = (fields.evaporationMmPerYear[y][x] + config.lakeInfiltrationMmPerYear) * config.cellAreaM2 / 1000.0
                HypsometryCell(cell, fields.height[y][x] * config.elevationRangeMeters, directRain - losses)
            }.sortedBy { it.elevationM }.toList()
            if (hypsometry.isEmpty()) { passThrough(incomingAdjustment); continue }
            val elevationProfile = LakeHypsometry(hypsometry.map { it.elevationM }.toFloatArray(), config.cellAreaM2)

            var baselineOutflow = 0.0
            var basinLocalRunoff = 0.0
            for (cell in basin.cells) {
                basinLocalRunoff += runoff[cell]
                val next = downstream[cell]
                if (next >= 0 && basinIds[next] != basin.id) baselineOutflow += accumulation[cell]
            }
            val externalInflow = (baselineOutflow - basinLocalRunoff + incomingAdjustment).coerceAtLeast(0.0)
            var net = externalInflow
            var bestEquilibriumCount = 0
            var bestPositiveResidual = Double.POSITIVE_INFINITY
            var netAtSpill = externalInflow
            var area = 0
            var maximumBalance = Double.NEGATIVE_INFINITY
            for (cell in hypsometry) {
                area++
                net += cell.netRateM3PerYear
                maximumBalance = max(maximumBalance, net)
                if (area >= config.minimumLakeAreaCells && net > 0.0 && net < bestPositiveResidual) {
                    bestEquilibriumCount = area
                    bestPositiveResidual = net
                }
                netAtSpill = net
            }
            if (maximumBalance <= 0.0 || bestEquilibriumCount == 0) { passThrough(incomingAdjustment); continue }

            val spills = netAtSpill > 0.0
            val proposedCount = if (spills) hypsometry.size else bestEquilibriumCount
            val surface = if (spills) spill else if (proposedCount < hypsometry.size) {
                (hypsometry[proposedCount - 1].elevationM + hypsometry[proposedCount].elevationM) * 0.5f
            } else spill
            val floodedCount = elevationProfile.areaCellsAt(surface)
            if (floodedCount < config.minimumLakeAreaCells) { passThrough(incomingAdjustment); continue }
            val flooded = hypsometry.take(floodedCount)
            val cells = flooded.map { it.index }.toIntArray()
            val volume = elevationProfile.volumeAt(surface)
            if (volume <= 0.0 || volume < config.cellAreaM2 * config.minimumLakeDepthMeters) {
                passThrough(incomingAdjustment); continue
            }
            val finalRain = flooded.sumOf { fields.precipitationMmPerYear[it.index / size][it.index % size] * config.cellAreaM2 / 1000.0 }
            val finalLoss = flooded.sumOf { (fields.evaporationMmPerYear[it.index / size][it.index % size] + config.lakeInfiltrationMmPerYear) * config.cellAreaM2 / 1000.0 }
            val finalBalance = externalInflow + finalRain - finalLoss
            val overflow = if (spills) finalBalance.coerceAtLeast(0.0) else 0.0
            val lakeId = lakes.size
            cells.forEach { lakeIds[it] = lakeId }
            val lake = Lake(lakeId, basin.id, cells, surface, volume, cells.size, externalInflow, finalRain,
                flooded.sumOf { fields.evaporationMmPerYear[it.index / size][it.index % size] * config.cellAreaM2 / 1000.0 },
                flooded.size * config.lakeInfiltrationMmPerYear * config.cellAreaM2 / 1000.0,
                overflow, basin.outletCell, !spills, if (spills) finalBalance - overflow else finalBalance)
            lakes += lake
            if (receiver >= 0 && receiver != basin.id) {
                val adjustment = overflow - baselineOutflow
                val appliedAdjustment = passThrough(adjustment)
                transfers += CascadeTransfer(basin.id, receiver, baselineOutflow, overflow, appliedAdjustment)
            }
        }
        return LakeBuildResult(lakes, transfers, adjustments)
    }

    private fun findReceiverBasin(
        basin: DepressionBasin,
        spillById: FloatArray,
        basinIds: IntArray,
        downstream: IntArray,
        size: Int
    ): Int {
        var current = basin.outletCell
        val seen = BooleanArray(downstream.size)
        while (current in downstream.indices && !seen[current]) {
            seen[current] = true
            val candidate = basinIds[current]
            if (candidate >= 0 && candidate != basin.id &&
                spillById[candidate] < basin.spillElevationMeters
            ) return candidate
            val x = current % size; val y = current / size
            current = downstream[current]
            if (x !in 0 until size || y !in 0 until size) return -1
        }
        return -1
    }

    private fun traceRiverNetwork(
        fields: NoiseFields,
        downstream: IntArray,
        accumulation: FloatArray,
        filled: FloatArray,
        lakes: List<Lake>,
        lakeIds: IntArray,
        threshold: Float,
        maxSources: Int
    ): Pair<BooleanArray, List<IntArray>> {
        val size = fields.size
        val total = size * size
        val candidates = ArrayList<Int>()
        for (y in 1 until size - 1) for (x in 1 until size - 1) {
            val index = y * size + x
            if (!fields.landMask[y][x] || fields.height[y][x] < 0.67f || fields.moisture[y][x] < 0.34f) continue
            if (accumulation[index] > threshold * 0.55f) continue
            if (neighbors.all { d -> fields.height[y][x] >= fields.height[y + d.dy][x + d.dx] - 0.004f }) candidates += index
        }
        candidates.sortByDescending { fields.height[it / size][it % size] }
        val sources = ArrayList<Int>()
        val spacing2 = max(5, size / 18).let { it * it }
        for (candidate in candidates) {
            val x = candidate % size; val y = candidate / size
            if (sources.none { val dx = x - it % size; val dy = y - it / size; dx * dx + dy * dy < spacing2 }) sources += candidate
            if (sources.size >= maxSources) break
        }
        val lakeById = lakes.associateBy { it.id }
        val riverMask = BooleanArray(total)
        val paths = ArrayList<IntArray>()
        for (source in sources) {
            val path = ArrayList<Int>()
            val seen = BooleanArray(total)
            var current = source
            while (current in 0 until total && !seen[current]) {
                seen[current] = true
                path += current
                val lakeId = lakeIds[current]
                if (lakeId >= 0) {
                    val lake = lakeById[lakeId] ?: break
                    if (!lake.endorheic && lake.overflowM3PerYear > 0.0) {
                        if (path.size > 2) paths += path.toIntArray()
                        path.clear()
                        current = lake.outletCell
                        continue
                    }
                    break
                }
                val x = current % size; val y = current / size
                if (!fields.landMask[y][x] || riverMask[current]) break
                riverMask[current] = true
                val next = downstream[current]
                if (next < 0 || filled[next] >= filled[current]) break
                current = next
            }
            if (path.size > 3) paths += path.toIntArray()
        }
        return riverMask to paths
    }
}
