import { Download, Search } from 'lucide-react'
import { useEffect, useState } from 'react'
import { ago, dateTime, download, num, useData } from '../api'
import type { PageProps } from '../App'
import type { Audit as Entry } from '../types'
import { Avatar, Card, Empty, Loading, PageHead, useUi } from '../ui/kit'

const AREAS: Record<string, string> = { moderation: 'Kiểm duyệt', features: 'Tính năng', announcements: 'Thông báo', users: 'Người dùng', support: 'Hỗ trợ', privacy: 'Quyền riêng tư',
  billing: 'Doanh thu', releases: 'Phát hành', team: 'Đội ngũ', settings: 'Cài đặt', tasks: 'Việc', integrations: 'Tích hợp', auth: 'Đăng nhập' }

export default function Audit({ go }: PageProps) {
  const [q, setQ] = useState('')
  const [query, setQuery] = useState('')
  const [area, setArea] = useState('all')
  const [who, setWho] = useState('all')
  const [shown, setShown] = useState(50)
  const { toast } = useUi()
  useEffect(() => { const id = setTimeout(() => setQuery(q), 220); return () => clearTimeout(id) }, [q])
  const [d] = useData<{ total: number; audit: Entry[]; areas: string[]; people: string[] }>(`/api/audit?q=${encodeURIComponent(query)}&area=${area}&who=${encodeURIComponent(who)}`)
  return (
    <div className="page">
      <PageHead title="Nhật ký" sub="Mọi thay đổi trên trang quản trị, ai làm, lúc nào, từ đâu. Không sửa hoặc xoá được.">
        <button className="btn glass-btn" onClick={() => download('/api/export/audit.csv', 'mori-nhat-ky.csv').then(() => toast('Đã tải nhật ký (CSV)'))}><Download size={16} /> Xuất CSV</button>
      </PageHead>
      <Card className="span-12">
        <div className="row" style={{ flexWrap: 'wrap', marginBottom: 12 }}>
          <label className="search" style={{ height: 40, maxWidth: 320 }}><Search size={16} /><input aria-label="Tìm trong nhật ký" value={q} onChange={(e) => setQ(e.target.value)} placeholder="Việc, đối tượng, người…" style={{ border: 0, outline: 'none', background: 'transparent', flex: 1, minWidth: 0 }} /></label>
          <select className="field" style={{ width: 180, height: 40 }} value={area} onChange={(e) => setArea(e.target.value)} aria-label="Khu vực"><option value="all">Mọi khu vực</option>{d?.areas.map((a) => <option key={a} value={a}>{AREAS[a] ?? a}</option>)}</select>
          <select className="field" style={{ width: 180, height: 40 }} value={who} onChange={(e) => setWho(e.target.value)} aria-label="Người làm"><option value="all">Mọi người</option>{d?.people.map((p) => <option key={p}>{p}</option>)}</select>
          {d && <span className="tiny" style={{ marginLeft: 'auto' }}>{num(d.total)} mục</span>}
        </div>
        {!d ? <Loading /> : (
          <>
            <div className="table-wrap"><table className="table cards">
              <thead><tr><th>Thời điểm</th><th>Người làm</th><th>Việc</th><th>Khu vực</th><th>Đối tượng</th><th className="hide-sm">IP</th></tr></thead>
              <tbody>{d.audit.slice(0, shown).map((a, i) => (
                <tr key={i}>
                  <td className="c-time"><span className="num" style={{ fontSize: 12.5 }}>{dateTime(a.at)}</span><div className="tiny">{ago(a.at)}</div></td>
                  <td className="c-who"><div className="row"><Avatar name={a.who} size="sm" />{a.who}</div></td>
                  <td className="c-what">{a.what}</td><td className="c-area"><span className="badge muted">{AREAS[a.area] ?? a.area}</span></td>
                  <td className="c-target">{/^u\d+$/.test(a.target) ? <button className="btn sm ghost" style={{ padding: 0 }} onClick={() => go('users', a.target)}>{a.target}</button> : <span className="tiny">{a.target}</span>}</td>
                  <td className="hide-sm"><span className="tiny num">{a.ip}</span></td>
                </tr>
              ))}</tbody>
            </table></div>
            {d.audit.length === 0 && <Empty>Không có mục nào khớp.</Empty>}
            {d.audit.length > shown && <button className="btn glass-btn" style={{ width: '100%', marginTop: 12 }} onClick={() => setShown(shown + 50)}>Xem thêm ({d.audit.length - shown})</button>}
          </>
        )}
      </Card>
    </div>
  )
}
