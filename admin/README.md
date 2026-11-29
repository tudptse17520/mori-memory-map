# Mori Admin

Mori Admin có chế độ demo trên máy, Firestore Emulator và chế độ hosted. Dashboard, dữ liệu người dùng, kiểm duyệt, phát hành và các tác vụ quản trị có giới hạn theo chế độ và quyền đã cấp.

## Chạy demo

```powershell
npm ci
npm run admin
```

Chạy trong `admin`. Server in URL cục bộ, địa chỉ dành cho thiết bị cùng mạng và mã vào của phiên. Demo dùng dữ liệu mẫu trong bộ nhớ. Chỉ mở quyền truy cập mạng riêng nếu cần dùng điện thoại hoặc đồng hồ trong cùng mạng. `npm start` dùng bản web đã build. Có thể chọn cổng với biến `MORI_ADMIN_PORT`.

## Kiểm tra và build

```powershell
npm run check
npm test
npm run build
```

`npm run build:emulator` build web với cấu hình demo của Firebase Emulator. `npm run build:hosted` dùng biến `VITE_FIREBASE_CONFIG` từ tệp môi trường cục bộ mà nhóm cấp riêng. Chế độ hosted xác thực và phân quyền qua Firebase. Duyệt dữ liệu thử, tài khoản và cấu hình trước khi dùng, đồng thời giữ tệp môi trường ngoài Git.

Mori Watch nằm ở [`../wear`](../wear) và dùng luồng thiết lập phù hợp với môi trường demo hoặc hosted. Xem [hướng dẫn repo](../README.md) để chạy kiểm thử Android, Watch và Firestore Rules.
