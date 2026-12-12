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
  const { docById } = usePatientData()
  const layout = useLayout()
  const demo = useDemo()
  const streaming = msg.status === 'streaming'
  const answer = msg.final
  const stripped = msg.validation && msg.validation.action !== 'ok' ? msg.validation : null
  const drugFocused = Boolean(msg.drugCheck && (!msg.meta || msg.meta.intent === 'drug') && !msg.emergency)
  const prose = msg.text && (
    <AnswerMarkdown text={msg.text} citations={msg.citations} onOpenDoc={open}
      className={`text-ink ${streaming ? 'vz-caret' : ''}`} />
  )
  const sources = msg.status === 'done' && msg.citations.length > 0 && (
    <ul className="mt-4 flex flex-wrap gap-1.5 font-sans" aria-label="Извори од вашиот картон">
      {msg.citations.map(c => (
        <li key={c.docId}><SourceStamp docId={c.docId} typeLabel={c.typeLabel} date={c.date} onOpen={open} /></li>
      ))}
    </ul>
  )
  const playback = msg.status === 'done' && msg.text && (
    <div className="mt-3 flex flex-wrap items-center gap-2 font-sans">
      <ReadAloud text={msg.text} />
      {demo && (answer || msg.meta) && (
        <span className="ml-auto rounded-[var(--radius-stamp)] border border-rule px-1.5 py-0.5 text-xs text-ink-soft">
          {providerLabel((answer ?? msg.meta)!.provider, (answer ?? msg.meta)!.model)}{answer?.fallback && answer.provider !== 'scripted' ? ', резервен' : ''}
          {answer && answer.provider !== 'rules' ? <span className="tabular">, {fmt1(answer.latencyMs / 1000)} s</span> : null}
        </span>
      )}
    </div>
  )

  return (
    <article aria-label="Одговор од Везилка" aria-busy={msg.status === 'thinking' || streaming}
      className="min-h-[5.5rem] rounded-[var(--radius-sheet)] border border-rule bg-sheet px-4 py-4 sm:px-6 sm:py-5">
      {msg.emergency && <EmergencyNote payload={msg.emergency} />}
      {msg.drugCheck && <div className="mb-2"><DrugCheckCard result={msg.drugCheck} /></div>}
      {drugFocused && (msg.status === 'thinking' || streaming)
        ? <Thinking text="Се подготвува дополнителното објаснување" />
        : msg.status === 'thinking' && <Thinking />}

      {!drugFocused && prose && <div className={msg.drugCheck ? 'mt-4' : undefined}>{prose}</div>}

      {msg.status === 'error' && (
        <div className="mt-1 flex flex-wrap items-center justify-between gap-3 rounded-[var(--radius-control)] bg-paper p-3 font-sans">
          <div role="alert" className="min-w-0">
            <p className="text-sm font-semibold text-ink">Одговорот е недостапен</p>
            {msg.error && <p className="mt-0.5 text-sm text-ink-soft">{msg.error}</p>}
          </div>
          <Button variant="secondary" size="sm" onClick={() => retry(msg.id)} disabled={busy}>Обидете се повторно</Button>
        </div>
      )}

      {stripped && (
        <div className="mt-3 flex flex-wrap items-center gap-2 rounded-[var(--radius-control)] bg-stamp-wash/60 px-3 py-2 font-sans text-xs text-ink">
          <svg viewBox="0 0 16 16" className="size-4 shrink-0 text-stamp" aria-hidden="true"><path d="M8 1.5l5.5 2v4c0 3.2-2.3 5.8-5.5 7-3.2-1.2-5.5-3.8-5.5-7v-4z" fill="none" stroke="currentColor" strokeWidth="1.4" /><path d="M5.5 8l1.8 1.8L10.8 6" fill="none" stroke="currentColor" strokeWidth="1.5" strokeLinecap="round" strokeLinejoin="round" /></svg>
          <span>Отстранет е дел што се коси со вашиот картон</span>
          {stripped.violations.filter(v => v.sourceDocId).slice(0, 1).map(v => {
            const doc = docById(v.sourceDocId)
            return <SourceStamp key={v.factId + v.term} docId={v.sourceDocId!} typeLabel={doc?.typeLabel} date={doc?.date} onOpen={open} />
          })}
        </div>
      )}

      {drugFocused && msg.status === 'done' && msg.text && (
        <details className="du-collapse du-collapse-arrow rounded-[var(--radius-control)]">
          <summary className="du-collapse-title min-h-11 py-2.5 pl-3 pr-9 font-sans text-sm font-medium text-stamp hover:bg-stamp-wash/50 focus-visible:outline-offset-[-3px]">
            Дополнително објаснување
          </summary>
          <div className="du-collapse-content px-3 pt-1">
            {prose}
            {sources}
            {playback}
          </div>
        </details>
      )}

      {!drugFocused && sources}
      {msg.status === 'done' && layout === 'mobile' && <UsedFactsStrip factIds={msg.usedFactIds} />}
      {!drugFocused && playback}
    </article>
  )
}
