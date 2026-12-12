import { useEffect, useMemo, useRef, useState } from 'react'
import type { ReactNode } from 'react'
import { useSearchParams } from 'react-router-dom'
import { api } from '../../api/client'
import type { JournalEntry, JournalKind, Measurements, QuestionTopic, WeeklyActivity } from '../../api/types'
import { useLive } from '../../lib/useLive'
import { ddmm, hhmm, num, num1 } from './lib/format'
import { useResource } from './lib/useResource'
import { Btn, Group, Note, Panel, Tabs } from './ui'

/** Weeks the doctor can page back (matches MAX_WEEKS on the server). */
export const WEEKS = 4
const DAY_MS = 86_400_000

const kindLabel: Record<JournalKind, string> = { meal: 'Оброк', symptom: 'Симптом', measurement: 'Мерење', note: 'Белешка' }
const kindPlural: Record<JournalKind, string> = { symptom: 'Симптоми', measurement: 'Мерења', meal: 'Оброци', note: 'Белешки' }
const weekdays = ['Недела', 'Понеделник', 'Вторник', 'Среда', 'Четврток', 'Петок', 'Сабота']

function measurementsText(m: Measurements): string {
  const parts: string[] = []
  if (m.systolic !== null && m.diastolic !== null) parts.push(`ТА ${m.systolic}/${m.diastolic}`)
  if (m.pulse !== null) parts.push(`пулс ${m.pulse}`)
  if (m.weightKg !== null) parts.push(`${num(m.weightKg)} kg`)
  if (m.glucoseMmol !== null) parts.push(`глукоза ${num1(m.glucoseMmol)}`)
  return parts.join(', ')
}

export function weekName(week: number): string {
  return week === 0 ? 'Оваа недела' : week === 1 ? 'Минатата недела' : `Пред ${week} недели`
}

/** The date range of week `week` counted back from now, e.g. "05.12.–12.12." */
function weekRange(week: number, now = Date.now()): string {
  const to = new Date(now - week * 7 * DAY_MS).toISOString()
  const from = new Date(now - (week + 1) * 7 * DAY_MS).toISOString()
  return `${ddmm(from)}–${ddmm(to)}`
}

/** Selected week from ?nedela= (0 = the last 7 days), kept in the URL so it survives reloads and links. */
function useWeekParam(): [number, (w: number) => void] {
  const [params, setParams] = useSearchParams()
  const raw = Number(params.get('nedela') ?? 0)
  const week = Number.isInteger(raw) ? Math.max(0, Math.min(WEEKS - 1, raw)) : 0
  const set = (w: number) => setParams(p => {
    const next = new URLSearchParams(p)
    if (w === 0) next.delete('nedela'); else next.set('nedela', String(w))
    return next
  }, { replace: true })
  return [week, set]
}

function WeekPicker({ week, onChange, disabled }: { week: number; onChange: (w: number) => void; disabled?: boolean }) {
  const arrow = 'inline-flex min-h-11 min-w-11 items-center justify-center text-lg text-ink-soft hover:bg-stamp-wash hover:text-stamp disabled:cursor-not-allowed disabled:opacity-40 disabled:hover:bg-transparent'
  return (
    <div className="inline-flex items-stretch overflow-hidden rounded-[var(--radius-control)] border border-rule bg-sheet">
      <button type="button" className={arrow} aria-label="Претходна недела" disabled={disabled || week >= WEEKS - 1} onClick={() => onChange(week + 1)}>‹</button>
      <label className="sr-only" htmlFor="week-select">Недела</label>
      <select
        id="week-select"
        value={week}
        onChange={e => onChange(Number(e.target.value))}
        className="min-h-11 border-x border-rule bg-sheet px-2 text-sm font-medium"
      >
        {Array.from({ length: WEEKS }, (_, w) => (
          <option key={w} value={w}>{weekName(w)} · {weekRange(w)}</option>
        ))}
      </select>
      <button type="button" className={arrow} aria-label="Следна недела" disabled={disabled || week === 0} onClick={() => onChange(week - 1)}>›</button>
    </div>
  )
}

function Stat({ label, value, note, tone }: { label: string; value: ReactNode; note?: string; tone?: 'warn' | 'alarm' }) {
  return (
    <div className={`rounded-[var(--radius-control)] border px-3 py-2 ${tone === 'alarm' ? 'border-alarm/40 bg-alarm-wash' : tone === 'warn' ? 'border-caution/40 bg-caution-wash' : 'border-rule bg-sheet'}`}>
      <div className="tabular text-lg leading-tight font-semibold">{value}</div>
      <div className="text-xs text-ink-soft">{label}</div>
      {note && <div className="text-xs font-medium text-ink">{note}</div>}
    </div>
  )
}

/** Items grouped under a day heading ("Петок, 11.12."), newest day first. */
function ByDay<T extends { id: string; ts: string }>({ items, render }: { items: T[]; render: (x: T) => ReactNode }) {
  const days = useMemo(() => {
    const out: { key: string; label: string; items: T[] }[] = []
    for (const x of items) {
      const d = new Date(x.ts)
      const key = d.toDateString()
      let g = out.find(o => o.key === key)
      if (!g) { g = { key, label: `${weekdays[d.getDay()]}, ${ddmm(x.ts)}`, items: [] }; out.push(g) }
      g.items.push(x)
    }
    return out
  }, [items])
  return (
    <div className="space-y-3">
      {days.map(d => (
        <section key={d.key}>
          <h4 className="py-1 text-xs font-semibold text-ink">{d.label}</h4>
          <ol className="divide-y divide-rule border-l-2 border-rule pl-3">
            {d.items.map(x => <li key={x.id} className="py-1.5 text-sm">{render(x)}</li>)}
          </ol>
        </section>
      ))}
    </div>
  )
}

function Chips<T extends string>({ value, onChange, items }: { value: T | 'all'; onChange: (v: T | 'all') => void; items: { id: T; label: string; count: number; tone?: string }[] }) {
  if (items.length < 2) return null
  const base = 'inline-flex min-h-8 items-center gap-1 rounded-[var(--radius-stamp)] border px-2 text-xs font-medium'
  return (
    <div className="flex flex-wrap gap-1.5" role="group" aria-label="Филтер">
      <button type="button" aria-pressed={value === 'all'} onClick={() => onChange('all')}
        className={`${base} ${value === 'all' ? 'border-stamp bg-stamp text-sheet' : 'border-rule bg-sheet text-ink-soft hover:text-ink'}`}>Сите</button>
      {items.map(it => (
        <button key={it.id} type="button" aria-pressed={value === it.id} onClick={() => onChange(value === it.id ? 'all' : it.id)}
          className={`${base} ${value === it.id ? 'border-stamp ring-1 ring-stamp' : 'border-transparent'} ${it.tone ?? 'bg-paper text-ink'}`}>
          {it.label} <span className="tabular font-semibold">{it.count}</span>
        </button>
      ))}
    </div>
  )
}

const topicDot: Record<QuestionTopic, string> = {
  drug: 'bg-caution', symptom: 'bg-alarm', record: 'bg-stamp', lifestyle: 'bg-ok', general: 'bg-ink-soft',
}

/** The week's questions as a summary per topic: what the patient was concerned about, never the questions themselves. */
function ChatSummaryView({ patientId, week, total }: { patientId: string; week: number; total: number }) {
  const res = useResource(() => api.doctorChatSummary(patientId, week))
  const { reload } = res
  const first = useRef(true)
  useEffect(() => {
    if (first.current) { first.current = false; return }
    reload()
  }, [week, total, reload])
  const c = res.data

  if (total === 0) return <p className="text-sm text-ink-soft">Нема разговори со асистентот во оваа недела.</p>
  if (res.error && !c) return <Note tone="error" onRetry={res.reload}>{res.error}</Note>
  if (!c) return <p className="text-sm text-ink-soft" aria-busy="true">Се сумираат разговорите…</p>
  return (
    <div aria-busy={res.loading} className={`space-y-3 transition-opacity ${res.loading ? 'opacity-60' : ''}`}>
      <p className="leading-snug">{c.overview}</p>
      <ul className="divide-y divide-rule rounded-[var(--radius-control)] border border-rule">
        {c.points.map(p => (
          <li key={p.topic} className="grid grid-cols-[minmax(0,9rem)_minmax(0,1fr)] gap-x-4 gap-y-1 px-4 py-3 max-sm:grid-cols-1">
            <div className="flex items-start gap-2">
              <span aria-hidden="true" className={`mt-1.5 size-2 shrink-0 rounded-full ${topicDot[p.topic] ?? topicDot.general}`} />
              <span className="text-sm font-semibold">{p.label} <span className="tabular font-normal text-ink-soft">· {p.count}</span></span>
            </div>
            <div className="min-w-0 space-y-1.5">
              <p className="text-sm leading-snug">{p.summary}</p>
              {p.mentions.length > 0 && (
                <ul className="flex flex-wrap gap-1.5" aria-label="Спомнати лекови">
                  {p.mentions.map(m => <li key={m} className="rounded-[var(--radius-stamp)] bg-caution-wash px-2 py-0.5 text-xs font-medium">{m}</li>)}
                </ul>
              )}
            </div>
          </li>
        ))}
      </ul>
      <p className="text-xs text-ink-soft">
        Резиме од {c.questions} {c.questions === 1 ? 'прашање' : 'прашања'}{c.emergencies > 0 ? `, од кои ${c.emergencies} итни` : ''}.
        {' '}{c.provider === 'rules' ? 'Составено според правила.' : 'Збиено со јазичен модел; темите и лековите се од правилата.'}
      </p>
    </div>
  )
}

function EntriesList({ w }: { w: WeeklyActivity }) {
  const [kind, setKind] = useState<JournalKind | 'all'>('all')
  const active = kind !== 'all' && w.entries.some(e => e.kind === kind) ? kind : 'all'
  const shown = active === 'all' ? w.entries : w.entries.filter(e => e.kind === active)
  if (w.entries.length === 0) return <p className="text-sm text-ink-soft">Нема записи во дневникот во оваа недела.</p>
  const kinds = (['symptom', 'measurement', 'meal', 'note'] as JournalKind[])
    .map(k => ({ id: k, label: kindPlural[k], count: w.entries.filter(e => e.kind === k).length, tone: k === 'symptom' ? 'bg-alarm-wash text-ink' : undefined }))
    .filter(k => k.count > 0)
  return (
    <div className="space-y-3">
      <Chips value={active} onChange={setKind} items={kinds} />
      <ByDay<JournalEntry> items={shown} render={e => {
        const m = measurementsText(e.measurements)
        return (
          <>
            <div className="flex flex-wrap items-center gap-x-2 text-xs text-ink-soft">
              <span className="tabular">{hhmm(e.ts)}</span>
              <span className={e.kind === 'symptom' ? 'font-semibold text-alarm' : ''}>{kindLabel[e.kind]}</span>
              {e.source === 'photo' && <span>· фотографија</span>}
              {e.source === 'voice' && <span>· глас</span>}
            </div>
            <p className="mt-0.5 leading-snug">
              {e.text}
              {m && <span className="tabular text-ink-soft"> ({m})</span>}
            </p>
          </>
        )
      }} />
    </div>
  )
}

type DetailTab = 'questions' | 'entries'

function WeekBody({ w, week, tab, setTab }: { w: WeeklyActivity; week: number; tab: DetailTab; setTab: (t: DetailTab) => void }) {
  const v = w.vitals
  const bpHigh = v.avgSystolic !== null && (v.avgSystolic >= 140 || (v.avgDiastolic ?? 0) >= 90)
  const weightDelta = v.weightFirst !== null && v.weightLast !== null ? v.weightLast - v.weightFirst : null
  const media = [w.counts.photos && `${w.counts.photos} со фотографија`, w.counts.voice && `${w.counts.voice} со глас`].filter(Boolean).join(', ')

  return (
    <div className="space-y-5 px-5 pb-5">
      <div className="rounded-[var(--radius-control)] border border-stamp/20 bg-stamp-wash px-4 py-3">
        <h3 className="text-xs font-semibold text-stamp">Најважно</h3>
        <ul className="mt-1 space-y-1">
          {w.highlights.map(h => (
            <li key={h} className="flex gap-2 text-sm leading-snug">
              <span aria-hidden="true" className="mt-1.5 size-1.5 shrink-0 rounded-full bg-stamp" />
              <span>{h}</span>
            </li>
          ))}
        </ul>
      </div>

      <div className="grid gap-4 min-[900px]:grid-cols-[minmax(0,4fr)_minmax(0,3fr)]">
        <Group title="Активност во апликацијата">
          <div className="grid grid-cols-2 gap-2 sm:grid-cols-4">
            <Stat label="Прашања" value={w.counts.questions} note={w.counts.emergencies ? `${w.counts.emergencies} итни` : undefined} tone={w.counts.emergencies ? 'alarm' : undefined} />
            <Stat label="Записи" value={w.counts.entries} note={media || undefined} />
            <Stat label="Симптоми" value={w.counts.symptoms} tone={w.counts.symptoms ? 'warn' : undefined} />
            <Stat label="Мерења" value={w.counts.measurements} />
          </div>
        </Group>
        <Group title="Вредности од мерењата">
          <div className="grid grid-cols-3 gap-2">
            <Stat label="Просечен ТА" tone={bpHigh ? 'warn' : undefined}
              value={v.avgSystolic !== null ? `${Math.round(v.avgSystolic)}/${Math.round(v.avgDiastolic ?? 0)}` : '–'}
              note={v.maxSystolic !== null ? `најв. ${v.maxSystolic}/${v.maxDiastolic}` : undefined} />
            <Stat label="Просечен шеќер" value={v.avgGlucose !== null ? num1(v.avgGlucose) : '–'}
              tone={v.maxGlucose !== null && v.maxGlucose >= 13.9 ? 'warn' : undefined}
              note={v.maxGlucose !== null ? `најв. ${num1(v.maxGlucose)}` : undefined} />
            <Stat label="Тежина, kg" value={v.weightLast !== null ? num(v.weightLast) : '–'}
              note={weightDelta !== null && Math.abs(weightDelta) >= 0.1 ? `${weightDelta > 0 ? '+' : '−'}${num(Math.abs(weightDelta))} kg` : undefined} />
          </div>
        </Group>
      </div>

      <div className="space-y-3 border-t border-rule pt-4">
        <Tabs label="Детали за неделата" value={tab} onChange={setTab} items={[
          { id: 'questions', label: 'Разговори со асистентот', count: w.counts.questions },
          { id: 'entries', label: 'Дневник', count: w.counts.entries },
        ]} />
        {tab === 'questions' ? <ChatSummaryView patientId={w.patientId} week={week} total={w.counts.questions} /> : <EntriesList w={w} />}
      </div>
    </div>
  )
}

/**
 * What the patient asked the assistant and entered in the journal in one week (picked by the doctor).
 * Remount with key={patientId} when the patient changes.
 */
export function WeeklyActivityPanel({ patientId, live = false }: { patientId: string; live?: boolean }) {
  const [week, setWeek] = useWeekParam()
  const [tab, setTab] = useState<DetailTab>('questions')
  const res = useResource(() => api.doctorWeekly(patientId, week))
  const first = useRef(true)
  const { reload } = res
  useEffect(() => {
    if (first.current) { first.current = false; return }
    reload()
  }, [week, reload])
  useLive('journal', () => { if (live) res.reload() })
  useLive('reset', () => { if (live) res.reload() })
  const w = res.data

  return (
    <Panel
      title="Неделен преглед"
      id={`week-${patientId}`}
      meta={w ? `${ddmm(w.periodFrom)}–${ddmm(w.periodTo)} · прашања и записи од апликацијата` : undefined}
      actions={<>
        <WeekPicker week={week} onChange={setWeek} />
        <Btn onClick={res.reload} disabled={res.loading} aria-label="Освежи" title="Освежи">↻</Btn>
      </>}
    >
      {res.error && !w && <Note tone="error" onRetry={res.reload}>{res.error}</Note>}
      {res.loading && !w && !res.error && <Note>Се вчитува неделниот преглед…</Note>}
      {w && (
        <div aria-busy={res.loading} className={`transition-opacity ${res.loading ? 'opacity-60' : ''}`}>
          <WeekBody w={w} week={week} tab={tab} setTab={setTab} />
        </div>
      )}
    </Panel>
  )
}
