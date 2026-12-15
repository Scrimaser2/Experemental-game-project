import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import module_resolution_check as mrc


POLICY = {
    "modules": {"core": [], "app": ["core", "testhelpers"], "rendering": ["core"]},
    "test_only_groups": ["org.junit.jupiter"],
    "graphics_groups": ["com.badlogicgames.gdx"],
    "root_entries": ["core", "settings.gradle"],
}


class ModuleResolutionTest(unittest.TestCase):
    def test_allowed_direction_and_clean_classpath_accepted(self):
        doc = {"module": "app", "resolved_projects": [":app", ":core"],
               "resolved_modules": [{"group": "com.example", "name": "lib"}]}
        self.assertEqual([], mrc.check_components(doc, POLICY))

    def test_forbidden_research_project_rejected(self):
        doc = {"module": "core", "resolved_projects": [":core", ":research"],
               "resolved_modules": []}
        violations = mrc.check_components(doc, POLICY)
        self.assertTrue(any(v["kind"] == "forbidden-resolved-project" for v in violations))

    def test_transitive_test_artifact_rejected(self):
        doc = {"module": "app", "resolved_projects": [":core", ":testhelpers"],
               "resolved_modules": [{"group": "org.junit.jupiter", "name": "junit-jupiter"}]}
        violations = mrc.check_components(doc, POLICY)
        self.assertTrue(any(v["rule"] == "ARCH-012" for v in violations))

    def test_graphics_artifact_only_rejected_when_graphics_free(self):
        doc = {"module": "app", "resolved_projects": [], "graphics_free": True,
               "resolved_modules": [{"group": "com.badlogicgames.gdx", "name": "gdx"}]}
        self.assertTrue(any(v["rule"] == "ARCH-016" for v in mrc.check_components(doc, POLICY)))
        doc["graphics_free"] = False
        self.assertEqual([], mrc.check_components(doc, POLICY))

    def test_root_layout(self):
        import tempfile
        with tempfile.TemporaryDirectory() as tmp:
            Path(tmp, "core").mkdir()
            Path(tmp, "settings.gradle").write_text("", encoding="utf-8")
            Path(tmp, ".DS_Store").write_text("", encoding="utf-8")
            self.assertEqual([], mrc.check_layout(tmp, POLICY))
            Path(tmp, "bogus-entry").write_text("", encoding="utf-8")
            violations = mrc.check_layout(tmp, POLICY)
            self.assertEqual(1, len(violations))
            self.assertEqual("bogus-entry", violations[0]["target"])


if __name__ == "__main__":
    unittest.main()
