package com.dungeonMaster.lwjgl3.architecturefixtures

import com.badlogic.gdx.graphics.Mesh

/** Negative bytecode fixture: jdeps must report a direct screen-style Mesh dependency. */
class TerrainMeshAllocationFixture {
    fun disposeTerrainMesh(mesh: Mesh) = mesh.dispose()
}
