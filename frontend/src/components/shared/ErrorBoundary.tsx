import { Component, type ErrorInfo, type ReactNode } from 'react'

/** Last line of defence on stage: a render error shows a calm reload screen instead of a blank page. */
export class ErrorBoundary extends Component<{ children: ReactNode; fallback?: ReactNode }, { failed: boolean }> {
  state = { failed: false }

  static getDerivedStateFromError() { return { failed: true } }

  componentDidCatch(error: Error, info: ErrorInfo) { console.error('UI error', error, info.componentStack) }

  render() {
    if (!this.state.failed) return this.props.children
    if (this.props.fallback !== undefined) return this.props.fallback
    return (
      <main className="mx-auto flex min-h-dvh max-w-md flex-col justify-center gap-4 px-6">
        <h1 className="text-xl font-semibold text-ink">Нешто не се прикажа како што треба</h1>
        <p className="text-base text-ink-soft">Вашите податоци се зачувани. Освежете ја страницата за да продолжите.</p>
        <button
          type="button"
          onClick={() => window.location.reload()}
          className="h-11 self-start rounded-[var(--radius-control)] bg-stamp px-5 text-base font-medium text-sheet hover:bg-stamp/90"
        >
          Освежи ја страницата
        </button>
      </main>
    )
  }
}
