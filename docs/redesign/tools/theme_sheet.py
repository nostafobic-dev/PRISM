# Redesign review (2026-12-14): draws today vs generated mini-screens per theme (docs/redesign/img/themes-*.jpg).
# Usage: python3 -I docs/redesign/tools/theme_sheet.py /tmp/themes.json app/src/main/res/font /tmp/out \
#   app/src/main/java/dev/nostafobic/prism/design/Looks.kt   (run theme_roles.py first)
import json, sys, re
from PIL import Image, ImageDraw, ImageFont
data=json.load(open(sys.argv[1])); fonts=sys.argv[2]; outdir=sys.argv[3]; looks=open(sys.argv[4]).read()
# Plan §5.5: Light v2 / Dark v2 for the defaults
data['light']['gen'].update(bgPage='#F2F1EE',bgCard='#FFFFFF',bgCardMuted='#EAE9E4',borderSubtle='#E2E1DB',textPrimary='#0E0E10',textSecondary='#4F4E4A',textTertiary='#6A6964',borderControl='#8A8983',accent='#0E0E10',onAccent='#FFFFFF',accentText='#0E0E10')
data['dark']['gen'].update(bgPage='#0B0B0D',bgCard='#161619',bgCardMuted='#26262B',borderSubtle='#2C2C32',textPrimary='#F4F4F7',textSecondary='#C6C6CD',textTertiary='#9C9CA5',borderControl='#6E6E77',accent='#F4F4F7',onAccent='#0E0E10',accentText='#F4F4F7')
def _lum(h):
    c=[int(h[i:i+2],16)/255 for i in (1,3,5)]; c=[x/12.92 if x<=0.04045 else ((x+0.055)/1.055)**2.4 for x in c]
    return .2126*c[0]+.7152*c[1]+.0722*c[2]
def _cr(a,b): la,lb=sorted([_lum(a),_lum(b)],reverse=True); return (la+.05)/(lb+.05)
for _k in ('light','dark'):
    g=data[_k]['gen']; data[_k]['checks_gen'].update(tertiary_page=_cr(g['textTertiary'],g['bgPage']),tertiary_card=_cr(g['textTertiary'],g['bgCard']),
        accent_min=min(_cr(g['accent'],g[x]) for x in ('bgPage','bgCard','bgCardMuted')),control_card=_cr(g['borderControl'],g['bgCard']))
display={'crema':('theme_archivo_black_400',True),'linen':('theme_instrument_serif_400',False),'matcha':('theme_fraunces_700',False),'zest':('theme_rubik_900',True),
 'murano':('theme_bodoni_moda_400',False),'pitlane':('theme_barlow_condensed_800',True),'gallery':('theme_instrument_serif_400',True),'obsidian':('theme_cinzel_600',True),
 'velvet':('theme_cormorant_garamond_600_italic',False),'tide':('theme_quicksand_700',False),'aurora':('theme_syne_700',False),'indigo':('theme_zilla_slab_700',False),
 'cognac':('theme_young_serif_400',False),'slate':('theme_overpass_800',True)}
textface={'crema':'theme_archivo_400','linen':'theme_instrument_sans_400','matcha':'theme_dm_sans_400','zest':'theme_rubik_400','murano':'theme_newsreader_400','pitlane':'theme_barlow_400',
 'gallery':'theme_jost_400','obsidian':'theme_hanken_grotesk_400','velvet':'theme_mulish_400','tide':'theme_nunito_sans_400','aurora':'theme_inter_400','indigo':'theme_work_sans_400','cognac':'theme_karla_400','slate':'theme_public_sans_400'}
titles={m.group(1):m.group(2) for m in re.finditer(r'key = "(\w+)".*?title = Color\(0x\w\w(\w{6})\)',looks,re.S)}
S=2
def F(name,size): return ImageFont.truetype(f"{fonts}/{name}.ttf",size*S)
G=lambda w,s: F({'r':'geist_regular','s':'geist_semibold','b':'geist_bold'}[w],s)
W,H=250,330
def mini(key,v,which):
    t=v['today'] if which=='today' else None; g=v['gen']
    if which=='today':
        page,card,well,ink,muted,acc,onacc=t['background'],t['surface'],t['well'],t['ink'],t['muted'],t['accent'],t['onAccent']
        title='#'+titles[key] if key in titles else ink
        df,caps=display.get(key,('geist_bold',False)); tf=textface.get(key,'geist_regular')
        tfont=F(df,26); body=F(tf,11); bodyb=F(tf.replace('_400','_600') if '_400' in tf else 'geist_semibold',12)
        try: bodyb=F(tf.replace('_400','_600'),12)
        except Exception: bodyb=F(tf,12)
        link=acc; ctrl=None; sub=muted
    else:
        page,card,well,ink,sub,acc,onacc=g['bgPage'],g['bgCard'],g['bgCardMuted'],g['textPrimary'],g['textTertiary'],g['accent'],g['onAccent']
        title=ink; caps=False; tfont=G('b',24); body=G('r',11); bodyb=G('s',12); link=g['accentText']; ctrl=g['borderControl']
    im=Image.new('RGB',(W*S,H*S),page); d=ImageDraw.Draw(im)
    x0=16*S
    d.text((x0,22*S),'DOWNLOAD' if caps else 'Download',font=tfont,fill=title)
    d.text((x0,62*S),'Paste a link, pick the quality.',font=body,fill=sub)
    d.text((x0,77*S),'PRISM saves it on this phone.',font=body,fill=sub)
    # card
    cy=102*S; d.rounded_rectangle((x0,cy,(W-16)*S,cy+128*S),radius=18*S,fill=card,outline=(g['borderSubtle'] if which=='gen' and v['dark'] else None),width=S)
    d.rounded_rectangle((x0+12*S,cy+12*S,x0+44*S,cy+44*S),radius=8*S,fill=well)
    d.text((x0+54*S,cy+12*S),'Golden hour.mp3',font=bodyb,fill=ink)
    d.text((x0+54*S,cy+29*S),'MP3 · 4.2 MB · Done',font=body,fill=sub)
    # toggles row
    ty=cy+62*S
    d.text((x0+12*S,ty+5*S),'Offer copied links',font=body,fill=ink)
    tx=(W-16-12-40)*S
    if which=='today':
        d.rounded_rectangle((tx,ty,tx+40*S,ty+24*S),radius=12*S,fill=well); d.ellipse((tx+3*S,ty+3*S,tx+21*S,ty+21*S),fill=card if card!=well else page)
    else:
        d.rounded_rectangle((tx,ty,tx+40*S,ty+24*S),radius=12*S,fill=well,outline=ctrl,width=int(1.5*S)); d.ellipse((tx+5*S,ty+5*S,tx+19*S,ty+19*S),fill=ctrl)
    ty2=ty+32*S
    d.text((x0+12*S,ty2+5*S),'Keep the queue',font=body,fill=ink)
    d.rounded_rectangle((tx,ty2,tx+40*S,ty2+24*S),radius=12*S,fill=acc); d.ellipse((tx+18*S,ty2+2*S,tx+38*S,ty2+22*S),fill=onacc)
    # button + link
    by=cy+142*S
    d.rounded_rectangle((x0,by,(W-16)*S,by+40*S),radius=20*S,fill=acc)
    lab='Queue download'; bw=d.textlength(lab,font=bodyb); d.text(((W*S-bw)/2,by+12*S),lab,font=bodyb,fill=onacc)
    d.text((x0,by+54*S),'Use PIN instead',font=bodyb,fill=link)
    d.text((x0,by+72*S),'Off  ·  faint label',font=body,fill=(t['faint'] if which=='today' else g['textTertiary']))
    return im.resize((W,H),Image.LANCZOS)
def sheet(keys,name):
    pad=10; colw=2*W+pad; cols=2; rows=(len(keys)+1)//2; lab=44
    out=Image.new('RGB',(cols*colw+(cols+1)*pad*2,rows*(H+lab+28)+pad),'#FFFFFF'); d=ImageDraw.Draw(out)
    f=ImageFont.truetype(f"{fonts}/geist_semibold.ttf",13); fs=ImageFont.truetype(f"{fonts}/geist_regular.ttf",11)
    for i,k in enumerate(keys):
        v=data[k]; cx=pad*2+(i%cols)*(colw+pad*2); cy=pad+(i//cols)*(H+lab+28)
        d.text((cx,cy),f"{k.capitalize()}   today  |  colour-only, generated",font=f,fill='#0E0E10')
        out.paste(mini(k,v,'today'),(cx,cy+20)); out.paste(mini(k,v,'gen'),(cx+W+pad,cy+20))
        a=v['checks_today']; b=v['checks_gen']
        d.text((cx,cy+24+H),f"helper text {a["muted_page"]:.2f} to {b['tertiary_page']:.2f}   accent {a['accent_page']:.2f} to {b['accent_min']:.2f}   switch off {a['offtrack_card']:.2f} to {b['control_card']:.2f}  (:1)",font=fs,fill='#55544F')
    out.save(f"{outdir}/{name}.png")
day=[k for k,v in data.items() if not v['dark']]; night=[k for k,v in data.items() if v['dark']]
sheet(day,'themes-day'); sheet(night,'themes-night')
json.dump(data,open(sys.argv[1],'w'),indent=1)
print(day,night)
