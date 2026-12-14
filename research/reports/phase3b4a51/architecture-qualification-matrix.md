# Architecture qualification matrix ARCH-001..ARCH-025 (Phase 3B.4a.5.1 scoped delta)

Starting distribution (independent audit adjustment of Phase 3B.4a.5):
**9 PASS / 14 PARTIAL / 2 NOT_ENFORCED**. This subphase changes **no full-rule
status**; scoped Core-production evidence for ARCH-001/010 is recorded separately
and the distribution is unchanged. A scoped PASS is never promoted to a full-rule
PASS here.

| Rule | Full status | Scoped delta in this subphase |
|---|---|---|
| ARCH-001 package/module cycles | PARTIAL | **Core main scoped PASS**: permanent `:core:logicalDependencyArchitectureCheck` over 617 compiled classes finds 0 SCCs after the real boundary correction; pre-correction SCC detected by the same analyzer. Other module package graphs remain outside this gate (renderer-scoped gate preserved), so the repository-wide rule stays PARTIAL. |
| ARCH-002 core excludes screens/launchers | PASS | unchanged; root `architectureCheck` passes |
| ARCH-003 no graphics types in domain objects | PARTIAL | unchanged |
| ARCH-004 runtime excludes research | PASS | unchanged (module allowlist) |
| ARCH-005 streaming independent of rendering | PASS | unchanged (`runtime.streaming -> spatial` only in measured graph) |
| ARCH-006 canonical terrain independence | PARTIAL | unchanged |
| ARCH-007 canonical collision independence | PARTIAL | unchanged (subsystem incomplete) |
| ARCH-008 composition-root construction | PARTIAL | unchanged |
| ARCH-009 internal package API | NOT_ENFORCED | unchanged — scheduled Phase 3B.4a.5.2; the new analyzer does not qualify it |
| ARCH-010 shared domain package direction | PARTIAL | **Core regional scoped PASS**: explicit logical policy enforced (geography ↛ regional.*, regional.stage ↛ regional.orchestration, generation ↛ geography/regional.*, lower packages ↛ regional.*) with production-policy fixtures. Repository-wide direction remains PARTIAL. |
| ARCH-011 platform isolation | PARTIAL | unchanged |
| ARCH-012 production excludes test helpers | NOT_ENFORCED | unchanged — scheduled Phase 3B.4a.5.2 |
| ARCH-013 GPU resource ownership | PARTIAL | unchanged |
| ARCH-014 authoritative spatial configuration | PARTIAL | unchanged |
| ARCH-015 deterministic kernel inputs | PARTIAL | unchanged per audit/§23: existing `javap` scan preserved and re-passed (617 classes, fixtures detected); mutable-global/environment/Kotlin-default-randomness coverage remains open for 3B.4a.5.2 |
| ARCH-016 no graphics deps in core classpaths | PASS | unchanged; headless runtime now also classified by JAR/directory entries |
| ARCH-017 no graphics symbols in core contracts | PASS | unchanged (launcher bytecode kept clean by runtime-assembled prefixes) |
| ARCH-018 production excludes research | PASS | unchanged |
| ARCH-019 Gradle module direction | PASS | unchanged |
| ARCH-020 framework-global access | PARTIAL | unchanged |
| ARCH-021 GPU allocation ownership | PARTIAL | unchanged |
| ARCH-022 repository root layout | PASS | unchanged (`tools/architecture/` is inside the allowed `tools/` entry) |
| ARCH-023 research output isolation | PARTIAL | unchanged |
| ARCH-024 graphics-free headless execution | PASS | strengthened: pinned default payload/fingerprint enforced, entry-level classpath classification, two negative controls |
| ARCH-025 platform dependencies in runtime | PARTIAL | unchanged |

Distribution: **9 PASS / 14 PARTIAL / 2 NOT_ENFORCED** (unchanged).
`docs/architecture/rule-matrix.md` received a Phase 3B.4a.5.1 scoped-update
section recording the same deltas; historical sections are untouched.
