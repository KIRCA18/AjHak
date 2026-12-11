import { useRef } from 'react'
import { createPortal } from 'react-dom'
import type { EmergencyPayload } from '../../api/types'
import { useFocusTrap, useScrollLock } from '../../components/shared/Sheet'
import { fmtTime } from '../../components/shared/format'

const DEFAULT_NUMBERS = [{ number: '194', label: 'Брза помош' }, { number: '112', label: '' }]

/** Full-screen, calm, unmistakable. The only centered screen in the app. */
export function EmergencyTakeover({ payload, onDismiss }: { payload: EmergencyPayload; onDismiss: () => void }) {
  const root = useRef<HTMLDivElement>(null)
  const primary = useRef<HTMLAnchorElement>(null)
  useFocusTrap(root, true, primary)
  useScrollLock(true)

  const numbers = payload.callNumbers?.length ? payload.callNumbers : DEFAULT_NUMBERS
  const [main, ...rest] = numbers
  const tel = (n: string) => `tel:${n.replace(/\s+/g, '')}`

  return createPortal(
    <div
      ref={root}
      role="alertdialog"
      aria-modal="true"
      aria-labelledby="em-title"
      aria-describedby="em-desc"
      className="vz-takeover fixed inset-0 z-[100] overflow-y-auto bg-alarm text-white"
    >
      <div className="mx-auto flex min-h-full max-w-xl flex-col items-center justify-center px-5 py-10 text-center">
        <svg viewBox="0 0 48 48" className="size-12" aria-hidden="true">
          <circle cx="24" cy="24" r="22" fill="none" stroke="currentColor" strokeWidth="2.5" />
          <path d="M24 13v14" stroke="currentColor" strokeWidth="4" strokeLinecap="round" />
          <circle cx="24" cy="34" r="2.6" fill="currentColor" />
        </svg>
        <h1 id="em-title" className="mt-5 text-2xl font-semibold leading-tight text-balance sm:text-[2.25rem]">{payload.title}</h1>
        <p id="em-desc" className="mt-3 text-base text-white/90">Повикајте помош веднаш. Не возете сами до болница.</p>

        <div className="mt-8 grid w-full gap-3 sm:grid-cols-[3fr_2fr]">
          <a
            ref={primary}
            href={tel(main.number)}
            className="vz-pulse-once flex min-h-24 flex-col items-center justify-center rounded-[var(--radius-sheet)] bg-white px-4 py-3 text-alarm outline-white focus-visible:outline-4 focus-visible:outline-offset-4"
          >
            <span className="text-[2.75rem] font-semibold leading-none tabular">{main.number}</span>
            <span className="mt-1 text-lg font-medium">{main.label || 'Брза помош'}</span>
          </a>
          {rest.map(n => (
            <a
              key={n.number}
              href={tel(n.number)}
              className="flex min-h-24 flex-col items-center justify-center rounded-[var(--radius-sheet)] border-2 border-white px-4 py-3 text-white outline-white hover:bg-white/10 focus-visible:outline-4 focus-visible:outline-offset-4"
            >
              <span className="text-[2.75rem] font-semibold leading-none tabular">{n.number}</span>
              {n.label && <span className="mt-1 text-base">{n.label}</span>}
            </a>
          ))}
        </div>

        {payload.guidance.length > 0 && (
          <ol className="mt-8 w-full space-y-3 text-left">
            {payload.guidance.map((g, i) => (
              <li key={i} className="flex gap-3 text-base leading-snug">
                <span className="flex size-7 shrink-0 items-center justify-center rounded-full border-2 border-white/80 text-sm font-semibold tabular">{i + 1}</span>
                <span className="pt-0.5">{g}</span>
              </li>
            ))}
          </ol>
        )}

        {payload.doctorNotified && (
          <p className="mt-8 flex items-center gap-2 rounded-[var(--radius-control)] bg-white/12 px-4 py-3 text-left text-base">
            <svg viewBox="0 0 20 20" className="size-5 shrink-0" aria-hidden="true"><path d="M4 10.5l4 4 8-9" fill="none" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" strokeLinejoin="round" /></svg>
            <span>Вашиот матичен лекар {payload.doctorName} е известен во <span className="tabular">{fmtTime(payload.createdAt)}</span></span>
          </p>
        )}

        <button
          type="button"
          onClick={onDismiss}
          className="mt-8 h-12 rounded-[var(--radius-control)] border border-white/70 px-6 text-base font-medium text-white outline-white hover:bg-white/10 focus-visible:outline-2"
        >
          Добро сум, затвори
        </button>
      </div>
    </div>,
    document.body,
  )
}
