# Graph delta

`repositoryGraphArchitectureCheck` (ARCH-001/010) over compiled production outputs. The
5.6 change adds no production class: the tooling is Python and the rendering addition is a test
class plus a test resource. The expected delta against the 5.5 evidence is therefore zero. The
actual 5.6 run output (`raw/verification/10-architecture-check.*`) is authoritative.

## Control points

| Scope | 5.4.4 closeout | 5.5 | 5.6 (expected) | Delta 5.5 -> 5.6 |
|---|---:|---:|---:|---:|
| core classes | 708 | 708 | 708 | 0 |
| rendering classes | 38 | 41 | 41 | 0 |
| lwjgl3 classes | 49 | 49 | 49 | 0 |
| research (execution scope) | 17 | 17 | 17 | 0 |
| android-debug | 1 | 1 | 1 | 0 |
| android-release | 1 | 1 | 1 | 0 |
| **combined classes** | **813** | **816** | **816** | **0** |
| exact packages | 12 | 12 | 12 | 0 |
| package edges | 30 | 30 | 30 | 0 |
| exact SCCs | 0 | 0 | 0 | 0 |
| logical SCCs | 0 | 0 | 0 | 0 |

## Explicable differences from the 5.4.4 baseline

- 813 -> 816 (+3): `TerrainTilePainter`, `MaterialTilePainter` and the file facade holding the
  shared tile constant, all in `com.dungeonMaster.generation` of the `rendering` module
  (renderer scope 38 -> 41). They are production classes with real callers, discovered by the
  automatic scope walk; no package or edge was added.
- No class was removed, renamed or merged. The set difference is exactly those three fully
  qualified names (5.5 `architecture-qualification.md`).
- Android debug and release are mutually exclusive variants; the combined union uses debug as
  the logged representative and the release scope is analyzed separately.

## Forbidden edges and SCCs

None: every mandatory module direction is satisfied and both exact and logical SCC counts are 0
in each scope. A new cycle or forbidden edge in 5.6 would be a regression even if the total class
count stayed equal, which is why the set-level delta above is recorded rather than only the size.
