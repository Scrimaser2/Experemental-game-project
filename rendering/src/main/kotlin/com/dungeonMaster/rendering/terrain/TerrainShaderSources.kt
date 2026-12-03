package com.dungeonMaster.rendering.terrain

/** Classpath resources shared by desktop and Android rendering adapters. */
object TerrainShaderSources {
    val vertex: String by lazy { load("/shaders/terrain/terrain.vert") }
    val fragment: String by lazy { load("/shaders/terrain/terrain.frag") }

    private fun load(path: String): String = TerrainShaderSources::class.java.getResourceAsStream(path)?.bufferedReader()?.use { it.readText() }
        ?: error("Missing terrain shader resource: $path")
}
