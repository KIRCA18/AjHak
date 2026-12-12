"""One-off, format-preserving patch of data/medications.json: ATC prefixes per class, English reference names per
ingredient (used to look the ingredient up in RxClass/ATC, DDInter, openFDA and AwareDX), the two new women-relevant
drugs and the sex rule S1. Idempotent: skips if already applied."""
import json, re, sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
F = ROOT / "data" / "medications.json"
text = F.read_text(encoding="utf-8")
if '"refNames"' in text:
    print("already patched"); sys.exit(0)

ATC = {"nsaid": ["M01A", "N02BA"], "salicylates": ["N02BA"], "pyrazolones": ["N02BB"], "analgesic_antipyretic": ["N02BE"],
       "opioids": ["N02A", "R05DA04"], "methylxanthines": ["N06BC"], "sympathomimetic_decongestants": ["R01BA"],
       "antitussives": ["R05DA09"], "antihistamines": ["R06A"], "biguanides": ["A10BA"], "ace_inhibitor": ["C09AA"],
       "beta_blocker": ["C07AB"], "loop_diuretic": ["C03CA"], "mra": ["C03DA"], "statins": ["C10AA"],
       "corticosteroids": ["H02AB"], "potassium_supplements": ["A12BA"], "mineral_supplements": ["A12B", "A12C"],
       "penicillins": ["J01C"], "beta_lactamase_inhibitors": ["J01CG"], "ppi": ["A02BC"]}
REF = {"ibuprofen": ["ibuprofen"], "diclofenac": ["diclofenac"], "acetylsalicylic_acid": ["aspirin", "acetylsalicylic acid"],
       "metamizole": ["dipyrone", "metamizole", "metamizole sodium"], "propyphenazone": ["propyphenazone"],
       "paracetamol": ["acetaminophen", "paracetamol"], "caffeine": ["caffeine"], "codeine": ["codeine"],
       "pseudoephedrine": ["pseudoephedrine"], "dextromethorphan": ["dextromethorphan"],
       "chlorphenamine": ["chlorpheniramine", "chlorphenamine"], "metformin": ["metformin"], "enalapril": ["enalapril"],
       "bisoprolol": ["bisoprolol"], "furosemide": ["furosemide"], "spironolactone": ["spironolactone"],
       "atorvastatin": ["atorvastatin"], "dexamethasone": ["dexamethasone"], "potassium": ["potassium chloride"],
       "magnesium": ["magnesium", "magnesium oxide"], "amoxicillin": ["amoxicillin"],
       "clavulanic_acid": ["clavulanate", "clavulanic acid"], "pantoprazole": ["pantoprazole"],
       "zolpidem": ["zolpidem"], "empagliflozin": ["empagliflozin"]}
j = lambda v: json.dumps(v, ensure_ascii=False)
lists = lambda xs: "[" + ", ".join(j(x) for x in xs) + "]"

def cls(m):
    cid = m.group(1)
    return m.group(0)[:-2] + f', "atc": {lists(ATC[cid])} }}'
text, n = re.subn(r'\{ "id": "([a-z_0-9]+)", "name": "[^"]*", "parentId": (?:null|"[a-z_]+") \}', cls, text)
assert n == len(ATC), n

def ing(m):
    iid = m.group(1)
    return m.group(0)[:-2] + f', "refNames": {lists(REF[iid])} }}'
text, n = re.subn(r'\{ "id": "([a-z_0-9]+)", "name": "[^"]*", "latin": "[^"]*", "classIds": \[[^\]]*\] \}', ing, text)
assert n == 23, n

NEW_CLASSES = ''',
    { "id": "sglt2", "name": "SGLT2-инхибитори (лекови за шеќер што ги штитат срцето и бубрезите)", "parentId": null, "atc": ["A10BK"] },
    { "id": "z_hypnotics", "name": "Лекови за спиење (Z-хипнотици)", "parentId": null, "atc": ["N05CF"] }
  ],

  "ingredients": ['''
text = text.replace('\n  ],\n\n  "ingredients": [', NEW_CLASSES, 1)

NEW_INGS = ''',
    { "id": "zolpidem", "name": "золпидем", "latin": "zolpidemi tartras", "classIds": ["z_hypnotics"], "refNames": ["zolpidem"] },
    { "id": "dapagliflozin", "name": "дапаглифлозин", "latin": "dapagliflozinum", "classIds": ["sglt2"], "refNames": ["dapagliflozin"] }
  ],

  "products": ['''
text = text.replace('\n  ],\n\n  "products": [', NEW_INGS, 1)

NEW_PRODUCTS = ''',
    { "id": "zolpidem", "brand": "Золпидем", "aliases": ["zolpidem", "золпидем 10 mg", "золпидем 5 mg"],
      "ingredientIds": ["zolpidem"], "form": "филм-обложени таблети 10 mg", "otc": false,
      "leaflet": "Упатство за употреба: Золпидем 10 mg" },
    { "id": "forxiga", "brand": "Форксига", "aliases": ["forxiga", "форксига 10", "forxiga 10 mg"],
      "ingredientIds": ["dapagliflozin"], "form": "филм-обложени таблети 10 mg", "otc": false,
      "leaflet": "Упатство за употреба: Форксига 10 mg" }
  ],

  "rules": ['''
text = text.replace('\n  ],\n\n  "rules": [', NEW_PRODUCTS, 1)

NEW_RULES = ''',
    {
      "id": "S1", "type": "sex",
      "subject": { "kind": "ingredient", "id": "zolpidem" },
      "target": { "kind": "sex", "code": "F" },
      "severity": "moderate",
      "title": "Кај жените почетната доза е пониска (5 mg)",
      "explanation": "Жените го отстрануваат золпидемот од телото побавно од мажите, па наутро во крвта има повеќе од лекот. Затоа во 2013 година FDA ја намали препорачаната почетна доза за жени од 10 на 5 mg. Следното утро може да има поспаност и послабо внимание при возење. Не почнувајте лек за спиење без договор со вашиот лекар.",
      "leafletSection": "Дозирање",
      "leafletQuote": "Препорачаната почетна доза е 5 mg за жени и 5 или 10 mg за мажи, непосредно пред спиење."
    }
  ],

  "alternatives": ['''
text = text.replace('\n    }\n  ],\n\n  "alternatives": [', '\n    }' + NEW_RULES, 1)

data = json.loads(text)  # must still parse
assert len(data["classes"]) == 23 and len(data["ingredients"]) == 25 and len(data["products"]) == 25 and len(data["rules"]) == 23
F.write_text(text, encoding="utf-8")
print("patched", len(data["classes"]), len(data["ingredients"]), len(data["products"]), len(data["rules"]))
