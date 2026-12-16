package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.generation.*

internal const val PHASE2F_EXTENT = 350_000.0
internal const val PHASE2F_COMMON = 350
internal val PHASE2F_SIZES = listOf(175, 350, 700)
internal val PHASE2F_DETAIL_MODES = listOf(TerrainDetailMode.FIXED_TERRAIN_SPECTRUM, TerrainDetailMode.SCALE_AWARE_DETAIL)
internal val PHASE2F_PAIRS = listOf(175 to 350, 350 to 700)

internal data class Phase2FLayer(val world: GeneratedWorld, val biomes: Array<Array<Biome>>)
internal data class Phase2FLabeledObjects(val ids: List<Int>, val cells: List<Set<Int>>)
internal data class Phase2FRouteGrid(
    val elevation: DoubleArray,
    val land: BooleanArray,
    val river: BooleanArray,
    val biome: IntArray
)

internal class Phase2FCollectors {
    val terrain = mutableListOf<String>()
    val lakes = mutableListOf<String>()
    val catchments = mutableListOf<String>()
    val rivers = mutableListOf<String>()
    val traversal = mutableListOf<String>()
    val crossingCandidates = mutableListOf<String>()
    val settlement = mutableListOf<String>()
    val timings = mutableListOf<String>()
}

internal class Phase2FAnchorState(var anchors: Pair<Phase2FSpatial.Point, Phase2FSpatial.Point>? = null)

internal data class Phase2FPairContext(
    val seed: Long,
    val detail: TerrainDetailMode,
    val a: Int,
    val b: Int,
    val layerA: Phase2FLayer,
    val layerB: Phase2FLayer,
    val out: java.io.File,
    val selected: List<Long>,
    val collectors: Phase2FCollectors,
    val anchors: Phase2FAnchorState
)

internal data class Phase2FCommonComparison(
    val landMask: Pair<Array<BooleanArray>, Array<BooleanArray>>,
    val elevations: Pair<DoubleArray, DoubleArray>,
    val biomeMap: Pair<List<List<Biome>>, List<List<Biome>>>,
    val biomeCounts: Pair<IntArray, IntArray>,
    val agreement: Pair<Long, Long>,
    val labeledLakes: Pair<Phase2FLabeledObjects, Phase2FLabeledObjects>,
    val labeledCatchments: Pair<Phase2FLabeledObjects, Phase2FLabeledObjects>,
    val rivers: Pair<Array<BooleanArray>, Array<BooleanArray>>
)
