import { useCallback, useEffect, useRef, useState, type ReactNode } from 'react'
import { useLocation } from 'react-router-dom'
import { Tabs } from '../../components/shared/Tabs'
import { AdminPanel } from '../admin/AdminPanel'
import { CompareView } from '../compare/CompareView'
import { DemoPrompts } from './DemoPrompts'
import { ScenarioButtons } from './ScenarioButtons'
import { ToastStack, useToasts } from './Toasts'
import { isDemoMode, setDemoMode } from './demoMode'

type Tab = 'demo' | 'model'
const TABS = [{ key: 'demo' as const, label: 'Демо' }, { key: 'model' as const, label: 'Модел' }]

function Block({ title, hint, children }: { title: string; hint?: string; children: ReactNode }) {
  return (
    <section className="grid gap-2">
      <div>
        <h3 className="text-base font-semibold">{title}</h3>
        {hint && <p className="text-xs text-ink-soft">{hint}</p>}
      </div>
      {children}
    </section>
  )
}

/**
 * Presenter-only control drawer. Hidden by default; opens with Ctrl+Shift+D or `?demo=1`
 * (which also turns on demo mode: a launcher tab on the screen edge + localStorage `demo=1`).
 */
export default function DemoSimulator() {
  const location = useLocation()
  const [open, setOpen] = useState(false)
  const [demo, setDemo] = useState(isDemoMode)
  const [tab, setTab] = useState<Tab>('demo')
  const [comparing, setComparing] = useState(false)
  const [toasts, notify] = useToasts()
  const panel = useRef<HTMLDivElement>(null)
  const launcher = useRef<HTMLButtonElement>(null)

  const enable = useCallback(() => { if (!isDemoMode()) setDemoMode(true); setDemo(true) }, [])

  // ?demo=1 opens the drawer and persists demo mode.
  useEffect(() => {
    if (new URLSearchParams(location.search).get('demo') === '1') { enable(); setOpen(true) }
  }, [location.search, enable])

  // Ctrl+Shift+D toggles; Esc closes.
  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (e.ctrlKey && e.shiftKey && e.code === 'KeyD') {
        e.preventDefault()
        enable()
        setOpen(o => !o)
      } else if (e.key === 'Escape' && open && !comparing && !e.defaultPrevented && !document.querySelector('[aria-modal="true"]')) {
        setOpen(false)
        launcher.current?.focus()
      }
    }
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [open, comparing, enable])

  useEffect(() => { if (open && !comparing) panel.current?.focus() }, [open, comparing])

  const turnOff = () => { setDemoMode(false); setDemo(false); setOpen(false) }
  const closeCompare = useCallback(() => setComparing(false), [])
  const onDoctor = location.pathname.startsWith('/doctor')

  return (
    <>
      {demo && !open && !comparing && (
        <button
          ref={launcher}
          type="button"
          onClick={() => setOpen(true)}
          title="Демо симулатор (Ctrl+Shift+D)"
          className="fixed top-1/2 right-0 z-40 -translate-y-1/2 rounded-l-[var(--radius-control)] border border-r-0 border-rule bg-sheet px-1.5 py-3 text-xs font-medium text-ink-soft shadow-sm [writing-mode:vertical-rl] hover:bg-stamp-wash hover:text-stamp"
        >
          Демо
        </button>
      )}

      {open && !comparing && (
        <div
          ref={panel}
          role="dialog"
          aria-modal="false"
          aria-labelledby="sim-title"
          tabIndex={-1}
          className="vz-drawer fixed inset-y-0 right-0 z-40 flex w-[min(28rem,100vw)] flex-col border-l border-rule bg-paper shadow-[0_0_48px_rgb(24_33_58/0.18)] outline-none"
        >
          <header className="shrink-0 border-b border-rule bg-sheet px-4 pt-4 pb-3 sm:px-5">
            <div className="flex items-start gap-3">
              <div className="min-w-0 flex-1">
                <h2 id="sim-title" className="text-lg leading-tight font-semibold">Демо симулатор</h2>
                <p className="text-xs text-ink-soft">Само за презентација. Ctrl+Shift+D го отвора и затвора.</p>
              </div>
              <button type="button" onClick={() => setOpen(false)}
                className="rounded-[var(--radius-control)] border border-rule px-3 py-1.5 text-sm hover:bg-stamp-wash">
                Затвори
              </button>
            </div>
            <Tabs items={TABS} value={tab} onChange={setTab} label="Делови на симулаторот" className="mt-3" />
          </header>

          <div role="tabpanel" aria-label={TABS.find(t => t.key === tab)?.label} className="min-h-0 flex-1 overflow-y-auto px-5 py-4">
            {tab === 'demo' ? (
              <div className="grid gap-6">
                <Block title="Сценарија" hint="Настаните стигнуваат во живо кај пациентот и кај лекарот.">
                  <ScenarioButtons notify={notify} />
                </Block>
                <Block title="Спореди" hint="Цел екран: општ модел наспроти Везилка, на исто прашање.">
                  <button type="button" onClick={() => setComparing(true)}
                    className="rounded-[var(--radius-control)] bg-stamp px-4 py-2.5 text-left font-medium text-sheet hover:bg-stamp/90">
                    Отвори споредба
                  </button>
                </Block>
                <Block title="Прашања за демо" hint="Клик го внесува прашањето во разговорот на пациентот и го копира.">
                  <DemoPrompts notify={notify} />
                </Block>
              </div>
            ) : (
              <AdminPanel notify={notify} />
            )}
          </div>

          <ToastStack toasts={toasts} />
          <footer className="flex shrink-0 flex-wrap items-center gap-x-4 gap-y-1 border-t border-rule bg-sheet px-5 py-2.5 pb-[max(0.625rem,env(safe-area-inset-bottom))] text-sm">
            <a href={onDoctor ? '/' : '/doctor'} target="_blank" rel="noreferrer" className="text-stamp underline-offset-2 hover:underline">
              {onDoctor ? 'Апликација за пациентот во нов прозорец' : 'Екран на лекарот во нов прозорец'}
            </a>
            <button type="button" onClick={turnOff} className="ml-auto text-ink-soft hover:text-ink">Исклучи демо режим</button>
          </footer>
        </div>
      )}

      {comparing && <CompareView onClose={closeCompare} />}
    </>
  )
}
