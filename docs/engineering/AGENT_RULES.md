# Quy tắc công việc dùng chung

[`AGENTS.md`](../../AGENTS.md) ghi chỉ dẫn hiện hành của chủ repo. Tất cả công cụ đọc tài liệu này, bản bàn giao, manifest đã duyệt và tình trạng Git trước khi sửa. Công cụ phải xác nhận rõ SHA, nhánh, quyền và danh sách tệp. Người nhận giữ quyền tác giả của lịch sử và chỉ chọn phạm vi của công việc thực sự được giao.

- Giữ tương thích với thiết kế đã duyệt, luồng điều hướng và API đang dùng. Báo xung đột và dừng thao tác phụ thuộc vào quyết định đó.
- Stage theo đường dẫn hiện có trong task. Tách một thay đổi logic cho mỗi commit và xác minh identity thật. Giữ bí mật, thông tin cá nhân, logs, build outputs và tệp máy ở ngoài Git.
- Lấy manifest và SHA-256 từ nguồn được duyệt độc lập. Khớp tệp, phép toán, nội dung đã stage, thông báo commit và các kiểm thử bắt buộc.
- Thay đổi remote, phát hành, quyền, chia sẻ và merge cần đúng phạm vi cấp quyền. Không sửa quy tắc hoặc bỏ qua gate để hợp thức hóa thay đổi.
- Sau mỗi mốc, lưu trạng thái ở báo cáo của dự án. Đối chiếu lại lịch sử Git, kết quả test và tình trạng PR trước khi tiếp tục ở công cụ khác.

Xác định thư mục gốc bằng `git rev-parse --show-toplevel`. Gói V3 có trạng thái BLOCKED chỉ dùng cho rà soát và mô phỏng trong sandbox không có remote. Mở `START_HERE.md`, `PROMPT_V3.md` và `MEMBER_TASK.json` từ thư mục gói. Task thật cần manifest trên `main` đã duyệt, SHA import và SHA dependency là tổ tiên của base giao việc. Validator và điều kiện kiểm thử lấy từ `main` bảo vệ. Thay đổi workflow, validator, manifest và cấu hình AI cần đợt phê duyệt riêng của chủ repo.
