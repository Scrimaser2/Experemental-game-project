# Acceptance matrix

| Requirement | State | Evidence / limitation |
|---|---|---|
| B3.3 baseline and historical status | Preserved | `781810e498f5e87a20e0391db900a7660d03b24d`; historical partial acceptance retained |
| Framework-free computational core | Implemented | `core` has no graphics compile dependency; architecture gate checks core imports/references |
| Gradle module boundaries | Implemented | Dependency direction checked by `architectureCheck` |
| Android adapter compile | Pass | `:android:compileDebugKotlin` succeeded after compileSdk 36 was selected for androidx.core 1.17.0 |
| Research isolation | Implemented, partial | CPU workflows in separate source set/module; no production dependency edge to research |
| Canonical surface and seed identity | Implemented | Surface config/instance shared by viewer mesh and query path; focused tests |
| Chunk constraint continuity | Implemented, partial | Constraint halo and protected anchors; available feature geometry only |
| Physical seam qualification | Implemented | Cross-region interpolation is restricted without explicit qualified seam evidence |
| Anchor hot-path copies | Implemented | Indexed immutable access replaces defensive array copies during point queries; no throughput measurement |
| Root/report organization | Implemented | Relocation manifest; preserved user copy; ignored artifact output path |
| Before/after inventory | Pass (bounded) | `source-metrics.csv` and `tree-before-after.txt`; complexity and runtime performance were not measured |
| ARCH-001..025 | Partial | See per-rule coverage; not all have isolated positive/negative fixtures or bytecode checks |
| Static analysis thresholds | Not implemented | No compatible analyzer was added; complexity review remains advisory/manual |
| Headless runtime | Pass (bounded) | Core and research test JVMs run with core-only runtime dependencies and no graphics initialization; tests exercise actual provider, spatial queries, chunks/surface and streaming contracts |
| Functional test suites | Pass | 30 suites, 269 tests, zero failures/errors; Gradle XML under module build test results |
| Before/after performance | Not qualified | No pre-change measurements exist; avoid inferred comparisons |
| Desktop visual/shader acceptance | Not run | Requires actual graphical execution and human visual review |
| Real river route integration | Blocked (inherited) | Preserve Phase 3B.3 status; no physical route fabricated |
