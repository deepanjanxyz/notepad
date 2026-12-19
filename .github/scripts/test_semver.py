#!/usr/bin/env python3
import unittest

import semver


class ParseTest(unittest.TestCase):
    def test_project_names_are_versions(self):
        for name in ("1.2.0.PoC", "1.3.0-alpha02", "1.3.0-rc1", "1.3.0", "1.2.0--rc1", "1.2.0+build.7"):
            with self.subTest(name=name):
                self.assertIsNotNone(semver.parse(name))

    def test_malformed_names_are_rejected(self):
        for name in ("1.2.3garbage", "1.2.3..", "1.2.3-", "nightly", ""):
            with self.subTest(name=name):
                self.assertIsNone(semver.parse(name))

    def test_build_metadata_does_not_change_precedence(self):
        self.assertEqual(semver.compare("1.2.0+build.7", "1.2.0"), 0)
        self.assertGreater(semver.compare("1.2.0+build.7", "1.2.0-rc1"), 0)

    def test_pre_release_sorts_below_release(self):
        self.assertLess(semver.compare("1.3.0-rc1", "1.3.0"), 0)
        self.assertLess(semver.compare("1.3.0-alpha02", "1.3.0-rc1"), 0)


class ValidateTest(unittest.TestCase):
    def test_accepts_plain_names(self):
        semver.validate("1.3.0")
        semver.validate("1.2.0.PoC")

    def test_rejects_v_prefix(self):
        with self.assertRaises(ValueError):
            semver.validate("v1.3.0")


if __name__ == "__main__":
    unittest.main()
