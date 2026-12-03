# Phát hành bản Android

## Hai kênh (product flavor)

| Flavor | Dùng cho | Cập nhật |
| :--- | :--- | :--- |
| `direct` (mặc định) | APK tải từ manews.mahung.space | Tự cập nhật trong app |
| `play` | Gói AAB nộp Google Play | Google Play lo; không có quyền `REQUEST_INSTALL_PACKAGES`, không có mục cập nhật |

Google Play không cho app tự cài bản cập nhật, nên **không bao giờ nộp bản `direct` lên Play**.
Gói cho Play: `cd android; ./gradlew :app:bundlePlayRelease` → `app/build/outputs/bundle/playRelease/app-play-release.aab`.

## Phát hành APK (có cập nhật trong app)

1. Tăng `versionCode` và `versionName` trong `android/app/build.gradle.kts`.
2. Build thử, chưa đưa gì ra ngoài: `.\tools\publish-apk.ps1 -Notes "Có gì mới"`.
3. Đưa lên: thêm `-Upload`. Script tải APK lên trước, `MaNews-update.json` sau.
4. Sửa link tải trong `E:\MaSpace\lib\apps\manews.ts` rồi deploy MaSpace.

Không mở (GET) một tên tệp mới trên `downloads.mahung.space` trước khi tải nó lên: Cloudflare giữ lỗi 404 nhiều giờ.

## App cập nhật thế nào

* Mỗi lần khởi động, app đọc `https://downloads.mahung.space/MaNews-update.json`. Có `versionCode` lớn hơn bản đang cài thì hiện hộp thoại; bấm "Để sau" thì bản đó không tự hiện lại, vẫn cập nhật được ở Cài đặt.
* App tải APK, đối chiếu kích thước và SHA-256, rồi mở trình cài đặt của Android. Lần đầu người dùng phải cho phép MaNews cài ứng dụng.
* Với một APK mới mà Google Play Protect chưa từng thấy, máy có thể hiện "Nên quét ứng dụng": người dùng chọn quét (gửi APK cho Google) hoặc mở "Chi tiết khác" → "Cài đặt mà không quét".
* Android chỉ cho cài đè khi APK ký cùng khóa: mất `android/keystore/manews-release.jks` là mất khả năng cập nhật.
* Người đang dùng 1.2.1 trở xuống phải tải tay 1.3.0 một lần; từ đó về sau cập nhật trong app.
* Thử với máy chủ khác: build với `-Pmanews.updateBaseUrl=<địa chỉ>/` (địa chỉ `http` còn cần bật `usesCleartextTraffic` tạm thời).
