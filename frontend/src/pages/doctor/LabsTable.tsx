import type { Lab } from '../../api/types'
import { SourceStamp, formatDate } from '../../components/shared/Stamp'
import { decimalComma } from '../../components/shared/format'
import { num } from './lib/format'
import { Panel } from './ui'

interface Row { latest: Lab; previous: Lab | null }

/** Group by analyte code, newest first; keep the order in which codes first appear. */
export function groupLabs(labs: Lab[]): Row[] {
  const by = new Map<string, Lab[]>()
  for (const l of labs) by.set(l.code, [...(by.get(l.code) ?? []), l])
  return [...by.values()].map(list => {
    const sorted = [...list].sort((a, b) => b.date.localeCompare(a.date))
    return { latest: sorted[0], previous: sorted[1] ?? null }
  })
}

const flagText: Record<Lab['flag'], string> = { high: 'над опсег', low: 'под опсег', normal: '' }

function Delta({ row }: { row: Row }) {
  if (!row.previous) return <span className="text-ink-soft">нов</span>
  const d = row.latest.value - row.previous.value
  if (Math.abs(d) < 1e-9) return <span className="text-ink-soft">без промена</span>
  const pct = row.previous.value !== 0 ? Math.abs(d / row.previous.value) * 100 : 0
  return (
    <span className="tabular whitespace-nowrap" aria-label={`${d > 0 ? 'пораст' : 'пад'} за ${num(Math.abs(d))}`}>
      <span aria-hidden="true">{d > 0 ? '▲' : '▼'}</span> {d > 0 ? '+' : '−'}{num(Math.abs(d))}
      {pct >= 10 && <span className="text-ink-soft"> ({num(pct)}%)</span>}
    </span>
  )
}

export function LabsTable({ labs, onOpenDoc }: { labs: Lab[]; onOpenDoc: (id: string) => void }) {
  const rows = groupLabs(labs)
  const latestDate = rows.reduce((m, r) => (r.latest.date > m ? r.latest.date : m), '')
  const latestDoc = rows.find(r => r.latest.date === latestDate)?.latest.sourceDocId
  const prevDate = rows.reduce((m, r) => (r.previous && r.previous.date > m ? r.previous.date : m), '')
  const prevDoc = rows.find(r => r.previous?.date === prevDate)?.previous?.sourceDocId

  return (
    <Panel
      title="Лабораториски наоди"
      id="labs-title"
      actions={
        <div className="flex flex-wrap gap-1.5">
          {prevDoc && <SourceStamp docId={prevDoc} date={prevDate} onOpen={onOpenDoc} />}
          {latestDoc && <SourceStamp docId={latestDoc} date={latestDate} onOpen={onOpenDoc} />}
        </div>
      }
    >
      {rows.length === 0 ? (
        <p className="px-5 pb-4 text-sm text-ink-soft">Нема лабораториски наоди во картонот.</p>
      ) : (
        <div className="overflow-x-auto px-2 pb-3" role="region" aria-label="Споредба на лабораториски наоди" tabIndex={0}>
          <table className="w-full min-w-[560px] border-collapse text-sm">
            <caption className="sr-only">Последни и претходни вредности по анализа</caption>
            <thead>
              <tr className="text-left text-xs text-ink-soft">
                <th scope="col" className="px-3 py-1.5 font-medium">Анализа</th>
                <th scope="col" className="px-2 py-1.5 text-right font-medium">
                  Сега{latestDate && <span className="tabular block font-normal">{formatDate(latestDate)}</span>}
                </th>
                <th scope="col" className="px-2 py-1.5 text-right font-medium">
                  Претходно{prevDate && <span className="tabular block font-normal">{formatDate(prevDate)}</span>}
                </th>
                <th scope="col" className="px-2 py-1.5 font-medium">Промена</th>
                <th scope="col" className="px-3 py-1.5 font-medium">Референтно</th>
              </tr>
            </thead>
            <tbody>
              {rows.map(({ latest, previous }) => {
                const out = latest.flag !== 'normal'
                return (
                  <tr key={latest.code} className={`border-t border-rule/60 ${out ? 'bg-caution-wash/60' : ''}`}>
                    <th scope="row" className="px-3 py-1.5 text-left font-normal">
                      <span className="font-medium">{latest.code}</span>
                      <span className="block text-xs leading-snug text-ink-soft">{latest.name}</span>
                    </th>
                    <td className="px-2 py-1.5 text-right whitespace-nowrap">
                      <span className={`tabular ${out ? 'font-semibold' : ''}`}>{num(latest.value)}</span>{' '}
                      <span className="text-xs text-ink-soft">{decimalComma(latest.unit)}</span>
                      {out && <span className="block text-xs font-medium text-ink">{flagText[latest.flag]}</span>}
                    </td>
                    <td className="tabular px-2 py-1.5 text-right whitespace-nowrap text-ink-soft">{previous ? num(previous.value) : '–'}</td>
                    <td className="px-2 py-1.5 text-xs"><Delta row={{ latest, previous }} /></td>
                    <td className="tabular px-3 py-1.5 text-xs whitespace-nowrap text-ink-soft">{decimalComma(latest.refRange)}</td>
                  </tr>
                )
              })}
            </tbody>
          </table>
        </div>
      )}
    </Panel>
  )
}
