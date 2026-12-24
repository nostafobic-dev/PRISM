# tl.py: finds the texts people read in Kotlin files and wraps those that have Bangla: "…" -> tr("…{}…", part)
#   tl.py list files…    unique texts with no Bangla yet
#   tl.py apply files…   wraps; prints STATIC (needs a getter) and REMEMBER (cached) places
import re,sys,glob,os,collections
R=os.path.abspath(os.path.join(os.path.dirname(__file__),'../../../..'))+'/'; J=R+'app/src/main/java/dev/nostafobic/qefto/'
TSV=R+'docs/redesign/bangla/bn.tsv'; IGNORE=R+'docs/redesign/bangla/tools/ignore.txt'
def norm(k): return re.sub(r'\{=?\w*\}','{}',k)
def table():
    t={}
    for f in (TSV,):
        if not os.path.exists(f): continue
        for l in open(f):
            l=l.rstrip('\n')
            if l.startswith('#') or '\t' not in l: continue
            e,b=l.split('\t')[:2]
            if b.strip(): t[norm(e)]=b.strip()
    return t
IGN=set(l.rstrip('\n') for l in open(IGNORE)) if os.path.exists(IGNORE) else set()
T=table()
class Lit:                      # one string literal: parts = [str | ('x',expr)]
    def __init__(s,a,b,parts): s.a,s.b,s.parts=a,b,parts
def readlit(src,i):
    j=i+1; parts=['']
    while True:
        c=src[j]
        if c=='\\': parts[-1]+=src[j:j+2]; j+=2; continue
        if c=='"': return Lit(i,j+1,parts)
        if src.startswith('${',j):
            k=j+2; d=1
            while d:
                if src[k]=='"': k=(src.index('"""',k+3)+3) if src.startswith('"""',k) else readlit(src,k).b; continue
                if src[k]=="'": k=charend(src,k); continue
                d+= (src[k]=='{')-(src[k]=='}'); k+=1
            parts+=[('x',src[j+2:k-1]),'']; j=k; continue
        m=re.compile(r'\$([A-Za-z_]\w*)').match(src,j)
        if m: parts+=[('x',m.group(1)),'']; j=m.end(); continue
        parts[-1]+=c; j+=1
def charend(src,i):
    j=i+1
    if src[j]=='\\': j+=1
    if src[j-1:j+1]=='\\u': j+=4
    return src.index("'",j+ (1 if src[j]=="'" else 0))+1 if src[j]=="'" else src.index("'",j)+1
def tokens(src):
    """literals with the scope each stands in: (lit, static?, enclosing call, remembered?)"""
    out=[]; i=0; n=len(src); braces=[dict(kind='class',decl=None)]; calls=[]
    word=re.compile(r'[A-Za-z_]\w*')
    while i<n:
        c=src[i]
        if src.startswith('//',i): i=src.find('\n',i); i=n if i<0 else i; continue
        if src.startswith('/*',i): i=src.index('*/',i)+2; continue
        if c=="'": i=charend(src,i); continue
        if c=='"':
            if src.startswith('"""',i): i=src.index('"""',i+3)+3; continue
            l=readlit(src,i); top=braces[-1]
            stat=top['kind']!='fun' and not (top['decl'] in('fun','get','set'))
            out.append((l,stat,calls[-1] if calls else '',any(b.get('rem') for b in braces) )); i=l.b; continue
        if c=='`': i=src.index('`',i+1)+1; continue
        m=word.match(src,i)
        if m:
            w=m.group(); top=braces[-1]; rest=src[m.end():m.end()+1]
            if top['kind']=='class' and not calls or (top['kind']=='class' and len(calls)==top.get('calls',0)):
                if w in('fun','val','var','class','object','interface','init','constructor','companion'):
                    top['decl']='class' if w in('class','object','interface','companion') else w
                elif w in('get','set') and re.match(r'\s*\(',src[m.end():]): top['decl']=w
            i=m.end(); continue
        if c in '([':
            m=re.search(r'([\w.]+)\s*(<[^<>()]*>)?$',src[max(0,i-120):i]); nm=m.group(1) if m and c=='(' else ''
            calls.append(nm); i+=1; continue
        if c in ')]':
            if calls: calls.pop()
            i+=1; continue
        if c=='{':
            top=braces[-1]; pre=src[max(0,i-200):i]
            rem=bool(re.search(r'(remember\w*|derivedStateOf)(\([^{}]*\))?\s*$',pre)) and not re.search(r'rememberCoroutine',pre)
            if top['kind']=='fun' or top['decl'] in('fun','get','set'): kind='fun'
            elif top['decl']=='class': kind='class'
            else: kind='lam'
            if kind=='class' or kind=='fun': braces.append(dict(kind=kind,decl=None,calls=len(calls),rem=rem))
            else: braces.append(dict(kind='lam',decl=None,calls=len(calls),rem=rem))
            i+=1; continue
        if c=='}':
            if len(braces)>1: b=braces.pop();
            if braces[-1]['kind']=='class' and len(calls)<=braces[-1].get('calls',0) and not (braces[-1]['decl'] in('fun','get','set') and re.match(r'\s*\.?(else|\.)',src[i+1:i+40])):
                if braces[-1]['decl'] in('fun','get','set','init'): braces[-1]['decl']=None
            i+=1; continue
        if c==';' or c==',':
            pass
        i+=1
    return out
SKIPCALL=re.compile(r'(^|\.)(animate\w*|AnimatedContent|AnimatedVisibility|Crossfade|updateTransition|rememberInfiniteTransition|getSharedPreferences|getString|putString|getBoolean|putBoolean|getInt|putInt|getLong|putLong|getFloat|putFloat|getStringSet|putStringSet|Regex|File|contains|startsWith|endsWith|removePrefix|removeSuffix|substringAfter|substringBefore|substringAfterLast|substringBeforeLast|indexOf|optString|optInt|optLong|optBoolean|optJSONArray|optJSONObject|getJSONObject|getJSONArray|put|has|Intent|setAction|Thread|execSQL|rawQuery|query|format|section|Suppress|OptIn|i|w|e|d|require|check|error|checkNotNull|requireNotNull|matches|equals|replace|split|listFiles|setRequestProperty|header|addHeader|getInstance|parse|tag|trace|beginSection|step|mark|log|append|tr|msg|trn|getSystemService|putExtra|getStringExtra|getExtra|hasExtra|JsonName|SerialName|RequiresApi|named|digest|toByteArray|respond|insert|update|delete|getColumnIndexOrThrow|getColumnIndex|resolve|child|getProperty|getenv|Exception|Error|IOException|IllegalStateException|CloudError|warn|info|debug|key|testTag|FileOutputStream|OutputStreamWriter|createTempFile|setProperty|addRequestProperty|newWakeLock|createWifiLock|WorkRequest|enqueueUniqueWork|enqueueUniquePeriodicWork|cancelUniqueWork|addTag|removeTag|newSingleThreadExecutor|Side|Channel|entry)$')
def human(t):
    if '{}' in t and re.search(r'[A-Za-z]{3}',t) and (norm(t) in T or not re.search(r'[_/=&?]|\b(ms|fps|Mbps|kbps|GB|MB|KB|px|Hz|dp)\b',t)): return True
    t=re.sub(r'\\[nt"$\\]|\\u[0-9a-fA-F]{4}',' ',t.replace('{}',' '))
    if not re.search(r'[A-Za-z]{2}',t): return False
    if re.fullmatch(r'\s*[a-z0-9_./:%&=?#*,+-]+\s*',t): return False      # keys, routes, mime types
    return bool(re.match(r'\W*[A-Z]',t)) or ' ' in t.strip()
def variants(parts):
    """a template with ${if (c) "A" else "B"} inside becomes one whole text per case: [(conds, parts)]"""
    for n,p in enumerate(parts):
        if isinstance(p,tuple):
            m=re.match(r'^if \(',p[1])
            if not m: continue
            e=p[1]; k=3; d=0
            while True:
                if e[k]=='"': k=readlit(e,k).b; continue
                if e[k]=="'": k=charend(e,k); continue
                d+=(e[k]=='(')-(e[k]==')'); k+=1
                if d==0: break
            cond=e[3:k]; r=e[k:].lstrip()
            if not r.startswith('"'): continue
            A=readlit(r,0); r2=r[A.b:].strip()
            if not r2.startswith('else'): continue
            r2=r2[4:].lstrip()
            def join(x):
                q=list(parts[:n]); a=list(x); q[-1]=q[-1]+a[0]; q+=a[1:]; q[-1]=q[-1]+parts[n+1]; return q+list(parts[n+2:])
            if r2.startswith('"'):
                B=readlit(r2,0)
                if r2[B.b:].strip(): continue
                return [((cond,)+c,q) for c,q in variants(join(A.parts))],[(c,q) for c,q in variants(join(B.parts))]
    return [((),parts)]
def flat(v):
    # variants as a nested if expression
    return v
def key(parts): return ''.join(p if isinstance(p,str) else '{}' for p in parts)
def call(lits,src,stat):
    """Kotlin for a group of literals joined by +"""
    # one list of parts, remembering where the literals broke
    allp=[''];
    for n,l in enumerate(lits):
        ps=list(l.parts); allp[-1]+=('\x00' if n else '')+ps[0]; allp+=ps[1:]
    keys=[]
    def emit(parts):
        v=variants(parts)
        if isinstance(v,tuple):
            m=re.match  # split on the first condition
            c=v[0][0][0][0]
            a=emit_joined(v[0],drop=1); b=emit_joined(v[1],drop=0); return f'(if {c} {a} else {b})'
        return one(parts)
    def emit_joined(vs,drop):
        # vs share the first condition; re-emit from their own first variant's parts tree
        return emit(vs[0][1]) if len(vs)==1 else emit_nested(vs,drop)
    def emit_nested(vs,drop): return None
    return allp
def build(parts,stat):
    """(kotlin, keys) or None when some key has no Bangla"""
    # expand the first conditional and recurse
    for n,p in enumerate(parts):
        if isinstance(p,tuple) and p[1].startswith('if ('):
            e=p[1]; k=3; d=0
            while True:
                if e[k]=='"': k=readlit(e,k).b; continue
                if e[k]=="'": k=charend(e,k); continue
                d+=(e[k]=='(')-(e[k]==')'); k+=1
                if d==0: break
            cond=e[3:k]; r=e[k:].lstrip()
            if not r.startswith('"'): continue
            A=readlit(r,0); r2=r[A.b:].strip()
            if not r2.startswith('else'): continue
            r2=r2[4:].lstrip()
            if not r2.startswith('"'): continue
            B=readlit(r2,0)
            if r2[B.b:].strip(): continue
            def join(x):
                q=list(parts[:n]); a=list(x); q[-1]+=a[0]; q+=a[1:]; q[-1]+=parts[n+1]; return q+list(parts[n+2:])
            a,ka=build(join(A.parts),stat); b,kb=build(join(B.parts),stat)
            return f'(if {cond} {a} else {b})',ka+kb
    k=key(parts).replace('\x00','')
    args=[transform(p[1]) for p in parts if isinstance(p,tuple)]
    lit='"'+key(parts).replace('\x00','" +\n                "')+'"'
    return (('msg(' if stat else 'tr(')+lit+''.join(', '+a for a in args)+')'),[k]
def transform(expr): return process(expr,quiet=True)[0]
def groups(src,toks):
    g=[]
    for t in toks:
        if g and re.fullmatch(r'\s*\+\s*',src[g[-1][-1][0].b:t[0].a]) : g[-1].append(t)
        else: g.append([t])
    return g
def animlabel(src,a,call): return bool(re.search(r'\blabel = $',src[max(0,a-12):a])) and bool(re.search(r'(^|\.)(animate\w*|AnimatedContent|AnimatedVisibility|Crossfade|updateTransition|rememberInfiniteTransition|animateFloat|animateColor|ViewSwitch|PageSwitch)$',call))
def process(src,quiet=False,want=None):
    toks=tokens(src); out=src; found=[]; wrapped=[]
    for g in reversed(groups(src,toks)):
        a,b=g[0][0].a,g[-1][0].b; stat,call_,rem=g[0][1],g[0][2],g[0][3]
        parts=['']
        for n,t in enumerate(g):
            ps=list(t[0].parts); parts[-1]+=('\x00' if n else '')+ps[0]; parts+=ps[1:]
        pre=src[max(0,a-60):a]
        bad=animlabel(src,a,call_) or SKIPCALL.search(call_) or re.search(r'(==|!=|\bin|->\s*Regex\(|const val \w+(: String)? =)\s*$',pre) or re.search(r'^\s*"?\s*->',src[b:b+6]) and re.search(r'(^|\n|,)\s*$',pre) or re.match(r'\s+to\s',src[b:b+5])
        try: code,keys=build(parts,stat and not quiet)
        except Exception as e: found.append((a,'ERR '+str(e),call_,stat)); continue
        hk=[k for k in keys if human(k)]
        if not hk or any(k in IGN for k in keys): continue
        have=all(norm(k.replace('\\"','"').replace('\\n','\\n')) in T for k in hk)
        if bad:
            found.append((a,('BAD',hk),call_,stat)); continue
        if have and bad is None: pass
        if have: out=out[:a]+code+out[b:]; wrapped.append((a,hk,stat,rem))
        else: found.append((a,[k for k in hk if norm(k.replace('\\"','"')) not in T],call_,stat))
    return out,found,wrapped
def files(args):
    r=[]
    for a in args: r+=sorted(glob.glob(J+a+('.kt' if not a.endswith('.kt') else ''),recursive=True))
    return r
if __name__=='__main__':
    mode=sys.argv[1]; fs=files(sys.argv[2:]); un=collections.OrderedDict(); bad=[]; tot=0
    for f in fs:
        src=open(f).read(); out,found,wr=process(src); nm=f[len(J):-3]; tot+=len(wr)
        for a,k,c,s in reversed(found):
            line=src.count('\n',0,a)+1
            if isinstance(k,str): bad.append(f'{nm}:{line} {k}'); continue
            if k and k[0]=='BAD': bad.append(f'{nm}:{line} [{c}] {k[1]}'); continue
            for x in k: un.setdefault(x,[]).append(f'{nm}:{line}{"*" if s else ""}')
        if mode=='apply' and wr:
            need=[x for x in('tr','msg') if re.search(r'\b'+x+r'\("',out) and f'import dev.nostafobic.qefto.design.{x}\n' not in out and not nm.startswith('design/')]
            for x in need:
                new='import dev.nostafobic.qefto.design.'+x; ims=list(re.finditer(r'^import .*$',out,re.M))
                at=next((m.start() for m in ims if m.group()>new),ims[-1].end()+1) if ims else out.index('\n',out.index('package '))+1
                out=out[:at]+('' if ims else '\n')+new+'\n'+out[at:]
            open(f,'w').write(out)
            for a,k,s,r in reversed(wr):
                line=src.count('\n',0,a)+1
                if s: print('STATIC',f'{nm}:{line}',k[0][:80])
                elif r: print('REMEMBER',f'{nm}:{line}',k[0][:80])
    if mode=='list':
        for k,w in un.items(): print(w[0]+(f' +{len(w)-1}' if len(w)>1 else ''),'|',k)
        if '-b' in os.environ.get('TL',''): print('--- not wrapped'); print('\n'.join(bad))
    if mode=='count': print(len(fs),'files;',tot,'places have Bangla;',len(un),'texts without,',sum(len(re.findall(r'\S+',k)) for k in un),'words;',len(bad),'left out')
