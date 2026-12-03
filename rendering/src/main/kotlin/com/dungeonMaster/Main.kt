package com.dungeonMaster

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*
import com.dungeonMaster.rendering.terrain.*

import com.badlogic.gdx.Game
import com.badlogic.gdx.Screen

/** Owns shared game resources and switches between the prototype screens. */
class Main : Game() {
    lateinit var assets: GameAssets
        private set

    override fun create() {
        assets = GameAssets()
        showMenu()
    }

    fun showMenu() {
        switchTo(MenuScreen(this))
    }

    fun startNewGame(seed: Long) {
        assets.generateWorld(seed)
        switchTo(WorldMapScreen(this, seed))
    }

    private fun switchTo(next: Screen) {
        screen?.dispose()
        setScreen(next)
    }

    override fun dispose() {
        super.dispose()
        if (::assets.isInitialized) assets.dispose()
    }
}
