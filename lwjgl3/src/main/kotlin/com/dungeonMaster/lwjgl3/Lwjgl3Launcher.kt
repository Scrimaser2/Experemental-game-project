package com.dungeonMaster.lwjgl3

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.rendering.terrain.*

import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration
import com.dungeonMaster.Main

/** Starts the shared Kotlin game on desktop. */
object Lwjgl3Launcher {
    @JvmStatic
    fun main(args: Array<String>) {
        if (StartupHelper.startNewJvmIfRequired()) return
        Lwjgl3Application(Main(), defaultConfiguration())
    }

    private fun defaultConfiguration() = Lwjgl3ApplicationConfiguration().apply {
        setTitle("Dungeon master")
        useVsync(true)
        setForegroundFPS(Lwjgl3ApplicationConfiguration.getDisplayMode().refreshRate + 1)
        setWindowedMode(1920, 1080)
        setWindowIcon("libgdx128.png", "libgdx64.png", "libgdx32.png", "libgdx16.png")
    }
}
