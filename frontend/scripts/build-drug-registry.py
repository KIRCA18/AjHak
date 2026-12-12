"""
Builds frontend/public/registry/drugs.json from the medicines register export on data.gov.mk
(lekovi_2019.xlsx, sheet "регистарналекови"). Standard library only.

    python -I frontend/scripts/build-drug-registry.py frontend/lekovi_2019.xlsx frontend/public/registry/drugs.json

The export's text is UTF-8 that was decoded as Windows-1252 and saved again ("ÐÐ•..."), its dates mix Excel
serial numbers with dd/mm/yyyy strings, and booleans are "t"/"f". All three are repaired here. Packages are
grouped into one entry per brand and active substance.
"""
import datetime
import json
import re
import sys
import zipfile
import xml.etree.ElementTree as ET

NS = {'m': 'http://schemas.openxmlformats.org/spreadsheetml/2006/main'}
T = '{%s}t' % NS['m']

# ATC level 1, in Macedonian.
ATC_GROUPS = {
    'A': 'Дигестивен систем и метаболизам',
    'B': 'Крв и крвотворни органи',
    'C': 'Кардиоваскуларен систем',
    'D': 'Дерматолошки лекови',
    'G': 'Урогенитален систем и полови хормони',
    'H': 'Системски хормонски препарати',
    'J': 'Антиинфективни лекови',
    'L': 'Антинеопластици и имуномодулатори',
    'M': 'Мускулно-скелетен систем',
    'N': 'Нервен систем',
    'P': 'Антипаразитарни лекови',
    'R': 'Респираторен систем',
    'S': 'Сетилни органи',
    'V': 'Разно',
}

# Reverse of Windows-1252, plus the five undefined bytes, which survive as U+0081, U+008D, ...
_CP1252 = {}
for _b in range(256):
    try:
        _CP1252[bytes([_b]).decode('cp1252')] = _b
    except UnicodeDecodeError:
        _CP1252[chr(_b)] = _b


def unmojibake(s):
    if not s or all(ord(c) < 128 for c in s):
        return s
    try:
        return bytes(_CP1252[c] for c in s).decode('utf-8')
    except (KeyError, UnicodeDecodeError):
        return s  # already proper text


def iso_date(v):
    if not v:
        return None
    v = v.strip()
    if re.fullmatch(r'\d+(\.0+)?', v):
        return (datetime.date(1899, 12, 30) + datetime.timedelta(days=int(float(v)))).isoformat()
    m = re.fullmatch(r'(\d{1,2})/(\d{1,2})/(\d{4})', v)
    if m:
        d, mo, y = map(int, m.groups())
        return datetime.date(y, mo, d).isoformat()
    m = re.fullmatch(r'(\d{4})-(\d{2})-(\d{2}).*', v)
    return m.group(0)[:10] if m else None


def read_rows(path):
    z = zipfile.ZipFile(path)
    names = set(z.namelist())
    shared = []
    if 'xl/sharedStrings.xml' in names:
        for si in ET.fromstring(z.read('xl/sharedStrings.xml')).findall('m:si', NS):
            shared.append(''.join(t.text or '' for t in si.iter(T)))
    root = ET.fromstring(z.read('xl/worksheets/sheet1.xml'))
    header = None
    for r in root.iter('{%s}row' % NS['m']):
        cells = {}
        for c in r.findall('m:c', NS):
            col = re.match(r'[A-Z]+', c.get('r')).group()
            v, t = c.find('m:v', NS), c.get('t')
            if t == 's' and v is not None:
                val = shared[int(v.text)]
            elif t == 'inlineStr':
                val = ''.join(x.text or '' for x in c.iter(T))
            else:
                val = v.text if v is not None else ''
            cells[col] = unmojibake(val or '')
        if header is None:
            header = cells
            continue
        yield {header[k]: v for k, v in cells.items() if k in header}


def issuance(text):
    if '(З)' in text:
        return 'hospital'
    if '(БР' in text:
        return 'otc'
    if '(Р)' in text:
        return 'rx'
    return 'other'


def num(v):
    try:
        f = float(v)
        return round(f, 2) if f > 0 else None
    except (TypeError, ValueError):
        return None


def main(src, out):
    rows = list(read_rows(src))
    substances, sub_index = [], {}
    drugs, drug_index = [], {}
    latest = None

    for r in rows:
        brand = re.sub(r'\s+', ' ', r.get('cyrillic_name', '')).strip()
        generic = re.sub(r'\s*,\s*', ', ', r.get('generic_name_multiple', '').strip().lower())
        atc = r.get('code', '').strip().upper()
        if not brand or not generic:
            continue
        group = atc[:1] if atc[:1] in ATC_GROUPS else 'V'
        decided = iso_date(r.get('solution_date'))
        if decided and (latest is None or decided > latest):
            latest = decided

        if generic not in sub_index:
            sub_index[generic] = len(substances)
            substances.append({'name': generic, 'atc': atc, 'group': group})
        si = sub_index[generic]

        key = (brand.upper(), si)
        if key not in drug_index:
            drug_index[key] = len(drugs)
            drugs.append({
                'name': brand, 'latin': r.get('latin_name', '').strip(), 'sub': si, 'atc': atc, 'group': group,
                'forms': [], 'strengths': [], 'issue': [], 'positive': False, 'originator': False,
                'maker': r.get('string_agg', '').strip(), 'holder': r.get('approval_carrier', '').strip(),
                'price': [None, None], 'packages': 0,
            })
        d = drugs[drug_index[key]]
        d['packages'] += 1
        for field, val in (('forms', r.get('pharmacy_form', '').strip()), ('strengths', r.get('strength', '').strip()),
                           ('issue', issuance(r.get('mode_of_issuance', '')))):
            if val and val not in d[field]:
                d[field].append(val)
        d['positive'] = d['positive'] or r.get('is_positive_list', '').strip().lower() in ('t', 'true')
        d['originator'] = d['originator'] or r.get('is_originator', '').strip().lower() in ('t', 'true')
        p = num(r.get('retail_price'))
        if p is not None:
            lo, hi = d['price']
            d['price'] = [p if lo is None else min(lo, p), p if hi is None else max(hi, p)]

    payload = {
        'source': {
            'title': 'Регистар на лекови, data.gov.mk',
            'file': src.replace('\\', '/').split('/')[-1],
            'rows': len(rows),
            'latestDecision': latest,
        },
        'groups': [{'code': k, 'name': v} for k, v in ATC_GROUPS.items()],
        'substances': substances,
        'drugs': drugs,
    }
    with open(out, 'w', encoding='utf-8') as f:
        json.dump(payload, f, ensure_ascii=False, separators=(',', ':'))
    print(f'{len(rows)} packages -> {len(drugs)} brands, {len(substances)} substances; latest decision {latest}')


if __name__ == '__main__':
    if len(sys.argv) != 3:
        sys.exit('usage: build-drug-registry.py <lekovi.xlsx> <out.json>')
    main(sys.argv[1], sys.argv[2])
