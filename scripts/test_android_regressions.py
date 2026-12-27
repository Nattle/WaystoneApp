"""A crashed/empty/ignored instrumentation run must never become release evidence."""
import importlib.util
from pathlib import Path
import unittest

spec = importlib.util.spec_from_file_location("android_regressions", Path(__file__).with_name("android-regressions.py"))
regressions = importlib.util.module_from_spec(spec)
spec.loader.exec_module(regressions)


class InstrumentationResultTest(unittest.TestCase):
    def test_accepts_successful_nonempty_run(self):
        regressions.assert_instrumentation_passed("INSTRUMENTATION_RESULT: stream=\nOK (15 tests)\n")
        regressions.assert_instrumentation_passed("OK (1 test)\n")

    def test_rejects_crash_failure_or_no_tests(self):
        for output in ("OK (0 tests)", "INSTRUMENTATION_FAILED", "OK (5 tests)\nProcess crashed.",
                       "FAILURES!!!\nTests run: 3, Failures: 1", "INSTRUMENTATION_CODE: -1", "OK (1 test)\nINSTRUMENTATION_ABORTED", "INSTRUMENTATION_STATUS_CODE: -4\nOK (1 test)", "INSTRUMENTATION_STATUS_CODE: -3\nOK (1 test)"):
            with self.subTest(output=output), self.assertRaises(RuntimeError):
                regressions.assert_instrumentation_passed(output)


if __name__ == "__main__":
    unittest.main()
