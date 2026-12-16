# Refactoring checkpoint ledger (Phase 3B.4a.5.4)

| Checkpoint | Scope | Original findings | Resolved | Remaining | Status |
|---|---|---:|---:|---:|---|
| A | Baseline, contracts, AUD-53 reconciliation | 0 | 0 | 185 | COMPLETED |
| B | Flow / D-infinity / compatibility | 31 | 31 | 154→0 for B family | COMPLETED (flow family clean) |
| C | Baseline terrain and noise experiments | 31 | 6 (TerrainNoiseResearch) | 25 (TerrainResearch) | PARTIAL |
| D | Resolution, topology, Phase2F | 51 | 51 family reduced; see below | 0 in TerrainResolution/Topology; Phase2F 17→... | PARTIAL |
| E | Hierarchy, transition, replay | 47 | 19 (3A1, 3A1b, 3A2, 3A4a, partition) | 20 (3A2bReplay) | PARTIAL |
| F | Runtime benchmark protocol | 7 | 7 | 0 | COMPLETED |
| G | Standalone asset tools | 18 | 18 | 0 | COMPLETED |

## Verified final Detekt state (raw XML under `raw/`)

| Scope | Baseline | Final (this session) |
|---|---:|---:|
| `:core:detektMain` | 0 | 0 |
| `:core:detektResearch` | 167 | 45 |
| `:research:detekt` | 18 | 0 |
| `:rendering:detekt` | 7 | 7 (inherited, unchanged) |
| `:lwjgl3:detekt` | 0 | 0 (not rerun this session) |
| `:android:detekt` | 0 | 0 (not rerun this session) |

Unique non-overlapping research total: 185 → 45. Root `check` still expected to fail only on the seven inherited Rendering findings.

## Remaining debt (exact)

| File | Findings | Nature |
|---|---:|---|
| `core/src/research/.../TerrainHierarchyPhase3A2bReplay.kt` | 20 | `main` (1221 Detekt lines, MCC 533), hashing helpers, L1 artifact writer |
| `core/src/research/.../TerrainResearch.kt` | 25 | `main` (333 Detekt lines), measurement/report/diagnostics methods |

All other 19 affected baseline files are at zero findings.
