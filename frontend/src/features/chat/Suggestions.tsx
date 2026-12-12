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
    <ul className="grid max-w-xl grid-cols-1 gap-2" aria-label="Предлози за прашања">
      {list.map((s, i) => (
        <li key={s.id}>
          <button type="button" onClick={() => onPick(s.prompt)} title={s.prompt}
            className="du-btn du-btn-ghost h-auto min-h-16 w-full justify-start gap-4 whitespace-normal rounded-[var(--radius-control)] border-0 bg-transparent px-0 py-3 text-left text-sm font-normal text-ink shadow-none hover:bg-sheet hover:text-stamp sm:px-3">
            <span className="w-8 shrink-0 font-serif text-xl italic tabular text-stamp/60" aria-hidden="true">{String(i + 1).padStart(2, '0')}</span>
            <span className="min-w-0 flex-1 text-left">{s.label}</span>
          </button>
        </li>
      ))}
    </ul>
  )
}
