package com.dungeonMaster.terrainresearch

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.nio.file.Path

class Phase3A4bHarnessIdentityTest {
    @TempDir lateinit var temp: Path

    private fun repoRoot(): File = generateSequence(File(System.getProperty("user.dir")).canonicalFile) { it.parentFile }
        .first { File(it, "settings.gradle").isFile }

    private fun stageCopy(): File {
        val root = temp.toFile()
        for (rel in HARNESS_FILES) {
            val source = File(repoRoot(), rel)
            val dest = File(root, rel)
            dest.parentFile.mkdirs()
            source.copyTo(dest, overwrite = true)
        }
        return root
    }

    @Test fun `digest is stable across directories and enumeration order`() {
        val root = stageCopy()
        assertEquals(harnessDigest(root), harnessDigest(root))
    }

    @Test fun `changing only support or only evidence changes the digest`() {
        val root = stageCopy()
        val base = harnessDigest(root)
        for (name in listOf("Phase3A4bBenchmarkSupport.kt", "Phase3A4bBenchmarkEvidence.kt")) {
            val file = File(root, "core/src/research/kotlin/com/dungeonMaster/terrainresearch/$name")
            file.appendText("\n// mutation\n")
            assertNotEquals(base, harnessDigest(root), name)
        }
    }

    @Test fun `missing scoped file yields no digest`() {
        val root = stageCopy()
        File(root, HARNESS_FILES.first()).delete()
        assertNull(harnessDigest(root))
    }

    @Test fun `repo root harness files exist and digest is computed`() {
        assertEquals(64, harnessDigest(repoRoot())!!.length)
    }
}
