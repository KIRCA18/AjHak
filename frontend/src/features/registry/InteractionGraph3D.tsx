import { useCallback, useEffect, useMemo, useRef, useState, type PointerEvent } from 'react'
import ForceGraph3D, { type ForceGraphMethods, type LinkObject, type NodeObject } from 'react-force-graph-3d'
import SpriteText from 'three-spritetext'
import { token } from '../drug/drugModel'
import { SEVERITY_WORD, endpointId, litSet, shortName, type Focus, type Model, type Severity } from './interactionModel'
import type { Registry } from './registryModel'

type Kind = 'group' | 'inn' | 'drug'
type N = { id: string; kind: Kind; key: string | number; label: string; detail: string; val: number; endpoint?: boolean }
type L = { source: string; target: string; kind: 'interaction' | 'member' | 'brand'; rule?: string; severity?: Severity; label?: string }

const reducedMotion = () => window.matchMedia?.('(prefers-reduced-motion: reduce)').matches ?? false
const WIDTH: Record<Severity, number> = { high: 4, moderate: 2.5, low: 1.4 }

/**
 * Drug groups and substances that react with each other. Thick caution lines are interactions (thicker = more
 * serious); thin lines say "belongs to": substance → its group, brand → its substance.
 */
export default function InteractionGraph3D({ m, reg, focus, onPick }: {
  m: Model; reg: Registry; focus: Focus; onPick: (f: Focus) => void
}) {
  const wrap = useRef<HTMLDivElement>(null)
  const fg = useRef<ForceGraphMethods<NodeObject<N>, LinkObject<N, L>> | undefined>(undefined)
  const [size, setSize] = useState({ w: 600, h: 480 })
  const [hover, setHover] = useState<{ label: string; detail: string; x: number; y: number } | null>(null)
  const pointer = useRef({ x: 0, y: 0 })
  const settled = useRef(false)

  useEffect(() => {
    const el = wrap.current
    if (!el) return
    const ro = new ResizeObserver(([e]) => setSize({ w: Math.floor(e.contentRect.width), h: Math.floor(e.contentRect.height) }))
    ro.observe(el)
    return () => ro.disconnect()
  }, [])

  const colors = useMemo(() => ({
    ink: token('ink'), soft: token('ink-soft'), rule: token('rule'), stamp: token('stamp'), caution: token('caution'), paper: token('paper'),
  }), [])

  const data = useMemo(() => {
    const nodes: N[] = []
    const links: L[] = []
    const endpointInns = new Set(m.ix.sides.filter(s => endpointId(s).startsWith('i:')).map(s => s.inns[0]))
    for (const s of m.ix.sides) {
      if (endpointId(s).startsWith('g:')) {
        nodes.push({ id: `g:${s.id}`, kind: 'group', key: s.id, label: shortName(s.name), detail: `${s.inns.length} супстанции`, val: 40 })
        for (const inn of s.inns) links.push({ source: `i:${inn}`, target: `g:${s.id}`, kind: 'member' })
      }
    }
    for (const [inn, v] of Object.entries(m.ix.inns)) {
      const n = v.drugs.length
      nodes.push({ id: `i:${inn}`, kind: 'inn', key: inn, label: inn, detail: `${n} ${n === 1 ? 'лек' : 'лекови'}`, val: endpointInns.has(inn) ? 14 : 5, endpoint: endpointInns.has(inn) })
      for (const d of v.drugs) links.push({ source: `d:${d}`, target: `i:${inn}`, kind: 'brand' })
    }
    for (const d of m.drugIds) {
      const drug = reg.drugs[d]
      nodes.push({ id: `d:${d}`, kind: 'drug', key: d, label: drug.name, detail: reg.substances[drug.sub]?.name ?? '', val: 1 })
    }
    for (const r of m.ix.rules) {
      const a = m.sideById.get(r.a)!, b = m.sideById.get(r.b)!
      links.push({ source: endpointId(a), target: endpointId(b), kind: 'interaction', rule: r.id, severity: r.severity,
        label: `${shortName(a.name)} и ${shortName(b.name)}` })
    }
    return { nodes, links }
  }, [m, reg])

  const lit = useMemo(() => litSet(m, focus), [m, focus])
  const isLit = useCallback((n: N) => !lit || lit.nodes.has(n.id), [lit])
  const isFocused = useCallback((n: N) =>
    (focus?.kind === 'inn' && n.kind === 'inn' && n.key === focus.id)
    || (focus?.kind === 'drug' && n.kind === 'drug' && n.key === focus.id)
    || (focus?.kind === 'side' && n.id === `g:${focus.id}`), [focus])

  const nodeColor = useCallback((n: N) => {
    if (isFocused(n)) return colors.ink
    if (!isLit(n)) return colors.rule
    return n.kind === 'group' || n.endpoint ? colors.ink : n.kind === 'inn' ? colors.soft : colors.stamp
  }, [colors, isLit, isFocused])
  const nodeVal = useCallback((n: N) => (isFocused(n) ? Math.max(n.val, 6) * 3 : n.val), [isFocused])

  const linkOn = useCallback((l: LinkObject<N, L>) => {
    if (!lit) return true
    if (l.kind === 'interaction') return lit.rules.has(l.rule!)
    const id = (e: unknown) => (typeof e === 'object' && e ? (e as N).id : String(e))
    return lit.nodes.has(id(l.source)) && lit.nodes.has(id(l.target))
  }, [lit])
  const linkColor = useCallback((l: LinkObject<N, L>) => {
    if (!linkOn(l)) return colors.rule
    return l.kind === 'interaction' ? colors.caution : colors.soft
  }, [linkOn, colors])
  const linkWidth = useCallback((l: LinkObject<N, L>) => (l.kind === 'interaction' ? (linkOn(l) ? WIDTH[l.severity!] : 0.6) : 0), [linkOn])

  // Labels: groups always, substances small. While focused, only lit ones stay.
  const labels = useMemo(() => {
    const map = new Map<string, SpriteText>()
    for (const n of data.nodes) {
      if (n.kind === 'drug') continue
      const big = n.kind === 'group' || n.endpoint
      const s = new SpriteText(n.label, big ? 13 : 7, colors.ink)
      s.fontFace = '"Golos Text", system-ui, sans-serif'
      s.fontWeight = big ? '600' : '400'
      s.backgroundColor = 'rgba(255,255,255,0.85)'
      s.padding = big ? [4, 2] : [2, 1]
      s.borderRadius = 3
      s.position.set(0, big ? 20 : 9, 0)
      map.set(n.id, s)
    }
    return map
  }, [data, colors])
  useEffect(() => {
    for (const [id, s] of labels) s.visible = !lit || lit.nodes.has(id)
  }, [labels, lit])
  const threeObj = useCallback((n: N) => labels.get(n.id) ?? null, [labels]) as unknown as (n: NodeObject<N>) => SpriteText

  // Interaction lines are long, membership lines short: groups spread out, substances stay near their group.
  useEffect(() => {
    const link = fg.current?.d3Force('link') as unknown as { distance?: (fn: (l: L) => number) => void } | undefined
    link?.distance?.(l => (l.kind === 'interaction' ? 140 : l.kind === 'member' ? 36 : 10))
    fg.current?.d3ReheatSimulation()
  }, [data])

  // A new focus: frame what it lights up.
  const first = useRef(true)
  useEffect(() => {
    if (first.current) { first.current = false; return }
    const t = setTimeout(() => {
      if (lit) fg.current?.zoomToFit(reducedMotion() ? 0 : 700, 20, n => lit.nodes.has((n as N).id) && (n as N).kind !== 'drug')
      else fg.current?.zoomToFit(reducedMotion() ? 0 : 700, 0)
    }, 50)
    return () => clearTimeout(t)
  }, [lit])

  const onMove = (e: PointerEvent<HTMLDivElement>) => {
    const r = e.currentTarget.getBoundingClientRect()
    pointer.current = { x: e.clientX - r.left, y: e.clientY - r.top }
    setHover(h => (h ? { ...h, ...pointer.current } : h))
  }

  return (
    <div ref={wrap} className="absolute inset-0 overflow-hidden" onPointerMove={onMove} onPointerLeave={() => setHover(null)}
      role="img" aria-label="Тродимензионален приказ на групите лекови и супстанциите што меѓусебно реагираат. Истите податоци се во листата.">
      <ForceGraph3D<N, L>
        ref={fg}
        graphData={data}
        width={size.w}
        height={size.h}
        backgroundColor={colors.paper}
        showNavInfo={false}
        enableNodeDrag={false}
        nodeRelSize={4}
        nodeResolution={12}
        nodeOpacity={0.95}
        nodeVal={nodeVal}
        nodeColor={nodeColor}
        nodeLabel={() => ''}
        nodeThreeObject={threeObj}
        nodeThreeObjectExtend
        linkColor={linkColor}
        linkWidth={linkWidth}
        linkOpacity={0.6}
        linkLabel={() => ''}
        warmupTicks={80}
        cooldownTime={5000}
        onEngineStop={() => { if (!settled.current) { settled.current = true; fg.current?.zoomToFit(reducedMotion() ? 0 : 600, 0) } }}
        onNodeHover={n => setHover(n ? { label: (n as N).label, detail: (n as N).detail, ...pointer.current } : null)}
        onLinkHover={l => setHover(l && (l as L).kind === 'interaction'
          ? { label: (l as L).label!, detail: `Интеракција: ${SEVERITY_WORD[(l as L).severity!].toLowerCase()}`, ...pointer.current } : null)}
        onNodeClick={n => {
          const x = n as N
          onPick(x.kind === 'group' ? { kind: 'side', id: x.key as string } : x.kind === 'inn' ? { kind: 'inn', id: x.key as string } : { kind: 'drug', id: x.key as number })
        }}
        onLinkClick={l => { if ((l as L).rule) onPick({ kind: 'rule', id: (l as L).rule! }) }}
        onBackgroundClick={() => onPick(null)}
      />
      <div aria-hidden="true" className="pointer-events-none absolute bottom-3 left-3 max-w-[calc(100%-1.5rem)] rounded-[var(--radius-control)] bg-sheet/90 px-3 py-2 text-xs text-ink">
        <div className="flex flex-wrap gap-x-4 gap-y-1">
          <span className="flex items-center gap-1.5"><span className="size-3 rounded-full bg-ink" />Група лекови</span>
          <span className="flex items-center gap-1.5"><span className="size-2 rounded-full bg-ink-soft" />Активна супстанција</span>
          <span className="flex items-center gap-1.5"><span className="size-1.5 rounded-full bg-stamp" />Лек</span>
          <span className="flex items-center gap-1.5"><span className="h-1 w-5 rounded-full bg-caution" />Интеракција</span>
        </div>
        <p className="mt-1 text-ink-soft">Подебела линија значи посериозна интеракција. Тенките линии водат до групата.</p>
      </div>
      {hover && (
        <div className="pointer-events-none absolute z-10 max-w-64 rounded-[var(--radius-control)] border border-rule bg-sheet px-2.5 py-1.5 text-xs shadow-sm"
          style={{ left: Math.min(hover.x + 14, size.w - 260), top: hover.y + 14 }}>
          <p className="text-sm font-semibold text-ink">{hover.label}</p>
          <p className="text-ink-soft">{hover.detail}</p>
        </div>
      )}
    </div>
  )
}
