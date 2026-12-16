# AUD-53 remediation (Phase 3B.4a.5.4)

- **AUD-53-01**: Combined graph baseline reconciled to **804** classes from raw Phase 3B.4a.5.3 `package-graph.json`, not stale 713. Recorded here only; historical files unchanged. Final counts remeasured from raw artifacts at H.
- **AUD-53-02**: Prior compact archive lacks a standalone checkpoint D Detekt XML. No fabricated intermediate evidence is created. This phase retains actual XML for every checkpoint B–G in `raw/`.
- **AUD-53-03**: Prior intermediate differential runs not all represented by raw artifacts. Not reconstructed as historical. Each new checkpoint retains raw characterization XML + extracted rows before later Gradle runs overwrite results.
- **AUD-53-04 (residual, tracked)**: Method-level `nanoTime` policy / field-level allowlist is not taint/whole-object-state proof. Exact five field records preserved; no new broad exceptions; research instrumentation not fed into authoritative numerical results; no ARCH-015 promotion. Deferred to 3B.4a.5.5/5.6.
- **AUD-53-05 (residual, tracked)**: Core internal function/property and adapter owner coverage remain partial. Research internal APIs inventoried; no blanket policy exception; full closure deferred. No fake PASS.

Previous `PROFILES` immutability regression remains verified by existing tests (re-run at H).
