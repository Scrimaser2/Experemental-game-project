# Repository engineering rules

- Keep gameplay, geography, hydrology, terrain queries, and streaming framework independent. LibGDX/LWJGL are adapters in `rendering`, `lwjgl3`, and `android`.
- Keep authoritative world and terrain state out of renderers. Rendering consumes immutable domain snapshots and may not alter world truth.
- Maintain Gradle dependency direction: `core` has no project dependencies; `rendering -> core`; `research -> core, rendering`; `lwjgl3 -> core, rendering`; `android -> core, rendering`.
- Put research runners in `core/src/research` or the `research` module, reports in `research/reports/<phase>`, and generated output in ignored `research/build/artifacts/`.
- Keep new root entries within the documented repository layout. Do not regenerate large historical datasets without a concrete reason.
- Preserve qualification status and restricted physical-source semantics. A refactor does not qualify previously restricted geography.
- Run `./gradlew architectureCheck` and the relevant module checks before reporting architectural completion.
- Keep modules acyclic and use constructor injection/composition at actual replacement boundaries.
