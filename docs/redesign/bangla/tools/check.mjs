import {createRequire} from 'module'; const require=createRequire(import.meta.url); const {chromium}=require('playwright'); import fs from 'fs'; import http from 'http'; import path from 'path';
const S='/tmp/claude-0/s/878759448097/scratchpad/',O=S+'page/out/',F=fs.readdirSync(S,{recursive:true}).filter(f=>/artifact-files\/.*\/fonts\/anek-400\.woff2$/.test(f))[0]; const L=F?S+F.replace('fonts/anek-400.woff2',''):O;
const types={'.html':'text/html','.js':'text/javascript','.webp':'image/webp','.woff2':'font/woff2'};
const srv=http.createServer((q,r)=>{let p=q.url.split('?')[0];if(p==='/')p='/index.html';for(const d of [O,L]){const top=path.resolve(d)+path.sep,f=path.resolve(top,'.'+p);if(f.startsWith(top)&&fs.existsSync(f)){r.setHeader('content-type',types[path.extname(f)]||'');return r.end(fs.readFileSync(f))}}r.statusCode=404;r.end()}).listen(0);
const base='http://localhost:'+srv.address().port;
const J='/root/.claude/projects/-home-user-QEFTO/93dd9bed-c5e1-5a1c-a405-caa3e48f8d4c/tool-results/';
const docs={picks:{},fixes:{},notes:{}};for(const f of fs.readdirSync(J).filter(f=>f.startsWith('mcp-claude-artifacts-blob'))){const d=fs.readFileSync(J+f,'utf8').trim().split('\n').map(x=>JSON.parse(x));const k=d.length==40?'picks':'fixes';for(const x of d)docs[k][x.id]=x.data}
const b=await chromium.launch(); const errs=[];
for(const [n,w,h,dark,db] of [['wide',1280,800,false,true],['phone',390,844,true,true],['nodb',700,900,false,false]]){
  const p=await b.newPage({viewport:{width:w,height:h},colorScheme:dark?'dark':'light'}); p.on('pageerror',e=>errs.push(n+' '+e.message)); p.on('requestfailed',r=>{});
  if(db)await p.addInitScript(d=>{window.__w=[];const cb={};const snap=c=>({metadata:{fromCache:false},docs:Object.entries(d[c]).map(([id,v])=>({id,data:()=>v}))});
    window.claude={use:async()=>({collection:c=>({limit:()=>({onSnapshot:f=>{cb[c]=f;setTimeout(()=>f(snap(c)),20)}})}),doc:q=>({onSnapshot:f=>setTimeout(()=>f({exists:false}),20),set:async v=>{window.__w.push(['set',q,v]);const[c,i]=q.split('/');d[c][i]=v;cb[c]&&cb[c](snap(c))},delete:async()=>{window.__w.push(['delete',q])}})})}},docs);
  await p.goto(base+'/'); await p.waitForTimeout(500);
  const wide=await p.evaluate(()=>document.documentElement.scrollWidth-innerWidth); 
  console.log(n,'overflow',wide,'count:',await p.textContent('#count'),'marked:',await p.$$eval('.row button.set',x=>x.length),'buttons',await p.$$eval('.row button',x=>x.length));
  await p.screenshot({path:S+`page/prev/${n}-top.png`});
  for(const id of ['new','words','next']){await p.evaluate(i=>document.getElementById(i).scrollIntoView({behavior:'instant'}),id);await p.waitForTimeout(300);await p.screenshot({path:S+`page/prev/${n}-${id}.png`})}
  await p.evaluate(()=>document.getElementById('carried').scrollIntoView({behavior:'instant'})); await p.waitForTimeout(200); await p.screenshot({path:S+`page/prev/${n}-carried.png`});
  if(n==='wide'){
    // change a line, a word, put both back; the old saved lines must survive
    const row=p.locator('#carried button').first(); await row.click(); await p.keyboard.press('Control+A'); await p.keyboard.type('পরীক্ষা'); await p.keyboard.press('Tab'); await p.waitForTimeout(100);
    console.log('after change',await p.textContent('#count'),await row.textContent());
    await row.click(); await p.keyboard.press('Control+A'); await p.keyboard.press('Backspace'); await p.keyboard.press('Tab'); await p.waitForTimeout(100);
    const wd=p.locator('#wordlist button').nth(1); await wd.click(); await p.keyboard.press('Control+A'); await p.keyboard.type('নতুন'); await p.keyboard.press('Tab'); await p.waitForTimeout(100); console.log('word',await p.textContent('#count'));
    await wd.click(); await p.keyboard.press('Control+A'); await p.keyboard.press('Backspace'); await p.keyboard.press('Tab'); await p.waitForTimeout(100);
    console.log('put back',JSON.stringify(await p.textContent('#count')),await wd.textContent()); console.log(JSON.stringify(await p.evaluate(()=>window.__w)));
  }
  await p.close();
}
console.log('errors',errs); await b.close(); srv.close();
