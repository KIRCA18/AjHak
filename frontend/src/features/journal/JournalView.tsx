import { JournalForm } from './JournalForm'
import { JournalTimeline } from './JournalTimeline'

/** "Дневник": add an entry, then the timeline. */
export function JournalView() {
  return (
    <div className="mx-auto w-full max-w-3xl space-y-6 px-4 py-5 md:px-6">
      <header>
        <h1 className="text-xl font-semibold text-ink">Дневник</h1>
        <p className="mt-1 text-sm text-ink-soft">Запишувајте оброци, симптоми и мерења. Везилка ги користи кога одговара, а вашиот лекар ги гледа пред прегледот.</p>
      </header>
      <JournalForm />
      <JournalTimeline />
    </div>
  )
}
