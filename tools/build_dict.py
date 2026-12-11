#!/usr/bin/env python3
"""Convert McBopomofo (MIT) raw data into the compact dictionary used by the IME.

Usage: build_dict.py <McBopomofo/Source/Data dir> <assets output dir>

Output:
  dict.txt  : one line per toneless reading
              <toneless syllables separated by space>\t(word\ttones\tfreq)...
              tones = one digit per syllable (1 none, 2 ˊ, 3 ˇ, 4 ˋ, 5 ˙)
              entries sorted by freq desc.
  assoc.txt : <char>\t<continuation> <continuation> ...  (next-word prediction)
"""
import os, sys, collections

src, out = sys.argv[1], sys.argv[2]
TONES = {'ˊ': '2', 'ˇ': '3', 'ˋ': '4', '˙': '5'}
BPMF = set(chr(c) for c in range(0x3105, 0x312A))  # ㄅ..ㄩ


def parse_syllable(s):
    tone = '1'
    body = ''
    for ch in s:
        if ch in TONES:
            tone = TONES[ch]
        elif ch in BPMF:
            body += ch
        else:
            return None
    return (body, tone) if body else None


def is_good_word(w):
    # CJK only; skip bare bopomofo symbols listed as "characters"
    return all(ord(c) > 0x2E80 for c in w) and not all(0x3100 <= ord(c) <= 0x312F for c in w)


freq = {}
with open(os.path.join(src, 'phrase.occ'), encoding='utf-8') as f:
    for line in f:
        p = line.split()
        if len(p) >= 2 and p[1].isdigit():
            freq[p[0]] = int(p[1])

het = {}  # (char, reading) -> multiplier
for i, mult in ((1, 1.0), (2, 0.08), (3, 0.02)):
    path = os.path.join(src, 'heterophony%d.list' % i)
    with open(path, encoding='utf-8') as f:
        for line in f:
            p = line.split()
            if len(p) >= 2:
                het[(p[0], p[1])] = mult
het_chars = {c for c, _ in het}

entries = collections.defaultdict(dict)  # toneless -> {(word,tones): freq}


def add(word, sylls, fq):
    parsed = [parse_syllable(s) for s in sylls]
    if any(p is None for p in parsed) or len(parsed) != len(word):
        return
    key = ' '.join(p[0] for p in parsed)
    tones = ''.join(p[1] for p in parsed)
    d = entries[key]
    d[(word, tones)] = max(d.get((word, tones), -1), fq)


seen_char = collections.Counter()
with open(os.path.join(src, 'BPMFBase.txt'), encoding='utf-8') as f:
    for line in f:
        p = line.split()
        if len(p) < 2 or len(p[0]) != 1 or not is_good_word(p[0]):
            continue
        c, r = p[0], p[1]
        base = freq.get(c, 0)
        if c in het_chars:
            fq = int(base * het.get((c, r), 0.01))
        else:
            # unknown polyphone: first listed reading wins
            fq = base if seen_char[c] == 0 else int(base * 0.3)
        seen_char[c] += 1
        add(c, [r], fq)

with open(os.path.join(src, 'BPMFMappings.txt'), encoding='utf-8') as f:
    for line in f:
        p = line.split()
        if len(p) < 3 or not is_good_word(p[0]):
            continue
        add(p[0], p[1:], freq.get(p[0], 0))

n = 0
with open(os.path.join(out, 'dict.txt'), 'w', encoding='utf-8') as f:
    for key in sorted(entries):
        items = sorted(entries[key].items(), key=lambda kv: -kv[1])
        f.write(key)
        for (w, t), fq in items:
            f.write('\t%s\t%s\t%d' % (w, t, fq))
            n += 1
        f.write('\n')

# association: phrases starting with a char
assoc = collections.defaultdict(list)
for key, d in entries.items():
    for (w, t), fq in d.items():
        if 2 <= len(w) <= 4 and fq > 20:
            assoc[w[0]].append((fq, w[1:]))
with open(os.path.join(out, 'assoc.txt'), 'w', encoding='utf-8') as f:
    for c in sorted(assoc):
        lst, seen = [], set()
        for fq, rest in sorted(assoc[c], reverse=True):
            if rest not in seen:
                seen.add(rest)
                lst.append(rest)
            if len(lst) >= 16:
                break
        f.write(c + '\t' + ' '.join(lst) + '\n')

print('readings:', len(entries), 'entries:', n, 'assoc:', len(assoc))
