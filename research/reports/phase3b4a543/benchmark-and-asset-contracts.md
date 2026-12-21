# Benchmark and asset contracts

## Benchmark identity (v2)

`HARNESS_FILES` scope v2 covers exactly five protocol-affecting research files:
`Phase3A4bBenchmarkEvidence.kt`, `Phase3A4bBenchmarkSupport.kt`,
`Phase3A4bHarnessIdentity.kt`, `Phase3A4bRuntimeBenchmark.kt`,
`ResearchArtifactExport.kt`. None of the Replay files is in that scope, so the new
Replay collaborators do not affect the benchmark identity scope and no version
expansion was needed. The framing (`path\0length\0sha256\n`, sorted) is unchanged and
Kotlin and Python independently reproduce the same digest (5.4.1 evidence plus the
fresh `tools/research/tests/test_harness_identity.py` 5/5 pass). Historical single-file
digests are never relabelled.

Timing values and statuses remain raw; no performance acceptance is claimed.
`terrainPhase3A4bRuntimeBenchmark` was not rerun in this phase because its source and
dependencies are unchanged since the carried 5.4.1 receipt.

## Standalone assets

`generateTerrainAtlas` and `terrainAssetDiagnostics` were carried from 5.4.1 (isolated
staged asset trees, verification-only native init script `tools/research/asset-args.init.gradle`,
no build modification). No fresh decoded-pixel run was executed in this phase; that is
recorded as carried evidence, not fresh.

`terrainRendererMicrobenchmark` and `spatialStreamingBenchmark` remain NOT_RUN:
renderer/performance scope belongs to 5.5 / 3B.4a.6.

Performance statuses remain verbatim: `BLOCKED_REPEATABILITY`, `NOT_PROVEN`,
`DEFERRED_OWNER_APPROVED_TO_PHASE_3B4A6`.
