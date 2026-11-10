# BỘ HỒ SƠ PHÁT HÀNH GOOGLE PLAY STORE — MANEWS (STORE LISTING & SUBMISSION KIT)

Tài liệu này được chuẩn bị sẵn toàn bộ thông tin, nội dung sao chép trực tiếp (copy - paste) và đường dẫn file để bạn đưa ứng dụng **MaNews** lên **Google Play Console** một cách nhanh chóng, đúng chính sách và không bị từ chối duyệt.

---

## 📦 1. TỆP GÓI PHÁT HÀNH ĐÃ ĐÓNG GÓI & KÝ SỐ (RELEASE BUNDLE)

* **Loại tệp:** Android App Bundle (`.aab`) — Định dạng bắt buộc của Google Play.
* **Đường dẫn tệp:**
  ```text
  d:\MaNews\android\app\build\outputs\bundle\release\app-release.aab
  ```
* **Trạng thái ký số (Signed):** Đã ký hoàn tất bằng khóa phát hành chính thức `manews-release.jks`.
* **Thông tin khóa (Keystore Info):**
  - Vị trí: `android/keystore/manews-release.jks`
  - Alias: `manews-release`
  - Chi tiết mật khẩu và bảo mật: Xem trong [android/keystore/KEY_INFO.txt](file:///d:/MaNews/android/keystore/KEY_INFO.txt)
  > [!IMPORTANT]
  > Giữ file `manews-release.jks` an toàn tuyệt đối. Google Play sử dụng Google Play App Signing nhưng vẫn đối chiếu chữ ký gốc từ file này khi bạn tải bản AAB đầu tiên lên.

---

## 🎨 2. TỆP ĐỒ HỌA & ẢNH CHỤP MÀN HÌNH (STORE GRAPHICS)

Tất cả tệp đã được tạo sẵn trong thư mục `store_assets/`:

1. **Biểu tượng ứng dụng (App Icon):**
   * Tệp: [`store_assets/icon_512x512.png`](file:///d:/MaNews/store_assets/icon_512x512.png)
   * Kích thước: 512 x 512 px (PNG 32-bit).
   * Thiết kế: Biểu tượng chữ "N" bo tròn navy (`#14213D`) + chấm đỏ "Live" (`#D32F2F`) trên nền trắng tinh khiết.

2. **Đồ họa nổi bật (Feature Graphic):**
   * Tệp: [`store_assets/feature_graphic_1024x500.png`](file:///d:/MaNews/store_assets/feature_graphic_1024x500.png)
   * Kích thước: 1024 x 500 px.
   * Thiết kế: Nền gradient Slate/Navy sang trọng, thẻ giới thiệu logo 3D, wordmark MaNews và 3 tính năng cốt lõi.

3. **Ảnh chụp màn hình điện thoại (Phone Screenshots - 1080 x 2400 px):**
   * Ảnh 1 - Trang chủ tin tức: [`store_assets/screenshot_1_feed.png`](file:///d:/MaNews/store_assets/screenshot_1_feed.png)
   * Ảnh 2 - Tóm tắt 30s & Điểm nhấn bài viết: [`store_assets/screenshot_2_detail.png`](file:///d:/MaNews/store_assets/screenshot_2_detail.png)
   * Ảnh 3 - Bố cục lưới 2 cột hiện đại: [`store_assets/screenshot_3_grid.png`](file:///d:/MaNews/store_assets/screenshot_3_grid.png)
   * Ảnh 4 - Tùy chỉnh giao diện, cỡ chữ & cam kết bản quyền: [`store_assets/screenshot_4_settings.png`](file:///d:/MaNews/store_assets/screenshot_4_settings.png)

---

## 📝 3. NỘI DUNG HIỂN THỊ TRÊN CỬA HÀNG (MAIN STORE LISTING)

### Tên ứng dụng (App name) (Tối đa 30 ký tự)
```text
MaNews - Đọc Báo Thông Minh
```

### Mô tả ngắn (Short description) (Tối đa 80 ký tự)
```text
Đọc báo thông minh, nắm trọn ý chính trong 30 giây với các điểm tóm tắt cô đọng.
```

### Mô tả đầy đủ (Full description) (Tối đa 4000 ký tự)
```text
MaNews là ứng dụng đọc tin tức hiện đại được thiết kế giúp bạn tiết kiệm thời gian, nắm bắt dòng chảy tin tức quan trọng nhất chỉ trong 30 giây mà không bị quá tải thông tin.

CÁC TÍNH NĂNG NỔI BẬT:
⚡ Tóm tắt 30 giây: Tự động trích xuất các ý chính (key takeaways) của mỗi bài báo, giúp bạn nắm ngay cốt lõi sự việc.
🔍 Nổi bật số liệu & trích dẫn: Tự động phát hiện và đánh dấu các câu chứa con số quan trọng, dữ liệu tài chính và phát biểu trọng tâm.
🌐 Tin tức song ngữ: Đọc tin quốc tế chọn lọc với bản dịch tiếng Việt chuẩn xác kèm khả năng chạm để xem đối chiếu ngôn ngữ gốc.
📰 Đọc bài gốc tiện lợi: Mở bài viết gốc nhanh chóng và an toàn qua trình duyệt Chrome Custom Tabs để ủng hộ lượt truy cập cho các tòa soạn báo.
📡 Đọc offline mượt mà: Tự động lưu bản tóm tắt giúp bạn đọc tin ngay cả khi kết nối mạng chập chờn.
🎛️ Bố cục linh hoạt: Dễ dàng chuyển đổi giữa dạng Danh sách chi tiết và Lưới 2 cột hiện đại, hỗ trợ Dark Mode và tùy chỉnh cỡ chữ.
🛡️ Tôn trọng bản quyền & Không quảng cáo rác: Chỉ trích đoạn ngắn dưới 25% nội dung gốc theo nguyên tắc Fair Use, luôn ghi rõ nguồn tin báo chí.

CAM KẾT QUYỀN RIÊNG TƯ:
- Không cần đăng ký hay tạo tài khoản.
- Không thu thập vị trí hay thông tin cá nhân.
- Tải và đọc tin tức hoàn toàn miễn phí.

Mọi góp ý hoặc phản hồi, xin vui lòng gửi email về: mahung09.12@gmail.com
```

---

## 🔒 4. CHÍNH SÁCH QUYỀN RIÊNG TƯ (PRIVACY POLICY URL)

* **URL nhập vào Google Play Console:**
  ```text
  https://manews-api.mahung09-12.workers.dev/privacy
  ```
  *(Đã được triển khai trên Cloudflare Workers, trả về văn bản chính sách bảo mật chi tiết, chuẩn GDPR/Google Play).*

---

## 📋 5. CÂU HỎI & KHAI BÁO BẮT BUỘC (APP CONTENT DECLARATIONS)

Khi vào Google Play Console > mục **Policy and programs** > **App content**, bạn điền theo từng mục sau:

### A. Ứng dụng tin tức (News Apps)
* **Is your app a news app?** $\rightarrow$ Chọn **Yes (Có)**.
* **Chứng minh nguồn gốc & Thông tin liên hệ:**
  - Email hỗ trợ: `mahung09.12@gmail.com`
  - Mô tả nguồn tin: Ứng dụng trích xuất tiêu đề và tóm tắt ngắn từ các nguồn báo chí chính thống uy tín (VnExpress, Tuổi Trẻ, BBC, TechCrunch...), luôn ghi rõ tên cơ quan báo chí và cung cấp đường link trực tiếp để người dùng mở đọc toàn văn bài viết gốc trên website của tòa soạn theo nguyên tắc Fair Use.

### B. An toàn dữ liệu (Data Safety)
* **Does your app collect or share any of the required user data types?** $\rightarrow$ Chọn **No (Không)**.
* Lý do: Toàn bộ tùy chọn (bài đã lưu, bài đã đọc, kích thước chữ, theme) chỉ lưu trong bộ nhớ cục bộ (Jetpack DataStore) trên thiết bị của người dùng, không truyền về máy chủ ngoài nội dung GET tin tức công khai.

### C. Quảng cáo (Ads)
* **Does your app contain ads?** $\rightarrow$ Chọn **No (Không có quảng cáo)**.

### D. Truy cập ứng dụng (App Access)
* Chọn: **All functionality is available without special access** (Tất cả tính năng đều dùng được không cần đăng nhập hay mật khẩu).

### E. Đối tượng mục tiêu và nội dung (Target Audience and Content)
* **Độ tuổi mục tiêu (Target age groups):** Chọn **18 and over (Từ 18 tuổi trở lên)** (khuyến nghị cho app tin tức để tránh các thủ tục phức tạp về chính sách trẻ em / Families Policy).
* **Could your app appeal to children?** $\rightarrow$ Chọn **No (Không)**.

### F. Phân loại nội dung (Content Rating / IARC Questionnaire)
* Thể loại: **News / Aggregator (Tin tức / Tổng hợp tin)**.
* Trả lời bảng câu hỏi trắc nghiệm:
  - Bạo lực, khiêu dâm, cờ bạc: **Không**.
  - Chia sẻ vị trí địa lý của người dùng: **Không**.
  - Mua hàng bằng tiền thật trong app: **Không**.
  - Cho phép người dùng tương tác, chat với nhau: **Không**.
* Kết quả: Được cấp chứng nhận nhãn **PEGI 3 / Everyone (Mọi lứa tuổi)**.

---

## 🚀 6. HƯỚNG DẪN TỪNG BƯỚC ĐƯA LÊN STORE (STEP-BY-STEP SUBMISSION)

### Bước 1: Tạo ứng dụng mới trên Google Play Console
1. Truy cập [Google Play Console](https://play.google.com/console).
2. Nhấn nút **Create app (Tạo ứng dụng)**.
3. Điền các trường:
   - App name: `MaNews - Đọc Báo Thông Minh`
   - Default language: `Vietnamese (Tiếng Việt) - vi`
   - App or game: `App`
   - Free or paid: `Free`
   - Tích chọn đồng ý các điều khoản chính sách của Google. Nhấn **Create app**.

### Bước 2: Thiết lập trang thông tin cửa hàng (Store Listing)
1. Vào mục **Grow** > **Store presence** > **Main store listing**.
2. Dán nội dung ở **Mục 3** (Tên, Mô tả ngắn, Mô tả đầy đủ).
3. Tải lên các ảnh ở **Mục 2**:
   - App Icon: `store_assets/icon_512x512.png`
   - Feature Graphic: `store_assets/feature_graphic_1024x500.png`
   - Phone Screenshots: 4 ảnh trong `store_assets/screenshot_*.png`.
4. Nhấn **Save (Lưu)**.

### Bước 3: Hoàn thành mục App Content
1. Vào mục **Policy and programs** > **App content**.
2. Lần lượt hoàn thành các mục theo hướng dẫn ở **Mục 5** (Privacy policy, Ads, App access, Content rating, Target audience, News apps, Data safety).

### Bước 4: Tải tệp AAB lên Closed Testing (Thử nghiệm kín)
*(Nếu là tài khoản nhà phát triển cá nhân đăng ký sau tháng 11/2023, Google bắt buộc qua vòng Closed Testing với 20 tester trong 14 ngày).*
1. Vào mục **Testing** > **Closed testing**.
2. Chọn đường đua mặc định (Alpha / Closed testing), nhấn **Create new release**.
3. Kéo thả tệp:
   `d:\MaNews\android\app\build\outputs\bundle\release\app-release.aab`
4. Release name: `1.0.0 (1)`
5. Release notes (Ghi chú phát hành):
   ```text
   - Ra mắt phiên bản đầu tiên của MaNews.
   - Tính năng tóm tắt 30 giây, đánh dấu số liệu quan trọng và đọc tin tức song ngữ.
   ```
6. Nhấn **Next** $\rightarrow$ **Save** $\rightarrow$ **Review release** $\rightarrow$ **Start rollout to Closed testing**.

### Bước 5: Thêm 20 Tester & Giữ 14 Ngày
1. Trong mục Closed testing, mở tab **Testers**.
2. Tạo Email List hoặc thêm đường link Google Group chứa danh sách email của 20 tester.
3. Sao chép liên kết tham gia thử nghiệm (Opt-in link: dạng web hoặc dạng Play Store trên Android).
4. Gửi link cho 20 người tham gia tải ứng dụng và giữ cài đặt trên máy trong 14 ngày.
5. Sau 14 ngày, nút **Apply for production (Đăng ký cấp quyền phát hành chính thức)** trên Dashboard sẽ sáng lên. Bạn gửi đơn và Google sẽ kích hoạt đường đua Production đưa ứng dụng lên toàn cầu!
