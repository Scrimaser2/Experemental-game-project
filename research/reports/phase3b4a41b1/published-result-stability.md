# Published-result stability

The workspace test publishes known arrays/collections, asserts the result adopts those same backing objects, then confirms workspace accessors throw. This demonstrates transfer rather than a second full copy and prevents later workspace use.

The order harness retains snapshots from the first request sequence, generates subsequent adjacent regions, and fingerprints those earlier snapshots again. They remain unchanged. The internal routing aggregate is lifecycle-owned and mutable by implementation; `RegionalTerrainResult.copyResult()` retains the existing detached array/map/set/list behavior for consumers needing a copy. Snapshot assembly accepts value groups only and cannot receive the workspace.
