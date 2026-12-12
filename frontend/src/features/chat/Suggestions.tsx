import { useEffect, useState } from 'react'
import { api } from '../../api/client'
import type { Scenario } from '../../api/types'

const FALLBACK: Scenario[] = [
  { id: 'drug', label: 'Можам ли да земам Бруфен?', prompt: 'Ме боли коленото. Можам ли да земам Бруфен?' },
  { id: 'labs', label: 'Што значи мојот последен HbA1c?', prompt: 'Што значи мојот последен наод за HbA1c и дали е подобар од претходниот?' },
  { id: 'diet', label: 'Вечера со малку сол', prompt: 'Што можам да јадам за вечера ако треба да внимавам на сол и шеќер?' },
  { id: 'belly', label: 'Болка долу десно во стомакот', prompt: 'Ме боли долу десно во стомакот. Дали може да е слепо црево?' },
]

/** Up to three starter prompts from the demo scenarios, with a built-in fallback list. */
export function Suggestions({ onPick }: { onPick: (prompt: string) => void }) {
  const [items, setItems] = useState<Scenario[] | null>(null)
  useEffect(() => {
    let alive = true
    // Scenario labels are presenter shorthand ("Бруфен?"), so the chips show the full question instead.
    // Emergency scenarios stay in the simulator: a starter chip should never suggest chest pain.
    api.scenarios()
      .then(s => s.filter(x => !x.id.startsWith('chest')).map(x => ({ ...x, label: x.prompt })))
      .then(s => { if (alive) setItems(s.length ? s : FALLBACK) }).catch(() => { if (alive) setItems(FALLBACK) })
    return () => { alive = false }
  }, [])
  const list = (items ?? []).slice(0, 3)
  return (
    <ul className="flex flex-wrap gap-2" aria-label="Предлози за прашања">
      {list.map(s => (
        <li key={s.id}>
          <button type="button" onClick={() => onPick(s.prompt)} title={s.prompt}
            className="min-h-11 rounded-[var(--radius-control)] border border-rule bg-sheet px-3.5 py-2 text-left text-sm text-ink hover:border-stamp/60 hover:text-stamp">
            {s.label}
          </button>
        </li>
      ))}
    </ul>
  )
}
