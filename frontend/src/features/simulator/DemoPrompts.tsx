import { useEffect, useState } from 'react'
import { useLocation } from 'react-router-dom'
import { api } from '../../api/client'
import type { Scenario } from '../../api/types'
import { askPatient } from './demoMode'
import type { Notify } from './Toasts'

/** Used when the server is unreachable, so the presenter still has the script. */
const FALLBACK: Scenario[] = [
  { id: 'abdominal', label: 'Болка во стомакот', prompt: 'Ме боли стомакот долу десно, што може да е?' },
  { id: 'brufen', label: 'Бруфен', prompt: 'Ме боли главата, може ли да земам Бруфен?' },
  { id: 'labs', label: 'Наоди', prompt: 'Објаснете ми ги последните наоди од крв.' },
  { id: 'dinner', label: 'Вечера', prompt: 'Што да јадам за вечера денес?' },
  { id: 'zolpidem', label: 'Несоница: Золпидем?', prompt: 'Не можам да спијам од валунзите, може ли Золпидем?' },
  { id: 'chest', label: 'Болка во градите', prompt: 'Ме стега во градите и ми трне левата рака.' },
  { id: 'chest-women', label: 'Срцев удар кај жени', prompt: 'Ми се гади, ме облева ладна пот и ме боли вилицата' },
]

export function DemoPrompts({ notify }: { notify: Notify }) {
  const [items, setItems] = useState<Scenario[] | null>(null)
  const [offline, setOffline] = useState(false)
  const onDoctor = useLocation().pathname.startsWith('/doctor')

  useEffect(() => {
    api.scenarios()
      .then(s => setItems(s.length ? s : FALLBACK))
      .catch(() => { setItems(FALLBACK); setOffline(true) })
  }, [])

  const ask = async (s: Scenario) => {
    const copied = await askPatient(s.prompt)
    if (onDoctor) notify(copied ? 'Копирано. Отворете ја апликацијата за пациентот и залепете го прашањето.' : 'Отворете ја апликацијата за пациентот: прашањето ќе биде внесено.', 'info')
    else notify(copied ? 'Прашањето е внесено во разговорот и копирано.' : 'Прашањето е внесено во разговорот.')
  }

  if (!items) return <p className="text-sm text-ink-soft">Се вчитуваат прашањата…</p>
  return (
    <>
      <ul className="grid gap-1.5">
        {items.map(s => (
          <li key={s.id}>
            <button
              type="button"
              onClick={() => ask(s)}
              title={offline ? 'Серверот не одговара: зачувано прашање' : undefined}
              className="grid w-full rounded-[var(--radius-control)] border border-rule bg-sheet px-3 py-2 text-left hover:border-stamp/40 hover:bg-stamp-wash"
            >
              <span className="font-serif text-[0.95rem] leading-snug">{s.prompt}</span>
            </button>
          </li>
        ))}
      </ul>
    </>
  )
}
