import { Check, Download, FileLock2, Trash2 } from 'lucide-react'
import { useState } from 'react'
import { ago, api, date, useData } from '../api'
import type { PageProps } from '../App'
import { Card, CardHead, Empty, Kpi, Loading, PageHead, Segmented, useUi } from '../ui/kit'

type Req = { id: string; user: string; userName: string; type: 'export' | 'delete'; at: number; due: number; status: 'pending' | 'done'; doneAt: number | null }

export default function Privacy({ go }: PageProps) {
  const [d, reload] = useData<{ requests: Req[] }>('/api/privacy')
  const [tab, setTab] = useState<'pending' | 'done' | 'all'>('pending')
  const { toast, confirm } = useUi()
  if (!d) return <Loading />
  const list = d.requests.filter((r) => tab === 'all' || r.status === tab)
  const pending = d.requests.filter((r) => r.status === 'pending')
  const soonest = pending.sort((a, b) => a.due - b.due)[0]
  const done = d.requests.filter((r) => r.doneAt)
  const avgDays = done.length ? done.reduce((s, r) => s + (r.doneAt! - r.at), 0) / done.length / 86_400_000 : 0
  const finish = async (r: Req) => {
    const ok = await confirm(r.type === 'delete'
      ? { title: `Hoàn tất xoá dữ liệu của ${r.userName}?`, text: 'Xác nhận đã xoá tài khoản, ký ức và bản sao lưu đám mây của người này. Việc xoá thật không hoàn tác được.', ok: 'Đã xoá xong', danger: true }
      : { title: `Đánh dấu đã gửi dữ liệu cho ${r.userName}?`, text: 'Xác nhận tệp dữ liệu đã được gửi tới người dùng.', ok: 'Đã gửi' })
    if (!ok) return
    await api(`/api/privacy/${r.id}`, { body: { status: 'done' } }); reload(); toast('Đã cập nhật yêu cầu')
  }
  return (
    <div className="page">
      <PageHead title="Quyền riêng tư" sub="Yêu cầu xuất hoặc xoá dữ liệu cá nhân. Hạn xử lý: 30 ngày kể từ khi nhận (theo chính sách quyền riêng tư của Mori)." />
      <div className="grid">
        <Kpi index={0} icon={<FileLock2 size={18} />} label="Đang chờ" value={pending.length} hint={soonest ? `Gần hạn nhất: ${date(soonest.due)} (${ago(soonest.due)})` : 'Không có yêu cầu chờ'} />
        <Kpi index={1} icon={<Download size={18} />} label="Yêu cầu xuất" value={d.requests.filter((r) => r.type === 'export').length} hint="Toàn bộ" />
        <Kpi index={2} icon={<Trash2 size={18} />} label="Yêu cầu xoá" value={d.requests.filter((r) => r.type === 'delete').length} hint="Toàn bộ" />
        <Kpi index={3} icon={<Check size={18} />} label="Thời gian xử lý TB" value={Math.round(avgDays * 10) / 10} format={(n) => `${n.toLocaleString('vi-VN')} ngày`} hint={`${done.length} yêu cầu đã xong`} />
      </div>
      <Card className="span-12">
        <CardHead title="Yêu cầu">
          <Segmented id="pv" value={tab} onChange={setTab} options={[{ id: 'pending', label: 'Đang chờ', n: pending.length }, { id: 'done', label: 'Đã xong', n: d.requests.length - pending.length }, { id: 'all', label: 'Tất cả', n: d.requests.length }]} />
        </CardHead>
        <div className="table-wrap">
          <table className="table">
            <thead><tr><th>Mã</th><th>Người dùng</th><th>Loại</th><th>Nhận</th><th>Hạn</th><th>Trạng thái</th><th /></tr></thead>
            <tbody>{list.map((r) => {
              const left = (r.due - Date.now()) / 86_400_000
              return (
                <tr key={r.id}>
                  <td className="num">{r.id}</td>
                  <td><button className="btn sm ghost" style={{ padding: 0 }} onClick={() => go('users', r.user)}>{r.userName}</button></td>
                  <td>{r.type === 'delete' ? <span className="badge bad"><Trash2 size={12} /> Xoá dữ liệu</span> : <span className="badge info"><Download size={12} /> Xuất dữ liệu</span>}</td>
                  <td><span className="tiny">{date(r.at)}</span></td>
                  <td>{r.status === 'pending' ? <span className={`badge ${left < 5 ? 'bad' : left < 12 ? 'warn' : 'muted'}`}>{date(r.due)} · còn {Math.max(0, Math.ceil(left))} ngày</span> : <span className="tiny">—</span>}</td>
                  <td>{r.status === 'done' ? <span className="badge ok">Xong {r.doneAt && date(r.doneAt)}</span> : <span className="badge warn">Đang chờ</span>}</td>
                  <td>{r.status === 'pending' && <button className="btn sm primary" onClick={() => finish(r)}>{r.type === 'delete' ? 'Xác nhận đã xoá' : 'Xác nhận đã gửi'}</button>}</td>
                </tr>
              )
            })}</tbody>
          </table>
        </div>
        {list.length === 0 && <Empty>Không có yêu cầu.</Empty>}
      </Card>
    </div>
  )
}
