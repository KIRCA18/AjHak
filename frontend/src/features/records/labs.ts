import type { Lab } from '../../api/types'

export interface LabSeries { code: string; name: string; latest: Lab; previous: Lab | null }

/** Groups lab values by code: the latest result plus the one before it (for trends). */
export function groupLabs(labs: Lab[]): LabSeries[] {
  const by = new Map<string, Lab[]>()
  for (const l of labs) by.set(l.code, [...(by.get(l.code) ?? []), l])
  return [...by.values()].map(list => {
    const sorted = [...list].sort((a, b) => b.date.localeCompare(a.date))
    return { code: sorted[0].code, name: sorted[0].name, latest: sorted[0], previous: sorted[1] ?? null }
  })
}

export const FLAG_WORD: Record<Lab['flag'], string> = { high: 'Високо', low: 'Ниско', normal: 'Во граници' }
