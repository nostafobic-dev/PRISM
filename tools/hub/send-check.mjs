// beta83: checks the hub page's browser → phone sending in real Chromium, with the real transfer.js, ui.js and digest.js
// and a stand-in hub in the page that checks the SHA-256 with WebCrypto. It shows that the offer goes out at once (no
// integrity pass first), the bytes go up in 8 MiB pieces while the file is hashed beside them, the sender's row shows
// sent / speed / time left as it goes, and the final digest matches what arrived.
//
//   node tools/hub/send-check.mjs [out-dir]        (needs Playwright's Chromium; the cloud container has it)
import {createRequire} from "node:module";
import http from "node:http";
import fs from "node:fs";
import path from "node:path";
import crypto from "node:crypto";
import {fileURLToPath} from "node:url";

// Playwright is installed globally in the cloud container; require() finds it where import doesn't.
const {chromium} = createRequire(import.meta.url)("playwright");
const here = path.dirname(fileURLToPath(import.meta.url));
const assets = path.resolve(here, "../../app/src/main/assets/hub");
const out = path.resolve(process.argv[2] || "build/send-check");
fs.mkdirSync(out, {recursive: true});

const page = `<!doctype html><meta charset=utf-8><link rel=stylesheet href=/hub.css>
<body><main style="padding:1rem;max-width:640px">
<form id=offer-form><select id=recipient></select><input type=file id=send-file><button type=submit>Send</button></form>
<p id=offer-progress class=form-message hidden></p><div id=sending class="rows sending"></div>
<div id=incoming class=rows></div><span id=receive-badge hidden></span><p id=toast hidden></p></main>
<script type=module>
import {createTransfers} from "/transfer.js";
const MB = 1024 * 1024;
const log = window.checkLog = {offerAt: 0, submitAt: 0, pieces: [], texts: [], finish: null, digestOk: null};
const hub = {self: {id: "laptop"}, devices: [{id: "host", name: "QEFTO phone"}], offers: []};
const stored = [];
const api = {
  state: () => hub,
  view: () => "send",
  async refresh() { transfers.render(hub); },
  async action(name, data) {
    if (name === "offer") {
      log.offerAt = performance.now(); log.offerHash = data.sha256;
      hub.offers.unshift({id: "o1", name: data.name, size: data.size, from: "laptop", to: "host", toName: "QEFTO phone", status: "pending", offset: 0, sha256: data.sha256});
      // The phone's user accepts after a moment.
      setTimeout(() => { hub.offers[0].status = "accepted"; transfers.render(hub); }, 300);
      return {id: "o1"};
    }
    if (name === "finish") {
      const offer = hub.offers[0];
      const whole = new Uint8Array(offer.size); let at = 0;
      for (const piece of stored) { whole.set(piece, at); at += piece.length; }
      const actual = Array.from(new Uint8Array(await crypto.subtle.digest("SHA-256", whole)), b => b.toString(16).padStart(2, "0")).join("");
      log.finish = data.sha256; log.digestOk = actual === data.sha256; log.finishAt = performance.now();
      offer.status = log.digestOk ? "complete" : "failed";
      return {ok: true};
    }
    return {ok: true};
  },
  async request(url, init) {
    const offset = Number(new URL(url, location.href).searchParams.get("offset"));
    const offer = hub.offers[0];
    if (offset !== offer.offset) throw Error("out of order");
    const bytes = new Uint8Array(await init.body.arrayBuffer());
    stored.push(bytes); log.pieces.push(bytes.length);
    // A phone over Wi-Fi: about 40 MB/s.
    await new Promise(r => setTimeout(r, bytes.length / (40 * MB) * 1000));
    offer.offset += bytes.length; offer.status = "transferring";
    const text = document.querySelector(".transfer-progress")?.textContent;
    if (text) log.texts.push(text);
    return {offset: offer.offset};
  },
};
const transfers = createTransfers(api);
transfers.render(hub);
document.getElementById("offer-form").addEventListener("submit", () => { log.submitAt = performance.now(); }, true);
window.ready = true;
</script>`;

const types = {".js": "text/javascript", ".css": "text/css", ".html": "text/html", ".woff2": "font/woff2"};
const server = http.createServer((req, res) => {
  const name = req.url.split("?")[0];
  if (name === "/") { res.writeHead(200, {"Content-Type": "text/html"}); return res.end(page); }
  const file = path.join(assets, path.basename(name));
  if (!fs.existsSync(file)) { res.writeHead(404); return res.end(); }
  res.writeHead(200, {"Content-Type": types[path.extname(file)] || "application/octet-stream"});
  fs.createReadStream(file).pipe(res);
}).listen(0, "127.0.0.1");
await new Promise(r => server.once("listening", r));
const base = `http://127.0.0.1:${server.address().port}/`;

const size = 96 * 1024 * 1024 + 12345;
const data = crypto.randomBytes(size);
const expected = crypto.createHash("sha256").update(data).digest("hex");
const browser = await chromium.launch();
let failed = false;
try {
  const tab = await browser.newPage({viewport: {width: 640, height: 520}});
  tab.on("pageerror", e => { console.log("page error:", e.message); failed = true; });
  await tab.goto(base);
  await tab.waitForFunction(() => window.ready);
  const file = path.join(out, "film.mkv");
  fs.writeFileSync(file, data);
  await tab.setInputFiles("#send-file", file);
  await tab.selectOption("#recipient", "host");
  await tab.click("button[type=submit]");
  try { await tab.waitForFunction(() => window.checkLog.pieces.length >= 4, null, {timeout: 60000}); }
  catch (error) {
    console.log("stuck:", JSON.stringify(await tab.evaluate(() => ({log: window.checkLog, toast: document.getElementById("toast").textContent,
      note: document.getElementById("offer-progress").textContent, rows: document.getElementById("sending").textContent}))));
    throw error;
  }
  await tab.screenshot({path: path.join(out, "sending.png")});
  await tab.waitForFunction(() => window.checkLog.digestOk !== null, null, {timeout: 120000});
  const log = await tab.evaluate(() => window.checkLog);
  const checks = [
    ["offer sent at once (no integrity pass first)", log.offerAt - log.submitAt < 500, Math.round(log.offerAt - log.submitAt) + " ms"],
    ["offer carries no digest", log.offerHash === "", JSON.stringify(log.offerHash)],
    ["8 MiB pieces", log.pieces.slice(0, -1).every(n => n === 8 * 1024 * 1024), log.pieces.length + " pieces"],
    ["sender sees sent, speed and time left", log.texts.some(t => / of .*\/s .* left/.test(t)), log.texts[Math.min(3, log.texts.length - 1)]],
    ["digest matches what arrived", log.digestOk === true && log.finish === expected, log.finish?.slice(0, 16) + "…"],
  ];
  for (const [name, ok, detail] of checks) { console.log((ok ? "ok   " : "FAIL ") + name + " · " + detail); if (!ok) failed = true; }
  console.log("whole send: " + Math.round(log.finishAt - log.submitAt) + " ms for " + (size / 1048576).toFixed(0) + " MiB");
} finally {
  await browser.close(); server.close();
  fs.rmSync(path.join(out, "film.mkv"), {force: true});
}
process.exit(failed ? 1 : 0);
