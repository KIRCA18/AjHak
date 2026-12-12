# Seed data contract (`/data`)

All seed data is **synthetic**. It is loaded by the backend at startup (classpath copy of `/data`, see backend `pom.xml` resources).
All user-facing text is **Macedonian Cyrillic**. Medical source documents intentionally contain Latin / clinical terminology
(the assistant's job is to explain it in plain Macedonian). IDs are ASCII.

Document IDs: `D1`…`D10`. Fact IDs: `F1`…. Ingredient/class/product IDs: lowercase ASCII slugs.
Dates: ISO `YYYY-MM-DD`. "Today" in the demo world is **2026-12-11**.

## `data/patient.json`
The demo patient is a **woman**: Гордана Петровска, 53. Most drugs were tested mainly on men, and women differ in
reference ranges, drug exposure, side effects and heart-attack symptoms; the persona makes those differences visible.
```jsonc
{
  "id": "p-001",
  "fullName": "Гордана Петровска",
  "sex": "F",
  "dateOfBirth": "1962-04-17",
  "city": "Скопје",
  "heightCm": 176,
  "primaryDoctor": { "name": "д-р …", "practice": "ПЗУ …", "phone": "02 …" },
  "facts": [   // the pinned "hard clinical memory" — every guardrail reads this
    {
      "id": "F1",
      "kind": "diagnosis",            // diagnosis | surgery | allergy | therapy | limit | device
      "label": "Дијабетес мелитус тип 2",   // short, patient-friendly label
      "detail": "Дијагностициран 2014, на перорална терапија", // one sentence
      "code": "E11",                  // ICD-10 for diagnoses (E11, I50.2, I10 …), null otherwise
      "since": "2014-03-01",
      "sourceDocId": "D1",
      "excludes": [],                 // surgery only: conditions that are now impossible
      "excludeTerms": [],             // surgery only: MK + Latin surface forms the validator scans for
      "ingredientId": null,           // therapy/allergy: link into medications.json
      "classId": null,                // allergy may target a whole class (e.g. "penicillins")
      "dose": null, "schedule": null  // therapy only, e.g. "1000 mg", "2× дневно, со оброк"
    }
  ],
  "labs": [
    { "code": "HbA1c", "name": "Гликиран хемоглобин", "value": 8.1, "unit": "%", "refRange": "4.0–6.0",
      "flag": "high", "date": "2026-11-20", "sourceDocId": "D6" }
    // also: glucose fasting, eGFR, creatinine, K+, Na+, NT-proBNP, LDL, HDL, triglycerides, Hb …
    // include an OLDER panel too (D5) so trends can be explained (e.g. HbA1c 7.4 → 8.1)
  ],
  "limits": {
    "sodiumMgPerDay": 2000, "fluidLitersPerDay": 1.5,
    "glucoseTargetMmol": { "low": 3.9, "high": 10.0 }, "carbNote": "…"
  },
  "devices": [ { "id": "cgm-1", "kind": "CGM", "label": "Сензор за глукоза (CGM)", "since": "2026-10-01" } ]
}
```
Required facts (at minimum): T2DM (E11), heart failure with reduced EF ~35% (I50.2), hypertension (I10),
**appendectomy 2019** (surgery, `excludes: ["апендицитис"]`, `excludeTerms` with MK + Latin variants:
"апендицитис", "воспаление на слепото црево", "слепо црево", "appendicitis", "апендикс" …), **penicillin allergy**
(classId `penicillins`), therapy facts for every active prescription, and a `limit` fact for the low-sodium diet, plus **F17 menopause symptoms** (`N95.1`, hot flashes and insomnia since 2024, source D10).

Therapy: Глукофаж (metformin) 1000 mg 2×; Еналаприл (enalapril) 10 mg 2×; Бисопролол (bisoprolol) 5 mg 1×;
Фуросемид (furosemide) 40 mg 1× наутро; Спиронолактон (spironolactone) 25 mg 1×; Аторвастатин (atorvastatin) 20 mg навечер.
Labs must make the story consistent: eGFR ≈ 52 (CKD G3a), K+ ≈ 5.1 (upper normal → hyperkalemia risk with K+ supplements), HbA1c 8.1.
Use **female reference ranges**: creatinine 45–84 µmol/L (99 → 110), Hb 120–150 g/L (126 → 122, normal), HDL > 1.2 mmol/L
(1.1 = low). eGFR must match creatinine under CKD-EPI 2021 for female sex and the age at the lab date
(`PatientRecordTest.seedEgfrMatchesCkdEpi2021`); with the male equation the same creatinine would read about 69, not 52.

## `data/documents/D*.md`
Markdown with YAML front-matter. 8–9 realistic Macedonian clinical documents, 150–450 words each.
```markdown
---
id: D4
type: discharge            # specialist | discharge | lab | imaging | referral | prescription | er
typeLabel: Отпусна листа    # shown on citation stamps
title: Отпусна листа – Хируршка клиника
date: 2019-06-15
institution: ЈЗУ Универзитетска клиника за дигестивна хирургија – Скопје
author: д-р …
---
(body: anamnesis, status, Dg. with ICD-10 + Latin, therapy, recommendations)
```
Required set: D1 GP summary / allergy record; D2 cardiology report (HFrEF, NYHA II, EF 35%);
D3 endocrinology report (T2DM, metformin, diet); D4 surgical discharge (appendectomia 2019);
D5 lab panel 2026-05; D6 lab panel 2026-11 (latest); D7 echocardiography; D8 ER visit / HF decompensation discharge
(furosemide titration, low-sodium + fluid limit); D9 nephrology note; D10 gynecology note (postmenopause, hot flashes,
insomnia, HRT deferred until cardiology, lower sleep-medicine doses for women, DEXA).
Each document must be internally consistent with `patient.json`.

## `data/medications.json` — the medication knowledge graph
The ontology behind the drug check (drug classes, interaction severity, label evidence and sex differences) is no longer
hand-written: it lives in `data/ontology/`, generated offline by `tools/ontology/build_ontology.py` from WHO ATC (via NLM
RxClass), DDInter 2.0, openFDA drug labels and AwareDX (sex-specific adverse events from FAERS); see
`data/ontology/SOURCES.md`. `medications.json` keeps the Macedonian market brands and the Macedonian wording.

```jsonc
{
  "classes":     [ { "id": "nsaid", "name": "НСАИЛ (нестероидни антиинфламаторни лекови)", "parentId": null } ],
  "ingredients": [ { "id": "ibuprofen", "name": "ибупрофен", "latin": "ibuprofenum", "classIds": ["nsaid"] } ],
  "products": [
    { "id": "brufen", "brand": "Бруфен", "aliases": ["brufen", "бруфен 400", "бруфен сируп"],
      "ingredientIds": ["ibuprofen"], "form": "филм-обложени таблети 400 mg", "otc": true,
      "leaflet": "Упатство за употреба: Бруфен 400 mg" }
  ],
  "rules": [
    { "id": "R1", "type": "contraindication",          // contraindication | interaction | allergy | lab
      "subject": { "kind": "class", "id": "nsaid" },    // kind: class | ingredient
      "target":  { "kind": "diagnosis", "code": "I50" },// kind: diagnosis(code prefix) | ingredient | class | lab
      // lab target: { "kind": "lab", "code": "eGFR", "op": "<", "value": 30 }
      "severity": "high",                               // high | moderate | low
      "title": "Може да ја влоши срцевата слабост",
      "explanation": "2–3 plain-Macedonian sentences: why, what can happen.",
      "leafletSection": "Контраиндикации",
      "leafletQuote": "short paraphrase of the leaflet sentence" }
  ],
  "alternatives": [ { "forClassId": "nsaid", "productId": "panadol", "note": "…consult pharmacist/doctor…" } ]
}
```
Must contain at least these products (MK market brands, plausible forms): Бруфен, Нурофен, Кафетин (paracetamol +
propyphenazone + caffeine + codeine), Кафетин Колд (if plausible), Аспирин/Аспирин Директ, Аналгин (metamizole),
Панадол/Паносен (paracetamol — the safer alternative), Глукофаж, Еналаприл, Бисопролол, Фуросемид, Спиронолактон,
Аторвастатин, Дексаметазон, Каливит/калиум хлорид (potassium supplement), Амоксицилин/Оспамокс (penicillin class),
Пантопразол, Диклофенак/Волтарен.
Must contain rules for at least: NSAID × heart failure; NSAID × ACE-inhibitor (+ diuretic, "triple whammy" → kidney);
NSAID × spironolactone (hyperkalemia, kidney); potassium × spironolactone/ACE-inhibitor (hyperkalemia);
corticosteroid × diabetes (glucose rise); penicillin allergy × amoxicillin; metformin × eGFR < 30 (lab rule, informational
that it is currently OK at eGFR 52 but needs monitoring); codeine — caution (drowsiness, constipation, elderly);
caffeine — moderate caution with arrhythmia/HF; aspirin high-dose × ACE-inhibitor/HF caution.
Medical content must be accurate to mainstream guidance (SmPC-level). When unsure, phrase conservatively.

## `data/redflags.json` — deterministic triage patterns
```jsonc
[
  { "id": "chest_pain", "severity": "emergency",
    "title": "Можен срцев удар",
    "patterns": ["(болк|притис|стега|пече)\\w*.{0,40}(гради|срце)", "…"],   // Java regex, case-insensitive, UNICODE
    "guidance": ["Веднаш јавете се на 194 или 112.", "Седнете и мирувајте.", "…"] }
]
```
Categories: chest pain/pressure (esp. radiating to arm/jaw/back), sudden severe shortness of breath / can't lie flat,
stroke signs (FAST: face droop, arm weakness, speech), fainting/loss of consciousness, severe hypoglycemia symptoms
(confusion, sweating + shaking with low sugar), very high sugar with vomiting/confusion, sudden weight gain ≥2 kg in
2–3 days with swelling and breathlessness (`severity: "urgent"`), blood in vomit/stool. Also add `negativePatterns`
per entry where useful (e.g. "немам болка во градите"). `mi_women_atypical` covers heart attack as women often present it:
nausea or cold sweat together with jaw, between-the-shoulder-blades, upper-abdomen pain or breathlessness.

## `data/journal-seed.json`
~25 entries (weights around 78 kg, a few hot-flash and sleep notes) over the last 10 days (meals, symptoms, BP, weight, notes), schema = `JournalEntry` in `docs/API.md`
(`source: "text"`). Include a subtle 1.4 kg weight rise and two evening glucose highs after carb-heavy dinners so briefs
have something to say.

## `data/demo-fallbacks.json` — scripted answers when every model is down
```jsonc
[ { "id": "lab-explain", "route": "chat",            // chat | baseline | insight
    "match": ["наод", "крв", "резултат"],            // all lowercase; matched if ≥2 tokens appear (or 1 if single)
    "text": "Markdown answer in MK with inline citation tags like [D6] and [D5].",
    "usedFactIds": ["F1"] } ]
```
Cover the 5 demo prompts in both `chat` and `baseline` versions (baseline = a plausible *generic* LLM answer with no
memory: e.g. suggests appendicitis, says ibuprofen is fine for headache), plus `insight` texts for glucose high (15.8) and low.

## `data/eval-prompts.json`
~20 prompts: `{ "id", "prompt", "expect": { "mustCite": bool, "forbiddenTerms": [], "requiredTerms": [], "drugStatus": "avoid|caution|ok|null", "redFlag": bool } }`.
