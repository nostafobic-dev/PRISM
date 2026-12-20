"""Night themes, 2.1.0 rc3 list part 7: the owner's five sets i-v, worked out into the app's colour roles.

Run: python3 night_sets.py [out.json]   (prints every set's roles, its checks and the Kotlin for design/Looks.kt)

The owner (2026-12-19): "as the day themes has 6 themes now, you don't need to add 7 night theme, only add these" and
"you name them". Each set is three exact colours: (a) the page, 60 %; (b) "cards and others", 30 %; (c) the buttons,
10 %. Night is Dark and these five, six like the day.

The cards are light on a dark (or deep) page, so one text colour can't serve both. Each theme has two palettes:
  page   what's drawn on the page: titles, rows and wells on it, light words; `surface` is the card colour so every
         card, pop-up, menu, chip and field is drawn in it.
  cards  what's drawn on a card ([OnCard] swaps it in): the card's own wells and lines, dark words in a deep shade of
         the page's hue, status colours dark enough to read on the light card.
The buttons are the owner's bold colour on both. Where the bold colour alone doesn't stand 3:1 from what's under it
(on the light cards, mostly), a button, the chosen tab, a toggle or a chip gets a thin edge in that palette's text
colour (Q8 A, N-332). Marks that are only a colour (a check, a live dot, a progress bar) use `blue`, the bold colour
where it reads 3:1, else a deep shade of its hue that does.
"""
import json, math, os, sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from night_palettes import oklch, to_oklch, cr, dist  # noqa: E402

# The owner's sets, in their order, with the names given here.
SETS = {
    'Orchid':   dict(page='#2D1238', cards='#E6D9F7', bold='#B0FF1A', names=('Plum night', 'Lilac', 'Lime'),
                     mood='Plum night, lilac cards and a lime spark'),
    'Cobalt':   dict(page='#0130D8', cards='#EAF1FF', bold='#FF2E86', names=('Cobalt blue', 'Ice', 'Hot pink'),
                     mood='Cobalt blue, ice cards and hot pink'),
    'Espresso': dict(page='#3A1D12', cards='#F3E4D0', bold='#19D3E6', names=('Espresso', 'Crema', 'Cyan'),
                     mood='Espresso, cream cards and a cyan spark'),
    'Radar':    dict(page='#111A2B', cards='#9AA4B2', bold='#3DFF8B', names=('Midnight navy', 'Steel', 'Radar green'),
                     mood='Midnight navy, steel cards and radar green'),
    'Jade':     dict(page='#0F5B4A', cards='#F3EAD8', bold='#FFD60A', names=('Deep jade', 'Parchment', 'Sun yellow'),
                     mood='Deep jade, parchment cards and sun yellow'),
}

# Status hues (OKLCH hue, chroma). On the page: part 1's toned light set (night_palettes.TONES); on the cards: the same
# hues, dark enough to read 4.5:1 on the light card. A status whose hue the bold colour takes uses its neighbour.
HUES = dict(green=(152, 0.15), lime=(132, 0.17), amber=(68, 0.13), orange=(48, 0.15), yellow=(103, 0.13), red=(24, 0.17))
PAGE_TONES = dict(green=0.790, lime=0.820, amber=0.810, orange=0.770, yellow=0.865, red=0.715)
STATUS = dict(success='green', caution='amber', fault='red')
LEAN = {
    'Cobalt': dict(fault='orange', caution='yellow'),  # hot pink sits on red
    'Radar':  dict(success='lime'),                     # radar green sits on green
    'Jade':   dict(caution='orange'),                   # sun yellow sits on amber
}


def lch(h):
    return to_oklch(h)


def worst(c, backs):
    return min(cr(c, b) for b in backs)


def text_ramp(h, c, backs, dark_words):
    """ink, secondary, muted and faint on [backs]: 9 (or the most there is), 6, 4.6 and 3 to 1."""
    out = {}
    for role, target in (('ink', 9.0), ('secondary', 6.0), ('muted', 4.6), ('faint', 3.0)):
        cc = c if role == 'ink' else c * 0.8
        if dark_words:  # from the card's lightness down to near-black: the lightest that still reads
            col = None
            for i in range(0, 401):
                L = 0.70 - 0.55 * i / 400
                cand = oklch(L, cc, h)
                if worst(cand, backs) >= target:
                    col = cand
                    break
            out[role] = col or oklch(0.15, cc, h)
        else:  # from the page's lightness up to near-white: the darkest that still reads
            col = None
            for i in range(0, 401):
                L = 0.55 + 0.43 * i / 400
                cand = oklch(L, cc, h)
                if worst(cand, backs) >= target:
                    col = cand
                    break
            out[role] = col or oklch(0.98, cc, h)
    return out


def lift(L, dL):
    return max(0.0, min(1.0, L + dL))


def build(name):
    s = SETS[name]
    page, card, bold = s['page'], s['cards'], s['bold']
    Lp, Cp, Hp = lch(page)
    Lc, Cc, Hc = lch(card)
    status = dict(STATUS, **LEAN.get(name, {}))

    # ---- the page's palette ------------------------------------------------------------------------------------------
    P = dict(background=page, surface=card)
    # icon wells, tracks and selected rows on the page: a lighter dark, or on the two mid-tone pages (Cobalt, Jade) a
    # deeper tone, so the light words keep their contrast on them; hairlines a step lighter than the page
    mid = Lp > 0.35
    P['well'] = oklch(Lp - 0.06, Cp, Hp) if mid else oklch(lift(Lp, 0.07), Cp * 0.85, Hp)
    P['line'] = oklch(lift(Lp, 0.10 if mid else 0.13), Cp * 0.7, Hp)
    ramp = text_ramp(Hc, min(Cc, 0.02), [page, P['well']], dark_words=False)
    P.update(ramp)
    # the main words: near-white with a hint of the cards' hue (the dimmest that passes would read grey)
    P['ink'] = oklch(0.965, min(Cc, 0.015), Hc)
    # the hero (the Meniscus bar, the Cloud's storage card): a deeper or raised tone of the page, its words the page's
    P['hero'] = oklch(Lp - 0.07, Cp, Hp) if Lp > 0.35 else oklch(lift(Lp, 0.045), Cp * 1.1, Hp)
    P['heroRaised'] = oklch(lch(P['hero'])[0] + 0.06, Cp, Hp)
    P['onHero'] = P['ink']
    P['accent'] = bold

    # ---- the cards' palette ------------------------------------------------------------------------------------------
    C = dict(background=card, surface=card)
    C['well'] = oklch(Lc + 0.06, Cc * 0.8, Hc) if Lc < 0.8 else oklch(Lc - 0.05, Cc * 1.25, Hc)
    C['line'] = oklch(Lc - 0.09, Cc * 1.1, Hc)
    cramp = text_ramp(Hp, min(Cp, 0.09), [card, C['well']], dark_words=True)
    C.update(cramp)
    # the main words on a card: the owner's page colour where it reads 9:1 there (plum on lilac, espresso on crema),
    # else a deeper shade of its hue ([text_ramp]'s, or as dark as the hue goes: Radar's steel card allows 7.8:1)
    if worst(page, [card, C['well']]) >= 9.0:
        C['ink'] = page
    C['accent'] = bold
    C['hero'], C['heroRaised'], C['onHero'] = P['hero'], P['heroRaised'], P['onHero']

    # words on the bold colour: the cards' deep ink (it reads 4.5:1 on every set's bold colour), on both palettes
    for X in (P, C):
        X['onAccent'] = C['ink'] if cr(C['ink'], bold) >= 4.5 else '#0B0B0F'
    # the thin edge where the bold fill alone doesn't stand 3:1 from what's under it
    P['accentEdge'] = P['ink'] if cr(bold, page) < 3.0 else None
    C['accentEdge'] = C['ink'] if cr(bold, card) < 3.0 else None
    # colour-only marks (checks, live dots, progress): the bold colour where it reads, else a deep shade of its hue
    Lb, Cb, Hb = lch(bold)
    P['blue'] = bold if worst(bold, [page, P['well']]) >= 3.0 else oklch(0.9, Cb, Hb)
    if worst(bold, [card, C['well']]) >= 3.0:
        C['blue'] = bold
    else:
        C['blue'] = next(oklch(L, Cb, Hb) for L in [Lb - 0.005 * i for i in range(200)]
                         if worst(oklch(L, Cb, Hb), [card, C['well']]) >= 3.0)

    # status colours: light tones on the page, dark ones on the cards, each 4.5:1
    for role, tone in status.items():
        h, c = HUES[tone]
        P[role] = next(oklch(L, c, h) for L in [PAGE_TONES[tone] + 0.005 * i for i in range(60)]
                       if worst(oklch(L, c, h), [page, P['well']]) >= 4.5 or L >= 0.97)
        C[role] = next(oklch(L, c * 0.95, h) for L in [0.62 - 0.004 * i for i in range(120)]
                       if worst(oklch(L, c * 0.95, h), [card, C['well']]) >= 4.5)
        P[role + 'Tone'] = C[role + 'Tone'] = tone
    for X in (P, C):
        X['violet'] = X['ink']
        X['green'] = X['success']
        X['orange'] = X['caution']
        X['rose'] = X['blue']
        X['title'] = X['ink']
    return P, C


def checks(P, C):
    page, card = P['background'], C['surface']
    return {
        'page: ink': worst(P['ink'], [page, P['well']]),
        'page: secondary': worst(P['secondary'], [page, P['well']]),
        'page: muted': worst(P['muted'], [page, P['well']]),
        'page: faint': worst(P['faint'], [page, P['well']]),
        'page: success': worst(P['success'], [page, P['well']]),
        'page: caution': worst(P['caution'], [page, P['well']]),
        'page: fault': worst(P['fault'], [page, P['well']]),
        'page: bold': cr(P['accent'], page),
        'page: mark': worst(P['blue'], [page, P['well']]),
        'page: words on bold': cr(P['onAccent'], P['accent']),
        'page: hero words': cr(P['onHero'], P['hero']),
        'page: edge on page': cr(P['accentEdge'], page) if P['accentEdge'] else None,
        'card: ink': worst(C['ink'], [card, C['well']]),
        'card: secondary': worst(C['secondary'], [card, C['well']]),
        'card: muted': worst(C['muted'], [card, C['well']]),
        'card: faint': worst(C['faint'], [card, C['well']]),
        'card: success': worst(C['success'], [card, C['well']]),
        'card: caution': worst(C['caution'], [card, C['well']]),
        'card: fault': worst(C['fault'], [card, C['well']]),
        'card: bold': cr(C['accent'], card),
        'card: mark': worst(C['blue'], [card, C['well']]),
        'card: edge on card': cr(C['accentEdge'], card) if C['accentEdge'] else None,
        'card on page': cr(card, page),
        'apart: success-bold': dist(P['success'], P['accent']),
        'apart: caution-bold': dist(P['caution'], P['accent']),
        'apart: fault-bold': dist(P['fault'], P['accent']),
    }


ROLES = ['background', 'surface', 'well', 'line', 'ink', 'secondary', 'muted', 'faint', 'accent', 'onAccent', 'hero',
         'heroRaised', 'onHero', 'success', 'fault', 'caution', 'blue', 'violet', 'green', 'orange', 'rose', 'title']


def kt(X, dark, indent, cards=None):
    def c(h):
        return 'Color(0xFF%s)' % h.lstrip('#').upper()
    pad = ' ' * indent
    lines = [f"{pad}dark = {'true' if dark else 'false'},",
             f"{pad}background = {c(X['background'])}, surface = {c(X['surface'])}, well = {c(X['well'])}, line = {c(X['line'])},",
             f"{pad}ink = {c(X['ink'])}, secondary = {c(X['secondary'])}, muted = {c(X['muted'])}, faint = {c(X['faint'])},",
             f"{pad}accent = {c(X['accent'])}, onAccent = {c(X['onAccent'])},",
             f"{pad}hero = {c(X['hero'])}, heroRaised = {c(X['heroRaised'])}, onHero = {c(X['onHero'])},",
             f"{pad}success = {c(X['success'])}, fault = {c(X['fault'])}, caution = {c(X['caution'])},",
             f"{pad}blue = {c(X['blue'])}, violet = {c(X['violet'])}, green = {c(X['green'])}, orange = {c(X['orange'])}, rose = {c(X['rose'])},",
             f"{pad}title = {c(X['title'])},"]
    if X.get('accentEdge'):
        lines.append(f"{pad}accentEdge = {c(X['accentEdge'])},")
    if cards:
        lines.append(f"{pad}cards = QeftoPalette(\n{cards}\n{pad}),")
    return '\n'.join(lines)


if __name__ == '__main__':
    out = {}
    for n in SETS:
        P, C = build(n)
        ch = checks(P, C)
        out[n] = dict(owner=SETS[n], page=P, cards=C, checks=ch,
                      oklch={k: [round(x, 3) for x in lch(P[k])] for k in ('background', 'surface', 'accent', 'hero')})
        print(f"== {n}: page {P['background']} cards {C['surface']} bold {P['accent']}")
        print('   page ', {k: P[k] for k in ROLES if k not in ('violet', 'green', 'orange', 'rose', 'title')}, 'edge', P['accentEdge'])
        print('   cards', {k: C[k] for k in ROLES if k not in ('violet', 'green', 'orange', 'rose', 'title', 'hero', 'heroRaised', 'onHero')}, 'edge', C['accentEdge'])
        print('   ', '  '.join(f"{k}={v:.2f}" for k, v in ch.items() if v is not None))
        print(kt(P, True, 12, cards=kt(C, False, 16)))
    if len(sys.argv) > 1:
        json.dump(out, open(sys.argv[1], 'w'), indent=1)
