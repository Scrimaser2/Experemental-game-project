package com.dungeonMaster.geography

import java.security.MessageDigest
import kotlin.math.abs
import kotlin.math.max

/** Allocates logical lake volume between owned regions without creating physical raster edges. */
internal object RegionalLakeAccountingAllocation {
    fun allocate(
        lakeResiduals: Map<Pair<String, RegionId>, Double>,
        regionIds: List<RegionId>
    ): List<LakeAccountingTransfer> {
        val lakeTransfers = mutableListOf<LakeAccountingTransfer>()
        lakeResiduals.keys.map { it.first }.distinct().sorted().forEach { lake ->
            val net = regionIds.associateWith { lakeResiduals[lake to it] ?: 0.0 }
            require(abs(net.values.sum()) <= 1.0) { "Global lake accounting does not balance for lake $lake: ${net.values.sum()}" }
            val involved = lakeResiduals.keys.filter { it.first == lake }.map { it.second }.distinct()
                .sortedWith(compareBy<RegionId>({ it.x }, { it.y }))
            if (involved.size <= 1) return@forEach
            val tree = attributionTree(lake, involved)
            appendSubtreeTransfers(lake, net, tree, lakeTransfers)
        }
        return lakeTransfers
    }

    private fun attributionTree(lake: String, involved: List<RegionId>): LakeAttributionTree {
        val parent = linkedMapOf(involved.first() to null as RegionId?)
        val queue = ArrayDeque<RegionId>()
        queue.add(involved.first())
        val treeOrder = mutableListOf<RegionId>()
        while (queue.isNotEmpty()) {
            val at = queue.removeFirst()
            treeOrder += at
            val neighbors = involved.filter { it !in parent && max(abs(it.x - at.x), abs(it.y - at.y)) == 1 }
                .sortedWith(compareBy<RegionId>({ it.x }, { it.y }))
            neighbors.forEach { parent[it] = at; queue.add(it) }
        }
        require(parent.size == involved.size) { "Lake $lake attribution spans disconnected regions" }
        return LakeAttributionTree(parent, treeOrder)
    }

    private fun appendSubtreeTransfers(
        lake: String,
        net: Map<RegionId, Double>,
        tree: LakeAttributionTree,
        lakeTransfers: MutableList<LakeAccountingTransfer>
    ) {
        val subtree = net.toMutableMap()
        tree.order.drop(1).asReversed().forEach { child ->
            val amount = subtree.getValue(child)
            val parent = tree.parent.getValue(child)!!
            appendTransfer(lake, child, parent, amount, lakeTransfers)
            subtree[parent] = subtree.getValue(parent) + amount
        }
    }

    private fun appendTransfer(
        lake: String,
        child: RegionId,
        parent: RegionId,
        amount: Double,
        lakeTransfers: MutableList<LakeAccountingTransfer>
    ) {
        if (abs(amount) <= 1e-9) return
        val source = if (amount > 0) child else parent
        val destination = if (amount > 0) parent else child
        // The Python oracle canonicalizes the textual region identities lexicographically.
        val ends = listOf(source.toString(), destination.toString()).sorted()
        lakeTransfers += LakeAccountingTransfer(
            "lake-internal:$lake:${ends[0]}:${ends[1]}", lake, source, destination, abs(amount)
        )
    }

    private data class LakeAttributionTree(
        val parent: Map<RegionId, RegionId?>,
        val order: List<RegionId>
    )
}

/** Assembles independently owned regional ledgers and checks the established balance tolerance. */
internal object RegionalWaterLedgerAssembly {
    fun assemble(
        regionIds: List<RegionId>,
        precipitation: Map<RegionId, Double>,
        boundaryInflow: Map<RegionId, Double>,
        lakeInflow: Map<RegionId, Double>,
        losses: Map<RegionId, Double>,
        boundaryOutflow: Map<RegionId, Double>,
        lakeOutflow: Map<RegionId, Double>,
        terminalDischarge: Map<RegionId, Double>
    ): List<RegionalWaterLedger> = regionIds.map { region ->
        val residual = precipitation.getValue(region) + boundaryInflow.getValue(region) + lakeInflow.getValue(region) -
            losses.getValue(region) - boundaryOutflow.getValue(region) - lakeOutflow.getValue(region) - terminalDischarge.getValue(region)
        require(abs(residual) <= 1.0) { "Regional residual exceeds 1 m3/year for $region: $residual" }
        RegionalWaterLedger(region, precipitation.getValue(region), boundaryInflow.getValue(region), lakeInflow.getValue(region),
            losses.getValue(region), boundaryOutflow.getValue(region), lakeOutflow.getValue(region), terminalDischarge.getValue(region), residual)
    }
}

/** Canonical partition identity, including owner, physical transfer and lake attribution records. */
internal object RegionalPartitionIdentity {
    fun compute(
        ownership: RegionOwnership,
        physicalInventory: List<PhysicalCellInventory>,
        graph: EffectiveHydrologyGraphV1,
        transfers: List<PhysicalBoundaryTransfer>,
        lakeTransfers: List<LakeAccountingTransfer>,
        lakeResiduals: Map<Pair<String, RegionId>, Double>,
        ledgers: List<RegionalWaterLedger>,
        mandatoryRiverCellEdges: Set<Pair<Int, Int>>
    ): String {
        val hashPayload = buildString {
            ownership.byCell.forEachIndexed { cell, region -> append("owner:$cell:$region\n") }
            physicalInventory.asSequence().filter { it.lakeId != null }.sortedBy { it.cell }
                .forEach { append("lake-owner:${it.cell}:${it.lakeId}\n") }
            graph.floodedLakeByCell.toSortedMap().forEach { (cell, lake) -> append("lake-member:$cell:$lake\n") }
            transfers.forEach { append("${it.id}|${it.fromRegion}|${it.toRegion}|${java.lang.Double.toHexString(it.annualVolumeM3)}\n") }
            lakeTransfers.sortedBy { it.id }.forEach { append("${it.id}|${it.fromRegion}|${it.toRegion}|${java.lang.Double.toHexString(it.annualVolumeM3)}\n") }
            lakeResiduals.toSortedMap(compareBy<Pair<String, RegionId>>({ it.first }, { it.second })).forEach { (key, amount) ->
                append("lake-attribution:${key.first}:${key.second}:${java.lang.Double.toHexString(amount)}\n")
            }
            graph.lakeEquilibria.sortedBy { it.lakeNodeId }.forEach {
                append("lake-surface:${it.lakeNodeId}:${java.lang.Double.toHexString(it.surfaceElevationM)}\n")
            }
            riverTransferIdsForHash(transfers, mandatoryRiverCellEdges).forEach { append("mandatory-river:$it\n") }
            ledgers.sortedBy { it.region }.forEach {
                append("${it.region}|${java.lang.Double.toHexString(it.localPrecipitationM3)}|${java.lang.Double.toHexString(it.boundaryInflowM3)}|${java.lang.Double.toHexString(it.lakeAccountingInM3)}|${java.lang.Double.toHexString(it.localLossesM3)}|${java.lang.Double.toHexString(it.boundaryOutflowM3)}|${java.lang.Double.toHexString(it.lakeAccountingOutM3)}|${java.lang.Double.toHexString(it.terminalDischargeM3)}\n")
            }
        }
        return MessageDigest.getInstance("SHA-256").digest(hashPayload.toByteArray()).joinToString("") { "%02x".format(it) }
    }

    private fun riverTransferIdsForHash(
        transfers: List<PhysicalBoundaryTransfer>,
        riverCellEdges: Set<Pair<Int, Int>>
    ): List<String> = transfers.asSequence().filter { (it.fromCell to it.toCell) in riverCellEdges }
        .map { it.id }.sorted().toList()
}
