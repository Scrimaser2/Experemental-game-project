package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.nio.file.Path

class TerrainResearchTest {
    @TempDir lateinit var temp: Path

    @Test fun `same seed has stable model exports and manifest hash`() {
        val first=File(temp.toFile(),"first").apply{mkdirs()}
        val second=File(temp.toFile(),"second").apply{mkdirs()}
        TerrainResearch.main(arrayOf("--id=determinism","--count=1","--seeds=24301","--out=${File(first,"out").path}"))
        TerrainResearch.main(arrayOf("--id=determinism","--count=1","--seeds=24301","--out=${File(second,"out").path}"))
        val a=File(first,"out");val b=File(second,"out")
        assertEquals(File(a,"manifest.json").readText(),File(b,"manifest.json").readText())
        for(name in listOf("terrain-metrics.csv","hydrology-metrics.csv","lakes.csv","river-segments.csv","river-geometry.csv","river-sinuosity.csv")){
            val left=File(a,name).readLines().map{it.split(',')};val right=File(b,name).readLines().map{it.split(',')}
            val timeColumn=left.first().indexOf("total_nanos")
            fun stable(rows:List<List<String>>) = rows.map{row->if(timeColumn>=0)row.filterIndexed{index,_->index!=timeColumn}else row}
            assertEquals(stable(left),stable(right),"$name model data must be deterministic")
        }
        assertTrue(File(a,"diagnostics/seed-24301/rivers-side-by-side.png").isFile)
        assertTrue(File(a,"raw-smoothed-bootstrap.csv").readText().contains("bootstrap_95_ci_low"))
    }

    @Test fun `csv exports have stable widths and omit missing sinuosity values`() {
        val out=File(temp.toFile(),"schema").apply{mkdirs()}
        TerrainResearch.main(arrayOf("--id=schema","--seeds=17","--out=${File(out,"run").path}"))
        for(file in File(out,"run").listFiles()!!.filter{it.extension=="csv"}){
            val lines=file.readLines();val width=lines.first().split(',').size
            lines.drop(1).forEachIndexed{index,line->assertEquals(width,line.split(',').size,"${file.name}:${index+2}")}
            assertTrue(lines.none{it.contains(",NaN")||it.contains(",Infinity")},"${file.name} must encode unavailable values as empty cells")
        }
    }

    @Test fun `screen directions follow clockwise screen coordinates`() {
        val vectors=listOf(1.0 to 0.0,1.0 to 1.0,0.0 to 1.0,-1.0 to 1.0,-1.0 to 0.0,-1.0 to -1.0,0.0 to -1.0,1.0 to -1.0)
        vectors.forEachIndexed{index,(x,y)->assertEquals(index,TerrainResearch.directionIndex(x,y))}
        vectors.forEachIndexed{index,(x,y)->assertEquals(index*45.0,TerrainResearch.screenAngleDegrees(x,y),1e-9)}
    }

    @Test fun `length weighted accumulation includes partial boundary segments exactly once`() {
        val segments = listOf(
            Triple(0.0, 4.0, 10.0),
            Triple(4.0, 4.0, 999.0), // zero length contributes nothing
            Triple(4.0, 10.0, 20.0)
        )
        assertEquals(100.0 / 6.0, TerrainResearch.lengthWeightedMean(segments, 2.0, 8.0)!!, 1e-9)
        assertEquals(20.0, TerrainResearch.lengthWeightedMean(segments, 4.0, 10.0)!!, 1e-9)
        assertNull(TerrainResearch.lengthWeightedMean(segments, 2.0, 12.0))
        assertNull(TerrainResearch.lengthWeightedMean(segments, 4.0, 4.0))
    }

    @Test fun `strahler is topological and respects stream order rules`() {
        assertEquals(listOf(1,1,1),TerrainResearch.strahlerOrders(intArrayOf(1,2,-1)).toList())
        assertEquals(2,TerrainResearch.strahlerOrders(intArrayOf(2,2,-1))[2])
        assertEquals(2,TerrainResearch.strahlerOrders(intArrayOf(2,3,3,4,-1))[4])
        assertEquals(2,TerrainResearch.strahlerOrders(intArrayOf(2,2,5,4,5,-1))[5])
        assertEquals(3,TerrainResearch.strahlerOrders(intArrayOf(4,4,5,5,6,6,-1))[6])
        assertEquals(2,TerrainResearch.strahlerOrders(intArrayOf(2,2,-1))[2])
        assertTrue(runCatching{TerrainResearch.strahlerOrders(intArrayOf(1,0))}.isFailure)
        assertEquals(2,TerrainResearch.strahlerOrders(intArrayOf(-1,0,0))[0])
    }

    @Test fun `strict nonadjacent crossings are detected once`() {
        assertEquals(0,TerrainResearch.countSelfIntersections(listOf(0.0 to 0.0,1.0 to 0.0,2.0 to 0.0)))
        assertEquals(0,TerrainResearch.countSelfIntersections(listOf(0.0 to 0.0,1.0 to 0.0,1.0 to 1.0,2.0 to 1.0)))
        assertEquals(1,TerrainResearch.countSelfIntersections(listOf(0.0 to 0.0,2.0 to 2.0,0.0 to 2.0,2.0 to 0.0)))
        assertEquals(0,TerrainResearch.countSelfIntersections(listOf(0.0 to 0.0,1.0 to 0.0,1.0 to 1.0)))
    }

    @Test fun `D8 edge mapping follows geometry subdivision count and rejects ambiguity`() {
        for (subdivisions in listOf(1, 4, 8, 16)) {
            val pointCount = 3 * subdivisions + 1
            assertEquals(0, TerrainResearch.geometryEdgeIndex(0, pointCount, 4))
            assertEquals(1, TerrainResearch.geometryEdgeIndex(subdivisions, pointCount, 4))
            assertEquals(2, TerrainResearch.geometryEdgeIndex(3 * subdivisions - 1, pointCount, 4))
        }
        assertTrue(runCatching { TerrainResearch.geometryEdgeIndex(0, 8, 4) }.isFailure)
    }

    @Test fun `route sinuosity is one for a straight route and analytically known for a bend`() {
        assertEquals(1.0, TerrainResearch.routeSinuosity(listOf(0.0 to 0.0, 3.0 to 0.0, 8.0 to 0.0))!!, 1e-9)
        assertEquals(1.4, TerrainResearch.routeSinuosity(listOf(0.0 to 0.0, 3.0 to 0.0, 3.0 to 4.0))!!, 1e-9)
        assertNull(TerrainResearch.routeSinuosity(listOf(2.0 to 2.0, 2.0 to 2.0)))
    }

    @Test fun `paired diagnostic fields map only to the declared schema`() {
        val values = listOf("5", "24301", "1", "1", "0", "0", "1", "1", "0", "0", "2", "4").joinToString(",")
        val fields = TerrainResearch.pairedDiagnosticFields(values)
        assertEquals("1", fields["raw_route_sinuosity"])
        assertEquals("1", fields["smoothed_route_sinuosity"])
        assertEquals("0", fields["raw_self_intersections"])
        assertEquals("2", fields["path_count"])
        assertTrue(runCatching { TerrainResearch.pairedDiagnosticFields("5,24301,1") }.isFailure)
    }

    @Test fun `report refuses old result schema`() {
        assertTrue(runCatching { TerrainResearch.requireReportSchema("{\"resultSchemaVersion\":4}") }.isFailure)
        assertTrue(runCatching { TerrainResearch.requireReportSchema("{}") }.isFailure)
        TerrainResearch.requireReportSchema("{\"resultSchemaVersion\":5}")
    }

    @Test fun `length weighted accumulation handles constant and variable flow and partial windows`() {
        assertEquals(7.0, TerrainResearch.lengthWeightedMean(listOf(Triple(0.0, 10.0, 7.0)), 2.0, 8.0)!!, 1e-9)
        assertEquals(15.0, TerrainResearch.lengthWeightedMean(listOf(Triple(0.0, 5.0, 10.0), Triple(5.0, 10.0, 20.0)), 2.5, 7.5)!!, 1e-9)
        assertNull(TerrainResearch.lengthWeightedMean(listOf(Triple(0.0, 4.0, 1.0)), 2.0, 8.0))
    }
}
