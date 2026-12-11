import { useCallback, useEffect, useState, type FormEvent, type ReactNode } from 'react'
import { ApiError, adminToken, api } from '../../api/client'
import type { ProviderStatus, RoutesConfig } from '../../api/types'
import { errorText } from '../../pages/doctor/lib/format'
import type { Notify } from '../simulator/Toasts'
import { EvalPanel } from './EvalPanel'
import { ProvidersList } from './ProvidersList'
import { RoutesEditor } from './RoutesEditor'

type Load = { state: 'idle' | 'loading' } | { state: 'unauthorized' } | { state: 'error'; message: string } | { state: 'ready' }

function Section({ title, children }: { title: string; children: ReactNode }) {
  return (
    <section className="grid gap-2">
      <h3 className="text-base font-semibold">{title}</h3>
      {children}
    </section>
  )
}

export function AdminPanel({ notify }: { notify: Notify }) {
  const [token, setToken] = useState(adminToken.get())
  const [providers, setProviders] = useState<ProviderStatus[]>([])
  const [routes, setRoutes] = useState<RoutesConfig | null>(null)
  const [load, setLoad] = useState<Load>({ state: 'idle' })

  const refresh = useCallback(async () => {
    setLoad({ state: 'loading' })
    try {
      const [p, r] = await Promise.all([api.admin.providers(), api.admin.routes()])
      setProviders(p); setRoutes(r); setLoad({ state: 'ready' })
    } catch (e) {
      if (e instanceof ApiError && (e.status === 401 || e.status === 403)) setLoad({ state: 'unauthorized' })
      else setLoad({ state: 'error', message: errorText(e) })
    }
  }, [])

  useEffect(() => { void refresh() }, [refresh])

  const saveToken = (e: FormEvent) => {
    e.preventDefault()
    adminToken.set(token.trim())
    void refresh()
  }

  return (
    <div className="grid gap-6">
      <form onSubmit={saveToken} className="grid gap-1.5">
        <label htmlFor="admin-token" className="text-sm font-medium">Админ-токен</label>
        <div className="flex gap-2">
          <input id="admin-token" type="password" autoComplete="off" value={token} onChange={e => setToken(e.target.value)}
            className="min-w-0 flex-1 rounded-[var(--radius-control)] border border-rule bg-sheet px-3 py-1.5 text-sm outline-none focus:border-stamp" />
          <button type="submit" className="rounded-[var(--radius-control)] border border-rule bg-sheet px-3 py-1.5 text-sm font-medium hover:bg-stamp-wash">
            Зачувај
          </button>
        </div>
        {load.state === 'unauthorized' && (
          <p role="alert" className="text-sm text-alarm">
            {adminToken.get() ? 'Токенот не е точен. Проверете ја вредноста на ADMIN_TOKEN на серверот.' : 'Внесете го админ-токенот за да ги видите и менувате моделите.'}
          </p>
        )}
        {load.state === 'error' && (
          <p role="alert" className="text-sm text-alarm">
            {load.message}{' '}
            <button type="button" onClick={() => void refresh()} className="underline">Обиди се повторно</button>
          </p>
        )}
        {load.state === 'loading' && <p className="text-xs text-ink-soft">Се вчитуваат моделите…</p>}
      </form>

      {load.state === 'ready' && routes && (
        <>
          <Section title="Провајдери">
            <ProvidersList providers={providers} />
          </Section>
          <Section title="Рути">
            <RoutesEditor config={routes} providers={providers} onChange={setRoutes} notify={notify} />
          </Section>
          <Section title="Евалуација">
            <EvalPanel />
          </Section>
        </>
      )}
    </div>
  )
}
