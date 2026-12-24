#!/usr/bin/env python3
"""Writes the app's Bangla file from the drafts: every tr("…") and msg("…") in the code, with its line from bn.tsv.

    python3 docs/redesign/bangla/tools/lang.py          writes app/src/main/res/raw/lang_bn.tsv, lists texts without Bangla
"""
import collections, glob, os, re, sys

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), '../../../..'))
CODE = ROOT + '/app/src/main/java/dev/nostafobic/qefto/'
PLACE = re.compile(r'\{=?\w*\}')
plain = lambda k: PLACE.sub('{}', k)

KEPT = set()    # texts with places in msg("…", part): saved, thrown or logged in English; told() knows them by their words

def keys(src):
    """The texts in tr("…") and msg("…"), pieces joined by + as one."""
    for m in re.finditer(r'\b(?:tr|msg)\(\s*(?=")', src):
        text, i = '', m.end()
        while True:
            lit = re.compile(r'"((?:[^"\\]|\\.)*)"').match(src, i)
            if not lit: break
            text += lit.group(1)
            more = re.compile(r'\s*\+\s*(?=")').match(src, lit.end())
            if not more: break
            i = more.end()
        text = text.replace('\\"', '"').replace('\\$', '$').replace('\\\\', '\\') if '\\n' not in text else text.replace('\\"', '"').replace('\\$', '$')
        if m.group().startswith('msg') and PLACE.search(text): KEPT.add(text)
        yield text

def main():
    drafts = {}
    for line in open(ROOT + '/docs/redesign/bangla/bn.tsv', encoding='utf-8'):
        if line.startswith('#') or '\t' not in line: continue
        en, bn = line.rstrip('\n').split('\t')[:2]
        if bn.strip(): drafts[plain(en)] = bn.strip()
    files = collections.OrderedDict()
    policy = open(ROOT + '/PRIVACY.md', encoding='utf-8').read().split('## The short version')[1].split('\n## ')[0]
    files['PRIVACY.md, the short version'] = [re.sub(r'\[([^]]+)]\([^)]+\)', r'\1', l[2:].replace('**', '')).strip() for l in policy.split('\n') if l.startswith('- ')]
    for f in sorted(glob.glob(CODE + '**/*.kt', recursive=True)):
        if f.endswith('design/Lang.kt'): continue
        files[f[len(CODE):-3]] = list(keys(open(f, encoding='utf-8').read()))
    out, seen, missing = ['# Bangla, line by line: the English in the code, a tab, the Bangla ("kept": msg with parts, for told). Written by docs/redesign/bangla/tools/lang.py from bn.tsv; LangTest checks it.'], set(), []
    for name, texts in files.items():
        new = [t for t in dict.fromkeys(texts) if t not in seen]
        seen.update(new)
        lines = []
        for t in new:
            bn = drafts.get(plain(t))
            if bn is None: missing.append(f'{name}: {t}'); continue
            if len(PLACE.findall(t)) != len(PLACE.findall(bn)): missing.append(f'{name}: places differ: {t}')
            lines.append(f'{t}\t{bn}' + ('\tkept' if t in KEPT else ''))
        if lines: out += [f'# {name}'] + lines
    open(ROOT + '/app/src/main/res/raw/lang_bn.tsv', 'w', encoding='utf-8').write('\n'.join(out) + '\n')
    print(sum('\t' in l for l in out), 'lines;', len(missing), 'without Bangla')
    print('\n'.join(missing))

if __name__ == '__main__': main()
