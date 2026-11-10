"""Offline tests for Gemini translation quota protection (no network, no real API key)."""
import json
import unittest
from unittest import mock

import config as cfg
import translator
from translator import QuotaGuard

SRC = {
    "id": "a_1", "url": "https://x.test/1", "source_id": "bbc", "category_id": "the-gioi",
    "title": "Hello world", "thumbnail": None, "published_at": "2026-11-10T00:00:00Z",
    "takeaways": ["First takeaway sentence.", "Second takeaway sentence."],
    "highlights": [{"text": "A highlight sentence.", "type": "lead"}],
}
GOOD_TR = {"id": "a_1", "title": "Xin chào thế giới",
           "takeaways": ["Ý chính thứ nhất.", "Ý chính thứ hai."], "highlights": ["Một điểm nhấn."]}


def gemini_ok(items):
    resp = mock.Mock(status_code=200)
    resp.json.return_value = {"candidates": [{"content": {"parts": [{"text": json.dumps(items)}]}}]}
    return resp


class Base(unittest.TestCase):
    def setUp(self):
        for name, val in dict(GEMINI_API_KEY="k", GEMINI_RPM=5, GEMINI_RPD=100, GEMINI_RPD_USAGE_RATIO=0.8,
                              GEMINI_MAX_CALLS_PER_RUN=4, GEMINI_BATCH_ARTICLES=3, GEMINI_MAX_INPUT_CHARS=12000,
                              CRAWLER_RUNS_PER_DAY=24).items():
            p = mock.patch.object(cfg, name, val)
            p.start()
            self.addCleanup(p.stop)

    def guard(self, usage, add_ok=True):
        # Patches stay active for the whole test so no call can reach the real network.
        p1 = mock.patch("ingest.get_gemini_usage", return_value=usage)
        p2 = mock.patch("ingest.add_gemini_usage", return_value=add_ok)
        p1.start()
        add = p2.start()
        self.addCleanup(p1.stop)
        self.addCleanup(p2.stop)
        g = QuotaGuard("http://w", "k", sleep=mock.Mock(), clock=mock.Mock(side_effect=[0, 1, 2, 3, 100, 200, 300]))
        return g, add


class QuotaTests(Base):
    def test_day_already_exhausted_means_no_budget(self):
        g, _ = self.guard({"calls": 10, "exhausted": True})
        self.assertEqual(g.run_budget, 0)
        self.assertFalse(g.acquire())

    def test_budget_limited_by_remaining_daily_plan(self):
        g, _ = self.guard({"calls": 79, "exhausted": False})  # plan = 80
        self.assertEqual(g.run_budget, 1)

    def test_plan_reached_means_no_budget(self):
        g, _ = self.guard({"calls": 80, "exhausted": False})
        self.assertEqual(g.run_budget, 0)

    def test_fresh_day_capped_by_per_run_limit(self):
        g, _ = self.guard({"calls": 0, "exhausted": False})
        self.assertEqual(g.run_budget, 4)

    def test_ledger_unavailable_uses_even_share_of_daily_plan(self):
        g, _ = self.guard(None)
        self.assertEqual(g.run_budget, 3)  # 80 // 24

    def test_each_request_is_reserved_in_ledger_and_spaced(self):
        g, add = self.guard({"calls": 0, "exhausted": False})
        self.assertTrue(g.acquire())
        self.assertTrue(g.acquire())
        self.assertEqual(add.call_count, 2)
        g._sleep.assert_called()  # second call had to wait for the per-minute spacing
        self.assertGreaterEqual(g._sleep.call_args[0][0], 60 / 5)

    def test_ledger_write_failure_stops_requests(self):
        g, _ = self.guard({"calls": 0, "exhausted": False}, add_ok=False)
        self.assertFalse(g.acquire())
        self.assertTrue(g.stopped)

    def test_budget_never_exceeded(self):
        g, _ = self.guard({"calls": 78, "exhausted": False})  # 2 left
        self.assertTrue(g.acquire())
        self.assertTrue(g.acquire())
        self.assertFalse(g.acquire())

    def test_quota_day_uses_pacific_time(self):
        from datetime import datetime, timezone
        # 2026-11-10 06:00 UTC is still Nov 9 in Los Angeles (UTC-8 in November)
        self.assertEqual(translator.quota_day(datetime(2026, 11, 10, 6, 0, tzinfo=timezone.utc)), "2026-11-09")
        self.assertEqual(translator.quota_day(datetime(2026, 11, 10, 9, 0, tzinfo=timezone.utc)), "2026-11-10")


class TranslationTests(Base):
    def test_429_stops_everything_and_is_never_retried(self):
        g, _ = self.guard({"calls": 0, "exhausted": False})
        with mock.patch("ingest.add_gemini_usage", return_value=True) as add, \
             mock.patch("translator.requests.post", return_value=mock.Mock(status_code=429, text="quota")) as post:
            self.assertIsNone(translator._call_gemini([SRC], g))
        self.assertEqual(post.call_count, 1)
        self.assertTrue(g.stopped)
        add.assert_called_with(g.day, add_calls=0, exhausted=True, api_url="http://w", key="k")

    def test_5xx_retries_once_then_gives_up(self):
        g, _ = self.guard({"calls": 0, "exhausted": False})
        with mock.patch("ingest.add_gemini_usage", return_value=True), \
             mock.patch("translator.requests.post", return_value=mock.Mock(status_code=503, text="")) as post:
            self.assertIsNone(translator._call_gemini([SRC], g))
        self.assertEqual(post.call_count, 2)
        self.assertEqual(g.used_run, 2)

    def test_bad_key_stops_without_retry(self):
        g, _ = self.guard({"calls": 0, "exhausted": False})
        with mock.patch("ingest.add_gemini_usage", return_value=True), \
             mock.patch("translator.requests.post", return_value=mock.Mock(status_code=403, text="denied")) as post:
            self.assertIsNone(translator._call_gemini([SRC], g))
        self.assertEqual(post.call_count, 1)
        self.assertTrue(g.stopped)

    def test_validation(self):
        self.assertTrue(translator.validate_translation(SRC, GOOD_TR))
        self.assertFalse(translator.validate_translation(SRC, {**GOOD_TR, "takeaways": ["only one"]}))
        self.assertFalse(translator.validate_translation(SRC, {**GOOD_TR, "highlights": []}))
        self.assertFalse(translator.validate_translation(SRC, {**GOOD_TR, "title": " "}))
        self.assertFalse(translator.validate_translation(SRC, {**GOOD_TR, "id": "other"}))

    def test_dto_keeps_english_originals(self):
        dto = translator.to_ingest_dto(SRC, GOOD_TR)
        self.assertEqual(dto["title"], "Xin chào thế giới")
        self.assertEqual(dto["title_original"], "Hello world")
        self.assertEqual(dto["takeaways_original"], SRC["takeaways"])
        self.assertEqual(dto["highlights"][0]["text_original"], "A highlight sentence.")
        self.assertEqual(dto["lang"], "en")

    def test_batches_respect_article_count(self):
        arts = [{**SRC, "id": f"a_{i}"} for i in range(7)]
        sizes = [len(b) for b in translator._make_batches(arts)]
        self.assertEqual(sizes, [3, 3, 1])

    def test_full_phase_uses_one_request_per_batch_and_pushes(self):
        arts = [{**SRC, "id": f"a_{i}"} for i in range(3)]
        reply = [{**GOOD_TR, "id": a["id"]} for a in arts]
        with mock.patch("ingest.get_gemini_usage", return_value={"calls": 0, "exhausted": False}), \
             mock.patch("ingest.add_gemini_usage", return_value=True), \
             mock.patch("ingest.fetch_pending_translation", return_value=arts), \
             mock.patch("ingest.push_articles_to_worker", return_value=True) as push, \
             mock.patch("translator.time.sleep"), \
             mock.patch("translator.requests.post", return_value=gemini_ok(reply)) as post:
            done = translator.run_translation_phase("http://w", "k")
        self.assertEqual(done, 3)
        self.assertEqual(post.call_count, 1)
        self.assertEqual(len(push.call_args[0][0]), 3)

    def test_no_api_key_makes_no_requests(self):
        with mock.patch.object(cfg, "GEMINI_API_KEY", ""), \
             mock.patch("translator.requests.post") as post:
            self.assertEqual(translator.run_translation_phase("http://w", "k"), 0)
        post.assert_not_called()


if __name__ == "__main__":
    unittest.main()
