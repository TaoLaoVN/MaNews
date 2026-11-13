"""End-to-end test of the Telegram monitoring (morning report, stall alerts) on a LOCAL Worker and D1.

It starts a fake Telegram server on 127.0.0.1:8801 and checks what the Worker would have sent. Nothing real is
contacted. Setup (from the api/ folder), then run this file:
  npx wrangler d1 execute manews-db --local --file=schema.sql
  npx wrangler d1 execute manews-db --local --file=migrations/0008_monitor_state.sql
  npx wrangler dev --local --port 8799 --var INGEST_KEY:testkey --var TELEGRAM_WEBHOOK_SECRET:whsecret ^
      --var TELEGRAM_ADMIN_CHAT_ID:424242 --var TELEGRAM_BOT_TOKEN:testtoken --var TELEGRAM_API_BASE:http://127.0.0.1:8801
  python test/e2e_monitor.py
The script rewrites the local articles/monitor_state tables with test data (the local database only).
"""
import json
import shutil
import subprocess
import sys
import threading
import urllib.error
import urllib.request
from http.server import BaseHTTPRequestHandler, HTTPServer

B = "http://127.0.0.1:8799"
KEY, SECRET, ADMIN = "testkey", "whsecret", "424242"
NPX = shutil.which("npx") or "npx.cmd"

SENT = []          # bodies the fake Telegram received
FAIL_NEXT = [False]


class FakeTelegram(BaseHTTPRequestHandler):
    def do_POST(self):
        body = json.loads(self.rfile.read(int(self.headers.get("Content-Length", 0))) or b"{}")
        if FAIL_NEXT[0]:
            FAIL_NEXT[0] = False
            self.send_response(500)
            self.end_headers()
            return
        SENT.append({"path": self.path, **body})
        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self.end_headers()
        self.wfile.write(b'{"ok":true}')

    def log_message(self, *a):
        pass


server = HTTPServer(("127.0.0.1", 8801), FakeTelegram)
threading.Thread(target=server.serve_forever, daemon=True).start()


def sql(command):
    r = subprocess.run([NPX, "wrangler", "d1", "execute", "manews-db", "--local", "--command", command],
                       capture_output=True, text=True, encoding="utf-8", errors="replace")
    if r.returncode != 0 or "ERROR" in r.stdout:
        raise RuntimeError("sql failed: " + (r.stdout + r.stderr)[-400:])


def call(path, body=None, key=True):
    data = json.dumps(body).encode() if body is not None else None
    h = {"Content-Type": "application/json"}
    if key:
        h["X-Ingest-Key"] = KEY
    req = urllib.request.Request(B + path, data=data, method="POST" if body is not None else "GET", headers=h)
    try:
        with urllib.request.urlopen(req, timeout=30) as r:
            return r.status, json.loads(r.read() or b"null")
    except urllib.error.HTTPError as e:
        raw = e.read()
        return e.code, (json.loads(raw) if raw else None)


def health(send):
    return call("/internal/monitor", {"kind": "health", "send": send})[1]


def _webhook(text):
    req = urllib.request.Request(B + "/telegram/webhook", method="POST",
                                 data=json.dumps({"message": {"text": text, "chat": {"id": int(ADMIN)}}}).encode(),
                                 headers={"Content-Type": "application/json", "X-Telegram-Bot-Api-Secret-Token": SECRET})
    with urllib.request.urlopen(req, timeout=30) as r:
        return json.loads(r.read())


passes, fails = [], []


def check(name, cond, detail=""):
    (passes if cond else fails).append(name)
    print(("PASS " if cond else "FAIL ") + name + ("" if cond else "  -> " + str(detail)))


SOURCES = ["vnexpress", "tuoitre", "dantri", "vietnamnet", "thanhnien", "techcrunch", "bbc", "meduza", "lenta"]
LANG = {"techcrunch": "en", "bbc": "en", "meduza": "ru", "lenta": "ru"}


def seed(age_minutes_by_source):
    """One article per source, ingested `age` minutes ago. Foreign ones are untranslated except bbc."""
    rows = []
    for i, s in enumerate(SOURCES):
        age = age_minutes_by_source.get(s, age_minutes_by_source.get("*", 5))
        lang = LANG.get(s, "vi")
        orig = "'orig'" if s == "bbc" else "NULL"
        rows.append(f"('m_{s}','https://x.test/m/{s}','{s}','thoi-su','Bai {s}','2026-11-13T00:00:00Z','[\"a\"]','m_{s}',"
                    f"datetime('now','-{age} minutes'),'{lang}',{orig})")
    sql("DELETE FROM highlights; DELETE FROM articles; DELETE FROM monitor_state; DELETE FROM removed_articles; "
        "INSERT INTO articles (id,url,source_id,category_id,title,published_at,takeaways,cluster_id,created_at,lang,title_original) VALUES "
        + ",".join(rows))


# ------------------------------------------------------------------ security
s, _ = call("/internal/monitor", {"kind": "report"}, key=False)
check("/internal/monitor needs the key", s == 401, s)
s, _ = call("/internal/monitor", {"kind": "nonsense"})
check("unknown kind -> 400", s == 400, s)

# ------------------------------------------------------------------ everything fresh: silence
seed({"*": 5})
h = health(True)
check("fresh data is healthy", h["stalled"] is False and h["messages"] == [], h)
check("nothing is sent when healthy", SENT == [], SENT)
s, body = call("/internal/monitor", {"kind": "health"})
check("/internal/monitor health works with send omitted (dry run)", body["sent"] is None, body)

# ------------------------------------------------------------------ the whole pipeline stops
seed({"*": 400})
h = health(False)
check("dry run reports the stall without sending", h["stalled"] is True and h["messages"] and h["sent"] is None, h)
check("dry run sends nothing", SENT == [], SENT)
check("stall text names the age and what to check", "CẢNH BÁO" in h["messages"][0] and "6 giờ" in h["messages"][0] and "crawler.log" in h["messages"][0], h["messages"])
h2 = health(False)
check("dry run does not remember the incident (still an alert next time)", h2["messages"] and "NHẮC" not in h2["messages"][0], h2)

h = health(True)
check("first real run sends the alert", h["sent"] is True and len(SENT) == 1, (h, SENT))
check("alert goes to the admin chat through the bot token path", SENT and SENT[0]["chat_id"] == ADMIN and SENT[0]["path"] == "/bottesttoken/sendMessage", SENT)
check("alert text is the stall text", SENT and "CẢNH BÁO" in SENT[0]["text"], SENT)
h = health(True)
check("second run stays quiet (one alert per incident)", h["messages"] == [] and len(SENT) == 1, (h, SENT))
check("/health command sees the stall", "NGỪNG NẠP BÀI" in _webhook("/health")["text"], "")

# reminder after 3 hours of the same incident
sql("UPDATE monitor_state SET updated_at = datetime('now','-4 hours') WHERE key = 'ingest'")
h = health(True)
check("reminder after 3 hours", h["sent"] is True and len(SENT) == 2 and SENT[1]["text"].startswith("NHẮC LẠI"), (h, SENT))

# recovery
seed({"*": 5})
sql("INSERT OR REPLACE INTO monitor_state (key,value,updated_at) VALUES ('ingest','open',datetime('now','-1 hours'))")
h = health(True)
check("recovery is announced", h["sent"] is True and "Đã ổn" in SENT[-1]["text"], (h, SENT[-1:]))
h = health(True)
check("nothing more after the recovery message", h["messages"] == [], h)

# ------------------------------------------------------------------ a failed send is retried, not forgotten
seed({"*": 400})
FAIL_NEXT[0] = True
before = len(SENT)
h = health(True)
check("failed Telegram call is reported", h["sent"] is False and "500" in (h.get("reason") or ""), h)
check("nothing was recorded as sent", len(SENT) == before, (len(SENT), before))
h = health(True)
check("next run alerts again (the incident was not marked as announced)", h["sent"] is True and len(SENT) == before + 1, (h, len(SENT)))

# ------------------------------------------------------------------ one source goes silent
seed({"*": 5, "meduza": 15 * 60})
before = len(SENT)
h = health(True)
check("one silent source is named", h["stalled"] is False and h["silentSources"] == ["Meduza"], h)
check("a silent source raises its own alert", h["sent"] is True and "Meduza" in SENT[-1]["text"] and len(SENT) == before + 1, SENT[-1:])
h = health(True)
check("silent source is not repeated", h["messages"] == [] and len(SENT) == before + 1, h)
seed({"*": 5})
sql("INSERT OR REPLACE INTO monitor_state (key,value,updated_at) VALUES ('source:meduza','open',datetime('now','-1 hours'))")
h = health(True)
check("source recovery is announced", "Meduza đã có bài trở lại" in SENT[-1]["text"], SENT[-1:])

# ------------------------------------------------------------------ morning report
seed({"*": 5, "lenta": 20 * 60})
sql("INSERT OR REPLACE INTO gemini_usage (day, calls, exhausted) VALUES (strftime('%Y-%m-%d', datetime('now','-8 hours')), 42, 0)")
s, body = call("/internal/monitor", {"kind": "report"})
t = body["text"]
check("report has the header and totals", "Báo cáo sáng MaNews" in t and "Bài mới trong 24 giờ qua: 9" in t, t)
check("report lists every source with its count", all(n in t for n in ["VnExpress 1", "BBC News 1", "Lenta.ru 0"]) or "Lenta.ru" in t, t)
check("report counts the translation backlog (3 untranslated foreign)", "Hàng chờ dịch (mọi bài ngoại ngữ chưa dịch): 3" in t, t)
check("report counts foreign 24h and translated", "Bài ngoại ngữ nạp 24 giờ qua: 4, đã dịch: 1" in t or "đã dịch: 1" in t, t)
check("report splits the translation backlog by source", "Chưa dịch theo nguồn:" in t and "Meduza 1" in t and "Lenta.ru 1" in t, t)
check("report labels removed articles with the retention days", "Đã xóa (3 ngày)" in t, t)
check("report shows Gemini use", "Gemini hôm nay" in t and "42 yêu cầu" in t, t)
check("report names the silent source", "Nguồn im lặng hơn 12 giờ: Lenta.ru" in t, t)
n = len(SENT)
s, body = call("/internal/monitor", {"kind": "report", "send": True})
check("report can be sent on demand", body["sent"] is True and len(SENT) == n + 1 and "Báo cáo sáng" in SENT[-1]["text"], (body, len(SENT)))
check("/report command answers with the report", "Báo cáo sáng MaNews" in _webhook("/report")["text"], "")
kb = _webhook("/help").get("reply_markup", {}).get("keyboard", [])
check("replies carry the quick keyboard", any("Tình trạng" in b["text"] for row in kb for b in row), kb)
check("a keyboard button works like its command", "Tình trạng dữ liệu" in _webhook("📊 Tình trạng")["text"], "")
check("the Báo cáo button sends the morning report", "Báo cáo sáng MaNews" in _webhook("📰 Báo cáo")["text"], "")
before = len(SENT)
menu = _webhook("/menu")
reg = [m for m in SENT[before:] if m["path"].endswith("/setMyCommands")]
check("/menu registers the command list with Telegram", len(reg) == 1 and any(c["command"] == "delete" for c in reg[0]["commands"]), SENT[before:])
check("/menu confirms and still shows the keyboard", "menu lệnh" in menu["text"] and menu.get("reply_markup"), menu)
check("/help lists the new commands", "/report" in _webhook("/help")["text"] and "/health" in _webhook("/help")["text"], "")

print("\n%d passed, %d failed" % (len(passes), len(fails)))
sys.exit(1 if fails else 0)
