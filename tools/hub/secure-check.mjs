// 2.1.1, "Encrypted browsers only" (N-410): what a hub page that's open on http:// says once the hub takes only https://, in
// real Chromium against a stand-in hub: a paired page and one that's only just pairing are both told where to go, the address
// is a link there and nothing else can be, and the page asks nothing more. The hub's own side is in EncryptedOnly211Test.
//
//   node tools/hub/secure-check.mjs [out-dir]        (needs Playwright's Chromium; about 15 s)
import {createRequire} from "node:module";
import http from "node:http";
import fs from "node:fs";
import path from "node:path";
import {fileURLToPath} from "node:url";

const {chromium} = createRequire(import.meta.url)("playwright");
const here = path.dirname(fileURLToPath(import.meta.url));
const assets = path.resolve(here, "../../app/src/main/assets/hub");
const out = path.resolve(process.argv[2] || "build/secure-check");
fs.mkdirSync(out, {recursive: true});
const wait = ms => new Promise(r => setTimeout(r, ms));

let paired = false, only = false, asked = 0, bangla = false, there = "https://192.168.1.23:31125";
const types = {".js": "text/javascript", ".css": "text/css", ".html": "text/html", ".png": "image/png", ".woff2": "font/woff2"};
/** The Bangla the hub sends its pages (`WebWords`), from the same list. */
const lines = Object.fromEntries(fs.readFileSync(path.resolve(here, "../../app/src/main/res/raw/lang_bn.tsv"), "utf8").split("\n").filter(l => l.includes("\t")).map(l => l.split("\t").slice(0, 2)));
const kept = fs.readFileSync(path.join(assets, "words.txt"), "utf8").split("\n").filter(l => l.endsWith("\tkept")).map(l => l.slice(0, -5));
const server = http.createServer((req, res) => {
  const name = new URL(req.url, "http://hub").pathname;
  const json = (code, body) => { res.writeHead(code, {"content-type": "application/json"}); res.end(JSON.stringify(body)); };
  if (name.startsWith("/api/")) {
    asked++;
    if (only) return json(401, {error: `The hub now takes only encrypted browsers. Open ${there} and pair again.`, secure: there});
    if (name === "/api/pair") { paired = true; return json(200, {ok: true}); }
    if (!paired) return json(401, {error: "Pair this device to continue."});
    if (name === "/api/state") return json(200, {self: {id: "lap", name: "Laptop", host: false}, devices: [{id: "host", name: "Pixel", host: true, app: true}, {id: "lap", name: "Laptop"}], offers: [], clips: [], casts: [], sends: true});
    return json(200, {ok: true});
  }
  if (name === "/words.js") { res.writeHead(200, {"content-type": "text/javascript"}); return res.end(`export const words=${JSON.stringify(bangla ? {lang: "bn", lines, kept} : {lang: "en", lines: {}, kept: []})};`); }
  const file = path.join(assets, name === "/" ? "index.html" : path.basename(name));
  if (!fs.existsSync(file)) { res.writeHead(404); return res.end(); }
  res.writeHead(200, {"content-type": types[path.extname(file)] || "application/octet-stream"}); fs.createReadStream(file).pipe(res);
}).listen(0, "127.0.0.1");
await new Promise(r => server.once("listening", r));

const browser = await chromium.launch();
let failed = 0;
const check = (name, ok, seen = "") => { if (!ok) failed++; console.log((ok ? "ok    " : "FAIL  ") + name + (ok ? "" : " · " + JSON.stringify(seen))); };
const said = page => page.evaluate(() => { const m = document.getElementById("pair-message"), a = m.querySelector("a"), box = m.getBoundingClientRect(), card = m.parentElement.getBoundingClientRect();
  return {hidden: m.hidden, text: m.textContent, link: a?.href, links: m.querySelectorAll("a").length, others: m.querySelectorAll(":not(a)").length, form: document.getElementById("pair-form").offsetParent !== null,
    inside: box.left >= card.left - 1 && box.right <= card.right + 1 && document.documentElement.scrollWidth <= innerWidth}; });
const words = `The hub now takes only encrypted browsers. Open ${there} and pair again.`;

async function open(size, run) {
  paired = false; only = false; there = "https://192.168.1.23:31125";
  const page = await browser.newPage({viewport: size, deviceScaleFactor: 2});
  const errors = []; page.on("pageerror", e => errors.push(String(e)));
  await page.goto(`http://127.0.0.1:${server.address().port}/`);
  await page.waitForSelector("#pair-form");
  await run(page);
  check("no errors on the page", errors.length === 0, errors);
  await page.close();
}
const pair = async page => { await page.fill("#pair-code", "ABCD1234"); await page.evaluate(() => { const n = document.getElementById("pair-name"); if (n) n.value = "Laptop"; }); await page.evaluate(() => document.getElementById("pair-form").requestSubmit()); await wait(900); };

for (const [name, size] of [["phone", {width: 360, height: 740}], ["desktop", {width: 1280, height: 800}]]) {
  await open(size, async page => {
    await pair(page);
    check(`${name}: paired`, !(await said(page)).form, await said(page));
    only = true; await wait(3500);
    const now = await said(page);
    check(`${name}: an open page is told where to go`, !now.hidden && now.text === words && now.link === there + "/" && now.links === 1, now);
    check(`${name}: with the pairing form again, and it fits`, now.form && now.inside, now);
    await page.screenshot({path: path.join(out, `secure-${name}.png`)});
    const before = asked; await wait(4000);
    check(`${name}: it stops asking`, asked - before <= 1, asked - before);
  });
}
await open({width: 360, height: 740}, async page => {
  only = true; await pair(page);
  const now = await said(page);
  check("a page that's pairing is told too", !now.hidden && now.text === words && now.link === there + "/", now);
});
await open({width: 360, height: 740}, async page => {
  only = true; there = 'https://x"><img src=x onerror=alert(1)>'; await pair(page);
  const now = await said(page);
  check("what isn't an address is only words", now.links === 0 && now.others === 0 && !now.hidden, now);
  there = "javascript:alert(1)"; await pair(page);
  check("nor is a script a link", (await said(page)).links === 0, await said(page));
});
bangla = true;
await open({width: 360, height: 740}, async page => {
  await pair(page); only = true; await wait(3500);
  const now = await said(page);
  check("in Bangla", now.text === `হাবে এখন শুধু এনক্রিপ্ট করা ব্রাউজার যুক্ত হতে পারে। ${there} খুলে আবার যুক্ত হোন।` && now.link === there + "/" && now.inside, now);
  await page.screenshot({path: path.join(out, "secure-bangla.png")});
});
await browser.close(); server.close();
console.log(failed ? `${failed} failed` : "all good"); process.exit(failed ? 1 : 0);
