package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*

import com.dungeonMaster.generation.*
import com.dungeonMaster.terrainresearch.flow.FractionalFlow
import com.dungeonMaster.terrainresearch.flow.FractionalFlowGraph
import java.io.BufferedWriter
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.hypot

internal data class FlowEmitIdentity(val seed: Long, val terrain: String, val inputHash: String, val routing: String)
internal data class FlowEmitData(val graph: FractionalFlowGraph, val accumulation: DoubleArray, val runoff: DoubleArray)
internal data class FlowEmitMetrics(val totalMs: Double, val directionMs: Double?, val accumulationMs: Double?, val splitCount: Int, val hydroMs: Double?)
internal data class FlowEmitWriters(
    val metrics: BufferedWriter, val directions: BufferedWriter, val edges: BufferedWriter,
    val accumulations: BufferedWriter, val validation: BufferedWriter
)

private class FlowStats {
    var axisWeighted = 0.0; var weightTotal = 0.0; var mapExit = 0.0; var sink = 0.0
}

private class EmitContext(
    val identity: FlowEmitIdentity, val data: FlowEmitData, val metrics: FlowEmitMetrics, val writers: FlowEmitWriters
) {
    val stats = FlowStats()
}

/** Per-configuration CSV emission for the TerrainFlowResearch paired experiment. */
internal object TerrainFlowResearchEmit {
    private const val SCHEMA = 1
    private const val CELL_M = 2_000.0
    private const val ELEVATION_M = 3_500.0

    fun emitConfig(identity: FlowEmitIdentity, data: FlowEmitData, metrics: FlowEmitMetrics, writers: FlowEmitWriters) {
        val context = EmitContext(identity, data, metrics, writers)
        data.graph.flows.forEach { writeFlow(context, it) }
        writeSummary(context)
        writeAccumulations(context)
    }

    private fun writeFlow(context: EmitContext, f: FractionalFlow) {
        val identity = context.identity
        val a = f.directionRadians
        if (a != null) {
            val axialDistance = minOf(
                TerrainFlowResearchSupport.angleDistance(a, 0.0),
                TerrainFlowResearchSupport.angleDistance(a, PI / 2),
                TerrainFlowResearchSupport.angleDistance(a, PI),
                TerrainFlowResearchSupport.angleDistance(a, 3 * PI / 2)
            )
            context.stats.axisWeighted += if (axialDistance <= PI / 8) 1.0 else 0.0; context.stats.weightTotal++
        }
        if (f.terminal == FractionalFlow.Terminal.MAP_EXIT) context.stats.mapExit += context.data.accumulation[f.fromCell]
        if (f.terminal == FractionalFlow.Terminal.CLOSED_SINK) context.stats.sink += context.data.accumulation[f.fromCell]
        context.writers.directions.write("$SCHEMA,${identity.seed},${identity.terrain},${identity.routing},${f.fromCell},${f.directionRadians?.let(TerrainFlowResearchSupport::fmt) ?: ""},${TerrainFlowResearchSupport.fmt(f.slope)},${f.terminal ?: ""}\n")
        listOf(f.receiverA to f.weightA, f.receiverB to f.weightB).forEach { (receiver, weight) ->
            if (receiver != null && weight > 0.0) {
                context.writers.edges.write("$SCHEMA,${identity.seed},${identity.terrain},${identity.routing},${f.fromCell},$receiver,${TerrainFlowResearchSupport.fmtWeight(weight)}\n")
            }
        }
    }

    private fun writeSummary(context: EmitContext) {
        val identity = context.identity
        val stats = context.stats
        val flows = context.data.graph.flows
        val landAcc = flows.filter { it.terminal == null }.map { context.data.accumulation[it.fromCell] }.sorted()
        val input = context.data.runoff.sum()
        val error = input - stats.mapExit - stats.sink
        val absoluteTolerance = 1e-3
        val relativeTolerance = 1e-6
        val tolerance = maxOf(absoluteTolerance, input * relativeTolerance)
        val status = if (kotlin.math.abs(error) <= tolerance) "PASS" else "FAIL"
        check(status == "PASS") { "${identity.routing} mass balance failed for seed=${identity.seed} terrain=${identity.terrain}: residual=$error tolerance=$tolerance" }
        val mean = TerrainFlowResearchSupport.averageOrZero(landAcc)
        val p95 = TerrainFlowResearchSupport.percentile(landAcc, .95)
        val p99 = TerrainFlowResearchSupport.percentile(landAcc, .99)
        val max = landAcc.lastOrNull() ?: 0.0
        val axis = stats.axisWeighted / maxOf(1.0, stats.weightTotal)
        val activeCells = flows.count { it.directionRadians != null }
        val splitFraction = if (identity.routing == "DINF") context.metrics.splitCount.toDouble() / maxOf(1, activeCells) else 0.0
        val runtime = Runtime.getRuntime()
        val usedHeap = (runtime.totalMemory() - runtime.freeMemory()) / 1048576.0
        context.writers.metrics.write("$SCHEMA,${identity.seed},${identity.terrain},${identity.routing},${identity.inputHash},${TerrainFlowResearchSupport.fmt(input)},${TerrainFlowResearchSupport.fmt(mean)},${TerrainFlowResearchSupport.fmt(p95)},${TerrainFlowResearchSupport.fmt(p99)},${TerrainFlowResearchSupport.fmt(max)},${TerrainFlowResearchSupport.fmt(axis)},${TerrainFlowResearchSupport.fmt(splitFraction)},${context.metrics.splitCount},${TerrainFlowResearchSupport.fmt(stats.mapExit)},${TerrainFlowResearchSupport.fmt(stats.sink)},${TerrainFlowResearchSupport.fmt(error)},${context.metrics.directionMs?.let(TerrainFlowResearchSupport::fmt) ?: ""},${context.metrics.accumulationMs?.let(TerrainFlowResearchSupport::fmt) ?: ""},${TerrainFlowResearchSupport.fmt(context.metrics.totalMs)},${context.metrics.hydroMs?.let(TerrainFlowResearchSupport::fmt) ?: ""},${TerrainFlowResearchSupport.fmt(usedHeap)}\n")
        context.writers.validation.write("$SCHEMA,${identity.seed},${identity.terrain},${identity.routing},${TerrainFlowResearchSupport.fmt(input)},${TerrainFlowResearchSupport.fmt(stats.mapExit)},${TerrainFlowResearchSupport.fmt(stats.sink)},${TerrainFlowResearchSupport.fmt(error)},${TerrainFlowResearchSupport.fmt(absoluteTolerance)},${TerrainFlowResearchSupport.fmt(relativeTolerance)},0,$status\n")
    }

    private fun writeAccumulations(context: EmitContext) {
        val identity = context.identity
        context.data.graph.flows.forEach {
            context.writers.accumulations.write("$SCHEMA,${identity.seed},${identity.terrain},${identity.routing},${it.fromCell},${TerrainFlowResearchSupport.fmt(context.data.accumulation[it.fromCell])}\n")
        }
    }

    fun d8Graph(downstream: IntArray, height: FloatArray, land: BooleanArray, size: Int): FractionalFlowGraph =
        FractionalFlowGraph(size, downstream.indices.map { i ->
            val n = downstream[i]
            if (n < 0) {
                val x = i % size; val y = i / size
                val terminal = if (!land[i] || x == 0 || y == 0 || x == size - 1 || y == size - 1) FractionalFlow.Terminal.MAP_EXIT else FractionalFlow.Terminal.CLOSED_SINK
                FractionalFlow(i, null, null, 0.0, 0.0, null, 0.0, terminal)
            } else {
                val dx = n % size - i % size; val dy = i / size - n / size
                val angle = ((atan2(dy.toDouble(), dx.toDouble()) % (2 * PI)) + 2 * PI) % (2 * PI)
                FractionalFlow(i, n, null, 1.0, 0.0, angle, maxOf(0.0, (height[i] - height[n]).toDouble() * ELEVATION_M / (CELL_M * hypot(dx.toDouble(), dy.toDouble()))))
            }
        })
}
