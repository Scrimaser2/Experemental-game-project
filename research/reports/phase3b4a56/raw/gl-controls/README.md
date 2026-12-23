# AUD-55-01 GL report controls

## Inputs

| File | SHA-256 |
|---|---|
| `raw/gl/reference-report.json` (5.5) | `cc161a7ed293df6f3a5ec55ad4d7ff4ec710c29913c5adfd8b255c4ce4bac63c` |
| `raw/gl/candidate-report.json` (5.5) | `0cafb11eca7838c408a4f75cca61444097624a17a4b710e5400443e08bf1e3ab` |
| historical `compare_gl_reports.py` (5.5) | `41ce27c2465e2b1b2106fb74d7eb6c3688b620816f85a40bd8155e01573ab28d` |

Both reports come from the real LWJGL3/GLFW harness on the same Apple M1 Pro environment. The
historical script is used unmodified from a copy; the tracked original was not edited.

## Old comparator (baseline, `old-script/`)

`python3 compare_gl_reports.py reference-report.json candidate-report.json`:
`equal=true`, 9 captures compared, `09-world-time-seed` excluded, exit 0. Direct function calls
(`run_probes.py`, results in `probes.stdout` and `G*.json`):

| ID | Probe | Old result | Required result |
|---|---|---|---|
| G00 | real pair | `true` / 9 | valid pair, 9 comparisons |
| G01 | both captures empty | `true` / 0 | INVALID |
| G02 | both sides without the first frame | `true` / 8 | INVALID |
| G03 | both sides declare the first frame nondeterministic | `true` / 8 | INVALID |
| G04 | candidate capture order reversed | `true` / 9 | INVALID |
| G05 | first id repeated at the end of the candidate | `true` / 9 | INVALID |
| G06 | first candidate `pngSha256` replaced by 64 zeros | `false` / 9 | DIFFERENT for a self-consistent pair; INVALID when capture and event/file disagree |
| G07 | candidate `glErrors` added | `false` / 9 | qualification forbidden |

The old script silently accepted G01-G05: it compares dictionaries built from the captures and
never validates the plan, schema, order, uniqueness, events or GL environment.

## New tool (`new-tool/`)

`python3 tools/rendering/verify_gl_qualification.py <reference> <candidate>`; each directory keeps
`reference-report.json`, `candidate-report.json`, `stdout.txt`, `stderr.txt` and `exit.txt`.

| ID | New result | Exit | Diagnostic (first) |
|---|---|---|---|
| G00 | PASS | 0 | - |
| G01 | INVALID | 2 | `reference.captures: 0 captures != planned 10` |
| G02 | INVALID | 2 | `reference.captures: 9 captures != planned 10` |
| G03 | INVALID | 2 | `reference.01-menu-initial: deterministic=False != planned True` |
| G04 | INVALID | 2 | `candidate.captures[0]: out of order 10-menu-final, planned 01-menu-initial` |
| G05 | INVALID | 2 | `candidate.captures: 11 captures != planned 10` |
| G06 | DIFFERENT | 1 | `01-menu-initial: pngSha256 differs` |
| G06b | INVALID | 2 | `events.capture[0]: pngSha256=... != capture ...` (capture changed, event not) |
| G07 | INVALID | 2 | `candidate.glErrors: a run with GL errors cannot be qualified` |

G06 and G06b are split because a self-consistent hash change is a real report difference, while a
capture/event disagreement is an invalid report. With PNG directories in full mode, a hash that
does not match the file is INVALID; see `tools/rendering/tests/test_verify_gl_qualification.py`.

## Reproduce

```sh
# old
cd old-script && python3 run_probes.py
# new
cd new-tool/G00-real-pair && python3 <repo>/tools/rendering/verify_gl_qualification.py reference-report.json candidate-report.json
```
