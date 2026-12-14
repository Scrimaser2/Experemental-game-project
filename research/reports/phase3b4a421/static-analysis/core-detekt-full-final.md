# detekt

## Metrics

* 130 number of kt files

* 9 number of packages

* 503 number of classes

* 1,122 number of functions

* 6,116 number of properties

## Complexity Report

* 24,587 lines of code (loc)

* 22,569 source lines of code (sloc)

* 22,577 logical lines of code (lloc)

* 524 comment lines of code (cloc)

* 7,140 cyclomatic complexity (mcc)

* 6,601 cognitive complexity

* 238 number of total findings

* 2% comment source ratio

* 316 mcc per 1,000 lloc

* 10 findings per 1,000 lloc

## Issues (238)

### complexity, CognitiveComplexMethod (84)

Prefer splitting up complex methods into smaller, easier to understand methods.

[Documentation](https://detekt.dev/docs/2.0.0-alpha.3/rules/complexity#cognitivecomplexmethod)

* Error: core/src/main/kotlin/com/dungeonMaster/generation/BiomeResolver.kt:20:9
```
The function resolve appears to be too complex based on Cognitive Complexity (complexity: 49). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
17         else -> Biome.PLAINS
18     }
19 
20     fun resolve(fields: NoiseFields, hydrology: Hydrology? = null): Array<Array<Biome>> {
!!         ^ error
21         val size = fields.size
22         val result = Array(size) { y -> Array(size) { x ->
23             when {

```

* Error: core/src/main/kotlin/com/dungeonMaster/generation/ConservativeLakeSolver.kt:54:9
```
The function solve appears to be too complex based on Cognitive Complexity (complexity: 20). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
51         return cell.cellAreaM2 * perArea
52     }
53 
54     fun solve(input: ConservativeLakeInput): ConservativeLakeSolution {
!!         ^ error
55         validate(input)
56         val events = ArrayList<SweepEvent>(input.cells.size * 2)
57         var balance = input.externalInflowM3PerYear + input.localDryCatchmentInflowM3PerYear

```

* Error: core/src/main/kotlin/com/dungeonMaster/generation/HydrologyResolver.kt:118:9
```
The function resolve appears to be too complex based on Cognitive Complexity (complexity: 59). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
115     )
116     private const val FLAT_EPSILON = 0.00001f
117 
118     fun resolve(
!!!         ^ error
119         fields: NoiseFields,
120         config: HydrologyConfig = HydrologyConfig(),
121         timingsNanos: MutableMap<String, Long>? = null

```

* Error: core/src/main/kotlin/com/dungeonMaster/generation/HydrologyResolver.kt:230:17
```
The function labelDepressions appears to be too complex based on Cognitive Complexity (complexity: 29). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
227             riverMask, riverThreshold, riverPaths, size, config.cellSizeMeters, config.elevationRangeMeters)
228     }
229 
230     private fun labelDepressions(fields: NoiseFields, filled: FloatArray, config: HydrologyConfig): IntArray {
!!!                 ^ error
231         val size = fields.size
232         val ids = IntArray(size * size) { -1 }
233         val visited = BooleanArray(size * size)

```

* Error: core/src/main/kotlin/com/dungeonMaster/generation/HydrologyResolver.kt:265:17
```
The function buildBasins appears to be too complex based on Cognitive Complexity (complexity: 21). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
262         return ids
263     }
264 
265     private fun buildBasins(
!!!                 ^ error
266         fields: NoiseFields,
267         basinIds: IntArray,
268         downstream: IntArray,

```

* Error: core/src/main/kotlin/com/dungeonMaster/generation/HydrologyResolver.kt:311:17
```
The function buildLakes appears to be too complex based on Cognitive Complexity (complexity: 47). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
308         }
309     }
310 
311     private fun buildLakes(
!!!                 ^ error
312         fields: NoiseFields,
313         basinIds: IntArray,
314         basins: List<DepressionBasin>,

```

* Error: core/src/main/kotlin/com/dungeonMaster/generation/HydrologyResolver.kt:436:17
```
The function traceRiverNetwork appears to be too complex based on Cognitive Complexity (complexity: 45). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
433         return -1
434     }
435 
436     private fun traceRiverNetwork(
!!!                 ^ error
437         fields: NoiseFields,
438         downstream: IntArray,
439         accumulation: FloatArray,

```

* Error: core/src/main/kotlin/com/dungeonMaster/generation/NoiseFields.kt:51:13
```
The function generate appears to be too complex based on Cognitive Complexity (complexity: 36). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
48         }
49 
50         /** Generates controlled research configurations; calibration is an explicit fixed coefficient. */
51         fun generate(size: Int, seed: WorldSeed, config: TerrainNoiseConfig, climateMode: TerrainClimateMode, calibration: Float = 1f, captureNoiseContribution: Boolean = false, detailMode: TerrainDetailMode = TerrainDetailMode.FIXED_TERRAIN_SPECTRUM): NoiseFields {
!!             ^ error
52             require(calibration.isFinite() && calibration > 0f)
53             val warp = DomainWarping(seed)
54             val random = Random(seed.derive(0xC0171L))

```

* Error: core/src/main/kotlin/com/dungeonMaster/geography/AdaptiveRegionalRefinement.kt:299:9
```
The function routeTypedConnector appears to be too complex based on Cognitive Complexity (complexity: 28). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
296 
297     /** Routes a typed transit-only connector on a local 4x overlay. Coarse runoff stays owned and
298      * routed by the base graph; the overlay contains no second copy of that local source budget. */
299     fun routeTypedConnector(
!!!         ^ error
300         crossingId: String, crossingX_M: Double, crossingY_M: Double,
301         bounds: OwnedRegionBounds, width: Int, height: Int, cellSizeM: Int,
302         terminalChildCell: Int, terminalElevationM: Double, volumeM3PerYear: Double,

```

* Error: core/src/main/kotlin/com/dungeonMaster/geography/AdaptiveRegionalRefinement.kt:378:9
```
The function conditionRoutes appears to be too complex based on Cognitive Complexity (complexity: 18). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
375     }
376 
377     /** Applies a shared bounded fill to all typed routes in the patch and their coarse exits. */
378     fun conditionRoutes(patch: AdaptiveRefinementPatch, flows: List<AdaptiveFlowPath>,
!!!         ^ error
379                         coarseExitElevationM: Map<Int, Double>, maxConditioningM: Double): AdaptiveRefinementPatch? {
380         val nodes = patch.nodes.associateBy { it.id }
381         val edges = flows.flatMap { flow -> flow.path.zipWithNext() }.distinct()

```

* Error: core/src/main/kotlin/com/dungeonMaster/geography/ConservativeRegionPartitioner.kt:315:9
```
The function validatePhysicalTransfers appears to be too complex based on Cognitive Complexity (complexity: 21). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
312     }
313 
314     /** Rechecks each transfer against independently reconstructed cell ownership and raster adjacency. */
315     fun validatePhysicalTransfers(ownership: RegionOwnership, transfers: List<PhysicalBoundaryTransfer>): GraphValidation {
!!!         ^ error
316         val issues = mutableListOf<GraphIssue>()
317         transfers.groupBy { it.id }.filterValues { it.size != 1 }.forEach { (id, values) ->
318             issues += GraphIssue("DUPLICATE_PHYSICAL_TRANSFER", id, "occurrences=${values.size}")

```

* Error: core/src/main/kotlin/com/dungeonMaster/geography/ConstrainedRegionalRouter.kt:22:9
```
The function route appears to be too complex based on Cognitive Complexity (complexity: 17). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
19     private data class Node(val cell:Int,val cost:Double):Comparable<Node>{override fun compareTo(other:Node)=cost.compareTo(other.cost)}
20     private val dirs=arrayOf(-1 to -1,0 to -1,1 to -1,-1 to 0,1 to 0,-1 to 1,0 to 1,1 to 1)
21 
22     fun route(width:Int,height:Int,elevationM:DoubleArray,connections:List<RequiredRegionalConnection>,maxAllowedRaiseM:Double=100.0):ConstrainedRouteSolution {
!!         ^ error
23         require(width>0&&height>0&&elevationM.size==width*height)
24         val z=elevationM.copyOf(); val down=IntArray(z.size){-1}; val paths=linkedMapOf<String,IntArray>(); var maxRaise=0.0
25         for(c in connections.sortedBy{it.id}) {

```

* Error: core/src/main/kotlin/com/dungeonMaster/geography/ConstrainedRegionalRouter.kt:44:17
```
The function findPath appears to be too complex based on Cognitive Complexity (complexity: 26). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
41         return ConstrainedRouteSolution(true,down,z,paths,maxRaise,0,null)
42     }
43 
44     private fun findPath(w:Int,h:Int,z:DoubleArray,start:Int,target:Int):IntArray? {
!!                 ^ error
45         val dist=DoubleArray(z.size){Double.POSITIVE_INFINITY}; val prev=IntArray(z.size){-1}; val closed=BooleanArray(z.size)
46         val q=PriorityQueue<Node>(); dist[start]=0.0; q+=Node(start,heuristic(w,start,target))
47         while(q.isNotEmpty()) {

```

* Error: core/src/main/kotlin/com/dungeonMaster/geography/GlobalHydrologyGraph.kt:133:9
```
The function from appears to be too complex based on Cognitive Complexity (complexity: 62). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
130         }
131     }
132 
133     fun from(world: GeneratedWorld): GlobalHydrologyGraph {
!!!         ^ error
134         val h = world.hydrology; val size = world.size; val seed = world.seed.value
135         val terminalMemo = IntArray(size * size) { Int.MIN_VALUE }
136         fun terminal(start: Int): Int {

```

* Error: core/src/main/kotlin/com/dungeonMaster/geography/HierarchyPhase3A.kt:73:18
```
The function contract appears to be too complex based on Cognitive Complexity (complexity: 50). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
70     }
71 
72     /** Extract a stable contract from the authoritative L0 graph; identifiers are coordinate/seed based. */
73     internal fun contract(world: GeneratedWorld, bounds: RegionBounds): RegionHydrologyContract {
!!                  ^ error
74         require(bounds.minX + bounds.width <= WORLD_M && bounds.minY + bounds.height <= WORLD_M)
75         val h = world.hydrology; val n = world.size; val dx = WORLD_M / (n - 1)
76         fun inside(i: Int): Boolean { val x = (i % n) * dx; val y = (i / n) * dx

```

* Error: core/src/main/kotlin/com/dungeonMaster/geography/HierarchyPhase3A.kt:173:18
```
The function refine appears to be too complex based on Cognitive Complexity (complexity: 21). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
170 
171     /** Bilinear parent interpolation plus globally anchored deterministic detail. Detail wavelengths
172      * and peak amplitudes are 2 km / 12 m and 1 km / 4 m. L1 uses cell-centre samples. */
173     internal fun refine(world: GeneratedWorld, bounds: RegionBounds, cellSizeM: Int): RegionalHydrologyResult {
!!!                  ^ error
174         require(cellSizeM == 250 || cellSizeM == 125)
175         val c = contract(world,bounds); val w=floor(bounds.width/cellSizeM).toInt(); val h=floor(bounds.height/cellSizeM).toInt()
176         require(w > 1 && h > 1)

```

* Error: core/src/main/kotlin/com/dungeonMaster/geography/RegionalLakeFootprint.kt:38:9
```
The function refine appears to be too complex based on Cognitive Complexity (complexity: 34). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
35 
36 /** Deterministic conservative mapping of parent flooded fractions onto the fixed regional L1 grid. */
37 object RegionalLakeFootprintRefiner {
38     fun refine(
!!         ^ error
39         parentFractions: List<AuthoritativeLakeParentFraction>,
40         bounds: OwnedRegionBounds,
41         width: Int,

```

* Error: core/src/main/kotlin/com/dungeonMaster/geography/RegionalLakeGraph.kt:87:9
```
The function validate appears to be too complex based on Cognitive Complexity (complexity: 41). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
84 
85 /** Graph checks for the stitched graph after standing-water interiors collapse to logical lake nodes. */
86 object RegionalLakeGraphValidator {
87     fun validate(
!!         ^ error
88         graph: RegionalLakeGraph,
89         authoritativeOutletByLake: Map<String, String?> = emptyMap(),
90         authoritativeLakeByInflowSource: Map<String, String> = emptyMap()

```

* Error: core/src/main/kotlin/com/dungeonMaster/geography/RegionalLakeShoreline.kt:103:9
```
The function measureConnectedFlood appears to be too complex based on Cognitive Complexity (complexity: 25). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
100 
101 /** Measures terrain below a lake surface as a connected physical footprint, independent of fractional allocation. */
102 object RegionalLakeTerrainFloodMeasurer {
103     fun measureConnectedFlood(
!!!         ^ error
104         terrainElevationM: DoubleArray,
105         seedCells: Set<Int>,
106         width: Int,

```

* Error: core/src/main/kotlin/com/dungeonMaster/geography/RegionalLakeShoreline.kt:172:9
```
The function selectDeepInterior appears to be too complex based on Cognitive Complexity (complexity: 58). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
169 
170 /** Deterministically chooses the required wet area in the interior of each authoritative support. */
171 object RegionalLakeWetSubcellSelector {
172     fun selectDeepInterior(
!!!         ^ error
173         terrainElevationM: DoubleArray,
174         width: Int,
175         height: Int,

```

* Error: core/src/main/kotlin/com/dungeonMaster/geography/RegionalLakeShoreline.kt:308:9
```
The function validate appears to be too complex based on Cognitive Complexity (complexity: 102). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
305 
306 /** Checks authoritative lake identity, surface and wet-cell continuity at a shared regional edge. */
307 object RegionalLakeBoundaryValidator {
308     fun validate(
!!!         ^ error
309         firstBounds: OwnedRegionBounds,
310         firstGeometry: RegionalLakeShorelineGeometry,
311         secondBounds: OwnedRegionBounds,

```

* Error: core/src/main/kotlin/com/dungeonMaster/geography/RegionalLakeShoreline.kt:463:9
```
The function rasterize appears to be too complex based on Cognitive Complexity (complexity: 82). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
460         return terrainByWetSubcell.toSortedMap().mapValues { (_, terrain) -> minOf(terrain, bedCeiling) }
461     }
462 
463     fun rasterize(
!!!         ^ error
464         lakeId: String,
465         surfaceElevationM: Double,
466         wetCells: Set<Int>,

```

* Error: core/src/main/kotlin/com/dungeonMaster/geography/regionalstage/ConflictAwareRegionalRouter.kt:17:9
```
The function findPath appears to be too complex based on Cognitive Complexity (complexity: 55). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
14         override fun compareTo(other: Candidate): Int = compareValuesBy(this, other, Candidate::estimate, Candidate::cell)
15     }
16 
17     fun findPath(
!!         ^ error
18         start: Int, end: Int, width: Int, height: Int,
19         allowed: BooleanArray, elevationM: DoubleArray,
20         existingDownstream: Map<Int, Int> = emptyMap(),

```

* Error: core/src/main/kotlin/com/dungeonMaster/geography/regionalstage/ConflictAwareRegionalRouter.kt:77:9
```
The function findRoutes appears to be too complex based on Cognitive Complexity (complexity: 38). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
74     }
75 
76     /** Routes a deterministic set of corridors and retries once per blocked predecessor, within a strict bound. */
77     fun findRoutes(requests: List<RouteRequest>, width: Int, height: Int, elevationM: DoubleArray,
!!         ^ error
78                    fixedDownstream: Map<Int, Int> = emptyMap(), maxReroutes: Int = 4,
79                    conditioningReferenceM: DoubleArray? = null): RouteSet {
80         require(requests.map { it.id }.distinct().size == requests.size)

```

* Error: core/src/main/kotlin/com/dungeonMaster/terrain/GameplayTerrainSurface.kt:158:18
```
The function sampleHeightGrid appears to be too complex based on Cognitive Complexity (complexity: 18). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
155         return TerrainHeightResult(TerrainQueryStatus.AVAILABLE, base + detail, contentRevision)
156     }
157 
158     override fun sampleHeightGrid(xCoordinatesM: DoubleArray, yCoordinatesM: DoubleArray, elevationsOutM: DoubleArray, statusesOut: ByteArray) {
!!!                  ^ error
159         require(elevationsOutM.size == xCoordinatesM.size * yCoordinatesM.size && statusesOut.size == elevationsOutM.size)
160         for (row in yCoordinatesM.indices) for (column in xCoordinatesM.indices) {
161             val index = row * xCoordinatesM.size + column

```

* Error: core/src/main/kotlin/com/dungeonMaster/terrainresearch/IndependentLakeWaterBalance.kt:44:9
```
The function reconstruct appears to be too complex based on Cognitive Complexity (complexity: 27). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
41 
42 /** Reconstructs actual logical outflow from independent inputs; never seeds it with expected graph flow. */
43 object IndependentLakeWaterBalanceReconstructor {
44     fun reconstruct(evidence: IndependentLakeWaterBalanceEvidence, toleranceM3PerYear: Double = 1.0): IndependentLakeWaterBalanceResult {
!!         ^ error
45         val volumes = listOf(
46             evidence.expectedInflowM3PerYear, evidence.measuredLocalTerrestrialInflowM3PerYear,
47             evidence.measuredPhysicalPortInflowM3PerYear, evidence.expectedUpstreamLakeInflowM3PerYear,

```

* Error: core/src/main/kotlin/com/dungeonMaster/terrainresearch/Phase2FSpatial.kt:69:9
```
The function components appears to be too complex based on Cognitive Complexity (complexity: 24). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
66     }
67 
68     /** Four-neighbour land components, sorted largest first; singleton islands are retained. */
69     fun components(mask: Array<BooleanArray>): Components {
!!         ^ error
70         require(mask.isNotEmpty() && mask.all { it.size == mask[0].size })
71         val h = mask.size; val w = mask[0].size; val seen = Array(h) { BooleanArray(w) }; val sizes = mutableListOf<Int>()
72         val q = IntArray(w * h); val dx = intArrayOf(1, -1, 0, 0); val dy = intArrayOf(0, 0, 1, -1)

```

* Error: core/src/main/kotlin/com/dungeonMaster/terrainresearch/Phase2FSpatial.kt:130:9
```
The function shortestPath appears to be too complex based on Cognitive Complexity (complexity: 19). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
127     }
128 
129     /** Dijkstra on caller-supplied physical edge costs; null means unreachable. */
130     fun shortestPath(costs: Array<DoubleArray>, start: Int, goal: Int): Double? {
!!!         ^ error
131         require(costs.isNotEmpty() && start in costs.indices && goal in costs.indices && costs.all { it.size == costs.size })
132         val d = DoubleArray(costs.size) { Double.POSITIVE_INFINITY }; val done = BooleanArray(costs.size); d[start] = 0.0
133         repeat(costs.size) {

```

* Error: core/src/main/kotlin/com/dungeonMaster/terrainresearch/Phase2FSpatial.kt:145:9
```
The function traverse appears to be too complex based on Cognitive Complexity (complexity: 39). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
142 
143     /** Dijkstra over an 8-neighbour physical raster. Oceans/lakes are barriers; rivers are
144      * traversable with an explicit crossing penalty. The returned path uses row-major cell IDs. */
145     fun traverse(width:Int,height:Int,cellSizeMeters:Double,elevationMeters:DoubleArray,land:BooleanArray,river:BooleanArray,biome:IntArray,
!!!         ^ error
146                  start:Int,goal:Int,profile:MovementProfile):RouteResult {
147         val n=width*height;require(width>0&&height>0&&cellSizeMeters>0&&elevationMeters.size==n&&land.size==n&&river.size==n&&biome.size==n)
148         require(start in 0 until n&&goal in 0 until n)

```

* Error: core/src/main/kotlin/com/dungeonMaster/terrainresearch/RegionalRiverMetrics.kt:26:9
```
The function resolve appears to be too complex based on Cognitive Complexity (complexity: 38). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
23 )
24 
25 object RegionalRiverMetricsResolver {
26     fun resolve(
!!         ^ error
27         width: Int,
28         height: Int,
29         cellSizeM: Double,

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/HierarchyPhase3A.kt:26:20
```
The function main appears to be too complex based on Cognitive Complexity (complexity: 24). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
23         "local-tributary", "cross-boundary-lake", "spillway", "endorheic-basin", "flat-with-outlet",
24         "competing-drainage", "river-free", "impossible-constraint", "reverse-order")
25 
26     @JvmStatic fun main(args: Array<String>) {
!!                    ^ error
27         val out=File(args.firstOrNull() ?: "research/build/artifacts/hierarchy-phase-3a")
28         require(!out.exists() || out.listFiles().isNullOrEmpty()) { "Output must be new or empty: $out" }; out.mkdirs()
29         val seeds=listOf(24301L,871107L,285101L,31693L,229668L)

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/Phase3A4bRuntimeBenchmark.kt:104:9
```
The function main appears to be too complex based on Cognitive Complexity (complexity: 57). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
101     private val gcEvents = Collections.synchronizedList(mutableListOf<GcEvent>())
102 
103     @JvmStatic
104     fun main(args: Array<String>) {
!!!         ^ error
105         val output = File(args.firstOrNull() ?: "research/build/artifacts/phase3a4b-runtime")
106         val sampleCount = args.getOrNull(1)?.toIntOrNull() ?: DEFAULT_SAMPLES
107         require(sampleCount in 1..MAX_SAMPLES) { "Sample count must be between 1 and $MAX_SAMPLES" }

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainFlowPerformanceResearch.kt:31:20
```
The function main appears to be too complex based on Cognitive Complexity (complexity: 47). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
28     private data class Sample(val seed: Long, val terrain: String, val routing: String, val repeat: Int,
29         val stages: Map<String, Double>, val heapMb: Double, val allocated: Long?)
30 
31     @JvmStatic fun main(args: Array<String>) {
!!                    ^ error
32         val options = args.mapNotNull { it.removePrefix("--").takeIf { x -> '=' in x } }.associate { it.substringBefore('=') to it.substringAfter('=') }
33         val root = generateSequence(File(System.getProperty("user.dir")).canonicalFile) { it.parentFile }
34             .firstOrNull { File(it, "settings.gradle").isFile && File(it, "core/src/main/kotlin").isDirectory } ?: error("Repository root not found")

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainFlowPerformanceResearch.kt:109:17
```
The function flatRank appears to be too complex based on Cognitive Complexity (complexity: 45). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
106     private fun allocatedBytes(bean: com.sun.management.ThreadMXBean?, enabled: Boolean): Long? = if (enabled && bean != null) bean.getThreadAllocatedBytes(Thread.currentThread().id) else null
107     private fun diffBytes(a: Long?, b: Long?) = if (a != null && b != null) b - a else null
108     private fun fmt(v: Double) = String.format(Locale.ROOT, "%.9g", v)
109     private fun flatRank(height: FloatArray, land: BooleanArray): IntArray {
!!!                 ^ error
110         val size = N; val rank = IntArray(height.size) { -1 }; val seen = BooleanArray(height.size)
111         val dx = intArrayOf(-1, 0, 1, -1, 1, -1, 0, 1); val dy = intArrayOf(-1, -1, -1, 0, 0, 1, 1, 1)
112         val queue = IntArray(height.size)

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainFlowResearch.kt:40:20
```
The function main appears to be too complex based on Cognitive Complexity (complexity: 37). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
37         "SIMPLEX_PRODUCTION_CALIBRATED" to TerrainNoiseConfig.SIMPLEX_PRODUCTION_CALIBRATED
38     )
39 
40     @JvmStatic fun main(args: Array<String>) {
!!                    ^ error
41         val options = args.mapNotNull { it.removePrefix("--").takeIf { arg -> '=' in arg } }
42             .associate { it.substringBefore('=') to it.substringAfter('=') }
43         val full = options["full"]?.toBooleanStrictOrNull() ?: false

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainFlowResearch.kt:239:17
```
The function emitConfig appears to be too complex based on Cognitive Complexity (complexity: 18). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
236         return if (da == 0.0 || db == 0.0) Double.NaN else numerator / kotlin.math.sqrt(da * db)
237     }
238 
239     private fun emitConfig(seed: Long, terrain: String, inputHash: String, routing: String, graph: FractionalFlowGraph, accumulation: DoubleArray,
!!!                 ^ error
240         runoff: DoubleArray, totalMs: Double, directionMs: Double?, accumulationMs: Double?, splitCount: Int, hydroMs: Double?,
241         metrics: BufferedWriter, directions: BufferedWriter, edges: BufferedWriter, accumulations: BufferedWriter, validation: BufferedWriter) {
242         val flows = graph.flows

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainFlowResearch.kt:288:17
```
The function rankFromPhysicalSurface appears to be too complex based on Cognitive Complexity (complexity: 45). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
285         }
286     })
287 
288     private fun rankFromPhysicalSurface(height: FloatArray, land: BooleanArray): IntArray {
!!!                 ^ error
289         // Multi-source BFS ranks only exact physical-height flats toward lower terrain, coast, or map boundary.
290         val size = kotlin.math.sqrt(height.size.toDouble()).toInt()
291         val rank = IntArray(height.size) { -1 }

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainFlowResearch.kt:374:17
```
The function renderDiagnostics appears to be too complex based on Cognitive Complexity (complexity: 57). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
371         f.landMask.forEach { row -> row.forEach { md.update((if (it) 1 else 0).toByte()) } }
372         return md.digest().joinToString("") { "%02x".format(it) }
373     }
374     private fun renderDiagnostics(out: File, seed: Long, terrain: String, fields: NoiseFields, d8: FractionalFlowGraph, dinf: FractionalFlowGraph,
!!!                 ^ error
375         d8Accum: DoubleArray, dinfAccum: DoubleArray, referenceDinfAccum: DoubleArray?) {
376         val dir = File(out, "diagnostics/seed-$seed/${if (terrain == "VALUE_PRODUCTION") "terrain-a" else "terrain-e"}")
377         dir.mkdirs()

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainFlowResearch.kt:469:17
```
The function loadReferenceDinfAccumulations appears to be too complex based on Cognitive Complexity (complexity: 18). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
466         })
467     }
468 
469     private fun loadReferenceDinfAccumulations(seeds: Set<Long>): Map<Pair<Long, String>, DoubleArray> {
!!!                 ^ error
470         val file = File(repoRoot(), "core/build/terrain-research/flow-phase-2c-full/flow-accumulation.csv.gz")
471         if (!file.isFile || seeds.isEmpty()) return emptyMap()
472         val wanted = setOf("VALUE_PRODUCTION", "SIMPLEX_PRODUCTION_CALIBRATED")

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainFlowScalingResearch.kt:70:17
```
The function flatRank appears to be too complex based on Cognitive Complexity (complexity: 45). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
67         println("FLOW_ONLY scaling experiment completed: $out")
68     }
69 
70     private fun flatRank(size: Int, height: FloatArray, land: BooleanArray): IntArray {
!!                 ^ error
71         val rank = IntArray(height.size) { -1 }; val seen = BooleanArray(height.size); val q = IntArray(height.size)
72         val dx = intArrayOf(-1, 0, 1, -1, 1, -1, 0, 1); val dy = intArrayOf(-1, -1, -1, 0, 0, 1, 1, 1)
73         for (start in height.indices) {

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainHierarchyPhase3A1.kt:15:20
```
The function main appears to be too complex based on Cognitive Complexity (complexity: 137). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
12 
13 /** Executes parent-graph validation and complete ownership/interface partition checks. */
14 object TerrainHierarchyPhase3A1 {
15     @JvmStatic fun main(args: Array<String>) {
!!                    ^ error
16         val out = File(args.firstOrNull() ?: "research/build/artifacts/hierarchy-phase-3a1")
17         out.mkdirs()
18         val seeds = listOf(24301L, 871107L, 285101L, 31693L, 229668L)

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainHierarchyPhase3A1bImplementation.kt:21:20
```
The function main appears to be too complex based on Cognitive Complexity (complexity: 64). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
18 
19 /** Replays the five approved 175x175 implementation seeds, stopping after a failed primary stress seed. */
20 object TerrainHierarchyPhase3A1bImplementation {
21     @JvmStatic fun main(args: Array<String>) {
!!                    ^ error
22         val out = File(args.firstOrNull() ?: "research/build/artifacts/hierarchy-phase-3a1b-implementation")
23         out.mkdirs()
24         val seeds = listOf(31693L, 229668L, 24301L, 871107L, 285101L)

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainHierarchyPhase3A2.kt:21:20
```
The function main appears to be too complex based on Cognitive Complexity (complexity: 252). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
18 
19 /** Bounded seed pilot. A global conservative solution is constructed once per seed and reused. */
20 object TerrainHierarchyPhase3A2 {
21     @JvmStatic fun main(args: Array<String>) {
!!                    ^ error
22         val out = File(args.firstOrNull() ?: "research/build/artifacts/hierarchy-phase-3a2")
23         val cellSizeM = args.getOrNull(1)?.toIntOrNull() ?: 250
24         val regionSizeM = args.getOrNull(2)?.toDoubleOrNull() ?: 16_000.0

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainHierarchyPhase3A2.kt:461:17
```
The function render appears to be too complex based on Cognitive Complexity (complexity: 46). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
458 """)
459     }
460 
461     private fun render(
!!!                 ^ error
462         result: RegionalTerrainResult,
463         directory: File,
464         transfers: List<PhysicalBoundaryTransfer>,

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainHierarchyPhase3A2.kt:605:17
```
The function renderStitched appears to be too complex based on Cognitive Complexity (complexity: 46). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
602         return image
603     }
604 
605     private fun renderStitched(
!!!                 ^ error
606         left: RegionalTerrainResult,
607         leftNewTributaries: Set<Int>,
608         right: RegionalTerrainResult,

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainHierarchyPhase3A2bReplay.kt:105:20
```
The function main appears to be too complex based on Cognitive Complexity (complexity: 526). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
102         285101L to "raster:22495:22321", 285101L to "raster:22487:22313"
103     )
104 
105     @JvmStatic fun main(args: Array<String>) {
!!!                    ^ error
106         val out = File(args.firstOrNull() ?: "research/build/artifacts/hierarchy-phase-3a2b-transit")
107         val gzipLargeCsv = java.lang.Boolean.getBoolean("terrain.research.csv.gz")
108         fun streamedCsv(name: String) = File(out, name + if (gzipLargeCsv) ".gz" else "")

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainHierarchyPhase3A2bReplay.kt:1680:17
```
The function stitchLakeShoreline appears to be too complex based on Cognitive Complexity (complexity: 17). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
1677     )
1678 
1679     /** Unions the canonical world-coordinate fine wet-cell masks before extracting a regional-join contour. */
1680     private fun stitchLakeShoreline(
!!!!                 ^ error
1681         results: List<RegionalTerrainResult>,
1682         lakeId: String,
1683         terrainThreshold: Boolean = false

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainHierarchyPhase3A2bReplay.kt:2137:17
```
The function writeL1LayerArtifacts appears to be too complex based on Cognitive Complexity (complexity: 54). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
2134     }
2135 
2136     /** Canonical stitched rasters and per-cell values for later terrain/gameplay consumers. */
2137     private fun writeL1LayerArtifacts(
!!!!                 ^ error
2138         file: File,
2139         results: Map<RegionId, RegionalTerrainResult>,
2140         minRegionX: Int,

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainHierarchyPhase3A4aOriginalStageCReplay.kt:28:20
```
The function main appears to be too complex based on Cognitive Complexity (complexity: 33). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
25         SeedPair(229668L, RegionId(21, 15), RegionId(20, 15))
26     )
27 
28     @JvmStatic fun main(args: Array<String>) {
!!                    ^ error
29         val out = File(args.firstOrNull() ?: "research/build/artifacts/phase3a4a-original-stagec-20261128")
30         require(!out.exists() || out.isDirectory) { "Output path must be a directory: $out" }
31         out.mkdirs()

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainNoiseResearch.kt:32:20
```
The function main appears to be too complex based on Cognitive Complexity (complexity: 120). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
29         val lakeAreaM2: Double, val lakeVolumeM3: Double, val uniqueRiverLengthM: Double,
30         val maxLakeConservationError: Double, val maxLakeEquilibriumResidual: Double, val maxCascadeError: Double, val downstreamCycles: Int)
31 
32     @JvmStatic fun main(args: Array<String>) {
!!                    ^ error
33         val o = args.mapNotNull { it.removePrefix("--").takeIf { a -> '=' in a } }.associate { it.substringBefore('=') to it.substringAfter('=') }
34         val id = o["id"] ?: "noise-benchmark-v1"
35         val count = o["count"]?.toInt() ?: 200

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainNoiseResearch.kt:214:17
```
The function writeDiagnostics appears to be too complex based on Cognitive Complexity (complexity: 28). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
211         return cycles
212     }
213     private fun autocorr(h:Array<FloatArray>, mask:Array<BooleanArray>, dx:Int,dy:Int):Double { var a=0.0;var b=0.0;var n=0;for(y in 0 until SIZE-dy)for(x in 0 until SIZE-dx)if(mask[y][x]&&mask[y+dy][x+dx]){a+=h[y][x];b+=h[y+dy][x+dx];n++};if(n<2)return Double.NaN;val ma=a/n;val mb=b/n;var cov=0.0;var va=0.0;var vb=0.0;for(y in 0 until SIZE-dy)for(x in 0 until SIZE-dx)if(mask[y][x]&&mask[y+dy][x+dx]){val p=h[y][x]-ma;val q=h[y+dy][x+dx]-mb;cov+=p*q;va+=p*p;vb+=q*q};return cov/sqrt(va*vb) }
214     private fun writeDiagnostics(out:File, seed:Long, variants:List<TerrainNoiseConfig>, mode:TerrainClimateMode, coefficients:Map<TerrainNoiseConfig,Float>) {
!!!                 ^ error
215         val records=variants.map { v -> val f=NoiseFields.generate(SIZE,WorldSeed(seed),v,mode,coefficients[v]?:1f); val h=HydrologyResolver.resolve(f); val s=Array(SIZE){y->FloatArray(SIZE){x->if(x+1<SIZE&&y+1<SIZE)hypot((f.height[y][x+1]-f.height[y][x]).toDouble(),(f.height[y+1][x]-f.height[y][x]).toDouble()).toFloat() else 0f}}; Triple(v,f,Pair(h,s)) }
216         for ((v,f,hs) in records) {
217             val h=hs.first; val slope=hs.second; val dir=File(out,"diagnostics/seed-$seed/${v.name.lowercase().replace('_','-')}");dir.mkdirs()

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainNoiseResearch.kt:235:17
```
The function writeBaselineCompatibility appears to be too complex based on Cognitive Complexity (complexity: 16). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
232     private fun image(a:Array<FloatArray>, f:File,lo:Double,hi:Double){val im=BufferedImage(a[0].size,a.size,BufferedImage.TYPE_INT_RGB);for(y in a.indices)for(x in a[y].indices){val t=((a[y][x]-lo)/(hi-lo)).coerceIn(0.0,1.0);im.setRGB(x,a.size-1-y,Color.getHSBColor((0.68f-(t.toFloat()*0.68f)),0.82f,0.2f+t.toFloat()*0.8f).rgb)};ImageIO.write(im,"png",f)}
233     private fun median(values:List<Double>):Double{val s=values.sorted();return if(s.size%2==1)s[s.size/2] else (s[s.size/2-1]+s[s.size/2])/2.0}
234     private fun correlation(a:List<Double>,b:List<Double>):Double{if(a.size!=b.size||a.size<2)return Double.NaN;val ma=a.average();val mb=b.average();var cov=0.0;var va=0.0;var vb=0.0;for(i in a.indices){val x=a[i]-ma;val y=b[i]-mb;cov+=x*y;va+=x*x;vb+=y*y};return cov/sqrt(va*vb)}
235     private fun writeBaselineCompatibility(out:File,rows:List<Row>):String {
!!!                 ^ error
236         val baseline=File("build/terrain-research/terrain-baseline-v6-final/terrain-metrics.csv")
237         if(!baseline.isFile){write(out,"noise-baseline-compatibility.csv","schema_version,seed,field,baseline_v6,value_delta,status\n");return "Baseline v6 CSV was unavailable at runtime; compatibility was not verified."}
238         val data=baseline.readLines();val header=data.first().split(',');val ix=header.withIndex().associate{it.value to it.index};val old=data.drop(1).filter{it.isNotBlank()}.associate{line->val c=line.split(',');c[ix.getValue("seed")] to c}

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainPhase2BCompatibilityResearch.kt:75:17
```
The function compareRows appears to be too complex based on Cognitive Complexity (complexity: 24). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
72         println("E-D8 Phase 2B compatibility passed: ${checks.size} per-seed checks across ${seeds.size} seeds")
73     }
74 
75     private fun compareRows(checks: MutableList<Check>, seed: Long, category: String, old: List<List<String>>, current: List<List<String>>, columns: List<String>) {
!!                 ^ error
76         val byId = current.associateBy { it.first() }
77         val oldById = old.associateBy { it[3] }
78         check(byId.keys == oldById.keys) { "$category ID set changed for seed=$seed" }

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainPhase2FResearch.kt:28:20
```
The function main appears to be too complex based on Cognitive Complexity (complexity: 145). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
25     private data class LabeledObjects(val ids: List<Int>, val cells: List<Set<Int>>) 
26     private data class RouteGrid(val elevation:DoubleArray,val land:BooleanArray,val river:BooleanArray,val biome:IntArray)
27 
28     @JvmStatic fun main(args: Array<String>) {
!!                    ^ error
29         val opts = args.mapNotNull { it.removePrefix("--").takeIf { s -> s.contains('=') } }.associate { it.substringBefore('=') to it.substringAfter('=') }
30         opts["report-from"]?.let { reportFrom(File(it).canonicalFile); qualifyDecision(File(it).canonicalFile); return }
31         opts["diagnostics-from"]?.let { representativeDiagnostics(File(it).canonicalFile); return }

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainPhase2FResearch.kt:221:17
```
The function largestLandComponent appears to be too complex based on Cognitive Complexity (complexity: 27). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
218         val goal=ids.maxBy{hypot((it%70+.5)*5_000.0-(start%70+.5)*5_000.0,(it/70+.5)*5_000.0-(start/70+.5)*5_000.0)}
219         return Phase2FSpatial.Point((start%70+.5)*5_000.0,(start/70+.5)*5_000.0) to Phase2FSpatial.Point((goal%70+.5)*5_000.0,(goal/70+.5)*5_000.0)
220     }
221     private fun largestLandComponent(mask:BooleanArray):List<Int>{val seen=BooleanArray(4900);var best=emptyList<Int>();val dx=intArrayOf(-1,1,0,0);val dy=intArrayOf(0,0,-1,1);for(i in mask.indices)if(mask[i]&&!seen[i]){val group=mutableListOf<Int>();val q=ArrayDeque<Int>();q+=i;seen[i]=true;while(q.isNotEmpty()){val u=q.removeFirst();group+=u;val x=u%70;val y=u/70;for(k in 0..3){val nx=x+dx[k];val ny=y+dy[k];if(nx in 0..69&&ny in 0..69){val v=ny*70+nx;if(mask[v]&&!seen[v]){seen[v]=true;q+=v}}}};if(group.size>best.size)best=group};return best}
!!!                 ^ error
222     private fun coarseId(p:Phase2FSpatial.Point):Int { val x=(p.x/5_000).toInt().coerceIn(0,69);val y=(p.y/5_000).toInt().coerceIn(0,69);return y*70+x }
223     private fun routeGrid(land:Array<BooleanArray>,elev:DoubleArray,river:Array<BooleanArray>,biome:List<List<Biome>>,lakeCells:List<Set<Int>>):RouteGrid {
224         val lakes=rasterize(lakeCells.flattenToSet());val z=DoubleArray(70*70);val l=BooleanArray(70*70);val r=BooleanArray(70*70);val b=IntArray(70*70)

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainPhase2FResearch.kt:223:17
```
The function routeGrid appears to be too complex based on Cognitive Complexity (complexity: 21). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
220     }
221     private fun largestLandComponent(mask:BooleanArray):List<Int>{val seen=BooleanArray(4900);var best=emptyList<Int>();val dx=intArrayOf(-1,1,0,0);val dy=intArrayOf(0,0,-1,1);for(i in mask.indices)if(mask[i]&&!seen[i]){val group=mutableListOf<Int>();val q=ArrayDeque<Int>();q+=i;seen[i]=true;while(q.isNotEmpty()){val u=q.removeFirst();group+=u;val x=u%70;val y=u/70;for(k in 0..3){val nx=x+dx[k];val ny=y+dy[k];if(nx in 0..69&&ny in 0..69){val v=ny*70+nx;if(mask[v]&&!seen[v]){seen[v]=true;q+=v}}}};if(group.size>best.size)best=group};return best}
222     private fun coarseId(p:Phase2FSpatial.Point):Int { val x=(p.x/5_000).toInt().coerceIn(0,69);val y=(p.y/5_000).toInt().coerceIn(0,69);return y*70+x }
223     private fun routeGrid(land:Array<BooleanArray>,elev:DoubleArray,river:Array<BooleanArray>,biome:List<List<Biome>>,lakeCells:List<Set<Int>>):RouteGrid {
!!!                 ^ error
224         val lakes=rasterize(lakeCells.flattenToSet());val z=DoubleArray(70*70);val l=BooleanArray(70*70);val r=BooleanArray(70*70);val b=IntArray(70*70)
225         for(cy in 0 until 70)for(cx in 0 until 70){val id=cy*70+cx;val biomeCounts=IntArray(Biome.values().size);var landCount=0;var riverAny=false;var sum=0.0
226             for(dy in 0 until 5)for(dx in 0 until 5){val y=cy*5+dy;val x=cx*5+dx;val i=y*COMMON+x;if(land[y][x])landCount++;if(river[y][x])riverAny=true;sum+=elev[i];biomeCounts[biome[y][x].ordinal]++}

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainPhase2FResearch.kt:239:17
```
The function settlementMask appears to be too complex based on Cognitive Complexity (complexity: 20). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
236     }
237     private fun mergeMasks(a:Array<BooleanArray>,b:Array<BooleanArray>)=Array(COMMON){y->BooleanArray(COMMON){x->a[y][x]||b[y][x]}}
238     private fun slopeField(elev:DoubleArray):DoubleArray{val s=DoubleArray(COMMON*COMMON){Double.POSITIVE_INFINITY};for(y in 1 until COMMON-1)for(x in 1 until COMMON-1){val gx=(elev[y*COMMON+x+1]-elev[y*COMMON+x-1])/2000.0;val gy=(elev[(y+1)*COMMON+x]-elev[(y-1)*COMMON+x])/2000.0;s[y*COMMON+x]=atan(hypot(gx,gy))*180/PI};return s}
239     private fun settlementMask(land:Array<BooleanArray>,slope:DoubleArray,elev:DoubleArray,fresh: Array<DoubleArray>,maxSlope:Double,maxRelief:Double,maxWater:Double):Array<BooleanArray>{
!!!                 ^ error
240         val out=Array(COMMON){BooleanArray(COMMON)}
241         for(y in 2 until COMMON-2)for(x in 2 until COMMON-2){val id=y*COMMON+x;if(!land[y][x]||slope[id]>maxSlope||fresh[y][x]>maxWater)continue
242             var lo=Double.POSITIVE_INFINITY;var hi=Double.NEGATIVE_INFINITY;var landNeighbors=0

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainPhase2FResearch.kt:248:17
```
The function writeDiagnostics appears to be too complex based on Cognitive Complexity (complexity: 31). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
245         }
246         return out
247     }
248     private fun writeDiagnostics(out:File,seed:Long,detail:TerrainDetailMode,a:Int,b:Int,landA:Array<BooleanArray>,landB:Array<BooleanArray>,elevA:DoubleArray,elevB:DoubleArray,biomeA:List<List<Biome>>,biomeB:List<List<Biome>>,lakeA:List<Set<Int>>,lakeB:List<Set<Int>>,catchA:List<Set<Int>>,catchB:List<Set<Int>>,riverA:Array<BooleanArray>,riverB:Array<BooleanArray>,slopeA:DoubleArray,slopeB:DoubleArray,freshA:Array<DoubleArray>,freshB:Array<DoubleArray>){
!!!                 ^ error
249         val dir=File(out,"diagnostics/seed-$seed/${detail.name.lowercase()}/r$a-r$b").apply{mkdirs()}
250         fun image(name:String,pixel:(Int,Int)->Int){val img=BufferedImage(COMMON,COMMON,BufferedImage.TYPE_INT_RGB);for(y in 0 until COMMON)for(x in 0 until COMMON)img.setRGB(x,y,pixel(x,y));ImageIO.write(img,"png",File(dir,"$name.png"))}
251         val palette=intArrayOf(0x17324D,0x3D6C82,0xA6C7B1,0xD6C49A,0x74A95C,0x2F704E,0xD3B44E,0x777D83,0xE8F0F2,0x648A7A,0xA09A69)

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainPhase2FResearch.kt:270:17
```
The function writeRouteMap appears to be too complex based on Cognitive Complexity (complexity: 35). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
267         cropImage(File(dir,"local-elevation-difference.png"),135,135,80,80){x,y->differenceColor(elevB[(y+135)*COMMON+x+135]-elevA[(y+135)*COMMON+x+135],50.0)}
268         cropImage(File(dir,"local-rivers-overlay.png"),135,135,80,80){x,y->val xx=x+135;val yy=y+135;when{riverA[yy][xx]&&riverB[yy][xx]->Color.WHITE.rgb;riverA[yy][xx]->Color.RED.rgb;riverB[yy][xx]->Color.CYAN.rgb;else->Color(18,30,44).rgb}}
269     }
270     private fun writeRouteMap(out:File,seed:Long,detail:TerrainDetailMode,a:Int,b:Int,pathA:List<Int>,pathB:List<Int>,riverA:BooleanArray,riverB:BooleanArray){
!!!                 ^ error
271         val dir=File(out,"diagnostics/seed-$seed/${detail.name.lowercase()}/r$a-r$b").apply{mkdirs()};val img=BufferedImage(COMMON,COMMON,BufferedImage.TYPE_INT_RGB);val crossings=BufferedImage(COMMON,COMMON,BufferedImage.TYPE_INT_RGB)
272         for(y in 0 until COMMON)for(x in 0 until COMMON)img.setRGB(x,y,Color(18,30,44).rgb)
273         for(y in 0 until COMMON)for(x in 0 until COMMON)crossings.setRGB(x,y,Color(18,30,44).rgb)

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainPhase2FResearch.kt:319:17
```
The function toleranceStats appears to be too complex based on Cognitive Complexity (complexity: 23). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
316     }
317     private fun centroid(cells:Set<Int>):Phase2FSpatial.Point = Phase2FSpatial.Point(cells.sumOf { (it%COMMON+0.5)*EXTENT/COMMON }/cells.size,cells.sumOf { (it/COMMON+0.5)*EXTENT/COMMON }/cells.size)
318     private fun cellPoint(index:Int,n:Int):Phase2FSpatial.Point = Phase2FSpatial.Point((index % n).toDouble()/(n-1)*EXTENT,(index / n).toDouble()/(n-1)*EXTENT)
319     private fun toleranceStats(a:Array<BooleanArray>,b:Array<BooleanArray>):List<Double> {
!!!                 ^ error
320         val da=distanceTransform(a);val db=distanceTransform(b);val n=count(a);val m=count(b)
321         if(n==0&&m==0)return listOf(1.0,1.0,1.0,0.0,0.0)
322         fun coverage(mask:Array<BooleanArray>,dist:Array<DoubleArray>,radius:Double):Double { val total=count(mask); if(total==0)return 0.0; var hit=0

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainPhase2FResearch.kt:331:17
```
The function distanceTransform appears to be too complex based on Cognitive Complexity (complexity: 38). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
328         return listOf(1_000.0,2_000.0,4_000.0).map { (coverage(a,db,it)+coverage(b,da,it))/2.0 }+listOf(q(.5),q(.95))
329     }
330     /** Two-pass 8-neighbour chamfer distance with physical 1km cell spacing. */
331     private fun distanceTransform(feature:Array<BooleanArray>):Array<DoubleArray> {
!!!                 ^ error
332         val d=Array(COMMON){y->DoubleArray(COMMON){x->if(feature[y][x])0.0 else Double.POSITIVE_INFINITY}};val diag=1000.0*sqrt(2.0)
333         for(y in 0 until COMMON)for(x in 0 until COMMON){var v=d[y][x];if(x>0)v=min(v,d[y][x-1]+1000);if(y>0)v=min(v,d[y-1][x]+1000);if(x>0&&y>0)v=min(v,d[y-1][x-1]+diag);if(x+1<COMMON&&y>0)v=min(v,d[y-1][x+1]+diag);d[y][x]=v}
334         for(y in COMMON-1 downTo 0)for(x in COMMON-1 downTo 0){var v=d[y][x];if(x+1<COMMON)v=min(v,d[y][x+1]+1000);if(y+1<COMMON)v=min(v,d[y+1][x]+1000);if(x+1<COMMON&&y+1<COMMON)v=min(v,d[y+1][x+1]+diag);if(x>0&&y+1<COMMON)v=min(v,d[y+1][x-1]+diag);d[y][x]=v}

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainPhase2FResearch.kt:356:17
```
The function reportFrom appears to be too complex based on Cognitive Complexity (complexity: 28). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
353     }
354 
355     /** Rebuilds paired seed-level bootstrap intervals from completed spatial rows, without generation. */
356     private fun reportFrom(dir: File) {
!!!                 ^ error
357         val file = File(dir, "terrain-spatial-stability.csv"); require(file.isFile) { "Missing $file" }
358         val lines = file.readLines().filter(String::isNotBlank); require(lines.size > 1) { "No paired measurements in $file" }
359         val header = lines.first().split(',').withIndex().associate { it.value to it.index }

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainPhase2FResearch.kt:379:17
```
The function qualifyDecision appears to be too complex based on Cognitive Complexity (complexity: 24). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
376         write(dir, "paired-comparisons.csv", "schema_version,detail_mode,comparison,metric,paired_seeds,mean,median,p5,p95,bootstrap_95_ci_low,bootstrap_95_ci_high,predeclared_threshold,seeds_meeting_threshold,seeds_outside_threshold,ci_gate_pass", output)
377         println("Wrote ${output.size} paired bootstrap summaries to ${File(dir,"paired-comparisons.csv")}")
378     }
379     private fun qualifyDecision(dir:File){
!!!                 ^ error
380         val terrain=readCsv(File(dir,"terrain-spatial-stability.csv"));val rows=terrain.first;val ti=terrain.second
381         val base=rows.filter{it[ti.getValue("detail_mode")] == "FIXED_TERRAIN_SPECTRUM"&&it[ti.getValue("resolution_a")] == "R175"&&it[ti.getValue("resolution_b")] == "R350"}
382         if(base.isEmpty())return

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainRegionalPartitionQualification.kt:24:20
```
The function main appears to be too complex based on Cognitive Complexity (complexity: 41). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
21     private val additionalSeeds = (100001L..100015L).toList()
22     private val regionSizes = listOf(16_000.0, 32_000.0)
23 
24     @JvmStatic fun main(args: Array<String>) {
!!                    ^ error
25         val out = File(args.firstOrNull() ?: "research/build/artifacts/hierarchy-phase-3a1c-kotlin-equivalence")
26         require(!out.exists() || out.listFiles().isNullOrEmpty()) { "Output directory must be missing or empty: $out" }
27         out.mkdirs()

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainResearch.kt:27:9
```
The function main appears to be too complex based on Cognitive Complexity (complexity: 35). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
24     private val directions = listOf("E", "SE", "S", "SW", "W", "NW", "N", "NE")
25 
26     @JvmStatic
27     fun main(args: Array<String>) {
!!         ^ error
28         val options = args.mapNotNull { arg -> arg.substringAfter("--", "").takeIf { it.contains('=') } }
29             .associate { it.substringBefore('=') to it.substringAfter('=') }
30         options["report-from"]?.let { path ->

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainResearch.kt:406:17
```
The function measure appears to be too complex based on Cognitive Complexity (complexity: 26). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
403             ).joinToString(",")
404     }
405 
406     private fun measure(seed: Long, f: NoiseFields, h: Hydrology, t: Map<String, Long>, total: Long): Row {
!!!                 ^ error
407         val n = f.size;
408         val heights = ArrayList<Double>();
409         var land = 0;

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainResearch.kt:472:18
```
The function strahlerOrders appears to be too complex based on Cognitive Complexity (complexity: 22). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
469     }
470 
471     private fun q(v: List<Double>, p: Double) = v[((v.size - 1) * p).roundToInt()]
472     internal fun strahlerOrders(
!!!                  ^ error
473         downstream: IntArray,
474         included: BooleanArray = BooleanArray(downstream.size) { true }
475     ): IntArray {

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainResearch.kt:502:17
```
The function addSinuosityWindows appears to be too complex based on Cognitive Complexity (complexity: 19). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
499     }
500 
501     private fun strahlerOrders(h: Hydrology) = strahlerOrders(h.downstream, h.riverMask)
502     private fun addSinuosityWindows(
!!!                 ^ error
503         out: MutableList<String>,
504         seed: Long,
505         river: Int,

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainResearch.kt:601:17
```
The function directionRows appears to be too complex based on Cognitive Complexity (complexity: 30). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
598         return weightedTotal / coveredLength
599     }
600 
601     private fun directionRows(seed: Long, h: Hydrology): List<String> {
!!!                 ^ error
602         val rows = mutableListOf<String>();
603         val cell = DoubleArray(8);
604         val flow = DoubleArray(8)

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainResearch.kt:802:17
```
The function pairedRiverMetrics appears to be too complex based on Cognitive Complexity (complexity: 21). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
799         }; return out
800     }
801 
802     private fun pairedRiverMetrics(seed: Long, h: Hydrology, f: NoiseFields): String {
!!!                 ^ error
803         data class Summary(
804             var length: Double = 0.0,
805             var c: Double = 0.0,

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainResearch.kt:861:18
```
The function countSelfIntersections appears to be too complex based on Cognitive Complexity (complexity: 22). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
858         ).joinToString(",")
859     }
860 
861     internal fun countSelfIntersections(points: List<Pair<Double, Double>>): Int {
!!!                  ^ error
862         if (points.size < 4) return 0
863         val buckets = HashMap<Long, MutableList<Int>>();
864         val seen = HashSet<Long>();

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainResearch.kt:908:17
```
The function writePairedSummary appears to be too complex based on Cognitive Complexity (complexity: 16). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
905         return (x > eps && y < -eps || x < -eps && y > eps) && (z > eps && w < -eps || z < -eps && w > eps)
906     }
907 
908     private fun writePairedSummary(file: File, rows: List<String>, thresholds: Map<String, Double>) {
!!!                 ^ error
909         val names = listOf(
910             "raw_length_m",
911             "smoothed_length_m",

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainResearch.kt:1267:17
```
The function renderDiagnostics appears to be too complex based on Cognitive Complexity (complexity: 41). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
1264         }; cells += cell.toString(); return cells
1265     }
1266 
1267     private fun renderDiagnostics(dir: File, f: NoiseFields, h: Hydrology, paired: String, windowRows: List<String>) {
!!!!                 ^ error
1268         dir.mkdirs();
1269         val n = f.size;
1270         val scale = 32;

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainResolutionResearch.kt:30:20
```
The function main appears to be too complex based on Cognitive Complexity (complexity: 29). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
27 
28     private data class Result(val seed: Long, val size: Int, val detail: TerrainDetailMode, val metrics: Map<String, Double>, val timing: Map<String, Long>)
29 
30     @JvmStatic fun main(args: Array<String>) {
!!                    ^ error
31         val options = args.mapNotNull { it.substringAfter("--", "").takeIf { s -> s.contains('=') } }
32             .associate { it.substringBefore('=') to it.substringAfter('=') }
33         options["report-from"]?.let { path ->

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainResolutionResearch.kt:111:17
```
The function measure appears to be too complex based on Cognitive Complexity (complexity: 119). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
108         return chosen.distinct()
109     }
110 
111     private fun measure(seed: Long, size: Int, detail: TerrainDetailMode): Result {
!!!                 ^ error
112         val cellMeters = ResolutionResearchMath.cellSizeMeters(WORLD_METERS, size)
113         val minLakeCells = ResolutionResearchMath.minimumLakeAreaCells(3, 2_000.0, cellMeters)
114         val config = HydrologyConfig(cellSizeMeters = cellMeters.toFloat(), elevationRangeMeters = ELEVATION_RANGE_METERS,

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainResolutionResearch.kt:332:17
```
The function paired appears to be too complex based on Cognitive Complexity (complexity: 21). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
329         "catchment_area_max_km2","catchment_area_mean_km2","passable_land_fraction","passable_component_count","largest_passable_component_fraction","land_near_water_fraction_3km","settlement_candidate_cells","river_threshold_m3_year","heap_delta_bytes","allocated_bytes","gc_count","gc_time_ms"
330     )
331     private fun resultLine(r: Result) = "1,${r.seed},${r.size},${r.detail}," + metricHeader().split(',').joinToString(",") { fmt(r.metrics[it]) }
332     private fun paired(rows: List<Result>): List<String> {
!!!                 ^ error
333         val out = mutableListOf<String>(); val random = Random(24301L)
334         for (mode in details) for (metric in metrics.filterNot { it in listOf("cell_size_m","cell_area_km2","heap_delta_bytes","allocated_bytes","gc_count","gc_time_ms") }) for ((a,b) in listOf(175 to 350,175 to 700,350 to 700)) {
335             val bySeed = rows.filter { it.detail == mode }.associateBy { it.seed to it.size }

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainResolutionResearch.kt:370:17
```
The function writeReport appears to be too complex based on Cognitive Complexity (complexity: 28). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
367         }
368     }
369 
370     private fun writeReport(file: File, rows: List<Result>, failures: List<String>, seedCount: Int, expected: Int) {
!!!                 ^ error
371         val lines=mutableListOf<String>()
372         val tableFile=File(file.parentFile,"paired-comparisons.csv")
373         val pairedRows=tableFile.readLines().drop(1).filter(String::isNotBlank).map { it.split(',') }

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainResolutionResearch.kt:423:17
```
The function renderDiagnostics appears to be too complex based on Cognitive Complexity (complexity: 25). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
420         file.writeText(lines.joinToString("\n")+"\n")
421     }
422 
423     private fun renderDiagnostics(out: File, r: Result) {
!!!                 ^ error
424         // The full fields are regenerated per experiment; this helper reads a deterministic seed and draws compact common-scale maps.
425         val modeName=if(r.detail==TerrainDetailMode.FIXED_TERRAIN_SPECTRUM) "fixed-spectrum" else "scale-aware"
426         val dir=File(out,"diagnostics/seed-24301/$modeName/r${r.size}").apply { mkdirs() }

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainResolutionResearch.kt:444:17
```
The function renderComparisonPanels appears to be too complex based on Cognitive Complexity (complexity: 37). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
441         buffers.forEach { (name,img)->ImageIO.write(img,"png",File(dir,name)) }
442     }
443 
444     private fun renderComparisonPanels(out: File) {
!!!                 ^ error
445         val imageNames = listOf("heightmap.png" to "heightmaps.png", "rivers.png" to "rivers.png", "lakes.png" to "lake-shapes.png", "basins.png" to "watersheds.png")
446         for (mode in listOf("fixed-spectrum","scale-aware")) {
447             val root=File(out,"diagnostics/seed-24301/$mode/comparison").apply { mkdirs() }

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainTopologyAudit.kt:23:20
```
The function main appears to be too complex based on Cognitive Complexity (complexity: 164). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
20 
21 /** Replays Phase 2D terminal paths and independently audits their D8 downstream graph. */
22 object TerrainTopologyAudit {
23     @JvmStatic fun main(args: Array<String>) {
!!                    ^ error
24         val options = args.mapNotNull { it.substringAfter("--", "").takeIf { s -> s.contains('=') } }
25             .associate { it.substringBefore('=') to it.substringAfter('=') }
26         val source = File(options["source"] ?: "research/build/artifacts/resolution-phase-2d")

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainTopologyAudit.kt:255:17
```
The function drawDiagnosticPanel appears to be too complex based on Cognitive Complexity (complexity: 59). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
252         ImageIO.write(comparison, "png", File(diagnosticDir, "$key-before-after.png"))
253     }
254 
255     private fun drawDiagnosticPanel(
!!!                 ^ error
256         g: Graphics2D,
257         ox: Int,
258         oy: Int,

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/flow/DInfinityFlowRouter.kt:92:9
```
The function route appears to be too complex based on Cognitive Complexity (complexity: 69). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
89     )
90 
91     /** Builds at most two receiver edges per cell; sea cells are excluded as sources. */
92     fun route(
!!         ^ error
93         size: Int, normalizedHeight: FloatArray, land: BooleanArray, flatRank: IntArray,
94         cellSizeMeters: Double, elevationRangeMeters: Double
95     ): FractionalFlowGraph {

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/flow/DInfinityFlowRouter.kt:184:9
```
The function accumulate appears to be too complex based on Cognitive Complexity (complexity: 30). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
181     }
182 
183     /** Routes runoff through the graph using Kahn's algorithm and fails with cycle diagnostics. */
184     fun accumulate(graph: FractionalFlowGraph, localRunoffM3PerYear: DoubleArray): FractionalAccumulation {
!!!         ^ error
185         val n = graph.size * graph.size
186         require(localRunoffM3PerYear.size == n && localRunoffM3PerYear.all { it.isFinite() && it >= 0.0 })
187         val indegree = IntArray(n); val outgoing = graph.byCell

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/flow/DInfinityReferenceRouter.kt:18:9
```
The function route appears to be too complex based on Cognitive Complexity (complexity: 47). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
15     private data class Dir(val dx: Int, val dy: Int, val angle: Double)
16     private val dirs = listOf(Dir(1,0,0.0),Dir(1,-1,PI/4),Dir(0,-1,PI/2),Dir(-1,-1,3*PI/4),Dir(-1,0,PI),Dir(-1,1,5*PI/4),Dir(0,1,3*PI/2),Dir(1,1,7*PI/4))
17 
18     fun route(size: Int, normalizedHeight: FloatArray, land: BooleanArray, flatRank: IntArray,
!!         ^ error
19         cellSizeMeters: Double, elevationRangeMeters: Double): FractionalFlowGraph {
20         val out=ArrayList<FractionalFlow>(size*size)
21         for(i in 0 until size*size) {

```

### complexity, CyclomaticComplexMethod (71)

Prefer splitting up complex methods into smaller, easier to test methods.

[Documentation](https://detekt.dev/docs/2.0.0-alpha.3/rules/complexity#cyclomaticcomplexmethod)

* Error: core/src/main/kotlin/com/dungeonMaster/generation/BiomeResolver.kt:20:9
```
The function resolve appears to be too complex based on Cyclomatic Complexity (complexity: 28). The maximum allowed complexity for methods is set to '15'
```
```kotlin
17         else -> Biome.PLAINS
18     }
19 
20     fun resolve(fields: NoiseFields, hydrology: Hydrology? = null): Array<Array<Biome>> {
!!         ^ error
21         val size = fields.size
22         val result = Array(size) { y -> Array(size) { x ->
23             when {

```

* Error: core/src/main/kotlin/com/dungeonMaster/generation/ConservativeLakeSolver.kt:54:9
```
The function solve appears to be too complex based on Cyclomatic Complexity (complexity: 20). The maximum allowed complexity for methods is set to '15'
```
```kotlin
51         return cell.cellAreaM2 * perArea
52     }
53 
54     fun solve(input: ConservativeLakeInput): ConservativeLakeSolution {
!!         ^ error
55         validate(input)
56         val events = ArrayList<SweepEvent>(input.cells.size * 2)
57         var balance = input.externalInflowM3PerYear + input.localDryCatchmentInflowM3PerYear

```

* Error: core/src/main/kotlin/com/dungeonMaster/generation/HydrologyResolver.kt:118:9
```
The function resolve appears to be too complex based on Cyclomatic Complexity (complexity: 41). The maximum allowed complexity for methods is set to '15'
```
```kotlin
115     )
116     private const val FLAT_EPSILON = 0.00001f
117 
118     fun resolve(
!!!         ^ error
119         fields: NoiseFields,
120         config: HydrologyConfig = HydrologyConfig(),
121         timingsNanos: MutableMap<String, Long>? = null

```

* Error: core/src/main/kotlin/com/dungeonMaster/generation/HydrologyResolver.kt:230:17
```
The function labelDepressions appears to be too complex based on Cyclomatic Complexity (complexity: 18). The maximum allowed complexity for methods is set to '15'
```
```kotlin
227             riverMask, riverThreshold, riverPaths, size, config.cellSizeMeters, config.elevationRangeMeters)
228     }
229 
230     private fun labelDepressions(fields: NoiseFields, filled: FloatArray, config: HydrologyConfig): IntArray {
!!!                 ^ error
231         val size = fields.size
232         val ids = IntArray(size * size) { -1 }
233         val visited = BooleanArray(size * size)

```

* Error: core/src/main/kotlin/com/dungeonMaster/generation/HydrologyResolver.kt:311:17
```
The function buildLakes appears to be too complex based on Cyclomatic Complexity (complexity: 35). The maximum allowed complexity for methods is set to '15'
```
```kotlin
308         }
309     }
310 
311     private fun buildLakes(
!!!                 ^ error
312         fields: NoiseFields,
313         basinIds: IntArray,
314         basins: List<DepressionBasin>,

```

* Error: core/src/main/kotlin/com/dungeonMaster/generation/HydrologyResolver.kt:436:17
```
The function traceRiverNetwork appears to be too complex based on Cyclomatic Complexity (complexity: 33). The maximum allowed complexity for methods is set to '15'
```
```kotlin
433         return -1
434     }
435 
436     private fun traceRiverNetwork(
!!!                 ^ error
437         fields: NoiseFields,
438         downstream: IntArray,
439         accumulation: FloatArray,

```

* Error: core/src/main/kotlin/com/dungeonMaster/generation/NoiseFields.kt:51:13
```
The function generate appears to be too complex based on Cyclomatic Complexity (complexity: 27). The maximum allowed complexity for methods is set to '15'
```
```kotlin
48         }
49 
50         /** Generates controlled research configurations; calibration is an explicit fixed coefficient. */
51         fun generate(size: Int, seed: WorldSeed, config: TerrainNoiseConfig, climateMode: TerrainClimateMode, calibration: Float = 1f, captureNoiseContribution: Boolean = false, detailMode: TerrainDetailMode = TerrainDetailMode.FIXED_TERRAIN_SPECTRUM): NoiseFields {
!!             ^ error
52             require(calibration.isFinite() && calibration > 0f)
53             val warp = DomainWarping(seed)
54             val random = Random(seed.derive(0xC0171L))

```

* Error: core/src/main/kotlin/com/dungeonMaster/geography/AdaptiveRegionalRefinement.kt:229:9
```
The function refine appears to be too complex based on Cyclomatic Complexity (complexity: 21). The maximum allowed complexity for methods is set to '15'
```
```kotlin
226         RefinedNode(RefinedCellId(coarseCell, 0, 0), xM, yM, cellSizeM, elevationM,
227             0.0, 0.0, 0.0, emptyList())
228 
229     fun refine(
!!!         ^ error
230         coarseCell: Int,
231         coarseX: Int,
232         coarseY: Int,

```

* Error: core/src/main/kotlin/com/dungeonMaster/geography/AdaptiveRegionalRefinement.kt:299:9
```
The function routeTypedConnector appears to be too complex based on Cyclomatic Complexity (complexity: 27). The maximum allowed complexity for methods is set to '15'
```
```kotlin
296 
297     /** Routes a typed transit-only connector on a local 4x overlay. Coarse runoff stays owned and
298      * routed by the base graph; the overlay contains no second copy of that local source budget. */
299     fun routeTypedConnector(
!!!         ^ error
300         crossingId: String, crossingX_M: Double, crossingY_M: Double,
301         bounds: OwnedRegionBounds, width: Int, height: Int, cellSizeM: Int,
302         terminalChildCell: Int, terminalElevationM: Double, volumeM3PerYear: Double,

```

* Error: core/src/main/kotlin/com/dungeonMaster/geography/AdaptiveRegionalRefinement.kt:378:9
```
The function conditionRoutes appears to be too complex based on Cyclomatic Complexity (complexity: 17). The maximum allowed complexity for methods is set to '15'
```
```kotlin
375     }
376 
377     /** Applies a shared bounded fill to all typed routes in the patch and their coarse exits. */
378     fun conditionRoutes(patch: AdaptiveRefinementPatch, flows: List<AdaptiveFlowPath>,
!!!         ^ error
379                         coarseExitElevationM: Map<Int, Double>, maxConditioningM: Double): AdaptiveRefinementPatch? {
380         val nodes = patch.nodes.associateBy { it.id }
381         val edges = flows.flatMap { flow -> flow.path.zipWithNext() }.distinct()

```

* Error: core/src/main/kotlin/com/dungeonMaster/geography/ConservativeRegionPartitioner.kt:315:9
```
The function validatePhysicalTransfers appears to be too complex based on Cyclomatic Complexity (complexity: 17). The maximum allowed complexity for methods is set to '15'
```
```kotlin
312     }
313 
314     /** Rechecks each transfer against independently reconstructed cell ownership and raster adjacency. */
315     fun validatePhysicalTransfers(ownership: RegionOwnership, transfers: List<PhysicalBoundaryTransfer>): GraphValidation {
!!!         ^ error
316         val issues = mutableListOf<GraphIssue>()
317         transfers.groupBy { it.id }.filterValues { it.size != 1 }.forEach { (id, values) ->
318             issues += GraphIssue("DUPLICATE_PHYSICAL_TRANSFER", id, "occurrences=${values.size}")

```

* Error: core/src/main/kotlin/com/dungeonMaster/geography/ConstrainedRegionalRouter.kt:44:17
```
The function findPath appears to be too complex based on Cyclomatic Complexity (complexity: 18). The maximum allowed complexity for methods is set to '15'
```
```kotlin
41         return ConstrainedRouteSolution(true,down,z,paths,maxRaise,0,null)
42     }
43 
44     private fun findPath(w:Int,h:Int,z:DoubleArray,start:Int,target:Int):IntArray? {
!!                 ^ error
45         val dist=DoubleArray(z.size){Double.POSITIVE_INFINITY}; val prev=IntArray(z.size){-1}; val closed=BooleanArray(z.size)
46         val q=PriorityQueue<Node>(); dist[start]=0.0; q+=Node(start,heuristic(w,start,target))
47         while(q.isNotEmpty()) {

```

* Error: core/src/main/kotlin/com/dungeonMaster/geography/GlobalHydrologyGraph.kt:133:9
```
The function from appears to be too complex based on Cyclomatic Complexity (complexity: 63). The maximum allowed complexity for methods is set to '15'
```
```kotlin
130         }
131     }
132 
133     fun from(world: GeneratedWorld): GlobalHydrologyGraph {
!!!         ^ error
134         val h = world.hydrology; val size = world.size; val seed = world.seed.value
135         val terminalMemo = IntArray(size * size) { Int.MIN_VALUE }
136         fun terminal(start: Int): Int {

```

* Error: core/src/main/kotlin/com/dungeonMaster/geography/HierarchyPhase3A.kt:73:18
```
The function contract appears to be too complex based on Cyclomatic Complexity (complexity: 41). The maximum allowed complexity for methods is set to '15'
```
```kotlin
70     }
71 
72     /** Extract a stable contract from the authoritative L0 graph; identifiers are coordinate/seed based. */
73     internal fun contract(world: GeneratedWorld, bounds: RegionBounds): RegionHydrologyContract {
!!                  ^ error
74         require(bounds.minX + bounds.width <= WORLD_M && bounds.minY + bounds.height <= WORLD_M)
75         val h = world.hydrology; val n = world.size; val dx = WORLD_M / (n - 1)
76         fun inside(i: Int): Boolean { val x = (i % n) * dx; val y = (i / n) * dx

```

* Error: core/src/main/kotlin/com/dungeonMaster/geography/HierarchyPhase3A.kt:173:18
```
The function refine appears to be too complex based on Cyclomatic Complexity (complexity: 33). The maximum allowed complexity for methods is set to '15'
```
```kotlin
170 
171     /** Bilinear parent interpolation plus globally anchored deterministic detail. Detail wavelengths
172      * and peak amplitudes are 2 km / 12 m and 1 km / 4 m. L1 uses cell-centre samples. */
173     internal fun refine(world: GeneratedWorld, bounds: RegionBounds, cellSizeM: Int): RegionalHydrologyResult {
!!!                  ^ error
174         require(cellSizeM == 250 || cellSizeM == 125)
175         val c = contract(world,bounds); val w=floor(bounds.width/cellSizeM).toInt(); val h=floor(bounds.height/cellSizeM).toInt()
176         require(w > 1 && h > 1)

```

* Error: core/src/main/kotlin/com/dungeonMaster/geography/RegionalLakeFootprint.kt:38:9
```
The function refine appears to be too complex based on Cyclomatic Complexity (complexity: 28). The maximum allowed complexity for methods is set to '15'
```
```kotlin
35 
36 /** Deterministic conservative mapping of parent flooded fractions onto the fixed regional L1 grid. */
37 object RegionalLakeFootprintRefiner {
38     fun refine(
!!         ^ error
39         parentFractions: List<AuthoritativeLakeParentFraction>,
40         bounds: OwnedRegionBounds,
41         width: Int,

```

* Error: core/src/main/kotlin/com/dungeonMaster/geography/RegionalLakeGraph.kt:87:9
```
The function validate appears to be too complex based on Cyclomatic Complexity (complexity: 33). The maximum allowed complexity for methods is set to '15'
```
```kotlin
84 
85 /** Graph checks for the stitched graph after standing-water interiors collapse to logical lake nodes. */
86 object RegionalLakeGraphValidator {
87     fun validate(
!!         ^ error
88         graph: RegionalLakeGraph,
89         authoritativeOutletByLake: Map<String, String?> = emptyMap(),
90         authoritativeLakeByInflowSource: Map<String, String> = emptyMap()

```

* Error: core/src/main/kotlin/com/dungeonMaster/geography/RegionalLakeShoreline.kt:103:9
```
The function measureConnectedFlood appears to be too complex based on Cyclomatic Complexity (complexity: 23). The maximum allowed complexity for methods is set to '15'
```
```kotlin
100 
101 /** Measures terrain below a lake surface as a connected physical footprint, independent of fractional allocation. */
102 object RegionalLakeTerrainFloodMeasurer {
103     fun measureConnectedFlood(
!!!         ^ error
104         terrainElevationM: DoubleArray,
105         seedCells: Set<Int>,
106         width: Int,

```

* Error: core/src/main/kotlin/com/dungeonMaster/geography/RegionalLakeShoreline.kt:172:9
```
The function selectDeepInterior appears to be too complex based on Cyclomatic Complexity (complexity: 36). The maximum allowed complexity for methods is set to '15'
```
```kotlin
169 
170 /** Deterministically chooses the required wet area in the interior of each authoritative support. */
171 object RegionalLakeWetSubcellSelector {
172     fun selectDeepInterior(
!!!         ^ error
173         terrainElevationM: DoubleArray,
174         width: Int,
175         height: Int,

```

* Error: core/src/main/kotlin/com/dungeonMaster/geography/RegionalLakeShoreline.kt:308:9
```
The function validate appears to be too complex based on Cyclomatic Complexity (complexity: 66). The maximum allowed complexity for methods is set to '15'
```
```kotlin
305 
306 /** Checks authoritative lake identity, surface and wet-cell continuity at a shared regional edge. */
307 object RegionalLakeBoundaryValidator {
308     fun validate(
!!!         ^ error
309         firstBounds: OwnedRegionBounds,
310         firstGeometry: RegionalLakeShorelineGeometry,
311         secondBounds: OwnedRegionBounds,

```

* Error: core/src/main/kotlin/com/dungeonMaster/geography/RegionalLakeShoreline.kt:463:9
```
The function rasterize appears to be too complex based on Cyclomatic Complexity (complexity: 58). The maximum allowed complexity for methods is set to '15'
```
```kotlin
460         return terrainByWetSubcell.toSortedMap().mapValues { (_, terrain) -> minOf(terrain, bedCeiling) }
461     }
462 
463     fun rasterize(
!!!         ^ error
464         lakeId: String,
465         surfaceElevationM: Double,
466         wetCells: Set<Int>,

```

* Error: core/src/main/kotlin/com/dungeonMaster/geography/RegionalTerrainGenerator.kt:147:18
```
The function generate appears to be too complex based on Cyclomatic Complexity (complexity: 37). The maximum allowed complexity for methods is set to '15'
```
```kotlin
144     private const val WORLD_EXTENT_M = 350_000.0
145 
146     /** Parent endpoint cells are assigned once by canonical ownership; each source then lands on one child cell. */
147     internal fun generate(
!!!                  ^ error
148         world: GeneratedWorld,
149         bounds: OwnedRegionBounds,
150         regionSizeM: Double,

```

* Error: core/src/main/kotlin/com/dungeonMaster/geography/regionalstage/ConflictAwareRegionalRouter.kt:17:9
```
The function findPath appears to be too complex based on Cyclomatic Complexity (complexity: 44). The maximum allowed complexity for methods is set to '15'
```
```kotlin
14         override fun compareTo(other: Candidate): Int = compareValuesBy(this, other, Candidate::estimate, Candidate::cell)
15     }
16 
17     fun findPath(
!!         ^ error
18         start: Int, end: Int, width: Int, height: Int,
19         allowed: BooleanArray, elevationM: DoubleArray,
20         existingDownstream: Map<Int, Int> = emptyMap(),

```

* Error: core/src/main/kotlin/com/dungeonMaster/geography/regionalstage/ConflictAwareRegionalRouter.kt:77:9
```
The function findRoutes appears to be too complex based on Cyclomatic Complexity (complexity: 24). The maximum allowed complexity for methods is set to '15'
```
```kotlin
74     }
75 
76     /** Routes a deterministic set of corridors and retries once per blocked predecessor, within a strict bound. */
77     fun findRoutes(requests: List<RouteRequest>, width: Int, height: Int, elevationM: DoubleArray,
!!         ^ error
78                    fixedDownstream: Map<Int, Int> = emptyMap(), maxReroutes: Int = 4,
79                    conditioningReferenceM: DoubleArray? = null): RouteSet {
80         require(requests.map { it.id }.distinct().size == requests.size)

```

* Error: core/src/main/kotlin/com/dungeonMaster/terrainresearch/IndependentLakeWaterBalance.kt:44:9
```
The function reconstruct appears to be too complex based on Cyclomatic Complexity (complexity: 28). The maximum allowed complexity for methods is set to '15'
```
```kotlin
41 
42 /** Reconstructs actual logical outflow from independent inputs; never seeds it with expected graph flow. */
43 object IndependentLakeWaterBalanceReconstructor {
44     fun reconstruct(evidence: IndependentLakeWaterBalanceEvidence, toleranceM3PerYear: Double = 1.0): IndependentLakeWaterBalanceResult {
!!         ^ error
45         val volumes = listOf(
46             evidence.expectedInflowM3PerYear, evidence.measuredLocalTerrestrialInflowM3PerYear,
47             evidence.measuredPhysicalPortInflowM3PerYear, evidence.expectedUpstreamLakeInflowM3PerYear,

```

* Error: core/src/main/kotlin/com/dungeonMaster/terrainresearch/Phase2FSpatial.kt:130:9
```
The function shortestPath appears to be too complex based on Cyclomatic Complexity (complexity: 16). The maximum allowed complexity for methods is set to '15'
```
```kotlin
127     }
128 
129     /** Dijkstra on caller-supplied physical edge costs; null means unreachable. */
130     fun shortestPath(costs: Array<DoubleArray>, start: Int, goal: Int): Double? {
!!!         ^ error
131         require(costs.isNotEmpty() && start in costs.indices && goal in costs.indices && costs.all { it.size == costs.size })
132         val d = DoubleArray(costs.size) { Double.POSITIVE_INFINITY }; val done = BooleanArray(costs.size); d[start] = 0.0
133         repeat(costs.size) {

```

* Error: core/src/main/kotlin/com/dungeonMaster/terrainresearch/Phase2FSpatial.kt:145:9
```
The function traverse appears to be too complex based on Cyclomatic Complexity (complexity: 33). The maximum allowed complexity for methods is set to '15'
```
```kotlin
142 
143     /** Dijkstra over an 8-neighbour physical raster. Oceans/lakes are barriers; rivers are
144      * traversable with an explicit crossing penalty. The returned path uses row-major cell IDs. */
145     fun traverse(width:Int,height:Int,cellSizeMeters:Double,elevationMeters:DoubleArray,land:BooleanArray,river:BooleanArray,biome:IntArray,
!!!         ^ error
146                  start:Int,goal:Int,profile:MovementProfile):RouteResult {
147         val n=width*height;require(width>0&&height>0&&cellSizeMeters>0&&elevationMeters.size==n&&land.size==n&&river.size==n&&biome.size==n)
148         require(start in 0 until n&&goal in 0 until n)

```

* Error: core/src/main/kotlin/com/dungeonMaster/terrainresearch/RegionalRiverMetrics.kt:26:9
```
The function resolve appears to be too complex based on Cyclomatic Complexity (complexity: 33). The maximum allowed complexity for methods is set to '15'
```
```kotlin
23 )
24 
25 object RegionalRiverMetricsResolver {
26     fun resolve(
!!         ^ error
27         width: Int,
28         height: Int,
29         cellSizeM: Double,

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/HierarchyPhase3A.kt:26:20
```
The function main appears to be too complex based on Cyclomatic Complexity (complexity: 19). The maximum allowed complexity for methods is set to '15'
```
```kotlin
23         "local-tributary", "cross-boundary-lake", "spillway", "endorheic-basin", "flat-with-outlet",
24         "competing-drainage", "river-free", "impossible-constraint", "reverse-order")
25 
26     @JvmStatic fun main(args: Array<String>) {
!!                    ^ error
27         val out=File(args.firstOrNull() ?: "research/build/artifacts/hierarchy-phase-3a")
28         require(!out.exists() || out.listFiles().isNullOrEmpty()) { "Output must be new or empty: $out" }; out.mkdirs()
29         val seeds=listOf(24301L,871107L,285101L,31693L,229668L)

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/Phase3A4bRuntimeBenchmark.kt:104:9
```
The function main appears to be too complex based on Cyclomatic Complexity (complexity: 50). The maximum allowed complexity for methods is set to '15'
```
```kotlin
101     private val gcEvents = Collections.synchronizedList(mutableListOf<GcEvent>())
102 
103     @JvmStatic
104     fun main(args: Array<String>) {
!!!         ^ error
105         val output = File(args.firstOrNull() ?: "research/build/artifacts/phase3a4b-runtime")
106         val sampleCount = args.getOrNull(1)?.toIntOrNull() ?: DEFAULT_SAMPLES
107         require(sampleCount in 1..MAX_SAMPLES) { "Sample count must be between 1 and $MAX_SAMPLES" }

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainFlowPerformanceResearch.kt:31:20
```
The function main appears to be too complex based on Cyclomatic Complexity (complexity: 28). The maximum allowed complexity for methods is set to '15'
```
```kotlin
28     private data class Sample(val seed: Long, val terrain: String, val routing: String, val repeat: Int,
29         val stages: Map<String, Double>, val heapMb: Double, val allocated: Long?)
30 
31     @JvmStatic fun main(args: Array<String>) {
!!                    ^ error
32         val options = args.mapNotNull { it.removePrefix("--").takeIf { x -> '=' in x } }.associate { it.substringBefore('=') to it.substringAfter('=') }
33         val root = generateSequence(File(System.getProperty("user.dir")).canonicalFile) { it.parentFile }
34             .firstOrNull { File(it, "settings.gradle").isFile && File(it, "core/src/main/kotlin").isDirectory } ?: error("Repository root not found")

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainFlowPerformanceResearch.kt:109:17
```
The function flatRank appears to be too complex based on Cyclomatic Complexity (complexity: 30). The maximum allowed complexity for methods is set to '15'
```
```kotlin
106     private fun allocatedBytes(bean: com.sun.management.ThreadMXBean?, enabled: Boolean): Long? = if (enabled && bean != null) bean.getThreadAllocatedBytes(Thread.currentThread().id) else null
107     private fun diffBytes(a: Long?, b: Long?) = if (a != null && b != null) b - a else null
108     private fun fmt(v: Double) = String.format(Locale.ROOT, "%.9g", v)
109     private fun flatRank(height: FloatArray, land: BooleanArray): IntArray {
!!!                 ^ error
110         val size = N; val rank = IntArray(height.size) { -1 }; val seen = BooleanArray(height.size)
111         val dx = intArrayOf(-1, 0, 1, -1, 1, -1, 0, 1); val dy = intArrayOf(-1, -1, -1, 0, 0, 1, 1, 1)
112         val queue = IntArray(height.size)

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainFlowResearch.kt:40:20
```
The function main appears to be too complex based on Cyclomatic Complexity (complexity: 30). The maximum allowed complexity for methods is set to '15'
```
```kotlin
37         "SIMPLEX_PRODUCTION_CALIBRATED" to TerrainNoiseConfig.SIMPLEX_PRODUCTION_CALIBRATED
38     )
39 
40     @JvmStatic fun main(args: Array<String>) {
!!                    ^ error
41         val options = args.mapNotNull { it.removePrefix("--").takeIf { arg -> '=' in arg } }
42             .associate { it.substringBefore('=') to it.substringAfter('=') }
43         val full = options["full"]?.toBooleanStrictOrNull() ?: false

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainFlowResearch.kt:239:17
```
The function emitConfig appears to be too complex based on Cyclomatic Complexity (complexity: 18). The maximum allowed complexity for methods is set to '15'
```
```kotlin
236         return if (da == 0.0 || db == 0.0) Double.NaN else numerator / kotlin.math.sqrt(da * db)
237     }
238 
239     private fun emitConfig(seed: Long, terrain: String, inputHash: String, routing: String, graph: FractionalFlowGraph, accumulation: DoubleArray,
!!!                 ^ error
240         runoff: DoubleArray, totalMs: Double, directionMs: Double?, accumulationMs: Double?, splitCount: Int, hydroMs: Double?,
241         metrics: BufferedWriter, directions: BufferedWriter, edges: BufferedWriter, accumulations: BufferedWriter, validation: BufferedWriter) {
242         val flows = graph.flows

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainFlowResearch.kt:288:17
```
The function rankFromPhysicalSurface appears to be too complex based on Cyclomatic Complexity (complexity: 30). The maximum allowed complexity for methods is set to '15'
```
```kotlin
285         }
286     })
287 
288     private fun rankFromPhysicalSurface(height: FloatArray, land: BooleanArray): IntArray {
!!!                 ^ error
289         // Multi-source BFS ranks only exact physical-height flats toward lower terrain, coast, or map boundary.
290         val size = kotlin.math.sqrt(height.size.toDouble()).toInt()
291         val rank = IntArray(height.size) { -1 }

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainFlowResearch.kt:374:17
```
The function renderDiagnostics appears to be too complex based on Cyclomatic Complexity (complexity: 47). The maximum allowed complexity for methods is set to '15'
```
```kotlin
371         f.landMask.forEach { row -> row.forEach { md.update((if (it) 1 else 0).toByte()) } }
372         return md.digest().joinToString("") { "%02x".format(it) }
373     }
374     private fun renderDiagnostics(out: File, seed: Long, terrain: String, fields: NoiseFields, d8: FractionalFlowGraph, dinf: FractionalFlowGraph,
!!!                 ^ error
375         d8Accum: DoubleArray, dinfAccum: DoubleArray, referenceDinfAccum: DoubleArray?) {
376         val dir = File(out, "diagnostics/seed-$seed/${if (terrain == "VALUE_PRODUCTION") "terrain-a" else "terrain-e"}")
377         dir.mkdirs()

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainFlowScalingResearch.kt:70:17
```
The function flatRank appears to be too complex based on Cyclomatic Complexity (complexity: 28). The maximum allowed complexity for methods is set to '15'
```
```kotlin
67         println("FLOW_ONLY scaling experiment completed: $out")
68     }
69 
70     private fun flatRank(size: Int, height: FloatArray, land: BooleanArray): IntArray {
!!                 ^ error
71         val rank = IntArray(height.size) { -1 }; val seen = BooleanArray(height.size); val q = IntArray(height.size)
72         val dx = intArrayOf(-1, 0, 1, -1, 1, -1, 0, 1); val dy = intArrayOf(-1, -1, -1, 0, 0, 1, 1, 1)
73         for (start in height.indices) {

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainHierarchyPhase3A1.kt:15:20
```
The function main appears to be too complex based on Cyclomatic Complexity (complexity: 76). The maximum allowed complexity for methods is set to '15'
```
```kotlin
12 
13 /** Executes parent-graph validation and complete ownership/interface partition checks. */
14 object TerrainHierarchyPhase3A1 {
15     @JvmStatic fun main(args: Array<String>) {
!!                    ^ error
16         val out = File(args.firstOrNull() ?: "research/build/artifacts/hierarchy-phase-3a1")
17         out.mkdirs()
18         val seeds = listOf(24301L, 871107L, 285101L, 31693L, 229668L)

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainHierarchyPhase3A1bImplementation.kt:21:20
```
The function main appears to be too complex based on Cyclomatic Complexity (complexity: 91). The maximum allowed complexity for methods is set to '15'
```
```kotlin
18 
19 /** Replays the five approved 175x175 implementation seeds, stopping after a failed primary stress seed. */
20 object TerrainHierarchyPhase3A1bImplementation {
21     @JvmStatic fun main(args: Array<String>) {
!!                    ^ error
22         val out = File(args.firstOrNull() ?: "research/build/artifacts/hierarchy-phase-3a1b-implementation")
23         out.mkdirs()
24         val seeds = listOf(31693L, 229668L, 24301L, 871107L, 285101L)

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainHierarchyPhase3A2.kt:21:20
```
The function main appears to be too complex based on Cyclomatic Complexity (complexity: 189). The maximum allowed complexity for methods is set to '15'
```
```kotlin
18 
19 /** Bounded seed pilot. A global conservative solution is constructed once per seed and reused. */
20 object TerrainHierarchyPhase3A2 {
21     @JvmStatic fun main(args: Array<String>) {
!!                    ^ error
22         val out = File(args.firstOrNull() ?: "research/build/artifacts/hierarchy-phase-3a2")
23         val cellSizeM = args.getOrNull(1)?.toIntOrNull() ?: 250
24         val regionSizeM = args.getOrNull(2)?.toDoubleOrNull() ?: 16_000.0

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainHierarchyPhase3A2.kt:461:17
```
The function render appears to be too complex based on Cyclomatic Complexity (complexity: 37). The maximum allowed complexity for methods is set to '15'
```
```kotlin
458 """)
459     }
460 
461     private fun render(
!!!                 ^ error
462         result: RegionalTerrainResult,
463         directory: File,
464         transfers: List<PhysicalBoundaryTransfer>,

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainHierarchyPhase3A2.kt:605:17
```
The function renderStitched appears to be too complex based on Cyclomatic Complexity (complexity: 27). The maximum allowed complexity for methods is set to '15'
```
```kotlin
602         return image
603     }
604 
605     private fun renderStitched(
!!!                 ^ error
606         left: RegionalTerrainResult,
607         leftNewTributaries: Set<Int>,
608         right: RegionalTerrainResult,

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainHierarchyPhase3A2bReplay.kt:105:20
```
The function main appears to be too complex based on Cyclomatic Complexity (complexity: 533). The maximum allowed complexity for methods is set to '15'
```
```kotlin
102         285101L to "raster:22495:22321", 285101L to "raster:22487:22313"
103     )
104 
105     @JvmStatic fun main(args: Array<String>) {
!!!                    ^ error
106         val out = File(args.firstOrNull() ?: "research/build/artifacts/hierarchy-phase-3a2b-transit")
107         val gzipLargeCsv = java.lang.Boolean.getBoolean("terrain.research.csv.gz")
108         fun streamedCsv(name: String) = File(out, name + if (gzipLargeCsv) ".gz" else "")

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainHierarchyPhase3A2bReplay.kt:1680:17
```
The function stitchLakeShoreline appears to be too complex based on Cyclomatic Complexity (complexity: 19). The maximum allowed complexity for methods is set to '15'
```
```kotlin
1677     )
1678 
1679     /** Unions the canonical world-coordinate fine wet-cell masks before extracting a regional-join contour. */
1680     private fun stitchLakeShoreline(
!!!!                 ^ error
1681         results: List<RegionalTerrainResult>,
1682         lakeId: String,
1683         terrainThreshold: Boolean = false

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainHierarchyPhase3A2bReplay.kt:1733:18
```
The function hashResult appears to be too complex based on Cyclomatic Complexity (complexity: 46). The maximum allowed complexity for methods is set to '15'
```
```kotlin
1730             vertexDegree.values.count { it % 2 != 0 }, fragments.size)
1731     }
1732 
1733     internal fun hashResult(result: RegionalTerrainResult): String {
!!!!                  ^ error
1734         val digest = MessageDigest.getInstance("SHA-256")
1735         fun doubles(values: DoubleArray) = values.forEach { digest.update(java.nio.ByteBuffer.allocate(8).putLong(it.toBits()).array()) }
1736         digest.update("HDR|${result.region}|${result.bounds.minX.toBits()}|${result.bounds.minY.toBits()}|${result.bounds.maxX.toBits()}|${result.bounds.maxY.toBits()}|${result.cellSizeM}|${result.width}|${result.height}|${result.status}|${result.graphIdentity}\n".toByteArray())

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainHierarchyPhase3A2bReplay.kt:1847:18
```
The function hashResultComponents appears to be too complex based on Cyclomatic Complexity (complexity: 56). The maximum allowed complexity for methods is set to '15'
```
```kotlin
1844     }
1845 
1846     /** Canonical subsystem hashes for explaining a full-state mismatch. Floating values use raw IEEE bits. */
1847     internal fun hashResultComponents(
!!!!                  ^ error
1848         result: RegionalTerrainResult,
1849         seed: Long,
1850         hydrologyConfig: HydrologyConfig,

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainHierarchyPhase3A2bReplay.kt:2031:17
```
The function hashContract appears to be too complex based on Cyclomatic Complexity (complexity: 24). The maximum allowed complexity for methods is set to '15'
```
```kotlin
2028         return RegionalStateFingerprint(digest.digest().joinToString("") { "%02x".format(it) }, components)
2029     }
2030 
2031     private fun hashContract(contract: RegionalHydrologyContract, spatialHash: String): String {
!!!!                 ^ error
2032         val payload = buildString {
2033             append("$spatialHash|${contract.region}|${contract.seed}|${contract.generatorVersion}|${contract.authoritativeGraphIdentity}|")
2034             append("${contract.localPhysicalSourceBudgetM3.toBits()}|${contract.localNetRunoffBudgetM3PerYear.toBits()}\n")

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainHierarchyPhase3A2bReplay.kt:2137:17
```
The function writeL1LayerArtifacts appears to be too complex based on Cyclomatic Complexity (complexity: 44). The maximum allowed complexity for methods is set to '15'
```
```kotlin
2134     }
2135 
2136     /** Canonical stitched rasters and per-cell values for later terrain/gameplay consumers. */
2137     private fun writeL1LayerArtifacts(
!!!!                 ^ error
2138         file: File,
2139         results: Map<RegionId, RegionalTerrainResult>,
2140         minRegionX: Int,

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainHierarchyPhase3A4aOriginalStageCReplay.kt:28:20
```
The function main appears to be too complex based on Cyclomatic Complexity (complexity: 46). The maximum allowed complexity for methods is set to '15'
```
```kotlin
25         SeedPair(229668L, RegionId(21, 15), RegionId(20, 15))
26     )
27 
28     @JvmStatic fun main(args: Array<String>) {
!!                    ^ error
29         val out = File(args.firstOrNull() ?: "research/build/artifacts/phase3a4a-original-stagec-20261128")
30         require(!out.exists() || out.isDirectory) { "Output path must be a directory: $out" }
31         out.mkdirs()

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainNoiseResearch.kt:32:20
```
The function main appears to be too complex based on Cyclomatic Complexity (complexity: 88). The maximum allowed complexity for methods is set to '15'
```
```kotlin
29         val lakeAreaM2: Double, val lakeVolumeM3: Double, val uniqueRiverLengthM: Double,
30         val maxLakeConservationError: Double, val maxLakeEquilibriumResidual: Double, val maxCascadeError: Double, val downstreamCycles: Int)
31 
32     @JvmStatic fun main(args: Array<String>) {
!!                    ^ error
33         val o = args.mapNotNull { it.removePrefix("--").takeIf { a -> '=' in a } }.associate { it.substringBefore('=') to it.substringAfter('=') }
34         val id = o["id"] ?: "noise-benchmark-v1"
35         val count = o["count"]?.toInt() ?: 200

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainPhase2FResearch.kt:28:20
```
The function main appears to be too complex based on Cyclomatic Complexity (complexity: 77). The maximum allowed complexity for methods is set to '15'
```
```kotlin
25     private data class LabeledObjects(val ids: List<Int>, val cells: List<Set<Int>>) 
26     private data class RouteGrid(val elevation:DoubleArray,val land:BooleanArray,val river:BooleanArray,val biome:IntArray)
27 
28     @JvmStatic fun main(args: Array<String>) {
!!                    ^ error
29         val opts = args.mapNotNull { it.removePrefix("--").takeIf { s -> s.contains('=') } }.associate { it.substringBefore('=') to it.substringAfter('=') }
30         opts["report-from"]?.let { reportFrom(File(it).canonicalFile); qualifyDecision(File(it).canonicalFile); return }
31         opts["diagnostics-from"]?.let { representativeDiagnostics(File(it).canonicalFile); return }

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainPhase2FResearch.kt:248:17
```
The function writeDiagnostics appears to be too complex based on Cyclomatic Complexity (complexity: 43). The maximum allowed complexity for methods is set to '15'
```
```kotlin
245         }
246         return out
247     }
248     private fun writeDiagnostics(out:File,seed:Long,detail:TerrainDetailMode,a:Int,b:Int,landA:Array<BooleanArray>,landB:Array<BooleanArray>,elevA:DoubleArray,elevB:DoubleArray,biomeA:List<List<Biome>>,biomeB:List<List<Biome>>,lakeA:List<Set<Int>>,lakeB:List<Set<Int>>,catchA:List<Set<Int>>,catchB:List<Set<Int>>,riverA:Array<BooleanArray>,riverB:Array<BooleanArray>,slopeA:DoubleArray,slopeB:DoubleArray,freshA:Array<DoubleArray>,freshB:Array<DoubleArray>){
!!!                 ^ error
249         val dir=File(out,"diagnostics/seed-$seed/${detail.name.lowercase()}/r$a-r$b").apply{mkdirs()}
250         fun image(name:String,pixel:(Int,Int)->Int){val img=BufferedImage(COMMON,COMMON,BufferedImage.TYPE_INT_RGB);for(y in 0 until COMMON)for(x in 0 until COMMON)img.setRGB(x,y,pixel(x,y));ImageIO.write(img,"png",File(dir,"$name.png"))}
251         val palette=intArrayOf(0x17324D,0x3D6C82,0xA6C7B1,0xD6C49A,0x74A95C,0x2F704E,0xD3B44E,0x777D83,0xE8F0F2,0x648A7A,0xA09A69)

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainPhase2FResearch.kt:270:17
```
The function writeRouteMap appears to be too complex based on Cyclomatic Complexity (complexity: 16). The maximum allowed complexity for methods is set to '15'
```
```kotlin
267         cropImage(File(dir,"local-elevation-difference.png"),135,135,80,80){x,y->differenceColor(elevB[(y+135)*COMMON+x+135]-elevA[(y+135)*COMMON+x+135],50.0)}
268         cropImage(File(dir,"local-rivers-overlay.png"),135,135,80,80){x,y->val xx=x+135;val yy=y+135;when{riverA[yy][xx]&&riverB[yy][xx]->Color.WHITE.rgb;riverA[yy][xx]->Color.RED.rgb;riverB[yy][xx]->Color.CYAN.rgb;else->Color(18,30,44).rgb}}
269     }
270     private fun writeRouteMap(out:File,seed:Long,detail:TerrainDetailMode,a:Int,b:Int,pathA:List<Int>,pathB:List<Int>,riverA:BooleanArray,riverB:BooleanArray){
!!!                 ^ error
271         val dir=File(out,"diagnostics/seed-$seed/${detail.name.lowercase()}/r$a-r$b").apply{mkdirs()};val img=BufferedImage(COMMON,COMMON,BufferedImage.TYPE_INT_RGB);val crossings=BufferedImage(COMMON,COMMON,BufferedImage.TYPE_INT_RGB)
272         for(y in 0 until COMMON)for(x in 0 until COMMON)img.setRGB(x,y,Color(18,30,44).rgb)
273         for(y in 0 until COMMON)for(x in 0 until COMMON)crossings.setRGB(x,y,Color(18,30,44).rgb)

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainPhase2FResearch.kt:331:17
```
The function distanceTransform appears to be too complex based on Cyclomatic Complexity (complexity: 18). The maximum allowed complexity for methods is set to '15'
```
```kotlin
328         return listOf(1_000.0,2_000.0,4_000.0).map { (coverage(a,db,it)+coverage(b,da,it))/2.0 }+listOf(q(.5),q(.95))
329     }
330     /** Two-pass 8-neighbour chamfer distance with physical 1km cell spacing. */
331     private fun distanceTransform(feature:Array<BooleanArray>):Array<DoubleArray> {
!!!                 ^ error
332         val d=Array(COMMON){y->DoubleArray(COMMON){x->if(feature[y][x])0.0 else Double.POSITIVE_INFINITY}};val diag=1000.0*sqrt(2.0)
333         for(y in 0 until COMMON)for(x in 0 until COMMON){var v=d[y][x];if(x>0)v=min(v,d[y][x-1]+1000);if(y>0)v=min(v,d[y-1][x]+1000);if(x>0&&y>0)v=min(v,d[y-1][x-1]+diag);if(x+1<COMMON&&y>0)v=min(v,d[y-1][x+1]+diag);d[y][x]=v}
334         for(y in COMMON-1 downTo 0)for(x in COMMON-1 downTo 0){var v=d[y][x];if(x+1<COMMON)v=min(v,d[y][x+1]+1000);if(y+1<COMMON)v=min(v,d[y+1][x]+1000);if(x+1<COMMON&&y+1<COMMON)v=min(v,d[y+1][x+1]+diag);if(x>0&&y+1<COMMON)v=min(v,d[y+1][x-1]+diag);d[y][x]=v}

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainPhase2FResearch.kt:356:17
```
The function reportFrom appears to be too complex based on Cyclomatic Complexity (complexity: 18). The maximum allowed complexity for methods is set to '15'
```
```kotlin
353     }
354 
355     /** Rebuilds paired seed-level bootstrap intervals from completed spatial rows, without generation. */
356     private fun reportFrom(dir: File) {
!!!                 ^ error
357         val file = File(dir, "terrain-spatial-stability.csv"); require(file.isFile) { "Missing $file" }
358         val lines = file.readLines().filter(String::isNotBlank); require(lines.size > 1) { "No paired measurements in $file" }
359         val header = lines.first().split(',').withIndex().associate { it.value to it.index }

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainPhase2FResearch.kt:379:17
```
The function qualifyDecision appears to be too complex based on Cyclomatic Complexity (complexity: 36). The maximum allowed complexity for methods is set to '15'
```
```kotlin
376         write(dir, "paired-comparisons.csv", "schema_version,detail_mode,comparison,metric,paired_seeds,mean,median,p5,p95,bootstrap_95_ci_low,bootstrap_95_ci_high,predeclared_threshold,seeds_meeting_threshold,seeds_outside_threshold,ci_gate_pass", output)
377         println("Wrote ${output.size} paired bootstrap summaries to ${File(dir,"paired-comparisons.csv")}")
378     }
379     private fun qualifyDecision(dir:File){
!!!                 ^ error
380         val terrain=readCsv(File(dir,"terrain-spatial-stability.csv"));val rows=terrain.first;val ti=terrain.second
381         val base=rows.filter{it[ti.getValue("detail_mode")] == "FIXED_TERRAIN_SPECTRUM"&&it[ti.getValue("resolution_a")] == "R175"&&it[ti.getValue("resolution_b")] == "R350"}
382         if(base.isEmpty())return

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainRegionalPartitionQualification.kt:24:20
```
The function main appears to be too complex based on Cyclomatic Complexity (complexity: 32). The maximum allowed complexity for methods is set to '15'
```
```kotlin
21     private val additionalSeeds = (100001L..100015L).toList()
22     private val regionSizes = listOf(16_000.0, 32_000.0)
23 
24     @JvmStatic fun main(args: Array<String>) {
!!                    ^ error
25         val out = File(args.firstOrNull() ?: "research/build/artifacts/hierarchy-phase-3a1c-kotlin-equivalence")
26         require(!out.exists() || out.listFiles().isNullOrEmpty()) { "Output directory must be missing or empty: $out" }
27         out.mkdirs()

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainResearch.kt:27:9
```
The function main appears to be too complex based on Cyclomatic Complexity (complexity: 39). The maximum allowed complexity for methods is set to '15'
```
```kotlin
24     private val directions = listOf("E", "SE", "S", "SW", "W", "NW", "N", "NE")
25 
26     @JvmStatic
27     fun main(args: Array<String>) {
!!         ^ error
28         val options = args.mapNotNull { arg -> arg.substringAfter("--", "").takeIf { it.contains('=') } }
29             .associate { it.substringBefore('=') to it.substringAfter('=') }
30         options["report-from"]?.let { path ->

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainResearch.kt:406:17
```
The function measure appears to be too complex based on Cyclomatic Complexity (complexity: 24). The maximum allowed complexity for methods is set to '15'
```
```kotlin
403             ).joinToString(",")
404     }
405 
406     private fun measure(seed: Long, f: NoiseFields, h: Hydrology, t: Map<String, Long>, total: Long): Row {
!!!                 ^ error
407         val n = f.size;
408         val heights = ArrayList<Double>();
409         var land = 0;

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainResearch.kt:502:17
```
The function addSinuosityWindows appears to be too complex based on Cyclomatic Complexity (complexity: 19). The maximum allowed complexity for methods is set to '15'
```
```kotlin
499     }
500 
501     private fun strahlerOrders(h: Hydrology) = strahlerOrders(h.downstream, h.riverMask)
502     private fun addSinuosityWindows(
!!!                 ^ error
503         out: MutableList<String>,
504         seed: Long,
505         river: Int,

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainResearch.kt:601:17
```
The function directionRows appears to be too complex based on Cyclomatic Complexity (complexity: 18). The maximum allowed complexity for methods is set to '15'
```
```kotlin
598         return weightedTotal / coveredLength
599     }
600 
601     private fun directionRows(seed: Long, h: Hydrology): List<String> {
!!!                 ^ error
602         val rows = mutableListOf<String>();
603         val cell = DoubleArray(8);
604         val flow = DoubleArray(8)

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainResearch.kt:1267:17
```
The function renderDiagnostics appears to be too complex based on Cyclomatic Complexity (complexity: 22). The maximum allowed complexity for methods is set to '15'
```
```kotlin
1264         }; cells += cell.toString(); return cells
1265     }
1266 
1267     private fun renderDiagnostics(dir: File, f: NoiseFields, h: Hydrology, paired: String, windowRows: List<String>) {
!!!!                 ^ error
1268         dir.mkdirs();
1269         val n = f.size;
1270         val scale = 32;

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainResolutionResearch.kt:30:20
```
The function main appears to be too complex based on Cyclomatic Complexity (complexity: 24). The maximum allowed complexity for methods is set to '15'
```
```kotlin
27 
28     private data class Result(val seed: Long, val size: Int, val detail: TerrainDetailMode, val metrics: Map<String, Double>, val timing: Map<String, Long>)
29 
30     @JvmStatic fun main(args: Array<String>) {
!!                    ^ error
31         val options = args.mapNotNull { it.substringAfter("--", "").takeIf { s -> s.contains('=') } }
32             .associate { it.substringBefore('=') to it.substringAfter('=') }
33         options["report-from"]?.let { path ->

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainResolutionResearch.kt:111:17
```
The function measure appears to be too complex based on Cyclomatic Complexity (complexity: 84). The maximum allowed complexity for methods is set to '15'
```
```kotlin
108         return chosen.distinct()
109     }
110 
111     private fun measure(seed: Long, size: Int, detail: TerrainDetailMode): Result {
!!!                 ^ error
112         val cellMeters = ResolutionResearchMath.cellSizeMeters(WORLD_METERS, size)
113         val minLakeCells = ResolutionResearchMath.minimumLakeAreaCells(3, 2_000.0, cellMeters)
114         val config = HydrologyConfig(cellSizeMeters = cellMeters.toFloat(), elevationRangeMeters = ELEVATION_RANGE_METERS,

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainResolutionResearch.kt:370:17
```
The function writeReport appears to be too complex based on Cyclomatic Complexity (complexity: 42). The maximum allowed complexity for methods is set to '15'
```
```kotlin
367         }
368     }
369 
370     private fun writeReport(file: File, rows: List<Result>, failures: List<String>, seedCount: Int, expected: Int) {
!!!                 ^ error
371         val lines=mutableListOf<String>()
372         val tableFile=File(file.parentFile,"paired-comparisons.csv")
373         val pairedRows=tableFile.readLines().drop(1).filter(String::isNotBlank).map { it.split(',') }

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainResolutionResearch.kt:444:17
```
The function renderComparisonPanels appears to be too complex based on Cyclomatic Complexity (complexity: 22). The maximum allowed complexity for methods is set to '15'
```
```kotlin
441         buffers.forEach { (name,img)->ImageIO.write(img,"png",File(dir,name)) }
442     }
443 
444     private fun renderComparisonPanels(out: File) {
!!!                 ^ error
445         val imageNames = listOf("heightmap.png" to "heightmaps.png", "rivers.png" to "rivers.png", "lakes.png" to "lake-shapes.png", "basins.png" to "watersheds.png")
446         for (mode in listOf("fixed-spectrum","scale-aware")) {
447             val root=File(out,"diagnostics/seed-24301/$mode/comparison").apply { mkdirs() }

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainTopologyAudit.kt:23:20
```
The function main appears to be too complex based on Cyclomatic Complexity (complexity: 121). The maximum allowed complexity for methods is set to '15'
```
```kotlin
20 
21 /** Replays Phase 2D terminal paths and independently audits their D8 downstream graph. */
22 object TerrainTopologyAudit {
23     @JvmStatic fun main(args: Array<String>) {
!!                    ^ error
24         val options = args.mapNotNull { it.substringAfter("--", "").takeIf { s -> s.contains('=') } }
25             .associate { it.substringBefore('=') to it.substringAfter('=') }
26         val source = File(options["source"] ?: "research/build/artifacts/resolution-phase-2d")

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainTopologyAudit.kt:255:17
```
The function drawDiagnosticPanel appears to be too complex based on Cyclomatic Complexity (complexity: 53). The maximum allowed complexity for methods is set to '15'
```
```kotlin
252         ImageIO.write(comparison, "png", File(diagnosticDir, "$key-before-after.png"))
253     }
254 
255     private fun drawDiagnosticPanel(
!!!                 ^ error
256         g: Graphics2D,
257         ox: Int,
258         oy: Int,

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/flow/DInfinityFlowRouter.kt:92:9
```
The function route appears to be too complex based on Cyclomatic Complexity (complexity: 37). The maximum allowed complexity for methods is set to '15'
```
```kotlin
89     )
90 
91     /** Builds at most two receiver edges per cell; sea cells are excluded as sources. */
92     fun route(
!!         ^ error
93         size: Int, normalizedHeight: FloatArray, land: BooleanArray, flatRank: IntArray,
94         cellSizeMeters: Double, elevationRangeMeters: Double
95     ): FractionalFlowGraph {

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/flow/DInfinityFlowRouter.kt:184:9
```
The function accumulate appears to be too complex based on Cyclomatic Complexity (complexity: 22). The maximum allowed complexity for methods is set to '15'
```
```kotlin
181     }
182 
183     /** Routes runoff through the graph using Kahn's algorithm and fails with cycle diagnostics. */
184     fun accumulate(graph: FractionalFlowGraph, localRunoffM3PerYear: DoubleArray): FractionalAccumulation {
!!!         ^ error
185         val n = graph.size * graph.size
186         require(localRunoffM3PerYear.size == n && localRunoffM3PerYear.all { it.isFinite() && it >= 0.0 })
187         val indegree = IntArray(n); val outgoing = graph.byCell

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/flow/DInfinityReferenceRouter.kt:18:9
```
The function route appears to be too complex based on Cyclomatic Complexity (complexity: 29). The maximum allowed complexity for methods is set to '15'
```
```kotlin
15     private data class Dir(val dx: Int, val dy: Int, val angle: Double)
16     private val dirs = listOf(Dir(1,0,0.0),Dir(1,-1,PI/4),Dir(0,-1,PI/2),Dir(-1,-1,3*PI/4),Dir(-1,0,PI),Dir(-1,1,5*PI/4),Dir(0,1,3*PI/2),Dir(1,1,7*PI/4))
17 
18     fun route(size: Int, normalizedHeight: FloatArray, land: BooleanArray, flatRank: IntArray,
!!         ^ error
19         cellSizeMeters: Double, elevationRangeMeters: Double): FractionalFlowGraph {
20         val out=ArrayList<FractionalFlow>(size*size)
21         for(i in 0 until size*size) {

```

### complexity, LargeClass (10)

One class should have one responsibility. Large classes tend to handle many things at once. Split up large classes into smaller classes that are easier to understand.

[Documentation](https://detekt.dev/docs/2.0.0-alpha.3/rules/complexity#largeclass)

* Error: core/src/main/kotlin/com/dungeonMaster/generation/HydrologyResolver.kt:100:17
```
Class HydrologyResolver is too large. Consider splitting it into smaller pieces.
```
```kotlin
97  )
98  
99  /** Priority-Flood drainage, depression inventory, static lake balance and river tracing. */
100 internal object HydrologyResolver {
!!!                 ^ error
101     private data class LakeBuildResult(
102         val lakes: List<Lake>,
103         val transfers: List<CascadeTransfer>,

```

* Error: core/src/main/kotlin/com/dungeonMaster/geography/RegionalTerrainGenerator.kt:143:8
```
Class RegionalTerrainGenerator is too large. Consider splitting it into smaller pieces.
```
```kotlin
140 )
141 
142 /** Builds 250 m L1 terrain and conservative land-water inputs from one authoritative L0 solution. */
143 object RegionalTerrainGenerator {
!!!        ^ error
144     private const val WORLD_EXTENT_M = 350_000.0
145 
146     /** Parent endpoint cells are assigned once by canonical ownership; each source then lands on one child cell. */

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/Phase3A4bRuntimeBenchmark.kt:39:8
```
Class Phase3A4bRuntimeBenchmark is too large. Consider splitting it into smaller pieces.
```
```kotlin
36     if (start >= 0L && end >= 0L) end - start else -1L
37 
38 /** Focused runtime-path benchmark. Research fingerprinting and visualization happen outside timed calls. */
39 object Phase3A4bRuntimeBenchmark {
!!        ^ error
40     private const val REGION_SIZE_M = 16_000.0
41     private const val CELL_SIZE_M = 250
42     private val WARMUPS = System.getProperty("terrain.benchmark.warmups")?.toIntOrNull() ?: 1

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainFlowResearch.kt:29:8
```
Class TerrainFlowResearch is too large. Consider splitting it into smaller pieces.
```
```kotlin
26 import kotlin.math.ln
27 
28 /** Paired, research-only D8/D-infinity flow experiment. Lake statistics are intentionally FLOW_ONLY. */
29 object TerrainFlowResearch {
!!        ^ error
30     private const val SIZE = 175
31     private const val CELL_M = 2_000.0
32     private const val ELEVATION_M = 3_500.0

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainHierarchyPhase3A2.kt:20:8
```
Class TerrainHierarchyPhase3A2 is too large. Consider splitting it into smaller pieces.
```
```kotlin
17 import javax.imageio.ImageIO
18 
19 /** Bounded seed pilot. A global conservative solution is constructed once per seed and reused. */
20 object TerrainHierarchyPhase3A2 {
!!        ^ error
21     @JvmStatic fun main(args: Array<String>) {
22         val out = File(args.firstOrNull() ?: "research/build/artifacts/hierarchy-phase-3a2")
23         val cellSizeM = args.getOrNull(1)?.toIntOrNull() ?: 250

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainHierarchyPhase3A2bReplay.kt:32:8
```
Class TerrainHierarchyPhase3A2bReplay is too large. Consider splitting it into smaller pieces.
```
```kotlin
29 }?.let { edgeId }
30 
31 /** Bounded spatial-transit qualification and conflict replay. */
32 object TerrainHierarchyPhase3A2bReplay {
!!        ^ error
33     private class CsvRowStream(file: File, header: String) : AutoCloseable {
34         private val writer = if (file.name.endsWith(".csv.gz"))
35             OutputStreamWriter(GZIPOutputStream(file.outputStream().buffered()), Charsets.UTF_8).buffered()

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainPhase2FResearch.kt:20:8
```
Class TerrainPhase2FResearch is too large. Consider splitting it into smaller pieces.
```
```kotlin
17 import kotlin.math.*
18 
19 /** Runs the common-coordinate terrain/object comparison using the unchanged production generator. */
20 object TerrainPhase2FResearch {
!!        ^ error
21     private const val EXTENT = 350_000.0
22     private const val COMMON = 350
23     private val sizes = listOf(175, 350, 700)

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainResearch.kt:19:8
```
Class TerrainResearch is too large. Consider splitting it into smaller pieces.
```
```kotlin
16 import kotlin.math.*
17 
18 /** CPU-only reproducible baseline collector. Output schemas are versioned independently of the game. */
19 object TerrainResearch {
!!        ^ error
20     private const val CELL_METERS = 2_000.0
21     private const val SIZE = 175
22     private const val RESULT_SCHEMA = 5

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainResolutionResearch.kt:21:8
```
Class TerrainResolutionResearch is too large. Consider splitting it into smaller pieces.
```
```kotlin
18 import kotlin.math.*
19 
20 /** CPU-only Phase 2D multi-resolution D8 benchmark. Production generation defaults are never changed. */
21 object TerrainResolutionResearch {
!!        ^ error
22     private const val WORLD_METERS = 350_000.0
23     private const val ELEVATION_RANGE_METERS = 3_500f
24     private const val REPORT = "resolution-phase-2d-report.md"

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainTopologyAudit.kt:22:8
```
Class TerrainTopologyAudit is too large. Consider splitting it into smaller pieces.
```
```kotlin
19 import kotlin.math.log10
20 
21 /** Replays Phase 2D terminal paths and independently audits their D8 downstream graph. */
22 object TerrainTopologyAudit {
!!        ^ error
23     @JvmStatic fun main(args: Array<String>) {
24         val options = args.mapNotNull { it.substringAfter("--", "").takeIf { s -> s.contains('=') } }
25             .associate { it.substringBefore('=') to it.substringAfter('=') }

```

### complexity, LongMethod (49)

One method should have one responsibility. Long methods tend to handle many things at once. Prefer smaller methods to make them easier to understand.

[Documentation](https://detekt.dev/docs/2.0.0-alpha.3/rules/complexity#longmethod)

* Error: core/src/main/kotlin/com/dungeonMaster/generation/ConservativeLakeSolver.kt:54:9
```
The function solve is too long (67). The maximum length is 50.
```
```kotlin
51         return cell.cellAreaM2 * perArea
52     }
53 
54     fun solve(input: ConservativeLakeInput): ConservativeLakeSolution {
!!         ^ error
55         validate(input)
56         val events = ArrayList<SweepEvent>(input.cells.size * 2)
57         var balance = input.externalInflowM3PerYear + input.localDryCatchmentInflowM3PerYear

```

* Error: core/src/main/kotlin/com/dungeonMaster/generation/HydrologyResolver.kt:118:9
```
The function resolve is too long (97). The maximum length is 50.
```
```kotlin
115     )
116     private const val FLAT_EPSILON = 0.00001f
117 
118     fun resolve(
!!!         ^ error
119         fields: NoiseFields,
120         config: HydrologyConfig = HydrologyConfig(),
121         timingsNanos: MutableMap<String, Long>? = null

```

* Error: core/src/main/kotlin/com/dungeonMaster/generation/HydrologyResolver.kt:311:17
```
The function buildLakes is too long (83). The maximum length is 50.
```
```kotlin
308         }
309     }
310 
311     private fun buildLakes(
!!!                 ^ error
312         fields: NoiseFields,
313         basinIds: IntArray,
314         basins: List<DepressionBasin>,

```

* Error: core/src/main/kotlin/com/dungeonMaster/generation/NoiseFields.kt:51:13
```
The function generate is too long (80). The maximum length is 50.
```
```kotlin
48         }
49 
50         /** Generates controlled research configurations; calibration is an explicit fixed coefficient. */
51         fun generate(size: Int, seed: WorldSeed, config: TerrainNoiseConfig, climateMode: TerrainClimateMode, calibration: Float = 1f, captureNoiseContribution: Boolean = false, detailMode: TerrainDetailMode = TerrainDetailMode.FIXED_TERRAIN_SPECTRUM): NoiseFields {
!!             ^ error
52             require(calibration.isFinite() && calibration > 0f)
53             val warp = DomainWarping(seed)
54             val random = Random(seed.derive(0xC0171L))

```

* Error: core/src/main/kotlin/com/dungeonMaster/geography/AdaptiveRegionalRefinement.kt:299:9
```
The function routeTypedConnector is too long (61). The maximum length is 50.
```
```kotlin
296 
297     /** Routes a typed transit-only connector on a local 4x overlay. Coarse runoff stays owned and
298      * routed by the base graph; the overlay contains no second copy of that local source budget. */
299     fun routeTypedConnector(
!!!         ^ error
300         crossingId: String, crossingX_M: Double, crossingY_M: Double,
301         bounds: OwnedRegionBounds, width: Int, height: Int, cellSizeM: Int,
302         terminalChildCell: Int, terminalElevationM: Double, volumeM3PerYear: Double,

```

* Error: core/src/main/kotlin/com/dungeonMaster/geography/GlobalHydrologyGraph.kt:133:9
```
The function from is too long (62). The maximum length is 50.
```
```kotlin
130         }
131     }
132 
133     fun from(world: GeneratedWorld): GlobalHydrologyGraph {
!!!         ^ error
134         val h = world.hydrology; val size = world.size; val seed = world.seed.value
135         val terminalMemo = IntArray(size * size) { Int.MIN_VALUE }
136         fun terminal(start: Int): Int {

```

* Error: core/src/main/kotlin/com/dungeonMaster/geography/HierarchyPhase3A.kt:73:18
```
The function contract is too long (51). The maximum length is 50.
```
```kotlin
70     }
71 
72     /** Extract a stable contract from the authoritative L0 graph; identifiers are coordinate/seed based. */
73     internal fun contract(world: GeneratedWorld, bounds: RegionBounds): RegionHydrologyContract {
!!                  ^ error
74         require(bounds.minX + bounds.width <= WORLD_M && bounds.minY + bounds.height <= WORLD_M)
75         val h = world.hydrology; val n = world.size; val dx = WORLD_M / (n - 1)
76         fun inside(i: Int): Boolean { val x = (i % n) * dx; val y = (i / n) * dx

```

* Error: core/src/main/kotlin/com/dungeonMaster/geography/HierarchyPhase3A.kt:173:18
```
The function refine is too long (53). The maximum length is 50.
```
```kotlin
170 
171     /** Bilinear parent interpolation plus globally anchored deterministic detail. Detail wavelengths
172      * and peak amplitudes are 2 km / 12 m and 1 km / 4 m. L1 uses cell-centre samples. */
173     internal fun refine(world: GeneratedWorld, bounds: RegionBounds, cellSizeM: Int): RegionalHydrologyResult {
!!!                  ^ error
174         require(cellSizeM == 250 || cellSizeM == 125)
175         val c = contract(world,bounds); val w=floor(bounds.width/cellSizeM).toInt(); val h=floor(bounds.height/cellSizeM).toInt()
176         require(w > 1 && h > 1)

```

* Error: core/src/main/kotlin/com/dungeonMaster/geography/RegionalLakeFootprint.kt:38:9
```
The function refine is too long (65). The maximum length is 50.
```
```kotlin
35 
36 /** Deterministic conservative mapping of parent flooded fractions onto the fixed regional L1 grid. */
37 object RegionalLakeFootprintRefiner {
38     fun refine(
!!         ^ error
39         parentFractions: List<AuthoritativeLakeParentFraction>,
40         bounds: OwnedRegionBounds,
41         width: Int,

```

* Error: core/src/main/kotlin/com/dungeonMaster/geography/RegionalLakeGraph.kt:87:9
```
The function validate is too long (54). The maximum length is 50.
```
```kotlin
84 
85 /** Graph checks for the stitched graph after standing-water interiors collapse to logical lake nodes. */
86 object RegionalLakeGraphValidator {
87     fun validate(
!!         ^ error
88         graph: RegionalLakeGraph,
89         authoritativeOutletByLake: Map<String, String?> = emptyMap(),
90         authoritativeLakeByInflowSource: Map<String, String> = emptyMap()

```

* Error: core/src/main/kotlin/com/dungeonMaster/geography/RegionalLakeShoreline.kt:103:9
```
The function measureConnectedFlood is too long (57). The maximum length is 50.
```
```kotlin
100 
101 /** Measures terrain below a lake surface as a connected physical footprint, independent of fractional allocation. */
102 object RegionalLakeTerrainFloodMeasurer {
103     fun measureConnectedFlood(
!!!         ^ error
104         terrainElevationM: DoubleArray,
105         seedCells: Set<Int>,
106         width: Int,

```

* Error: core/src/main/kotlin/com/dungeonMaster/geography/RegionalLakeShoreline.kt:172:9
```
The function selectDeepInterior is too long (84). The maximum length is 50.
```
```kotlin
169 
170 /** Deterministically chooses the required wet area in the interior of each authoritative support. */
171 object RegionalLakeWetSubcellSelector {
172     fun selectDeepInterior(
!!!         ^ error
173         terrainElevationM: DoubleArray,
174         width: Int,
175         height: Int,

```

* Error: core/src/main/kotlin/com/dungeonMaster/geography/RegionalLakeShoreline.kt:308:9
```
The function validate is too long (100). The maximum length is 50.
```
```kotlin
305 
306 /** Checks authoritative lake identity, surface and wet-cell continuity at a shared regional edge. */
307 object RegionalLakeBoundaryValidator {
308     fun validate(
!!!         ^ error
309         firstBounds: OwnedRegionBounds,
310         firstGeometry: RegionalLakeShorelineGeometry,
311         secondBounds: OwnedRegionBounds,

```

* Error: core/src/main/kotlin/com/dungeonMaster/geography/RegionalLakeShoreline.kt:463:9
```
The function rasterize is too long (100). The maximum length is 50.
```
```kotlin
460         return terrainByWetSubcell.toSortedMap().mapValues { (_, terrain) -> minOf(terrain, bedCeiling) }
461     }
462 
463     fun rasterize(
!!!         ^ error
464         lakeId: String,
465         surfaceElevationM: Double,
466         wetCells: Set<Int>,

```

* Error: core/src/main/kotlin/com/dungeonMaster/geography/RegionalTerrainGenerator.kt:147:18
```
The function generate is too long (450). The maximum length is 50.
```
```kotlin
144     private const val WORLD_EXTENT_M = 350_000.0
145 
146     /** Parent endpoint cells are assigned once by canonical ownership; each source then lands on one child cell. */
147     internal fun generate(
!!!                  ^ error
148         world: GeneratedWorld,
149         bounds: OwnedRegionBounds,
150         regionSizeM: Double,

```

* Error: core/src/main/kotlin/com/dungeonMaster/geography/RegionalTerrainSnapshot.kt:58:9
```
The function copyResult is too long (76). The maximum length is 50.
```
```kotlin
55     )
56 
57     /** Returns a detached result with copied arrays and nested collections. */
58     fun copyResult(): RegionalTerrainResult = value.copy(
!!         ^ error
59         parentElevationM = value.parentElevationM.copyOf(),
60         originalElevationM = value.originalElevationM.copyOf(),
61         conditionedElevationM = value.conditionedElevationM.copyOf(),

```

* Error: core/src/main/kotlin/com/dungeonMaster/terrainresearch/IndependentLakeWaterBalance.kt:44:9
```
The function reconstruct is too long (73). The maximum length is 50.
```
```kotlin
41 
42 /** Reconstructs actual logical outflow from independent inputs; never seeds it with expected graph flow. */
43 object IndependentLakeWaterBalanceReconstructor {
44     fun reconstruct(evidence: IndependentLakeWaterBalanceEvidence, toleranceM3PerYear: Double = 1.0): IndependentLakeWaterBalanceResult {
!!         ^ error
45         val volumes = listOf(
46             evidence.expectedInflowM3PerYear, evidence.measuredLocalTerrestrialInflowM3PerYear,
47             evidence.measuredPhysicalPortInflowM3PerYear, evidence.expectedUpstreamLakeInflowM3PerYear,

```

* Error: core/src/main/kotlin/com/dungeonMaster/terrainresearch/RegionalRiverMetrics.kt:26:9
```
The function resolve is too long (65). The maximum length is 50.
```
```kotlin
23 )
24 
25 object RegionalRiverMetricsResolver {
26     fun resolve(
!!         ^ error
27         width: Int,
28         height: Int,
29         cellSizeM: Double,

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/HierarchyPhase3A.kt:26:20
```
The function main is too long (103). The maximum length is 50.
```
```kotlin
23         "local-tributary", "cross-boundary-lake", "spillway", "endorheic-basin", "flat-with-outlet",
24         "competing-drainage", "river-free", "impossible-constraint", "reverse-order")
25 
26     @JvmStatic fun main(args: Array<String>) {
!!                    ^ error
27         val out=File(args.firstOrNull() ?: "research/build/artifacts/hierarchy-phase-3a")
28         require(!out.exists() || out.listFiles().isNullOrEmpty()) { "Output must be new or empty: $out" }; out.mkdirs()
29         val seeds=listOf(24301L,871107L,285101L,31693L,229668L)

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/Phase3A4bRuntimeBenchmark.kt:104:9
```
The function main is too long (280). The maximum length is 50.
```
```kotlin
101     private val gcEvents = Collections.synchronizedList(mutableListOf<GcEvent>())
102 
103     @JvmStatic
104     fun main(args: Array<String>) {
!!!         ^ error
105         val output = File(args.firstOrNull() ?: "research/build/artifacts/phase3a4b-runtime")
106         val sampleCount = args.getOrNull(1)?.toIntOrNull() ?: DEFAULT_SAMPLES
107         require(sampleCount in 1..MAX_SAMPLES) { "Sample count must be between 1 and $MAX_SAMPLES" }

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainFlowResearch.kt:40:20
```
The function main is too long (103). The maximum length is 50.
```
```kotlin
37         "SIMPLEX_PRODUCTION_CALIBRATED" to TerrainNoiseConfig.SIMPLEX_PRODUCTION_CALIBRATED
38     )
39 
40     @JvmStatic fun main(args: Array<String>) {
!!                    ^ error
41         val options = args.mapNotNull { it.removePrefix("--").takeIf { arg -> '=' in arg } }
42             .associate { it.substringBefore('=') to it.substringAfter('=') }
43         val full = options["full"]?.toBooleanStrictOrNull() ?: false

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainFlowResearch.kt:374:17
```
The function renderDiagnostics is too long (65). The maximum length is 50.
```
```kotlin
371         f.landMask.forEach { row -> row.forEach { md.update((if (it) 1 else 0).toByte()) } }
372         return md.digest().joinToString("") { "%02x".format(it) }
373     }
374     private fun renderDiagnostics(out: File, seed: Long, terrain: String, fields: NoiseFields, d8: FractionalFlowGraph, dinf: FractionalFlowGraph,
!!!                 ^ error
375         d8Accum: DoubleArray, dinfAccum: DoubleArray, referenceDinfAccum: DoubleArray?) {
376         val dir = File(out, "diagnostics/seed-$seed/${if (terrain == "VALUE_PRODUCTION") "terrain-a" else "terrain-e"}")
377         dir.mkdirs()

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainHierarchyPhase3A1.kt:15:20
```
The function main is too long (169). The maximum length is 50.
```
```kotlin
12 
13 /** Executes parent-graph validation and complete ownership/interface partition checks. */
14 object TerrainHierarchyPhase3A1 {
15     @JvmStatic fun main(args: Array<String>) {
!!                    ^ error
16         val out = File(args.firstOrNull() ?: "research/build/artifacts/hierarchy-phase-3a1")
17         out.mkdirs()
18         val seeds = listOf(24301L, 871107L, 285101L, 31693L, 229668L)

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainHierarchyPhase3A1bImplementation.kt:21:20
```
The function main is too long (207). The maximum length is 50.
```
```kotlin
18 
19 /** Replays the five approved 175x175 implementation seeds, stopping after a failed primary stress seed. */
20 object TerrainHierarchyPhase3A1bImplementation {
21     @JvmStatic fun main(args: Array<String>) {
!!                    ^ error
22         val out = File(args.firstOrNull() ?: "research/build/artifacts/hierarchy-phase-3a1b-implementation")
23         out.mkdirs()
24         val seeds = listOf(31693L, 229668L, 24301L, 871107L, 285101L)

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainHierarchyPhase3A2.kt:21:20
```
The function main is too long (369). The maximum length is 50.
```
```kotlin
18 
19 /** Bounded seed pilot. A global conservative solution is constructed once per seed and reused. */
20 object TerrainHierarchyPhase3A2 {
21     @JvmStatic fun main(args: Array<String>) {
!!                    ^ error
22         val out = File(args.firstOrNull() ?: "research/build/artifacts/hierarchy-phase-3a2")
23         val cellSizeM = args.getOrNull(1)?.toIntOrNull() ?: 250
24         val regionSizeM = args.getOrNull(2)?.toDoubleOrNull() ?: 16_000.0

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainHierarchyPhase3A2.kt:461:17
```
The function render is too long (109). The maximum length is 50.
```
```kotlin
458 """)
459     }
460 
461     private fun render(
!!!                 ^ error
462         result: RegionalTerrainResult,
463         directory: File,
464         transfers: List<PhysicalBoundaryTransfer>,

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainHierarchyPhase3A2bReplay.kt:105:20
```
The function main is too long (1220). The maximum length is 50.
```
```kotlin
102         285101L to "raster:22495:22321", 285101L to "raster:22487:22313"
103     )
104 
105     @JvmStatic fun main(args: Array<String>) {
!!!                    ^ error
106         val out = File(args.firstOrNull() ?: "research/build/artifacts/hierarchy-phase-3a2b-transit")
107         val gzipLargeCsv = java.lang.Boolean.getBoolean("terrain.research.csv.gz")
108         fun streamedCsv(name: String) = File(out, name + if (gzipLargeCsv) ".gz" else "")

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainHierarchyPhase3A2bReplay.kt:483:21
```
The function lakeScope is too long (53). The maximum length is 50.
```
```kotlin
480                     val measuredUpstreamByLake: Map<String, Double>
481                 )
482                 val lakeScopeCache = mutableMapOf<String, LakeScope>()
483                 fun lakeScope(lakeId: String): LakeScope = lakeScopeCache.getOrPut(lakeId) {
!!!                     ^ error
484                     val nodeId = "lake-node:$lakeId"
485                     val sources = graph.sources.filter { source ->
486                         source.annualVolumeM3 > 0.0 && source.nodeId.startsWith("cell:") &&

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainHierarchyPhase3A2bReplay.kt:541:21
```
The function independentlyMeasureLake is too long (73). The maximum length is 50.
```
```kotlin
538                 }
539                 val lakeMeasurementCache = mutableMapOf<String, LakeMeasurement>()
540                 val lakeMeasurementInProgress = linkedSetOf<String>()
541                 fun independentlyMeasureLake(lakeId: String): LakeMeasurement {
!!!                     ^ error
542                     lakeMeasurementCache[lakeId]?.let { return it }
543                     val scope = lakeScope(lakeId)
544                     val nodeId = "lake-node:$lakeId"

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainHierarchyPhase3A2bReplay.kt:1733:18
```
The function hashResult is too long (111). The maximum length is 50.
```
```kotlin
1730             vertexDegree.values.count { it % 2 != 0 }, fragments.size)
1731     }
1732 
1733     internal fun hashResult(result: RegionalTerrainResult): String {
!!!!                  ^ error
1734         val digest = MessageDigest.getInstance("SHA-256")
1735         fun doubles(values: DoubleArray) = values.forEach { digest.update(java.nio.ByteBuffer.allocate(8).putLong(it.toBits()).array()) }
1736         digest.update("HDR|${result.region}|${result.bounds.minX.toBits()}|${result.bounds.minY.toBits()}|${result.bounds.maxX.toBits()}|${result.bounds.maxY.toBits()}|${result.cellSizeM}|${result.width}|${result.height}|${result.status}|${result.graphIdentity}\n".toByteArray())

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainHierarchyPhase3A2bReplay.kt:1847:18
```
The function hashResultComponents is too long (139). The maximum length is 50.
```
```kotlin
1844     }
1845 
1846     /** Canonical subsystem hashes for explaining a full-state mismatch. Floating values use raw IEEE bits. */
1847     internal fun hashResultComponents(
!!!!                  ^ error
1848         result: RegionalTerrainResult,
1849         seed: Long,
1850         hydrologyConfig: HydrologyConfig,

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainHierarchyPhase3A2bReplay.kt:2031:17
```
The function hashContract is too long (51). The maximum length is 50.
```
```kotlin
2028         return RegionalStateFingerprint(digest.digest().joinToString("") { "%02x".format(it) }, components)
2029     }
2030 
2031     private fun hashContract(contract: RegionalHydrologyContract, spatialHash: String): String {
!!!!                 ^ error
2032         val payload = buildString {
2033             append("$spatialHash|${contract.region}|${contract.seed}|${contract.generatorVersion}|${contract.authoritativeGraphIdentity}|")
2034             append("${contract.localPhysicalSourceBudgetM3.toBits()}|${contract.localNetRunoffBudgetM3PerYear.toBits()}\n")

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainHierarchyPhase3A2bReplay.kt:2137:17
```
The function writeL1LayerArtifacts is too long (170). The maximum length is 50.
```
```kotlin
2134     }
2135 
2136     /** Canonical stitched rasters and per-cell values for later terrain/gameplay consumers. */
2137     private fun writeL1LayerArtifacts(
!!!!                 ^ error
2138         file: File,
2139         results: Map<RegionId, RegionalTerrainResult>,
2140         minRegionX: Int,

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainHierarchyPhase3A4aOriginalStageCReplay.kt:28:20
```
The function main is too long (109). The maximum length is 50.
```
```kotlin
25         SeedPair(229668L, RegionId(21, 15), RegionId(20, 15))
26     )
27 
28     @JvmStatic fun main(args: Array<String>) {
!!                    ^ error
29         val out = File(args.firstOrNull() ?: "research/build/artifacts/phase3a4a-original-stagec-20261128")
30         require(!out.exists() || out.isDirectory) { "Output path must be a directory: $out" }
31         out.mkdirs()

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainNoiseResearch.kt:32:20
```
The function main is too long (168). The maximum length is 50.
```
```kotlin
29         val lakeAreaM2: Double, val lakeVolumeM3: Double, val uniqueRiverLengthM: Double,
30         val maxLakeConservationError: Double, val maxLakeEquilibriumResidual: Double, val maxCascadeError: Double, val downstreamCycles: Int)
31 
32     @JvmStatic fun main(args: Array<String>) {
!!                    ^ error
33         val o = args.mapNotNull { it.removePrefix("--").takeIf { a -> '=' in a } }.associate { it.substringBefore('=') to it.substringAfter('=') }
34         val id = o["id"] ?: "noise-benchmark-v1"
35         val count = o["count"]?.toInt() ?: 200

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainPhase2FResearch.kt:28:20
```
The function main is too long (175). The maximum length is 50.
```
```kotlin
25     private data class LabeledObjects(val ids: List<Int>, val cells: List<Set<Int>>) 
26     private data class RouteGrid(val elevation:DoubleArray,val land:BooleanArray,val river:BooleanArray,val biome:IntArray)
27 
28     @JvmStatic fun main(args: Array<String>) {
!!                    ^ error
29         val opts = args.mapNotNull { it.removePrefix("--").takeIf { s -> s.contains('=') } }.associate { it.substringBefore('=') to it.substringAfter('=') }
30         opts["report-from"]?.let { reportFrom(File(it).canonicalFile); qualifyDecision(File(it).canonicalFile); return }
31         opts["diagnostics-from"]?.let { representativeDiagnostics(File(it).canonicalFile); return }

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainRegionalPartitionQualification.kt:24:20
```
The function main is too long (132). The maximum length is 50.
```
```kotlin
21     private val additionalSeeds = (100001L..100015L).toList()
22     private val regionSizes = listOf(16_000.0, 32_000.0)
23 
24     @JvmStatic fun main(args: Array<String>) {
!!                    ^ error
25         val out = File(args.firstOrNull() ?: "research/build/artifacts/hierarchy-phase-3a1c-kotlin-equivalence")
26         require(!out.exists() || out.listFiles().isNullOrEmpty()) { "Output directory must be missing or empty: $out" }
27         out.mkdirs()

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainResearch.kt:27:9
```
The function main is too long (333). The maximum length is 50.
```
```kotlin
24     private val directions = listOf("E", "SE", "S", "SW", "W", "NW", "N", "NE")
25 
26     @JvmStatic
27     fun main(args: Array<String>) {
!!         ^ error
28         val options = args.mapNotNull { arg -> arg.substringAfter("--", "").takeIf { it.contains('=') } }
29             .associate { it.substringBefore('=') to it.substringAfter('=') }
30         options["report-from"]?.let { path ->

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainResearch.kt:406:17
```
The function measure is too long (64). The maximum length is 50.
```
```kotlin
403             ).joinToString(",")
404     }
405 
406     private fun measure(seed: Long, f: NoiseFields, h: Hydrology, t: Map<String, Long>, total: Long): Row {
!!!                 ^ error
407         val n = f.size;
408         val heights = ArrayList<Double>();
409         var land = 0;

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainResearch.kt:601:17
```
The function directionRows is too long (52). The maximum length is 50.
```
```kotlin
598         return weightedTotal / coveredLength
599     }
600 
601     private fun directionRows(seed: Long, h: Hydrology): List<String> {
!!!                 ^ error
602         val rows = mutableListOf<String>();
603         val cell = DoubleArray(8);
604         val flow = DoubleArray(8)

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainResearch.kt:739:17
```
The function benchmark is too long (62). The maximum length is 50.
```
```kotlin
736         return listOf(line("height", "normalized", heights), line("slope", "m_per_m", slopes.sorted()))
737     }
738 
739     private fun benchmark(seed: Long): List<String> {
!!!                 ^ error
740         val stages = listOf(
741             "noise",
742             "priorityFlood",

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainResearch.kt:802:17
```
The function pairedRiverMetrics is too long (54). The maximum length is 50.
```
```kotlin
799         }; return out
800     }
801 
802     private fun pairedRiverMetrics(seed: Long, h: Hydrology, f: NoiseFields): String {
!!!                 ^ error
803         data class Summary(
804             var length: Double = 0.0,
805             var c: Double = 0.0,

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainResearch.kt:1042:17
```
The function report is too long (198). The maximum length is 50.
```
```kotlin
1039         )
1040     }
1041 
1042     private fun report(id: String, hash: String, seeds: List<Long>, out: File): String {
!!!!                 ^ error
1043         val generatorHash = Regex("\\\"generatorConfigHash\\\":\\\"([^\\\"]+)\\\"")
1044             .find(File(out, "manifest.json").readText())?.groupValues?.get(1) ?: "unavailable"
1045         fun data(name: String) = File(out, name).readLines().drop(1).filter { it.isNotBlank() }.map { parseCsv(it) }

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainResearch.kt:1267:17
```
The function renderDiagnostics is too long (107). The maximum length is 50.
```
```kotlin
1264         }; cells += cell.toString(); return cells
1265     }
1266 
1267     private fun renderDiagnostics(dir: File, f: NoiseFields, h: Hydrology, paired: String, windowRows: List<String>) {
!!!!                 ^ error
1268         dir.mkdirs();
1269         val n = f.size;
1270         val scale = 32;

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainResolutionResearch.kt:30:20
```
The function main is too long (72). The maximum length is 50.
```
```kotlin
27 
28     private data class Result(val seed: Long, val size: Int, val detail: TerrainDetailMode, val metrics: Map<String, Double>, val timing: Map<String, Long>)
29 
30     @JvmStatic fun main(args: Array<String>) {
!!                    ^ error
31         val options = args.mapNotNull { it.substringAfter("--", "").takeIf { s -> s.contains('=') } }
32             .associate { it.substringBefore('=') to it.substringAfter('=') }
33         options["report-from"]?.let { path ->

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainResolutionResearch.kt:111:17
```
The function measure is too long (191). The maximum length is 50.
```
```kotlin
108         return chosen.distinct()
109     }
110 
111     private fun measure(seed: Long, size: Int, detail: TerrainDetailMode): Result {
!!!                 ^ error
112         val cellMeters = ResolutionResearchMath.cellSizeMeters(WORLD_METERS, size)
113         val minLakeCells = ResolutionResearchMath.minimumLakeAreaCells(3, 2_000.0, cellMeters)
114         val config = HydrologyConfig(cellSizeMeters = cellMeters.toFloat(), elevationRangeMeters = ELEVATION_RANGE_METERS,

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainTopologyAudit.kt:23:20
```
The function main is too long (189). The maximum length is 50.
```
```kotlin
20 
21 /** Replays Phase 2D terminal paths and independently audits their D8 downstream graph. */
22 object TerrainTopologyAudit {
23     @JvmStatic fun main(args: Array<String>) {
!!                    ^ error
24         val options = args.mapNotNull { it.substringAfter("--", "").takeIf { s -> s.contains('=') } }
25             .associate { it.substringBefore('=') to it.substringAfter('=') }
26         val source = File(options["source"] ?: "research/build/artifacts/resolution-phase-2d")

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainTopologyAudit.kt:255:17
```
The function drawDiagnosticPanel is too long (59). The maximum length is 50.
```
```kotlin
252         ImageIO.write(comparison, "png", File(diagnosticDir, "$key-before-after.png"))
253     }
254 
255     private fun drawDiagnosticPanel(
!!!                 ^ error
256         g: Graphics2D,
257         ox: Int,
258         oy: Int,

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/flow/DInfinityFlowRouter.kt:92:9
```
The function route is too long (81). The maximum length is 50.
```
```kotlin
89     )
90 
91     /** Builds at most two receiver edges per cell; sea cells are excluded as sources. */
92     fun route(
!!         ^ error
93         size: Int, normalizedHeight: FloatArray, land: BooleanArray, flatRank: IntArray,
94         cellSizeMeters: Double, elevationRangeMeters: Double
95     ): FractionalFlowGraph {

```

### complexity, NestedBlockDepth (20)

Excessive nesting leads to hidden complexity. Prefer extracting code to make it easier to understand.

[Documentation](https://detekt.dev/docs/2.0.0-alpha.3/rules/complexity#nestedblockdepth)

* Error: core/src/main/kotlin/com/dungeonMaster/generation/BiomeResolver.kt:20:9
```
Function resolve is nested too deeply.
```
```kotlin
17         else -> Biome.PLAINS
18     }
19 
20     fun resolve(fields: NoiseFields, hydrology: Hydrology? = null): Array<Array<Biome>> {
!!         ^ error
21         val size = fields.size
22         val result = Array(size) { y -> Array(size) { x ->
23             when {

```

* Error: core/src/main/kotlin/com/dungeonMaster/generation/HydrologyResolver.kt:230:17
```
Function labelDepressions is nested too deeply.
```
```kotlin
227             riverMask, riverThreshold, riverPaths, size, config.cellSizeMeters, config.elevationRangeMeters)
228     }
229 
230     private fun labelDepressions(fields: NoiseFields, filled: FloatArray, config: HydrologyConfig): IntArray {
!!!                 ^ error
231         val size = fields.size
232         val ids = IntArray(size * size) { -1 }
233         val visited = BooleanArray(size * size)

```

* Error: core/src/main/kotlin/com/dungeonMaster/generation/HydrologyResolver.kt:436:17
```
Function traceRiverNetwork is nested too deeply.
```
```kotlin
433         return -1
434     }
435 
436     private fun traceRiverNetwork(
!!!                 ^ error
437         fields: NoiseFields,
438         downstream: IntArray,
439         accumulation: FloatArray,

```

* Error: core/src/main/kotlin/com/dungeonMaster/terrainresearch/Phase2FSpatial.kt:69:9
```
Function components is nested too deeply.
```
```kotlin
66     }
67 
68     /** Four-neighbour land components, sorted largest first; singleton islands are retained. */
69     fun components(mask: Array<BooleanArray>): Components {
!!         ^ error
70         require(mask.isNotEmpty() && mask.all { it.size == mask[0].size })
71         val h = mask.size; val w = mask[0].size; val seen = Array(h) { BooleanArray(w) }; val sizes = mutableListOf<Int>()
72         val q = IntArray(w * h); val dx = intArrayOf(1, -1, 0, 0); val dy = intArrayOf(0, 0, 1, -1)

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainFlowResearch.kt:40:20
```
Function main is nested too deeply.
```
```kotlin
37         "SIMPLEX_PRODUCTION_CALIBRATED" to TerrainNoiseConfig.SIMPLEX_PRODUCTION_CALIBRATED
38     )
39 
40     @JvmStatic fun main(args: Array<String>) {
!!                    ^ error
41         val options = args.mapNotNull { it.removePrefix("--").takeIf { arg -> '=' in arg } }
42             .associate { it.substringBefore('=') to it.substringAfter('=') }
43         val full = options["full"]?.toBooleanStrictOrNull() ?: false

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainHierarchyPhase3A1.kt:15:20
```
Function main is nested too deeply.
```
```kotlin
12 
13 /** Executes parent-graph validation and complete ownership/interface partition checks. */
14 object TerrainHierarchyPhase3A1 {
15     @JvmStatic fun main(args: Array<String>) {
!!                    ^ error
16         val out = File(args.firstOrNull() ?: "research/build/artifacts/hierarchy-phase-3a1")
17         out.mkdirs()
18         val seeds = listOf(24301L, 871107L, 285101L, 31693L, 229668L)

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainHierarchyPhase3A2.kt:21:20
```
Function main is nested too deeply.
```
```kotlin
18 
19 /** Bounded seed pilot. A global conservative solution is constructed once per seed and reused. */
20 object TerrainHierarchyPhase3A2 {
21     @JvmStatic fun main(args: Array<String>) {
!!                    ^ error
22         val out = File(args.firstOrNull() ?: "research/build/artifacts/hierarchy-phase-3a2")
23         val cellSizeM = args.getOrNull(1)?.toIntOrNull() ?: 250
24         val regionSizeM = args.getOrNull(2)?.toDoubleOrNull() ?: 16_000.0

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainHierarchyPhase3A2bReplay.kt:105:20
```
Function main is nested too deeply.
```
```kotlin
102         285101L to "raster:22495:22321", 285101L to "raster:22487:22313"
103     )
104 
105     @JvmStatic fun main(args: Array<String>) {
!!!                    ^ error
106         val out = File(args.firstOrNull() ?: "research/build/artifacts/hierarchy-phase-3a2b-transit")
107         val gzipLargeCsv = java.lang.Boolean.getBoolean("terrain.research.csv.gz")
108         fun streamedCsv(name: String) = File(out, name + if (gzipLargeCsv) ".gz" else "")

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainHierarchyPhase3A2bReplay.kt:2137:17
```
Function writeL1LayerArtifacts is nested too deeply.
```
```kotlin
2134     }
2135 
2136     /** Canonical stitched rasters and per-cell values for later terrain/gameplay consumers. */
2137     private fun writeL1LayerArtifacts(
!!!!                 ^ error
2138         file: File,
2139         results: Map<RegionId, RegionalTerrainResult>,
2140         minRegionX: Int,

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainNoiseResearch.kt:32:20
```
Function main is nested too deeply.
```
```kotlin
29         val lakeAreaM2: Double, val lakeVolumeM3: Double, val uniqueRiverLengthM: Double,
30         val maxLakeConservationError: Double, val maxLakeEquilibriumResidual: Double, val maxCascadeError: Double, val downstreamCycles: Int)
31 
32     @JvmStatic fun main(args: Array<String>) {
!!                    ^ error
33         val o = args.mapNotNull { it.removePrefix("--").takeIf { a -> '=' in a } }.associate { it.substringBefore('=') to it.substringAfter('=') }
34         val id = o["id"] ?: "noise-benchmark-v1"
35         val count = o["count"]?.toInt() ?: 200

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainPhase2FResearch.kt:28:20
```
Function main is nested too deeply.
```
```kotlin
25     private data class LabeledObjects(val ids: List<Int>, val cells: List<Set<Int>>) 
26     private data class RouteGrid(val elevation:DoubleArray,val land:BooleanArray,val river:BooleanArray,val biome:IntArray)
27 
28     @JvmStatic fun main(args: Array<String>) {
!!                    ^ error
29         val opts = args.mapNotNull { it.removePrefix("--").takeIf { s -> s.contains('=') } }.associate { it.substringBefore('=') to it.substringAfter('=') }
30         opts["report-from"]?.let { reportFrom(File(it).canonicalFile); qualifyDecision(File(it).canonicalFile); return }
31         opts["diagnostics-from"]?.let { representativeDiagnostics(File(it).canonicalFile); return }

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainPhase2FResearch.kt:221:17
```
Function largestLandComponent is nested too deeply.
```
```kotlin
218         val goal=ids.maxBy{hypot((it%70+.5)*5_000.0-(start%70+.5)*5_000.0,(it/70+.5)*5_000.0-(start/70+.5)*5_000.0)}
219         return Phase2FSpatial.Point((start%70+.5)*5_000.0,(start/70+.5)*5_000.0) to Phase2FSpatial.Point((goal%70+.5)*5_000.0,(goal/70+.5)*5_000.0)
220     }
221     private fun largestLandComponent(mask:BooleanArray):List<Int>{val seen=BooleanArray(4900);var best=emptyList<Int>();val dx=intArrayOf(-1,1,0,0);val dy=intArrayOf(0,0,-1,1);for(i in mask.indices)if(mask[i]&&!seen[i]){val group=mutableListOf<Int>();val q=ArrayDeque<Int>();q+=i;seen[i]=true;while(q.isNotEmpty()){val u=q.removeFirst();group+=u;val x=u%70;val y=u/70;for(k in 0..3){val nx=x+dx[k];val ny=y+dy[k];if(nx in 0..69&&ny in 0..69){val v=ny*70+nx;if(mask[v]&&!seen[v]){seen[v]=true;q+=v}}}};if(group.size>best.size)best=group};return best}
!!!                 ^ error
222     private fun coarseId(p:Phase2FSpatial.Point):Int { val x=(p.x/5_000).toInt().coerceIn(0,69);val y=(p.y/5_000).toInt().coerceIn(0,69);return y*70+x }
223     private fun routeGrid(land:Array<BooleanArray>,elev:DoubleArray,river:Array<BooleanArray>,biome:List<List<Biome>>,lakeCells:List<Set<Int>>):RouteGrid {
224         val lakes=rasterize(lakeCells.flattenToSet());val z=DoubleArray(70*70);val l=BooleanArray(70*70);val r=BooleanArray(70*70);val b=IntArray(70*70)

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainPhase2FResearch.kt:223:17
```
Function routeGrid is nested too deeply.
```
```kotlin
220     }
221     private fun largestLandComponent(mask:BooleanArray):List<Int>{val seen=BooleanArray(4900);var best=emptyList<Int>();val dx=intArrayOf(-1,1,0,0);val dy=intArrayOf(0,0,-1,1);for(i in mask.indices)if(mask[i]&&!seen[i]){val group=mutableListOf<Int>();val q=ArrayDeque<Int>();q+=i;seen[i]=true;while(q.isNotEmpty()){val u=q.removeFirst();group+=u;val x=u%70;val y=u/70;for(k in 0..3){val nx=x+dx[k];val ny=y+dy[k];if(nx in 0..69&&ny in 0..69){val v=ny*70+nx;if(mask[v]&&!seen[v]){seen[v]=true;q+=v}}}};if(group.size>best.size)best=group};return best}
222     private fun coarseId(p:Phase2FSpatial.Point):Int { val x=(p.x/5_000).toInt().coerceIn(0,69);val y=(p.y/5_000).toInt().coerceIn(0,69);return y*70+x }
223     private fun routeGrid(land:Array<BooleanArray>,elev:DoubleArray,river:Array<BooleanArray>,biome:List<List<Biome>>,lakeCells:List<Set<Int>>):RouteGrid {
!!!                 ^ error
224         val lakes=rasterize(lakeCells.flattenToSet());val z=DoubleArray(70*70);val l=BooleanArray(70*70);val r=BooleanArray(70*70);val b=IntArray(70*70)
225         for(cy in 0 until 70)for(cx in 0 until 70){val id=cy*70+cx;val biomeCounts=IntArray(Biome.values().size);var landCount=0;var riverAny=false;var sum=0.0
226             for(dy in 0 until 5)for(dx in 0 until 5){val y=cy*5+dy;val x=cx*5+dx;val i=y*COMMON+x;if(land[y][x])landCount++;if(river[y][x])riverAny=true;sum+=elev[i];biomeCounts[biome[y][x].ordinal]++}

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainPhase2FResearch.kt:239:17
```
Function settlementMask is nested too deeply.
```
```kotlin
236     }
237     private fun mergeMasks(a:Array<BooleanArray>,b:Array<BooleanArray>)=Array(COMMON){y->BooleanArray(COMMON){x->a[y][x]||b[y][x]}}
238     private fun slopeField(elev:DoubleArray):DoubleArray{val s=DoubleArray(COMMON*COMMON){Double.POSITIVE_INFINITY};for(y in 1 until COMMON-1)for(x in 1 until COMMON-1){val gx=(elev[y*COMMON+x+1]-elev[y*COMMON+x-1])/2000.0;val gy=(elev[(y+1)*COMMON+x]-elev[(y-1)*COMMON+x])/2000.0;s[y*COMMON+x]=atan(hypot(gx,gy))*180/PI};return s}
239     private fun settlementMask(land:Array<BooleanArray>,slope:DoubleArray,elev:DoubleArray,fresh: Array<DoubleArray>,maxSlope:Double,maxRelief:Double,maxWater:Double):Array<BooleanArray>{
!!!                 ^ error
240         val out=Array(COMMON){BooleanArray(COMMON)}
241         for(y in 2 until COMMON-2)for(x in 2 until COMMON-2){val id=y*COMMON+x;if(!land[y][x]||slope[id]>maxSlope||fresh[y][x]>maxWater)continue
242             var lo=Double.POSITIVE_INFINITY;var hi=Double.NEGATIVE_INFINITY;var landNeighbors=0

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainRegionalPartitionQualification.kt:24:20
```
Function main is nested too deeply.
```
```kotlin
21     private val additionalSeeds = (100001L..100015L).toList()
22     private val regionSizes = listOf(16_000.0, 32_000.0)
23 
24     @JvmStatic fun main(args: Array<String>) {
!!                    ^ error
25         val out = File(args.firstOrNull() ?: "research/build/artifacts/hierarchy-phase-3a1c-kotlin-equivalence")
26         require(!out.exists() || out.listFiles().isNullOrEmpty()) { "Output directory must be missing or empty: $out" }
27         out.mkdirs()

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainResearch.kt:601:17
```
Function directionRows is nested too deeply.
```
```kotlin
598         return weightedTotal / coveredLength
599     }
600 
601     private fun directionRows(seed: Long, h: Hydrology): List<String> {
!!!                 ^ error
602         val rows = mutableListOf<String>();
603         val cell = DoubleArray(8);
604         val flow = DoubleArray(8)

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainResolutionResearch.kt:30:20
```
Function main is nested too deeply.
```
```kotlin
27 
28     private data class Result(val seed: Long, val size: Int, val detail: TerrainDetailMode, val metrics: Map<String, Double>, val timing: Map<String, Long>)
29 
30     @JvmStatic fun main(args: Array<String>) {
!!                    ^ error
31         val options = args.mapNotNull { it.substringAfter("--", "").takeIf { s -> s.contains('=') } }
32             .associate { it.substringBefore('=') to it.substringAfter('=') }
33         options["report-from"]?.let { path ->

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainResolutionResearch.kt:111:17
```
Function measure is nested too deeply.
```
```kotlin
108         return chosen.distinct()
109     }
110 
111     private fun measure(seed: Long, size: Int, detail: TerrainDetailMode): Result {
!!!                 ^ error
112         val cellMeters = ResolutionResearchMath.cellSizeMeters(WORLD_METERS, size)
113         val minLakeCells = ResolutionResearchMath.minimumLakeAreaCells(3, 2_000.0, cellMeters)
114         val config = HydrologyConfig(cellSizeMeters = cellMeters.toFloat(), elevationRangeMeters = ELEVATION_RANGE_METERS,

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainTopologyAudit.kt:23:20
```
Function main is nested too deeply.
```
```kotlin
20 
21 /** Replays Phase 2D terminal paths and independently audits their D8 downstream graph. */
22 object TerrainTopologyAudit {
23     @JvmStatic fun main(args: Array<String>) {
!!                    ^ error
24         val options = args.mapNotNull { it.substringAfter("--", "").takeIf { s -> s.contains('=') } }
25             .associate { it.substringBefore('=') to it.substringAfter('=') }
26         val source = File(options["source"] ?: "research/build/artifacts/resolution-phase-2d")

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/flow/DInfinityFlowRouter.kt:92:9
```
Function route is nested too deeply.
```
```kotlin
89     )
90 
91     /** Builds at most two receiver edges per cell; sea cells are excluded as sources. */
92     fun route(
!!         ^ error
93         size: Int, normalizedHeight: FloatArray, land: BooleanArray, flatRank: IntArray,
94         cellSizeMeters: Double, elevationRangeMeters: Double
95     ): FractionalFlowGraph {

```

### complexity, TooManyFunctions (4)

Too many functions inside a/an file/class/object/interface always indicate a violation of the single responsibility principle. Maybe the file/class/object/interface wants to manage too many things at once. Extract functionality which clearly belongs together.

[Documentation](https://detekt.dev/docs/2.0.0-alpha.3/rules/complexity#toomanyfunctions)

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainFlowResearch.kt:29:8
```
Object 'TerrainFlowResearch' with '29' functions detected. The maximum allowed functions per object is set to '20'
```
```kotlin
26 import kotlin.math.ln
27 
28 /** Paired, research-only D8/D-infinity flow experiment. Lake statistics are intentionally FLOW_ONLY. */
29 object TerrainFlowResearch {
!!        ^ error
30     private const val SIZE = 175
31     private const val CELL_M = 2_000.0
32     private const val ELEVATION_M = 3_500.0

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainPhase2FResearch.kt:20:8
```
Object 'TerrainPhase2FResearch' with '41' functions detected. The maximum allowed functions per object is set to '20'
```
```kotlin
17 import kotlin.math.*
18 
19 /** Runs the common-coordinate terrain/object comparison using the unchanged production generator. */
20 object TerrainPhase2FResearch {
!!        ^ error
21     private const val EXTENT = 350_000.0
22     private const val COMMON = 350
23     private val sizes = listOf(175, 350, 700)

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainResearch.kt:19:8
```
Object 'TerrainResearch' with '33' functions detected. The maximum allowed functions per object is set to '20'
```
```kotlin
16 import kotlin.math.*
17 
18 /** CPU-only reproducible baseline collector. Output schemas are versioned independently of the game. */
19 object TerrainResearch {
!!        ^ error
20     private const val CELL_METERS = 2_000.0
21     private const val SIZE = 175
22     private const val RESULT_SCHEMA = 5

```

* Error: core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainResolutionResearch.kt:21:8
```
Object 'TerrainResolutionResearch' with '24' functions detected. The maximum allowed functions per object is set to '20'
```
```kotlin
18 import kotlin.math.*
19 
20 /** CPU-only Phase 2D multi-resolution D8 benchmark. Production generation defaults are never changed. */
21 object TerrainResolutionResearch {
!!        ^ error
22     private const val WORLD_METERS = 350_000.0
23     private const val ELEVATION_RANGE_METERS = 3_500f
24     private const val REPORT = "resolution-phase-2d-report.md"

```

generated with [detekt version 2.0.0-alpha.3](https://detekt.dev/) on 2026-12-14 10:00:55 UTC
