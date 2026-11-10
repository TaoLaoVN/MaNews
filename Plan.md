# KẾ HOẠCH TRIỂN KHAI APP ĐỌC BÁO THÔNG MINH (ANDROID) — BẢN CHỐT
*Chi phí hạ tầng $0 - Tự động trích điểm nhấn - Tóm lược tin quốc tế bằng tiếng Việt*

Bản chốt ngày 10/11/2026, thay thế bản nháp ban đầu.

---

## 1. MỤC TIÊU VÀ CÁC QUYẾT ĐỊNH ĐÃ CHỐT

**Mục tiêu:** app Android đọc tin đa nguồn (Việt Nam, Mỹ, châu Âu), giúp người đọc nắm ý chính của một bài trong khoảng 30 giây, rồi mở bài gốc nếu muốn đọc kỹ.

| Chủ đề | Quyết định |
| :--- | :--- |
| Phát hành | Công khai trên Google Play (đã có tài khoản developer) |
| Nội dung hiển thị | Chỉ takeaways + các câu highlight + nút "Đọc bài gốc". Không hiển thị toàn văn |
| Tin trong nước | TextRank (regex + âm tiết) + heuristics, chạy nội bộ, không dùng LLM (underthesea là phương án nâng cấp) |
| Tin quốc tế | Gemini Flash: chọn câu highlight, viết takeaways và dịch trong một lần gọi |
| Crawler | Python, chạy bằng GitHub Actions cron, repo private |
| Lưu trữ | Cloudflare D1 (free) |
| API cho app | Cloudflare Worker (free), đọc D1, trả JSON có cache |
| Lộ trình hạ tầng | Chuyển cron sang VPS khi ứng dụng đủ lớn |
| Loại khỏi MVP | FastAPI, Supabase, ML Kit dịch trên máy, thông báo đẩy, tìm kiếm, bookmark, đăng nhập |

**Nguyên tắc kỹ thuật:**
* App không bao giờ gọi API AI. Mọi xử lý nặng làm một lần ở crawler.
* Server tải toàn văn để chấm điểm nhưng chỉ lưu phần được hiển thị.
* Mã crawler không phụ thuộc GitHub Actions, để sau này chuyển sang VPS chỉ cần đổi nơi đặt cron.

---

## 2. KIẾN TRÚC

```
┌──────────────────────────────────────────────────────────┐
│  NGUỒN RSS (VN, Mỹ, châu Âu)                             │
└────────────────────────────┬─────────────────────────────┘
                             │ 30 phút/lần giờ cao điểm, 2 giờ/lần giờ thấp điểm
                             ▼
┌──────────────────────────────────────────────────────────┐
│  CRAWLER PYTHON (GitHub Actions cron, repo private)      │
│  - Đọc RSS, bỏ bài trùng theo URL                        │
│  - trafilatura: bóc nội dung sạch                        │
│  - Tin VN: regex tách câu → TextRank theo âm tiết + heuristics │
│               (underthesea là phương án nâng cấp khi cần)     │
│  - Tin quốc tế: Gemini Flash (highlight + takeaways + dịch)│
└────────────────────────────┬─────────────────────────────┘
                             │ POST /internal/ingest (Worker ghi vào D1)
                             ▼
┌──────────────────────────────────────────────────────────┐
│  CLOUDFLARE D1 (SQLite)                                  │
│  - Chỉ lưu takeaways, câu highlight, metadata            │
│  - Tự xóa bài cũ hơn 60 ngày                             │
└────────────────────────────┬─────────────────────────────┘
                             ▼
┌──────────────────────────────────────────────────────────┐
│  CLOUDFLARE WORKER                                       │
│  Công khai (chỉ đọc, có cache):                          │
│    GET /feed?category=&cursor=    GET /articles/:id      │
│  Nội bộ (cần khóa X-Ingest-Key):                         │
│    POST /internal/ingest                                 │
└────────────────────────────┬─────────────────────────────┘
                             ▼
┌──────────────────────────────────────────────────────────┐
│  APP ANDROID (Kotlin, Jetpack Compose, Room cache)       │
└──────────────────────────────────────────────────────────┘
```

**Giới hạn free cần theo dõi:**

| Dịch vụ | Giới hạn | Mức dùng dự kiến |
| :--- | :--- | :--- |
| GitHub Actions (repo private) | 2.000 phút/tháng | Khoảng 1.450 phút (24 lượt/ngày, ước tính 2 phút/lượt, cần đo thật) |
| Workers Free | 100.000 request/ngày, 10 ms CPU mỗi request | API chỉ đọc D1 và trả JSON, có cache |
| D1 Free | 5 GB, 5 triệu dòng đọc và 100.000 dòng ghi mỗi ngày | Vài nghìn dòng ghi mỗi ngày |
| Gemini Flash | Hạn mức free tier cần kiểm tra lại khi triển khai | 30–50 bài quốc tế mỗi ngày |

---

## 3. CHI TIẾT TỪNG PHÂN HỆ

### 3.1. Thu thập dữ liệu
1. Đọc RSS lấy link, tiêu đề, ảnh thumbnail, thời gian đăng.
2. Bỏ bài đã có trong D1 (so theo URL đã chuẩn hóa).
3. Tải trang bài viết, dùng `trafilatura` bóc nội dung chính.
4. Ánh xạ chuyên mục của từng báo về bộ chuyên mục chung của app: Thời sự, Thế giới, Kinh tế, Công nghệ, Thể thao, Giải trí, Sức khỏe.
5. Ảnh thumbnail dùng thẳng URL từ RSS, không lưu lại ảnh.

**Lịch quét (giờ Việt Nam):**
* Giờ cao điểm (6h–9h, 11h30–13h30, 18h–21h): 30 phút/lần.
* Giờ thấp điểm: 2 giờ/lần.

* Đặt cron ở phút lẻ (ví dụ `:07`, `:37`) để tránh giờ GitHub quá tải; chấp nhận trễ 5–30 phút.
* Dùng `actions/cache` cho gói pip để mỗi lượt không phải cài lại từ đầu.
* Kỳ vọng mỗi lượt tốn 1 phút (GitHub Actions làm tròn). Nếu đo thực tế đạt 1 phút/lượt, có thể quay lại lịch 15 phút/lần giờ cao điểm (khoảng 1.200 phút/tháng). Nếu đo thực tế vượt 2 phút: giãn giờ thấp điểm thành 3 giờ/lần.

**Quy tắc với nguồn:** tôn trọng robots.txt và điều khoản sử dụng của từng báo; nguồn nào không cho phép thì loại.

**Ghi dữ liệu:** crawler không giữ token Cloudflare. Nó `POST` từng lô nhỏ (tối đa 20 bài) lên `/internal/ingest` của Worker kèm header `X-Ingest-Key`; Worker kiểm tra khóa, kiểm tra dữ liệu, rồi ghi bằng `env.DB.batch(...)` trong một transaction. Lô nhỏ để nằm trong giới hạn 10 ms CPU của Workers Free.

### 3.2. Highlight cho tin trong nước (TextRank + heuristics)
* Mặc định: tách câu bằng regex, tách từ theo âm tiết kết hợp danh sách từ dừng (stopwords), dựng đồ thị tương đồng giữa các câu, chấm điểm TextRank. Thử nghiệm trên 50 bài thật; chỉ chuyển sang `underthesea` nếu chất lượng chưa đạt.
* Cộng điểm cho:
  * Câu chứa số liệu (%, con số, tiền tệ) → `highlight_type = "metric"`.
  * Câu trích dẫn (trong ngoặc kép, hoặc sau tên chức danh/cơ quan) → `highlight_type = "quote"`.
  * Hai câu đầu của đoạn mở bài → `highlight_type = "lead"`.
* Trừ điểm theo độ dài: câu dài hơn khoảng 200 ký tự hoặc ngắn hơn khoảng 40 ký tự (ngưỡng sẽ chỉnh khi xem bài thật).
* Trừ điểm khi chọn takeaway với câu thiếu ngữ cảnh: câu mở đầu bằng "Theo đó", "Trước đó", "Tuy nhiên", "Ngoài ra", "Ông/Bà này"...
* **Takeaways:** 3 câu, giữ nguyên văn. Takeaway đầu tiên luôn là câu mở bài (sapo); hai câu còn lại là các câu điểm cao nhất.
* **Highlight:** các câu điểm cao tiếp theo, xếp theo thứ tự xuất hiện trong bài.
* **Trần trích dẫn:** tổng số câu hiển thị không quá 8 câu và không quá 25% số câu của bài.

### 3.3. Tin quốc tế (Gemini Flash)
* Mỗi ngày lấy 30–50 bài: N bài đầu feed của các chuyên mục đã chọn (Công nghệ, Kinh tế, Thế giới).
* Một lần gọi cho mỗi bài, yêu cầu trả JSON gồm:
  * 3 takeaways viết bằng tiếng Việt.
  * 3–5 câu highlight: câu gốc nguyên văn tiếng Anh + bản dịch tiếng Việt + `highlight_type`.
* Dùng chế độ structured output (JSON kèm schema) để kết quả luôn đúng khuôn dạng.
* Gọi tuần tự, nghỉ vài giây giữa các bài; gặp lỗi 429 thì thử lại với thời gian chờ tăng dần.
* Schema chỉ bảo đảm khuôn dạng, không bảo đảm nội dung: crawler vẫn kiểm tra câu gốc có thật sự nằm trong bài; câu nào không khớp thì bỏ.
* Khóa API nằm trong GitHub Secrets. Nếu hết hạn mức thì bài quốc tế chờ lượt quét sau.

### 3.4. Cấu trúc dữ liệu trả về cho app

```json
{
  "id": "a_10293",
  "url": "https://vnexpress.net/...",
  "title": "Giá xăng tăng mạnh từ chiều nay",
  "title_original": null,
  "source": "VnExpress",
  "category": "kinh-te",
  "lang": "vi",
  "thumbnail": "https://...",
  "published_at": "2026-11-10T08:00:00Z",
  "takeaways": [
    "Xăng RON 95 tăng 650 đồng/lít từ 15h."
  ],
  "highlights": [
    {
      "text": "Theo đó, từ 15h hôm nay, mỗi lít xăng RON 95-III tăng 650 đồng, lên mức 23.500 đồng.",
      "text_original": null,
      "type": "metric"
    }
  ]
}
```

Với bài quốc tế: `lang = "en"`, `title` là tiêu đề đã dịch, `title_original` và `text_original` chứa bản tiếng Anh.

**Bảng D1:** `sources` (có cột `is_active`), `categories`, `articles` (metadata + takeaways dạng JSON), `highlights` (mỗi câu một dòng).

**Gỡ nguồn khi có yêu cầu:** đặt `is_active = 0` cho nguồn đó trong D1 là API ngừng trả bài của nguồn, không cần phát hành lại app. Để việc tắt có hiệu lực nhanh: cache của API đặt thời hạn ngắn (khoảng 5 phút), và `/feed` trả kèm danh sách nguồn đang hoạt động để app xóa bài của nguồn đã tắt khỏi cache Room.

### 3.5. App Android
1. **Home Feed:** danh sách bài theo chuyên mục, có bộ lọc Trong nước / Quốc tế, kéo để tải thêm.
2. **Màn hình bài viết:**
   * Tiêu đề, nguồn, thời gian.
   * Khung "Tóm tắt 30 giây" chứa takeaways.
   * Danh sách câu highlight, tô nền theo loại (số liệu, trích dẫn, mở bài).
   * Nút "Đọc bài gốc" mở trang báo bằng Chrome Custom Tabs.
3. **Song ngữ cho tin quốc tế:** chạm vào câu highlight để hiện câu gốc tiếng Anh.
4. **Cache Room:** mở lại bài đã tải khi mạng yếu hoặc mất mạng.
5. **Ảnh thumbnail:** tải bằng Coil với cấu hình mặc định (không gửi `Referer`). Ảnh lỗi thì hiện ảnh thay thế; nguồn nào chặn hẳn thì hiển thị bài không ảnh, không giả mạo header để vượt chặn.
6. **Trang Giới thiệu:** thông tin chủ sở hữu app, email liên hệ, và hướng dẫn gửi yêu cầu gỡ nội dung.

Skim Mode trong bản nháp (làm mờ câu phụ) không còn cần, vì app chỉ hiển thị các câu chính.

---

## 4. NGUỒN TIN

Bỏ các báo có paywall (NYT, WSJ, Washington Post, Financial Times, Bloomberg) và Reuters (đã ngừng RSS công khai).

| Khu vực | Nguồn | Giai đoạn |
| :--- | :--- | :--- |
| Việt Nam | VnExpress, Tuổi Trẻ | MVP |
| Việt Nam | Dân Trí, Thanh Niên, VietnamNet | Mở rộng |
| Mỹ | TechCrunch | MVP |
| Mỹ | CNN, AP News, NPR, CNBC, The Verge | Mở rộng |
| Châu Âu | BBC, The Guardian, DW (tiếng Anh), Euronews, France 24 (tiếng Anh) | Mở rộng |

Danh sách mở rộng cần kiểm tra từng nguồn (RSS còn hoạt động, robots.txt, điều khoản sử dụng) trước khi thêm.

---

## 5. TECH STACK VÀ CẤU TRÚC REPO

| Thành phần | Công nghệ |
| :--- | :--- |
| App | Kotlin, Jetpack Compose, Room, Retrofit/Ktor client |
| Crawler | Python: `feedparser`, `trafilatura`, `networkx` (TextRank bằng regex + âm tiết; `underthesea` là dự phòng nâng cấp) |
| Dịch và tóm lược quốc tế | Gemini Flash API |
| Database | Cloudflare D1 |
| API | Cloudflare Worker (TypeScript) |
| Cron | GitHub Actions (private), sau này là VPS |

Một repo private duy nhất:
```
/crawler   Python pipeline + workflow GitHub Actions
/api       Cloudflare Worker + schema D1
/android   App Android
```

---

## 6. LỘ TRÌNH

### Giai đoạn 1: Lõi dữ liệu và API (Tuần 1–2)
* [x] Kiểm tra RSS, robots.txt, điều khoản của 3 nguồn MVP.
* [x] Tạo schema D1 và Worker API (`/feed`, `/articles/:id`, `/internal/ingest`).
* [x] Crawler: đọc RSS, bỏ trùng, bóc nội dung bằng `trafilatura`.
* [x] TextRank (regex + âm tiết) + heuristics cho VnExpress và Tuổi Trẻ; xem thử 50 bài để chỉnh trọng số (đánh giá xem có cần nâng cấp lên underthesea không).
* [x] Workflow GitHub Actions theo lịch; đo số phút mỗi lượt.

### Giai đoạn 2: App Android cơ bản (Tuần 3–4)
* [ ] Home Feed theo chuyên mục.
* [ ] Màn hình bài viết: takeaways, câu highlight tô màu theo loại, nút "Đọc bài gốc".
* [ ] Cache Room.

### Giai đoạn 3: Tin quốc tế và mở rộng nguồn (Tuần 5–6)
* [ ] Pipeline Gemini Flash cho TechCrunch, có bước kiểm tra câu gốc.
* [ ] Song ngữ: chạm để xem câu tiếng Anh.
* [ ] Thêm dần các nguồn mở rộng ở mục 4.
* [ ] Tự xóa bài cũ hơn 60 ngày.

### Giai đoạn 4: Kiểm thử và phát hành (Tuần 7)
* [ ] Cảnh báo khi một nguồn không trả bài mới hoặc bóc nội dung lỗi.
* [ ] Theo dõi hạn mức GitHub Actions, Workers, D1, Gemini.
* [ ] Chuẩn bị hồ sơ Play Store: chính sách quyền riêng tư, khai báo app tin tức, ghi rõ nguồn từng bài, trang Giới thiệu có thông tin liên hệ.
* [ ] Thử quy trình gỡ nguồn: tắt `is_active` và xác nhận bài biến mất khỏi API lẫn app.
* [ ] Phát hành lên Google Play.

### Sau MVP
* Chuyển cron sang VPS, quét 15 phút/lần.
* Cân nhắc dùng LLM cho takeaways tin trong nước nếu TextRank chưa đủ tốt.
* Thông báo đẩy, tìm kiếm, bookmark.
