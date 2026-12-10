# Characterization corpus and execution scope

## Baseline identity

The exact task baseline is `3f1115075dffcda0276b7c8e6302c9312f586ad5`; its generator hash is `8ea53beac931fe8b0eaac616e7e0e562e9362669ead18eabd4d60291c66b2f78`. The historical routing production revision is `08661c4dc1f9e730826fab9a6a65d7560fe43e43`. Candidate generator hash is `3dc32a36281183562150f315807c3c2b35e256e31e1e05b22b47813d36b0fe4f`.

## Executed this phase

| Corpus | Evidence | Result / limit |
|---|---|---|
| Pinned RG01-PIN | `RegionalTerrainGeneratorTest` | Existing seed-24301 `(0,0)` digest test passed; expected digest retained. |
| Lake-free region | Benchmark seed 24301 `(10,19)` | Baseline/candidate 7 component hashes match in both cache modes. |
| Lake-bearing region | Benchmark seed 24301 `(9,14)` | Baseline/candidate 7 component hashes match in both cache modes. |
| Known restricted region | Benchmark seed 229668 `(13,18)` | Both runs remain `UNSATISFIED_CONSTRAINTS`; seven hashes per mode match. |
| Request-order fixtures | `RegionalRequestOrderVerificationTest` | Forward, reverse, seeded shuffle, and retained snapshot fingerprints match for the tested seed/region sets. |
| Lake orchestration seams | `RegionalLakeOrchestrationTest` | Nine direct tests cover terminal/cascade/import/feedback/flow/shoreline/bathymetry contracts. |
| Existing lake mathematics/graph | `RegionalLakeContractTest`, graph tests, generator tests | Existing fractional, graph, shoreline, wet/dry, and integration tests passed in the executed suite. |

The bounded benchmark compares 42 baseline/candidate component hashes: three scenarios × two cache modes × seven output components. The request-order harness is candidate-side determinism evidence; it does not supply the missing baseline/candidate RG02/RG03/RG06/RG07 field corpus.

## Not run

- Full RG01–RG07 baseline/candidate field corpus.
- Dedicated real lake spanning adjacent regions and a lake on the partial world edge.
- Complete direct LK01–LK32 matrix; exact gaps are listed in `acceptance-matrix.md` and `lake-characterization-matrix.md`.
- Full historical performance qualification campaign.
