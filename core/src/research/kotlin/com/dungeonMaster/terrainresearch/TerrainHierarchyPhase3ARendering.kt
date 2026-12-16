package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*

import com.dungeonMaster.generation.*
import java.io.File
import java.awt.Color
import java.awt.image.BufferedImage
import javax.imageio.ImageIO

/** Rendering and contract serialization for the Phase 3A pilot. */
object TerrainHierarchyPhase3ARendering {
    internal fun contractJson(c: RegionHydrologyContract): String = buildString {
        append("{\"version\":${c.version},\"generatorVersion\":\"${c.generatorVersion}\",\"seed\":${c.seed},")
        append("\"bounds\":{\"minX\":${c.bounds.minX},\"minY\":${c.bounds.minY},\"width\":${c.bounds.width},\"height\":${c.bounds.height}},")
        append("\"parentSize\":${c.parentSize},\"parentCellIds\":[${c.parentCellIds.joinToString()}],\"ports\":[")
        append(c.ports.joinToString(",") { "{\"id\":\"${it.id}\",\"riverId\":\"${it.riverId}\",\"parentCell\":${it.parentCell},\"x\":${it.x},\"y\":${it.y},\"annualFlowM3\":${it.annualFlowM3},\"watershedId\":${it.watershedId},\"destination\":\"${it.downstreamDestination}\",\"incoming\":${it.incoming}}" })
        append("],\"catchments\":[${c.parentCatchments.joinToString(",") { "{\"parentCell\":${it.parentCell},\"watershedId\":${it.watershedId},\"destination\":\"${it.destination}\"}" }}],")
        append("\"boundaryElevationsM\":{${c.boundaryElevationsM.entries.joinToString(",") { "\"${it.key}\":${it.value}" }}},")
        append("\"lakes\":[${c.lakes.joinToString(",") { "{\"id\":\"${it.lakeId}\",\"surfaceElevationM\":${it.surfaceElevationM},\"endorheic\":${it.endorheic},\"spillwayDestination\":${it.spillwayDestination?.let { d -> "\"$d\"" } ?: "null"}}" }}]}")
    }

    internal fun renderDiagnostic(values:DoubleArray,w:Int,h:Int,file:File) {
        val image=BufferedImage(w,h,BufferedImage.TYPE_INT_RGB)
        val lo=values.minOrNull()?:0.0; val hi=values.maxOrNull()?:1.0
        for(y in 0 until h) for(x in 0 until w) { val v=((values[y*w+x]-lo)/(hi-lo).coerceAtLeast(1e-9)).coerceIn(0.0,1.0)
            image.setRGB(x,h-1-y,Color((45+180*v).toInt(),(55+155*v).toInt(),(65+100*v).toInt()).rgb) }
        ImageIO.write(image,"png",file)
    }

    internal fun renderRivers(result:RegionalHydrologyResult,file:File) {
        val w=result.widthCells; val h=result.heightCells
        val image=BufferedImage(w,h,BufferedImage.TYPE_INT_RGB)
        val lo=result.elevationM.minOrNull()?:0.0; val hi=result.elevationM.maxOrNull()?:1.0
        for(y in 0 until h) for(x in 0 until w) {
            val v=((result.elevationM[y*w+x]-lo)/(hi-lo).coerceAtLeast(1e-9)).coerceIn(0.0,1.0)
            image.setRGB(x,h-1-y,Color((35+115*v).toInt(),(50+105*v).toInt(),(35+65*v).toInt()).rgb)
        }
        for(i in result.downstream.indices) { val d=result.downstream[i]
            if(d>=0&&result.riverIds[i]!=null){image.setRGB(i%w,h-1-i/w,Color(20,105,220).rgb);image.setRGB(d%w,h-1-d/w,Color(20,105,220).rgb)}
        }
        for(port in result.contract.ports) {
            val x=(((port.x-result.contract.bounds.minX)/result.cellSizeM)-0.5).toInt().coerceIn(0,w-1)
            val y=(((port.y-result.contract.bounds.minY)/result.cellSizeM)-0.5).toInt().coerceIn(0,h-1)
            image.setRGB(x,h-1-y,if(port.incoming)Color.GREEN.rgb else Color.RED.rgb)
        }
        ImageIO.write(image,"png",file)
    }

    internal fun renderGlobal(world:GeneratedWorld,bounds:RegionBounds,file:File) {
        val n=world.size; val image=BufferedImage(n,n,BufferedImage.TYPE_INT_RGB)
        val values=world.fields.height.flatMap{it.asIterable()}; val lo=values.minOrNull()?:0f; val hi=values.maxOrNull()?:1f
        for(y in 0 until n) for(x in 0 until n) {
            val v=((world.fields.height[y][x]-lo)/(hi-lo).coerceAtLeast(1e-6f)).coerceIn(0f,1f)
            image.setRGB(x,n-1-y,if(world.hydrology.riverMask[y*n+x]) Color(20,115,210).rgb else Color((40+170*v).toInt(),(55+155*v).toInt(),(70+105*v).toInt()).rgb)
        }
        val scale=(n-1)/350_000.0; val x0=(bounds.minX*scale).toInt(); val x1=((bounds.minX+bounds.width)*scale).toInt(); val y0=(bounds.minY*scale).toInt(); val y1=((bounds.minY+bounds.height)*scale).toInt()
        for(x in x0..x1){image.setRGB(x,n-1-y0,Color.RED.rgb);image.setRGB(x,n-1-y1,Color.RED.rgb)}
        for(y in y0..y1){image.setRGB(x0,n-1-y,Color.RED.rgb);image.setRGB(x1,n-1-y,Color.RED.rgb)}
        ImageIO.write(image,"png",file)
    }

    internal fun renderStitched(left:RegionalHydrologyResult,right:RegionalHydrologyResult,file:File) {
        require(left.widthCells==right.widthCells && left.heightCells==right.heightCells && left.cellSizeM==right.cellSizeM)
        val lo=minOf(left.elevationM.minOrNull()?:0.0,right.elevationM.minOrNull()?:0.0)
        val hi=maxOf(left.elevationM.maxOrNull()?:1.0,right.elevationM.maxOrNull()?:1.0)
        val image=BufferedImage(left.widthCells*2,left.heightCells,BufferedImage.TYPE_INT_RGB)
        for(y in 0 until left.heightCells) for(x in 0 until left.widthCells*2) {
            val source=if(x<left.widthCells) left.elevationM[y*left.widthCells+x] else right.elevationM[y*right.widthCells+x-left.widthCells]
            val v=((source-lo)/(hi-lo).coerceAtLeast(1e-9)).coerceIn(0.0,1.0)
            image.setRGB(x,left.heightCells-1-y,Color((45+180*v).toInt(),(55+155*v).toInt(),(65+100*v).toInt()).rgb)
        }
        ImageIO.write(image,"png",file)
    }
}
