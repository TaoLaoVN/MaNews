# Điều khoản và robots.txt của từng nguồn tin

Mục đích: lưu bằng chứng thiện chí khi dùng RSS của từng báo, và là danh sách việc cần kiểm tra trước khi phát hành.
**Chỉ ghi những gì đã kiểm tra thật.** Ô "Chưa kiểm tra" nghĩa là chưa ai đọc, không có nghĩa là được phép.

Cách cập nhật: mỗi lần kiểm tra, ghi ngày, đường dẫn trang điều khoản, kết luận (Cho phép / Cấm / Chưa rõ) và trích ngắn câu quyết định.

| Nguồn | Khu vực | RSS dùng | robots.txt | Điều khoản sử dụng / bản quyền | Kết luận |
| :--- | :--- | :--- | :--- | :--- | :--- |
| VnExpress | VN | `vnexpress.net/rss/*.rss` | Chưa ghi lại | Chưa kiểm tra | Chưa rõ |
| Tuổi Trẻ | VN | `tuoitre.vn/rss/*.rss` | Chưa ghi lại | Chưa kiểm tra | Chưa rõ |
| Dân Trí | VN | `dantri.com.vn/rss/*.rss` | 10/11/2026: có tải được. Có khối riêng cho bot AI (GPTBot, ClaudeBot, cohere-ai, OAI-SearchBot); chưa đọc đầy đủ rule. Tin VN không qua LLM | Chưa kiểm tra | Chưa rõ |
| VietnamNet | VN | `vietnamnet.vn/rss/*.rss` | 10/11/2026: có tải được, `User-agent: *` | Chưa kiểm tra | Chưa rõ |
| Thanh Niên | VN | `thanhnien.vn/rss/*.rss` | 10/11/2026: có tải được, `User-agent: *` | Chưa kiểm tra | Chưa rõ |
| TechCrunch | Mỹ | `techcrunch.com/feed/` | Chưa ghi lại | Chưa kiểm tra (nội dung qua dịch AI) | Chưa rõ |
| BBC News | Anh | `feeds.bbci.co.uk/news/*` | Chưa kiểm tra được (lỗi kết nối cục bộ ngày 10/11) | Chưa kiểm tra. Ghi chú: theo trí nhớ, RSS BBC chỉ cho dùng cá nhân phi thương mại, **cần xác minh** | Chưa rõ, rủi ro cao |
| Meduza | Latvia/Nga | `meduza.io/rss/all` | 10/11/2026: có tải được, `User-agent: *` | Chưa kiểm tra | Chưa rõ |
| Lenta.ru | Nga | `lenta.ru/rss/news/*` | 10/11/2026: có tải được | Chưa kiểm tra | Chưa rõ |

## Việc cần làm
1. Với từng nguồn: đọc điều khoản sử dụng và chính sách bản quyền, ghi ngày và kết luận vào bảng.
2. BBC và các nguồn quốc tế: xác minh điều khoản RSS cho mục đích công khai, có dịch và tóm lược. Nguồn nào cấm thì đặt `is_active = 0`.
3. Dân Trí: đọc đủ rule dành cho bot AI trong robots.txt và ghi lại.
4. Ưu tiên nguồn có điều khoản dùng lại rõ ràng; tin quốc tế xem xét căn cứ pháp lý của nước phát hành báo.
5. Lưu ý nhạy cảm: Meduza bị Nga xếp vào diện "tổ chức không mong muốn"; Lenta.ru gần chính quyền Nga. Đây là quyết định biên tập, cần cân nhắc riêng.

## Quy trình gỡ nguồn khi có yêu cầu
Đặt `is_active = 0` cho nguồn trong D1. API ngừng trả bài của nguồn đó, cache API 5 phút, và `/feed` trả danh sách nguồn đang hoạt động để app xóa bài tương ứng khỏi cache Room. Cần thử quy trình này trước khi phát hành (mục 6, giai đoạn 4).
