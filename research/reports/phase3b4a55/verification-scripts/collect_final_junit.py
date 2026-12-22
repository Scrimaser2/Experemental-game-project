#!/usr/bin/env python3
"""Collect fresh JUnit XML from the final gate run and compare to the baseline.

Copies the XML files into a staging tree with the module layout the identity
tool expects, builds the exact identity inventory and requires that every
baseline identity is retained with zero failures/errors/skips.
"""

import json
import shutil
import subprocess
import sys
from pathlib import Path

WORK = Path.home() / "Desktop" / "rpg_dev" / "phase3b4a55-work"
IMPL = WORK / "impl"
STAGING = WORK / "runs" / "junit-final"
SOURCES = {
    "core/test": IMPL / "core/build/test-results/test",
    "core/researchTest": IMPL / "core/build/test-results/researchTest",
    "rendering/test": IMPL / "rendering/build/test-results/test",
    "lwjgl3/test": IMPL / "lwjgl3/build/test-results/test",
}


def main():
    if STAGING.exists():
        shutil.rmtree(STAGING)
    for module, source in SOURCES.items():
        target = STAGING / module
        target.mkdir(parents=True)
        for xml in sorted(source.glob("TEST-*.xml")):
            shutil.copy2(xml, target / xml.name)
    candidate = WORK / "report" / "raw" / "junit-final.json"
    subprocess.run([sys.executable, str(WORK / "tools/junit_identities.py"), "build", str(STAGING), str(candidate)], check=True)
    result = subprocess.run(
        [sys.executable, str(WORK / "tools/junit_identities.py"), "compare",
         str(WORK / "evidence/junit-baseline.json"), str(candidate), "--allow-new"],
        capture_output=True, text=True)
    report = json.loads(result.stdout)
    (WORK / "report" / "raw" / "junit-comparison.json").write_text(json.dumps(report, indent=2) + "\n")
    print(json.dumps({key: report[key] for key in ("missing", "unexpectedAdded", "failedOrSkipped", "ok")} | {
        "added": len(report["added"]),
        "baselineTotal": report["baseline"]["total"],
        "candidateTotal": report["candidate"]["total"],
    }, indent=2))
    return 0 if report["ok"] else 1


if __name__ == "__main__":
    sys.exit(main())
