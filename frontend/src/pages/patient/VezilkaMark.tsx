/** Cross-stitch rhombus: stamp-violet stitches around a thread-red centre. */
export function VezilkaMark({ className = 'size-8' }: { className?: string }) {
  const cells: [number, number, 'stamp' | 'thread'][] = [
    [2, 0, 'stamp'], [1, 1, 'stamp'], [3, 1, 'stamp'], [0, 2, 'stamp'], [4, 2, 'stamp'],
    [1, 3, 'stamp'], [3, 3, 'stamp'], [2, 4, 'stamp'], [2, 2, 'thread'],
  ]
  return (
    <svg viewBox="0 0 30 30" className={className} aria-hidden="true">
      {cells.map(([cx, cy, c]) => {
        const x = 1 + cx * 5.6, y = 1 + cy * 5.6, s = 4.4
        return (
          <g key={`${cx}-${cy}`} stroke={`var(--color-${c})`} strokeWidth="1.7" strokeLinecap="round">
            <path d={`M${x} ${y}L${x + s} ${y + s}M${x + s} ${y}L${x} ${y + s}`} />
          </g>
        )
      })}
    </svg>
  )
}
