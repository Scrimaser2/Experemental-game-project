# AUD-54-02: benchmark harness identity

## Defect confirmed at `551c6b7`

`Phase3A4bBenchmarkSupport.writeRuntimeEnvironment` computed the fallback `harness_sha256` from
`Phase3A4bRuntimeBenchmark.kt` alone. After the decomposition, changes to
`Phase3A4bBenchmarkSupport.kt`, `Phase3A4bBenchmarkEvidence.kt` or the shared
`ResearchArtifactExport.kt` writer were invisible to that identity. The external launcher
`benchmarks/scripts/build-local.sh` also hashed only the entrypoint file.

## Identity scope v2

Declared source closure (`Phase3A4bHarnessIdentity.kt`, mirrored in `build-local.sh`):

- `Phase3A4bRuntimeBenchmark.kt` (entrypoint, protocol, timing boundaries)
- `Phase3A4bBenchmarkSupport.kt` (samples, evidence rows, runtime environment)
- `Phase3A4bBenchmarkEvidence.kt` (telemetry columns, GC notifications)
- `Phase3A4bHarnessIdentity.kt` (identity algorithm itself)
- `ResearchArtifactExport.kt` (shared export writer influencing persisted evidence)

Algorithm: SHA-256 over UTF-8 framing lines, sorted by repo-relative `/` path:

```
<path>\0<byte length>\0<per-file SHA-256 hex>\n
```

Both Kotlin (`harnessDigest`) and the shell launcher implement this independently and are
tested for agreement (`tools/research/tests/test_harness_identity.py`).

## Compatibility

- `harness_identity_scope=v2:...` and `harness_sha256_source=local|external-verified|external`
  are new provenance fields; old artifacts simply lack them (declared optional in the policy).
- Externally supplied `-Dterrain.benchmark.harnessSha256` is still forwarded by
  `core/build.gradle`; it is now **verified** against the local v2 scope:
  - wrong digest → `IllegalArgumentException: Externally supplied terrain.benchmark.harnessSha256 does not match the local v2 harness identity` (raw log `raw/logs/neg-bench.log`);
  - correct digest → accepted, `harness_sha256_source=external-verified` (`raw/logs/pos-bench.log`).
- Historical single-file hashes are never relabelled; they belong to the unversioned scope.

## Proof

| Check | Result |
|---|---|
| Stable digest across directories and enumeration orders | PASS (`test_harness_identity.py`, `Phase3A4bHarnessIdentityTest`) |
| Change only `Phase3A4bBenchmarkSupport.kt` → digest changes | PASS |
| Change only `Phase3A4bBenchmarkEvidence.kt` → digest changes | PASS |
| Change `ResearchArtifactExport.kt` / `Phase3A4bRuntimeBenchmark.kt` / `Phase3A4bHarnessIdentity.kt` → digest changes | PASS |
| Missing scoped file rejected | PASS |
| Kotlin fallback and shell launcher agree on scope | PASS |
| Real bounded benchmark runs with the v2 digest | `raw/logs/ref-bench.log`, `raw/logs/cand-bench2.log`; comparison `raw/comparisons/cmp-bench.json` EQUIVALENT |

Performance statuses remain unchanged: routing `BLOCKED_REPEATABILITY`, lake/current
hydrology `NOT_PROVEN`, `DEFERRED_OWNER_APPROVED_TO_PHASE_3B4A6`.
