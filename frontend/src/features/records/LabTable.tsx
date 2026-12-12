import type { Lab } from '../../api/types'
import { decimalComma, fmtNum } from '../../components/shared/format'
import { InlineStamp, formatDate } from '../../components/shared/Stamp'
import { useDocViewer } from './DocViewerContext'
import { FLAG_WORD, groupLabs, type LabSeries } from './labs'

function Trend({ s }: { s: LabSeries }) {
  if (!s.previous) return <span className="text-ink-soft">нема претходен</span>
  const d = s.latest.value - s.previous.value
  const word = Math.abs(d) < 1e-9 ? 'исто' : d > 0 ? 'нагоре' : 'надолу'
  const glyph = Math.abs(d) < 1e-9 ? '=' : d > 0 ? '↑' : '↓'
  return (
    <span className="text-ink-soft" title={`Претходно ${fmtNum(s.previous.value)} ${decimalComma(s.previous.unit)}, ${formatDate(s.previous.date)}`}>
      <span aria-hidden="true">{glyph} </span>
      <span className="sr-only">{word}, </span>од <span className="tabular">{fmtNum(s.previous.value)}</span>
    </span>
  )
}

const dot = (f: Lab['flag']) => f === 'high' ? 'bg-caution' : f === 'low' ? 'bg-stamp' : 'bg-ok'

/** Latest lab results with reference ranges, flags and the change from the previous panel. */
export function LabTable({ labs }: { labs: Lab[] }) {
  const { open } = useDocViewer()
  const series = groupLabs(labs)
  if (!series.length) return <p className="text-sm text-ink-soft">Нема лабораториски наоди во картонот.</p>
  return (
    <div className="relative overflow-x-auto rounded-[var(--radius-sheet)] border border-rule bg-sheet" role="region" aria-label="Лабораториски наоди" tabIndex={0}>
      <table className="w-full text-sm sm:min-w-[560px]">
        <caption className="sr-only">Лабораториски наоди</caption>
        <thead>
          <tr className="border-b border-rule text-left text-xs text-ink-soft">
            <th scope="col" className="px-4 py-2 font-medium">Анализа</th>
            <th scope="col" className="px-2 py-2 text-right font-medium">Вредност</th>
            <th scope="col" className="px-2 py-2 font-medium max-sm:hidden">Референтно</th>
            <th scope="col" className="px-2 py-2 font-medium max-sm:hidden">Оценка</th>
            <th scope="col" className="px-2 py-2 font-medium max-sm:hidden">Промена</th>
            <th scope="col" className="px-4 py-2 font-medium"><span className="sr-only">Извор</span></th>
          </tr>
        </thead>
        <tbody className="divide-y divide-rule/70">
          {series.map(s => (
            <tr key={s.code}>
              <th scope="row" className="px-4 py-2 text-left font-normal text-ink">
                {s.name}
                <span className="block text-xs text-ink-soft sm:hidden">Граници {decimalComma(s.latest.refRange)}{s.previous ? `, претходно ${fmtNum(s.previous.value)}` : ''}</span>
              </th>
              <td className="px-2 py-2 text-right align-top whitespace-nowrap"><span className="font-semibold tabular text-ink">{fmtNum(s.latest.value)}</span> <span className="text-xs text-ink-soft">{decimalComma(s.latest.unit)}</span>
                <span className="mt-0.5 flex items-center justify-end gap-1 text-xs text-ink sm:hidden"><span className={`inline-block size-2 rounded-full ${dot(s.latest.flag)}`} aria-hidden="true" />{FLAG_WORD[s.latest.flag]}</span>
              </td>
              <td className="px-2 py-2 whitespace-nowrap tabular text-ink-soft max-sm:hidden">{decimalComma(s.latest.refRange)}</td>
              <td className="px-2 py-2 whitespace-nowrap text-ink max-sm:hidden"><span className={`mr-1.5 inline-block size-2 rounded-full ${dot(s.latest.flag)}`} aria-hidden="true" />{FLAG_WORD[s.latest.flag]}</td>
              <td className="px-2 py-2 whitespace-nowrap max-sm:hidden"><Trend s={s} /></td>
              <td className="py-2 pr-4 text-right"><InlineStamp docId={s.latest.sourceDocId} onOpen={open} /></td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  )
}
