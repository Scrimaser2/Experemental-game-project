# Phase 3B.4a.1 acceptance matrix

| Dimension | Result | Evidence / limitation |
|---|---|---|
| Responsibility decomposition | PARTIAL | Camera, input, composition/bootstrap, CPU scheduler and shaders extracted; viewer remains a Detekt large class. Streaming/spatial contracts and computational hotspots remain combined. |
| SOLID audit | PARTIAL | Hotspot findings and actual ownership are documented in `responsibility-decomposition.md`; most mandatory computational decomposition is outstanding. |
| Runtime correctness | PARTIAL | Fixed worker access to mutable surface map, bounded CPU queue publication, CPU byte reservation and transactional candidate admission. Full GPU stress/failure lifecycle is unverified. |
| Concurrency safety | PARTIAL | Immutable captured snapshot/surface and epoch rejection implemented; disposal during in-flight work, world replacement and movement stress not tested. |
| Architecture rule enforcement | PARTIAL | architectureCheck passes dependency direction, core graphics isolation, and root layout. Rule matrix: 8 PASS, 13 PARTIAL, 3 NOT_ENFORCED, 1 NOT_RUN. Negative fixtures are not implemented. |
| Static analysis | FAIL | Detekt is enforced in `check`, with 331 findings across core/rendering/lwjgl3/research; Android has zero. No generated baseline or thresholds lowered. |
| Research organization | PARTIAL | D-infinity research-only code moved to research source sets. Full consolidation and package reorganization not completed. |
| Framework isolation | PASS/PARTIAL | Resolved core compile/runtime classpaths and compiled core main/research classes contain no GDX/LWJGL references; Gradle module directions pass. Full negative fixtures remain absent. |
| Deterministic equivalence | PARTIAL | Existing suite passes; normal/halo tests were added. No bounded pre/post corpus comparing physical ledgers, route identities, mesh geometry and restricted cases was run. |
| Performance | PARTIAL | Baseline plus two same-revision post runs are preserved. Paired timings are highly variable (for example conservative hydrology seed 229668: 59.55 s baseline, 133.71 s and 72.24 s post); allocation is closer on most cases. This requires a controlled multi-sample rerun. Mesh build and isolated sampling lack like-for-like baseline. |
| Headless execution | PARTIAL | Core-only research benchmark executes computational workloads without graphics types on the core runtime. A dedicated isolated runtime-classpath proof covering collision/streaming is incomplete. |
| Graphical execution | NOT_RUN | `runTerrainViewer` started a Java process but CUA exposed no viewer window/app handle; process was stopped without observing terrain or controls. No screenshot is claimed. |

**Verdict:** `PHASE_3B4A1_ARCHITECTURE_PARTIALLY_ACCEPTED`. The major unresolved gates (large viewer screen, regional generator and streaming decomposition, negative fixtures, Detekt debt, deterministic comparison, graphical acceptance) prevent full acceptance.
