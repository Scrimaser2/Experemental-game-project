package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*

import kotlin.math.*
import java.util.PriorityQueue

/** Research-only spatial comparison primitives. Coordinates are physical meters; source rasters
 * retain the legacy endpoint sample convention used by production R1. */
internal object Phase2FSpatial {
    data class Point(val x: Double, val y: Double)
    data class Grid(val width: Int, val height: Int, val extentX: Double, val extentY: Double) {
        init { require(width >= 2 && height >= 2 && extentX > 0 && extentY > 0) }
        fun sample(x: Int, y: Int) = Point(x.toDouble() / (width - 1) * extentX, y.toDouble() / (height - 1) * extentY)
        fun cellBounds(x: Int, y: Int): DoubleArray {
            require(x in 0 until width && y in 0 until height)
            val dx = extentX / width; val dy = extentY / height
            return doubleArrayOf(x * dx, y * dy, (x + 1) * dx, (y + 1) * dy)
        }
    }
    data class Raster<T>(val grid: Grid, val values: Array<Array<T>>) {
        init { require(values.size == grid.height && values.all { it.size == grid.width }) }
        operator fun get(x: Int, y: Int) = values[y][x]
    }
    data class ErrorStats(val count: Long, val mae: Double, val rmse: Double)
    data class Overlap(val intersection: Double, val union: Double) { val iou get() = if (union == 0.0) 1.0 else intersection / union }
    data class Components(val count: Int, val sizes: List<Int>)
    data class MovementProfile(val name:String, val slopeWeight:Double, val riverCrossingCostMeters:Double, val maximumSlopeDegrees:Double, val biomePenalties:Map<Int,Double> = emptyMap())
    data class RouteResult(val reachable:Boolean,val path:List<Int>,val physicalLengthMeters:Double,val movementCostMeters:Double,val riverCrossings:Int)

    /** Bilinear interpolation on the legacy endpoint coordinate lattice. */
    fun bilinear(field: Array<DoubleArray>, grid: Grid, p: Point): Double {
        require(field.size == grid.height && field.all { it.size == grid.width })
        val gx = (p.x / grid.extentX * (grid.width - 1)).coerceIn(0.0, grid.width - 1.0)
        val gy = (p.y / grid.extentY * (grid.height - 1)).coerceIn(0.0, grid.height - 1.0)
        val x0 = floor(gx).toInt(); val y0 = floor(gy).toInt(); val x1 = min(x0 + 1, grid.width - 1); val y1 = min(y0 + 1, grid.height - 1)
        val tx = gx - x0; val ty = gy - y0
        return (field[y0][x0] * (1 - tx) + field[y0][x1] * tx) * (1 - ty) + (field[y1][x0] * (1 - tx) + field[y1][x1] * tx) * ty
    }

    /** Conservative area majority for categorical coverage, using physical cell footprints. */
    fun <T> areaMajority(source: Raster<T>, target: Grid): List<List<T>> = List(target.height) { ty -> List(target.width) { tx ->
        val b = target.cellBounds(tx, ty); val votes = linkedMapOf<T, Double>()
        val sourceDx = source.grid.extentX / source.grid.width; val sourceDy = source.grid.extentY / source.grid.height
        val sx0 = floor(b[0] / sourceDx).toInt().coerceIn(0, source.grid.width - 1)
        val sx1 = ceil(b[2] / sourceDx).toInt().coerceIn(sx0 + 1, source.grid.width)
        val sy0 = floor(b[1] / sourceDy).toInt().coerceIn(0, source.grid.height - 1)
        val sy1 = ceil(b[3] / sourceDy).toInt().coerceIn(sy0 + 1, source.grid.height)
        for (sy in sy0 until sy1) for (sx in sx0 until sx1) {
            val a = source.grid.cellBounds(sx, sy)
            val overlap = max(0.0, min(a[2], b[2]) - max(a[0], b[0])) * max(0.0, min(a[3], b[3]) - max(a[1], b[1]))
            if (overlap > 0) votes[source[sx, sy]] = (votes[source[sx, sy]] ?: 0.0) + overlap
        }
        require(votes.isNotEmpty()); votes.entries.maxBy { it.value }.key
    } }

    fun maskOverlap(a: Array<BooleanArray>, b: Array<BooleanArray>): Overlap {
        require(a.size == b.size && a.indices.all { a[it].size == b[it].size })
        var i = 0.0; var u = 0.0
        for (y in a.indices) for (x in a[y].indices) { if (a[y][x] && b[y][x]) i++; if (a[y][x] || b[y][x]) u++ }
        return Overlap(i, u)
    }

    /** Four-neighbour land components, sorted largest first; singleton islands are retained. */
    fun components(mask: Array<BooleanArray>): Components {
        require(mask.isNotEmpty() && mask.all { it.size == mask[0].size })
        val h = mask.size; val w = mask[0].size; val seen = Array(h) { BooleanArray(w) }; val sizes = mutableListOf<Int>()
        for (y in 0 until h) for (x in 0 until w) if (isUnvisitedLand(mask, seen, x, y)) {
            sizes += floodLandComponent(mask, seen, x, y)
        }
        return Components(sizes.size, sizes.sortedDescending())
    }

    private fun isUnvisitedLand(mask: Array<BooleanArray>, seen: Array<BooleanArray>, x: Int, y: Int): Boolean =
        mask[y][x] && !seen[y][x]

    /** Marks one four-neighbour land component and returns its cell count. */
    private fun floodLandComponent(mask: Array<BooleanArray>, seen: Array<BooleanArray>, startX: Int, startY: Int): Int {
        val h = mask.size; val w = mask[0].size
        val q = IntArray(w * h); val dx = intArrayOf(1, -1, 0, 0); val dy = intArrayOf(0, 0, 1, -1)
        var head = 0; var tail = 0; q[tail++] = startY * w + startX; seen[startY][startX] = true
        while (head < tail) { val id = q[head++]; val cx = id % w; val cy = id / w
            for (d in 0..3) { val nx = cx + dx[d]; val ny = cy + dy[d]
                if (nx in 0 until w && ny in 0 until h && mask[ny][nx] && !seen[ny][nx]) { seen[ny][nx] = true; q[tail++] = ny * w + nx }
            }
        }
        return tail
    }

    /** True when two straight feature segments intersect or touch (including endpoints). */
    fun segmentsIntersect(a: Point, b: Point, c: Point, d: Point): Boolean {
        fun orient(p: Point, q: Point, r: Point) = (q.x - p.x) * (r.y - p.y) - (q.y - p.y) * (r.x - p.x)
        fun on(p: Point, q: Point, r: Point) = r.x >= min(p.x, q.x) - 1e-9 && r.x <= max(p.x, q.x) + 1e-9 && r.y >= min(p.y, q.y) - 1e-9 && r.y <= max(p.y, q.y) + 1e-9
        val o1 = orient(a, b, c); val o2 = orient(a, b, d); val o3 = orient(c, d, a); val o4 = orient(c, d, b)
        if (o1 * o2 < 0 && o3 * o4 < 0) return true
        return (abs(o1) < 1e-9 && on(a, b, c)) || (abs(o2) < 1e-9 && on(a, b, d)) || (abs(o3) < 1e-9 && on(c, d, a)) || (abs(o4) < 1e-9 && on(c, d, b))
    }

    fun errorStats(a: DoubleArray, b: DoubleArray): ErrorStats {
        require(a.size == b.size && a.isNotEmpty() && a.all(Double::isFinite) && b.all(Double::isFinite))
        val mse = a.indices.sumOf { (a[it] - b[it]).pow(2) } / a.size
        return ErrorStats(a.size.toLong(), a.indices.sumOf { abs(a[it] - b[it]) } / a.size, sqrt(mse))
    }

    /** Exact Euclidean nearest-feature distance, suitable for small research fixtures and coast/rivers. */
    fun nearestDistance(point: Point, features: List<Point>): Double = if (features.isEmpty()) Double.NaN else features.minOf { hypot(point.x - it.x, point.y - it.y) }

    /** Minimum distance from a point to a polyline, including segment interiors. */
    fun nearestPolylineDistance(point: Point, line: List<Point>): Double {
        if (line.isEmpty()) return Double.NaN
        if (line.size == 1) return hypot(point.x - line[0].x, point.y - line[0].y)
        return line.zipWithNext().minOf { (a, b) ->
            val dx = b.x - a.x; val dy = b.y - a.y
            val denom = dx * dx + dy * dy
            val t = if (denom == 0.0) 0.0 else (((point.x - a.x) * dx + (point.y - a.y) * dy) / denom).coerceIn(0.0, 1.0)
            hypot(point.x - (a.x + t * dx), point.y - (a.y + t * dy))
        }
    }

    /** Object correspondence is overlap-derived and many-to-many. A cell-to-object index keeps
     * the cost proportional to covered cells rather than comparing every object pair. */
    fun objectOverlaps(a: List<Set<Int>>, b: List<Set<Int>>): List<Triple<Int, Int, Double>> {
        val left=HashMap<Int,MutableList<Int>>();val right=HashMap<Int,MutableList<Int>>()
        a.forEachIndexed{i,cells->cells.forEach{left.getOrPut(it){mutableListOf()}+=i}}
        b.forEachIndexed{i,cells->cells.forEach{right.getOrPut(it){mutableListOf()}+=i}}
        val intersections=HashMap<Pair<Int,Int>,Int>()
        for((cell,as_)in left){val bs=right[cell]?:continue;for(i in as_)for(j in bs)intersections[i to j]=(intersections[i to j]?:0)+1}
        return intersections.entries.sortedWith(compareBy({it.key.first},{it.key.second})).map{(key,inter)->
            val union=a[key.first].size+b[key.second].size-inter
            Triple(key.first,key.second,if(union==0)1.0 else inter.toDouble()/union)
        }
    }

    /** Dijkstra on caller-supplied physical edge costs; null means unreachable. */
    fun shortestPath(costs: Array<DoubleArray>, start: Int, goal: Int): Double? {
        require(costs.isNotEmpty() && start in costs.indices && goal in costs.indices && costs.all { it.size == costs.size })
        val d = DoubleArray(costs.size) { Double.POSITIVE_INFINITY }; val done = BooleanArray(costs.size); d[start] = 0.0
        repeat(costs.size) {
            val u = selectUnfinished(d, done)
            if (u < 0 || !d[u].isFinite()) return null
            if (u == goal) return d[u]
            done[u] = true
            relaxFrom(costs, u, d, done)
        }
        return null
    }

    /** Lowest-cost unfinished node; strict comparison keeps the lowest index on ties. */
    private fun selectUnfinished(d: DoubleArray, done: BooleanArray): Int {
        var u = -1
        for (i in d.indices) if (!done[i] && (u < 0 || d[i] < d[u])) u = i
        return u
    }

    private fun relaxFrom(costs: Array<DoubleArray>, u: Int, d: DoubleArray, done: BooleanArray) {
        for (v in d.indices) if (!done[v] && costs[u][v].isFinite() && costs[u][v] >= 0 && d[u] + costs[u][v] < d[v])
            d[v] = d[u] + costs[u][v]
    }

    /** Dijkstra over an 8-neighbour physical raster. Oceans/lakes are barriers; rivers are
     * traversable with an explicit crossing penalty. The returned path uses row-major cell IDs. */
    fun traverse(grid: MovementGrid, endpoints: MovementEndpoints, profile: MovementProfile): RouteResult {
        val n = grid.width * grid.height
        require(grid.width > 0 && grid.height > 0 && grid.cellSizeMeters > 0 && grid.elevationMeters.size == n &&
            grid.land.size == n && grid.river.size == n && grid.biome.size == n)
        require(endpoints.start in 0 until n && endpoints.goal in 0 until n)
        if (!grid.land[endpoints.start] || !grid.land[endpoints.goal]) return RouteResult(false, emptyList(), Double.NaN, Double.NaN, 0)
        return MovementSearch(grid, profile).run(endpoints.start, endpoints.goal)
    }
}

/** Physical raster and movement layers for one traverse call (borrowed, never mutated). */
data class MovementGrid(
    val width: Int, val height: Int, val cellSizeMeters: Double,
    val elevationMeters: DoubleArray, val land: BooleanArray, val river: BooleanArray, val biome: IntArray
)

/** Query endpoints as row-major cell IDs. */
data class MovementEndpoints(val start: Int, val goal: Int)

/**
 * Single-use Dijkstra workspace for one traverse call: owns the distance,
 * physical-length, predecessor and crossing arrays plus the priority queue.
 * The queue comparator is cost-only, so equal-cost ties follow heap order
 * exactly as in the established implementation.
 */
private class MovementSearch(private val grid: MovementGrid, private val profile: Phase2FSpatial.MovementProfile) {
    private data class Node(val id: Int, val cost: Double)

    private val n = grid.width * grid.height
    private val dist = DoubleArray(n) { Double.POSITIVE_INFINITY }
    private val length = DoubleArray(n)
    private val parent = IntArray(n) { -1 }
    private val crossings = IntArray(n)
    private val queue = PriorityQueue<Node>(compareBy { it.cost })
    private val dx = intArrayOf(-1, 0, 1, -1, 1, -1, 0, 1)
    private val dy = intArrayOf(-1, -1, -1, 0, 0, 1, 1, 1)

    fun run(start: Int, goal: Int): Phase2FSpatial.RouteResult {
        dist[start] = 0.0
        queue += Node(start, 0.0)
        while (queue.isNotEmpty()) {
            val current = queue.remove()
            val u = current.id
            if (current.cost != dist[u]) continue
            if (u == goal) break
            expand(u)
        }
        if (!dist[goal].isFinite()) return Phase2FSpatial.RouteResult(false, emptyList(), Double.NaN, Double.NaN, 0)
        return Phase2FSpatial.RouteResult(true, reconstructPath(start, goal), length[goal], dist[goal], crossings[goal])
    }

    private fun expand(u: Int) {
        val ux = u % grid.width; val uy = u / grid.width
        for (k in 0..7) {
            val vx = ux + dx[k]; val vy = uy + dy[k]
            if (vx !in 0 until grid.width || vy !in 0 until grid.height) continue
            val v = vy * grid.width + vx
            if (!grid.land[v]) continue
            val edgeLength = grid.cellSizeMeters * hypot(dx[k].toDouble(), dy[k].toDouble())
            val grade = abs(grid.elevationMeters[v] - grid.elevationMeters[u]) / edgeLength
            val slopeDegrees = atan(grade) * 180 / Math.PI
            if (slopeDegrees > profile.maximumSlopeDegrees) continue
            val biomePenalty = profile.biomePenalties[grid.biome[v]] ?: 0.0
            val riverPenalty = if (!grid.river[u] && grid.river[v]) profile.riverCrossingCostMeters else 0.0
            val edge = edgeLength * (1 + profile.slopeWeight * grade + biomePenalty) + riverPenalty
            relax(u, v, edgeLength, edge)
        }
    }

    private fun relax(u: Int, v: Int, edgeLength: Double, edge: Double) {
        if (dist[u] + edge < dist[v]) {
            dist[v] = dist[u] + edge
            length[v] = length[u] + edgeLength
            parent[v] = u
            crossings[v] = crossings[u] + if (!grid.river[u] && grid.river[v]) 1 else 0
            queue += Node(v, dist[v])
        }
    }

    private fun reconstructPath(start: Int, goal: Int): List<Int> {
        val path = ArrayList<Int>()
        var at = goal
        while (at >= 0) { path += at; if (at == start) break; at = parent[at] }
        path.reverse()
        return path
    }
}
