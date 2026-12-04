<p align="center">
  <img src="assets/mori-icon.png" alt="Logo Mori" width="120" height="120">
</p>

<h1 align="center">Mori - Memory Map</h1>
<p align="center"><em>Your life, mapped.</em></p>

<p align="center">
  Nhật ký ảnh trên Android, sắp xếp theo nơi bạn đã đến và thời điểm bạn muốn nhớ.
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Kotlin-2.2.10-3D4E8D" alt="Kotlin 2.2.10">
  <img src="https://img.shields.io/badge/Compose%20BOM-2026.02.01-3D4E8D" alt="Jetpack Compose BOM 2026.02.01">
  <img src="https://img.shields.io/badge/Android-8.0%2B-3D4E8D" alt="Android 8.0 trở lên">
</p>

<p align="center">
  <a href="https://ductrung1211.github.io/mori/"><strong>Tải ứng dụng Mori cho Android</strong></a>
</p>

<p align="center">
  <a href="#giao-diện">Giao diện</a> ·
  <a href="#tính-năng">Tính năng</a> ·
  <a href="#kiến-trúc">Kiến trúc</a> ·
  <a href="#chạy-dự-án">Chạy dự án</a> ·
  <a href="#nhóm-phát-triển">Nhóm phát triển</a>
</p>

## Tổng quan

Một chuyến đi có thể nằm rải rác trong thư viện ảnh. Với Mori, bạn có thể gom ảnh, ngày giờ, địa điểm và ghi chú vào một ký ức. Khi muốn xem lại, bạn mở dấu ghim trên bản đồ hoặc tìm theo thời gian, rồi chọn ký ức nào muốn chia sẻ với bạn bè.

Mori Mobile là ứng dụng Android chính, với nhóm tính năng mở rộng Mori+ trong cùng ứng dụng. Mori Admin và Mori Watch phục vụ quản trị trên web và Wear OS.

## Giao diện

Ảnh chụp từ ứng dụng thật trên điện thoại Android. Địa chỉ và mã QR cá nhân đã được làm mờ.

### Lưu và xem lại ký ức

<table>
  <tr>
    <td align="center" width="25%"><img src="assets/showcase/phone/map.webp" alt="Bản đồ ký ức với dấu ghim ảnh và sợi chỉ nối các nơi đã đến" width="200"></td>
    <td align="center" width="25%"><img src="assets/showcase/phone/camera.webp" alt="Camera chụp ký ức, chọn bạn bè được xem ngay trên màn hình" width="200"></td>
    <td align="center" width="25%"><img src="assets/showcase/phone/timeline.webp" alt="Dòng thời gian ký ức theo tháng" width="200"></td>
    <td align="center" width="25%"><img src="assets/showcase/phone/calendar.webp" alt="Lịch ký ức với ảnh trong từng ngày" width="200"></td>
  </tr>
  <tr>
    <td align="center"><b>Bản đồ ký ức</b><br><sub>Ảnh ghim đúng nơi chụp, nối bằng sợi chỉ theo thời gian.</sub></td>
    <td align="center"><b>Camera</b><br><sub>Chụp nhanh và chọn ai được xem ngay khi chụp.</sub></td>
    <td align="center"><b>Dòng thời gian</b><br><sub>Xem lại ký ức theo tháng, lọc theo năm.</sub></td>
    <td align="center"><b>Lịch ký ức</b><br><sub>Mỗi ngày có ảnh hiện ngay trên lịch.</sub></td>
  </tr>
</table>

### Chia sẻ và kết nối

<table>
  <tr>
    <td align="center" width="25%"><img src="assets/showcase/phone/detail.webp" alt="Chi tiết một ký ức với người được xem và vị trí" width="200"></td>
    <td align="center" width="25%"><img src="assets/showcase/phone/streak.webp" alt="Chuỗi ảnh theo ngày" width="200"></td>
    <td align="center" width="25%"><img src="assets/showcase/phone/invite.webp" alt="Các cách mời bạn bè" width="200"></td>
    <td align="center" width="25%"><img src="assets/showcase/phone/tap.webp" alt="Mori Tap, chạm hai điện thoại để kết bạn" width="200"></td>
  </tr>
  <tr>
    <td align="center"><b>Chi tiết ký ức</b><br><sub>Thời gian, nơi chụp và người được xem.</sub></td>
    <td align="center"><b>Chuỗi ảnh</b><br><sub>Mỗi ngày lưu một ký ức để giữ chuỗi.</sub></td>
    <td align="center"><b>Mời bạn bè</b><br><sub>Mori Tap, mã QR, mã mời hoặc liên kết.</sub></td>
    <td align="center"><b>Mori Tap</b><br><sub>Chạm hai điện thoại để kết bạn qua NFC hoặc Bluetooth.</sub></td>
  </tr>
</table>

### Mori Admin

<p align="center">
  <img src="assets/showcase/mori-admin.webp" alt="Bảng tổng quan Mori Admin ở chế độ demo" width="850">
  <br><sub>Mori Admin · Bảng tổng quan với dữ liệu mẫu.</sub>
</p>

## Tính năng

### Mori Mobile

| Nhóm | Chức năng |
| --- | --- |
| Tài khoản | Màn hình mở đầu, giới thiệu và hướng dẫn theo màn hình. Đăng ký và đăng nhập qua email, đăng nhập Google hoặc số điện thoại, đặt lại mật khẩu. |
| Bản đồ và ký ức | Xem dấu ghim và cụm ký ức, ảnh của bạn bè đã chia sẻ, lộ trình và mục Ngày này năm xưa. Tạo, chỉnh sửa hoặc xóa ký ức, sắp xếp ảnh và đổi ảnh bìa. |
| Camera và thư viện | Chụp ảnh, quay video, hẹn giờ và chỉnh màu. Photobooth chụp theo loạt rồi ghép ảnh với nền, viền và phụ kiện. Nhập ảnh từ thư viện và rà lại nhóm ảnh Mori đề xuất. Camera có chế độ màn ngoài và xem trước trên hai màn hình ở thiết bị gập tương thích. |
| Tìm và xem lại | Dòng thời gian, lịch ký ức, tìm kiếm, bộ lọc bản đồ và dòng thời gian, thống kê cá nhân và phần Năm của tôi. |
| Bạn bè và trò chuyện | Tìm bạn, gửi lời mời và kết bạn qua QR. Chia sẻ ký ức theo người nhận, thả cảm xúc, chat một-một theo thời gian thực, gửi ảnh và tin thoại, trích dẫn để trả lời và quản lý đoạn chat. |
| Sử dụng hằng ngày | Photo Streak, Chat Streak, tiện ích ảnh trên màn hình chính, nhắc lưu ký ức, thông báo theo loại, hồ sơ và cài đặt quyền Android. |

### Mori+

Các tính năng Mori+ có thể dùng trong bản debug hoặc bản dựng được bật chế độ trải nghiệm Mori+.

- **Khám phá** gồm Thế giới 3D có thể phát lại hành trình, Hộ chiếu Việt Nam và thế giới, chuyến đi, tour bản đồ và Bản đồ nghệ thuật.
- **Xem lại ký ức** qua Chòm sao theo năm, Lọ đom đóm và Viên nang thời gian mở theo ngày hoặc địa điểm. Có thể lưu ghi âm vào từng ký ức.
- **Kết nối bạn bè** qua Duo Map, những nơi từng ghé chung, lời nhắn mở tại địa điểm và vị trí trực tiếp khi cả hai đồng ý.
- **Cá nhân hóa** với Camera Studio, màu sắc, hình nền, phông chữ và kiểu ngọn lửa cho các mốc chuỗi.

<details>
<summary><strong>Mori Admin và Mori Watch</strong></summary>

- **Mori Admin** có bảng chỉ số và phân tích hoạt động, người dùng, báo cáo kiểm duyệt, phiếu hỗ trợ, tác vụ, thông báo trong ứng dụng và push. Nhóm quản trị có thể kiểm tra phiên bản, đặt ngưỡng cập nhật, lên lịch bảo trì, liên kết đồng hồ và tra nhật ký thao tác theo quyền được cấp. Chế độ demo có dữ liệu mô phỏng cho cả các màn doanh thu, giá và khuyến mãi.
- **Mori Watch** hiển thị tổng quan, xu hướng, luồng thay đổi và danh sách báo cáo. Đồng hồ đã liên kết có thể xử lý báo cáo và quản lý lịch bảo trì theo quyền. Có Tile và complication để mở nhanh. Chế độ demo lấy số liệu từ Mori Admin trong cùng mạng.

</details>

## Kiến trúc

Mori Mobile tổ chức mã theo tính năng. Composable hiển thị trạng thái và chuyển thao tác về ViewModel. ViewModel công bố trạng thái qua `StateFlow`, còn repository phụ trách tệp cục bộ và dịch vụ từ xa. Ảnh và chỉ mục ký ức được lưu trên thiết bị theo tài khoản. Đồng bộ ký ức lên Firestore được bật theo lựa chọn của người dùng.

```mermaid
flowchart TD
    mobile["Mori Mobile"]
    adminWeb["Mori Admin"]
    watch["Mori Watch"]
    auth["Firebase Authentication"]
    firestore["Cloud Firestore và Security Rules"]
    functions["Cloud Functions"]
    messaging["Firebase Cloud Messaging"]
    localStorage["Tệp và chỉ mục cục bộ"]
    maps["Vietmap"]

    mobile --> localStorage
    mobile --> maps
    mobile --> auth
    mobile --> firestore
    adminWeb --> auth
    adminWeb --> firestore
    adminWeb -->|"Thông báo theo chủ đề"| messaging
    watch --> auth
    watch --> firestore
    watch -->|"Chế độ demo qua LAN"| adminWeb
    firestore -->|"Sự kiện tài liệu"| functions
    functions --> messaging
    messaging --> mobile
```

Firebase Authentication xác thực phiên đăng nhập. Firestore lưu dữ liệu đồng bộ, quan hệ bạn bè, chia sẻ, đoạn chat và cấu hình quản trị. Cloud Functions xử lý sự kiện Firestore để gửi thông báo hoạt động qua FCM. Firebase Crashlytics nhận báo cáo lỗi từ bản release. MapLibre hiển thị nền bản đồ Vietmap khi có cấu hình.

## Công nghệ

| Thành phần | Phiên bản trong cấu hình |
| --- | --- |
| Android và Wear OS | JDK 21, Gradle 9.6.0, AGP 9.4.0, Kotlin 2.2.10, Compose BOM 2026.02.01, Compose for Wear 1.7.1 |
| Android SDK | Compile SDK 37, target SDK 36. Mobile từ API 26, Watch từ API 30. |
| Ảnh, video và bản đồ | CameraX 1.6.2, Media3 1.10.1, MapLibre Native 13.7.1, Filament 1.75.1, ZXing 3.5.4 |
| Admin | Node.js 24, React 19.3.1, TypeScript 6.0.3, Vite 8.3.5, Firebase JS SDK 13.1.0 |
| Firebase | Android BoM 34.19.0, Firebase CLI 15.34.2. Cloud Functions dùng Node.js 22, Firebase Functions SDK 6.6.0 và Admin SDK 13.6.0. |

## Cấu trúc kho mã

```text
mori-memory-map/
├── app/                   Mori Mobile và các màn Mori+
├── admin/                 Mori Admin và máy chủ demo
├── wear/                  Ứng dụng quản trị Wear OS
├── firebase/
│   ├── cli/               Firebase CLI cho môi trường phát triển
│   ├── functions/         Xử lý sự kiện Firestore và gửi FCM
│   ├── tests/             Kiểm thử Firestore Security Rules
│   └── firestore.rules   Quyền truy cập Firestore
├── gradle/                Gradle Wrapper và danh mục phiên bản
├── assets/                Tài nguyên giới thiệu dự án
├── docs/                  Hợp đồng kỹ thuật, quyền riêng tư và giấy phép
└── .github/workflows/     Kiểm tra pull request
```

Xem thêm [điều hướng](docs/navigation-contract.md), [quản lý trạng thái](docs/state-management-contract.md), [hiện thực thiết kế](docs/design-implementation-contract.md) và [chiến lược kiểm thử](docs/testing-strategy.md).

## Chạy dự án

```bash
git clone https://github.com/tudptse17520/mori-memory-map.git
cd mori-memory-map
```

### Android và Wear OS

1. Cài JDK 21, Android Studio, Android SDK Platform 37 và Android SDK Platform-Tools. Chọn JDK 21 cho Gradle và đặt `sdk.dir` trong `local.properties` nếu Android Studio chưa tạo tệp.
2. Đặt cấu hình Firebase **dành cho môi trường phát triển** vào `app/google-services.json`. Firebase project phải có ứng dụng Android `com.mori.memorymap`. Bật phương thức đăng nhập tương ứng với luồng cần thử và đăng ký dấu vân tay chứng chỉ debug khi phương thức yêu cầu.
3. Chọn cấu hình chạy `app` với điện thoại hoặc emulator Android. Chọn `wear` với đồng hồ hoặc Wear OS emulator. Trên Windows, dùng `.\gradlew.bat` thay cho `./gradlew`.

```bash
./gradlew :app:testDebugUnitTest :app:assembleDebug :wear:testDebugUnitTest :wear:assembleDebug
```

Để thử nền bản đồ Vietmap, đặt `VIETMAP_TILEMAP_KEY` trong `local.properties` bằng cấu hình dev được cấp. Với Watch, chạy Admin demo rồi nhập địa chỉ máy chủ và mã phiên trên đồng hồ cùng mạng. Để thử quyền quản trị qua Firebase, dùng cấu hình web dev trong `admin/.env.hosted.local` và liên kết đồng hồ từ Mori Admin.

### Mori Admin

Dùng Node.js 24. Lệnh `admin` build giao diện, khởi động máy chủ demo và in địa chỉ cùng mã phiên.

```bash
npm --prefix admin ci
npm --prefix admin run admin
```

```bash
npm --prefix admin run check
npm --prefix admin test
npm --prefix admin run build
```

Xem [hướng dẫn Mori Admin](admin/README.md) để cấu hình chế độ hosted với `VITE_FIREBASE_CONFIG` của Firebase project dev.

### Firebase Emulator và kiểm thử backend

Với Node.js 24 và JDK 21, chạy từ thư mục gốc. Lệnh đầu khởi động Auth và Firestore Emulator cho dự án cục bộ `demo-mori`. Dừng emulator trước khi chạy lệnh kiểm thử bên dưới để cổng Firestore có thể được dùng lại.

```bash
npm --prefix firebase/cli ci
node firebase/cli/node_modules/firebase-tools/lib/bin/firebase.js emulators:start --only auth,firestore --project demo-mori
```

Khi emulator đang chạy, dùng `npm --prefix admin run dev -- --mode emulator` để mở Admin. Với Wear OS emulator, dùng `./gradlew :wear:installDebug -PmoriWearEmulator=true`.

```bash
npm --prefix firebase/tests ci
node firebase/cli/node_modules/firebase-tools/lib/bin/firebase.js emulators:exec --only firestore --project demo-mori "npm --prefix firebase/tests test"
```

Với Node.js 22, chạy kiểm thử hàm gửi thông báo.

```bash
npm --prefix firebase/functions ci
node --test firebase/functions/notify.test.js
```

## Trạng thái phát triển

- **Đã triển khai trong mã nguồn** · Mori Mobile 0.19.27, Mori Watch 0.4.0, Mori Admin ở chế độ demo, Emulator và hosted, cùng backend Firebase.
- **Đang phát triển** · Các luồng quản lý đoạn chat và cập nhật APK trực tiếp đang được hoàn thiện. Việc kiểm thử và triển khai cấu hình Firebase theo từng môi trường có tiến độ riêng.
- **Cần kiểm chứng thêm** · Luồng gửi và nhận thông báo trên các cấu hình Android, khả năng truy cập với TalkBack và Camera trên nhiều dòng máy gập.
- **Hướng tiếp theo** · Hoàn thiện kiểm thử theo thiết bị và điều kiện phát hành. Giao diện gói Mori+ đã có trong mã nguồn, còn tích hợp thanh toán vẫn là hạng mục riêng.

## Nhóm phát triển

| Đoàn Phạm Thanh Tú | Trần Đức Trung | Trần Chí Trung |
| :---: | :---: | :---: |
| <a href="https://github.com/tudptse17520"><img src="https://github.com/tudptse17520.png?size=96" width="48" height="48" alt="GitHub của Đoàn Phạm Thanh Tú"></a> | <a href="https://github.com/DucTrung1211"><img src="https://github.com/DucTrung1211.png?size=96" width="48" height="48" alt="GitHub của Trần Đức Trung"></a> | <a href="https://github.com/ChiTrung293"><img src="https://github.com/ChiTrung293.png?size=96" width="48" height="48" alt="GitHub của Trần Chí Trung"></a> |
| Nhóm trưởng | Thành viên | Thành viên |

## Quyền riêng tư và bảo mật

- Ký ức mặc định ở chế độ **Chỉ mình tôi**. Khi chia sẻ, quyền đọc phụ thuộc vào người nhận và quan hệ bạn bè. Vị trí trực tiếp cần sự đồng ý của cả hai và có thể dừng trong ứng dụng.
- Firebase Security Rules kiểm tra phiên và quyền truy cập dữ liệu, kể cả quyền quản trị. Cài đặt có các mục quản lý quyền, đồng bộ, xuất dữ liệu và xóa tài khoản.

Xem [chính sách quyền riêng tư](docs/store/privacy-policy.md), [an toàn dữ liệu](docs/store/data-safety.md), [xóa tài khoản](docs/store/account-deletion.md) và [cách báo vấn đề bảo mật](SECURITY.md).

## Đóng góp và ghi nhận

Đọc [hướng dẫn đóng góp](CONTRIBUTING.md) trước khi mở pull request. Quyền tác giả của mã và tài sản thuộc về những người đóng góp thực tế.

`DucTrung1211` tích hợp bản nhập từ cây mã đã rà `97d2b0203441c945896963f17c7a61b6ae1b96ec`, với commit cha `c61f27f330146338b1c317483e4121fe4756b1c4`. [Commit nhập](https://github.com/tudptse17520/mori-memory-map/commit/bbaf4355d5a517d9ff1fee857a519e6f29314ef2).

Xem [ghi nhận thành phần bên thứ ba](docs/THIRD_PARTY.md) và thông báo giấy phép của [Lucide](docs/licenses/lucide-0.460.0.LICENSE.txt) và [Feather](docs/licenses/feather.LICENSE.txt).

---

<p align="center">
  <em>Your life, mapped.</em><br>
  Mori - Memory Map Team · 2026
</p>
