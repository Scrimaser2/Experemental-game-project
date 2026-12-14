# Legacy Flow cross-revision comparison (actual historical run)

Method: isolated detached worktree at
`51c863afd9d615b351a029a9a544373602c4ffbe` (created with `git worktree add`,
removed afterwards) versus the candidate tree at `b13a292`. The active worktree
was never reset. In each tree the identical observation-only harness
(`raw/legacy-harness/LegacyCrossRevisionHarnessTest.kt`, SHA-256
`c2f68f514f0109d80fe381e4e23f6b1c5bb7d87a67be10e96188d351c5a80451`, copied
byte-identically into both; candidate copy deleted after the run) generated
worlds with `WorldModelGenerator(175)`, `HydrologyConfig()` (verified default
configuration in both revisions) and seeds 24301 / 285101 / 229668, called the
actual `EffectiveHydrologyGraphBuilder.fromLegacy(world)`
(`internal object` in both revisions), then `EffectiveHydrologyValidator.validate`
and `validateSpatialPaths`, and emitted every published field in both schemas.

Schema compatibility: `EffectiveHydrologyGraphV1`, `EffectiveFlowEdge`,
`EffectiveHydrologyNode`, `HydrologicalSource/Loss`, `LakeEquilibriumRecord`,
`EffectiveHydrologyAudit`/`EffectiveWaterBalance` and `SpatialPathAudit` have
**identical field sets** in both revisions (verified by source inspection), so
every emitted field is comparable; there are no historical-only or
candidate-only published fields to mark not-comparable. The harness modifies no
production numerical code (only added test source in the historical worktree).

## Result: byte-identical on all three seeds

| Seed | World digest | Graph digest | Nodes | Edges | Sources | Losses | Terminals |
|---|---|---|---:|---:|---:|---:|---:|
| 24301 | `a8c97541…` | `fc52ade4…` | 12338 | 11989 | 12970 | 21164 | 347 |
| 285101 | `b7036779…` | `f887edd4…` | 5783 | 5434 | 5456 | 9328 | 349 |
| 229668 | `2674cb10…` | `54b8d989…` | 23893 | 23227 | 30362 | 45245 | 663 |

Full outputs: 32,003,590 bytes each, SHA-256
`aadaa5d111449fb66513bb8d30816add3a177922ef0de3c75afccd1b81b7c121` on **both**
sides (`cmp` identical). The retained observation copy is stored losslessly
compressed (`raw/legacy/legacy-observations-identical-historical-and-candidate.txt.xz`,
SHA-256 `0148ab151dba60119b28891796b66ce47c7ad8471a3377e30f9202163223807a`;
one copy suffices because both sides are proven identical by hash). Because the
world digests also match, the equivalence covers world generation inputs as well
as the Legacy graph construction/propagation itself.

Coverage within the corpus: ordinary terrestrial sources/losses,
`OCEAN_DISCHARGE` and `WORLD_BOUNDARY_DISCHARGE` edges, `LAKE_OVERFLOW` edges
(50 / 4 / 100) and `LAKE_INLET`, `ENDORHEIC_LAKE` nodes (2 / 0 / 3),
`OCEAN_OUTLET`/`WORLD_BOUNDARY_OUTLET` terminals. Duplicate outlet
identities: published graphs contain distinct node ids (first-occurrence
dedup); the pre-dedup duplicate topology for the same three seeds is proven by
the retained `GlobalHydrologyRetainedContractTest` legacy-topology test, and
the divergent-duplicate negative control remains in
`LegacyFlowCompatibilityTest`. `UNSUPPORTED_TERMINAL` node kind does not occur
in these three seeds — no universal equivalence is claimed beyond the corpus.

The narrower historical-oracle test remains as an independent analytical control;
this run supersedes it as the cross-revision evidence (A08 = PASS, not
NOT_PROVEN). No compatibility difference was demonstrated, so no production
correction was made.
