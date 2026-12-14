# Performance observations

```text
Historical routing performance: BLOCKED_REPEATABILITY
Historical lake performance: NOT_PROVEN
Historical performance deferral: DEFERRED_OWNER_APPROVED_TO_PHASE_3B4A6
Current hydrology performance: NOT_PROVEN
```

All four statuses are preserved verbatim from Phase 3B.4a.5. No A/B/C routing or
lake campaign, VPS benchmark or allocation investigation was run in this
subphase, and no historical repeatability experiment was restarted. The deferral
to Phase 3B.4a.6 is recorded as a deferral, not a pass, and does not cover any
newly demonstrated regression (none was demonstrated: the correction is a
package-only relocation with byte-identical method bodies — identical arithmetic,
traversal, allocations and dispatch; primitive arrays retained, no per-cell
wrappers or collection transformations added). The previously observed RG03
allocation regimes (~532/574/601 MiB) and benchmark instrumentation issues remain
open for 3B.4a.6; package relocation neither addresses nor worsens them (no
measured-performance claim is made from structural identity alone).
