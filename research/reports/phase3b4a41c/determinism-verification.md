# Determinism verification

## Baseline versus candidate

The bounded harness used the same three cases and configuration on both revisions. Each case ran once in `uncached` and `shared-contracts` mode. Seven component hashes were exported per case/mode (terrain/sources, drainage/destinations, lake geometry/bathymetry, lake network/transfers, physical ports/connectors, adaptive refinement, and run identity). All **42** corresponding baseline/candidate hashes matched exactly.

The expected status remained `PASS` for seed 24301 regions `(10,19)` and `(9,14)`, and `UNSATISFIED_CONSTRAINTS` for seed 229668 region `(13,18)`. Invocation evidence reports one generation per case/mode.

The pinned seed-24301 `(0,0)` digest and candidate request-order tests also passed. Request-order tests rebuild provider/world context for each forward, reverse, or fixed-shuffled order, and re-fingerprint retained snapshots after later requests.

## Limits

- This is not a full RG01–RG07 baseline/candidate comparison.
- Matching field hashes do not prove performance equivalence or physical qualification.
- The three bounded cases are not a complete lake branch corpus.
- The historical routing performance verdict remains blocked on repeatability.

Raw `field-hashes.csv`, environment properties, benchmark summaries and invocation records are included in the compact evidence package.
