import { Activity, AlertTriangle, Rocket, Smartphone } from 'lucide-react'
import { dec, num, pct } from '../../api'
import type { PageProps } from '../../App'
import { health, shares } from '../../backend/liveDerive'
import { useLiveState } from '../../backend/liveStore'
import { Card, CardHead, Empty, Kpi, Loading, PageHead } from '../../ui/kit'
import { Coverage, ShareCard } from './common'
import { VERSIONS } from './LiveControl'

export const HEALTH_DEF = {
  crashFree: 'Phiên không lỗi = số lần mở Mori không kết thúc bằng lỗi ÷ tổng số lần mở. Một lần mở tính lại sau 30 phút ở nền. Lỗi đọc từ bản ghi Android về lần app tắt gần nhất.',
  anr: 'ANR: app bị treo, Android hỏi người dùng có đóng không. Tỉ lệ = số lần treo ÷ số lần mở. Google Play cảnh báo khi vượt 0,47%.',
}

const appFeatures = [
  ['Bản đồ và ký ức', 'Ghim ảnh của mình và bạn bè, địa chỉ chính xác tới số nhà khi có dữ liệu, chọn ai được xem, tìm kiếm, lọc, dòng thời gian, lịch, nhập ảnh và chuỗi ảnh.'],
  ['Camera', 'Chụp ảnh và quay video, chỉnh zoom, bộ lọc và độ đậm, hẹn giờ, lưới căn khung và Photobooth. Phim màu và khung 4 ảnh có trong Mori thường.'],
  ['Bạn bè và trò chuyện', 'Mori Tap (chạm NFC), mời bằng QR, liên kết hoặc mã, chat nhóm (ảnh, bình chọn, biệt danh, chủ đề, đã xem), tin chưa đọc, popup trong app, nhắn ảnh và thoại, zoom ảnh, vuốt để trả lời, thu hồi, xóa, đổi chủ đề và chuỗi trò chuyện.'],
  ['Tài khoản và cài đặt', 'Phim giới thiệu, hướng dẫn sau đăng nhập, giao diện sáng/tối/theo máy, quản lý quyền, dữ liệu và quyền riêng tư.'],
  ['Mori+', 'Trang trí camera, bản đồ nghệ thuật, Thế giới ký ức 3D, hành trình, hộ chiếu, chòm sao, hộp thời gian, đom đóm, vị trí, lời nhắn địa điểm, dấu chân, bản đồ đôi, lửa và giao diện.'],
] as const

export default function LiveReleases({ go }: PageProps) {
  const live = useLiveState()
  if (!live.ready) return <Loading />
  const sig = Object.values(live.signals)
  const h = health(sig)
  const withDevice = sig.filter((s) => s.device)
  const latest = Math.max(0, ...withDevice.map((s) => s.device!.appCode))
  const onLatest = withDevice.filter((s) => s.device!.appCode === latest).length
  const min = live.control.minVersionCode
  return (
    <div className="page">
      <PageHead title="Phát hành" sub="Các bản Mori người dùng đang chạy và độ ổn định của từng bản">
        <button className="btn glass-btn" onClick={() => go('features')}><Rocket size={15} /> Buộc cập nhật</button>
      </PageHead>
      <Card className="span-12">
        <CardHead title="Mori 0.19.67" sub="Bản dựng 86 · Ảnh ký ức chuyển động cùng sợi chỉ, nhẹ máy" />
        <p>Ảnh ký ức trên bản đồ gắn với sợi chỉ: chỗ sợi chỉ chạm mỗi ký ức có một hạt cườm viền màu sợi chỉ ở đó, sau ảnh có quầng sáng cùng màu (hổ phách ở ký ức cũ, hồng ở giữa, tím ở ký ức mới nhất). Khi sợi chỉ tự vẽ, hạt cườm và quầng sáng của từng ảnh bừng lên đúng lúc sợi chỉ tới. Khi vệt sáng chạy qua, quầng sáng của từng ảnh bừng lên rồi dịu lại và một vòng sóng màu tỏa ra quanh ảnh, lần lượt theo thời gian.</p>
        <p>Sợi chỉ, hạt cườm, quầng và vòng sóng không dùng hiệu ứng mờ dần mặc định (300 ms) của bản đồ: trước đây mỗi lần vệt sáng chạy, bản đồ vẽ liên tục 120 khung/giây. Bản đồ còn lại giữ nguyên cách mờ dần (0.19.65–0.19.66 tắt cho cả bản đồ thì bản đồ vẽ khoảng 30 khung/giây cả khi đứng yên).</p>
        <p><b>Mori 0.19.66</b> · Bản thử: bỏ phần ảnh nảy, quầng rõ hơn.</p>
        <p><b>Mori 0.19.65</b> · Bản thử: ảnh nảy theo vệt sáng làm bản đồ vẽ liên tục, đã bỏ ở 0.19.66.</p>
        <p><b>Mori 0.19.64</b> · Vòng sóng ở ký ức mới nhất bỏ hiệu ứng mờ dần.</p>
        <p><b>Mori 0.19.63</b> · Sợi chỉ cực quang nối ký ức, nút bản đồ không còn giật.</p>
        <p>Đường nối các ký ức thành "sợi chỉ cực quang": quầng sáng, viền trắng và lõi hổ phách → hồng → tím tự vẽ từ ký ức cũ tới mới; một vệt sáng chạy dọc sợi chỉ theo chiều thời gian và mở một vòng sóng ở ký ức mới nhất. Kéo hay phóng to bản đồ thì vệt sáng chạy liên tục; đứng yên thì cứ 7 giây chạy một lần, giữa các lần không vẽ gì; ẩn màn hình hoặc tắt hiệu ứng hệ thống thì đứng yên hẳn.</p>
        <p>Bản đồ: nút gom và nút định vị đứng yên phía trên thanh điều hướng, chạm bản đồ để hiện thanh điều hướng không còn kéo theo các nút kính (hết giật).</p>
        <p><b>Mori 0.19.62</b> · Hành trình không cộng mét khi đứng yên, popup mượt hơn.</p>
        <p>Hành trình: đứng yên (kể cả trong nhà, GPS chập chờn) không còn cộng thêm mét; một điểm lệch chỉ tính là đi khi điểm kế tiếp xác nhận cùng hướng, chỗ đứng yên lấy trung bình theo độ chính xác. Các ngày đã ghi được tính lại.</p>
        <p>Bản đồ: bảng gom bung ra mượt (mờ dần và trượt nhẹ, không dựng lại khi mở); chấm báo nhỏ nằm trên viền nút ở góc trên phải. Dòng thời gian: trục không còn vẽ lên tiêu đề và nút phía trên danh sách; dải màu chạy theo phần đã xem.</p>
        <p><b>Mori 0.19.61</b> · Bản đồ gọn hơn, trục Dòng thời gian mới.</p>
        <p>Bản đồ: năm · số ký ức, chuỗi ảnh và Hành trình gom vào một nút tròn ở góc dưới trái; chạm để bung bảng nhỏ phía trên, chạm ra ngoài hoặc Quay lại để đóng; chấm xanh khi đang ghi hành trình, chấm cam khi chuỗi sắp mất.</p>
        <p>Dòng thời gian: bỏ dải LED, thay bằng trục mảnh có phần đã xem tô dải màu và đầu sáng ở vạch đọc; khi vuốt, đầu sáng rực hơn và kéo vệt đuôi theo hướng vuốt, dừng thì dịu lại; đứng yên không chạy hiệu ứng.</p>
        <p>Chính sách quyền riêng tư trong app ghi rõ Hành trình: ghi vị trí cả khi ở nền khi người dùng bật, quyền vị trí "Luôn luôn", đường gửi lên tài khoản, cho bạn bè đã chọn và tới Vietmap để khớp bản đồ; cách tạm dừng, tắt và xoá. Luật Firestore cho Hành trình đã đăng.</p>
        <p><b>Mori 0.19.60</b> · Hành trình vừa màn hình.</p>
        <p>Bảng Hành trình sửa bố cục: nút chọn "Chỉ mình tôi / Bạn thân / Bạn bè" luôn một dòng và tự thu nhỏ chữ khi thiếu chỗ (trước đây bị cắt); công tắc không còn bị cắt mép phải; tiêu đề gọn hơn, mô tả ngắn hai dòng; bảng cuộn được khi màn hình thấp hoặc chữ lớn.</p>
        <p><b>Mori 0.19.59</b> · Hành trình: vẽ đúng con đường đã đi.</p>
        <p>Hành trình (Bản đồ → nút "Hành trình"): tự ghi vị trí mọi lúc khi bật (thông báo thường trực, tạm dừng 1 giờ, tắt), lọc nhiễu GPS, làm mượt và rút gọn trên máy; đường hôm nay nổi bật (viền sáng, dải màu, vẽ dần một lần, chấm vị trí cuối), 6 ngày trước nhạt hơn; đường nối giữa các ký ức đi theo đường thật đã ghi thay cho đường cong.</p>
        <p>Lưu trên máy, đồng bộ vào tài khoản (users/&#123;uid&#125;/journeys), chia sẻ 3 ngày gần nhất cho Bạn bè hoặc Bạn thân (journeyShares), đường bạn bè hiện màu riêng. Khớp đường Vietmap qua Cloud Function (cần bật thanh toán Firebase và khóa dịch vụ Vietmap). Công bố quyền vị trí nền trước khi xin; Quyền riêng tư ghi rõ.</p>
        <p><b>Mori 0.19.58</b> · Vừa màn hình hẹp.</p>
        <p>Màn hình hẹp (màn ngoài máy gập, điện thoại nhỏ): tiêu đề Đoạn chat luôn một dòng và tự thu nhỏ khi thiếu chỗ; thanh đầu chat 1–1 dưới 380 dp bỏ nút tìm kiếm (vẫn có trong menu "…") và thu ảnh đại diện để tên bạn bè không bị che thành "…".</p>
        <p><b>Mori 0.19.57</b> · Photobooth mở rộng, Nhãn dán trong chat.</p>
        <p>Photobooth: tờ ảnh có chân trang "mori ✦" kèm ngày giờ như ảnh chụp ở tiệm; bố cục mới Dải 4 ảnh, Dải 2 ảnh, Khung 6 ảnh; 10 bộ lọc mới (Cổ điển, Nắng vàng, Phim Fuji, Lomo, Phai màu, Sáng trong, Y2K, Điện ảnh, Đào, Đại dương); 10 nền mới (Caro hồng, Caro chanh, Anh đào, Thư tình, Chrome Y2K, Ánh holo, Kẹo cao su, Bạc hà, Nửa đêm, Giấy kraft) với hoạ tiết caro và trái tim.</p>
        <p>Chat 1–1 và nhóm: Nhãn dán theo chủ đề (yêu thương, vui nhộn, tâm trạng, chào hỏi, ăn uống, thú cưng, combo) gửi hiển thị lớn như sticker.</p>
        <p><b>Mori 0.19.56</b> · Dung lượng, Đồng bộ ký ức và hiệu ứng Bản đồ.</p>
        <p>Dung lượng: biểu đồ vòng theo loại (ảnh, video, dữ liệu, bộ nhớ tạm), thanh bộ nhớ điện thoại (ứng dụng khác, Mori, còn trống), thanh tỉ lệ từng loại, dọn bộ nhớ tạm với số đếm lùi và bọt bay lên rồi báo đã giải phóng, mẹo tiết kiệm.</p>
        <p>Đồng bộ ký ức: thẻ trạng thái điện thoại ↔ đám mây (hạt dữ liệu chạy khi đang đồng bộ, dấu xanh và giờ chính xác khi xong, huy hiệu vàng và thời gian thử lại khi chờ), công tắc có hiệu ứng. Bản đồ: ghim rơi xuống nảy nhẹ khi mở, vòng sóng khi định vị.</p>
        <p><b>Mori 0.19.55</b> · Mori Tap mới, dải LED Dòng thời gian, Ký ức đã lưu mới.</p>
        <p>Mori Tap: mở ra hỏi bật NFC (bảng NFC của hệ thống) và Bluetooth (quyền thiết bị lân cận rồi hộp thoại bật Bluetooth); popup kết bạn toàn màn hình với hai thẻ hồ sơ bay vào, tia năng lượng, trạng thái từng bên và pháo giấy khi thành công.</p>
        <p>Dòng thời gian có dải LED chạy dọc đường thời gian, đổi màu theo khi cuộn và sáng lên khi đang cuộn. Ký ức đã lưu: bìa ghép ảnh, sắp xếp Mới nhất/Cũ nhất, lưới hai cột so le. Cài đặt: công tắc Tên địa điểm có hiệu ứng. Chat: huy hiệu chuỗi gọn chỉ ngọn lửa và số.</p>
        <p><b>Mori 0.19.54</b> · Lịch ký ức mới.</p>
        <p>Lịch ký ức: bìa tím ở trên trình chiếu các ký ức trong tháng (chuyển mờ, phóng chậm, chấm vị trí, chạm để mở); ô ngày có ảnh phủ kín với số ngày trắng, hôm nay là vòng tròn đặc, ngày chọn viền gradient; thẻ ký ức dưới lịch theo kiểu tạp chí như Dòng thời gian.</p>
        <p><b>Mori 0.19.53</b> · Nền mở app mới.</p>
        <p>Nền khi mở app (màn chào và các trang giới thiệu) đổi thành "cực quang" sáng hơn: nền bình minh với năm quầng màu đào, hồng, oải hương, xanh trời, bạc hà trôi và thở chậm cùng vài đốm sáng lấp lánh, chạy khoảng 14 giây rồi dừng êm; màu nền khởi động của hệ thống đổi theo.</p>
        <p><b>Mori 0.19.52</b> · Chỉnh sửa hồ sơ mới.</p>
        <p>Chỉnh sửa hồ sơ làm mới: ảnh bìa chuyển màu, ảnh đại diện lớn viền gradient với nút máy ảnh, tên hiện ngay khi gõ, email dạng viên; thẻ Tên hiển thị có bộ đếm ký tự; thẻ Thông tin thêm (Sinh nhật, Quê quán) với ô biểu tượng màu; nút Lưu luôn ở cuối; ảnh nảy vào, các phần hiện lên lần lượt.</p>
        <p><b>Mori 0.19.51</b> · Thẻ ảnh Dòng thời gian mới.</p>
        <p>Thẻ ảnh Dòng thời gian kiểu tạp chí: ảnh tràn thẻ bo 24, bóng đổ mềm, viền sáng mảnh; ký ức đầu mỗi ngày có thẻ lớn hơn; tiêu đề đậm trên ảnh, giờ và nơi chụp trong các viên mờ; nhấn thu nhẹ.</p>
        <p><b>Mori 0.19.50</b> · Chat 1–1 đầy đủ như messenger, Đoạn chat làm mới.</p>
        <p>Chat 1–1: "Đã xem" bằng ảnh nhỏ dưới tin bạn bè đã đọc, "Đang nhập…" với ba chấm nhảy, sửa tin nhắn trong 15 phút ("Đã chỉnh sửa"), chuyển tiếp tới bạn bè hoặc nhóm, sao chép, tìm tin nhắn (lên/xuống giữa kết quả), xem ảnh đã gửi, biệt danh cho cả hai người, "Đang hoạt động" với chấm xanh (tắt được trong Tùy chọn đoạn chat).</p>
        <p>Đoạn chat làm mới: tiêu đề lớn với số đoạn chat chưa đọc, nút tròn có huy hiệu (lời mời, nhóm mới, mời bạn), ô tìm kiếm gọn, bộ lọc Tất cả / Chưa đọc (kèm số) / Nhóm / Lưu trữ đổi màu mượt, ảnh bạn có tin chưa đọc được viền gradient, dòng chat hiện lên lần lượt một lần, số chưa đọc nảy nhẹ.</p>
        <p><b>Mori 0.19.49</b> · Mori Tap không cần NFC: Bluetooth và cú chạm.</p>
        <p>Mori Tap không cần NFC: khi màn Mori Tap mở ở hai máy, Mori dùng thêm Bluetooth (hai máy gần như chạm nhau) và cảm biến chuyển động (hai máy chạm cùng lúc) để tự tìm nhau; trang cá nhân hai bên tự hiện để kết bạn. Bluetooth cần quyền "Thiết bị lân cận", không dùng để xác định vị trí; cú chạm không đọc vị trí.</p>
        <p><b>Mori 0.19.48</b> · Mở liên kết trong chat, Mori Tap chạm là kết nối, Dòng thời gian mới.</p>
        <p>Liên kết bạn bè gửi trong chat (1–1 và nhóm) được gạch chân; chạm là mở đúng ứng dụng của liên kết (YouTube, Facebook, Shopee…) hoặc trình duyệt.</p>
        <p>Mori Tap: mở Mori Tap ở cả hai máy rồi chạm đầu hai điện thoại vào nhau, không cần chọn Chia sẻ hay Kết nối; trang cá nhân hai bên tự hiện để kết bạn.</p>
        <p>Dòng thời gian mới: đường thời gian có ô ngày, ảnh ký ức lớn với tiêu đề trên ảnh, tiêu đề tháng có số ký ức, thẻ hiện mượt khi cuộn tới.</p>
        <p>Đoạn chat: lọc Chưa đọc, nhấn giữ một người có Xem trang cá nhân, Hủy kết bạn, Báo cáo; tin nhắn liên tiếp gom thành cụm như messenger. Ảnh, bình chọn, chủ đề, biệt danh và "Đã xem" trong nhóm đã bật trên máy chủ.</p>
        <p><b>Mori 0.19.47</b> · Chat nhóm làm mới hoàn toàn; sửa địa chỉ khi tạo ký ức, Mori Tap, vị trí chính xác.</p>
        <p>Tab Bạn bè thành "Đoạn chat" kiểu messenger: hàng ảnh đại diện với nút Nhóm mới, nhóm nằm ngay trong danh sách cùng chat 1–1 (lọc "Nhóm"), lời mời vào nhóm ở đầu danh sách; tạo nhóm xong mở ngay đoạn chat.</p>
        <p>Chat nhóm làm mới hoàn toàn: danh sách nhóm có ảnh nhóm, tin mới nhất, chưa đọc và ghim lên đầu; tạo nhóm chọn bạn bằng chip, tên nhóm không bắt buộc. Đoạn chat có tên và ảnh người gửi, trả lời, thả cảm xúc (xem ai đã thả), nhấn đúp thả tim, ảnh, bình chọn, nhắc tên @, tìm tin nhắn, ghim, chuyển tiếp, sao chép, sửa, thu hồi hoặc gỡ ở phía mình, "Đã xem" và nút xuống tin mới.</p>
        <p>Trang thông tin nhóm: đổi tên, ảnh nhóm, chủ đề, cảm xúc nhanh, biệt danh, thành viên và quản trị viên, ảnh đã gửi, quyền của thành viên, rời nhóm (trưởng nhóm chọn người kế nhiệm). Ảnh, bình chọn, chủ đề, biệt danh và "Đã xem" cần luật máy chủ mới; trước khi luật được đăng, app báo đang chờ máy chủ cập nhật.</p>
        <p>Sửa lỗi "Chưa tìm được địa chỉ": khi Tên địa điểm đang tắt, dòng địa chỉ ở Tạo ký ức và Chi tiết ký ức ghi rõ "Tên địa điểm đang tắt · Chạm để bật" và mở lại câu hỏi đồng ý. Mori cũng đợi vị trí ổn định rồi mới tra, và tra lại bằng cách khác khi dịch vụ địa chỉ trả về rỗng. Địa chỉ hiện thẳng, không còn chữ "Gần".</p>
        <p>Vị trí khi tạo ký ức chính xác hơn: Mori lấy định vị có độ chính xác cao (GPS) vài giây sau khi chụp và chọn địa chỉ gần điểm chụp nhất, nên số nhà, tên đường và phường đúng hơn.</p>
        <p>Chat nhóm đã bật trên máy chủ: tạo nhóm từ hai người, thêm hoặc mời bạn, quyền trưởng/phó nhóm, rời nhóm. Xóa tài khoản dọn sạch dữ liệu nhóm; trưởng nhóm bị xóa thì phó nhóm nhận quyền.</p>
        <p>Mori Tap: chạm hai điện thoại (NFC) để kết bạn, tự dò khi mở, popup xác nhận ở cả hai máy; vẫn có QR, mã và liên kết mời.</p>
        <p>Màn Tạo ký ức mới: ảnh bìa và thời gian ở trên, các thẻ tên, ghi chú, nơi chụp và quyền xem; nút Gửi cho bạn bè hoặc Lưu riêng tư.</p>
        <p>Admin có thêm công tắc Chat nhóm và Mori Tap: tắt thì trong app hiện "Tính năng này đang tạm dừng".</p>
        <p><b>Mori 0.19.35</b> · Lịch ký ức, hướng dẫn tài khoản và bộ biểu tượng mới.</p>
        <p>Vuốt dọc để xem ảnh bạn bè. Ký ức có thể đăng kèm hoặc không kèm vị trí, tùy người đăng. Ảnh cho Bạn thân có dấu xanh và chủ ảnh có thể mở danh sách người đã xem.</p>
        <p>Đổi bảng tỷ lệ, làm mới biểu tượng Camera và mở đoạn chat bằng ảnh đại diện đã tải từ danh sách.</p>
        <p>Năm của tôi có trang tổng kết và trình xem mới. Bản đồ và Dòng thời gian dùng chung bảng lọc, có số ký ức phù hợp trước khi áp dụng.</p>
        <p>Chạm trích dẫn để đến tin nhắn gốc, vuốt ký ức để trả lời, nhắn từ thẻ trên Bản đồ và tạm dừng rồi nghe tiếp tin thoại.</p>
        <p>Nhấn giữ một đoạn chat để ghim, lưu trữ, tắt thông báo, đánh dấu đọc, hạn chế, chặn hoặc xóa lịch sử khỏi thiết bị.</p>
        <p>Thông báo Android cho tin nhắn, ảnh và ký ức được chia sẻ, cảm xúc và hoạt động kết bạn khi Mori ở nền. Cài đặt vẫn phân nhóm thông báo và lời nhắc.</p>
        <p><b>Mori 0.19.16</b> · Lịch bảo trì và quyền riêng tư tài khoản.</p>
        <p>Chọn ngày, giờ bắt đầu và kết thúc trên Admin web và đồng hồ. Mori tách ký ức trên máy theo tài khoản và chỉ tự mở hướng dẫn cho tài khoản mới.</p>
        <p>Mori+ có hướng dẫn riêng sau khi nâng cấp. Người dùng có thể mở lại hướng dẫn từ trang Mori+.</p>
        <p>Chọn tài khoản Google khi đăng nhập. Mori kiểm tra email khi đăng ký và áp dụng giao diện Mori+ theo từng tài khoản.</p>
        <details>
          <summary>Tính năng có trong Mori</summary>
          <dl className="release-inventory">
            {appFeatures.map(([name, description]) => <div key={name}><dt>{name}</dt><dd>{description}</dd></div>)}
          </dl>
        </details>
      </Card>
      <div className="grid">
        <Kpi index={0} icon={<Smartphone size={18} />} label="Bản mới nhất" value={latest} format={() => withDevice.find((s) => s.device!.appCode === latest)?.device!.appVersion ?? '—'} hint={withDevice.length ? `${pct(onLatest / withDevice.length)} người đang dùng` : 'chưa có'} />
        <Kpi index={1} icon={<Activity size={18} />} label="Phiên không lỗi" def={HEALTH_DEF.crashFree} value={h.total.crashFree == null ? null : Math.round(h.total.crashFree * 10000) / 100} format={(n) => dec(n, 2) + '%'} hint={`${num(h.total.sessions)} lần mở, ${h.total.crashes} lỗi · 30 ngày`} />
        <Kpi index={2} icon={<AlertTriangle size={18} />} label="ANR" def={HEALTH_DEF.anr} value={h.total.anrRate == null ? null : Math.round(h.total.anrRate * 10000) / 100} format={(n) => dec(n, 2) + '%'} invert hint={`${h.total.anrs} lần treo · 30 ngày`} />
        <Kpi index={3} icon={<Rocket size={18} />} label="Buộc cập nhật" value={min} format={() => (min ? VERSIONS.find((v) => v.code === min)?.label ?? `mã ${min}` : 'Không')} hint={min ? 'bản thấp hơn phải cập nhật' : 'mọi bản đều dùng được'} />
      </div>
      <div className="grid">
        <Card className="span-8">
          <CardHead title="Từng bản" sub="30 ngày" />
          {h.versions.length ? (
            <div className="table-wrap"><table className="table">
              <thead><tr><th>Bản</th><th className="r">Người dùng</th><th className="r">Lần mở</th><th className="r">Không lỗi</th><th className="r">ANR</th></tr></thead>
              <tbody>{h.versions.map((v) => (
                <tr key={v.code}><td><b>{v.name}</b> <span className="tiny">mã {v.code}</span>{min > v.code && <span className="badge warn" style={{ marginLeft: 6 }}>Phải cập nhật</span>}</td>
                  <td className="r num">{v.people}</td><td className="r num">{num(v.sessions)}</td>
                  <td className="r num">{v.crashFree == null ? '—' : dec(v.crashFree * 100, 2) + '%'}</td>
                  <td className="r num">{v.sessions ? dec((v.anrs / v.sessions) * 100, 2) + '%' : '—'}</td></tr>
              ))}</tbody>
            </table></div>
          ) : <Empty>Chưa có số liệu ổn định. Cần app 0.18 trở lên.</Empty>}
          <Coverage n={sig.filter((s) => Object.keys(s.health).length).length} total={live.users.length} />
        </Card>
        <ShareCard title="Đang dùng bản" rows={shares(withDevice.map((s) => s.device!.appVersion || `mã ${s.device!.appCode}`))} base={withDevice.length} total={live.users.length} className="span-4" index={1} />
      </div>
    </div>
  )
}
