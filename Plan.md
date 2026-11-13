# KẾ HOẠCH APP ĐỌC BÁO THÔNG MINH (ANDROID)
*Tự động trích điểm nhấn, tóm lược và dịch tin quốc tế sang tiếng Việt. Bản cập nhật 11/11/2026, thay thế bản chốt 10/11/2026.*

Quy ước trạng thái: **Xong**, **Đang làm**, **Chờ thông tin** (cần bạn cung cấp hoặc quyết định), **Chưa làm**.

---

## 1. MỤC TIÊU VÀ CÁC QUYẾT ĐỊNH ĐÃ CHỐT

**Mục tiêu:** app Android đọc tin đa nguồn (Việt Nam, Mỹ, châu Âu, Nga), giúp người đọc nắm ý chính của một bài trong khoảng 30 giây, rồi mở bài gốc nếu muốn đọc kỹ. Giờ dùng chính là buổi sáng: **từ 5h sáng (giờ VN) phải có đủ bài trong nước mới và đủ bài quốc tế đã dịch.**

| Chủ đề | Quyết định |
| :--- | :--- |
| Phát hành | Công khai trên Google Play, chỉ ở Việt Nam (đã có tài khoản developer) |
| Nội dung hiển thị | Chỉ takeaways + các câu highlight + nút "Đọc bài gốc". Không hiển thị toàn văn |
| Tin trong nước | TextRank (regex + âm tiết) + heuristics, chạy nội bộ, không dùng LLM |
| Tin quốc tế | LLM chọn câu highlight, viết takeaways và dịch. Gemini (đang dùng) chạy song song với Muse (Meta, đã có code, chờ khóa) |
| Crawler | Python, **chạy bằng cron trên VPS** (đã chuyển khỏi GitHub Actions ngày 11/11/2026) |
| Lưu trữ | Cloudflare D1 (free). **Giữ bài 3 ngày** (đổi từ 7 ngày ngày 13/11/2026), tự xóa mỗi đêm |
| API cho app | Cloudflare Worker (free), đọc D1, trả JSON có cache |
| Bookmark | Lưu cục bộ trên máy người dùng: danh sách id trong bộ nhớ riêng của app, nội dung lấy từ cache Room, không phụ thuộc server (xem H8) |
| Điều khiển từ xa | Bot Telegram cho admin (3 tầng, xem H6) |
| Thông báo đẩy | Có, theo chuyên mục, bản đầu dùng topic FCM (xem H7) |
| Loại khỏi bản phát hành đầu | Đăng nhập, theo dõi hành vi người dùng, tìm kiếm trong app (xem mục 6) |

**Nguyên tắc kỹ thuật:**
* App không bao giờ gọi API AI. Mọi xử lý nặng làm một lần ở crawler.
* Server tải toàn văn để chấm điểm nhưng chỉ lưu phần được hiển thị.
* Mã crawler không phụ thuộc nơi đặt cron (đã chứng minh khi chuyển từ Actions sang VPS).
* Khóa bí mật không đưa vào repo và không dán vào chat.

---

## 2. HIỆN TRẠNG (11/11/2026)

| Thành phần | Trạng thái |
| :--- | :--- |
| Worker API | Đã deploy. Có gom nhóm chủ đề (`cluster_id`, `related_sources`), endpoint nội bộ `recent-articles`, `pending-translation`, `gemini-usage`, `cleanup`. Cron xóa bài 03:17 giờ VN |
| D1 | Đã áp migration 0005: 9 nguồn, cột `cluster_id`. Còn bài từ các lượt thử |
| Nguồn đang hoạt động (9) | VnExpress, Tuổi Trẻ, Dân Trí, VietnamNet, Thanh Niên (VN); TechCrunch (Mỹ); BBC (Anh); Meduza, Lenta.ru (Nga) |
| Crawler | Chạy trên VPS Ubuntu 24.04 (dùng chung với dịch vụ khác) tại `/opt/manews`, user riêng `manews`, secret ở `/etc/manews/crawler.env`, script `/opt/manews/run-crawler.sh` (khóa `flock`, tự `git pull`), log `/opt/manews/logs/crawler.log` (xoay vòng 14 ngày) |
| Lịch cron VPS (giờ VN) | 15 phút/lần ở 5h–9h59, 11h–13h59, 18h–21h59; 30 phút/lần ở các giờ còn lại; khoảng 72 lượt/ngày |
| GitHub Actions | Chỉ còn chạy thủ công (`workflow_dispatch`), dự phòng khi VPS sự cố |
| Gemini | Đang cấu hình **1 khóa** (kế hoạch ban đầu là 2 khóa, 2 tài khoản). Model `gemini-3.5-flash-lite`, giới hạn thận trọng 5 yêu cầu/phút, 100/ngày, dùng 80% |
| Muse (Meta) | Code đã xong (chạy song song với Gemini), **chưa có khóa**, chưa gọi API thật lần nào |
| App Android | Có Home Feed, bài viết, cache Room, bài đã lưu, chia sẻ, chế độ đọc, skeleton, R8, tài nguyên Play Store, chuyên mục Chuyện lạ, bài liên quan trong chi tiết bài (H12) |
| Giám sát | Chưa có. Hiện phải xem log tay |

---

## 3. KIẾN TRÚC

```
┌──────────────────────────────────────────────────────────┐
│  NGUỒN RSS (VN, Mỹ, Anh, Nga)                            │
└────────────────────────────┬─────────────────────────────┘
                             │ cron trên VPS (15–30 phút/lần)
                             ▼
┌──────────────────────────────────────────────────────────┐
│  CRAWLER PYTHON (VPS)                                    │
│  - Đọc RSS, bỏ bài trùng URL, bỏ bài quá 3 ngày          │
│  - trafilatura: bóc nội dung sạch                        │
│  - Tin VN: TextRank + heuristics                         │
│  - Gom nhóm chủ đề (cluster) trong cửa sổ 12 giờ         │
│  - Tin ngoại ngữ: Gemini + Muse chạy song song, dịch     │
│    sang tiếng Việt, kiểm tra câu gốc có thật trong bài   │
└────────────────────────────┬─────────────────────────────┘
                             │ POST /internal/ingest (lô ≤ 20 bài, X-Ingest-Key)
                             ▼
┌──────────────────────────────────────────────────────────┐
│  CLOUDFLARE WORKER + D1                                  │
│  Công khai: GET /feed, GET /articles/:id (có cache)      │
│  Nội bộ: ingest, check-urls, recent-articles,            │
│          pending-translation, gemini-usage, cleanup      │
│  Cron 03:17 giờ VN: xóa bài quá 3 ngày                   │
└────────────────────────────┬─────────────────────────────┘
                             ▼
┌──────────────────────────────────────────────────────────┐
│  APP ANDROID (Kotlin, Jetpack Compose, Room cache)       │
└──────────────────────────────────────────────────────────┘
```

**Giới hạn free cần theo dõi:**

| Dịch vụ | Giới hạn | Ghi chú |
| :--- | :--- | :--- |
| VPS | Không giới hạn phút | Chi phí cố định, dùng chung máy với dịch vụ khác nên theo dõi RAM (crawler cần khoảng 300 MB) |
| Workers Free | 100.000 request/ngày, 10 ms CPU mỗi request, **50 truy vấn D1 mỗi lần chạy** | Nút thắt khi số người dùng tăng, cache API quan trọng |
| D1 Free | 5 GB, 5 triệu dòng đọc, 100.000 dòng ghi mỗi ngày | Mỗi bài ghi 1 dòng bài + vài dòng highlight, xóa cũng tính dòng ghi |
| Gemini | Theo hạn mức free tier của khóa, kiểm tra lại định kỳ | Là nút thắt chính của dịch quốc tế |
| Muse (Meta) | **Trả phí theo lượng dùng**, không thấy gói free | Có trần mỗi ngày và mỗi lượt (xem H5) |

---

## 4. HẠNG MỤC CHI TIẾT

### H1. Giữ bài 3 ngày, tự xóa — **Xong** (đổi từ 7 ngày sang 3 ngày ngày 13/11/2026)
* **Mục tiêu:** D1 chỉ chứa 3 ngày gần nhất để nằm trong hạn mức và nhẹ.
* **Đã làm:** Worker có cron `17 20 * * *` UTC (03:17 giờ VN) xóa bài có `published_at` cũ hơn `RETENTION_DAYS` (đặt là 3 trong `wrangler.jsonc`, mặc định của code cũng là 3 nếu thiếu biến, dùng chung một hàm ở `api/src/retention.ts`), xóa theo lô 500 bài, tối đa 40 lô mỗi đêm (nằm trong giới hạn 50 truy vấn D1). Endpoint `POST /internal/cleanup` (khóa nội bộ) xem trước số bài sẽ xóa, chỉ xóa thật khi có `?execute=1`. Crawler bỏ qua bài cũ hơn `RETENTION_DAYS` để không nạp lại bài vừa bị xóa. Đã thử trên D1 cục bộ: 1.203 bài cũ bị xóa qua 3 lô, bài mới giữ nguyên, highlight đi theo.
* **Phạm vi:** không xóa bài đã lưu trên máy người dùng (Room); không xóa nguồn hay chuyên mục.
* **Điều kiện xong:** sau đêm đầu tiên, log Worker ghi dòng `[purge]` với số bài đã xóa; `SELECT count(*) FROM articles WHERE published_at < <3 ngày trước>` bằng 0. Cron đã chạy thật: ngày 13/11/2026 bài cũ nhất trong D1 là 5/11 (các bài thử nghiệm từ 2025 đã bị xóa).
* **Rủi ro:** `RETENTION_DAYS` của Worker (`wrangler.jsonc`) và crawler (`config.py`, hoặc biến môi trường trên VPS) phải khớp nhau. App đã tự dọn cache Room: mỗi lần làm mới feed, bài quá 3 ngày bị xóa khỏi máy, **trừ bài đã lưu** (hằng số `RETENTION_DAYS` trong `NewsRepository.kt` phải khớp giá trị của server). Bài đầu cụm bị xóa trước các bài còn lại của cụm sẽ làm các bài đó không hiện trong feed (xem mục 7).

### H2. Lịch cào theo giờ đọc của người Việt — **Đang làm**
* **Mục tiêu:** 5h sáng có đủ bài VN mới và đủ bài quốc tế đã dịch.
* **Đã làm:** cron VPS theo bảng ở mục 2; `flock` chống chạy chồng; log xoay vòng.
* **Còn lại:**
  1. **Hàng đợi dịch ban đêm:** chia việc dịch qua nhiều lượt từ 0h–4h để hết hạn mức giữa chừng vẫn dịch tiếp ở lượt sau; lượt dịch cuối kết thúc trước 4h30 để có biên an toàn.
  2. **Thứ tự hiển thị:** bài quốc tế dịch lúc 2h sáng có `published_at` là hôm qua nên bị chìm dưới bài VN mới. Cần tiêu chí xếp hạng hoặc trộn hai loại.
  3. **Đo thời gian mỗi lượt ở trạng thái ổn định** (lượt thử đầu mất khoảng 187–207 giây khi phải bóc nhiều bài mới).
* **Chờ quyết định:** cuối tuần có dùng lịch khác không (người đọc sáng thứ Bảy, Chủ nhật có thể muộn hơn).
* **Điều kiện xong:** 5h00 sáng, D1 có bài VN mới trong 1 giờ gần nhất và 100% bài quốc tế đã chọn được dịch (hoặc có lý do ghi rõ khi hết quota).

### H3. Nguồn tin và chuyên mục "Chuyện lạ" — **Xong code** (chờ áp migration 0006 và deploy)
* **Mục tiêu:** đủ nguồn cho bản phát hành đầu và thêm chuyên mục "Chuyện lạ".
* **Nguồn đã có (9):** xem mục 2. Đã kiểm tra RSS của cả 9 chạy được và có bài.
* **"Chuyện lạ" (`chuyen-la`):** lấy từ chuyên mục có sẵn của từng báo (không lọc bằng từ khóa hay AI để chọn bài). Đã dò RSS ngày 13/11/2026, có **3 nguồn**: VnExpress (`rss/cuoc-song-do-day.rss`, mục "Cuộc sống đó đây", gần với chuyện lạ chứ không phải chuyên mục riêng), VietnamNet (`rss/chuyen-la.rss`), Thanh Niên (`rss/the-gioi/chuyen-la.rss`). Lưu ý: feed `vnexpress.net/rss/chuyen-la.rss` là feed cũ bị bỏ (bài mới nhất từ tháng 7/2020), lúc dò đầu tiên mình chỉ đọc tiêu đề mà không kiểm tra ngày nên đã chọn nhầm; đã sửa ngày 13/11/2026. Lượng bài thực tế mỗi ngày không đều: VietnamNet nhiều nhất, VnExpress khoảng 2 bài, Thanh Niên khoảng 1 bài. Tuổi Trẻ và Dân Trí không có feed phù hợp (404). Đã làm: migration `0006_chuyen_la_category.sql` và seed trong `schema.sql`, feed trong `config.py`, chuyên mục trong app (`FeedViewModel`, `CategoryLabel`).
* **Thứ tự triển khai bắt buộc:** Worker từ chối **cả lô** nếu có `category_id` chưa có trong bảng `categories`, nên phải áp migration 0006 lên D1 **trước**, rồi mới push crawler (VPS tự `git pull`).
* **Điều kiện xong:** có ít nhất 3 nguồn trả bài vào "Chuyện lạ" trong D1, app hiển thị đúng chuyên mục.
* **Rủi ro:** mỗi báo đặt tên và đường dẫn chuyên mục khác nhau, chưa xác minh feed cụ thể.

### H4. Điều khoản và thiện chí pháp lý — **Đã đọc điều khoản (13/11/2026), chờ quyết định về nguồn**
* **Mục tiêu:** có hồ sơ chứng minh thiện chí và loại nguồn không cho phép.
* **Đã làm:** đọc điều khoản và robots.txt của cả 9 nguồn, ghi kết luận, đường dẫn và liên hệ vào `docs/nguon-dieu-khoan.md`. Đây không phải ý kiến pháp lý.
* **Kết quả chính:**
  * **BBC: cấm nếu không xin phép** (mọi dùng RSS cho "business use" cần phép và có thể mất phí; dùng cho AI hoặc phân tích bằng máy cần phép; không được sửa feed). **TechCrunch** cấm dịch và tạo tác phẩm phái sinh; **Lenta.ru** cấm dịch, cấm bot thu thập tự động, chỉ cho trích 300 ký tự. **Meduza** cần phép trừ bài phát hành theo CC BY (phải kiểm tra từng bài).
  * **Báo trong nước:** VnExpress, Tuổi Trẻ và Dân Trí cho RSS **miễn phí cho cá nhân và tổ chức phi lợi nhuận**, chưa nói về thương mại, và cấm sao chép khi chưa có văn bản đồng ý. VietnamNet chỉ cho phát hành lại khi có đồng ý bằng văn bản. Thanh Niên cho dùng lại nếu ghi "Theo Báo Thanh Niên", nhưng chân trang lại cấm sao chép khi chưa có văn bản đồng ý.
  * Không nguồn nào nhắc tới AI của bên thứ ba ngoài các điều khoản chung. robots.txt của Dân Trí **không chặn** bot AI (chỉ đặt độ trễ 1 giây).
* **Khuyến nghị đang chờ chủ dự án quyết định:**
  1. Nhóm ngoại ngữ (BBC, TechCrunch, Lenta, Meduza): tắt (`is_active = 0`) hoặc xin phép bằng văn bản. Tắt cũng giải quyết điểm nghẽn dịch quốc tế.
  2. Nhóm trong nước: gửi email xin **văn bản đồng ý** (địa chỉ liên hệ có trong file), nói rõ app chỉ hiển thị vài câu kèm tên nguồn và liên kết, và app miễn phí hay thu phí. Tình trạng thương mại của app là yếu tố quyết định.
  3. Hiển thị tên nguồn "Báo Thanh Niên" thay vì "Thanh Niên" cho đúng cách ghi nguồn báo yêu cầu.
* **Giữ nguyên:** trích dẫn ngắn (tối đa 8 câu và 25% số câu của bài), luôn dẫn nguồn và link bài gốc, phản hồi nhanh yêu cầu gỡ.
* **Điều kiện xong:** mọi nguồn có quyết định (giữ kèm văn bản đồng ý, hoặc tắt); nguồn bị cấm đã `is_active = 0`.
* **Rủi ro:** Google Play nhận khiếu nại DMCA cho mọi app, kể cả app chỉ phát hành ở Việt Nam. Nếu có doanh thu thì cần hỏi luật sư. Điều khoản có thể đổi: kiểm tra lại mỗi quý.

### H5. Dịch quốc tế: Gemini và Muse chạy song song — **Gemini Xong; Muse xong code, Chờ thông tin**
* **Mục tiêu:** giảm thời gian dịch và có phương án dự phòng khi hết quota.
* **Đã làm:** hai luồng cùng lấy mẻ bài (3 bài mỗi mẻ) từ một hàng đợi chung; bên nào nhanh hơn nhận nhiều hơn; một bên hết quota thì trả mẻ lại cho bên kia. Nhiều vòng mỗi lượt (tối đa 5) khi có Muse. Muse dùng lại sổ quota theo ngày trong D1 (khóa băm), có trần `MUSE_RPD` (300 yêu cầu/ngày) và `MUSE_MAX_CALLS_PER_RUN` (20/lượt). Không có `MUSE_API_KEY` thì chạy như cũ. 57 test crawler đạt.
* **Chờ thông tin:** khóa API của Meta tại `dev.meta.ai` (địa chỉ `https://api.meta.ai/v1`, khóa dạng `LLM_...`, **trả phí**). Lưu ý: `muse.ai` là trợ lý AI tiêu dùng của Meta, **không phải API**, tài khoản đó không dùng được cho crawler. Điền khóa vào `MUSE_API_KEY` trong `/etc/manews/crawler.env`.
* **Rủi ro và việc cần làm khi có khóa:**
  * Chưa thử chất lượng dịch tiếng Việt và tiếng Nga (bạn chọn không thử trước). Theo dõi chất lượng ở lượt chạy thật đầu tiên.
  * Điều khoản Meta: người dùng cuối phải từ 18 tuổi; phải ghi nhãn nội dung do AI tạo; không dùng gói "Contributor" (có thể huấn luyện trên nội dung); người dùng ở Nga bị hạn chế truy cập, nên chỉ phát hành ở Việt Nam.
  * Ghi lại model đã dùng cho từng bài (`model_used`) chưa làm.
  * Gemini hiện chỉ có 1 khóa; nếu dùng 2 khóa từ 2 tài khoản thì chấp nhận rủi ro điều khoản của Google (đây là quyết định của chủ dự án).
* **Điều kiện xong:** một lượt chạy thật có cả hai bên dịch bài, log ghi số yêu cầu của từng bên, không bài nào bị bỏ sót.

### H6. Bot Telegram cho admin — **Lệnh quản trị bài: đã chạy thật (13/11/2026); báo cáo sáng và cảnh báo: xong code, chờ cất token**
* **Mục tiêu:** theo dõi và quản trị từ xa qua Telegram, không cần SSH.
* **Đã làm (13/11/2026): lệnh quản trị bài** (xem H13): `/find`, `/article`, `/hide`, `/unhide`, `/delete`, `/status` (số bài **theo từng nguồn**, bài chưa dịch theo nguồn, giờ nạp gần nhất **theo giờ Việt Nam**), `/report`, `/health`, `/help`. Worker nhận webhook tại `/telegram/webhook`, **không giữ token bot** (trả lời bằng chính phản hồi webhook), chỉ nghe đúng một chat ID và đúng chuỗi bí mật. Hướng dẫn cài từng bước: `docs/huong-dan-telegram-bot.md`.
* **Đã chạy thật:** bot `@MaApp_News_bot` trả lời lệnh của admin. Migration 0007 và Worker đã deploy. Cài bằng script `api/scripts/fix-telegram-webhook.ps1` (token được ẩn khi nhập).
* **Bài học khi cài:** (1) webhook đăng ký thiếu `secret_token` thì Worker trả 401; (2) chuỗi bí mật cất qua pipe PowerShell bị dính ký tự xuống dòng nên so khớp trượt, Worker nay bỏ khoảng trắng thừa khi so sánh (có test). Chẩn đoán bằng `wrangler tail`.
* **Việc còn nợ:** token bot đã hiện ra màn hình khi cài, cần thu hồi bằng `/revoke` ở BotFather rồi chạy lại script.
* **Tầng 1 và 2 (xong code, 13/11/2026):** Worker tự gửi **báo cáo sáng 07:00** (bài mới theo nguồn, hàng chờ dịch, quota Gemini, bài đang ẩn/xóa, nguồn im lặng) và **cảnh báo ngừng nạp bài**, chạy bằng Cron Trigger mỗi 15 phút, đọc thẳng D1 nên hoạt động độc lập với VPS và crawler. Ngưỡng: im lặng quá 60 phút (5h đến 24h) hoặc 180 phút (0h đến 5h); nguồn im lặng quá 12 giờ. Một sự cố báo **một lần**, nhắc lại mỗi 3 giờ (nguồn: 24 giờ), báo "Đã ổn" khi hết; gửi lỗi thì lượt sau thử lại. Trạng thái lưu ở bảng `monitor_state` (migration 0008). Lệnh `/report`, `/health` trả lời ngay. Mã: `api/src/monitor.ts`. Kiểm thử: 26 test đơn vị, 33 bước đầu-cuối với máy chủ Telegram giả (`api/test/e2e_monitor.py`).
* **Điều kiện để chạy thật:** token bot cất trong Worker dưới tên `TELEGRAM_BOT_TOKEN` (script `fix-telegram-webhook.ps1` làm việc này), migration 0008 và Worker mới đã deploy.
* **Chưa làm:** bảng `crawl_runs` (số phút và lỗi từng lượt, cần crawler báo lên), lệnh `/source off <nguồn>`, `/push ...`, cảnh báo quota Gemini sắp hết.
* **Chat nhanh (13/11/2026):** bàn phím nút bấm dưới ô chat (Tình trạng, Báo cáo, Hệ thống, Tìm bài, Trợ giúp) và menu lệnh `/`; ẩn và xóa không có nút bấm vì cần ID và xóa không khôi phục được. Lệnh `/menu` hiện lại bàn phím và đăng ký danh sách lệnh qua `setMyCommands` (dùng token đã cất trong Worker).
* **Bảo mật:** chỉ chấp nhận lệnh từ một chat ID; kiểm tra chuỗi bí mật của webhook; khi thiếu cấu hình, Worker từ chối mọi lệnh.
* Hoàn thành tầng 1 và 2 cũng hoàn thành hạng mục "cảnh báo nguồn không trả bài" và "theo dõi hạn mức" của giai đoạn 4.

### H7. Thông báo đẩy — **Chờ thông tin**
* **Mục tiêu:** kéo người dùng quay lại bằng tin đúng chuyên mục họ quan tâm.
* **Công nghệ:** Firebase Cloud Messaging (miễn phí), Worker gọi FCM HTTP v1. Bản đầu dùng **topic theo chuyên mục**, không cần đăng nhập.
* **Nội dung đẩy:**
  * **Bản tin sáng** (ví dụ 6h30) cho người đăng ký chuyên mục.
  * **Tin nóng theo chuyên mục:** tín hiệu tự động là cụm có từ 3 nguồn trở lên đăng trong khoảng 30 phút (dùng `cluster_id` đã có). Giai đoạn đầu có bước duyệt tay qua Telegram và trần số push mỗi ngày.
  * `/push` thủ công từ Telegram.
* **Phía app:** xin quyền `POST_NOTIFICATIONS` (Android 13+) đúng lúc, không xin ngay khi mở app; notification channel; màn hình bật/tắt theo chuyên mục.
* **Chờ thông tin:** dự án Firebase, khóa dịch vụ cho Worker, file cấu hình cho app.
* **Cá nhân hóa theo từng người dùng** (phân tích hành vi) chỉ làm sau khi có đăng nhập (H8).
* **Play Store:** FCM thu thập token thiết bị, nên phải cập nhật khai báo Data Safety và chính sách quyền riêng tư.
* **Điều kiện xong:** bật một chuyên mục trong app, nhận được bản tin sáng đúng giờ và chỉ của chuyên mục đó.

### H8. Bookmark, đăng nhập và phân tích người dùng — bookmark **Xong**, phần còn lại **Chưa làm (giai đoạn sau)**
* **Bookmark (xong):** chỉ lưu **danh sách id** trong bộ nhớ riêng của app (`SharedPreferences`, chế độ riêng tư, **chưa mã hóa thêm**); nội dung bài lấy từ **cache Room** trên máy, không phụ thuộc server nên không mất khi server xóa bài sau 3 ngày. Hệ quả cần nhớ: (1) xóa dữ liệu app hoặc đổi cấu trúc Room bằng `fallbackToDestructiveMigration` làm bài đã lưu mất nội dung, vì vậy các lần đổi cấu trúc Room phải dùng migration thật (đã làm cho v2→v3→v4); (2) logic "xóa khỏi cache Room bài của nguồn đã tắt" cũng xóa nội dung bài đã lưu của nguồn đó (cần ghi rõ là chủ ý khi gỡ nội dung theo yêu cầu, hoặc đổi); (3) khi làm dọn cache cục bộ theo tuổi bài thì phải bỏ qua bài đã lưu.
* **Giai đoạn sau, đăng nhập:** lưu bookmark theo từng tài khoản (cần chọn mã hóa đầu cuối hay lưu bản rõ trên server, ảnh hưởng việc admin có đọc được bookmark hay không), admin quản lý người dùng.
* **Giai đoạn sau, phân tích:** lượt đọc, thời gian đọc, chuyên mục hay xem, khung giờ. Dùng Firebase Analytics (đi kèm FCM) cho sự kiện thô, chỉ đưa bản tổng hợp theo ngày về D1. **Không ghi từng sự kiện vào D1** vì vượt hạn mức 100.000 dòng ghi mỗi ngày.
* **Yêu cầu pháp lý:** Nghị định 13/2023/NĐ-CP (đồng ý rõ ràng, thông báo mục đích, hồ sơ đánh giá tác động khi cần); Google Play yêu cầu khai báo Data Safety và chức năng xóa tài khoản trong app kèm liên kết xóa trên web.
* **Quyết định:** bản phát hành đầu **không** có đăng nhập, để hồ sơ Play Store đơn giản và lên sàn sớm.

### H9. Phát hành bản đầu lên Google Play — **Hồ sơ và bản release xong (13/11/2026); chờ quyết định nguồn tin và việc của bạn**
* **Mục tiêu:** phát hành ở Việt Nam với các nguồn đã được phép.
* **Đã làm:**
  * Nâng `compileSdk` và `targetSdk` lên **36** (Google yêu cầu từ 31/8/2026, đã đối chiếu trên trang chính thức), `versionCode 2 / 1.1.0`. Build được AAB (31 MB) và APK ký bằng khóa phát hành; đã thử bản release (R8) trên emulator: tải feed, bài liên quan, đọc lại khi tắt mạng, không lỗi.
  * Viết lại bộ hồ sơ `store_assets/STORE_LISTING.md`: nội dung cửa hàng (bỏ "dịch chuẩn xác", "Fair Use"), ghi chú phát hành, khai báo tin tức, An toàn dữ liệu, quảng cáo, xếp hạng, các bước tải lên, và danh sách việc phải xong trước khi phát hành.
  * Cập nhật chính sách quyền riêng tư (`PRIVACY_POLICY.md` và trang `/privacy` của Worker): máy chủ Cloudflare và IP, dịch AI, ML Kit, sao lưu Android, lưu 3 ngày, cách yêu cầu gỡ nội dung.
* **Điều kiện chặn (cần bạn):**
  1. **Quyết định nguồn tin** theo `docs/nguon-dieu-khoan.md` (H4). Không nên phát hành công khai khi BBC, TechCrunch, Lenta, Meduza còn bật.
  2. Deploy backend để trang `/privacy` bản mới hiện ra trước khi nộp.
  3. Chụp lại ảnh màn hình sau khi chốt nguồn, thêm danh sách tên báo vào màn Giới thiệu (yêu cầu "nêu nguồn xuất bản" của ứng dụng tin tức).
  4. **Kiểm thử kín:** tài khoản cá nhân tạo sau 13/11/2023 cần **12 tester trong 14 ngày liên tục** trước khi xin quyền phát hành chính thức (Google duyệt tối đa khoảng 7 ngày). Kiểm tra trong Console xem tài khoản của bạn có phải làm không.
  5. Điền An toàn dữ liệu: cân nhắc hai điểm ghi trong hồ sơ (IP qua Cloudflare, ML Kit) trước khi chọn "Không thu thập".
* **Chưa xác minh:** bảng câu hỏi xếp hạng nội dung và trang yêu cầu chi tiết cho ứng dụng tin tức của Google (chưa đọc được); thử riêng việc lưu một bài rồi nâng cấp từ bản cũ.
* **Việc khác còn lại trước phát hành:** thử quy trình gỡ nguồn (tắt `is_active`, bài biến mất khỏi API và khỏi app).
* **Điều kiện xong:** app công khai, mọi nguồn có quyết định, quy trình gỡ nguồn đã thử.

### H10. Nhãn "Dịch/tóm tắt bởi AI" trong app — **Xong code** (chờ phát hành app)
* **Mục tiêu:** minh bạch nội dung do AI tạo, đáp ứng điều khoản của nhà cung cấp AI và hồ sơ Play Store.
* **Đã làm:** màn hình bài viết quốc tế hiện dòng "Bản dịch tiếng Việt do AI thực hiện, có thể có sai sót. Hãy xem bài gốc để đối chiếu." khi đang hiển thị bản dịch của server; thẻ "Nội dung tự động và AI" trong trang Giới thiệu giải thích tin trong nước chọn câu bằng thuật toán (không dùng AI viết lại) còn tin quốc tế được AI dịch. Bản dịch tạm trên máy (ML Kit) vẫn có dòng "Dịch tự động trên máy" như cũ.
* **Phạm vi:** không gỡ dấu hiệu nguồn gốc của nhà cung cấp AI.

### H11. Chuyển cron sang VPS — **Xong**
* Đã chạy thật ngày 10–11/11/2026. Nếu VPS sự cố: chạy thủ công workflow trên GitHub Actions.

### H12. Bài liên quan trong chi tiết bài — **Xong code** (chờ deploy Worker và phát hành app)
* **Mục tiêu:** từ một bài, người đọc thấy ngay các bài cùng chủ đề để đọc tiếp, không phải quay lại feed.
* **Hai danh sách trong màn chi tiết:**
  1. **"Các báo khác cùng đưa tin"** (đã có từ trước): cùng một sự kiện ở báo khác, lấy từ `cluster_id`. Nay bấm vào sẽ mở **trang tóm tắt trong app** (trước đây mở thẳng trang báo ngoài); từ đó có nút "Đọc bài gốc".
  2. **"Bài liên quan"** (mới): tối đa 5 bài cùng chủ đề trong các bài gần đây ở **mọi chuyên mục**, xếp hạng theo độ trùng tiêu đề (cụm hai âm tiết trùng nhau tính 3 điểm, từ đơn trùng tính 1 điểm, cần từ 4 điểm; bỏ từ nối, số năm, số ngày tháng, và các từ/cụm quá phổ biến như "Việt Nam", "đầu tiên", "hôm nay" vì chúng làm các bài không liên quan lọt vào, đã gặp khi thử trên dữ liệu thật ngày 13/11/2026). Nếu có ít hơn 3 bài trùng chủ đề thì bù thêm bài mới nhất **cùng chuyên mục**, hiện dưới mục "Cùng chuyên mục".
* **Phía Worker:** `GET /articles/:id` trả thêm `related_articles` (`api/src/related.ts`). Loại bỏ chính bài đó và các bài cùng cụm, chỉ lấy bài đầu cụm của nguồn đang hoạt động. Lỗi ở phần này không làm hỏng việc tải bài. Đã thử trên D1 cục bộ và có test xếp hạng.
* **Phía app:** Room lên phiên bản 4 với migration thật; danh sách liên quan được làm mới khi quá 15 phút kể từ lần tải trước; điều hướng sang chi tiết bài khác ngay trong app.
* **Điều kiện xong:** mở một bài có tin cùng chủ đề, thấy cả hai danh sách; bấm vào mở đúng bài; offline vẫn xem được bài đã tải, phần liên quan có thể cũ.
* **Giới hạn đã biết:** so khớp chỉ dựa trên tiêu đề nên vẫn có nhiễu (ví dụ cụm "lao đao" làm bài PUBG khớp với bài về giá vàng); khi thử ngày 13/11/2026 khoảng một nửa số bài có kết quả trùng chủ đề là đúng. Tiêu đề **chưa dịch** (tiếng Nga, tiếng Anh) không được so khớp theo từ, chỉ nhận bài cùng chuyên mục và cùng ngôn ngữ. Có thể cải thiện bằng cách tính độ hiếm của từ trong tập bài gần đây hoặc dùng cụm chủ đề của crawler. Test xếp hạng: `npm test` trong `api/` (8 test).
* **Chưa làm:** đo chất lượng xếp hạng trên số lượng bài lớn hơn; bấm vào bài chưa dịch sẽ hiển thị bản gốc.

### H13. Ẩn hoặc xóa một bài theo id — **Xong code** (chờ migration 0007 và deploy Worker)
* **Mục tiêu:** gỡ nhanh một bài khi có yêu cầu của chủ bài hoặc nội dung sai, bằng một lệnh.
* **Hai chế độ:** **ẩn** (`hide`, khôi phục được bằng `unhide`) và **xóa hẳn** (`delete`, xóa bài và highlight, không khôi phục được).
* **Thiết kế:** bảng `removed_articles` (migration `0007_removed_articles.sql`) làm ba việc: đánh dấu bài đã ẩn (mọi truy vấn công khai bỏ qua); là "bia mộ" cho bài đã xóa để `check-urls` báo URL đó "đã có" nên crawler **không nạp lại**; và là danh sách `removed_ids` mà `/feed` trả ở trang đầu để app xóa các bài đó khỏi cache trên máy người dùng (kể cả bài đã lưu). Bản ghi tự dọn sau **RETENTION_DAYS (3 ngày)**, cùng cửa sổ với danh sách `removed_ids` mà app nhận. Nếu bài bị gỡ là bài đầu của một cụm, các bài còn lại của cụm tự thành bài đầu riêng.
* **Cách dùng:** lệnh Telegram (H6) hoặc `POST /internal/moderate` với khóa nội bộ và `{"id", "action"}`. `/find` giúp tìm id từ tiêu đề hoặc từ **link bài gốc** (chuẩn hóa như crawler: bỏ tham số theo dõi và phần sau `#`, thử có/không dấu `/` cuối, tìm cả bài đã xóa), thuận tiện khi xử lý yêu cầu gỡ có kèm link.
* **Kiểm thử:** 44 bước đầu-cuối chạy trên Worker và D1 cục bộ (`api/test/e2e_moderation.py`), cùng test đơn vị (`npm test` trong `api/`, 18 test). Chưa chạy trên dữ liệu thật.
* **Giới hạn:** bài biến mất khỏi API sau tối đa vài phút (cache 5 phút) và khỏi máy người dùng ở lần làm mới feed kế tiếp, không tức thì.
* **Điều kiện xong:** ẩn một bài qua Telegram thì bài biến mất khỏi app trong vài phút và hiện lại khi bỏ ẩn; xóa một bài thì crawler không nạp lại nó ở các lượt sau.

---

## 5. NGUỒN TIN

| Khu vực | Nguồn | Trạng thái |
| :--- | :--- | :--- |
| Việt Nam | VnExpress, Tuổi Trẻ, Dân Trí, VietnamNet, Thanh Niên | Đang chạy. Điều khoản chưa kiểm tra (H4) |
| Mỹ | TechCrunch | Đang chạy, qua dịch AI |
| Anh | BBC News | Đang chạy, **rủi ro điều khoản cao** (H4) |
| Nga | Meduza, Lenta.ru | Đang chạy, qua dịch AI. Cần cân nhắc biên tập (H4) |
| Chưa thêm | CNN, AP News, NPR, CNBC, The Verge, The Guardian, DW, Euronews, France 24 | Cần kiểm tra RSS, robots.txt và điều khoản từng nguồn trước khi thêm |

Đã loại: các báo có paywall (NYT, WSJ, Washington Post, FT, Bloomberg) và Reuters (đã ngừng RSS công khai).

---

## 6. NGOÀI PHẠM VI (để chặn việc lan man)
* Hiển thị toàn văn bài báo.
* Gọi API AI từ app.
* Đăng nhập, theo dõi hành vi, cá nhân hóa theo từng người dùng, trong bản phát hành đầu.
* Tìm kiếm trong app.
* Tự động lách hạn mức của nhà cung cấp AI bằng nhiều tài khoản (chỉ chấp nhận như quyết định có rủi ro đã ghi ở H5).
* Dùng trợ lý tiêu dùng `muse.ai` thay cho API, kể cả điều khiển giao diện chat bằng trình duyệt. Đã thử (MuseWeb) và **loại bỏ hoàn toàn ngày 13/11/2026** vì không dùng được; không làm lại.
* Đặt cron lại trên GitHub Actions, trừ khi VPS sự cố.

---

## 7. VẤN ĐỀ ĐÃ BIẾT
* Worker từ chối **cả lô 20 bài** nếu một bài có `source_id` sai. Nên sửa để bỏ riêng bài lỗi.
* Feed chỉ hiển thị bài đầu cụm. Nếu bài đầu bị xóa trước (sau 3 ngày) hoặc nguồn của nó bị tắt, các bài còn lại của cụm không hiện.
* Cửa sổ 12 giờ của `recent-articles` so sánh chuỗi ngày giờ khác định dạng nên ranh giới có thể rộng hơn (tới cả ngày). Chưa gây lỗi.
* Meduza chỉ có 1 feed tổng nên mọi bài rơi vào "Thời sự".
* Ngày 10/11/2026, `INGEST_KEY` đã in ra terminal và nằm trong lịch sử chat. Chủ dự án quyết định **tiếp tục dùng khóa này** (11/11/2026). Nếu sau này đổi khóa: đặt bằng `wrangler secret put INGEST_KEY` (không in ra) và sửa cùng giá trị trong `/etc/manews/crawler.env` trên VPS.
* Gson bỏ qua giá trị mặc định của Kotlin: trường không có trong JSON sẽ thành `null`. Mọi trường mới của API phải khai báo nullable trong `ArticleDto` rồi dùng `.orEmpty()`, nếu không app có thể crash khi Worker cũ chưa trả trường đó.
* Hàng chờ dịch quốc tế: ngày 13/11/2026 có khoảng 780 bài ngoại ngữ chưa dịch, Gemini dùng hết 80/80 yêu cầu của ngày. **Hoãn có chủ ý:** chủ dự án quyết định xử lý sau khi phát hành và có người dùng (13/11/2026). Hướng xử lý khi đến lúc: giới hạn số bài ngoại ngữ nạp mỗi ngày (30–50 bài, ưu tiên Thế giới, Kinh tế, Công nghệ) và/hoặc thêm công suất dịch (khóa Muse API chính thức, khóa Gemini thứ hai; H2, H5). Trong lúc chờ, bài chưa dịch hiển thị bản gốc và app dịch tạm bằng ML Kit.

---

## 8. LỘ TRÌNH

### Giai đoạn 1: Lõi dữ liệu và API — **Xong**
* [x] Kiểm tra RSS và robots.txt (chưa ghi lại điều khoản, xem H4), schema D1, Worker API, crawler, TextRank, workflow lịch.

### Giai đoạn 2: App Android cơ bản — **Xong**
* [x] Home Feed theo chuyên mục, màn hình bài viết, cache Room, bài đã lưu, chia sẻ, chế độ đọc, skeleton, R8, tài nguyên Play Store.

### Giai đoạn 3: Tin quốc tế và mở rộng nguồn — **Gần xong**
* [x] Pipeline dịch bằng Gemini có bước kiểm tra câu gốc; song ngữ trong app.
* [x] Thêm Dân Trí, VietnamNet, Thanh Niên, BBC, Meduza, Lenta.ru.
* [x] Gom nhóm chủ đề.
* [x] Tự xóa bài cũ hơn 3 ngày (H1).
* [x] Chuyển cron sang VPS (H11).
* [x] Muse chạy song song (code, H5).
* [x] Chuyên mục "Chuyện lạ" (H3, code xong, chờ migration 0006 và deploy).
* [x] Bài liên quan trong chi tiết bài (H12, code xong, chờ deploy và phát hành app).
* [ ] Lịch cào theo giờ đọc: hàng đợi dịch ban đêm và thứ tự hiển thị (H2).

### Giai đoạn 4: Vận hành và phát hành
* [x] Lệnh quản trị bài qua Telegram và ẩn/xóa theo id (H6, H13): code xong, chờ bạn cài bot.
* [ ] Bot Telegram tầng 1 và 2: báo cáo tự động và giám sát độc lập (H6).
* [x] Đọc điều khoản từng nguồn (H4, 13/11/2026). [ ] Quyết định giữ hoặc tắt từng nguồn.
* [x] Nhãn AI trong app (H10, code xong).
* [ ] Thử quy trình gỡ nguồn (H9).
* [x] Hồ sơ Play Store, bản release và chính sách quyền riêng tư (H9). [ ] Phát hành (chờ quyết định nguồn tin, kiểm thử kín).

### Sau phát hành
* Thông báo đẩy theo chuyên mục và bản tin sáng (H7), lệnh điều khiển Telegram (H6 tầng 3).
* Thêm nguồn mở rộng, từng nguồn một sau khi kiểm tra điều khoản.
* Đăng nhập, đồng bộ bookmark, phân tích người dùng (H8).
* Cân nhắc LLM cho takeaways tin trong nước nếu TextRank chưa đủ tốt.

---

## 9. NHẬT KÝ QUYẾT ĐỊNH

| Ngày | Quyết định |
| :--- | :--- |
| 10/11/2026 | Giữ bài 7 ngày (thay vì 60 ngày); **13/11/2026: đổi thành 3 ngày** |
| 10/11/2026 | Lịch cào làm lại theo giờ đọc: 5h–10h là giờ chính, đêm cào và dịch trước |
| 10/11/2026 | Bài đã lưu lưu cục bộ, mã hóa, không phụ thuộc server |
| 10/11/2026 | Giữ BBC, Meduza, Lenta trong bản đầu, đồng thời kiểm tra điều khoản |
| 10/11/2026 | "Chuyện lạ" lấy từ chuyên mục có sẵn của từng báo |
| 10/11/2026 | Phát hành bản đầu không có đăng nhập |
| 10/11/2026 | Telegram bot cho admin; thông báo đẩy theo chuyên mục |
| 10/11/2026 | Chuyển cron crawler từ GitHub Actions sang VPS |
| 10/11/2026 | Thêm Muse (Meta) chạy song song với Gemini để giảm thời gian dịch |
| 11/11/2026 | Tắt lịch GitHub Actions (chỉ còn chạy thủ công) |
| 11/11/2026 | Tiếp tục dùng `INGEST_KEY` hiện tại dù đã lộ trong terminal (chủ dự án chấp nhận rủi ro) |
| 11/11/2026 | Deploy Worker có cron xóa bài 03:17 giờ VN |
| 13/11/2026 | Giữ bài 3 ngày thay vì 7 ngày |
| 13/11/2026 | Làm chuyên mục "Chuyện lạ" từ 3 báo có feed riêng (VnExpress, VietnamNet, Thanh Niên) |
| 13/11/2026 | Phát triển "Bài liên quan" trong chi tiết bài (cùng chủ đề trên mọi chuyên mục, bù cùng chuyên mục) |
| 13/11/2026 | Loại bỏ hoàn toàn MuseWeb (mã nguồn, cấu hình, phiên đăng nhập, gói cài trên VPS) vì không dùng được |
| 13/11/2026 | **Không lọc nội dung nhạy cảm** ở Chuyện lạ: bài nào báo đã đăng được thì app đăng được. Đã gỡ bộ lọc từ khóa (chủ dự án quyết định) |
| 13/11/2026 | Hoãn xử lý điểm nghẽn dịch quốc tế đến sau khi phát hành và có người dùng |
| 13/11/2026 | Thêm lệnh ẩn/xóa bài theo id (ẩn khôi phục được, xóa hẳn kèm bia mộ để crawler không nạp lại), tích hợp vào backend và bot Telegram |
| 13/11/2026 | App tự dọn cache theo tuổi bài (3 ngày, trừ bài đã lưu) và đồng bộ danh sách bài bị gỡ |
| 13/11/2026 | Đã đọc điều khoản 9 nguồn; ngoại ngữ cấm hoặc cần phép, trong nước cần văn bản đồng ý; chờ chủ dự án quyết định |
| 13/11/2026 | Bot Telegram quản trị bài đã hoạt động trên môi trường thật |
| 13/11/2026 | Giám sát qua Telegram chạy trong Worker (độc lập với VPS): báo cáo sáng 07:00 và cảnh báo ngừng nạp bài |
| 13/11/2026 | Nâng targetSdk lên 36 và phiên bản 1.1.0 (2) theo yêu cầu của Google Play; hồ sơ Play Store và chính sách quyền riêng tư viết lại cho đúng thực tế |
| 13/11/2026 | `/status` hiển thị theo từng nguồn, giờ Việt Nam; thời gian giữ bản ghi bài đã xóa/ẩn bằng đúng thời gian giữ bài (3 ngày) |
| 13/11/2026 | Bot Telegram có bàn phím lệnh nhanh và menu lệnh; ẩn/xóa không đặt thành nút bấm |
