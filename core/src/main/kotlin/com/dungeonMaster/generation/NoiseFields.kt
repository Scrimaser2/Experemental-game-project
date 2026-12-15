package com.dungeonMaster.generation

import java.util.Random
import kotlin.math.abs
import kotlin.math.pow
import com.github.yellowstonegames.grid.OpenSimplex2

/** Research-only variants. The default production path remains VALUE_BASELINE. */
enum class TerrainNoiseVariant { VALUE_BASELINE, OPENSIMPLEX2, OPENSIMPLEX2_RIDGED }
enum class TerrainClimateMode { CONTROLLED, COUPLED }
/** Resolution benchmark terrain spectrum. SCALE_AWARE_DETAIL adds only physically explicit, resolved bands. */
enum class TerrainDetailMode { FIXED_TERRAIN_SPECTRUM, SCALE_AWARE_DETAIL }
/** Research-only factorial configurations. VALUE_PRODUCTION retains the original arithmetic path. */
enum class TerrainNoiseConfig {
    VALUE_PRODUCTION, SIMPLEX_PRODUCTION_PROFILE, VALUE_FBM5, SIMPLEX_FBM5,
    SIMPLEX_PRODUCTION_CALIBRATED, SIMPLEX_FBM5_CALIBRATED, SIMPLEX_RIDGED_CALIBRATED
}

/** Height, temperature and moisture scalar fields sampled on the world tile grid. */
data class NoiseFields(
    val height: Array<FloatArray>,
    val temperature: Array<FloatArray>,
    val moisture: Array<FloatArray>,
    /** Approximate annual precipitation in mm/year, derived from relative humidity and climate noise. */
    val precipitationMmPerYear: Array<FloatArray>,
    /** Approximate annual potential evaporation in mm/year. */
    val evaporationMmPerYear: Array<FloatArray>,
    /** Approximate annual soil infiltration capacity in mm/year. */
    val infiltrationMmPerYear: Array<FloatArray>,
    val landness: Array<FloatArray>,
    val landMask: Array<BooleanArray>,
    /** Unclamped research noise contribution, for independent RMS calibration. */
    val noiseContribution: Array<FloatArray> = emptyArray()
) {
    val size get() = height.size

    companion object {
        fun generate(size: Int, seed: WorldSeed): NoiseFields = generate(size, seed, TerrainNoiseConfig.VALUE_PRODUCTION, TerrainClimateMode.COUPLED)

        /** Creates experimental fields while keeping continent layout and climate noise streams fixed. */
        fun generate(size: Int, seed: WorldSeed, variant: TerrainNoiseVariant, climateMode: TerrainClimateMode): NoiseFields {
            val config = when (variant) {
                TerrainNoiseVariant.VALUE_BASELINE -> TerrainNoiseConfig.VALUE_PRODUCTION
                TerrainNoiseVariant.OPENSIMPLEX2 -> TerrainNoiseConfig.SIMPLEX_FBM5
                TerrainNoiseVariant.OPENSIMPLEX2_RIDGED -> TerrainNoiseConfig.SIMPLEX_RIDGED_CALIBRATED
            }
            return generate(size, seed, config, climateMode)
        }

        /** Generates controlled research configurations; calibration is an explicit fixed coefficient. */
        fun generate(size: Int, seed: WorldSeed, config: TerrainNoiseConfig, climateMode: TerrainClimateMode, calibration: Float = 1f, captureNoiseContribution: Boolean = false, detailMode: TerrainDetailMode = TerrainDetailMode.FIXED_TERRAIN_SPECTRUM): NoiseFields {
            require(calibration.isFinite() && calibration > 0f)
            val random = Random(seed.derive(0xC0171L))
            val sampler = TerrainNoiseSampler(seed, config, calibration, detailMode)
            val centers = sampler.createContinents(random)
            val height = Array(size) { FloatArray(size) }
            val noiseContribution = if (captureNoiseContribution) Array(size) { FloatArray(size) } else emptyArray()
            val temperature = Array(size) { FloatArray(size) }
            val moisture = Array(size) { FloatArray(size) }
            val precipitation = Array(size) { FloatArray(size) }
            val evaporation = Array(size) { FloatArray(size) }
            val infiltration = Array(size) { FloatArray(size) }
            val landness = Array(size) { FloatArray(size) }
            val landMask = Array(size) { BooleanArray(size) }
            for (y in 0 until size) for (x in 0 until size) {
                val sample = sampler.sampleCell(x, y, size, centers)
                landness[y][x] = sample.land
                landMask[y][x] = sample.land >= 0f
                if (captureNoiseContribution) noiseContribution[y][x] = sample.elevationNoise
                height[y][x] = sample.height
                temperature[y][x] = sample.temperature
                moisture[y][x] = sample.moisture
                val humidity = sample.moisture
                val climateElevation = if (climateMode == TerrainClimateMode.CONTROLLED) sample.valueElevationNoise else sample.elevationNoise
                precipitation[y][x] = (90f + humidity * 1260f + (climateElevation.coerceAtLeast(0f) * 140f)).coerceIn(50f, 1800f)
                evaporation[y][x] = 70f + sample.temperature * 980f
                infiltration[y][x] = 35f + humidity * 115f
            }
            return NoiseFields(height, temperature, moisture, precipitation, evaporation, infiltration, landness, landMask, noiseContribution)
        }
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as NoiseFields

        if (!height.contentDeepEquals(other.height)) return false
        if (!temperature.contentDeepEquals(other.temperature)) return false
        if (!moisture.contentDeepEquals(other.moisture)) return false
        if (!precipitationMmPerYear.contentDeepEquals(other.precipitationMmPerYear)) return false
        if (!evaporationMmPerYear.contentDeepEquals(other.evaporationMmPerYear)) return false
        if (!infiltrationMmPerYear.contentDeepEquals(other.infiltrationMmPerYear)) return false
        if (!landness.contentDeepEquals(other.landness)) return false
        if (!landMask.contentDeepEquals(other.landMask)) return false
        if (size != other.size) return false

        return true
    }

    override fun hashCode(): Int {
        var result = height.contentDeepHashCode()
        result = 31 * result + temperature.contentDeepHashCode()
        result = 31 * result + moisture.contentDeepHashCode()
        result = 31 * result + precipitationMmPerYear.contentDeepHashCode()
        result = 31 * result + evaporationMmPerYear.contentDeepHashCode()
        result = 31 * result + infiltrationMmPerYear.contentDeepHashCode()
        result = 31 * result + landness.contentDeepHashCode()
        result = 31 * result + landMask.contentDeepHashCode()
        result = 31 * result + size
        return result
    }
}

private data class Continent(val x: Float, val y: Float, val rx: Float, val ry: Float)

/** Scalar values sampled for one world-tile cell; written into the field arrays by the caller. */
private data class NoiseCellSample(
    val land: Float,
    val height: Float,
    val temperature: Float,
    val moisture: Float,
    val elevationNoise: Float,
    val valueElevationNoise: Float
)

/**
 * Owns the seeded noise sources for one field generation: domain warping and
 * the optional OpenSimplex2 streams are created once, and the per-cell
 * sampling helpers receive coordinates explicitly instead of redefining
 * closures per cell. Random consumption for continent layout stays in
 * [createContinents] in the original draw order.
 */
private class TerrainNoiseSampler(
    private val seed: WorldSeed,
    private val config: TerrainNoiseConfig,
    private val calibration: Float,
    private val detailMode: TerrainDetailMode
) {
    private val warp = DomainWarping(seed)
    private val simplexBase = if (config == TerrainNoiseConfig.VALUE_PRODUCTION || config == TerrainNoiseConfig.VALUE_FBM5) null else OpenSimplex2(seed.derive(0x0F51L))
    private val simplexRidge = if (config == TerrainNoiseConfig.SIMPLEX_RIDGED_CALIBRATED) OpenSimplex2(seed.derive(0xA1D63L)) else null

    fun createContinents(random: Random): List<Continent> {
        // Different seeds choose different world topologies, not just different surface speckles.
        val layout = random.nextInt(4)
        return when (layout) {
            0 -> (1..(1 + random.nextInt(2))).map { Continent(random.nextFloat() * 0.7f + 0.15f,
                random.nextFloat() * 0.7f + 0.15f, random.nextFloat() * 0.27f + 0.27f,
                random.nextFloat() * 0.24f + 0.28f) }
            1 -> (1..(4 + random.nextInt(5))).map { Continent(random.nextFloat() * 0.8f + 0.1f,
                random.nextFloat() * 0.8f + 0.1f, random.nextFloat() * 0.11f + 0.075f,
                random.nextFloat() * 0.12f + 0.07f) }
            2 -> listOf(Continent(random.nextFloat() * 0.2f + 0.4f,
                random.nextFloat() * 0.2f + 0.4f, random.nextFloat() * 0.18f + 0.57f,
                random.nextFloat() * 0.18f + 0.55f))
            else -> (1..(2 + random.nextInt(3))).map { Continent(random.nextFloat() * 0.8f + 0.1f,
                random.nextFloat() * 0.8f + 0.1f, random.nextFloat() * 0.19f + 0.19f,
                random.nextFloat() * 0.2f + 0.17f) }
        }
    }

    fun sampleCell(x: Int, y: Int, size: Int, centers: List<Continent>): NoiseCellSample {
        val nx = x.toFloat() / (size - 1); val ny = y.toFloat() / (size - 1)
        val (wx, wy) = warp.warp(nx, ny, 0.15f)
        val shape = centers.maxOf { c ->
            val dx = (wx - c.x) / c.rx; val dy = (wy - c.y) / c.ry
            1f - dx * dx - dy * dy
        }
        val continentalNoise = warp.noise(wx * 1.25f, wy * 1.25f, 0x1001L)
        val valueElevationNoise = warp.noise(wx * 2.4f, wy * 2.4f, 0x1002L) * 0.46f +
            warp.noise(wx * 7f, wy * 7f, 0x1003L) * 0.13f
        val elevationNoise = elevationNoise(wx, wy, shape, valueElevationNoise, size)
        val land = shape + continentalNoise * 0.19f
        return NoiseCellSample(
            land = land,
            height = (0.43f + shape.coerceAtLeast(-0.2f) * 0.25f + elevationNoise).coerceIn(0f, 1f),
            temperature = (1f - abs(ny - 0.5f) * 1.8f + warp.noise(wx, wy, 0x2001L) * 0.24f).coerceIn(0f, 1f),
            moisture = (0.5f + warp.noise(wx * 1.1f, wy * 1.1f, 0x3001L) * 0.95f).coerceIn(0f, 1f),
            elevationNoise = elevationNoise,
            valueElevationNoise = valueElevationNoise
        )
    }

    private fun elevationNoise(wx: Float, wy: Float, shape: Float, valueElevationNoise: Float, size: Int): Float {
        val baseNoise = when (config) {
            TerrainNoiseConfig.VALUE_PRODUCTION -> valueElevationNoise
            TerrainNoiseConfig.SIMPLEX_PRODUCTION_PROFILE -> simplexProductionBand(wx, wy, 2.4f) * 0.46f + simplexProductionBand(wx, wy, 7f) * 0.13f
            TerrainNoiseConfig.VALUE_FBM5 -> valueFbm(wx, wy)
            else -> simplexFbm(wx, wy)
        }
        val scaleAwareDetail = scaleAwareDetail(wx, wy, size)
        return (when (config) {
            TerrainNoiseConfig.SIMPLEX_RIDGED_CALIBRATED -> {
                val ridgeNoise = simplexRidge!!.getNoise(wx * 7.2f, wy * 7.2f)
                val ridged = (1f - abs(ridgeNoise)).toDouble().pow(2.0).toFloat()
                val mountainMask = shape.coerceIn(0f, 1f) * ((shape - 0.05f) / 0.65f).coerceIn(0f, 1f)
                (baseNoise + mountainMask * 0.16f * ridged) * calibration
            }
            TerrainNoiseConfig.SIMPLEX_PRODUCTION_CALIBRATED, TerrainNoiseConfig.SIMPLEX_FBM5_CALIBRATED -> baseNoise * calibration
            else -> baseNoise
        } + scaleAwareDetail)
    }

    private fun scaleAwareDetail(wx: Float, wy: Float, size: Int): Float {
        if (detailMode != TerrainDetailMode.SCALE_AWARE_DETAIL) return 0f
        // 32 cycles/world = 10.94 km wavelength (first enabled at 350²); 64 = 5.47 km.
        // Keep at least four samples per wavelength to stay away from the Nyquist edge.
        val bands = listOf(32 to 0.0125f, 64 to 0.00625f)
        return bands.filter { (frequency, _) ->
            val enabledAtResolution = if (frequency == 32) size >= 350 else size >= 700
            enabledAtResolution && frequency <= (size - 1) / 4
        }.fold(0f) { total, (frequency, amplitude) ->
            total + (warp.valueNoise(wx * frequency, wy * frequency, seed.derive(0x2D000L + frequency)) * 2f - 1f) * amplitude
        }
    }

    private fun simplexFbm(wx: Float, wy: Float): Float {
        var frequency = 2.4f; var amplitude = 1f; var total = 0f; var norm = 0f
        repeat(5) { total += simplexBase!!.getNoise(wx * frequency, wy * frequency) * amplitude; norm += amplitude; frequency *= 2f; amplitude *= 0.5f }
        return total / norm * 0.59f
    }

    private fun valueFbm(wx: Float, wy: Float): Float {
        var frequency = 2.4f; var amplitude = 1f; var total = 0f; var norm = 0f
        repeat(5) { total += (warp.valueNoise(wx * frequency, wy * frequency, seed.derive(0x1002L + it)) * 2f - 1f) * amplitude; norm += amplitude; frequency *= 2f; amplitude *= 0.5f }
        return total / norm * 0.59f
    }

    private fun simplexProductionBand(wx: Float, wy: Float, baseFrequency: Float): Float {
        val innerFrequencies = floatArrayOf(3f, 7.2f, 15.5f)
        val innerAmplitudes = floatArrayOf(0.58f, 0.28f, 0.14f)
        return innerFrequencies.indices.sumOf { i ->
            (simplexBase!!.getNoise(wx * baseFrequency * innerFrequencies[i], wy * baseFrequency * innerFrequencies[i]) * innerAmplitudes[i]).toDouble()
        }.toFloat()
    }
}
