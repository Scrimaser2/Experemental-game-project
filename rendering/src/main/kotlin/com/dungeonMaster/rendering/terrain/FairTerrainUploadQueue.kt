package com.dungeonMaster.rendering.terrain

import java.util.ArrayDeque

/** Bounded queue for completed CPU meshes; a deferred candidate moves behind the current frame's peers. */
class FairTerrainUploadQueue<T>(private val capacity: Int) {
    private val values = ArrayDeque<T>()

    init { require(capacity > 0) }

    val size: Int get() = values.size

    fun offer(value: T): Boolean {
        if (values.size >= capacity) return false
        values.addLast(value)
        return true
    }

    fun poll(): T? = values.pollFirst()

    /** Called after poll; preserving the item at the tail makes one frame's attempt snapshot fair. */
    fun defer(value: T) {
        check(values.size < capacity) { "A polled queue item always owns one slot for deferral" }
        values.addLast(value)
    }

    fun removeIf(predicate: (T) -> Boolean): Int {
        var removed = 0
        val iterator = values.iterator()
        while (iterator.hasNext()) {
            if (predicate(iterator.next())) {
                iterator.remove()
                removed++
            }
        }
        return removed
    }
}
