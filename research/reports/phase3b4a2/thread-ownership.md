# Thread ownership

- Terrain mesh construction runs on the single bounded CPU worker.
- Worker inputs are the snapshot and gameplay surface passed at submission; worker tasks do not query screen collections.
- Completion publication is bounded and back-pressured while open; after close it is abandoned and the CPU reservation is released.
- GPU `Mesh` creation, upload, render, and disposal still occur from the desktop render lifecycle. Independent GPU ownership extraction remains outstanding.
- Bootstrap builds runtime state on its daemon worker and posts activation to the LibGDX application thread.
