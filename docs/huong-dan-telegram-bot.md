# Hướng dẫn cài bot Telegram quản trị MaNews

Bot này cho bạn (admin) ẩn hoặc xóa bài ngay từ Telegram. Bạn gõ lệnh, bot gọi thẳng vào Worker của MaNews.

**Bạn sẽ có các lệnh:**

| Lệnh | Việc làm |
| :--- | :--- |
| `/find giá xăng` | Tìm bài theo tiêu đề, trả về **id** của bài |
| `/find https://vnexpress.net/...` | Dán **link bài gốc** (ví dụ link trong email yêu cầu gỡ) để lấy id. Tham số theo dõi (`utm_...`, `fbclid`) và phần sau `#` được bỏ qua; tìm được cả bài đã xóa |
| `/article <id>` | Xem thông tin một bài |
| `/hide <id>` | **Ẩn** bài (khôi phục được) |
| `/unhide <id>` | Bỏ ẩn |
| `/delete <id>` | **Xóa hẳn** bài (không khôi phục được) |
| `/status` | Tổng số bài và **số bài theo từng nguồn** (kèm số bài mới 24 giờ, nguồn đã tắt có ghi chú), **bài chưa dịch theo từng nguồn**, giờ nạp bài gần nhất (**giờ Việt Nam**), số bài đang ẩn và đã xóa |
| `/report` | Báo cáo sáng ngay bây giờ (bài mới theo nguồn, hàng chờ dịch, quota Gemini, bài đang ẩn) |
| `/health` | Hệ thống có đang nạp bài không, bài mới nhất cách đây bao lâu |
| `/sources` | Danh sách báo đang bật/tắt và số bài nước ngoài mỗi lần quét (nút 🗞 Nguồn tin) |
| `/foreign 2` | Số bài tối đa cho **mỗi chuyên mục** của báo nước ngoài trong một lần quét (0 đến 10, mặc định 3; 0 = ngừng lấy bài nước ngoài mới) |
| `/source off bbc` | Tắt một báo: ngừng lấy bài mới **và ẩn bài của báo đó khỏi app**. Bật lại bằng `/source on bbc` |

`/foreign` và `/source` có hiệu lực từ lần quét kế tiếp của crawler (riêng việc ẩn bài khi tắt báo có hiệu lực sau tối đa vài phút do cache). Khi `/foreign 0`, giám sát không cảnh báo báo nước ngoài im lặng. Bật lại một báo đã tắt lâu có thể gây một cảnh báo "im lặng quá 12 giờ" trước khi crawler kịp lấy bài. `/foreign` cần bảng `monitor_state` (migration 0008).

Một lệnh nhận tối đa 10 id, cách nhau bằng dấu cách (ví dụ `/hide a_111 a_222`).

**Chat nhanh:** bot có sẵn **bàn phím nút bấm** ngay dưới ô chat (📊 Tình trạng, 📰 Báo cáo, 🩺 Hệ thống, 🔎 Tìm bài, ❓ Trợ giúp) và **menu lệnh** khi bạn gõ `/` (liệt kê đủ lệnh kèm mô tả). Ẩn và xóa cố ý **không có nút bấm** vì cần ID bài và xóa không khôi phục được. Lần đầu, hoặc nếu bàn phím không hiện, nhắn `/menu` cho bot (lệnh này cũng cập nhật danh sách lệnh trong menu `/`, cần token bot đã cất trong Worker).

**Cách hoạt động (để bạn yên tâm về an toàn):**
* Bot trả lời lệnh bằng chính phản hồi của webhook, nên **trả lời không cần token**. Token (cất trong Worker như một secret, không nằm trong mã) chỉ dùng để Worker **chủ động gửi** báo cáo sáng và cảnh báo.
* Worker chỉ nghe lệnh khi đủ **hai điều kiện**: Telegram gửi kèm đúng **chuỗi bí mật** (bước 3), **và** tin nhắn đến từ đúng **chat ID của bạn** (bước 2). Người khác nhắn cho bot sẽ không nhận được phản hồi nào.

Thời gian làm khoảng 15 phút. Tất cả lệnh chạy trong **PowerShell**, thư mục `D:\MaNews\api`.

> **Cách nhanh (khuyến nghị):** sau khi tạo bot ở bước 1 và nhắn `/start` cho bot, chạy **một lệnh** thay cho các bước 2, 3, 4c, 4d và 5. Script tự tạo chuỗi bí mật, cất vào Worker, tìm chat ID của bạn (hỏi xác nhận), và đăng ký webhook kèm chuỗi bí mật. Token bạn gõ khi được hỏi sẽ bị ẩn:
>
> ```powershell
> powershell -NoProfile -ExecutionPolicy Bypass -File D:\MaNews\api\scripts\fix-telegram-webhook.ps1
> ```
>
> Script chạy lại được nhiều lần (mỗi lần tạo chuỗi bí mật mới). Các bước thủ công bên dưới vẫn đúng, dùng khi bạn muốn tự làm từng bước.

---

## Bước 1. Tạo bot bằng BotFather

1. Trong Telegram, tìm **@BotFather** (có dấu tích xanh) và bấm Start.
2. Gõ `/newbot`.
3. Đặt tên hiển thị (ví dụ `MaNews Admin`), rồi đặt username (phải kết thúc bằng `bot`, ví dụ `manews_admin_bot`).
4. BotFather trả về một **token** dạng `123456789:AAH...`. **Đây là mật khẩu của bot.** Đừng dán vào chat, email hay file trong repo. Tạm để trong Telegram, ở bước 5 bạn sẽ nhập nó vào PowerShell.
5. (Tùy chọn, cho menu lệnh đẹp) Gõ `/setcommands` với BotFather, chọn bot của bạn, rồi dán:

```
find - Tìm bài theo tiêu đề
article - Xem thông tin một bài
hide - Ẩn bài
unhide - Bỏ ẩn bài
delete - Xóa hẳn bài
status - Tình trạng dữ liệu
help - Danh sách lệnh
```

## Bước 2. Lấy chat ID của bạn

1. Mở bot vừa tạo trong Telegram và gửi `/start` (hoặc một tin nhắn bất kỳ).
2. Mở trình duyệt, vào địa chỉ sau (thay `<TOKEN>` bằng token ở bước 1):

```
https://api.telegram.org/bot<TOKEN>/getUpdates
```

3. Trong kết quả tìm đoạn `"chat":{"id":123456789,...`. Số `123456789` là **chat ID** của bạn. Ghi lại.
4. Nếu kết quả rỗng (`"result":[]`), quay lại Telegram gửi thêm một tin nhắn cho bot rồi tải lại trang.

> Làm bước này **trước** bước 5. Sau khi đăng ký webhook, `getUpdates` sẽ không còn trả dữ liệu.

## Bước 3. Tạo chuỗi bí mật cho webhook

Chạy trong PowerShell. Lệnh này tạo chuỗi ngẫu nhiên và lưu vào biến, **không in ra màn hình**:

```powershell
$env:TG_SECRET = -join ((48..57)+(65..90)+(97..122) | Get-Random -Count 40 | % {[char]$_})
```

Giữ nguyên cửa sổ PowerShell này cho đến hết bước 5, vì các bước sau dùng lại biến này.

## Bước 4. Triển khai phần backend và cất bí mật vào Worker

Chạy lần lượt trong thư mục `D:\MaNews\api`:

```powershell
cd D:\MaNews\api
```

**4a. Thêm bảng dữ liệu cho tính năng ẩn/xóa (chỉ làm một lần):**

```powershell
npx wrangler d1 execute manews-db --remote --file=migrations/0007_removed_articles.sql
```

**4b. Đưa Worker mới lên Cloudflare:**

```powershell
npx wrangler deploy
```

**4c. Cất chuỗi bí mật webhook vào Worker** (lệnh tự lấy từ biến ở bước 3, không cần dán):

```powershell
$env:TG_SECRET | npx wrangler secret put TELEGRAM_WEBHOOK_SECRET
```

**4d. Cất chat ID của bạn vào Worker** (thay `123456789` bằng chat ID thật ở bước 2):

```powershell
$env:TG_CHAT_ID = "123456789"
$env:TG_CHAT_ID | npx wrangler secret put TELEGRAM_ADMIN_CHAT_ID
```

## Bước 5. Đăng ký webhook với Telegram

Nhập token khi được hỏi (lệnh đầu tiên hỏi và lưu vào biến, không in lại):

```powershell
$env:TG_TOKEN = Read-Host "Dán token của bot"
```

Rồi đăng ký:

```powershell
Invoke-RestMethod -Method Post -Uri "https://api.telegram.org/bot$($env:TG_TOKEN)/setWebhook" -Body @{
  url = "https://manews-api.mahung09-12.workers.dev/telegram/webhook"
  secret_token = $env:TG_SECRET
  allowed_updates = '["message"]'
}
```

Kết quả đúng có `ok : True` và `description : Webhook was set`.

Kiểm tra lại bất cứ lúc nào:

```powershell
Invoke-RestMethod "https://api.telegram.org/bot$($env:TG_TOKEN)/getWebhookInfo"
```

Cần thấy `url` đúng địa chỉ Worker, và **không có** `last_error_message`.

Xong bước này, dọn các biến chứa bí mật khỏi cửa sổ PowerShell:

```powershell
Remove-Item Env:TG_TOKEN, Env:TG_SECRET, Env:TG_CHAT_ID
```

## Bước 6. Thử

Trong Telegram, nhắn cho bot:

1. `/menu` → bàn phím lệnh nhanh hiện dưới ô chat. Hoặc `/help` → bot trả danh sách lệnh. Nếu không trả lời, xem phần "Sự cố" bên dưới.
2. `/status` → thấy số bài theo từng nguồn, bài chưa dịch theo nguồn và giờ nạp gần nhất theo giờ Việt Nam.
3. `/find` kèm một từ có trong tiêu đề bài gần đây, ví dụ `/find giá vàng` → bot liệt kê bài kèm **id** (dạng `a_0123abcd4567`). Hoặc dán thẳng link của một bài báo: `/find https://...`.
4. Thử ẩn rồi bỏ ẩn một bài: `/hide <id>` rồi `/unhide <id>`. Bài biến mất khỏi app sau tối đa vài phút (cache 5 phút của API) và hiện lại khi bỏ ẩn.

> Chỉ thử `/delete` với bài bạn thật sự muốn xóa: xóa hẳn **không khôi phục được**. URL của bài đó được ghi nhớ để crawler không nạp lại.

## Hiểu rõ ẩn và xóa

| | `/hide` (ẩn) | `/delete` (xóa hẳn) |
| :--- | :--- | :--- |
| Dữ liệu | Giữ trong D1, chỉ bị chặn hiển thị | Xóa bài và highlight |
| Khôi phục | Được, bằng `/unhide` | Không |
| Crawler nạp lại | Không (bài vẫn "đã có") | Không (URL được ghi nhớ 3 ngày, bằng thời gian giữ bài) |
| Trong app của người dùng | Xóa khỏi bộ nhớ máy ở lần làm mới feed tiếp theo | Giống ẩn |
| Dùng khi | Nghi ngờ, chờ xem xét, báo yêu cầu gỡ tạm | Báo chủ bài yêu cầu gỡ, nội dung sai nghiêm trọng |

Lưu ý:
* Nếu bài bị ẩn hoặc xóa là **bài đại diện của một cụm** (nhiều báo cùng đưa một tin), các bài còn lại trong cụm sẽ tự hiện riêng thay vì biến mất theo.
* Bài đã được người dùng **lưu (bookmark)** vẫn bị xóa nội dung khỏi máy họ, vì app xóa theo danh sách bài bị gỡ. Danh sách đó giữ 3 ngày, bằng thời gian giữ bài.
* Bản ghi "đã ẩn/đã xóa" tự dọn sau **3 ngày** (đúng bằng `RETENTION_DAYS`): crawler chỉ nạp bài đăng trong 3 ngày gần nhất nên sau thời gian đó bài không thể quay lại. Bài cũ hơn 3 ngày tự bị xóa theo chính sách giữ bài.

## Sự cố thường gặp

| Hiện tượng | Nguyên nhân thường gặp | Cách xử lý |
| :--- | :--- | :--- |
| Bot không trả lời gì | Webhook đăng ký thiếu `secret_token` (Worker trả 401 vì không có header), hoặc chat ID sai, hoặc chưa đặt `TELEGRAM_ADMIN_CHAT_ID`. Cách chẩn đoán chắc nhất: `npx wrangler tail manews-api` rồi nhắn bot, xem mã trả về (401 là sai bí mật, 200 mà im lặng là sai chat ID) | Làm lại bước 4d, kiểm tra chat ID bằng `getUpdates` trước khi đăng ký webhook |
| `getWebhookInfo` báo `401` hoặc `Wrong response` | Chuỗi bí mật ở Worker khác chuỗi dùng khi `setWebhook` | Làm lại bước 3, 4c và 5 **liền nhau trong cùng một cửa sổ PowerShell** |
| `setWebhook` báo `bad webhook` | Địa chỉ Worker sai hoặc Worker chưa deploy | Làm lại bước 4b, mở thử `https://manews-api.mahung09-12.workers.dev/health` |
| Lệnh báo "Có lỗi khi xử lý lệnh... no such table" | Chưa chạy migration | Làm lại bước 4a |
| `/hide` báo không tìm thấy bài | Gõ sai id hoặc bài đã quá 3 ngày và bị xóa | Dùng `/find` để lấy lại id |

## Bảo mật

* **Token bot bị lộ** (dán nhầm vào chat, repo): vào BotFather gõ `/revoke`, chọn bot để cấp token mới, rồi làm lại bước 5 với token mới. Worker không cần đổi.
* **Nghi ngờ chuỗi bí mật bị lộ**: làm lại bước 3, 4c và 5.
* **Tạm tắt bot**: `Invoke-RestMethod "https://api.telegram.org/bot<TOKEN>/deleteWebhook"` (hoặc xóa secret `TELEGRAM_ADMIN_CHAT_ID`: khi thiếu, Worker từ chối mọi lệnh).
* **Đổi người quản trị**: chạy lại bước 4d với chat ID khác. Chỉ **một** chat ID được chấp nhận.

## Dùng không cần Telegram

Backend có sẵn đường gọi nội bộ để ẩn hoặc xóa bài bằng khóa `INGEST_KEY` (dành cho script hoặc công cụ khác):

```powershell
$h = @{ "X-Ingest-Key" = "<INGEST_KEY>"; "Content-Type" = "application/json" }
Invoke-RestMethod -Method Post -Uri "https://manews-api.mahung09-12.workers.dev/internal/moderate" -Headers $h -Body '{"id":"a_0123abcd4567","action":"hide"}'
```

`action` nhận `hide`, `unhide` hoặc `delete`.

## Việc có thể làm tiếp (chưa có)

* Báo cáo tự động mỗi sáng và cảnh báo khi hệ thống ngừng nạp bài (cần Worker gửi tin chủ động, lúc đó mới phải cất token vào Worker).
* Lệnh gửi thông báo đẩy.

## Báo cáo sáng và cảnh báo tự động

Sau khi cài xong (script ở đầu file đã cất token vào Worker), Worker tự gửi cho bạn trên Telegram, **không cần VPS hay crawler**:

| Khi nào | Nội dung |
| :--- | :--- |
| **07:00 mỗi sáng** | Báo cáo: bài mới 24 giờ qua theo từng nguồn, bài nạp gần nhất, số bài ngoại ngữ đã dịch và hàng chờ dịch, số yêu cầu Gemini hôm nay (có hết quota chưa), số bài đang ẩn hoặc đã xóa, nguồn im lặng |
| **Cảnh báo ngừng nạp bài** | Khi không có bài mới nào quá 60 phút (ban ngày, 5h đến 24h) hoặc quá 180 phút (ban đêm, 0h đến 5h). Báo **một lần** khi xảy ra, **nhắc lại mỗi 3 giờ** nếu chưa khắc phục, và báo "Đã ổn" khi nạp bài trở lại |
| **Cảnh báo nguồn im lặng** | Một nguồn không có bài mới quá 12 giờ (khi hệ thống vẫn nạp bình thường). Báo một lần, nhắc lại mỗi 24 giờ, báo lại khi có bài |

Worker kiểm tra mỗi 15 phút. Vì đọc thẳng cơ sở dữ liệu, nó phát hiện được cả khi VPS tắt, cron hỏng hoặc khóa API hết hạn, là những lúc crawler không tự báo được.

**Khi nhận cảnh báo ngừng nạp bài, kiểm tra theo thứ tự:**
1. `ssh` vào VPS, xem `tail -n 40 /opt/manews/logs/crawler.log` (có lượt chạy mới không, có lỗi gì).
2. `crontab -l -u manews` và `systemctl is-active cron`.
3. `INGEST_KEY` còn khớp giữa VPS (`/etc/manews/crawler.env`) và Worker không.
4. Chạy tay một lượt: `sudo -u manews /opt/manews/run-crawler.sh`.

**Thử ngay không cần chờ đến 7h:** nhắn `/report` cho bot (trả lời tức thì). Để thử việc Worker **chủ động gửi**, chạy lệnh sau (thay `<INGEST_KEY>`; `send` là `true` thì tin thật được gửi tới Telegram của bạn):

```powershell
$h = @{ "X-Ingest-Key" = "<INGEST_KEY>"; "Content-Type" = "application/json" }
Invoke-RestMethod -Method Post -Uri "https://manews-api.mahung09-12.workers.dev/internal/monitor" -Headers $h -Body '{"kind":"report","send":true}'
```
