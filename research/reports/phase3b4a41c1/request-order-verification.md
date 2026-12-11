# Request-order and retained snapshot verification

`RegionalRequestOrderVerificationTest` runs forward, reverse and fixed-seed shuffled request sequences through `CachedRegionalTerrainProvider`. Each independent sequence creates a new provider and therefore a fresh world and provider context. Within a sequence, regions share the provider as intended. Cache statistics assert one generation/miss per requested region and no cache hits, so the comparison exercises generation rather than final-snapshot cache retrieval.

The seed 24301 sequence adds RG04 `(9,14)` and asserts the resulting actual lake ID set is non-empty. Seed 285101 includes both RG07 crossing regions and asserts the canonical transfer/crossing identities. The known restricted seed 229668 fixture remains `UNSATISFIED_CONSTRAINTS`. Forward, reverse and shuffled observations are equal per seed.

Each snapshot is retained before later region requests. After the whole sequence, the same object is queried again; lake identities and a full lake-inclusive result fingerprint match. The fingerprint includes the generated shoreline, bathymetry, flood, graph and spillway output in addition to the prior regional state. This is bounded representative order evidence, not a proof over all region orders.
