#!/usr/bin/env python3
"""Build and compare exact JUnit testcase identity inventories.

Identity = suite XML file name (module-relative) + testcase classname + name. A
baseline identity set is built only from raw prior XML; a candidate run must
retain every baseline identity and may add new ones, with zero failures, errors
or skips. Suite counts are compared by set, never by number alone.
"""

import argparse
import json
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

MODULES = ["core/test", "core/researchTest", "rendering/test", "lwjgl3/test"]


def collect(root):
    root = Path(root)
    identities = {}
    suites = {}
    problems = []
    for module in MODULES:
        module_dir = root / module
        if not module_dir.is_dir():
            problems.append(f"missing module directory {module}")
            continue
        for xml in sorted(module_dir.glob("TEST-*.xml")):
            tree = ET.parse(xml)
            suite = tree.getroot()
            suite_name = suite.get("name", xml.stem)
            suites.setdefault(module, set()).add(suite_name)
            for case in suite.iter("testcase"):
                classname = case.get("classname", "")
                name = case.get("name", "")
                identity = f"{module}\t{classname}\t{name}"
                status = "passed"
                for child in case:
                    if child.tag in ("failure", "error", "skipped"):
                        status = child.tag
                identities[identity] = status
    return identities, suites, problems


def summary(identities, suites):
    result = {}
    for module in MODULES:
        module_ids = [key for key in identities if key.startswith(module + "\t")]
        result[module] = {
            "tests": len(module_ids),
            "suites": len(suites.get(module, set())),
            "failures": sum(1 for key in module_ids if identities[key] != "passed"),
        }
    result["total"] = {
        "tests": len(identities),
        "suites": sum(len(value) for value in suites.values()),
        "failures": sum(1 for value in identities.values() if value != "passed"),
    }
    return result


def main(argv):
    parser = argparse.ArgumentParser()
    sub = parser.add_subparsers(dest="command", required=True)
    build = sub.add_parser("build")
    build.add_argument("root")
    build.add_argument("output")
    compare = sub.add_parser("compare")
    compare.add_argument("baseline")
    compare.add_argument("candidate")
    compare.add_argument("--allow-new", action="store_true")
    args = parser.parse_args(argv)

    if args.command == "build":
        identities, suites, problems = collect(args.root)
        if problems:
            for problem in problems:
                print(problem, file=sys.stderr)
            return 1
        payload = {
            "identities": sorted(identities),
            "statuses": identities,
            "summary": summary(identities, suites),
            "suites": {module: sorted(names) for module, names in suites.items()},
        }
        Path(args.output).write_text(json.dumps(payload, indent=2, sort_keys=True) + "\n")
        print(json.dumps(payload["summary"], indent=2))
        return 0

    baseline = json.loads(Path(args.baseline).read_text())
    candidate = json.loads(Path(args.candidate).read_text())
    baseline_ids = set(baseline["identities"])
    candidate_ids = set(candidate["identities"])
    missing = sorted(baseline_ids - candidate_ids)
    added = sorted(candidate_ids - baseline_ids)
    unexpected = [] if args.allow_new else added
    failed = sorted(key for key, status in candidate["statuses"].items() if status != "passed")
    report = {
        "baseline": baseline["summary"],
        "candidate": candidate["summary"],
        "missing": missing,
        "added": added,
        "unexpectedAdded": unexpected,
        "failedOrSkipped": failed,
        "ok": not missing and not unexpected and not failed,
    }
    print(json.dumps(report, indent=2))
    return 0 if report["ok"] else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
