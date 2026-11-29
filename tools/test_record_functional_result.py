import unittest

from record_functional_result import set_result


class FunctionalReportTest(unittest.TestCase):
    def test_one_passing_case_does_not_mark_unrun_cases_as_passed(self):
        report = {'module_sha256': 'same', 'cases': {'playback': {'status': 'not_run'}, 'download': {'status': 'not_run'}}}
        set_result(report, 'same', 'playback', {'status': 'passed', 'detail': 'Observed playback'})
        self.assertEqual('passed', report['cases']['playback']['status'])
        self.assertEqual('not_run', report['cases']['download']['status'])

    def test_results_from_another_apk_are_rejected(self):
        report = {'module_sha256': 'before', 'cases': {'playback': {'status': 'not_run'}}}
        with self.assertRaises(ValueError):
            set_result(report, 'after', 'playback', {'status': 'passed'})
        self.assertEqual('not_run', report['cases']['playback']['status'])


if __name__ == '__main__':
    unittest.main()
