package com.dungeonMaster.lwjgl3.architecturefixtures

/** Pair with TerrainCycleRightFixture to exercise the class graph cycle detector. */
class TerrainCycleLeftFixture {
    fun next(value: TerrainCycleRightFixture): TerrainCycleRightFixture = value
}
