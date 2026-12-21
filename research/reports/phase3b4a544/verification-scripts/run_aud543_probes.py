#!/usr/bin/env python3
"""Reproduce AUD-543 probes P01-P09 against an exact comparator blob and a policy.

The original comparator and policy are read from Git blobs (never from the repaired
worktree) for the "original" run; the repaired run uses the checked-out files. Toy
fixtures are tool controls, not science. The candidate v2 sidecar is derived from the
actual archived candidate source manifest, not from invented identities.
"""
import argparse
import hashlib
import json
import subprocess
import sys
import tempfile
from pathlib import Path

REF_REV = "c948725a517ba3476d31c5811de8da7b3aa8bfa8"
CAND_REV = "c1dba860f053918bcc9868ce5473b16d41ec2417"
REF_TREE = "61af670dbe05eb1a3f6f07927400cac017fbbc90"
CAND_TREE = "eca24db0214da0a3fce59d885a556d3b64693a60"
REF_MANIFEST = "91f2178229f337aad4dc65aeaf7aefa6121dd25fc18abd6217b1f1d4303f8e04"
CAND_MANIFEST = "a9d3857412e7a105be81bfb6a7be5c10f9df17d8d853efa6902aced973434974"
LEGACY_FP = "a" * 64
CHECKPOINT_H = "schema_version,source_revision,dirty_worktree_fingerprint,input_fingerprint\n"
PINS = [
    "--expected-reference-revision", REF_REV,
    "--expected-candidate-revision", CAND_REV,
    "--expected-reference-tree", REF_TREE,
    "--expected-candidate-tree", CAND_TREE,
    "--expected-reference-source-manifest-sha256", REF_MANIFEST,
    "--expected-candidate-source-manifest-sha256", CAND_MANIFEST,
]
REVISIONS_ONLY = ["--expected-reference-revision", REF_REV,
                  "--expected-candidate-revision", CAND_REV]
EMPTY64 = hashlib.sha256(b"").hexdigest()


def k(rev):
    return CHECKPOINT_H + f"1,{rev},{LEGACY_FP},fixed\n"


def sidecar_from_actual(manifest_path, scope, status_sha, tree, commit=CAND_REV, files=None):
    actual = json.loads(Path(manifest_path).read_text())
    entries = files if files is not None else actual["files"]
    return json.dumps({
        "schema": "replay-source-identity-v2",
        "schema_version": 2,
        "commit": commit,
        "tree": tree,
        "clean": True,
        "source_identity_status": "CLEAN_VERIFIED",
        "source_scope": scope,
        "source_manifest_sha256": actual["source_manifest_sha256"] if files is None else hashlib_manifest(entries),
        "file_count": len(entries),
        "worktree_status_sha256": status_sha,
        "legacy_dirty_worktree_fingerprint": LEGACY_FP,
        "files": entries,
    }, sort_keys=True) + "\n"


def hashlib_manifest(entries):
    digest = hashlib.sha256()
    for entry in sorted(entries, key=lambda e: e["path"].encode("utf-8")):
        digest.update(entry["path"].encode("utf-8"))
        digest.update(b"\x00")
        digest.update(str(entry["size"]).encode("ascii"))
        digest.update(b"\x00")
        digest.update(bytes.fromhex(entry["sha256"]))
        digest.update(b"\n")
    return digest.hexdigest()


def build_cases(manifest_path):
    good = sidecar_from_actual(manifest_path, "git-tracked-all-v1", EMPTY64, CAND_TREE)
    empty = json.dumps({
        "schema": "replay-source-identity-v2", "schema_version": 2, "commit": CAND_REV,
        "tree": "f" * 40, "clean": True, "source_identity_status": "CLEAN_VERIFIED",
        "source_scope": "git-tracked-all-v1", "source_manifest_sha256": EMPTY64,
        "file_count": 0, "worktree_status_sha256": EMPTY64,
        "legacy_dirty_worktree_fingerprint": LEGACY_FP, "files": [],
    }, sort_keys=True) + "\n"
    bad = sidecar_from_actual(manifest_path, "NOT_A_REAL_SCOPE", "invalid", CAND_TREE)
    corpus = "seed,status\n1,PASS\n"
    routing_h = "row_kind,cell,annual_volume_m3_y,terminal\n"
    cases = [
        ("P01", "positive-pinned-distinct", {"qualification-checkpoints.csv": k(REF_REV)},
         {"qualification-checkpoints.csv": k(CAND_REV), "replay-source-identity.json": good}, PINS, None),
        ("P02", "missing-both-checkpoints-and-sidecar", {"transit-replay.csv": corpus},
         {"transit-replay.csv": corpus}, PINS, None),
        ("P03", "missing-checkpoints-sidecar-present", {"transit-replay.csv": corpus},
         {"transit-replay.csv": corpus, "replay-source-identity.json": good}, PINS, None),
        ("P04", "unanchored-empty-sidecar-no-tree-manifest-pins",
         {"qualification-checkpoints.csv": k(REF_REV)},
         {"qualification-checkpoints.csv": k(CAND_REV), "replay-source-identity.json": empty},
         REVISIONS_ONLY, None),
        ("P05", "pinned-empty-sidecar", {"qualification-checkpoints.csv": k(REF_REV)},
         {"qualification-checkpoints.csv": k(CAND_REV), "replay-source-identity.json": empty}, PINS, None),
        ("P06", "legacy-padding-applies-to-malformed-candidate-nonlegacy-row",
         {"qualification-checkpoints.csv": k(REF_REV),
          "regional-routing-context.csv": routing_h + "OTHER,7,,MAP_EXIT\n"},
         {"qualification-checkpoints.csv": k(CAND_REV), "replay-source-identity.json": good,
          "regional-routing-context.csv": routing_h + "OTHER,7,MAP_EXIT\n"}, PINS, None),
        ("P07", "legacy-padding-applies-to-both-malformed-nonlegacy-rows",
         {"qualification-checkpoints.csv": k(REF_REV),
          "regional-routing-context.csv": routing_h + "OTHER,7,MAP_EXIT\n"},
         {"qualification-checkpoints.csv": k(CAND_REV), "replay-source-identity.json": good,
          "regional-routing-context.csv": routing_h + "OTHER,7,MAP_EXIT\n"}, PINS, None),
        ("P08", "unpinned-provenance-columns-skip-science",
         {"test.csv": "seed,status\n1,PASS\n"}, {"test.csv": "seed,status\n1,FAIL\n"}, (),
         {"files": [{"pattern": "**/*.csv", "type": "csv", "provenance_columns": ["status"]}]}),
        ("P09", "pinned-sidecar-invalid-scope-status-hash",
         {"qualification-checkpoints.csv": k(REF_REV)},
         {"qualification-checkpoints.csv": k(CAND_REV), "replay-source-identity.json": bad}, PINS, None),
    ]
    return cases


def run(comparator, policy, case, out_dir):
    cid, name, ref, cand, extra, custom_policy = case
    td = Path(tempfile.mkdtemp(prefix=f"aud543-{cid}-", dir=out_dir))
    for side, files in (("ref", ref), ("cand", cand)):
        (td / side).mkdir()
        for rel, content in files.items():
            (td / side / rel).write_text(content, encoding="utf-8")
    policy_path = td / "policy.json"
    policy_path.write_text(json.dumps(custom_policy if custom_policy else policy, indent=2) + "\n")
    receipt = td / "receipt.json"
    cmd = [sys.executable, comparator, "--reference", str(td / "ref"), "--candidate", str(td / "cand"),
           "--policy", str(policy_path), "--out", str(receipt)] + list(extra)
    proc = subprocess.run(cmd, capture_output=True, text=True)
    rec = json.loads(receipt.read_text()) if receipt.exists() else None
    return {
        "id": cid, "name": name, "exit": proc.returncode,
        "stdout": proc.stdout, "stderr": proc.stderr,
        "receipt_present": receipt.exists(),
        "receipt_equivalent": rec.get("equivalent") if rec else None,
        "receipt_qualification": rec.get("qualification_status") if rec else None,
        "receipt_admission_status": (rec.get("provenance_admission") or {}).get("status") if rec else None,
        "receipt_policy_sha256": rec.get("policy_sha256") if rec else None,
        "command": cmd,
    }


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--repo", required=True)
    ap.add_argument("--original-comparator-blob", required=True)
    ap.add_argument("--original-policy-blob", required=True)
    ap.add_argument("--new-comparator", required=True)
    ap.add_argument("--new-policy", required=True)
    ap.add_argument("--manifest", required=True)
    ap.add_argument("--out", required=True)
    args = ap.parse_args()
    repo = Path(args.repo)
    work = Path(args.out)
    work.mkdir(parents=True, exist_ok=True)
    orig_cmp = work / "compare_artifacts-original.py"
    orig_pol = work / "replay-policy-original.json"
    orig_cmp.write_bytes(subprocess.run(["git", "show", args.original_comparator_blob], cwd=repo,
                                       capture_output=True, check=True).stdout)
    orig_pol.write_bytes(subprocess.run(["git", "show", args.original_policy_blob], cwd=repo,
                                       capture_output=True, check=True).stdout)
    cases = build_cases(args.manifest)
    original_policy = json.loads(orig_pol.read_text())
    new_policy = json.loads(Path(args.new_policy).read_text())
    result = {"original_comparator_blob": args.original_comparator_blob,
              "original_comparator_sha256": hashlib.sha256(orig_cmp.read_bytes()).hexdigest(),
              "original_policy_blob": args.original_policy_blob,
              "original_policy_sha256": hashlib.sha256(orig_pol.read_bytes()).hexdigest(),
              "new_comparator": str(Path(args.new_comparator).resolve()),
              "new_comparator_sha256": hashlib.sha256(Path(args.new_comparator).read_bytes()).hexdigest(),
              "new_policy": str(Path(args.new_policy).resolve()),
              "new_policy_sha256": hashlib.sha256(Path(args.new_policy).read_bytes()).hexdigest(),
              "manifest": str(Path(args.manifest).resolve()),
              "manifest_sha256": hashlib.sha256(Path(args.manifest).read_bytes()).hexdigest(),
              "cases": []}
    for case in cases:
        row = {"id": case[0], "name": case[1]}
        row["original"] = run(str(orig_cmp), original_policy, case, work)
        row["repaired"] = run(args.new_comparator, new_policy, case, work)
        result["cases"].append(row)
        print(case[0], "original exit", row["original"]["exit"],
              "repaired exit", row["repaired"]["exit"])
    Path(args.out, "probe-receipts.json").write_text(json.dumps(result, indent=2) + "\n")
    print("wrote", Path(args.out, "probe-receipts.json"))


if __name__ == "__main__":
    main()
