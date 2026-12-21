#!/usr/bin/env python3
"""Inventory the external closeout artifacts with exact tree digests.

The 5.4.4 external inventory already hashes the retained Replay trees; this file
references it by path and hash instead of duplicating 15 GB. Each new artifact gets
file_count, total_bytes and a tree digest over sorted path/NUL/size/NUL/sha256.
"""
import hashlib
import json
from pathlib import Path

OUT = Path(__file__).resolve().parents[1] / "external-inventory.json"
PRIOR = Path("/Users/redcollar/Desktop/rpg/research/reports/phase3b4a544/external-inventory.json")
RUNS = Path.home() / "Desktop" / "rpg_dev" / "phase3b4a544-closeout-work" / "runs"


def display(path):
    text = str(path)
    home = str(Path.home())
    return "~" + text[len(home):] if text.startswith(home) else text


def tree_digest(root):
    digest = hashlib.sha256()
    entries = []
    total = 0
    for path in sorted(Path(root).rglob("*")):
        if path.is_file():
            data = path.read_bytes()
            rel = path.relative_to(root).as_posix()
            file_hash = hashlib.sha256(data).hexdigest()
            entries.append(rel)
            total += len(data)
            digest.update(rel.encode() + b"\x00" + str(len(data)).encode() + b"\x00" + file_hash.encode() + b"\n")
    return len(entries), total, digest.hexdigest()


ARTIFACTS = [
    ("c1-lake-on-reference", RUNS / "c1-ref2", "terrainHierarchyPhase3A2 lake ON reference 1790b30",
     "./gradlew :core:terrainHierarchyPhase3A2 --args=\"<out> 250 16000 24301,31693,229668,871107,285101 true\""),
    ("c1-lake-on-candidate", RUNS / "c1-cand2", "terrainHierarchyPhase3A2 lake ON candidate ab7f287",
     "./gradlew :core:terrainHierarchyPhase3A2 --args=\"<out> 250 16000 24301,31693,229668,871107,285101 true\""),
    ("c2-regional-reference", RUNS / "c2-ref", "terrainRegionalPartitionQualification reference 1790b30",
     "./gradlew :core:terrainRegionalPartitionQualification --args=\"<out> qualification\""),
    ("c2-regional-candidate", RUNS / "c2-cand2", "terrainRegionalPartitionQualification candidate ab7f287",
     "./gradlew :core:terrainRegionalPartitionQualification --args=\"<out> qualification\""),
    ("c3-terrain-default-reference", RUNS / "c3-ref", "terrainResearch default 200 png=true reference 1790b30",
     "./gradlew :core:terrainResearch -PresearchArgs=\"--count=200 --png=true --out=<out>\""),
    ("c3-terrain-default-candidate", RUNS / "c3-cand3", "terrainResearch default 200 png=true candidate ab7f287",
     "./gradlew :core:terrainResearch -PresearchArgs=\"--count=200 --png=true --out=<out>\""),
    ("c4-flow-pilot-reference", RUNS / "c4-pilot-ref", "terrainFlowResearch pilot seed 24301 repeats=1 reference 1790b30",
     "./gradlew :core:terrainFlowResearch -PresearchArgs=\"--seeds=24301 --repeats=1 --out=<out>\""),
]

FILES = [
    ("legacy-fresh-reference", RUNS / "legacy-ref-output.txt", "fresh Legacy harness output 51c863a"),
    ("legacy-fresh-candidate", RUNS / "legacy-cand-output.txt", "fresh Legacy harness output ab7f287"),
    ("legacy-historical-payload", RUNS / "legacy-historical.txt", "decompressed historical retained payload"),
]


def main():
    prior_bytes = PRIOR.read_bytes()
    artifacts = [{
        "id": "replay-retained-trees",
        "retained_location": "see prior inventory",
        "prior_inventory": display(PRIOR),
        "prior_inventory_sha256": hashlib.sha256(prior_bytes).hexdigest(),
        "note": "full/gzip reference and candidate trees were qualified in this closeout; their exact per-file hashes remain in the 5.4.4 inventory",
    }]
    for name, root, source, command in ARTIFACTS:
        count, total, digest = tree_digest(root)
        artifacts.append({
            "id": name, "retained_location": display(root), "file_count": count,
            "total_bytes": total, "tree_sha256": digest, "source": source,
            "command": command, "regeneration": "rerun the exact command in an isolated worktree at the pinned revision",
        })
    for name, path, source in FILES:
        data = Path(path).read_bytes()
        artifacts.append({
            "id": name, "retained_location": display(path), "file_count": 1,
            "total_bytes": len(data), "tree_sha256": hashlib.sha256(data).hexdigest(),
            "source": source, "regeneration": "rerun the tracked Legacy harness on the pinned revision",
        })
    OUT.write_text(json.dumps({"schemaVersion": 1, "artifacts": artifacts}, indent=2) + "\n")
    print(f"wrote {OUT} artifacts={len(artifacts)}")


if __name__ == "__main__":
    main()
