#!/usr/bin/env python3
"""Build external-inventory.json for large retained artifacts not copied into the compact archive.

Every entry records the retained location, file inventory (relative path, bytes,
SHA-256), a canonical tree digest, the source/input identity, the actual command that
produced it (from the 5.4.3 checkpoint ledger) and how to regenerate it.

Usage: build_external_inventory.py --root NAME=DIR [--root NAME=DIR ...] --out FILE
"""
import argparse
import hashlib
import json
from pathlib import Path

PROVENANCE = {
    "replay-full-reference": {
        "source": "TerrainHierarchyPhase3A2bReplay reference c948725 (clean pre-decomposition)",
        "command": "./gradlew :core:terrainHierarchyPhase3A2bReplay --args=\"<out>\" --no-daemon",
        "regeneration": "rerun the Replay task at c948725 in a clean worktree",
    },
    "replay-full-candidate": {
        "source": "TerrainHierarchyPhase3A2bReplay candidate c1dba86 (full 14-case corpus)",
        "command": "./gradlew :core:terrainHierarchyPhase3A2bReplay --args=\"<out>\" --no-daemon",
        "regeneration": "rerun the Replay task at c1dba86 in a clean worktree",
    },
    "replay-gzip-reference": {
        "source": "TerrainHierarchyPhase3A2bReplay reference c948725, gzip mode, case 24301:27905:28079",
        "command": "./gradlew :core:terrainHierarchyPhase3A2bReplay -PcompressedResearchArtifacts=true --args=\"<out> 24301:27905:28079\" --no-daemon",
        "regeneration": "rerun the gzip Replay mode at c948725",
    },
    "replay-gzip-candidate": {
        "source": "TerrainHierarchyPhase3A2bReplay candidate c1dba86, gzip mode, case 24301:27905:28079",
        "command": "./gradlew :core:terrainHierarchyPhase3A2bReplay -PcompressedResearchArtifacts=true --args=\"<out> 24301:27905:28079\" --no-daemon",
        "regeneration": "rerun the gzip Replay mode at c1dba86",
    },
    "phase2b-regenerated-inputs": {
        "source": "terrainNoiseResearch 200-seed A-F regenerated archive at 1790b30",
        "command": "./gradlew :core:terrainNoiseResearch -PresearchArgs=\"--id=noise-phase-2b-regen --count=200 --pilot=false --png=false --out=<dir>\" --no-daemon",
        "regeneration": "source-defined recipe; see phase2b-current-characterization.md",
    },
    "phase2b-compat-reference": {
        "source": ":core:terrainPhase2BCompatibility at 1790b30 with staged regenerated inputs",
        "command": "./gradlew :core:terrainPhase2BCompatibility -PresearchArgs=\"--out=<out>\" --no-daemon",
        "regeneration": "stage the six inputs into core/build/terrain-research/noise-phase-2b and rerun",
    },
    "phase2b-compat-candidate": {
        "source": ":core:terrainPhase2BCompatibility at c1dba86 with staged regenerated inputs",
        "command": "./gradlew :core:terrainPhase2BCompatibility -PresearchArgs=\"--out=<out>\" --no-daemon",
        "regeneration": "stage the six inputs into core/build/terrain-research/noise-phase-2b and rerun",
    },
    "phase543-evidence-archive": {
        "source": "5.4.3 compact evidence ZIP delivered by the owner",
        "command": "n/a (owner delivery); verified independently in this phase",
        "regeneration": "not regenerated; immutable delivery",
    },
}


def sha256_file(path):
    digest = hashlib.sha256()
    with open(path, "rb") as fh:
        for block in iter(lambda: fh.read(1 << 20), b""):
            digest.update(block)
    return digest.hexdigest()


def tree_digest(entries):
    digest = hashlib.sha256()
    for entry in sorted(entries, key=lambda e: e["path"].encode("utf-8")):
        digest.update(entry["path"].encode("utf-8"))
        digest.update(b"\x00")
        digest.update(str(entry["bytes"]).encode("ascii"))
        digest.update(b"\x00")
        digest.update(entry["sha256"].encode("ascii"))
        digest.update(b"\n")
    return digest.hexdigest()


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--root", action="append", required=True, help="NAME=DIR")
    parser.add_argument("--out", required=True)
    args = parser.parse_args()
    artifacts = []
    for spec in args.root:
        name, directory = spec.split("=", 1)
        root = Path(directory).expanduser()
        entries = []
        if root.is_dir():
            for path in sorted(root.rglob("*")):
                rel = path.relative_to(root).as_posix()
                if path.is_symlink():
                    raise SystemExit(f"symlink in external inventory: {rel}")
                if not path.is_file():
                    continue
                entries.append({"path": rel, "bytes": path.stat().st_size, "sha256": sha256_file(path)})
        elif root.is_file():
            entries.append({"path": root.name, "bytes": root.stat().st_size, "sha256": sha256_file(root)})
        else:
            raise SystemExit(f"retained location missing: {root}")
        provenance = PROVENANCE.get(name, {"source": "see 5.4.3 evidence", "command": "see replay-clean-revalidation.md",
                                           "regeneration": "see reproduction.md"})
        artifacts.append({
            "id": name,
            "retained_location": str(root),
            "file_count": len(entries),
            "total_bytes": sum(e["bytes"] for e in entries),
            "tree_sha256": tree_digest(entries),
            "source": provenance["source"],
            "command": provenance["command"],
            "regeneration": provenance["regeneration"],
            "files": entries,
        })
        print(f"{name}: {len(entries)} files, {sum(e['bytes'] for e in entries)} bytes, tree {tree_digest(entries)}")
    out = {"schemaVersion": 1, "artifacts": artifacts}
    Path(args.out).write_text(json.dumps(out, indent=2) + "\n")
    print("wrote", args.out)


if __name__ == "__main__":
    main()
