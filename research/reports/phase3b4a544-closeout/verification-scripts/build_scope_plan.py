#!/usr/bin/env python3
"""Build an immutable campaign-scope plan for the Replay qualification pair.

Expected case keys come from the SOURCE at a pinned revision (ReplayOptions.kt), never
from a run tree. The expected file inventory for the reference side is the retained
reference tree inventory; the candidate side is the same inventory plus the declared
v2 source-identity sidecar. The candidate tree is only ASSERted against that plan -
it is never used as the source of expectations.

Usage:
  build_scope_plan.py --mode full|gzip --repo ROOT --source-commit SHA
      --reference DIR --candidate DIR --out PLAN.json [--gzip-case KEY]
"""
import argparse
import hashlib
import json
import re
import subprocess
import sys
from pathlib import Path

SCHEMA = "campaign-scope-plan-v1"
TASK = "terrainHierarchyPhase3A2bReplay"
CASE_SOURCE_PATHS = [
    "core/src/research/kotlin/com/dungeonMaster/terrainresearch/ReplayOptions.kt",
    "core/src/research/kotlin/com/dungeonMaster/terrainresearch/TerrainHierarchyPhase3A2bReplay.kt",
]
CASE_TEMPLATE = {
    "pattern": r"^(?P<seed>\d+):raster:(?P<frm>\d+):(?P<to>\d+)$",
    "file_prefix": "seed-{seed}-raster-{frm}-{to}-",
}
PINS = {
    "reference": {
        "commit": "c948725a517ba3476d31c5811de8da7b3aa8bfa8",
        "tree": "61af670dbe05eb1a3f6f07927400cac017fbbc90",
        "source_manifest_sha256": "91f2178229f337aad4dc65aeaf7aefa6121dd25fc18abd6217b1f1d4303f8e04",
    },
    "candidate": {
        "commit": "c1dba860f053918bcc9868ce5473b16d41ec2417",
        "tree": "eca24db0214da0a3fce59d885a556d3b64693a60",
        "source_manifest_sha256": "a9d3857412e7a105be81bfb6a7be5c10f9df17d8d853efa6902aced973434974",
    },
}
SIDECAR = "replay-source-identity.json"


def sha256_bytes(data):
    return hashlib.sha256(data).hexdigest()


def sha256_file(path):
    return sha256_bytes(Path(path).read_bytes())


def source_cases(repo, commit):
    for path in CASE_SOURCE_PATHS:
        result = subprocess.run(["git", "-C", str(repo), "show", f"{commit}:{path}"],
                                capture_output=True, text=True)
        if result.returncode != 0:
            continue
        pairs = re.findall(r"(\d+)L to \"raster:(\d+):(\d+)\"", result.stdout)
        if pairs:
            return path, [f"{seed}:raster:{frm}:{to}" for seed, frm, to in pairs]
    raise SystemExit(f"no source-defined Replay cases found at {commit} in {CASE_SOURCE_PATHS}")


def inventory(root):
    root = Path(root)
    entries = {}
    for path in sorted(root.rglob("*")):
        rel = path.relative_to(root).as_posix()
        if path.is_symlink():
            raise SystemExit(f"symlink in artifact tree: {rel}")
        if path.is_file():
            data = path.read_bytes()
            entries[rel] = {"size": len(data), "sha256": sha256_bytes(data)}
    return entries


def plan_digest(plan):
    body = {key: value for key, value in plan.items() if key != "plan_sha256"}
    return sha256_bytes(json.dumps(body, sort_keys=True, separators=(",", ":"), ensure_ascii=False).encode())


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--mode", required=True, choices=["full", "gzip"])
    parser.add_argument("--repo", required=True)
    parser.add_argument("--source-commit", required=True, help="revision whose Replay source defines the default case list")
    parser.add_argument("--cross-check-commit", help="second revision whose default case list must be identical")
    parser.add_argument("--reference", required=True)
    parser.add_argument("--candidate", required=True)
    parser.add_argument("--gzip-case", default="24301:raster:27905:28079")
    parser.add_argument("--policy", default="tools/research/policies/terrain-hierarchy-phase3a2b-replay.json")
    parser.add_argument("--engine", default="tools/research/compare_artifacts.py")
    parser.add_argument("--out", required=True)
    args = parser.parse_args(argv)
    repo = Path(args.repo)
    case_source, all_cases = source_cases(repo, args.source_commit)
    if args.cross_check_commit:
        other_source, other_cases = source_cases(repo, args.cross_check_commit)
        if other_cases != all_cases:
            raise SystemExit(
                f"default case list differs between {args.source_commit} ({case_source}) "
                f"and {args.cross_check_commit} ({other_source})")
    cases = all_cases if args.mode == "full" else [args.gzip_case]
    if args.mode == "gzip" and args.gzip_case not in all_cases:
        raise SystemExit(f"gzip case {args.gzip_case} is not in the source-defined default case list")
    ref_files = inventory(args.reference)
    cand_files = inventory(args.candidate)
    expected_candidate = set(ref_files) | {SIDECAR}
    actual_candidate = set(cand_files)
    if actual_candidate != expected_candidate:
        raise SystemExit(
            "candidate inventory is neither the reference inventory nor that inventory plus "
            f"{SIDECAR}: only-in-candidate={sorted(actual_candidate - expected_candidate)[:5]} "
            f"only-in-reference={sorted(expected_candidate - actual_candidate)[:5]}")
    compiled = re.compile(CASE_TEMPLATE["pattern"])
    per_case = {key: [] for key in cases}
    for rel in sorted(ref_files):
        for key in cases:
            match = compiled.match(key)
            prefix = CASE_TEMPLATE["file_prefix"].format(**match.groupdict())
            if Path(rel).name.startswith(prefix):
                per_case[key].append(rel)
                break
    empty = [key for key, paths in per_case.items() if not paths]
    if empty:
        raise SystemExit(f"cases without any case-prefixed files: {empty}")
    plan = {
        "schema": SCHEMA,
        "plan_id": f"replay-{args.mode}-{len(cases)}cases",
        "task": TASK,
        "requested_mode": args.mode,
        "mode_case_counts": {"full": len(all_cases), "gzip": 1},
        "source": PINS,
        "comparator": {
            "policy_path": args.policy,
            "policy_sha256": sha256_file(repo / args.policy),
            "engine_path": args.engine,
            "engine_sha256": sha256_file(repo / args.engine),
        },
        "corpus": {
            "file_pattern": "**/transit-replay.csv",
            "key_columns": ["seed", "transfer_id"],
            "expected": [{"key": key} for key in cases],
            "duplicate_policy": "collapse",
            "case_key_template": CASE_TEMPLATE,
        },
        "files": {
            "reference": {"exact": sorted(ref_files), "per_case": per_case},
            "candidate": {
                "exact": sorted(expected_candidate),
                "per_case": per_case,
            },
        },
        "created_at": "2026-12-21T00:00:00Z",
        "source_case_definition": f"{case_source} at {args.source_commit}",
    }
    plan["plan_sha256"] = plan_digest(plan)
    Path(args.out).parent.mkdir(parents=True, exist_ok=True)
    Path(args.out).write_text(json.dumps(plan, indent=2, sort_keys=True) + "\n")
    print(f"wrote {args.out} plan_sha256={plan['plan_sha256']} cases={len(cases)} "
          f"reference_files={len(ref_files)} candidate_files={len(expected_candidate)}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
