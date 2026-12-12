/** The national medicines register (data.gov.mk export), as built by frontend/scripts/build-drug-registry.py. */

export type Issue = 'rx' | 'otc' | 'hospital' | 'other'

export interface RegistryDrug {
  name: string
  latin: string
  sub: number
  atc: string
  group: string
  forms: string[]
  strengths: string[]
  issue: Issue[]
  positive: boolean
  originator: boolean
  maker: string
  holder: string
  price: [number | null, number | null]
  packages: number
}

export interface Registry {
  source: { title: string; file: string; rows: number; latestDecision: string | null }
  groups: { code: string; name: string }[]
  substances: { name: string; atc: string; group: string }[]
  drugs: RegistryDrug[]
}

export interface Filters {
  q: string
  group: string | null
  issue: 'all' | 'otc' | 'rx' | 'hospital'
  positive: boolean
  originator: boolean
}

export const NO_FILTERS: Filters = { q: '', group: null, issue: 'all', positive: false, originator: false }

export const ISSUE_WORD: Record<Issue, string> = {
  rx: 'Со лекарски рецепт',
  otc: 'Без рецепт',
  hospital: 'Само во здравствена организација',
  other: 'Друго',
}

export const ISSUE_OPTIONS: { value: Filters['issue']; label: string }[] = [
  { value: 'all', label: 'Секакво издавање' },
  { value: 'otc', label: 'Без рецепт' },
  { value: 'rx', label: 'Со рецепт' },
  { value: 'hospital', label: 'Само во болница' },
]

let cache: Promise<Registry> | null = null

export function loadRegistry(): Promise<Registry> {
  cache ??= fetch(`${import.meta.env.BASE_URL}registry/drugs.json`).then(r => {
    if (!r.ok) throw new Error(`HTTP ${r.status}`)
    return r.json() as Promise<Registry>
  })
  cache.catch(() => { cache = null })
  return cache
}

export const isActive = (f: Filters) =>
  f.q.trim() !== '' || f.group !== null || f.issue !== 'all' || f.positive || f.originator

export const norm = (s: string) => s.toLowerCase().trim()

const LATIN: Record<string, string> = {
  а: 'a', б: 'b', в: 'v', г: 'g', д: 'd', ѓ: 'gj', е: 'e', ж: 'zh', з: 'z', ѕ: 'dz', и: 'i', ј: 'j', к: 'k', л: 'l', љ: 'lj',
  м: 'm', н: 'n', њ: 'nj', о: 'o', п: 'p', р: 'r', с: 's', т: 't', ќ: 'kj', у: 'u', ф: 'f', х: 'h', ц: 'c', ч: 'ch', џ: 'dz', ш: 'sh',
}
/** Macedonian Cyrillic to Latin, so "ибупрофен" finds the register's "ibuprofen". */
export const latin = (s: string) => [...s].map(c => LATIN[c] ?? c).join('')

/** Indexes of the drugs that pass the filters. */
export function matchDrugs(reg: Registry, f: Filters): number[] {
  const q = norm(f.q)
  const ql = latin(q)
  const out: number[] = []
  reg.drugs.forEach((d, i) => {
    if (f.group && d.group !== f.group) return
    if (f.issue !== 'all' && !d.issue.includes(f.issue)) return
    if (f.positive && !d.positive) return
    if (f.originator && !d.originator) return
    if (q) {
      const sub = reg.substances[d.sub]?.name ?? ''
      const hit = norm(d.name).includes(q) || norm(d.latin).includes(ql) || sub.includes(ql) || d.atc.toLowerCase().startsWith(q)
      if (!hit) return
    }
    out.push(i)
  })
  return out
}

/** 1234.5 → "1.234,50" (Macedonian grouping and decimal comma, independent of the browser's ICU data). */
function money(n: number): string {
  const [int, dec] = n.toFixed(2).split('.')
  return `${int.replace(/\B(?=(\d{3})+(?!\d))/g, '.')},${dec}`
}

export function priceText(p: RegistryDrug['price']): string | null {
  const [lo, hi] = p
  if (lo == null || hi == null) return null
  return lo === hi ? `${money(lo)} ден.` : `${money(lo)}–${money(hi)} ден.`
}
