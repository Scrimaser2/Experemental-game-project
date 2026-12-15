"""Unit tests for bytecode_checks (ARCH-009/012/015 mechanisms).

Class files are synthesized with a minimal builder so the tests exercise the
real parser and check functions without a Java toolchain. The same policies
and scanner entry points are used by the Gradle architecture tasks.
"""

import contextlib
import io
import json
import struct
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent.parent))

import bytecode_checks as bc

ACC_PUBLIC = 0x0001
ACC_PRIVATE = 0x0002
ACC_STATIC = 0x0008
ACC_FINAL = 0x0010


class ClassBuilder:
    """Minimal classfile writer sufficient for bytecode_checks tests."""

    def __init__(self, internal_name, super_name="java/lang/Object"):
        self.internal_name = internal_name
        self.super_name = super_name
        self.cp = []  # list of serialized entries without tag byte handled below
        self.cp_entries = []  # (tag, payload bytes)
        self.cp_index = {}
        self.fields = []  # (access, name, descriptor)
        self.methods = []  # (access, name, descriptor, code bytes or None)
        self.bootstraps = []
        self.class_signature = None

    def _add(self, key, tag, payload):
        if key in self.cp_index:
            return self.cp_index[key]
        self.cp_entries.append((tag, payload))
        idx = len(self.cp_entries)
        self.cp_index[key] = idx
        return idx

    def utf8(self, text):
        raw = text.encode("utf-8")
        return self._add(("utf8", text), 1, struct.pack(">H", len(raw)) + raw)

    def class_cp(self, internal):
        return self._add(("class", internal), 7, struct.pack(">H", self.utf8(internal)))

    def nat(self, name, desc):
        return self._add(("nat", name, desc), 12,
                         struct.pack(">HH", self.utf8(name), self.utf8(desc)))

    def member(self, tag, owner, name, desc):
        return self._add((tag, owner, name, desc), tag,
                         struct.pack(">HH", self.class_cp(owner), self.nat(name, desc)))

    def handle(self, ref_kind, member_cp):
        return self._add(("handle", ref_kind, member_cp), 15,
                         bytes([ref_kind]) + struct.pack(">H", member_cp))

    def method_type(self, desc):
        return self._add(("mtype", desc), 16, struct.pack(">H", self.utf8(desc)))

    def indy(self, bootstrap_idx, name, desc):
        return self._add(("indy", bootstrap_idx, name, desc), 18,
                         struct.pack(">HH", bootstrap_idx, self.nat(name, desc)))

    def add_bootstrap(self, handle_cp, arg_cps=()):
        self.bootstraps.append((handle_cp, list(arg_cps)))
        return len(self.bootstraps) - 1

    # instruction helpers -------------------------------------------------
    def invokestatic(self, owner, name, desc):
        return b"\xb8" + struct.pack(">H", self.member(10, owner, name, desc))

    def invokespecial(self, owner, name, desc):
        return b"\xb7" + struct.pack(">H", self.member(10, owner, name, desc))

    def ldc_class(self, internal):
        idx = self.class_cp(internal)
        return b"\x12" + bytes([idx]) if idx < 256 else b"\x13" + struct.pack(">H", idx)

    def checkcast(self, internal):
        return b"\xc0" + struct.pack(">H", self.class_cp(internal))

    def anewarray(self, internal):
        return b"\xbd" + struct.pack(">H", self.class_cp(internal))

    def instanceof_(self, internal):
        return b"\xc1" + struct.pack(">H", self.class_cp(internal))

    # declaration helpers ---------------------------------------------------
    def field(self, name, desc, access=ACC_PRIVATE | ACC_STATIC | ACC_FINAL):
        self.fields.append((access, name, desc))

    def method(self, name, desc, code, access=ACC_PUBLIC):
        self.methods.append((access, name, desc, code))

    def build(self):
        this_idx = self.class_cp(self.internal_name)
        super_idx = self.class_cp(self.super_name)
        # Pre-register every CP entry the member/class sections will index,
        # before serializing the constant pool.
        for _access, name, desc in self.fields:
            self.utf8(name)
            self.utf8(desc)
        for _access, name, desc, code in self.methods:
            self.utf8(name)
            self.utf8(desc)
            if code is not None:
                self.utf8("Code")
        if self.bootstraps:
            self.utf8("BootstrapMethods")
        if self.class_signature is not None:
            self.utf8("Signature")
        # Pre-resolve bootstrap-related CP entries so indices are stable.
        bootstrap_payloads = []
        for handle_cp, arg_cps in self.bootstraps:
            payload = struct.pack(">HH", handle_cp, len(arg_cps))
            for arg in arg_cps:
                payload += struct.pack(">H", arg)
            bootstrap_payloads.append(payload)
        out = bytearray()
        out += b"\xca\xfe\xba\xbe" + struct.pack(">HH", 0, 52)
        out += struct.pack(">H", len(self.cp_entries) + 1)
        for tag, payload in self.cp_entries:
            out.append(tag)
            out += payload
        out += struct.pack(">HHH", ACC_PUBLIC | 0x20, this_idx, super_idx)
        out += struct.pack(">H", 0)  # interfaces
        out += struct.pack(">H", len(self.fields))
        for access, name, desc in self.fields:
            out += struct.pack(">HHHH", access, self.utf8(name), self.utf8(desc), 0)
        out += struct.pack(">H", len(self.methods))
        code_attr_name = self.utf8("Code")
        for access, name, desc, code in self.methods:
            attrs = b""
            attr_count = 0
            if code is not None:
                code_body = struct.pack(">HHI", 2, 2, len(code)) + code \
                    + struct.pack(">HH", 0, 0)
                attrs = struct.pack(">HI", code_attr_name, len(code_body)) + code_body
                attr_count = 1
            out += struct.pack(">HHHH", access, self.utf8(name), self.utf8(desc), attr_count)
            out += attrs
        class_attrs = b""
        class_attr_count = 0
        if self.bootstraps:
            payload = struct.pack(">H", len(bootstrap_payloads)) + b"".join(bootstrap_payloads)
            class_attrs += struct.pack(">HI", self.utf8("BootstrapMethods"), len(payload)) + payload
            class_attr_count += 1
        if self.class_signature is not None:
            payload = struct.pack(">H", self.utf8(self.class_signature))
            class_attrs += struct.pack(">HI", self.utf8("Signature"), len(payload)) + payload
            class_attr_count += 1
        out += struct.pack(">H", class_attr_count)
        out += class_attrs
        return bytes(out)


RETURN = b"\xb1"


def write_class(directory, builder, filename=None):
    directory = Path(directory)
    directory.mkdir(parents=True, exist_ok=True)
    name = filename or (builder.internal_name.split("/")[-1].replace("$", "_") + ".class")
    path = directory / name
    path.write_bytes(builder.build())
    return path


def load(directory, filename):
    classes, errors = bc.scan_classes([str(Path(directory) / filename)])
    assert not errors, errors
    return classes[0]


def deterministic_policy(allowlist=(), nano_sites=()):
    return {
        "forbidden_refs": [
            {"owner": "java/lang/System", "name": "nanoTime", "kind": "nanoTime",
             "reason": "nanoTime outside a declared instrumentation owner"},
            {"owner": "java/util/Random", "name": "<init>", "descriptor": "()V",
             "reason": "unseeded java.util.Random constructor"},
        ],
        "nano_time_allowed_sites": [
            {"owner": o, "method": m, "descriptor": d} for (o, m, d) in nano_sites
        ],
        "mutable_globals": {
            "reject_static_final_reference_fields": True,
            "field_allowlist": [
                {"owner": o, "field": f, "descriptor": d, "purpose": "p", "ownership": "o"}
                for (o, f, d) in allowlist
            ],
        },
    }


class MutableGlobalTest(unittest.TestCase):
    def test_exact_field_passes_and_second_field_rejected(self):
        with tempfile.TemporaryDirectory() as tmp:
            b = ClassBuilder("com/example/Owner")
            b.field("allowed", "[I")
            b.field("extra", "Ljava/util/List;")
            b.field("custom", "Ljava/lang/StringBuilder;")
            path = write_class(tmp, b, "Owner.class")
            classes, errors = bc.scan_classes([str(path)])
            self.assertEqual(errors, [])
            policy = deterministic_policy(
                allowlist=[("com.example.Owner", "allowed", "[I")])
            violations = bc.check_deterministic(classes, policy)
            kinds = {v["target"] for v in violations}
            self.assertTrue(any("extra" in t for t in kinds), violations)
            self.assertTrue(any("custom" in t for t in kinds), violations)
            self.assertFalse(any(".allowed:" in t for t in kinds), violations)

    def test_nested_class_does_not_inherit_exemption(self):
        with tempfile.TemporaryDirectory() as tmp:
            b = ClassBuilder("com/example/Owner$Nested")
            b.field("table", "[I")
            path = write_class(tmp, b, "Nested.class")
            classes, errors = bc.scan_classes([str(path)])
            self.assertEqual(errors, [])
            policy = deterministic_policy(
                allowlist=[("com.example.Owner", "table", "[I")])
            violations = bc.check_deterministic(classes, policy)
            self.assertTrue(any("table" in v["target"] for v in violations), violations)

    def test_principled_carveouts_pass(self):
        with tempfile.TemporaryDirectory() as tmp:
            b = ClassBuilder("com/example/Singleton")
            b.field("count", "I")
            b.field("label", "Ljava/lang/String;")
            b.field("INSTANCE", "Lcom/example/Singleton;")
            b.field("Companion", "Lcom/example/Singleton$Companion;")
            path = write_class(tmp, b, "Singleton.class")
            classes, errors = bc.scan_classes([str(path)])
            self.assertEqual(errors, [])
            self.assertEqual(bc.check_deterministic(classes, deterministic_policy()), [])

    def test_stale_allowlist_only_when_scope_requires_consumption(self):
        with tempfile.TemporaryDirectory() as tmp:
            b = ClassBuilder("com/example/Plain")
            path = write_class(tmp, b, "Plain.class")
            classes, _ = bc.scan_classes([str(path)])
            policy = deterministic_policy(
                allowlist=[("com.example.Owner", "allowed", "[I")])
            self.assertEqual(bc.check_deterministic(classes, policy), [])
            stale = bc.check_deterministic(classes, policy, require_allowlist_consumed=True)
            self.assertTrue(any(v["kind"] == "stale-mutable-global-allowlist-entry"
                                for v in stale), stale)

    def test_duplicate_allowlist_record_rejected_by_schema(self):
        policy = deterministic_policy(
            allowlist=[("com.example.Owner", "allowed", "[I"),
                       ("com.example.Owner", "allowed", "[I")])
        errors = bc.validate_policy("deterministic", policy)
        self.assertTrue(any("duplicate" in e for e in errors), errors)


class NanoTimeSiteTest(unittest.TestCase):
    def _owner_with_two_methods(self, tmp):
        b = ClassBuilder("com/example/Owner")
        b.method("measure", "()J",
                 b.invokestatic("java/lang/System", "nanoTime", "()J") + RETURN)
        b.method("branchy", "()J",
                 b.invokestatic("java/lang/System", "nanoTime", "()J") + RETURN)
        return write_class(tmp, b, "Owner.class")

    def test_declared_method_passes_undeclared_method_rejected(self):
        with tempfile.TemporaryDirectory() as tmp:
            path = self._owner_with_two_methods(tmp)
            classes, errors = bc.scan_classes([str(path)])
            self.assertEqual(errors, [])
            policy = deterministic_policy(
                nano_sites=[("com.example.Owner", "measure", "()J")])
            violations = bc.check_deterministic(classes, policy)
            self.assertEqual(len(violations), 1, violations)
            self.assertIn("branchy", violations[0]["message"])
            self.assertEqual(violations[0]["source_member"], "branchy:()J")

    def test_lambda_method_site_is_exact(self):
        with tempfile.TemporaryDirectory() as tmp:
            b = ClassBuilder("com/example/Owner")
            b.method("lambda$run$0", "()J",
                     b.invokestatic("java/lang/System", "nanoTime", "()J") + RETURN)
            path = write_class(tmp, b, "Owner.class")
            classes, _ = bc.scan_classes([str(path)])
            policy = deterministic_policy(
                nano_sites=[("com.example.Owner", "lambda$run$0", "()J")])
            self.assertEqual(bc.check_deterministic(classes, policy), [])


class ClassReferenceTest(unittest.TestCase):
    def test_class_literal_cast_instanceof_and_array_detected(self):
        with tempfile.TemporaryDirectory() as tmp:
            b = ClassBuilder("com/example/Consumer")
            b.method("m", "()Ljava/lang/Object;",
                     b.ldc_class("com/example/Protected") + RETURN)
            b.method("c", "(Ljava/lang/Object;)Ljava/lang/Object;",
                     b.checkcast("com/example/Protected") + RETURN)
            b.method("i", "(Ljava/lang/Object;)Z",
                     b.instanceof_("com/example/Protected") + RETURN)
            b.method("a", "()Ljava/lang/Object;",
                     b.anewarray("com/example/Protected") + RETURN)
            path = write_class(tmp, b, "Consumer.class")
            classes, errors = bc.scan_classes([str(path)])
            self.assertEqual(errors, [])
            violations = bc.check_test_isolation(classes, ["com.example.Protected"])
            self.assertTrue(violations, "class-only references must be detected")
            self.assertTrue(all(v["target"] == "com.example.Protected" for v in violations))

    def test_internal_boundary_detects_class_literal(self):
        with tempfile.TemporaryDirectory() as tmp:
            b = ClassBuilder("com/example/external/Consumer")
            b.method("m", "()Ljava/lang/Object;",
                     b.ldc_class("com/example/protected/Stage") + RETURN)
            path = write_class(tmp, b, "Consumer.class")
            classes, errors = bc.scan_classes([str(path)])
            self.assertEqual(errors, [])
            policy = {"protected_rules": [{
                "rule": "ARCH-009",
                "target_package_prefixes": ["com.example.protected."],
                "allowed_source_packages": ["com.example.protected"],
                "reason": "test",
            }]}
            violations = bc.check_internal_boundaries(classes, policy)
            self.assertTrue(any(v["reference_kind"] == "class" for v in violations), violations)


class ScanIdentityTest(unittest.TestCase):
    def test_conflicting_duplicate_identity_reported(self):
        with tempfile.TemporaryDirectory() as tmp:
            b1 = ClassBuilder("com/example/Dup")
            b1.field("a", "I", ACC_PUBLIC)
            b2 = ClassBuilder("com/example/Dup")
            b2.field("b", "I", ACC_PUBLIC)
            p1 = write_class(Path(tmp) / "one", b1, "Dup.class")
            p2 = write_class(Path(tmp) / "two", b2, "Dup.class")
            classes, errors = bc.scan_classes([str(p1), str(p2)])
            self.assertEqual(len(classes), 1)
            self.assertTrue(any(e["kind"] == "duplicate-binary-identity" for e in errors), errors)

    def test_identical_duplicate_deduplicated(self):
        with tempfile.TemporaryDirectory() as tmp:
            b1 = ClassBuilder("com/example/Dup")
            path = write_class(tmp, b1, "Dup.class")
            classes, errors = bc.scan_classes([str(path), str(path)])
            self.assertEqual(errors, [])
            self.assertEqual(len(classes), 1)

    def test_malformed_classfile_fails_closed(self):
        with tempfile.TemporaryDirectory() as tmp:
            path = Path(tmp) / "Bad.class"
            path.write_bytes(b"not a class")
            _classes, errors = bc.scan_classes([str(path)])
            self.assertTrue(any(e["kind"] == "malformed-classfile" for e in errors))


class CliFailClosedTest(unittest.TestCase):
    def _run(self, args, tmp):
        out = Path(tmp) / "violations.json"
        with contextlib.redirect_stdout(io.StringIO()):
            code = bc.main(args + ["--out", str(out)])
        return code, json.loads(out.read_text(encoding="utf-8"))

    def _classes_file(self, tmp):
        b = ClassBuilder("com/example/Plain")
        path = write_class(tmp, b, "Plain.class")
        classes_file = Path(tmp) / "classes.txt"
        classes_file.write_text(str(path) + "\n", encoding="utf-8")
        return classes_file

    def test_missing_policy_fails(self):
        with tempfile.TemporaryDirectory() as tmp:
            classes_file = self._classes_file(tmp)
            code, violations = self._run(
                ["--check", "deterministic", "--policy", str(Path(tmp) / "nope.json"),
                 "--classes", str(classes_file)], tmp)
            self.assertEqual(code, 1)
            self.assertTrue(any(v["kind"] == "invalid-policy" for v in violations))

    def test_empty_policy_fails(self):
        with tempfile.TemporaryDirectory() as tmp:
            classes_file = self._classes_file(tmp)
            policy = Path(tmp) / "empty.json"
            policy.write_text("{}", encoding="utf-8")
            code, violations = self._run(
                ["--check", "deterministic", "--policy", str(policy),
                 "--classes", str(classes_file)], tmp)
            self.assertEqual(code, 1)
            self.assertTrue(any(v["kind"] == "invalid-policy" for v in violations))

    def test_invalid_json_policy_fails(self):
        with tempfile.TemporaryDirectory() as tmp:
            classes_file = self._classes_file(tmp)
            policy = Path(tmp) / "bad.json"
            policy.write_text("{not json", encoding="utf-8")
            code, violations = self._run(
                ["--check", "internal-boundary", "--policy", str(policy),
                 "--classes", str(classes_file)], tmp)
            self.assertEqual(code, 1)
            self.assertTrue(any(v["kind"] == "invalid-policy" for v in violations))

    def test_unknown_policy_key_fails(self):
        with tempfile.TemporaryDirectory() as tmp:
            classes_file = self._classes_file(tmp)
            policy = deterministic_policy()
            policy["bogus"] = []
            policy_path = Path(tmp) / "policy.json"
            policy_path.write_text(json.dumps(policy), encoding="utf-8")
            code, violations = self._run(
                ["--check", "deterministic", "--policy", str(policy_path),
                 "--classes", str(classes_file)], tmp)
            self.assertEqual(code, 1)
            self.assertTrue(any("unknown deterministic policy key" in v["message"]
                                for v in violations))

    def test_test_isolation_requires_nonempty_forbidden_targets(self):
        with tempfile.TemporaryDirectory() as tmp:
            classes_file = self._classes_file(tmp)
            code, violations = self._run(
                ["--check", "test-isolation", "--classes", str(classes_file)], tmp)
            self.assertEqual(code, 1)
            self.assertTrue(any(v["kind"] == "invalid-policy" for v in violations))
            empty = Path(tmp) / "empty.txt"
            empty.write_text("\n", encoding="utf-8")
            code, violations = self._run(
                ["--check", "test-isolation", "--forbidden-targets", str(empty),
                 "--classes", str(classes_file)], tmp)
            self.assertEqual(code, 1)
            self.assertTrue(any(v["kind"] == "invalid-policy" for v in violations))

    def test_test_isolation_rejects_policy_argument(self):
        with tempfile.TemporaryDirectory() as tmp:
            classes_file = self._classes_file(tmp)
            targets = Path(tmp) / "targets.txt"
            targets.write_text("com.example.Helper\n", encoding="utf-8")
            code, violations = self._run(
                ["--check", "test-isolation", "--policy", "{}",
                 "--forbidden-targets", str(targets),
                 "--classes", str(classes_file)], tmp)
            self.assertEqual(code, 1)
            self.assertTrue(any("takes no --policy" in v["message"] for v in violations))

    def test_unknown_check_selector_fails(self):
        with tempfile.TemporaryDirectory() as tmp:
            classes_file = self._classes_file(tmp)
            with self.assertRaises(SystemExit):
                bc.main(["--check", "bogus", "--classes", str(classes_file)])


if __name__ == "__main__":
    unittest.main()
