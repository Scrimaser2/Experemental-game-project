# Phase 3B.1 Recommendation

Proceed with **Phase 3B.1 — Gameplay Chunk Materialization and Streaming Foundation** after recording dispositions for blocked source cases C and D. The lifecycle work can remain camera-independent and renderer-independent: bounded chunk cache, prioritized and deduplicated requests, cancellation, asynchronous-compatible generation, activation/deactivation, and explicit resource budgets.

Keep per-component qualification gates in the materialization request path. Exclude lake terrain with unsupported shoreline/bathymetry and regions carrying `UNSATISFIED_CONSTRAINTS`. Case C detail must remain absent/unsupported until the provider can supply its dependency-closure observations. Do not treat 250 m spacing or nearest-cell sampling as gameplay detail requirements. Do not implement any of Phase 3B.1 in this iteration.
