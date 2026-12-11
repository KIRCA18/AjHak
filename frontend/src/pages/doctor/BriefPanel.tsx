import { useCallback, useEffect, useState } from 'react'
import { api } from '../../api/client'
import type { Brief } from '../../api/types'
import { AnswerMarkdown } from '../../components/shared/AnswerMarkdown'
import { formatDate } from '../../components/shared/Stamp'
import { Tabs } from '../../components/shared/Tabs'
import { useLive } from '../../lib/useLive'
import { errorText, hhmm, num, num1 } from './lib/format'
import { Btn, Note, Panel } from './ui'

type Kind = Brief['kind']
const tabs = [{ key: 'previsit' as const, label: 'Пред посета' }, { key: 'weekly' as const, label: 'Неделно' }]

function StatsReadout({ s }: { s: Brief['stats'] }) {
  const g = s.glucose
  const bp = s.bp.avgSystolic !== null && s.bp.avgDiastolic !== null ? `${Math.round(s.bp.avgSystolic)}/${Math.round(s.bp.avgDiastolic)} mmHg просечно` : 'нема мерења'
  const w = s.weight
  const weight = w.first !== null && w.last !== null
    ? <>од <span className="tabular">{num(w.first)}</span> до <span className="tabular">{num(w.last)}</span> kg{w.deltaKg !== null && <> (<span className={`tabular ${Math.abs(w.deltaKg) >= 1 ? 'font-semibold' : ''}`}>{w.deltaKg > 0 ? '+' : ''}{num(w.deltaKg)}</span> kg)</>}</>
    : 'нема мерења'
  return (
    <table className="w-full text-sm">
      <caption className="sr-only">Показатели за периодот</caption>
      <tbody className="[&_th]:w-28 [&_th]:py-1 [&_th]:pr-3 [&_th]:text-left [&_th]:align-top [&_th]:font-normal [&_th]:text-ink-soft [&_td]:py-1">
        <tr>
          <th scope="row">Глукоза</th>
          <td>
            просек <span className="tabular font-semibold">{num1(g.avg)}</span> mmol/L, распон <span className="tabular">{num1(g.min)}–{num1(g.max)}</span>,{' '}
            <span className="tabular font-semibold">{Math.round(g.timeInRangePct)}%</span> во опсег;{' '}
            <span className={g.hypoEvents ? 'font-semibold' : ''}><span className="tabular">{g.hypoEvents}</span> хипо</span>,{' '}
            <span className="tabular">{g.hyperEvents}</span> хипер епизоди
          </td>
        </tr>
        <tr className="border-t border-rule/60"><th scope="row">Притисок</th><td className="tabular">{bp}</td></tr>
        <tr className="border-t border-rule/60"><th scope="row">Тежина</th><td>{weight}</td></tr>
      </tbody>
    </table>
  )
}

export function BriefPanel({ onOpenDoc }: { onOpenDoc: (id: string) => void }) {
  const [kind, setKind] = useState<Kind>('previsit')
  const [briefs, setBriefs] = useState<Partial<Record<Kind, Brief>>>({})
  const [busy, setBusy] = useState<Kind | null>(null)
  const [error, setError] = useState<string | null>(null)

  const load = useCallback((k: Kind, refresh = false) => {
    setBusy(k); setError(null)
    api.brief(k, refresh)
      .then(b => setBriefs(prev => ({ ...prev, [k]: b })))
      .catch(e => setError(errorText(e)))
      .finally(() => setBusy(null))
  }, [])

  useEffect(() => { if (!briefs[kind]) load(kind) }, [kind, briefs, load])
  useLive('reset', () => setBriefs({}))

  const b = briefs[kind]
  return (
    <Panel
      title="Извештај"
      id="brief-title"
      meta={b && <>за <span className="tabular">{formatDate(b.periodFrom)}–{formatDate(b.periodTo)}</span>, составен во <span className="tabular">{hhmm(b.generatedAt)}</span></>}
      actions={
        <>
          <Tabs items={tabs} value={kind} onChange={setKind} label="Вид на извештај" />
          <Btn onClick={() => load(kind, true)} disabled={busy !== null}>{busy === kind && b ? 'Се освежува…' : 'Освежи'}</Btn>
        </>
      }
    >
      <div role="tabpanel" aria-label={tabs.find(t => t.key === kind)?.label} aria-busy={busy === kind}>
        {error && <Note tone="error" onRetry={() => load(kind)}>{error}</Note>}
        {!b && busy === kind && <Note>Асистентот го составува извештајот од картонот и дневникот…</Note>}
        {b && (
          <div className={`grid gap-4 px-5 pb-5 transition-opacity ${busy === kind ? 'opacity-50' : ''}`}>
            <StatsReadout s={b.stats} />
            <AnswerMarkdown text={b.narrative} citations={b.citations} onOpenDoc={onOpenDoc} className="text-[0.98rem]" />
            {b.symptoms.length > 0 && (
              <div>
                <h3 className="text-sm font-semibold">Пријавени симптоми</h3>
                <p className="mt-0.5 text-sm text-ink-soft">{b.symptoms.join('; ')}</p>
              </div>
            )}
            {b.questionsForDoctor.length > 0 && (
              <div>
                <h3 className="text-sm font-semibold">Прашања на пациентот</h3>
                <ul className="mt-1 space-y-1 text-sm">
                  {b.questionsForDoctor.map(q => (
                    <li key={q} className="border-l-2 border-stamp/50 pl-3">{q}</li>
                  ))}
                </ul>
              </div>
            )}
            <p className="text-xs text-ink-soft">Составено со {b.provider}. Проверете ги изворите пред клиничка одлука.</p>
          </div>
        )}
      </div>
    </Panel>
  )
}
