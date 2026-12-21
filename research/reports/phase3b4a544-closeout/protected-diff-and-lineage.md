# Protected diff and lineage

Date: 2026-12-21. Base `ab7f2878fd8e444af5d5cd47a959b20c7770a330`.

## Tracked diff of the implementation

| Path | Change | Kind |
|---|---|---|
| `tools/research/verify_campaign_scope.py` | new, strict campaign-scope wrapper | research tooling (Python) |
| `tools/research/tests/test_verify_campaign_scope.py` | new, 15 controls | research tooling tests (Python) |

No other tracked file is modified by the implementation. Evidence files are added
under `research/reports/phase3b4a544-closeout/` and do not change source.

## Protected paths

`core/src/main`, `rendering`, `lwjgl3`, `android`, `assets`, architecture rules,
thresholds, production API, source sets and build scripts are unchanged. Detekt
configuration `docs/architecture/detekt.yml` is byte-identical
(`2e554be18ba276c9e8c73bb1ef7b6f026dcbde90ebd0ee328b135d535952fa79`).

## Lineage

`ab7f287` descends from the 5.4.3 evidence `8915914` and contains the 5.4.4
implementation `9af7231` plus its evidence commit. The closeout branch is a direct
child of `ab7f287`; no history was rewritten and no owner work was modified.
