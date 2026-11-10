# HỒ SƠ PHÁT HÀNH GOOGLE PLAY STORE (STORE LISTING & POLICIES)

Tài liệu này chuẩn bị sẵn toàn bộ thông tin để bạn sao chép (copy - paste) trực tiếp vào **Google Play Console** khi tạo và phát hành ứng dụng **MaNews**.

---

## 1. THÔNG TIN CƠ BẢN TRÊN STORE (MAIN STORE LISTING)

- **Tên ứng dụng (App name)** (Tối đa 30 ký tự):
  ```
  MaNews - Đọc Báo Thông Minh
  ```

- **Mô tả ngắn (Short description)** (Tối đa 80 ký tự):
  ```
  Đọc báo thông minh, nắm trọn ý chính trong 30 giây với các điểm tóm tắt cô đọng.
  ```

- **Mô tả đầy đủ (Full description)** (Tối đa 4000 ký tự):
  ```
  MaNews là ứng dụng đọc tin tức hiện đại được thiết kế giúp bạn tiết kiệm thời gian, nắm bắt dòng chảy tin tức quan trọng nhất chỉ trong 30 giây mà không bị quá tải thông tin.

  CÁC TÍNH NĂNG NỔI BẬT:
  ⚡ Tóm tắt 30 giây: Tự động trích xuất các ý chính (key takeaways) của mỗi bài báo, giúp bạn nắm ngay cốt lõi sự việc.
  🔍 Nổi bật số liệu & trích dẫn: Tự động phát hiện và đánh dấu các câu chứa con số quan trọng, dữ liệu tài chính và phát biểu trọng tâm.
  🌐 Tin tức song ngữ: Đọc tin quốc tế chọn lọc với bản dịch tiếng Việt chuẩn xác kèm khả năng chạm để xem đối chiếu tiếng Anh gốc.
  📰 Đọc bài gốc tiện lợi: Mở bài viết gốc nhanh chóng và an toàn qua trình duyệt Chrome Custom Tabs để ủng hộ lượt truy cập cho các tòa soạn báo.
  📡 Đọc offline mượt mà: Tự động lưu bản tóm tắt giúp bạn đọc tin ngay cả khi kết nối mạng chập chờn.
  🛡️ Tôn trọng bản quyền & Không quảng cáo rác: Chỉ trích đoạn ngắn dưới 25% nội dung gốc theo nguyên tắc Fair Use, luôn ghi rõ nguồn tin báo chí.

  CAM KẾT QUYỀN RIÊNG TƯ:
  - Không cần đăng ký hay tạo tài khoản.
  - Không thu thập vị trí hay thông tin cá nhân.
  - Tải và đọc tin tức hoàn toàn miễn phí.

  Mọi góp ý hoặc phản hồi, xin vui lòng gửi email về: mahung09.12@gmail.com
  ```

---

## 2. HÌNH ẢNH NHẬN DIỆN (ĐÃ TẠO SẴN TRONG THƯ MỤC `store_assets/`)

1. **App Icon (Biểu tượng ứng dụng):**
   - Vị trí: `store_assets/icon_512x512.png`
   - Kích thước: 512 x 512 px (PNG 32-bit).

2. **Feature Graphic (Đồ họa nổi bật):**
   - Vị trí: `store_assets/feature_graphic_1024x500.png`
   - Kích thước: 1024 x 500 px.

3. **Screenshots (Ảnh chụp màn hình):**
   - Chụp 2 đến 4 màn hình từ ứng dụng thật hoặc máy ảo (Feed danh sách bài viết, Màn hình chi tiết bài viết với 3 ý chính và highlight, Màn hình Giới thiệu).

---

## 3. CHÍNH SÁCH QUYỀN RIÊNG TƯ (PRIVACY POLICY URL)

- **Đường dẫn nhập vào Google Play Console:**
  ```
  https://manews-api.mahung09-12.workers.dev/privacy
  ```

---

## 4. KHAI BÁO ỨNG DỤNG TIN TỨC (NEWS APPS DECLARATION)

Trong mục **App content (Nội dung ứng dụng)** > **News apps**:
- Câu hỏi: *Is your app a news app?* -> Chọn **Yes (Có)**.
- Khi Google yêu cầu chứng minh nguồn gốc và thông tin liên hệ:
  * Điền email hỗ trợ: `mahung09.12@gmail.com`.
  * Khai báo: Ứng dụng hiển thị thông tin bài viết có ghi rõ nguồn báo chí phát hành (VnExpress, Tuổi Trẻ, TechCrunch...) và luôn cung cấp đường dẫn mở bài viết gốc của tòa soạn.

---

## 5. KHAI BÁO AN TOÀN DỮ LIỆU (DATA SAFETY)

Trong mục **App content** > **Data safety**:
- *Does your app collect or share any of the required user data types?* -> Chọn **No (Không)**.
- Ứng dụng không thu thập thông tin nhận dạng, vị trí, tài chính hay danh bạ.

---

## 6. PHÂN LOẠI NỘI DUNG (CONTENT RATING / IARC)

- Thể loại: **News / Aggregator (Tin tức)**.
- Trả lời các câu hỏi trắc nghiệm:
  * Có nội dung bạo lực / khiêu dâm không? -> **Không**.
  * Có cho phép người dùng chat/tương tác với nhau không? -> **Không**.
  * Có chia sẻ vị trí của người dùng không? -> **Không**.
- Kết quả thường được cấp nhãn: **PEGI 3 / Everyone (Mọi lứa tuổi)**.

---

## 7. QUY TRÌNH CLOSED TESTING 14 NGÀY (NẾU TÀI KHOẢN CÁ NHÂN MỚI)

1. Tải file `app-release.aab` lên đường đua **Closed testing (Thử nghiệm kín)** trên Play Console.
2. Tạo danh sách email (Google Group hoặc email list) gồm **20 tester**.
3. Gửi đường link tham gia thử nghiệm của Play Store cho 20 tester để họ tải ứng dụng về máy.
4. Giữ ứng dụng được cài đặt trên thiết bị của các tester trong **14 ngày liên tục**.
5. Sau 14 ngày, nút **Apply for production (Đăng ký cấp quyền phát hành công khai)** sẽ được kích hoạt để Google xét duyệt đưa lên store chính thức.
