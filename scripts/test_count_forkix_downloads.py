#!/usr/bin/env python3
import unittest

from count_forkix_downloads import count_downloads_since, is_counted_release, parse_version


class CountForkixDownloadsTest(unittest.TestCase):
    def test_parse_version_accepts_v_prefix(self):
        self.assertEqual(parse_version("v1.0.14"), (1, 0, 14))
        self.assertEqual(parse_version("1.0.14"), (1, 0, 14))

    def test_counts_baseline_and_newer_tags_only(self):
        self.assertFalse(is_counted_release("v1.0.13"))
        self.assertTrue(is_counted_release("v1.0.14"))
        self.assertTrue(is_counted_release("v1.0.15"))
        self.assertTrue(is_counted_release("v1.1.0"))

    def test_sums_asset_downloads_from_baseline(self):
        releases = [
            {
                "tag_name": "v1.0.13",
                "draft": False,
                "assets": [{"download_count": 5}, {"download_count": 3}],
            },
            {
                "tag_name": "v1.0.14",
                "draft": False,
                "assets": [{"download_count": 2}, {"download_count": 1}],
            },
            {
                "tag_name": "v1.0.15",
                "draft": False,
                "assets": [{"download_count": 4}],
            },
            {
                "tag_name": "v1.0.16",
                "draft": True,
                "assets": [{"download_count": 9}],
            },
        ]
        self.assertEqual(count_downloads_since(releases), 7)


if __name__ == "__main__":
    unittest.main()
