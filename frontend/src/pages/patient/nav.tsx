import { NavLink, useLocation } from 'react-router-dom'

export const SECTIONS = [
  { to: '/', label: 'Разговор', icon: 'chat' },
  { to: '/karton', label: 'Картон', icon: 'record' },
  { to: '/terapija', label: 'Терапија', icon: 'pill' },
  { to: '/dnevnik', label: 'Дневник', icon: 'journal' },
  { to: '/uredi', label: 'Уреди', icon: 'device' },
] as const

function Icon({ name }: { name: (typeof SECTIONS)[number]['icon'] }) {
  const s = { fill: 'none', stroke: 'currentColor', strokeWidth: 1.6, strokeLinecap: 'round' as const, strokeLinejoin: 'round' as const }
  return (
    <svg viewBox="0 0 22 22" className="size-6" aria-hidden="true">
      {name === 'chat' && <path {...s} d="M4 5h14v9H9l-4 3.5V14H4z" />}
      {name === 'record' && <><path {...s} d="M6 3h7l4 4v12H6z" /><path {...s} d="M9 11h5M9 14.5h5" /></>}
      {name === 'pill' && <><rect {...s} x="3.5" y="8" width="15" height="6" rx="3" transform="rotate(-35 11 11)" /><path {...s} d="M9 7.2l4.2 6" /></>}
      {name === 'journal' && <><path {...s} d="M5 4h12v15H5z" /><path {...s} d="M8 8h6M8 11.5h6M8 15h3" /></>}
      {name === 'device' && <><circle {...s} cx="11" cy="11" r="6.5" /><circle {...s} cx="11" cy="11" r="2" /></>}
    </svg>
  )
}

/** Keeps `?demo=1` etc. when switching sections, but drops `doc`. */
function useKeepSearch() {
  const { search } = useLocation()
  const p = new URLSearchParams(search); p.delete('doc')
  const q = p.toString()
  return q ? `?${q}` : ''
}

/** Section links in the header (tablet and desktop). */
export function TopNav({ desktop = false }: { desktop?: boolean }) {
  const keep = useKeepSearch()
  return (
    <nav aria-label="Делови" className={desktop ? 'min-w-0 px-5' : 'order-last w-full min-w-0'}>
      <ul className="du-menu du-menu-horizontal flex-wrap gap-1 bg-transparent p-0 text-sm [--du-menu-active-bg:transparent] [--du-menu-active-fg:var(--color-stamp)]">
      {SECTIONS.map(s => (
        <li key={s.to}>
        <NavLink to={s.to + keep} end={s.to === '/'}
          className={({ isActive }) => `min-h-11 rounded-none border-b-2 px-3 py-2 text-sm ${isActive ? 'du-menu-active border-stamp font-semibold' : 'border-transparent text-ink-soft hover:text-ink'}`}>
          {s.label}
        </NavLink>
        </li>
      ))}
      </ul>
    </nav>
  )
}

/** Phone bottom tab bar. */
export function TabBar() {
  const keep = useKeepSearch()
  return (
    <nav aria-label="Делови" className="grid shrink-0 grid-cols-5 bg-sheet pb-[env(safe-area-inset-bottom)]">
      {SECTIONS.map(s => (
        <NavLink key={s.to} to={s.to + keep} end={s.to === '/'}
          className={({ isActive }) => `flex min-h-14 flex-col items-center justify-center gap-0.5 text-[0.75rem] ${isActive ? 'font-medium text-stamp' : 'text-ink-soft'}`}>
          {({ isActive }) => (<>
            <span className={`flex h-7 w-12 items-center justify-center rounded-full ${isActive ? 'bg-stamp-wash' : ''}`}><Icon name={s.icon} /></span>
            {s.label}
          </>)}
        </NavLink>
      ))}
    </nav>
  )
}
