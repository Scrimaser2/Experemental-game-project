# Scope and protected-source inventory

## Protected content verified unchanged

| Protected item | Verification |
|---|---|
| `core/src/main` production source | no production diff in either 5.4.3 commit (`git show --stat 33f4f222 c1dba860`) |
| `rendering`, `lwjgl3`, `android`, `assets` | untouched |
| `docs/architecture/detekt.yml` | SHA-256 `2e554be18ba276c9e8c73bb1ef7b6f026dcbde90ebd0ee328b135d535952fa79` |
| Architecture rules, thresholds, suppressions, baseline entries | untouched |
| Scientific pins | not modified; see global/regional/headless reports |

## Files changed by this phase

Commit `33f4f222c2a114f59795f0e6a364f3a48ce3b4bc`:

- `core/src/research/.../ReplayProvenance.kt` (v2 source identity)
- `core/src/research/.../ReplayDriver.kt` (emit identity sidecar after publication)
- `core/src/researchTest/.../ReplayDecompositionCharacterizationTest.kt` (4 new controls)
- `tools/research/compare_artifacts.py` (fail-closed admission and schema validation)
- `tools/research/policies/terrain-hierarchy-phase3a2b-replay.json` (typed provenance admission)
- `tools/research/tests/test_compare_artifacts.py` (CMP17–CMP25)

Commit `c1dba860f053918bcc9868ce5473b16d41ec2417`:

- `core/src/research/.../ReplayRegionExports.kt` (LAKE_SOURCE_PARENT row width)
- comparator legacy alignment + CMP26 + policy rule

## Scope ledger

| Seam | Classification |
|---|---|
| Replay provenance identity | covered |
| Comparator admission/schema semantics | covered |
| Replay MISSING_TRANSFER direct branch | covered (test-only) |
| Lake-61 lazy measurement order | covered (fresh run) |
| D-infinity raw-bit cross-revision | covered |
| Legacy cross-revision | covered |
| Phase 2B authentic historical archive | deferred/blocked (see phase2b report) |
| Research entrypoint matrix | covered as far as source-defined campaigns were executed; see matrix |
| Rendering seven findings | out of batch (5.5) |
| Performance qualification | deferred to 3B.4a.6 (owner-approved) |
| Root architecture pending items | deferred to 5.6 |
