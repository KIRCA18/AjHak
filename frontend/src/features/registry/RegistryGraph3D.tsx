import { useCallback, useEffect, useMemo, useRef, useState, type PointerEvent } from 'react'
import ForceGraph3D, { type ForceGraphMethods, type LinkObject, type NodeObject } from 'react-force-graph-3d'
import SpriteText from 'three-spritetext'
import { token } from '../drug/drugModel'
import type { Registry } from './registryModel'

export type Pick = { kind: 'group' | 'substance' | 'drug'; key: string | number }
type N = { id: string; kind: Pick['kind']; key: string | number; label: string; detail: string; val: number }
type L = { source: string; target: string }

const reducedMotion = () => window.matchMedia?.('(prefers-reduced-motion: reduce)').matches ?? false

/**
 * All registered medicines in 3D: ATC group hubs (labelled), active substances (sized by how many brands
 * carry them) and brands. Filtering never moves or repaints the survivors' identity: matches take the
 * stamp ink, the rest fall back to the rule tone.
 */
export default function RegistryGraph3D({ reg, matched, selected, focusKey, onPick }: {
  reg: Registry
  matched: Set<number> | null
  selected: Pick | null
  focusKey: string
  onPick: (p: Pick | null) => void
}) {
  const wrap = useRef<HTMLDivElement>(null)
  const fg = useRef<ForceGraphMethods<NodeObject<N>, LinkObject<N, L>> | undefined>(undefined)
  const [size, setSize] = useState({ w: 600, h: 480 })
  const [hover, setHover] = useState<{ node: N; x: number; y: number } | null>(null)
  const pointer = useRef({ x: 0, y: 0 })
  const fitted = useRef(false)

  useEffect(() => {
    const el = wrap.current
    if (!el) return
    const ro = new ResizeObserver(([e]) => setSize({ w: Math.floor(e.contentRect.width), h: Math.floor(e.contentRect.height) }))
    ro.observe(el)
    return () => ro.disconnect()
  }, [])

  const colors = useMemo(() => ({
    ink: token('ink'), soft: token('ink-soft'), rule: token('rule'), stamp: token('stamp'), paper: token('paper'),
  }), [])

  const data = useMemo(() => {
    const brandsPerSub = new Map<number, number>()
    const brandsPerGroup = new Map<string, number>()
    for (const d of reg.drugs) {
      brandsPerSub.set(d.sub, (brandsPerSub.get(d.sub) ?? 0) + 1)
      brandsPerGroup.set(d.group, (brandsPerGroup.get(d.group) ?? 0) + 1)
    }
    const nodes: N[] = [
      ...reg.groups.map(g => ({ id: `g:${g.code}`, kind: 'group' as const, key: g.code, label: g.name, detail: `${brandsPerGroup.get(g.code) ?? 0} лекови`, val: 140 })),
      ...reg.substances.map((s, i) => {
        const n = brandsPerSub.get(i) ?? 0
        return { id: `s:${i}`, kind: 'substance' as const, key: i, label: s.name, detail: `${s.atc}, ${n} ${n === 1 ? 'лек' : 'лекови'}`, val: 1.5 + n }
      }),
      ...reg.drugs.map((d, i) => ({ id: `d:${i}`, kind: 'drug' as const, key: i, label: d.name, detail: `${reg.substances[d.sub]?.name ?? ''}, ${d.atc}`, val: 1 })),
    ]
    const links = [
      ...reg.substances.map((s, i) => ({ source: `s:${i}`, target: `g:${s.group}` })),
      ...reg.drugs.map((d, i) => ({ source: `d:${i}`, target: `s:${d.sub}` })),
    ]
    return { nodes, links }
  }, [reg])

  // Which substances and groups light up follows from the matching brands.
  const lit = useMemo(() => {
    if (!matched) return null
    const subs = new Set<number>(), groups = new Set<string>()
    for (const i of matched) { const d = reg.drugs[i]; subs.add(d.sub); groups.add(d.group) }
    return { subs, groups }
  }, [matched, reg])

  const isSelected = useCallback((n: N) => selected?.kind === n.kind && selected.key === n.key, [selected])

  const isLit = useCallback((n: N) => {
    if (!matched || !lit) return true
    if (n.kind === 'drug') return matched.has(n.key as number)
    if (n.kind === 'substance') return lit.subs.has(n.key as number)
    return lit.groups.has(n.key as string)
  }, [matched, lit])

  const nodeColor = useCallback((n: N) => {
    if (isSelected(n)) return colors.ink
    if (!isLit(n)) return colors.rule
    return n.kind === 'drug' ? colors.stamp : n.kind === 'substance' ? (matched ? colors.ink : colors.soft) : colors.ink
  }, [colors, isLit, isSelected, matched])

  // A line is "belongs to": brand → its active substance, substance → its ATC group.
  // While filtering, the paths of the matches turn stamp; the rest stay as faint context.
  const byId = useMemo(() => new Map(data.nodes.map(n => [n.id, n])), [data])
  const end = useCallback((e: unknown) => (typeof e === 'object' && e ? e as N : byId.get(String(e))), [byId])
  const linkLit = useCallback((l: LinkObject<N, L>) => {
    if (!matched) return false
    const a = end(l.source), b = end(l.target)
    return !!a && !!b && a.kind !== 'group' && isLit(a) && isLit(b)
  }, [matched, end, isLit])
  const linkColor = useCallback((l: LinkObject<N, L>) => {
    if (linkLit(l)) return colors.stamp
    return matched ? colors.rule : colors.soft
  }, [linkLit, matched, colors])
  const linkWidth = useCallback((l: LinkObject<N, L>) => (linkLit(l) ? 1.2 : 0), [linkLit])

  const nodeVal = useCallback((n: N) => {
    if (isSelected(n)) return Math.max(n.val, 8) * 3
    if (matched && n.kind === 'drug' && isLit(n)) return 6
    return n.val
  }, [isSelected, isLit, matched])

  const labels = useMemo(() => new Map(reg.groups.map(g => {
    const s = new SpriteText(g.name, 26, colors.ink)
    s.fontFace = '"Golos Text", system-ui, sans-serif'
    s.fontWeight = '600'
    s.backgroundColor = 'rgba(255,255,255,0.85)'
    s.padding = [6, 4]
    s.borderRadius = 6
    s.position.set(0, 42, 0)
    return [`g:${g.code}`, s]
  })), [reg, colors])

  // While filtering, only groups with matches keep their label; the others would just cover the view.
  useEffect(() => {
    for (const [id, sprite] of labels) sprite.visible = !lit || lit.groups.has(id.slice(2))
  }, [labels, lit])

  const nodeThreeObject = useCallback((n: N) => labels.get(n.id) ?? null, [labels])
  // A missing label object falls back to the default sphere; groups keep their sphere too.
  const threeObj = nodeThreeObject as unknown as (n: NodeObject<N>) => SpriteText

  const fit = useCallback((ms: number) => {
    const g = fg.current
    if (!g) return
    if (matched && matched.size) g.zoomToFit(ms, 60, n => (n as N).kind !== 'group' && isLit(n as N))
    else g.zoomToFit(ms, 40)
  }, [matched, isLit])

  // New filters: frame what matched (positions exist after the warm-up, no need to wait for the layout to settle).
  const firstKey = useRef(focusKey)
  useEffect(() => {
    if (focusKey === firstKey.current && !fitted.current) return
    fitted.current = true
    const t = setTimeout(() => fit(reducedMotion() ? 0 : 700), 50)
    return () => clearTimeout(t)
  }, [focusKey, fit])

  // A picked brand or substance: fly to it.
  useEffect(() => {
    if (!selected || selected.kind === 'group') return
    const node = data.nodes.find(n => n.kind === selected.kind && n.key === selected.key) as NodeObject<N> | undefined
    if (!node || node.x == null || node.y == null || node.z == null) return
    const r = Math.hypot(node.x, node.y, node.z) || 1
    const k = 1 + 320 / r
    fg.current?.cameraPosition({ x: node.x * k, y: node.y * k, z: node.z * k }, { x: node.x, y: node.y, z: node.z }, reducedMotion() ? 0 : 900)
  }, [selected, data])

  const onMove = (e: PointerEvent<HTMLDivElement>) => {
    const r = e.currentTarget.getBoundingClientRect()
    pointer.current = { x: e.clientX - r.left, y: e.clientY - r.top }
    setHover(h => (h ? { ...h, ...pointer.current } : h))
  }

  return (
    <div ref={wrap} className="absolute inset-0 overflow-hidden" onPointerMove={onMove} onPointerLeave={() => setHover(null)}
      role="img" aria-label={`Тродимензионален приказ на ${reg.drugs.length} регистрирани лекови по ATC групи; секој лек е поврзан со својата активна супстанција, а таа со групата. Истите податоци се во листата.`}>
      <ForceGraph3D<N, L>
        ref={fg}
        graphData={data}
        width={size.w}
        height={size.h}
        backgroundColor={colors.paper}
        showNavInfo={false}
        enableNodeDrag={false}
        nodeRelSize={4}
        nodeResolution={10}
        nodeOpacity={0.92}
        nodeVal={nodeVal}
        nodeColor={nodeColor}
        nodeLabel={() => ''}
        nodeThreeObject={threeObj}
        nodeThreeObjectExtend
        linkColor={linkColor}
        linkWidth={linkWidth}
        linkOpacity={0.45}
        warmupTicks={60}
        cooldownTime={7000}
        onEngineStop={() => { if (!fitted.current) { fitted.current = true; fit(reducedMotion() ? 0 : 600) } }}
        onNodeHover={n => setHover(n ? { node: n as N, ...pointer.current } : null)}
        onNodeClick={n => onPick({ kind: (n as N).kind, key: (n as N).key })}
        onBackgroundClick={() => onPick(null)}
      />
      <div aria-hidden="true" className="pointer-events-none absolute bottom-3 left-3 max-w-[calc(100%-1.5rem)] rounded-[var(--radius-control)] bg-sheet/90 px-3 py-2 text-xs text-ink">
        <div className="flex flex-wrap gap-x-4 gap-y-1">
          <div className="flex items-center gap-1.5"><span className="size-3 rounded-full bg-ink" /><span>ATC група</span></div>
          <div className="flex items-center gap-1.5"><span className="size-2 rounded-full bg-ink-soft" /><span>Активна супстанција</span></div>
          <div className="flex items-center gap-1.5"><span className="size-1.5 rounded-full bg-stamp" /><span>Лек</span></div>
        </div>
        <p className="mt-1 text-ink-soft">Линијата го поврзува лекот со неговата супстанција, а супстанцијата со групата.</p>
      </div>
      {hover && (
        <div className="pointer-events-none absolute z-10 max-w-64 rounded-[var(--radius-control)] border border-rule bg-sheet px-2.5 py-1.5 text-xs shadow-sm"
          style={{ left: Math.min(hover.x + 14, size.w - 260), top: hover.y + 14 }}>
          <p className="text-sm font-semibold text-ink">{hover.node.label}</p>
          <p className="text-ink-soft">{hover.node.detail}</p>
        </div>
      )}
    </div>
  )
}
