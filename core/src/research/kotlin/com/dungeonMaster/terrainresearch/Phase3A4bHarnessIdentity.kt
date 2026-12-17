package com.dungeonMaster.terrainresearch

import java.io.File
import java.security.MessageDigest

/**
 * Versioned benchmark-harness identity (scope v2).
 *
 * The digest is SHA-256 over the UTF-8 framing lines
 * `<repo-relative path>\0<byte length>\0<per-file SHA-256 hex>\n` for every file in
 * [HARNESS_FILES], sorted by path. This covers the entrypoint, timing/sample support,
 * evidence writing, and the shared research-artifact writer. Historical single-file
 * digests (entrypoint only) belong to the unversioned scope and are never relabelled.
 */
internal val HARNESS_FILES: List<String> = listOf(
    "core/src/research/kotlin/com/dungeonMaster/terrainresearch/Phase3A4bBenchmarkEvidence.kt",
    "core/src/research/kotlin/com/dungeonMaster/terrainresearch/Phase3A4bBenchmarkSupport.kt",
    "core/src/research/kotlin/com/dungeonMaster/terrainresearch/Phase3A4bHarnessIdentity.kt",
    "core/src/research/kotlin/com/dungeonMaster/terrainresearch/Phase3A4bRuntimeBenchmark.kt",
    "core/src/research/kotlin/com/dungeonMaster/terrainresearch/ResearchArtifactExport.kt"
).sorted()

internal fun harnessDigest(root: File): String? {
    val digests = mutableListOf<Pair<String, String>>()
    for (rel in HARNESS_FILES) {
        val file = File(root, rel)
        if (!file.isFile) return null
        val bytes = file.readBytes()
        val hex = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        digests += rel to "$rel\u0000${bytes.size}\u0000$hex\n"
    }
    val framed = digests.joinToString("") { it.second }.toByteArray(Charsets.UTF_8)
    return MessageDigest.getInstance("SHA-256").digest(framed).joinToString("") { "%02x".format(it) }
}

internal fun harnessIdentity(): Pair<String, String> {
    val root = generateSequence(File(System.getProperty("user.dir")).canonicalFile) { it.parentFile }
        .firstOrNull { File(it, "settings.gradle").isFile && File(it, HARNESS_FILES[0]).isFile }
    val local = root?.let(::harnessDigest)
    val external = System.getProperty("terrain.benchmark.harnessSha256")?.takeIf { it.isNotBlank() }
    if (external != null) {
        require(local == null || local == external) {
            "Externally supplied terrain.benchmark.harnessSha256 does not match the local v2 harness identity"
        }
        return external to if (local != null) "external-verified" else "external"
    }
    return (local ?: "UNAVAILABLE") to if (local != null) "local" else "unavailable"
}

