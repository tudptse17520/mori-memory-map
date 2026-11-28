# Xử lý dữ liệu nhạy cảm

Cấp đúng quyền môi trường. Không commit hoặc dán giá trị của API secret, key cá nhân, token, cấu hình cục bộ, khóa ký và dữ liệu người dùng. Dùng bộ emulator với dữ liệu thử. Khi thấy khả năng lộ bí mật, ghi đường dẫn và loại mà không chép giá trị, liên hệ chủ dự án để thu hồi và thay khóa.

Pipeline kiểm tra code bên ngoài dùng quyền tối thiểu. Workflow, manifest, ruleset và vùng cấu hình dùng chung cần người rà soát độc lập. Xem [Firebase Security Checklist](https://firebase.google.com/support/guides/security-checklist).
