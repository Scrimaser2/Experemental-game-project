# Logical package policy

Policy file: `tools/architecture/policy.json` (checked in; the gate fails closed
on any exact package not classified there).

## Node mapping (exact → logical)

| Exact package | Logical node |
|---|---|
| `com.dungeonMaster.generation` | `generation` |
| `com.dungeonMaster.geography` | `geography` |
| `com.dungeonMaster.geography.regionalstage` | `regional.stage` |
| `…regionalstage.RegionalTerrainGenerator` (+ nested `$…`) | `regional.orchestration` (class + prefix override) |
| `com.dungeonMaster.spatial` | `spatial` |
| `com.dungeonMaster.terrain` | `terrain` |
| `com.dungeonMaster.runtime.streaming` | `runtime.streaming` |
| `com.dungeonMaster.runtime.terrain` | `runtime.terrain` |
| `com.dungeonMaster.terrainresearch` | `terrainresearch` |

All eight exact packages are required in scope; a missing or empty package, an
unclassified new package, or an unresolved internal class reference fails the
gate. New classes in classified packages are discovered automatically from the
compiled class inventory (no class allowlist).

## Forbidden logical dependencies (ARCH-010)

- `generation` -/-> `geography`, `regional.stage`, `regional.orchestration`,
  `terrainresearch` (global hydrology independence, pre-existing rule).
- `geography` -/-> `regional.stage`, `regional.orchestration`, `terrainresearch`
  (contracts/kernels are lower than stages/orchestration).
- `regional.stage` -/-> `regional.orchestration`, `terrainresearch`.
- `regional.orchestration` -/-> `terrainresearch`.
- `spatial`, `terrain`, `runtime.streaming` -/-> `regional.stage`,
  `regional.orchestration` (lower infrastructure must not depend upward).

Class rule: published `RegionalRoutingResult` and `RegionalSnapshotAssembler`
must not depend on the mutable `RegionalRoutingWorkspace` (also enforced by the
legacy spatial gate).

## Graph semantics

Exact JVM package graph from binary class names (file-path inventory); logical
graph maps each class to its logical node. Same-package collaboration is not a
cycle at package level. Tarjan SCC over exact packages; every nontrivial SCC
reports a real directed cycle path (BFS-verified inside the SCC) with a
representative source→target class edge per hop. Tails reaching an SCC are not
SCC members. Output is stable-sorted JSON/CSV/Markdown under
`core/build/reports/logical-dependency/`.
