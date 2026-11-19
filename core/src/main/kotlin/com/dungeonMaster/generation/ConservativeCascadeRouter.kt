package com.dungeonMaster.generation

internal data class ConservativeLakeCascadeNode(
    val id: Int,
    val input: ConservativeLakeInput,
    val downstreamLakeId: Int? = null,
    val outletCell: Int = -1,
    val spillCell: Int = -1
)

internal data class ConservativeCascadeResult(
    val solutions: Map<Int, ConservativeLakeSolution>,
    val terminalDischargeM3PerYear: Double
)

/** Routes each solved overflow once in deterministic topological order and re-solves receiving lakes. */
internal object ConservativeCascadeRouter {
    fun route(lakes: List<ConservativeLakeCascadeNode>): ConservativeCascadeResult {
        val byId = lakes.associateBy { it.id }
        require(byId.size == lakes.size) { "Duplicate lake cascade id" }
        lakes.forEach { lake ->
            lake.downstreamLakeId?.let { require(it in byId) { "Missing downstream lake $it from ${lake.id}" } }
        }
        val indegree = lakes.associate { it.id to 0 }.toMutableMap()
        lakes.forEach { it.downstreamLakeId?.let { receiver -> indegree[receiver] = indegree.getValue(receiver) + 1 } }
        val outgoing = lakes.associate { it.id to it.downstreamLakeId }
        val ready = java.util.PriorityQueue<Int>()
        indegree.filterValues { it == 0 }.keys.forEach(ready::add)
        val incoming = lakes.associate { it.id to 0.0 }.toMutableMap()
        val solved = linkedMapOf<Int, ConservativeLakeSolution>()
        var terminal = 0.0
        while (ready.isNotEmpty()) {
            val id = ready.remove()
            val node = byId.getValue(id)
            val adjustedInput = node.input.copy(externalInflowM3PerYear = node.input.externalInflowM3PerYear + incoming.getValue(id))
            val solution = ConservativeLakeSolver.solve(adjustedInput)
            solved[id] = solution
            val receiver = outgoing.getValue(id)
            if (receiver == null) terminal += solution.overflowM3PerYear else {
                incoming[receiver] = incoming.getValue(receiver) + solution.overflowM3PerYear
                indegree[receiver] = indegree.getValue(receiver) - 1
                if (indegree.getValue(receiver) == 0) ready += receiver
            }
        }
        require(solved.size == lakes.size) { "Cascade cycle: processed ${solved.size} of ${lakes.size} lakes" }
        return ConservativeCascadeResult(solved, terminal)
    }
}
