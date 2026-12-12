"""
Builds data/ontology/*.json from external datasets, so the drug knowledge is not our own invention:

  WHO ATC      via NLM RxNav (RxNorm getRxProperty ATC level 5, RxClass level 4 as fallback)  -> atc.json
  DDInter 2.0  drug-drug interaction severities (CSV per ATC group)                        -> ddinter.json
  openFDA      drug labels: evidence quotes for our rules, sex-specific statements, % women  -> label-evidence.json,
               in clinical trials                                                               sex-differences.json
  AwareDX      sex-specific adverse-event risks mined from FDA FAERS (Chandak & Tatonetti   -> sex-differences.json
               2020, Patterns, Table S1)

Run offline, once, then commit the output: the app reads only the generated files, never these services.
    python -I tools/ontology/build_ontology.py            # uses tools/ontology/.cache when present
    python -I tools/ontology/build_ontology.py --refresh  # downloads again
Standard library only. Output is sorted and deterministic for a given download.
"""
import csv
import io
import json
import math
import re
import sys
import time
import urllib.parse
import urllib.request
import xml.etree.ElementTree as ET
import zipfile
from pathlib import Path

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
CACHE = HERE / ".cache"
OUT = ROOT / "data" / "ontology"
MEDS = ROOT / "data" / "medications.json"
REFRESH = "--refresh" in sys.argv
UA = {"User-Agent": "vezilka-ontology-build/1.0 (hackathon research tool)"}

DDINTER_URL = "https://ddinter2.scbdd.com/static/media/download/ddinter_downloads_code_{}.csv"
DDINTER_GROUPS = "ABCDHJLMNPRSV"
AWAREDX_ZIP = "https://www.ebi.ac.uk/europepmc/webservices/rest/PMC7654817/supplementaryFiles"
RXCUI = "https://rxnav.nlm.nih.gov/REST/rxcui.json?name={}"
RXPROP = "https://rxnav.nlm.nih.gov/REST/rxcui/{}/property.json?propName=ATC"
RXCLASS = "https://rxnav.nlm.nih.gov/REST/rxclass/class/byDrugName.json?drugName={}&relaSource=ATC"
OPENFDA = "https://api.fda.gov/drug/label.json?search=openfda.generic_name:%22{}%22&limit=25"
DAILYMED = "https://dailymed.nlm.nih.gov/dailymed/lookup.cfm?setid={}"

# Ingredients that no RxNorm/RxClass entry covers: looked up by hand in the WHO ATC index (atcddd.fhi.no).
ATC_MANUAL = {"magnesium": ["A12CC"]}

# Which openFDA label sentence backs each curated rule: (ingredient whose label to read, sections, pattern).
RULE_EVIDENCE = {
    "R1": ("ibuprofen", ["boxed_warning", "warnings_and_cautions", "warnings"], r"heart failure"),
    "R2": ("ibuprofen", ["drug_interactions", "warnings_and_cautions", "warnings"], r"ACE[- ]inhibitor|angiotensin"),
    "R3": ("ibuprofen", ["drug_interactions", "warnings_and_cautions", "warnings"], r"diuretic"),
    "R4": ("spironolactone", ["drug_interactions", "warnings_and_cautions", "warnings"], r"NSAID|non-?steroidal"),
    "R5": ("ibuprofen", ["warnings_and_cautions", "warnings"], r"renal"),
    "R6": ("enalapril", ["drug_interactions", "precautions", "warnings_and_cautions"], r"NSAID|non-?steroidal|aspirin"),
    "R7": ("spironolactone", ["drug_interactions", "warnings_and_cautions", "contraindications"], r"potassium supplement"),
    "R8": ("enalapril", ["drug_interactions", "precautions", "warnings_and_cautions"], r"potassium"),
    "R9": ("potassium", ["warnings_and_cautions", "warnings", "contraindications"], r"hyperkalemia"),
    "R10": ("dexamethasone", ["warnings_and_cautions", "warnings", "precautions", "adverse_reactions"], r"diabet|glucose"),
    "R11": ("dexamethasone", ["warnings_and_cautions", "warnings", "precautions"], r"heart failure|fluid retention|salt"),
    "R12": ("amoxicillin", ["contraindications", "warnings_and_cautions", "warnings"], r"hypersensitivity|penicillin"),
    "R13": ("metformin", ["contraindications", "boxed_warning"], r"eGFR|renal"),
    "R14": ("metformin", ["dosage_and_administration", "warnings_and_cautions"], r"45"),
    "R15": ("metformin", ["dosage_and_administration", "warnings_and_cautions"], r"eGFR"),
    "R16": ("codeine", ["warnings_and_cautions", "warnings", "use_in_specific_populations"], r"renal|elderly|geriatric"),
    "R17": ("caffeine", ["warnings", "do_not_use", "ask_doctor", "stop_use"], r"heart|palpitation|rapid"),
    "R19": ("pseudoephedrine", ["ask_doctor", "do_not_use", "warnings"], r"blood pressure"),
    "R20": ("pseudoephedrine", ["ask_doctor", "do_not_use", "warnings"], r"heart disease"),
    "R21": ("pantoprazole", ["warnings_and_cautions", "drug_interactions"], r"hypomagnes|diuretic"),
    "S1": ("zolpidem", ["dosage_and_administration"], r"\b5 mg for women"),
}

SEX_SECTIONS = ["boxed_warning", "dosage_and_administration", "warnings_and_cautions", "warnings", "adverse_reactions",
                "use_in_specific_populations", "geriatric_use", "pharmacokinetics", "clinical_pharmacology",
                "pharmacodynamics", "clinical_studies"]
SEX_WORD = re.compile(r"\b(women|woman|female|females|gender|sex)\b", re.I)
COMPARE = re.compile(r"\b(higher|lower|greater|more|less|differ\w*|increase\w*|decrease\w*|than|recommended|"
                     r"slower|faster|clearance|no (?:significant|clinically))\b", re.I)
SALT_WORDS = {"magnesium", "magnesium oxide", "potassium", "sodium", "calcium"}
SKIP = re.compile(r"pregnan|lactat|nursing|breast-?fe|childbearing|contracept|fertility|\brats?\b|\bmice\b|\bdogs?\b|"
                  r"malformation|women exposed|birth defect|preeclamp|eclamp|"
                  # shown on a pitch screen: keep anatomy and sexual function out of the quotes
                  r"genital|mycotic|vagin|vulv|penil|penis|erecti|sexual|menstru|urinary|bladder|"
                  r"pediatric|neonat|infant|embryo|fetal|fetus|labor and delivery|male morphogenesis", re.I)
QUANTIFIED = re.compile(r"\d+\s?% (?:higher|lower|greater|less|more)|(?:clearance|exposure|concentrations?)\b[^.]{0,40}"
                        r"\b(?:higher|lower|greater|reduced|increased)\b|more frequently in (?:women|female)", re.I)
TRIAL_PCT = re.compile(r"(\d{1,3}(?:\.\d)?)\s?% (?:were )?(?:women|female)", re.I)

# AwareDX: MedDRA groups that read as patient-relevant effects (administrative/report artefacts are left out).
AWARE_SKIP = {"Administration site reactions", "Exposures, chemical injuries and poisoning", "Fatal outcomes",
              "General system disorders NEC", "Medication errors", "Product quality issues",
              "Injuries NEC", "Bone and joint injuries", "Procedural related injuries and complications NEC",
              "Therapeutic and nontherapeutic effects (excl toxicity)", "Pregnancy, labour, delivery and postpartum conditions",
              "Reproductive system and breast disorders", "Congenital and hereditary disorders"}
AWARE_MIN = 0.4   # the CI bound nearest zero must be at least this far from it (ROR >= ~1.5)
AWARE_TOP = 3
AWARE_SPECIFIC = 0.05  # drop (event, sex) groups skewed that way for >= 5% of all AwareDX drugs (background, not drug)


def log(*a):
    print(*a, file=sys.stderr)


def fetch(url, name, binary=False, retries=6):
    CACHE.mkdir(parents=True, exist_ok=True)
    path = CACHE / name
    if path.exists() and not REFRESH:
        data = path.read_bytes()
    else:
        last = None
        for i in range(retries):
            try:
                with urllib.request.urlopen(urllib.request.Request(url, headers=UA), timeout=300) as r:
                    data = r.read()
                break
            except Exception as e:  # noqa: BLE001 - network: retry, then give up loudly
                last = e
                time.sleep(2 * (i + 1))
        else:
            if isinstance(last, urllib.error.HTTPError) and last.code == 404:
                data = b""
            else:
                raise RuntimeError(f"download failed: {url}: {last}")
        path.write_bytes(data)
    return data if binary else data.decode("utf-8", "replace")


def safe(s):
    return re.sub(r"[^a-z0-9]+", "_", s.lower()).strip("_")


def dump(name, obj):
    OUT.mkdir(parents=True, exist_ok=True)
    (OUT / name).write_text(json.dumps(obj, ensure_ascii=False, indent=1, sort_keys=False) + "\n", encoding="utf-8")


# ------------------------------------------------------------------ WHO ATC

def atc_for(ingredient):
    codes, via = set(), None
    for nm in ingredient["refNames"]:
        ids = json.loads(fetch(RXCUI.format(urllib.parse.quote(nm)), f"rxcui_{safe(nm)}.json") or "{}")
        for rx in (ids.get("idGroup") or {}).get("rxnormId") or []:
            prop = json.loads(fetch(RXPROP.format(rx), f"rxprop_{rx}.json") or "{}")
            for p in (prop.get("propConceptGroup") or {}).get("propConcept") or []:
                codes.add(p["propValue"])
        if codes:
            via = "RxNorm (WHO ATC level 5)"
            break
    if not codes:
        for nm in ingredient["refNames"]:
            js = json.loads(fetch(RXCLASS.format(urllib.parse.quote(nm)), f"rxclass_{safe(nm)}.json") or "{}")
            for x in (js.get("rxclassDrugInfoList") or {}).get("rxclassDrugInfo") or []:
                if x["minConcept"]["tty"] in ("IN", "PIN"):
                    codes.add(x["rxclassMinConceptItem"]["classId"])
            if codes:
                via = "RxClass (WHO ATC level 4)"
                break
    if not codes and ingredient["id"] in ATC_MANUAL:
        codes, via = set(ATC_MANUAL[ingredient["id"]]), "WHO ATC index (manual lookup)"
    return sorted(codes), via


def build_atc(meds):
    ings, mismatch = {}, []
    for i in meds["ingredients"]:
        codes, via = atc_for(i)
        member = sorted(c["id"] for c in meds["classes"]
                        if any(code.startswith(p) for code in codes for p in c.get("atc", [])))
        ings[i["id"]] = {"codes": codes, "via": via, "classIds": member if codes else None}
        hand = sorted(i.get("classIds", []))
        if codes and set(hand) - set(member):
            mismatch.append({"ingredient": i["id"], "handOnly": sorted(set(hand) - set(member)),
                             "atcOnly": sorted(set(member) - set(hand))})
        elif codes and set(member) - set(hand):
            mismatch.append({"ingredient": i["id"], "handOnly": [], "atcOnly": sorted(set(member) - set(hand))})
    return {"source": "WHO ATC/DDD index via NLM RxNav (RxNorm, RxClass)",
            "url": "https://lhncbc.nlm.nih.gov/RxNav/APIs/RxClassAPIs.html",
            "classes": {c["id"]: c.get("atc", []) for c in meds["classes"]},
            "ingredients": ings, "differencesFromHandCuration": mismatch}


# ------------------------------------------------------------------ DDInter

def build_ddinter(meds):
    names = {}
    for i in meds["ingredients"]:
        for nm in i["refNames"]:
            names.setdefault(nm.lower(), i["id"])
    pairs, seen = {}, set()
    for g in DDINTER_GROUPS:
        text = fetch(DDINTER_URL.format(g), f"ddinter_{g}.csv")
        for row in csv.DictReader(io.StringIO(text)):
            a, b = names.get((row.get("Drug_A") or "").lower()), names.get((row.get("Drug_B") or "").lower())
            if not a or not b or a == b:
                continue
            seen.update((a, b))
            key = tuple(sorted((a, b)))
            pairs[key] = {"a": key[0], "b": key[1], "level": row["Level"],
                          "ddinterIds": sorted([row["DDInterID_A"], row["DDInterID_B"]])}
    missing = sorted(i["id"] for i in meds["ingredients"] if i["id"] not in seen)
    return {"source": "DDInter 2.0 (Xiong et al., Nucleic Acids Research 2025)", "url": "https://ddinter2.scbdd.com/",
            "license": "CC BY-NC-SA 4.0",
            "pairs": [pairs[k] for k in sorted(pairs)], "ingredientsWithoutData": missing}


# ------------------------------------------------------------------ openFDA labels

def labels_for(ingredient):
    """All openFDA labels for the first reference name that has any, best (single-ingredient, richest) first."""
    for nm in ingredient["refNames"]:
        js = json.loads(fetch(OPENFDA.format(urllib.parse.quote(nm)), f"openfda_{safe(nm)}.json") or "{}")
        res = js.get("results") or []
        # the label must be about this ingredient: "ATORVASTATIN CALCIUM" for atorvastatin, never
        # "ESOMEPRAZOLE MAGNESIUM" for magnesium; combinations only for names that are not a salt word
        name = nm.upper()
        gen = lambda r: " ".join((r.get("openfda") or {}).get("generic_name") or []).upper()
        own = [r for r in res if gen(r).startswith(name)]
        res = own or ([] if nm.lower() in SALT_WORDS else [r for r in res if re.search(rf"\b{re.escape(name)}\b", gen(r))])
        if not res:
            continue

        def score(r):
            gn = " ".join((r.get("openfda") or {}).get("generic_name") or [])
            single = " AND " not in gn.upper() and "," not in gn
            return (single, "clinical_pharmacology" in r or "warnings_and_cautions" in r, len(json.dumps(r)))
        return sorted(res, key=score, reverse=True)
    return []


def sentences(text):
    for s in re.split(r"(?<=[.;])\s+(?=[A-Z(•])|\s•\s", re.sub(r"\s+", " ", text)):
        s = s.strip(" •")
        if len(s) >= 25:
            yield s


def clip(s, m, limit=420):
    """Long label runs (highlights, tables) have no full stops: keep a word-aligned window around the match."""
    if len(s) <= limit:
        return s
    a = max(0, m.start() - limit // 2)
    b = min(len(s), a + limit)
    a = s.rfind(" ", 0, a) + 1 if a > 0 else 0
    b = s.find(" ", b) if s.find(" ", b) > 0 else len(s)
    return ("…" if a > 0 else "") + s[a:b].strip() + ("…" if b < len(s) else "")


def find_quote(labels, sections, pattern):
    rx = re.compile(pattern, re.I)
    for lab in labels:
        for sec in sections:
            for chunk in lab.get(sec) or []:
                for s in sentences(chunk):
                    m = rx.search(s)
                    if m:
                        return {"setId": lab.get("set_id"), "section": sec, "quote": clip(s, m),
                                "url": DAILYMED.format(lab.get("set_id"))}
    return None


def sex_statements(labels):
    out, seen = [], set()
    for lab in labels[:5]:
        for sec in SEX_SECTIONS:
            for chunk in lab.get(sec) or []:
                for s in sentences(chunk):
                    m = SEX_WORD.search(s)
                    if not m:
                        continue
                    s = clip(s, m)
                    # PK tables run into the sentence: keep what follows the "Male and Female Patients"/"Gender" heading
                    head = list(re.finditer(r"\b(?:Male and Female Patients|Gender|Sex)\b:?\s+(?=[A-Z])", s))
                    if head and head[-1].end() < len(s) - 30:
                        s = s[head[-1].end():]
                    # trial demographics ("…, 39% women") feed trialWomenPct, not a sex-difference statement
                    if SKIP.search(s) or not COMPARE.search(s) or TRIAL_PCT.search(s):
                        continue
                    key = re.sub(r"\W+", "", s.lower())[:120]
                    if key in seen:
                        continue
                    seen.add(key)
                    stated = QUANTIFIED.search(s)  # "20% higher …", "clearance is lower in women" outweigh a hedge
                    hedged = re.search(r"\bno (?:significant|clinically|meaningful|difference)|not (?:significantly|clinically)|regardless of|consistent across", s, re.I)
                    similar = re.search(r"\b(?:are|were|is) similar|comparable", s, re.I)
                    kind = "no_difference" if similar or (hedged and not stated) else "difference"
                    out.append({"section": sec, "kind": kind, "quote": s, "setId": lab.get("set_id"),
                                "url": DAILYMED.format(lab.get("set_id"))})
    # differences first, dosing/pk before adverse-reaction tables, short quotes first
    order = {s: i for i, s in enumerate(SEX_SECTIONS)}
    out.sort(key=lambda x: (x["kind"] != "difference", not QUANTIFIED.search(x["quote"]),
                            order.get(x["section"], 99), len(x["quote"])))
    return out[:4]


def trial_share(labels):
    pct = set()
    for lab in labels[:5]:
        for sec in ("adverse_reactions", "clinical_studies"):
            for chunk in lab.get(sec) or []:
                for m in TRIAL_PCT.finditer(chunk):
                    v = float(m.group(1))
                    if 0 < v <= 100:
                        pct.add(v)
    return sorted(pct)


# ------------------------------------------------------------------ AwareDX

def awaredx_rows():
    z = zipfile.ZipFile(io.BytesIO(fetch(AWAREDX_ZIP, "awaredx_supplementary.zip", binary=True)))
    x = zipfile.ZipFile(io.BytesIO(z.read(next(n for n in z.namelist() if n.endswith("mmc2.xlsx")))))
    M = "{http://schemas.openxmlformats.org/spreadsheetml/2006/main}"
    strings = [''.join(t.text or '' for t in si.iter(M + 't'))
               for si in ET.fromstring(x.read("xl/sharedStrings.xml")).findall(M + "si")]
    rows = ET.fromstring(x.read("xl/worksheets/sheet1.xml")).find(M + "sheetData").findall(M + "row")

    def val(c):
        v = c.find(M + "v")
        return "" if v is None else (strings[int(v.text)] if c.get("t") == "s" else v.text)
    header = [val(c) for c in rows[0]]
    for r in rows[1:]:
        yield dict(zip(header, (val(c) for c in r)))


def build_awaredx(meds, mk):
    names = {}
    for i in meds["ingredients"]:
        for nm in i["refNames"]:
            names.setdefault(nm.lower(), i["id"])
    def sex_of(r):
        lo, hi = float(r["95% CI log(ROR) lower"]), float(r["95% CI log(ROR) upper"])
        return "F" if lo >= AWARE_MIN else "M" if hi <= -AWARE_MIN else None

    rows = [r for r in awaredx_rows() if r["ADR MedDRA Class"] == "hlgt"]
    # Background skew: headaches or allergic reactions are reported more by women for ~40-50% of ALL drugs. Such a
    # group says nothing about this drug, so keep only groups skewed the same way for few drugs (drug-specific).
    all_drugs, skewed = set(), {}
    for r in rows:
        all_drugs.add(r["Drug"])
        sx = sex_of(r)
        if sx:
            skewed.setdefault((r["Adverse Event"], sx), set()).add(r["Drug"])
    background = {k for k, v in skewed.items() if len(v) / len(all_drugs) >= AWARE_SPECIFIC}

    per, untranslated = {}, set()
    for r in rows:
        iid = names.get(r["Drug"].lower())
        if not iid or r["Adverse Event"] in AWARE_SKIP:
            continue
        mean, lo, hi = float(r["Mean log(ROR)"]), float(r["95% CI log(ROR) lower"]), float(r["95% CI log(ROR) upper"])
        sex = sex_of(r)
        ev = r["Adverse Event"]
        if not sex or (ev, sex) in background:
            continue
        if ev not in mk:
            untranslated.add(ev)
            continue
        per.setdefault(iid, {}).setdefault(ev, {"event": ev, "eventMk": mk[ev], "sex": sex,
                                                "logRor": round(mean, 3), "ciLow": round(lo, 3), "ciHigh": round(hi, 3),
                                                "ror": round(math.exp(abs(mean)), 2)})
    out = {}
    for iid, evs in per.items():
        sig = sorted(evs.values(), key=lambda s: -abs(s["logRor"]))
        out[iid] = [s for sex in ("F", "M") for s in [x for x in sig if x["sex"] == sex][:AWARE_TOP]]
    return out, sorted(untranslated)


# ------------------------------------------------------------------ main

def main():
    meds = json.loads(MEDS.read_text(encoding="utf-8"))
    mk = json.loads((HERE / "meddra_mk.json").read_text(encoding="utf-8"))

    atc = build_atc(meds)
    dump("atc.json", atc)
    log(f"ATC: {sum(1 for v in atc['ingredients'].values() if v['codes'])}/{len(atc['ingredients'])} ingredients coded,"
        f" {len(atc['differencesFromHandCuration'])} differ from hand curation")

    ddi = build_ddinter(meds)
    dump("ddinter.json", ddi)
    log(f"DDInter: {len(ddi['pairs'])} pairs among our ingredients; no data for {ddi['ingredientsWithoutData']}")

    labels = {i["id"]: labels_for(i) for i in meds["ingredients"]}
    evidence = {}
    for rid, (iid, secs, pat) in RULE_EVIDENCE.items():
        q = find_quote(labels.get(iid) or [], secs, pat)
        if q:
            evidence[rid] = {"dataset": "openFDA drug label", "ingredient": iid, **q}
    dump("label-evidence.json", {"source": "openFDA drug label API (FDA Structured Product Labeling)",
                                 "url": "https://open.fda.gov/apis/drug/label/", "license": "Public domain (CC0)",
                                 "rules": evidence})
    log(f"openFDA: labels for {sum(1 for v in labels.values() if v)}/{len(labels)} ingredients,"
        f" evidence for {len(evidence)}/{len(RULE_EVIDENCE)} rules: missing {sorted(set(RULE_EVIDENCE) - set(evidence))}")

    aware, untranslated = build_awaredx(meds, mk)
    if untranslated:
        log(f"AwareDX: {len(untranslated)} groups have no Macedonian label in meddra_mk.json (skipped): {untranslated}")
    sex = {}
    for i in meds["ingredients"]:
        iid = i["id"]
        entry = {"labelStatements": sex_statements(labels.get(iid) or []),
                 "trialWomenPct": trial_share(labels.get(iid) or []),
                 "awaredx": aware.get(iid, [])}
        if entry["labelStatements"] or entry["trialWomenPct"] or entry["awaredx"]:
            sex[iid] = entry
    dump("sex-differences.json", {
        "sources": [{"dataset": "openFDA drug label", "url": "https://open.fda.gov/apis/drug/label/", "license": "Public domain (CC0)"},
                    {"dataset": "AwareDX (Chandak & Tatonetti 2020, Patterns 1(7):100108), Table S1",
                     "url": "https://doi.org/10.1016/j.patter.2020.100108", "license": "CC BY-NC-ND 4.0 (non-commercial research use)",
                     "note": "logRor > 0: reported more often for women; < 0: for men. Pharmacovigilance signal, not proof of cause."}],
        "ingredients": sex})
    log(f"Sex differences: {len(sex)} ingredients; AwareDX signals for {len(aware)}")

    (OUT / "SOURCES.md").write_text(f"""# Sources of `data/ontology/`

Generated by `python -I tools/ontology/build_ontology.py` (retrieved {time.strftime('%Y-%m-%d')}). Do not edit by hand.

| File | Dataset | What it decides | License |
|---|---|---|---|
| `atc.json` | WHO ATC/DDD index via NLM RxNav (RxNorm `getRxProperty` ATC level 5; RxClass level 4 as fallback; `magnesium` looked up by hand) | Which ingredient belongs to which drug class ({sum(1 for v in atc['ingredients'].values() if v['codes'])}/{len(atc['ingredients'])} ingredients coded) | Free use with attribution to WHO Collaborating Centre for Drug Statistics Methodology and NLM |
| `ddinter.json` | DDInter 2.0, Xiong et al., *Nucleic Acids Research* 2025, https://ddinter2.scbdd.com/ | Severity of drug–drug interactions: Major → high, Moderate → moderate, Minor → low, Unknown → no finding ({len(ddi['pairs'])} pairs) | CC BY-NC-SA 4.0 (non-commercial) |
| `label-evidence.json` | openFDA drug label API (FDA Structured Product Labeling), https://open.fda.gov/apis/drug/label/ | The label sentence that backs each curated rule ({len(evidence)} rules) | Public domain (CC0) |
| `sex-differences.json` | openFDA labels (sex statements, % women in the label's trials) and AwareDX (Chandak & Tatonetti, *Patterns* 2020, https://doi.org/10.1016/j.patter.2020.100108, Table S1) | Sex-difference notes shown with a drug check ({len(sex)} ingredients) | openFDA: public domain; AwareDX article: CC BY-NC-ND 4.0 (non-commercial research use) |

AwareDX: `logRor` > 0 means the adverse event is reported more often for women, < 0 for men; kept only when the 95% CI
bound nearest zero is at least {AWARE_MIN} away (ROR ≥ ~1.5), MedDRA high-level group terms only, at most {AWARE_TOP} per sex
and drug. Groups skewed the same way for ≥ {AWARE_SPECIFIC:.0%} of all AwareDX drugs (e.g. headaches, allergic reactions:
reported more by women for almost any drug) are dropped as background rather than drug-specific. These are
pharmacovigilance signals, not proof of cause, and are shown as information only.

Not covered by any dataset (hand-curated, cited in `data/medications.json`): drug–disease and lab rules (backed by the
openFDA quote above), the three-drug "triple whammy" (Lapi et al., BMJ 2013), Macedonian brands (data.gov.mk register of
medicines) and all Macedonian wording. Metamizole and propyphenazone are not marketed in the US: no openFDA label and no
DDInter entry.
""", encoding="utf-8")


if __name__ == "__main__":
    main()
