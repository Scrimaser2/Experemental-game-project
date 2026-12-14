package com.dungeonMaster.geography.regionalstage

import com.dungeonMaster.geography.RegionalLakeCascadeTransfer

/** Indexes authoritative lake raster steps by their existing canonical physical transfer identity. */
internal data class RegionalLakeCascadeIndexes(
    val segmentByParentTransferId: Map<String, Triple<RegionalLakeCascadeTransfer, Int, Int>>,
    val firstParentTransferByCascadeId: Map<String, String>
)

internal class RegionalLakeCascadePreparation {
    fun index(
        cascades: List<RegionalLakeCascadeTransfer>,
        physicalTransferIds: Set<String>
    ): RegionalLakeCascadeIndexes {
        val segments = buildMap<String, Triple<RegionalLakeCascadeTransfer, Int, Int>> {
            cascades.forEach { cascade ->
                val path = cascade.parentRasterPath
                val crossingIndices = path.zipWithNext().mapIndexedNotNull { index, (from, to) ->
                    "raster:$from:$to".takeIf { it in physicalTransferIds }?.let { index }
                }
                val finalCrossingIndex = crossingIndices.lastOrNull() ?: return@forEach
                crossingIndices.forEach { index ->
                    val id = "raster:${path[index]}:${path[index + 1]}"
                    require(put(id, Triple(cascade, index, finalCrossingIndex)) == null) {
                        "Multiple authoritative lake cascades claim physical transfer $id"
                    }
                }
            }
        }
        val firstTransfers = cascades.mapNotNull { cascade ->
            cascade.parentRasterPath.zipWithNext().firstOrNull { (from, to) ->
                "raster:$from:$to" in physicalTransferIds
            }?.let { (from, to) -> cascade.id to "raster:$from:$to" }
        }.toMap()
        return RegionalLakeCascadeIndexes(segments, firstTransfers)
    }
}
