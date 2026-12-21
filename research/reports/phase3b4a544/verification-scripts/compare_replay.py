#!/usr/bin/env python3
"""Run the replay comparator with the frozen 5.4.3 expected identities.
Usage: compare_replay.py REF_DIR CAND_DIR OUT_RECEIPT
Expected identities are read from the pinned receipt JSON files next to this script's
workspace (candidate-source-identity.json / reference-source-identity.json) so the
command is reproducible from the recorded receipts.
"""
import json, subprocess, sys
from pathlib import Path

BASE = Path(__file__).resolve().parent.parent  # phase543 workspace
IMPL = BASE.parent / "impl"

def load(name):
    return json.loads((BASE / "receipts" / name).read_text())

def main():
    ref_dir, cand_dir, out = sys.argv[1], sys.argv[2], sys.argv[3]
    ref_id = load("reference-source-identity.json")
    cand_id = load("candidate-source-identity.json")
    cmd = [sys.executable, str(IMPL / "tools/research/compare_artifacts.py"),
           "--reference", ref_dir, "--candidate", cand_dir,
           "--policy", str(IMPL / "tools/research/policies/terrain-hierarchy-phase3a2b-replay.json"),
           "--out", out,
           "--expected-reference-revision", ref_id["commit"],
           "--expected-candidate-revision", cand_id["commit"],
           "--expected-reference-tree", ref_id["tree"],
           "--expected-candidate-tree", cand_id["tree"],
           "--expected-reference-source-manifest-sha256", ref_id["source_manifest_sha256"],
           "--expected-candidate-source-manifest-sha256", cand_id["source_manifest_sha256"]]
    print(" ".join(cmd), flush=True)
    proc = subprocess.run(cmd, text=True)
    print("EXIT", proc.returncode)
    return proc.returncode

if __name__ == "__main__":
    sys.exit(main())
