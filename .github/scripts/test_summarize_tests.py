import tempfile
from pathlib import Path
import unittest

from summarize_tests import summarize, render


class TestSummaryTest(unittest.TestCase):
    def test_unit_reports_are_counted_once_and_release_reports_are_excluded(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            for module, task, tests, time in (
                ("core/ai", "testDebugUnitTest", 3, 1.25),
                ("app", "testDebugUnitTest", 2, 2.5),
                ("build-logic", "test", 5, 3),
                ("app", "testReleaseUnitTest", 99, 99),
            ):
                report = root / module / "build/test-results" / task / "TEST-sample.xml"
                report.parent.mkdir(parents=True)
                issues = 1 if module == "app" and task == "testDebugUnitTest" else 0
                report.write_text(f'<testsuite tests="{tests}" failures="{issues}" errors="{issues}" skipped="{issues}" time="{time}"/>')
            modules = summarize(root)
            self.assertEqual({":core:ai", ":app", ":build-logic"}, set(modules))
            self.assertEqual(10, sum(row["tests"] for row in modules.values()))
            self.assertIn("| **Total** | 10 | 2 | 1 | 6.75 |", render(modules))

    def test_missing_reports_explain_an_earlier_compilation_failure(self):
        with tempfile.TemporaryDirectory() as directory:
            self.assertIn("No reports produced", render(summarize(Path(directory))))


if __name__ == "__main__":
    unittest.main()
