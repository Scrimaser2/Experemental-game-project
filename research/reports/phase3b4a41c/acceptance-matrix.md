# Phase acceptance matrix

The verdict is **`PHASE_3B4A41C_REGIONAL_LAKE_ORCHESTRATION_PARTIALLY_ACCEPTED`**. `PASS` means the listed bounded check ran and passed; `PARTIAL` means related evidence exists but does not close the stated category; `NOT_RUN` means no direct executed check supports it.

## Lake orchestration categories

| ID | Category | Result | Executed evidence and limit |
|---|---|---|---|
| LK01 | Lake-free fast path | PASS | Orchestration test asserts an empty fine grid; lake-free benchmark fixture also completed. |
| LK02 | Fractional footprint preparation | PARTIAL | Existing fractional footprint kernel contracts and integrated real-lake checks; no complete stage-level area-bound matrix. |
| LK03 | Surface and shoreline grid preparation | PARTIAL | Lake-bearing integrated case and matching aggregate hashes; surface/grid outputs are not each asserted at the stage boundary. |
| LK04 | Lake terminal mapping | PASS | Direct identity mapping test. |
| LK05 | Distinct-lake coarse-cell collision | PASS | Direct pre-mutation collision test. |
| LK06 | External spillway import | PASS | Direct coupled import/terminal/attribution assertions. |
| LK07 | Foreign ownership rejection and local skip | PASS | Direct exception and local-terminal skip assertions. |
| LK08 | First/final cascade crossing indexes | PASS | Direct canonical index assertions. |
| LK09 | Duplicate cascade claim | PASS | Direct duplicate physical transfer claim rejection. |
| LK10 | Cascade boundary volume attribution | PASS | Direct canonical port identity and physical-volume allowance check. |
| LK11 | Lake routing destination | PASS | Direct first-crossing destination and anchor mutation assertions. |
| LK12 | Valid measured internal overflow | PASS | Controlled feedback fixture imports balanced overflow and returns drainage containing it. |
| LK13 | Invalid, nonfinite, or negative overflow | NOT_RUN | Those distinct numeric failure inputs were not directly exercised. |
| LK14 | Overflow balance mismatch | PASS | Controlled mismatch asserts no imported volume and preserves the earlier terminal observation. |
| LK15 | Incompatible spillway source ownership | NOT_RUN | The incompatibility branch lacks a direct executed test. |
| LK16 | Conditional extra drainage resolution | PASS | Result accumulation contains the added import; no invocation-count seam was added. |
| LK17 | Multi-lake partial mutation/conflict | NOT_RUN | Cross-lake ordering and partial-mutation sequence lacks a direct test. |
| LK18 | Cascade-aware physical port measurement | PASS | Direct flow evidence test asserts port attribution without terminal double count. |
| LK19 | Lake accounting without duplication | PASS | Direct water-balance assertions exclude duplicated import and lake terminal flow. |
| LK20 | Wet-subcell shoreline construction | PASS | Synthetic orchestration asserts selected coverage/area and integrated real-lake tests exercise production geometry. |
| LK21 | Fractional geometry area contract | PARTIAL | Fractional kernel tests and one synthetic area equality; full independent geometric discrepancy boundary is not closed. |
| LK22 | Wet-bed correction within budget | PASS | Direct audit checks 50 m hydrology plus 40.01 m bed correction remains under a 100 m budget. |
| LK23 | Wet-bed correction over budget | PASS | Direct orchestration assertion reports an over-budget wet audit. |
| LK24 | Dry reconciliation and skip | PASS | Direct test checks dry correction and the historical no-op branch. |
| LK25 | Shared hydrology/bathymetry budget | PASS | Direct wet audit and existing kernel contracts verify the shared displacement accounting. |
| LK26 | Independent terrain-threshold flood | PASS | Direct construction and post-audit results retain separate flood measurements. |
| LK27 | Graph edge and canonical identity | PARTIAL | Existing graph assembly/identity tests plus bounded integration; all newly assembled graph fields are not directly enumerated. |
| LK28 | Graph validation failure | PASS | Existing lake contract tests exercise invalid graph conditions. |
| LK29 | Ordered first-failure shoreline diagnostics | PASS | Direct synthetic missing-shoreline first diagnostic assertion and existing integration diagnostics. |
| LK30 | Adjacent-region/partial-edge lake geometry | PARTIAL | Adjacent logical footprint contracts exist; lake orchestration over a partial world-edge lake was not run. |
| LK31 | Request order and cache mode | PASS (bounded) | Fresh-provider forward/reverse/shuffled tests and bounded uncached/shared field-hash comparison; not the full corpus. |
| LK32 | Published result stability | PASS (bounded) | Request-order test re-fingerprints retained snapshots after later requests for its fixtures. |

## General regional corpus

| Scenario | Current-phase result | Limit |
|---|---|---|
| RG01-PIN, seed 24301 region (0,0) | Existing pinned digest test passed | Candidate regression; not a new complete numerical inventory. |
| RG01, seed 24301 region (10,19) | Bounded baseline/candidate field hashes match; status `PASS` | One sample per mode; no full benchmark gate. |
| RG02, seed 285101 cross-region transit | Not run in baseline/candidate A/B | Existing historical evidence is not treated as this phase's differential run. |
| RG03, seed 285101 adaptive routing | Not run in baseline/candidate A/B | Historical repeatability/performance debt remains. |
| RG04, seed 24301 region (9,14) | Bounded baseline/candidate field hashes match; status `PASS` | One lake-bearing fixture, not every lake branch. |
| RG05, seed 229668 region (13,18) | Both revisions return `UNSATISFIED_CONSTRAINTS`; hashes match | Expected restricted outcome, not qualification. |
| RG06, seed 24301 region (21,0) | Existing partial-edge regression and order tests passed | No new phase A/B raw-field comparison. |
| RG07, seed 285101 adjacent transit fixture | Existing request-order/canonical crossing test passed | No new phase A/B raw-field comparison. |

The baseline/candidate field hash result is a bounded deterministic characterization. It does not replace the missing general corpus or the direct LK cases marked partial/not run.
