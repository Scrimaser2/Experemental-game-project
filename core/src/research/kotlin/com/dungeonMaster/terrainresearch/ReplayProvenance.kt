package com.dungeonMaster.terrainresearch

import java.io.File
import java.nio.file.Files
import java.security.MessageDigest

/**
 * Source identity recorded by a replay run.
 *
 * Two layers are kept deliberately separate. The legacy fields ([sourceRevision] and
 * [dirtyWorktreeFingerprint]) preserve the historical checkpoint schema and algorithm
 * exactly; the legacy fingerprint is NOT a complete source identity (three of its four
 * fixed paths no longer exist and no Replay collaborator is covered). The v2 identity
 * (commit, Git tree, clean/dirty classification and a canonical SHA-256 manifest over
 * every tracked file, emitted as `replay-source-identity.json`) is the layer a verifier
 * must recompute independently. A dirty or unverifiable worktree is reported as such
 * and must never be presented as a clean verified identity.
 */
internal class ReplayProvenance(
    val sourceRevision: String,
    val dirtyWorktreeFingerprint: String,
    val sourceTreeId: String,
    val sourceIdentityStatus: String,
    val worktreeStatusSha256: String,
    val sourceFiles: List<SourceFile>,
    val sourceManifestSha256: String
) {
    internal data class SourceFile(val path: String, val size: Long, val sha256: String)

    val clean: Boolean get() = sourceIdentityStatus == STATUS_CLEAN_VERIFIED

    /** Canonical v2 sidecar JSON (sorted keys are not required; framing is fixed). */
    fun sidecarJson(): String {
        val out = StringBuilder()
        out.append("{\n")
        out.append("  \"schema\": \"").append(SCHEMA).append("\",\n")
        out.append("  \"schema_version\": 2,\n")
        out.append("  \"commit\": \"").append(jsonEscape(sourceRevision)).append("\",\n")
        out.append("  \"tree\": \"").append(jsonEscape(sourceTreeId)).append("\",\n")
        out.append("  \"clean\": ").append(clean).append(",\n")
        out.append("  \"source_identity_status\": \"").append(sourceIdentityStatus).append("\",\n")
        out.append("  \"source_scope\": \"").append(SOURCE_SCOPE).append("\",\n")
        out.append("  \"source_manifest_sha256\": \"").append(sourceManifestSha256).append("\",\n")
        out.append("  \"file_count\": ").append(sourceFiles.size).append(",\n")
        out.append("  \"worktree_status_sha256\": \"").append(worktreeStatusSha256).append("\",\n")
        out.append("  \"legacy_dirty_worktree_fingerprint\": \"").append(dirtyWorktreeFingerprint).append("\",\n")
        out.append("  \"files\": [")
        sourceFiles.forEachIndexed { index, file ->
            if (index > 0) out.append(",")
            out.append("\n    {\"path\": \"").append(jsonEscape(file.path))
                .append("\", \"size\": ").append(file.size)
                .append(", \"sha256\": \"").append(file.sha256).append("\"}")
        }
        if (sourceFiles.isNotEmpty()) out.append("\n  ")
        out.append("]\n}\n")
        return out.toString()
    }

    companion object {
        const val SCHEMA = "replay-source-identity-v2"
        const val SOURCE_SCOPE = "git-tracked-all-v1"
        const val STATUS_CLEAN_VERIFIED = "CLEAN_VERIFIED"
        const val STATUS_DIRTY = "DIRTY"
        const val STATUS_NOT_VERIFIED = "NOT_VERIFIED"
        const val UNKNOWN = "UNKNOWN_REVISION"

        /** Historical fixed path list; preserved verbatim by the legacy fingerprint. */
        internal val LEGACY_PATHS = listOf(
            "core/src/main/kotlin/com/dungeonMaster/terrainresearch/RegionalLakeShoreline.kt",
            "core/src/main/kotlin/com/dungeonMaster/terrainresearch/RegionalTerrainGenerator.kt",
            "core/src/main/kotlin/com/dungeonMaster/terrainresearch/TerrainHierarchyPhase3A2bReplay.kt",
            "core/src/main/kotlin/com/dungeonMaster/terrainresearch/IndependentLakeWaterBalance.kt"
        )

        fun capture(): ReplayProvenance {
            val root = git(null, "rev-parse", "--show-toplevel")?.trim()?.let(::File)
            val revision = root?.let { git(it, "rev-parse", "HEAD")?.trim() } ?: UNKNOWN
            val tree = root?.let { git(it, "rev-parse", "HEAD^{tree}")?.trim() } ?: UNKNOWN
            val status = root?.let { git(it, "status", "--porcelain=v1", "--untracked-files=all") } ?: ""
            val tracked = root?.let { git(it, "ls-files", "-z", "--full-name") }
                ?.split('\u0000')?.filter { it.isNotEmpty() } ?: emptyList()
            val files = mutableListOf<SourceFile>()
            var complete = root != null
            for (path in tracked.sorted()) {
                val sizes = trackedFile(root!!, path)
                if (sizes == null) complete = false else files += sizes
            }
            val identityStatus = when {
                !complete -> STATUS_NOT_VERIFIED
                status.isEmpty() -> STATUS_CLEAN_VERIFIED
                else -> STATUS_DIRTY
            }
            val legacyContents = LEGACY_PATHS.associateWith { path ->
                File(path).takeIf { it.isFile }?.readBytes()
            }
            return ReplayProvenance(
                sourceRevision = revision,
                dirtyWorktreeFingerprint = legacyFingerprint(legacyContents),
                sourceTreeId = tree,
                sourceIdentityStatus = identityStatus,
                worktreeStatusSha256 = sha256Hex(status.toByteArray(Charsets.UTF_8)),
                sourceFiles = files,
                sourceManifestSha256 = canonicalManifestDigest(files)
            )
        }

        private fun trackedFile(root: File, path: String): SourceFile? {
            val file = File(root, path)
            if (!file.isFile || Files.isSymbolicLink(file.toPath())) return null
            val bytes = file.readBytes()
            return SourceFile(path, bytes.size.toLong(), sha256Hex(bytes))
        }

        /** Historical algorithm, unchanged: fixed paths in order, content when present. */
        internal fun legacyFingerprint(contentsByPath: Map<String, ByteArray?>): String {
            val digest = MessageDigest.getInstance("SHA-256")
            LEGACY_PATHS.forEach { path ->
                digest.update(path.toByteArray(Charsets.UTF_8))
                contentsByPath[path]?.let { digest.update(it) }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }

        internal fun manifestEntries(contentsByPath: Map<String, ByteArray>): List<SourceFile> =
            contentsByPath.entries.sortedBy { it.key }.map { (path, bytes) ->
                SourceFile(path, bytes.size.toLong(), sha256Hex(bytes))
            }

        /**
         * Canonical manifest digest: entries sorted by path, framed as
         * path UTF-8 bytes, 0x00, decimal size, 0x00, raw file-digest bytes, LF.
         * The Python verifier in tools/research/compare_artifacts.py recomputes
         * exactly this framing.
         */
        internal fun canonicalManifestDigest(files: List<SourceFile>): String {
            val digest = MessageDigest.getInstance("SHA-256")
            files.sortedBy { it.path }.forEach { file ->
                digest.update(file.path.toByteArray(Charsets.UTF_8))
                digest.update(byteArrayOf(0))
                digest.update(file.size.toString().toByteArray(Charsets.UTF_8))
                digest.update(byteArrayOf(0))
                digest.update(hexToBytes(file.sha256))
                digest.update(byteArrayOf('\n'.code.toByte()))
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }

        internal fun sha256Hex(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

        private fun hexToBytes(hex: String): ByteArray =
            ByteArray(hex.length / 2) { i -> hex.substring(i * 2, i * 2 + 2).toInt(16).toByte() }

        private fun jsonEscape(value: String): String = value
            .replace("\\", "\\\\").replace("\"", "\\\"")
            .replace("\n", "\\n").replace("\r", "\\r")

        private fun git(directory: File?, vararg args: String): String? = runCatching {
            val builder = ProcessBuilder(listOf("git") + args.toList())
            if (directory != null) builder.directory(directory)
            val process = builder.start()
            val output = process.inputStream.readBytes()
            if (process.waitFor() == 0) String(output, Charsets.UTF_8) else null
        }.getOrNull()
    }
}
