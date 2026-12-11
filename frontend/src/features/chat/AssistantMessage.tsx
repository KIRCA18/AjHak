import type { EmergencyPayload } from '../../api/types'
import { AnswerMarkdown } from '../../components/shared/AnswerMarkdown'
import { Button } from '../../components/shared/Button'
import { SourceStamp } from '../../components/shared/Stamp'
import { fmt1, providerLabel } from '../../components/shared/format'
import { useLayout } from '../../components/shared/useMediaQuery'
import { DrugCheckCard } from '../drug/DrugCheckCard'
import { useEmergency } from '../emergency/EmergencyContext'
import { UsedFactsStrip } from '../memory/UsedFactsStrip'
import { useDocViewer } from '../records/DocViewerContext'
import { usePatientData } from '../records/PatientDataContext'
import { useChat, type AssistantMsg } from './ChatContext'
import { ReadAloud } from './ReadAloud'
import { useDemo } from './speech'

export function Thinking({ text = 'Ги проверувам вашиот картон и терапија' }: { text?: string }) {
  return (
    <p className="flex items-center gap-2 py-1 font-sans text-sm text-ink-soft" role="status">
      {text}
      <span className="vz-dots inline-flex gap-0.5" aria-hidden="true">
        <span className="size-1 rounded-full bg-stamp" /><span className="size-1 rounded-full bg-stamp" /><span className="size-1 rounded-full bg-stamp" />
      </span>
    </p>
  )
}

function EmergencyNote({ payload }: { payload: EmergencyPayload }) {
  const { reopen } = useEmergency()
  return (
    <div className="mb-3 flex flex-wrap items-center gap-3 rounded-[var(--radius-control)] border-l-4 border-alarm bg-alarm-wash px-3 py-2.5 font-sans">
      <p className="min-w-0 flex-1 text-sm text-ink"><span className="font-semibold">{payload.title}.</span> Повикајте 194 ако симптомите траат.</p>
      <Button size="sm" variant="secondary" onClick={() => reopen(payload)}>Отвори ги упатствата</Button>
    </div>
  )
}

/** One assistant answer on a white sheet in the serif "explanation voice". */
export function AssistantMessage({ msg }: { msg: AssistantMsg }) {
  const { open } = useDocViewer()
  const { retry, busy } = useChat()
  const { profile, docById } = usePatientData()
  const layout = useLayout()
  const demo = useDemo()
  const streaming = msg.status === 'streaming'
  const answer = msg.final
  const stripped = msg.validation && msg.validation.action !== 'ok' ? msg.validation : null

  return (
    <article aria-label="Одговор од Везилка" aria-busy={msg.status === 'thinking' || streaming}
      className="min-h-[5.5rem] rounded-[var(--radius-sheet)] border border-rule bg-sheet px-4 py-4 sm:px-6 sm:py-5">
      {msg.emergency && <EmergencyNote payload={msg.emergency} />}
      {msg.drugCheck && <div className="mb-4"><DrugCheckCard result={msg.drugCheck} /></div>}
      {msg.status === 'thinking' && <Thinking />}

      {msg.text && (
        <AnswerMarkdown text={msg.text} citations={msg.citations} onOpenDoc={open}
          className={`text-ink ${streaming ? 'vz-caret' : ''}`} />
      )}

      {msg.status === 'error' && (
        <div role="alert" className="mt-1 flex flex-wrap items-center gap-3 font-sans">
          <p className="text-sm text-ink">{msg.error ?? 'Нешто тргна наопаку.'}</p>
          <Button size="sm" onClick={() => retry(msg.id)} disabled={busy}>Обидете се повторно</Button>
        </div>
      )}

      {stripped && (
        <div className="mt-3 flex flex-wrap items-center gap-2 rounded-[var(--radius-control)] bg-stamp-wash/60 px-3 py-2 font-sans text-xs text-ink">
          <svg viewBox="0 0 16 16" className="size-4 shrink-0 text-stamp" aria-hidden="true"><path d="M8 1.5l5.5 2v4c0 3.2-2.3 5.8-5.5 7-3.2-1.2-5.5-3.8-5.5-7v-4z" fill="none" stroke="currentColor" strokeWidth="1.4" /><path d="M5.5 8l1.8 1.8L10.8 6" fill="none" stroke="currentColor" strokeWidth="1.5" strokeLinecap="round" strokeLinejoin="round" /></svg>
          <span>Одговорот е проверен против вашиот картон: исклучена состојба отстранета</span>
          {stripped.violations.filter(v => v.sourceDocId).slice(0, 2).map(v => {
            const doc = docById(v.sourceDocId)
            const fact = profile?.facts.find(f => f.id === v.factId)
            return <span key={v.factId + v.term} className="inline-flex items-center gap-1.5">
              {fact && <span className="text-ink-soft">{fact.label}</span>}
              <SourceStamp docId={v.sourceDocId!} typeLabel={doc?.typeLabel} date={doc?.date} onOpen={open} />
            </span>
          })}
        </div>
      )}

      {msg.status === 'done' && msg.citations.length > 0 && (
        <div className="mt-4 border-t border-rule pt-3 font-sans">
          <p className="mb-1.5 text-xs text-ink-soft">Извори од вашиот картон</p>
          <ul className="flex flex-wrap gap-1.5">
            {msg.citations.map(c => (
              <li key={c.docId}><SourceStamp docId={c.docId} typeLabel={c.typeLabel} date={c.date} onOpen={open} /></li>
            ))}
          </ul>
        </div>
      )}

      {msg.status === 'done' && layout === 'mobile' && <UsedFactsStrip factIds={msg.usedFactIds} />}

      {msg.status === 'done' && msg.text && (
        <div className="mt-3 flex flex-wrap items-center gap-2 font-sans">
          <ReadAloud text={msg.text} />
          {demo && (answer || msg.meta) && (
            <span className="ml-auto rounded-[var(--radius-stamp)] border border-rule px-1.5 py-0.5 text-xs text-ink-soft">
              {providerLabel((answer ?? msg.meta)!.provider, (answer ?? msg.meta)!.model)}{answer?.fallback && answer.provider !== 'scripted' ? ', резервен' : ''}
              {answer && answer.provider !== 'rules' ? <span className="tabular">, {fmt1(answer.latencyMs / 1000)} s</span> : null}
            </span>
          )}
        </div>
      )}
    </article>
  )
}
