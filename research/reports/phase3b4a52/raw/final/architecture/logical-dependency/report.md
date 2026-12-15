# Logical package dependency report

- Scanned compiled classes: 617
- Exact packages: 8
- Exact package edges: 13
- Logical edges: 16
- Nontrivial SCCs: 0
- Violations: 0

## Exact package graph

| From | To | Class references |
|---|---|---:|
| `com.dungeonMaster.geography` | `com.dungeonMaster.generation` | 61 |
| `com.dungeonMaster.geography.regionalstage` | `com.dungeonMaster.generation` | 12 |
| `com.dungeonMaster.geography.regionalstage` | `com.dungeonMaster.geography` | 415 |
| `com.dungeonMaster.runtime.streaming` | `com.dungeonMaster.spatial` | 65 |
| `com.dungeonMaster.runtime.terrain` | `com.dungeonMaster.generation` | 9 |
| `com.dungeonMaster.runtime.terrain` | `com.dungeonMaster.geography` | 16 |
| `com.dungeonMaster.runtime.terrain` | `com.dungeonMaster.geography.regionalstage` | 1 |
| `com.dungeonMaster.runtime.terrain` | `com.dungeonMaster.spatial` | 3 |
| `com.dungeonMaster.spatial` | `com.dungeonMaster.geography` | 57 |
| `com.dungeonMaster.terrain` | `com.dungeonMaster.generation` | 1 |
| `com.dungeonMaster.terrain` | `com.dungeonMaster.geography` | 2 |
| `com.dungeonMaster.terrain` | `com.dungeonMaster.spatial` | 22 |
| `com.dungeonMaster.terrainresearch` | `com.dungeonMaster.generation` | 1 |

## Exact-package SCCs

No nontrivial exact-package strongly connected component.

## Logical-layer SCCs

No nontrivial logical-layer strongly connected component.

## Violations

None.
