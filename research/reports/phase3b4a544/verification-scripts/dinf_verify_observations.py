#!/usr/bin/env python3
"""Independent check of the retained D-infinity raw-bit observation stream.

Reconstructs the headline claims from the bytes alone: per-case OPT/REF record
counts and exact equality, ACC/ACCDIGEST/TOPO/BALANCE/INVALID counts and the
ordered case list. Usage: dinf_verify_observations.py OBSERVATIONS [--json OUT]
"""
import collections
import hashlib
import json
import sys

EXPECTED_CASES = 17


def main():
    path = sys.argv[1]
    data = open(path, "rb").read()
    lines = data.decode("utf-8").splitlines()
    cases = []
    current = None
    per_case = {}
    counts = collections.Counter()
    for line in lines:
        tag = line.split(" ", 1)[0]
        if tag == "CASE":
            current = line.split()[1]
            cases.append(current)
            per_case[current] = {"OPT": [], "REF": []}
        elif tag in ("OPT", "REF"):
            per_case[current][tag].append(line.split(" ", 1)[1])
        counts[tag] += 1
    mismatched = []
    opt_total = ref_total = 0
    for case in cases:
        opt, ref = per_case[case]["OPT"], per_case[case]["REF"]
        opt_total += len(opt)
        ref_total += len(ref)
        if opt != ref:
            first = next((i for i, (a, b) in enumerate(zip(opt, ref)) if a != b), None)
            mismatched.append({"case": case, "first_difference": first,
                               "opt_count": len(opt), "ref_count": len(ref)})
    result = {
        "bytes": len(data),
        "sha256": hashlib.sha256(data).hexdigest(),
        "lines": len(lines),
        "cases": len(cases),
        "case_ids": cases,
        "case_count_ok": len(cases) == EXPECTED_CASES,
        "opt_records": opt_total,
        "ref_records": ref_total,
        "opt_ref_equal_per_case": not mismatched,
        "mismatched_cases": mismatched,
        "ACCDIGEST": counts["ACCDIGEST"],
        "ACC": counts["ACC"],
        "TOPO": counts["TOPO"],
        "BALANCE": counts["BALANCE"],
        "INVALID": counts["INVALID"],
    }
    print(json.dumps(result, indent=2))
    if "--json" in sys.argv:
        out = sys.argv[sys.argv.index("--json") + 1]
        open(out, "w").write(json.dumps(result, indent=2) + "\n")
    return 0 if result["case_count_ok"] and result["opt_ref_equal_per_case"] else 1


if __name__ == "__main__":
    sys.exit(main())
