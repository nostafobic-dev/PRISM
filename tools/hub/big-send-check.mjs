// rc17 (owner: an 8 GB file from a browser said "There is insufficient storage for this file."): checks the hub page's
// browser → phone sending past 8 GiB in real Chromium, with the real transfer.js, ui.js and digest.js and a sparse
// 9 GiB file (zeros, with marks written past 4 GiB, past 8 GiB and in the last piece, so its SHA-256 isn't that of
// plain zeros). A stand-in hub in the page keeps no bytes: it checks every piece comes at the offset it expects
// (offsets past 2^31, 2^32 and 2^33 written out whole in the URL), reads the marks back from the pieces holding them,
// and compares the page's final SHA-256 with the one Node works out from the file.
//
//   node tools/hub/big-send-check.mjs [out-dir]     (needs Playwright's Chromium; about a minute; the file takes no real space)
import {createRequire} from "node:module";
import http from "node:http";
import fs from "node:fs";
import path from "node:path";
import crypto from "node:crypto";
import {fileURLToPath} from "node:url";

const {chromium} = createRequire(import.meta.url)("playwright");
const here = path.dirname(fileURLToPath(import.meta.url));
const assets = path.resolve(here, "../../app/src/main/assets/hub");
const out = path.resolve(process.argv[2] || "build/big-send-check");
fs.mkdirSync(out, {recursive: true});

const GiB = 1024 ** 3;
const size = 9 * GiB + 12345;
// Where the marks go, and what they say.
const marks = [[4 * GiB + 7, "past-4-GiB"], [8 * GiB + 3 * 1024 * 1024 + 5, "past-8-GiB"], [size - 9, "the-end"]];

const page = `<!doctype html><meta charset=utf-8><link rel=stylesheet href=/hub.css>
<body><main style="padding:1rem;max-width:640px">
<form id=offer-form><select id=recipient></select><input type=file id=send-file multiple hidden><button id=send-drop type=button></button><button id=send-go type=submit>Send</button></form>
<p id=offer-progress class=form-message hidden></p><div id=sending class=rows></div>
<div id=incoming class=rows></div><div id=nothing-received></div><span id=receive-badge hidden></span><p id=toast hidden></p></main>
<script type=module>
import {createTransfers} from "/transfer.js";
const marks = ${JSON.stringify(marks)};
const log = window.checkLog = {offerSize: 0, pieces: 0, wrongOffset: null, offsets: [], marks: {}, finish: null, texts: []};
const hub = {self: {id: "laptop"}, devices: [{id: "host", name: "QEFTO phone"}], offers: []};
const api = {
  state: () => hub,
  view: () => "send",
  async refresh() { transfers.render(hub); },
  async action(name, data) {
    if (name === "offers") {
      const file = data.files[0];
      log.offerSize = file.size;
      hub.offers.unshift({id: "o1", send: {...data.send, at: 0}, name: file.name, size: file.size, from: "laptop", to: "host", toName: "QEFTO phone", status: "pending", offset: 0, sha256: ""});
      setTimeout(() => { hub.offers[0].status = "accepted"; transfers.render(hub); }, 200);
      return {offers: [{id: "o1"}]};
    }
    if (name === "finish") { log.finish = data.sha256; hub.offers[0].status = "complete"; return {ok: true}; }
    return {ok: true};
  },
  async request(url, init) {
    const text = new URL(url, location.href).searchParams.get("offset");
    const offset = Number(text);
    const offer = hub.offers[0];
    if (offset !== offer.offset || String(offer.offset) !== text) { log.wrongOffset = text + " (expected " + offer.offset + ")"; throw Error("out of order"); }
    const length = init.body.size;
    for (const [at, word] of marks) {
      if (at >= offset && at < offset + length) {
        const bytes = new Uint8Array(await init.body.slice(at - offset, at - offset + word.length).arrayBuffer());
        log.marks[word] = new TextDecoder().decode(bytes);
      }
    }
    if ([2 ** 31, 2 ** 32, 2 ** 33].some(edge => offset <= edge && edge < offset + length) || offset + length === offer.size) log.offsets.push(text);
    log.pieces++;
    offer.offset += length; offer.status = "transferring";
    if (log.pieces % 200 === 0) log.texts.push(document.querySelector(".send-line")?.textContent || "");
    return {offset: offer.offset};
  },
};
const transfers = createTransfers(api);
transfers.render(hub);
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

// A sparse file: only the marks take space on disk.
const file = path.join(out, "ColorOS-update.zip");
const handle = fs.openSync(file, "w");
fs.ftruncateSync(handle, size);
for (const [at, word] of marks) fs.writeSync(handle, Buffer.from(word), 0, word.length, at);
fs.closeSync(handle);
const hash = crypto.createHash("sha256");
for await (const piece of fs.createReadStream(file, {highWaterMark: 8 * 1024 * 1024})) hash.update(piece);
const expected = hash.digest("hex");

const browser = await chromium.launch();
let failed = false;
const started = Date.now();
try {
  const tab = await browser.newPage({viewport: {width: 640, height: 520}});
  tab.on("pageerror", e => { console.log("page error:", e.message); failed = true; });
  await tab.goto(base);
  await tab.waitForFunction(() => window.ready);
  await tab.setInputFiles("#send-file", file);
  await tab.selectOption("#recipient", "host");
  await tab.click("button[type=submit]");
  await tab.waitForFunction(() => window.checkLog.pieces > 100, null, {timeout: 60000});
  await tab.screenshot({path: path.join(out, "sending.png")});
  try { await tab.waitForFunction(() => window.checkLog.finish || window.checkLog.wrongOffset, null, {timeout: 600000, polling: 1000}); }
  catch (error) { console.log("stuck:", JSON.stringify(await tab.evaluate(() => window.checkLog))); throw error; }
  const log = await tab.evaluate(() => window.checkLog);
  const pieces = Math.ceil(size / (8 * 1024 * 1024));
  const checks = [
    ["offer says the whole size", log.offerSize === size, String(log.offerSize)],
    ["every piece at the offset the hub expects", log.wrongOffset === null && log.pieces === pieces, log.wrongOffset ?? log.pieces + " pieces"],
    ["offsets past 2^31, 2^32 and 2^33 written out whole", ["2147483648", "4294967296", "8589934592"].every(n => log.offsets.includes(n)), log.offsets.join(", ")],
    ["the marks arrive where they were written", marks.every(([, word]) => log.marks[word] === word), JSON.stringify(log.marks)],
    ["progress reads in GiB", log.texts.some(t => /GiB of 9 GiB/.test(t)), log.texts[log.texts.length - 1]],
    ["the page's SHA-256 is the file's", log.finish === expected, (log.finish || "none").slice(0, 16) + "… vs " + expected.slice(0, 16) + "…"],
  ];
  for (const [name, ok, detail] of checks) { console.log((ok ? "ok   " : "FAIL ") + name + " · " + detail); if (!ok) failed = true; }
  console.log("whole send: " + Math.round((Date.now() - started) / 1000) + " s for 9 GiB");
} finally {
  await browser.close(); server.close();
  fs.rmSync(file, {force: true});
}
process.exit(failed ? 1 : 0);
