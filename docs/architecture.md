# Kiến trúc Mori

Mori Mobile và Mori Watch là hai module Android dùng Kotlin và Jetpack Compose. Mori Admin là ứng dụng web React và TypeScript. Các chế độ Admin demo, Firebase Emulator và hosted có cấu hình và ranh giới dữ liệu riêng.

## Trạng thái và điều hướng

Composable hiển thị trạng thái bất biến và chuyển tương tác về ViewModel. ViewModel công bố trạng thái qua `StateFlow` và gọi repository để đọc hoặc ghi dữ liệu. Điều hướng giữ kiểu dữ liệu của màn gọi, ngữ cảnh chụp và người nhận khi quay về hoặc khôi phục tiến trình.

## Dữ liệu

Repository tách tệp ảnh và chỉ mục cục bộ theo phiên người dùng. Mã đồng bộ lưu dữ liệu trên Firestore khi được bật. Firebase Authentication xác thực phiên. Firestore Security Rules kiểm tra quyền đọc và ghi của chủ sở hữu, người được chia sẻ và quản trị viên. Cloud Functions chuyển các sự kiện được hỗ trợ thành thông báo FCM.

## Các hợp đồng liên quan

- [Thiết kế và khả năng truy cập](design-implementation-contract.md)
- [Điều hướng và khôi phục](navigation-contract.md)
- [Quản lý trạng thái](state-management-contract.md)
- [Kiểm thử](testing-strategy.md)
