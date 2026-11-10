"""Offline tests for feed title cleaning."""
import unittest

from fetcher import unescape_html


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


if __name__ == "__main__":
    unittest.main()
