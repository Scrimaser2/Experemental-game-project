# Chunk Lifecycle

| State | Meaning | Transitions |
|---|---|---|
| `UNLOADED` | No retained or queued snapshot | `QUEUED` |
| `QUEUED` | In bounded coordinator queue | `GENERATING`, `CANCELLED` |
| `GENERATING` | Single worker is materializing | `ACTIVE`, `CACHED`, `RESTRICTED`, `FAILED`, stale discard |
| `READY` | Materialized and awaiting activation policy | Reserved for resource backpressure |
| `ACTIVE` | Required and baseline suitable | `CACHED` when no interest remains |
| `RESTRICTED` | Diagnostic snapshot with unsuitable source qualification | `CACHED` when no interest remains |
| `CACHED` | Inactive immutable L2 snapshot | `ACTIVE`, `RESTRICTED`, `UNLOADED` on eviction |
| `CANCELLED` | Queued request invalidated; can be requested again | `QUEUED` |
| `FAILED` | Generation exception or identity mismatch; no frame retry loop | New explicit interest revision may retry |

The manager serializes transitions under one lock. A running generator is never force-stopped. Its epoch is invalidated when interest disappears; completion is discarded unless its key, epoch, world/configuration identity and interest still match. Shutdown stops new dispatch, drains for at most five seconds, then requests cooperative executor shutdown.
