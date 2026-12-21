# Replay scope revalidation (F08)

Date: 2026-12-21. Retained Replay trees (generated at `c1dba86`) revalidated at the
final candidate `ab7f287` with the repaired comparator, the migrated Replay policy
and the new strict scope wrapper. This continues the 5.4.4 record; it does not
rewrite it.

## Revisions and identities

| Item | Value |
|---|---|
| Reference | `c948725a517ba3476d31c5811de8da7b3aa8bfa8`, tree `61af670dbe05eb1a3f6f07927400cac017fbbc90` |
| Reference source manifest | `91f2178229f337aad4dc65aeaf7aefa6121dd25fc18abd6217b1f1d4303f8e04` |
| Candidate | `c1dba860f053918bcc9868ce5473b16d41ec2417`, tree `eca24db0214da0a3fce59d885a556d3b64693a60` |
| Candidate source manifest | `a9d3857412e7a105be81bfb6a7be5c10f9df17d8d853efa6902aced973434974` (4,128 files) |
| Comparator engine SHA-256 | `2af34b2e259113498ecf956311d6cb647784ab758b5f293ed1bbd81190a57c1f` |
| Policy SHA-256 | `eccae55c5fe20fd6a2fd93840c28311a2024936b813f7f1047e1126bac1de74a` |

The 14 default cases and 5 seeds were parsed from the pinned source at `c948725`
and cross-checked at `c1dba86`; the source list matches the six transfer IDs of
`ReplayOptions.kt` exactly. Expected files are the retained reference inventory;
the candidate side is that inventory plus the declared v2 sidecar. The candidate
tree is only asserted against the plan, never used to define it.

## Results

| Mode | Case | Transfer | Expected/actual cases | Reference files | Candidate files | Admission | Scope verdict |
|---|---|---|---:|---:|---:|---|---|
| full | 14 | 14 | 14/14 | 217 | 218 | PASS | FULL_CAMPAIGN_QUALIFIED |
| gzip | 1 | 1 | 1/1 | 61 | 62 | PASS | FULL_CAMPAIGN_QUALIFIED |

Receipts: `campaign-receipts/replay-full.scope-receipt.json`,
`campaign-receipts/replay-gzip.scope-receipt.json`. Both pass `--verify-receipt`
against the actual trees.

## What this does and does not prove

- Proven: the retained trees contain exactly the source-defined full 14-case /
  gzip 1-case corpus, every expected file family per case, valid side pins and
  equivalent science under the existing policy.
- Not proven: freshness. The trees are `CARRIED_VERIFIED`; no new generation was
  run (a full pair is ~15.5 GB and its generation is not required when no science
  dependency changed).
- The four raw byte differences remain exactly as recorded in 5.4.4 (two timing
  files, side-specific checkpoint provenance, and the historical
  LAKE_SOURCE_PARENT row migration). Zero normalized differences.
- Lake-61 `INCOMPLETE_MEASUREMENT_SCOPE` and `MISSING_TRANSFER` branch tests remain
  in the fresh researchTest gate; the old three-mismatch diagnostic is not
  promoted.
