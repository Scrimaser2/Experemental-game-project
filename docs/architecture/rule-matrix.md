# Phase 3B.4a.1 architecture rule matrix

Status reflects executable evidence in this revision. A source scan, a focused test, or a written policy is not reported as proof of a different rule.

| Rule | Status | Executable evidence in this revision | Remaining gap |
|---|---|---|---|
| ARCH-001 package/module cycles | PARTIAL | Gradle project edges are restricted to an acyclic allowlist. | No logical package graph or cycle-path negative fixture. |
| ARCH-002 core excludes screens and launchers | PASS | Core main/research sources and compiled class files scanned; presentation references rejected. | Scan is scoped to the core boundary. |
| ARCH-003 no graphics types in authoritative domain objects | PARTIAL | Core compiled symbols are scanned for GDX/LWJGL and rendering references. | No explicit public-API signature fixture. |
| ARCH-004 runtime excludes research infrastructure | PASS | Direct and resolved production project components checked against module allowlist. | No isolated negative build fixture. |
| ARCH-005 streaming independent of concrete rendering | PASS | Core bytecode/reference boundary plus project dependency allowlist. | No dedicated streaming-package negative fixture. |
| ARCH-006 canonical terrain independent of camera/frame/LOD | PARTIAL | Terrain API and implementation are in core; profile-independent normal test added. | No semantic dependency analyzer/negative fixture. |
| ARCH-007 canonical collision independent of camera/render mesh | PARTIAL | Terrain query contract is core-owned. | No collision package rule or dedicated test fixture. |
| ARCH-008 infrastructure construction in composition roots | PARTIAL | Viewer world/streaming/scheduler construction moved to `TerrainViewerBootstrap`. | No static construction restriction; viewer screen still coordinates mesh/GPU policy. |
| ARCH-009 internal implementation package access | NOT_ENFORCED | Kotlin module visibility remains in effect. | No package API allowlist or negative compilation fixture. |
| ARCH-010 shared domain package direction | PARTIAL | Physical core isolation checks. | No logical package dependency graph. |
| ARCH-011 platform infrastructure isolation | PARTIAL | Gradle project allowlist separates desktop/Android from core. | No platform import scan/fixture across all production sources. |
| ARCH-012 production excludes test helpers | NOT_ENFORCED | Gradle production source sets are separate. | No dependency gate or negative fixture for test-only symbols. |
| ARCH-013 GPU resource ownership | PARTIAL | GPU work remains on desktop render path; CPU scheduler has bounded lifecycle tests. | GPU owner is still embedded in viewer screen; no GL lifecycle test. |
| ARCH-014 authoritative spatial configuration | PARTIAL | Influence radius is shared by chunk and surface configuration; non-default halo tests added. | Other world constants and consumers are not centrally verified. |
| ARCH-015 deterministic kernel inputs | NOT_ENFORCED | Existing deterministic tests remain. | No static clock/random/global-state rule or negative fixture. |
| ARCH-016 no graphics dependencies in core classpaths | PASS | Resolved core compile/runtime artifacts and JAR entries scanned. | No transitive dependency negative fixture. |
| ARCH-017 no graphics symbols in core contracts | PASS | Compiled core main/research bytecode scanned for framework and adapter symbols. | No standalone public-signature fixture. |
| ARCH-018 production excludes research module/packages | PASS | Resolved production project dependency components checked against allowlist. | No isolated negative build fixture. |
| ARCH-019 Gradle module direction | PASS | Direct and resolved project components checked on production compile/runtime configurations, including Android variants. | No checked-in negative Gradle fixture. |
| ARCH-020 framework-global access restrictions | PARTIAL | Core has no GDX/LWJGL symbols. | No approved-adapter allowlist for global framework calls in platform modules. |
| ARCH-021 GPU allocation/upload/disposal ownership | PARTIAL | Calls are on desktop render thread. | Calls have not been moved behind a dedicated resource owner; no ownership fixture. |
| ARCH-022 repository root layout | PASS | Root entry allowlist fails on unclassified paths; `benchmarks/` is the permanent, phase-independent performance infrastructure root. | No separate negative fixture. |
| ARCH-023 research output isolation | PARTIAL | Research runners and artifacts use research source/output locations. | No production runtime filesystem-output gate/fixture. |
| ARCH-024 actual graphics-free headless execution | NOT_RUN | Core tests execute in normal JVM test task. | No separate process/runtime-classpath evidence recorded for this revision. |
| ARCH-025 platform dependencies do not leak into reusable runtime | PARTIAL | Physical dependency allowlist and core bytecode isolation. | No explicit desktop/Android adapter leakage fixtures. |

The gate currently reports 8 PASS, 13 PARTIAL, 3 NOT_ENFORCED, and 1 NOT_RUN. These results do not establish full architectural acceptance.

## Phase 3B.4a.2 renderer-scoped evidence

The repository-wide statuses above remain separate. The renderer-specific check is partial, with executable evidence from :lwjgl3:terrainRendererArchitectureCheck:

| Scoped boundary | Result | Evidence | Remaining gap |
|---|---|---|---|
| Terrain screen GPU allocation/owner boundary | PASS | jdeps confirms no Mesh or concrete manager/adapter reference in screen bytecode; construction is injected from TerrainViewerCompositionRoot. | Other screen-level infrastructure rules are not exhaustively checked. |
| CPU scheduler desktop independence | PASS | jdeps scans compiled CpuTerrainMeshScheduler bytecode for lwjgl3 references. | Broader core/rendering package direction remains governed by ARCH-019. |
| GPU admission policy graphics independence | PASS | jdeps confirms TerrainGpuResourceManager bytecode has no LibGDX references; fake-device unit tests exercise policy without a GL context. | Driver behavior is not covered. |
| Renderer research isolation | PASS | jdeps checks TerrainRenderer class dependencies for research tooling. | No full renderer package-cycle analysis. |
| Negative fixture | PASS | Compiled TerrainMeshAllocationFixture deliberately references LibGDX Mesh; the same jdeps analyzer detects it. | Only this ownership violation has an executable negative fixture. |
| Scoped logical dependency cycles | NOT_ENFORCED | No class graph cycle assertion is implemented. | Add package graph cycle/path fixtures. |

## Phase 3B.4a.4.1c regional lake boundaries

The compiled `com.dungeonMaster.geography.regionalstage` scope also contains the lake orchestration stages. Existing automatic scope discovery and the regional-generation bytecode rules apply to every newly compiled stage; no per-class allowlist is used.

| Lake boundary | Enforcement | Evidence required |
|---|---|---|
| Lake stages do not depend on rendering, platform adapters, or research exporters | Existing regional-generation `jdeps` forbidden-dependency analysis and its compiled research negative fixture | `architectureCheck` output and discovered class count |
| Lake stages do not depend on `RegionalTerrainGenerator` | Existing regional-generation `jdeps` orchestration negative fixture | `architectureCheck` output |
| Snapshot/result publication does not depend on mutable lake preparation state | No mutable lake workspace is introduced; published routing workspace access remains checked by the existing publication boundary | Compiled scope analysis and result-stability tests |
| Spillway import mutation and conditional drainage recomputation retain one ordered owner | Runtime contract, not inferred from bytecode dependencies | Direct spillway feedback tests plus regional characterization |
| Shoreline selection and independent terrain flood remain distinct observations | Runtime contract, not inferred from architecture scanning | Shoreline and bathymetry orchestration tests |

These rules do not qualify physical lake geometry or close the deferred routing performance gate.

## Phase 3B.4a.4.2 global and regional hydrology boundaries

The final `architectureCheck` run at source revision `3a353d3` scanned 130 core main+research source files and 827 compiled classes. The automatic `jdeps` scopes were nonempty and discovered new classes without a per-class allowlist:

| Compiled scope | Classes | Enforced boundary |
|---|---:|---|
| `spatial` | 74 | No renderer, platform, or research dependencies |
| `streaming` | 36 | No renderer/platform/research dependencies |
| `regionalProvider` | 2 | No renderer/platform/research dependencies |
| `canonicalTerrain` | 21 | No desktop renderer dependencies |
| `globalHydrology` (`com.dungeonMaster.generation`) | 68 | No geography, renderer, platform, graphics-framework or research dependencies |
| `geography` (`com.dungeonMaster.geography`) | 394 | No renderer, platform, graphics-framework or research dependencies |
| `regionalGeneration` (`com.dungeonMaster.geography.regionalstage`) | 121 | No renderer/platform/research dependencies or direct dependency on `RegionalTerrainGenerator` |

The task reports successful module direction, core graphics isolation, root layout and all compiled-scope rules. The two new negative fixtures deliberately compile global generation → `EffectiveHydrologyGraphV1` and geography → research exporter references; both are detected. Existing fixtures still detect regional generation → research, mutable routing workspace publication, orchestration dependencies and a forbidden logical cycle. The renderer gate separately detects its GPU Mesh and cycle fixtures.

| Hydrology boundary | Enforcement | Evidence / remaining limit |
|---|---|---|
| Global hydrology cannot depend on geography, platform or research | `globalHydrology` compiled `jdeps` scope | Scope scan and forbidden geography negative fixture passed |
| Geography cannot depend on rendering, platform or research | `geography` compiled `jdeps` scope | Scope scan and forbidden research negative fixture passed |
| Regional stage classes are automatically included | `regionalGeneration` compiled scope | 121 classes discovered, including the new drainage/evidence components |
| Routing result publication cannot retain the mutable route workspace | Existing regional publication boundary plus compiled negative fixture | Workspace fixture detected; regional retained snapshot test passed |
| Independent graph validator does not use a solver workspace | Source ownership boundary and code review | No dedicated validator-workspace negative fixture; not inferred from generic geography scope |
| Effective graph construction does not depend on partition orchestration | Source dependency review | Not a dedicated intra-geography bytecode rule; remains a Phase 3B.4a.5 architecture gap |
| Deterministic kernels exclude clock/random/global mutable inputs | Not enforced by this gate | Existing deterministic tests are not a static dependency rule |
| Headless production execution has an isolated process/classpath proof | Not executed as a separate task | Ordinary JVM tests ran; ARCH-024 remains NOT_RUN |

The prior ARCH-001..025 matrix remains 8 PASS, 13 PARTIAL, 3 NOT_ENFORCED and 1 NOT_RUN for its separately scoped rules. These new component scopes and fixtures strengthen hydrology dependency enforcement, but do not close every repository architecture gap. The gate passes at this revision; repository-wide Detekt/check still fails on inherited findings.

## Phase 3B.4a.5 qualification update

At `1bcf1398` plus the Phase 3B.4a.5 working-tree changes, the independently re-evaluated
distribution is **10 PASS, 13 PARTIAL, 2 NOT_ENFORCED** (historically 8 PASS, 13 PARTIAL,
3 NOT_ENFORCED, 1 NOT_RUN). Full per-rule evidence and limitations are in
`research/reports/phase3b4a5/architecture-qualification-matrix.md`.

| Rule | Change | Reason |
|---|---|---|
| ARCH-015 | NOT_ENFORCED -> PASS | `:core:deterministicKernelArchitectureCheck` scans 617 compiled kernel classes with `javap`; compiled clock/random fixtures are detected and a seeded/injected/`nanoTime` control is accepted |
| ARCH-024 | NOT_RUN -> PASS | `:core:headlessRuntimeQualification` runs production world generation, hydrology, graph, partition, contract and regional generation in a separate graphics-free JVM (Adoptium 21.0.6) |
| ARCH-001 | PARTIAL (unchanged) | Measured logical SCC `geography` ↔ `geography.regionalstage` (391 class references); no permanent cycle analyzer yet |

New limitations recorded:

- Deterministic-kernel scan does not detect mutable global state or implicit environment
  configuration; behavioral determinism tests remain authoritative.
- Headless qualification covers core production generation, not GPU driver behavior.
- Detekt closure is not achieved: `:core:detektMain` 92, `:core:detekt` 238,
  `:core:detektResearch` 167, `:research:detekt` 18, `:rendering:detekt` 7 remain;
  `:lwjgl3:detekt` and `:android:detekt` pass with 0.

## Phase 3B.4a.5.1 scoped update (logical dependency and regional boundary closure)

At `b13a292` (over starting HEAD `a0a2b89`), scoped verdict
`PHASE_3B4A51_LOGICAL_DEPENDENCY_AND_REGIONAL_BOUNDARY_CLOSURE_COMPLETE`.
The independently audited starting distribution was **9 PASS, 14 PARTIAL,
2 NOT_ENFORCED** (ARCH-015 PARTIAL per audit); this subphase changes no
full-rule status, so the distribution is unchanged. Evidence:
`research/reports/phase3b4a51/`.

| Rule | Full status | Scoped evidence |
|---|---|---|
| ARCH-001 | PARTIAL | Core main scoped PASS: `:core:logicalDependencyArchitectureCheck` (Tarjan SCC over 617 compiled classes, real cycle paths, unclassified/unresolved detection) finds 0 SCCs after moving `RegionalTerrainGenerator` orchestration and its stages into `geography.regionalstage`; the same analyzer detected the pre-correction `geography` ↔ `regionalstage` SCC. Other module package graphs remain unqualified by this gate. |
| ARCH-010 | PARTIAL | Core regional scoped PASS: explicit logical policy in `tools/architecture/policy.json` (geography ↛ regional.*, regional.stage ↛ regional.orchestration, generation ↛ geography/regional.*) enforced with production-policy fixtures. |
| ARCH-015 | PARTIAL | Existing scan preserved and passing; broader deterministic-input closure remains Phase 3B.4a.5.2. |
| ARCH-024 | PASS | Strengthened: pinned default payload/fingerprint enforced in-process, runtime JAR/directory entry classification, wrong-fingerprint and polluted-classpath negative controls. |

The logical gate is wired into root `architectureCheck` and Core `check`;
`:core:spatialStreamingArchitectureCheck` and
`:lwjgl3:terrainRendererArchitectureCheck` are preserved. Detekt counts are
identical before/after (263 report-level / 284 unique inherited findings);
root `check` still fails only on those inherited Detekt tasks. The parent
Phase 3B.4a.5 verdict (`PARTIALLY_ACCEPTED`) is not overwritten.

## Phase 3B.4a.5.2 scoped update (enforcement closure and verification hardening)

At the Phase 3B.4a.5.2 candidate (over starting HEAD `af8a554`), scoped
verdict `PHASE_3B4A52_ARCHITECTURE_ENFORCEMENT_CLOSURE_COMPLETE`. Evidence:
`research/reports/phase3b4a52/`. The full-rule distribution moves from
**9 PASS / 14 PARTIAL / 2 NOT_ENFORCED** to **12 PASS / 13 PARTIAL /
0 NOT_ENFORCED**; promotions are ARCH-001, ARCH-003 and ARCH-012 only.

| Rule | Full status | Scoped evidence / remaining gap |
|---|---|---|
| ARCH-001 | **PASS** | All compiled production outputs analyzed (per-module exact+logical SCC and combined graph, 713 classes, 0 SCCs); module DAG enforced. |
| ARCH-003 | **PASS** | Public-signature analysis (descriptor + generic signature + superclass) over all Core-main contracts with direct/generic/inherited fixtures. |
| ARCH-009 | PARTIAL | Scoped PASS for declared Core families (regionalstage, workspace publication, geography/generation/spatial/streaming/runtime.terrain internal families, auto-derived); adapter-module internals unclassified. |
| ARCH-010 | PARTIAL | Core scoped PASS retained; explicit logical direction declared for Core only. |
| ARCH-011/025 | PARTIAL | Core-boundary scoped PASS (desktop/Android leakage fixtures); platform-module internal framework usage remains Phase 3B.4a.5.5. |
| ARCH-012 | **PASS** | Bytecode scan (713 production classes vs derived test-only identities), resolved-classpath rejection, isolated transitive/packaging fixtures. |
| ARCH-015 | PARTIAL | Core-kernel scoped PASS: member-aware scan (Java/Kotlin default randomness, clocks, env, mutable globals, nanoTime owners) over 617 classes; rendering/dynamic limits documented. |
| Others | unchanged | ARCH-002/004/005/016/017/018/019/022 PASS with strengthened fixtures; ARCH-024 PASS strengthened (content-based headless inspection); ARCH-006/007/008/013/014/020/021/023 PARTIAL unchanged. |

AUD-51-01..06 are fixed (logical SCC, coverage/provenance, unresolved
classification, per-class classification, headless content inspection,
2,379-pair recount). Detekt findings are unchanged with multiplicity
(92/167/238/18/7/0/0; 0 added, 0 removed, 1 line relocation); root `check`
still fails only on the three inherited Detekt aggregates. The parent
Phase 3B.4a.5 verdict (`PARTIALLY_ACCEPTED`) is not overwritten.

## Phase 3B.4a.5.3 scoped update (core production complexity reduction)

Evidence: `research/reports/phase3b4a53/`. Scoped verdict
`PHASE_3B4A53_CORE_PRODUCTION_COMPLEXITY_REDUCTION_COMPLETE` (subject to the
final evidence in that directory). The full-rule distribution remains
**12 PASS / 13 PARTIAL / 0 NOT_ENFORCED**; ARCH-012 is re-earned only through
the clean standalone proof (945 production classes, 7 scopes, provenance
collisions asserted empty), restoring the agent-reported 5.2 distribution
over the independent audit's downgrade.

| Rule | Full status | Scoped evidence / remaining gap |
|---|---|---|
| ARCH-001 | **PASS** | Retained; duplicate binary identities fail closed with provenance; Android release is a required separate scope (combined union uses debug as logged representative). |
| ARCH-003 | **PASS** | Retained; annotation types also consumed by signature checks. |
| ARCH-009 | PARTIAL | Core scoped PASS strengthened: source-derived internal inventory (token/brace parser, cross-checked) incl. formerly missed `internal open`/nested declarations and the regionalstage family; CONSTANT_Class-only references enforced. Internal functions/properties and adapter internals remain unqualified. |
| ARCH-010 | PARTIAL | Core scoped PASS retained. |
| ARCH-011/025 | PARTIAL | Core-boundary scoped PASS retained; platform internals remain Phase 3B.4a.5.5. |
| ARCH-012 | **PASS** | Clean standalone worktree proof over all production variants and test scopes (945 vs 123 identities), collision/duplicate asserts, class-literal fixtures. Minified/packaged artifacts and dynamic code unqualified. |
| ARCH-015 | PARTIAL | Core-kernel scoped PASS strengthened: Code-attributed method-site nanoTime policy (18 sites), inverted static-final reference rejection with exact field records, kernel-scope completeness assert. No data-flow taint proof; rendering/dynamic inputs unqualified. |
| ARCH-006/014 | PARTIAL | Scoped evidence only in changed terrain code (grid sampling extraction, PROFILES immutability test); not promoted. |
| Others | unchanged | ARCH-002/004/005/016/017/018/019/022 PASS; ARCH-024 PASS (headless pin re-verified); ARCH-007/008/013/020/021/023 PARTIAL unchanged. |

Detekt: `:core:detektMain` 92 -> **0** under the unchanged configuration; residual
unique findings 192 (167 Core research + 18 Research + 7 Rendering), all declared
Phase 3B.4a.5.4/.5.5 debt. Root `check` failures remain limited to those inherited
non-main Detekt tasks. The parent Phase 3B.4a.5 verdict
(`PARTIALLY_ACCEPTED`) is not overwritten.
