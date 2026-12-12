import { useEffect, useMemo, useRef, useState } from 'react'
import ForceGraph2D, { type ForceGraphMethods, type LinkObject, type NodeObject } from 'react-force-graph-2d'
import type { DrugCheckResult, GraphEdge, GraphNode } from '../../api/types'
import { cleanFactLabel, token } from './drugModel'

type N = { id: string; label: string; short: string; kind: GraphNode['kind'] }
type L = { kind: GraphEdge['kind']; label?: string }

const KIND_TOKEN: Record<GraphNode['kind'], string> = {
  product: 'ink', ingredient: 'stamp', class: 'ink-soft', diagnosis: 'caution', allergy: 'caution', therapy: 'ok', lab: 'ink-soft', sex: 'stamp',
}
const KIND_WORD: Record<GraphNode['kind'], string> = {
  product: 'Лек', ingredient: 'Активна супстанција', class: 'Група лекови', diagnosis: 'Дијагноза', allergy: 'Алергија', therapy: 'Ваша терапија', lab: 'Наод', sex: 'Пол',
}

/** Full medication knowledge graph for one check (lazy-loaded). */
export default function DrugGraph({ graph }: { graph: DrugCheckResult['graph'] }) {
  const wrap = useRef<HTMLDivElement>(null)
  const fg = useRef<ForceGraphMethods<NodeObject<N>, LinkObject<N, L>> | undefined>(undefined)
  const [width, setWidth] = useState(320)

  useEffect(() => {
    const el = wrap.current
    if (!el) return
    const ro = new ResizeObserver(([e]) => setWidth(Math.floor(e.contentRect.width)))
    ro.observe(el)
    return () => ro.disconnect()
  }, [])

  const colors = useMemo(() => ({
    ink: token('ink'), soft: token('ink-soft'), rule: token('rule'), caution: token('caution'), ok: token('ok'), sheet: token('sheet'),
    byKind: Object.fromEntries(Object.entries(KIND_TOKEN).map(([k, t]) => [k, token(t)])) as Record<GraphNode['kind'], string>,
  }), [])

  const data = useMemo(() => ({
    nodes: graph.nodes.map(n => {
      const label = cleanFactLabel(n.label)
      // Canvas labels drop the parenthetical ("НСАИЛ (нестероидни …)" → "НСАИЛ"); the tooltip keeps the full text.
      return { id: n.id, label, short: label.replace(/\s*\([^)]*\)/g, '').trim() || label, kind: n.kind }
    }),
    links: graph.edges.map(e => ({ source: e.from, target: e.to, kind: e.kind, label: e.label })),
  }), [graph])

  const kinds = [...new Set(graph.nodes.map(n => n.kind))]

  return (
    <div>
      <div ref={wrap} className="overflow-hidden rounded-[var(--radius-control)] border border-rule bg-sheet" aria-label="Граф на поврзаност на лекот со вашиот картон" role="img">
        <ForceGraph2D<N, L>
          ref={fg}
          graphData={data}
          width={width}
          height={300}
          backgroundColor={colors.sheet}
          cooldownTicks={90}
          onEngineStop={() => fg.current?.zoomToFit(300, 48)}
          linkColor={l => (l.kind === 'conflicts' || l.kind === 'caution') ? colors.caution : l.kind === 'ok' ? colors.ok : colors.rule}
          linkWidth={l => (l.kind === 'conflicts' || l.kind === 'caution') ? 2 : 1.2}
          linkLineDash={l => l.kind === 'caution' ? [4, 3] : null}
          linkDirectionalArrowLength={4}
          linkDirectionalArrowRelPos={0.9}
          nodeLabel={n => `${KIND_WORD[n.kind]}: ${n.label}`}
          nodeCanvasObject={(n, ctx, scale) => {
            const r = n.kind === 'product' ? 7 : 5
            const x = n.x ?? 0, y = n.y ?? 0
            ctx.beginPath(); ctx.arc(x, y, r, 0, 2 * Math.PI)
            ctx.fillStyle = colors.byKind[n.kind] ?? colors.soft; ctx.fill()
            const fs = Math.max(12 / scale, 3)
            ctx.font = `${n.kind === 'product' ? 600 : 400} ${fs}px "Golos Text", system-ui, sans-serif`
            ctx.fillStyle = colors.ink; ctx.textAlign = 'left'; ctx.textBaseline = 'middle'
            ctx.fillText(n.short, x + r + 3, y)
          }}
          nodePointerAreaPaint={(n, color, ctx) => {
            ctx.fillStyle = color; ctx.beginPath(); ctx.arc(n.x ?? 0, n.y ?? 0, 9, 0, 2 * Math.PI); ctx.fill()
          }}
        />
      </div>
      <ul className="mt-2 flex flex-wrap gap-x-4 gap-y-1 text-xs text-ink-soft">
        {kinds.map(k => (
          <li key={k} className="flex items-center gap-1.5">
            <span className="size-2.5 rounded-full" style={{ background: `var(--color-${KIND_TOKEN[k]})` }} aria-hidden="true" />{KIND_WORD[k]}
          </li>
        ))}
        <li className="flex items-center gap-1.5"><span className="h-0.5 w-4 bg-caution" aria-hidden="true" />Пречка</li>
      </ul>
    </div>
  )
}
