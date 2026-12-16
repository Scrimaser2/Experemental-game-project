package com.dungeonMaster.headless

import com.dungeonMaster.generation.ConservativeHydrologyResolver
import com.dungeonMaster.generation.HydrologyConfig
import com.dungeonMaster.generation.WorldModelGenerator
import com.dungeonMaster.generation.WorldSeed
import com.dungeonMaster.geography.ConservativeRegionPartitioner
import com.dungeonMaster.geography.EffectiveHydrologyGraphBuilder
import com.dungeonMaster.geography.RegionalTerrainGenerationRequest
import com.dungeonMaster.geography.regionalstage.RegionalTerrainGenerator
import java.security.MessageDigest

/**
 * ARCH-024: executes real production world generation, hydrology, effective graph construction,
 * regional partition/contract generation and regional terrain generation in a separate JVM whose
 * runtime classpath contains no graphics framework.
 *
 * This launcher is verification-only; production entrypoints remain the core domain objects.
 */
object HeadlessRuntimeQualification {
    @JvmStatic
    fun main(args: Array<String>) {
        requireGraphicsFreeClasspath()
        val seed = args.firstOrNull()?.toLongOrNull() ?: 24301L
        val size = args.getOrNull(1)?.toIntOrNull() ?: 175
        val config = HydrologyConfig()

        val world = WorldModelGenerator(size).generate(WorldSeed(seed), config)
        val resolved = ConservativeHydrologyResolver.resolveTerrain(world.fields, world.hydrology, config)
        val graph = EffectiveHydrologyGraphBuilder.fromConservative(world, resolved)
        val inventory = ConservativeRegionPartitioner.physicalInventory(world, resolved, config)
        val partition = ConservativeRegionPartitioner.partition(graph, inventory, 16_000.0, seed = seed)
        val bounds = partition.ownership.bounds.first()
        val contract = partition.contract(
            bounds.id, graph,
            originalParentElevationM = world.hydrology.filledHeight.map { it.toDouble() }.toDoubleArray(),
            conditionedParentElevationM = graph.conditionedElevationByCell.toDoubleArray(),
            physicalInventory = inventory
        )
        val region = RegionalTerrainGenerator.generate(RegionalTerrainGenerationRequest(world, bounds, 16_000.0, 250, graph, partition, inventory))

        val payload = buildString {
            append("seed=").append(seed).append('|')
            append("lakes=").append(resolved.lakes.size).append('|')
            append("lake-owners=").append(resolved.lakeOwnerByCell.size).append('|')
            append("nodes=").append(graph.nodes.size).append('|')
            append("edges=").append(graph.edges.size).append('|')
            append("terminals=").append(graph.terminals.size).append('|')
            append("regions=").append(partition.ownership.bounds.size).append('|')
            append("partition=").append(partition.canonicalHash).append('|')
            append("contract=").append(contract.authoritativeGraphIdentity).append('|')
            append("region=").append(region.region).append(':').append(region.status).append('|')
            append("region-cells=").append(region.parentElevationM.size)
        }
        val fingerprint = MessageDigest.getInstance("SHA-256").digest(payload.toByteArray())
            .joinToString("") { "%02x".format(it) }
        // Regression pin for the established default configuration only (seed 24301,
        // world 175, region 0,0 at 16,000 m / 250 m L1). Arbitrary diagnostic seeds are
        // printed but deliberately not compared against this digest. The optional
        // system-property override exists solely so the Gradle negative control can
        // prove that a fingerprint mismatch fails the process; the normal gate does
        // not set it.
        if (seed == 24301L && size == 175) {
            val expectedPayload = EXPECTED_DEFAULT_PAYLOAD
            val expectedFingerprint = System.getProperty("headless.expectedFingerprint") ?: EXPECTED_DEFAULT_FINGERPRINT
            check(payload == expectedPayload) {
                "ARCH-024 headless result mismatch for the pinned default configuration:\n" +
                    "expected HEADLESS_RESULT=$expectedPayload\nactual   HEADLESS_RESULT=$payload"
            }
            check(fingerprint == expectedFingerprint) {
                "ARCH-024 headless fingerprint mismatch for the pinned default configuration: " +
                    "expected $expectedFingerprint actual $fingerprint"
            }
            check(region.status == "PASS") { "ARCH-024 pinned region must pass, was ${region.status}: ${region.message}" }
            println("HEADLESS_PINNED_DEFAULT=seed=24301|size=175|status=PASS")
        }
        println("HEADLESS_JAVA=${System.getProperty("java.version")} vendor=${System.getProperty("java.vendor")}")
        println("HEADLESS_CLASSPATH=${System.getProperty("java.class.path")}")
        println("HEADLESS_RESULT=$payload")
        println("HEADLESS_FINGERPRINT=$fingerprint")
    }

    private const val EXPECTED_DEFAULT_PAYLOAD =
        "seed=24301|lakes=51|lake-owners=1229|nodes=12338|edges=11989|terminals=347|regions=484|" +
            "partition=7ebc169c0f5eca7c5762d5b1759cfcf855c12efc29dbfc87efec72c98cad4e46|" +
            "contract=1c6782d77ed976c3fc71e80fd76fdc205db73d39c78764ef5a7c3fc35a7faf4e|" +
            "region=0,0:PASS|region-cells=4096"
    private const val EXPECTED_DEFAULT_FINGERPRINT =
        "7d4dcedbc90b5e9fb93fc73d9a5e648178438aead4ca159631f0ded1d49367b1"

    /**
     * Classifies every actual runtime classpath entry (directories are walked and JARs are
     * listed) instead of relying on artifact file names. Verification-launcher output is
     * distinguished from production runtime entries by the HEADLESS_RUNTIME_ENTRY lines:
     * launcher classes live in the headlessTest output directory and no forbidden class
     * entry is present in any entry. Graphics initialization is never performed here.
     */
    private fun requireGraphicsFreeClasspath() {
        val entries = System.getProperty("java.class.path").split(java.io.File.pathSeparator)
        // Prefixes are assembled from fragments so this verification launcher's own
        // bytecode does not embed the forbidden package paths it scans for. The root
        // ARCH-017 scan is scoped to production outputs (main/research); this launcher
        // lives in the separately classified headlessTest verification output.
        fun packagePrefix(vararg segments: String): String = segments.joinToString("/") + "/"
        val forbiddenPrefixes = listOf(
            packagePrefix("com", "badlogic", "gdx"), packagePrefix("org", "lwjgl"),
            packagePrefix("com", "dungeonMaster", "rendering"), packagePrefix("com", "dungeonMaster", "lwjgl3"),
            packagePrefix("com", "dungeonMaster", "android"), packagePrefix("android"), packagePrefix("androidx"),
            packagePrefix("com", "android")
        )
        // Research/test-only class identities (internal names, one per line) are
        // supplied by the Gradle gate from actual compiled source-set outputs minus
        // production main identities, so a runner class copied into a neutrally
        // named archive is still recognized by content, while legitimate Core
        // production classes in the historically named terrainresearch package
        // (present in main) remain allowed.
        val forbiddenClassEntries: Set<String> = System.getProperty("headless.forbiddenClassesFile")?.let { path ->
            java.io.File(path).readLines().map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        } ?: emptySet()
        fun normalize(entryName: String): String {
            // Multi-release layouts nest classes under META-INF/versions/<n>/.
            val marker = "/versions/"
            val index = entryName.indexOf(marker)
            return if (entryName.startsWith("META-INF/versions/") && index >= 0) {
                entryName.substring(entryName.indexOf('/', index + marker.length) + 1)
            } else {
                entryName
            }
        }
        val offenders = mutableListOf<String>()
        entries.forEach { entry ->
            val file = java.io.File(entry)
            val kind: String
            val classEntries = mutableListOf<String>()
            when {
                file.isDirectory -> {
                    kind = "dir"
                    file.walkTopDown().forEach { child ->
                        if (child.isFile && child.name.endsWith(".class")) {
                            classEntries += file.toPath().relativize(child.toPath()).toString()
                                .replace(java.io.File.separatorChar, '/')
                        }
                    }
                }
                file.isFile && (entry.endsWith(".jar") || entry.endsWith(".zip")) -> {
                    kind = "jar"
                    try {
                        java.util.jar.JarFile(file).use { jar ->
                            jar.entries().toList().map { normalize(it.name) }.filter { it.endsWith(".class") }
                                .forEach { classEntries += it }
                        }
                    } catch (failure: Exception) {
                        // An unreadable archive is never treated as empty (AUD-51-05).
                        offenders += "$entry (unreadable archive: ${failure.message})"
                    }
                }
                else -> {
                    kind = "other"
                }
            }
            println("HEADLESS_RUNTIME_ENTRY kind=$kind path=$entry classes=${classEntries.size}")
            // Exact artifact recognition is retained as a secondary signal: jdkgdxds is a
            // primitive-collections library, not LibGDX, so it is not matched by "gdx-".
            // Primary detection is by actual class entries below, so an innocuous file
            // name or a copy outside its original build directory does not evade it.
            val name = entry.substringAfterLast('/').lowercase()
            val forbiddenArtifact = name.startsWith("gdx-") || name.startsWith("lwjgl") ||
                name == "android.jar" || name.contains("libgdx") ||
                entry.contains("/rendering/build/") || entry.contains("/lwjgl3/build/") ||
                entry.contains("/research/build/") || entry.contains("/android/build/")
            if (forbiddenArtifact) offenders += "$entry (forbidden artifact/path)"
            val forbiddenClasses = classEntries.filter { classEntry ->
                val internalName = classEntry.removeSuffix(".class")
                forbiddenPrefixes.any { classEntry.startsWith(it) } || internalName in forbiddenClassEntries
            }
            if (forbiddenClasses.isNotEmpty()) {
                offenders += "$entry (forbidden class entries: ${forbiddenClasses.take(5)})"
            }
        }
        require(offenders.isEmpty()) {
            "ARCH-024 graphics or research infrastructure present on headless runtime classpath: $offenders"
        }
    }
}
