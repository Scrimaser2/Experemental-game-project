# Acceptance matrix

| Requirement | Outcome | Evidence / limitation |
|---|---|---|
| Exact starting and implementation revisions | VERIFIED | Baseline `f5887cca3aa7c86e96630eb79cecc82b9da4e10a`; implementation `b47918013c3dcfd1fcf7828262919be635c7f003`; Phase 3B.4a.3 evidence revision `f03b316`. |
| Snapshot ownership accounting | IMPLEMENTED; FOCUSED TESTS PASS | Unique snapshot object ownership across entry, cache, and completion storage; reservations are included in admission. Estimate is heuristic, not a heap/RSS bound. |
| Deferred capacity admission | IMPLEMENTED; FOCUSED TEST PASS | Capacity-limited required work remains UNLOADED/deferred and is retried at scheduler progress and after consumer removal. Oversized estimates are FAILED explicitly. |
| Shutdown ownership | IMPLEMENTED; FOCUSED TEST PASS | Close drops resident/cache/completion ownership; an in-flight reservation remains until the noninterruptible worker exits, which releases it without update. Termination remains observable via `awaitTermination`. |
| Snapshot input retention | IMPLEMENTED; EXISTING SNAPSHOT TESTS PASS | Constructor data is no longer a retained property. Published elevation arrays remain copied and immutable. No retained-heap measurement. |
| Materialization profile semantics | NOT ADDRESSED | Profiles remain request identity labels; current generator still has one configured sampling spacing. |
| Real pre-refactor characterization | VERIFIED, ONE CASE | Seed 24301, generated provider context, selected region 0,0, status PASS; exact fingerprint before/after one extraction. Corpus does not cover G01–G10/H01–H24. |
| RegionalTerrainGenerator decomposition | PARTIAL | Elevation sampling extracted to `RegionalElevationFieldBuilder`; the 2,600-line generator and its large `generate` orchestration remain. |
| Global/regional hydrology hotspot decomposition | NOT IMPLEMENTED | Mathematical code unchanged; requires characterization and separately scoped extractions. |
| Architecture auto-discovery and negative fixtures | NOT RUN | Existing gates were not expanded to geography/hydrology stages. |
| Scoped Detekt and complexity metrics | VERIFIED WITH RESIDUAL DEBT | `detektMain` 132 findings; full configured Detekt 277. Current complexity metrics are recorded in `static-analysis.md`; no thresholds/suppressions changed. |
| Performance and allocation comparison | NOT RUN | No before/after timing, allocation profiler, retained heap, or RSS claims. |
| Core, rendering, desktop, Android checks | VERIFIED WITH REPOSITORY GATE FAILURE | Core 190/190, rendering 29/29, desktop 30/30 and Android compile pass; `check` fails in Detekt before downstream test tasks. |
| Physical qualification semantics | PRESERVED BY SCOPE | No hydrology/qualification algorithm or limit changed. One seed 24301 region retains PASS and field digest. No broader qualification campaign. |
| External compact archive | CREATED AND VALIDATED; PARTIAL SCOPE | `/Users/redcollar/Desktop/rpg_dev/rpg-architecture-phase3b4a4-compact.zip`; 50 payload files, 172,409 bytes, checksum/ZIP/source-revision validation passed. Five requested Markdown exports were written. Bundle preserves the partial verdict and does not provide missing G01–G10/H01–H24 cases or a new geography/hydrology negative fixture. |

Verdict: `PHASE_3B4A4_COMPUTATIONAL_ARCHITECTURE_PARTIALLY_ACCEPTED`.
