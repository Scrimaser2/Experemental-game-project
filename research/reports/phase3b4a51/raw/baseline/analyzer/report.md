# Logical package dependency report

- Scanned compiled classes: 617
- Exact packages: 8
- Exact package edges: 13
- Logical edges: 13
- Nontrivial SCCs: 1
- Violations: 75

## Exact package graph

| From | To | Class references |
|---|---|---:|
| `com.dungeonMaster.geography` | `com.dungeonMaster.generation` | 69 |
| `com.dungeonMaster.geography` | `com.dungeonMaster.geography.regionalstage` | 74 |
| `com.dungeonMaster.geography.regionalstage` | `com.dungeonMaster.generation` | 4 |
| `com.dungeonMaster.geography.regionalstage` | `com.dungeonMaster.geography` | 317 |
| `com.dungeonMaster.runtime.streaming` | `com.dungeonMaster.spatial` | 65 |
| `com.dungeonMaster.runtime.terrain` | `com.dungeonMaster.generation` | 9 |
| `com.dungeonMaster.runtime.terrain` | `com.dungeonMaster.geography` | 17 |
| `com.dungeonMaster.runtime.terrain` | `com.dungeonMaster.spatial` | 3 |
| `com.dungeonMaster.spatial` | `com.dungeonMaster.geography` | 57 |
| `com.dungeonMaster.terrain` | `com.dungeonMaster.generation` | 1 |
| `com.dungeonMaster.terrain` | `com.dungeonMaster.geography` | 2 |
| `com.dungeonMaster.terrain` | `com.dungeonMaster.spatial` | 22 |
| `com.dungeonMaster.terrainresearch` | `com.dungeonMaster.generation` | 1 |

## SCCs

- Packages: com.dungeonMaster.geography, com.dungeonMaster.geography.regionalstage
  Cycle: com.dungeonMaster.geography -> com.dungeonMaster.geography.regionalstage -> com.dungeonMaster.geography
  Edge: `com.dungeonMaster.geography.AdaptiveRegionalRefinement` -> `com.dungeonMaster.geography.regionalstage.ConflictAwareRegionalRouter`
  Edge: `com.dungeonMaster.geography.regionalstage.AdaptiveCandidateRoute` -> `com.dungeonMaster.geography.AdaptiveFlowPath`

## Violations

- [ARCH-001] forbidden package cycle: com.dungeonMaster.geography -> com.dungeonMaster.geography.regionalstage -> com.dungeonMaster.geography
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
- [ARCH-010] geography contracts/kernels are lower than regional stages and must not depend upward on them
