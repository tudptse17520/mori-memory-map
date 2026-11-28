# Xoá tài khoản Mori — NHÁP (UI17 K)

> Nháp chờ chủ sở hữu duyệt. Play Console yêu cầu cả cách xoá **trong app** lẫn một **địa chỉ web** để yêu cầu xoá
> tài khoản (cho người đã gỡ app): chủ sở hữu cần dựng trang đó và điền `[…URL…]`.

## Trong app (đúng với bản 0.17.0)

1. Mở **Cá nhân → Cài đặt → Quyền riêng tư → Xóa tài khoản** (hoặc **Cá nhân → Xoá tài khoản**).
2. Đọc hộp thoại, bấm **Tiếp tục**.
3. Xác nhận bằng mật khẩu (hoặc chọn lại tài khoản Google), bấm **Xoá vĩnh viễn**.

## Những gì bị xoá

- Tài khoản và thông tin đăng nhập (Firebase Authentication).
- **Trước khi** xoá tài khoản, Mori xoá mọi dữ liệu đám mây của tài khoản (từ 0.18 làm với mọi tài khoản đã đăng nhập, kể cả khi máy này chưa dùng đồng bộ): bản đồng bộ ký ức, tin nhắn bạn đã gửi, các ký ức bạn đã chia sẻ cho bạn bè cùng cảm xúc trên chúng, cảm xúc của bạn trên ảnh bạn bè chia sẻ, vị trí trực tiếp cuối cùng và lựa chọn chia sẻ vị trí, mã mời, các quan hệ bạn bè, danh sách chặn và bạn thân, các yêu cầu đã gửi Mori cùng trả lời, số liệu thiết bị và độ ổn định (`signals`), hồ sơ (tên hiển thị, các ngày mở app). Trên máy: các ngày của chuỗi trò chuyện.
- Nếu không xoá được dữ liệu đám mây (ví dụ mất mạng), **tài khoản không bị xoá** và app báo để bạn thử lại.

## Những gì được giữ

- **Ký ức trên điện thoại này** (ảnh, ghi chú) vẫn ở trên máy và xem được khi không đăng nhập. Muốn xoá chúng: xoá từng
  ký ức trong app, hoặc gỡ app.
- Những ký ức **người khác** đã chia sẻ cho bạn là của họ; khi quan hệ bạn bè bị xoá, tài khoản đã xoá không còn đọc được.

## Yêu cầu xoá qua web

[…URL trang yêu cầu xoá, cách xác minh người yêu cầu, thời hạn xử lý…]
