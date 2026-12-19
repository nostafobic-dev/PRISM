"""Night themes, 2.1.0 part 1: today's palettes and the ones built in OKLCH by the owner's 60/30/10 rule.

Run: python3 night_palettes.py <out.json>. (The first proposal of 2026-12-18, a neutral ramp with a calm accent, is in
UNSLOP-2.1.0.md › The proposal; the owner chose the 60/30/10 rule instead.)"""
import json, math, sys

def srgb_to_lin(c):
    c = c / 255
    return c / 12.92 if c <= 0.04045 else ((c + 0.055) / 1.055) ** 2.4

def lin_to_srgb(c):
    c = max(0.0, min(1.0, c))
    v = 12.92 * c if c <= 0.0031308 else 1.055 * c ** (1 / 2.4) - 0.055
    return round(max(0, min(1, v)) * 255)

def hex_to_rgb(h):
    h = h.lstrip('#')[-6:]
    return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4))

def to_oklch(h):
    r, g, b = (srgb_to_lin(x) for x in hex_to_rgb(h))
    l = 0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b
    m = 0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b
    s = 0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b
    l, m, s = (x ** (1 / 3) for x in (l, m, s))
    L = 0.2104542553 * l + 0.7936177850 * m - 0.0040720468 * s
    a = 1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s
    bb = 0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s
    return L, math.hypot(a, bb), math.degrees(math.atan2(bb, a)) % 360

def in_gamut(L, C, H):
    a, b = C * math.cos(math.radians(H)), C * math.sin(math.radians(H))
    l = (L + 0.3963377774 * a + 0.2158037573 * b) ** 3
    m = (L - 0.1055613458 * a - 0.0638541728 * b) ** 3
    s = (L - 0.0894841775 * a - 1.2914855480 * b) ** 3
    r = 4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s
    g = -1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s
    bl = -0.0041960863 * l - 0.7034186147 * m + 1.7076147010 * s
    return (r, g, bl)

def oklch(L, C, H):
    # reduce chroma until in gamut
    while True:
        r, g, b = in_gamut(L, C, H)
        if all(-1e-4 <= x <= 1 + 1e-4 for x in (r, g, b)) or C <= 0:
            break
        C -= 0.002
    return '#%02X%02X%02X' % (lin_to_srgb(r), lin_to_srgb(g), lin_to_srgb(b))

def lum(h):
    r, g, b = (srgb_to_lin(x) for x in hex_to_rgb(h))
    return 0.2126 * r + 0.7152 * g + 0.0722 * b

def cr(a, b):
    la, lb = sorted((lum(a), lum(b)), reverse=True)
    return (la + 0.05) / (lb + 0.05)

CURRENT = {
    'Dark':     dict(background='#0B0B0D', surface='#17171A', well='#242428', line='#2A2A2F', ink='#F4F4F7', secondary='#C9C9CF', muted='#9A9AA2', faint='#6E6E76', accent='#F4F4F7', onAccent='#0E0E10', hero='#1F1F23', onHero='#FFFFFF', success='#5EDB8C', fault='#FF6359', caution='#FF8040'),
    'Obsidian': dict(background='#0B0B0D', surface='#1A1A1F', well='#24242A', line='#2E2E35', ink='#EDE8DF', secondary='#C3BFB9', muted='#A19E9A', faint='#84817F', accent='#E8B84A', onAccent='#1A1405', hero='#E8B84A', onHero='#1A1405', success='#5EDB8C', fault='#FF6359', caution='#FF8040'),
    'Velvet':   dict(background='#1C0F1E', surface='#2C1A2F', well='#382339', line='#452D46', ink='#F6E7EC', secondary='#CEBEC6', muted='#AD9DA8', faint='#91808E', accent='#F2C9A0', onAccent='#2A1508', hero='#3A2340', onHero='#F6E7EC', success='#7BE3A4', fault='#FF6B86', caution='#FFB347'),
    'Tide':     dict(background='#06191C', surface='#0F2A2E', well='#163539', line='#1E4045', ink='#E2F2EE', secondary='#B8CAC8', muted='#96AAA9', faint='#788E8E', accent='#3BE8E0', onAccent='#03201F', hero='#123A3F', onHero='#E2F2EE', success='#8CF08A', fault='#FF7A6B', caution='#FFC857'),
    'Aurora':   dict(background='#0A0D1A', surface='#161A2E', well='#1F2440', line='#282E4D', ink='#ECEFFA', secondary='#C1C4D1', muted='#9FA2B1', faint='#818494', accent='#7CF5C4', onAccent='#04221A', hero='#1E2342', onHero='#ECEFFA', success='#B5F26B', fault='#FF6E8A', caution='#FFC266'),
    'Indigo':   dict(background='#0E1430', surface='#1B2348', well='#232C55', line='#2D3762', ink='#F1ECE0', secondary='#C6C4C2', muted='#A4A4A9', faint='#868894', accent='#F4B23C', onAccent='#1E1300', hero='#F1ECE0', onHero='#0E1430', success='#7DE3A0', fault='#FF7A85', caution='#FFE45C'),
    'Cognac':   dict(background='#1A110C', surface='#2B1D15', well='#36261C', line='#433024', ink='#F3E6D3', secondary='#CBBEAD', muted='#AB9E8F', faint='#8F8274', accent='#D8304A', onAccent='#FFFFFF', hero='#F3E6D3', onHero='#1A110C', success='#8FD9A0', fault='#FF7348', caution='#FFCB5C'),
    'Slate':    dict(background='#14181D', surface='#222830', well='#2B323B', line='#353D47', ink='#ECEEF0', secondary='#C4C6CA', muted='#A3A7AB', faint='#878B90', accent='#FFD23F', onAccent='#161300', hero='#2B323B', onHero='#ECEEF0', success='#6FE08F', fault='#FF6B6B', caution='#FF9A3C'),
}

# 2.1.0 part 1 (the owner's night rule, 2026-12-19, N-326/N-327): 60 % dark, 30 % "light dark", 10 % bold colour.
#   60 %  the page: near-black, OKLCH L 0.14-0.17, at most a hint (chroma <= 0.02) of the theme's hue.
#   30 %  cards, wells, bars, sheets and the hero: a lighter dark in the theme's own colour, L 0.24-0.30, chroma
#         0.03-0.06 (deep teal in Tide, plum in Velvet, navy in Indigo, leather in Cognac ...). The glass themes'
#         cards are drawn at 62 % over the page, so their tier is set at the top of the range (it lands near 0.24);
#         Obsidian, volcanic glass, keeps the faintest hue (smoked glass, not leather: that's Cognac).
#   10 %  the accent: as bold as the day themes' (cobalt, hot pink), chroma 0.15-0.25 where sRGB allows, light enough
#         to read on the 30 % tier and to carry the page's black as its words. Never a glow.
# unslop's other colour rules hold: one accent, three text roles (+ the control outline), hairlines, no gradients or
# glows, toned status colours. Dark keeps its neutral look (it pairs with Light): only its status colours change.
SPEC = {
    #            page (L, C), hue, 30 % tier (L, C), accent (L, C, H),  accent's name
    'Dark':     ((0.130, 0.004), 285, None,           None,                  'Off-white'),
    'Obsidian': ((0.145, 0.008), 70,  (0.285, 0.022), (0.835, 0.165, 84),    'Molten gold'),
    'Velvet':   ((0.160, 0.020), 335, (0.300, 0.064), (0.840, 0.115, 62),    'Champagne'),
    'Tide':     ((0.160, 0.020), 205, (0.300, 0.054), (0.830, 0.145, 196),   'Glowing cyan'),
    'Aurora':   ((0.150, 0.020), 285, (0.295, 0.064), (0.860, 0.175, 158),   'Mint glow'),
    'Indigo':   ((0.160, 0.020), 266, (0.280, 0.070), (0.800, 0.165, 66),    'Saffron'),
    'Cognac':   ((0.160, 0.016), 50,  (0.275, 0.045), (0.650, 0.210, 20),    'Cherry'),
    'Slate':    ((0.170, 0.012), 240, (0.300, 0.030), (0.910, 0.180, 103),   'Signal yellow'),
}

# One toned set of status colours for every night theme (OKLCH): lighter than unslop's #4cc38a/#e5484d so they read
# 4.5:1 on the lighter 30 % tier, chroma well under neon. Six tones; each theme takes three. Green, amber and red where
# the accent leaves them free; where a theme's accent sits on a status hue, that status takes its neighbour: caution
# orange beside gold and yellow, yellow beside champagne and saffron; Cognac's error orange beside its cherry (its
# caution then yellow); Aurora's success lime beside its mint.
TONES = dict(green=(0.790, 0.150, 152), lime=(0.820, 0.180, 132), amber=(0.810, 0.135, 68), orange=(0.770, 0.150, 48),
             yellow=(0.865, 0.140, 103), red=(0.715, 0.165, 24))
STATUS = dict(success='green', caution='amber', fault='red')
LEAN = {
    'Obsidian': dict(caution='orange'),
    'Velvet':   dict(caution='yellow'),
    'Aurora':   dict(success='lime'),
    'Indigo':   dict(caution='yellow'),
    'Cognac':   dict(fault='orange', caution='yellow'),
    'Slate':    dict(caution='orange'),
}

def propose(name):
    (L0, c0), h, tier, acc, accname = SPEC[name]
    if tier is None:  # Dark: today's neutral palette, the toned status colours only
        p = dict(CURRENT[name])
    else:
        Lt, ct = tier
        p = dict(
            background=oklch(L0, c0, h),
            surface=oklch(Lt, ct, h),
            well=oklch(Lt + 0.045, ct, h),
            line=oklch(Lt + 0.085, ct * 0.9, h),
            hero=oklch(Lt - 0.015, ct * 1.15, h),
            heroRaised=oklch(Lt + 0.045, ct * 1.15, h),
            ink=oklch(0.960, min(ct, 0.012), h),
            secondary=oklch(0.840, min(ct, 0.016), h),
            muted=oklch(0.730, min(ct, 0.020), h),
            faint=oklch(0.615, min(ct, 0.020), h),
            accent=oklch(*acc),
        )
        p['onAccent'] = p['background'] if cr(p['accent'], p['background']) >= cr(p['accent'], '#FFFFFF') else '#FFFFFF'
        p['onHero'] = p['ink']
    status = dict(STATUS, **LEAN.get(name, {}))
    for role, tone in status.items():
        p[role] = oklch(*TONES[tone])
        p[role + 'Tone'] = tone
    p['accentName'] = accname
    return p

def dist(a, b):
    return math.dist([x / 255 for x in hex_to_rgb(a)], [x / 255 for x in hex_to_rgb(b)])

def over(top, alpha, under):
    t, u = hex_to_rgb(top), hex_to_rgb(under)
    return '#%02X%02X%02X' % tuple(round(alpha * x + (1 - alpha) * y) for x, y in zip(t, u))

def checks(p, glass=False):
    card = over(p['surface'], 0.62, p['background']) if glass else p['surface']
    return {
        'glass card': card,
        'ink/card': cr(p['ink'], p['surface']),
        'secondary/card': cr(p['secondary'], p['surface']),
        'muted/well': cr(p['muted'], p['well']),
        'faint/card': cr(p['faint'], p['surface']),
        'accent/card': cr(p['accent'], p['surface']),
        'onAccent/accent': cr(p['onAccent'], p['accent']),
        'success/card': cr(p['success'], p['surface']),
        'fault/card': cr(p['fault'], p['surface']),
        'caution/card': cr(p['caution'], p['surface']),
        'muted/card': cr(p['muted'], p['surface']),
        'faint/well': cr(p['faint'], p['well']),
        'ink/page': cr(p['ink'], p['background']),
        'accent/page': cr(p['accent'], p['background']),
        'onHero/hero': cr(p['onHero'], p['hero']),
        'success/page': cr(p['success'], p['background']),
        'caution/page': cr(p['caution'], p['background']),
        'fault/page': cr(p['fault'], p['background']),
        'muted/glass card': cr(p['muted'], card),
        'card-page step': cr(p['surface'], p['background']),
        'apart: success-accent': dist(p['success'], p['accent']),
        'apart: caution-accent': dist(p['caution'], p['accent']),
        'apart: fault-accent': dist(p['fault'], p['accent']),
        'apart: success-fault': dist(p['success'], p['fault']),
        'apart: success-caution': dist(p['success'], p['caution']),
        'apart: caution-fault': dist(p['caution'], p['fault']),
    }

GLASS = {'Obsidian', 'Velvet', 'Tide', 'Aurora'}  # SurfaceKind.Glass: cards at 62 % over the page

def fmt(checks):
    return ' '.join(f"{k}={v:.2f}" if isinstance(v, float) else f"{k}={v}" for k, v in checks.items())

if __name__ == '__main__':
    out = {}
    for n in CURRENT:
        cur, new = CURRENT[n], propose(n)
        g = n in GLASS
        out[n] = dict(current=cur, proposed=new, current_checks=checks(cur, g), proposed_checks=checks(new, g),
                      oklch={k: [round(x, 3) for x in to_oklch(new[k])] for k in ('background', 'surface', 'well', 'hero', 'accent', 'success', 'caution', 'fault') if k in new})
    json.dump(out, open(sys.argv[1], 'w'), indent=1)
    for n, d in out.items():
        print(f"{n:9} page {d['current']['background']}→{d['proposed']['background']}  card {d['current']['surface']}→{d['proposed']['surface']}  accent {d['current']['accent']}→{d['proposed']['accent']}  ink {d['proposed']['ink']}")
        print('          new ', fmt(d['proposed_checks']))
        print('          OKLCH', d['oklch'])
