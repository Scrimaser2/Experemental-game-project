#!/usr/bin/env python3
"""Inventory external run artifacts with exact per-file hashes and tree digests.

Tree digest = SHA-256 over sorted lines "path NUL size NUL sha256 NL" for every
regular file below the artifact directory. The inventory records the run id,
file count, total bytes and a regeneration command; no artifact content is
copied into the repository.
"""

import hashlib
import json
from pathlib import Path

WORK = Path.home() / "Desktop" / "rpg_dev" / "phase3b4a55-work"
RUNS = WORK / "runs"
OUTPUT = WORK / "report" / "external-inventory.json"

ARTIFACTS = {
    "cpu-reference-capture-a": ("ref-capture-a", "./gradlew :rendering:test --tests '*RenderQualificationTest*native CPU render corpus*' with RENDER_QUALIFICATION_CAPTURE=true RENDER_QUALIFICATION_OUTPUT=<dir> in the reference worktree"),
    "cpu-reference-capture-b": ("ref-capture-b", "second independent identical run of the same command"),
    "cpu-candidate-capture": ("impl-capture-a", "./gradlew :rendering:test --tests '*RenderQualificationTest*' with RENDER_QUALIFICATION_OUTPUT=<dir> in the candidate worktree"),
    "gl-reference": ("ref-gl-a", "./gradlew :lwjgl3:glRuntimeQualification -PglQualificationOutput=<dir> in the reference worktree"),
    "gl-reference-preliminary": ("ref-gl-a-preliminary", "earlier reference GL run before the capture-timing fix; retained, not used for comparison"),
    "gl-candidate": ("cand-gl-a", "./gradlew :lwjgl3:glRuntimeQualification -PglQualificationOutput=<dir> in the candidate worktree"),
}


def tree_record(directory):
    files = sorted(path for path in directory.rglob("*") if path.is_file())
    lines = []
    total = 0
    per_file = []
    for path in files:
        data = path.read_bytes()
        digest = hashlib.sha256(data).hexdigest()
        relative = path.relative_to(directory).as_posix()
        lines.append(f"{relative}\0{len(data)}\0{digest}\n".encode())
        total += len(data)
        per_file.append({"path": relative, "bytes": len(data), "sha256": digest})
    tree = hashlib.sha256(b"".join(lines)).hexdigest()
    return {"file_count": len(files), "total_bytes": total, "tree_sha256": tree, "files": per_file}


def main():
    artifacts = []
    for artifact_id, (directory_name, command) in ARTIFACTS.items():
        directory = RUNS / directory_name
        if not directory.is_dir():
            raise SystemExit(f"missing artifact directory: {directory}")
        record = {"id": artifact_id, "retained_location": f"~/Desktop/rpg_dev/phase3b4a55-work/runs/{directory_name}", "regeneration": command}
        record.update(tree_record(directory))
        artifacts.append(record)
    OUTPUT.write_text(json.dumps({"schemaVersion": 1, "artifacts": artifacts}, indent=2) + "\n")
    print(json.dumps({artifact["id"]: {k: artifact[k] for k in ("file_count", "total_bytes", "tree_sha256")} for artifact in artifacts}, indent=2))


if __name__ == "__main__":
    main()
