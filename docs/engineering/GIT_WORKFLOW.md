# GitHub Flow cho Mori

1. Cập nhật `origin/main` và tạo nhánh ngắn hạn theo công việc với các tiền tố `feature/`, `fix/`, `test/`, `chore/`, `ci/` hoặc `docs/`. Ghi rõ PR phụ thuộc. Kiểm tra lại base khi dependency vào `main`.
2. Stage đúng tệp trong diff, dùng commit theo mẫu `type(scope): description`, chạy các kiểm thử cần thiết. Kiểm tra bí mật, quyền với tài nguyên và khả năng ghép với nhánh đích.
3. Push nhánh và mở PR. Ghi phạm vi, dependency, lệnh kiểm thử và kết quả. Người khác chủ task rà diff và CI. Xử lý xung đột, nhận xét và các checks theo quy tắc GitHub trước khi merge.
4. Merge qua GitHub và xác minh SHA trên `main`. Thống nhất thứ tự khi nhiều PR chạm điều hướng, build, tài nguyên hoặc Firebase Rules.

Xem [hướng dẫn đóng góp](../../CONTRIBUTING.md), [tiêu chí hoàn thành](DEFINITION_OF_DONE.md), [GitHub Flow](https://docs.github.com/en/get-started/using-github/github-flow) và [Conventional Commits](https://www.conventionalcommits.org/en/v1.0.0/).

## Kiểm tra kỹ thuật

Android/Wear, Admin và Firebase chạy trên cây merge thử của GitHub. Repository quality kiểm tra xung đột, whitespace, mode, tệp nhạy cảm, hướng dẫn riêng và mẫu bí mật trong các commit đưa vào PR. Chủ repository quản lý ruleset, required review và checks trong GitHub. Xác minh tên check thực tế và tác động trước khi cập nhật cấu hình.

Hook cục bộ kiểm tra file stage, commit message và push. Dùng [script cài hook](../../scripts/validation/Install-MoriHooks.ps1) trên Windows hoặc `git config --local core.hooksPath .githooks` sau khi xác minh checkout chưa có hook khác. Không push trực tiếp vào `main` hoặc force push.

Dùng Firebase dev có thể chia sẻ cho CI. Giữ cấu hình production, khóa ký và dữ liệu cá nhân ở kênh riêng. Task Manifest trong gói bàn giao mô tả phạm vi và dependency. Các script xác minh gói cũ phục vụ hồ sơ lịch sử.

Giữ nguồn gốc bản nhập và giấy phép trong [README](../../README.md). Lịch sử phát triển gốc và hồ sơ bàn giao được lưu riêng.
