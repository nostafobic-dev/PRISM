# Redesign review (2026-12-14): colour-only theme roles from each theme's three seed colours (OKLCH), with contrast floors.
# Usage, from the repo root: python3 -I docs/redesign/tools/theme_roles.py app/src/main/java/dev/nostafobic/prism/design/Tokens.kt \
#   app/src/main/java/dev/nostafobic/prism/design/Looks.kt /tmp/themes.json
# Prints today's and the generated contrast per theme. Parses Looks.kt as written at rc24; a prototype, not app code.
# Generates colour-only theme roles from each theme's three seed colours (OKLCH), with contrast floors.
import re, json, math, sys
src = open(sys.argv[1]).read() + open(sys.argv[2]).read()

def hex2rgb(h): h=h[-6:]; return [int(h[i:i+2],16)/255 for i in (0,2,4)]
def rgb2hex(c): return '#%02X%02X%02X'%tuple(max(0,min(255,round(x*255))) for x in c)
def lin(c): return c/12.92 if c<=0.04045 else ((c+0.055)/1.055)**2.4
def delin(c): return 12.92*c if c<=0.0031308 else 1.055*c**(1/2.4)-0.055
def lum(h): r,g,b=[lin(x) for x in hex2rgb(h)]; return .2126*r+.7152*g+.0722*b
def cr(a,b): la,lb=sorted([lum(a),lum(b)],reverse=True); return (la+.05)/(lb+.05)
def to_oklch(h):
    r,g,b=[lin(x) for x in hex2rgb(h)]
    l=0.4122214708*r+0.5363325363*g+0.0514459929*b; m=0.2119034982*r+0.6806995451*g+0.1073969566*b; s=0.0883024619*r+0.2817188376*g+0.6299787005*b
    l,m,s=[x**(1/3) if x>=0 else -((-x)**(1/3)) for x in (l,m,s)]
    L=0.2104542553*l+0.7936177850*m-0.0040720468*s; A=1.9779984951*l-2.4285922050*m+0.4505937099*s; B=0.0259040371*l+0.7827717662*m-0.8086757660*s
    return L, math.hypot(A,B), math.degrees(math.atan2(B,A))%360
def from_oklch(L,C,H):
    for _ in range(40):  # reduce chroma until in gamut
        A=C*math.cos(math.radians(H)); B=C*math.sin(math.radians(H))
        l=L+0.3963377774*A+0.2158037573*B; m=L-0.1055613458*A-0.0638541728*B; s=L-0.0894841775*A-1.2914855480*B
        l,m,s=l**3,m**3,s**3
        r=4.0767416621*l-3.3077115913*m+0.2309699292*s; g=-1.2684380046*l+2.6097574011*m-0.3413193965*s; b=-0.0041960863*l-0.7034186147*m+1.7076147010*s
        if all(-1e-4<=x<=1.0001 for x in (r,g,b)): return rgb2hex([delin(max(0,min(1,x))) for x in (r,g,b)])
        C*=0.9
    return rgb2hex([delin(max(0,min(1,x))) for x in (r,g,b)])

def solve_L(H,C,against,target,dark_text):
    """Lightness (searching away from `against`) whose contrast with it first reaches target."""
    rng=[i/400 for i in range(400,-1,-1)] if dark_text else [i/400 for i in range(0,401)]
    best=None
    for L in rng:
        c=from_oklch(L,C,H)
        if cr(c,against)>=target: best=c; break
    return best or ('#000000' if dark_text else '#FFFFFF')

def generate(main, second, accent, dark):
    Lm,Cm,Hm=to_oklch(main); Ls,Cs,Hs=to_oklch(second); La,Ca,Ha=to_oklch(accent)
    r={}
    if not dark:
        r['bgPage']=from_oklch(0.965,min(Cm*0.30,0.028),Hm)
        r['bgCard']=from_oklch(0.995,min(Cm*0.08,0.008),Hm)
        r['bgCardMuted']=from_oklch(0.935,min(Cm*0.30,0.028),Hm)
        r['borderSubtle']=from_oklch(0.895,min(Cm*0.25,0.022),Hm)
        r['textPrimary']=second if cr(second,r['bgPage'])>=13 else solve_L(Hs,min(Cs,0.07),r['bgPage'],13,True)
        r['textSecondary']=solve_L(Hs,min(Cs*0.5,0.035),r['bgPage'],7.0,True)
        r['textTertiary']=solve_L(Hs,min(Cs*0.4,0.03),r['bgCardMuted'],4.6,True)
        r['borderControl']=solve_L(Hm,min(Cm*0.3,0.03),r['bgCardMuted'],3.0,True)
    else:
        Lp=min(max(Lm,0.14),0.22)
        r['bgPage']=from_oklch(Lp,min(Cm,0.045),Hm)
        r['bgCard']=from_oklch(Lp+0.05,min(Cm,0.045),Hm)
        r['bgCardMuted']=from_oklch(Lp+0.10,min(Cm*0.9,0.04),Hm)
        r['borderSubtle']=from_oklch(Lp+0.09,min(Cm*0.8,0.035),Hm)
        r['textPrimary']=second if cr(second,r['bgCard'])>=12 else solve_L(Hs,min(Cs,0.05),r['bgCard'],12,False)
        r['textSecondary']=solve_L(Hs,min(Cs*0.5,0.03),r['bgCard'],7.0,False)
        r['textTertiary']=solve_L(Hs,min(Cs*0.4,0.025),r['bgCardMuted'],4.6,False)
        r['borderControl']=solve_L(Hm,min(Cm*0.5,0.03),r['bgCardMuted'],3.0,False)
    # accent: keep hue and chroma; move lightness until it reads as a control on page, card and well (3:1)
    worst=lambda c: min(cr(c,r['bgPage']),cr(c,r['bgCard']),cr(c,r['bgCardMuted']))
    acc=accent
    if worst(acc)<3.0:
        cands=[from_oklch(L/200,Ca,Ha) for L in range(0,201)]
        ok=[c for c in cands if worst(c)>=3.0]
        acc=min(ok,key=lambda c: abs(to_oklch(c)[0]-La)) if ok else r['textPrimary']
    r['accent']=acc
    r['onAccent']=max(['#FFFFFF','#0E0E10',r['textPrimary'],second],key=lambda c: cr(c,acc))
    # accent as text (links): 4.5:1 on page and card
    at=acc
    if min(cr(at,r['bgPage']),cr(at,r['bgCard']))<4.5:
        cands=[from_oklch(L/200,Ca,Ha) for L in range(0,201)]
        ok=[c for c in cands if min(cr(c,r['bgPage']),cr(c,r['bgCard']))>=4.5]
        at=min(ok,key=lambda c: abs(to_oklch(c)[0]-to_oklch(acc)[0])) if ok else r['textPrimary']
    r['accentText']=at
    # the poster colour, kept for the one hero card per screen
    r['hero']=main if not dark else from_oklch(min(Lm+0.12,0.35),Cm,Hm)
    r['onHero']=max(['#FFFFFF','#0E0E10',second],key=lambda c: cr(c,r['hero']))
    return r

out={}
# Light and Dark: seeds from their palettes
for name,pal in (('light','LightPalette'),('dark','DarkPalette')):
    b=re.search(r'val '+pal+r' = PrismPalette\((.*?)\n\)',src,re.S).group(1)
    c=dict(re.findall(r'(\w+) = Color\(0x\w\w(\w{6})\)',b))
    out[name]=dict(dark=name=='dark',today={k:'#'+c[k] for k in ('background','surface','well','line','ink','secondary','muted','faint','accent','onAccent')},
        seeds=['#'+c['background'],'#'+c['ink'],'#'+c['accent']])
for m in re.finditer(r'key = "(\w+)".*?palette = PrismPalette\((.*?)\n        \),\s*swatches = listOf\((.*?)\)\s*,?\s*\n    \)',src,re.S):
    key,b,sw=m.groups()
    c=dict(re.findall(r'(\w+) = Color\(0x\w\w(\w{6})\)',b))
    seeds=['#'+h for h in re.findall(r'Color\(0x\w\w(\w{6})\)',sw)]
    out[key]=dict(dark='dark = true' in b,today={k:'#'+c[k] for k in ('background','surface','well','line','ink','secondary','muted','faint','accent','onAccent')},seeds=seeds)
for k,v in out.items():
    main,second,accent=v['seeds']
    g=generate(main,second,accent,v['dark'])
    if k in ('light','dark'):  # keep the defaults' monochrome action
        g['accent']=v['today']['accent']; g['onAccent']=v['today']['onAccent']; g['accentText']=g['textPrimary']
    v['gen']=g
    t=v['today']
    v['checks_today']=dict(muted_page=cr(t['muted'],t['background']),muted_card=cr(t['muted'],t['surface']),accent_page=cr(t['accent'],t['background']),offtrack_card=cr(t['well'],t['surface']),onaccent=cr(t['onAccent'],t['accent']))
    v['checks_gen']=dict(tertiary_page=cr(g['textTertiary'],g['bgPage']),tertiary_card=cr(g['textTertiary'],g['bgCard']),accent_min=min(cr(g['accent'],g[x]) for x in ('bgPage','bgCard','bgCardMuted')),control_card=cr(g['borderControl'],g['bgCard']),onaccent=cr(g['onAccent'],g['accent']),link=min(cr(g['accentText'],g['bgPage']),cr(g['accentText'],g['bgCard'])),primary=cr(g['textPrimary'],g['bgPage']),secondary=cr(g['textSecondary'],g['bgCard']))
json.dump(out,open(sys.argv[3],'w'),indent=1)
print(f"{'theme':9} | today: muted/page acc/page offtrack | gen: tert/page tert/card acc(min) control link onAcc")
for k,v in out.items():
    a=v['checks_today']; b=v['checks_gen']
    print(f"{k:9} | {a['muted_page']:5.2f} {a['accent_page']:5.2f} {a['offtrack_card']:5.2f} | {b['tertiary_page']:5.2f} {b['tertiary_card']:5.2f} {b['accent_min']:5.2f} {b['control_card']:5.2f} {b['link']:5.2f} {b['onaccent']:5.2f}  {v['seeds']} -> page {v['gen']['bgPage']} acc {v['gen']['accent']}")
