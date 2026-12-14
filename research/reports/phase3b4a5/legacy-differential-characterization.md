# Legacy differential characterization

Companion to `legacy-flow-compatibility.md` (question, source analysis, conclusion). This document
records the corpus and the characterization schema.

## Corpus

| Parameter | Value |
|---|---|
| Seeds | 24301, 285101, 229668 |
| World size | 175 × 175 (default production configuration) |
| Hydrology config | `HydrologyConfig()` (established defaults) |
| Legacy entrypoint | `EffectiveHydrologyGraphBuilder.fromLegacy(world)` |
| Historical baseline | line-faithful oracle of the propagation at `51c863afd9d615b351a029a9a544373602c4ffbe` |
| Comparison | exact raw-bit equality per edge id |

The oracle is not a mock of the current code: it reproduces the historical last-occurrence
`associateBy` lookup, the historical priority-queue order, the historical outflow and edge-volume
expressions, and the historical cycle guard. Using the historical source as an oracle avoids
building a second full revision of the repository while preserving its exact arithmetic.

## Compared state

Nodes (id, kind, storage), edges (id, endpoints, volume bits, type, parent cell, provenance),
sources (id, node, volume bits, type, physical cell), losses, terminals and lake equilibria.

## Reachable case coverage (across corpus)

| Case | Present |
|---|---|
| Repeated outlet identities | yes |
| Ordinary terrestrial loss | yes |
| Boundary discharge | yes |
| Ocean terminal | yes |
| Lake overflow edge | yes |

## Results

All three seeds: every edge volume bit-equal to the historical oracle; published identities,
sources, losses, terminals and equilibria equal. Graph fingerprints are recorded in
`legacy-flow-compatibility.md`.

## Limits

- The historical revision is not compiled and executed as a separate binary; the oracle is a
  source-derived reimplementation whose fidelity is reviewed line by line.
- One world size and one default configuration.
- Legacy Flow is not compared with Conservative Flow; their policies are intentionally different.
