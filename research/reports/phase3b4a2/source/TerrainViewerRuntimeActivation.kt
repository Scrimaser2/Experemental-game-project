package com.dungeonMaster.lwjgl3

/** Publishes a replacement runtime's services before retiring the previous runtime. */
internal class TerrainViewerRuntimeActivation<R : AutoCloseable>(
    private val invalidatePublication: () -> Unit,
    private val install: (R) -> Unit
) : AutoCloseable {
    private var active: R? = null
    private var closed = false

    fun activate(next: R) {
        check(!closed) { "Runtime activation is closed" }
        if (active === next) return
        val previous = active
        invalidatePublication()
        try {
            install(next)
        } catch (failure: Throwable) {
            try { next.close() } catch (cleanupFailure: Throwable) { failure.addSuppressed(cleanupFailure) }
            throw failure
        }
        active = next
        previous?.close()
    }

    override fun close() {
        if (closed) return
        closed = true
        val previous = active
        active = null
        previous?.close()
    }
}
