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
export function ConversationList() {
  const { conversations, currentId, newConversation, openConversation } = useChat()
  const nav = useNavigate()
  const loc = useLocation()
  const toChat = () => { if (loc.pathname !== '/') nav({ pathname: '/', search: loc.search }) }

  return (
    <div>
      <button type="button" onClick={() => { newConversation(); toChat() }}
        className="flex h-9 w-full items-center gap-2 rounded-[var(--radius-control)] px-2 text-sm font-medium text-ink hover:bg-stamp-wash hover:text-stamp">
        <svg viewBox="0 0 16 16" className="size-4 shrink-0" aria-hidden="true">
          <path d="M8 3v10M3 8h10" fill="none" stroke="currentColor" strokeWidth="1.6" strokeLinecap="round" />
        </svg>
        Нов разговор
      </button>
      {conversations.length > 0 && (
        <ul className="mt-2 space-y-px" aria-label="Претходни разговори">
          {conversations.map(c => {
            const current = c.id === currentId && loc.pathname === '/'
            return (
              <li key={c.id}>
                <button type="button" onClick={() => { openConversation(c.id); toChat() }} title={when(c.updatedAt)}
                  aria-current={current ? 'true' : undefined}
                  className={`block h-8 w-full truncate rounded-[var(--radius-control)] px-2 text-left text-sm ${current ? 'bg-stamp-wash font-medium text-stamp' : 'text-ink hover:bg-paper'}`}>
                  {c.title}
                </button>
              </li>
            )
          })}
        </ul>
      )}
    </div>
  )
}
