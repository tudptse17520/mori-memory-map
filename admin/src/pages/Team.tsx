import { Check, Minus, ShieldCheck, UserPlus } from 'lucide-react'
import { useState } from 'react'
import { ago, api, date, useData } from '../api'
import type { PageProps } from '../App'
import { Avatar, Card, CardHead, Loading, PageHead, useUi } from '../ui/kit'

type Member = { id: string; name: string; role: string; lastSeen: number | null; twoFactor: boolean; since: number; invited?: boolean }
type Data = { team: Member[]; roles: { key: string; name: string; desc: string }[]; perms: string[]; matrix: Record<string, boolean[]> }

export default function Team(_: PageProps) {
  const [d, reload] = useData<Data>('/api/team')
  const [name, setName] = useState('')
  const [role, setRole] = useState('support')
  const { toast, confirm } = useUi()
  if (!d) return <Loading />
  const roleName = (k: string) => d.roles.find((r) => r.key === k)?.name ?? k
  const post = async (body: unknown, msg: string) => { await api('/api/team', { body }); reload(); toast(msg) }
  return (
    <div className="page">
      <PageHead title="Đội ngũ & quyền" sub="Ai được vào trang quản trị và được làm gì" />
      <div className="grid">
        <Card className="span-8">
          <CardHead title="Thành viên" sub={`${d.team.length} người · ${d.team.filter((m) => m.twoFactor).length} bật xác minh 2 bước`} />
          <div className="table-wrap"><table className="table">
            <thead><tr><th>Thành viên</th><th>Vai trò</th><th>Xác minh 2 bước</th><th>Hoạt động</th><th>Từ</th></tr></thead>
            <tbody>{d.team.map((m) => (
              <tr key={m.id}>
                <td><div className="row"><Avatar name={m.name} gold={m.role === 'owner'} /><div><b>{m.name}</b>{m.invited && <div className="tiny">Đã mời, chưa nhận</div>}</div></div></td>
                <td>{m.role === 'owner' ? <span className="badge plus">Chủ sở hữu</span> : (
                  <select className="field" style={{ height: 34, width: 150 }} value={m.role} aria-label={`Vai trò của ${m.name}`}
                    onChange={async (e) => { const r = e.target.value; if (await confirm({ title: `Đổi ${m.name} sang "${roleName(r)}"?`, ok: 'Đổi' })) post({ id: m.id, role: r }, 'Đã đổi vai trò'); else reload() }}>
                    {d.roles.filter((r) => r.key !== 'owner').map((r) => <option key={r.key} value={r.key}>{r.name}</option>)}
                  </select>
                )}</td>
                <td>{m.twoFactor ? <span className="badge ok"><ShieldCheck size={12} /> Đã bật</span> : <span className="badge warn">Chưa bật</span>}</td>
                <td><span className="tiny">{ago(m.lastSeen)}</span></td>
                <td><span className="tiny">{date(m.since)}</span></td>
              </tr>
            ))}</tbody>
          </table></div>
        </Card>
        <Card className="span-4" index={1}>
          <CardHead title="Mời thành viên" sub="Người được mời đăng nhập bằng tài khoản Google khi nối Firebase thật" />
          <div className="stack">
            <div><label className="lbl" htmlFor="tm-name">Tên</label><input id="tm-name" className="field" value={name} onChange={(e) => setName(e.target.value)} maxLength={60} /></div>
            <div><label className="lbl" htmlFor="tm-role">Vai trò</label>
              <select id="tm-role" className="field" value={role} onChange={(e) => setRole(e.target.value)}>{d.roles.filter((r) => r.key !== 'owner').map((r) => <option key={r.key} value={r.key}>{r.name}</option>)}</select>
              <div className="tiny" style={{ marginTop: 6 }}>{d.roles.find((r) => r.key === role)?.desc}</div></div>
            <button className="btn primary" disabled={!name.trim()} onClick={() => post({ name, role }, 'Đã gửi lời mời').then(() => setName(''))}><UserPlus size={16} /> Mời</button>
          </div>
        </Card>
      </div>
      <Card className="span-12">
        <CardHead title="Bảng quyền" sub="Mỗi vai trò được làm gì" />
        <div className="table-wrap"><table className="table">
          <thead><tr><th>Quyền</th>{d.roles.map((r) => <th key={r.key} style={{ textAlign: 'center' }}>{r.name}</th>)}</tr></thead>
          <tbody>{d.perms.map((p, i) => (
            <tr key={p}><td>{p}</td>{d.roles.map((r) => <td key={r.key} style={{ textAlign: 'center' }}>{d.matrix[r.key][i] ? <Check size={16} color="var(--good)" /> : <Minus size={16} color="var(--ink3)" />}</td>)}</tr>
          ))}</tbody>
        </table></div>
      </Card>
    </div>
  )
}
