# Remaining debt

1. `RegionalTerrainGenerator.generate()` remains 1,483 Detekt LOC with cognitive complexity 1,123 and cyclomatic complexity 787. Adaptive transit path search, typed connector routes, anchor relocation, route repair, parent route embedding, drainage retry/correction, local-source rerouting, lake spillway and shoreline orchestration, and validation are still there.
2. The route-repair subgraph shares mutable arrays/maps and feedback passes. A broad context object would violate the requested ownership rules. Each next extraction should establish immutable/specific inputs and characterize its route ownership transitions before moving code.
3. RG06 partial-edge generation and RG07 adjacent-region canonical-feature/request-order equivalence were not included in the corpus.
4. RG02–RG04 have baseline status only, not pre-refactor component hashes. They have final component hashes and passing real-path tests.
5. Performance samples are one per case/mode. No statistically meaningful pre/post throughput or allocation claim is supported.
6. Repository Detekt debt remains: 131 main findings and 277 full findings. `check` fails at Detekt before completing the repository-wide lifecycle.

The exact remaining responsibilities inside the generator are named in `final-report.md`; the next scoped phase is **Phase 3B.4a.4.2 — Global and Regional Hydrology Component Decomposition**.
