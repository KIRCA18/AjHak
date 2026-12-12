import type { Lab } from '../../api/types'
import { decimalComma, fmtNum } from '../../components/shared/format'
import { FLAG_WORD, groupLabs } from './labs'

const dot = (f: Lab['flag']) => f === 'high' ? 'bg-caution' : 'bg-stamp'

/** Latest lab results with reference ranges; out-of-range values carry a flag. */
export function LabTable({ labs }: { labs: Lab[] }) {
  const series = groupLabs(labs)
  if (!series.length) return <p className="text-sm text-ink-soft">Нема лабораториски наоди во картонот.</p>
  return (
    <div className="relative overflow-x-auto rounded-[var(--radius-sheet)] border border-rule bg-sheet py-1" role="region" aria-label="Лабораториски наоди" tabIndex={0}>
      <table className="w-full text-sm">
        <caption className="sr-only">Лабораториски наоди</caption>
        <thead>
          <tr className="text-left text-xs text-ink-soft">
            <th scope="col" className="px-4 pt-2 pb-1 font-medium">Анализа</th>
            <th scope="col" className="px-2 pt-2 pb-1 text-right font-medium">Вредност</th>
            <th scope="col" className="px-4 pt-2 pb-1 font-medium max-sm:hidden">Референтно</th>
          </tr>
        </thead>
        <tbody>
          {series.map(s => (
            <tr key={s.code}>
              <th scope="row" className="px-4 py-2 text-left font-normal text-ink">{s.name}</th>
              <td className="px-2 py-2 text-right whitespace-nowrap">
                <span className="font-semibold tabular text-ink">{fmtNum(s.latest.value)}</span>{' '}
                <span className="text-xs text-ink-soft">{decimalComma(s.latest.unit)}</span>
                {s.latest.flag !== 'normal' && (
                  <span className="mt-0.5 flex items-center justify-end gap-1 text-xs text-ink">
                    <span className={`inline-block size-2 rounded-full ${dot(s.latest.flag)}`} aria-hidden="true" />{FLAG_WORD[s.latest.flag]}
                  </span>
                )}
              </td>
              <td className="px-4 py-2 whitespace-nowrap tabular text-ink-soft max-sm:hidden">{decimalComma(s.latest.refRange)}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  )
}
