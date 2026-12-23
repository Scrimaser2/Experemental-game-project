# Handoff to Phase 3B.4a.6

## Starting point

- Phase branch: `phase3b4a56-integrated`, based on `a6c99d69a6514282d20eb84121b55a55864dba1c`.
- Implementation revision: recorded in `revision-and-environment.md` (a separate commit from evidence).
- Owner main worktree was not modified; nothing was pushed.

## What 5.6 adds

- `tools/rendering/verify_gl_qualification.py` plus a pinned plan and 27 unit controls: strict
  schema, plan order (never derived from a report), event storyline and seed-input state machine,
  lifecycle ownership, optional full PNG/RGBA verification with first-difference reporting, atomic
  bound receipt and fail-closed exit codes. The historical `compare_gl_reports.py` is untouched.
- `verify_campaign_scope.py` hardening: NOT_APPLICABLE is no longer renamed to admission PASS,
  observed execution units are measured, receipts are fully recomputed, and `--out` fails closed.
- `TilePainterWitnessTest` with ten addressed R12 witnesses plus two mutation sensitivity proofs.

## What 5.6 does not add

- No architecture analyzer, allowlist, threshold or rule status changed. The 25-rule set stays
  **12 PASS / 13 PARTIAL / 0 NOT_ENFORCED**; the parent stays `PARTIALLY_ACCEPTED`.
- No production code, numerical kernel, asset or game rule changed.

## Carry into 3B.4a.6

- Performance remains deferred: routing `BLOCKED_REPEATABILITY`, lake `NOT_PROVEN`.
- H01 and C4 stay open with the owner/research owner.
- The GL tool is ready for a future run that also keeps the framebuffer PNGs, so
  `IMAGE_BYTES_VERIFIED` and `PIXELS_EQUIVALENT` can be claimed together with `REPORT_VALID`.
- Architecture blind spots per rule are listed in `architecture-qualification-matrix.md`; the
  adapter/platform internal surfaces (ARCH-009/011/020/021/025) are the largest remaining group.
