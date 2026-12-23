// 2.1.0 (376; the owner: "Everytime I exit from broadcast, I need to press the try again button twice"): checks what the web
// broadcast page (watch.html) says as you leave and come back, in real Chromium against a made-up hub: "You left" even
// with an answer still on its way, one tap brings you back, no polling goes on after leaving, a place lost in another tab
// is taken back, and someone removed or unpaired is told which. The hub's own side is in Final376LeaveTest.
//
//   node tools/hub/leave-check.mjs [folder of the pages]
import {createRequire} from "node:module";
import http from "node:http";
import fs from "node:fs";
import path from "node:path";
import {fileURLToPath} from "node:url";

const {chromium} = createRequire(import.meta.url)("playwright");
const here = path.dirname(fileURLToPath(import.meta.url));
const assets = path.resolve(process.argv[2] || path.resolve(here, "../../app/src/main/assets/hub"));
const types = {".html": "text/html", ".css": "text/css", ".js": "text/javascript", ".png": "image/png", ".woff2": "font/woff2", ".woff": "font/woff"};
// The hub as it stands: who has a place, whether the browser is paired or was removed, how slow /state is, what was asked.
let seat = false, paired = true, removed = false, slow = 0, asked = {state: 0, join: 0};
const server = http.createServer((req, res) => {
  const at = new URL(req.url, "http://x").pathname;
  const json = (code, data) => { res.writeHead(code, {"content-type": "application/json"}); res.end(JSON.stringify(data)); };
  const room = {title: "Broadcast", viewer: "Laptop", items: [{id: "v1", name: "01 Harbour.mp4", folder: "", audio: false, size: 48e6, modified: 1, durationMs: 500, subtitles: false}]};
  if (at.endsWith("/join")) {
    asked.join++;
    if (!paired) return json(401, {error: "Pair this device to continue."});
    if (removed) return json(403, {error: "The host removed you from this broadcast."});
    seat = true; return json(200, room);
  }
  // Whether there's a place is looked up as it answers.
  if (at.endsWith("/state")) { asked.state++; setTimeout(() => seat ? json(200, room) : json(401, {error: "Open the broadcast again from the hub."}), slow); return; }
  if (at.endsWith("/leave")) { seat = false; return json(200, {ok: true}); }
  if (at.startsWith("/api/")) return json(404, {});
  const file = at.startsWith("/b/") ? path.join(assets, "watch.html") : path.join(assets, path.basename(at));
  if (!fs.existsSync(file) || !fs.statSync(file).isFile()) { res.writeHead(404); return res.end(); }
  res.writeHead(200, {"content-type": types[path.extname(file)] || "application/octet-stream"});
  fs.createReadStream(file).pipe(res);
});
await new Promise((r) => server.listen(0, "127.0.0.1", r));
const browser = await chromium.launch();
let failed = 0;
const check = (name, ok, seen = "") => { if (!ok) failed++; console.log((ok ? "ok    " : "FAIL  ") + name + (ok ? "" : " · " + seen)); };

/** A fresh page in the broadcast, on a clock the check moves. */
async function open(run) {
  seat = false; paired = true; removed = false; slow = 0;
  const page = await browser.newPage({viewport: {width: 411, height: 891}});
  await page.clock.install();
  await page.goto(`http://127.0.0.1:${server.address().port}/b/abcdefgh1234`);
  await page.waitForSelector("#room:not([hidden])");
  asked = {state: 0, join: 0};
  const says = () => page.evaluate(() => !document.getElementById("room").hidden ? "the room" : document.getElementById("ended").hidden ? "connecting" : document.getElementById("ended-title").textContent);
  const settle = () => new Promise((r) => setTimeout(r, 250));
  await run(page, says, settle);
  await page.close();
}

await open(async (page, says, settle) => {
  slow = 200;
  await page.clock.runFor(5000);              // the page asks how things are…
  await page.click("#leave");                 // …and you leave before the answer
  await settle(); await settle();
  check("leaving with an answer on its way says You left", await says() === "You left", await says());
  slow = 0; const before = asked.state;
  await page.clock.runFor(30000); await settle();
  check("nothing is asked after leaving", asked.state === before, asked.state - before + " more");
  check("and it still says You left", await says() === "You left", await says());
  if (await page.isVisible("#retry")) await page.click("#retry");
  await settle();
  check("one tap on Join again brings you back", await says() === "the room", await says());
  asked.state = 0; await page.clock.runFor(5000); await settle();
  check("one question at a time after coming back", asked.state === 1, asked.state);
});
await open(async (page, says, settle) => {
  seat = false; await page.clock.runFor(5000); await settle();
  check("left in another tab: the place is taken back", await says() === "the room" && asked.join === 1, await says());
  asked.state = 0; await page.clock.runFor(5000); await settle();
  check("and it carries on", asked.state === 1 && await says() === "the room", asked.state + ", " + await says());
});
await open(async (page, says, settle) => {
  seat = false; removed = true; await page.clock.runFor(5000); await settle();
  check("removed by the host: it says so", await says() === "You were removed", await says());
});
await open(async (page, says, settle) => {
  seat = false; paired = false; await page.clock.runFor(5000); await settle();
  check("not paired any more: Pair this browser first", await says() === "Pair this browser first", await says());
});
await browser.close(); server.close();
console.log(failed ? `${failed} failed` : "all ok");
process.exit(failed ? 1 : 0);
