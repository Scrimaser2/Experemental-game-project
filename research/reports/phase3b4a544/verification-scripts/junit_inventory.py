#!/usr/bin/env python3
"""Parse fresh JUnit XML into a test inventory grouped by Gradle test task.

Usage: junit_inventory.py CORE_BUILD_DIR OUT_JSON [TASK_DIR ...]
Reads <build>/test-results/<task>/*.xml. Counts are derived from actual testcase
identities; skipped/failed/errored identities are listed explicitly.
"""
import json, sys, xml.etree.ElementTree as ET
from pathlib import Path

def main():
    build = Path(sys.argv[1])
    out = Path(sys.argv[2])
    tasks = sys.argv[3:] or ["test", "researchTest"]
    result = {}
    total = {"tests": 0, "failures": 0, "errors": 0, "skipped": 0, "suites": 0}
    for task in tasks:
        task_dir = build / "test-results" / task
        task_res = {"tests": 0, "failures": 0, "errors": 0, "skipped": 0, "suites": [], "failed_ids": [], "skipped_ids": []}
        for xml in sorted(task_dir.glob("*.xml")):
            root = ET.parse(xml).getroot()
            suite = root.get("name")
            task_res["suites"].append({"name": suite, "tests": int(root.get("tests", 0)),
                                       "failures": int(root.get("failures", 0)),
                                       "errors": int(root.get("errors", 0)),
                                       "skipped": int(root.get("skipped", 0))})
            for case in root.iter("testcase"):
                task_res["tests"] += 1
                cid = f"{case.get('classname')}#{case.get('name')}"
                if case.find("failure") is not None:
                    task_res["failures"] += 1; task_res["failed_ids"].append(cid)
                if case.find("error") is not None:
                    task_res["errors"] += 1; task_res["failed_ids"].append(cid)
                if case.find("skipped") is not None:
                    task_res["skipped"] += 1; task_res["skipped_ids"].append(cid)
        task_res["suite_count"] = len(task_res["suites"])
        result[task] = task_res
        for key in ("tests", "failures", "errors", "skipped"):
            total[key] += task_res[key]
        total["suites"] += task_res["suite_count"]
    result["total"] = total
    out.write_text(json.dumps(result, indent=2) + "\n")
    print(json.dumps(total))

if __name__ == "__main__":
    main()
