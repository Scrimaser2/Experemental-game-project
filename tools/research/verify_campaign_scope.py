#!/usr/bin/env python3
"""Strict campaign-scope qualification wrapper around compare_artifacts.py.

A comparator EQUIVALENT/QUALIFIED receipt proves that two artifact trees agree with
each other after source admission. It does NOT prove that the trees contain the
complete expected campaign corpus: two identically incomplete sides compare equal.
This wrapper adds that missing external check (AUD-544-01):

  1. an immutable, pre-execution campaign plan (expected case keys, exact per-side
     file inventory, mode cardinality, source pins, comparator identity);
  2. exact corpus derivation from the actual trees (missing/extra/duplicate keys,
     wrong seed association and whole-family loss are rejected even when both
     sides are identical);
  3. the existing admission + equivalence comparator on the same trees;
  4. separate statuses SOURCE_ADMISSION_PASS / SCIENCE_EQUIVALENT /
     FULL_CAMPAIGN_QUALIFIED / NOT_QUALIFIED;
  5. a machine receipt bound to the plan, policy/engine hashes and both actual
     tree inventories, with ``--verify-receipt`` rejecting stale or foreign text.

Exit codes: 0 only when the requested mode is FULL_CAMPAIGN_QUALIFIED; 1 for a
deterministic mismatch or an incomplete campaign; 2 for invalid input (bad plan,
missing tree, policy/engine mismatch, inadmissible pins, invalid receipt).
Only the Python standard library is used.
"""
import argparse
import hashlib
import importlib.util
import json
import sys
from datetime import datetime, timezone
from pathlib import Path

PLAN_SCHEMA = "campaign-scope-plan-v1"
RECEIPT_SCHEMA = "campaign-scope-receipt-v1"
SIDES = ("reference", "candidate")

ADMISSION_PASS = "SOURCE_ADMISSION_PASS"
ADMISSION_NOT_APPLICABLE = "SOURCE_ADMISSION_NOT_APPLICABLE"
SCIENCE_EQUIVALENT = "SCIENCE_EQUIVALENT"
FULL_QUALIFIED = "FULL_CAMPAIGN_QUALIFIED"
NOT_QUALIFIED = "NOT_QUALIFIED"
INVALID_INPUT = "INVALID_INPUT"

EXIT_FULL = 0
EXIT_NOT_QUALIFIED = 1
EXIT_INVALID = 2


class ScopeError(Exception):
    """Invalid plan, receipt, tree or comparator input (exit 2)."""


class ScopeMismatch(Exception):
    """Deterministic campaign-scope mismatch (exit 1)."""


def sha256_bytes(data):
    return hashlib.sha256(data).hexdigest()


def sha256_file(path):
    digest = hashlib.sha256()
    with open(path, "rb") as handle:
        for chunk in iter(lambda: handle.read(1 << 20), b""):
            digest.update(chunk)
    return digest.hexdigest()


def canonical_json(value):
    return json.dumps(value, sort_keys=True, separators=(",", ":"), ensure_ascii=False)


def plan_digest(plan):
    body = {key: value for key, value in plan.items() if key != "plan_sha256"}
    return sha256_bytes(canonical_json(body).encode("utf-8"))


def inventory_digest(inventory):
    """Canonical digest over sorted relative path, size and SHA-256 of every file."""
    digest = hashlib.sha256()
    for rel in sorted(inventory, key=lambda p: p.encode("utf-8")):
        entry = inventory[rel]
        digest.update(rel.encode("utf-8"))
        digest.update(b"\x00")
        digest.update(str(entry["size"]).encode("ascii"))
        digest.update(b"\x00")
        digest.update(entry["sha256"].encode("ascii"))
        digest.update(b"\n")
    return digest.hexdigest()


def keys_digest(keys):
    return sha256_bytes("\n".join(keys).encode("utf-8"))


def load_json_strict(path):
    try:
        return json.loads(Path(path).read_text(encoding="utf-8"))
    except (OSError, UnicodeDecodeError, json.JSONDecodeError) as exc:
        raise ScopeError(f"cannot read JSON {path}: {exc}") from exc


def require(condition, message):
    if not condition:
        raise ScopeError(message)


def validate_plan(plan):
    require(isinstance(plan, dict), "plan must be a JSON object")
    require(plan.get("schema") == PLAN_SCHEMA, f"plan schema must be {PLAN_SCHEMA}")
    for field in ("plan_id", "task", "requested_mode", "created_at"):
        require(isinstance(plan.get(field), str) and plan[field], f"plan {field} must be a nonempty string")
    require(isinstance(plan.get("mode_case_counts"), dict) and plan["mode_case_counts"],
            "plan mode_case_counts must be a nonempty object")
    for mode, count in plan["mode_case_counts"].items():
        require(isinstance(mode, str) and mode, "mode names must be nonempty strings")
        require(isinstance(count, int) and not isinstance(count, bool) and count > 0,
                f"mode {mode!r} expected count must be a positive integer")
    require(plan["requested_mode"] in plan["mode_case_counts"],
            f"requested_mode {plan['requested_mode']!r} is not declared in mode_case_counts")
    require(isinstance(plan.get("source"), dict), "plan source must be an object")
    for side in SIDES:
        pins = plan["source"].get(side)
        require(isinstance(pins, dict), f"plan source.{side} must be an object")
        for field in ("commit", "tree"):
            value = pins.get(field)
            require(isinstance(value, str) and value, f"plan source.{side}.{field} is required")
        require(len(pins["commit"]) == 40 and len(pins["tree"]) == 40,
                f"plan source.{side} commit/tree must be full 40-hex Git ids")
        manifest = pins.get("source_manifest_sha256")
        require(manifest is None or (isinstance(manifest, str) and len(manifest) == 64),
                f"plan source.{side}.source_manifest_sha256 must be a SHA-256 when present")
    comparator = plan.get("comparator")
    require(isinstance(comparator, dict), "plan comparator must be an object")
    for field in ("policy_path", "policy_sha256", "engine_path", "engine_sha256"):
        require(isinstance(comparator.get(field), str) and comparator[field],
                f"plan comparator.{field} is required")
    corpus = plan.get("corpus")
    require(isinstance(corpus, dict), "plan corpus must be an object")
    require(isinstance(corpus.get("file_pattern"), str) and corpus["file_pattern"],
            "plan corpus.file_pattern is required")
    columns = corpus.get("key_columns")
    require(isinstance(columns, list) and columns and all(isinstance(c, str) and c for c in columns),
            "plan corpus.key_columns must be a nonempty string list")
    expected = corpus.get("expected")
    require(isinstance(expected, list) and expected, "plan corpus.expected must be a nonempty list")
    keys = []
    for entry in expected:
        require(isinstance(entry, dict), "plan corpus.expected entries must be objects")
        require(isinstance(entry.get("key"), str) and entry["key"], "corpus expected entry needs a key")
        keys.append(entry["key"])
    require(len(keys) == len(set(keys)), "plan corpus.expected contains duplicate keys")
    units = corpus.get("units_per_key", 1)
    require(isinstance(units, int) and not isinstance(units, bool) and units > 0,
            "plan corpus.units_per_key must be a positive integer")
    require(corpus.get("duplicate_policy", "reject") in ("reject", "collapse"),
            "plan corpus.duplicate_policy must be reject or collapse")
    if "require_source_admission" in plan:
        require(isinstance(plan["require_source_admission"], bool),
                "plan require_source_admission must be a boolean")
    template = corpus.get("case_key_template")
    if template is not None:
        require(isinstance(template, dict) and isinstance(template.get("pattern"), str)
                and isinstance(template.get("file_prefix"), str),
                "plan corpus.case_key_template needs pattern and file_prefix")
        try:
            import re
            compiled = re.compile(template["pattern"])
        except re.error as exc:
            raise ScopeError(f"plan case_key_template pattern is invalid: {exc}") from exc
        placeholders = set()
        for entry in expected:
            match = compiled.match(entry["key"])
            require(match is not None, f"corpus key {entry['key']!r} does not match case_key_template")
            placeholders |= set(match.groupdict())
            try:
                template["file_prefix"].format(**match.groupdict())
            except (KeyError, IndexError) as exc:
                raise ScopeError(f"case_key_template file_prefix cannot render {entry['key']!r}: {exc}") from exc
        require(placeholders, "plan case_key_template pattern must capture at least one group")
    files = plan.get("files")
    require(isinstance(files, dict), "plan files must be an object")
    for side in SIDES:
        side_files = files.get(side)
        require(isinstance(side_files, dict), f"plan files.{side} must be an object")
        exact = side_files.get("exact")
        require(isinstance(exact, list) and exact and all(isinstance(p, str) and p for p in exact),
                f"plan files.{side}.exact must be a nonempty path list")
        require(len(exact) == len(set(exact)), f"plan files.{side}.exact contains duplicates")
        optional = side_files.get("optional_patterns", [])
        require(isinstance(optional, list) and all(isinstance(p, str) and p for p in optional),
                f"plan files.{side}.optional_patterns must be a string list")
        per_case = side_files.get("per_case", {})
        require(isinstance(per_case, dict), f"plan files.{side}.per_case must be an object")
        seen_case_paths = set()
        for case_key, case_paths in per_case.items():
            require(case_key in set(keys), f"plan files.{side}.per_case key {case_key!r} is not a corpus key")
            require(isinstance(case_paths, list) and case_paths
                    and all(p in exact for p in case_paths),
                    f"plan files.{side}.per_case[{case_key!r}] must be a nonempty subset of exact")
            overlap = seen_case_paths & set(case_paths)
            require(not overlap, f"plan files.{side}.per_case assigns paths twice: {sorted(overlap)[:3]}")
            seen_case_paths |= set(case_paths)
    declared = plan.get("plan_sha256")
    require(isinstance(declared, str) and declared == plan_digest(plan),
            "plan_sha256 does not match the plan content (plan was edited or is foreign)")
    return plan


def load_engine(path):
    path = Path(path)
    require(path.is_file(), f"comparator engine missing: {path}")
    spec = importlib.util.spec_from_file_location("_campaign_scope_engine", path)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    if not hasattr(module, "compare_trees") or not hasattr(module, "inventory"):
        raise ScopeError(f"engine {path} does not expose compare_trees/inventory")
    return module


def pattern_matches(rel, pattern):
    from fnmatch import fnmatch
    return fnmatch(rel, pattern) or fnmatch(rel, pattern.removeprefix("**/"))


def check_file_scope(plan, side, inventory):
    expected = set(plan["files"][side]["exact"])
    optional = plan["files"][side].get("optional_patterns", [])
    actual = set(inventory)
    missing = sorted(expected - actual)
    extra = sorted(rel for rel in actual - expected if not any(pattern_matches(rel, p) for p in optional))
    problems = []
    if missing:
        problems.append(f"{side}: {len(missing)} expected file(s) missing, e.g. {missing[:5]}")
    if extra:
        problems.append(f"{side}: {len(extra)} unexpected file(s), e.g. {extra[:5]}")
    per_case = plan["files"][side].get("per_case", {})
    template = plan["corpus"].get("case_key_template")
    if per_case and template:
        import re
        compiled = re.compile(template["pattern"])
        for case_key, case_paths in per_case.items():
            match = compiled.match(case_key)
            prefix = template["file_prefix"].format(**match.groupdict()) if match else None
            wrong = [p for p in case_paths if prefix is None or not Path(p).name.startswith(prefix)]
            absent = [p for p in case_paths if p not in actual]
            if wrong:
                problems.append(f"{side}: case {case_key} expects files not matching prefix {prefix!r}: {wrong[:3]}")
            if absent:
                problems.append(f"{side}: case {case_key} files missing: {absent[:3]}")
    if problems:
        raise ScopeMismatch("; ".join(problems))


def derive_corpus(engine, plan, side, root):
    """Returns (corpus file, unique keys, raw keys in file order).

    ``raw keys`` keeps every row, so the observed number of execution units per
    key is measured instead of assumed from the plan multiplier.
    """
    corpus = plan["corpus"]
    matches = sorted(rel for rel in engine.inventory(root) if pattern_matches(rel, corpus["file_pattern"]))
    if len(matches) != 1:
        raise ScopeMismatch(f"{side}: expected exactly one corpus file matching {corpus['file_pattern']}, found {matches[:5]}")
    rel = matches[0]
    rows = engine.read_csv_rows((root / rel).read_bytes())
    if not rows:
        raise ScopeMismatch(f"{side}: corpus file {rel} is empty")
    header = rows[0]
    for column in corpus["key_columns"]:
        if column not in header:
            raise ScopeMismatch(f"{side}: corpus file {rel} lacks key column {column!r}")
    indexes = [header.index(column) for column in corpus["key_columns"]]
    keys = []
    for line, row in enumerate(rows[1:], start=2):
        if not row or all(cell == "" for cell in row):
            continue
        if len(row) <= max(indexes):
            raise ScopeMismatch(f"{side}: corpus row {line} has {len(row)} fields, needs {max(indexes) + 1}")
        keys.append(":".join(row[index] for index in indexes))
    unique = list(dict.fromkeys(keys))
    if corpus.get("duplicate_policy", "reject") == "reject" and len(unique) != len(keys):
        duplicates = sorted({key for key in keys if keys.count(key) > 1})
        raise ScopeMismatch(f"{side}: duplicated corpus keys {duplicates[:5]}")
    return rel, unique, keys


def check_corpus(plan, side, keys, raw_keys):
    expected = [entry["key"] for entry in plan["corpus"]["expected"]]
    expected_set, actual_set = set(expected), set(keys)
    missing = sorted(expected_set - actual_set)
    extra = sorted(actual_set - expected_set)
    if missing or extra:
        raise ScopeMismatch(
            f"{side}: corpus keys differ from the immutable plan: missing={missing[:5]} extra={extra[:5]}")
    mode = plan["requested_mode"]
    declared = plan["mode_case_counts"][mode]
    if len(keys) != declared:
        raise ScopeMismatch(f"{side}: mode {mode} declares {declared} cases but the corpus has {len(keys)}")
    units = plan["corpus"].get("units_per_key", 1)
    observed = {}
    for key in raw_keys:
        observed[key] = observed.get(key, 0) + 1
    short = sorted(key for key in expected if observed.get(key, 0) != units)
    if short:
        raise ScopeMismatch(
            f"{side}: observed execution units per key differ from the plan "
            f"(units_per_key={units}): {[(key, observed.get(key, 0)) for key in short[:5]]}")


def expected_pins(plan):
    pins = {}
    for side in SIDES:
        for field in ("commit", "tree", "source_manifest_sha256", "legacy_fingerprint"):
            value = plan["source"][side].get(field)
            if value:
                name = {"commit": "revision", "tree": "tree"}.get(field, field)
                pins[f"{side}_{name}"] = value
    return pins


def compare(engine, plan, reference, candidate):
    policy_path = Path(plan["comparator"]["policy_path"])
    require(policy_path.is_file(), f"comparator policy missing: {policy_path}")
    policy_bytes = policy_path.read_bytes()
    require(sha256_bytes(policy_bytes) == plan["comparator"]["policy_sha256"],
            "comparator policy hash differs from the plan (foreign or edited policy)")
    policy = json.loads(policy_bytes.decode("utf-8"), object_pairs_hook=engine.reject_duplicate_keys)
    return engine.compare_trees(reference, candidate, policy, expected_pins(plan))


def qualification(plan, reference, candidate, mode_override=None):
    """Run the full scope qualification; returns (receipt, exit code)."""
    requested = mode_override or plan["requested_mode"]
    engine_path = Path(plan["comparator"]["engine_path"])
    require(engine_path.is_file(), f"comparator engine missing: {engine_path}")
    require(sha256_file(engine_path) == plan["comparator"]["engine_sha256"],
            "comparator engine hash differs from the plan (foreign or edited engine)")
    engine = load_engine(engine_path)
    for side, root in (("reference", reference), ("candidate", candidate)):
        require(root.is_dir(), f"{side} tree missing or not a directory: {root}")
    inventories = {side: engine.inventory(root) for side, root in (("reference", reference), ("candidate", candidate))}
    reasons = []
    scope_ok = True
    for side, root in (("reference", reference), ("candidate", candidate)):
        try:
            check_file_scope(plan, side, inventories[side])
            corpus_rel, keys, raw_keys = derive_corpus(engine, plan, side, root)
            check_corpus(plan, side, keys, raw_keys)
        except ScopeMismatch as exc:
            scope_ok = False
            reasons.append(str(exc))
    side_receipts = {}
    for side in SIDES:
        side_receipts[side] = {
            "file_count": len(inventories[side]),
            "inventory_sha256": inventory_digest(inventories[side]),
        }
    # Re-derive corpus keys per side for the receipt even after a scope failure.
    observed_units = {}
    for side, root in (("reference", reference), ("candidate", candidate)):
        try:
            rel, keys, raw_keys = derive_corpus(engine, plan, side, root)
            observed_units[side] = len(raw_keys)
            side_receipts[side].update({"corpus_file": rel, "corpus_count": len(keys),
                                       "corpus_rows": len(raw_keys), "corpus_keys_sha256": keys_digest(keys)})
        except ScopeMismatch:
            observed_units[side] = None
            side_receipts[side].update({"corpus_file": None, "corpus_count": None,
                                       "corpus_rows": None, "corpus_keys_sha256": None})

    admission = "NOT_RUN"
    equivalent = False
    comparator_receipt = {}
    try:
        result = compare(engine, plan, reference, candidate)
        admission_receipt = result.get("provenance_admission")
        if admission_receipt is None:
            admission = "NOT_APPLICABLE"
        else:
            admission = "PASS" if admission_receipt.get("status") == "PASS" else "REJECTED"
        equivalent = not result["differences"]
        comparator_receipt = {
            "policy_sha256": plan["comparator"]["policy_sha256"],
            "engine_sha256": plan["comparator"]["engine_sha256"],
            "qualification_status": result.get("qualification_status"),
            "differences": result["differences"][:20],
            "difference_count": len(result["differences"]),
            "raw_byte_differences": result.get("raw_byte_differences", []),
        }
    except engine.AdmissionError as exc:
        admission = "REJECTED"
        reasons.append(f"source admission rejected: {exc}")
    except engine.CompareError as exc:
        raise ScopeError(f"comparator rejected the trees as invalid input: {exc}") from exc

    expected_units = plan["mode_case_counts"].get(requested, 0) * plan["corpus"].get("units_per_key", 1)
    repeats_ok = all(units == expected_units for units in observed_units.values())
    require_admission = plan.get("require_source_admission", False)
    admission_ok = admission == "PASS" or (admission == "NOT_APPLICABLE" and not require_admission)
    if admission == "NOT_APPLICABLE" and require_admission:
        reasons.append("source admission is mandatory for this plan but the comparator reported NOT_APPLICABLE")
    mode_ok = requested == plan["requested_mode"]
    if not mode_ok:
        reasons.append(f"requested mode {requested!r} differs from the declared plan mode {plan['requested_mode']!r}")
    if not equivalent:
        reasons.append(f"comparator found {comparator_receipt.get('difference_count', 'unknown')} difference(s)")
    if not repeats_ok:
        reasons.append(f"observed execution units {observed_units} differ from the planned {expected_units}")
    full = admission_ok and equivalent and scope_ok and mode_ok and repeats_ok
    admission_status = {
        "PASS": ADMISSION_PASS,
        "NOT_APPLICABLE": ADMISSION_NOT_APPLICABLE,
    }.get(admission, NOT_QUALIFIED)
    statuses = {
        "source_admission": admission_status,
        "science_equivalence": SCIENCE_EQUIVALENT if equivalent else NOT_QUALIFIED,
        "campaign_scope": "PASS" if scope_ok else NOT_QUALIFIED,
        "full_campaign": FULL_QUALIFIED if full else NOT_QUALIFIED,
    }
    receipt = {
        "schema": RECEIPT_SCHEMA,
        "plan_id": plan["plan_id"],
        "plan_sha256": plan["plan_sha256"],
        "task": plan["task"],
        "requested_mode": requested,
        "declared_mode": plan["requested_mode"],
        "expected_case_count": plan["mode_case_counts"].get(requested),
        "expected_execution_units": expected_units,
        "observed_execution_units": observed_units,
        "statuses": statuses,
        "admission": admission,
        "sides": side_receipts,
        "comparator": comparator_receipt,
        "reasons": reasons,
        "created_at": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
    }
    return receipt, (EXIT_FULL if full else EXIT_NOT_QUALIFIED)


def verify_receipt(plan, receipt_path, reference, candidate):
    """Recompute everything and reject a stale/foreign/hand-authored receipt."""
    receipt = load_json_strict(receipt_path)
    require(isinstance(receipt, dict) and receipt.get("schema") == RECEIPT_SCHEMA,
            f"receipt schema must be {RECEIPT_SCHEMA}")
    require(receipt.get("plan_id") == plan["plan_id"], "receipt belongs to a different plan")
    require(receipt.get("plan_sha256") == plan["plan_sha256"], "receipt is stale: plan hash changed")
    require(receipt.get("requested_mode") == plan["requested_mode"], "receipt mode differs from the plan")
    for side in SIDES:
        root = reference if side == "reference" else candidate
        require(root.is_dir(), f"{side} tree missing or not a directory: {root}")
    engine = load_engine(plan["comparator"]["engine_path"])
    for side, root in (("reference", reference), ("candidate", candidate)):
        inventory = engine.inventory(root)
        recorded = receipt.get("sides", {}).get(side, {})
        require(recorded.get("inventory_sha256") == inventory_digest(inventory),
                f"{side} receipt is stale or foreign: actual tree inventory differs")
        require(recorded.get("file_count") == len(inventory), f"{side} receipt file count is stale")
        rel, keys, raw_keys = derive_corpus(engine, plan, side, root)
        require(recorded.get("corpus_file") == rel and recorded.get("corpus_keys_sha256") == keys_digest(keys),
                f"{side} receipt is stale or foreign: corpus keys differ")
        require(recorded.get("corpus_count") == len(keys) and recorded.get("corpus_rows") == len(raw_keys),
                f"{side} receipt is stale or foreign: corpus row counts differ")
    expected, code = qualification(plan, reference, candidate)
    for name, value in expected["statuses"].items():
        require(receipt.get("statuses", {}).get(name) == value,
                f"receipt status {name} is not reproducible from the actual trees")
    for name in ("expected_case_count", "expected_execution_units", "observed_execution_units",
                 "admission", "requested_mode", "declared_mode", "reasons"):
        require(receipt.get(name) == expected[name],
                f"receipt field {name!r} is not reproducible from the actual trees")
    for name in ("policy_sha256", "engine_sha256", "qualification_status", "differences",
                 "difference_count", "raw_byte_differences"):
        require(receipt.get("comparator", {}).get(name) == expected["comparator"].get(name),
                f"receipt comparator field {name!r} is not reproducible from the actual trees")
    print(f"RECEIPT_VERIFIED status={expected['statuses']['full_campaign']}")
    return code


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--plan", required=True)
    parser.add_argument("--reference", required=True)
    parser.add_argument("--candidate", required=True)
    parser.add_argument("--mode", help="requested qualification mode; must match the plan")
    parser.add_argument("--out", help="write the machine receipt here")
    parser.add_argument("--verify-receipt", help="verify an existing receipt against the actual trees")
    args = parser.parse_args(argv)
    try:
        plan = validate_plan(load_json_strict(args.plan))
        reference, candidate = Path(args.reference), Path(args.candidate)
        if args.verify_receipt:
            return verify_receipt(plan, args.verify_receipt, reference, candidate)
        receipt, code = qualification(plan, reference, candidate, args.mode)
        if args.out:
            Path(args.out).write_text(json.dumps(receipt, indent=2, sort_keys=True) + "\n", encoding="utf-8")
        print(f"{receipt['statuses']['full_campaign']} admission={receipt['admission']} "
              f"mode={receipt['requested_mode']} cases={receipt['expected_case_count']} "
              f"units={receipt['expected_execution_units']}")
        for reason in receipt["reasons"]:
            print(f"  reason: {reason}", file=sys.stderr)
        return code
    except (ScopeError, OSError, UnicodeDecodeError, json.JSONDecodeError) as exc:
        print(f"ERROR: {exc}", file=sys.stderr)
        if args.out:
            # Fail closed: a stale PASS receipt must not survive an invalid input.
            try:
                Path(args.out).write_text(json.dumps(
                    {"schema": RECEIPT_SCHEMA, "status": INVALID_INPUT, "error": str(exc)},
                    indent=2, sort_keys=True) + "\n", encoding="utf-8")
            except OSError:
                pass
        return EXIT_INVALID


if __name__ == "__main__":
    sys.exit(main())
