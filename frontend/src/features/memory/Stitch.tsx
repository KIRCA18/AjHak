import { useId } from 'react'

/**
 * The thread: a dashed embroidery stitch drawn down the left edge of a fact that the
 * current answer used. A mask reveals the dashed line top-to-bottom over ~600ms.
 */
export function Stitch({ className = '' }: { className?: string }) {
  const id = `st${useId().replace(/:/g, '')}`
  return (
    <svg aria-hidden="true" className={`pointer-events-none absolute inset-y-0 left-0 h-full w-3 overflow-visible ${className}`}>
      <defs>
        <mask id={id} maskUnits="userSpaceOnUse">
          <line x1="6" y1="0" x2="6" y2="100%" pathLength={1} stroke="white" strokeWidth="6" className="vz-stitch-mask" />
        </mask>
      </defs>
      <line x1="6" y1="5" x2="6" y2="100%" stroke="var(--color-thread)" strokeWidth="2.2" strokeLinecap="round"
        strokeDasharray="7 4" mask={`url(#${id})`} className="vz-stitch-line" />
      <circle cx="6" cy="3" r="2" fill="var(--color-thread)" className="vz-stitch-knot" />
    </svg>
  )
}
