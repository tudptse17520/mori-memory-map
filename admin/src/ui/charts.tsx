import { Area, AreaChart, Bar, BarChart, CartesianGrid, Cell, Line, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts'
import { day, num } from '../api'

type Tip = { active?: boolean; payload?: { name?: string; value?: number; color?: string; stroke?: string; fill?: string; payload?: Record<string, unknown> }[]; label?: string | number }

export function ChartTip({ active, payload, label, format = num }: Tip & { format?: (n: number) => string }) {
  if (!active || !payload?.length) return null
  return (
    <div className="chart-tip">
      <div style={{ opacity: 0.7, marginBottom: 4 }}>{typeof label === 'number' ? day(label) : label}</div>
      {payload.map((p, i) => (
        <div key={i} className="row" style={{ gap: 8 }}>
          <i style={{ width: 8, height: 8, borderRadius: 4, background: p.color ?? p.stroke ?? p.fill, display: 'inline-block' }} />
          <span>{p.name}</span><b style={{ marginLeft: 'auto' }} className="num">{format(Number(p.value ?? 0))}</b>
        </div>
      ))}
    </div>
  )
}

const axis = { tick: { fill: 'var(--ink3)', fontSize: 11 }, axisLine: false, tickLine: false } as const

/** A trend over days, with the previous period as a dashed line when given. */
export function Trend({ data, keys, previous, height = 260, format = num }: {
  data: { t: number; [k: string]: number }[]; keys: { key: string; name: string; color: string }[]
  previous?: { key: string; values: number[]; name: string }; height?: number; format?: (n: number) => string
}) {
  const rows = data.map((d, i) => ({ ...d, prev: previous ? previous.values[i] : undefined }))
  return (
    <div style={{ height }}>
      <ResponsiveContainer>
        <AreaChart data={rows} margin={{ left: -8, right: 6, top: 8 }}>
          <defs>
            {keys.map((k) => (
              <linearGradient key={k.key} id={`tr-${k.key}`} x1="0" x2="0" y1="0" y2="1">
                <stop offset="0" stopColor={k.color} stopOpacity={0.32} /><stop offset="1" stopColor={k.color} stopOpacity={0} />
              </linearGradient>
            ))}
          </defs>
          <CartesianGrid stroke="var(--line)" vertical={false} />
          <XAxis dataKey="t" tickFormatter={(t) => day(t)} minTickGap={24} {...axis} />
          <YAxis width={44} tickFormatter={(v) => (v >= 1000 ? `${Math.round(v / 100) / 10}k` : String(v))} {...axis} />
          <Tooltip content={<ChartTip format={format} />} cursor={{ stroke: 'var(--ink3)', strokeDasharray: '4 4' }} />
          {previous && <Line type="monotone" dataKey="prev" name={previous.name} stroke="var(--ink3)" strokeDasharray="5 5" dot={false} strokeWidth={1.6} />}
          {keys.map((k) => (
            <Area key={k.key} type="monotone" dataKey={k.key} name={k.name} stroke={k.color} strokeWidth={2.4} fill={`url(#tr-${k.key})`} activeDot={{ r: 5, strokeWidth: 0 }} animationDuration={900} />
          ))}
        </AreaChart>
      </ResponsiveContainer>
    </div>
  )
}

/** Bars over time with the last bar highlighted (the period still running). */
export function Bars({ data, dataKey, name, height = 240, format = num, color = 'var(--c1)', label = (t: number) => day(t) }: {
  data: { t: number; [k: string]: number }[]; dataKey: string; name: string; height?: number; format?: (n: number) => string; color?: string; label?: (t: number) => string
}) {
  return (
    <div style={{ height }}>
      <ResponsiveContainer>
        <BarChart data={data} margin={{ left: -8, right: 6, top: 8 }}>
          <CartesianGrid stroke="var(--line)" vertical={false} />
          <XAxis dataKey="t" tickFormatter={label} minTickGap={16} {...axis} />
          <YAxis width={52} tickFormatter={(v) => (v >= 1e6 ? `${Math.round(v / 1e5) / 10}tr` : v >= 1000 ? `${Math.round(v / 100) / 10}k` : String(v))} {...axis} />
          <Tooltip content={<ChartTip format={format} />} cursor={{ fill: 'var(--track)', radius: 10 }} />
          <Bar dataKey={dataKey} name={name} radius={[10, 10, 4, 4]} animationDuration={900} maxBarSize={38}>
            {data.map((_, i) => <Cell key={i} fill={i === data.length - 1 ? 'url(#barHl)' : color} fillOpacity={i === data.length - 1 ? 1 : 0.55} />)}
          </Bar>
          <defs><linearGradient id="barHl" x1="0" x2="0" y1="0" y2="1"><stop offset="0" stopColor="#f6d38a" /><stop offset="1" stopColor="#c98a1f" /></linearGradient></defs>
        </BarChart>
      </ResponsiveContainer>
    </div>
  )
}
