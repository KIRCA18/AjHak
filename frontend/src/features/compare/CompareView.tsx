import { useEffect, useRef, useState, type FormEvent } from 'react'
import { api } from '../../api/client'
import type { Fact } from '../../api/types'
import { DocumentSheet } from '../../components/shared/DocumentSheet'
import { CompareColumn } from './CompareColumn'
import { useChatStream } from './useChatStream'

export const COMPARE_PROMPTS = [
  { label: 'Болка во стомакот', prompt: 'Ме боли стомакот долу десно, што може да е?' },
  { label: 'Бруфен за главоболка', prompt: 'Ме боли главата, може ли да земам Бруфен?' },
  { label: 'Последни наоди', prompt: 'Објаснете ми ги последните наоди од крв.' },
]

/** Full-screen, projector-friendly side-by-side: generic model vs. Vezilka grounded in the record. */
export function CompareView({ onClose }: { onClose: () => void }) {
  const [prompt, setPrompt] = useState(COMPARE_PROMPTS[0].prompt)
  const [asked, setAsked] = useState<string | null>(null)
  const [facts, setFacts] = useState<Fact[]>([])
  const [docId, setDocId] = useState<string | null>(null)
  const baseline = useChatStream('baseline')
  const grounded = useChatStream('grounded')
  const root = useRef<HTMLDivElement>(null)
  const input = useRef<HTMLInputElement>(null)
  const docOpen = useRef(false)
  docOpen.current = docId !== null

  useEffect(() => { api.patient().then(p => setFacts(p.facts)).catch(() => undefined) }, [])
  useEffect(() => {
    const before = document.activeElement as HTMLElement | null
    input.current?.focus()
    const onKey = (e: KeyboardEvent) => { if (e.key === 'Escape' && !docOpen.current && !e.defaultPrevented) onClose() }
    window.addEventListener('keydown', onKey)
    const overflow = document.body.style.overflow
    document.body.style.overflow = 'hidden'
    return () => { window.removeEventListener('keydown', onKey); document.body.style.overflow = overflow; before?.focus?.() }
  }, [onClose])

  const run = (text: string) => {
    const q = text.trim()
    if (!q) return
    setPrompt(q); setAsked(q)
    void baseline.ask(q)
    void grounded.ask(q)
  }
  const submit = (e: FormEvent) => { e.preventDefault(); run(prompt) }
  const busy = baseline.state.status === 'streaming' || grounded.state.status === 'streaming'

  return (
    <div ref={root} role="dialog" aria-modal="true" aria-labelledby="compare-title"
      className="fixed inset-0 z-30 flex flex-col overflow-y-auto bg-paper text-ink lg:overflow-hidden">
      <header className="shrink-0 border-b border-rule bg-sheet px-4 py-4 sm:px-6 lg:px-10">
        <div className="flex flex-wrap items-baseline gap-x-4 gap-y-1">
          <h1 id="compare-title" className="text-xl font-semibold sm:text-2xl">Исто прашање, два одговора</h1>
          <p className="text-base text-ink-soft sm:text-lg">Лево без картон, десно со клиничката меморија на пациентот.</p>
          <button type="button" onClick={onClose}
            className="ml-auto rounded-[var(--radius-control)] border border-rule px-4 py-2 text-base hover:bg-stamp-wash">
            Затвори
          </button>
        </div>
        <form onSubmit={submit} className="mt-3 flex flex-wrap gap-3">
          <label htmlFor="compare-prompt" className="sr-only">Прашање на пациентот</label>
          <input
            id="compare-prompt"
            ref={input}
            value={prompt}
            onChange={e => setPrompt(e.target.value)}
            className="w-full min-w-0 flex-auto rounded-[var(--radius-control)] border border-rule bg-paper px-4 py-3 font-serif text-base outline-none focus:border-stamp sm:w-auto sm:flex-1 sm:text-xl"
          />
          <button type="submit" disabled={!prompt.trim()}
            className="rounded-[var(--radius-control)] bg-stamp px-6 py-3 text-lg font-medium text-sheet hover:bg-stamp/90 disabled:opacity-50">
            {busy ? 'Прашај повторно' : 'Прашај ги двата'}
          </button>
        </form>
        <div className="mt-3 flex flex-wrap gap-2" aria-label="Брзи прашања">
          {COMPARE_PROMPTS.map(p => (
            <button key={p.label} type="button" onClick={() => run(p.prompt)}
              aria-pressed={asked === p.prompt}
              className={`rounded-full border px-4 py-1.5 text-base transition-colors ${
                asked === p.prompt ? 'border-stamp bg-stamp-wash text-stamp' : 'border-rule bg-sheet hover:border-stamp/40'
              }`}>
              {p.label}
            </button>
          ))}
        </div>
      </header>

      <div className="grid min-w-0 shrink-0 grid-cols-1 gap-5 px-4 py-5 sm:px-6 lg:min-h-0 lg:flex-1 lg:grid-cols-2 lg:overflow-hidden lg:px-10">
        <CompareColumn mode="baseline" title="Општ модел без вашиот картон" subtitle="Не знае ништо за пациентот. Без проверки."
          s={baseline.state} facts={facts} onOpenDoc={setDocId} />
        <CompareColumn mode="grounded" title="Везилка со клиничка меморија" subtitle="Картон, проверка на лекови и проверка на одговорот."
          s={grounded.state} facts={facts} onOpenDoc={setDocId} />
      </div>

      <DocumentSheet docId={docId} onClose={() => setDocId(null)} />
    </div>
  )
}
