# Allocation analysis

**NOT MEASURED.** No JFR, allocation counter, retained heap, or RSS capture was run. `RegionalElevationFieldBuilder` creates two primitive arrays just as the old inline block did and transfers them without additional copies. The streaming estimate is a heuristic model; it does not measure actual JVM allocations or retained heap. Existing historical 500–600 MB allocation observations are not revalidated in this phase.
