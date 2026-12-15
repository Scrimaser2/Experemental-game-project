# Logical package dependency report

- Scanned compiled classes: 713
- Exact packages: 12
- Exact package edges: 30
- Logical edges: 30
- Nontrivial SCCs: 0
- Violations: 0

## Exact package graph

| From | To | Class references |
|---|---|---:|
| `com.dungeonMaster` | `com.dungeonMaster.generation` | 3 |
| `com.dungeonMaster.android` | `com.dungeonMaster` | 1 |
| `com.dungeonMaster.geography` | `com.dungeonMaster.generation` | 61 |
| `com.dungeonMaster.geography.regionalstage` | `com.dungeonMaster.generation` | 12 |
| `com.dungeonMaster.geography.regionalstage` | `com.dungeonMaster.geography` | 415 |
| `com.dungeonMaster.lwjgl3` | `com.dungeonMaster` | 1 |
| `com.dungeonMaster.lwjgl3` | `com.dungeonMaster.generation` | 2 |
| `com.dungeonMaster.lwjgl3` | `com.dungeonMaster.geography` | 2 |
| `com.dungeonMaster.lwjgl3` | `com.dungeonMaster.rendering.terrain` | 37 |
| `com.dungeonMaster.lwjgl3` | `com.dungeonMaster.runtime.streaming` | 26 |
| `com.dungeonMaster.lwjgl3` | `com.dungeonMaster.runtime.terrain` | 2 |
| `com.dungeonMaster.lwjgl3` | `com.dungeonMaster.spatial` | 61 |
| `com.dungeonMaster.lwjgl3` | `com.dungeonMaster.terrain` | 17 |
| `com.dungeonMaster.rendering.terrain` | `com.dungeonMaster.spatial` | 12 |
| `com.dungeonMaster.rendering.terrain` | `com.dungeonMaster.terrain` | 5 |
| `com.dungeonMaster.runtime.streaming` | `com.dungeonMaster.spatial` | 65 |
| `com.dungeonMaster.runtime.terrain` | `com.dungeonMaster.generation` | 9 |
| `com.dungeonMaster.runtime.terrain` | `com.dungeonMaster.geography` | 16 |
| `com.dungeonMaster.runtime.terrain` | `com.dungeonMaster.geography.regionalstage` | 1 |
| `com.dungeonMaster.runtime.terrain` | `com.dungeonMaster.spatial` | 3 |
| `com.dungeonMaster.spatial` | `com.dungeonMaster.geography` | 57 |
| `com.dungeonMaster.terrain` | `com.dungeonMaster.generation` | 1 |
| `com.dungeonMaster.terrain` | `com.dungeonMaster.geography` | 2 |
| `com.dungeonMaster.terrain` | `com.dungeonMaster.spatial` | 22 |
| `com.dungeonMaster.terrainresearch` | `com.dungeonMaster.generation` | 2 |
| `com.dungeonMaster.terrainresearch` | `com.dungeonMaster.geography` | 1 |
| `com.dungeonMaster.terrainresearch` | `com.dungeonMaster.rendering.terrain` | 14 |
| `com.dungeonMaster.terrainresearch` | `com.dungeonMaster.runtime.terrain` | 1 |
| `com.dungeonMaster.terrainresearch` | `com.dungeonMaster.spatial` | 10 |
| `com.dungeonMaster.terrainresearch` | `com.dungeonMaster.terrain` | 4 |

## Exact-package SCCs

No nontrivial exact-package strongly connected component.

## Logical-layer SCCs

No nontrivial logical-layer strongly connected component.

## Violations

None.
