# Scope and protected source inventory

Measured on the owner tree at `dbdc6bf` + continuation changes.

## Changed scope (this continuation)

- Research sources: `core/src/research/kotlin/com/dungeonMaster/terrainresearch/` (TerrainResearch decomposition, Phase 2F anchor ownership, compatibility provenance, benchmark harness identity).
- Research tests: `core/src/researchTest/kotlin/com/dungeonMaster/terrainresearch/`.
- Verification-only tooling: `tools/research/` (comparator, policies, ledger generator, asset staging).
- Launcher provenance: `benchmarks/scripts/build-local.sh`.
- Evidence: `research/reports/phase3b4a541/` only. `phase3b4a54` and earlier report directories are untouched.

## Protected scope (unchanged)

| Scope | Files | Status |
|---|---:|---|
| `core/src/main` | 127 | `git diff 1790b30..HEAD -- core/src/main` empty |
| `rendering` | 14 (main) | empty diff |
| `android` | 1 (main) | empty diff |
| `lwjgl3` | 26 (main) | empty diff |
| `assets` | 17 | empty diff |
| `docs/architecture/detekt.yml` | 1 | empty diff; SHA-256 `2e554be18ba276c9e8c73bb1ef7b6f026dcbde90ebd0ee328b135d535952fa79` |

No baseline, suppression, exclusion or toolchain change was introduced.
