#!/usr/bin/env python3
"""Negative mutation controls of the Replay comparator policy against real Replay artifacts.

Builds a small tree from real files of the 24301:27905:28079 baseline, then derives
mutation copies. Each control records the comparator exit code and first difference.
Run from the repository root: python3 <this script>
"""
import importlib.util
import json
import shutil
import struct
import subprocess
import sys
import tempfile
import zlib
from pathlib import Path

ROOT = Path(__file__).resolve().parents[5]
COMPARATOR = ROOT / "tools" / "research" / "compare_artifacts.py"
POLICY = ROOT / "tools" / "research" / "policies" / "terrain-hierarchy-phase3a2b-replay.json"
BASELINE = ROOT / "research" / "build" / "artifacts" / "phase3b4a542" / "baseline" / "case-24301-27905-28079"

SMALL_FILES = [
    "transit-replay.csv",
    "phase-performance.csv",
    "generation-dependency-metrics.csv",
    "qualification-checkpoints.csv",
    "failure-inventory.csv",
    "lake-boundary-validation.csv",
    "seed-24301-raster-27905-28079-stitched-adaptive-refinement-patches.png",
]


def load_comparator():
    spec = importlib.util.spec_from_file_location("replay_cmp", COMPARATOR)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


def encode_png(width, height, rgba):
    def chunk(kind, data):
        crc = zlib.crc32(kind + data) & 0xFFFFFFFF
        return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", crc)
    raw = b""
    for y in range(height):
        raw += b"\x00" + bytes(rgba[y * width * 4:(y + 1) * width * 4])
    return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0)) +
            chunk(b"IDAT", zlib.compress(raw)) + chunk(b"IEND", b""))


def run(ref: Path, cand: Path, policy: Path = POLICY):
    proc = subprocess.run([sys.executable, str(COMPARATOR), "--reference", str(ref),
                           "--candidate", str(cand), "--policy", str(policy)],
                          capture_output=True, text=True)
    return proc.returncode, (proc.stdout + proc.stderr).strip().splitlines()


def main():
    if not BASELINE.is_dir():
        print(f"BLOCKED_INPUT: baseline tree missing: {BASELINE}")
        return 2
    results = []
    with tempfile.TemporaryDirectory() as tmp:
        tmp = Path(tmp)
        ref = tmp / "reference"
        ref.mkdir()
        for name in SMALL_FILES:
            shutil.copy2(BASELINE / name, ref / name)

        def control(name, expected, mutate, expect_rc, policy=POLICY):
            cand = tmp / f"candidate-{name}"
            shutil.copytree(ref, cand)
            mutate(cand)
            rc, lines = run(ref, cand, policy)
            first = next((l for l in lines if l and not l.startswith("COMPARATOR")), "")
            results.append((name, expect_rc, rc, first[:160]))
            shutil.rmtree(cand, ignore_errors=True)

        control("identical", "accept", lambda d: None, 0)
        control("changed_deterministic_token", "reject", lambda d: (d / "transit-replay.csv").write_text(
            (d / "transit-replay.csv").read_text().replace('"24301"', '"24302"', 1)), 1)
        def reorder(d):
            lines = (d / "transit-replay.csv").read_text().splitlines()
            lines[1], lines[2] = lines[2], lines[1]
            (d / "transit-replay.csv").write_text("\n".join(lines) + "\n")
        control("reordered_record", "reject", reorder, 1)
        control("missing_file", "reject", lambda d: (d / "lake-boundary-validation.csv").unlink(), 1)
        control("extra_file", "reject", lambda d: (d / "unexpected.csv").write_text("a\n1\n"), 1)
        comparator = load_comparator()
        def png_pixel(d):
            name = SMALL_FILES[-1]
            width, height, rgba = comparator.decode_png((d / name).read_bytes(), name)
            changed = bytearray(rgba)
            changed[0] ^= 0xFF
            (d / name).write_bytes(encode_png(width, height, changed))
        control("changed_png", "reject", png_pixel, 1)
        def volatile_ok(d):
            path = d / "phase-performance.csv"
            lines = path.read_text().splitlines()
            header = lines[0].split(",")
            col = header.index("elapsed_ms")
            fields = lines[1].split(",")
            fields[col] = "999999.0"
            lines[1] = ",".join(fields)
            path.write_text("\n".join(lines) + "\n")
        control("volatile_elapsed_accepted", "accept", volatile_ok, 0)
        def deterministic_changed(d):
            path = d / "phase-performance.csv"
            lines = path.read_text().splitlines()
            header = lines[0].split(",")
            col = header.index("stage")
            fields = lines[1].split(",")
            fields[col] = "changed_stage"
            lines[1] = ",".join(fields)
            path.write_text("\n".join(lines) + "\n")
        control("deterministic_column_rejected", "reject", deterministic_changed, 1)
        control("empty_candidate", "reject", lambda d: shutil.rmtree(d), 2)
        def invalid_policy(d):
            pass
        bad_policy = tmp / "bad-policy.json"
        bad_policy.write_text(json.dumps({"files": [{"pattern": "**/*.csv", "type": "no-such-type"}]}))
        cand = tmp / "candidate-bad-policy"
        shutil.copytree(ref, cand)
        rc, lines = run(ref, cand, bad_policy)
        results.append(("invalid_policy", 1, rc, next((l for l in lines if l), "")[:160]))

        ok = all(expect == rc for _, expect, rc, _ in results)
        for name, expect, rc, first in results:
            print(f"{'PASS' if expect == rc else 'FAIL'} {name}: expected_exit={expect} actual_exit={rc} first={first}")
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main())
