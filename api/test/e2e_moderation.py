"""End-to-end test of hide/unhide/delete and the Telegram webhook against a LOCAL Worker and D1.

Setup (from the api/ folder), then run this file:
  npx wrangler d1 execute manews-db --local --file=schema.sql
  npx wrangler d1 execute manews-db --local --file=migrations/0007_removed_articles.sql
    npx wrangler d1 execute manews-db --local --file=test/e2e_seed.sql   (then set url = https://x.test/1..7 for h1,m1,t1,t2,x1,x2,x3)
  npx wrangler dev --local --port 8799 --var INGEST_KEY:testkey --var TELEGRAM_WEBHOOK_SECRET:whsecret --var TELEGRAM_ADMIN_CHAT_ID:424242
  python test/e2e_moderation.py
It only talks to 127.0.0.1 and never touches the real database."""
import json
import sys
import urllib.error
import urllib.request

B = "http://127.0.0.1:8799"
KEY, SECRET, ADMIN = "testkey", "whsecret", "424242"


def call(method, path, body=None, headers=None):
    data = json.dumps(body).encode() if body is not None else None
    req = urllib.request.Request(B + path, data=data, method=method, headers={"Content-Type": "application/json", **(headers or {})})
    try:
        with urllib.request.urlopen(req, timeout=20) as r:
            return r.status, json.loads(r.read() or b"null")
    except urllib.error.HTTPError as e:
        raw = e.read()
        return e.code, (json.loads(raw) if raw else None)


def tg(text, chat=ADMIN, secret=SECRET):
    h = {"X-Telegram-Bot-Api-Secret-Token": secret} if secret else {}
    return call("POST", "/telegram/webhook", {"message": {"text": text, "chat": {"id": int(chat), "type": "private"}}}, h)


def feed_ids():
    return sorted(a["id"] for a in call("GET", "/feed?limit=50&v=%d" % len(fails_and_passes))[1]["articles"])


passes, fails = [], []
fails_and_passes = []


def check(name, cond, detail=""):
    (passes if cond else fails).append(name)
    fails_and_passes.append(name)
    print(("PASS " if cond else "FAIL ") + name + ("" if cond else "  -> " + str(detail)))


# --- Telegram security
s, _ = tg("/help", secret="wrong")
check("wrong secret -> 401", s == 401, s)
s, _ = tg("/help", secret=None)
check("missing secret -> 401", s == 401, s)
s, body = tg("/help", chat="999")
check("other chat is ignored (empty answer)", s == 200 and body == {}, (s, body))
s, body = tg("/help")
check("admin gets help", s == 200 and body.get("method") == "sendMessage" and "/hide" in body["text"], body)
check("reply goes to the admin chat", body.get("chat_id") == int(ADMIN), body)
s, body = tg("just chatting")
check("plain text gets no reply", s == 200 and body == {}, body)
s, body = tg("/nonsense")
check("unknown command explained", "không hợp lệ" in body["text"], body)

# --- initial state: heads h1, t1, t2, x1, x2, x3 (m1 belongs to h1)
ids0 = feed_ids()
check("feed shows heads only at start", ids0 == ["h1", "t1", "t2", "x1", "x2", "x3"], ids0)

# --- find / article
s, body = tg("/find u23 thái")
check("/find returns ids", "h1" in body["text"] and "đang hiển thị" in body["text"], body["text"])
s, body = tg("/find khong-co-bai-nao-nhu-vay")
check("/find with no match", "Không có bài nào" in body["text"], body["text"])
s, body = tg("/article h1")
check("/article shows details", "h1" in body["text"] and "https://x.test/1" in body["text"], body["text"])

# --- find by pasted address (tracking parameters and fragment are ignored)
s, body = tg("/find https://x.test/3?utm_source=zalo&fbclid=xyz#comment")
check("/find by url returns the id", "t1" in body["text"] and "đang hiển thị" in body["text"], body["text"])
s, body = tg("/find https://x.test/3/")
check("/find by url tolerates a trailing slash", "t1" in body["text"], body["text"])
s, body = tg("/find https://x.test/khong-co")
check("/find by unknown url explains", "đường dẫn này" in body["text"], body["text"])

# --- hide a cluster head
s, body = tg("/hide h1")
check("/hide answers OK", "OK" in body["text"] and "ĐÃ ẨN" in body["text"], body["text"])
ids = feed_ids()
check("hidden head leaves the feed", "h1" not in ids, ids)
check("its cluster member becomes a head of its own", "m1" in ids, ids)
s, _ = call("GET", "/articles/h1?v=1")
check("hidden article detail -> 404", s == 404, s)
s, body = tg("/hide h1")
check("hiding twice is harmless", "đã được ẩn từ trước" in body["text"], body["text"])
s, feed = call("GET", "/feed?limit=50&v=hide")
check("feed lists removed_ids", "h1" in (feed.get("removed_ids") or []), feed.get("removed_ids"))
s, body = call("POST", "/internal/check-urls", {"urls": ["https://x.test/1", "https://x.test/nope"]}, {"X-Ingest-Key": KEY})
check("check-urls still reports the hidden url", body["existing_urls"] == ["https://x.test/1"], body)

# --- unhide
s, body = tg("/unhide h1")
check("/unhide answers OK", "OK" in body["text"] and "đang hiển thị" in body["text"], body["text"])
ids = feed_ids()
check("unhidden article is back in the feed", "h1" in ids, ids)
s, feed = call("GET", "/feed?limit=50&v=unhide")
check("removed_ids no longer lists it", "h1" not in (feed.get("removed_ids") or []), feed.get("removed_ids"))
s, body = tg("/unhide x1")
check("unhiding a visible article is refused", "LỖI" in body["text"], body["text"])

# --- delete (permanent) + tombstone
s, body = tg("/delete t1 t2")
check("/delete handles several ids", body["text"].count("Đã xóa hẳn bài") == 2, body["text"])
ids = feed_ids()
check("deleted articles leave the feed", "t1" not in ids and "t2" not in ids, ids)
s, _ = call("GET", "/articles/t1?v=2")
check("deleted article detail -> 404", s == 404, s)
s, body = call("POST", "/internal/check-urls", {"urls": ["https://x.test/3", "https://x.test/4", "https://x.test/zzz"]}, {"X-Ingest-Key": KEY})
check("tombstone: crawler sees deleted urls as existing", sorted(body["existing_urls"]) == ["https://x.test/3", "https://x.test/4"], body)
s, body = tg("/find https://x.test/3?utm_campaign=a")
check("/find by url still finds a DELETED article (tombstone)", "ĐÃ XÓA" in body["text"] and "t1" in body["text"], body["text"])
s, body = tg("/article t1")
check("deleted article is still known as deleted", "ĐÃ XÓA" in body["text"], body["text"])
s, body = tg("/unhide t1")
check("deleted article cannot be restored", "không khôi phục được" in body["text"], body["text"])
s, body = tg("/delete t1")
check("deleting twice is harmless", "đã bị xóa từ trước" in body["text"], body["text"])
s, feed = call("GET", "/feed?limit=50&v=del")
check("removed_ids lists deleted ids", {"t1", "t2"} <= set(feed.get("removed_ids") or []), feed.get("removed_ids"))

# --- related lists never offer removed articles
s, art = call("GET", "/articles/x1?v=3")
rel = [r["id"] for r in art.get("related_articles", [])]
check("related articles skip removed ones", "t1" not in rel and "t2" not in rel, rel)

# --- validation
s, body = tg("/hide")
check("missing id explained", "Thiếu id" in body["text"], body["text"])
s, body = tg("/hide ../../etc")
check("invalid id rejected", "ID không hợp lệ" in body["text"], body["text"])
s, body = tg("/hide " + " ".join("a%d" % i for i in range(12)))
check("too many ids rejected", "Tối đa" in body["text"], body["text"])
s, body = tg("/find a%b_")
check("LIKE wildcards are escaped", "Không có bài nào" in body["text"], body["text"])
s, body = tg("/status")
check("/status reports counts", "Tổng số bài" in body["text"] and "Đang ẩn" in body["text"], body["text"])
check("/status lists the sources with their own counts", "Số bài theo nguồn" in body["text"] and "VnExpress:" in body["text"], body["text"])
check("/status uses Vietnam time and the 3-day label", "(giờ VN)" in body["text"] and "Đã xóa (3 ngày)" in body["text"], body["text"])

# --- internal endpoint
s, body = call("POST", "/internal/moderate", {"id": "x2", "action": "hide"})
check("/internal/moderate needs the key", s == 401, s)
s, body = call("POST", "/internal/moderate", {"id": "x2", "action": "hide"}, {"X-Ingest-Key": KEY})
check("/internal/moderate hide", s == 200 and body["article"]["status"] == "hidden", (s, body))
s, body = call("POST", "/internal/moderate", {"id": "nope", "action": "hide"}, {"X-Ingest-Key": KEY})
check("/internal/moderate unknown id -> 404", s == 404, (s, body))
s, body = call("POST", "/internal/moderate", {"id": "x2", "action": "explode"}, {"X-Ingest-Key": KEY})
check("/internal/moderate bad action -> 400", s == 400, (s, body))
call("POST", "/internal/moderate", {"id": "x2", "action": "unhide"}, {"X-Ingest-Key": KEY})

print("\n%d passed, %d failed" % (len(passes), len(fails)))
sys.exit(1 if fails else 0)
