# Design system: "Везилка Здравје"

## Subject, audience, job
- **Subject:** a 64-year-old in Skopje managing type 2 diabetes and heart failure, talking in Macedonian to an assistant that knows his medical record.
- **Audiences:**
  - the patient, who is older, reads Cyrillic and is wary of technology
  - his матичен лекар, who is busy and scans alerts
  - hackathon judges watching on a projector
- **Primary job:** make one thing obvious. *Every answer is grounded in your own record, and you can see exactly which part.*

## Concept: the stamped record and the thread
Two images drive the identity.
- **The stamp (печат):** Macedonian medical paperwork is authenticated with violet-blue ink stamps. Every citation and every
  pinned fact is a small stamp-like mark with a doc ID, type and date.
- **The thread:** "Везилка" means *embroiderer*. Each answer is visibly stitched to its sources. When an answer uses a fact,
  that fact in the memory rail lights up and a thin stitched (dashed) line marks it.
  **This is the one bold, memorable element.** Everything else stays quiet.

## Color tokens (Tailwind `theme.extend.colors`)
| token | hex | use |
|---|---|---|
| `paper` | `#F5F7FA` | app background (cool, not cream) |
| `sheet` | `#FFFFFF` | reading surfaces (answers, documents) |
| `ink` | `#18213A` | primary text (indigo ink, not black) |
| `ink-soft` | `#4A5470` | secondary text |
| `rule` | `#D9DEE8` | borders, dividers |
| `stamp` | `#4B3BAF` | brand, citations, links, focus ring, interactive |
| `stamp-wash` | `#ECEAFB` | stamp backgrounds, selected states |
| `thread` | `#B02A3A` | the embroidery thread accent: used *only* for the "used in this answer" stitch and the logo motif |
| `ok` | `#1F7A5A` | in range, safe |
| `caution` | `#B7791F` | caution / high glucose |
| `alarm` | `#D42A20` | emergencies **only** (the takeover, the critical alert) |

`thread` (deep embroidery red) and `alarm` (signal red) must never appear together outside the takeover. The takeover is
full-bleed `alarm` with white text.

## Type
- **UI and data:** *Golos Text* (Google Fonts, designed for Cyrillic public-service UI), 400/500/600. Use tabular numerals for values.
- **Answer voice:** *Literata* (Google Fonts, Cyrillic), 400/600, for assistant answers and documents, i.e. "the explanation
  you can read". This separates the AI's explanatory voice from the app chrome.
- Set `<html lang="mk">` so fonts use Macedonian localized glyph forms (`locl`).
- **Scale** (rem): 0.8125 / 0.9375 / 1.0625 (body) / 1.25 / 1.5 / 2 / 3. Body line-height 1.55 for sans and 1.7 for serif
  answers. Max line length about 68ch for answers.
- No ALL-CAPS labels, no mono labels, no "→" on buttons. Sentence case everywhere.

## Layout
Desktop patient view (≥1100 px), three columns: conversation history, the conversation, and a compact side panel.
The patient shell follows a clinical-journal direction: a continuous `ink` brand and conversation rail anchors the left,
while the main area stays `paper` and the graphs sit on `sheet` surfaces. The welcome screen uses a large Golos Text
greeting (semibold) with the patient's first name in `stamp`, followed by numbered question rows. Its vertical spacing
scales with the viewport height and it has no bottom padding, so it never scrolls when it fits. Navigation has a simple
stamp-colored underline. Health widgets share a compact instrument icon, title, device link and graph frame.
```
┌──────────────────────────────────────────────────────────────────────┐
│ ✣ Везилка Здравје   Разговор Картон …            Гордана Петровска ● │
├──────────────┬─────────────────────────────────────┬─────────────────┤
│ + Нов разговор│  answers on white sheets (Literata) │ ⌄ Глукоза       │
│ Можам ли да … │  [Д4 Отпусна листа, 15.06.2019]     │  ● 7,2 → Во опсег│
│ Објасни ми …  │  drug-check card inline             │  small 6h chart │
│               │                                     │   Пулс + график │
│               │                                     │ Крвен притисок  │
│               │  ─ input ──────────── 🎤 ─ Прати ─  │                 │
└──────────────┴─────────────────────────────────────┴─────────────────┘
```
- History is kept in the browser (localStorage) with each conversation's server `conversationId`; a demo reset clears it.
- The side panel contains compact health graphs: glucose (CGM), pulse (heart rate) and blood pressure.
  Pulse comes from a wearable and accepts device-sourced readings only, never journal measurements. While hardware
  integration is pending, a browser-local simulated pulse device starts with synthetic history and updates every 5 seconds;
  Devices has pause/resume and reset controls for it. Keep up to 60 readings in memory and show the latest 14; do not
  write simulation to the journal or backend. External readings can replace the simulator input.
  Blood pressure is **never a continuous feed**: no wearable measures it continuously. It is measured with a cuff on demand,
  and its graph shows the patient's journal measurements (typed, spoken or read from a photo of the cuff screen), latest 14,
  one dot per measurement. The cuff card in Devices shows the last measurement and links to the journal (`/dnevnik#merenje`
  opens the form with the measurement kind selected). Widgets have no source badge; source metadata remains on readings.
  Sidebar widgets render from the ordered `HEALTH_WIDGETS` array in `HealthWidgets.tsx`; add or reorder entries there.
  Empty feeds show a waiting state. Full records live in the record page.
  Facts used by the latest answer appear in a closed disclosure with a visible thread stitch and source links on demand.
- Tablet (768–1099 px): two columns, the conversation and the widgets; history is a closed disclosure above the widgets.
- Phone: unchanged (glucose strip above the chat, bottom tab bar).
Therapy and the journal live in their own tabs, not beside the chat.
- **Mobile (<768px):** bottom tab bar Разговор, Картон, Терапија, Дневник, Уреди. The memory rail becomes the "Картон" tab, and a
  compact "Користено: апендектомија 2019" strip shows under each answer.
- **Left alignment throughout.** The only centered content is the emergency takeover.
- **Quiet by default (all users: patient, doctor, presenter).** Show the one thing the screen is for; the rest is one tap away.
  - No eyebrows (small labels above a title), no intro or caption lines under headings, no hairline dividers inside
    cards or between list rows. Use spacing instead. Secondary facts such as sensor time, provider or institution go in a `title` tooltip.
  - Long lists show the first few items with a "Прикажи повеќе" link. Detail (fact detail and stamp, drug-check explanations,
    leaflet quotes, graph) opens on demand.
- **Hierarchy comes from surfaces:** paper background, white sheets for reading, and stamp-wash for marks. Not identical rounded cards.
  - Radius: 14px for sheets, 8px for controls, 4px for stamps (stamps look printed).
  - Shadows are almost absent: 1px `rule` borders plus a single soft elevation for the takeover and drawer.

## Components (signature details)
- daisyUI 5 supplies component behavior and styling with the `du-` prefix. Its custom `vezilka` theme maps every semantic
  color and radius to the existing tokens in `frontend/src/index.css`; do not add a second palette or automatic dark theme.
  Shared buttons and tabs, patient navigation and composer, and health cards use these components. Keep chart data,
  clinical rules, source stamps, the widget configuration array and Macedonian copy independent of the component library.
- **Citation stamp** `[D4]`: inline inside the answer as a small violet outlined mark "Д4". On hover or tap a popover shows the type label, title, date
  and snippet, and a click opens the document sheet. Below each answer is a row of full stamps:
  `Отпусна листа, 15.06.2019`, with the doc id in the corner.
- **Memory rail fact:** only the label shows. A tap opens the detail line and source stamp. When a fact is used by the current answer
  it opens by itself, its left edge shows a dashed `thread` stitch and a small "користено во одговорот" note. A brief stitch-draw animation (the one
  orchestrated motion) runs over 600ms and respects `prefers-reduced-motion`.
- **Drug check card:** show the status-tinted verdict and necessary consultation guidance by default. One native "Зошто?"
  disclosure opens the record facts, explanations, leaflet quotes, possible alternatives to discuss with a pharmacist,
  and full graph (react-force-graph-2d). Record facts have 44px source-stamp buttons that open the document; full type and
  date are available in the accessible name and tooltip. Avoid repeated guidance and nested summary panels.
- **Emergency takeover:** full-screen `alarm`. The headline is the rule title. There are two huge buttons, `194 Брза помош` and
  `112` (as `tel:` links), and numbered guidance (a real sequence). A confirmation reads "Вашиот матичен лекар д-р … е известен во 10:42". One pulse
  on the 194 button and nothing else moves. Dismiss with "Добро сум, затвори".
- **Glucose:** a large tabular value with a trend arrow and a range band (3.9–10) on the chart. Spikes are tinted `caution`.
- **Doctor view:** denser, two-pane: an alert inbox (critical items pinned and pulsing once) and a patient summary (facts, labs
  table, glucose 7d, journal, previsit brief).

## Voice of the copy
Plain Macedonian, active verbs, "ви/вие" (polite form). Errors say what happened and what to do. Empty states invite action.
Examples: "Прашајте за вашите наоди, терапија или исхрана", "Нема податок за тоа во вашиот картон."
