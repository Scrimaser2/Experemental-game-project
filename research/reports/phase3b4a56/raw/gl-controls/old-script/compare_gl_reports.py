#!/usr/bin/env python3
"""Compare two GL runtime qualification reports for cross-revision equality.

Only deterministic captures participate. Handle numbers and the time-derived
seed are environment-assigned values and are not compared. Both sides must have
completed without failure and without GL errors.
"""

import argparse
import json
import sys


def load(path):
    with open(path) as handle:
        return json.load(handle)


def compare(reference, candidate):
    problems = []
    for side_name, report in (("reference", reference), ("candidate", candidate)):
        if report.get("failed"):
            problems.append(f"{side_name}: run marked failed")
        if report.get("glErrors"):
            problems.append(f"{side_name}: GL errors {report['glErrors']}")
        if report.get("gl", {}).get("renderer") != reference.get("gl", {}).get("renderer"):
            problems.append(f"{side_name}: GL renderer differs from the reference environment")
    reference_captures = {capture["id"]: capture for capture in reference["captures"]}
    candidate_captures = {capture["id"]: capture for capture in candidate["captures"]}
    if set(reference_captures) != set(candidate_captures):
        problems.append(f"capture set differs: {sorted(set(reference_captures) ^ set(candidate_captures))}")
    compared = []
    excluded = []
    for case_id in sorted(set(reference_captures) & set(candidate_captures)):
        left = reference_captures[case_id]
        right = candidate_captures[case_id]
        if left["deterministic"] != right["deterministic"]:
            problems.append(f"{case_id}: deterministic flag differs")
            continue
        if not left["deterministic"]:
            excluded.append(case_id)
            continue
        if (left["width"], left["height"]) != (right["width"], right["height"]):
            problems.append(f"{case_id}: dimensions differ {left['width']}x{left['height']} vs {right['width']}x{right['height']}")
        if left["pngSha256"] != right["pngSha256"]:
            problems.append(f"{case_id}: framebuffer PNG differs {left['pngSha256']} vs {right['pngSha256']}")
        if left["colorSamples"] != right["colorSamples"]:
            problems.append(f"{case_id}: sampled colors differ")
        compared.append(case_id)
    return {"equal": not problems, "compared": compared, "excludedNondeterministic": excluded, "problems": problems}


def main(argv):
    parser = argparse.ArgumentParser()
    parser.add_argument("reference")
    parser.add_argument("candidate")
    parser.add_argument("--output")
    args = parser.parse_args(argv)
    result = compare(load(args.reference), load(args.candidate))
    text = json.dumps(result, indent=2)
    if args.output:
        with open(args.output, "w") as handle:
            handle.write(text + "\n")
    print(text)
    return 0 if result["equal"] else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
