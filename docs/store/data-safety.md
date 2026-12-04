# Khai báo an toàn dữ liệu (Play Console) — NHÁP (UI17 K)

> Nháp chờ chủ sở hữu duyệt và tự điền trong Play Console. Bảng theo đúng bản 0.18.0 (cập nhật 04/12/2026: Hành trình; 17/11/2026); các ô "chờ xác nhận" cần chủ
> sở hữu quyết định cách hiểu định nghĩa của Google.

## Thu thập (rời thiết bị)

| Loại (Play) | Dữ liệu | Khi nào | Bắt buộc? | Mục đích | Mã hoá khi truyền |
|---|---|---|---|---|---|
| Thông tin cá nhân → Tên | Tên hiển thị | Tạo tài khoản; Bạn bè | Không (chỉ khi dùng tài khoản) | Chức năng ứng dụng, quản lý tài khoản | Có (TLS) |
| Thông tin cá nhân → Email | Email | Tạo / đăng nhập tài khoản | Không | Quản lý tài khoản | Có |
| Vị trí → Gần đúng | Vị trí ký ức làm tròn ~1 km | Chỉ khi bật Đồng bộ | Không | Chức năng ứng dụng | Có |
| Vị trí → Chính xác | Toạ độ của một ký ức | Chỉ khi bật "Vị trí chính xác" lúc chia sẻ cho một bạn, hoặc bật "Nơi chụp với bạn bè" (mặc định tắt) cho các ký ức chia sẻ theo nhóm | Không | Chức năng ứng dụng | Có |
| Vị trí → Chính xác | Vị trí hiện tại, chỉ bản mới nhất ("Vị trí trực tiếp", Mori+) | Chỉ khi người dùng tự bật với một người bạn và người đó cũng bật; liên tục trong thời hạn người dùng chọn, **kể cả khi app ở nền**, qua dịch vụ tiền cảnh có thông báo | Không | Chức năng ứng dụng | Có |
| Vị trí → Chính xác | Đường đi đã ghi ("Hành trình"): các điểm vị trí rút gọn kèm giờ, theo ngày | Chỉ khi người dùng tự bật; liên tục khi bật, **kể cả khi app ở nền** (dịch vụ tiền cảnh có thông báo; `ACCESS_BACKGROUND_LOCATION` để chạy lại sau khởi động máy); 3 ngày gần nhất gửi cho bạn bè chỉ khi chọn "Bạn thân"/"Bạn bè"; đường (không tài khoản) gửi Vietmap để khớp bản đồ khi máy chủ bật | Không | Chức năng ứng dụng | Có |
| Ảnh và video → Ảnh | Ảnh nhỏ (≤ 90 KB) của ký ức | Chỉ khi chia sẻ cho một bạn trong app | Không | Chức năng ứng dụng | Có |
| Hoạt động trong ứng dụng → Lượt tương tác trong ứng dụng | Ngày mở app (chỉ ngày, ≤ 35 ngày gần nhất, từ 14/11/2026) | Khi đã đăng nhập, mỗi ngày một lần | Có, khi dùng tài khoản | Phân tích (số người dùng hằng ngày, tỉ lệ quay lại của chính Mori, không qua bên thứ ba) | Có |
| Nội dung do người dùng tạo | Tiêu đề, ghi chú, ngày, tên địa điểm | Đồng bộ; chia sẻ cho bạn | Không | Chức năng ứng dụng | Có |
| Thông tin ứng dụng và hiệu suất → Nhật ký sự cố | Báo lỗi Crashlytics (dấu vết lỗi, máy, phiên bản) | Khi app lỗi, chỉ bản phát hành (từ 0.18.0) | Có | Phân tích, sửa lỗi | Có |
| Thông tin ứng dụng và hiệu suất → Chẩn đoán | Số lần mở app, số lần lỗi, số lần treo (ANR) theo ngày và phiên bản | Khi đã đăng nhập, khi app mở | Có, khi dùng tài khoản | Phân tích (độ ổn định của chính Mori) | Có |
| Thiết bị hoặc mã nhận dạng khác | Tên máy, bản Android, phiên bản Mori, ngôn ngữ; mã cài đặt Crashlytics; mã nhận thông báo Firebase Cloud Messaging (để nhận thông báo đẩy theo nhóm "mọi người" / "Mori+") | Khi đã đăng nhập; khi app lỗi | Có, khi dùng tài khoản | Phân tích | Có |
| Hoạt động trong ứng dụng → Lượt tương tác khác | Số lượng ký ức, ảnh, video, lời kể, ghi chú, ký ức có vị trí, viên nang, dung lượng trên máy (chỉ số đếm, không nội dung) | Khi đã đăng nhập, khi số thay đổi | Có, khi dùng tài khoản | Phân tích | Có |
| Thông tin cá nhân → Địa chỉ (khu vực) | Tỉnh thành người dùng tự chọn | Chỉ khi tự chọn trong Sửa hồ sơ | Không | Phân tích | Có |
| Tin nhắn → Tin nhắn khác trong ứng dụng | Nội dung yêu cầu gửi Mori ("Góp ý & hỗ trợ"), kể cả yêu cầu bản sao hoặc xoá dữ liệu | Chỉ khi người dùng gửi | Không | Hỗ trợ khách hàng | Có |

Video ký ức (giữ nút chụp để quay, có tiếng từ micrô) nằm trong bộ nhớ riêng của app trên máy, không rời thiết bị:
không đồng bộ, không gửi bạn bè, nên không thuộc mục "Thu thập". Ký ức video lên đám mây hoặc gửi bạn bè chỉ bằng ảnh
nhỏ của khung hình đầu, như ký ức ảnh. Quyền `RECORD_AUDIO` vẫn phải khai trong phần quyền của Play Console. Từ 13/11/2026 micro còn dùng cho "Nhật ký giọng nói" (Mori+): lời kể tối đa 60 giây gắn vào một ký ức, chỉ ghi khi người dùng bấm ghi, lưu trên máy (tệp AAC cạnh ảnh), không tải lên, không gửi cho bạn bè, xoá cùng ký ức; không thu thập dữ liệu mới.

"Vị trí trực tiếp" (Mori+, 2026-11-12; từ 17/11/2026 chạy cả khi app ở nền) dùng `FOREGROUND_SERVICE` và
`FOREGROUND_SERVICE_LOCATION`: một dịch vụ tiền cảnh loại vị trí chỉ được khởi động khi app đang hiện, rồi chạy tiếp khi
rời app hoặc tắt màn hình cho tới khi hết thời hạn người dùng chọn hoặc người dùng bấm "Dừng"; luôn có thông báo. Không
dùng `ACCESS_BACKGROUND_LOCATION` cho tính năng này. Play Console yêu cầu khai báo loại dịch vụ tiền cảnh này (mô tả + video ngắn) trong
phần "Nội dung ứng dụng" trước khi phát hành: việc của chủ sở hữu. Mô tả gợi ý: "Người dùng tự bật chia sẻ vị trí trực
tiếp với một người bạn, người đó cũng phải bật; vị trí mới nhất được gửi liên tục, kể cả khi rời app, trong thời hạn người
dùng chọn; thông báo luôn hiện và có nút Dừng." Video: bật chia sẻ trong app, rời app, kéo thanh thông báo xuống thấy
"Đang chia sẻ vị trí", bấm Dừng.

"Hành trình" (03/12/2026) dùng `ACCESS_BACKGROUND_LOCATION` cùng dịch vụ tiền cảnh loại vị trí. Trước khi phát hành
trên Play, chủ sở hữu khai báo **Quyền vị trí** (Location permissions) trong "Nội dung ứng dụng": tính năng chính cần vị
trí nền là vẽ lại đúng con đường người dùng đã đi trong ngày; trong app có màn công bố rõ ràng trước khi xin quyền.
Video ngắn: Bản đồ → Hành trình → bật công tắc → màn "Mori ghi lại vị trí của bạn" → Đồng ý → chọn "Luôn cho phép" → rời
app, thấy thông báo "Mori đang ghi hành trình" → quay lại thấy đường đã đi trên bản đồ.

## Không thu thập

Danh bạ, lịch sử duyệt web, dữ liệu sức khoẻ, tài chính, mã định danh quảng cáo. Không có SDK quảng cáo. Từ 0.18.0 có Firebase Crashlytics (báo lỗi); số liệu thiết bị, số ký ức và độ ổn định do chính Mori ghi vào `signals/{uid}`, chỉ người dùng và đội quản trị đọc được, không gửi bên thứ ba khác.

## Chia sẻ với bên thứ ba (chờ xác nhận)

- Vietmap: yêu cầu ô bản đồ (vùng đang xem; Bản đồ đôi: vùng bao quanh nơi của hai người). Chờ chủ sở hữu xác nhận có
  phải khai là "chia sẻ vị trí" hay không.
- Geocoder hệ thống: toạ độ ký ức (tên địa điểm, và tên nước cho Hộ chiếu), **chỉ khi người dùng đồng ý**.
- Firebase (Google) là bên xử lý dữ liệu cho Mori (Authentication, Firestore, Crashlytics, Cloud Messaging).

## Thực hành

- Người dùng yêu cầu xoá được: **Có** (trong app; web: `[…URL…]`).
- Dữ liệu mã hoá khi truyền: **Có**.
- Tuân thủ chính sách gia đình: […chủ sở hữu quyết định…].
