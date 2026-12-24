# AUD-56-04 - GL handoff text versus retained evidence

## Observation

`handoff-to-phase3b4a6.md` says:

> The GL tool is ready for a future run that also keeps the framebuffer PNGs,
> so `IMAGE_BYTES_VERIFIED` and `PIXELS_EQUIVALENT` can be claimed together with
> `REPORT_VALID`.

## Reproduction

`research/reports/phase3b4a56/raw/gl-fresh/result.json` and `receipt.json`
(both SHA-256 recorded in the delivery manifest) from the full-mode run
`verify_gl_qualification.py … --mode full --reference-png-dir … --candidate-png-dir …`
show:

- `mode: full`, `status: PASS`
- `REPORT_VALID=PASS`, `IMAGE_BYTES_VERIFIED=PASS`, `PIXELS_EQUIVALENT=PASS`, `LIFECYCLE_VERIFIED=PASS`
- 9 deterministic captures compared (`09-world-time-seed` excluded), zero differing pixels
- reference report `cc161a7e…`, candidate report `25b49f3b…`

The PNG directories were kept external and are listed in
`phase3b4a56/external-inventory.json` with tree hashes
`ba01f283…` (reference) and `fd3d5a4e…` (candidate). Both directories exist on
this host and their recomputed tree hashes match the inventory exactly.

## Three separate facts

1. **Previously executed check (full mode):** yes - the 5.6 run already did the
   full PNG decode and all four claims are PASS in the result and receipt. The
   handoff sentence describes it as a future run, which is stale.
2. **PNG availability for repetition:** the PNGs are not in the compact
   delivery, but the external directories are present and hash-verified, so a
   repetition is possible on this host.
3. **Personal re-check (performed now):** re-running
   `tools/rendering/verify_gl_qualification.py` in full mode against the same
   reports and external PNG directories on 2026-12-23 reproduced all four PASS
   claims with zero differing pixels. Output:
   `runs/aud56-04-recheck/result-recheck.json` in the external work directory.

## Disposition

The handoff wording is an errata item: the full-mode verification was already
done; what remains external is only the PNG storage. No new claim is invented
and the historical receipt is not modified.
