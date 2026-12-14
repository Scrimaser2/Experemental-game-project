package com.dungeonMaster.geography

import java.security.MessageDigest

/** Canonical identity of published effective graph nodes, edges and physical sources. */
internal object EffectiveHydrologyGraphIdentity {
    fun compute(graph: EffectiveHydrologyGraphV1): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val record = StringBuilder(256)
        fun emit(write: StringBuilder.() -> Unit) {
            record.setLength(0)
            record.write()
            digest.update(record.toString().toByteArray(Charsets.UTF_8))
        }
        graph.nodes.sortedBy { it.id }.forEach { node ->
            emit { append("N|").append(node.id).append('|').append(node.kind).append('\n') }
        }
        graph.edges.sortedBy { it.id }.forEach { edge ->
            emit {
                append("E|").append(edge.id).append('|').append(edge.from).append('|')
                    .append(edge.to).append('|').append(java.lang.Double.toHexString(edge.annualVolumeM3)).append('|')
                    .append(edge.type).append('\n')
            }
        }
        graph.sources.sortedBy { it.id }.forEach { source ->
            emit { append("S|").append(source.id).append('|').append(java.lang.Double.toHexString(source.annualVolumeM3)).append('\n') }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
