import { useEffect, useRef, useState, type ReactNode } from 'react'
import { Link, useLocation } from 'react-router-dom'
import { fmtLongDate } from '../../components/shared/format'
import { Button } from '../../components/shared/Button'
import { Skeleton } from '../../components/shared/Spinner'
import { useChat } from '../../features/chat/ChatContext'
import { ConversationList } from '../../features/chat/ConversationList'
import { GlucoseCompact } from '../../features/glucose/GlucosePanel'
import { FactItem } from '../../features/memory/FactItem'
import { GROUPS } from '../../features/memory/MemoryRail'
import { useDocViewer } from '../../features/records/DocViewerContext'
import { usePatientData } from '../../features/records/PatientDataContext'

const STORE = 'vz.panel.v2'
/** Only glucose starts open; record sections and documents start folded (a used fact still opens its section). */
const OPEN_BY_DEFAULT = new Set(['glucose'])
const DOCS_SHOWN = 6

const prefersReducedMotion = () => window.matchMedia?.('(prefers-reduced-motion: reduce)').matches

function useSections() {
  const [state, setState] = useState<Record<string, boolean>>(() => {
    try { return JSON.parse(localStorage.getItem(STORE) ?? '{}') as Record<string, boolean> } catch { return {} }
  })
  useEffect(() => { try { localStorage.setItem(STORE, JSON.stringify(state)) } catch { /* ignore */ } }, [state])
  const isOpen = (id: string) => state[id] ?? OPEN_BY_DEFAULT.has(id)
  const toggle = (id: string) => setState(s => ({ ...s, [id]: !(s[id] ?? OPEN_BY_DEFAULT.has(id)) }))
  return { isOpen, toggle }
}

/** A collapsible section: a short header row with a chevron and an optional count. */
function Section({ id, title, count, open, onToggle, children }: {
  id: string; title: string; count?: number; open: boolean; onToggle: () => void; children: ReactNode
}) {
  return (
    <section aria-labelledby={`sp-${id}`}>
      <h2 id={`sp-${id}`}>
        <button type="button" onClick={onToggle} aria-expanded={open} aria-controls={`sp-${id}-body`}
          className="flex h-8 w-full items-center gap-1.5 rounded-[var(--radius-control)] px-2 text-left text-xs font-semibold text-ink-soft hover:text-ink">
          <svg viewBox="0 0 12 12" className={`size-3 shrink-0 transition-transform ${open ? 'rotate-90' : ''}`} aria-hidden="true">
            <path d="M4.5 2.5L8 6l-3.5 3.5" fill="none" stroke="currentColor" strokeWidth="1.5" strokeLinecap="round" strokeLinejoin="round" />
          </svg>
          <span className="flex-1">{title}</span>
          {count !== undefined && <span className="font-normal tabular">{count}</span>}
        </button>
      </h2>
      {open && <div id={`sp-${id}-body`} className="pb-2">{children}</div>}
    </section>
  )
}

function DocIcon() {
  return (
    <svg viewBox="0 0 16 16" className="size-4 shrink-0 text-ink-soft" aria-hidden="true">
      <path d="M4 1.75h5.25L12.5 5v9.25h-8.5z M9 1.75V5.25h3.5" fill="none" stroke="currentColor" strokeWidth="1.2" strokeLinejoin="round" />
    </svg>
  )
}

/**
 * The right-hand panel: glucose, what Vezilka knows about you and your documents, as compact sections that fold.
 * A section holding a fact the latest answer used opens by itself, so the stitch is always visible.
 */
export function SidePanel({ withHistory = false }: { withHistory?: boolean }) {
  const { profile, documents, loading, error, reload, docById } = usePatientData()
  const { activeFactIds, activeKey } = useChat()
  const { open } = useDocViewer()
  const { search } = useLocation()
  const { isOpen, toggle } = useSections()
  const root = useRef<HTMLDivElement>(null)

  useEffect(() => {
    if (!activeKey || !activeFactIds.length) return
    const t = setTimeout(() => root.current?.querySelector('[data-used]')
      ?.scrollIntoView({ block: 'nearest', behavior: prefersReducedMotion() ? 'auto' : 'smooth' }), 50)
    return () => clearTimeout(t)
  }, [activeKey, activeFactIds])

  const docs = [...documents].sort((a, b) => b.date.localeCompare(a.date))

  return (
    <div ref={root} className="space-y-1 px-2 py-3">
      {withHistory && (
        <Section id="history" title="Разговори" open={isOpen('history')} onToggle={() => toggle('history')}>
          <ConversationList />
        </Section>
      )}

      <Section id="glucose" title="Глукоза" open={isOpen('glucose')} onToggle={() => toggle('glucose')}>
        <GlucoseCompact />
      </Section>

      {loading && !profile && <div className="space-y-2 px-2 pt-2" aria-label="Се вчитува картонот"><Skeleton className="h-4 w-3/4" /><Skeleton className="h-4 w-2/3" /><Skeleton className="h-4 w-4/5" /></div>}
      {error && !profile && (
        <div className="space-y-2 px-2 pt-2 text-sm text-ink">
          <p>{error}</p>
          <Button size="sm" onClick={reload}>Обидете се повторно</Button>
        </div>
      )}

      {profile && GROUPS.map(g => {
        const facts = profile.facts.filter(f => f.kind === g.kind)
        if (!facts.length) return null
        const id = `facts-${g.kind}`
        const used = facts.some(f => activeFactIds.includes(f.id))
        return (
          <Section key={g.kind} id={id} title={g.title} count={facts.length} open={isOpen(id) || used} onToggle={() => toggle(id)}>
            <ul>
              {facts.map(f => (
                <FactItem key={f.id} dense fact={f} doc={docById(f.sourceDocId)} used={activeFactIds.includes(f.id)}
                  stitchKey={activeKey} onOpenDoc={open} />
              ))}
            </ul>
          </Section>
        )
      })}

      {docs.length > 0 && (
        <Section id="docs" title="Документи" count={docs.length} open={isOpen('docs')} onToggle={() => toggle('docs')}>
          <ul>
            {docs.slice(0, DOCS_SHOWN).map(d => (
              <li key={d.id}>
                <button type="button" onClick={() => open(d.id)} title={`${d.typeLabel}, ${fmtLongDate(d.date)}`}
                  className="flex h-8 w-full items-center gap-2 rounded-[var(--radius-control)] px-2 text-left text-sm text-ink hover:bg-paper hover:text-stamp">
                  <DocIcon />
                  <span className="min-w-0 flex-1 truncate">{d.title}</span>
                </button>
              </li>
            ))}
          </ul>
          {docs.length > DOCS_SHOWN && (
            <Link to={{ pathname: '/karton', search }} className="mt-1 block px-2 text-sm font-medium text-stamp underline-offset-4 hover:underline">
              Сите документи
            </Link>
          )}
        </Section>
      )}
    </div>
  )
}
