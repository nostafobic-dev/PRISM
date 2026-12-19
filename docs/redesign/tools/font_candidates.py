"""2.1.0 part 1 (N9, N-326/N-327): the three candidates for QEFTO's one shared text face, set on mock QEFTO screens.

Each candidate: the Download page in Light (Geist stays its title face) and the Cloud home in Tide by night (Quicksand
stays its title face, 2.1.0's 60/30/10 colours), plus its weights and figures. Everything but the page titles is the
candidate, as part 4 would make it.

Run: python3 font_candidates.py <night palettes json> <folder with the candidates' TTFs> <app/src/main/res/font> <out.html>
"""
import json, sys

pal, cand_dir, res_dir, out = sys.argv[1:5]
tide = json.load(open(pal))['Tide']['proposed']

CANDIDATES = [
    ('Mona Sans', 'MonaSans', 'GitHub with Degarism Studio, 2024 (v2). Variable width and weight. The single-storey a and '
     'crisp, slightly wide shapes make it the most distinctive of the three; reads as modern and technical.'),
    ('Host Grotesk', 'HostGrotesk', 'Element Type, 2024. A spacious Swiss-style grotesk with open apertures and calm, '
     'even figures (tabular by default). Reads as premium and quiet: the safest of the three for long lists.'),
    ('Schibsted Grotesk', 'SchibstedGrotesk', 'Bakken & Bæck for Schibsted, 2022. A compact editorial grotesk with sharp '
     'details from a news publisher. Fits the most words per line; reads as crafted and confident.'),
]

LIGHT = dict(background='#F2F1EE', surface='#FFFFFF', well='#ECEBE7', ink='#0E0E10', secondary='#55544F', muted='#7A7974',
             accent='#0E0E10', onAccent='#FFFFFF', line='#E6E5E0', success='#047B0C')

def rgba(h, a):
    h = h.lstrip('#')
    return f"rgba({int(h[0:2],16)},{int(h[2:4],16)},{int(h[4:6],16)},{a})"

def download(face):
    p = LIGHT
    rows = [('Night drive · city lights', '1080p · MP4 · 812 MB', '2 min ago'), ('Lecture 07 · Linear algebra', 'Audio · M4A · 64 MB', 'Yesterday'),
            ('Field recording', '720p · WEBM · 233 MB', 'Mon')]
    items = ''.join(f"<div class=item><i style='background:{p['well']}'></i><div><b style='font-weight:500'>{t}</b><span style='color:{p['muted']}'>{m}</span></div>"
                    f"<em style='color:{p['muted']}'>{w}</em></div>" for t, m, w in rows)
    return f"""<div class=phone style="background:{p['background']};color:{p['ink']};font-family:'{face}'">
  <div class=title style="font-family:'geist_bold'">Download</div>
  <div class=sub style="color:{p['secondary']}">Paste a link, choose the quality and QEFTO saves it on this phone.</div>
  <div class=card style="background:{p['surface']};border-color:{rgba(p['ink'], .08)}">
    <div class=field style="background:{p['well']};color:{p['muted']}">https://example.com/watch?v=…</div>
    <div class=chips><span style="background:{p['ink']};color:#fff">1080p</span><span style="background:{p['well']}">720p</span><span style="background:{p['well']}">Audio</span></div>
    <div class=meta style="color:{p['secondary']}">MP4 · 812 MB · 12:48</div>
    <div class=primary style="background:{p['accent']};color:{p['onAccent']}">Download</div>
  </div>
  <div class=label style="color:{p['muted']}">Recent</div>
  <div class=card style="background:{p['surface']};border-color:{rgba(p['ink'], .08)};padding:6px 12px">{items}</div>
</div>"""

def cloud(face):
    p = tide
    card = rgba(p['surface'], .62)
    border = rgba(p['ink'], .10)
    kinds = ''.join(f"<div class=kind style='background:{card};border-color:{border}'><b style='font-weight:500'>{k}</b><span style='color:{p['muted']}'>{v}</span></div>"
                    for k, v in [('Photos', '339 · 327 MB'), ('Videos', '58 · 10 GB'), ('Audio', '24 · 482 MB'), ('Documents', '76 · 11 GB')])
    return f"""<div class=phone style="background:{p['background']};color:{p['ink']};font-family:'{face}'">
  <div class=title style="font-family:'theme_quicksand_700'">Cloud</div>
  <div class=sub style="color:{p['muted']}">@you</div>
  <div class=card style="background:{card};border-color:{border}">
    <div class=row><span class=dot style="background:{p['well']};color:{p['accent']}">●</span><b style="font-weight:600">Telegram Cloud</b></div>
    <div class=num style="font-weight:600">497 <small style="color:{p['secondary']};font-weight:500">files</small></div>
    <div class=meta style="color:{p['muted']}">in 12 folders · 21.8 GB · safe in your account</div>
    <div class=btns><span style="background:{p['accent']};color:{p['onAccent']}">Upload</span><span style="background:{p['well']};color:{p['ink']}">Sync</span></div>
  </div>
  <div class="card safe" style="background:{card};border-color:{border}">
    <span class=tile style="background:{p['well']};color:{p['accent']}">●</span>
    <div><b style="font-weight:600">Safe</b><div style="color:{p['secondary']};font-size:11px">Its own passphrase and fingerprint.</div></div>
  </div>
  <div class=label style="color:{p['muted']}">Kinds</div>
  <div class=grid>{kinds}</div>
  <div class=status><div style="color:{p['success']}">Backed up 12 photos · 08:41</div><div style="color:{p['caution']}">Paused until Wi‑Fi</div></div>
</div>"""

def weights(face):
    return (f"<div class=weights style=\"font-family:'{face}'\"><span style='font-weight:400'>Regular 400</span> <span style='font-weight:500'>Medium 500</span> "
            f"<span style='font-weight:600'>SemiBold 600</span><br><span class=fig>1,284 · 08:41 · 99 % · 3 of 12 · 21.8 GB</span></div>")

faces = [f"@font-face{{font-family:'{n}';src:url('file://{cand_dir}/{f}.ttf');font-weight:100 900}}" for n, f, _ in CANDIDATES]
faces += [f"@font-face{{font-family:'{n}';src:url('file://{res_dir}/{n}.ttf')}}" for n in ('geist_bold', 'geist_semibold', 'geist_regular', 'theme_quicksand_700')]
rows = ''.join(f"""<section><div class=note><h2 style="font-family:'{n}'">{i}. {n}</h2><p>{why}</p>{weights(n)}</div>
{download(n)}{cloud(n)}</section>""" for i, (n, f, why) in enumerate(CANDIDATES, 1))

html = f"""<!doctype html><html><head><meta charset=utf-8><style>
{chr(10).join(faces)}
body{{margin:0;padding:24px;background:#e9e7e2;font-family:'geist_regular';color:#1b1b1b;width:860px}}
h1{{font:600 22px 'geist_semibold';margin:0 0 4px}} p.lead{{margin:0 0 16px;font-size:13px;color:#555;line-height:1.45}}
section{{display:flex;gap:16px;margin-bottom:22px;align-items:flex-start}}
.note{{width:260px}} .note h2{{font-size:20px;font-weight:600;margin:0 0 6px}} .note p{{font-size:12.5px;line-height:1.5;color:#444;margin:0 0 10px}}
.weights{{font-size:15px;line-height:1.7;color:#222}} .fig{{font-variant-numeric:tabular-nums;font-size:14px;color:#555}}
.phone{{width:270px;height:560px;border-radius:22px;overflow:hidden;position:relative;padding:18px 14px;box-sizing:border-box;flex:none}}
.title{{font-size:30px;line-height:1.05}} .sub{{font-size:12px;line-height:1.4;margin:4px 0 12px}}
.card{{border-radius:18px;padding:12px;margin-bottom:10px;border:1px solid}}
.field{{border-radius:12px;padding:10px;font-size:12px}}
.chips{{display:flex;gap:6px;margin:10px 0 6px}} .chips span{{font-size:12px;font-weight:500;padding:5px 10px;border-radius:99px}}
.meta{{font-size:11px;margin-bottom:10px;font-variant-numeric:tabular-nums}}
.primary{{text-align:center;font-size:13px;font-weight:600;padding:10px 0;border-radius:99px}}
.label{{font-size:12px;margin:4px 0 6px}}
.item{{display:flex;align-items:center;gap:10px;padding:7px 0;font-size:12.5px}} .item i{{width:34px;height:34px;border-radius:10px;flex:none}}
.item div{{display:flex;flex-direction:column;flex:1}} .item span{{font-size:11px}} .item em{{font-style:normal;font-size:11px}}
.row{{display:flex;align-items:center;gap:8px;font-size:13px}}
.dot{{width:24px;height:24px;border-radius:12px;display:inline-flex;align-items:center;justify-content:center;font-size:9px}}
.num{{font-size:34px;margin:8px 0 2px;line-height:1;font-variant-numeric:tabular-nums}} .num small{{font-size:14px}}
.btns{{display:flex;gap:8px}} .btns span{{flex:1;text-align:center;font-size:13px;font-weight:600;padding:9px 0;border-radius:99px}}
.safe{{display:flex;align-items:center;gap:10px;font-size:13px}}
.tile{{width:32px;height:32px;border-radius:10px;display:inline-flex;align-items:center;justify-content:center;font-size:10px}}
.grid{{display:grid;grid-template-columns:1fr 1fr;gap:8px}}
.kind{{border-radius:14px;padding:8px 10px;font-size:12.5px;display:flex;flex-direction:column;border:1px solid}} .kind span{{font-size:10.5px;font-variant-numeric:tabular-nums}}
.status{{font-size:11.5px;margin-top:10px;line-height:1.6}}
</style></head><body>
<h1>QEFTO's one text face: three candidates (N9)</h1>
<p class=lead>Each is SIL Open Font License, not in QEFTO yet, with real 400, 500 and 600 weights, tabular figures and Latin with
accents. Page titles keep each theme's own face (Geist in Light, Quicksand in Tide); everything else is the candidate.
Left: Download in Light. Right: Cloud in Tide by night, in 2.1.0's colours. Pick one (or none) and part 4 puts it in every theme.</p>
{rows}</body></html>"""
open(out, 'w').write(html)
