# Phase 3B.4a architecture review

Status: **implemented with acceptance exceptions**. This report is evidence-led and does not upgrade the historical Phase 3B.3 status.

## Baseline

- Source revision: `781810e498f5e87a20e0391db900a7660d03b24d` on `main`.
- Historical Phase 3B.3: `PHASE_3B3_PARTIALLY_ACCEPTED`; 263/263 reported passing tests across 29 suites; graphical acceptance `NOT_RUN`; real river route integration `BLOCKED`.
- The baseline was clean apart from the supplied, untracked duplicate Phase 3B.2 report, which was retained and relocated. No before-refactor CPU/performance benchmark was captured before edits; no before/after performance claim is made.
- Reproducible Kotlin inventory is in `source-metrics.csv`: baseline 68 non-test source files / 20,346 physical lines; current tree 79 / 21,551 including isolated research; current production source 61 / 13,174. This is a source-location comparison, not a quality score; method complexity is explicitly not measured.

## Implemented

- Added physical Gradle boundaries: framework-independent `core`, LibGDX `rendering`, platform `lwjgl3`/`android`, and graphics research `research`. CPU research workflows use a separate core source set, excluded from production output.
- Moved production spatial, geography, streaming, provider and surface contracts out of the historical `terrainresearch` package; moved the CPU mesh builder to `rendering`.
- Shared one terrain surface instance/configuration between viewer queries and mesh generation; moved camera elevation policy into the desktop adapter.
- Added safe indexed access to immutable L1 anchors, chunk constraint halos, protected feature anchors, surface revision inputs, derived world seed, and conservative source-region seam restrictions.
- Organized historical phase reports and metrics under `research/reports`; recorded 99 relocations in `file-relocation-manifest.csv`; preserved the duplicate historical user copy.
- Added repository `AGENTS.md`, architecture overview/ownership notes, generated artifact ignore path, and the `architectureCheck` Gradle task.
- Updated Android `compileSdk` from 35 to 36 because the resolved AndroidX Core 1.17.0 dependency requires API 36; `:android:compileDebugKotlin` completed with API 36 installed.

## Verification state

See `acceptance-matrix.md`, `architecture-rules.csv`, and `verification.md`. The Gradle architecture gate checks resolved framework libraries, actual project dependency edges, production core source references, and the root layout. A bounded headless run is covered by core and research test workers. It does not claim full bytecode-level enforcement for every ARCH rule. The requested static analyzer/complexity thresholds and negative-fixture suite are not fully implemented. Post-refactor test results are 30 suites, 269 tests, zero failures/errors.

## Explicit exceptions

- Historical physical hydrology limitations remain; river route integration remains `BLOCKED`.
- No graphical desktop launch was accepted in this environment; shader extraction/resource load and visual review require graphical acceptance.
- No representative before/after performance or allocation benchmark was measured, so performance preservation is not qualified.
- The compact package is 4.3 MB and includes code, tests, architecture evidence, the Phase 3B.3 historical status, relocation manifest, and production atlas assets. SHA-256 sidecar is included alongside it in `~/Desktop/rpg_dev/`.
- The existing desktop viewer still owns substantial presentation orchestration; this change relocates camera policy and canonical terrain ownership but does not decompose the entire viewer/resource lifecycle into independently tested coordinators.
- Architecture rules ARCH-001..025 have documented coverage limits; partial checks must not be presented as complete enforcement.
