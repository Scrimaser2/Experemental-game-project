#!/usr/bin/env python3
"""Check whether partial lake parents have any dry subcell candidate within budget."""

import argparse
import csv
from pathlib import Path


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--reconciliation-csv", type=Path, required=True)
    parser.add_argument("--output-csv", type=Path, required=True)
    parser.add_argument("--seed", type=int)
    parser.add_argument("--transfer-id")
    parser.add_argument("--region", help="Owned region in x,y form")
    parser.add_argument("--lake-id")
    parser.add_argument("--region-width", type=int, default=64)
    parser.add_argument("--refinement", type=int, default=4)
    parser.add_argument("--terrain-budget-m", type=float, default=100.0)
    parser.add_argument("--dry-clearance-m", type=float, default=0.01)
    parser.add_argument("--collapse-identical-transfer-contexts", action="store_true",
                        help="In full-corpus mode, collapse byte-identical parent measurements across transfer roots")
    args = parser.parse_args()

    if args.region_width <= 0 or args.refinement <= 0:
        parser.error("region width and refinement must be positive")
    filters = (args.seed, args.transfer_id, args.region, args.lake_id)
    if any(value is not None for value in filters) and not all(value is not None for value in filters):
        parser.error("--seed, --transfer-id, --region, and --lake-id must be provided together")
    selected_context = all(value is not None for value in filters)
    if args.collapse_identical_transfer_contexts and selected_context:
        parser.error("--collapse-identical-transfer-contexts requires full-corpus mode")
    # Each value stores count, wet count, surface, terrain min/max, minimum dry raise,
    # maximum available raise, and the number of candidates that fit the shared budget.
    groups: dict[tuple[int, str, str, str, int], list[float]] = {}
    fine_width = args.region_width * args.refinement

    with args.reconciliation_csv.open(newline="") as source:
        for row in csv.DictReader(source):
            seed = int(row["seed"])
            if selected_context and (seed != args.seed or row["transfer_id"] != args.transfer_id or
                                     row["region"] != args.region or row["lake_id"] != args.lake_id):
                continue
            subcell = int(row["subcell_id"])
            parent = ((subcell // fine_width) // args.refinement) * args.region_width + (
                (subcell % fine_width) // args.refinement
            )
            key = (seed, row["transfer_id"], row["region"], row["lake_id"], parent)
            surface = float(row["water_surface_m"])
            conditioned = float(row["conditioned_hydrology_elevation_m"])
            hydrology_delta = abs(float(row["hydrological_correction_m"]))
            required_raise = max(0.0, surface + args.dry_clearance_m - conditioned)
            available_raise = max(0.0, args.terrain_budget_m - hydrology_delta)
            stats = groups.get(key)
            if stats is None:
                stats = [0, 0, surface, conditioned, conditioned, required_raise,
                         available_raise, 0]
                groups[key] = stats
            stats[0] += 1
            stats[1] += row["is_wet_subcell"].lower() == "true"
            stats[3] = min(stats[3], conditioned)
            stats[4] = max(stats[4], conditioned)
            stats[5] = min(stats[5], required_raise)
            stats[6] = max(stats[6], available_raise)
            stats[7] += required_raise <= available_raise + 1e-9

    if not groups:
        raise SystemExit("No matching reconciliation rows found")

    fields = [
        "seed", "transfer_ids" if args.collapse_identical_transfer_contexts else "transfer_id",
        "region", "lake_id", "parent_l1_cell",
        "fine_subcells", "currently_wet_subcells", "required_dry_subcells",
        "authoritative_water_surface_m", "minimum_conditioned_terrain_m",
        "maximum_conditioned_terrain_m", "minimum_required_dry_raise_m",
        "maximum_available_raise_m", "feasible_dry_candidates", "result",
    ]
    output_groups = []
    if args.collapse_identical_transfer_contexts:
        collapsed: dict[tuple[int, str, str, int], tuple[list[float], list[str]]] = {}
        for (seed, transfer_id, region, lake_id, parent), stats in groups.items():
            key = (seed, region, lake_id, parent)
            previous = collapsed.get(key)
            if previous is None:
                collapsed[key] = (stats, [transfer_id])
            else:
                previous_stats, transfer_ids = previous
                if previous_stats != stats:
                    raise SystemExit(f"Cannot collapse different transfer measurements for {key}")
                transfer_ids.append(transfer_id)
        output_groups = [
            (seed, "|".join(sorted(transfer_ids)), region, lake_id, parent, stats)
            for (seed, region, lake_id, parent), (stats, transfer_ids) in collapsed.items()
        ]
    else:
        output_groups = [(*key, stats) for key, stats in groups.items()]
    args.output_csv.parent.mkdir(parents=True, exist_ok=True)
    with args.output_csv.open("w", newline="") as target:
        writer = csv.DictWriter(target, fieldnames=fields)
        writer.writeheader()
        for seed, transfer_ids, region, lake_id, parent, stats in sorted(output_groups):
            fine_subcells, wet_count = int(stats[0]), int(stats[1])
            dry_count = fine_subcells - wet_count
            if wet_count == 0 or dry_count == 0:
                continue
            feasible_count = int(stats[7])
            if feasible_count < dry_count:
                result = "UNRESOLVABLE_WITHIN_100M_BUDGET" if args.terrain_budget_m == 100.0 else "UNRESOLVABLE_WITHIN_BUDGET"
            else:
                result = "CANDIDATE_FEASIBLE"

            writer.writerow({
                "seed": seed,
                "transfer_ids" if args.collapse_identical_transfer_contexts else "transfer_id": transfer_ids,
                "region": region,
                "lake_id": lake_id,
                "parent_l1_cell": parent,
                "fine_subcells": fine_subcells,
                "currently_wet_subcells": wet_count,
                "required_dry_subcells": dry_count,
                "authoritative_water_surface_m": stats[2],
                "minimum_conditioned_terrain_m": stats[3],
                "maximum_conditioned_terrain_m": stats[4],
                "minimum_required_dry_raise_m": stats[5],
                "maximum_available_raise_m": stats[6],
                "feasible_dry_candidates": feasible_count,
                "result": result,
            })


if __name__ == "__main__":
    main()
