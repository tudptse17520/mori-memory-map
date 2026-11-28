# Quy trình Git cho Mori

Đọc [quy tắc repo](../../AGENTS.md), [quy tắc thực thi](AGENT_RULES.md) và registry của đợt làm việc. Xác nhận nguồn `main` hoặc nhánh phụ thuộc theo manifest. Dùng nhánh ngắn như `feature/mobile-memory-map`, `fix/watch-link` hoặc `docs/setup`. Kiểm tra diff của task, chỉ stage đường dẫn đã giao và chạy các phép thử tương ứng. Commit theo mẫu `type(scope): description` với nội dung một thay đổi hoàn chỉnh.

Trước PR, kiểm tra nguồn gốc code, quyền đối với tài nguyên và cấu hình. Ghi base SHA, dependency, lệnh kiểm thử, kết quả và phương án khôi phục. Người khác chủ task rà diff và kết quả CI. Sau merge, kéo đúng SHA vào checkout sạch, xác minh cấu hình, chạy lại phép thử bắt buộc và cập nhật quản lý khi có quyền.

Khi hai nhánh cùng cần đổi điều hướng, build, tài nguyên hoặc Firebase Rules, trao đổi với người phụ trách hợp đồng trước khi sửa. Rà thay đổi shared trên các bên gọi và ghi rõ thứ tự hợp nhất. Tham khảo [GitHub Flow](https://docs.github.com/en/get-started/using-github/github-flow) và [Conventional Commits](https://www.conventionalcommits.org/en/v1.0.0/).

## Mốc V2 và manifest được bảo vệ

Tách bản nhập mã cũ khỏi nhánh ghi công việc mới. Mỗi gói V2 chạy một chuỗi commit mô phỏng trong repo dùng một lần có Git bundle riêng. Repo mô phỏng không có remote. Các manifest giao việc trong ZIP có trạng thái chờ bản nhập.

Khi import, tài sản và nguồn gốc mã đã được duyệt, chủ repo tạo manifest `member-approved` tại `.github/mori-approvals/<tên-nhánh>.json` trên `main` qua quy trình được bảo vệ. Dùng [schema V2](../../scripts/validation/mori-task-v2.schema.json). `base_sha` là commit chính xác được chọn cho task sau khi `import_tip` và các `dependency_tips` đã được tích hợp. Mỗi manifest ghi các commit theo thứ tự và từng tệp, thao tác, thông điệp cùng Git blob tùy mức phê duyệt. Khi đổi phạm vi hoặc dependency, cấp manifest phiên bản mới với SHA hợp lệ. Main đi tiếp không tự đổi SHA đã duyệt của một nhánh đang làm.

Hook cục bộ đọc `origin/main` để hỗ trợ người góp mã. CI lấy validator và manifest từ commit `main` của PR, đọc commit của PR như dữ liệu, rồi ghi trạng thái `mori/approved-change` lên SHA cần merge. Chủ repo mới kích hoạt ruleset sau khi chạy thử trên repository. Bật PR, review của code owner, giới hạn force push/xóa nhánh và checks `mori/approved-change`, Admin, Android/Wear và Firebase. Xác nhận tên check thật trên GitHub trước khi cấu hình. Dùng client config phát triển có thể công khai trong `MORI_CI_CLIENT_CONFIG_B64`, không dùng thông tin xác thực riêng hoặc config production. Duyệt riêng các thay đổi bootstrap về rules, workflow, validator và approval trên main trước khi áp gate cho thành viên.

Khi chủ repo stage bộ hook để phát hành, đặt Git mode `100755` cho ba hook dưới `.githooks/` để có thể gọi trực tiếp trên Linux. Với máy Windows, [script cài hook](../../scripts/validation/Install-MoriHooks.ps1) xác minh cấu hình hook cũ trước khi đặt `core.hooksPath` cục bộ.
