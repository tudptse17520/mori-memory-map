# GitHub Flow cho Mori

1. Cập nhật `origin/main` và tạo nhánh ngắn hạn theo công việc. Ghi rõ PR phụ thuộc và kiểm tra lại base khi dependency vào `main`.
2. Stage đúng tệp trong diff, dùng commit theo mẫu `type(scope): description` và chạy các kiểm thử cần thiết. Kiểm tra bí mật, quyền với tài nguyên và khả năng ghép với nhánh đích.
3. Push nhánh và mở PR. Ghi phạm vi, dependency, lệnh kiểm thử và kết quả. Người khác chủ task rà diff và CI. Xử lý xung đột, nhận xét và các checks theo quy tắc GitHub trước khi merge.
4. Merge qua GitHub và xác minh SHA trên `main`. Thống nhất thứ tự khi nhiều PR chạm điều hướng, build, tài nguyên hoặc Firebase Rules.

Xem [hướng dẫn đóng góp](../../CONTRIBUTING.md), [tiêu chí hoàn thành](DEFINITION_OF_DONE.md), [GitHub Flow](https://docs.github.com/en/get-started/using-github/github-flow) và [Conventional Commits](https://www.conventionalcommits.org/en/v1.0.0/).

## Nhánh và commit

`main` là nhánh tích hợp ổn định. Dùng `feature/` cho chức năng mới, `fix/` cho sửa lỗi, `test/` cho kiểm thử, `refactor/` cho tái cấu trúc, `chore/` cho bảo trì, `docs/` cho tài liệu và `ci/` cho pipeline. Đặt tên theo hành vi hoặc thành phần. Sau merge, chỉ xóa nhánh khi các PR và công việc phụ thuộc đã đổi base hoặc hoàn tất.

Mỗi commit chứa một thay đổi logic có thể review hoặc hoàn tác riêng. Test phục vụ thay đổi đó có thể đi cùng trong commit. Stage từng tệp liên quan và xem `git diff --cached` trước khi commit. Tách chỉnh sửa độc lập và thay đổi định dạng hàng loạt khỏi commit tính năng.

## Phát hành

Tạo tag có chú thích theo `vMAJOR.MINOR.PATCH` tại SHA đã xác minh trên `main`. Gắn GitHub Release với tag, ghi các PR, thay đổi tương thích, kết quả kiểm thử và tài sản phát hành được duyệt. Giữ nguyên tag đã công bố để có thể tái tạo đúng phiên bản.

## Kiểm tra kỹ thuật

Android/Wear, Admin và Firebase chạy trên cây merge thử của GitHub. Repository quality kiểm tra xung đột, whitespace, mode, tệp nhạy cảm, hướng dẫn riêng và mẫu bí mật trong các commit đưa vào PR. Chủ repository quản lý ruleset, required review và checks trong GitHub. Xác minh tên check thực tế và tác động trước khi cập nhật cấu hình.

Hook cục bộ kiểm tra file stage, commit message và push. Dùng [script cài hook](../../scripts/validation/Install-MoriHooks.ps1) trên Windows hoặc `git config --local core.hooksPath .githooks` sau khi xác minh checkout chưa có hook khác. Không push trực tiếp vào `main` hoặc force push.

Dùng Firebase dev có thể chia sẻ cho CI. Giữ cấu hình production, khóa ký và dữ liệu cá nhân ở kênh riêng. Task Manifest trong gói bàn giao mô tả phạm vi và dependency. Các script xác minh gói cũ phục vụ hồ sơ lịch sử.

Giữ nguồn gốc bản nhập và giấy phép trong [README](../../README.md). Lịch sử phát triển gốc và hồ sơ bàn giao được lưu riêng.
