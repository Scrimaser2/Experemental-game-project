#!/usr/bin/env python3
"""Independent recomputation of the v2 source identity for a worktree.

Mirrors ReplayProvenance.kt framing in Python without importing the producer:
git ls-files -z --full-name, per-file SHA-256, canonical manifest digest over
path UTF-8 bytes, 0x00, decimal size, 0x00, raw digest bytes, LF (sorted paths).
Usage: source_manifest.py WORKTREE [OUT.json]
"""
import hashlib, json, subprocess, sys
from pathlib import Path

def git(root, *args):
    p = subprocess.run(["git", "-C", str(root), *args], capture_output=True)
    if p.returncode != 0:
        raise SystemExit(f"git {' '.join(args)} failed: {p.stderr.decode(errors='replace')}")
    return p.stdout

def main():
    root = Path(sys.argv[1]).resolve()
    head = git(root, "rev-parse", "HEAD").decode().strip()
    tree = git(root, "rev-parse", "HEAD^{tree}").decode().strip()
    status = git(root, "status", "--porcelain=v1", "--untracked-files=all").decode()
    names = git(root, "ls-files", "-z", "--full-name").decode().split("\0")
    files = []
    digest = hashlib.sha256()
    for rel in sorted(n for n in names if n):
        data = (root / rel).read_bytes()
        fsha = hashlib.sha256(data).hexdigest()
        files.append({"path": rel, "size": len(data), "sha256": fsha})
        digest.update(rel.encode("utf-8")); digest.update(b"\x00")
        digest.update(str(len(data)).encode("ascii")); digest.update(b"\x00")
        digest.update(bytes.fromhex(fsha)); digest.update(b"\n")
    result = {
        "worktree": str(root), "commit": head, "tree": tree,
        "clean": status == "", "status_porcelain_sha256": hashlib.sha256(status.encode()).hexdigest(),
        "status_porcelain": status, "scope": "git-tracked-all-v1",
        "file_count": len(files), "source_manifest_sha256": digest.hexdigest(), "files": files,
    }
    out = json.dumps(result, indent=2, sort_keys=True) + "\n"
    if len(sys.argv) > 2:
        Path(sys.argv[2]).write_text(out, encoding="utf-8")
        print(result["commit"], result["tree"], result["clean"], result["source_manifest_sha256"], result["file_count"])
    else:
        sys.stdout.write(out)

if __name__ == "__main__":
    main()
