import { useEffect, useRef, useState, type ReactNode } from 'react'
import { Link, useLocation } from 'react-router-dom'
import { useChat } from '../../features/chat/ChatContext'
import { usePatientData } from '../../features/records/PatientDataContext'
import { useLiveConnected } from '../../lib/useLive'

const LARGE = 'vz.largeText'

/** "Поголем текст": scales the whole app (see html.vz-large in index.css) and is remembered in this browser. */
function useLargeText(): [boolean, (v: boolean) => void] {
  const [on, setOn] = useState(() => { try { return localStorage.getItem(LARGE) === '1' } catch { return false } })
  useEffect(() => {
    document.documentElement.classList.toggle('vz-large', on)
    try { localStorage.setItem(LARGE, on ? '1' : '0') } catch { /* ignore */ }
  }, [on])
  return [on, setOn]
}

const initials = (name: string) => name.split(/\s+/).filter(Boolean).slice(0, 2).map(w => w[0]).join('').toUpperCase()

const item = 'flex h-9 w-full items-center gap-2 rounded-[var(--radius-control)] px-2.5 text-left text-sm text-ink hover:bg-paper hover:text-stamp'

function Chevron({ open }: { open: boolean }) {
  return (
    <svg viewBox="0 0 12 12" className={`ml-auto size-3 shrink-0 text-ink-soft transition-transform md:rotate-180 ${open ? 'rotate-90' : ''}`} aria-hidden="true">
      <path d="M4.5 2.5L8 6l-3.5 3.5" fill="none" stroke="currentColor" strokeWidth="1.5" strokeLinecap="round" strokeLinejoin="round" />
    </svg>
  )
}

/** A menu row with a submenu: flies out to the left on wider screens, opens in place on phones. */
function Submenu({ id, label, open, onOpen, onToggle, children }: {
  id: string; label: string; open: boolean; onOpen: () => void; onToggle: () => void; children: ReactNode
}) {
  return (
    <li className="relative" onPointerEnter={e => { if (e.pointerType === 'mouse') onOpen() }}>
      <button type="button" onClick={onToggle} aria-expanded={open} aria-controls={`um-${id}`} className={`${item} ${open ? 'bg-paper' : ''}`}>
        {label}
        <Chevron open={open} />
      </button>
      {open && (
        <ul id={`um-${id}`}
          className="space-y-px pb-1 pl-3 md:absolute md:right-full md:top-0 md:mr-1 md:w-60 md:rounded-[var(--radius-sheet)] md:bg-sheet md:p-1.5 md:shadow-[0_8px_24px_rgba(20,24,60,0.14),0_0_0_1px_var(--color-rule)]">
          {children}
        </ul>
      )}
    </li>
  )
}

function Switch({ on }: { on: boolean }) {
  return (
    <span aria-hidden="true" className={`ml-auto flex h-5 w-9 shrink-0 items-center rounded-full p-0.5 transition-colors ${on ? 'bg-stamp' : 'bg-rule'}`}>
      <span className={`size-4 rounded-full bg-sheet transition-transform ${on ? 'translate-x-4' : ''}`} />
    </span>
  )
}

/**
 * The avatar at the right of the header. Hovering (or tapping) opens the menu: who is signed in and whether live
 * data is arriving, settings, and the drug register.
 */
export function UserMenu({ compact }: { compact: boolean }) {
  const { profile } = usePatientData()
  const { clearHistory, conversations } = useChat()
  const live = useLiveConnected()
  const { search } = useLocation()
  const [open, setOpen] = useState(false)
  const [sub, setSub] = useState<string | null>(null)
  const [confirmClear, setConfirmClear] = useState(false)
  const [large, setLarge] = useLargeText()
  const root = useRef<HTMLDivElement>(null)
  const btn = useRef<HTMLButtonElement>(null)
  const closeTimer = useRef<number | undefined>(undefined)

  const close = () => { setOpen(false); setSub(null); setConfirmClear(false) }
  const enter = (e: React.PointerEvent) => { if (e.pointerType !== 'mouse') return; clearTimeout(closeTimer.current); setOpen(true) }
  const leave = (e: React.PointerEvent) => { if (e.pointerType !== 'mouse') return; closeTimer.current = window.setTimeout(close, 200) }

  useEffect(() => {
    if (!open) return
    const onDown = (e: PointerEvent) => { if (!root.current?.contains(e.target as Node)) close() }
    const onKey = (e: KeyboardEvent) => { if (e.key === 'Escape') { close(); btn.current?.focus() } }
    document.addEventListener('pointerdown', onDown)
    document.addEventListener('keydown', onKey)
    return () => { document.removeEventListener('pointerdown', onDown); document.removeEventListener('keydown', onKey) }
  }, [open])
  useEffect(() => () => clearTimeout(closeTimer.current), [])

  if (!profile) return null
  const first = profile.fullName.split(' ')[0]
  const toggleSub = (id: string) => setSub(s => (s === id ? null : id))

  return (
    <div ref={root} className="relative" onPointerEnter={enter} onPointerLeave={leave}
      onBlur={e => { if (!root.current?.contains(e.relatedTarget as Node)) close() }}>
      <button ref={btn} type="button" onClick={() => (open ? close() : setOpen(true))} aria-expanded={open} aria-controls="user-menu"
        aria-label={`${profile.fullName}, мени`}
        className="flex items-center gap-2.5 rounded-full py-1 pl-1 pr-1 text-sm font-medium text-ink hover:bg-paper md:pr-3">
        <span aria-hidden="true" className="flex size-8 shrink-0 items-center justify-center rounded-full bg-stamp-wash text-xs font-semibold text-stamp">
          {initials(profile.fullName)}
        </span>
        <span className="hidden min-w-0 truncate md:inline">{compact ? first : profile.fullName}</span>
      </button>

      {open && (
        <div id="user-menu"
          className="absolute right-0 top-full z-30 mt-1.5 w-64 rounded-[var(--radius-sheet)] bg-sheet p-1.5 shadow-[0_8px_24px_rgba(20,24,60,0.14),0_0_0_1px_var(--color-rule)]">
          <Link to={{ pathname: '/karton', search }} onClick={close} className="flex items-center gap-3 rounded-[var(--radius-control)] p-2.5 hover:bg-paper">
            <span aria-hidden="true" className="flex size-10 shrink-0 items-center justify-center rounded-full bg-stamp-wash text-sm font-semibold text-stamp">
              {initials(profile.fullName)}
            </span>
            <span className="min-w-0">
              <span className="block truncate text-sm font-semibold text-ink">{profile.fullName}</span>
              <span className="block text-xs text-ink-soft">{profile.age} год., {profile.city}</span>
            </span>
          </Link>
          <p className="flex items-center gap-2 px-2.5 pb-2 text-xs text-ink-soft" role="status">
            <span className={`size-1.5 rounded-full ${live ? 'bg-ok' : 'border border-ink-soft'}`} aria-hidden="true" />
            {live ? 'Податоците стигнуваат во живо' : 'Се поврзува со серверот…'}
          </p>

          <ul className="space-y-px">
            <Submenu id="settings" label="Поставки" open={sub === 'settings'} onOpen={() => setSub('settings')} onToggle={() => toggleSub('settings')}>
              <li>
                <button type="button" role="switch" aria-checked={large} onClick={() => setLarge(!large)} className={item}>
                  Поголем текст
                  <Switch on={large} />
                </button>
              </li>
              <li>
                <button type="button" disabled={!conversations.length}
                  onClick={() => { if (confirmClear) { clearHistory(); close() } else setConfirmClear(true) }}
                  className={`${item} disabled:pointer-events-none disabled:text-ink-soft ${confirmClear ? 'font-medium text-caution hover:text-caution' : ''}`}>
                  {confirmClear ? 'Притиснете повторно за бришење' : 'Избриши ги разговорите'}
                </button>
              </li>
            </Submenu>
            <Submenu id="register" label="Регистар на лекови" open={sub === 'register'} onOpen={() => setSub('register')} onToggle={() => toggleSub('register')}>
              <li><Link to="/lekovi" onClick={close} className={item}>Сите лекови</Link></li>
              <li><Link to="/lekovi/interakcii" onClick={close} className={item}>Интеракции</Link></li>
            </Submenu>
            <li onPointerEnter={e => { if (e.pointerType === 'mouse') setSub(null) }}>
              <Link to={{ pathname: '/uredi', search }} onClick={close} className={item}>Поврзани уреди</Link>
            </li>
          </ul>
        </div>
      )}
    </div>
  )
}
