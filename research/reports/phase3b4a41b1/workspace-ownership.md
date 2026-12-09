# Workspace ownership and lifetime

A workspace is created once per regional generation after destination ownership is fixed. It is single-thread owned; workers do not receive it. `RegionalRoutingInput` captures generation inputs, and the workspace owns mutable routing/terminal state and route buffers. Primitive arrays and linked collections are adopted without another full copy when source preparation transfers mutation authority. Checkpoint arrays are copied only where existing before-transit repair behavior requires them.

At publication, result groups adopt references and the workspace clears its ownership/source/port/buffer roots. Tests check identity preservation and that workspace access fails after transfer. No extra full-array copy is introduced at this boundary. Snapshot copies remain at the established consumer-lifetime boundary; the request-order test re-fingerprints earlier snapshots after later generation.

Mutable implementation objects are not intrinsically immutable because they sit behind `val` or read-only interfaces. The contract depends on lifecycle and reader discipline. The generator reads transferred values and creates the same detached maps/sets/lists it used before. No asynchronous work captures the workspace or result backing collections.
