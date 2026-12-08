# Determinism verification

- RG01 pinned real-region test: exact bit-pattern serialization and exact SHA-256; result remains `8c543d98f23e6cbbde42653bdff88f1cc51800889165104c1ae7d1e093dc7bcd`.
- RG05 known restricted region: baseline and final aggregate state fingerprint both `f2d79e49b6fe569ad7d1945594615d669f2dbfc68e755c11dea44d69daba8fec`; status remains `UNSATISFIED_CONSTRAINTS`.
- Final corpus: one warm-up, one measured sample per mode, real world contexts reused within the benchmark; each of seven sorted component hashes matches exactly between uncached and shared-contract modes. The runner also compares repeat outputs and raw conditioned-elevation/downstream arrays.
- `RegionalSnapshotAssemblerTest`: verifies same array references and canonical transfer/graph/ledger identities.
- `RegionalSourceAllocationTest`: asserts exact allocated precipitation/loss/runoff and parent provenance.
- `RegionalWaterAccountingTest`: asserts ledger terms and residual.
- `RegionalQualificationTest`: checks exact threshold boundary and restriction precedence.
- `RegionalLakeGraphAssemblyTest`: checks ordered land, shoreline, spillway, cascade, and physical-port IDs/volumes.
- Request-order comparison across the full regional generator was `NOT_RUN`; existing order tests cover the partitioner, projector, and local drainage/lake kernels only.
