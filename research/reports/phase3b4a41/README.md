# Phase 3B.4a.4.1 — Regional generator decomposition

This report records an evidence-based **partial acceptance**. The refactor extracts regional boundary preparation, physical source allocation, water accounting, qualification, snapshot assembly, and lake graph assembly into focused production stages. Regional routing, adaptive route search, terrain conditioning, and shoreline generation remain coupled inside `RegionalTerrainGenerator.generate()`.

- Baseline checkout: `b0183f0247eba6f4d79bfb5b78b6c65695070eae` (contains reference `b47918013c3dcfd1fcf7828262919be635c7f003`).
- Final code: that HEAD plus the worktree payload listed in `manifest.json`; implementation changes are not committed.
- Original pinned region digest: exact, unchanged.
- Five-case final corpus: statuses and deterministic field component hashes recorded; baseline field equivalence is only available for RG01 and RG05 aggregate fingerprints.
- Architecture check and requested functional suites: pass. `check` stops at the repository's existing Detekt debt.

See [final-report.md](final-report.md), [acceptance-matrix.md](acceptance-matrix.md), and [reproduction.md](reproduction.md). Generated artifacts are compact and stored under `metrics/` and `characterization/`.
