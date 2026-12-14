package com.dungeonMaster.geography.regionalstage

/** Follows resolved downstream links and returns their terminal child, preserving cycle failure. */
internal object RegionalResolvedTerminalResolver {
    fun resolve(start: Int, downstream: IntArray): Int {
        var at = start
        val seen = hashSetOf<Int>()
        while (at in downstream.indices && seen.add(at)) {
            val next = downstream[at]
            if (next < 0) return at
            at = next
        }
        return -1
    }
}
