# The comparison page for part 2: today's bn.tsv, the pages drawn again, and only the changes since choices.md marked as new.
import json,os,re,glob,sys
from PIL import Image
import markdown
S='/tmp/claude-0/s/878759448097/scratchpad/'; O=S+'page/out/'; R='/home/user/QEFTO/'; B=R+'docs/redesign/bangla/'
SH=S+'shots/'; LIVE=glob.glob(S+'claude-0/**/artifact-files/*/data.js',recursive=True)[0]
os.makedirs(O+'img',exist_ok=True)
src=open(S+'tools/build.py').read()
exec(src[src.index('P=[('):src.index('size={}')])            # the pages, as last time
import numpy as np; from PIL import ImageFilter
exec(src[src.index('def trim(im):'):src.index('def shot(')])
live=open(LIVE).read()
size=json.loads(re.search(r'^const SIZE=(.*);$',live,re.M).group(1))
PICS=json.loads(re.search(r'^const PICS=(.*);$',live,re.M).group(1).replace('\\u003c','<'))
def save(im,name,w=640):
    im=im.resize((w,round(im.height*w/im.width)),Image.LANCZOS); im.save(O+f'img/{name}.webp','WEBP',quality=80,method=5); size[name]=im.size
png=lambda tag,n:Image.open(SH+f'{tag}-{n}.png').convert('RGB')
def rows(): return [l.rstrip('\n').split('\t') for l in open(S+'bn-repo.tsv') if '\t' in l and not l.startswith('#')]
# made-up names stay out of the lists
demo=set(); on=False
for l in open(S+'bn-repo.tsv'):
    if l.startswith('# made-up'): on=True
    if on and '\t' in l: demo.add(l.split('\t')[0])
demo-={'Finished','Language','For the whole app, right away.'}
seen=set(); same=set(); pages=[]
for g,ps in P:
    out=[]
    for t,imgs,tests in ps:
        s=[]
        for x in tests:
            for l in open(SH+f'pairs-bn-{x}.txt').read().split('\n'):
                if '\t' not in l: continue
                e,b=l.split('\t',1); k=re.sub(r'\d+','0',e)
                if '9999' in e or k in same and 'Works once' in e: continue
                same.add(k)
                if e in seen or e in demo or not re.search('[A-Za-z]{2}',e) or not re.search('[\u0985-\u09b9]',b) or 'Quiet Hills' in e: continue
                if e.startswith(' ') and len(e.strip())<6: continue
                seen.add(e); s.append([('Done' if e=='Finished' else e).replace('\\n',' '),b.replace('\\n',' ')])
        for n in imgs: save(trim(png('bn',n)),f'bn-{n}')
        out.append(dict(t=t,i=imgs,s=s))
    pages.append(dict(g=g,p=out))
save(trim(png('en','tour1')),'en-tour1')
# Check first: the tour's first page and the top of You, in both languages, and Cloud for the header
for tag in ('en','bn'):
    save(png(tag,'tour1'),f'{tag}-p2-tour1'); y=png(tag,'you'); save(y.crop((0,0,y.width,1782)),f'{tag}-p2-you')
c=png('bn','cloud-home'); save(c.crop((0,0,c.width,1640)),'bn-p2-cloud')
T=dict((a[0],a[1]) for a in rows())
def two(e): return [e,T[e]]
CARRIED=[
 two('Slide to a side, or tap one')+['You wrote ট্যাপ for “tap” once, so চাপ দিন became ট্যাপ করুন everywhere.'],
 two('Qefto is locked')+['লক, not তালা, as in your own line about the Safe.'],
 two('Starred')+['স্টার, from your Files line.'],
 two('Play')+['From “মিডিয়া সেভ ও প্লে করে” in your note.'],
 two('Download, queue and play')+['Same reason.'],
 two('Paste a link from YouTube, Instagram, Facebook and more. Pick the quality, follow the queue, and play everything in your library.')+['New today: its last word was still চালান. Now প্লে করুন.'],
 two('Send files')+['সেন্ড on buttons. Whole sentences keep পাঠান, as yours do.'],
 two('Remote')+['From your দূরবর্তী সংযোগ.'],
 two('Cleaning')+['From your ক্লিন.'],
 ['Key (not the recovery key)','চাবি','Only the recovery key is রিকভারি কী. A plain key stays চাবি, as in your line.'],
 ['Version 2.1.1 (377)','সংস্করণ 2.1.1 (377)','My decision: version numbers keep 0–9, so they match the release on GitHub.'],
 ['Themes: Linen · Matcha · Zest · Murano','লিনেন · মাচা · জেস্ট · মুরানো','My decision: theme names in Bangla letters, like লাইট and অর্কিড.'],
 two('For the whole app, right away.')+['My words, under the new switch in You.'],
]
UNSEEN=[]; 
for l in open(S+'part2.tsv'):
    l=l.rstrip('\n')
    if l.startswith('# '): UNSEEN.append([{'first start':'First start','the frame':'The frame: top bar, sides, short messages'}.get(l.split('· ')[-1],l.split('· ')[-1].replace('You: ','You: ')),[]])
    elif '\t' in l: UNSEEN[-1][1].append(l.split('\t'))
# The owner's choices, already built in (choices.md)
docs=lambda f:[json.loads(l) for l in open(f) if l.startswith('{')]
J='/root/.claude/projects/-home-user-QEFTO/93dd9bed-c5e1-5a1c-a405-caa3e48f8d4c/tool-results/'
def load(kind):
    for f in glob.glob(J+'mcp-claude-artifacts-blob-*.txt'):
        d=docs(f)
        if len(d)==kind: return {x['id']:x['data'] for x in d}
picks,fixes=load(40),load(51)
now={k:v['bn'] for k,v in picks.items()}; now['digits']='৪২টি ফাইল · ৩.২ GB'; now['tone']='ভিডিওর কোয়ালিটি নির্বাচন করুন'
order=re.findall(r'\{id: "(\w+)"',open(B+'words.js').read())+['font']
WORDS=[dict(id=k,en=picks[k]['en'],bn=now[k]) for k in order]; assert len(WORDS)==40
NOTE="মিডিয়া নামায় ও চালায়→মিডিয়া সেভ ও প্লে করে\nফাইল গুছিয়ে পরিষ্কার করে→ফাইল ফোনের ফাইল পরিচালনা করে\nকিছু একটা কাজ করছে না।→কিছু একটা কাজ করছে না?\nmaybe I forgot to replace some word. Make sure to replace them with my similar words."
j=lambda x:json.dumps(x,ensure_ascii=False).replace('<','\\u003c')
# the ten GitHub and store pictures, drawn again by pics.sh
for p in PICS:
    n=p['n']; im=Image.open(S+'proto/app/build/'+(f'store/{n[5:]}.png' if n.startswith('store') else f'pages/{n}.png')).convert('RGBA')
    bg=Image.new('RGB',im.size,'#171a1e'); bg.paste(im,mask=im.split()[3]); save(bg,f'pic-{n}-bn',1120)
used={n for g in pages for p in g['p'] for i in p['i'] for n in (f'en-{i}',f'bn-{i}')}|{f'pic-{p["n"]}-{t}' for p in PICS for t in ('en','bn')}
open(O+'data.js','w').write('// Written by build2.py\n'+'\n'.join(f'const {k}={j(v)};' for k,v in dict(WORDS=WORDS,CARRIED=CARRIED,UNSEEN=UNSEEN,PAGES=pages,PICS=PICS,
  SIZE={k:v for k,v in size.items() if k in used},OLD={k:v['bn'] for k,v in picks.items()},DONE={k:v['bn'] for k,v in fixes.items()},OLDNOTE=NOTE).items())+'\n')
# GitHub and privacy text, as last time, from the drafts in the owner's words
part=src[src.index('md=lambda s:'):src.index('plan=open')].replace("S+'docs_bn/","B+'")
exec(part)
plan=open(S+'page/plan2.html').read()
h=open(S+'page/template2.html').read()
wh=lambda n:'width="%d" height="%d" style="height:auto"'%tuple(size[n])
h=re.sub(r'%%(EN|BN)-([\w-]+)%%',lambda m:wh(m[1].lower()+'-'+m[2]),h)
h=h.replace('%%NEWLINES%%',str(sum(len(r) for _,r in UNSEEN))).replace('%%README%%',doc(en,bn)).replace('%%PRIVACY%%',doc(pe,pb)).replace('%%PLAN%%',plan)
assert '%%' not in h,re.findall('%%.{0,30}',h)[:3]
open(O+'index.html','w').write(h)
print(sum(len(p['s']) for g in pages for p in g['p']),'lines on pages,',sum(len(r) for _,r in UNSEEN),'unseen,',len(os.listdir(O+'img')),'pictures,',sum(os.path.getsize(O+'img/'+f) for f in os.listdir(O+'img'))//1024,'KB')
