# Replay branch coverage (AUD-542-03, Q05)

## MISSING_TRANSFER branch

`ReplaySeedRun` looks up `transferById[transferId]` and passes a nullable transfer to
`ReplayTransferRun.run()`, which takes `transfer ?: return exportMissingTransfer()`.
The 14-case corpus contains every transfer, so R20 was N/A: the corpus cannot prove
the branch is exercised.

Direct source-grounded test (`ReplayDecompositionCharacterizationTest`,
`missing transfer branch emits only the documented diagnostic rows`): a real
`ReplaySeedContext` built from an actual generated world and a real
`RegionalPartitionResult` whose `physicalTransfers` list is empty, with an actual
`ReplayArtifacts` sink. Two consecutive missing transfers `raster:1:2`, `raster:3:4`
are replayed. Assertions read the emitted rows back:

- exactly three `transit-replay.csv` rows (header + two), each starting with the seed
  and the requested transfer id, containing `MISSING_TRANSFER` and `UNSUPPORTED` and
  `transfer absent from authoritative partition`;
- exactly three `failure-inventory.csv` rows (header + two) with gate
  `transfer_presence` and status `UNSUPPORTED`;
- no generation/measurement side effects: one `phase-performance` row (the shared
  seed contract row), one `dependency-metrics` row and no spillway/checkpoint/ledger
  rows for the missing transfers;
- normal continuation to the next case (second missing transfer still processed).

This is a direct branch fixture, not default-corpus coverage; all 14 original
transfers remain in the default corpus.

## Lake-61 lazy measurement order

Case `24301:26505:26679`, region 10,17. The corrected implementation preserves
`INCOMPLETE_MEASUREMENT_SCOPE` on both fresh clean revisions (full-corpus run), in
`spillway-validation.csv` row 36, `spillway-measurement-validation.csv` row 36 and the
matching failure-inventory row. The earlier incorrect statuses
(`INDEPENDENT_MEASUREMENT_UNAVAILABLE`, `OUTLET_NOT_LOCAL`) are independently absent.
Repeated access/cache hit behavior is covered by the existing measurement cache tests
in the research suite; the full artifact comparison covers the final raw outputs.
