# Package and logical dependency graphs (before/after)

## Core main (logical policy owner)

| Metric | Phase 3B.4a.5.1 after (`b13a292`) | This revision (final) |
|---|---:|---:|
| Compiled classes | 617 | 617 |
| Exact packages | 8 | 8 |
| Exact package edges | 13 | 13 |
| Logical edges | (reported) | 0 forbidden; graph acyclic |
| Exact SCCs | 0 | **0** |
| Logical SCCs | not independently computed (AUD-51-01) | **0** (independently computed) |
| `geography → regionalstage` pairs | 0 | 0 |
| `regionalstage → geography` pairs | 415 | 415 (unchanged production code) |
| Internal class-edge records | 2,379 distinct pairs (see AUD-51-06) | 2,379 distinct pairs (identical semantics; recount in `raw/audit51-06/`) |

Raw final artifacts: `raw/final/architecture/logical-dependency/`
(`class-inventory.txt` with provenance+hashes, `analyzed-classes.txt`,
`jdeps-core-main.txt`, `package-graph.json`, `class-edges.csv`,
`violations.json` = []).

Analyzer changes do not alter the graph: the production graph is computed
from the same unchanged compiled classes (only `GameplayTerrainSurface`
changed, in the `terrain` package, with no dependency-edge change).

## Repository-wide compiled scopes

Per-module runs (inventory includes declared dependency modules so
cross-module targets resolve; coverage required for originating module):

| Scope | Classes analyzed | Exact packages (inventory) | Package edges | Exact SCCs | Logical SCCs |
|---|---:|---:|---:|---:|---:|
| core | 617 | 8 | 13 (own graph edges) | 0 | 0 |
| rendering | 38 | 10 | 3 | 0 | 0 |
| lwjgl3 | 49 | 11 | 8 | 0 | 0 |
| research | 8 | 10 | 6 | 0 | 0 |
| android-debug | 1 | 11 | 1 | 0 | 0 |
| android-release | 1 | 11 | 1 | 0 | 0 |
| **combined** | **713** | **12** | **30** | **0** | **0** |

No previously unknown SCC exists outside Core. Non-Core logical layers are
identity exact packages (no invented layers, no merged dumping grounds);
the combined run evaluates cross-module package cycles over provenance-aware
binary identities without merging mutually exclusive Android variants
(debug/release analyzed separately, combined once).

Module direction remains independently enforced by ARCH-019 (direct +
resolved); no module cycle is possible in the declared DAG.

Limitations: graphs cover compiled outputs present in this revision.
Android release *Kotlin classes* were analyzed; minified/packaged release
artifacts and any dynamically loaded code are outside static scope.
