#!/usr/bin/env python3
"""Audit runtime-loaded class and common-harness identities against run artifacts."""

from __future__ import annotations

import csv
import argparse
import hashlib
import json
from pathlib import Path
from urllib.parse import unquote, urlparse


CLASS_FILES = {
    "regional_generator_class_sha256": Path(
        "core/build/classes/kotlin/main/com/dungeonMaster/geography/RegionalTerrainGenerator.class"
    ),
    "routing_workspace_class_sha256": Path(
        "core/build/classes/kotlin/main/com/dungeonMaster/geography/regionalstage/RegionalRoutingWorkspace.class"
    ),
}


def sha256(path: Path) -> str:
    return hashlib.sha256(path.read_bytes()).hexdigest()


def read_properties(path: Path) -> dict[str, str]:
    values = {}
    for line in path.read_text().splitlines():
        if "=" in line:
            key, value = line.split("=", 1)
            values[key] = value
    return values


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--work-root", type=Path, required=True,
                        help="Prepared isolated worktree root used for this benchmark campaign")
    args = parser.parse_args()
    report_dir = Path(__file__).resolve().parents[1]
    perf_dir = report_dir / "performance"
    state = json.loads((args.work_root / "prepared.json").read_text())
    rows = []
    for run_dir in sorted(perf_dir.iterdir()):
        manifest_path = run_dir / "run-manifest.json"
        properties_path = run_dir / "runtime-environment.properties"
        if not manifest_path.is_file() or not properties_path.is_file():
            continue
        manifest = json.loads(manifest_path.read_text())
        properties = read_properties(properties_path)
        location = urlparse(properties.get("benchmark_class_location", ""))
        if location.scheme != "file":
            raise RuntimeError(f"non-file benchmark class location in {run_dir.name}: {location.geturl()}")
        runtime_worktree = Path(unquote(location.path)).parents[4]
        worktree = Path(state["worktrees"][manifest["revision_role"]])
        matches = []
        for key, relative in CLASS_FILES.items():
            compiled = worktree / relative
            expected = sha256(compiled) if compiled.is_file() else "NOT_PRESENT"
            observed = properties.get(key, "MISSING")
            matches.append(observed == expected)
        harness_match = properties.get("harness_sha256") == manifest.get("harness_sha256")
        revision_match = properties.get("benchmark_revision") == manifest.get("revision")
        rows.append([
            run_dir.name, manifest.get("revision_role", ""), manifest.get("revision", ""),
            manifest.get("status", ""), str(worktree), str(runtime_worktree),
            str(runtime_worktree.exists()).lower(),
            properties.get("regional_generator_class_sha256", ""),
            str(matches[0]).lower(),
            properties.get("routing_workspace_class_sha256", ""),
            str(matches[1]).lower(), properties.get("harness_sha256", ""),
            str(harness_match).lower(), str(revision_match).lower(),
        ])

    output = perf_dir / "runtime-class-identity.csv"
    with output.open("w", newline="") as handle:
        writer = csv.writer(handle)
        writer.writerow([
            "run_id", "revision_role", "revision", "status", "worktree",
            "runtime_worktree", "runtime_worktree_still_exists",
            "regional_generator_class_sha256", "generator_hash_matches_revision_build",
            "routing_workspace_class_sha256", "workspace_hash_matches_worktree",
            "harness_sha256", "harness_hash_matches_manifest", "revision_matches_manifest",
        ])
        writer.writerows(rows)
    failures = [row for row in rows if row[8] != "true" or row[10] != "true" or row[12] != "true" or row[13] != "true"]
    print(f"Audited {len(rows)} benchmark run identities; failures={len(failures)}; evidence={output}")
    if failures:
        raise SystemExit(1)


if __name__ == "__main__":
    main()
