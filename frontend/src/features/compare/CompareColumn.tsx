import { fmt1, providerLabel } from '../../components/shared/format'
import type { ChatMode, DrugCheckResult, Fact, ValidationReport } from '../../api/types'
import { AnswerMarkdown } from '../../components/shared/AnswerMarkdown'
import { SourceStamp, docLabel } from '../../components/shared/Stamp'
import type { StreamState } from './useChatStream'
import { cleanFactLabel } from '../drug/drugModel'

const TAG = /\[((?:D|U)\d+)\]/g
const secs = (ms: number) => `${fmt1(ms / 1000)} s`

function ModelBadge({ s }: { s: StreamState }) {
  const provider = s.final?.provider ?? s.meta?.provider
  const model = s.final?.model ?? s.meta?.model
  if (!provider) return <span className="text-base text-ink-soft">{s.status === 'streaming' ? 'Се поврзува…' : ''}</span>
  return (
    <span className="inline-flex flex-wrap items-center gap-x-2 text-base text-ink-soft">
      <span className="rounded-[var(--radius-stamp)] border border-rule bg-sheet px-2 py-0.5 font-medium text-ink">{providerLabel(provider, model)}</span>
      {s.latencyMs !== null && <span className="tabular">{secs(s.latencyMs)}</span>}
      {s.final?.fallback && provider !== 'scripted' && <span>резервен одговор</span>}
    </span>
  )
}

const drugHeadline: Record<DrugCheckResult['status'], string> = {
  avoid: 'Не се препорачува за вас',
  caution: 'Само по совет од лекар',
  ok: 'Нема пронајдена пречка во картонот',
  unknown: 'Лекот не е во базата',
}
function DrugSummary({ d }: { d: DrugCheckResult }) {
  const name = d.product?.brand ?? d.query
  return (
    <div className={`rounded-[var(--radius-control)] border-l-4 px-4 py-3 ${d.status === 'ok' ? 'border-ok bg-ok-wash' : 'border-caution bg-caution-wash'}`}>
      <p className="text-lg font-semibold">{name}: {drugHeadline[d.status]}</p>
      {d.findings.length > 0 && (
        <ul className="mt-1 space-y-0.5 text-base">
          {d.findings.slice(0, 3).map(f => (
            <li key={f.ruleId}>{f.title}{f.patientFact.label ? <span className="text-ink-soft">, поради: {cleanFactLabel(f.patientFact.label)}</span> : null}{f.patientFact.sourceDocId && <span className="text-ink-soft"> ({docLabel(f.patientFact.sourceDocId)})</span>}</li>
          ))}
        </ul>
      )}
      {d.alternatives.length > 0 && <p className="mt-1 text-base text-ink-soft">Побезбедна опција: {d.alternatives.map(a => a.brand).join(', ')}</p>}
    </div>
  )
}

function ValidationNote({ v, facts }: { v: ValidationReport; facts: Fact[] }) {
  if (v.action === 'ok') return <p className="text-base text-ink-soft">Проверено со картонот: нема тврдења што се косат со вашите дијагнози и операции.</p>
  const terms = [...new Set(v.violations.map(x => `„${x.term}“`))].join(', ')
  const why = v.violations.map(x => facts.find(f => f.id === x.factId)?.label).filter(Boolean)[0]
  return (
    <p className="text-base">
      <span className="font-semibold">Проверката го поправи одговорот.</span>{' '}
      Првата верзија спомна {terms}{why ? `, што е исклучено: ${why}` : ''}.{' '}
      {v.action === 'regenerated' ? 'Одговорот е составен повторно.' : 'Тој дел е отстранет.'}
    </p>
  )
}

export function CompareColumn({ mode, title, subtitle, s, facts, onOpenDoc }: {
  mode: ChatMode; title: string; subtitle: string; s: StreamState; facts: Fact[]; onOpenDoc: (id: string) => void
}) {
  const grounded = mode === 'grounded'
  const cited = grounded ? [...new Set([...s.text.matchAll(TAG)].map(m => m[1]))] : []
  const citeById = new Map(s.citations.map(c => [c.docId, c]))
  const used = grounded ? (s.final?.usedFactIds ?? []).map(id => facts.find(f => f.id === id)).filter((f): f is Fact => !!f) : []
  // The baseline never shows stamps: strip any tags a generic model might echo.
  const text = grounded ? s.text : s.text.replace(TAG, '')

  return (
    <section aria-labelledby={`col-${mode}`} aria-busy={s.status === 'streaming'}
      className={`flex min-w-0 flex-col rounded-[var(--radius-sheet)] border lg:min-h-0 ${grounded ? 'border-stamp/40 bg-sheet' : 'border-rule bg-paper'}`}>
      <header className={`shrink-0 border-b px-4 py-4 sm:px-6 ${grounded ? 'border-stamp/30 bg-stamp-wash' : 'border-rule'}`}>
        <h2 id={`col-${mode}`} className={`text-2xl leading-tight font-semibold ${grounded ? 'text-stamp' : ''}`}>{title}</h2>
        <p className="mt-0.5 text-base text-ink-soft">{subtitle}</p>
        <div className="mt-2"><ModelBadge s={s} /></div>
      </header>

      <div className="min-w-0 px-4 py-5 sm:px-6 lg:min-h-0 lg:flex-1 lg:overflow-y-auto" aria-live="off">
        {s.status === 'idle' && <p className="text-lg text-ink-soft">Поставете прашање погоре за да ги споредите одговорите.</p>}

        {s.emergency && (
          <div className="mb-4 rounded-[var(--radius-control)] bg-alarm px-4 py-3 text-sheet">
            <p className="text-xl font-semibold">{s.emergency.title}</p>
            <p className="text-base">Препознаен е итен знак пред да се праша моделот. Повикајте 194 или 112.</p>
          </div>
        )}
        {grounded && s.drugCheck && <div className="mb-4"><DrugSummary d={s.drugCheck} /></div>}

        {text && (
          <AnswerMarkdown
            text={text}
            citations={grounded ? s.citations : []}
            onOpenDoc={grounded ? onOpenDoc : undefined}
            className={`text-[1.3rem] ${s.status === 'streaming' ? 'vz-streaming' : ''}`}
          />
        )}
        {s.status === 'streaming' && !text && !s.emergency && <p className="vz-caret text-lg text-ink-soft">Пишува</p>}
        {s.error && <p role="alert" className="mt-3 text-lg text-alarm">{s.error}</p>}

        {grounded && s.status === 'done' && (
          <div className="mt-6 grid gap-4 border-t border-rule pt-4">
            {cited.length > 0 && (
              <div>
                <h3 className="text-base font-semibold">Извори од картонот</h3>
                <div className="mt-1.5 flex flex-wrap gap-2 [&_button]:text-sm">
                  {cited.map(id => {
                    const c = citeById.get(id)
                    return <SourceStamp key={id} docId={id} typeLabel={c?.typeLabel} date={c?.date} onOpen={onOpenDoc} />
                  })}
                </div>
              </div>
            )}
            {used.length > 0 && (
              <div>
                <h3 className="text-base font-semibold">Користено од клиничката меморија</h3>
                <ul className="mt-1.5 space-y-1">
                  {used.map(f => (
                    <li key={f.id} className="border-l-2 border-dashed border-thread pl-3 text-base">
                      {f.label}{f.sourceDocId && <span className="text-ink-soft">, {docLabel(f.sourceDocId)}</span>}
                    </li>
                  ))}
                </ul>
              </div>
            )}
            {s.validation && <ValidationNote v={s.validation} facts={facts} />}
          </div>
        )}
      </div>
    </section>
  )
}
