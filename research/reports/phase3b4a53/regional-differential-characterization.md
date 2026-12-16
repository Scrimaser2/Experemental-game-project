# Regional differential characterization - Phase 3B.4a.5.3

Protocol (unchanged): `RegionalLakeDifferentialCharacterizationTest` plus the established
request-order fixtures; world 175-equivalent configuration from the characterization
context, 16,000 m regions / 250 m L1 cells; both uncached and shared-contract modes.
All `RG_DIFF`, `RG_IDENTITY`, `RG_AGGREGATE` and `RG07_CANONICAL` observations extracted
from JUnit `system-out` in established order.

Result at every gate (baseline, C, D, E, F, G, final H):

- 163 observations, SHA-256
  `0305a74f99a806a19fcad621a798c85533a89cc7344e00d402cef3059c0c88af` - identical to expected.

Pinned identities preserved under their original schemas:

```text
RG01-PIN  8c543d98f23e6cbbd... (full values in the extracted observations)
RG05      f2d79e49b6fe569ad7d1945594615d669f2dbfc68e755c11dea44d69daba8fec  (restricted, UNSATISFIED_CONSTRAINTS - still restricted, not recast)
RG06      087bcf9baf2467b63d7f8d83fc901b36ddb2585b80e14eceb7a6f7eb23585b3b
RG07      d86ef80144cd3b208fca4f6fedfcb745c11811fa687d5bb15ae89ac7b48ad84b
raster:22495:22321#crossing:0
raster:22495:22321#crossing:1
```

Separate claims kept separate: baseline/candidate equivalence (this differential),
repeated-run determinism (generator repeatability tests), cache-mode equivalence
(uncached vs shared-contracts observations above), fresh-context request-order independence
(`RegionalRequestOrderVerificationTest`), retained-object stability (GH25/RP24/RD22 families),
and independent physical conservation (independent balance/validation suites). No digest,
tolerance, traversal or fixture was regenerated to fit candidate output; no case was
skipped or downgraded (RG05 remains restricted under the same fixture).
