import { Download } from 'lucide-react'
import { ago, dateTime, saveCsv } from '../../api'
import type { PageProps } from '../../App'
import { useLiveState } from '../../backend/liveStore'
import { Avatar, Card, Empty, Loading, PageHead, useUi } from '../../ui/kit'
import { useLive } from './LiveOverview'

const AREAS: Record<string, string> = { control: 'Điều khiển app', moderation: 'Kiểm duyệt' }

export default function LiveAudit(_: PageProps) {
  const live = useLiveState()
  const [d] = useLive()
  const { toast } = useUi()
  if (!live.ready) return <Loading />
  const log = live.log
  const name = (uid: string) => d?.users.find((u) => u.uid === uid)?.name ?? 'Quản trị viên ' + uid.slice(0, 6)
  return (
    <div className="page">
      <PageHead title="Nhật ký" sub="Mọi thay đổi quản trị viên làm với dữ liệu thật. Không sửa hay xoá được.">
        <button className="btn glass-btn" onClick={() => { saveCsv('mori-nhat-ky-that.csv', [['Thời điểm', 'Người làm', 'Việc', 'Khu vực', 'Đối tượng'], ...log.map((e) => [e.at ? new Date(e.at).toISOString() : '', name(e.by), e.what, AREAS[e.area] ?? e.area, e.target])]); toast('Đã tải CSV') }}><Download size={15} /> Xuất CSV</button>
      </PageHead>
      <Card className="span-12">
        <div className="table-wrap"><table className="table cards">
          <thead><tr><th>Thời điểm</th><th>Người làm</th><th>Việc</th><th>Khu vực</th><th>Đối tượng</th></tr></thead>
          <tbody>{log.map((e) => (
            <tr key={e.id}>
              <td className="c-time"><span className="num" style={{ fontSize: 12.5 }}>{e.at ? dateTime(e.at) : '—'}</span><div className="tiny">{ago(e.at)}</div></td>
              <td className="c-who"><div className="row"><Avatar name={name(e.by)} size="sm" />{name(e.by)}</div></td>
              <td className="c-what">{e.what}</td><td className="c-area"><span className="badge muted">{AREAS[e.area] ?? e.area}</span></td><td className="c-target"><span className="tiny">{e.target}</span></td>
            </tr>
          ))}</tbody>
        </table></div>
        {!log.length && <Empty>Chưa có thay đổi nào.</Empty>}
      </Card>
    </div>
  )
}
