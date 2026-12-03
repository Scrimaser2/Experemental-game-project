package com.dungeonMaster.terrainresearch

import com.dungeonMaster.geography.*
import com.dungeonMaster.spatial.*
import com.dungeonMaster.runtime.terrain.*
import com.dungeonMaster.runtime.streaming.*
import com.dungeonMaster.terrain.*

internal data class D8GraphAuditResult(val invalidReferenceCount: Int, val cycleCount: Int)

/** Linear-time checks for a one-receiver D8 graph; -1 is the only valid terminal reference. */
internal object D8GraphAudit {
    fun inspect(downstream: IntArray): D8GraphAuditResult {
        var cycles = 0
        val state = ByteArray(downstream.size)
        for (start in downstream.indices) {
            if (state[start].toInt() != 0) continue
            val trail = ArrayList<Int>()
            var at = start
            while (at in downstream.indices && state[at].toInt() == 0) {
                state[at] = 1
                trail += at
                at = downstream[at]
            }
            if (at in downstream.indices && state[at].toInt() == 1) cycles++
            trail.forEach { state[it] = 2 }
        }
        val invalid = downstream.count { it < -1 || it >= downstream.size }
        return D8GraphAuditResult(invalid, cycles)
    }
}
