// 2.1.1 (N-406): checks going live from a browser on the hub's page, in real Chromium against a made-up hub, over plain
// http as most computers open it: the form and its warnings, videos sent piece by piece just as they're asked for, their
// pictures, a video that can't be read any more, a long list in parts, Stop, and the hub ending it. The screen itself needs
// https and a real one: here only what the page says without them. At a phone, a zoomed phone (328×600 at DPR 3.9) and a
// desktop size, then in other themes and in Bangla.
//
//   ./gradlew … :app:testDebugUnitTest --tests '*Rc18TextureTest*' --tests '*WebWordsTest*'   (once: the themes, the Bangla page)
//   node tools/hub/golive-check.mjs [out-dir]
import {createRequire} from "node:module";
import http from "node:http";
import fs from "node:fs";
import os from "node:os";
import path from "node:path";
import {fileURLToPath} from "node:url";

const {chromium} = createRequire(import.meta.url)("playwright");
const here = path.dirname(fileURLToPath(import.meta.url));
const assets = path.resolve(here, "../../app/src/main/assets/hub");
const themes = path.resolve(here, "../../app/build/hub-themes");
const fonts = path.resolve(here, "../../app/src/main/res/font");
const bangla = path.resolve(here, "../../app/build/hub-bangla");
const out = path.resolve(process.argv[2] || path.resolve(here, "../../app/build/golive-check"));
fs.mkdirSync(out, {recursive: true});
const types = {".html": "text/html", ".css": "text/css", ".js": "text/javascript", ".png": "image/png", ".woff2": "font/woff2", ".woff": "font/woff", ".webp": "image/webp", ".ttf": "font/ttf"};
let failed = 0;
const ok = (good, what) => { console.log((good ? "ok   " : "FAIL ") + what); if (!good) failed++; };
const read = req => new Promise(done => { const all = []; req.on("data", d => all.push(d)); req.on("end", () => done(Buffer.concat(all))); });
const json = (res, code, data) => { res.writeHead(code, {"content-type": "application/json"}); res.end(JSON.stringify(data)); };
const wait = async (test, ms = 6000) => { for (const end = Date.now() + ms; Date.now() < end; await new Promise(r => setTimeout(r, 40))) if (test()) return true; return false; };

/** One made-up hub for each run, so the runs can go side by side. */
async function madeUpHub({theme = "jade", words = false, https = true} = {}) {
  const it = {casts: [], ops: [], asks: [], pieces: new Map(), wants: [], over: false, watching: 0, https};
  const files = (at, res) => {
    const name = at === "/" ? "index.html" : path.basename(at), told = path.join(bangla, name);
    const file = at === "/theme.css" ? path.join(themes, `theme-${theme}.css`) : at.startsWith("/texture/") ? path.join(themes, "texture-" + name) : at.startsWith("/font/") ? path.join(fonts, name)
      : words && fs.existsSync(told) ? told : path.join(assets, name);
    if (!fs.existsSync(file) || !fs.statSync(file).isFile()) { res.writeHead(404); return res.end(); }
    res.writeHead(200, {"content-type": types[path.extname(file)] || "application/octet-stream"}); fs.createReadStream(file).pipe(res);
  };
  const server = http.createServer(async (req, res) => {
    const at = new URL(req.url, "http://x").pathname;
    if (at === "/api/state") return json(res, 200, {self: {id: "lap", name: "Laptop"}, devices: [], offers: [], clips: [], casts: it.casts, https: it.https});
    if (at === "/api/action") {
      const data = JSON.parse(await read(req)); it.ops.push(data);
      if (data.op === "page" || data.op === "pageAdd") {
        const from = it.ops.filter(o => o.files && o !== data).reduce((n, o) => n + o.files.length, 0);
        if (data.op === "page") { it.over = false; it.casts = [{id: "browsercast", by: "lap", byName: "Laptop", title: data.title, files: data.files?.length || 0, locked: !!data.password, watching: 0, address: ""}]; }
        return json(res, 200, {id: "browsercast", items: data.files.map((_, i) => "v" + (from + i))});
      }
      if (data.op === "pageEnd") { it.over = true; it.casts = []; }
      return json(res, 200, {ok: true});
    }
    if (at.endsWith("/ask")) {
      it.asks.push(JSON.parse(await read(req)));
      await wait(() => it.over || it.wants.length || it.watching !== it.asks.at(-1).watching, 1500);
      return it.over ? json(res, 410, {error: "This broadcast has ended."}) : json(res, 200, {pieces: it.wants.splice(0), key: false, on: false, watching: it.watching});
    }
    if (at.includes("/piece/")) { it.pieces.set(path.basename(at), await read(req)); return json(res, 200, {ok: true}); }
    if (at.startsWith("/api/")) { res.writeHead(404); return res.end(); }
    files(at, res);
  });
  await new Promise(r => server.listen(0, "127.0.0.1", r)); it.port = server.address().port; it.close = () => server.close(); return it;
}

const box = fs.mkdtempSync(path.join(os.tmpdir(), "golive-"));
const browser = await chromium.launch({args: ["--no-proxy-server", "--host-resolver-rules=MAP hub.test 127.0.0.1"]});
const sizes = {phone: {width: 411, height: 891, deviceScaleFactor: 1}, zoomed: {width: 328, height: 600, deviceScaleFactor: 3.9}, desktop: {width: 1280, height: 800, deviceScaleFactor: 1}};
const PHONE = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Mobile Safari/537.36";
async function open(hub, name, size, more = {}) {
  const small = size !== sizes.desktop;
  const context = await browser.newContext({viewport: {width: size.width, height: size.height}, deviceScaleFactor: size.deviceScaleFactor, isMobile: small, hasTouch: small, ...(small ? {userAgent: PHONE} : {}), ...more});
  const page = await context.newPage(); page.on("pageerror", e => ok(false, name + ": a script error: " + e.message));
  page.on("console", m => { if (m.type() === "error" && /Content Security/.test(m.text())) ok(false, name + ": " + m.text().slice(0, 140)); });
  await page.goto(`http://hub.test:${hub.port}/`, {waitUntil: "load"}); await page.waitForSelector("#workspace:not([hidden])"); await page.click("[data-view=live]"); await page.waitForSelector("#golive:not([hidden])");
  return page;
}
const shot = async (page, name) => { await page.waitForTimeout(500); await page.screenshot({path: path.join(out, name + ".png"), fullPage: true}); };
const fits = page => page.evaluate(() => document.documentElement.scrollWidth <= innerWidth && [...document.querySelectorAll("#golive *, #onair *")].filter(e => e.offsetParent).every(e => e.getBoundingClientRect().right <= innerWidth + .5));
const choose = async (page, list) => { const [chooser] = await Promise.all([page.waitForEvent("filechooser"), page.click("#golive-go")]); await chooser.setFiles(list); };

async function check(name, size) {
  const hub = await madeUpHub(), page = await open(hub, name, size), folder = path.join(box, name); fs.mkdirSync(folder);
  const bytes = Buffer.alloc(1_500_000, 0).map((_, i) => (i * 31 + (i >> 9)) & 255), one = path.join(folder, "Harbour.mp4"), two = path.join(folder, "Market.mkv"), notes = path.join(folder, "notes.txt");
  fs.writeFileSync(one, bytes); fs.writeFileSync(two, bytes.subarray(0, 90_000)); fs.writeFileSync(notes, "hello");
  ok(await page.isVisible("#golive-kind") === (name === "desktop"), name + ": a screen is offered on a computer only");
  ok(await page.getAttribute("#golive-title", "placeholder") === "Laptop's videos", name + ": named after the browser");
  ok(!await page.isVisible("#golive-plain"), name + ": no warning without a password");
  await page.fill("#golive-word", "blue door"); ok(await page.isVisible("#golive-plain"), name + ": over http it says that others could read the password");
  await page.click("#golive-show"); ok(await page.getAttribute("#golive-word", "type") === "text" && await page.getAttribute("#golive-show", "aria-pressed") === "true", name + ": the eye shows it");
  ok(await fits(page), name + ": the form fits"); ok(await page.evaluate(() => [...document.querySelectorAll("#golive button, #golive input:not([hidden])")].filter(b => b.offsetParent).every(b => b.getBoundingClientRect().height >= (innerWidth === 411 ? 44 : 2.5 * parseFloat(getComputedStyle(document.documentElement).fontSize)))), name + ": everything is big enough to tap");
  await shot(page, name + "-form");
  await choose(page, [notes]); await page.waitForFunction(() => document.getElementById("toast").textContent.includes("Choose at least one video")); ok(!hub.ops.some(o => o.op === "page"), name + ": without a video nothing starts");
  await choose(page, [one, two, notes]); await page.waitForSelector("#onair:not([hidden])");
  const start = hub.ops.find(o => o.op === "page"); ok(start.title === "Laptop's videos" && start.password === "blue door" && start.files.map(f => f.name).join() === "Harbour.mp4,Market.mkv" && start.files[0].size === bytes.length, name + ": the hub gets the title, the password and the videos only");
  ok(await page.isHidden("#golive") && await page.isVisible("#onair-lock") && !await page.isVisible("#onair-live"), name + ": its card takes the form's place");
  ok(await page.evaluate(() => document.activeElement.id) === "onair-stop", name + ": Stop is next for a keyboard");
  hub.wants.push({ask: "a1", id: "v0", at: 524288, size: 524288}, {ask: "a2", id: "v0", at: 1048576, size: bytes.length - 1048576}, {ask: "a3", id: "v1", at: 0, size: 90_000});
  ok(await wait(() => hub.pieces.size === 3) && hub.pieces.get("a1").equals(bytes.subarray(524288, 1048576)) && hub.pieces.get("a2").equals(bytes.subarray(1048576)) && hub.pieces.get("a3").equals(bytes.subarray(0, 90_000)), name + ": it sends just the pieces asked for");
  hub.watching = 3; await page.waitForFunction(() => document.getElementById("onair-count").textContent === "2 videos · 3 viewers"); ok(await fits(page), name + ": the card fits"); await shot(page, name + "-onair");
  fs.rmSync(two); hub.wants.push({ask: "a4", id: "v1", at: 0, size: 90_000});
  ok(await wait(() => hub.ops.some(o => o.op === "pageTake" && o.id === "v1")), name + ": a deleted video leaves the broadcast"); await page.waitForFunction(() => document.getElementById("toast").textContent.includes("Market.mkv can't be read any more"));
  ok((await page.textContent("#onair-count")).startsWith("1 video ·"), name + ": and the count follows");
  await page.click("#onair-stop"); await page.waitForSelector("#golive:not([hidden])"); ok(await wait(() => hub.ops.some(o => o.op === "pageEnd")) && await page.inputValue("#golive-word") === "", name + ": Stop ends it and forgets the password");
  ok(await page.evaluate(() => document.activeElement.id) === "golive-go", name + ": back at the button it began with");
  await choose(page, [one]); await page.waitForSelector("#onair:not([hidden])"); hub.over = true; hub.casts = [];
  await page.waitForSelector("#golive:not([hidden])"); ok((await page.textContent("#toast")).includes("Your broadcast ended"), name + ": ended by the hub, it says so");
  await page.context().close(); hub.close();
}
/** The rest: a list too long for one message, another tab's broadcast, and the screen without https. */
async function more() {
  const hub = await madeUpHub(), page = await open(hub, "more", sizes.desktop), folder = path.join(box, "many"); fs.mkdirSync(folder);
  const many = Array.from({length: 700}, (_, i) => path.join(folder, `A holiday video with quite a long name, as cameras and people give them, number ${i}.mp4`)); for (const f of many) fs.writeFileSync(f, "x");
  await choose(page, many); await page.waitForFunction(() => document.getElementById("onair-count").textContent.startsWith("700 videos"), null, {timeout: 15000});
  const lists = hub.ops.filter(o => o.files); ok(lists.length > 1 && lists.every(o => JSON.stringify(o).length < 128 * 1024) && lists.flatMap(o => o.files).length === 700, `more: 700 videos in ${lists.length} parts`);
  const tab = await page.context().newPage(); await tab.goto(`http://hub.test:${hub.port}/`); await tab.waitForSelector("#workspace:not([hidden])"); await tab.click("[data-view=live]"); await tab.waitForSelector("#onair:not([hidden])");
  ok((await tab.textContent("#onair-note")).includes("another tab"), "more: another tab says where it runs"); await tab.click("#onair-stop"); await tab.waitForSelector("#golive:not([hidden])"); await page.waitForSelector("#golive:not([hidden])"); ok(true, "more: and can stop it");
  await tab.close(); await page.click("[data-kind=screen]"); ok(await page.isHidden("#golive-form") && await page.getAttribute("#golive-cant a", "href") === `https://hub.test:${hub.port}/`, "more: a screen over http: the https address instead"); await shot(page, "desktop-screen-http");
  hub.https = false; await page.waitForFunction(() => document.getElementById("golive-cant").textContent.includes("Let browsers use https://"), null, {timeout: 9000}); ok(true, "more: with https off it says where to turn it on"); await shot(page, "desktop-screen-https-off");
  await page.context().close(); hub.close();
}
async function look(theme, words) {
  const hub = await madeUpHub({theme, words}), light = ["light", "matcha"].includes(theme), name = (words ? "bangla-" : "theme-") + theme;
  const page = await open(hub, name, words ? sizes.zoomed : sizes.desktop, {colorScheme: light ? "light" : "dark"});
  await page.fill("#golive-word", "blue"); ok(await fits(page), name + ": the form fits"); await shot(page, name + "-form");
  const file = path.join(box, name + ".mp4"); fs.writeFileSync(file, "x"); await choose(page, [file]); await page.waitForSelector("#onair:not([hidden])"); ok(await fits(page), name + ": the card fits"); await shot(page, name + "-onair");
  await page.context().close(); hub.close();
}
const runs = [...Object.entries(sizes).map(([name, size]) => check(name, size)), more(), ...["light", "espresso", "matcha"].map(theme => look(theme, false)), ...(fs.existsSync(bangla) ? [look("jade", true)] : [])];
if (!fs.existsSync(bangla)) console.log("     no Bangla page yet: run *WebWordsTest* first");
for (const run of await Promise.allSettled(runs)) if (run.status === "rejected") ok(false, String(run.reason).slice(0, 400));
await browser.close(); fs.rmSync(box, {recursive: true, force: true});
console.log(failed ? failed + " failed" : "all passed"); process.exit(failed ? 1 : 0);
