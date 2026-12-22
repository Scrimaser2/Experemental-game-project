# Resource ownership verification

Companion to `contracts/resource-ownership-and-failure-contract.md`. Each row states how the fact was observed.

## Observed at real GL runtime (`GlRuntimeQualification`)

| Fact | Observation | Result |
|---|---|---|
| World texture replacement | after starting seed `24301`, the new texture handle is live (`glIsTexture`) and differs from the startup handle; the startup texture is no longer a GL texture | PASS |
| Second replacement | after the time-seeded world, the second handle is live and the first is deleted | PASS |
| Nearest filtering | `worldMap` and `terrainAtlas` min/mag filters are `Nearest` | PASS |
| Menu stage ownership | the menu `Stage`'s shader program is deleted when the screen is disposed; the shared `SpriteBatch` program stays alive | PASS |
| Shared assets | `GameAssets` survives every screen switch (handles nonzero at each world/menu capture) | PASS |
| Final release | after `Main.dispose`: world, atlas, background and font texture handles are 0; `terrainAtlasPixmap.isDisposed` is true | PASS |
| GL errors | `glGetError` is 0 at every checked stage; report `glErrors` is empty | PASS |

## Observed in native tests (`TileResolverOwnershipTest`)

| Fact | Observation | Result |
|---|---|---|
| Caller ownership on success | returned Pixmap is not disposed; caller disposes it and `isDisposed` becomes true; atlas remains valid | PASS |
| Failure cleanup | a real native `FailingPixmap` injected through the internal allocator seam fails after 64 draws; the exception propagates; `disposeCount == 1`; `isDisposed`; atlas still valid | PASS |
| Borrowed atlas | never disposed by the resolver in either path | PASS |

The failure test drives the same production painting loop; it is not a separate fake implementation. `Pixmap.dispose` is overridden only to count calls, which is safe and does not corrupt memory.

## Observed in the CPU corpus

- World-input digest identical before/after each of the 19 renders (renderer cannot alter authoritative state).
- Atlas canonical digest identical before/after each render and never disposed.

## Not directly observed (explicit limits)

- Exact native free call for the render map in `TileResolver.resolve` when `Texture` creation fails: the map is local and disposed in `finally`; this is source proof, not an instrumented observation. The drawing-failure path is observed through the seam test.
- RSS or driver-internal leak accounting is not used and no such claim is made.
