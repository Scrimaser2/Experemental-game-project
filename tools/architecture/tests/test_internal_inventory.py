"""Unit tests for the Kotlin internal-declaration inventory scanner."""

import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent.parent))

import internal_inventory as ii


def scan(text):
    package, internal_types, counts, members = ii.scan_source(text)
    return package, internal_types, counts, members


class InternalTypeFormsTest(unittest.TestCase):
    def test_plain_and_reordered_modifiers(self):
        _pkg, types, _c, _m = scan(
            "package com.example\n"
            "internal class Plain\n"
            "internal open class OpenOne\n"
            "internal sealed class SealedOne\n"
            "sealed internal class SealedTwo\n"
            "internal abstract class AbstractOne\n")
        self.assertEqual(types, [
            "com.example.Plain", "com.example.OpenOne", "com.example.SealedOne",
            "com.example.SealedTwo", "com.example.AbstractOne"])

    def test_interface_enum_value_and_fun_interface(self):
        _pkg, types, _c, _m = scan(
            "package com.example\n"
            "internal interface Contract\n"
            "internal enum class Choice { A, B }\n"
            "internal value class Ident(val raw: Int)\n"
            "internal fun interface Factory\n")
        self.assertEqual(types, [
            "com.example.Contract", "com.example.Choice",
            "com.example.Ident", "com.example.Factory"])

    def test_annotated_and_multiline_declarations(self):
        _pkg, types, _c, _m = scan(
            "package com.example\n"
            "@Deprecated(\"internal class Fake\")\n"
            "internal\ndata class Annotated\n")
        self.assertEqual(types, ["com.example.Annotated"])

    def test_nested_types_use_binary_names(self):
        _pkg, types, _c, _m = scan(
            "package com.example\n"
            "public class Outer {\n"
            "  internal data class Inner\n"
            "  internal class DeeperOuter {\n"
            "    internal class DeepInner\n"
            "  }\n"
            "}\n"
            "internal class TopLevel {\n"
            "  class PublicNested\n"
            "  internal object NestedObject\n"
            "}\n")
        self.assertEqual(types, [
            "com.example.Outer$Inner",
            "com.example.Outer$DeeperOuter",
            "com.example.Outer$DeeperOuter$DeepInner",
            "com.example.TopLevel",
            "com.example.TopLevel$NestedObject"])

    def test_comments_and_strings_are_ignored(self):
        _pkg, types, _c, _m = scan(
            "package com.example\n"
            "// internal class Commented\n"
            "/* internal class Blocked /* nested */ still comment */\n"
            "internal class Real {\n"
            "  val text = \"internal class InString\"\n"
            "  val braces = \"}{{\"\n"
            "}\n")
        self.assertEqual(types, ["com.example.Real"])

    def test_package_derived_from_declaration_not_path(self):
        package, types, _c, _m = scan(
            "package com.other.deep\ninternal class Thing\n")
        self.assertEqual(package, "com.other.deep")
        self.assertEqual(types, ["com.other.deep.Thing"])

    def test_internal_members_are_classified_not_types(self):
        _pkg, types, counts, members = scan(
            "package com.example\n"
            "internal object Api {\n"
            "  internal fun compute(): Int = 1\n"
            "  internal val label: String = \"x\"\n"
            "}\n"
            "internal fun topLevel(): Int = 2\n")
        self.assertEqual(types, ["com.example.Api"])
        self.assertEqual(counts["fun"], 2)
        self.assertEqual(counts["val"], 1)
        self.assertIn("compute", members)
        self.assertIn("topLevel", members)

    def test_public_types_are_not_recorded_as_internal(self):
        _pkg, types, _c, _m = scan(
            "package com.example\n"
            "public class Shown\n"
            "open class AlsoShown\n"
            "internal class Hidden\n")
        self.assertEqual(types, ["com.example.Hidden"])

    def test_companion_and_object_forms(self):
        text = (
            "package com.example\n"
            "class Outer {\n"
            "  companion object Factory\n"
            "  internal object Registry\n"
            "}\n"
            "internal data object Singleton\n")
        _pkg, types, _c, _m = scan(text)
        self.assertIn("com.example.Outer$Registry", types)
        self.assertIn("com.example.Singleton", types)
        # A named companion object is recorded with its binary name; its
        # visibility follows the outer class unless marked internal.
        tokens = ii.tokenize(ii.strip_comments_and_literals(text))
        records = ii.parse_internal_types(tokens, "com.example")
        factory = [r for r in records if r["fqcn"] == "com.example.Outer$Factory"]
        self.assertEqual(len(factory), 1)
        self.assertFalse(factory[0]["internal"])

    def test_internal_open_failure_class_form(self):
        # The production shape previously missed by the line regex.
        _pkg, types, _c, _m = scan(
            "package com.example.generation\n"
            "internal open class LakeEquilibriumFailure(message: String) : Exception(message)\n")
        self.assertEqual(types, ["com.example.generation.LakeEquilibriumFailure"])


if __name__ == "__main__":
    unittest.main()
