# Danh sách việc trước khi đưa Mori lên Play Console — NHÁP (UI17 K)

> Việc của **chủ sở hữu**; Claude không làm thay (không tạo keystore, không đăng, không publish).

## Ký và bản dựng

- [ ] Tạo keystore phát hành (hoặc dùng Play App Signing với khoá tải lên) ở **ngoài repo**; tạo `keystore.properties`
      ở thư mục gốc repo (Git đã bỏ qua) với `storeFile`, `storePassword`, `keyAlias`, `keyPassword`.
- [ ] `.\gradlew.bat :app:bundleRelease` → `app/build/outputs/bundle/release/app-release.aab` (đã bật R8 + thu gọn tài nguyên).
- [ ] Xác nhận `versionCode` / `versionName` (hiện 18 / 0.18.0).
- [ ] Thêm SHA-1 / SHA-256 của khoá phát hành (và của Play App Signing) vào Firebase (Google Sign-In) và giới hạn khoá API
      của Google cho đúng app + chứng chỉ đó.
- [ ] Giới hạn khoá Vietmap (theo gói của Vietmap) cho app phát hành.

## Firebase

- [ ] Bật Firestore (gói Spark), chọn vị trí (không đổi được sau này).
- [ ] Duyệt rồi **publish** `firebase/firestore.rules` (bản UI17 có thêm `shares.memoryId`: cần publish lại nếu đã publish bản UI16).
- [ ] Cân nhắc App Check.

## Nội dung cửa hàng

- [ ] Đăng `privacy-policy.md` lên một địa chỉ web công khai; điền URL vào Play Console và vào app (hàng "Chính sách quyền riêng tư").
- [ ] Dựng trang yêu cầu xoá tài khoản qua web (`account-deletion.md`); điền URL.
- [ ] Điền "An toàn dữ liệu" theo `data-safety.md`.
- [ ] Phân loại nội dung, đối tượng mục tiêu, quảng cáo (không có), quyền truy cập ứng dụng (tài khoản thử cho người duyệt).
- [ ] Ảnh chụp màn hình cửa hàng: chỉ dữ liệu tổng hợp.
- [ ] Nghiệm thu visual UI01–UI17.


## Ma trận yêu cầu Google Play (UI21, tra trang chính thức ngày 2026-11-15)

Nguồn: [Target API](https://developer.android.com/google/play/requirements/target-sdk), [16 KB](https://developer.android.com/guide/practices/page-sizes),
[Kiểm thử tài khoản cá nhân mới](https://support.google.com/googleplay/android-developer/answer/14151465),
[Ảnh và video](https://support.google.com/googleplay/android-developer/answer/14115180),
[Xoá tài khoản](https://support.google.com/googleplay/android-developer/answer/13327111),
[Thanh toán](https://support.google.com/googleplay/android-developer/answer/9858738).

| Yêu cầu | Tình trạng | Bằng chứng | Còn thiếu | Ai làm |
|---|---|---|---|---|
| API mục tiêu: từ 31/08/2026 app mới và bản cập nhật phải nhắm API 36 (Wear OS: 35) | ĐẠT | `targetSdk = 36` (app), 36 (wear) | — | — |
| AAB + Play App Signing + khoá tải lên | THIẾU | `bundleRelease` build được; chưa có `keystore.properties` | tạo khoá tải lên, bật Play App Signing | chủ sở hữu |
| 16 KB page size (app nhắm 35+; từ 01/02/2027 bản cập nhật không hỗ trợ bị chặn) | xem UI21.6 | thư viện native MapLibre; kiểm `zipalign -c -P 16` | — | agent (kiểm), — |
| Kiểm thử đóng: tài khoản cá nhân tạo sau 13/11/2023 cần ≥ 12 người thử opt-in liên tục ≥ 14 ngày trước khi mở bản production | CHƯA | — | mời 12 người thử, chạy 14 ngày | chủ sở hữu |
| Data safety (Crashlytics, mã cài đặt Firebase/FCM, vị trí, ảnh, micrô, số liệu `signals`, phiếu hỗ trợ) | NHÁP ĐỦ | `docs/store/data-safety.md` (cập nhật 0.18) | điền trong Play Console | chủ sở hữu |
| Chính sách quyền riêng tư có URL công khai | THIẾU URL | `docs/store/privacy-policy.md` | đăng lên web, điền URL vào Play Console và app | chủ sở hữu |
| Xoá tài khoản: đường trong app + trang web yêu cầu xoá | trong app ĐẠT; web THIẾU | Quyền riêng tư → Xoá tài khoản; `account-deletion.md` | trang web công khai + khai trong Data safety | chủ sở hữu |
| Nội dung người dùng tạo (chat, chia sẻ): báo cáo, chặn, kiểm duyệt | ĐẠT | `reports`, `users/{uid}/blocks`, trang Kiểm duyệt | — | — |
| Ảnh và video: `READ_MEDIA_IMAGES` chỉ khi cần truy cập rộng; picker tuỳ chỉnh phải nộp khai báo | RỦI RO | app có thư viện ảnh riêng (đọc toạ độ ảnh để đặt ký ức lên bản đồ; picker hệ thống bỏ toạ độ) + `ACCESS_MEDIA_LOCATION` | nộp khai báo trong Play Console, nêu lý do; có thể bị yêu cầu dùng picker hệ thống | chủ sở hữu (khai), agent (nếu phải đổi) |
| Vị trí (khi dùng app) + dịch vụ tiền cảnh `FOREGROUND_SERVICE_LOCATION` | CẦN KHAI | "Vị trí trực tiếp" (Mori+), không vị trí nền | khai loại dịch vụ tiền cảnh + video minh hoạ | chủ sở hữu |
| Micrô (`RECORD_AUDIO`: video có tiếng, lời kể Mori+) | CẦN KHAI | `data-safety.md` | khai trong Play Console | chủ sở hữu |
| `RECEIVE_BOOT_COMPLETED` (đặt lại nhắc chuỗi ảnh, lễ) | ĐẠT (quyền thường) | receiver không xuất | — | — |
| `USE_FINGERPRINT` / `USE_BIOMETRIC` | ĐẠT | gỡ khỏi manifest hợp nhất (`tools:node="remove"`) | — | — |
| Thanh toán: hàng hoá số phải qua Google Play Billing | ĐẠT (chưa bán) | app không bán Mori+, ghi "Mori chưa thu tiền"; trang Admin không giả định doanh thu | khi bán Mori+: tích hợp Play Billing trước | chủ sở hữu quyết, agent làm |
| Xếp hạng nội dung IARC, đối tượng mục tiêu (không hướng trẻ em), quảng cáo (không) | CHƯA ĐIỀN | — | điền bảng câu hỏi | chủ sở hữu |
| Hướng dẫn truy cập cho người duyệt (tài khoản thử) | THIẾU | — | tạo tài khoản thử riêng, điền mục "Quyền truy cập ứng dụng" | chủ sở hữu |
| Tài liệu cửa hàng: biểu tượng 512, ảnh đặc trưng 1024×500, 2–8 ảnh điện thoại, mô tả ngắn/dài vi+en, danh mục, email, website | biểu tượng ĐẠT; còn lại THIẾU | `docs/store/icon-512.png` | ảnh, mô tả, email, website | chủ sở hữu |
| Xác minh nhà phát triển | CHƯA RÕ | — | làm theo Play Console | chủ sở hữu |
| Android vitals (crash, ANR), Pre-launch report | có công cụ | Crashlytics + `signals.health` từ 0.18 | xem sau khi phát hành thử | chủ sở hữu |
| Ghi chú phát hành, versionCode/Name | 18 / 0.18.0 | `app/build.gradle.kts` | viết ghi chú | chủ sở hữu |
| Wear (Mori Admin trên đồng hồ) | KHÔNG PHÁT HÀNH | gói riêng `com.mori.admin.wear`, không nằm trong AAB của app (UI21.6) | — | — |
