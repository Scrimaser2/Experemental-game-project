package com.dungeonMaster.terrainresearch

import java.io.File
import java.nio.file.Files
import java.security.MessageDigest

/**
 * One Git command result: a failure is never confused with empty successful output.
 */
internal sealed interface ReplayGitResult {
    data class Success(val stdout: String) : ReplayGitResult
    data class Failure(val command: String) : ReplayGitResult
}

/** Narrow seam over Git invocation so capture failure semantics are testable without a real repository. */
internal fun interface ReplayGit {
    fun run(directory: File?, args: List<String>): ReplayGitResult
}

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

        fun capture(): ReplayProvenance = capture(SystemReplayGit, ::readTrackedFile)

        /** A tracked source must be a readable regular file; symlinks are not followed. */
        internal fun readTrackedFile(file: File): ByteArray? =
            if (!file.isFile || Files.isSymbolicLink(file.toPath())) null else file.readBytes()

        /**
         * Actual capture logic with an explicit Git/file seam. Every command result is
         * typed: a failed or malformed `rev-parse`, `status` or `ls-files` yields
         * [STATUS_NOT_VERIFIED], never a clean identity. An empty tracked inventory is
         * not a valid source scope either.
         */
        internal fun capture(git: ReplayGit, readFile: (File) -> ByteArray?): ReplayProvenance {
            val snapshot = gitSnapshot(git)
            val (files, filesComplete) = readTrackedFiles(snapshot.root, snapshot.tracked, readFile)
            val complete = filesComplete && snapshot.revision != null &&
                snapshot.tree != null && snapshot.status != null
            val identityStatus = when {
                !complete -> STATUS_NOT_VERIFIED
                snapshot.status.isNullOrEmpty() -> STATUS_CLEAN_VERIFIED
                else -> STATUS_DIRTY
            }
            val legacyContents = LEGACY_PATHS.associateWith { path ->
                File(path).takeIf { it.isFile }?.readBytes()
            }
            val statusForDigest = snapshot.status ?: GIT_STATUS_UNAVAILABLE
            return ReplayProvenance(
                sourceRevision = snapshot.revision ?: UNKNOWN,
                dirtyWorktreeFingerprint = legacyFingerprint(legacyContents),
                sourceTreeId = snapshot.tree ?: UNKNOWN,
                sourceIdentityStatus = identityStatus,
                worktreeStatusSha256 = sha256Hex(statusForDigest.toByteArray(Charsets.UTF_8)),
                sourceFiles = files,
                sourceManifestSha256 = canonicalManifestDigest(files)
            )
        }

        private data class GitSnapshot(
            val root: File?,
            val revision: String?,
            val tree: String?,
            val status: String?,
            val tracked: List<String>?
        )

        /** Runs each Git command once; failures stay null and are never folded into empty output. */
        private fun gitSnapshot(git: ReplayGit): GitSnapshot {
            val root = gitText(git, null, "rev-parse", "--show-toplevel")
                ?.trim()?.takeIf { it.isNotEmpty() }?.let(::File)
            val revision = root?.let { gitText(git, it, "rev-parse", "HEAD")?.trim() }
                ?.takeIf { HEX40.matches(it) }
            val tree = root?.let { gitText(git, it, "rev-parse", "HEAD^{tree}")?.trim() }
                ?.takeIf { HEX40.matches(it) }
            val status = root?.let {
                gitText(git, it, "status", "--porcelain=v1", "--untracked-files=all")
            }
            val tracked = root?.let { gitText(git, it, "ls-files", "-z", "--full-name") }
                ?.split('\u0000')?.filter { it.isNotEmpty() }
            return GitSnapshot(root, revision, tree, status, tracked)
        }

        private fun readTrackedFiles(
            root: File?,
            tracked: List<String>?,
            readFile: (File) -> ByteArray?
        ): Pair<List<SourceFile>, Boolean> {
            var complete = root != null && !tracked.isNullOrEmpty()
            val files = mutableListOf<SourceFile>()
            for (path in tracked.orEmpty().sortedWith(UTF8_PATH_ORDER)) {
                val bytes = readFile(File(root!!, path))
                if (bytes == null) complete = false else files += SourceFile(path, bytes.size.toLong(), sha256Hex(bytes))
            }
            return files to complete
        }

        /** Successful stdout or null for a failed command; empty successful output stays "". */
        private fun gitText(git: ReplayGit, directory: File?, vararg args: String): String? =
            (git.run(directory, args.toList()) as? ReplayGitResult.Success)?.stdout

        internal object SystemReplayGit : ReplayGit {
            override fun run(directory: File?, args: List<String>): ReplayGitResult = runCatching {
                val builder = ProcessBuilder(listOf("git") + args)
                if (directory != null) builder.directory(directory)
                val process = builder.start()
                val output = process.inputStream.readBytes()
                if (process.waitFor() == 0) {
                    ReplayGitResult.Success(String(output, Charsets.UTF_8))
                } else {
                    ReplayGitResult.Failure("git ${args.joinToString(" ")}")
                }
            }.getOrElse { ReplayGitResult.Failure("git ${args.joinToString(" ")}") }
        }

        private val HEX40 = Regex("^[0-9a-f]{40}$")
        private const val GIT_STATUS_UNAVAILABLE = "GIT_STATUS_UNAVAILABLE"

        /** Canonical path order: unsigned UTF-8 bytes, matching the Python verifier. */
        internal val UTF8_PATH_ORDER: Comparator<String> = Comparator { a, b ->
            val ab = a.toByteArray(Charsets.UTF_8)
            val bb = b.toByteArray(Charsets.UTF_8)
            val common = minOf(ab.size, bb.size)
            var index = 0
            while (index < common) {
                val cmp = (ab[index].toInt() and 0xFF).compareTo(bb[index].toInt() and 0xFF)
                if (cmp != 0) return@Comparator cmp
                index++
            }
            ab.size.compareTo(bb.size)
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
            contentsByPath.entries.sortedWith(compareBy(UTF8_PATH_ORDER) { it.key }).map { (path, bytes) ->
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
            files.sortedWith(compareBy(UTF8_PATH_ORDER) { it.path }).forEach { file ->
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
    }
}
