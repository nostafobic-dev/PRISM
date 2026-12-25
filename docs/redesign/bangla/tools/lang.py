#!/usr/bin/env python3
"""Writes the app's Bangla file from the drafts: every tr("…") and msg("…") in the code, with its line from bn.tsv.

    python3 docs/redesign/bangla/tools/lang.py          writes app/src/main/res/raw/lang_bn.tsv, lists texts without Bangla

The pages a browser opens on the hub (assets/hub) are read too: the texts in the HTML, and t("…") and say("…") in the scripts.
assets/hub/words.txt lists what the scripts need: their own texts and the hub's answers (msg("…") in ANSWERS).
"""
import collections, glob, os, re, sys

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), '../../../..'))
CODE = ROOT + '/app/src/main/java/dev/nostafobic/qefto/'
PLACE = re.compile(r'\{=?\w*\}')
plain = lambda k: PLACE.sub('{}', k)

WEB = ROOT + '/app/src/main/assets/hub/'
ANSWERS = ['HubAccess', 'HubBoard', 'HubHttp', 'HubLibrary', 'HubRuntime', 'HubPake', 'BroadcastSession', 'BroadcastTracks', 'ScreenFeed', 'CastNet', 'CastServer', 'PageCast']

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

def page(html):
    """The texts of a page, as WebWords.kt finds them: between tags, and read out or shown in an empty field."""
    html = re.sub(r'<svg.*?</svg>|<kbd>.*?</kbd>|<!--.*?--!?>|<script\b.*?</script\b[^>]*>', '', html, flags=re.S | re.I)
    plain_html = lambda t: t.replace('&lt;', '<').replace('&gt;', '>').replace('&quot;', '"').replace('&amp;', '&')
    found = [m.group().strip() for m in re.finditer(r'(?<=>)[^<>]*[A-Za-z][^<>]*(?=<)', html)] + [m.group(2) for m in re.finditer(r'\b(aria-label|placeholder|title|alt)="([^"]*[A-Za-z][^"]*)"', html)]
    return [plain_html(t) for t in found if t not in SAME]

# The logo: the same in every language.
SAME = {'QEFTO', 'Qefto'}

def script(js):
    """The texts in t("…") and say("…") of a script."""
    return [m.group(1).replace('\\"', '"') for m in re.finditer(r'(?<![\w.])(?:t|say)\("((?:[^"\\]|\\.)*)"', js)]

def main():
    drafts = {}
    for line in open(ROOT + '/docs/redesign/bangla/bn.tsv', encoding='utf-8'):
        if line.startswith('#') or '\t' not in line: continue
        en, bn = line.rstrip('\n').split('\t')[:2]
        if not bn.strip(): continue
        # One English text, one Bangla: a second line would quietly change the words of a page finished before.
        if drafts.get(plain(en), bn.strip()) != bn.strip(): sys.exit(f'Two lines for "{en}" in bn.tsv: "{drafts[plain(en)]}" and "{bn.strip()}". Keep one.')
        drafts[plain(en)] = bn.strip()
    files = collections.OrderedDict()
    policy = open(ROOT + '/PRIVACY.md', encoding='utf-8').read().split('## The short version')[1].split('\n## ')[0]
    files['PRIVACY.md, the short version'] = [re.sub(r'\[([^]]+)]\([^)]+\)', r'\1', l[2:].replace('**', '')).strip() for l in policy.split('\n') if l.startswith('- ')]
    for f in sorted(glob.glob(CODE + '**/*.kt', recursive=True)):
        if f.endswith('design/Lang.kt'): continue
        files[f[len(CODE):-3]] = list(keys(open(f, encoding='utf-8').read()))
    for f in ['index.html', 'watch.html']: files['hub/' + f] = page(open(WEB + f, encoding='utf-8').read())
    scripts = [t for f in sorted(glob.glob(WEB + '*.js')) for t in script(open(f, encoding='utf-8').read())]
    files['hub/*.js'] = scripts
    answers = [t for f in ANSWERS for t in re.findall(r'\bmsg\("((?:[^"\\]|\\.)*)"', open(CODE + f + '.kt', encoding='utf-8').read())]
    names = list(dict.fromkeys(scripts + answers))
    open(WEB + 'words.txt', 'w', encoding='utf-8').write('# What the pages\' scripts say and the hub answers, for WebWords.kt ("kept": with parts of the hub\'s). Written by docs/redesign/bangla/tools/lang.py; LangTest checks it.\n'
        + '\n'.join(t + ('\tkept' if t in KEPT and t in answers else '') for t in names) + '\n')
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
