# Regional drainage characterization matrix

| ID | Scenario | Evidence | Status |
|---|---|---|---|
| RD01 | Input dimensions and numerical validation | Valid dimension, numerical and configuration paths run in the full suite; invalid-array and invalid-configuration matrix is not separately covered | PARTIAL |
| RD02 | Invalid terminal handling | Valid multiple-terminal and missing authoritative route cases; explicit invalid terminal set fixtures are absent | PARTIAL |
| RD03 | Invalid anchor mapping | Optional routing-anchor validation exercised by regional routing fixtures; every invalid shape is not individually isolated | PARTIAL |
| RD04 | Invalid authoritative destination mapping | Destination mismatch and route ownership tests | PASS |
| RD05 | Invalid imported flow | Exactly-once valid imported-water fixtures; invalid index, negative and nonfinite imports are not directly tested | PARTIAL |
| RD06 | Mandatory topology preparation | Parent chain, terminal, and mandatory edge tests | PASS |
| RD07 | Mandatory edge adjacency | Mandatory route constraints and cycle rejection run; invalid nonadjacent edge is not directly isolated | PARTIAL |
| RD08 | Mandatory cycle and incomplete route | Direct cycle rejection and unmatched mandatory receiver result | PASS |
| RD09 | Deterministic drainage topology | Flat, sloped and repeated generation order fixtures | PASS |
| RD10 | Equal-elevation tie-breaking | Flat terrain selects deterministic explicit outlets; full neighborhood tie matrix not separately recorded | PARTIAL |
| RD11 | Authoritative destination reconciliation | Parent-chain and separate-destination fixtures | PASS |
| RD12 | Partial topology failure publication | Unmatched receiver and destination failures retain topology evidence | PASS |
| RD13 | Fill-only conditioning | Flat/descending terrain and configured displacement-boundary fixtures | PASS |
| RD14 | Bounded mixed-breach conditioning | Analytic breach-selected and excessive-cut fixtures | PASS |
| RD15 | Conditioning mode selection | Direct fill-versus-breach cases and retained mode assertions | PASS |
| RD16 | Conditioning budget failure | Exact over-budget and shared cut/fill cap tests | PASS |
| RD17 | Topological flow accumulation | Analytic chain, branching and multiple-tributary fixtures | PASS |
| RD18 | Imported boundary contribution | Imported flow injected once and multiple incoming transfers joined at authoritative outlet | PASS |
| RD19 | Independent node residual | Per-node reconstructed balances in multi-terminal and tributary fixtures | PASS |
| RD20 | Regional conservation residual | Direct regional residual and accounting-only lake exclusion cases | PASS |
| RD21 | River threshold classification | Existing regional generation/flow threshold tests; exact below/equal/above triple is not separately reported | PARTIAL |
| RD22 | Drainage result publication | Differential RG component fingerprints and failure fixtures; retained result after later requests is not directly tested | PARTIAL |

All statuses are based on the actual `RegionalDrainageResolverTest`, regional routing/lake tests and final full-suite execution. The drainage kernel retains partial failure arrays and status-specific diagnostics; no empty-result normalization was introduced.
