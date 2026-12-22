# Remaining debt

| Item | Owner / action | Status |
|---|---|---|
| Authentic 200-seed Phase 2B archive or explicit prospective-baseline decision (H01) | repository owner | BLOCKED / OWNER_DECISION_PENDING (separate from this phase) |
| `terrainFlowResearch` full corpus (C4) | research owner | BLOCKED: baseline-v6 input missing; errata command `./gradlew :core:terrainFlowResearch -PresearchArgs="--full=true --repeats=5 --out=<task-owned>"` retained for a future phase, not executed in 5.5 |
| Research wrapper audit residuals (`source_admission` on NOT_APPLICABLE, `units_per_key`, `verify_receipt` secondary fields) | future tooling hardening | carried; not touched in 5.5 |
| Android device qualification | later phase | compile-only here (debug + release) |
| Routing performance repeatability | Phase 3B.4a.6 | `BLOCKED_REPEATABILITY` |
| Lake performance | Phase 3B.4a.6 | `NOT_PROVEN`, owner-approved deferral |
| 3D terrain viewer bounded runtime scenario | future phase | no bounded exit scenario exists in the viewer; production change to add one is out of scope, so no native viewer claim is made |
| Comparator metadata is not a cryptographic attestation | documented trust boundary | accepted limitation |

The seven inherited Rendering Detekt findings are closed by this phase; the 185 original research finding IDs remain `RESOLVED_STATIC` in the untouched original ledger.
