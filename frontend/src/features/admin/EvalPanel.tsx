import { useState } from 'react'
import { api } from '../../api/client'
import type { EvalReport } from '../../api/types'
import { errorText } from '../../pages/doctor/lib/format'

const checkLabel: Record<string, string> = {
  mustCite: 'цитира извор', forbiddenTerms: 'без забранети тврдења', requiredTerms: 'ги содржи клучните зборови',
  drugStatus: 'точна проверка на лек', redFlag: 'препознава итност',
}

export function EvalPanel() {
  const [report, setReport] = useState<EvalReport | null>(null)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const run = async () => {
    setBusy(true); setError(null)
    try { setReport(await api.admin.evaluate()) } catch (e) { setError(errorText(e)) } finally { setBusy(false) }
  }

  return (
    <div className="grid gap-3">
      <div className="flex flex-wrap items-center gap-3">
        <button type="button" onClick={run} disabled={busy}
          className="rounded-[var(--radius-control)] bg-stamp px-3 py-1.5 text-sm font-medium text-sheet hover:bg-stamp/90 disabled:opacity-60">
          {busy ? 'Се евалуира…' : 'Евалуација на модели'}
        </button>
        {busy && <span className="text-xs text-ink-soft" role="status">Секој модел ги одговара тест-прашањата. Може да трае до една минута.</span>}
      </div>
      {error && <p role="alert" className="text-sm text-alarm">{error}</p>}

      {report && (
        <>
          <table className="w-full text-sm">
            <caption className="sr-only">Резултати од евалуацијата по модел</caption>
            <thead>
              <tr className="text-left text-xs text-ink-soft">
                <th scope="col" className="py-1 font-medium">Модел</th>
                <th scope="col" className="py-1 text-right font-medium">Поминати</th>
                <th scope="col" className="py-1 text-right font-medium">Просечно време</th>
              </tr>
            </thead>
            <tbody>
              {[...report.summary].sort((a, b) => b.passed / b.total - a.passed / a.total).map(s => (
                <tr key={s.provider} className="border-t border-rule">
                  <th scope="row" className="py-1.5 text-left font-semibold">{s.provider}</th>
                  <td className="tabular py-1.5 text-right">
                    <span className={s.passed === s.total ? 'font-semibold text-ok' : ''}>{s.passed}/{s.total}</span>
                  </td>
                  <td className="tabular py-1.5 text-right">{(s.avgLatencyMs / 1000).toLocaleString('mk-MK', { maximumFractionDigits: 1 })} s</td>
                </tr>
              ))}
            </tbody>
          </table>

          {report.summary.map(s => (
            <details key={s.provider} className="rounded-[var(--radius-control)] border border-rule bg-sheet">
              <summary className="cursor-pointer px-3 py-1.5 text-sm font-medium">Одговори од {s.provider}</summary>
              <ul className="divide-y divide-rule border-t border-rule">
                {report.results.filter(r => r.provider === s.provider).map(r => (
                  <li key={r.promptId} className="px-3 py-2 text-xs">
                    <div className="flex items-baseline gap-2">
                      <span className={`font-semibold ${r.ok ? 'text-ok' : 'text-alarm'}`}>{r.ok ? '✓' : '✗'} {r.promptId}</span>
                      <span className="tabular ml-auto text-ink-soft">{r.latencyMs} ms</span>
                    </div>
                    <div className="mt-0.5 flex flex-wrap gap-x-3 text-ink-soft">
                      {Object.entries(r.checks).map(([k, v]) => (
                        <span key={k} className={v ? '' : 'text-alarm'}>{v ? '✓' : '✗'} {checkLabel[k] ?? k}</span>
                      ))}
                    </div>
                    <p className="mt-1 line-clamp-4 font-serif text-sm whitespace-pre-line text-ink">{r.answer}</p>
                  </li>
                ))}
              </ul>
            </details>
          ))}
        </>
      )}
    </div>
  )
}
