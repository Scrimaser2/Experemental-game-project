package com.dungeonMaster.spatial

import com.dungeonMaster.geography.RegionId
import com.dungeonMaster.geography.RefinedCellId
import java.nio.charset.StandardCharsets
import java.security.MessageDigest

/** Call-scoped input to the canonical byte-ordering policy; arrays remain owned by the materializer. */
internal data class SpatialFingerprintInput(
    val algorithmVersion: String, val sampleSpacingM: Int, val identity: ChunkSpatialIdentity, val bounds: SpatialBounds,
    val sampleXs: DoubleArray, val sampleYs: DoubleArray, val width: Int, val height: Int,
    val original: DoubleArray, val conditioned: DoubleArray, val sourceRevisions: List<String>,
    val capabilities: List<ComponentCapability>, val statuses: Map<RegionId, String>,
    val features: List<CanonicalWaterFeature>, val adaptiveNodes: List<SpatialAdaptiveNode>,
    val adaptiveVertices: List<SpatialAdaptiveVertex>, val protectedFeatureAnchors: List<WorldPosition>
)

/** Owns the canonical field order and byte encoding used by snapshot content revisions. */
internal object SpatialSnapshotFingerprintBuilder {
    fun build(input: SpatialFingerprintInput): String {
        require(input.width == input.sampleXs.size && input.height == input.sampleYs.size &&
            input.original.size == input.width * input.height && input.conditioned.size == input.original.size)
        val writer = SnapshotFingerprintWriter()
        writeGrid(writer, input)
        writeSourceQualification(writer, input)
        writeFeatures(writer, input.features)
        writeAdaptiveContent(writer, input)
        return writer.finish()
    }

    private fun writeGrid(writer: SnapshotFingerprintWriter, input: SpatialFingerprintInput) {
        writer.text("spatial-content-v3"); writer.text(input.algorithmVersion); writer.int(input.sampleSpacingM)
        writer.text(input.identity.stableId)
        writer.number(input.bounds.minX); writer.number(input.bounds.minY)
        writer.number(input.bounds.maxX); writer.number(input.bounds.maxY)
        writer.int(input.width); writer.int(input.height)
        input.sampleXs.forEach(writer::number); input.sampleYs.forEach(writer::number)
        input.original.forEach(writer::number); input.conditioned.forEach(writer::number)
    }

    private fun writeSourceQualification(writer: SnapshotFingerprintWriter, input: SpatialFingerprintInput) {
        val sources = input.sourceRevisions.sorted(); writer.int(sources.size); sources.forEach(writer::text)
        val statuses = input.statuses.entries.sortedWith(compareBy({ it.key.x }, { it.key.y }))
        writer.int(statuses.size)
        statuses.forEach { (region, status) -> writer.int(region.x); writer.int(region.y); writer.text(status) }
        val capabilities = input.capabilities.sortedBy { it.component }; writer.int(capabilities.size)
        capabilities.forEach { writer.text(it.component); writer.text(it.state.name); writer.text(it.reason) }
    }

    private fun writeFeatures(writer: SnapshotFingerprintWriter, features: List<CanonicalWaterFeature>) {
        val ordered = features.sortedBy { it.id }; writer.int(ordered.size)
        ordered.forEach { feature ->
            writer.text(feature.id); writer.text(feature.kind); writer.int(if (feature.qualified) 1 else 0)
            writer.bounds(feature.bounds)
            writer.position(feature.position)
            writer.region(feature.sourceRegion)
            writer.region(feature.destinationRegion)
            writer.text(feature.direction)
            writer.optionalNumber(feature.annualVolumeM3PerYear)
            writer.text(feature.qualificationScope)
            writer.region(feature.featureOwnerRegion)
            writer.text(feature.visibility.name)
            writer.bounds(feature.clippedBounds)
            writer.text(feature.qualificationReason)
            writer.int(feature.geometry.size)
            feature.geometry.forEach { writer.number(it.xMeters); writer.number(it.yMeters) }
        }
    }

    private fun writeAdaptiveContent(writer: SnapshotFingerprintWriter, input: SpatialFingerprintInput) {
        val nodes = input.adaptiveNodes.sortedWith(compareBy({ it.id }, { it.position.xMeters }, { it.position.yMeters }))
        writer.int(nodes.size)
        nodes.forEach { node ->
            writer.refinedId(node.id); writer.number(node.position.xMeters); writer.number(node.position.yMeters)
            writer.number(node.cellSizeM); writer.number(node.originalElevationM)
            writer.number(node.conditionedElevationM); writer.text(node.qualificationStatus)
        }
        val vertices = input.adaptiveVertices.sortedWith(compareBy({ it.id }, { it.position.xMeters }, { it.position.yMeters }))
        writer.int(vertices.size)
        vertices.forEach { vertex ->
            writer.refinedId(vertex.id); writer.number(vertex.position.xMeters); writer.number(vertex.position.yMeters)
            writer.number(vertex.originalElevationM); writer.number(vertex.conditionedElevationM)
            writer.text(vertex.qualificationStatus)
        }
        val anchors = input.protectedFeatureAnchors.distinct().sortedWith(compareBy({ it.xMeters }, { it.yMeters }))
        writer.int(anchors.size)
        anchors.forEach { writer.number(it.xMeters); writer.number(it.yMeters) }
    }
}

/** Writes primitive values with the stable big-endian encoding used by the spatial-content-v3 schema. */
private class SnapshotFingerprintWriter {
    private val digest = MessageDigest.getInstance("SHA-256")

    fun int(value: Int) {
        digest.update((value ushr 24).toByte()); digest.update((value ushr 16).toByte())
        digest.update((value ushr 8).toByte()); digest.update(value.toByte())
    }

    fun long(value: Long) {
        for (shift in 56 downTo 0 step 8) digest.update((value ushr shift).toByte())
    }

    fun text(value: String?) {
        if (value == null) { int(-1); return }
        val bytes = value.toByteArray(StandardCharsets.UTF_8)
        int(bytes.size); digest.update(bytes)
    }

    fun number(value: Double) = long(java.lang.Double.doubleToRawLongBits(value))
    fun refinedId(id: RefinedCellId) { int(id.coarseCell); int(id.level); int(id.subcell) }

    fun region(region: RegionId?) {
        region?.let { int(1); int(it.x); int(it.y) } ?: int(0)
    }

    fun position(position: WorldPosition?) {
        position?.let { int(1); number(it.xMeters); number(it.yMeters) } ?: int(0)
    }

    fun bounds(bounds: SpatialBounds?) {
        bounds?.let { int(1); number(it.minX); number(it.minY); number(it.maxX); number(it.maxY) } ?: int(0)
    }

    fun optionalNumber(value: Double?) = value?.let { int(1); number(it) } ?: int(0)
    fun finish() = digest.digest().joinToString("") { "%02x".format(it) }
}
