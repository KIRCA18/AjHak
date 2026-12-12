import { useEffect, useRef } from 'react'
import { usePatientData } from '../records/PatientDataContext'
import { AssistantMessage } from './AssistantMessage'
import { useChat } from './ChatContext'
import { Composer } from './Composer'
import { InsightMessage } from './InsightMessage'
import { Suggestions } from './Suggestions'
import { VezilkaMark } from '../../pages/patient/VezilkaMark'

function greeting(): string {
  const h = new Date().getHours()
  return h < 11 ? 'Добро утро' : h < 18 ? 'Добар ден' : 'Добра вечер'
}

function EmptyState() {
  const { profile } = usePatientData()
  const { send } = useChat()
  const first = profile?.fullName.split(' ')[0]
  // Vertical spacing follows the viewport height, with no bottom padding, so the welcome never scrolls when it fits.
  return (
    <div className="vz-welcome mx-auto w-full max-w-xl pt-[clamp(0.5rem,12vh_-_3.5rem,4rem)]">
      <div className="mb-[clamp(1rem,4vh,1.75rem)] inline-flex size-14 items-center justify-center rounded-[var(--radius-sheet)] bg-sheet ring-1 ring-rule/60"><VezilkaMark className="size-9" /></div>
      <h1 className="text-2xl font-semibold leading-tight tracking-tight text-ink sm:text-3xl">{greeting()}{first ? <>,<br /><span className="text-stamp">{first}.</span></> : '.'}</h1>
      <div className="mt-[clamp(1.25rem,5vh,2.5rem)]"><Suggestions onPick={send} /></div>
    </div>
  )
}

/** The conversation column: messages scroll, the composer stays put. */
export function ChatView() {
  const { messages } = useChat()
  const scroller = useRef<HTMLDivElement>(null)
  const stick = useRef(true)
  const lastCount = useRef(0)

  useEffect(() => {
    const el = scroller.current
    if (!el) return
    const added = messages.length > lastCount.current
    lastCount.current = messages.length
    if (added || stick.current) el.scrollTop = el.scrollHeight
  }, [messages])

  return (
    <div className="flex h-full min-h-0 flex-col">
      <div ref={scroller} className="vz-scroll relative min-h-0 flex-1 overflow-y-auto"
        onScroll={e => { const el = e.currentTarget; stick.current = el.scrollHeight - el.scrollTop - el.clientHeight < 96 }}>
        <div className="mx-auto w-full max-w-3xl space-y-4 px-4 py-5 md:px-6" aria-live="polite" aria-relevant="additions">
          {messages.length === 0 && <EmptyState />}
          {messages.map(m => {
            if (m.kind === 'user') return (
              <div key={m.id} className="flex justify-end">
                <p className="max-w-[85%] whitespace-pre-wrap rounded-[var(--radius-sheet)] rounded-br-[var(--radius-stamp)] bg-stamp-wash px-4 py-2.5 text-base text-ink">{m.text}</p>
              </div>
            )
            if (m.kind === 'insight') return <InsightMessage key={m.id} insight={m.insight} />
            return <AssistantMessage key={m.id} msg={m} />
          })}
        </div>
      </div>
      <div className="shrink-0 bg-paper px-3 pt-3 md:px-8">
        <div className="mx-auto max-w-3xl"><Composer /></div>
      </div>
    </div>
  )
}
