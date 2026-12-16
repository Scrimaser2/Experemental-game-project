package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*

import com.dungeonMaster.generation.*
import com.dungeonMaster.terrainresearch.flow.FractionalFlow
import java.awt.Color
import kotlin.math.PI
import kotlin.math.ln

/** Labeled diagnostic maps for the TerrainFlowResearch experiment. */
internal object TerrainFlowResearchLabeledDiagnostics {

    fun renderLabeledMaps(context: TerrainFlowDiagnosticContext) {
        val dinfAccum = context.inputs.dinfAccum
        val accumLogMax = ln(1.0 + (dinfAccum.maxOrNull() ?: 0.0))
        val diff = context.inputs.referenceDinfAccum?.let { old -> DoubleArray(old.size) { kotlin.math.abs(dinfAccum[it] - old[it]) } }
        val absDiffMax = diff?.maxOrNull() ?: 0.0
        directionAnglesMap(context)
        fractionalWeightsMap(context)
        fractionalSplitMaskMap(context)
        flatRoutingMap(context)
        terminalTypesMap(context)
        closedSinkMap(context, accumLogMax)
        accumulationMap(context, accumLogMax)
        accumulationDifferenceMap(context, diff, absDiffMax)
    }

    private fun directionAnglesMap(context: TerrainFlowDiagnosticContext) {
        TerrainFlowResearchDiagnostics.writeLabeledImage(context.dir, "direction-angles.png", "D∞ direction angle", "radians CCW from east", "hue: 0 to 2π", { i ->
            val a = context.inputs.dinfGraph.byCell[i]?.directionRadians
            if (a == null) Color.DARK_GRAY.rgb else Color.HSBtoRGB((a / (2 * PI)).toFloat(), .9f, .95f)
        })
    }

    private fun fractionalWeightsMap(context: TerrainFlowDiagnosticContext) {
        TerrainFlowResearchDiagnostics.writeLabeledImage(context.dir, "fractional-weights.png", "D∞ receiver A weight", "unitless", "black 0 · white 1", { i ->
            val f = context.inputs.dinfGraph.byCell[i]; val v = if (f?.receiverA != null) (255 * f.weightA).toInt() else 0
            Color(v, v, v).rgb
        })
    }

    private fun fractionalSplitMaskMap(context: TerrainFlowDiagnosticContext) {
        TerrainFlowResearchDiagnostics.writeLabeledImage(context.dir, "fractional-split-mask.png", "D∞ fractional split cells", "binary mask", "orange split · black otherwise", { i ->
            val f = context.inputs.dinfGraph.byCell[i]
            if (f?.receiverA != null && f.receiverB != null && f.weightA > 0 && f.weightB > 0) Color(255, 128, 0).rgb else Color.BLACK.rgb
        })
    }

    private fun flatRoutingMap(context: TerrainFlowDiagnosticContext) {
        TerrainFlowResearchDiagnostics.writeLabeledImage(context.dir, "flat-routing.png", "D∞ flat fallback routing", "cell class", "yellow routed · blue map exit · magenta closed sink", { i ->
            val f = context.inputs.dinfGraph.byCell[i]
            when { f?.directionRadians == null && f?.receiverA != null -> Color.YELLOW.rgb
                f?.terminal == FractionalFlow.Terminal.MAP_EXIT -> Color.BLUE.rgb
                f?.terminal == FractionalFlow.Terminal.CLOSED_SINK -> Color.MAGENTA.rgb
                else -> Color.BLACK.rgb }
        })
    }

    private fun terminalTypesMap(context: TerrainFlowDiagnosticContext) {
        TerrainFlowResearchDiagnostics.writeLabeledImage(context.dir, "terminal-types.png", "D∞ terminal type", "cell class", "blue MAP_EXIT · magenta CLOSED_SINK · black nonterminal", { i ->
            when (context.inputs.dinfGraph.byCell[i]?.terminal) { FractionalFlow.Terminal.MAP_EXIT -> Color.BLUE.rgb
                FractionalFlow.Terminal.CLOSED_SINK -> Color.MAGENTA.rgb; else -> Color.BLACK.rgb }
        })
    }

    private fun closedSinkMap(context: TerrainFlowDiagnosticContext, accumLogMax: Double) {
        val dinfAccum = context.inputs.dinfAccum
        val legend = "log color scale; max ${TerrainFlowResearchSupport.fmt(closedSinkMax(context))}"
        TerrainFlowResearchDiagnostics.writeLabeledImage(context.dir, "closed-sink-contributions.png", "Runoff reaching CLOSED_SINK", "m³/year", legend, { i ->
            val value = if (context.inputs.dinfGraph.byCell[i]?.terminal == FractionalFlow.Terminal.CLOSED_SINK) dinfAccum[i] else 0.0
            val t = if (accumLogMax > 0) (ln(1 + value) / accumLogMax).toFloat().coerceIn(0f, 1f) else 0f
            if (t == 0f) Color.BLACK.rgb else Color.HSBtoRGB(.68f * (1f - t), 1f, .15f + .85f * t)
        })
    }

    private fun closedSinkMax(context: TerrainFlowDiagnosticContext): Double {
        val dinfAccum = context.inputs.dinfAccum
        return dinfAccum.indices.filter { context.inputs.dinfGraph.byCell[it]?.terminal == FractionalFlow.Terminal.CLOSED_SINK }
            .maxOfOrNull { dinfAccum[it] } ?: 0.0
    }

    private fun accumulationMap(context: TerrainFlowDiagnosticContext, accumLogMax: Double) {
        val legend = "log color scale; map max ${TerrainFlowResearchSupport.fmt(context.inputs.dinfAccum.maxOrNull() ?: 0.0)}"
        TerrainFlowResearchDiagnostics.writeLabeledImage(context.dir, "accumulation.png", "D∞ flow accumulation", "m³/year", legend, { i ->
            TerrainFlowResearchDiagnostics.accumulationPixel(context.inputs.dinfAccum[i], accumLogMax)
        })
    }

    private fun accumulationDifferenceMap(context: TerrainFlowDiagnosticContext, diff: DoubleArray?, absDiffMax: Double) {
        val legend = "same extent; max abs ${TerrainFlowResearchSupport.fmt(absDiffMax)}"
        TerrainFlowResearchDiagnostics.writeLabeledImage(context.dir, "accumulation-difference-before-after.png", "Absolute D∞ accumulation change", "m³/year", legend, { i ->
            val t = if (absDiffMax > 0) (diff!![i] / absDiffMax).toFloat().coerceIn(0f, 1f) else 0f
            val c = (255 * t).toInt(); Color(c, c, c).rgb
        })
    }
}
