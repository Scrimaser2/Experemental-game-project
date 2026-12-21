# Legacy cross-revision: actual fresh evidence (F10 / AUD-544-02)

Date: 2026-12-21. Previous 5.4.3 "fresh" logs were 0 bytes and were never claimed
as fresh. This continuation executed the identical tracked harness on both sides
for real.

## Harness and method

- Harness: `research/reports/phase3b4a51/raw/legacy-harness/LegacyCrossRevisionHarnessTest.kt`,
  SHA-256 `c2f68f514f0109d80fe381e4e23f6b1c5bb7d87a67be10e96188d351c5a80451`,
  copied byte-identically into each isolated worktree, run, then deleted.
- Historical side: worktree detached at `51c863afd9d615b351a029a9a544373602c4ffbe`.
- Candidate side: worktree at `ab7f2878fd8e444af5d5cd47a959b20c7770a330`.
- Command in each: `./gradlew :core:researchTest --tests "*LegacyCrossRevisionHarnessTest*" --no-daemon --console plain`
  (the historical side additionally `--rerun-tasks` because its test task was
  UP-TO-DATE from a previous run; the first attempt is preserved as a real
  UP-TO-DATE non-execution, not presented as fresh).
- Seeds 24301, 285101, 229668; world 175; the harness prints every published
  Legacy graph field and per-seed graph digests.
- Pre/post `git status --porcelain` was preserved for both worktrees; no harness copy
  remains and no tracked file was changed (`raw/logs/legacy-*-status-*.txt`).

## Triple comparison

| Source | Bytes | SHA-256 | cmp |
|---|---:|---|---|
| Fresh historical reference (`51c863a`) | 32,003,590 | `aadaa5d111449fb66513bb8d30816add3a177922ef0de3c75afccd1b81b7c121` | identical |
| Fresh candidate (`ab7f287`) | 32,003,590 | `aadaa5d111449fb66513bb8d30816add3a177922ef0de3c75afccd1b81b7c121` | identical |
| Historical retained payload (xz decompressed) | 32,003,590 | `aadaa5d111449fb66513bb8d30816add3a177922ef0de3c75afccd1b81b7c121` | identical |

`cmp` is byte-identical for all three pairs. The decompressed historical payload
matches the tracked xz SHA-256
`0148ab151dba60119b28891796b66ce47c7ad8471a3377e30f9202163223807a`.

Negative control: one hex character of the first world digest was mutated in a copy
of the candidate output; `cmp` against the historical payload exits 1 (mismatch
detected), so the comparison is sensitive to a single scientific token.

## Disposition

The full outputs are retained externally (three × 32,003,590 bytes) and their hashes
are recorded in `raw/legacy/legacy-fresh-hashes.txt`; they are not duplicated in the
compact archive because they are byte-identical to the tracked historical xz.
Legacy and Conservative remain distinct policies. F10 now has actual fresh
two-side evidence, not a carried assertion.
