"""The calmer night themes (N-359, NEXT_SESSION › 2.1.0 calmer night plan): the values of the demo the owner picked.

The owner, 2026-12-21: the five night sets' light cards and bright colours "hurt the eyes in a dark environment"; of the
demo's looks (Frosted, Unslop, Unslop strict, Material 3) they chose "Unslop with the darker Cobalt page (unslop strict)".
Unslop's rules (.claude/skills/unslop/references/signs.md, tokens.md): on a dark screen depth comes from surface steps
and hairlines, not light blocks, glass or shadows; one accent, used on the selection and one key figure; the main button
on dark may be off-white with dark words. In its polish mode the owner's page colours stay, except Cobalt's, which takes
the strict look's page (a ramp tinted toward the theme's hue, chroma 8, tone 7).

This prints the demo's numbers and their contrast. It is where the build starts, not the finished palettes: part 2 of
the plan rewrites night_sets.py to these rules and solves what this leaves failing (Jade's status colours and its
secondary words on the raised step). HCT (tone = CIE L*) from Material's colour library: pip install materialyoucolor.

    python3 docs/redesign/tools/night_unslop.py
"""
from materialyoucolor.hct import Hct

# name: page, ink, secondary, muted, accent, (success, fault, caution)  (Looks.kt / Tokens.kt as of 2.1.0-rc14)
T = {
    'Dark': ('#0B0B0D', '#F4F4F7', '#C9C9CF', '#9A9AA2', '#F4F4F7', ('#65D68A', '#F9736F', '#FAAF58')),
    'Orchid': ('#2D1238', '#F6F1FC', '#B0ACB6', '#9A96A0', '#B0FF1A', ('#65D68A', '#FB716D', '#F8B05D')),
    'Cobalt': ('#0130D8', '#EEF4FE', '#D1D7E1', '#B7BDC7', '#FF2E86', ('#65D68A', '#FEA779', '#E2D66B')),
    'Espresso': ('#3A1D12', '#FAF2E9', '#BEB6AC', '#A69F95', '#19D3E6', ('#65D68A', '#FD736F', '#F8B05D')),
    'Radar': ('#111A2B', '#EDF4FE', '#A3A9B3', '#8D949D', '#3DFF8B', ('#9ADA5E', '#FB716D', '#F8B05D')),
    'Jade': ('#0F5B4A', '#F8F3E8', '#E4DFD4', '#C9C4B9', '#FFD60A', ('#69D98D', '#FFB0AA', '#FFB189')),
}


def argb(h): return int('FF' + h[1:], 16)
def hx(n): return '#%06X' % (n & 0xFFFFFF)
def hct(h): return Hct.from_int(argb(h))
def mk(hue, chroma, tone): return hx(Hct.from_hct(hue, chroma, tone).to_int())


def lin(v):
    v /= 255
    return v / 12.92 if v <= 0.04045 else ((v + 0.055) / 1.055) ** 2.4


def lum(h):
    r, g, b = (int(h[k:k + 2], 16) for k in (1, 3, 5))
    return .2126 * lin(r) + .7152 * lin(g) + .0722 * lin(b)


def cr(a, b):
    x, y = sorted([lum(a), lum(b)])
    return (y + .05) / (x + .05)


def toned(accent):
    """The bright colour toned for the dark: its hue, chroma at most 40, tone 80. Dark's white stays as it is."""
    a = hct(accent)
    return accent if a.chroma < 8 else mk(a.hue, min(a.chroma, 40), 80)


for name, (page, ink, sec, mut, accent, status) in T.items():
    p = hct(page)
    if name == 'Cobalt':  # the strict look's page and words
        page = mk(p.hue, 8, 7)
        ink, sec, mut = mk(p.hue, 4, 94), mk(p.hue, 6, 70), mk(p.hue, 6, 56)
        p = hct(page)
    if name == 'Dark':  # Dark keeps its own steps (Tokens.kt); only its cards and buttons become solid
        card, raised, top = '#17171A', '#242428', '#2C2C31'
    else:
        card = mk(p.hue, min(p.chroma * .8, 40), p.tone + 5)      # surface: cards, the tab bar
        raised = mk(p.hue, min(p.chroma * .7, 36), p.tone + 10)   # well: buttons, fields, icon wells, chips
        top = mk(p.hue, min(p.chroma * .6, 30), p.tone + 15)      # heroRaised, the hub's status dot
    acc = toned(accent)
    on = mk(p.hue, min(p.chroma, 24), 10) if name != 'Dark' else '#0E0E10'   # words on the accent and the off-white button
    print(f'{name}: page {page}  surface {card}  well {raised}  top {top}  accent {acc}  onAccent {on}  '
          f'primary fill {ink} with {on}  ink {ink}  secondary {sec}  muted {mut}  hairline: ink at 8 %')
    for what, fg in [('ink', ink), ('secondary', sec), ('muted', mut)] + list(zip(('success', 'fault', 'caution'), status)):
        row = '  '.join(f'{where} {cr(fg, bg):4.1f}' for where, bg in (('page', page), ('surface', card), ('well', raised)))
        flag = '' if min(cr(fg, b) for b in (page, card, raised)) >= 4.5 else '   < 4.5: solve'
        print(f'    {what:9} {row}{flag}')
    print(f'    accent: on page {cr(acc, page):.1f}, on surface {cr(acc, card):.1f}; words on it {cr(on, acc):.1f}; '
          f'off-white button words {cr(on, ink):.1f}')
