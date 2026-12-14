# Phase acceptance matrix

## Structural and functional verdict

`PHASE_3B4A42_GLOBAL_REGIONAL_HYDROLOGY_DECOMPOSITION_PARTIALLY_ACCEPTED`

The stage owners for basin routing/terms/runoff/cascade, conservative and legacy graph topology/flow, spatial path reconstruction, independent validation, partition ownership/transfers/lake accounting/ledgers, contract materialization, drainage topology/conditioning/accumulation and the remaining regional evidence stages are implemented. The final source checkpoint is `3a353d3c30d59e4b4f032f7037a88db8f93410b2`.

| Area | Outcome | Evidence / remaining limit |
|---|---|---|
| Conservative global hydrology | PASS structural; PARTIAL characterization | Basin prep, physical terms, terrestrial routing and cascade orchestration extracted; 3-seed differential exact. Some basin-order/multi-basin cases remain partial. |
| Effective graph construction and propagation | PASS structural/functional in bounded corpus | Separate conservative/legacy topology and explicit flow policy; 18/18 global component fingerprints match. |
| Independent graph validation | PASS for direct identity, quantity, balance, topology, world and path fixtures | Remains independent from graph-builder workspaces; detailed matrix in `global-characterization-matrix.md`. |
| Regional partitioning | PASS structural; PARTIAL edge coverage | Ownership, physical transfer reconstruction, canonical crossing, lake accounting, ledger and identity responsibilities explicit; RP24 retained-object stability is `NOT_PROVEN`. |
| Regional contract materialization | PASS in established fixtures/corpus | Existing API and graph identity remain compatible; some malformed/permutation cases are partial. |
| Regional drainage | PASS for exercised topology, conditioning, accumulation and result paths | Analytical suite passes; invalid-input and exact threshold boundary triples are incomplete. |
| Remaining regional orchestration | PASS structural in exercised corpus; PARTIAL direct edge coverage | Generic and lake-specific flow observations split, shared boundary/diagnostics/source evidence/connector/port stages extracted; RO coverage is mapped. |
| Global result stability | NOT_PROVEN | GH25: no retained global result through later generation/graph/partition operation. |
| Regional request/cache behavior | PASS for established corpus | Uncached/shared-contract equality, forward/reverse/shuffled request order and retained regional snapshot fingerprints. |
| Physical qualification | NOT_APPLICABLE to this structural refactor as a broad claim | Existing supported/restricted outcomes remain; RG05 restricted outcome is preserved. |
| Performance | NOT_PROVEN | No matched current-phase allocation/throughput benchmark. Historical deferral remains exact. |

## Detailed category matrices

See [GH01–GH25](global-characterization-matrix.md), [RP01–RP24](partition-characterization-matrix.md), [RD01–RD22](drainage-characterization-matrix.md), and [RO01–RO20](regional-orchestration-characterization-matrix.md). The rows that remain `PARTIAL`/`NOT_PROVEN` are not promoted to PASS by aggregate test completion.

Across all 91 rows: 60 `PASS`, 29 `PARTIAL`, 2 `NOT_PROVEN`, 0 `FAIL`, 0 `NOT_RUN`. The two `NOT_PROVEN` rows are global result stability (GH25) and retained partition/contract stability (RP24).

## Verification outcomes

| Gate | Outcome |
|---|---|
| Complete functional suites | PASS — 394 tests, 60 XML, zero failed/error/skipped |
| Global differential | PASS — 18/18 exact component fingerprints |
| Regional differential | PASS — RG01–RG07, 163 observations, both modes; pinned RG05/RG07 identities unchanged |
| Benchmark infrastructure unit tests | PASS — 26 tests |
| `architectureCheck` and renderer architecture check | PASS |
| Android Kotlin compilation | PASS, SDK XML v4 warning |
| Core Detekt main / full Core Detekt | FAIL — 92 / 238 existing findings; 34 fewer normalized identities and zero new |
| Repository `check` | FAIL — Detekt in Core/LWJGL/Rendering/Research |

## Performance and historic qualifications

```text
Historical routing performance: BLOCKED_REPEATABILITY
Historical lake performance: NOT_PROVEN
Historical performance deferral: DEFERRED_OWNER_APPROVED_TO_PHASE_3B4A6
Current hydrology performance: NOT_PROVEN
```

The owner-approved deferral is not a pass and does not qualify a newly demonstrated regression. No historical A/B/C campaign was restarted.
