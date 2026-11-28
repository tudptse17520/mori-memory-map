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
  ['Bản đồ và ký ức', 'Ghim ảnh của mình và bạn bè, chọn ai được xem, tìm kiếm, lọc, dòng thời gian, lịch, nhập ảnh và chuỗi ảnh.'],
  ['Camera', 'Chụp ảnh và quay video, chỉnh zoom, bộ lọc và độ đậm, hẹn giờ, lưới căn khung và Photobooth. Phim màu và khung 4 ảnh có trong Mori thường.'],
  ['Bạn bè và trò chuyện', 'Mời bằng QR, liên kết hoặc mã, tin chưa đọc, popup trong app, nhắn ảnh và thoại, zoom ảnh, vuốt để trả lời, thu hồi, xóa, đổi chủ đề và chuỗi trò chuyện.'],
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
        <CardHead title="Mori 0.19.27" sub="Bản dựng 46 · Xem lại năm, bộ lọc và trò chuyện" />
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
