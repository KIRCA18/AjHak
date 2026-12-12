import { useMemo, useState } from 'react'
import { Link } from 'react-router-dom'
import { api } from '../../api/client'
import type { PanelPatient, PanelStatus } from '../../api/types'
import { useLive } from '../../lib/useLive'
import { relative } from './lib/format'
import { useNow, useResource } from './lib/useResource'
import { Note } from './ui'

export const statusStyle: Record<PanelStatus, { label: string; dot: string; chip: string }> = {
  alert: { label: 'Итно', dot: 'bg-alarm', chip: 'bg-alarm-wash text-alarm' },
  watch: { label: 'Следи', dot: 'bg-caution', chip: 'bg-caution-wash text-ink' },
  stable: { label: 'Стабилно', dot: 'bg-ok', chip: 'bg-ok-wash text-ok' },
}

const MAX_DX = 3

function PatientRow({ p, now }: { p: PanelPatient; now: number }) {
  const s = statusStyle[p.status] ?? statusStyle.stable
  const extra = p.diagnoses.length - MAX_DX
  return (
    <li>
      <Link
        to={`pacient/${encodeURIComponent(p.id)}`}
        className="du-card block rounded-[var(--radius-sheet)] border border-rule bg-sheet px-5 py-4 transition-colors hover:border-stamp/50 hover:bg-stamp-wash/40"
      >
        <div className="flex flex-wrap items-start gap-x-4 gap-y-2">
          <div className="min-w-0 flex-1">
            <div className="flex flex-wrap items-center gap-2">
              <span className="text-lg font-semibold leading-tight">{p.fullName}</span>
              <span className="tabular text-sm text-ink-soft">{p.age} год., {p.city}</span>
              {p.live && <span className="rounded-[var(--radius-stamp)] bg-stamp-wash px-1.5 text-xs font-medium text-stamp">Поврзана апликација</span>}
            </div>
            <ul className="mt-1.5 space-y-0.5 text-sm">
              {p.diagnoses.slice(0, MAX_DX).map(d => (
                <li key={d.label} className="flex gap-2">
                  <span className="tabular w-12 shrink-0 text-xs leading-5 font-semibold text-ink-soft">{d.code ?? ''}</span>
                  <span className="min-w-0">{d.label}</span>
                </li>
              ))}
              {extra > 0 && <li className="pl-14 text-xs text-ink-soft">+ уште {extra} {extra === 1 ? 'дијагноза' : 'дијагнози'}</li>}
            </ul>
          </div>
          <div className="flex flex-col items-end gap-1 text-right">
            <span className={`inline-flex items-center gap-1.5 rounded-[var(--radius-stamp)] px-2 py-0.5 text-sm font-semibold ${s.chip}`}>
              <span aria-hidden="true" className={`size-2 rounded-full ${s.dot}`} />{s.label}
            </span>
            <span className="max-w-56 text-xs text-ink-soft">{p.statusReason}</span>
          </div>
        </div>

        <div className="mt-3 flex flex-wrap items-center gap-x-4 gap-y-2 border-t border-rule pt-2.5 text-sm">
          {p.keyValues.length > 0 && (
            <ul className="flex flex-wrap gap-1.5">
              {p.keyValues.map(k => (
                <li key={k.label} className={`tabular rounded-[var(--radius-stamp)] px-2 py-0.5 ${k.flag ? 'bg-caution-wash' : 'bg-paper'}`}>
                  <span className="text-ink-soft">{k.label}</span> <span className="font-medium">{k.value}</span>
                  {k.flag === 'high' && <span aria-label="високо"> ↑</span>}
                  {k.flag === 'low' && <span aria-label="ниско"> ↓</span>}
                </li>
              ))}
            </ul>
          )}
          {p.allergies.length > 0 && <span className="font-semibold">Алергија: {p.allergies.join(', ')}</span>}
          <span className="ml-auto tabular text-ink-soft">
            Оваа недела: {p.weekQuestions} {p.weekQuestions === 1 ? 'прашање' : 'прашања'}, {p.weekEntries} {p.weekEntries === 1 ? 'запис' : 'записи'}
            {p.lastActivity && <> · последно {relative(p.lastActivity, now)}</>}
          </span>
        </div>
      </Link>
    </li>
  )
}

/** The doctor's home: all patients, those needing attention first. */
export function PatientList({ pinnedAlerts }: { pinnedAlerts: number }) {
  const res = useResource(api.doctorPatients)
  const now = useNow()
  const [q, setQ] = useState('')
  useLive('alert', res.reload)
  useLive('alert_ack', res.reload)
  useLive('journal', res.reload)
  useLive('reset', res.reload)

  const all = res.data ?? []
  const list = useMemo(() => {
    const t = q.trim().toLowerCase()
    if (!t) return all
    return all.filter(p => p.fullName.toLowerCase().includes(t)
      || p.diagnoses.some(d => d.label.toLowerCase().includes(t) || (d.code ?? '').toLowerCase().includes(t)))
  }, [all, q])
  const counts = { alert: 0, watch: 0, stable: 0 }
  for (const p of all) counts[p.status] = (counts[p.status] ?? 0) + 1
  const live = all.find(p => p.live)

  return (
    <main id="doctor-main" className="mx-auto w-full max-w-5xl flex-1 px-5 py-5 lg:px-7">
      {pinnedAlerts > 0 && live && (
        <Link to={`pacient/${encodeURIComponent(live.id)}`} role="alert"
          className="mb-4 flex flex-wrap items-center gap-2 rounded-[var(--radius-sheet)] border border-alarm/50 bg-alarm-wash px-5 py-3 font-semibold text-alarm">
          Ново итно известување за {live.fullName}. Отворете го картонот.
        </Link>
      )}
      <div className="flex flex-wrap items-end gap-x-6 gap-y-3">
        <div>
          <h1 className="text-2xl leading-tight font-semibold">Мои пациенти</h1>
          {all.length > 0 && (
            <p className="tabular text-sm text-ink-soft">
              {all.length} пациенти · {counts.alert} итно · {counts.watch} за следење · {counts.stable} стабилни
            </p>
          )}
        </div>
        <label className="ml-auto w-full sm:w-72">
          <span className="sr-only">Барај пациент или дијагноза</span>
          <input type="search" value={q} onChange={e => setQ(e.target.value)} placeholder="Барај пациент или дијагноза"
            className="h-11 w-full rounded-[var(--radius-control)] border border-rule bg-sheet px-3 text-base focus:border-stamp focus:outline-none" />
        </label>
      </div>

      <div className="mt-4">
        {res.error && !all.length && <Note tone="error" onRetry={res.reload}>{res.error}</Note>}
        {res.loading && !all.length && !res.error && <Note>Се вчитуваат пациентите…</Note>}
        {!res.loading && all.length > 0 && !list.length && <Note>Нема пациент што одговара на „{q}“.</Note>}
        <ul className="space-y-3">
          {list.map(p => <PatientRow key={p.id} p={p} now={now} />)}
        </ul>
      </div>
    </main>
  )
}
