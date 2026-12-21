#!/usr/bin/env python3
"""Reproduce the AUD-544-01 gap on the actual repaired comparator.

Probe U01: the existing P01 identity fixture (checkpoint on the reference, checkpoint
plus a valid v2 sidecar on the candidate) with no science transit rows at all.
Probe U02: the same fixture with one identical, unplanned transfer row added to BOTH
sides and the matching transfer_id column in both checkpoints.

Both probes are expected to exit 0 with provenance admission PASS and a QUALIFIED
comparator status: the comparator validates source admission and side equality, not
the completeness of the expected campaign corpus. Toy fixtures are tool controls,
never science. Reuses the exact build_cases fixture from run_aud543_probes.py.
"""
import argparse
import hashlib
import importlib.util
import json
import subprocess
import sys
import tempfile
from pathlib import Path

CHECKPOINT_H = "schema_version,source_revision,dirty_worktree_fingerprint,input_fingerprint\n"
CHECKPOINT_H_TRANSFER = "schema_version,source_revision,dirty_worktree_fingerprint,input_fingerprint,transfer_id\n"


def load_probes(path):
    spec = importlib.util.spec_from_file_location("_aud543_probes", path)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


def with_corpus(case):
    cid, name, ref, cand, extra, custom = case
    corpus = "transfer_id,status\nunplanned-transfer,PASS\n"
    ref = dict(ref)
    cand = dict(cand)
    ref["transit-replay.csv"] = corpus
    cand["transit-replay.csv"] = corpus
    for files, side in ((ref, "ref"), (cand, "cand")):
        checkpoint = files["qualification-checkpoints.csv"]
        header, *rows = checkpoint.splitlines()
        if header != CHECKPOINT_H.rstrip("\n"):
            raise SystemExit(f"unexpected checkpoint header in P01: {header!r}")
        files["qualification-checkpoints.csv"] = CHECKPOINT_H_TRANSFER + "".join(
            row + ",unplanned-transfer\n" for row in rows)
    return (cid + "-corpus", name + " + one symmetric unplanned transfer", ref, cand, extra, custom)


def run(comparator, policy, case, out_dir):
    cid, name, ref, cand, extra, custom = case
    td = Path(tempfile.mkdtemp(prefix=f"aud544-{cid}-", dir=out_dir))
    for side, files in (("ref", ref), ("cand", cand)):
        (td / side).mkdir()
        for rel, content in files.items():
            target = td / side / rel
            target.parent.mkdir(parents=True, exist_ok=True)
            target.write_text(content, encoding="utf-8")
    policy_path = td / "policy.json"
    policy_path.write_text(json.dumps(custom if custom else policy, indent=2) + "\n")
    receipt = td / "receipt.json"
    cmd = [sys.executable, comparator, "--reference", str(td / "ref"), "--candidate", str(td / "cand"),
           "--policy", str(policy_path), "--out", str(receipt)] + list(extra)
    proc = subprocess.run(cmd, capture_output=True, text=True)
    rec = json.loads(receipt.read_text()) if receipt.exists() else None
    fixture_hashes = {}
    for side in ("ref", "cand"):
        for rel in sorted((td / side).rglob("*")):
            if rel.is_file():
                fixture_hashes[f"{side}/{rel.relative_to(td / side).as_posix()}"] = hashlib.sha256(rel.read_bytes()).hexdigest()
    fixture_hashes["policy.json"] = hashlib.sha256(policy_path.read_bytes()).hexdigest()
    return {
        "id": cid, "name": name, "fixture_dir": str(td), "fixture_sha256": fixture_hashes,
        "command": cmd, "exit": proc.returncode, "stdout": proc.stdout, "stderr": proc.stderr,
        "receipt_present": receipt.exists(),
        "receipt_sha256": hashlib.sha256(receipt.read_bytes()).hexdigest() if receipt.exists() else None,
        "receipt_equivalent": rec.get("equivalent") if rec else None,
        "receipt_qualification": rec.get("qualification_status") if rec else None,
        "receipt_admission_status": (rec.get("provenance_admission") or {}).get("status") if rec else None,
    }


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--repo", required=True)
    ap.add_argument("--aud543-probes", required=True)
    ap.add_argument("--comparator", required=True)
    ap.add_argument("--policy", required=True)
    ap.add_argument("--manifest", required=True)
    ap.add_argument("--out", required=True)
    args = ap.parse_args()
    repo = Path(args.repo)
    work = Path(args.out)
    work.mkdir(parents=True, exist_ok=True)
    probes = load_probes(args.aud543_probes)
    cases = probes.build_cases(args.manifest)
    p01 = next(case for case in cases if case[0] == "P01")
    policy = json.loads(Path(args.policy).read_text())
    result = {
        "purpose": "AUD-544-01: admission+equivalence does not prove full campaign corpus",
        "comparator": str(Path(args.comparator).resolve()),
        "comparator_sha256": hashlib.sha256(Path(args.comparator).read_bytes()).hexdigest(),
        "policy": str(Path(args.policy).resolve()),
        "policy_sha256": hashlib.sha256(Path(args.policy).read_bytes()).hexdigest(),
        "manifest": str(Path(args.manifest).resolve()),
        "manifest_sha256": hashlib.sha256(Path(args.manifest).read_bytes()).hexdigest(),
        "aud543_probes_sha256": hashlib.sha256(Path(args.aud543_probes).read_bytes()).hexdigest(),
        "probes": [],
    }
    for case in (p01, with_corpus(p01)):
        row = run(args.comparator, policy, case, work)
        result["probes"].append(row)
        print(row["id"], "exit", row["exit"], "qualification", row["receipt_qualification"],
              "admission", row["receipt_admission_status"])
    Path(work, "aud544-probe-receipts.json").write_text(json.dumps(result, indent=2) + "\n")
    print("wrote", Path(work, "aud544-probe-receipts.json"))
    for row in result["probes"]:
        if row["exit"] != 0 or row["receipt_qualification"] != "QUALIFIED":
            return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
