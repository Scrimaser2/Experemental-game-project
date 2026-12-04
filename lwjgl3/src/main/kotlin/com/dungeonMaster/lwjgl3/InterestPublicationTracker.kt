package com.dungeonMaster.lwjgl3

import com.dungeonMaster.spatial.ChunkKey

/** Remembers only successfully submitted spatial interests for the current runtime. */
internal class InterestPublicationTracker {
    var lastPublished: ChunkKey? = null
        private set

    fun publishIfChanged(chunk: ChunkKey, submit: () -> Unit): Boolean {
        if (chunk == lastPublished) return false
        submit()
        lastPublished = chunk
        return true
    }

    fun invalidate() {
        lastPublished = null
    }
}
