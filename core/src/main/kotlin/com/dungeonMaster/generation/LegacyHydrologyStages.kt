package com.dungeonMaster.generation

import java.util.PriorityQueue
import kotlin.math.max
import kotlin.math.min

/** One of the eight fixed neighbor offsets (row-major order) shared by the legacy hydrology stages. */
internal data class HydrologyNeighbor(val dx: Int, val dy: Int, val distance: Float)

private const val FLAT_EPSILON = 0.00001f

/**
 * Priority-Flood fill: sea cells and map edges are outlets, and every other
 * land cell receives the minimum escape surface from its outlet parent.
 * Original terrain heights are never modified; `filled` and `parent` are
 * owned by the returned result for the duration of one resolve call.
 */
internal class PriorityFloodFill(
    private val fields: NoiseFields,
    private val neighbors: Array<HydrologyNeighbor>
) {
    data class Result(val filled: FloatArray, val parent: IntArray)

    private data class FloodNode(val index: Int, val elevation: Float) : Comparable<FloodNode> {
        override fun compareTo(other: FloodNode): Int = elevation.compareTo(other.elevation)
    }

    fun fill(): Result {
        val size = fields.size
        val total = size * size
        val filled = FloatArray(total) { Float.POSITIVE_INFINITY }
        val parent = IntArray(total) { -1 }
        val visited = BooleanArray(total)
        val queue = PriorityQueue<FloodNode>()
        seedOutlets(filled, visited, queue)
        while (queue.isNotEmpty()) {
            expand(queue.remove(), filled, parent, visited, queue)
        }
        return Result(filled, parent)
    }

    private fun seedOutlets(filled: FloatArray, visited: BooleanArray, queue: PriorityQueue<FloodNode>) {
        val size = fields.size
        // Sea cells and map edges are outlets. This also drains continuous continents at the map boundary.
        for (y in 0 until size) for (x in 0 until size) {
            val index = y * size + x
            if (!fields.landMask[y][x] || x == 0 || y == 0 || x == size - 1 || y == size - 1) {
                visited[index] = true
                filled[index] = fields.height[y][x]
                queue += FloodNode(index, filled[index])
            }
        }
    }

    private fun expand(
        current: FloodNode,
        filled: FloatArray,
        parent: IntArray,
        visited: BooleanArray,
        queue: PriorityQueue<FloodNode>
    ) {
        val size = fields.size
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
}

/**
 * Derives D8 flow directions on the filled surface, starting from the
 * Priority-Flood parent tree. Interior land cells only; strict slope
 * comparison keeps the first maximum in neighbor order.
 */
internal class D8FlowDirectionDerivation(
    private val fields: NoiseFields,
    private val filled: FloatArray,
    private val parent: IntArray,
    private val neighbors: Array<HydrologyNeighbor>
) {
    fun derive(): IntArray {
        val size = fields.size
        val downstream = parent.copyOf()
        for (y in 1 until size - 1) for (x in 1 until size - 1) {
            if (!fields.landMask[y][x]) continue
            val index = y * size + x
            val best = bestDownstream(x, y, index)
            if (best >= 0) downstream[index] = best
        }
        return downstream
    }

    private fun bestDownstream(x: Int, y: Int, index: Int): Int {
        var bestSlope = 0f; var best = -1
        for (d in neighbors) {
            val nx = x + d.dx; val ny = y + d.dy
            val next = ny * fields.size + nx
            val slope = (filled[index] - filled[next]) / d.distance
            if (slope > bestSlope) { bestSlope = slope; best = next }
        }
        return best
    }
}

/**
 * Land water-budget, flow accumulation and watershed labeling for one
 * resolve call. Lifecycle is two-phase by design: [computeLandBudget]
 * builds the budget arrays, the descending-elevation accumulation order and
 * the conservation error; [labelWatersheds] must be called afterwards and
 * consumes that order in reverse. The stage timing checkpoints in
 * HydrologyResolver sit exactly between the two phases.
 */
internal class LandRunoffAccumulator(
    private val fields: NoiseFields,
    private val filled: FloatArray,
    private val downstream: IntArray,
    private val config: HydrologyConfig
) {
    data class LandBudget(
        val runoff: FloatArray,
        val landEvaporation: FloatArray,
        val landInfiltration: FloatArray,
        val accumulation: FloatArray,
        val landConservationError: Double
    )

    private val landCells = ArrayList<Int>()

    fun computeLandBudget(): LandBudget {
        val size = fields.size
        val total = size * size
        val runoff = FloatArray(total)
        val landEvaporation = FloatArray(total)
        val landInfiltration = FloatArray(total)
        val accumulation = FloatArray(total)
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
        return LandBudget(runoff, landEvaporation, landInfiltration, accumulation, landConservationError)
    }

    fun labelWatersheds(): IntArray {
        val watershedIds = IntArray(fields.size * fields.size) { -1 }
        var nextWatershedId = 0
        for (index in landCells.asReversed()) {
            val next = downstream[index]
            watershedIds[index] = if (next < 0 || watershedIds[next] < 0) nextWatershedId++ else watershedIds[next]
        }
        return watershedIds
    }
}

/**
 * Labels depression components whose maximum fill depth exceeds the
 * configured threshold, in row-major scan order. Basin ids are assigned in
 * scan order; shallower components stay unlabeled (-1).
 */
internal class DepressionLabeler(
    private val fields: NoiseFields,
    private val filled: FloatArray,
    private val config: HydrologyConfig,
    private val neighbors: Array<HydrologyNeighbor>
) {
    private data class DepressionComponent(val cells: ArrayList<Int>, val maximumDepth: Float)

    fun label(): IntArray {
        val size = fields.size
        val ids = IntArray(size * size) { -1 }
        val visited = BooleanArray(size * size)
        val threshold = config.depressionMinDepthMeters / config.elevationRangeMeters
        val queue = IntArray(size * size)
        var basinId = 0
        for (y in 0 until size) for (x in 0 until size) {
            val start = y * size + x
            if (!fields.landMask[y][x] || visited[start] || filled[start] - fields.height[y][x] <= 0.000001f) continue
            val component = collectComponent(start, queue, visited)
            if (component.maximumDepth > threshold) {
                component.cells.forEach { ids[it] = basinId }
                basinId++
            }
        }
        return ids
    }

    private fun collectComponent(start: Int, queue: IntArray, visited: BooleanArray): DepressionComponent {
        val size = fields.size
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
        return DepressionComponent(component, maximumDepth)
    }
}

/**
 * Builds one [DepressionBasin] per labeled component: spill edge by minimum
 * rim height (first minimum in cell order wins), outlet, maximum volume and
 * catchment estimate.
 */
internal class DepressionBasinBuilder(
    private val fields: NoiseFields,
    private val basinIds: IntArray,
    private val downstream: IntArray,
    private val accumulation: FloatArray,
    private val runoff: FloatArray,
    private val filled: FloatArray,
    private val config: HydrologyConfig
) {
    fun build(): List<DepressionBasin> {
        val count = (basinIds.maxOrNull() ?: -1) + 1
        if (count <= 0) return emptyList()
        val members = Array(count) { ArrayList<Int>() }
        basinIds.forEachIndexed { index, id -> if (id >= 0) members[id] += index }
        return members.mapIndexed { id, cells -> basinOf(id, cells) }
    }

    private fun basinOf(id: Int, cells: ArrayList<Int>): DepressionBasin {
        val size = fields.size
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
        return DepressionBasin(id, cells.toIntArray(), spillCell, outletCell, spillMeters, maxVolume, catchmentCells.toFloat())
    }
}

/**
 * Builds static lakes over the depression basins in topological spill order,
 * forwarding cascade adjustments through [CascadeFlowRouter] exactly once
 * per skipped basin and once per cascaded lake. Single-use workspace: one
 * instance owns the lakes/transfers/adjustments accumulators and the
 * `lakeIds` raster for one resolve call and publishes them in [Result].
 */
internal class LegacyLakeCascadeBuilder(
    private val fields: NoiseFields,
    private val basinIds: IntArray,
    private val basins: List<DepressionBasin>,
    private val downstream: IntArray,
    private val accumulation: FloatArray,
    private val runoff: FloatArray,
    private val config: HydrologyConfig
) {
    data class Result(
        val lakes: List<Lake>,
        val transfers: List<CascadeTransfer>,
        val adjustments: List<CascadeAdjustmentTransfer>,
        val lakeIds: IntArray
    )

    private data class HypsometryCell(val index: Int, val elevationM: Float, val netRateM3PerYear: Double)
    private data class BasinOutflow(val baselineOutflow: Double, val basinLocalRunoff: Double)
    private data class EquilibriumScan(val bestEquilibriumCount: Int, val maximumBalance: Double, val netAtSpill: Double)

    private val lakes = ArrayList<Lake>()
    private val transfers = ArrayList<CascadeTransfer>()
    private val adjustments = ArrayList<CascadeAdjustmentTransfer>()
    private val lakeIds = IntArray(fields.size * fields.size) { -1 }

    fun build(): Result {
        val spillById = FloatArray(basins.size) { Float.POSITIVE_INFINITY }
        basins.forEach { spillById[it.id] = it.spillElevationMeters }
        val receiverById = IntArray(basins.size) { -1 }
        basins.forEach { basin -> receiverById[basin.id] = findReceiverBasin(basin, spillById) }
        val flowRouter = CascadeFlowRouter(spillById, receiverById)
        val basinById = basins.associateBy { it.id }
        val orderedBasins = flowRouter.topologicalOrder.map { basinId -> basinById.getValue(basinId) }
        for (basin in orderedBasins) {
            processBasin(basin, receiverById[basin.id], flowRouter)
        }
        return Result(lakes, transfers, adjustments, lakeIds)
    }

    private fun processBasin(basin: DepressionBasin, receiver: Int, flowRouter: CascadeFlowRouter) {
        val size = fields.size
        val incomingAdjustment = flowRouter.takeIncomingAdjustment(basin.id)
        val spill = basin.spillElevationMeters
        val hypsometry = buildHypsometry(basin)
        if (hypsometry.isEmpty()) { passThrough(basin, receiver, flowRouter, incomingAdjustment); return }
        val elevationProfile = LakeHypsometry(hypsometry.map { it.elevationM }.toFloatArray(), config.cellAreaM2)

        val outflow = basinOutflow(basin)
        val externalInflow = (outflow.baselineOutflow - outflow.basinLocalRunoff + incomingAdjustment).coerceAtLeast(0.0)
        val scan = scanEquilibrium(hypsometry, externalInflow)
        if (scan.maximumBalance <= 0.0 || scan.bestEquilibriumCount == 0) {
            passThrough(basin, receiver, flowRouter, incomingAdjustment); return
        }

        val spills = scan.netAtSpill > 0.0
        val surface = lakeSurface(spills, scan.bestEquilibriumCount, hypsometry, spill)
        val floodedCount = elevationProfile.areaCellsAt(surface)
        if (floodedCount < config.minimumLakeAreaCells) {
            passThrough(basin, receiver, flowRouter, incomingAdjustment); return
        }
        val flooded = hypsometry.take(floodedCount)
        val cells = flooded.map { it.index }.toIntArray()
        val volume = elevationProfile.volumeAt(surface)
        if (volume <= 0.0 || volume < config.cellAreaM2 * config.minimumLakeDepthMeters) {
            passThrough(basin, receiver, flowRouter, incomingAdjustment); return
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
            val adjustment = overflow - outflow.baselineOutflow
            val appliedAdjustment = passThrough(basin, receiver, flowRouter, adjustment)
            transfers += CascadeTransfer(basin.id, receiver, outflow.baselineOutflow, overflow, appliedAdjustment)
        }
    }

    private fun passThrough(basin: DepressionBasin, receiver: Int, flowRouter: CascadeFlowRouter, adjustment: Double): Double {
        if (receiver >= 0 && receiver != basin.id && adjustment != 0.0) {
            val transfer = flowRouter.forward(basin.id, adjustment)
            if (transfer != null) adjustments += transfer
            return transfer?.appliedM3PerYear ?: 0.0
        }
        return 0.0
    }

    private fun buildHypsometry(basin: DepressionBasin): List<HypsometryCell> {
        val size = fields.size
        val spill = basin.spillElevationMeters
        return basin.cells.asSequence().filter { cell ->
            fields.height[cell / size][cell % size] * config.elevationRangeMeters < spill
        }.map { cell ->
            val x = cell % size; val y = cell / size
            val directRain = fields.precipitationMmPerYear[y][x] * config.cellAreaM2 / 1000.0
            val losses = (fields.evaporationMmPerYear[y][x] + config.lakeInfiltrationMmPerYear) * config.cellAreaM2 / 1000.0
            HypsometryCell(cell, fields.height[y][x] * config.elevationRangeMeters, directRain - losses)
        }.sortedBy { it.elevationM }.toList()
    }

    private fun basinOutflow(basin: DepressionBasin): BasinOutflow {
        var baselineOutflow = 0.0
        var basinLocalRunoff = 0.0
        for (cell in basin.cells) {
            basinLocalRunoff += runoff[cell]
            val next = downstream[cell]
            if (next >= 0 && basinIds[next] != basin.id) baselineOutflow += accumulation[cell]
        }
        return BasinOutflow(baselineOutflow, basinLocalRunoff)
    }

    private fun scanEquilibrium(hypsometry: List<HypsometryCell>, externalInflow: Double): EquilibriumScan {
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
        return EquilibriumScan(bestEquilibriumCount, maximumBalance, netAtSpill)
    }

    private fun lakeSurface(spills: Boolean, bestEquilibriumCount: Int, hypsometry: List<HypsometryCell>, spill: Float): Float {
        val proposedCount = if (spills) hypsometry.size else bestEquilibriumCount
        return if (spills) spill else if (proposedCount < hypsometry.size) {
            (hypsometry[proposedCount - 1].elevationM + hypsometry[proposedCount].elevationM) * 0.5f
        } else spill
    }

    private fun findReceiverBasin(basin: DepressionBasin, spillById: FloatArray): Int {
        val size = fields.size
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
}

/** Raster authorities the river tracer walks: fields, filled surface, D8 directions, accumulation and neighbor offsets. */
internal data class RiverTraceSurface(
    val fields: NoiseFields,
    val downstream: IntArray,
    val accumulation: FloatArray,
    val filled: FloatArray,
    val neighbors: Array<HydrologyNeighbor>
)

/** Source-selection policy for the river tracer: discharge threshold and source cap. */
internal data class RiverSourceSelection(
    val threshold: Float,
    val maxSources: Int
)

/**
 * Selects river sources (high, moist, locally maximal interior cells below
 * the accumulation ceiling, spacing-limited in descending height order) and
 * traces downstream paths, restarting at the outlet of any overflowing
 * non-endorheic lake. Single-use workspace for one resolve call.
 */
internal class LegacyRiverNetworkTracer(
    private val surface: RiverTraceSurface,
    private val lakes: List<Lake>,
    private val lakeIds: IntArray,
    private val selection: RiverSourceSelection
) {
    private val fields: NoiseFields get() = surface.fields
    private val downstream: IntArray get() = surface.downstream
    private val accumulation: FloatArray get() = surface.accumulation
    private val filled: FloatArray get() = surface.filled
    private val neighbors: Array<HydrologyNeighbor> get() = surface.neighbors
    private val threshold: Float get() = selection.threshold
    private val maxSources: Int get() = selection.maxSources
    private val lakeById = lakes.associateBy { it.id }
    private val riverMask = BooleanArray(fields.size * fields.size)
    private val paths = ArrayList<IntArray>()

    fun trace(): Pair<BooleanArray, List<IntArray>> {
        for (source in selectSources()) tracePath(source)
        return riverMask to paths
    }

    private fun selectSources(): List<Int> {
        val size = fields.size
        val candidates = ArrayList<Int>()
        for (y in 1 until size - 1) for (x in 1 until size - 1) {
            val index = y * size + x
            if (isRiverSourceCandidate(x, y, index)) candidates += index
        }
        candidates.sortByDescending { fields.height[it / size][it % size] }
        val sources = ArrayList<Int>()
        val spacing2 = max(5, size / 18).let { it * it }
        for (candidate in candidates) {
            if (isSpacedFromSources(candidate, sources, spacing2)) sources += candidate
            if (sources.size >= maxSources) break
        }
        return sources
    }

    private fun isRiverSourceCandidate(x: Int, y: Int, index: Int): Boolean {
        if (!fields.landMask[y][x] || fields.height[y][x] < 0.67f || fields.moisture[y][x] < 0.34f) return false
        if (accumulation[index] > threshold * 0.55f) return false
        return neighbors.all { d -> fields.height[y][x] >= fields.height[y + d.dy][x + d.dx] - 0.004f }
    }

    private fun isSpacedFromSources(candidate: Int, sources: List<Int>, spacing2: Int): Boolean {
        val size = fields.size
        val x = candidate % size; val y = candidate / size
        return sources.none { val dx = x - it % size; val dy = y - it / size; dx * dx + dy * dy < spacing2 }
    }

    private fun tracePath(source: Int) {
        val total = fields.size * fields.size
        val path = ArrayList<Int>()
        val seen = BooleanArray(total)
        var current = source
        while (current in 0 until total && !seen[current]) {
            seen[current] = true
            path += current
            current = advance(current, path) ?: break
        }
        if (path.size > 3) paths += path.toIntArray()
    }

    /** Returns the next cell to visit, or null when the walk stops. */
    private fun advance(current: Int, path: ArrayList<Int>): Int? {
        val lakeId = lakeIds[current]
        if (lakeId >= 0) return overflowingLakeOutlet(lakeId, path)
        val size = fields.size
        val x = current % size; val y = current / size
        if (!fields.landMask[y][x] || riverMask[current]) return null
        riverMask[current] = true
        val next = downstream[current]
        if (next < 0 || filled[next] >= filled[current]) return null
        return next
    }

    private fun overflowingLakeOutlet(lakeId: Int, path: ArrayList<Int>): Int? {
        val lake = lakeById[lakeId] ?: return null
        if (!lake.endorheic && lake.overflowM3PerYear > 0.0) {
            if (path.size > 2) paths += path.toIntArray()
            path.clear()
            return lake.outletCell
        }
        return null
    }
}
