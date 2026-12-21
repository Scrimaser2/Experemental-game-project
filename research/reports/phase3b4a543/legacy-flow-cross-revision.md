# Legacy flow cross-revision characterization

Criterion: Q09 / original A18 Legacy part.

## Inputs

- Retained harness: `research/reports/phase3b4a51/raw/legacy-harness/LegacyCrossRevisionHarnessTest.kt`,
  SHA-256 `c2f68f514f0109d80fe381e4e23f6b1c5bb7d87a67be10e96188d351c5a80451` (matches the pinned value).
- Historical compressed reference:
  `research/reports/phase3b4a51/raw/legacy/legacy-observations-identical-historical-and-candidate.txt.xz`,
  independently decompressed to 32,003,590 bytes, SHA-256
  `aadaa5d111449fb66513bb8d30816add3a177922ef0de3c75afccd1b81b7c121` (matches the pinned value).
- Harness configuration: three seeds in fixed order 24301, 285101, 229668; world size 175;
  default `HydrologyConfig`; Legacy graph builder, validator and spatial-path validator.

## Executions (fresh this phase)

| Side | Revision | Output SHA-256 | Bytes |
|---|---|---|---|
| Historical reference (fresh) | `51c863afd9d615b351a029a9a544373602c4ffbe` | `aadaa5d1…b81b7c121` | 32,003,590 |
| Final candidate (fresh) | `c1dba860f053918bcc9868ce5473b16d41ec2417` | `aadaa5d1…b81b7c121` | 32,003,590 |
| Retained historical payload | (5.1 evidence) | `aadaa5d1…b81b7c121` | 32,003,590 |

`cmp` results: fresh 51c863a vs retained payload = identical; fresh 51c863a vs fresh
candidate = identical. This is a new two-side execution compared to the retained
payload, not merely a retained-payload re-hash. The output contains the full ordered
observation stream (nodes, edges, sources, losses, terminals, equilibria, flooded
owners, receivers, conditioned elevations, spillways, audits, spatial validation,
summary and per-seed graph digest).

Overlay: the harness file was copied into `core/src/researchTest` of each worktree,
executed with `./gradlew :core:researchTest --tests "*LegacyCrossRevisionHarnessTest*"`,
and removed afterwards; both worktrees were clean before and after. No product source
was modified. `UNSUPPORTED_TERMINAL` remains absent from this three-seed corpus; no
Legacy-vs-Conservative equality is claimed. Current `LegacyFlowCompatibilityTest` and
`GlobalHydrologyRetainedContractTest` are part of the final functional suite run.

Logs: `work/logs/legacy-candidate.log`, `work/logs/legacy-51c863a.log` (both exit 0).
