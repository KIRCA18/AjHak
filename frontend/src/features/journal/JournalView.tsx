import { JournalForm } from './JournalForm'
import { JournalTimeline } from './JournalTimeline'

/** "Дневник": add an entry, then the timeline. */
export function JournalView() {
  return (
    <div className="mx-auto w-full max-w-3xl space-y-6 px-4 py-5 md:px-6">
      <h1 className="text-xl font-semibold text-ink">Дневник</h1>
      <JournalForm />
      <JournalTimeline />
    </div>
  )
}
