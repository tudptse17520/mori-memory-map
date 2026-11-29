import { AlertTriangle, Server } from 'lucide-react'
import { ago, date, dateTime, dec, num, pct, useData } from '../api'
import type { PageProps } from '../App'
import type { Health, Release } from '../types'
import { Trend } from '../ui/charts'
import { Card, CardHead, Loading, PageHead, Ring } from '../ui/kit'

type Data = Health & { load: { t: number; reads: number; writes: number; tiles: number }[]; releases: Release[] }

export default function System(_: PageProps) {
  const [d] = useData<Data>('/api/system')
  if (!d) return <Loading />
  const allOk = d.services.every((s) => s.state === 'ok')
  return (
    <div className="page">
      <PageHead title="Sức khoẻ hệ thống" sub={allOk ? 'Mọi dịch vụ đang ổn định' : 'Có dịch vụ cần chú ý'}>
        <span className={`badge ${allOk ? 'ok' : 'warn'}`} style={{ fontSize: 13, padding: '8px 14px' }}><span className="pulse" style={{ background: allOk ? 'var(--good)' : 'var(--warn)' }} /> {allOk ? 'Hoạt động bình thường' : 'Cần chú ý'}</span>
      </PageHead>
      <Card className="span-12">
        <CardHead title="Thời gian hoạt động 90 ngày" sub="Mỗi vạch là một ngày · xanh: ổn định, vàng: sự cố nhẹ, đỏ: sự cố lớn" />
        {d.services.map((s) => (
          <div key={s.key} style={{ padding: '10px 0', borderTop: '1px solid var(--line)' }}>
            <div className="between" style={{ marginBottom: 8, fontSize: 13 }}>
              <span className="row"><Server size={14} /><b>{s.name}</b><span className={`badge ${s.state === 'ok' ? 'ok' : 'warn'}`}>{s.state === 'ok' ? 'Ổn định' : 'Gần hạn mức'}</span></span>
              <span className="tiny num">{dec(s.uptime, 2)}% · {s.latency} ms</span>
            </div>
            <div className="uptime">{(d.bars[s.key] ?? []).map((b, i) => <i key={i} className={b === 'ok' ? '' : b} title={`${date(d.days[i])}: ${b === 'ok' ? 'ổn định' : b === 'minor' ? 'sự cố nhẹ' : 'sự cố lớn'}`} />)}</div>
          </div>
        ))}
      </Card>
      <div className="grid">
        {d.quotas.map((q, i) => {
          const f = q.used / q.limit
          return (
            <Card key={q.name} className="span-3" index={i}>
              <div style={{ display: 'grid', justifyItems: 'center', gap: 10, textAlign: 'center' }}>
                <Ring value={f} size={124} stroke={12} color={f > 0.8 ? 'var(--bad)' : f > 0.6 ? 'var(--warn)' : 'url(#ringBlue)'}
                  label={<div><div className="num" style={{ fontWeight: 750, fontSize: 22 }}>{pct(f, 0)}</div><div className="tiny">đã dùng</div></div>} />
                <b style={{ fontSize: 13.5 }}>{q.name}</b>
                <div className="tiny num">{typeof q.used === 'number' && q.used % 1 ? dec(q.used) : num(q.used)} / {num(q.limit)} {q.unit}</div>
              </div>
            </Card>
          )
        })}
      </div>
      <div className="grid">
        <Card className="span-8">
          <CardHead title="Tải hệ thống 30 ngày" sub="Lượt đọc, ghi Firestore và ô bản đồ mỗi ngày (ước theo hoạt động người dùng)" />
          <Trend data={d.load} keys={[{ key: 'tiles', name: 'Ô bản đồ', color: 'var(--c1)' }, { key: 'reads', name: 'Lượt đọc', color: 'var(--c3)' }, { key: 'writes', name: 'Lượt ghi', color: 'var(--c2)' }]} height={270} />
        </Card>
        <Card className="span-4" index={1}>
          <CardHead title="Sự cố gần đây" />
          {d.incidents.map((x) => (
            <div key={x.id} className="list-item" style={{ alignItems: 'flex-start' }}>
              <AlertTriangle size={16} color={x.severity === 'major' ? 'var(--bad)' : 'var(--warn)'} style={{ marginTop: 2 }} />
              <div style={{ flex: 1, fontSize: 13 }}><b>{x.title}</b><div className="tiny">{x.service} · {x.minutes} phút · {dateTime(x.at)} ({ago(x.at)})</div></div>
            </div>
          ))}
          <div className="tiny" style={{ marginTop: 10 }}>Phiên không lỗi bản mới nhất: {d.releases[0]?.crashFree}%</div>
        </Card>
      </div>
    </div>
  )
}
