# Regional differential characterization

Execution: final unfiltered suites (`:core:test` 287 + `:core:researchTest` 86,
0 failures) at candidate `b13a292`. Corpus: RG01-PIN (24301, 0,0), RG01
(24301, 10,19), RG02 (285101, 11,16), RG03 (285101, 12,16), RG04 (24301, 9,14
lake-bearing), RG05 (229668, 13,18 restricted), RG06 (24301, 21,0 partial edge),
RG07 (285101, 11,16 + 12,16 adjacent); 16,000 m regions, 250 m L1, both
`uncached` and `shared-contracts` modes (`RegionalLakeDifferentialCharacterizationTest`),
plus request-order independence with fresh contexts
(`RegionalRequestOrderVerificationTest`) and retained-publication tests — kept
as separate claims, all passing.

Extraction: all `RG…` observation lines from the characterization test's JUnit
XML `system-out`, in emitted order (`raw/final/differential/regional-corpus-fingerprints.txt`).

Result: **163/163 exact.** Extracted SHA-256
`0305a74f99a806a19fcad621a798c85533a89cc7344e00d402cef3059c0c88af`, byte-identical
(`diff` empty) to the Phase 3B.4a.421 baseline. Pinned identities reproduced by
the passing tests: RG01-PIN `8c543d98…`, RG05 status `UNSATISFIED_CONSTRAINTS`
and digest `f2d79e49…`, RG06 `087bcf9b…`, RG07 `d86ef801…`, canonical crossings
`raster:22495:22321#crossing:0` and `#crossing:1` (also the final
`RG07_CANONICAL` observation line). No expected value was changed; the preceding
catalogue (RT01-18, LK01-32, GH01-25, RP01-24, RD01-22, RO01-20) is preserved by
the unchanged test set. Established fixtures only — no universal geography claim.
