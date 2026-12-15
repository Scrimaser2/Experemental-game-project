#!/usr/bin/env python3
"""Classfile-level architecture checks (ARCH-003/009/012/015/017/025).

Parses JVM class files directly (constant pool member references, field and
method descriptors, generic Signature attributes, access flags) so that the
checks are member-aware instead of depending on `javap` text layout.

Every check is driven by a small JSON policy file supplied by the Gradle
task that selects the scope; the same tool and policy machinery evaluate
production classes and compiled negative/positive fixtures.

Exit status is 1 when any violation is found (or the scope is empty /
malformed), 0 otherwise. Findings are JSON-lines on stdout and are also
written to --out when supplied.
"""

import argparse
import json
import re
import struct
import sys
from pathlib import Path

# Access flags
ACC_PUBLIC = 0x0001
ACC_STATIC = 0x0008
ACC_FINAL = 0x0010
ACC_SYNTHETIC = 0x1000


class ClassFile:
    def __init__(self, path):
        self.path = str(path)
        data = Path(path).read_bytes()
        if len(data) < 10 or data[:4] != b"\xca\xfe\xba\xbe":
            raise ValueError(f"not a class file: {path}")
        self.data = data
        pos = 8  # magic + minor + major
        (cp_count,) = struct.unpack_from(">H", data, pos)
        pos += 2
        self.utf8 = {}
        self.classes = {}  # cp index -> internal name
        self.refs = []  # (kind, owner_internal, name, descriptor)
        self._cp_raw = {}
        i = 1
        while i < cp_count:
            tag = data[pos]
            pos += 1
            if tag == 1:
                (length,) = struct.unpack_from(">H", data, pos)
                pos += 2
                self.utf8[i] = data[pos:pos + length].decode("utf-8", "replace")
                pos += length
            elif tag in (7, 8, 16, 19, 20):
                (idx,) = struct.unpack_from(">H", data, pos)
                pos += 2
                self._cp_raw[i] = (tag, idx)
                if tag == 7:
                    self.classes[i] = idx
            elif tag in (9, 10, 11, 12, 17, 18):
                a, b = struct.unpack_from(">HH", data, pos)
                pos += 4
                self._cp_raw[i] = (tag, a, b)
            elif tag == 15:
                pos += 3
                self._cp_raw[i] = (tag,)
            elif tag in (3, 4):
                pos += 4
                self._cp_raw[i] = (tag,)
            elif tag in (5, 6):
                pos += 8
                self._cp_raw[i] = (tag,)
                i += 1  # long/double occupy two slots
            else:
                raise ValueError(f"unknown constant pool tag {tag} in {path} at {i}")
            i += 1
        # Resolve class names and member references.
        for idx in self.classes:
            self.classes[idx] = self.utf8.get(self.classes[idx], "")
        for idx, entry in self._cp_raw.items():
            if entry[0] in (9, 10, 11):
                _, class_idx, nat_idx = entry
                owner = self.classes.get(class_idx, "")
                name, desc = self._nat(nat_idx)
                kind = {9: "field", 10: "method", 11: "interface-method"}[entry[0]]
                self.refs.append((kind, owner, name, desc))
        (self.access, self.this_class, self.super_class) = struct.unpack_from(">HHH", data, pos)
        pos += 6
        (iface_count,) = struct.unpack_from(">H", data, pos)
        pos += 2
        self.interfaces = []
        for _ in range(iface_count):
            (iface_idx,) = struct.unpack_from(">H", data, pos)
            pos += 2
            self.interfaces.append(iface_idx)
        self.fqcn = self.classes.get(self.this_class, "").replace("/", ".")
        self.fields = []
        pos = self._members(data, pos, "field")
        self.methods = []
        pos = self._members(data, pos, "method")
        self.class_signature = None
        (attr_count,) = struct.unpack_from(">H", data, pos)
        pos += 2
        for _ in range(attr_count):
            name_idx, length = struct.unpack_from(">HI", data, pos)
            pos += 6
            if self.utf8.get(name_idx) == "Signature":
                (sig_idx,) = struct.unpack_from(">H", data, pos)
                self.class_signature = self.utf8.get(sig_idx)
            pos += length

    def _nat(self, nat_idx):
        entry = self._cp_raw.get(nat_idx)
        if not entry or entry[0] != 12:
            return "", ""
        _, name_idx, desc_idx = entry
        return self.utf8.get(name_idx, ""), self.utf8.get(desc_idx, "")

    def _members(self, data, pos, kind):
        (count,) = struct.unpack_from(">H", data, pos)
        pos += 2
        out = self.fields if kind == "field" else self.methods
        for _ in range(count):
            access, name_idx, desc_idx, attr_count = struct.unpack_from(">HHHH", data, pos)
            pos += 8
            signature = None
            for _ in range(attr_count):
                aname_idx, length = struct.unpack_from(">HI", data, pos)
                pos += 6
                if self.utf8.get(aname_idx) == "Signature":
                    (sig_idx,) = struct.unpack_from(">H", data, pos)
                    signature = self.utf8.get(sig_idx)
                pos += length
            out.append({
                "access": access, "name": self.utf8.get(name_idx, ""),
                "descriptor": self.utf8.get(desc_idx, ""), "signature": signature,
            })
        return pos


def dotted(internal_name):
    return internal_name.replace("/", ".")


def descriptor_types(descriptor):
    """Internal names of object/array component types in a descriptor."""
    return re.findall(r"L([^;]+);", descriptor or "")


def signature_types(signature):
    # Generic signatures nest type arguments: Lowner<...Ltarget<...;>;>; —
    # an internal name ends at '<' or ';', not at the first ';' in the text.
    return re.findall(r"L([A-Za-z0-9_/$]+)[;<]", signature or "")


def package_of(fqcn):
    return fqcn.rsplit(".", 1)[0] if "." in fqcn else ""


def top_level_of(fqcn):
    return fqcn.split("$", 1)[0]


def scan_classes(files):
    classes = []
    errors = []
    for f in files:
        try:
            classes.append(ClassFile(f))
        except Exception as exc:  # malformed input must fail closed
            errors.append({"kind": "malformed-classfile", "path": str(f), "message": str(exc)})
    return classes, errors


# ---------------------------------------------------------------------------
# ARCH-015 deterministic kernel inputs
# ---------------------------------------------------------------------------

def check_deterministic(classes, policy):
    violations = []
    forbidden = policy.get("forbidden_refs", [])
    # Each entry: {"owner": internal, "name": ..., "descriptor": ... optional,
    #              "kind": "always"|"nanoTime", "rule": ..., "reason": ...}
    nano_allow = {c.replace(".", "/") for c in policy.get("nano_time_allowed_classes", [])}
    nano_allow_top = {c.split("$", 1)[0] for c in nano_allow}
    mutable_policy = policy.get("mutable_globals", {})
    for cls in classes:
        for kind, owner, name, desc in cls.refs:
            for entry in forbidden:
                if owner != entry["owner"]:
                    continue
                if entry.get("name") not in (None, "*", name):
                    continue
                if entry.get("descriptor") and entry["descriptor"] != desc:
                    continue
                if entry.get("kind") == "nanoTime" and (
                        cls.this_class_name() in nano_allow
                        or cls.this_class_name().split("$", 1)[0] in nano_allow_top):
                    continue
                violations.append({
                    "rule": entry.get("rule", "ARCH-015"), "kind": "nondeterministic-input",
                    "source_class": cls.fqcn, "target": f"{dotted(owner)}.{name}{desc}",
                    "reference_kind": kind,
                    "message": f"ARCH-015 deterministic kernel {cls.fqcn} references "
                               f"{entry.get('reason', 'nondeterministic input')} {dotted(owner)}.{name}{desc}",
                })
        if mutable_policy:
            for field in cls.fields:
                if field["access"] & ACC_STATIC and not (field["access"] & ACC_FINAL) \
                        and not (field["access"] & ACC_SYNTHETIC):
                    violations.append({
                        "rule": "ARCH-015", "kind": "mutable-static-field",
                        "source_class": cls.fqcn,
                        "target": f"{cls.fqcn}.{field['name']}:{field['descriptor']}",
                        "message": f"ARCH-015 kernel class {cls.fqcn} declares mutable static field "
                                   f"{field['name']}:{field['descriptor']}",
                    })
                elif mutable_policy.get("reject_static_final_mutable") \
                        and (field["access"] & ACC_STATIC) and (field["access"] & ACC_FINAL) \
                        and not (field["access"] & ACC_SYNTHETIC):
                    desc = field["descriptor"]
                    mutable_types = tuple(mutable_policy.get("mutable_type_prefixes", []))
                    is_mutable = desc.startswith("[") or any(
                        t.startswith(p) for t in descriptor_types(desc) for p in mutable_types)
                    allow_top = {a.split("$", 1)[0] for a in policy.get("mutable_global_allowlist", [])}
                    if is_mutable and cls.fqcn not in policy.get("mutable_global_allowlist", []) \
                            and top_level_of(cls.fqcn) not in allow_top \
                            and cls.fqcn.split("$", 1)[0] not in allow_top:
                        violations.append({
                            "rule": "ARCH-015", "kind": "static-final-mutable-global",
                            "source_class": cls.fqcn,
                            "target": f"{cls.fqcn}.{field['name']}:{field['descriptor']}",
                            "message": f"ARCH-015 kernel class {cls.fqcn} declares static final mutable "
                                       f"global {field['name']}:{field['descriptor']} without documented ownership",
                        })
    return violations


def _this_name(self):
    return self.classes.get(self.this_class, "")


ClassFile.this_class_name = _this_name


# ---------------------------------------------------------------------------
# ARCH-009 internal implementation API boundaries + signature leakage
# ---------------------------------------------------------------------------

def declared_type_refs(cls):
    """Type references from declared members/superclass/interfaces.

    A field of a protected type creates no constant-pool member reference
    unless it is accessed, so boundary checks must also consider the types
    named in member descriptors and generic signatures (as jdeps does).
    """
    out = []
    super_name = cls.classes.get(cls.super_class, "")
    if super_name:
        out.append((super_name, "<superclass>"))
    for iface_idx in getattr(cls, "interfaces", []):
        name = cls.classes.get(iface_idx, "")
        if name:
            out.append((name, "<interface>"))
    for member in cls.fields + cls.methods:
        for internal in descriptor_types(member["descriptor"]) + signature_types(member["signature"]):
            out.append((internal, f"{member['name']}:{member['descriptor']}"))
    return out


def check_internal_boundaries(classes, policy):
    violations = []
    rules = policy.get("protected_rules", [])
    seen_findings = set()
    for cls in classes:
        src_pkg = package_of(cls.fqcn)
        src_top = top_level_of(cls.fqcn)
        all_refs = [(kind, owner, name, desc) for kind, owner, name, desc in cls.refs]
        all_refs += [("type", owner, member, "") for owner, member in declared_type_refs(cls)]
        for kind, owner, name, desc in all_refs:
            target = dotted(owner)
            for rule in rules:
                targets = rule.get("target_classes", [])
                prefixes = rule.get("target_package_prefixes", [])
                excluded_targets = set(rule.get("exclude_target_classes", []))
                if top_level_of(target) in excluded_targets:
                    continue
                matched = top_level_of(target) in targets or \
                    any(target.startswith(p) for p in prefixes) or \
                    any(top_level_of(target) == t for t in targets)
                if not matched:
                    continue
                if src_top in rule.get("forbidden_source_classes", []):
                    violations.append({
                        "rule": rule.get("rule", "ARCH-009"), "kind": "internal-boundary-access",
                        "source_class": cls.fqcn, "target": target,
                        "member": f"{name}{desc}", "reference_kind": kind,
                        "message": f"[{rule.get('rule','ARCH-009')}] {cls.fqcn} accesses protected "
                                   f"implementation {target}.{name}{desc} ({rule.get('reason', 'internal implementation boundary')})",
                    })
                    continue
                if rule.get("exclude_classes") and src_top in rule["exclude_classes"]:
                    continue
                if package_of(target) == src_pkg and rule.get("allow_same_package", True):
                    continue
                allowed_pkgs = rule.get("allowed_source_packages", [])
                allowed_classes = set(rule.get("allowed_source_classes", []))
                in_allowed_pkg = any(src_pkg == p or src_pkg.startswith(p + ".") for p in allowed_pkgs)
                if in_allowed_pkg or src_top in allowed_classes:
                    continue
                if rule.get("allowed_target_owners") and top_level_of(target) is None:
                    continue
                violations.append({
                    "rule": rule.get("rule", "ARCH-009"), "kind": "internal-boundary-access",
                    "source_class": cls.fqcn, "target": target,
                    "member": f"{name}{desc}", "reference_kind": kind,
                    "message": f"[{rule.get('rule','ARCH-009')}] {cls.fqcn} accesses protected "
                               f"implementation {target}.{name}{desc} outside its owning scope "
                               f"({rule.get('reason', 'internal implementation boundary')})",
                })
        # Public signature leakage: a public member of a non-protected class
        # must not expose a protected implementation type in its descriptor
        # or generic signature.
        for rule in rules:
            if not rule.get("check_public_signatures"):
                continue
            targets = set(rule.get("target_classes", []))
            prefixes = rule.get("target_package_prefixes", [])
            excluded = set(rule.get("exclude_target_classes", []))
            def exposed(internal):
                t = dotted(internal)
                if top_level_of(t) in excluded:
                    return False
                return top_level_of(t) in targets or any(t.startswith(p) for p in prefixes)
            members = [(m["name"], m["descriptor"], m["signature"]) for m in cls.fields if m["access"] & ACC_PUBLIC]
            members += [(m["name"], m["descriptor"], m["signature"]) for m in cls.methods if m["access"] & ACC_PUBLIC]
            # Only documented public entrypoints (classes outside the
            # protected family itself) can leak a protected type: members of
            # protected implementation classes referencing their own family
            # are intra-boundary collaboration, not leakage (Kotlin internal
            # classes are JVM-public, so self-family signatures are normal).
            src_is_protected = (top_level_of(cls.fqcn) in targets or
                                any(cls.fqcn.startswith(p) for p in prefixes)) \
                and top_level_of(cls.fqcn) not in excluded
            # Signatures *within* the owning collaboration are internal
            # wiring, not leakage; leakage is exposure to a class outside
            # the owning scope. Forbidden publication sources are checked
            # by the reference rule above and by this signature rule.
            src_in_owner_scope = any(
                package_of(cls.fqcn) == p or package_of(cls.fqcn).startswith(p + ".")
                for p in rule.get("allowed_source_packages", [])) \
                and top_level_of(cls.fqcn) not in rule.get("forbidden_source_classes", [])
            if src_is_protected or src_in_owner_scope:
                continue
            for mname, desc, sig in members:
                for internal in descriptor_types(desc) + signature_types(sig):
                    if exposed(internal) and dotted(internal) != cls.fqcn:
                        violations.append({
                            "rule": rule.get("rule", "ARCH-009"), "kind": "internal-signature-leakage",
                            "source_class": cls.fqcn, "target": dotted(internal),
                            "member": f"{mname}:{desc}",
                            "message": f"[{rule.get('rule','ARCH-009')}] public member {cls.fqcn}.{mname} "
                                       f"exposes protected implementation type {dotted(internal)}",
                        })
    unique = []
    seen_keys = set()
    for v in violations:
        key = (v.get("rule"), v.get("kind"), v.get("source_class"), v.get("target"), v.get("member"))
        if key not in seen_keys:
            seen_keys.add(key)
            unique.append(v)
    return unique


# ---------------------------------------------------------------------------
# ARCH-012 production excludes test helpers
# ---------------------------------------------------------------------------

def check_test_isolation(classes, forbidden_targets):
    violations = []
    forbidden = set(forbidden_targets)
    forbidden_top = {top_level_of(t) for t in forbidden}
    for cls in classes:
        refs = [(kind, owner, name, desc) for kind, owner, name, desc in cls.refs]
        refs += [("type", owner, member, "") for owner, member in declared_type_refs(cls)]
        for kind, owner, name, desc in refs:
            target = dotted(owner)
            if target in forbidden or top_level_of(target) in forbidden_top:
                violations.append({
                    "rule": "ARCH-012", "kind": "test-helper-reference",
                    "source_class": cls.fqcn, "target": target, "member": f"{name}{desc}",
                    "reference_kind": kind,
                    "message": f"ARCH-012 production class {cls.fqcn} references test/verification-only "
                               f"class {target}.{name}{desc}",
                })
    return violations


# ---------------------------------------------------------------------------
# ARCH-003/017/025 public signature platform leakage
# ---------------------------------------------------------------------------

def check_public_signatures(classes, policy):
    violations = []
    prefixes = policy.get("forbidden_type_prefixes", [])
    for cls in classes:
        for member_kind, members in (("field", cls.fields), ("method", cls.methods)):
            for m in members:
                if not (m["access"] & ACC_PUBLIC):
                    continue
                seen = set()
                for internal in descriptor_types(m["descriptor"]) + signature_types(m["signature"]):
                    t = dotted(internal)
                    if t in seen:
                        continue
                    seen.add(t)
                    if any(t.startswith(p) for p in prefixes):
                        violations.append({
                            "rule": policy.get("rule", "ARCH-003"), "kind": "platform-signature-leakage",
                            "source_class": cls.fqcn, "target": t,
                            "member": f"{m['name']}:{m['descriptor']}",
                            "reference_kind": member_kind,
                            "message": f"[{policy.get('rule','ARCH-003')}] public {member_kind} {cls.fqcn}.{m['name']} "
                                       f"exposes forbidden type {t} ({policy.get('reason','platform leakage into contract')})",
                        })
        if cls.class_signature:
            for internal in signature_types(cls.class_signature):
                t = dotted(internal)
                if any(t.startswith(p) for p in prefixes) and t != cls.fqcn:
                    violations.append({
                        "rule": policy.get("rule", "ARCH-003"), "kind": "platform-signature-leakage",
                        "source_class": cls.fqcn, "target": t, "member": "<class signature>",
                        "message": f"[{policy.get('rule','ARCH-003')}] class signature of {cls.fqcn} exposes forbidden type {t}",
                    })
        # Inherited interfaces/superclass are covered by reference checks in
        # the internal-boundary and test-isolation modes; also record direct
        # superclass/interface leakage here when it targets a forbidden prefix.
        super_name = dotted(cls.classes.get(cls.super_class, ""))
        if super_name and any(super_name.startswith(p) for p in prefixes):
            violations.append({
                "rule": policy.get("rule", "ARCH-025"), "kind": "platform-superclass-leakage",
                "source_class": cls.fqcn, "target": super_name, "member": "<superclass>",
                "message": f"[ARCH-025] {cls.fqcn} extends forbidden platform/adapter type {super_name}",
            })
    return violations


def main(argv=None):
    parser = argparse.ArgumentParser(description="Classfile architecture checks")
    parser.add_argument("--check", required=True,
                        choices=["deterministic", "internal-boundary", "test-isolation", "public-signature"],
                        help="which policy check to run")
    parser.add_argument("--policy", required=True, help="JSON policy file")
    parser.add_argument("--forbidden-targets", help="test-isolation: file with one forbidden fqcn per line")
    parser.add_argument("--classes", required=True, help="file with one .class path per line")
    parser.add_argument("--out", help="optional output file for JSON findings")
    args = parser.parse_args(argv)

    class_paths = [l.strip() for l in Path(args.classes).read_text(encoding="utf-8").splitlines() if l.strip()]
    violations = []
    if not class_paths:
        violations.append({"rule": "ARCH-CHECK", "kind": "empty-scope",
                           "message": f"{args.check} analysis scope is empty"})
    classes, errors = scan_classes(class_paths)
    violations.extend(errors)
    policy = json.loads(Path(args.policy).read_text(encoding="utf-8")) if Path(args.policy).exists() else {}
    if class_paths and not classes and not errors:
        violations.append({"rule": "ARCH-CHECK", "kind": "empty-scope", "message": "no class could be parsed"})

    if args.check == "deterministic":
        violations += check_deterministic(classes, policy)
    elif args.check == "internal-boundary":
        violations += check_internal_boundaries(classes, policy)
    elif args.check == "public-signature":
        violations += check_public_signatures(classes, policy)
    elif args.check == "test-isolation":
        targets = []
        if args.forbidden_targets:
            targets = [l.strip() for l in Path(args.forbidden_targets).read_text(encoding="utf-8").splitlines() if l.strip()]
        violations += check_test_isolation(classes, targets)

    violations.sort(key=lambda v: json.dumps(v, sort_keys=True))
    if args.out:
        Path(args.out).write_text(json.dumps(violations, indent=2) + "\n", encoding="utf-8")
    for v in violations:
        print(json.dumps(v, sort_keys=True))
    print(f"{args.check}: scanned {len(classes)} classes, {len(violations)} violations")
    return 1 if violations else 0


if __name__ == "__main__":
    sys.exit(main())
