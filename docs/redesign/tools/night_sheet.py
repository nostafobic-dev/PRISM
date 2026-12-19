"""Renders today's night themes and the 60/30/10 ones (2.1.0 part 1) as Cloud-home mock-ups (same layout, the themes'
own fonts). Run: python3 night_sheet.py <palettes.json from night_palettes.py> <out.html> <app/src/main/res/font>."""
import json, sys

FONT_DIR = sys.argv[3]
GLASS = {'Obsidian', 'Velvet', 'Tide', 'Aurora'}
MENISCUS = {'Velvet', 'Tide', 'Indigo', 'Cognac'}
pal = json.load(open(sys.argv[1]))

TYPE = {  # display face, text face, caps titles (from ThemeType)
    'Dark': ('geist_bold', 'geist_regular', False),
    'Obsidian': ('theme_unbounded_600', 'theme_hanken_grotesk_400', True),
    'Velvet': ('theme_plus_jakarta_sans_800', 'theme_figtree_400', False),
    'Tide': ('theme_quicksand_700', 'theme_nunito_sans_400', False),
    'Aurora': ('theme_syne_700', 'theme_inter_400', False),
    'Indigo': ('theme_lexend_700', 'theme_work_sans_400', False),
    'Cognac': ('theme_epilogue_800', 'theme_karla_400', False),
    'Slate': ('theme_overpass_800', 'theme_public_sans_400', True),
}

def faces():
    names = sorted({f for t in TYPE.values() for f in t[:2]} | {'geist_semibold'})
    return '\n'.join(f"@font-face{{font-family:'{n}';src:url('file://{FONT_DIR}/{n}.ttf')}}" for n in names)

def rgba(h, a):
    h = h.lstrip('#')
    return f"rgba({int(h[0:2],16)},{int(h[2:4],16)},{int(h[4:6],16)},{a})"

def phone(name, p, now):
    disp, text, caps = TYPE[name]
    title = 'CLOUD' if caps else 'Cloud'
    titlecol = p['accent'] if now and name in ('Obsidian', 'Velvet', 'Tide') else p['ink']
    if now:
        # The app today: the silk (title-colour glow left, a lighter glow lower right, a faint sheen), glass cards,
        # the Safe card washed in the accent, Upload and Sync alike.
        bg = (f"radial-gradient(circle at 8% 46%, {rgba(titlecol, .18)}, transparent 72%),"
              f"radial-gradient(circle at 92% 86%, {rgba(p['surface'], .55)}, transparent 68%),"
              f"linear-gradient(115deg, transparent 40%, rgba(255,255,255,.035) 50%, transparent 60%), {p['background']}")
        card = rgba(p['surface'], .82)
        safe = f"linear-gradient(120deg, {rgba(p['accent'], .55)}, {rgba(p['accent'], .16)} 70%), {p['surface']}"
        safe_ink, safe_icon_bg, safe_icon = p['ink'], rgba(p['accent'], .35), p['ink']
        up_bg, up_ink = p['well'], p['ink']
        num_col = p['ink']
        border = 'transparent'
        tab_active = p['accent']
        big_icon_bg, big_icon = p['accent'], p['onAccent']
    else:
        # 2.1.0 part 1: the page still (no glows), glass cards at 62 % over it, the Safe card a plain card with the
        # accent on its icon, one filled button (Upload), the tab bar in the 30 % tier (Meniscus: the hero colour).
        bg = p['background']
        card = rgba(p['surface'], .62) if name in GLASS else p['surface']
        safe = card
        safe_ink, safe_icon_bg, safe_icon = p['ink'], p['well'], p['accent']
        up_bg, up_ink = p['accent'], p['onAccent']
        num_col = p['ink']
        border = rgba(p['ink'], .08)
        tab_active = p['accent']
        big_icon_bg, big_icon = p['well'], p['accent']
    bar = p.get('hero') if (not now and name in MENISCUS) else rgba(p['surface'], .92)
    return f"""
<div class=phone style="background:{bg};font-family:'{text}';color:{p['ink']}">
  <div class=title style="font-family:'{disp}';color:{titlecol}">{title}</div>
  <div class=sub style="color:{p['muted']}">Your account</div>
  <div class=card style="background:{card};border-color:{border}">
    <div class=row><span class=dot style="background:{big_icon_bg};color:{big_icon}">☁</span><b style="font-family:'geist_semibold'">Telegram Cloud</b><span style="margin-left:auto;color:{p['muted']}">🔒︎</span></div>
    <div class=num style="font-family:'{disp}';color:{num_col}">497 <small style="color:{p['secondary']}">files</small></div>
    <div class=meta style="color:{p['muted']}">in 12 folders · 21.8 GB · safe in your account</div>
    <div class=btns><span style="background:{up_bg};color:{up_ink}">Upload</span><span style="background:{p['well']};color:{p['ink']}">Sync</span></div>
  </div>
  <div class="card safe" style="background:{safe};border-color:{border}">
    <span class=tile style="background:{safe_icon_bg};color:{safe_icon}">⬢</span>
    <div><b style="color:{safe_ink}">Safe</b><div style="color:{p['secondary']};font-size:11px">Its own passphrase and fingerprint</div></div>
    <span style="margin-left:auto;color:{p['muted']}">›</span>
  </div>
  <div class=label style="color:{p['muted']}">Kinds</div>
  <div class=grid>
    {''.join(f"<div class=kind style='background:{card};border-color:{border}'><b>{k}</b><span style='color:{p['muted']}'>{v}</span></div>" for k, v in [('Photos','339 · 327 MB'),('Videos','58 · 10 GB'),('Audio','24 · 482 MB'),('Documents','76 · 11 GB')])}
  </div>
  <div class=status>
    <div style="color:{p['success']}">● Backed up 12 photos</div>
    <div style="color:{p['caution']}">● Paused until Wi-Fi</div>
    <div style="color:{p['fault']}">● Couldn't reach Telegram</div>
  </div>
  <div class=tabs style="background:{bar};border-color:{border}">
    <span style="color:{tab_active}">●<br>Home</span><span style="color:{p['muted']}">○<br>Explorer</span><span style="color:{p['muted']}">○<br>Backup</span><span style="color:{p['muted']}">○<br>Safe</span>
  </div>
</div>"""

def swatches(p):
    return ''.join(f"<i style='background:{p[k]}' title='{k}'></i>" for k in ('background', 'surface', 'well', 'ink', 'secondary', 'muted', 'accent', 'success', 'caution', 'fault'))

cols = []
for name, d in pal.items():
    cur, new = d['current'], d['proposed']
    cols.append(f"""<div class=col>
  <h2>{name}</h2>
  <div class=tag>Today</div>{phone(name, cur, True)}<div class=sw>{swatches(cur)}</div>
  <div class=tag>2.1.0 · accent: {new['accentName']}</div>{phone(name, new, False)}<div class=sw>{swatches(new)}</div>
  <div class=hex>page {cur['background']} → {new['background']}<br>card {cur['surface']} → {new['surface']}<br>accent {cur['accent']} → {new['accent']}</div>
</div>""")

html = f"""<!doctype html><html><head><meta charset=utf-8><style>
{faces()}
body{{margin:0;padding:24px;background:#e9e7e2;font-family:'geist_regular';color:#1b1b1b;width:max-content}}
h1{{font:600 22px 'geist_semibold';margin:0 0 4px}} p.lead{{margin:0 0 18px;font-size:13px;color:#555}}
.cols{{display:flex;gap:16px}} .col{{width:260px}}
h2{{font:600 16px 'geist_semibold';margin:0 0 6px}} .tag{{font-size:11px;color:#555;margin:10px 0 4px}}
.phone{{width:260px;height:584px;border-radius:22px;overflow:hidden;position:relative;padding:18px 14px;box-sizing:border-box}}
.title{{font-size:28px;line-height:1.05}} .sub{{font-size:11px;margin:2px 0 12px}}
.card{{border-radius:16px;padding:12px;margin-bottom:10px;border:1px solid}}
.row{{display:flex;align-items:center;gap:8px;font-size:12px}}
.dot{{width:24px;height:24px;border-radius:12px;display:inline-flex;align-items:center;justify-content:center;font-size:13px}}
.num{{font-size:34px;margin:8px 0 2px;line-height:1}} .num small{{font-size:14px}}
.meta{{font-size:10px;margin-bottom:10px}}
.btns{{display:flex;gap:8px}} .btns span{{flex:1;text-align:center;font-size:12px;padding:8px 0;border-radius:10px;font-family:'geist_semibold'}}
.safe{{display:flex;align-items:center;gap:10px;font-size:13px}}
.tile{{width:32px;height:32px;border-radius:9px;display:inline-flex;align-items:center;justify-content:center}}
.label{{font-size:11px;margin:4px 0 6px}}
.grid{{display:grid;grid-template-columns:1fr 1fr;gap:8px}}
.kind{{border-radius:12px;padding:8px 10px;font-size:12px;display:flex;flex-direction:column;border:1px solid}} .kind span{{font-size:10px}}
.status{{font-size:11px;margin-top:10px;line-height:1.6}}
.tabs{{position:absolute;left:12px;right:12px;bottom:12px;border-radius:18px;display:flex;justify-content:space-around;padding:8px 0;font-size:10px;text-align:center;line-height:1.3;border:1px solid}}
.sw{{display:flex;margin-top:6px}} .sw i{{flex:1;height:14px}}
.hex{{font:10px/1.5 monospace;color:#444;margin-top:6px}}
</style></head><body>
<h1>Night themes · today and 2.1.0 (60 % dark · 30 % the theme's colour · 10 % bold accent)</h1>
<p class=lead>Colours only: same layout and each theme's own fonts (CAPS titles and the font change come in parts 3 and 4). Today includes the moving glows (silk) as the app draws them; 2.1.0 has none (part 2). The paper texture is left out of both. Swatches: page, card, well, text, secondary, muted, accent, success, caution, error.</p>
<div class=cols>{''.join(cols)}</div></body></html>"""
open(sys.argv[2], 'w').write(html)
