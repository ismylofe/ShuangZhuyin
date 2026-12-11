#!/usr/bin/env python3
"""Build assets/ts.txt (Taiwan Traditional -> Simplified) from OpenCC (Apache-2.0) data.

Usage: build_ts.py <OpenCC/data/dictionary> <assets dir>
Output lines: <traditional>\t<simplified>   (phrases and single characters)
"""
import os, sys

src, out = sys.argv[1], sys.argv[2]


def load(name):
    d = {}
    with open(os.path.join(src, name), encoding='utf-8') as f:
        for line in f:
            if line.startswith('#') or '\t' not in line:
                continue
            k, v = line.rstrip('\n').split('\t', 1)
            d.setdefault(k, v.split(' ')[0])
    return d


ts_chars = load('TSCharacters.txt')
ts_phr = load('TSPhrases.txt')
tw_var = load('TWVariants.txt')            # OpenCC trad -> Taiwan variant
tw_rev_phr = load('TWVariantsRevPhrases.txt')  # Taiwan phrase -> OpenCC trad phrase


def t2s(text):
    return ''.join(ts_chars.get(c, c) for c in text)


chars = dict(ts_chars)
for opencc_trad, tw in tw_var.items():
    if len(tw) == 1 and tw not in chars:
        chars[tw] = ts_chars.get(opencc_trad, opencc_trad)

phrases = {}
for k, v in ts_phr.items():
    phrases[k] = v
for tw, trad in tw_rev_phr.items():
    phrases.setdefault(tw, ts_phr.get(trad, t2s(trad)))

n = 0
with open(os.path.join(out, 'ts.txt'), 'w', encoding='utf-8') as f:
    for k in sorted(phrases):
        if phrases[k] != k:
            f.write(k + '\t' + phrases[k] + '\n'); n += 1
    for k in sorted(chars):
        if chars[k] != k:
            f.write(k + '\t' + chars[k] + '\n'); n += 1
print('ts entries:', n, 'phrases:', len(phrases))
