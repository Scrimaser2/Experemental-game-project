# Bootstrap verification

The baseline defect was reproduced by inspection: `lastInterestChunk` was assigned before the nullable manager was used, so bootstrap-time updates could mark an interest as submitted when no manager existed.

The fix moves publication behind a non-null runtime and successful `updateInterest` call. Runtime installation invalidates the tracker and immediately calls `updateInterest`, including for a stationary observer. `InterestPublicationTrackerTest` covers delayed readiness/stationary single submission and retry after a failed submission or runtime replacement.

Not covered yet: deterministic tests for observer movement during bootstrap, disposal before bootstrap completion, initialization failure, and late completion after disposal. The full bootstrap ownership race matrix remains incomplete.
