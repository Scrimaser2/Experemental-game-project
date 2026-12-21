# Legacy cross-revision qualification

Date: 2026-12-21.

## Retained evidence (verified in this phase)

| Item | Value |
|---|---|
| Harness (tracked, immutable Git reference) | `research/reports/phase3b4a51/raw/legacy-harness/LegacyCrossRevisionHarnessTest.kt` |
| Harness SHA-256 | `c2f68f514f0109d80fe381e4e23f6b1c5bb7d87a67be10e96188d351c5a80451` |
| Retained observations | `research/reports/phase3b4a51/raw/legacy/legacy-observations-identical-historical-and-candidate.txt.xz` |
| Retained xz SHA-256 | `0148ab151dba60119b28891796b66ce47c7ad8471a3377e30f9202163223807a` |
| Decompressed size / SHA-256 | 32,003,590 bytes / `aadaa5d111449fb66513bb8d30816add3a177922ef0de3c75afccd1b81b7c121` |

Independent decompression and parse confirmed the three documented cases, in order
24301, 285101, 229668, world 175, with the report's exact digests:

| Seed | World | Graph digest | Nodes | Edges |
|---|---|---|---|---|
| 24301 | `a8c97541…c893c5` | `fc52ade4…3446` | 12,338 | 11,989 |
| 285101 | `b7036779…e6bb5e` | `f887edd4…c89c` | 5,783 | 5,434 |
| 229668 | `2674cb10…42e9` | `54b8d989…ced1` | 23,893 | 23,227 |

The 5.4.1 report records both sides byte-identical (`cmp`) with the same
32,003,590-byte / `aadaa5d1…` output; one retained copy is sufficient only because
that two-side equality was recorded at capture time.

## Fresh execution

The 5.4.3 fresh logs are empty (0 bytes), so they are not claimed as actual fresh
captures. The retained output, harness and historical report are sufficient to
verify the carried equivalence, and the Legacy graph algorithm was not modified by
this phase (`git diff c948725 c1dba86 -- core/src/research` outside Replay files is
empty; this phase only changes `ReplayProvenance.kt` and the Python comparator). A
fresh two-worktree harness rerun was not performed in this session; the evidence is
`CARRIED_VERIFIED`, not fresh.

Legacy and Conservative graph policies remain distinct; this comparison covers the
Legacy policy only. No production change was made.
