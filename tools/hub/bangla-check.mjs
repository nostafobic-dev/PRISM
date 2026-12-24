// 2.1.1 (N-393): the hub's pages in Bangla, in real Chromium, as the phone sends them (WebWordsTest writes them). Every text
// on the page, read out or in an empty field is looked at in every state here: no English left but names, nothing wider
// than the screen, at a phone, a zoomed phone (328×600 at DPR 3.9, as ColorOS's larger text does) and a desktop size.
//
//   ./gradlew … :app:testDebugUnitTest --tests '*WebWordsTest*'
//   node tools/hub/bangla-check.mjs [out-dir]
import {createRequire} from "node:module";
import http from "node:http";
import fs from "node:fs";
import path from "node:path";
import {fileURLToPath} from "node:url";

const {chromium} = createRequire(import.meta.url)("playwright");
const here = path.dirname(fileURLToPath(import.meta.url));
const assets = path.resolve(here, "../../app/src/main/assets/hub");
const sent = path.resolve(here, "../../app/build/hub-bangla");
const fonts = path.resolve(here, "../../app/src/main/res/font");
const out = path.resolve(process.argv[2] || path.resolve(here, "../../app/build/bangla-check"));
if (!fs.existsSync(path.join(sent, "words.js"))) { console.error("Run WebWordsTest first (no " + sent + ")."); process.exit(2); }
fs.mkdirSync(out, {recursive: true});

/** What the test itself named, and what's the same in Bangla. */
const NAMES = ["QEFTO", "Qefto", "Laptop", "Pixel 8", "Rahim", "holiday.mp4", "holiday", "notes.pdf", "song.mp3", "Trip", "Movie night", "https://example.com/a", "Windows PC", "Linux device", "Android device",
  "MP4", "MP3", "M4A", "SRT", "CC", "Chrome", "Safari", "JavaScript", "SHA-256", "Space", "Shift", "KiB", "MiB", "GiB", "KB", "MB", "GB", "fps", "Mbps", "AM", "PM", "5.1", "AC-3"];
const GB = 1024 ** 3;
const offer = (id, from, status, more = {}) => ({id, name: "holiday.mp4", size: 2 * GB, from, to: from === "me" ? "host" : "me", fromName: from === "host" ? "" : "Pixel 8", toName: from === "me" ? "Pixel 8" : "", status, offset: 0.4 * GB, mime: "video/mp4", sha256: "a".repeat(64), ...more});
const clip = (id, from, text, audience = "") => ({id, from, fromName: from === "host" ? "" : "Pixel 8", text, audience, ageMs: 1000});
const state = {self: {id: "me", name: "Laptop", host: false}, devices: [{id: "me", name: "Laptop"}, {id: "p8", name: "Pixel 8"}],
  offers: [offer("1", "p8", "pending"), offer("2", "host", "complete"), offer("3", "p8", "declined"), offer("4", "me", "pending"), offer("5", "p8", "transferring"), offer("6", "p8", "complete", {gone: true})],
  clips: [clip("a", "host", "Rahim", "only to you"), clip("b", "p8", "https://example.com/a", "to you and 2 more"), clip("c", "me", "Rahim", "to Pixel 8")],
  broadcast: {active: true, id: "abcdefgh12", title: "Movie night", files: 3, party: false, screen: false}};
const item = (id, name, folder = "", audio = false) => ({id, name, folder, audio, size: 48e6, modified: 1, durationMs: 83000, subtitles: false});
const room = {id: "abcdefgh12", title: "Movie night", viewer: "Rahim", items: [item("i1", "holiday.mp4"), item("i2", "song.mp3", "", true), item("i3", "holiday.mp4", "Trip")], party: null};

let paired = true, ended = null;
const types = {".html": "text/html; charset=utf-8", ".css": "text/css", ".js": "text/javascript", ".png": "image/png", ".woff2": "font/woff2", ".woff": "font/woff", ".ttf": "font/ttf"};
const server = http.createServer((req, res) => {
  const at = new URL(req.url, "http://x").pathname;
  const json = (data, code = 200) => { res.writeHead(code, {"content-type": "application/json"}); res.end(JSON.stringify(data)); };
  if (at.startsWith("/api/b/")) {
    if (ended) return json({error: ended[1]}, ended[0]);
    if (at.includes("/tracks/")) return json({audio: [{n: 0, label: "Hindi · 5.1 · AC-3", language: "hin", default: true, text: false, web: false}, {n: 1, label: "Audio 2 · Stereo", language: "", default: false, text: false, web: true}],
      subtitles: [{n: 0, label: "English", language: "eng", default: false, text: true}], original: 0});
    if (/\/(file|thumb|sub)\//.test(at)) { res.writeHead(404); return res.end(); }
    return json(room);
  }
  if (at === "/api/state") return paired ? json(state) : json({error: "Pair this device to continue."}, 401);
  if (at === "/api/pair") return json({error: "The code is incorrect or has expired."}, 403);
  if (at.startsWith("/api/")) return json({ok: true});
  const name = at === "/" ? "index.html" : at.startsWith("/b/") ? "watch.html" : path.basename(at);
  const file = [path.join(sent, name), at.startsWith("/font/") ? path.join(fonts, name) : path.join(assets, name)].find(f => fs.existsSync(f));
  if (!file) { res.writeHead(404); return res.end(); }
  res.writeHead(200, {"content-type": types[path.extname(file)] || "application/octet-stream"});
  fs.createReadStream(file).pipe(res);
});
await new Promise(r => server.listen(0, "127.0.0.1", r));
const base = `http://127.0.0.1:${server.address().port}`;
const browser = await chromium.launch();
const wrong = [];

const SIZES = [["phone", {viewport: {width: 411, height: 891}, deviceScaleFactor: 2, isMobile: true, hasTouch: true}],
  ["zoomed", {viewport: {width: 328, height: 600}, deviceScaleFactor: 3.9, isMobile: true, hasTouch: true}],
  ["desktop", {viewport: {width: 1280, height: 800}, deviceScaleFactor: 1}]];

for (const [size, options] of SIZES) {
  const look = async (page, name, whole = false) => {
    await page.waitForTimeout(350);
    const found = await page.evaluate(names => {
      const shown = e => { for (let x = e; x; x = x.parentElement) { const s = getComputedStyle(x); if (s.display === "none" || s.visibility === "hidden" || x.closest("[aria-hidden=true]") && !x.closest("[aria-hidden=true]").matches(".seek-ripple")) return false; } return true; };
      const english = text => { let left = text; for (const n of names) left = left.split(n).join(" "); return /[A-Za-z]{2,}/.test(left); };
      const texts = [];
      const walk = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT);
      while (walk.nextNode()) { const n = walk.currentNode; if (n.data.trim() && shown(n.parentElement) && !n.parentElement.closest("script,noscript,style,kbd")) texts.push(n.data.trim()); }
      for (const e of document.querySelectorAll("[aria-label],[placeholder],[title],[aria-valuetext]")) if (shown(e)) for (const a of ["aria-label", "placeholder", "title", "aria-valuetext"]) if (e.getAttribute(a)) texts.push(e.getAttribute(a));
      const wide = [...document.querySelectorAll("body *")].filter(e => shown(e) && e.getBoundingClientRect().width && e.getBoundingClientRect().right > innerWidth + 1 && !e.closest(".crumbs,.sprite,.field,.ambient")).slice(0, 3).map(e => e.tagName + "." + e.className + ": " + e.textContent.trim().slice(0, 40));
      // A button or label whose words don't fit in it.
      const cut = [...document.querySelectorAll("button,a.button,.nav-badge,.connection span,h1,h2,h3,label")].filter(e => shown(e) && e.textContent.trim() && getComputedStyle(e).overflow !== "visible" && e.scrollWidth > e.clientWidth + 1).map(e => e.textContent.trim().slice(0, 40));
      return {left: [...new Set(texts.filter(english))], wide, cut, lang: document.documentElement.lang, font: document.fonts.check('16px "Host Grotesk"', "ক")};
    }, NAMES);
    if (found.lang !== "bn") wrong.push(`${size} ${name}: lang is ${found.lang}`);
    if (found.left.length) wrong.push(`${size} ${name}: in English: ${JSON.stringify(found.left)}`);
    if (found.wide.length) wrong.push(`${size} ${name}: wider than the screen: ${JSON.stringify(found.wide)}`);
    if (found.cut.length) wrong.push(`${size} ${name}: cut: ${JSON.stringify(found.cut)}`);
    await page.screenshot({path: path.join(out, `${size}-${name}.png`), fullPage: whole});
  };
  const open = async at => {
    const page = await browser.newPage(options);
    page.on("pageerror", e => wrong.push(`${size} ${at}: ${e.message}`));
    await page.goto(base + at, {waitUntil: "load"});
    await page.waitForTimeout(700);
    return page;
  };

  paired = false;
  let page = await open("/");
  await look(page, "pair");
  await page.fill("#pair-code", "ABCD2345"); await page.click("#pair-form button[type=submit]"); await look(page, "pair-wrong");
  await page.close();
  paired = true;
  page = await open("/");
  await look(page, "send");
  for (const view of ["receive", "clipboard", "live"]) { await page.click(`[data-view=${view}]`); await look(page, view, true); }
  state.broadcast = {active: false}; state.offers = []; state.clips = [];
  await page.waitForTimeout(2300);
  for (const view of ["receive", "clipboard", "live"]) { await page.click(`[data-view=${view}]`); await look(page, view + "-empty"); }
  await page.close();
  state.broadcast = {active: true, id: "abcdefgh12", title: "Movie night", files: 3}; state.offers = [offer("1", "p8", "pending"), offer("2", "host", "complete"), offer("3", "p8", "declined"), offer("4", "me", "pending"), offer("5", "p8", "transferring"), offer("6", "p8", "complete", {gone: true})];
  state.clips = [clip("a", "host", "Rahim", "only to you"), clip("b", "p8", "https://example.com/a", "to you and 2 more"), clip("c", "me", "Rahim", "to Pixel 8")];

  page = await open("/b/abcdefgh12");
  await look(page, "watch");
  await page.click("#sort"); await look(page, "watch-sort"); await page.keyboard.press("Escape");
  await page.locator("#files .tile:not(.folder)").first().click(); await look(page, "watch-playing");
  await page.locator("#settings").click({force: true}); await look(page, "watch-settings"); await page.keyboard.press("Escape");
  await page.evaluate(() => document.getElementById("captions").click()); await look(page, "watch-tracks"); await page.keyboard.press("Escape");
  await page.evaluate(() => document.getElementById("keys").showModal()); await look(page, "watch-keys");
  await page.close();
  for (const [name, answer] of [["over", [410, "This broadcast has ended."]], ["removed", [403, "The host removed you from this broadcast."]], ["full", [409, "This broadcast is full. Try again later."]], ["unpaired", [401, "Pair this device to continue."]]]) {
    ended = answer; page = await open("/b/abcdefgh12"); await look(page, "watch-" + name); await page.close(); ended = null;
  }
}
await browser.close(); server.close();
console.log(wrong.length ? wrong.join("\n") : "Everything in Bangla, nothing cut. Pictures: " + out);
process.exit(wrong.length ? 1 : 0);
