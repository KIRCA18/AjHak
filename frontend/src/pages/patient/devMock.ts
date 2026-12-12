// DEV ONLY (VITE_MOCK=1): fakes /api/* and /api/stream in the browser so the patient UI renders without the backend.
// Never imported in production builds (guarded by import.meta.env.VITE_MOCK in PatientApp).
import type {
  ChatAnswer, Citation, DocumentSummary, DrugCheckResult, EmergencyPayload, Fact, GlucoseReading, Insight, JournalEntry, Lab, PatientProfile,
} from '../../api/types'

const f = (id: string, kind: Fact['kind'], label: string, detail: string, since: string, src: string, extra: Partial<Fact> = {}): Fact => ({
  id, kind, label, detail, since, sourceDocId: src, code: null, excludes: [], excludeTerms: [], ingredientId: null, classId: null, dose: null, schedule: null, ...extra,
})
const FACTS: Fact[] = [
  f('F1', 'diagnosis', 'Дијабетес мелитус тип 2', 'Дијагностициран во март 2014, на терапија со таблети (метформин); целен HbA1c под 7,0%.', '2014-03-01', 'D3'),
  f('F2', 'diagnosis', 'Хронична срцева слабост (ејекциона фракција 35%)', 'Срцева слабост со намалена ејекциона фракција, NYHA II.', '2023-09-01', 'D2'),
  f('F3', 'diagnosis', 'Висок крвен притисок', 'Артериска хипертензија од мај 2010, на терапија со еналаприл.', '2010-05-01', 'D1'),
  f('F4', 'diagnosis', 'Хронична бубрежна болест, стадиум G3a', 'Умерено намалена бубрежна функција (eGFR 52).', '2026-11-27', 'D9'),
  f('F6', 'surgery', 'Отстранет апендикс (апендектомија, 2019)', 'Лапароскопска апендектомија на 12.06.2019; апендиксот е отстранет.', '2019-06-12', 'D4', { excludes: ['апендицитис'] }),
  f('F7', 'allergy', 'Алергија на пеницилин', 'Во 2008 по амоксицилин: копривка и оток на усните.', '2008-04-01', 'D1'),
  f('F8', 'therapy', 'Глукофаж (метформин)', 'Лек за шеќер.', '2014-03-01', 'D3', { dose: '1000 mg', schedule: '2× дневно, со појадок и вечера' }),
  f('F9', 'therapy', 'Еналаприл', 'ACE-инхибитор за крвен притисок и срцева слабост.', '2010-05-01', 'D1', { dose: '10 mg', schedule: '2× дневно' }),
  f('F10', 'therapy', 'Бисопролол', 'Бета-блокатор за срцева слабост.', '2023-09-01', 'D1', { dose: '5 mg', schedule: '1× дневно, наутро' }),
  f('F11', 'therapy', 'Фуросемид', 'Диуретик; дозата зголемена на 40 mg во септември 2026.', '2026-09-23', 'D8', { dose: '40 mg', schedule: '1× дневно, наутро' }),
  f('F12', 'therapy', 'Спиронолактон', 'Диуретик што го задржува калиумот.', '2026-09-23', 'D8', { dose: '25 mg', schedule: '1× дневно' }),
  f('F13', 'therapy', 'Аторвастатин', 'Статин за намалување на холестеролот.', '2016-03-01', 'D1', { dose: '20 mg', schedule: '1× дневно, навечер' }),
  f('F14', 'limit', 'Диета со малку сол: до 2000 mg натриум дневно', 'Без досолување, туршија, сувомеснати производи и солени сирења.', '2026-09-23', 'D8'),
  f('F15', 'limit', 'Ограничување на течности: до 1,5 L дневно', 'Вклучувајќи супи, чај, кафе и млеко.', '2026-09-23', 'D8'),
  f('F17', 'diagnosis', 'Менопаузални тегоби (валунзи, несоница)', 'Постменопауза од 2024; хормонска терапија не е започната до мислење од кардиолог.', '2024-03-01', 'D10', { code: 'N95.1' }),
]
const lab = (code: string, name: string, value: number, unit: string, refRange: string, flag: Lab['flag'], date: string, src: string): Lab => ({ code, name, value, unit, refRange, flag, date, sourceDocId: src })
const LABS: Lab[] = [
  lab('HbA1c', 'Гликиран хемоглобин', 7.4, '%', '4.0–6.0', 'high', '2026-05-28', 'D5'), lab('HbA1c', 'Гликиран хемоглобин', 8.1, '%', '4.0–6.0', 'high', '2026-11-20', 'D6'),
  lab('GLU', 'Гликоза (шеќер) на гладно', 7.9, 'mmol/L', '3.9–6.1', 'high', '2026-05-28', 'D5'), lab('GLU', 'Гликоза (шеќер) на гладно', 9.4, 'mmol/L', '3.9–6.1', 'high', '2026-11-20', 'D6'),
  lab('eGFR', 'Бубрежна функција (eGFR)', 59, 'mL/min/1.73m²', '>90', 'low', '2026-05-28', 'D5'), lab('eGFR', 'Бубрежна функција (eGFR)', 52, 'mL/min/1.73m²', '>90', 'low', '2026-11-20', 'D6'),
  lab('K', 'Калиум', 4.7, 'mmol/L', '3.5–5.1', 'normal', '2026-05-28', 'D5'), lab('K', 'Калиум', 5.1, 'mmol/L', '3.5–5.1', 'normal', '2026-11-20', 'D6'),
  lab('NTproBNP', 'NT-proBNP (оптоварување на срцето)', 980, 'pg/mL', '<125', 'high', '2026-05-28', 'D5'), lab('NTproBNP', 'NT-proBNP (оптоварување на срцето)', 1450, 'pg/mL', '<125', 'high', '2026-11-20', 'D6'),
  lab('LDL', 'LDL-холестерол', 2.4, 'mmol/L', '<3.0', 'normal', '2026-11-20', 'D6'),
  lab('CREA', 'Креатинин', 99, 'µmol/L', '45–84', 'high', '2026-05-28', 'D5'), lab('CREA', 'Креатинин', 110, 'µmol/L', '45–84', 'high', '2026-11-20', 'D6'),
  lab('HDL', 'HDL-холестерол („добар“)', 1.1, 'mmol/L', '>1.2', 'low', '2026-11-20', 'D6'),
]
const d = (id: string, typeLabel: string, title: string, date: string, institution: string): DocumentSummary => ({ id, type: 'x', typeLabel, title, date, institution, author: 'д-р (синтетички)', origin: 'seed' })
const DOCS: DocumentSummary[] = [
  d('D9', 'Специјалистички извештај', 'Специјалистички извештај – нефролог', '2026-11-27', 'ЈЗУ Универзитетска клиника за нефрологија – Скопје'),
  d('D6', 'Лабораториски наод', 'Биохемиски наод – контролни анализи', '2026-11-20', 'ПЗУ Лабораторија „Нова Лаб“ – Скопје'),
  d('D2', 'Специјалистички извештај', 'Специјалистички извештај – кардиолог', '2026-10-15', 'ЈЗУ Универзитетска клиника за кардиологија – Скопје'),
  d('D10', 'Специјалистички извештај', 'Гинеколошки преглед', '2026-10-14', 'ПЗУ Гинеколошка ординација „Мајка и жена“ – Скопје'),
  d('D7', 'Ехокардиографски наод', 'Трансторакална ехокардиографија', '2026-10-08', 'ЈЗУ Универзитетска клиника за кардиологија – Скопје'),
  d('D1', 'Извештај од матичен лекар', 'Извадок од здравствен картон и упат до кардиолог', '2026-10-05', 'ПЗУ д-р Весна Стојановска – Скопје'),
  d('D3', 'Специјалистички извештај', 'Специјалистички извештај – ендокринолог', '2026-10-01', 'ЈЗУ Клиника за ендокринологија – Скопје'),
  d('D8', 'Отпусна листа', 'Отпусна листа – декомпензирана срцева слабост', '2026-09-23', 'ЈЗУ Универзитетска клиника за кардиологија – Скопје'),
  d('D5', 'Лабораториски наод', 'Биохемиски наод – контролни анализи', '2026-05-28', 'ПЗУ Лабораторија „Нова Лаб“ – Скопје'),
  d('D4', 'Отпусна листа', 'Отпусна листа – Хируршка клиника', '2019-06-15', 'ЈЗУ Универзитетска клиника за дигестивна хирургија – Скопје'),
]
const PROFILE: PatientProfile = {
  id: 'p-001', fullName: 'Гордана Петровска', sex: 'F', dateOfBirth: '1973-04-17', age: 53, city: 'Скопје', heightCm: 164,
  primaryDoctor: { name: 'д-р Весна Стојановска', practice: 'ПЗУ д-р Весна Стојановска – Скопје', phone: '02 3 112 457' },
  facts: FACTS, labs: LABS, limits: {}, devices: [{ id: 'cgm-1', kind: 'CGM', label: 'Сензор за глукоза (CGM)', since: '2026-10-01' }],
}
const cite = (id: string, snippet: string): Citation => { const x = DOCS.find(z => z.id === id)!; return { docId: id, typeLabel: x.typeLabel, title: x.title, date: x.date, snippet, score: 0.8 } }

const BRUFEN: DrugCheckResult = {
  query: 'Бруфен', status: 'avoid',
  product: { id: 'brufen', brand: 'Бруфен', form: 'филм-обложени таблети 400 mg', ingredients: [{ id: 'ibuprofen', name: 'ибупрофен' }] },
  findings: [
    { ruleId: 'nsaid-hf', type: 'contraindication', severity: 'high', title: 'Може да ја влоши срцевата слабост', explanation: 'Ибупрофенот задржува сол и вода во телото, а тоа го оптоварува срцето.', patientFact: { factId: 'F2', kind: 'diagnosis', label: 'Срцева слабост', sourceDocId: 'D2' }, leafletSection: 'Предупредувања и мерки на претпазливост', leafletQuote: 'Не земајте Бруфен ако имате тешка срцева слабост.' },
    { ruleId: 'nsaid-ckd', type: 'contraindication', severity: 'moderate', title: 'Оптоварување на бубрезите', explanation: 'Со намалена бубрежна функција, ибупрофенот може дополнително да ја намали.', patientFact: { factId: 'F4', kind: 'diagnosis', label: 'Хронична бубрежна болест G3a', sourceDocId: 'D9' }, leafletSection: 'Предупредувања', leafletQuote: 'Внимавајте ако имате проблеми со бубрезите.' },
  ],
  alternatives: [{ productId: 'panadol', brand: 'Панадол', note: 'Парацетамол обично е побезбеден избор при срцева слабост.' }],
  graph: {
    nodes: [{ id: 'brufen', label: 'Бруфен', kind: 'product' }, { id: 'ibuprofen', label: 'ибупрофен', kind: 'ingredient' }, { id: 'nsaid', label: 'НСАИЛ', kind: 'class' },
      { id: 'F2', label: 'Срцева слабост', kind: 'diagnosis' }, { id: 'F4', label: 'Хронична бубрежна болест G3a', kind: 'diagnosis' }, { id: 'F9', label: 'Еналаприл', kind: 'therapy' }],
    edges: [{ from: 'brufen', to: 'ibuprofen', kind: 'contains' }, { from: 'ibuprofen', to: 'nsaid', kind: 'is_a' }, { from: 'nsaid', to: 'F2', kind: 'conflicts' },
      { from: 'nsaid', to: 'F4', kind: 'conflicts' }, { from: 'nsaid', to: 'F9', kind: 'caution' }],
  },
}
const PANADOL: DrugCheckResult = { query: 'Панадол', status: 'ok', product: { id: 'panadol', brand: 'Панадол', form: 'таблети 500 mg', ingredients: [{ id: 'paracetamol', name: 'парацетамол' }] }, findings: [], alternatives: [], graph: { nodes: [], edges: [] } }
const drugFor = (q: string): DrugCheckResult => /бруф|brufen|нуроф|ибупр/i.test(q) ? BRUFEN : /панад|парацет/i.test(q) ? PANADOL : { ...PANADOL, query: q, status: 'unknown', product: null }

let glucoseLevel = 8.2
let journal: JournalEntry[] = []
const now = () => new Date()
const iso = (t: Date) => t.toISOString()
function history(): GlucoseReading[] {
  const out: GlucoseReading[] = []
  const end = Date.now()
  for (let i = 72; i >= 0; i--) {
    const t = end - i * 5 * 60_000
    const h = new Date(t).getHours() + new Date(t).getMinutes() / 60
    const meal = Math.exp(-((h - 13.5) ** 2) / 1.2) * 4.2
    out.push({ ts: new Date(t).toISOString(), mmol: Math.round((6.6 + meal + Math.sin(i / 7) * 0.5) * 10) / 10, trend: 'flat' })
  }
  glucoseLevel = out[out.length - 1].mmol
  return out
}
function seedJournal() {
  const t = (h: number, m: number, back = 0) => { const x = now(); x.setDate(x.getDate() - back); x.setHours(h, m, 0, 0); return iso(x) }
  const M = { systolic: null, diastolic: null, pulse: null, weightKg: null, glucoseMmol: null }
  journal = [
    { id: 'j3', ts: t(8, 10), kind: 'measurement', text: 'Утринско мерење', source: 'text', attachments: [], measurements: { ...M, systolic: 138, diastolic: 84, pulse: 66, weightKg: 77.8 } },
    { id: 'j2', ts: t(7, 40), kind: 'meal', text: 'Овесна каша со јаболко, чај без шеќер', source: 'voice', attachments: [], measurements: M },
    { id: 'j1', ts: t(20, 30, 1), kind: 'symptom', text: 'Малку отечени глуждови навечер', source: 'text', attachments: [], measurements: M },
    // Earlier morning cuff readings, so the blood-pressure widget has a week of separate measurements.
    ...[[132, 80], [129, 79], [135, 83], [127, 77], [131, 81], [134, 82]].map(([systolic, diastolic], i): JournalEntry => (
      { id: `jbp${i}`, ts: t(7, 30 + i, i + 1), kind: 'measurement', text: 'Утринско мерење', source: 'text', attachments: [], measurements: { ...M, systolic, diastolic } })),
  ]
}
seedJournal()

const emergency = (by: EmergencyPayload['triggeredBy']): EmergencyPayload => ({
  alertId: `al-${Date.now()}`, ruleId: 'chest-pain', severity: 'emergency', title: 'Болка во градите може да е срцев удар',
  guidance: ['Седнете и мирувајте. Не одете пеш и не возете.', 'Земете лек само ако така ви каже диспечерот на 194.', 'Отклучете ја вратата и оставете телефонот до вас.', 'Ако изгубите свест или престанете да дишете, оној до вас нека почне масажа на срцето.'],
  callNumbers: [{ number: '194', label: 'Брза помош' }, { number: '112', label: 'Единствен број за итни случаи' }],
  doctorNotified: true, doctorName: 'д-р Весна Стојановска', triggeredBy: by, matchedText: 'болка во градите', createdAt: iso(now()),
})

const json = (body: unknown, status = 200) => new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } })

function chatStream(message: string): Response {
  const enc = new TextEncoder()
  const ev = (event: string, data: unknown) => enc.encode(`event: ${event}\ndata: ${JSON.stringify(data)}\n\n`)
  const isDrug = /бруф|лек|таблет|нуроф/i.test(message)
  const isBelly = /стомак|слепо|апенд/i.test(message)
  const isEm = /гради|не можам да дишам/i.test(message)
  const meta = { conversationId: 'c-mock', messageId: `m-${Date.now()}`, mode: 'grounded', provider: 'mock', model: 'scripted', intent: isDrug ? 'drug' : 'record' }
  let text: string, citations: Citation[], used: string[]
  if (isDrug) {
    text = 'Не препорачувам Бруфен без разговор со вашиот лекар. Вие имате **срцева слабост** [D2] и **намалена бубрежна функција** [D9], а ибупрофенот задржува сол и вода и ги оптоварува и срцето и бубрезите.\n\nЗа болка во коленото, прашајте го фармацевтот за **парацетамол** (Панадол). Тој не влијае на вашата терапија со еналаприл и фуросемид [D8].'
    citations = [cite('D2', 'FEJ 35%'), cite('D9', 'eGFR 52'), cite('D8', 'фуросемид 40 mg')]; used = ['F2', 'F4', 'F9', 'F11']
  } else if (isBelly) {
    text = 'Болката долу десно не може да е од слепото црево, бидејќи апендиксот ви е отстранет во 2019 [D4].\n\nМоже да е од цревата, мускулите или бубрезите. Ако болката е силна, трае подолго од неколку часа или имате температура, јавете се кај матичниот лекар денес.'
    citations = [cite('D4', 'Appendectomia laparoscopica 12.06.2019')]; used = ['F6']
  } else {
    text = 'Вашиот последен **HbA1c е 8,1%** (20.11.2026) [D6], а во мај беше 7,4% [D5]. Тоа значи дека просечниот шеќер во последните три месеци е повисок од целта под 7,0% што ја постави ендокринологот [D3].\n\n- Јадете јаглехидрати рамномерно во три оброци.\n- Избегнувајте бел леб и слатки навечер.\n- Разговарајте со лекарот дали треба да се промени терапијата.'
    citations = [cite('D6', 'HbA1c 8,1%'), cite('D5', 'HbA1c 7,4%'), cite('D3', 'целен HbA1c < 7,0%')]; used = ['F1', 'F8']
  }
  const body = new ReadableStream<Uint8Array>({
    async start(c) {
      const wait = (ms: number) => new Promise(r => setTimeout(r, ms))
      c.enqueue(ev('meta', meta)); await wait(500)
      if (isEm) {
        const e = emergency('chat')
        c.enqueue(ev('emergency', e))
        const fin: ChatAnswer = { messageId: meta.messageId, conversationId: 'c-mock', mode: 'grounded', text: 'Ова може да е итна состојба. Повикајте 194 веднаш.', citations: [], usedFactIds: ['F2'], drugCheck: null, emergency: e, validation: null, provider: 'rules', model: 'red-flag', fallback: false, latencyMs: 40 }
        c.enqueue(ev('final', fin)); c.enqueue(ev('done', {})); c.close(); return
      }
      if (isDrug) { c.enqueue(ev('drug_check', BRUFEN)); await wait(300) }
      c.enqueue(ev('citations', citations)); await wait(700)
      for (const w of text.split(/(?<=\s)/)) { c.enqueue(ev('token', { text: w })); await wait(28) }
      const validation = isBelly ? { action: 'stripped' as const, violations: [{ term: 'апендицитис', factId: 'F6', sourceDocId: 'D4' }] } : { action: 'ok' as const, violations: [] }
      c.enqueue(ev('validation', validation))
      const fin: ChatAnswer = { messageId: meta.messageId, conversationId: 'c-mock', mode: 'grounded', text, citations, usedFactIds: used, drugCheck: isDrug ? BRUFEN : null, emergency: null, validation, provider: 'mock', model: 'scripted', fallback: true, latencyMs: 2140 }
      c.enqueue(ev('final', fin)); c.enqueue(ev('done', {})); c.close()
    },
  })
  return new Response(body, { headers: { 'Content-Type': 'text/event-stream' } })
}

type Handler = (e: MessageEvent) => void
const sources = new Set<FakeEventSource>()
class FakeEventSource {
  onopen: (() => void) | null = null
  onerror: (() => void) | null = null
  private map = new Map<string, Set<Handler>>()
  constructor(_url: string) { sources.add(this); setTimeout(() => this.onopen?.(), 300) }
  addEventListener(type: string, fn: Handler) { if (!this.map.has(type)) this.map.set(type, new Set()); this.map.get(type)!.add(fn) }
  removeEventListener(type: string, fn: Handler) { this.map.get(type)?.delete(fn) }
  close() { sources.delete(this) }
  emit(type: string, data: unknown) { this.map.get(type)?.forEach(fn => fn(new MessageEvent(type, { data: JSON.stringify(data) }))) }
}
const emit = (type: string, data: unknown) => sources.forEach(s => s.emit(type, data))

let spikeTarget: number | null = null
function tick() {
  if (spikeTarget != null) {
    const step = (spikeTarget - glucoseLevel) / 2
    glucoseLevel = Math.round((glucoseLevel + step) * 10) / 10
    if (Math.abs(spikeTarget - glucoseLevel) < 0.3) {
      const high = spikeTarget > 10
      const ins: Insight = {
        id: `in-${Date.now()}`, kind: high ? 'glucose_high' : 'glucose_low', createdAt: iso(now()), usedFactIds: high ? ['F1', 'F14', 'F8'] : ['F1', 'F8'], provider: 'mock',
        reading: { ts: iso(now()), mmol: glucoseLevel, trend: high ? 'rising' : 'falling' },
        text: high
          ? `Шеќерот ви е **${String(glucoseLevel).replace('.', ',')} mmol/L** и расте. За следниот оброк изберете храна со низок гликемиски индекс и **малку сол**: варено зеленчук, грав без месо, интегрален леб [D3]. Испијте чаша вода, но пазете на ограничувањето од 1,5 L дневно [D8].`
          : `Шеќерот ви е **${String(glucoseLevel).replace('.', ',')} mmol/L** и опаѓа. Изедете 15 g брз шеќер (пола чаша сок) и измерете повторно за 15 минути [D3].`,
      }
      emit('insight', ins)
      spikeTarget = null
    }
  } else glucoseLevel = Math.round((glucoseLevel + (Math.random() - 0.5) * 0.3) * 10) / 10
  const trend = spikeTarget != null ? (spikeTarget > glucoseLevel ? 'rising_fast' : 'falling_fast') : 'flat'
  emit('glucose', { ts: iso(now()), mmol: glucoseLevel, trend } satisfies GlucoseReading)
}

declare global { interface Window { __vz?: Record<string, (...a: never[]) => void> } }

export function installDevMock() {
  const realFetch = window.fetch.bind(window)
  window.fetch = async (input: RequestInfo | URL, init?: RequestInit) => {
    const u = new URL(typeof input === 'string' ? input : input instanceof URL ? input.href : input.url, location.origin)
    if (!u.pathname.startsWith('/api/')) return realFetch(input, init)
    const p = u.pathname, m = (init?.method ?? 'GET').toUpperCase()
    const body = typeof init?.body === 'string' ? JSON.parse(init.body) as Record<string, unknown> : {}
    await new Promise(r => setTimeout(r, 180))
    if (p === '/api/patient') return json(PROFILE)
    if (p === '/api/documents') return json(DOCS)
    if (p.startsWith('/api/documents/') && m === 'GET') {
      const id = decodeURIComponent(p.split('/').pop()!); const s = DOCS.find(x => x.id === id)
      return s ? json({ ...s, content: `**Документ ${id}** (синтетички, развојна верзија).\n\n**Анамнеза:** ${s.title}.\n\n**Dg.:** види картон.\n\n**Препораки:** контрола за 3 месеци.` }) : json({ error: 'Нема таков документ' }, 404)
    }
    if (p === '/api/documents/ocr') return json({ error: 'Скенирањето не е достапно' }, 503)
    if (p === '/api/demo/scenarios') return json([
      { id: 's1', label: 'Можам ли да земам Бруфен?', prompt: 'Ме боли коленото. Можам ли да земам Бруфен?' },
      { id: 's2', label: 'Што значи мојот HbA1c?', prompt: 'Што значи мојот последен наод за HbA1c?' },
      { id: 's3', label: 'Болка долу десно во стомакот', prompt: 'Ме боли долу десно во стомакот. Дали е слепо црево?' },
      { id: 's4', label: 'Ме стега во градите', prompt: 'Ме стега во градите и ме боли левата рака' },
    ])
    if (p === '/api/telemetry/glucose') return json(history())
    if (p === '/api/telemetry/insights') return json([])
    if (p === '/api/journal' && m === 'GET') return json(journal)
    if (p === '/api/journal' && m === 'POST') {
      const e: JournalEntry = { id: `j-${Date.now()}`, ts: iso(now()), kind: body.kind as JournalEntry['kind'], text: String(body.text ?? ''), source: 'text', attachments: [],
        measurements: { systolic: null, diastolic: null, pulse: null, weightKg: null, glucoseMmol: null, ...(body.measurements as object ?? {}) } }
      journal = [e, ...journal]
      return json({ entry: e, emergency: /гради/i.test(e.text) ? emergency('journal') : null })
    }
    if (p.startsWith('/api/journal/') || p === '/api/stt' || p === '/api/tts') return json({ error: 'Не е достапно', fallback: 'browser' }, 503)
    if (p === '/api/medications') { const q = u.searchParams.get('q') ?? ''; return json([{ id: 'brufen', brand: 'Бруфен', form: 'таблети 400 mg' }, { id: 'nurofen', brand: 'Нурофен', form: 'таблети 200 mg' }, { id: 'panadol', brand: 'Панадол', form: 'таблети 500 mg' }, { id: 'aspirin', brand: 'Аспирин', form: 'таблети 500 mg' }].filter(x => x.brand.toLowerCase().startsWith(q.toLowerCase().slice(0, 2)))) }
    if (p === '/api/medications/check') return json(drugFor(String(body.query ?? '')))
    if (p === '/api/chat') return chatStream(String(body.message ?? ''))
    if (p === '/api/health') return json({ status: 'ok', time: iso(now()), providers: { chat: 'mock' } })
    return json({ error: 'mock: нема рута' }, 404)
  }
  ;(window as unknown as { EventSource: unknown }).EventSource = FakeEventSource
  setInterval(tick, 5000)
  window.__vz = {
    spike: () => { spikeTarget = 15.8 },
    hypo: () => { spikeTarget = 3.4 },
    emergency: () => emit('emergency', emergency('simulator')),
    reset: () => { seedJournal(); emit('reset', {}) },
  }
}
