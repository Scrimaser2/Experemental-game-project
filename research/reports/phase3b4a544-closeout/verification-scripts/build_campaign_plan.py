#!/usr/bin/env python3
"""Build an immutable campaign-scope plan for a two-side research campaign.

Expected case keys are supplied explicitly (source-derived JSON list), never from the
candidate tree. The reference tree fixes the expected file inventory; the candidate
inventory must equal it (plus explicitly declared side-specific extras), otherwise the
builder refuses instead of silently widening the plan.
"""
import argparse
import hashlib
import json
import sys
from pathlib import Path

SCHEMA = "campaign-scope-plan-v1"


def sha256_bytes(data):
    return hashlib.sha256(data).hexdigest()


def sha256_file(path):
    return sha256_bytes(Path(path).read_bytes())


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
    parser.add_argument("--task", required=True)
    parser.add_argument("--mode", required=True)
    parser.add_argument("--reference", required=True)
    parser.add_argument("--candidate", required=True)
    parser.add_argument("--repo", required=True)
    parser.add_argument("--corpus-file", required=True, help="relative corpus file inside each tree")
    parser.add_argument("--key-columns", required=True, help="comma separated")
    parser.add_argument("--expected-keys", required=True, help="JSON list of source-derived keys")
    parser.add_argument("--mode-counts", required=True, help="JSON object mode -> case count")
    parser.add_argument("--policy", required=True)
    parser.add_argument("--engine", required=True)
    parser.add_argument("--reference-commit", required=True)
    parser.add_argument("--candidate-commit", required=True)
    parser.add_argument("--reference-manifest")
    parser.add_argument("--candidate-manifest")
    parser.add_argument("--candidate-extra", action="append", default=[], help="declared side-specific candidate file")
    parser.add_argument("--skip-candidate-check", action="store_true",
                        help="build the plan from the reference side alone, before the candidate run exists")
    parser.add_argument("--duplicate-policy", default="collapse", choices=["collapse", "reject"])
    parser.add_argument("--units-per-key", type=int, default=1)
    parser.add_argument("--case-key-template", help="JSON object with pattern/file_prefix")
    parser.add_argument("--out", required=True)
    args = parser.parse_args(argv)
    repo = Path(args.repo)
    expected_keys = json.loads(Path(args.expected_keys).read_text())
    if not isinstance(expected_keys, list) or not expected_keys or len(expected_keys) != len(set(expected_keys)):
        raise SystemExit("expected keys must be a nonempty unique JSON list")
    mode_counts = json.loads(args.mode_counts)
    if mode_counts.get(args.mode) != len(expected_keys):
        raise SystemExit(f"mode {args.mode} declares {mode_counts.get(args.mode)} cases but {len(expected_keys)} expected keys were supplied")
    ref_files = inventory(args.reference)
    expected_candidate = set(ref_files) | set(args.candidate_extra)
    if not args.skip_candidate_check:
        cand_files = inventory(args.candidate)
        if set(cand_files) != expected_candidate:
            raise SystemExit(
                "candidate inventory differs from the reference inventory plus declared extras: "
                f"only-in-candidate={sorted(set(cand_files) - expected_candidate)[:5]} "
                f"only-in-reference={sorted(expected_candidate - set(cand_files))[:5]}")
    sides = [("reference", args.reference)] if args.skip_candidate_check else [
        ("reference", args.reference), ("candidate", args.candidate)]
    for side, root in sides:
        corpus = Path(root) / args.corpus_file
        if not corpus.is_file():
            raise SystemExit(f"{side} corpus file missing: {corpus}")
    template = json.loads(args.case_key_template) if args.case_key_template else None
    per_case = None
    if template:
        import re
        compiled = re.compile(template["pattern"])
        per_case = {key: [] for key in expected_keys}
        for rel in sorted(ref_files):
            for key in expected_keys:
                match = compiled.match(key)
                prefix = template["file_prefix"].format(**match.groupdict())
                if Path(rel).name.startswith(prefix):
                    per_case[key].append(rel)
                    break
        empty = [key for key, paths in per_case.items() if not paths]
        if empty:
            raise SystemExit(f"cases without any case-prefixed files: {empty}")
    source = {}
    for side, commit, manifest in (("reference", args.reference_commit, args.reference_manifest),
                                  ("candidate", args.candidate_commit, args.candidate_manifest)):
        entry = {"commit": commit, "tree": __import__("subprocess").run(
            ["git", "-C", str(repo), "rev-parse", f"{commit}^{{tree}}"],
            check=True, capture_output=True, text=True).stdout.strip()}
        if manifest:
            entry["source_manifest_sha256"] = manifest
        source[side] = entry
    plan = {
        "schema": SCHEMA,
        "plan_id": f"{args.task}-{args.mode}",
        "task": args.task,
        "requested_mode": args.mode,
        "mode_case_counts": mode_counts,
        "source": source,
        "comparator": {
            "policy_path": args.policy,
            "policy_sha256": sha256_file(repo / args.policy),
            "engine_path": args.engine,
            "engine_sha256": sha256_file(repo / args.engine),
        },
        "corpus": {
            "file_pattern": f"**/{args.corpus_file}",
            "key_columns": args.key_columns.split(","),
            "expected": [{"key": key} for key in expected_keys],
            "duplicate_policy": args.duplicate_policy,
            "units_per_key": args.units_per_key,
        },
        "files": {
            "reference": {"exact": sorted(ref_files)},
            "candidate": {"exact": sorted(expected_candidate)},
        },
        "created_at": "2026-12-21T00:00:00Z",
    }
    if template:
        plan["corpus"]["case_key_template"] = template
        plan["files"]["reference"]["per_case"] = per_case
        plan["files"]["candidate"]["per_case"] = per_case
    plan["plan_sha256"] = plan_digest(plan)
    Path(args.out).parent.mkdir(parents=True, exist_ok=True)
    Path(args.out).write_text(json.dumps(plan, indent=2, sort_keys=True) + "\n")
    print(f"wrote {args.out} plan_sha256={plan['plan_sha256']} cases={len(expected_keys)} "
          f"units={len(expected_keys) * args.units_per_key} files={len(ref_files)}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
