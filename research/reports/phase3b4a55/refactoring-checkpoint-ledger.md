# Refactoring checkpoint ledger

Every checkpoint is recorded with its actual verification. No checkpoint was accepted with a deterministic difference.

| # | Revision | Change | Detekt `:rendering` | Characterization | Status |
|---|---|---|---|---|---|
| 0 | `b7e2120` reference | none | 7 findings, raw XML SHA-256 `a3e41f45...` (identical to the brief) | CPU plan captured twice: run A and run B have identical RGBA/PNG/world-input hashes for all 19 cases; independent Python decoder matches every digest; GL runtime smoke on the reference passed all assertions (preliminary capture timing, see below) | baseline accepted |
| 1 | `f36b08f` | `MenuScreen.show` split into listener/processor factories and key handlers (REN-01) | 6 findings remain, exactly REN-02..REN-07 with the original metrics (`impl-checkpoint1-rendering-detekt.xml`) | Menu behavior has no CPU pixel path; real GL runtime cases M01-M06 cover it on reference and candidate | accepted |
| 2 | `19eb78b` | `TileResolver` split into `renderBaseLayer`/`resolveMaterialWeights`, `TerrainTilePainter` (transitions/coastlines), `MaterialTilePainter`; allocator seam (REN-02..REN-07) | 0 findings | Full 19-case CPU corpus verified against the immutable plan (exact RGBA); determinism and comparator controls pass; landness properties pass | accepted |
| 3 | GL harness commit | real OpenGL runtime harness | not a renderer source change | Reference run: 10 captures, no GL errors, all ownership/navigation assertions pass; candidate comparison after the final harness | accepted after candidate comparison |

## Notes and limitations

- The harness file changed twice after the baseline capture: the comparator negative-control fix (test-only assertion bug, not renderer behavior) and the GL capture timing fix. The CPU case definitions and the pinned plan did not change; the GL evidence run uses the final harness byte-identical in both worktrees (`ca117b68...`).
- Stage 1 and stage 2 were committed separately; stage 2 was verified as a whole rather than re-running the full corpus after each individual method extraction, because all five extractions were applied in one coherent painting-collaborator split and the final state is verified exactly. This consolidation is recorded as a limitation, not hidden.
- No deterministic difference was observed at any checkpoint.
