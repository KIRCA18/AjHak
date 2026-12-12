import { Link } from 'react-router-dom'
import { Toggle } from './ui'

/** Cross-stitch mark: two stitched X's, in stamp ink. */
function Mark() {
  return (
    <svg viewBox="0 0 24 24" width="22" height="22" aria-hidden="true" className="text-stamp">
      <g stroke="currentColor" strokeWidth="2.2" strokeLinecap="round">
        <path d="M4 4l6 6M10 4l-6 6" />
        <path d="M14 14l6 6M20 14l-6 6" />
      </g>
      <path d="M10 10l4 4" stroke="currentColor" strokeWidth="1.4" strokeDasharray="1.5 2" />
    </svg>
  )
}

export function DoctorHeader({ doctorName, practice, connected, sound, onSound, projector, onProjector }: {
  doctorName: string; practice: string; connected: boolean
  sound: boolean; onSound: (v: boolean) => void; projector: boolean; onProjector: (v: boolean) => void
}) {
  return (
    <header className="flex shrink-0 flex-wrap items-center gap-x-5 gap-y-2 border-b border-rule bg-sheet px-4 py-2.5 sm:px-5">
      <div className="flex items-center gap-2">
        <Mark />
        <span className="text-base font-semibold">Везилка Здравје · Лекар</span>
      </div>
      <div className="min-w-0 text-sm leading-tight">
        <div className="font-medium">{doctorName || 'Матичен лекар'}</div>
        {practice && <div className="truncate text-xs text-ink-soft">{practice}</div>}
      </div>
      <div className="flex w-full flex-wrap items-center gap-x-3 gap-y-1 xl:ml-auto xl:w-auto">
        <span className="inline-flex items-center gap-1.5 text-sm text-ink-soft" role="status">
          <span className={`h-2 w-2 rounded-full ${connected ? 'bg-ok' : 'bg-caution'}`} aria-hidden="true" />
          {connected ? 'Во живо' : 'Нема врска во живо'}
        </span>
        <Toggle checked={sound} onChange={onSound} label="Звук" />
        <Toggle checked={projector} onChange={onProjector} label="Режим за проектор" />
        <Link to="/" className="rounded-[var(--radius-control)] border border-rule px-3 py-1.5 text-sm font-medium text-stamp hover:bg-stamp-wash">
          Апликација за пациентот
        </Link>
      </div>
    </header>
  )
}
