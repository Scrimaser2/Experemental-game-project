# Phase 3B.4a.5.1 final report

## 1. Scoped verdict

```text
PHASE_3B4A51_LOGICAL_DEPENDENCY_AND_REGIONAL_BOUNDARY_CLOSURE_COMPLETE
```

All scoped acceptance conditions A01–A14 are satisfied within the declared scope of
this subphase (Core production logical package graph, the named residual gaps GH25,
RP24, RD22, Legacy Flow cross-revision comparison and the headless regression gate).
This verdict does **not** qualify all ARCH-001..025 rules, does not accept the parent
Phase 3B.4a.5, and makes no performance or repository-wide architecture claim.

## 2. Revisions

| Item | Value |
|---|---|
| Starting HEAD (verified, branch `main`) | `a0a2b892d15033da4187578a8faa74cbcbd7f6c6` |
| Previous implementation checkpoint | `2842ecdc830967b354b24c7ccdbca24e500a6816` |
| Phase 3B.4a.5 baseline | `1bcf1398add879d5164b49284aa1b6e21ba517f0` |
| Last pre-architecture numerical implementation | `3a353d3c30d59e4b4f032f7037a88db8f93410b2` |
| Historical Legacy Flow reference | `51c863afd9d615b351a029a9a544373602c4ffbe` |
| Implementation commit of this subphase | `b13a292` |
| Evidence commit | recorded in `manifest.json` at publication time |
| Push | none (no authorization for this task) |

`2842ecd..a0a2b89` contains no production-source changes (verified by diff), so the
Phase 3B.4a.5 Detekt "before" reports are valid before-state for this subphase.

## 3. Dependency graph before / after

Measured with `jdeps --multi-release base -verbose:class -filter:none` over all
compiled Core main classes (617), extracted by the new permanent analyzer.

| Metric | Before (`a0a2b89`) | After (`b13a292`) |
|---|---:|---:|
| Scanned compiled classes | 617 | 617 |
| Exact packages | 8 | 8 |
| Exact package edges | 13 | 13 |
| `geography -> regionalstage` class references | 74 | 0 |
| `regionalstage -> geography` class references | 317 | 415 |
| `geography -> generation` | 69 | 61 |
| `regionalstage -> generation` | 4 | 12 |
| Nontrivial SCCs | 1 (`geography` ↔ `regionalstage`) | 0 |

The 74→0 elimination is concentrated in `RegionalTerrainGenerator` (66 of 74 edges)
plus four small stage objects (see `boundary-correction-map.md`). The increase in
`regionalstage -> geography` is the same references reclassified: the orchestrator
and stages now correctly depend downward on the geography contracts. Full invented
tables are in `package-dependency-before-after.md`; raw inventories are in
`raw/baseline/` and `raw/after/analyzer/`.

## 4. Boundary correction (package-only moves)

Moved from `com.dungeonMaster.geography` to
`com.dungeonMaster.geography.regionalstage` (bodies byte-identical to `a0a2b89`,
verified by script; only package/import headers changed):

- `RegionalTerrainGenerator` object (contracts `RegionalTerrainConfig`,
  `RegionalTerrainResult`, `RegionalLakeSpillwayImport`,
  `RegionalLakeCascadeTransfer`, `RegionalPhysicalBoundaryPort`,
  `RegionalResolvedWaterLedger` stay in `geography`).
- `AdaptiveRegionalRefinement` object (its data contracts and
  `SharedBoundaryElevationResolver` stay in `geography`).
- `RegionalPhysicalPortPublication`, `RegionalSharedBoundaryConditioning`,
  `RegionalDestinationMismatchDiagnostics` (whole files; internal stages used only
  by the orchestrator and tests).

Explicit FQCN changes and their updated consumers are inventoried in
`boundary-correction-map.md`. No numerical code, arithmetic order, traversal order,
random consumption, thresholds, identities or fingerprints changed: the complete
global (18/18) and regional (163/163) differential corpora and both pinned
identities reproduced byte-for-byte, and the Legacy Flow historical comparison is
byte-identical across all three seeds.

## 5. Permanent gate

`:core:logicalDependencyArchitectureCheck` (analyzer in
`tools/architecture/package_graph.py`, policy in `tools/architecture/policy.json`)
detects the pre-correction SCC, runs 15 analyzer unit tests and 12 compiled fixture
scenarios on every invocation, and is wired into root `architectureCheck` and Core
`check`. Existing `:core:spatialStreamingArchitectureCheck` and
`:lwjgl3:terrainRendererArchitectureCheck` are preserved (the former updated for the
new `RegionalTerrainGenerator` FQCN, with its workspace/publication and
stage→orchestrator prohibitions and fixtures intact). See
`architecture-analyzer-implementation.md` and `architecture-negative-fixtures.md`.

## 6. Residual verification closures

- **GH25**: retained physical-inventory, world and independent audit objects
  (`EffectiveHydrologyValidator`, spatial-path and world-source audits) are
  fingerprinted on the retained instances before/after later world-B, graph,
  partition, contract and regional operations; the Unit-returning inventory
  validator is documented as publishing no retainable object.
- **RP24**: the retained canonical contract map itself is asserted (not only
  rematerialization), one retained shared-contract map is passed into regional
  generation, and the full partition inventory (bounds, ownership, transfers with
  crossings, lake accounting, ledgers, lake-region residuals, mandatory identities)
  is fingerprinted on the retained partition object.
- **RD22**: existing partial-failure and shared-boundary tests preserved; explicit
  retained status/message/river assertions added after caller-buffer mutation and
  subsequent requests.
- **Legacy Flow**: actual `EffectiveHydrologyGraphBuilder.fromLegacy` run at
  `51c863a` in an isolated worktree versus the candidate, same observation-only
  harness, seeds 24301/285101/229668 at world size 175: outputs byte-identical
  (SHA-256 `aadaa5d111449fb66513bb8d30816add3a177922ef0de3c75afccd1b81b7c121` on
  both sides, 32,003,590 bytes each). See `legacy-flow-cross-revision.md`.
- **Headless (ARCH-024)**: default payload and fingerprint pinned and enforced;
  runtime classpath entries classified by actual directory/JAR class entries;
  wrong-fingerprint and polluted-classpath negative controls detected. See
  `headless-runtime-verification.md`.

## 7. Functional and differential results

| Suite | Suites | Tests | Failures | Errors | Skipped |
|---|---:|---:|---:|---:|---:|
| `:core:test` | 46 | 287 | 0 | 0 | 0 |
| `:core:researchTest` | 7 | 86 | 0 | 0 | 0 |
| `:rendering:test` | 6 | 29 | 0 | 0 | 0 |
| `:lwjgl3:test` | 8 | 30 | 0 | 0 | 0 |
| **Total** | **67** | **432** | **0** | **0** | **0** |

- `:android:compileDebugKotlin`: PASS. Benchmark infrastructure tests: 26/26 PASS.
- Global differential: 18/18 exact; extracted SHA-256
  `3f66bda915e8df6a8b4b0d8ae16c4b3827c1a8163596eaf0af0e02d86ad2bf41` (unchanged).
- Regional differential: 163/163 exact; extracted SHA-256
  `0305a74f99a806a19fcad621a798c85533a89cc7344e00d402cef3059c0c88af` (unchanged).
  RG01-PIN, RG05 (`UNSATISFIED_CONSTRAINTS`), RG06, RG07 and canonical crossings
  `raster:22495:22321#crossing:0/1` reproduced by the passing characterization tests.

## 8. Detekt and root check

Per-scope counts are identical before/after (Core main 92, Core research 167, Core
aggregate 238, research module 18, rendering 7, lwjgl3 0, android 0) with zero
added/removed finding identities after normalizing the moved files, and no
configuration, baseline or suppression changes. The 21-instance difference between
the Core aggregate report (238) and the main∪research union (259) is now explained
by identity analysis: main and research are disjoint, the aggregate is a subset,
and the 21 missing instances are exactly 16 `LongParameterList` and 5
`SpreadOperator` findings. Globally unique finding identities across scopes: 284;
report-level sum (aggregate-based): 263. Root `./gradlew check --continue` was
executed and fails only on the three inherited aggregate Detekt tasks
(`:core:detekt` 238, `:research:detekt` 18, `:rendering:detekt` 7); all mandatory
architecture/headless gates execute inside it. See
`static-analysis-before-after.md`.

## 9. Architecture rule status

Adjusted starting distribution (independent audit of Phase 3B.4a.5):
9 PASS / 14 PARTIAL / 2 NOT_ENFORCED. This subphase changes no full-rule status:
ARCH-001 and ARCH-010 remain **PARTIAL** with a scoped Core-production PASS recorded
separately (other repository package scopes remain unqualified), ARCH-015 remains
PARTIAL (broader deterministic-input closure is Phase 3B.4a.5.2), ARCH-024 remains
PASS with strengthened pinned evidence. Full matrix:
`architecture-qualification-matrix.md`. `docs/architecture/rule-matrix.md` carries a
Phase 3B.4a.5.1 scoped update section.

## 10. Performance

Historical statuses preserved verbatim and unchanged: routing
`BLOCKED_REPEATABILITY`, lake `NOT_PROVEN`, deferral
`DEFERRED_OWNER_APPROVED_TO_PHASE_3B4A6`, current hydrology `NOT_PROVEN`. No
benchmark campaign was run. The correction is package-only (byte-identical bodies),
primitive arrays and hot-path traversal are untouched, and no work-count change was
introduced; this is not a measured performance-equivalence claim.

## 11. Commits, evidence, archive

- `b13a292` — implementation (boundary correction, analyzer/gate, residual tests,
  headless pinning).
- Evidence commit — this report set under `research/reports/phase3b4a51/`
  (exact SHA reported in the final agent response; `manifest.json` records the
  implementation source revision to avoid a circular checksum).
- Compact archive: `~/Desktop/rpg_dev/rpg-architecture-phase3b4a51-compact.zip`
  (+ `.sha256`), validated for CRC, manifest paths/sizes/hashes and totals;
  standalone exports in `~/Desktop/rpg_dev/phase3b4a51-*.md` are byte-identical to
  the canonical reports. Details in `reproduction.md`.

## 12. Limitations

Core-main package scope only for ARCH-001/010 closure; Detekt debt (263
report-level / 284 unique) remains for later subphases; ARCH-009/012 not enforced;
GPU/driver behavior unverified; three-seed Legacy equivalence is corpus-bounded
(no `UNSUPPORTED_TERMINAL` node kind occurs in these seeds); performance remains
`NOT_PROVEN`. See `remaining-debt.md`.

## 13. Next boundary

Phase 3B.4a.5.2 — Architecture Enforcement Closure (ARCH-009 internal package API,
ARCH-012 production/test-helper separation, complete ARCH-015 deterministic-input
enforcement, remaining static mechanisms/fixtures). Not started here.
