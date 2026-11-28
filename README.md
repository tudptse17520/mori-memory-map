# Mori - Memory Map

![Mori logo](assets/mori-icon.png)

**Your life, mapped.**

Mori tổ chức ảnh và ghi chú thành ký ức gắn với địa điểm. Bản đồ và dòng thời gian giúp người dùng khám phá lại một chuyến đi, buổi gặp gỡ hoặc cột mốc cá nhân, và chọn những ký ức muốn chia sẻ với bạn bè.

## Thành phần

- **Mori Mobile** dùng Kotlin và Jetpack Compose trong `app/`.
- **Mori Admin** dùng TypeScript và Vite trong `admin/`.
- **Mori Watch** dùng Wear OS trong `wear/`.
- **Firebase** có rules, chỉ mục, Functions và kiểm thử Emulator trong `firebase/`.

## Kiểm thử cục bộ

- Android và Wear dùng JDK 21 và Android SDK 37. Dùng cấu hình Firebase client dành cho môi trường dev do quản trị dự án cung cấp. Đặt cấu hình máy và dịch vụ vào các tệp local được ignore.
- Android và Wear chạy `./gradlew :app:testDebugUnitTest :app:assembleDebug :wear:testDebugUnitTest :wear:assembleDebug`. Dùng `gradlew.bat` trên Windows.
- Admin dùng Node 24 và chạy `npm --prefix admin ci`, `npm --prefix admin run check`, `npm --prefix admin test` và `npm --prefix admin run build`.
- Functions dùng Node 22 và chạy `npm --prefix firebase/functions ci`, sau đó `node --test firebase/functions/notify.test.js`.
- Kiểm thử rules dùng Firebase Emulator và project `demo-mori`. Chạy `npm --prefix firebase/cli ci` và `npm --prefix firebase/tests ci`, sau đó `node firebase/cli/node_modules/firebase-tools/lib/bin/firebase.js emulators:exec --only firestore --project demo-mori "npm --prefix firebase/tests test"`.

## Nguồn gốc và đóng góp

Snapshot được xây dựng từ cây mã canonical của Mori và các thay đổi đã rà. Lịch sử đóng góp gốc được lưu riêng. Quyền tác giả của mã và tài sản thuộc về người đóng góp thực tế. Xem [ghi nhận bên thứ ba](docs/THIRD_PARTY.md), thông báo [Lucide](docs/licenses/lucide-0.460.0.LICENSE.txt), [Feather](docs/licenses/feather.LICENSE.txt) và [quy tắc đóng góp](CONTRIBUTING.md).

Commit nhập `bbaf4355d5a517d9ff1fee857a519e6f29314ef2` được tích hợp bởi `DucTrung1211`. Từ clone chứa bản nhập, dùng `git show -s --format="%P%n%T" bbaf4355d5a517d9ff1fee857a519e6f29314ef2` để đối chiếu commit cha `c61f27f330146338b1c317483e4121fe4756b1c4` và tree đã rà `97d2b0203441c945896963f17c7a61b6ae1b96ec`. Thông tin này xác định nguồn của bản nhập và người thực hiện tích hợp.
