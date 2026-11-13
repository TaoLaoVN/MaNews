"""Offline tests for feed title cleaning."""
import unittest

from datetime import datetime, timezone

from fetcher import is_within_retention, unescape_html


class UnescapeHtmlTests(unittest.TestCase):
    def test_single_encoded(self):
        self.assertEqual(unescape_html("Ông Trump &apos;thề&apos; sát cánh"), "Ông Trump 'thề' sát cánh")

    def test_double_encoded_vietnamnet_style(self):
        self.assertEqual(unescape_html("Iran cáo buộc &amp;apos;xung đột&amp;apos;"), "Iran cáo buộc 'xung đột'")

    def test_quotes_and_ampersand(self):
        self.assertEqual(unescape_html("A &amp;quot;B&amp;quot; &amp;amp; C"), 'A "B" & C')

    def test_plain_text_untouched(self):
        self.assertEqual(unescape_html("  Giá xăng tăng 650 đồng  "), "Giá xăng tăng 650 đồng")

    def test_empty(self):
        self.assertEqual(unescape_html(""), "")
        self.assertEqual(unescape_html(None), "")

    def test_bounded_passes(self):
        # a pathological input must not loop forever
        self.assertIsInstance(unescape_html("&amp;" * 50 + "amp;"), str)


class RetentionTests(unittest.TestCase):
    NOW = datetime(2026, 11, 11, 12, 0, 0, tzinfo=timezone.utc)

    def test_recent_is_kept(self):
        self.assertTrue(is_within_retention("2026-11-10T08:00:00Z", 7, self.NOW))

    def test_exactly_at_the_limit_is_kept(self):
        self.assertTrue(is_within_retention("2026-11-04T12:00:00Z", 7, self.NOW))

    def test_older_is_dropped(self):
        self.assertFalse(is_within_retention("2026-11-04T11:59:59Z", 7, self.NOW))
        self.assertFalse(is_within_retention("2026-10-01T00:00:00Z", 7, self.NOW))

    def test_unparsable_date_is_kept(self):
        self.assertTrue(is_within_retention("not a date", 7, self.NOW))
        self.assertTrue(is_within_retention(None, 7, self.NOW))


if __name__ == "__main__":
    unittest.main()
