# Repository engineering rules

- Keep gameplay, geography, hydrology, terrain queries, and streaming framework independent. LibGDX/LWJGL are adapters in `rendering`, `lwjgl3`, and `android`.
- Keep authoritative world and terrain state out of renderers. Rendering consumes immutable domain snapshots and may not alter world truth.
- Maintain Gradle dependency direction: `core` has no project dependencies; `rendering -> core`; `research -> core, rendering`; `lwjgl3 -> core, rendering`; `android -> core, rendering`.
- Put research runners in `core/src/research` or the `research` module, reports in `research/reports/<phase>`, and generated output in ignored `research/build/artifacts/`.
- Keep new root entries within the documented repository layout. Do not regenerate large historical datasets without a concrete reason.
- Preserve qualification status and restricted physical-source semantics. A refactor does not qualify previously restricted geography.
- Keep mutable state ownership explicit; worker inputs must be immutable snapshots captured before submission.
- Keep queues and caches bounded. A failed bounded publication must be retried, retained, or surfaced; never ignore its result.
- Keep CPU mesh scheduling independently testable and GPU allocation, upload, replacement, and disposal on the graphics thread.
- Keep canonical terrain and collision independent of camera state, frame timing, and render LOD.
- Reuse authoritative immutable spatial and surface configuration instead of duplicating semantic values in adapters.
- Keep research runners in research source sets/modules and their generated output under ignored `research/build/artifacts/`.
- Do not add unrelated responsibilities to an existing component or grow a known God Object. Extract cohesive policy at real ownership boundaries.
- Preserve deterministic generation, arithmetic order, and traversal order unless a documented correctness fix requires a behavior change.
- Do not weaken architecture rules, thresholds, or suppressions to pass verification. Document narrow legacy exceptions with measured evidence and a remediation condition.
- Run `./gradlew architectureCheck` and `./gradlew check` before reporting architectural completion. Both include mandatory static analysis and architecture verification.
- Keep modules acyclic and use constructor injection/composition at actual replacement boundaries.
