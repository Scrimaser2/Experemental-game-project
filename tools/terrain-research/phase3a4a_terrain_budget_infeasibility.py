#!/usr/bin/env python3
"""Check whether partial lake parents have any dry subcell candidate within budget."""

import argparse
import csv
from collections import defaultdict
from pathlib import Path


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--reconciliation-csv", type=Path, required=True)
    parser.add_argument("--output-csv", type=Path, required=True)
    parser.add_argument("--seed", type=int, required=True)
    parser.add_argument("--transfer-id", required=True)
    parser.add_argument("--region", required=True, help="Owned region in x,y form")
    parser.add_argument("--lake-id", required=True)
    parser.add_argument("--region-width", type=int, default=64)
    parser.add_argument("--refinement", type=int, default=4)
    parser.add_argument("--terrain-budget-m", type=float, default=100.0)
    parser.add_argument("--dry-clearance-m", type=float, default=0.01)
    args = parser.parse_args()

    if args.region_width <= 0 or args.refinement <= 0:
        parser.error("region width and refinement must be positive")
    groups: dict[int, list[dict[str, str]]] = defaultdict(list)
    fine_width = args.region_width * args.refinement

    with args.reconciliation_csv.open(newline="") as source:
        for row in csv.DictReader(source):
            if (int(row["seed"]) != args.seed or row["transfer_id"] != args.transfer_id or
                    row["region"] != args.region or row["lake_id"] != args.lake_id):
                continue
            subcell = int(row["subcell_id"])
            parent = ((subcell // fine_width) // args.refinement) * args.region_width + (
                (subcell % fine_width) // args.refinement
            )
            groups[parent].append(row)

    if not groups:
        raise SystemExit("No matching reconciliation rows found")

    fields = [
        "seed", "transfer_id", "region", "lake_id", "parent_l1_cell",
        "fine_subcells", "currently_wet_subcells", "required_dry_subcells",
        "authoritative_water_surface_m", "minimum_conditioned_terrain_m",
        "maximum_conditioned_terrain_m", "minimum_required_dry_raise_m",
        "maximum_available_raise_m", "feasible_dry_candidates", "result",
    ]
    args.output_csv.parent.mkdir(parents=True, exist_ok=True)
    with args.output_csv.open("w", newline="") as target:
        writer = csv.DictWriter(target, fieldnames=fields)
        writer.writeheader()
        for parent, rows in sorted(groups.items()):
            surface = float(rows[0]["water_surface_m"])
            wet_count = sum(row["is_wet_subcell"].lower() == "true" for row in rows)
            dry_count = len(rows) - wet_count
            if wet_count == 0 or dry_count == 0:
                continue
            candidate_requirements = []
            for row in rows:
                conditioned = float(row["conditioned_hydrology_elevation_m"])
                hydrology_delta = abs(float(row["hydrological_correction_m"]))
                required_raise = max(0.0, surface + args.dry_clearance_m - conditioned)
                available_raise = max(0.0, args.terrain_budget_m - hydrology_delta)
                candidate_requirements.append((required_raise, available_raise))

            feasible_count = sum(required <= available + 1e-9
                                 for required, available in candidate_requirements)
            minimum_required = min(required for required, _ in candidate_requirements)
            maximum_available = max(available for _, available in candidate_requirements)
            if dry_count == 0:
                result = "NO_DRY_CELL_REQUIRED"
            elif feasible_count < dry_count:
                result = "UNRESOLVABLE_WITHIN_100M_BUDGET" if args.terrain_budget_m == 100.0 else "UNRESOLVABLE_WITHIN_BUDGET"
            else:
                result = "CANDIDATE_FEASIBLE"

            writer.writerow({
                "seed": args.seed,
                "transfer_id": args.transfer_id,
                "region": args.region,
                "lake_id": args.lake_id,
                "parent_l1_cell": parent,
                "fine_subcells": len(rows),
                "currently_wet_subcells": wet_count,
                "required_dry_subcells": dry_count,
                "authoritative_water_surface_m": surface,
                "minimum_conditioned_terrain_m": min(float(r["conditioned_hydrology_elevation_m"]) for r in rows),
                "maximum_conditioned_terrain_m": max(float(r["conditioned_hydrology_elevation_m"]) for r in rows),
                "minimum_required_dry_raise_m": minimum_required,
                "maximum_available_raise_m": maximum_available,
                "feasible_dry_candidates": feasible_count,
                "result": result,
            })


if __name__ == "__main__":
    main()
