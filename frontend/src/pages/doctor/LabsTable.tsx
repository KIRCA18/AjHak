import { useState } from 'react'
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

export function LabsTable({ labs, onOpenDoc }: { labs: Lab[]; onOpenDoc: (id: string) => void }) {
  const [all, setAll] = useState(false)
  const rows = groupLabs(labs)
  const flagged = rows.filter(r => r.latest.flag !== 'normal')
  const shown = all || !flagged.length ? rows : flagged
  const latestDate = rows.reduce((m, r) => (r.latest.date > m ? r.latest.date : m), '')
  const latestDoc = rows.find(r => r.latest.date === latestDate)?.latest.sourceDocId
  const prevDate = rows.reduce((m, r) => (r.previous && r.previous.date > m ? r.previous.date : m), '')

  return (
    <Panel
      title={flagged.length && !all ? 'Наоди надвор од опсег' : 'Лабораториски наоди'}
      id="labs-title"
      actions={latestDoc && <SourceStamp docId={latestDoc} date={latestDate} onOpen={onOpenDoc} />}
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
                <th scope="col" className="px-2 py-1.5 text-right font-medium">Сега</th>
                <th scope="col" className="px-2 py-1.5 text-right font-medium" title={prevDate ? formatDate(prevDate) : undefined}>Претходно</th>
                <th scope="col" className="px-3 py-1.5 font-medium">Референтно</th>
              </tr>
            </thead>
            <tbody>
              {shown.map(({ latest, previous }) => {
                const out = latest.flag !== 'normal'
                return (
                  <tr key={latest.code}>
                    <th scope="row" className="px-3 py-1.5 text-left font-normal" title={latest.code}>{latest.name}</th>
                    <td className="px-2 py-1.5 text-right whitespace-nowrap">
                      <span className={`tabular ${out ? 'font-semibold' : ''}`}>{num(latest.value)}</span>{' '}
                      <span className="text-xs text-ink-soft">{decimalComma(latest.unit)}</span>
                      {out && <span className="block text-xs font-medium text-caution">{flagText[latest.flag]}</span>}
                    </td>
                    <td className="tabular px-2 py-1.5 text-right whitespace-nowrap text-ink-soft">{previous ? num(previous.value) : '–'}</td>
                    <td className="tabular px-3 py-1.5 text-xs whitespace-nowrap text-ink-soft">{decimalComma(latest.refRange)}</td>
                  </tr>
                )
              })}
            </tbody>
          </table>
          {flagged.length > 0 && flagged.length < rows.length && (
            <button type="button" onClick={() => setAll(a => !a)} className="mx-3 mt-2 text-sm font-medium text-stamp underline-offset-4 hover:underline">
              {all ? 'Само надвор од опсег' : `Сите анализи (${rows.length})`}
            </button>
          )}
        </div>
      )}
    </Panel>
  )
}
