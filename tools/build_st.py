#!/usr/bin/env python3
"""Build assets/st.txt (Simplified -> Taiwan Traditional) from OpenCC (Apache-2.0) data.

Used to turn speech results that come back in Simplified into Traditional.
Usage: build_st.py <OpenCC/data/dictionary> <assets dir>
Output lines: <simplified>\t<traditional>[\t~]
  "~" marks a character that is also a valid Traditional character (后, 里, 干…):
  it alone does not show that a text is Simplified.
Phrases are kept only where they convert differently from character by character.
"""
import os, sys

src, out = sys.argv[1], sys.argv[2]


def load(name, first=True):
    d = {}
    with open(os.path.join(src, name), encoding='utf-8') as f:
        for line in f:
            if line.startswith('#') or '\t' not in line:
                continue
            k, v = line.rstrip('\n').split('\t', 1)
            d.setdefault(k, v.split(' ') if not first else v.split(' ')[0])
    return d


st_all = load('STCharacters.txt', first=False)
st_phr = load('STPhrases.txt')
tw_var = load('TWVariants.txt')  # OpenCC Traditional -> Taiwan form (爲 -> 為, 裏 -> 裡)


def tw(text):
    return ''.join(tw_var.get(c, c) for c in text)


chars = {k: tw(v[0]) for k, v in st_all.items()}
ambiguous = {k for k, v in st_all.items() if k in v}


def by_char(text):
    return ''.join(chars.get(c, c) for c in text)


phrases = {}
for k, v in st_phr.items():
    v = tw(v)
    if len(k) > 1 and v != by_char(k):
        phrases[k] = v

n = 0
with open(os.path.join(out, 'st.txt'), 'w', encoding='utf-8') as f:
    for k in sorted(phrases):
        f.write(k + '\t' + phrases[k] + '\n'); n += 1
    for k in sorted(chars):
        if chars[k] != k:
            f.write(k + '\t' + chars[k] + ('\t~' if k in ambiguous else '') + '\n'); n += 1
print('st entries:', n, 'phrases:', len(phrases))
