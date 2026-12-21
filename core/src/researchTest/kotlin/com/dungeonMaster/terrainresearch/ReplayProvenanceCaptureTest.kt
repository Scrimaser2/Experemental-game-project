package com.dungeonMaster.terrainresearch

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assumptions
import org.junit.jupiter.api.Test
import java.io.File
import java.nio.file.Files

class ReplayProvenanceCaptureTest {
    private val root = File("/repo")
    private val revision = "1".repeat(40)
    private val treeId = "2".repeat(40)

    private fun fakeGit(
        rootResult: ReplayGitResult = ReplayGitResult.Success(root.absolutePath + "\n"),
        revisionResult: ReplayGitResult = ReplayGitResult.Success(revision + "\n"),
        treeResult: ReplayGitResult = ReplayGitResult.Success(treeId + "\n"),
        statusResult: ReplayGitResult = ReplayGitResult.Success(""),
        trackedResult: ReplayGitResult = ReplayGitResult.Success("a.kt\u0000b.kt\u0000")
    ) = ReplayGit { _, args ->
        when (args) {
            listOf("rev-parse", "--show-toplevel") -> rootResult
            listOf("rev-parse", "HEAD") -> revisionResult
            listOf("rev-parse", "HEAD^{tree}") -> treeResult
            listOf("status", "--porcelain=v1", "--untracked-files=all") -> statusResult
            listOf("ls-files", "-z", "--full-name") -> trackedResult
            else -> ReplayGitResult.Failure("unexpected git $args")
        }
    }

    private val readable: (File) -> ByteArray? = { "content-${it.name}".toByteArray() }

    @Test
    fun `root command failure is not verified`() {
        val p = ReplayProvenance.capture(fakeGit(rootResult = ReplayGitResult.Failure("rev-parse")), readable)
        assertEquals(ReplayProvenance.STATUS_NOT_VERIFIED, p.sourceIdentityStatus)
        assertEquals(ReplayProvenance.UNKNOWN, p.sourceRevision)
        assertTrue(!p.clean)
    }

    @Test
    fun `failed status command never means clean`() {
        val p = ReplayProvenance.capture(fakeGit(statusResult = ReplayGitResult.Failure("status")), readable)
        assertEquals(ReplayProvenance.STATUS_NOT_VERIFIED, p.sourceIdentityStatus)
        assertNotEquals(ReplayProvenance.sha256Hex(ByteArray(0)), p.worktreeStatusSha256)
    }

    @Test
    fun `successful empty status is clean and nonempty status is dirty`() {
        val clean = ReplayProvenance.capture(fakeGit(statusResult = ReplayGitResult.Success("")), readable)
        assertEquals(ReplayProvenance.STATUS_CLEAN_VERIFIED, clean.sourceIdentityStatus)
        assertEquals(revision, clean.sourceRevision)
        assertEquals(treeId, clean.sourceTreeId)
        assertEquals(2, clean.sourceFiles.size)
        val dirty = ReplayProvenance.capture(
            fakeGit(statusResult = ReplayGitResult.Success(" M core/ReplayDriver.kt\n")), readable)
        assertEquals(ReplayProvenance.STATUS_DIRTY, dirty.sourceIdentityStatus)
        assertTrue(!dirty.clean)
    }

    @Test
    fun `tracked inventory failure or empty inventory is not verified`() {
        val failed = ReplayProvenance.capture(
            fakeGit(trackedResult = ReplayGitResult.Failure("ls-files")), readable)
        assertEquals(ReplayProvenance.STATUS_NOT_VERIFIED, failed.sourceIdentityStatus)
        val empty = ReplayProvenance.capture(
            fakeGit(trackedResult = ReplayGitResult.Success("")), readable)
        assertEquals(ReplayProvenance.STATUS_NOT_VERIFIED, empty.sourceIdentityStatus)
    }

    @Test
    fun `malformed revision or tree is not verified`() {
        val badRevision = ReplayProvenance.capture(
            fakeGit(revisionResult = ReplayGitResult.Success("not-a-sha\n")), readable)
        assertEquals(ReplayProvenance.STATUS_NOT_VERIFIED, badRevision.sourceIdentityStatus)
        val badTree = ReplayProvenance.capture(
            fakeGit(treeResult = ReplayGitResult.Success("XYZ\n")), readable)
        assertEquals(ReplayProvenance.STATUS_NOT_VERIFIED, badTree.sourceIdentityStatus)
    }

    @Test
    fun `missing unreadable or symlink source is not verified`() {
        val missing = ReplayProvenance.capture(fakeGit()) { null }
        assertEquals(ReplayProvenance.STATUS_NOT_VERIFIED, missing.sourceIdentityStatus)
        val dir = Files.createTempDirectory("replay-prov").toFile()
        val target = dir.resolve("target.kt").apply { writeText("x") }
        val link = dir.resolve("link.kt")
        Files.createSymbolicLink(link.toPath(), target.toPath())
        assertNull(ReplayProvenance.readTrackedFile(link))
        assertNull(ReplayProvenance.readTrackedFile(dir.resolve("absent.kt")))
        assertEquals("x", String(ReplayProvenance.readTrackedFile(target)!!))
    }

    private fun git(repo: File, vararg args: String): Pair<Int, String> {
        val process = ProcessBuilder(listOf("git") + args).directory(repo).start()
        val out = process.inputStream.readBytes()
        val err = process.errorStream.readBytes()
        val code = process.waitFor()
        return code to String(out + err, Charsets.UTF_8)
    }

    private fun realGit(repo: File) = ReplayGit { _, args ->
        val (code, out) = git(repo, *args.toTypedArray())
        if (code == 0) ReplayGitResult.Success(out) else ReplayGitResult.Failure("git $args")
    }

    @Test
    fun `actual tracked collaborator mutation is observed and capture preserves status`() {
        val repo = Files.createTempDirectory("replay-real-git").toFile()
        assertEquals(0, git(repo, "init", "-q").first)
        git(repo, "config", "user.email", "t@example.invalid")
        git(repo, "config", "user.name", "test")
        repo.resolve("Tracked.kt").writeText("one")
        assertEquals(0, git(repo, "add", "Tracked.kt").first)
        assertEquals(0, git(repo, "commit", "-q", "-m", "init").first)
        val gitSeam = realGit(repo)
        val before = ReplayProvenance.capture(gitSeam, ReplayProvenance::readTrackedFile)
        assertEquals(ReplayProvenance.STATUS_CLEAN_VERIFIED, before.sourceIdentityStatus)
        val statusBefore = git(repo, "status", "--porcelain=v1", "--untracked-files=all").second
        repo.resolve("Tracked.kt").writeText("two")
        val after = ReplayProvenance.capture(gitSeam, ReplayProvenance::readTrackedFile)
        assertEquals(ReplayProvenance.STATUS_DIRTY, after.sourceIdentityStatus)
        assertNotEquals(before.sourceManifestSha256, after.sourceManifestSha256)
        val statusAfter = git(repo, "status", "--porcelain=v1", "--untracked-files=all").second
        assertEquals(" M Tracked.kt\n", statusAfter)
        assertEquals(statusBefore, "")
    }

    private fun python(vararg lines: String): String {
        val process = ProcessBuilder(listOf("python3", "-c", lines.joinToString("\n")))
            .redirectErrorStream(true).start()
        val out = process.inputStream.readBytes()
        process.waitFor()
        return String(out, Charsets.UTF_8)
    }

    @Test
    fun `canonical digest matches independent python framing`() {
        Assumptions.assumeTrue(runCatching { python("print(1)") }.getOrDefault("").trim() == "1")
        val entries = listOf(
            ReplayProvenance.SourceFile("b/\u00e9.kt", 3, ReplayProvenance.sha256Hex("abc".toByteArray())),
            ReplayProvenance.SourceFile("a.kt", 0, ReplayProvenance.sha256Hex(ByteArray(0))),
            ReplayProvenance.SourceFile("c/\uD834\uDD1E.kt", 1, ReplayProvenance.sha256Hex("z".toByteArray()))
        )
        val payload = entries.joinToString(",", "[", "]") {
            """{"path":"${it.path.replace("\\", "\\\\")}","size":${it.size},"sha256":"${it.sha256}"}"""
        }
        val script = """
            import hashlib, json
            entries = json.loads('''$payload''')
            d = hashlib.sha256()
            for e in sorted(entries, key=lambda e: e["path"].encode("utf-8")):
                d.update(e["path"].encode("utf-8")); d.update(b"\0")
                d.update(str(e["size"]).encode("ascii")); d.update(b"\0")
                d.update(bytes.fromhex(e["sha256"])); d.update(b"\n")
            print(d.hexdigest())
        """.trimIndent()
        val independent = python(script).trim()
        assertEquals(64, independent.length)
        assertEquals(independent, ReplayProvenance.canonicalManifestDigest(entries))
    }

    @Test
    fun `canonical order is utf8 byte order not utf16`() {
        val halfwidth = "\uFF61"
        val music = "\uD834\uDD1E"
        assertTrue(halfwidth > music)  // natural String (UTF-16 code unit) order
        assertTrue(ReplayProvenance.UTF8_PATH_ORDER.compare(halfwidth, music) < 0)
    }
}
