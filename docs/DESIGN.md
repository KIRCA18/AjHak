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
Desktop patient view (≥1100px), three columns:
```
┌──────────────────────────────────────────────────────────────────────────┐
│ ✣ Везилка Здравје        Горан Петровски, 64           [Симулатор]       │
├───────────────────┬───────────────────────────────────┬──────────────────┤
│ Што знам за вас   │  Разговор                          │ Глукоза сега     │
│  (memory rail)    │  answers on white sheets (Literata) │  9.4 mmol/L ↗    │
│  Дијагнози        │  [Д4 Отпусна листа 15.06.2019]       │  24h line chart  │
│  Операции         │  drug-check card inline            │ Терапија денес   │
│  Алергии          │                                    │ Брз запис во     │
│  Терапија         │  ─ input ─────────── 🎤 ─ Прати ─   │ дневник          │
│  Ограничувања     │                                    │                  │
└───────────────────┴───────────────────────────────────┴──────────────────┘
```
- **Mobile (<768px):** bottom tab bar Разговор, Картон, Терапија, Дневник, Уреди. The memory rail becomes the "Картон" tab, and a
  compact "Користено: апендектомија 2019" strip shows under each answer.
- **Left alignment throughout.** The only centered content is the emergency takeover.
- **Hierarchy comes from surfaces:** paper background, white sheets for reading, and stamp-wash for marks. Not identical rounded cards.
  - Radius: 14px for sheets, 8px for controls, 4px for stamps (stamps look printed).
  - Shadows are almost absent: 1px `rule` borders plus a single soft elevation for the takeover and drawer.

## Components (signature details)
- **Citation stamp** `[D4]`: inline inside the answer as a small violet outlined mark "Д4". On hover or tap a popover shows the type label, title, date
  and snippet, and a click opens the document sheet. Below each answer is a row of full stamps:
  `Отпусна листа, 15.06.2019`, with the doc id in the corner.
- **Memory rail fact:** a label plus a detail line and a source stamp. When a fact is used by the current answer, its left edge
  shows a dashed `thread` stitch and a small "користено во одговорот" note. A brief stitch-draw animation (the one
  orchestrated motion) runs over 600ms and respects `prefers-reduced-motion`.
- **Drug check card:** the status headline in plain words ("Не земајте Бруфен без да прашате лекар"), then the path:
  `Бруфен → ибупрофен → НСАИЛ ✕ Срцева слабост (Д2)`. It's drawn as a small left-to-right node path (SVG). An expandable full
  graph uses react-force-graph-2d. Then the alternatives, then "Прашајте го вашиот фармацевт или матичен лекар".
- **Emergency takeover:** full-screen `alarm`. The headline is the rule title. There are two huge buttons, `194 Брза помош` and
  `112` (as `tel:` links), and numbered guidance (a real sequence). A confirmation reads "Вашиот матичен лекар д-р … е известен во 10:42". One pulse
  on the 194 button and nothing else moves. Dismiss with "Добро сум, затвори".
- **Glucose:** a large tabular value with a trend arrow and a range band (3.9–10) on the chart. Spikes are tinted `caution`.
- **Doctor view:** denser, two-pane: an alert inbox (critical items pinned and pulsing once) and a patient summary (facts, labs
  table, glucose 7d, journal, previsit brief).

## Voice of the copy
Plain Macedonian, active verbs, "ви/вие" (polite form). Errors say what happened and what to do. Empty states invite action.
Examples: "Прашајте за вашите наоди, терапија или исхрана", "Нема податок за тоа во вашиот картон."
