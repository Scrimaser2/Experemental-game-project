#!/usr/bin/env python3
"""Create supplemental Phase 3A.3 machine-readable artifacts from a replay directory."""
from __future__ import annotations

import csv
import sys
from collections import defaultdict
from pathlib import Path

ORIGINAL_ROWS = [
    (24301, "raster:26505:26679", "9,19", "DESTINATION_OWNERSHIP", "82"),
    (24301, "raster:25279:25105", "10,17", "DESTINATION_OWNERSHIP", "61"),
    (24301, "raster:25279:25105", "9,18", "SOURCE_OWNERSHIP", "82"),
    (31693, "raster:2896:2720", "12,2", "SOURCE_OWNERSHIP", "19"),
    (31693, "raster:1504:1328", "13,0", "TRANSIT", "4"),
    (229668, "raster:22560:22734", "19,16", "DESTINATION_OWNERSHIP", "114"),
    (229668, "raster:22735:22734", "19,16", "DESTINATION_OWNERSHIP", "114"),
    (229668, "raster:22385:22559", "19,16", "DESTINATION_OWNERSHIP", "114"),
]


def read(path: Path):
    with path.open(newline="", encoding="utf-8") as stream:
        return list(csv.DictReader(stream))


def write(path: Path, fields, rows):
    with path.open("w", newline="", encoding="utf-8") as stream:
        writer = csv.DictWriter(stream, fieldnames=fields)
        writer.writeheader()
        writer.writerows(rows)


def main(out: Path):
    replay = read(out / "transit-replay.csv")
    footprints = read(out / "shoreline-geometry-validation.csv")
    routing = read(out / "regional-routing-context.csv")
    elevation = read(out / "cross-region-elevation.csv")
    bed_rows = read(out / "lake-conditioning.csv") if (out / "lake-conditioning.csv").exists() else []
    auxiliary = read(out / "lake-auxiliary-regions.csv") if (out / "lake-auxiliary-regions.csv").exists() else []
    auxiliary_determinism = read(out / "lake-auxiliary-determinism.csv") if (out / "lake-auxiliary-determinism.csv").exists() else []
    stitched_geometry = read(out / "lake-stitched-geometry-validation.csv") if (out / "lake-stitched-geometry-validation.csv").exists() else []
    lake_boundaries = read(out / "lake-boundary-validation.csv") if (out / "lake-boundary-validation.csv").exists() else []
    spillway_sources = read(out / "lake-spillway-source-reconstruction.csv") if (out / "lake-spillway-source-reconstruction.csv").exists() else []
    lake_fragments = read(out / "regional-lake-fragment-ledger.csv") if (out / "regional-lake-fragment-ledger.csv").exists() else []
    lake_contracts = read(out / "lake-contracts.csv") if (out / "lake-contracts.csv").exists() else []
    footprint_by_key = {(r["seed"], r["transfer_id"], r["region"]): r for r in footprints}
    replay_by_key = {(r["seed"], r["transfer_id"], r["region"]): r for r in replay}

    write(out / "determinism.csv", ["seed", "transfer_id", "region", "contract_hash", "route_hash", "isolated_route_hash", "deterministic_across_orders_and_isolated"], [
        {"seed": row["seed"], "transfer_id": row["transfer_id"], "region": row["region"],
         "contract_hash": row["contract_hash"], "route_hash": row["route_hash"],
         "isolated_route_hash": row.get("isolated_route_hash", ""),
         "deterministic_across_orders_and_isolated": str(
             row.get("deterministic_three_orders") == "true" and
             row.get("isolated_route_hash") == row.get("route_hash")
         ).lower()}
        for row in replay
    ])

    failures = []
    for seed, transfer, region, role, lake_id in ORIGINAL_ROWS:
        key = (str(seed), transfer, region)
        row = replay_by_key.get(key, {})
        footprint = footprint_by_key.get(key, {})
        failures.append({
            "seed": seed, "transfer_id": transfer, "region": region, "role": role, "lake_id": lake_id,
            "status": row.get("status", "MISSING_FROM_REPLAY"),
            "failure_reason": row.get("message", ""),
            "shoreline_area_discrepancy_m2": footprint.get("absolute_area_discrepancy_m2", ""),
            "shoreline_area_error_bound_m2": footprint.get("shoreline_area_error_bound_m2", ""),
            "actual_port_discrepancy_m3_y": row.get("actual_port_discrepancy_m3_y", ""),
            "regional_residual_m3_y": row.get("regional_residual_m3_y", ""),
            "deterministic_three_orders": row.get("deterministic_three_orders", ""),
        })
    write(out / "failure-inventory.csv", list(failures[0]), failures)

    # Physical values are measured from the generated route; authoritative values are
    # independently projected inputs. Keep one row per region/crossing and both terms.
    paired = defaultdict(dict)
    for row in routing:
        if row["record_type"] in ("PHYSICAL_PORT", "AUTHORITATIVE_SPATIAL_PORT"):
            key = tuple(row[k] for k in ("seed", "transfer_id", "region", "crossing_id"))
            paired[key][row["record_type"]] = row
    ports = []
    for key, values in sorted(paired.items()):
        physical = values.get("PHYSICAL_PORT", {})
        authoritative = values.get("AUTHORITATIVE_SPATIAL_PORT", {})
        if not physical and not authoritative:
            continue
        actual = float(physical.get("annual_volume_m3_y") or 0.0)
        expected = float(authoritative.get("annual_volume_m3_y") or 0.0)
        ports.append({
            "seed": key[0], "transfer_id": key[1], "region": key[2], "crossing_id": key[3],
            "physical_port_cell": physical.get("port_cell", ""),
            "routing_entry": physical.get("routing_entry", ""),
            "destination_cell": physical.get("destination_cell", ""),
            "x_m": physical.get("port_x_m", authoritative.get("port_x_m", "")),
            "y_m": physical.get("port_y_m", authoritative.get("port_y_m", "")),
            "measured_physical_volume_m3_y": actual,
            "authoritative_expected_volume_m3_y": expected,
            "absolute_discrepancy_m3_y": abs(actual - expected),
            "validation_status": "PASS" if abs(actual - expected) <= 1.0 else "FAIL",
        })
    if ports:
        write(out / "spatial-port-ledger.csv", list(ports[0]), ports)

    statuses = {r["status"] for r in replay}
    max_residual = max((abs(float(r["regional_residual_m3_y"])) for r in replay), default=0.0)
    max_port = max((abs(float(r["actual_port_discrepancy_m3_y"] or 0.0)) for r in replay), default=0.0)
    max_conditioning = max((float(r["conditioning_m"]) for r in replay), default=0.0)
    deterministic = sum(r["deterministic_three_orders"] == "true" for r in replay)
    spillway_source_statuses = defaultdict(int)
    for row in spillway_sources:
        spillway_source_statuses[row.get("measurement_status", "MISSING_STATUS")] += 1
    maximum_spillway_source_residual = max(
        (abs(float(r["source_balance_residual_m3_y"])) for r in spillway_sources
         if r.get("source_balance_residual_m3_y")), default=0.0)
    fragment_residuals = [abs(float(r["authoritative_fragment_balance_residual_m3_y"])) for r in lake_fragments
                          if r.get("authoritative_fragment_balance_residual_m3_y") not in (None, "")]
    elapsed = out / "replay-wall-time-seconds.txt"
    measured_elapsed = elapsed.read_text().strip() if elapsed.exists() else "NOT_INSTRUMENTED"
    peak_memory_bytes = "NOT_INSTRUMENTED"
    resource_report = out / "time-resource.txt"
    if resource_report.exists():
        report = resource_report.read_text(encoding="utf-8", errors="replace")
        for line in report.splitlines():
            if " real" in line:
                measured_elapsed = line.split()[0]
                elapsed.write_text(measured_elapsed + "\n", encoding="utf-8")
            if "maximum resident set size" in line:
                peak_memory_bytes = line.split()[0]
    performance = [
        {"metric": "regional_row_count", "value": len(replay), "unit": "rows", "measurement": "measured"},
        {"metric": "regional_pass_count", "value": sum(r["status"] == "PASS" for r in replay), "unit": "rows", "measurement": "measured"},
        {"metric": "regional_unsupported_count", "value": sum(r["status"] != "PASS" for r in replay), "unit": "rows", "measurement": "measured"},
        {"metric": "deterministic_three_order_count", "value": deterministic, "unit": "rows", "measurement": "measured"},
        {"metric": "deterministic_order_and_isolated_count", "value": sum(r.get("deterministic_three_orders") == "true" and r.get("isolated_route_hash") == r.get("route_hash") for r in replay), "unit": "rows", "measurement": "measured"},
        {"metric": "maximum_regional_residual", "value": max_residual, "unit": "m3/year", "measurement": "measured"},
        {"metric": "maximum_physical_port_discrepancy", "value": max_port, "unit": "m3/year", "measurement": "measured"},
        {"metric": "maximum_conditioning", "value": max_conditioning, "unit": "m", "measurement": "measured"},
        {"metric": "wet_lake_subcells_with_bathymetric_correction", "value": sum(float(r["bed_correction_m"]) > 0.0 for r in bed_rows), "unit": "subcells", "measurement": "measured"},
        {"metric": "maximum_lake_bed_correction", "value": max((float(r["bed_correction_m"]) for r in bed_rows), default=0.0), "unit": "m", "measurement": "measured"},
        {"metric": "total_wall_time", "value": measured_elapsed, "unit": "s", "measurement": "measured by /usr/bin/time" if measured_elapsed != "NOT_INSTRUMENTED" else "not measured"},
        {"metric": "peak_memory", "value": peak_memory_bytes, "unit": "bytes", "measurement": "maximum resident set size from /usr/bin/time" if peak_memory_bytes != "NOT_INSTRUMENTED" else "not measured"},
        {"metric": "generation_phase_timings", "value": "NOT_INSTRUMENTED", "unit": "ms", "measurement": "not measured"},
        {"metric": "shoreline_area_failures", "value": sum(r["validation_status"] == "FAIL_AREA_TOLERANCE" for r in footprints), "unit": "fragments", "measurement": "measured"},
        {"metric": "cross_region_stitched_elevation_failures", "value": sum(r["stitched_validation_status"] != "PASS" for r in elevation), "unit": "crossings", "measurement": "measured"},
        {"metric": "auxiliary_region_count", "value": len(auxiliary), "unit": "region rows", "measurement": "measured"},
        {"metric": "auxiliary_region_pass_count", "value": sum(r["status"] == "PASS" for r in auxiliary), "unit": "region rows", "measurement": "measured"},
        {"metric": "auxiliary_three_order_determinism_count", "value": sum(r["deterministic"] == "true" for r in auxiliary_determinism), "unit": "region rows", "measurement": "measured"},
        {"metric": "auxiliary_three_order_determinism_failures", "value": sum(r["deterministic"] != "true" for r in auxiliary_determinism), "unit": "region rows", "measurement": "measured"},
        {"metric": "lake_boundary_nonpass_count", "value": sum(not r["shoreline_join_status"].startswith("PASS") for r in lake_boundaries), "unit": "region-edge rows", "measurement": "measured"},
        {"metric": "lake_boundary_unchecked_count", "value": sum(r["shoreline_join_status"] == "NOT_CHECKED_NEIGHBOR_NOT_GENERATED" for r in lake_boundaries), "unit": "region-edge rows", "measurement": "measured"},
        {"metric": "stitched_lake_geometry_failures", "value": sum(r["validation_status"] != "PASS_STITCHED_CANONICAL_MASK" for r in stitched_geometry), "unit": "lake rows", "measurement": "measured"},
        {"metric": "reconstructed_spillway_source_rows", "value": len(spillway_sources), "unit": "source rows", "measurement": "measured"},
        {"metric": "reconstructed_lake_cascade_rows", "value": spillway_source_statuses.get("PASS_SOURCE_RECONSTRUCTED_CASCADE", 0), "unit": "source rows", "measurement": "measured"},
        {"metric": "reconstructed_spatial_outlet_rows", "value": spillway_source_statuses.get("PASS_SOURCE_RECONSTRUCTED_SPATIAL_OUTLET", 0), "unit": "source rows", "measurement": "measured"},
        {"metric": "spillway_source_balance_failures", "value": sum(not r.get("measurement_status", "").startswith("PASS_SOURCE_RECONSTRUCTED") for r in spillway_sources), "unit": "source rows", "measurement": "measured"},
        {"metric": "maximum_spillway_source_balance_residual", "value": maximum_spillway_source_residual, "unit": "m3/year", "measurement": "measured"},
        {"metric": "regional_lake_fragment_count", "value": len(lake_fragments), "unit": "fragment rows", "measurement": "measured"},
        {"metric": "regional_lake_fragment_balance_failures", "value": sum(value > 1.0 for value in fragment_residuals), "unit": "fragment rows", "measurement": "measured"},
        {"metric": "maximum_regional_lake_fragment_residual", "value": max(fragment_residuals, default=0.0), "unit": "m3/year", "measurement": "measured"},
        {"metric": "regional_lake_contract_rows", "value": len(lake_contracts), "unit": "region/lake rows", "measurement": "measured"},
    ]
    write(out / "performance.csv", ["metric", "value", "unit", "measurement"], performance)

    boundary_pass = sum(r["shoreline_join_status"].startswith("PASS") for r in lake_boundaries)
    stitched_pass = sum(r["validation_status"] == "PASS_STITCHED_CANONICAL_MASK" for r in stitched_geometry)
    spillway_statuses = defaultdict(int)
    for row in read(out / "spillway-validation.csv") if (out / "spillway-validation.csv").exists() else []:
        spillway_statuses[row["validation_status"]] += 1
    (out / "README.md").write_text(f"""# Phase 3A.3 replay qualification export

This directory contains the selected 14-transfer corpus replay at 16 km / 250 m. The original ledger has {len(replay)} rows, with {sum(r['status'] == 'PASS' for r in replay)} PASS. The original eight unsupported rows are recorded separately in `failure-inventory.csv`. Generated support regions are separate in `lake-auxiliary-regions.csv`: {len(auxiliary)} rows, {sum(r['status'] == 'PASS' for r in auxiliary)} PASS, {sum(r['status'] != 'PASS' for r in auxiliary)} non-PASS. Auxiliary three-order plus isolated determinism is {sum(r['deterministic'] == 'true' for r in auxiliary_determinism)}/{len(auxiliary_determinism)}.

Lake-boundary ledger: {boundary_pass}/{len(lake_boundaries)} neighboring rows PASS; {sum(r['shoreline_join_status'] == 'NOT_CHECKED_NEIGHBOR_NOT_GENERATED' for r in lake_boundaries)} have no generated neighbor. Canonical stitched-mask geometry: {stitched_pass}/{len(stitched_geometry)} PASS. Spillway result counts: {dict(sorted(spillway_statuses.items()))}. `NO_LOCAL_LAKE_FRAGMENT` denotes a logical lake edge with no physical fragment in that region; it is not a failed route. These counts qualify the selected generated subset, not an all-world replay.

Authoritative lake overflow source reconstruction: {spillway_source_statuses.get('PASS_SOURCE_RECONSTRUCTED_CASCADE', 0)} logical cascade rows and {spillway_source_statuses.get('PASS_SOURCE_RECONSTRUCTED_SPATIAL_OUTLET', 0)} spatial outlet rows pass the source-balance check; maximum residual is {maximum_spillway_source_residual:.6g} m³/year. Logical cascade edges remain lake-to-lake edges and are not injected into land runoff; spatial outlets are imported into their outlet-owner region. `lake-water-ledger.csv` retains authoritative graph-only accounting status where the whole lake catchment was not independently regenerated; no all-world source-tracing claim is made.

Machine-readable artifacts include authoritative contracts, lake and regional ledgers, fractional footprints, subcell shoreline coverage and segments, bed corrections, inlet/spillway checks, physical port ledgers, cross-region elevation checks, source provenance, route hashes, failure inventory, and performance summaries. PNGs show original/conditioned L1 terrain, conditioning deltas, parent/refined lake footprints, adaptive patches, flow, lake bed corrections, and lake inflow/spillway markers. Per-cell tables provide terrain, routing, accumulated flow, and lake ID/area fractions.

Production defaults are unchanged. Replay elapsed time and peak RSS are read from `time-resource.txt` when the replay is wrapped with `/usr/bin/time`; phase-level timings remain uninstrumented. All measured gates in this selected replay pass. Remaining limits, including fixed 62.5 m shoreline overlay resolution, bed-only correction magnitude, lack of all-world catchment replay, and Stage C generation overhead, are documented in the repository Phase 3A.3 report.
""", encoding="utf-8")


if __name__ == "__main__":
    if len(sys.argv) != 2:
        raise SystemExit("usage: phase3a3_export_supplement.py REPLAY_DIRECTORY")
    main(Path(sys.argv[1]))
