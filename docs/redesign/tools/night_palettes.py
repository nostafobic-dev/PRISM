"""Night theme proposal: current palettes vs calmer ones built in OKLCH (unslop: tinted neutral ramp, one accent)."""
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

# Proposal. Each theme: the hue its neutrals lean to, how much (chroma), and its accent (L, C, H in OKLCH).
# Accents keep the theme's hue but leave neon: chroma at most ~0.13, lightness so it reads on the card.
SPEC = {
    #            page L, tint hue, tint chroma, accent (L, C, H),  what the accent is called
    'Dark':     (0.155, 285, 0.004, None,                 'Off-white'),
    'Obsidian': (0.145, 70,  0.010, (0.80, 0.115, 80),    'Brass'),
    'Velvet':   (0.165, 340, 0.022, (0.83, 0.060, 55),    'Champagne'),
    'Tide':     (0.165, 205, 0.022, (0.80, 0.085, 185),   'Sea glass'),
    'Aurora':   (0.160, 268, 0.024, (0.84, 0.100, 165),   'Mint'),
    'Indigo':   (0.175, 268, 0.036, (0.80, 0.120, 75),    'Saffron'),
    'Cognac':   (0.165, 50,  0.020, (0.63, 0.170, 22),    'Cherry'),
    'Slate':    (0.205, 245, 0.014, (0.87, 0.130, 95),    'Signal yellow'),
}

def propose(name):
    L0, h, c, acc, accname = SPEC[name]
    lift = max(0.0, L0 - 0.165)  # a lighter page lifts the helper text with it
    p = dict(
        background=oklch(L0, c, h),
        surface=oklch(L0 + 0.045, c * 1.05, h),
        well=oklch(L0 + 0.085, c * 1.05, h),
        line=oklch(L0 + 0.13, c, h),
        ink=oklch(0.955, min(c, 0.010), h),
        secondary=oklch(0.80 + lift * 0.5, min(c, 0.012), h),
        muted=oklch(0.68 + lift, min(c, 0.014), h),
        faint=oklch(0.575 + lift, min(c, 0.014), h),
        success='#4CC38A', fault='#EC5D5E', caution='#E8A13A',
    )
    if acc is None:
        p['accent'] = p['ink']
    else:
        p['accent'] = oklch(*acc)
    # Text on the accent: the page's black when the accent is light, white otherwise.
    p['onAccent'] = p['background'] if cr(p['accent'], p['background']) >= cr(p['accent'], '#FFFFFF') else '#FFFFFF'
    if name == 'Cognac':  # its accent is red already, so its error leans orange (as today)
        p['fault'] = '#EB7A4E'
    p['hero'] = oklch(L0 + 0.065, c * 1.1, h)
    p['onHero'] = p['ink']
    p['accentName'] = accname
    return p

def checks(p):
    return {
        'ink/card': cr(p['ink'], p['surface']),
        'secondary/card': cr(p['secondary'], p['surface']),
        'muted/well': cr(p['muted'], p['well']),
        'faint/card': cr(p['faint'], p['surface']),
        'accent/card': cr(p['accent'], p['surface']),
        'onAccent/accent': cr(p['onAccent'], p['accent']),
        'success/card': cr(p['success'], p['surface']),
        'fault/card': cr(p['fault'], p['surface']),
        'caution/card': cr(p['caution'], p['surface']),
        'card-page step': cr(p['surface'], p['background']),
    }

if __name__ == '__main__':
    out = {}
    for n in CURRENT:
        cur, new = CURRENT[n], propose(n)
        out[n] = dict(current=cur, proposed=new, current_checks=checks(cur), proposed_checks=checks(new),
                      current_page_oklch=[round(x, 3) for x in to_oklch(cur['background'])],
                      proposed_page_oklch=[round(x, 3) for x in to_oklch(new['background'])])
    json.dump(out, open(sys.argv[1], 'w'), indent=1)
    for n, d in out.items():
        print(f"{n:9} page {d['current']['background']}→{d['proposed']['background']}  card {d['current']['surface']}→{d['proposed']['surface']}  accent {d['current']['accent']}→{d['proposed']['accent']}  ink {d['proposed']['ink']}")
        print('          now ', ' '.join(f"{k}={v:.1f}" for k, v in d['current_checks'].items()))
        print('          new ', ' '.join(f"{k}={v:.1f}" for k, v in d['proposed_checks'].items()))
        print('          page OKLCH', d['current_page_oklch'], '→', d['proposed_page_oklch'])
