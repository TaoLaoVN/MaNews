"""Offline tests for Gemini translation quota protection (no network, no real API key)."""
import io
import json
import unittest
from contextlib import redirect_stdout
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

SECRET_A = "AIzaSyA-super-secret-key-AAAAAAAAAAAAAAAA"
SECRET_B = "AIzaSyB-super-secret-key-BBBBBBBBBBBBBBBB"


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
        self.now = 0.0

    def guard(self, usage, add_ok=True, keys=("k",)):
        """`usage` is one ledger answer for every key, or a dict {key_id: answer} for per-key answers."""
        def get_usage(day, api_url, key, key_id=None):
            return usage.get(key_id) if isinstance(usage, dict) and "calls" not in usage else usage

        # Patches stay active for the whole test so no call can reach the real network.
        p1 = mock.patch("ingest.get_gemini_usage", side_effect=get_usage)
        p2 = mock.patch("ingest.add_gemini_usage", return_value=add_ok)
        p1.start()
        add = p2.start()
        self.addCleanup(p1.stop)
        self.addCleanup(p2.stop)
        g = QuotaGuard("http://w", "k", sleep=mock.Mock(), clock=lambda: self.now, api_keys=list(keys))
        return g, add


class ParseKeyTests(unittest.TestCase):
    def test_multiline_secret(self):
        raw = f"{SECRET_A}\r\n\r\n  {SECRET_B}  \n{SECRET_A}\n"
        self.assertEqual(translator.parse_api_keys(raw), [SECRET_A, SECRET_B])

    def test_commas_and_quotes_tolerated(self):
        self.assertEqual(translator.parse_api_keys('"k1", k2;k3'), ["k1", "k2", "k3"])

    def test_empty(self):
        self.assertEqual(translator.parse_api_keys(""), [])
        self.assertEqual(translator.parse_api_keys(None), [])
        self.assertEqual(translator.parse_api_keys("  \n \n"), [])

    def test_key_id_is_short_hash_not_the_key(self):
        kid = translator.key_id(SECRET_A)
        self.assertRegex(kid, r"^[0-9a-f]{12}$")
        self.assertNotIn(kid, SECRET_A)
        self.assertNotEqual(kid, translator.key_id(SECRET_B))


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


class MultiKeyQuotaTests(Base):
    def test_each_key_has_its_own_ledger_row_and_budget(self):
        ida, idb = translator.key_id(SECRET_A), translator.key_id(SECRET_B)
        usage = {ida: {"calls": 0, "exhausted": False}, idb: {"calls": 78, "exhausted": False}}
        g, _ = self.guard(usage, keys=(SECRET_A, SECRET_B))
        self.assertEqual([k.run_budget for k in g.keys], [4, 2])
        self.assertEqual(g.run_budget, 6)

    def test_exhausted_key_is_skipped_but_others_still_work(self):
        ida, idb = translator.key_id(SECRET_A), translator.key_id(SECRET_B)
        usage = {ida: {"calls": 5, "exhausted": True}, idb: {"calls": 0, "exhausted": False}}
        g, _ = self.guard(usage, keys=(SECRET_A, SECRET_B))
        ks = g.acquire()
        self.assertEqual(ks.api_key, SECRET_B)

    def test_requests_spread_over_keys_without_waiting(self):
        usage = {"calls": 0, "exhausted": False}
        g, add = self.guard(usage, keys=(SECRET_A, SECRET_B))
        first, second = g.acquire(), g.acquire()
        self.assertNotEqual(first.id, second.id)
        g._sleep.assert_not_called()  # the second key had not been used yet, so no per-minute wait
        # every reservation is written to the ledger under that key's id
        ids = [c.kwargs["key_id"] for c in add.call_args_list]
        self.assertEqual(set(ids), {first.id, second.id})

    def test_429_on_one_key_moves_request_to_next_key(self):
        usage = {"calls": 0, "exhausted": False}
        g, add = self.guard(usage, keys=(SECRET_A, SECRET_B))
        replies = [mock.Mock(status_code=429, text="quota"), gemini_ok([GOOD_TR])]
        with mock.patch("translator.requests.post", side_effect=replies) as post:
            result = translator._call_gemini([SRC], g)
        self.assertEqual(result, [GOOD_TR])
        self.assertEqual(post.call_count, 2)
        used_keys = [c.kwargs["headers"]["x-goog-api-key"] for c in post.call_args_list]
        self.assertEqual(set(used_keys), {SECRET_A, SECRET_B})  # a 429 is never retried on the same key
        add.assert_any_call(g.day, add_calls=0, exhausted=True, api_url="http://w", key="k",
                            key_id=translator.key_id(used_keys[0]))

    def test_all_keys_429_gives_up_after_one_try_each(self):
        g, _ = self.guard({"calls": 0, "exhausted": False}, keys=(SECRET_A, SECRET_B))
        with mock.patch("translator.requests.post", return_value=mock.Mock(status_code=429, text="")) as post:
            self.assertIsNone(translator._call_gemini([SRC], g))
        self.assertEqual(post.call_count, 2)
        self.assertTrue(g.stopped)

    def test_secrets_never_appear_in_logs(self):
        out = io.StringIO()
        with redirect_stdout(out):
            g, _ = self.guard({"calls": 0, "exhausted": False}, keys=(SECRET_A, SECRET_B))
            with mock.patch("translator.requests.post", return_value=mock.Mock(status_code=403, text="denied")):
                translator._call_gemini([SRC], g)
        self.assertNotIn(SECRET_A, out.getvalue())
        self.assertNotIn(SECRET_B, out.getvalue())

    def test_secret_is_not_sent_to_the_ledger(self):
        g, add = self.guard({"calls": 0, "exhausted": False}, keys=(SECRET_A,))
        g.acquire()
        for call in add.call_args_list:
            self.assertNotIn(SECRET_A, repr(call))


class TranslationTests(Base):
    def test_429_single_key_stops_and_is_never_retried(self):
        g, _ = self.guard({"calls": 0, "exhausted": False})
        with mock.patch("ingest.add_gemini_usage", return_value=True) as add, \
             mock.patch("translator.requests.post", return_value=mock.Mock(status_code=429, text="quota")) as post:
            self.assertIsNone(translator._call_gemini([SRC], g))
        self.assertEqual(post.call_count, 1)
        self.assertTrue(g.stopped)
        add.assert_called_with(g.day, add_calls=0, exhausted=True, api_url="http://w", key="k",
                               key_id=translator.key_id("k"))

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

    def test_full_phase_with_multiline_secret_uses_each_key(self):
        arts = [{**SRC, "id": f"a_{i}"} for i in range(6)]  # two batches of 3
        reply = lambda *a, **k: gemini_ok([{**GOOD_TR, "id": f"a_{i}"} for i in range(6)])
        with mock.patch.object(cfg, "GEMINI_API_KEY", f"{SECRET_A}\n{SECRET_B}\n"), \
             mock.patch("ingest.get_gemini_usage", return_value={"calls": 0, "exhausted": False}), \
             mock.patch("ingest.add_gemini_usage", return_value=True), \
             mock.patch("ingest.fetch_pending_translation", return_value=arts), \
             mock.patch("ingest.push_articles_to_worker", return_value=True), \
             mock.patch("translator.time.sleep"), \
             mock.patch("translator.requests.post", side_effect=reply) as post:
            done = translator.run_translation_phase("http://w", "k")
        self.assertEqual(done, 6)
        used = {c.kwargs["headers"]["x-goog-api-key"] for c in post.call_args_list}
        self.assertEqual(used, {SECRET_A, SECRET_B})

    def run_phase(self, arts, post_effect):
        """Runs the whole phase with every network call mocked; returns (done, report_mock, fetch_mock)."""
        with mock.patch("ingest.get_gemini_usage", return_value={"calls": 0, "exhausted": False}), \
             mock.patch("ingest.add_gemini_usage", return_value=True), \
             mock.patch("ingest.fetch_pending_translation", return_value=arts) as fetch, \
             mock.patch("ingest.push_articles_to_worker", return_value=True), \
             mock.patch("ingest.report_translation_failures", return_value=True) as report, \
             mock.patch("translator.time.sleep"), \
             mock.patch("translator.requests.post", side_effect=post_effect):
            done = translator.run_translation_phase("http://w", "k")
        return done, report, fetch

    def test_failed_validation_is_reported_and_good_ones_are_not(self):
        arts = [{**SRC, "id": "a_ok"}, {**SRC, "id": "a_bad"}]
        reply = [{**GOOD_TR, "id": "a_ok"}, {**GOOD_TR, "id": "a_bad", "takeaways": ["wrong count"]}]
        done, report, _ = self.run_phase(arts, [gemini_ok(reply)])
        self.assertEqual(done, 1)
        report.assert_called_once_with(["a_bad"], "http://w", "k")

    def test_article_missing_from_answer_is_reported(self):
        arts = [{**SRC, "id": "a_1"}, {**SRC, "id": "a_2"}]
        done, report, _ = self.run_phase(arts, [gemini_ok([{**GOOD_TR, "id": "a_1"}])])
        self.assertEqual(done, 1)
        report.assert_called_once_with(["a_2"], "http://w", "k")

    def test_unusable_answer_reports_the_whole_batch(self):
        arts = [{**SRC, "id": "a_1"}, {**SRC, "id": "a_2"}]
        broken = mock.Mock(status_code=200)
        broken.json.return_value = {"candidates": [{"content": {"parts": [{"text": "not json"}]}}]}
        done, report, _ = self.run_phase(arts, [broken])
        self.assertEqual(done, 0)
        report.assert_called_once_with(["a_1", "a_2"], "http://w", "k")

    def test_quota_or_server_errors_are_not_counted_against_articles(self):
        arts = [{**SRC, "id": "a_1"}]
        done, report, _ = self.run_phase(arts, [mock.Mock(status_code=429, text="")])
        self.assertEqual(done, 0)
        report.assert_not_called()

    def test_failure_cap_is_sent_to_the_worker(self):
        with mock.patch.object(cfg, "GEMINI_MAX_ARTICLE_FAILURES", 2):
            _, _, fetch = self.run_phase([{**SRC}], [gemini_ok([GOOD_TR])])
        self.assertEqual(fetch.call_args.kwargs["max_failures"], 2)

    def test_no_api_key_makes_no_requests(self):
        with mock.patch.object(cfg, "GEMINI_API_KEY", " \n "), \
             mock.patch("translator.requests.post") as post:
            self.assertEqual(translator.run_translation_phase("http://w", "k"), 0)
        post.assert_not_called()


if __name__ == "__main__":
    unittest.main()
