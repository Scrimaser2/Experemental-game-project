#!/usr/bin/env python3
"""Before/after reproduction of the three campaign-scope wrapper risks.

Usage: reproduce_wrapper_risks.py <tools-research-dir> <label>

<tools-research-dir> must contain verify_campaign_scope.py and compare_artifacts.py
from one revision. The script builds toy trees in a temporary directory, prints
one line per risk and never writes to the repository.

Risks:
  W1  NOT_APPLICABLE admission reported as SOURCE_ADMISSION_PASS
  W2  units_per_key is a multiplier, so a missing repeat still qualifies
  W3  verify-receipt ignores expected_execution_units / difference_count / reasons
  W4  a stale PASS --out survives an invalid input
"""
import hashlib
import importlib.util
import json
import sys
import tempfile
from pathlib import Path


def load(path, name):
    spec = importlib.util.spec_from_file_location(name, path)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


def sha256(path):
    return hashlib.sha256(Path(path).read_bytes()).hexdigest()


CASES = ["1:raster:10:20", "2:raster:30:40"]
PREFIX = "seed-{seed}-raster-{frm}-{to}-"


def case_files(case):
    seed, _, frm, to = case.split(":")
    prefix = PREFIX.format(seed=seed, frm=frm, to=to)
    return [f"{prefix}terrain.csv", f"{prefix}report.md"]


def write_tree(root, cases, corpus_rows=None):
    root = Path(root)
    per_case = {}
    files = {"transit-replay.csv": corpus_text(corpus_rows or cases), "global-summary.md": "summary\n"}
    for case in cases:
        for rel in case_files(case):
            files[rel] = f"content of {rel}\n"
            per_case.setdefault(case, []).append(rel)
    for rel, text in files.items():
        target = root / rel
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_text(text)
    return per_case


def corpus_text(cases):
    rows = ["seed,transfer_id,status"]
    for key in cases:
        seed, _, frm, to = key.split(":")
        rows.append(f"{seed},raster:{frm}:{to},PASS")
    return "\n".join(rows) + "\n"


def build_plan(tmp, ref, cand, per_case, engine, units=1):
    policy = tmp / "policy.json"
    policy.write_text(json.dumps({"files": [
        {"pattern": "**/*.csv", "type": "csv"},
        {"pattern": "**/*.json", "type": "json"},
        {"pattern": "**/*.md", "type": "text"}]}))
    files = {}
    for side, root in (("reference", ref), ("candidate", cand)):
        files[side] = {"exact": sorted(p.relative_to(root).as_posix() for p in Path(root).rglob("*") if p.is_file())}
        if per_case:
            files[side]["per_case"] = per_case
    plan = {
        "schema": "campaign-scope-plan-v1", "plan_id": "toy-plan", "task": "toy-task",
        "requested_mode": "full", "mode_case_counts": {"full": len(CASES)},
        "source": {
            "reference": {"commit": "a" * 40, "tree": "b" * 40, "source_manifest_sha256": "c" * 64},
            "candidate": {"commit": "d" * 40, "tree": "e" * 40, "source_manifest_sha256": "f" * 64}},
        "comparator": {"policy_path": str(policy), "policy_sha256": sha256(policy),
                       "engine_path": str(engine), "engine_sha256": sha256(engine)},
        "corpus": {"file_pattern": "**/transit-replay.csv", "key_columns": ["seed", "transfer_id"],
                   "expected": [{"key": key} for key in CASES], "duplicate_policy": "collapse",
                   "units_per_key": units,
                   "case_key_template": {"pattern": r"^(?P<seed>\d+):raster:(?P<frm>\d+):(?P<to>\d+)$",
                                         "file_prefix": PREFIX}},
        "files": files, "created_at": "2026-12-21T00:00:00Z"}
    return plan


def main():
    tools = Path(sys.argv[1]).resolve()
    label = sys.argv[2]
    scope = load(tools / "verify_campaign_scope.py", f"scope_{label}")
    engine = tools / "compare_artifacts.py"
    with tempfile.TemporaryDirectory() as room:
        tmp = Path(room)
        ref, cand = tmp / "ref", tmp / "cand"
        ref.mkdir(); cand.mkdir()
        per_case = write_tree(ref, CASES)
        write_tree(cand, CASES)
        plan = build_plan(tmp, ref, cand, per_case, engine)
        plan["plan_sha256"] = scope.plan_digest(plan)
        plan = scope.validate_plan(plan)
        receipt, code = scope.qualification(plan, ref, cand)
        print(f"W1 admission={receipt['admission']} source_admission={receipt['statuses']['source_admission']} exit={code}")

        doubled = [CASES[0], CASES[0], CASES[1]]
        # The same repeat is lost on both sides, so the comparator stays equivalent
        # and only the scope wrapper's key-set check could notice - it deduplicates.
        write_tree(ref, CASES, corpus_rows=doubled)
        write_tree(cand, CASES, corpus_rows=doubled)
        plan2 = build_plan(tmp, ref, cand, per_case, engine, units=2)
        plan2["plan_sha256"] = scope.plan_digest(plan2)
        plan2 = scope.validate_plan(plan2)
        receipt2, code2 = scope.qualification(plan2, ref, cand)
        print(f"W2 one repeat deleted units={receipt2['expected_execution_units']} "
              f"observed={receipt2.get('observed_execution_units', 'not-recorded')} "
              f"full={receipt2['statuses']['full_campaign']} exit={code2}")

        receipt3, _ = scope.qualification(plan2, ref, cand)
        receipt_path = tmp / "receipt.json"
        receipt_path.write_text(json.dumps(receipt3))
        tampered = json.loads(receipt_path.read_text())
        tampered["expected_execution_units"] = 999
        tampered["comparator"]["difference_count"] = 88
        tampered["reasons"] = ["invented"]
        tampered_path = tmp / "tampered.json"
        tampered_path.write_text(json.dumps(tampered))
        try:
            scope.verify_receipt(plan2, tampered_path, ref, cand)
            print("W3 tampered-receipt=ACCEPTED")
        except Exception as failure:  # noqa: BLE001 - report the actual verifier verdict
            print(f"W3 tampered-receipt=REJECTED ({type(failure).__name__}: {str(failure)[:100]})")

        out = tmp / "out.json"
        out.write_text(json.dumps({"statuses": {"full_campaign": "FULL_CAMPAIGN_QUALIFIED"}}))
        plan_path = tmp / "plan.json"
        plan_path.write_text(json.dumps(plan2))
        scope.main(["--plan", str(plan_path), "--reference", str(tmp / "missing"),
                    "--candidate", str(cand), "--out", str(out)])
        try:
            surviving = json.loads(out.read_text()).get("statuses", {}).get("full_campaign")
        except json.JSONDecodeError:
            surviving = "unparsable"
        print(f"W4 stale-out-after-invalid={surviving}")


if __name__ == "__main__":
    main()
