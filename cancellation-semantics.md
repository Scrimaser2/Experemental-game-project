# Cancellation Semantics

Queued obsolete requests are removed on interest reconciliation and enter `CANCELLED`. The shared regional generator has no verified cooperative cancellation API. Running work therefore continues on the single worker; its epoch is invalidated, and its result is discarded unless current interest and all identity checks still match. No thread interruption is used as a claim of cancellation. Failed generation is retained as `FAILED` and is not retried on each frame. Provider `UNSATISFIED`/unsupported qualification is retained as a restricted diagnostic result.
