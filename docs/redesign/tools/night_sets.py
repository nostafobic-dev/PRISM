"""The night sets, calmer (2.1.0 calmer night plan part 2, N-359/N-361): the five night sets and Dark by unslop's rules.

Run: python3 docs/redesign/tools/night_sets.py   (needs: pip install materialyoucolor)
Prints every theme's roles, a check table and the Kotlin for design/Looks.kt.

The owner, 2026-12-21, after rc14 and two demos: the night sets' light cards and bright colours "hurt the eyes in a dark
environment"; of the demo's looks they chose "Unslop with the darker Cobalt page (unslop strict)". Started from
night_unslop.py (the demo's numbers); this solves what it left failing. Unslop's rules (.claude/skills/unslop/references/
signs.md, tokens.md): on a dark screen depth comes from surface steps and hairlines, not light blocks, glass or
shadows; one accent, kept to the selection and one key figure; the main button on dark off-white with dark words.

  page        the set's page (N-339's), except Cobalt's: the strict look's near-black navy (HCT chroma 8, tone 7)
  surface     cards, the tab bar: one step above the page in its own hue (HCT tone +5, chroma x0.8)
  well        buttons, fields, chips, icon wells: one more step (tone +10, chroma x0.7)
  heroRaised  the top step (tone +15, chroma x0.6)
  hero        = surface; onHero = ink
  line        the words at 8 % over the card (solid): dividers and outlines mostly lie on cards, and over the page
              it was the card's own tone, so they vanished there (N-361)
  accent      the bold colour toned: its hue, chroma at most 40, tone 80; blue and rose (colour-only marks) the same
  onAccent    a deep shade of the page's hue (tone 10), also the words on the off-white main button (primaryFill = ink)
  violet      = ink; green, orange = success, caution

Jade's page is a mid tone (HCT ~34), so steps upward cost contrast: its cards step down instead (-3, -6, -9). Then every word
colour (ink, secondary, muted, success, fault, caution) is lifted in HCT tone, hue and chroma kept, only as far as it
takes to read 4.5:1 (solved to 4.6) on page, surface and well; a colour that already reads stays exactly as it was.
faint (the control outline, disabled words) 3:1 on page and well. Beta67Test's distances (a status colour apart from
the words and the accent, the three apart from one another) are checked too.
"""
from materialyoucolor.hct import Hct

# name: page, ink, secondary, muted, faint, accent, (success, fault, caution), names (page, words, accent), mood
T = {
    'Dark': ('#0B0B0D', '#F4F4F7', '#C9C9CF', '#9A9AA2', '#6E6E76', '#F4F4F7', ('#65D68A', '#F9736F', '#FAAF58'), None, None),
    'Orchid': ('#2D1238', '#F6F1FC', '#B0ACB6', '#9A96A0', '#7A7680', '#B0FF1A', ('#65D68A', '#FB716D', '#F8B05D'),
               ('Plum night', 'Lilac white', 'Soft lime'), 'Plum night and a soft lime'),
    # Cobalt's page, words and status colours are new (the strict look's near-black navy; its orange error and yellow
    # caution were for the blue page): the words from night_unslop.py, the status colours the night's toned set.
    'Cobalt': (None, None, None, None, None, '#FF2E86', ('#65D68A', '#FB716D', '#F8B05D'),
               ('Ink navy', 'Mist', 'Soft pink'), 'Ink navy, soft pink spark'),
    'Espresso': ('#3A1D12', '#FAF2E9', '#BEB6AC', '#A69F95', '#857E75', '#19D3E6', ('#65D68A', '#FD736F', '#F8B05D'),
                 ('Espresso', 'Cream', 'Soft cyan'), 'Espresso and a soft cyan'),
    'Radar': ('#111A2B', '#EDF4FE', '#A3A9B3', '#8D949D', '#6D747D', '#3DFF8B', ('#9ADA5E', '#FB716D', '#F8B05D'),
              ('Midnight navy', 'Ice', 'Soft green'), 'Midnight navy and soft green'),
    # Jade: its peach caution (#FFB189), lifted the little it needs, comes too near its error pink (Beta67Test's
    # distances), so it is amber (HCT hue 78), still apart from the gold.
    'Jade': ('#0F5B4A', '#F8F3E8', '#E4DFD4', '#C9C4B9', '#A39E93', '#FFD60A', ('#69D98D', '#FFB0AA', '#F5AA00'),
             ('Deep jade', 'Parchment', 'Soft gold'), 'Deep jade and soft gold'),
}
COBALT_BLUE = '#0130D8'   # the old page, whose hue the new one keeps
# Jade's page is a mid tone (HCT ~34): steps upward (the plan's first try, then +3/+6/+9) left no room for a red error
# that both reads 4.5:1 on a card and stands apart from the words (Beta80Test: the owner's "catch the eye"); its
# words and notes all went pale. Its cards step down instead, so its own colours read better on them (N-361).
STEPS = {'Jade': (-3, -6, -9)}
WORDS, OUTLINE = 4.6, 3.05


def argb(h): return int('FF' + h[1:], 16)
def hx(n): return '#%06X' % (n & 0xFFFFFF)
def hct(h): return Hct.from_int(argb(h))
def mk(hue, chroma, tone): return hx(Hct.from_hct(hue, chroma, tone).to_int())


def lin(v):
    v /= 255
    return v / 12.92 if v <= 0.04045 else ((v + 0.055) / 1.055) ** 2.4


def rgb(h): return [int(h[k:k + 2], 16) for k in (1, 3, 5)]
def lum(h): r, g, b = rgb(h); return .2126 * lin(r) + .7152 * lin(g) + .0722 * lin(b)


def cr(a, b):
    x, y = sorted([lum(a), lum(b)])
    return (y + .05) / (x + .05)


def dist(a, b): return sum((x / 255 - y / 255) ** 2 for x, y in zip(rgb(a), rgb(b))) ** .5
def over(fg, alpha, bg): return '#%02X%02X%02X' % tuple(round(f * alpha + b * (1 - alpha)) for f, b in zip(rgb(fg), rgb(bg)))
def worst(c, backs): return min(cr(c, b) for b in backs)


def lift(c, backs, target):
    """[c] as it is if it reads [target] on every one of [backs]; else lighter in HCT tone, its hue and chroma kept."""
    if worst(c, backs) >= target: return c
    h = hct(c)
    tone = h.tone
    while tone < 99:
        tone += 0.25
        x = mk(h.hue, h.chroma, tone)
        if worst(x, backs) >= target: return x
    raise ValueError(f'{c} cannot reach {target}')


def toned(accent):
    a = hct(accent)
    return accent if a.chroma < 8 else mk(a.hue, min(a.chroma, 40), 80)


def build(name):
    page, ink, sec, mut, faint, accent, status, names, mood = T[name]
    if name == 'Cobalt':
        p = hct(COBALT_BLUE)
        page = mk(p.hue, 8, 7)
        ink, sec, mut, faint = mk(p.hue, 4, 94), mk(p.hue, 6, 70), mk(p.hue, 6, 56), mk(p.hue, 6, 42)
    p = hct(page)
    if name == 'Dark':
        surface, well, top, acc, on = '#17171A', '#242428', '#2C2C31', accent, '#0E0E10'
    else:
        a, b, c = STEPS.get(name, (5, 10, 15))
        surface = mk(p.hue, min(p.chroma * .8, 40), p.tone + a)
        well = mk(p.hue, min(p.chroma * .7, 36), p.tone + b)
        top = mk(p.hue, min(p.chroma * .6, 30), p.tone + c)
        acc = toned(accent)
        on = mk(p.hue, min(p.chroma, 24), 10)
    backs = (page, surface, well)
    R = dict(background=page, surface=surface, well=well, heroRaised=top, hero=surface, accent=acc, onAccent=on,
             primaryFill=ink, onPrimaryFill=on)
    R['ink'] = lift(ink, backs, WORDS)
    R['secondary'] = lift(sec, backs, WORDS)
    R['muted'] = lift(mut, backs, WORDS)
    R['faint'] = lift(faint, (page, well), OUTLINE)
    R['success'], R['fault'], R['caution'] = (lift(s, backs, WORDS) for s in status)
    R['line'] = over(R['ink'], .08, surface)
    R['blue'] = R['rose'] = acc
    R['violet'] = R['title'] = R['onHero'] = R['ink']
    R['green'], R['orange'] = R['success'], R['caution']
    R['primaryFill'] = R['ink']
    if name == 'Dark':  # Dark keeps every colour it has (Tokens.kt); only its cards and buttons become solid
        R.update(line='#2A2A2F', hero='#1F1F23', heroRaised='#2C2C31', onHero='#FFFFFF', blue='#7B9BFF', violet='#9B8CFF',
                 green='#6FD39A', orange='#FFA36B', rose='#FF80AB', title=R['ink'])
    return R, names, mood


def checks(name, R):
    backs = [R['background'], R['surface'], R['well']]
    rows, bad = [], []
    for role in ('ink', 'secondary', 'muted', 'success', 'fault', 'caution'):
        v = [cr(R[role], b) for b in backs]
        rows.append(f"    {role:9} page {v[0]:4.1f}  surface {v[1]:4.1f}  well {v[2]:4.1f}")
        if min(v) < 4.5: bad.append(f'{role} < 4.5')
    fv = [cr(R['faint'], b) for b in (R['background'], R['well'])]
    rows.append(f"    {'faint':9} page {fv[0]:4.1f}  well {fv[1]:4.1f}")
    if min(fv) < 3: bad.append('faint < 3')
    a = [cr(R['accent'], b) for b in backs]
    rows.append(f"    accent    page {a[0]:4.1f}  surface {a[1]:4.1f}  well {a[2]:4.1f}   words on it {cr(R['onAccent'], R['accent']):.1f}"
                f"   off-white button words {cr(R['onPrimaryFill'], R['primaryFill']):.1f}")
    if min(a) < 3: bad.append('accent mark < 3')
    if cr(R['onAccent'], R['accent']) < 4.5 or cr(R['onPrimaryFill'], R['primaryFill']) < 4.5: bad.append('button words')
    acc = hct(R['accent'])
    rows.append(f"    accent HCT chroma {acc.chroma:.0f} tone {acc.tone:.0f};  steps (tone) page {hct(R['background']).tone:.1f} "
                f"surface {hct(R['surface']).tone:.1f} well {hct(R['well']).tone:.1f} top {hct(R['heroRaised']).tone:.1f}")
    for s in ('success', 'fault', 'caution'):
        if dist(R[s], R['title']) <= .18: bad.append(f'{s} near the words')
        if dist(R[s], R['accent']) <= .18: bad.append(f'{s} near the accent')
    if not (dist(R['success'], R['fault']) > .25 and dist(R['success'], R['caution']) > .2 and dist(R['caution'], R['fault']) > .12):
        bad.append('status colours too alike')
    return rows, bad


ORDER = ('background', 'surface', 'well', 'line', 'ink', 'secondary', 'muted', 'faint', 'accent', 'onAccent',
         'primaryFill', 'onPrimaryFill', 'hero', 'heroRaised', 'onHero', 'success', 'fault', 'caution',
         'blue', 'violet', 'green', 'orange', 'rose', 'title')


def kt(R):
    c = lambda k: f"Color(0xFF{R[k][1:]})"
    return '\n'.join([
        '            dark = true,',
        f"            background = {c('background')}, surface = {c('surface')}, well = {c('well')}, line = {c('line')},",
        f"            ink = {c('ink')}, secondary = {c('secondary')}, muted = {c('muted')}, faint = {c('faint')},",
        f"            accent = {c('accent')}, onAccent = {c('onAccent')},",
        f"            primaryFill = {c('primaryFill')}, onPrimaryFill = {c('onPrimaryFill')},",
        f"            hero = {c('hero')}, heroRaised = {c('heroRaised')}, onHero = {c('onHero')},",
        f"            success = {c('success')}, fault = {c('fault')}, caution = {c('caution')},",
        f"            blue = {c('blue')}, violet = {c('violet')}, green = {c('green')}, orange = {c('orange')}, rose = {c('rose')},",
        f"            title = {c('title')},"])


if __name__ == '__main__':
    failing = False
    for name in T:
        R, names, mood = build(name)
        rows, bad = checks(name, R)
        changed = [k for k, v in zip(('ink', 'secondary', 'muted', 'faint'), T[name][1:5]) if v and R[k] != v]
        changed += [k for k, v in zip(('success', 'fault', 'caution'), T[name][6]) if R[k] != v]
        print(f"== {name}: " + '  '.join(f'{k} {R[k]}' for k in ORDER if k not in ('violet', 'green', 'orange', 'rose', 'title', 'hero', 'onHero', 'primaryFill')))
        print('\n'.join(rows))
        print(f"    lifted: {', '.join(changed) or 'nothing'}" + (f"   FAILS: {', '.join(bad)}" if bad else '   all ok'))
        failing |= bool(bad)
        if names: print(f"    mood \"{mood}\"; swatches " + ', '.join(f'"{n}" {R[k]}' for n, k in zip(names, ('background', 'ink', 'accent'))))
        print(kt(R))
    raise SystemExit(1 if failing else 0)
