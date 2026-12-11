import { useState } from 'react'
import { api } from '../../api/client'
import type { ProviderStatus } from '../../api/types'
import { errorText } from '../../pages/doctor/lib/format'

type PingResult = { ok: boolean; text: string }
const kindLabel: Record<ProviderStatus['kind'], string> = { llm: 'јазичен модел', embedding: 'вектори', stt: 'говор во текст', tts: 'текст во говор', ocr: 'читање слики' }

export function ProvidersList({ providers }: { providers: ProviderStatus[] }) {
  const [pings, setPings] = useState<Record<string, PingResult | 'busy'>>({})

  const ping = async (name: string) => {
    setPings(p => ({ ...p, [name]: 'busy' }))
    try {
      const r = await api.admin.ping(name)
      setPings(p => ({ ...p, [name]: { ok: r.ok, text: r.ok ? `${r.latencyMs} ms` : (r.error ?? 'Не одговара') } }))
    } catch (e) {
      setPings(p => ({ ...p, [name]: { ok: false, text: errorText(e) } }))
    }
  }

  if (!providers.length) return <p className="text-sm text-ink-soft">Серверот не пријави ниеден провајдер.</p>
  return (
    <ul className="divide-y divide-rule rounded-[var(--radius-control)] border border-rule bg-sheet">
      {providers.map(p => {
        const r = pings[p.name]
        return (
          <li key={p.name} className="grid grid-cols-[1fr_auto] items-start gap-x-3 gap-y-0.5 px-3 py-2 text-sm">
            <div className="min-w-0">
              <div className="flex items-baseline gap-2">
                <span className="font-semibold">{p.name}</span>
                <span className={p.configured ? 'text-ok' : 'text-ink-soft'} aria-label={p.configured ? 'поставен' : 'не е поставен'}>
                  {p.configured ? '✓ поставен' : '✗ нема клуч'}
                </span>
              </div>
              <div className="truncate text-xs text-ink-soft">{kindLabel[p.kind]}, {p.type}{p.model ? `, ${p.model}` : ''}</div>
              {(p.lastLatencyMs !== null || p.lastError) && (
                <div className="text-xs text-ink-soft">
                  {p.lastError ? <span className="text-alarm">Последна грешка: {p.lastError}</span> : <>Последно: <span className="tabular">{p.lastLatencyMs} ms</span></>}
                </div>
              )}
              {r && r !== 'busy' && <div role="status" className={`text-xs ${r.ok ? 'text-ok' : 'text-alarm'}`}>{r.ok ? 'Одговара за ' : ''}{r.text}</div>}
            </div>
            <button type="button" onClick={() => ping(p.name)} disabled={r === 'busy'}
              className="rounded-[var(--radius-control)] border border-rule px-2.5 py-1 text-xs font-medium hover:bg-stamp-wash disabled:opacity-60">
              {r === 'busy' ? 'Пинг…' : 'Пинг'}
            </button>
          </li>
        )
      })}
    </ul>
  )
}
