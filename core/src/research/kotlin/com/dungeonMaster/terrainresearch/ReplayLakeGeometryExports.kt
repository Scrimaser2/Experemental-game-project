package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.RegionId
import com.dungeonMaster.geography.RegionalLakeShorelineGeometry
import com.dungeonMaster.geography.RegionalLakeShorelineRasterizer
import com.dungeonMaster.geography.RegionalLakeContract
import com.dungeonMaster.geography.RegionalTerrainResult

/**
 * Stitched shoreline and per-lake geometry/bathymetry artifact rows.
 *
 * Every emission preserves the original traversal order (sorted lake ids, sorted subcell maps,
 * source segment order) and the original validation expressions.
 */
internal class ReplayLakeGeometryExports(
    private val seedContext: ReplaySeedContext,
    private val transferId: String,
    private val results: Map<RegionId, RegionalTerrainResult>,
    private val lakeIdsTouchingTransfer: Set<String>,
    private val artifacts: ReplayArtifacts
) {

    fun exportStitchedShorelines() {
        lakeIdsTouchingTransfer.sorted().forEach { lakeId ->
            exportCanonicalStitch(lakeId)
            exportTerrainStitch(lakeId)
        }
    }

    private fun exportCanonicalStitch(lakeId: String) {
        val stitched = ReplayShorelineStitcher.stitchLakeShoreline(results.values.toList(), lakeId) ?: return
        val authoritativeArea = results.values.sumOf { it.refinedLakeFootprints[lakeId]?.authoritativeFloodedAreaM2 ?: 0.0 }
        val refinedArea = results.values.sumOf { result ->
            result.lakeShorelines[lakeId]?.wetSubcellCoverage?.values
                ?.sumOf { it * (result.cellSizeM / 4.0) * (result.cellSizeM / 4.0) } ?: 0.0
        }
        val discrepancy = kotlin.math.abs(authoritativeArea - refinedArea)
        val errorBound = results.values.sumOf { it.lakeShorelines[lakeId]?.rasterizationAreaErrorBoundM2 ?: 0.0 }
        val validation = stitched.openOutlineVertices == 0 && discrepancy <= errorBound + 1e-9
        artifacts.stitchedGeometryRows += listOf(seedContext.seed, transferId, lakeId, stitched.sourceFragments,
            stitched.wetSubcellCount, authoritativeArea, refinedArea, discrepancy, errorBound,
            stitched.segments.size, stitched.connectedComponents, stitched.openOutlineVertices,
            if (validation) "PASS_STITCHED_CANONICAL_MASK" else "FAIL_STITCHED_GEOMETRY")
            .joinToString(",") { ReplayCsv.quote(it.toString()) }
        stitched.segments.forEach { segment ->
            artifacts.stitchedShorelineRows += listOf(seedContext.seed, transferId, lakeId, segment.x1M, segment.y1M,
                segment.x2M, segment.y2M).joinToString(",") { ReplayCsv.quote(it.toString()) }
        }
    }

    private fun exportTerrainStitch(lakeId: String) {
        val terrainStitched = ReplayShorelineStitcher.stitchLakeShoreline(results.values.toList(), lakeId, terrainThreshold = true)
        if (terrainStitched == null) {
            artifacts.terrainStitchedGeometryRows += listOf(seedContext.seed, transferId, lakeId,
                "INCOMPLETE_MISSING_REGION_TERRAIN_MASK", 0, 0, "", "", "", "", "", "", "",
                "UNQUALIFIED_TERRAIN_STITCH_INPUTS").joinToString(",") { ReplayCsv.quote(it.toString()) }
            artifacts.failureRows += listOf(seedContext.seed, transferId, "stitched", "terrain shoreline union", lakeId,
                "UNQUALIFIED_TERRAIN_STITCH_INPUTS", "all required region masks", "missing mask", "complete closure",
                "terrain threshold mask unavailable").joinToString(",") { ReplayCsv.quote(it.toString()) }
            return
        }
        val authoritativeArea = results.values.sumOf { it.refinedLakeFootprints[lakeId]?.authoritativeFloodedAreaM2 ?: 0.0 }
        val cellSize = results.values.first { it.lakeShorelines[lakeId] != null }.cellSizeM / 4.0
        val measuredTerrainArea = terrainStitched.wetSubcellCount * cellSize * cellSize
        val discrepancy = kotlin.math.abs(authoritativeArea - measuredTerrainArea)
        val geometricBound = RegionalLakeShorelineRasterizer.rasterizationAreaErrorBoundM2(
            terrainStitched.segments.size * cellSize, cellSize
        )
        val status = if (terrainStitched.openOutlineVertices == 0 && discrepancy <= geometricBound + 1e-9)
            "PASS_INDEPENDENT_TERRAIN_THRESHOLD_STITCH" else "UNQUALIFIED_TERRAIN_STITCH_GEOMETRY"
        artifacts.terrainStitchedGeometryRows += listOf(seedContext.seed, transferId, lakeId,
            "UNION_OF_REGIONALLY_MEASURED_TERRAIN_THRESHOLD_MASKS", terrainStitched.sourceFragments,
            terrainStitched.wetSubcellCount, authoritativeArea, measuredTerrainArea,
            discrepancy, geometricBound, terrainStitched.segments.size,
            terrainStitched.connectedComponents, terrainStitched.openOutlineVertices, status)
            .joinToString(",") { ReplayCsv.quote(it.toString()) }
        if (status != "PASS_INDEPENDENT_TERRAIN_THRESHOLD_STITCH") artifacts.failureRows += listOf(seedContext.seed,
            transferId, "stitched", "terrain shoreline union", lakeId, status, authoritativeArea,
            measuredTerrainArea, geometricBound, "terrain area discrepancy=$discrepancy")
            .joinToString(",") { ReplayCsv.quote(it.toString()) }
        terrainStitched.segments.forEach { segment ->
            artifacts.terrainStitchedSegmentRows += listOf(seedContext.seed, transferId, "STITCHED", lakeId,
                segment.x1M, segment.y1M, segment.x2M, segment.y2M)
                .joinToString(",") { ReplayCsv.quote(it.toString()) }
        }
    }

    private val subcellExports = ReplayLakeSubcellExports(seedContext, transferId, artifacts)

    fun exportLakeGeometry(
        region: RegionId,
        result: RegionalTerrainResult,
        lakeId: String,
        lake: RegionalLakeContract,
        footprint: com.dungeonMaster.geography.RegionalLakeFootprintFragment
    ) = subcellExports.exportLakeGeometry(region, result, lakeId, lake, footprint)
}
