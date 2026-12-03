# RegionalTerrainGenerator refactoring outcome

## Inspection

`RegionalTerrainGenerator.kt` is 2611 lines. `RegionalTerrainGenerator.generate` begins at line 149 and extends through the private support methods beginning at line 2421; most of the method is a single local-variable scope. It builds and mutates primitive arrays for parent/child elevations, precipitation/loss/runoff, parent-to-child mappings, ownership anchors, physical source terms, boundary/transit ports, lake terminals and spillway/cascade accounting. Later graph stages consume those arrays and ordered collections, with several explicitly documented conservation rules and floating-point edge cases.

The visible computational stages include input/elevation preparation; transfer projection and child-cell mapping; source ownership and precipitation/loss allocation; lake footprint/shoreline refinement; terminal and transit-port setup; adaptive and typed route embedding; effective graph construction; hydrology and lake spillway accounting; and final physical ledger/qualification/result assembly. The current structure does not expose typed stage boundaries: mutable locals created near the beginning are read or updated far later in the same method.

## Outcome and risk

No extraction was applied. A behavior-preserving split requires identifying the read/write set of each stage, preserving insertion/traversal order, keeping the large arrays owned without extra copies, and retaining exact physical-source allocation. The requested characterization corpus for supported, transit, restricted, adaptive and lake cases was not assembled before this task's structural edits. Extracting helpers now without that corpus would weaken the evidence for preserving deterministic physical outputs. This is a material incomplete criterion, not an accepted permanent exception.

Detekt flags 11 findings in this file across complexity, method length, nesting and class size. Exact counts and other findings are recorded in `static-analysis.md`. The next safe step is a separate staged extraction backed by characterization values for each listed stage, followed by deterministic output comparisons. No algorithm or physical qualification was changed here.
