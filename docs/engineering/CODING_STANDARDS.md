# Tiêu chuẩn mã nguồn

Compose đọc state bất biến và phát event cho ViewModel. Tác vụ I/O đi qua repository. Bảo toàn ngữ cảnh điều hướng, người nhận và nguồn ảnh. Giữ pin phiên bản Gradle và npm.

Ở Admin và Watch, quyền và dữ liệu phải được xác nhận ở backend trước khi ghi nhận thành công. Khi cập nhật cấu hình liên nền tảng, giữ các trường bên ngoài phạm vi ghi. Rà loại dữ liệu, fallbacks, lỗi retry và tình huống sau khi đổi tài khoản.
