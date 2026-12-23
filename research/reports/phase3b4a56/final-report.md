# Phase 3B.4a.5.6 final report

Scoped verdict: **`PHASE_3B4A56_INTEGRATED_ARCHITECTURE_AND_ROOT_QUALIFICATION_COMPLETE`**
(24/24 acceptance rows PASS; final once the external delivery receipt confirms I24).

Three results are kept separate: this 5.6 task result, the actual state of the 25 architecture
rules (**12 PASS / 13 PARTIAL / 0 NOT_ENFORCED**), and the parent Phase 3B.4a.5 decision
(**`PARTIALLY_ACCEPTED`**, unchanged). See `parent-reconciliation.md`.

## 1. Revisions

| Item | Value |
|---|---|
| Start | `a6c99d69a6514282d20eb84121b55a55864dba1c` (= `origin/main` at start) |
| Branch | `phase3b4a56-integrated` |
| Implementation commit | `656605eee1a26a0291c446c86502ca2a6b1488c3` |
| Evidence | a later commit on the same branch (a commit cannot embed its own SHA) |
| Push | none |

The owner worktree `/Users/redcollar/Desktop/rpg` was not modified. The 5.5 input delivery was
verified: ZIP SHA-256 `22642220f6354600f83b9ba9cee994e8f13585adfcee8da721798b29aa3e2543`,
manifest `0112a029d08a261e2838c252cd155e9f883ae49cc1dcc285a929f40cd2048258`, 147 payload files
(`raw/input-delivery-verification.txt`). Environment: `revision-and-environment.md`.

## 2. What was delivered

| Area | Result |
|---|---|
| AUD-55-01 GL reports | Historical comparator reproduced (G00-G07) and replaced by `tools/rendering/verify_gl_qualification.py` with a pinned plan, strict schema, event storyline, seed-input state machine, lifecycle ownership, optional full PNG/RGBA mode, atomic bound receipt, documented exit codes, 27 controls |
| AUD-55-02 R12 pixels | `TilePainterWitnessTest`: 10 addressed witnesses across the seven groups plus overlap/no-overlap, pinned from the immutable baseline, two mutation-sensitivity proofs |
| AUD-55-03 architecture matrix | `architecture-qualification-matrix.md`: 25 unique rows with statement, status, scope, object, launch point, implementation, positive/negative evidence, diagnostic, blind spot and raw evidence; ARCH-015 restored |
| Section 7 research verifier | NOT_APPLICABLE no longer becomes admission PASS; observed repeats measured; receipts fully recomputed; `--out` fails closed |
| Clean verification | Full battery on `656605e` in an isolated worktree |

## 3. Probes before / after

GL comparator (`raw/gl-controls/README.md`):

| ID | Old script | New tool |
|---|---|---|
| G00 real pair | true / 9 | PASS, exit 0 |
| G01 both empty | true / 0 | INVALID, exit 2 |
| G02 both missing first | true / 8 | INVALID, exit 2 |
| G03 both first nondeterministic | true / 8 | INVALID, exit 2 |
| G04 candidate reversed | true / 9 | INVALID, exit 2 |
| G05 duplicate id | true / 9 | INVALID, exit 2 |
| G06 hash changed consistently | false / 9 | DIFFERENT, exit 1 |
| G06b capture changed, event not | false / 9 | INVALID, exit 2 |
| G07 GL errors | false / 9 | INVALID, exit 2 |

Campaign-scope wrapper (`wrapper-controls.md`): W1 PASS → NOT_APPLICABLE; W2 QUALIFIED → NOT_QUALIFIED;
W3 tampered receipt accepted → rejected; W4 stale PASS survived → overwritten by INVALID_INPUT.

## 4. Real and carried checks

- **Executed now**: 480 JUnit tests + 76 suites; Android debug/release Kotlin compile; 7 Detekt scopes;
  `architectureCheck`; root `check`; real GL runtime (retry); 19/19 native CPU render cases; 27+59+26+58
  Python tooling tests; global/regional numerical pin extraction; headless production run.
- **Carried with explicit grounds**: the Legacy pair comparison (payload byte/hash verified, no
  production numerical diff since the start revision); historical rule statuses (this phase adds no
  architecture analyzer); performance statuses (routing `BLOCKED_REPEATABILITY`, lake `NOT_PROVEN`,
  owner-approved deferral to 3B.4a.6).

## 5. Tests by module

| Scope | Tests | Suites | Failures |
|---|---:|---:|---:|
| `:core:test` | 288 | 46 | 0 |
| `:core:researchTest` | 123 | 12 | 0 |
| `:rendering:test` | 39 | 10 | 0 |
| `:lwjgl3:test` | 30 | 8 | 0 |
| **Total** | **480** | **76** | **0** |

Against the 5.5 control set (479/75): missing identities **0**, added identities exactly one
(`TilePainterWitnessTest.R12 witnesses match the pinned baseline pixels`), failed/skipped **0**
(`raw/junit-identity/comparison.json`). Tooling: 59 architecture, 26 benchmark, 58 research and 27
rendering-tool tests pass. `:research:test` also runs inside root `check` (exit 0) but is outside the
479-identity control set.

## 6. Detekt, architecture, root check

- Seven Detekt scopes: `:core:detektMain` 0, `:core:detektResearch` 0, `:core:detekt` 0,
  `:research:detekt` 0, `:rendering:detekt` 0, `:lwjgl3:detekt` 0, `:android:detekt` 0
  (`raw/verification/detekt-final/`). Configuration and baseline unchanged.
- `architectureCheck` exit 0: combined graph **816 classes / 12 exact packages / 30 edges / 0 exact
  and 0 logical SCCs**; module direction, root layout, internal API, production/test isolation,
  deterministic kernels, headless pin
  `7d4dcedbc90b5e9fb93fc73d9a5e648178438aead4ca159631f0ded1d49367b1` (independently recomputed)
  with its six negative controls and permitted control.
- Final root `check` exit 0 on `656605e` (`--rerun-tasks --no-build-cache --continue --no-daemon`),
  160-task graph recorded in `root-task-coverage.csv`.

## 7. The 13 PARTIAL rules in this phase

No status changed. Each was re-read against its evidence and given a concrete blind spot in
`architecture-qualification-matrix.md`:

| Rule | Still-passing violation example | Next executable step |
|---|---|---|
| ARCH-006 | camera/frame value fed into a height helper from a non-terrain package | semantic data-flow analyzer for canonical terrain |
| ARCH-007 | no collision subsystem exists to violate | implement the subsystem first; do not invent physics |
| ARCH-008 | GPU resource constructed by a factory called from a screen | static construction restriction with fixtures |
| ARCH-009 | `rendering` internal consumed from `lwjgl3` | classify adapter-module internals |
| ARCH-010 | logical direction violation between non-Core packages | explicit logical policy for every module |
| ARCH-011 | portable adapter importing desktop backend internals | platform-internal import policy |
| ARCH-013 | borrower disposes an owned texture / double dispose | GL lifecycle fixture with handle observation |
| ARCH-014 | duplicated world constant edited on one side | central consumer registry |
| ARCH-015 | clock read through an injected helper; mutable global not matched | data-flow taint proof; rendering determinism scope |
| ARCH-020 | `Gdx.gl` call from a forbidden class in a platform module | approved-adapter allowlist and invocation scan |
| ARCH-021 | non-owner class issues a native upload on the render thread | dedicated GPU owner plus native fixture |
| ARCH-023 | research code writes to a production path at runtime | runtime filesystem-output gate |
| ARCH-025 | platform type leaks through an adapter's public generic signature | adapter signature policy |

## 8. Detekt ledger

The original 185 research finding identities are referenced by exact path and hash
(`research/reports/phase3b4a543/finding-ledger.csv`, SHA-256 `6be3fafb...`, status
`RESOLVED_STATIC`, unchanged). The seven rendering identities REN-01..07 are in the 5.5
`rendering-finding-ledger.csv`, all resolved; the current rendering Detekt report has 0 findings.
No suppression or baseline entry was added.

## 9. Limits and non-PASS items

No acceptance row is non-PASS. Residual limits that are not acceptance failures:

- 13 architecture rules remain PARTIAL (table above); the parent stays `PARTIALLY_ACCEPTED`.
- The historical 5.5 GL pair has reports only, so `IMAGE_BYTES_VERIFIED` / `PIXELS_EQUIVALENT` are
  NOT_RUN for it; the fresh 5.6 GL run with PNGs passes all four claims.
- The first background GL attempt could not obtain a GLFW monitor; the foreground retry is the
  authoritative result. One GPU/driver only; Android is compile-only; no 3D viewer runtime scenario.
- H01 (owner decision) and C4 (missing baseline-v6 input) stay open; F12 stays PARTIAL.
- Performance remains `BLOCKED_REPEATABILITY` / `NOT_PROVEN`, deferred to 3B.4a.6.

## 10. Delivery

- Archive: `~/Desktop/rpg_dev/rpg-architecture-phase3b4a56-compact.zip` with `.zip.sha256` and
  `delivery-receipt.json` beside it. The archive's own SHA-256 is recorded in the external receipt,
  never inside the archive.
- Standalone copies of `final-report.md`, `acceptance-matrix.md`,
  `architecture-qualification-matrix.md` and `audit-finding-ledger.csv` are in
  `~/Desktop/rpg_dev/phase3b4a56-standalone/`.
- External PNG directories and other large artifacts are inventoried in `external-inventory.json`.
