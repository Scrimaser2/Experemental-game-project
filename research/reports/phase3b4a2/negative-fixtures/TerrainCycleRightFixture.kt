package com.dungeonMaster.lwjgl3.architecturefixtures

/** Pair with TerrainCycleLeftFixture to exercise the class graph cycle detector. */
class TerrainCycleRightFixture {
    fun previous(value: TerrainCycleLeftFixture): TerrainCycleLeftFixture = value
}
