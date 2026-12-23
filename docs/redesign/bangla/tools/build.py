import json,os,re,sys
from PIL import Image,ImageFilter
import numpy as np, markdown
S='/tmp/claude-0/s/893293192216/scratchpad/'; A=S+'art/'; SH=S+'proto/app/build/screenshots/'
os.makedirs(A+'out/img',exist_ok=True); os.makedirs(A+'out/fonts',exist_ok=True)
P=[("First start",[("Welcome tour",["tour1","tour2","tour3","tour4","tour5"],["LangMediaTest-tour"]),("Before you start",["privacy"],["LangYouTest-privacy"]),("Changing sides",["sides"],["LangYouTest-sides"])]),
("Media",[("Download",["download"],["LangMediaTest-download"]),("After checking a link",["found"],["LangMediaTest-found"]),("Queue",["queue","queue-empty"],["LangMediaTest-queue","LangMediaTest-queueEmpty"]),("Library",["library"],["LangMediaTest-library"]),("Player",["player"],["LangMediaTest-player"]),("Media settings",["settings-media"],["LangMediaTest-mediaSettings"])]),
("Cloud",[("Connect",["cloud-connect"],["LangCloudTest-connect"]),("Cloud home",["cloud-home"],["LangCloudTest-home"]),("Search",["cloud-search"],["LangCloudTest-search"]),("Backup",["cloud-backup"],["LangCloudTest-backup"]),("The Safe",["safe-locked","safe-info"],["LangCloudTest-safe","LangCloudTest-safeInfo"]),("Cloud settings",["settings-cloud"],["LangCloudTest-settings"]),("Free up space",["free-up"],["LangCloudTest-freeUp"])]),
("Files",[("Browse",["files"],["LangFilesTest-browse"]),("Albums",["albums-start","albums"],["LangFilesTest-albums"]),("Search",["files-search"],["LangFilesTest-search"]),("Clean",["clean-large","clean-duplicates"],["LangFilesTest-clean"]),("Apps",["apps"],["LangFilesTest-apps"]),("Files settings",["settings-files"],["LangFilesTest-settings"]),("First-visit tips",["tips"],["LangFilesTest-walk"])]),
("Hub",[("Hub off",["hub-off"],["LangHubTest-off"]),("Hub running",["hub-on"],["LangHubTest-running"]),("Pairing code",["hub-code"],["LangHubTest-code"]),("Share",["share-send","share-receive","clipboard"],["LangHubTest-share"]),("Broadcast",["broadcast-live","broadcast-watch"],["LangHubTest-broadcast"]),("Hub settings",["settings-hub"],["LangHubTest-settings"])]),
("You",[("You, with the new language switch",["you"],["LangYouTest-you"]),("About",["about"],["LangYouTest-about"]),("App lock",["app-lock"],["LangYouTest-lock"])])]
size={}
def trim(im):
    """Cut out a long stretch with nothing on it (a tall test screen's empty middle)."""
    g=im.convert('L'); w,h=g.size; a=np.asarray(g.resize((w//6,h),Image.BOX).filter(ImageFilter.BoxBlur(2))).astype(int)
    W6=a.shape[1]; mid=a[:,int(W6*.05):int(W6*.95)]; busy=np.abs(np.diff(mid,axis=1)).max(axis=1)>11
    best=(0,0); st=None
    for y in range(h+1):
        if y<h and not busy[y]:
            st=y if st is None else st
        elif st is not None:
            if y-st>best[1]-best[0]: best=(st,y)
            st=None
    s,e=best; keep=90
    if e-s<360: return im
    o=Image.new('RGB',(w,h-(e-s)+keep)); o.paste(im.crop((0,0,w,s+keep//2)),(0,0)); o.paste(im.crop((0,e-keep//2,w,h)),(0,s+keep//2)); return o
def shot(tag,n):
    im=trim(Image.open(SH+f'{tag}-{n}.png').convert('RGB')); W=640; im=im.resize((W,round(im.height*W/im.width)),Image.LANCZOS)
    im.save(A+f'out/img/{tag}-{n}.webp','WEBP',quality=80,method=5); size[f'{tag}-{n}']=im.size
demo=set()
on=False
for l in open(S+'bn_c.tsv'):
    if l.startswith('# made-up'): on=True
    if on and '\t' in l: demo.add(l.split('\t')[0])
demo-={'Finished','Language','For the whole app, right away.'}
seen=set(); same=set(); pages=[]
for g,ps in P:
    out=[]
    for t,imgs,tests in ps:
        s=[]
        for x in tests:
            f=SH+f'pairs-bn-{x}.txt'
            for l in open(f).read().split('\n'):
                if '\t' not in l: continue
                e,b=l.split('\t',1)
                if '9999' in e or re.sub(r'\d+','0',e) in same and 'Works once' in e: continue
                same.add(re.sub(r'\d+','0',e))
                if e in seen or e in demo or not re.search('[A-Za-z]{2}',e) or not re.search('[\u0985-\u09b9]',b) or 'Quiet Hills' in e: continue
                if e.startswith(' ') and len(e.strip())<6: continue
                seen.add(e); s.append([('Done' if e=='Finished' else e).replace('\\n',' '),b.replace('\\n',' ')])
        for n in imgs:
            for tag in ('en','bn'): shot(tag,n)
        out.append(dict(t=t,i=imgs,s=s))
    pages.append(dict(g=g,p=out))
faces=[dict(name='Anek Bangla',css='Anek',img='font-anek.webp',note='Made by Ek Type. Open, clean shapes with real weight for titles: the closest match to Host Grotesk. Used in every picture here.'),
 dict(name='Google Sans',css='Goog',img='font-google.webp',note="Google's own app font, open source since 2025. Neat and neutral, but it makes Qefto look like a Google app."),
 dict(name='Hind Siliguri',css='Hind',img='font-hind.webp',note='On thousands of Bangladeshi websites. Very easy to read, but a familiar look, and only up to Bold.'),
 dict(name='Noto Sans Bengali',css='Noto',img='font-noto.webp',note='What most Android phones already show. Safe and complete, with the least character.')]
for f in faces:
    k=f['img'][5:-5]; im=Image.open(SH+(f'{k}-cloud-home.png' if k!='anek' else 'bn-cloud-home.png')).convert('RGB'); im=im.crop((0,0,im.width,1310)).resize((560,round(1310*560/im.width)),Image.LANCZOS); im.save(A+'out/img/'+f['img'],'WEBP',quality=80); size[f['img']]=im.size
pics=[("Banner on GitHub","hero"),("Media tile","tile-media"),("Cloud tile","tile-cloud"),("Files tile","tile-files"),("Hub tile","tile-hub"),("Twelve themes","themes"),("Changing sides","sides"),("Store listing, first picture","store1"),("Store listing, the player","store3"),("Store listing, the Safe","store6")]
def pic(src,dst):
    im=Image.open(src); bg=Image.new('RGB',im.size,'#171a1e')
    im=im.convert('RGBA'); bg.paste(im,mask=im.split()[3]); W=min(1120,im.width); bg.resize((W,round(im.height*W/im.width)),Image.LANCZOS).save(dst,'WEBP',quality=80,method=5); size[os.path.basename(dst)[:-5]]=(W,round(im.height*W/im.width))
R='/home/user/QEFTO/'
have=[]
for t,n in pics:
    bn=S+f'proto/app/build/pages/{n}.png' if not n.startswith('store') else S+f'proto/app/build/store/{n[5:]}.png'
    en=R+f'docs/screenshots/{n}.webp' if not n.startswith('store') else R+f'fastlane/metadata/android/en-US/images/phoneScreenshots/{n[5:]}.jpg'
    if not os.path.exists(bn): print('no picture',bn); continue
    pic(bn if n!='sides' else S+'pics/sides-keep.png',A+f'out/img/pic-{n}-bn.webp'); pic(en,A+f'out/img/pic-{n}-en.webp'); have.append(dict(t=t,n=n))
j=lambda x:json.dumps(x,ensure_ascii=False).replace('<','\\u003c')
open(A+'out/data.js','w').write('// Written by build.py\n'+open(A+'words.js').read()+f'\nconst FACES={j(faces)};\nconst PAGES={j(pages)};\nconst PICS={j(have)};\nconst SIZE={j(size)};\n')
md=lambda s:markdown.markdown(re.sub(r'(<details>)\s*\n?<summary>',r'<details open><summary>',re.sub(r'<(details|div)',r'<\1',s)).replace('<details open>','<details open markdown="1">').replace('<details>','<details open markdown="1">'),extensions=['tables','md_in_html','sane_lists'])
def clean(h,base):
    h=re.sub(r'<p>\s*(<a[^>]*>\s*)?<img[^>]*docs/screenshots[^>]*>.*?</p>','',h,flags=re.S)
    h=re.sub(r'<a href="#[^"]*">(.*?)</a>',r'\1',h,flags=re.S)
    return re.sub(r'<a href="(?!https?:)([^"#]*)[^"]*">(.*?)</a>',r'\2',h,flags=re.S)
def sections(t): 
    t=re.sub(r'```mermaid.*?```','',t,flags=re.S); return re.split(r'\n(?=## )',t)
en=sections(open(R+'README.md').read()); bn=sections(open(S+'docs_bn/README.bn.md').read())
top=lambda t:'\n\n'.join(x for x in re.sub(r'<br>',' ',re.sub(r'<p>.*?</p>|</?div[^>]*>|\[!\[.*','',t,flags=re.S)).split('\n\n') if x.strip() and '](#' not in x and 'README' not in x)
en[0]=top(en[0]); bn[0]=top(bn[0]); en[-1]='## For developers\n\nThis part stays in English. The Bangla page only points to it.'
assert len(en)==len(bn),(len(en),len(bn))
doc=lambda E,B:''.join(f'<div class="doc pair"><div class="en" lang="en">{clean(md(e),"")}</div><div class="bn" lang="bn">{clean(md(b),"")}</div></div>' for e,b in zip(E,B))
pe=sections(open(R+'PRIVACY.md').read())[:3]; 
keep=[l for l in pe[2].split('\n') if l.startswith(('## ','- **Download.','- **Local hub.'))]
pe[2]='\n\n'.join([keep[0]]+['\n'.join(keep[1:])]); pe[2]=pe[2].replace(pe[2][pe[2].find('While it runs, it answers'):],'…') 
pb=sections(open(S+'docs_bn/PRIVACY-start.bn.md').read()); pb[2]=pb[2].rstrip()+' …'
plan=open(A+'plan.html').read().replace('%%LINES%%',str(sum(len(p['s']) for g in pages for p in g['p'])))
h=open(A+'template.html').read().replace('%%README%%',doc(en,bn)).replace('%%PRIVACY%%',doc(pe,pb)).replace('%%PLAN%%',plan)
open(A+'out/index.html','w').write(h)
os.system(f'cp {A}fonts/*.woff2 {A}out/fonts/')
print(sum(len(p["s"]) for g in pages for p in g["p"]),'lines', len(have),'pics', sum(os.path.getsize(A+'out/img/'+f) for f in os.listdir(A+'out/img'))//1024,'KB')
