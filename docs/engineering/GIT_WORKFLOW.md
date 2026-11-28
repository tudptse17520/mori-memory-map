# Quy trình Git cho Mori

Đọc [hướng dẫn đóng góp](../../CONTRIBUTING.md), [tiêu chí hoàn thành](DEFINITION_OF_DONE.md) và registry của đợt làm việc. Xác nhận nguồn `main` hoặc nhánh phụ thuộc theo manifest. Đặt tên nhánh theo chức năng và loại công việc, như `feature/`, `fix/`, `test/`, `chore/`, `ci/` hoặc `docs/`. Kiểm tra diff của task, chỉ stage đường dẫn đã giao và chạy các phép thử tương ứng. Commit theo mẫu `type(scope): description` với nội dung một thay đổi hoàn chỉnh.

Trước PR, kiểm tra nguồn gốc code, quyền đối với tài nguyên và cấu hình. Ghi base SHA, dependency, lệnh kiểm thử, kết quả và phương án khôi phục. Người khác chủ task rà diff và kết quả CI. Sau merge, kéo đúng SHA vào checkout sạch, xác minh cấu hình, chạy lại phép thử bắt buộc và cập nhật quản lý khi có quyền.

Khi hai nhánh cùng cần đổi điều hướng, build, tài nguyên hoặc Firebase Rules, trao đổi với người phụ trách hợp đồng trước khi sửa. Rà thay đổi shared trên các bên gọi và ghi rõ thứ tự hợp nhất. Tham khảo [GitHub Flow](https://docs.github.com/en/get-started/using-github/github-flow) và [Conventional Commits](https://www.conventionalcommits.org/en/v1.0.0/).

## Snapshot công khai và manifest được bảo vệ

Tách bản nhập mã nguồn khỏi nhánh công việc mới. Đối chiếu parent, tree và nguồn gốc của commit nhập theo README. Giữ lịch sử gốc và dữ liệu quy trình nội bộ trong bản lưu riêng.

Sau khi bản nhập đã tích hợp, chủ repo tạo manifest `member-approved` tại `.github/mori-approvals/<tên-nhánh>.json` trên `main` qua quy trình được bảo vệ. Dùng [schema V3](mori-task-v3.schema.json). `import_tip` là SHA nhập đã tích hợp. Chọn `base_sha` có `import_tip` và các `dependency_tips` làm tổ tiên. Manifest ghi owner, reviewer, thứ tự commit, tệp, thao tác, blob đích, test bắt buộc và tiêu chí nghiệm thu. Khi đổi phạm vi hoặc dependency, cấp manifest phiên bản mới với SHA hợp lệ.

Hook cục bộ đọc `origin/main` để hỗ trợ người góp mã. CI lấy validator và manifest từ commit `main` của PR, đọc commit của PR như dữ liệu, rồi ghi trạng thái `mori/approved-change` lên SHA cần merge. Chủ repo mới kích hoạt ruleset sau khi chạy thử trên repository. Bật PR, review của code owner, giới hạn force push/xóa nhánh và checks `mori/approved-change`, Admin, Android/Wear và Firebase. Xác nhận tên check thật trên GitHub trước khi cấu hình. Dùng client config phát triển có thể công khai trong `MORI_CI_CLIENT_CONFIG_B64`, không dùng thông tin xác thực riêng hoặc config production. Duyệt riêng các thay đổi bootstrap về rules, workflow, validator và approval trên main trước khi áp gate cho thành viên.

Khi chủ repo stage bộ hook để phát hành, đặt Git mode `100755` cho ba hook dưới `.githooks/` để có thể gọi trực tiếp trên Linux. Với máy Windows, [script cài hook](../../scripts/validation/Install-MoriHooks.ps1) xác minh cấu hình hook cũ trước khi đặt `core.hooksPath` cục bộ.
