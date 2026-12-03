# Hồ sơ phát hành Google Play: MaNews

Cập nhật 13/11/2026. File này gom mọi thứ cần dán hoặc tải lên Google Play Console, và **danh sách việc phải xong trước khi phát hành**. Những chỗ chưa kiểm chứng được ghi rõ là "chưa xác minh". Nguồn của các quy định Google dẫn ở cuối file.

---

## 0. Việc phải xong trước khi bấm phát hành

| # | Việc | Trạng thái |
| :--- | :--- | :--- |
| 1 | **Quyết định nguồn tin theo điều khoản.** BBC, TechCrunch, Lenta, Meduza cấm hoặc cần phép với việc dịch và tóm lược; báo trong nước cần văn bản đồng ý (chi tiết: `docs/nguon-dieu-khoan.md`). Phát hành công khai khi chưa quyết định là rủi ro lớn nhất của dự án | **Chờ bạn quyết định** |
| 2 | `targetSdk` phải là 36 trở lên (Google yêu cầu từ 31/8/2026) | Xong: `targetSdk 36` |
| 3 | Bản release ký sẵn, đã thử trên emulator (R8, ngoại tuyến) | Xong (mục 1) |
| 4 | Backend đã deploy: migration 0007, 0008 và Worker (trang chính sách quyền riêng tư bản mới 13/11/2026 phải hiện ở địa chỉ ở mục 4 **trước khi nộp**) | Chờ deploy |
| 5 | Chụp lại ảnh màn hình **sau khi chốt nguồn**, chỉ để lại tin của báo đã được phép (ảnh hiện chứa tiêu đề và ảnh bìa của một số báo) | Chờ mục 1 |
| 6 | Tuyển tester cho kiểm thử kín (mục 6) | Việc của bạn |
| 7 | Kiểm tra tài khoản nhà phát triển có phải qua vòng kiểm thử kín không (mục 6) | Việc của bạn |

---

## 1. Gói phát hành

* **Tệp tải lên Play Console:** `D:\MaNews\android\app\build\outputs\bundle\playRelease\app-play-release.aab` (Android App Bundle, khoảng 31 MB).
* Bản APK tương ứng (chỉ để thử trên máy, không tải lên Play): `D:\MaNews\android\app\build\outputs\apk\play\release\app-play-release.apk`.
* **Phiên bản:** `1.1.0`, `versionCode 2`. Mỗi lần tải lên bản mới phải tăng `versionCode` (sửa trong `android/app/build.gradle.kts`).
* **API:** `compileSdk 36`, `targetSdk 36`, `minSdk 24` (Android 7.0).
* **Quyền khai báo trong ứng dụng:** chỉ `INTERNET` và `ACCESS_NETWORK_STATE`.
* **Chữ ký:** khóa `android/keystore/manews-release.jks` (alias `manews-release`, mật khẩu trong `android/keystore.properties` và `android/keystore/KEY_INFO.txt`, cả hai **không đưa lên git**). Chứng chỉ ký: `CN=MaNews`, dấu vân tay SHA-256 `ce4fccee93917f2f58e2aad4a919134b95a2800d707beba98da3a20dab405324`. **Sao lưu file `.jks` và mật khẩu ở nơi an toàn bên ngoài máy này**: mất khóa thì không cập nhật được ứng dụng (nếu bật Play App Signing, Google giữ khóa phát hành, khóa này chỉ là khóa tải lên và có thể thay thế).
* **Đã kiểm tra bản release (13/11/2026):** cài mới, tải feed, mở bài, xem bài liên quan, tắt mạng rồi mở lại và đọc từ bộ nhớ máy: không lỗi, không sập. Đã thử riêng việc nâng cấp từ bản cũ (Room v2) lên bản mới (bản debug): các bài đã tải vẫn hiện khi tắt mạng. Bài đã lưu dùng chung bộ nhớ đó nên được giữ, nhưng **chưa thử riêng** việc lưu một bài rồi nâng cấp; nên thử trước khi phát hành.
* **Cách build lại:**
  ```bash
  cd D:\MaNews\android
  ./gradlew :app:bundlePlayRelease :app:assemblePlayRelease
  ```

---

## 2. Đồ họa (thư mục `store_assets/`)

| Mục | Tệp | Kích thước |
| :--- | :--- | :--- |
| Biểu tượng | `icon_512x512.png` | 512 x 512 |
| Ảnh nổi bật | `feature_graphic_1024x500.png` | 1024 x 500 |
| Ảnh màn hình điện thoại | `screenshot_1_feed.png`, `screenshot_2_detail.png`, `screenshot_3_grid.png`, `screenshot_4_settings.png` | 1080 x 2400 |

Ảnh chụp từ bản trước khi có chuyên mục Chuyện lạ và bài liên quan. **Nên chụp lại sau khi chốt nguồn tin** (mục 0, việc 5): emulator Pixel 7 cho đúng 1080 x 2400, vừa chuẩn Play. Nên có ảnh về: danh sách tin, chi tiết tóm tắt 30 giây, bài liên quan, chuyên mục Chuyện lạ, cài đặt.

---

## 3. Nội dung cửa hàng (tiếng Việt, ngôn ngữ mặc định `vi`)

### Tên ứng dụng (tối đa 30 ký tự)
```text
MaNews - Đọc Báo Thông Minh
```

### Mô tả ngắn (tối đa 80 ký tự)
```text
Nắm ý chính của tin trong 30 giây, đọc bài gốc khi muốn đọc kỹ.
```

### Mô tả đầy đủ (tối đa 4000 ký tự)
```text
MaNews giúp bạn nắm ý chính của tin tức trong khoảng 30 giây, rồi mở bài gốc trên trang của báo khi muốn đọc kỹ.

TÍNH NĂNG
• Tóm tắt 30 giây: các ý chính của mỗi bài, chọn tự động từ chính câu văn của báo.
• Điểm nhấn: đánh dấu câu có số liệu, câu trích dẫn và câu mở đầu để bạn lướt nhanh.
• Nhiều chuyên mục: Thời sự, Thế giới, Kinh tế, Công nghệ, Thể thao, Giải trí, Sức khỏe và Chuyện lạ.
• Bài liên quan: xem các báo khác đưa cùng một tin và các bài cùng chủ đề ngay trong trang chi tiết.
• Tin quốc tế bằng tiếng Việt: bản dịch do AI thực hiện, có thể có sai sót; chạm để xem câu gốc đối chiếu.
• Lưu bài để đọc sau, đọc lại khi mất mạng.
• Giao diện sáng và tối, đổi cỡ chữ, xem dạng danh sách hoặc lưới.

MINH BẠCH NGUỒN TIN
• Mỗi bài ghi rõ tên báo và có nút "Đọc bài gốc" dẫn tới trang của tòa soạn. Bản quyền thuộc về các tòa soạn.
• MaNews chỉ hiển thị vài câu chính của mỗi bài, không hiển thị toàn văn.
• Nội dung được cập nhật liên tục trong ngày.

QUYỀN RIÊNG TƯ
• Không cần tài khoản, không quảng cáo, không theo dõi vị trí.
• Bài đã lưu và cài đặt chỉ nằm trên máy của bạn.
• Chủ sở hữu nội dung có thể yêu cầu gỡ bài qua email liên hệ trong phần Cài đặt và Giới thiệu.

Góp ý và yêu cầu gỡ nội dung: mahung09.12@gmail.com
```

> Đã bỏ các câu không đúng sự thật hoặc rủi ro của bản cũ: "dịch chuẩn xác" (bản dịch AI có thể sai), "Fair Use" (khái niệm của luật Mỹ, không phải căn cứ ở Việt Nam), và danh sách tên báo cụ thể (chỉ nêu khi đã có đồng ý của từng báo). Khi chốt nguồn, có thể thêm một dòng "Nguồn tin: ..." chỉ gồm các báo đã được phép.

### Ghi chú phát hành (release notes) cho 1.1.0
```text
• Thêm chuyên mục Chuyện lạ.
• Trang chi tiết có mục Bài liên quan và các báo khác cùng đưa tin.
• Ghi rõ bản dịch do AI thực hiện; thêm mục Nội dung tự động và AI trong phần Giới thiệu.
• Tự dọn bộ nhớ tin cũ (không xóa bài đã lưu), cải thiện hiệu năng và độ ổn định.
```

---

## 4. Chính sách quyền riêng tư

* **Địa chỉ nhập vào Play Console (bắt buộc, công khai, không phải PDF):**
  ```text
  https://manews-api.mahung09-12.workers.dev/privacy
  ```
* Bản gốc để chỉnh sửa: `PRIVACY_POLICY.md` ở thư mục gốc; trang trên Worker nằm trong `api/src/index.ts`. **Hai nơi phải khớp nhau**, sửa một nơi thì sửa nơi kia và deploy lại Worker.
* Bản 13/11/2026 đã nói rõ: máy chủ Cloudflare và địa chỉ IP, dịch AI, dịch trên máy (ML Kit), sao lưu của Android, lưu 3 ngày, cách yêu cầu gỡ nội dung.
* Ứng dụng đã có liên kết tới chính sách trong màn Giới thiệu (Google yêu cầu phải có trong ứng dụng).

---

## 5. Khai báo nội dung ứng dụng (Policy > App content)

### A. Ứng dụng tin tức (News apps)
Google yêu cầu ứng dụng tin tức tự khai báo và đáp ứng: ghi nguồn của từng bài (nhà xuất bản hoặc tác giả gốc), cập nhật nội dung thường xuyên, có thông tin liên hệ rõ ràng và dễ thấy trong ứng dụng, nêu nguồn xuất bản với nội dung của bên thứ ba (ứng dụng tổng hợp), và không lấy tiếp thị liên kết hay quảng cáo làm mục đích chính.
* Khai: **Có, là ứng dụng tin tức.**
* Đáp ứng trong ứng dụng: tên báo trên mỗi bài, nút "Đọc bài gốc", cập nhật mỗi 15 đến 30 phút, email liên hệ trong màn Giới thiệu.
* **Việc nên làm thêm:** màn Giới thiệu nên liệt kê **danh sách tên các báo** đang được dùng (để đáp ứng "nêu nguồn xuất bản"). Chưa làm vì phụ thuộc quyết định nguồn tin (mục 0, việc 1).

### B. An toàn dữ liệu (Data safety)
Biểu mẫu bắt buộc ngay cả khi không thu thập dữ liệu.

| Câu hỏi | Trả lời đề xuất | Lý do |
| :--- | :--- | :--- |
| Ứng dụng có thu thập hoặc chia sẻ loại dữ liệu người dùng nào không? | **Không** | Không có tài khoản, không có phân tích hay quảng cáo; bài đã lưu và cài đặt chỉ nằm trên máy |
| Dữ liệu có mã hóa khi truyền không? | **Có** | Toàn bộ qua HTTPS |
| Người dùng có thể yêu cầu xóa dữ liệu không? | Không áp dụng | Không thu thập dữ liệu người dùng |

Hai điểm cần bạn tự cân nhắc trước khi chọn "Không" (**chưa xác minh được trong phiên này**):
1. **Địa chỉ IP trong yêu cầu mạng.** Google cho phép không khai dữ liệu chỉ xử lý tạm thời, không ghi lại. Máy chủ MaNews không lưu IP (đã kiểm tra trong mã Worker), nhưng hạ tầng Cloudflare có nhật ký của riêng họ. Nếu sau này thêm nhật ký hay phân tích thì phải khai lại.
2. **ML Kit (dịch trên máy) của Google.** Hãy đọc trang "Data disclosure" của ML Kit Translation và đối chiếu trước khi bấm "Không".

### C. Các khai báo khác

| Mục | Trả lời |
| :--- | :--- |
| Quảng cáo | **Không có quảng cáo** |
| Mã quảng cáo (Advertising ID) | **Không dùng** (ứng dụng không dùng và không khai quyền liên quan) |
| Truy cập ứng dụng | Mọi chức năng dùng được không cần đăng nhập |
| Đối tượng mục tiêu | **18 tuổi trở lên**; không thu hút trẻ em |
| Ứng dụng chính phủ, tài chính, sức khỏe, VPN | Không |
| Quyền nhạy cảm (vị trí, SMS, danh bạ...) | Không dùng |

### D. Xếp hạng nội dung (IARC)
Trả lời **trung thực theo nội dung thật**: ứng dụng tổng hợp tin tức nên có thể hiển thị tin về tội phạm, tai nạn, xung đột; không có nội dung do người dùng tạo; không mua hàng trong ứng dụng; không chia sẻ vị trí. Nhãn xếp hạng do bảng câu hỏi quyết định, **không nên đoán trước** (bản cũ ghi sẵn "PEGI 3" là chưa có căn cứ). Với ứng dụng tin tức, kết quả thường cao hơn mức dành cho mọi lứa tuổi.

---

## 6. Các bước đưa lên Google Play

1. **Tạo ứng dụng** trong Play Console: tên `MaNews - Đọc Báo Thông Minh`, ngôn ngữ mặc định Tiếng Việt, loại Ứng dụng, Miễn phí.
2. **Trang thông tin cửa hàng:** dán nội dung mục 3, tải đồ họa mục 2.
3. **Nội dung ứng dụng:** làm lần lượt mục 4 và mục 5 (chính sách quyền riêng tư, tin tức, an toàn dữ liệu, quảng cáo, truy cập, đối tượng, xếp hạng).
4. **Kiểm thử kín (Closed testing):** vào Testing > Closed testing, tạo bản phát hành, tải `app-release.aab`, tên bản `1.1.0 (2)`, dán ghi chú ở mục 3.
5. **Tester:** theo trang trợ giúp chính thức của Google (đọc ngày 13/11/2026), **tài khoản cá nhân tạo sau 13/11/2023** phải chạy kiểm thử kín với **ít nhất 12 tester đã tham gia liên tục ít nhất 14 ngày** rồi mới được xin quyền phát hành chính thức (file cũ ghi 20 tester là không còn đúng). Tester rút ra giữa chừng thì không được tính; nếu rút ra rồi vào lại thì 14 ngày phải liên tục. Google thường duyệt đơn trong tối đa 7 ngày. Nếu tài khoản của bạn tạo **trước** ngày đó, Console sẽ cho biết có phải làm bước này không (trang không nói rõ).
6. **Xin quyền phát hành chính thức** khi đủ điều kiện, rồi tạo bản Production.

---

## 7. Sau khi phát hành

* Theo dõi qua Telegram: báo cáo sáng 07:00 và cảnh báo ngừng nạp bài (xem `docs/huong-dan-telegram-bot.md`).
* Khi có yêu cầu gỡ nội dung: `/find <link bài gốc>` rồi `/hide` hoặc `/delete` trong bot; gỡ cả nguồn bằng cách đặt `is_active = 0`.
* Mỗi bản cập nhật: tăng `versionCode`, build lại, tải lên, và nhớ rằng từ 31/8/2026 mọi bản cập nhật phải nhắm `targetSdk` 36 trở lên.

---

## Nguồn tham khảo (đã đọc ngày 13/11/2026)
* Yêu cầu API đích: https://developer.android.com/google/play/requirements/target-sdk
* Yêu cầu kiểm thử kín: https://support.google.com/googleplay/android-developer/answer/14151465
* Quy định ứng dụng tin tức: https://support.google.com/googleplay/android-developer/answer/9935326
* Biểu mẫu An toàn dữ liệu: https://support.google.com/googleplay/android-developer/answer/10787469
* Dữ liệu người dùng và chính sách quyền riêng tư: https://support.google.com/googleplay/android-developer/answer/9888076

Chưa đọc được: trang yêu cầu chi tiết cho ứng dụng tin tức (`answer/10523915`) và bảng câu hỏi xếp hạng nội dung. Hãy đối chiếu khi làm trong Console.
