import re,sys,glob
S='/tmp/claude-0/s/878759448097/scratchpad/'; J='/home/user/QEFTO/app/src/main/java/dev/nostafobic/qefto/'
ex=set(); sh=[]
for l in open(S+'bn.tsv'):
    if '\t' not in l or l.startswith('#'): continue
    e=l.split('\t')[0].replace('\\n','\n')
    if '{' in e: sh.append(re.compile('(.+?)'.join(re.escape(x) for x in re.split(r'\{\w*\}',e)),re.S))
    else: ex.add(e)
def strings(src):
    # string literals outside comments, with line numbers; templates are kept as written
    out=[]; i=0; n=len(src); line=1
    while i<n:
        c=src[i]
        if c=='\n': line+=1
        if src.startswith('//',i):
            while i<n and src[i]!='\n': i+=1
            continue
        if src.startswith('/*',i):
            j=src.index('*/',i); line+=src.count('\n',i,j); i=j+2; continue
        if c=="'" and i+2<n:
            j=i+1
            if src[j]=='\\': j+=1
            while src[j]!="'": j+=1
            i=j+1; continue
        if c=='"':
            if src.startswith('"""',i): j=src.index('"""',i+3); line+=src.count('\n',i,j); i=j+3; continue
            j=i+1; d=0; b=''
            while True:
                if src[j]=='\\': b+=src[j:j+2]; j+=2; continue
                if src.startswith('${',j): d+=1; b+='${'; j+=2; continue
                if d and src[j]=='}': d-=1; b+='}'; j+=1; continue
                if d and src[j]=='"':
                    k=j+1
                    while src[k]!='"': k+=2 if src[k]=='\\' else 1
                    b+=src[j:k+1]; j=k+1; continue
                if src[j]=='"' and not d: break
                b+=src[j]; j+=1
            out.append((line,b)); i=j+1; continue
        i+=1
    return out
for f in sys.argv[1:]:
    name,_,rng=f.partition(':'); lo,hi=(map(int,rng.split('-')) if rng else (0,10**9)); seen=set()
    print('##',f)
    for ln,b in strings(open(J+name).read()):
        if not lo<=ln<=hi or b in seen: continue
        seen.add(b); t=b.replace('\\n','\n').replace('\\"','"')
        if not re.search('[A-Za-z]{2}',re.sub(r'\$\{[^}]*\}|\$\w+','',t)): continue
        plain=re.sub(r'\$\{.*?\}|\$\w+','7',t)
        if t in ex or any(r.fullmatch(plain) for r in sh): continue
        if not re.search('[A-Z ]',t) or re.fullmatch(r'[\w.\-:/]+',t) and not re.fullmatch('[A-Z][a-z]+',t): continue
        print(ln,'|',b[:330])
