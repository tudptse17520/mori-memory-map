# Chính sách quyền riêng tư của Mori — NHÁP (UI17 K)

> **Nháp chờ chủ sở hữu duyệt. Chưa đăng ở đâu.** Mọi câu dưới đây được viết theo đúng những gì bản 0.18.0 làm
> (cập nhật 04/12/2026: "Hành trình" ghi vị trí cả khi app ở nền khi người dùng bật; 17/11/2026: vị trí trực tiếp chạy cả khi app ở nền, "Nơi chụp với bạn bè", Hộ chiếu thế giới, Bản đồ đôi); chỗ
> `[…]` chủ sở hữu tự điền. Trước khi đăng, chủ sở hữu cần đặt văn bản này ở một địa chỉ web công khai và điền địa chỉ
> đó vào Play Console và vào hàng "Chính sách quyền riêng tư" của app.

Cập nhật: […ngày…] · Nhà phát triển: […tên…] · Liên hệ: […email hỗ trợ…]

## 1. Mori lưu gì, ở đâu

- **Ký ức của bạn nằm trên điện thoại.** Ảnh, tiêu đề, ghi chú, ngày giờ và vị trí bạn gắn được lưu trong bộ nhớ riêng
  của Mori trên máy. Mori không tải ảnh gốc lên máy chủ nào.
- Ảnh và dữ liệu ký ức không theo bản sao lưu đám mây hay khi chuyển máy của hệ thống.
- Lựa chọn giao diện Sáng/Tối/Theo thiết bị chỉ lưu trên máy. Chủ đề lễ được tự tính offline theo ngày và múi giờ
  của thiết bị, không có lựa chọn thủ công và không gửi dữ liệu tới dịch vụ bên ngoài.
- Biểu tượng Mori cũng đổi tự động theo dịp lễ. Quyền nhận sự kiện khởi động máy chỉ giúp khôi phục tác vụ
  kiểm ngày offline sau khi khởi động lại; không đọc nội dung, không truy cập mạng hoặc thu thập dữ liệu.

## Lời kể bằng giọng nói (Mori+)

Nếu bạn ghi một lời kể cho ký ức, Mori dùng micro chỉ trong lúc bạn bấm ghi (tối đa 60 giây). Tệp âm thanh được lưu trên thiết bị cùng ký ức, không được tải lên máy chủ, không gửi cho bạn bè, và bị xoá khi bạn xoá lời kể hoặc ký ức.

## 2. Khi nào dữ liệu rời máy

Danh sách bạn thân và người bị chặn chỉ chính tài khoản của bạn đọc được. Mục chặn lưu mã người dùng, thời điểm và
bản chụp tên hiển thị để bạn nhận ra người đó sau khi kết thúc quan hệ bạn bè. Thay đổi bạn thân không tự chia sẻ
ký ức. Báo cáo chỉ gửi mã người báo cáo/người được báo cáo, mã nội dung nếu chọn và lý do sau khi bạn xác nhận;
báo cáo được giữ để chủ sở hữu dịch vụ xem xét kể cả sau khi tài khoản ngừng sử dụng. Không tự thông báo đã xử lý
vi phạm. Xóa tài khoản xóa danh sách chặn/bạn thân và tin nhắn do tài khoản đó gửi, gồm quan hệ bạn bè đã kết thúc.

Bản xuất ZIP chỉ được tạo trên thiết bị, gồm ảnh và thông tin ký ức đang lưu trên máy. Chỉ khi bạn chọn nơi lưu
trong trình chọn tài liệu của hệ thống, Mori mới ghi bản xuất đến nơi đó; tệp có thể chứa vị trí và nội dung riêng tư.

| Khi nào | Dữ liệu gì | Đi đâu |
|---|---|---|
| Bạn mở bản đồ | Yêu cầu các ô bản đồ cho vùng đang xem (qua đó lộ ra khu vực bạn đang xem trên bản đồ) | Vietmap (nhà cung cấp bản đồ) |
| Bạn mở **Bản đồ đôi** (Mori+) | Yêu cầu các ô bản đồ cho vùng bao quanh những nơi của bạn và của người bạn đó (để vẽ một bức bản đồ một lần) | Vietmap |
| Bạn **đồng ý** tìm tên địa điểm | Toạ độ của ký ức có vị trí (kể cả để tìm tên nước cho trang "Thế giới" của Hộ chiếu Mori; kết quả lưu trên máy để chỉ hỏi một lần cho mỗi vùng khoảng 11 km) | Dịch vụ Geocoder của hệ thống Android, có thể gửi tới nhà cung cấp của dịch vụ đó |
| Bạn bấm **Chia sẻ** một ký ức | Ảnh bìa và tiêu đề (tên địa điểm chỉ khi bạn bật "Kèm tên địa điểm") | Ứng dụng bạn chọn trong bảng chia sẻ của hệ thống |
| Bạn tạo hoặc dùng tài khoản | Tên, email, mật khẩu (hoặc tài khoản Google) | Firebase Authentication (Google) |
| Bạn **tự bật** "Đồng bộ ký ức" | Tiêu đề, ghi chú, ngày, tên địa điểm, vị trí **làm tròn khoảng 1 km**, số ảnh. **Không có ảnh.** | Cloud Firestore (Google), chỉ tài khoản của bạn đọc được |
| Bạn **tự bật "Vị trí trực tiếp"** với một người bạn (Mori+) và người đó **cũng bật** | Vị trí hiện tại của máy (toạ độ, độ chính xác, tốc độ, hướng), **chỉ bản mới nhất**, ghi đè mỗi lần (khoảng 2 giây hoặc mỗi 3 m di chuyển); gửi **liên tục, kể cả khi bạn rời app hoặc tắt màn hình**, trong suốt thời hạn bạn chọn (1 giờ, hết hôm nay, luôn bật); luôn có thông báo "Đang chia sẻ vị trí" kèm nút Dừng | Cloud Firestore (Google); chỉ người bạn đó đọc được, và chỉ khi cả hai đang bật; tắt là xoá ngay |
| Bạn **tự bật "Hành trình"** (Bản đồ → Hành trình; mặc định tắt, có màn giải thích trước khi xin quyền) | Các điểm vị trí của máy (toạ độ, độ chính xác, giờ), ghi liên tục khi bật, **kể cả khi bạn rời app, tắt màn hình hoặc khởi động lại máy** (khi bạn cho phép vị trí "Luôn luôn"); luôn có thông báo "Mori đang ghi hành trình" kèm nút Tạm dừng 1 giờ và Tắt. Đường đi lưu trên máy theo ngày, được lọc và làm mượt trên máy; gửi bản rút gọn (đường và giờ, không ảnh) | Cloud Firestore (Google), chỉ tài khoản của bạn đọc được; nếu bạn chọn "Bạn thân"/"Bạn bè": đường 3 ngày gần nhất kèm tên hiển thị gửi cho từng người trong nhóm (đổi về "Chỉ mình tôi" là thu hồi); khi máy chủ khớp bản đồ được bật: đường (không kèm tài khoản hay tên) gửi tới dịch vụ khớp bản đồ của Vietmap, bản đã khớp lưu cho riêng bạn |
| Bạn **đăng nhập** tài khoản và mở Mori | **Ngày** bạn mở app (chỉ ngày theo lịch, ví dụ 14/11/2026; không giờ, không vị trí, không nội dung), tối đa 35 ngày gần nhất, ghi một lần mỗi ngày vào hồ sơ của bạn (từ 14/11/2026) | Cloud Firestore (Google); bạn và đội quản trị Mori đọc được, để biết số người dùng mỗi ngày và bao nhiêu người quay lại |
| Bạn **đăng nhập** và mở Mori (từ bản 0.18.0) | Tên máy, bản Android, phiên bản Mori, ngôn ngữ; **số lượng** ký ức, ảnh, video, lời kể, ghi chú, ký ức có vị trí, viên nang và dung lượng chúng chiếm trên máy (chỉ số đếm, không có nội dung); số lần mở app, số lần app lỗi hoặc treo theo ngày và phiên bản (35 ngày gần nhất) | Cloud Firestore, tài liệu riêng `signals` mà bạn bè không đọc được; bạn và đội quản trị Mori đọc được, để biết máy nào dùng Mori và app chạy ổn định không |
| Bạn **tự chọn** tỉnh thành trong Sửa hồ sơ | Tỉnh thành bạn chọn (không bắt buộc, đổi hoặc bỏ được bất cứ lúc nào) | Cùng tài liệu `signals` ở trên |
| Bạn **gửi cho Mori** trong Cài đặt → Trợ giúp | Tiêu đề, nội dung, loại yêu cầu, phiên bản app, tên hiển thị, và các trả lời qua lại | Cloud Firestore; chỉ bạn và đội quản trị Mori đọc được, để trả lời bạn |
| Bạn cài Mori (từ 0.18.0) | Mã nhận thông báo do Firebase Cloud Messaging cấp cho máy, gắn với nhóm "mọi người" và, khi bật Mori+, nhóm "Mori+"; không gắn với tài khoản | Firebase Cloud Messaging (Google), để Mori gửi thông báo đẩy; tắt được trong cài đặt thông báo của Android |
| Mori **bị lỗi** (bản phát hành, từ 0.18.0) | Báo lỗi: dấu vết lỗi, tên máy, bản Android, phiên bản Mori, mã cài đặt ngẫu nhiên | Firebase Crashlytics (Google), để sửa lỗi |
| Bạn dùng **Bạn bè** | Tên hiển thị; mã mời; quan hệ bạn bè; ký ức bạn **chọn** gửi cho **một** người bạn: tiêu đề, ghi chú, ngày, tên địa điểm, một ảnh nhỏ (dưới 90 KB, không kèm thông tin vị trí trong ảnh), vị trí chính xác **chỉ khi bạn bật** | Cloud Firestore (Google); chỉ bạn và người bạn đó đọc được |
| Bạn **tự bật "Nơi chụp với bạn bè"** (Quyền riêng tư; mặc định tắt) | Toạ độ chính xác của những ký ức bạn đã chia sẻ theo nhóm "Bạn thân"/"Bạn bè"; bạn bè thấy ký ức đó như một ghim kèm tên bạn trên bản đồ của họ. Tắt là gửi lại các ký ức đó **không** kèm toạ độ | Cloud Firestore; chỉ bạn và từng người nhận đọc được |
| Bạn đặt **ảnh đại diện** (từ 16/11/2026) | Một bản nhỏ của ảnh (192 px, dưới 40 KB); ảnh gốc ở lại trên máy | Cloud Firestore, trên hồ sơ của bạn; bạn bè đã kết bạn đọc được và thấy ngay khi bạn đổi (đội quản trị: xem đoạn dưới bảng) |
| Bạn **chọn "Bạn bè thấy ngày sinh"** | Ngày và tháng sinh (**không có năm**) | Hồ sơ của bạn; bạn bè đã kết bạn đọc được; tắt là xoá (đội quản trị: xem đoạn dưới bảng) |
| Bạn chọn người xem **"Bạn thân"** hoặc **"Bạn bè"** cho một ký ức | Như "Gửi một ký ức" ở dòng trên, gửi cho từng người trong nhóm (kể cả bạn mới kết bạn sau); đổi về "Chỉ mình tôi" là thu hồi | Cloud Firestore; chỉ bạn và từng người nhận đọc được |
| Bạn đổi **chủ đề, cảm xúc nhanh, hiệu ứng từ ngữ** của một đoạn chat | Mã chủ đề, các emoji, các từ và (nếu bạn chọn) một ảnh nhỏ của bạn cho hiệu ứng (dưới 16 KB) | Cloud Firestore; chỉ hai người trong đoạn chat đọc được |

Mori không có quảng cáo, không dùng công cụ phân tích hay theo dõi của bên thứ ba, không bán dữ liệu.

**Đội quản trị Mori** (chỉ những tài khoản chủ sở hữu dịch vụ chỉ định) xem được trên trang quản trị: tên hiển thị,
ngày tạo hồ sơ, các ngày mở app nói trên, lựa chọn hiện nhãn Mori+, thiết bị, số lượng ký ức, độ ổn định, tỉnh thành bạn đã chọn, các yêu cầu bạn gửi Mori, và các báo cáo vi phạm (để xử lý). **Ảnh đại diện bản nhỏ và ngày sinh** bạn chia sẻ cho bạn bè nằm trong cùng hồ sơ đó, nên về kỹ thuật đội quản trị có thể đọc chúng từ cơ sở dữ liệu; trang quản trị **không hiển thị và không dùng** chúng. Đội quản trị
**không** xem được ký ức, ảnh, vị trí, tin nhắn, danh sách bạn bè hay những gì bạn chia sẻ cho bạn bè; luật bảo mật
của cơ sở dữ liệu chặn những truy cập đó.

## 3. Quyền của ứng dụng

Camera (chụp ký ức), micrô (tiếng của video khi bạn giữ nút chụp để quay; chỉ thu trong lúc giữ nút, video chỉ nằm
trên máy, không tải lên đám mây và không gửi cho bạn bè), ảnh (chọn ảnh để nhập), vị trí khi đang dùng app (gắn nơi
chốn; với "Vị trí trực tiếp" cũng dùng khi đang chia sẻ, qua một dịch vụ tiền cảnh loại vị trí, luôn có thông báo, chạy
tiếp khi bạn rời app cho tới khi hết thời hạn bạn chọn hoặc bạn bấm Dừng), vị trí "Luôn luôn" (`ACCESS_BACKGROUND_LOCATION`;
chỉ cho "Hành trình", chỉ xin sau màn giải thích khi bạn tự bật; để Mori ghi tiếp sau khi khởi động lại máy; không cho
phép thì Mori chỉ ghi khi bạn đã mở app), thông báo (lời nhắc bạn tự bật; thông báo đang chia sẻ vị trí), Internet. Mỗi quyền chỉ được hỏi khi cần và đổi được trong cài đặt của máy.

## 4. Bạn kiểm soát

- Tắt đồng bộ bất cứ lúc nào (Cài đặt → Đồng bộ ký ức). Bản đã lên đám mây còn tới khi bạn xoá tài khoản.
- Tắt tìm tên địa điểm (Cài đặt → Tên địa điểm).
- Thu hồi một ký ức đã chia sẻ cho bạn bè; gỡ kết bạn (cả hai mất quyền xem ngay).
- Tắt "Vị trí trực tiếp" với từng người (Bản đồ → nút Vị trí trực tiếp, hoặc Bạn bè → người đó → Tắt), hoặc "Dừng"
  trên thông báo để tắt với mọi người;
  vị trí của bạn bị xoá ngay. Chặn hay gỡ kết bạn cũng chấm dứt việc xem vị trí.
- Tắt "Nơi chụp với bạn bè" (Quyền riêng tư): các ký ức đã chia sẻ được gửi lại không kèm toạ độ.
- Tắt hoặc tạm dừng "Hành trình" (Bản đồ → Hành trình, hoặc nút trên thông báo); chọn ai xem đường đi; "Xoá lịch sử hành trình" xoá mọi ngày đã ghi trên máy và trên đám mây (cả bản đã khớp và bản đã chia sẻ cho bạn bè). Xoá tài khoản cũng xoá chúng.
- Xoá một ký ức (trên máy, và bản trên đám mây nếu bạn bật đồng bộ; các lần chia sẻ ký ức đó cho bạn bè được thu hồi).
- **Xoá tài khoản** trong app: xem `account-deletion.md`. Ký ức trên máy được giữ lại.

## 5. Lưu giữ

Dữ liệu đám mây được giữ tới khi bạn xoá nó hoặc xoá tài khoản. Mã mời hết hạn sau 7 ngày. […thời gian Google giữ bản sao
lưu nội bộ, theo điều khoản Firebase, chủ sở hữu điền…]

## 6. Trẻ em

[…chủ sở hữu quyết định độ tuổi mục tiêu…]

## 7. Thay đổi

Khi chính sách thay đổi, ngày cập nhật ở đầu trang đổi theo. […cách thông báo…]
