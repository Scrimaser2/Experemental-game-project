# Research organization

D-infinity routing code and its tests were confirmed as research-only usage and moved from `core/src/main` / `core/src/test` into `core/src/research` / `core/src/researchTest`. The runner's source hash input path was updated. This keeps those classes out of the production core artifact without weakening Kotlin `internal` access.

The dedicated `research` module remains for tooling that belongs there. Consolidation of `core/src/research` into that module was not attempted because several runners use core internal implementation APIs; broadening those APIs solely for relocation would violate the established encapsulation boundary. A complete package-by-responsibility reorganization and negative production-to-research fixture remain outstanding. Historical report locations were not rewritten; new phase reports are stored under `research/reports/phase3b4a1/`, and generated benchmark data remains in ignored `research/build/artifacts/`.
