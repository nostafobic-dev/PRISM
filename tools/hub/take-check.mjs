// 2.1.1 (N-399, N-400; the owner: "I need to restart the whole broadcast just to remove a video file" and "it doesn't
// check if a device got disconnected"): checks, in real Chromium against a made-up hub, what the web broadcast page does
// when the host takes a file out (the one playing closes and says why, another one leaves the list and what's next), that a
// file cut off by it isn't blamed on the browser, and that both web pages tell the hub when their tab is hidden or closed.
// The hub's own side is in Hub211Test.
//
//   node tools/hub/take-check.mjs [folder of the pages]
import {createRequire} from "node:module";
import http from "node:http";
import fs from "node:fs";
import path from "node:path";
import {fileURLToPath} from "node:url";

const {chromium} = createRequire(import.meta.url)("playwright");
const here = path.dirname(fileURLToPath(import.meta.url));
const assets = path.resolve(process.argv[2] || path.resolve(here, "../../app/src/main/assets/hub"));
const types = {".html": "text/html", ".css": "text/css", ".js": "text/javascript", ".png": "image/png", ".woff2": "font/woff2"};
/** A minute of silence, which every Chromium plays in a video element too. */
const wav = (() => {
  const rate = 8000, n = rate * 60, b = Buffer.alloc(44 + n, 128);
  b.write("RIFF", 0); b.writeUInt32LE(36 + n, 4); b.write("WAVEfmt ", 8); b.writeUInt32LE(16, 16); b.writeUInt16LE(1, 20); b.writeUInt16LE(1, 22);
  b.writeUInt32LE(rate, 24); b.writeUInt32LE(rate, 28); b.writeUInt16LE(1, 32); b.writeUInt16LE(8, 34); b.write("data", 36); b.writeUInt32LE(n, 40);
  return b;
})();
const item = (id, name) => ({id, name, folder: "", audio: false, size: 48e6, modified: 1, durationMs: 60000, subtitles: false});
const all = [item("v1", "Harbour.mp4"), item("v2", "Ridge.mp4"), item("v3", "Valley.mp4")];
let items = all, asked = [], told = [];
const server = http.createServer((req, res) => {
  const url = new URL(req.url, "http://x"), at = url.pathname;
  const json = (code, data) => { res.writeHead(code, {"content-type": "application/json"}); res.end(JSON.stringify(data)); };
  if (at === "/api/action") { let body = ""; req.on("data", (d) => body += d).on("end", () => { told.push({...JSON.parse(body), key: req.headers["x-qefto"]}); json(200, {ok: true}); }); return; }
  if (at.endsWith("/state")) asked.push(url.searchParams.get("hidden") || "");
  if (at === "/api/state") return json(200, {self: {id: "me", name: "Laptop"}, devices: [], offers: [], clips: [], broadcast: {active: false}});
  if (at.endsWith("/join") || at.endsWith("/state")) return json(200, {title: "Movie night", viewer: "Laptop", items});
  if (at.includes("/tracks/")) return json(200, {audio: [], subtitles: []});
  if (at.includes("/file/")) {
    if (!items.some((i) => i.id === at.split("/").pop())) return json(404, {error: "This file is not in the broadcast."});
    const [from, to] = (req.headers.range?.match(/^bytes=(\d+)-(\d*)$/) || [0, 0, ""]).slice(1).map((v, i) => v === "" ? wav.length - 1 : Number(v) || (i ? wav.length - 1 : 0));
    const part = wav.subarray(from, to + 1);
    res.writeHead(req.headers.range ? 206 : 200, {"content-type": "audio/wav", "accept-ranges": "bytes", "content-length": part.length, ...(req.headers.range ? {"content-range": `bytes ${from}-${to}/${wav.length}`} : {})});
    return res.end(part);
  }
  if (at.startsWith("/api/")) return json(404, {});
  const file = at === "/" ? path.join(assets, "index.html") : at.startsWith("/b/") ? path.join(assets, "watch.html") : path.join(assets, path.basename(at));
  if (!fs.existsSync(file) || !fs.statSync(file).isFile()) { res.writeHead(404); return res.end(); }
  res.writeHead(200, {"content-type": types[path.extname(file)] || "application/octet-stream"});
  fs.createReadStream(file).pipe(res);
});
await new Promise((r) => server.listen(0, "127.0.0.1", r));
const origin = `http://127.0.0.1:${server.address().port}`;
const browser = await chromium.launch({args: ["--autoplay-policy=no-user-gesture-required"]});
let failed = 0;
const check = (name, ok, seen = "") => { if (!ok) failed++; console.log((ok ? "ok    " : "FAIL  ") + name + (ok ? "" : " · " + seen)); };
const settle = () => new Promise((r) => setTimeout(r, 300));
const shown = (page) => page.evaluate(() => ({theater: !document.getElementById("theater").hidden, error: document.getElementById("media-error").hidden ? "" : document.getElementById("media-error").textContent,
  toast: document.getElementById("toast").hidden ? "" : document.getElementById("toast").textContent, tiles: [...document.querySelectorAll("#files .tile .name")].map((n) => n.textContent),
  sub: document.getElementById("now-sub").textContent, count: document.getElementById("subtitle").textContent, playing: !document.getElementById("video").paused}));
async function open(run) {
  items = all; asked = []; told = [];
  const page = await browser.newPage({viewport: {width: 411, height: 891}});
  await page.clock.install();
  await page.goto(origin + "/b/abcdefgh1234"); await page.waitForSelector("#room:not([hidden])");
  await run(page); await page.close();
}
const play = async (page, name) => { await page.click(`#files .tile:has-text("${name}")`); await page.waitForFunction(() => !document.getElementById("video").paused && document.getElementById("video").readyState > 2); };

await open(async (page) => {
  await play(page, "Harbour"); items = all.slice(1);
  await page.clock.runFor(5000); await settle();
  const s = await shown(page);
  check("the file playing is taken out: its player closes", !s.theater && !s.playing, JSON.stringify(s));
  check("and the page says why", s.toast === "The host took Harbour.mp4 out of the broadcast.", s.toast);
  check("the others are still there", s.tiles.join() === "Ridge.mp4,Valley.mp4" && s.count === "2 files", s.tiles.join() + " · " + s.count);
  await play(page, "Ridge"); check("and they play", (await shown(page)).theater);
});
await open(async (page) => {
  await play(page, "Harbour"); items = [all[0], all[2]];
  await page.clock.runFor(5000); await settle();
  const s = await shown(page);
  check("another file is taken out: this one plays on", s.theater && s.playing && s.toast === "", JSON.stringify(s));
  check("and it isn't counted or listed any more", s.sub === "1 of 2" && s.tiles.join() === "Harbour.mp4,Valley.mp4", s.sub + " · " + s.tiles.join());
});
await open(async (page) => {
  // Taken out between two questions: the browser finds the file gone first.
  items = all.slice(1); await page.click('#files .tile:has-text("Harbour")'); await settle(); await settle();
  const s = await shown(page);
  check("a file cut off by it isn't blamed on the browser", s.error === "" && !s.theater && s.toast.startsWith("The host took"), JSON.stringify(s));
});
for (const [name, at, ready] of [["the hub's page", "/", "#app, main"], ["the broadcast's page", "/b/abcdefgh1234", "#room:not([hidden])"]]) {
  items = all; asked = []; told = [];
  const page = await browser.newPage();
  await page.addInitScript(() => { let hidden = false; Object.defineProperty(document, "hidden", {get: () => hidden}); window.hide = (on) => { hidden = on; document.dispatchEvent(new Event("visibilitychange")); }; });
  await page.goto(origin + at); await page.waitForSelector(ready); await settle();
  check(name + " in front says nothing about hiding", asked.every((h) => h === ""), asked.join());
  asked = []; await page.evaluate(() => hide(true)); await settle();
  check(name + " says so when its tab is hidden", asked.includes("1"), asked.join() || "nothing asked");
  asked = []; await page.evaluate(() => hide(false)); await settle();
  check(name + " asks again when it's back", asked.length > 0 && asked.every((h) => h === ""), asked.join() || "nothing asked");
  await page.goto("about:blank"); await settle();
  check(name + " says it's closing", told.length === 1 && told[0].op === "closing" && told[0].key === "1", JSON.stringify(told));
  await page.close();
}
await browser.close(); server.close();
console.log(failed ? failed + " failed" : "all ok");
process.exit(failed ? 1 : 0);
