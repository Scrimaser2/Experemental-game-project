# Published result stability

## Verified

`RegionalRequestOrderVerificationTest` creates separate provider/world contexts for forward, reverse and deterministic shuffled regional request sequences. Within each sequence it retains each `RegionalTerrainSnapshot`, issues the remaining requests, then checks the retained snapshot's lake identities, full regional state fingerprint and object identity. It covers the lake-bearing RG04 fixture, the RG07 canonical crossing case and restricted RG05.

The full regional differential test also compares the published regional result fields in both uncached and shared-contract modes. These results passed in the final suite.

## Not directly verified in this phase

No dedicated test retains `ConservativeHydrologyResultV1`, `EffectiveHydrologyGraphV1`, `RegionalPartitionResult` or a materialized `RegionalHydrologyContract` while subsequent world generation, graph creation, partitioning or contract operations execute. Existing publication code uses immutable records and no new published hydrology result retains a mutable workspace, but a code inspection is not equivalent to a retained-object runtime assertion. GH25 and RP24 therefore remain `NOT_PROVEN`.

## Ownership review

- The global stage results expose only existing result data; stage-local basin/runoff workspaces are not fields of `ConservativeHydrologyResultV1`.
- `EffectiveHydrologyGraphV1` contains published graph records and primitive copies already required by its existing contract; its builder workspace does not escape.
- Partition and contract materializers publish their established immutable/unmodifiable collections; no partition workspace is attached to the result.
- `RegionalRoutingWorkspace.publish` transfers completed route data and clears its owned references before generic diagnostics and snapshot assembly.
- Regional snapshots continue through the established assembler and defensive-copy boundary.

Any claim stronger than those source/architecture observations needs the missing global retention tests.
