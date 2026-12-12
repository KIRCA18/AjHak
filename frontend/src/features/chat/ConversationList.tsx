import { useLocation, useNavigate } from 'react-router-dom'
import { useChat } from './ChatContext'

const day = (t: number) => new Date(t).toDateString()

function when(t: number): string {
  const d = new Date(t)
  const time = d.toLocaleTimeString('mk-MK', { hour: '2-digit', minute: '2-digit' })
  if (day(t) === day(Date.now())) return `Денес, ${time}`
  if (day(t) === day(Date.now() - 86_400_000)) return `Вчера, ${time}`
  return `${d.toLocaleDateString('mk-MK', { day: 'numeric', month: 'numeric', year: 'numeric' })}, ${time}`
}

/** "Нов разговор" plus the conversations kept in this browser, newest first. */
export function ConversationList({ inverse = false }: { inverse?: boolean }) {
  const { conversations, currentId, newConversation, openConversation } = useChat()
  const nav = useNavigate()
  const loc = useLocation()
  const toChat = () => { if (loc.pathname !== '/') nav({ pathname: '/', search: loc.search }) }

  return (
    <div className="min-w-0 max-w-full">
      <button type="button" onClick={() => { newConversation(); toChat() }}
        className={`du-btn du-btn-outline h-12 min-h-12 w-full justify-start gap-2.5 px-3 text-sm font-medium shadow-none ${inverse ? 'border-sheet/20 bg-sheet text-ink hover:border-sheet hover:bg-paper' : 'border-stamp/25 bg-stamp-wash text-stamp hover:border-stamp hover:bg-stamp-wash'}`}>
        <svg viewBox="0 0 16 16" className="size-4 shrink-0" aria-hidden="true">
          <path d="M8 3v10M3 8h10" fill="none" stroke="currentColor" strokeWidth="1.6" strokeLinecap="round" />
        </svg>
        Нов разговор
      </button>
      {conversations.length > 0 && (
        <ul className={`du-menu mt-5 w-full min-w-0 gap-1 p-0 text-sm ${inverse ? '[--du-menu-active-bg:var(--color-sheet)] [--du-menu-active-fg:var(--color-ink)]' : '[--du-menu-active-bg:var(--color-stamp-wash)] [--du-menu-active-fg:var(--color-stamp)]'}`} aria-label="Претходни разговори">
          {conversations.map(c => {
            const current = c.id === currentId && loc.pathname === '/'
            return (
              <li key={c.id} className="min-w-0 max-w-full">
                <button type="button" onClick={() => { openConversation(c.id); toChat() }} title={`${c.title}\n${when(c.updatedAt)}`}
                  aria-current={current ? 'true' : undefined}
                  className={`block min-h-11 w-full min-w-0 max-w-full overflow-hidden rounded-[var(--radius-control)] px-3 text-left text-sm ${current ? 'du-menu-active font-medium' : inverse ? 'text-paper/90 hover:bg-sheet/10' : 'text-ink hover:bg-paper'}`}>
                  <span className="block min-w-0 truncate">{c.title}</span>
                </button>
              </li>
            )
          })}
        </ul>
      )}
      {!conversations.length && <p className={`px-3 pt-6 text-xs leading-relaxed ${inverse ? 'text-paper/65' : 'text-ink-soft'}`}>Вашите разговори ќе се зачувуваат тука.</p>}
    </div>
  )
}
