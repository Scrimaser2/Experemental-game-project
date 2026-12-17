#!/usr/bin/env python3
"""AUD-54-02 controls: benchmark harness identity scope v2 must agree across
Kotlin (Phase3A4bBenchmarkSupport.HARNESS_FILES), the shell launcher
(benchmarks/scripts/build-local.sh), and this independent recomputation.
Changing only Support or only Evidence must change the digest."""
import hashlib
import re
import shutil
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[3]
SUPPORT = ROOT / "core/src/research/kotlin/com/dungeonMaster/terrainresearch/Phase3A4bHarnessIdentity.kt"
BUILD_LOCAL = ROOT / "benchmarks/scripts/build-local.sh"
SUFFIX = "core/src/research/kotlin/com/dungeonMaster/terrainresearch/"


def kotlin_files():
    text = SUPPORT.read_text()
    block = re.search(r"HARNESS_FILES[^=]*=\s*listOf\((.*?)\)\.sorted\(\)", text, re.S).group(1)
    return sorted(re.findall(r'"([^"]+\.kt)"', block))


def shell_files():
    text = BUILD_LOCAL.read_text()
    block = re.search(r"files = sorted\(\[(.*?)\]\)", text, re.S).group(1)
    return sorted(re.findall(r'"([^"]+\.kt)"', block))


def digest(root, files):
    lines = []
    for rel in files:
        data = (root / rel).read_bytes()
        lines.append(f"{rel}\0{len(data)}\0{hashlib.sha256(data).hexdigest()}\n")
    return hashlib.sha256("".join(lines).encode()).hexdigest()


class HarnessIdentityTest(unittest.TestCase):
    def test_scope_lists_agree_and_cover_extracted_files(self):
        self.assertEqual(kotlin_files(), shell_files())
        names = [Path(f).name for f in kotlin_files()]
        for required in ("Phase3A4bRuntimeBenchmark.kt", "Phase3A4bBenchmarkSupport.kt",
                         "Phase3A4bBenchmarkEvidence.kt", "ResearchArtifactExport.kt"):
            self.assertIn(required, names)

    def test_digest_stable_across_directories_and_order(self):
        files = kotlin_files()
        with tempfile.TemporaryDirectory() as other:
            for rel in reversed(files):  # different enumeration order
                src, dst = ROOT / rel, Path(other) / rel
                dst.parent.mkdir(parents=True, exist_ok=True)
                shutil.copyfile(src, dst)
            self.assertEqual(digest(ROOT, files), digest(Path(other), files))

    def test_support_only_and_evidence_only_changes_change_digest(self):
        files = kotlin_files()
        base = digest(ROOT, files)
        with tempfile.TemporaryDirectory() as other:
            other = Path(other)
            for rel in files:
                dst = other / rel
                dst.parent.mkdir(parents=True, exist_ok=True)
                shutil.copyfile(ROOT / rel, dst)
            for name in ("Phase3A4bHarnessIdentity.kt", "Phase3A4bBenchmarkEvidence.kt",
                         "Phase3A4bBenchmarkSupport.kt", "ResearchArtifactExport.kt", "Phase3A4bRuntimeBenchmark.kt"):
                target = other / (SUFFIX + name)
                original = target.read_bytes()
                target.write_bytes(original + b"\n// mutation\n")
                self.assertNotEqual(base, digest(other, files), name)
                target.write_bytes(original)

    def test_missing_file_rejected(self):
        with tempfile.TemporaryDirectory() as other:
            with self.assertRaises(OSError):
                digest(Path(other), kotlin_files())


if __name__ == "__main__":
    unittest.main()
