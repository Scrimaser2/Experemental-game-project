package com.dungeonMaster.terrainresearch

import com.dungeonMaster.generation.NoiseFields
import com.dungeonMaster.generation.WorldSeed
import com.dungeonMaster.generation.TerrainClimateMode
import com.dungeonMaster.generation.TerrainNoiseConfig
import com.dungeonMaster.terrainresearch.flow.DInfinityFlowRouter
import com.dungeonMaster.terrainresearch.flow.DInfinityReferenceRouter
import com.dungeonMaster.terrainresearch.flow.FractionalFlow
import org.junit.jupiter.api.Test
import java.io.File
import java.nio.ByteBuffer
import java.security.MessageDigest
import kotlin.math.cos
import kotlin.math.sin

/**
 * Observation-only raw-bit harness for D-infinity (Phase 3B.4a.5.4.3, section 7).
 *
 * This exact source is copied into isolated worktrees at the independent pre-5.4
 * research reference 1790b30 and into the final candidate; it only observes public
 * router outputs and emits them with explicit raw-bit encoding. It never feeds the
 * reference implementation into the optimized one or vice versa.
 *
 * Grammar (UTF-8, LF, one record per line, flows in emitted list order):
 *   CASE <id> origin=<origin> size=<n> input_sha256=<hex64> input_unchanged=<bool>
 *   OPT <from> <recvA|-> <recvB|-> <weightA:16hex> <weightB:16hex> <dir:16hex|-> <slope:16hex> <terminal|->
 *   REF ... (same fields, independent reference router)
 *   ACCDIGEST <id> <hex64>   (canonical accumulation digest, see accumulationDigest)
 *   ACC <cell> <16hex>       (only for size <= 32 cases)
 *   TOPO <comma-separated topological order> (only for size <= 32 cases)
 *   BALANCE <id> <total:16hex> <mapExit:16hex> <closedSink:16hex> <residual:16hex> <outlet:16hex>
 *   INVALID <id> REJECTED <exceptionSimpleName> input_unchanged=<bool>
 * Double tokens are Double.doubleToRawLongBits as 16 lowercase hex digits (two's
 * complement); no NaN canonicalization, no decimal rounding, no reordering.
 * Input digest framing: per cell in index order, Float.floatToRawIntBits (int32 BE),
 * land byte (0/1), flatRank (int32 BE); then per runoff cell doubleToRawLongBits (int64 BE).
 * Accumulation digest framing: per cell in index order, raw-bit int64 BE of the
 * accumulated value, then topologicalOrder ints (int32 BE), then the four FlowBalance
 * raw-bit int64 BE values and outletVolume.
 */
class DInfinityRawBitObservationTest {

    private data class CaseInput(
        val id: String,
        val origin: String,
        val size: Int,
        val height: FloatArray,
        val land: BooleanArray,
        val flatRank: IntArray,
        val runoff: DoubleArray
    )

    private fun hex64(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun bits(value: Double): String = "%016x".format(java.lang.Double.doubleToRawLongBits(value))

    private fun inputDigest(case: CaseInput): String {
        val buffer = ByteBuffer.allocate(case.height.size * 9 + case.runoff.size * 8)
        for (i in case.height.indices) {
            buffer.putInt(java.lang.Float.floatToRawIntBits(case.height[i]))
            buffer.put((if (case.land[i]) 1 else 0).toByte())
            buffer.putInt(case.flatRank[i])
        }
        case.runoff.forEach { buffer.putLong(java.lang.Double.doubleToRawLongBits(it)) }
        return hex64(buffer.array())
    }

    private fun accumulationDigest(case: CaseInput, accumulation: com.dungeonMaster.terrainresearch.flow.FractionalAccumulation): String {
        val buffer = ByteBuffer.allocate(
            accumulation.accumulation.size * 8 + accumulation.topologicalOrder.size * 4 + 40)
        accumulation.accumulation.forEach { buffer.putLong(java.lang.Double.doubleToRawLongBits(it)) }
        accumulation.topologicalOrder.forEach { buffer.putInt(it) }
        buffer.putLong(java.lang.Double.doubleToRawLongBits(accumulation.flowBalance.totalLocalRunoffM3PerYear))
        buffer.putLong(java.lang.Double.doubleToRawLongBits(accumulation.flowBalance.mapExitM3PerYear))
        buffer.putLong(java.lang.Double.doubleToRawLongBits(accumulation.flowBalance.closedSinkM3PerYear))
        buffer.putLong(java.lang.Double.doubleToRawLongBits(accumulation.flowBalance.conservationResidualM3PerYear))
        buffer.putLong(java.lang.Double.doubleToRawLongBits(accumulation.outletVolume))
        return hex64(buffer.array())
    }

    private fun flowLine(tag: String, flow: FractionalFlow): String {
        val dir = flow.directionRadians?.let { bits(it) } ?: "-"
        val terminal = flow.terminal?.name ?: "-"
        return "$tag ${flow.fromCell} ${flow.receiverA ?: "-"} ${flow.receiverB ?: "-"} " +
            "${bits(flow.weightA)} ${bits(flow.weightB)} $dir ${bits(flow.slope)} $terminal"
    }

    private fun synthetic(id: String, origin: String, size: Int, seed: Long,
                          landFn: (Int, Int) -> Boolean = { _, _ -> true },
                          rankFn: (Int, Int, Int) -> Int = { _, _, _ -> 0 },
                          heightFn: (Int, Int, kotlin.random.Random) -> Float): CaseInput {
        val random = kotlin.random.Random(seed)
        val height = FloatArray(size * size)
        val land = BooleanArray(size * size)
        val rank = IntArray(size * size)
        for (y in 0 until size) for (x in 0 until size) {
            val i = y * size + x
            height[i] = heightFn(x, y, random)
            land[i] = landFn(x, y)
            rank[i] = rankFn(x, y, i)
        }
        val runoff = DoubleArray(size * size) { i -> ((i * 37) % 11).toDouble() }
        if (runoff.isNotEmpty()) { runoff[0] = 0.0; if (runoff.size > 1) runoff[1] = -0.0 }
        return CaseInput(id, origin, size, height, land, rank, runoff)
    }

    private fun realNoise(id: String, seed: Long): CaseInput {
        val size = 175
        val fields = NoiseFields.generate(
            size, WorldSeed(seed), TerrainNoiseConfig.SIMPLEX_PRODUCTION_CALIBRATED,
            TerrainClimateMode.CONTROLLED, 0.77466691f)
        val height = FloatArray(size * size)
        val land = BooleanArray(size * size)
        for (y in 0 until size) for (x in 0 until size) {
            height[y * size + x] = fields.height[y][x]
            land[y * size + x] = fields.landMask[y][x]
        }
        val rank = IntArray(size * size) { it }
        val runoff = DoubleArray(size * size) { i -> ((i * 37) % 11).toDouble() * 1000.0 }
        return CaseInput(id, "real-generated-seed-$seed", size, height, land, rank, runoff)
    }

    private fun cases(): List<CaseInput> {
        val list = mutableListOf<CaseInput>()
        list += synthetic("planar-east", "synthetic-control", 9, 1) { x, _, _ -> 1f - x * .1f }
        list += synthetic("planar-west", "synthetic-control", 9, 1) { x, _, _ -> .1f + x * .1f }
        list += synthetic("planar-north", "synthetic-control", 9, 1) { _, y, _ -> .1f + y * .1f }
        list += synthetic("planar-south", "synthetic-control", 9, 1) { _, y, _ -> 1f - y * .1f }
        list += synthetic("planar-diag-se", "synthetic-control", 9, 1) { x, y, _ -> 1f - (x + y) * .1f }
        list += synthetic("planar-boundary-22p5", "synthetic-control", 9, 1) { x, y, _ ->
            val a = Math.toRadians(22.5)
            (0.5 - 0.1 * (x * cos(a) - y * sin(a))).toFloat()
        }
        list += synthetic("peak", "synthetic-control", 9, 1) { x, y, _ -> if (x == 4 && y == 4) 1f else .5f }
        list += synthetic("saddle", "synthetic-control", 9, 1) { x, y, _ -> (.5 + .06 * (x - 4) * (y - 4)).toFloat() }
        list += synthetic("flat-ranked", "synthetic-control", 9, 1,
            rankFn = { _, _, i -> i }) { _, _, _ -> .5f }
        list += synthetic("flat-sink", "synthetic-control", 9, 1) { _, _, _ -> .5f }
        list += synthetic("coastal-random", "synthetic-control", 17, 7,
            landFn = { x, y -> x < 11 && (x + y) % 7 != 0 }) { _, _, r -> r.nextFloat() }
        list += synthetic("random-16", "synthetic-control", 16, 24301) { _, _, r -> r.nextFloat() }
        list += synthetic("random-32-holes", "synthetic-control", 32, 285101,
            landFn = { x, y -> (x * 3 + y) % 9 != 0 }) { _, _, r -> r.nextFloat() }
        list += synthetic("random-350", "synthetic-diagnostic", 350, 99) { _, _, r -> r.nextFloat() }
        list += realNoise("real-noise-175-24301", 24301L)
        list += realNoise("real-noise-175-285101", 285101L)
        list += realNoise("real-noise-175-229668", 229668L)
        return list
    }

    @Test
    fun `emit raw bit observations for optimized and reference routers`() {
        val out = StringBuilder()
        for (case in cases()) {
            val before = inputDigest(case)
            val optimized = DInfinityFlowRouter.route(case.size, case.height, case.land, case.flatRank, 2_000.0, 3_500.0)
            val reference = DInfinityReferenceRouter.route(case.size, case.height, case.land, case.flatRank, 2_000.0, 3_500.0)
            val accumulation = DInfinityFlowRouter.accumulate(optimized, case.runoff)
            val after = inputDigest(case)
            out.append("CASE ${case.id} origin=${case.origin} size=${case.size} " +
                "input_sha256=$before input_unchanged=${before == after}\n")
            optimized.flows.forEach { out.append(flowLine("OPT", it)).append('\n') }
            reference.flows.forEach { out.append(flowLine("REF", it)).append('\n') }
            out.append("ACCDIGEST ${case.id} ${accumulationDigest(case, accumulation)}\n")
            if (case.size <= 32) {
                accumulation.accumulation.forEachIndexed { idx, value ->
                    out.append("ACC $idx ${bits(value)}\n")
                }
                out.append("TOPO ${accumulation.topologicalOrder.joinToString(",")}\n")
            }
            val balance = accumulation.flowBalance
            out.append("BALANCE ${case.id} ${bits(balance.totalLocalRunoffM3PerYear)} " +
                "${bits(balance.mapExitM3PerYear)} ${bits(balance.closedSinkM3PerYear)} " +
                "${bits(balance.conservationResidualM3PerYear)} ${bits(accumulation.outletVolume)}\n")
        }
        // Invalid-contract controls: rejection category and input immutability, no routing success claimed.
        val badSize = synthetic("invalid-size", "synthetic-control", 5, 3) { _, _, _ -> .5f }
        val badHeight = badSize.height.copyOf(badSize.height.size - 1)
        val badOutcome = runCatching {
            DInfinityFlowRouter.route(badSize.size, badHeight, badSize.land, badSize.flatRank, 2_000.0, 3_500.0)
            "NOT_REJECTED"
        }.exceptionOrNull()?.javaClass?.simpleName ?: "NOT_REJECTED"
        out.append("INVALID invalid-size REJECTED $badOutcome input_unchanged=${badHeight.size == badSize.height.size - 1}\n")
        val nanRunoff = DoubleArray(25) { 0.0 }.also { it[0] = Double.NaN }
        val nanOutcome = runCatching {
            val graph = DInfinityFlowRouter.route(5, FloatArray(25) { .5f }, BooleanArray(25) { true }, IntArray(25), 2_000.0, 3_500.0)
            DInfinityFlowRouter.accumulate(graph, nanRunoff)
            "NOT_REJECTED"
        }.exceptionOrNull()?.javaClass?.simpleName ?: "NOT_REJECTED"
        out.append("INVALID nan-runoff REJECTED $nanOutcome input_unchanged=${nanRunoff[0].isNaN()}\n")
        val target = System.getProperty("dinf.out") ?: "dinf-rawbit-observations.txt"
        File(target).writeText(out.toString())
    }
}
