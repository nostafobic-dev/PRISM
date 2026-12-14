# Redesign review (2026-12-14): HTML mock-ups of Download, Hub and Settings with the plan's Light v2 tokens and the
# Phosphor Regular icons from res/drawable. Usage: python3 -I docs/redesign/tools/mockups.py app/src/main/res/drawable \
#   "$PWD/app/src/main/res/font" /tmp/mock, then screenshot each HTML at 411x891 (DPR 3) with the preinstalled Playwright.
import re, sys, os
D=sys.argv[1]; FONTS=sys.argv[2]; OUT=sys.argv[3]
def icon(name, size=20, fill=False, cls=''):
    f=f"{D}/ph_{'fill' if fill else 'regular'}_{name}.xml"; s=open(f).read()
    vb=re.search(r'viewportWidth="([\d.]+)" android:viewportHeight="([\d.]+)"',s).groups()
    paths=''.join(f'<path d="{p}"/>' for p in re.findall(r'pathData="([^"]+)"',s))
    return f'<svg class="{cls}" width="{size}" height="{size}" viewBox="0 0 {vb[0]} {vb[1]}" fill="currentColor">{paths}</svg>'
CSS=f"""
@font-face{{font-family:Geist;src:url(file://{FONTS}/geist_regular.ttf);font-weight:400}}
@font-face{{font-family:Geist;src:url(file://{FONTS}/geist_semibold.ttf);font-weight:600}}
@font-face{{font-family:Geist;src:url(file://{FONTS}/geist_bold.ttf);font-weight:700}}
:root{{--page:#F2F1EE;--card:#FFFFFF;--muted:#EAE9E4;--line:#E2E1DB;--ink:#0E0E10;--t2:#4F4E4A;--t3:#6A6964;--ctl:#8A8983;--ok:#0B7A2E}}
*{{box-sizing:border-box;margin:0;padding:0}}
body{{width:411px;height:891px;background:var(--page);font-family:Geist;color:var(--ink);font-feature-settings:"tnum";overflow:hidden;position:relative}}
.top{{height:56px;display:flex;align-items:center;justify-content:flex-end;gap:8px;padding:0 20px}}
.avatar{{width:40px;height:40px;border-radius:50%;background:var(--muted);display:grid;place-items:center;color:var(--t2)}}
.pill{{height:32px;border-radius:16px;background:var(--card);display:flex;align-items:center;gap:6px;padding:0 12px;font:600 13px Geist;color:var(--t2);box-shadow:0 0 0 1px var(--line)}}
.dot{{width:8px;height:8px;border-radius:50%;background:var(--ok)}}
.wrap{{padding:0 20px}}
h1{{font:700 28px/34px Geist;letter-spacing:-0.6px;margin:8px 0 16px}}
.seg{{height:48px;border-radius:24px;background:var(--muted);display:flex;padding:4px;margin-bottom:24px;box-shadow:inset 0 0 0 1px var(--line)}}
.seg div{{flex:1;border-radius:20px;display:grid;place-items:center;font:600 13px Geist;color:var(--t2)}}
.seg .on{{background:var(--card);color:var(--ink);box-shadow:0 1px 3px rgba(0,0,0,.08)}}
.field{{height:52px;border-radius:14px;background:var(--card);box-shadow:inset 0 0 0 1px var(--line);display:flex;align-items:center;gap:10px;padding:0 6px 0 14px;color:var(--t3);font:400 15px Geist}}
.field .sp{{flex:1}}
.chip{{height:36px;border-radius:18px;background:var(--muted);display:flex;align-items:center;gap:6px;padding:0 14px;font:600 13px Geist;color:var(--ink)}}
.sup{{font:400 13px/18px Geist;color:var(--t3);margin:8px 2px 16px}}
.clip{{border-radius:20px;background:var(--card);display:flex;align-items:center;gap:12px;padding:12px 12px 12px 16px;margin-bottom:16px}}
.clip .txt{{flex:1}} .t{{font:600 15px/20px Geist}} .s{{font:400 13px/18px Geist;color:var(--t3)}}
.btn{{height:52px;border-radius:26px;background:var(--ink);color:#fff;display:grid;place-items:center;font:600 15px Geist}}
.btn.dis{{opacity:.38}}
.btn2{{height:48px;border-radius:24px;background:rgba(14,14,16,.07);display:flex;align-items:center;justify-content:center;gap:8px;font:600 15px Geist;flex:1}}
.over{{font:600 11px/14px Geist;letter-spacing:.8px;color:var(--t3);margin:24px 4px 8px}}
.group{{background:var(--card);border-radius:20px;overflow:hidden}}
.row{{display:flex;align-items:center;gap:16px;padding:0 16px;min-height:64px;position:relative}}
.row+.row:before{{content:"";position:absolute;top:0;left:72px;right:0;height:1px;background:var(--line)}}
.row.thumbrow+.row.thumbrow:before{{left:88px}}
.lead{{width:40px;height:40px;border-radius:10px;background:var(--muted);display:grid;place-items:center;color:var(--ink);flex:none}}
.thumb{{width:56px;height:32px;border-radius:10px;flex:none}}
.body{{flex:1;min-width:0}} .body .t{{white-space:nowrap;overflow:hidden;text-overflow:ellipsis}}
.val{{font:400 15px Geist;color:var(--t3)}} .chev{{color:var(--t3)}}
.bar{{height:4px;border-radius:2px;background:var(--muted);margin-top:6px;overflow:hidden}} .bar i{{display:block;height:4px;width:45%;background:linear-gradient(90deg,#0E0E10 0 85%,#7B61FF 92%,#3BC9F5 96%,#5BE39A)}}
.tabbar{{position:absolute;left:16px;right:16px;bottom:24px;height:68px;border-radius:34px;background:rgba(255,255,255,.94);box-shadow:0 6px 20px rgba(0,0,0,.10),0 0 0 1px var(--line);display:flex;align-items:center;padding:6px}}
.tab{{flex:1;height:56px;border-radius:28px;display:flex;flex-direction:column;align-items:center;justify-content:center;gap:3px;color:var(--t3);font:600 12px Geist}}
.tab.on{{background:var(--ink);color:#fff;flex-direction:row;gap:6px;font-size:13px;flex:1.35}}
.card{{background:var(--card);border-radius:20px;padding:20px}}
.status{{display:flex;align-items:center;gap:8px;font:600 13px Geist;color:var(--t2);margin-bottom:12px}}
.status .d{{width:8px;height:8px;border-radius:50%;background:var(--ctl)}}
.acct{{display:flex;align-items:center;gap:14px;padding:14px 16px}}
.big{{width:48px;height:48px;border-radius:50%;background:#0E0E10;color:#fff;display:grid;place-items:center;font:600 18px Geist}}
"""
def page(body, tab):
    tabs=[('download','Media'),('hub','Hub'),('cloud','Cloud'),('folder','Files')]
    tb=''.join(f'<div class="tab{" on" if n==tab else ""}">{icon(i,22,fill=(n==tab))}<span>{n}</span></div>' for i,n in tabs)
    return f'<html><head><meta charset="utf-8"><style>{CSS}</style></head><body>{body}<div class="tabbar">{tb}</div></body></html>'
top=f'<div class="top"><div class="pill"><span class="dot"></span>1 downloading</div><div class="avatar">{icon("person",20)}</div></div>'
dl=page(f'''{top}<div class="wrap"><h1>Media</h1>
<div class="seg"><div class="on">Download</div><div>Queue · 1</div><div>Library</div></div>
<div class="field">{icon("link",20)}<span class="sp">Paste a link</span><span class="chip">{icon("paste",16)}Paste</span></div>
<div class="sup">Works with YouTube, Instagram, TikTok and 1,000+ more sites</div>
<div class="clip"><div class="lead">{icon("clipboard",20)}</div><div class="txt"><div class="t">Link in your clipboard</div><div class="s">youtu.be/abc123…</div></div><span class="chip" style="background:var(--ink);color:#fff">Use</span></div>
<div class="btn dis">Analyze link</div>
<div class="over">RECENT</div>
<div class="group">
<div class="row thumbrow"><div class="thumb" style="background:linear-gradient(135deg,#7B5CF5,#F25C9A)"></div><div class="body"><div class="t">Golden hour (live session)</div><div class="s">45 % · 3.1 MB/s · 2 min left</div><div class="bar"><i></i></div></div>{icon("pause",20,cls="chev")}</div>
<div class="row thumbrow"><div class="thumb" style="background:linear-gradient(135deg,#2F80ED,#56CCF2)"></div><div class="body"><div class="t">Lecture 04 · Signals and systems</div><div class="s">Done · 312 MB · Video</div></div>{icon("chevron",20,cls="chev")}</div>
<div class="row thumbrow"><div class="thumb" style="background:linear-gradient(135deg,#F2994A,#F2C94C)"></div><div class="body"><div class="t">Morning playlist</div><div class="s">Done · 24 songs · 96 MB</div></div>{icon("chevron",20,cls="chev")}</div>
</div></div>''','Media')
hub=page(f'''<div class="top"><div class="avatar">{icon("person",20)}</div></div><div class="wrap"><h1>Hub</h1>
<div class="seg"><div class="on">Devices</div><div>Share</div><div>Broadcast</div></div>
<div class="card"><div class="status"><span class="d"></span>Hub is off</div>
<div class="t" style="font-size:17px;line-height:22px;margin-bottom:6px">Share with devices nearby</div>
<div class="s" style="margin-bottom:20px">Phones and computers on the same Wi-Fi can send you files and watch what you broadcast.</div>
<div class="btn" style="margin-bottom:12px">Turn on Hub</div>
<div style="display:flex;gap:12px"><div class="btn2">{icon("scan",18)}Scan QR</div><div class="btn2">{icon("keypad",18)}Enter code</div></div></div>
<div class="over">ACCESS</div>
<div class="group">
<div class="row"><div class="lead">{icon("city",20)}</div><div class="body"><div class="t">Remote access</div><div class="s">Reach your hub away from home</div></div>{icon("chevron",20,cls="chev")}</div>
<div class="row"><div class="lead">{icon("devices",20)}</div><div class="body"><div class="t">Use from a browser</div><div class="s">Open the hub on a computer</div></div>{icon("chevron",20,cls="chev")}</div>
</div></div>''','Hub')
st=page(f'''<div class="top" style="justify-content:flex-start"><div class="avatar" style="background:var(--card)">{icon("chevron_back",20)}</div></div><div class="wrap"><h1>Settings</h1>
<div class="group"><div class="acct"><div class="big">S</div><div class="body"><div class="t">Samo</div><div class="s">Telegram connected · Hub “Pixel”</div></div>{icon("chevron",20,cls="chev")}</div></div>
<div class="over">GENERAL</div>
<div class="group">
<div class="row"><div class="lead">{icon("palette",20)}</div><div class="body"><div class="t">Appearance</div></div><span class="val">Auto · Light</span>{icon("chevron",20,cls="chev")}</div>
<div class="row"><div class="lead">{icon("shield",20)}</div><div class="body"><div class="t">Privacy and security</div></div><span class="val">Lock on</span>{icon("chevron",20,cls="chev")}</div>
<div class="row"><div class="lead">{icon("download",20)}</div><div class="body"><div class="t">Media</div></div><span class="val">MP4 · Best</span>{icon("chevron",20,cls="chev")}</div>
<div class="row"><div class="lead">{icon("wifi",20)}</div><div class="body"><div class="t">Hub</div></div><span class="val">Off</span>{icon("chevron",20,cls="chev")}</div>
<div class="row"><div class="lead">{icon("cloud",20)}</div><div class="body"><div class="t">Cloud</div></div><span class="val">Signed in</span>{icon("chevron",20,cls="chev")}</div>
<div class="row"><div class="lead">{icon("folder",20)}</div><div class="body"><div class="t">Files</div></div>{icon("chevron",20,cls="chev")}</div>
</div>
<div class="group" style="margin-top:24px">
<div class="row"><div class="lead">{icon("info",20)}</div><div class="body"><div class="t">About PRISM</div></div><span class="val">2.1.0</span>{icon("chevron",20,cls="chev")}</div>
<div class="row"><div class="lead">{icon("history",20)}</div><div class="body"><div class="t">Help and tour</div></div>{icon("chevron",20,cls="chev")}</div>
</div></div>''','')
for n,h in (('download',dl),('hub',hub),('settings',st)): open(f'{OUT}/{n}.html','w').write(h)
