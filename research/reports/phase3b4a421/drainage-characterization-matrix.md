# Regional drainage characterization matrix (Phase 3B.4a.4.2.1)

This matrix records the Phase 3B.4a.4.2.1 closure of the eight historical `PARTIAL` drainage rows. Non-target rows retain their Phase 3B.4a.4.2 evidence and `PASS` status. No production drainage code changed; each fixture calls the existing public resolver and asserts its current boundary/result behavior.

| ID | Scenario | Phase 3B.4a.4.2.1 evidence | Status |
|---|---|---|---|
| RD01 | Input dimensions and numerical validation | `RegionalDrainageContractTest.dimension numerical and configuration violations fail at the physical boundary` directly rejects short elevation/runoff arrays, NaN/infinite elevation, negative/NaN runoff, negative river threshold, negative tolerance and negative conditioning cap | PASS |
| RD02 | Invalid terminal handling | `terminal and authoritative destination maps reject missing and out of range identities` isolates empty terminal set, out-of-range terminal, short authoritative destination map and out-of-range destination with `Missing or invalid terminal outlet` / `Invalid authoritative destination map` | PASS |
| RD03 | Invalid anchor mapping | `routing anchor maps require one canonical representative per catchment` isolates a short map, an out-of-range representative and a non-canonical representative, and confirms a valid canonical map passes | PASS |
| RD04 | Invalid authoritative destination mapping | Historical mismatch/ownership fixtures and the RD02 destination-map cases | PASS |
| RD05 | Invalid imported flow | `imported boundary flow rejects invalid indices negative and nonfinite values` isolates out-of-range positive/negative indices, negative, NaN and infinite imports with `Invalid imported boundary flow` | PASS |
| RD06 | Mandatory topology preparation | Historical parent-chain, terminal and mandatory-edge cases plus the RD07 matrix below | PASS |
| RD07 | Mandatory edge adjacency | `mandatory parent edges reject nonadjacent self terminal and unresolved transitions` isolates nonadjacent (`0->2`), self (`0->0`), out-of-range (`0->5`), terminal-receiver, truncated-outlet and directed-cycle messages | PASS |
| RD08 | Mandatory cycle and incomplete route | Direct cycle rejection, truncated mandatory topology and unmatched mandatory receiver results | PASS |
| RD09 | Deterministic drainage topology | Flat, sloped and repeated generation order fixtures | PASS |
| RD10 | Equal-elevation tie-breaking | `equal elevation ties resolve to the canonical terminal and cell order` freezes a flat 3-cell chain to terminal 2 (`[1,2,-1]`); a two-terminal flat row selects the lowest terminal cell and produces raw-identical downstream/conditioned arrays regardless of terminal set insertion order | PASS |
| RD11 | Authoritative destination reconciliation | Historical parent-chain and separate-destination fixtures | PASS |
| RD12 | Partial topology failure publication | Historical unmatched receiver and destination failures retain topology evidence | PASS |
| RD13 | Fill-only conditioning | Historical flat/descending terrain and configured displacement-boundary fixtures | PASS |
| RD14 | Bounded mixed-breach conditioning | Historical analytic breach-selected and excessive-cut fixtures | PASS |
| RD15 | Conditioning mode selection | Historical direct fill-versus-breach cases and retained mode assertions | PASS |
| RD16 | Conditioning budget failure | Historical exact over-budget and shared cut/fill cap tests | PASS |
| RD17 | Topological flow accumulation | Historical analytic chain, branching and multiple-tributary fixtures | PASS |
| RD18 | Imported boundary contribution | Historical exactly-once imported-flow injection and joined incoming transfers | PASS |
| RD19 | Independent node residual | Historical per-node reconstructed balances in multi-terminal and tributary fixtures | PASS |
| RD20 | Regional conservation residual | Historical direct regional residual and accounting-only lake exclusion cases | PASS |
| RD21 | River threshold classification | `river threshold classifies below equal and above the exact configured boundary` freezes accumulation 10 with threshold 10 as river, threshold 10.0000001 as non-river, threshold 0 as all cells and a zero-runoff cell as excluded | PASS |
| RD22 | Drainage result publication | `published drainage result is isolated from later requests and caller array mutation` hashes the complete published result (status, downstream, conditioned bits, accumulation bits, terminals, rivers, maximum conditioning, node residuals, regional residual, message, mode, fill/breach maxima), mutates caller arrays and runs different successful/failing requests, then re-asserts the retained hash and accumulation | PASS |

The drainage kernel keeps its existing status strings, partial failure arrays and message order. The new fixtures do not normalize failures or replace the published result with a re-derived copy.
