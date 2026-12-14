# Legacy Flow compatibility

## Question

The historical monolith at `51c863afd9d615b351a029a9a544373602c4ffbe` used
`nodes.associateBy { it.id }` (last occurrence wins) for flow propagation while publishing
`nodes.distinctBy { it.id }` (first occurrence wins). The extracted
`EffectiveHydrologyFlowPropagation.propagate` deduplicates before propagation. Is there a
reachable semantic difference?

## Source analysis

Historical propagation (`EffectiveHydrology.kt`, legacy path):

```kotlin
val nodeById = nodes.associateBy { it.id }                  // last occurrence
val indegree = nodes.associate { it.id to ... }             // id-keyed
require(order.size == nodes.distinctBy { it.id }.size)      // cycle guard
...
return EffectiveHydrologyGraphV1(nodes.distinctBy { it.id }, populatedEdges, ...)  // first occurrence published
```

Current propagation (`EffectiveHydrologyFlowPropagation.kt`):

```kotlin
val uniqueNodes = nodes.distinctBy { it.id }
val nodeById = uniqueNodes.associateBy { it.id }
```

The only semantic difference is which duplicate record supplies the node `kind` during
propagation. Edge-volume formulas are otherwise identical (verified expression by expression,
including the `LAKE_OVERFLOW` cases).

Legacy node construction sites (`EffectiveHydrologyTopologyPreparation.kt`,
`LegacyEffectiveHydrologyTopologyBuilder`):

| Identity | Construction kind | Can repeat? |
|---|---|---|
| `cell:<n>` | `RASTER_DRAINAGE`, once per land non-lake cell | no |
| `lake-node:<id>` | `LAKE`/`ENDORHEIC_LAKE`, once per lake | no |
| `ocean:<n>` | `OCEAN_OUTLET`, appended per edge | yes, identical kind |
| `boundary:<n>` | `WORLD_BOUNDARY_OUTLET`, appended per edge | yes, identical kind |

`EffectiveHydrologyNode` duplicates therefore always carry the same kind and storage change
(default 0.0). Last-wins and first-wins select equal records.

## Differential corpus

`LegacyFlowCompatibilityTest` runs the historical algorithm as a line-faithful analytical oracle
against the current `EffectiveHydrologyGraphBuilder.fromLegacy` for seeds 24301, 285101, 229668
(175² world, default configuration).

| Seed | Nodes | Edges | Terminals | Graph fingerprint |
|---|---:|---:|---:|---|
| 24301 | 12 338 | 11 989 | 347 | `d9cc1b822ab221d9b32450fedd6df7793b84db05dcc89f32ca27182917cadce5` |
| 285101 | 5 783 | 5 434 | 349 | `b5cd22f851bca1d585d105179fb12d48128b38f8b483b3a8e8916f34b3dd6665` |
| 229668 | 23 893 | 23 227 | 663 | `8eb3df0e639f3a51194daab96201c9e5527f5ea35973b1b3eb42f777e2b54377` |

Compared exactly: nodes, edges (id, endpoints, volume bits, type, parent cell, provenance),
sources, losses, terminals and lake equilibria. All edges are bit-identical between the historical
oracle and the current implementation.

Corpus coverage: ordinary terrestrial losses, boundary discharge, ocean terminals, lake overflow
edges and repeated outlet identities are all present across the corpus.

## Negative control

A synthetic duplicate with deliberately divergent kinds (`lake` as `LAKE` and as
`OCEAN_OUTLET`) makes last-wins and first-wins produce different overflow volumes (0.0 vs 10.0).
The oracle is therefore sensitive to the property under test; the corpus proves the property never
occurs in reachable legacy construction.

## Conclusion

No compatibility difference was demonstrated. No production correction was needed. The historical
last-occurrence behavior is semantically equivalent to the extracted first-occurrence
deduplication for every identity produced by the legacy construction sites, and this is
established by differential execution, not by equal node kinds in one world.
