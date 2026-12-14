# detekt

## Metrics

* 109 number of kt files

* 8 number of packages

* 465 number of classes

* 763 number of functions

* 2,979 number of properties

## Complexity Report

* 15,361 lines of code (loc)

* 13,759 source lines of code (sloc)

* 12,378 logical lines of code (lloc)

* 437 comment lines of code (cloc)

* 3,938 cyclomatic complexity (mcc)

* 3,065 cognitive complexity

* 92 number of total findings

* 3% comment source ratio

* 318 mcc per 1,000 lloc

* 7 findings per 1,000 lloc

## Issues (92)

### complexity, CognitiveComplexMethod (30)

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

### complexity, CyclomaticComplexMethod (28)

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

### complexity, LargeClass (2)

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

### complexity, LongMethod (18)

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

### complexity, LongParameterList (10)

The more parameters a function has the more complex it is. Long parameter lists are often used to control complex algorithms and violate the Single Responsibility Principle. Prefer functions with short parameter lists.

[Documentation](https://detekt.dev/docs/2.0.0-alpha.3/rules/complexity#longparameterlist)

* Error: core/src/main/kotlin/com/dungeonMaster/geography/AdaptiveRegionalRefinement.kt:229:15
```
The function refine(coarseCell: Int, coarseX: Int, coarseY: Int, cellSizeM: Double, coarseElevationM: Double, precipitationM3PerYear: Double, lossesM3PerYear: Double, sources: List<RefinedPhysicalSource>, level: Int, connectors: List<TypedPhysicalConnector>, originX_M: Double, originY_M: Double) has too many parameters. The current maximum allowed parameters are 8.
```
```kotlin
226         RefinedNode(RefinedCellId(coarseCell, 0, 0), xM, yM, cellSizeM, elevationM,
227             0.0, 0.0, 0.0, emptyList())
228 
229     fun refine(
!!!               ^ error
230         coarseCell: Int,
231         coarseX: Int,
232         coarseY: Int,

```

* Error: core/src/main/kotlin/com/dungeonMaster/geography/AdaptiveRegionalRefinement.kt:299:28
```
The function routeTypedConnector(crossingId: String, crossingX_M: Double, crossingY_M: Double, bounds: OwnedRegionBounds, width: Int, height: Int, cellSizeM: Int, terminalChildCell: Int, terminalElevationM: Double, volumeM3PerYear: Double, fineElevationM: DoubleArray, allowedFineCells: BooleanArray, incompatibleTransitions: Set<Pair<Int, Int>>, maxConditioningM: Double, crossingOriginalElevationM: Double, sharedCrossingElevationM: Double?) has too many parameters. The current maximum allowed parameters are 8.
```
```kotlin
296 
297     /** Routes a typed transit-only connector on a local 4x overlay. Coarse runoff stays owned and
298      * routed by the base graph; the overlay contains no second copy of that local source budget. */
299     fun routeTypedConnector(
!!!                            ^ error
300         crossingId: String, crossingX_M: Double, crossingY_M: Double,
301         bounds: OwnedRegionBounds, width: Int, height: Int, cellSizeM: Int,
302         terminalChildCell: Int, terminalElevationM: Double, volumeM3PerYear: Double,

```

* Error: core/src/main/kotlin/com/dungeonMaster/geography/HierarchyPhase3A.kt:32:30
```
The constructor(version: Int, generatorVersion: String, seed: Long, bounds: RegionBounds, parentSize: Int, parentCellIds: Collection<Int>, parentCatchments: Collection<CatchmentConstraint>, ports: Collection<BoundaryRiverPort>, lakes: Collection<LakeConnection>, boundaryElevationsM: Map<String, Double>) has too many parameters. The current maximum allowed parameters are 8.
```
```kotlin
29                        val lossesM3PerYear: Double = 0.0, val storageChangeM3PerYear: Double = 0.0) {
30     val residual get() = incomingM3PerYear + regionalRunoffM3PerYear - outgoingM3PerYear - lossesM3PerYear - storageChangeM3PerYear
31 }
32 class RegionHydrologyContract(val version: Int, val generatorVersion: String, val seed: Long, val bounds: RegionBounds,
!!                              ^ error
33     val parentSize: Int, parentCellIds: Collection<Int>, parentCatchments: Collection<CatchmentConstraint>,
34     ports: Collection<BoundaryRiverPort>, lakes: Collection<LakeConnection>, boundaryElevationsM: Map<String, Double>) {
35     val parentCellIds:List<Int> = Collections.unmodifiableList(ArrayList(parentCellIds))

```

* Error: core/src/main/kotlin/com/dungeonMaster/geography/HierarchyPhase3A.kt:42:30
```
The constructor(version: Int, generatorVersion: String, seed: Long, size: Int, worldExtentM: Double, cellSizeM: Double, elevationM: Collection<Double>, downstream: Collection<Int>, annualRunoffM3: Collection<Double>, accumulatedAnnualFlowM3: Collection<Double>, watershedIds: Collection<Int>, riverCells: Collection<Int>, lakeConnections: Collection<LakeConnection>) has too many parameters. The current maximum allowed parameters are 8.
```
```kotlin
39     val boundaryElevationsM:Map<String,Double> = Collections.unmodifiableMap(LinkedHashMap(boundaryElevationsM))
40 }
41 /** Immutable value snapshot of the authoritative L0 arrays. Elevations and flows use metres and m³/year. */
42 class GlobalHydrologySnapshot(val version:Int,val generatorVersion:String,val seed:Long,val size:Int,val worldExtentM:Double,
!!                              ^ error
43     val cellSizeM:Double,elevationM:Collection<Double>,downstream:Collection<Int>,annualRunoffM3:Collection<Double>,
44     accumulatedAnnualFlowM3:Collection<Double>,watershedIds:Collection<Int>,riverCells:Collection<Int>,lakeConnections:Collection<LakeConnection>) {
45     val elevationM:List<Double> = Collections.unmodifiableList(ArrayList(elevationM))

```

* Error: core/src/main/kotlin/com/dungeonMaster/geography/RegionalDrainageResolver.kt:29:16
```
The function resolve(width: Int, height: Int, elevationM: DoubleArray, localNetRunoffM3PerYear: DoubleArray, terminalCells: Set<Int>, mandatoryDownstream: Map<Int, Int>, importedFlowM3PerYear: Map<Int, Double>, riverThresholdM3PerYear: Double, toleranceM3PerYear: Double, maxConditioningM: Double, routingAnchorByCell: IntArray?, expectedTerminalByCell: IntArray?) has too many parameters. The current maximum allowed parameters are 8.
```
```kotlin
26  */
27 object RegionalDrainageResolver {
28     /** Resolve a complete D8 forest. Incoming transfer volumes are injected once at their declared cells. */
29     fun resolve(
!!                ^ error
30         width: Int,
31         height: Int,
32         elevationM: DoubleArray,

```

* Error: core/src/main/kotlin/com/dungeonMaster/geography/RegionalLakeShoreline.kt:172:27
```
The function selectDeepInterior(terrainElevationM: DoubleArray, width: Int, height: Int, refinement: Int, floodedCoverageByL1Cell: Map<Int, Double>, waterSurfaceElevationM: Double?, hydrologyCorrectionByL1CellM: DoubleArray?, maximumTerrainModificationM: Double, minimumWetDepthM: Double) has too many parameters. The current maximum allowed parameters are 8.
```
```kotlin
169 
170 /** Deterministically chooses the required wet area in the interior of each authoritative support. */
171 object RegionalLakeWetSubcellSelector {
172     fun selectDeepInterior(
!!!                           ^ error
173         terrainElevationM: DoubleArray,
174         width: Int,
175         height: Int,

```

* Error: core/src/main/kotlin/com/dungeonMaster/geography/RegionalLakeShoreline.kt:308:17
```
The function validate(firstBounds: OwnedRegionBounds, firstGeometry: RegionalLakeShorelineGeometry, secondBounds: OwnedRegionBounds, secondGeometry: RegionalLakeShorelineGeometry, width: Int, height: Int, cellSizeM: Double, surfaceToleranceM: Double, refinement: Int) has too many parameters. The current maximum allowed parameters are 8.
```
```kotlin
305 
306 /** Checks authoritative lake identity, surface and wet-cell continuity at a shared regional edge. */
307 object RegionalLakeBoundaryValidator {
308     fun validate(
!!!                 ^ error
309         firstBounds: OwnedRegionBounds,
310         firstGeometry: RegionalLakeShorelineGeometry,
311         secondBounds: OwnedRegionBounds,

```

* Error: core/src/main/kotlin/com/dungeonMaster/geography/RegionalTerrainGenerator.kt:147:26
```
The function generate(world: GeneratedWorld, bounds: OwnedRegionBounds, regionSizeM: Double, cellSizeM: Int, graph: EffectiveHydrologyGraphV1, partition: RegionalPartitionResult, physicalInventory: List<PhysicalCellInventory>, config: RegionalTerrainConfig, sharedBoundaryElevationByCrossing: Map<String, Double>, lakeSpillwayImports: List<RegionalLakeSpillwayImport>, lakeCascadeTransfers: List<RegionalLakeCascadeTransfer>, precomputedSpatialContracts: Map<RegionId, RegionalSpatialFlowContract>?, precomputedGraphIdentity: String?, metrics: RegionalGenerationMetrics?) has too many parameters. The current maximum allowed parameters are 8.
```
```kotlin
144     private const val WORLD_EXTENT_M = 350_000.0
145 
146     /** Parent endpoint cells are assigned once by canonical ownership; each source then lands on one child cell. */
147     internal fun generate(
!!!                          ^ error
148         world: GeneratedWorld,
149         bounds: OwnedRegionBounds,
150         regionSizeM: Double,

```

* Error: core/src/main/kotlin/com/dungeonMaster/geography/regionalstage/ConflictAwareRegionalRouter.kt:17:17
```
The function findPath(start: Int, end: Int, width: Int, height: Int, allowed: BooleanArray, elevationM: DoubleArray, existingDownstream: Map<Int, Int>, conditioningReferenceM: DoubleArray?, maxExpandedNodes: Int, incompatibleTransitions: Set<Pair<Int, Int>>) has too many parameters. The current maximum allowed parameters are 8.
```
```kotlin
14         override fun compareTo(other: Candidate): Int = compareValuesBy(this, other, Candidate::estimate, Candidate::cell)
15     }
16 
17     fun findPath(
!!                 ^ error
18         start: Int, end: Int, width: Int, height: Int,
19         allowed: BooleanArray, elevationM: DoubleArray,
20         existingDownstream: Map<Int, Int> = emptyMap(),

```

* Error: core/src/main/kotlin/com/dungeonMaster/terrainresearch/Phase2FSpatial.kt:145:17
```
The function traverse(width: Int, height: Int, cellSizeMeters: Double, elevationMeters: DoubleArray, land: BooleanArray, river: BooleanArray, biome: IntArray, start: Int, goal: Int, profile: MovementProfile) has too many parameters. The current maximum allowed parameters are 8.
```
```kotlin
142 
143     /** Dijkstra over an 8-neighbour physical raster. Oceans/lakes are barriers; rivers are
144      * traversable with an explicit crossing penalty. The returned path uses row-major cell IDs. */
145     fun traverse(width:Int,height:Int,cellSizeMeters:Double,elevationMeters:DoubleArray,land:BooleanArray,river:BooleanArray,biome:IntArray,
!!!                 ^ error
146                  start:Int,goal:Int,profile:MovementProfile):RouteResult {
147         val n=width*height;require(width>0&&height>0&&cellSizeMeters>0&&elevationMeters.size==n&&land.size==n&&river.size==n&&biome.size==n)
148         require(start in 0 until n&&goal in 0 until n)

```

### complexity, NestedBlockDepth (4)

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

generated with [detekt version 2.0.0-alpha.3](https://detekt.dev/) on 2026-12-14 10:00:04 UTC
