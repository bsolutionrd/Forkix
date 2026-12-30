#!/usr/bin/env python3
import unittest

from count_forkix_downloads import count_total_downloads, is_apk_asset


class CountForkixDownloadsTest(unittest.TestCase):
    def test_apk_assets_are_detected_by_extension(self):
        self.assertTrue(is_apk_asset({"name": "FORKIX-release.apk"}))
        self.assertTrue(is_apk_asset({"name": "FORKIX-debug.APK"}))
        self.assertFalse(is_apk_asset({"name": "notes.txt"}))

    def test_sums_all_apk_downloads_from_every_release(self):
        releases = [
            {
                "tag_name": "v1.0.8",
                "draft": False,
                "assets": [
                    {"name": "FORKIX-release.apk", "download_count": 5},
                    {"name": "FORKIX-debug.apk", "download_count": 3},
                    {"name": "checksums.txt", "download_count": 9},
                ],
            },
            {
                "tag_name": "v1.0.14",
                "draft": False,
                "assets": [
                    {"name": "FORKIX-release.apk", "download_count": 2},
                    {"name": "FORKIX-debug.apk", "download_count": 1},
                ],
            },
            {
                "tag_name": "v1.1.3",
                "draft": False,
                "assets": [{"name": "FORKIX-release.apk", "download_count": 4}],
            },
            {
                "tag_name": "v1.1.4",
                "draft": True,
                "assets": [{"name": "FORKIX-release.apk", "download_count": 9}],
            },
        ]
        self.assertEqual(count_total_downloads(releases), 15)


if __name__ == "__main__":
    unittest.main()
