# Architecture dependency before/after - Phase 3B.4a.5.3

Exact-package and logical graphs were recomputed by the unchanged analyzers at every
checkpoint and in the final Checkpoint H run (`raw/final/` inventories). Headline numbers:

| Graph | Baseline (b16fdeb) | Final |
|---|---|---|
| Core main compiled classes | 617 | 708 (final H inventory) - growth is the new stage/workspace classes, each classified by the derived internal inventory |
| Core exact packages / edges | 8 / 13 | 8 packages; edges re-derived in H logs (graph JSON retained) |
| Core exact/logical SCCs | 0 / 0 | 0 / 0 (gate-enforced) |
| Combined classes / packages / edges | 713 / 12 / 30 | 713-class union (android:debug representative, release separate scope); H recount in logs |
| `geography -> geography.regionalstage` | 0 | 0 (preserved; new stages are internal to regionalstage and depend on geography contracts only) |
| `geography.regionalstage -> geography` | 415 class pairs | re-derived in H; direction unchanged, no new upward or orchestration edges |
| Core internal class edges | 2,379 pairs | re-derived; growth explained by stage classes |

Direction invariants verified per checkpoint by `:core:logicalDependencyArchitectureCheck`,
`:core:spatialStreamingArchitectureCheck`, `:core:internalApiArchitectureCheck`,
`repositoryGraphArchitectureCheck` and `moduleResolutionArchitectureCheck`:

- `generation` never references `geography`, regional stages, renderer or research code
  (new generation stage classes sit inside `generation`; `HydrologyNeighbor` is generation-internal).
- `geography` never references `regionalstage` (the 5.1 boundary correction is intact:
  `RegionalTerrainGenerator` object remains in `regionalstage`; its facade in `geography`
  is the pre-existing `RegionalTerrainGenerator.kt` result/config file - untouched).
- Regional stages never reference `RegionalTerrainGenerator` (asserted by the logical policy;
  new stage files call `EffectiveHydrologyGraphIdentity.compute` directly).
- Published results (`RegionalRoutingResult`, snapshot) never reference the mutable
  `RegionalRoutingWorkspace` (forbidden-source rule + retained tests).
- Module DAG unchanged: core standalone; rendering/lwjgl3/android -> core(+rendering);
  research -> core+rendering (isolated executable scope).

Class/package/edge counts legitimately changed because real decomposition added classes;
scope completeness (every compiled class classified) is asserted by the fail-closed
unclassified-package checks rather than by preserving arbitrary counts.
