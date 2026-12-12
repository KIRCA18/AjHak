"""
Builds frontend/public/registry/interactions.json: the curated drug-drug interaction rules of data/medications.json,
expanded onto the national register (drugs.json from build-drug-registry.py) through ATC codes.

    python -I frontend/scripts/build-interactions.py data/medications.json frontend/public/registry/drugs.json \
        frontend/public/registry/interactions.json

The rules are written per group ("all NSAIDs x all ACE inhibitors"), so every register substance whose ATC code
falls in a group inherits that group's rules. Titles, explanations and leaflet quotes are copied unchanged from the
curated file; nothing medical is written here. Each rule keeps its source so leaflet-derived rules can be added later.
"""
import json
import re
import sys
from collections import defaultdict

# Curated class / ingredient ids -> ATC codes (prefixes). Explicit lists where a prefix would over-match:
# M01AX also holds glucosamine and diacerein, which are not NSAIDs.
CLASS_ATC = {
    'nsaid': ['M01AA', 'M01AB', 'M01AC', 'M01AE', 'M01AG', 'M01AH', 'M01AX01', 'M01AX17'],
    'salicylates': ['N02BA'],
    'ace_inhibitor': ['C09AA'],
    'loop_diuretic': ['C03CA', 'C03CB'],
    'mra': ['C03DA'],
    'potassium_supplements': ['A12BA'],
    'ppi': ['A02BC'],
}
INGREDIENT_ATC = {
    'spironolactone': ['C03DA01'],
    'potassium': ['A12BA'],
    'acetylsalicylic_acid': ['N02BA01', 'B01AC06'],
    'pantoprazole': ['A02BC02'],
}
# Register spellings that differ from the INN.
FIX = {'quinqpril': 'quinapril', 'hydrochlorothiaside': 'hydrochlorothiazide', 'glucozamine': 'glucosamine'}


def components(substance):
    parts = [p.strip() for p in re.split(r'[,+]', substance) if p.strip()]
    return [FIX.get(p, p) for p in parts]


def main(meds_path, drugs_path, out_path):
    meds = json.load(open(meds_path, encoding='utf-8'))
    reg = json.load(open(drugs_path, encoding='utf-8'))

    # ATC codes per single-ingredient INN, from the brands themselves (a substance can carry several codes).
    inn_atc = defaultdict(set)
    for d in reg['drugs']:
        parts = components(reg['substances'][d['sub']]['name'])
        if len(parts) == 1 and d['atc']:
            inn_atc[parts[0]].add(d['atc'])
    known = sorted(inn_atc, key=len, reverse=True)

    def canonical(part):
        if part in inn_atc:
            return part
        # Salt or ester suffixes: "perindopril tert-butylamine" -> "perindopril".
        return next((k for k in known if part.startswith(k + ' ')), part)

    # Brands per INN, combinations included.
    inn_drugs = defaultdict(list)
    for i, d in enumerate(reg['drugs']):
        for p in {canonical(p) for p in components(reg['substances'][d['sub']]['name'])}:
            inn_drugs[p].append(i)

    classes = {c['id']: c for c in meds['classes']}
    ingredients = {i['id']: i for i in meds['ingredients']}

    def class_prefixes(cid):
        out = list(CLASS_ATC.get(cid, []))
        for c in meds['classes']:
            if c.get('parentId') == cid:
                out += class_prefixes(c['id'])
        return out

    def members(prefixes):
        return sorted(inn for inn, codes in inn_atc.items() if any(code.startswith(p) for code in codes for p in prefixes))

    sides, rules = {}, []
    for r in meds['rules']:
        if r['type'] != 'interaction':
            continue
        ends = []
        for end in (r['subject'], r['target']):
            sid = f"{end['kind']}:{end['id']}"
            if sid not in sides:
                if end['kind'] == 'class':
                    prefixes = class_prefixes(end['id'])
                    sides[sid] = {'id': sid, 'kind': 'class', 'name': classes[end['id']]['name'], 'inns': members(prefixes)}
                else:
                    ing = ingredients[end['id']]
                    inns = members(INGREDIENT_ATC.get(end['id'], []))
                    sides[sid] = {'id': sid, 'kind': 'ingredient', 'name': ing.get('name', end['id']), 'inns': inns}
            ends.append(sid)
        rules.append({
            'id': r['id'], 'a': ends[0], 'b': ends[1], 'severity': r['severity'], 'title': r['title'],
            'explanation': r['explanation'], 'leafletSection': r.get('leafletSection'), 'leafletQuote': r.get('leafletQuote'),
            'source': 'curated',
        })

    used = sorted({inn for s in sides.values() for inn in s['inns']})
    missing = [s['id'] for s in sides.values() if not s['inns']]
    payload = {
        'source': {
            'rules': 'Везилка, курирани правила (data/medications.json)',
            'register': reg['source']['title'],
            'latestDecision': reg['source'].get('latestDecision'),
        },
        'sides': list(sides.values()),
        'rules': rules,
        'inns': {inn: {'atc': sorted(inn_atc.get(inn, [])), 'drugs': inn_drugs.get(inn, [])} for inn in used},
    }
    with open(out_path, 'w', encoding='utf-8') as f:
        json.dump(payload, f, ensure_ascii=False, separators=(',', ':'))
    brands = len({i for inn in used for i in inn_drugs.get(inn, [])})
    print(f'{len(rules)} rules, {len(sides)} groups, {len(used)} substances, {brands} brands')
    for s in sides.values():
        print(f"  {s['id']:34} {len(s['inns']):2}  {', '.join(s['inns'])}")
    if missing:
        print('  WARNING: no register substances for', ', '.join(missing))


if __name__ == '__main__':
    if len(sys.argv) != 4:
        sys.exit('usage: build-interactions.py <medications.json> <drugs.json> <out.json>')
    main(*sys.argv[1:])
