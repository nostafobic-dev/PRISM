// Checks the hub page's sending and receiving in real Chromium: the real page and scripts against a stand-in hub (N-407).
// From a browser: several files chosen or dropped are one send and one card; they go up in 8 MiB pieces, hashed beside their
// upload (beta83), and arrive whole; a hub that's silent for a while only makes it wait; one that didn't go goes again with
// Retry, alone; the one going now can be stopped alone; after a reload the same files go on from where the hub has them. To a browser: a send is accepted in part,
// and Save all saves its files.
//
//   node tools/hub/send-check.mjs [out-dir]        (needs Playwright's Chromium; the cloud container has it; about 20 s)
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
const MB = 1024 * 1024, wait = ms => new Promise(r => setTimeout(r, ms));

// ---- A hub ----
const offers = [], log = {asked: [], pieces: [], silent: false, spoil: new Set(), said: []};
let next = 0;
const offer = (from, to, send, file) => { const o = {id: "o" + ++next, name: file.name, mime: file.mime, size: file.size, from, to, fromName: from === "host" ? "Pixel" : "Laptop", toName: to === "host" ? "Pixel" : "Laptop",
  status: "pending", offset: 0, sha256: "", ttlMs: 300000, fetched: 0, delivered: false, saveError: "", gone: false, ended: "", send: {...send, at: file.at}, parts: [], bytes: file.bytes}; offers.unshift(o); return o; };
const json = (res, body, code = 200) => { res.writeHead(code, {"Content-Type": "application/json"}); res.end(JSON.stringify(body)); };
const body = req => new Promise(done => { const all = []; req.on("data", d => all.push(d)); req.on("end", () => done(Buffer.concat(all))); });
const types = {".js": "text/javascript", ".css": "text/css", ".html": "text/html", ".woff2": "font/woff2", ".png": "image/png", ".woff": "font/woff"};
const server = http.createServer(async (req, res) => {
  const url = new URL(req.url, "http://hub"), name = url.pathname;
  if (log.silent && name.startsWith("/api/")) return req.socket.destroy();
  if (name === "/api/state") return json(res, {self: {id: "lap", name: "Laptop", host: false}, devices: [{id: "host", name: "Pixel", host: true, app: true}, {id: "lap", name: "Laptop"}],
    offers: offers.map(({parts, bytes, ...o}) => o), clips: [], casts: [], sends: true});
  if (name === "/api/action") {
    const data = JSON.parse(await body(req)), ids = data.ids || [data.id];
    if (data.op === "offers") {
      log.asked.push(data);
      const made = data.files.map(file => offer("lap", data.to, data.send, file));
      // Its owner says yes a moment later, to all but what's called "private".
      setTimeout(() => made.forEach(o => { if (o.status !== "pending") return; if (o.name.startsWith("private")) { o.status = "declined"; o.ended = "to"; } else o.status = "accepted"; }), 300);
      return json(res, {ttlMs: 300000, offers: made.map(o => ({id: o.id}))});
    }
    for (const o of offers.filter(one => ids.includes(one.id))) {
      if (data.op === "accept") { o.status = "complete"; o.offset = o.size; }
      if (data.op === "decline") { o.ended = o.to === "lap" ? "to" : data.out ? "out" : "from"; o.status = "declined"; }
      if (data.op === "finish") {
        o.whole = crypto.createHash("sha256").update(Buffer.concat(o.parts)).digest("hex") === data.sha256;
        if (log.spoil.delete(o.name)) { o.status = "failed"; return json(res, {error: "Integrity check failed. Create a new offer."}, 409); }
        o.status = "complete"; o.delivered = true;
      }
    }
    return json(res, {ok: true});
  }
  if (name.startsWith("/api/chunk/")) {
    const o = offers.find(one => name.endsWith("/" + one.id)), bytes = await body(req);
    if (Number(url.searchParams.get("offset")) !== o.offset) return json(res, {error: "Resume from the saved position."}, 409);
    o.parts.push(bytes); o.offset += bytes.length; o.status = "transferring"; log.pieces.push(bytes.length);
    // A phone over Wi-Fi: about 60 MB/s.
    await wait(bytes.length / (60 * MB) * 1000);
    return json(res, {offset: o.offset});
  }
  if (name.startsWith("/api/received/")) {
    const o = offers.find(one => name.endsWith("/" + one.id)); o.fetched = o.size;
    res.writeHead(200, {"Content-Type": "application/octet-stream", "Content-Disposition": `attachment; filename="${o.name}"`}); return res.end(o.bytes);
  }
  if (name.startsWith("/api/")) return json(res, {});
  if (name === "/words.js") { res.writeHead(200, {"Content-Type": "text/javascript"}); return res.end('export const words={lang:"en",lines:{},kept:[]};'); }
  const file = path.join(assets, name === "/" ? "index.html" : path.basename(name));
  if (!fs.existsSync(file)) { res.writeHead(404); return res.end(); }
  res.writeHead(200, {"Content-Type": types[path.extname(file)] || "application/octet-stream"}); fs.createReadStream(file).pipe(res);
}).listen(0, "127.0.0.1");
await new Promise(r => server.once("listening", r));

// ---- The checks ----
let failed = false;
const check = (name, ok, detail = "") => { console.log((ok ? "ok   " : "FAIL ") + name + (detail === "" ? "" : " · " + detail)); if (!ok) failed = true; };
const files = [["IMG_1.jpg", 3], ["film.mp4", 40], ["IMG_2.jpg", 2], ["private.jpg", 1], ["IMG_3.jpg", 4]].map(([name, mb]) => {
  const at = path.join(out, name); fs.writeFileSync(at, crypto.randomBytes(mb * MB + 77)); return at;
});
const browser = await chromium.launch();
try {
  const context = await browser.newContext({viewport: {width: 900, height: 900}, acceptDownloads: true}), tab = await context.newPage();
  tab.on("pageerror", e => check("no error in the page", false, e.message));
  const card = () => tab.evaluate(() => [...document.querySelectorAll("#sending .send, #incoming .send")].filter(el => el.offsetParent).map(el => el.innerText.replace(/\n+/g, " | ")));
  const sees = (text, ms = 20000) => tab.waitForFunction(text => [...document.querySelectorAll(".send")].some(el => el.offsetParent && el.innerText.includes(text)), text, {timeout: ms, polling: 50}).then(() => true, () => false);
  await tab.goto(`http://127.0.0.1:${server.address().port}/`);
  await tab.waitForSelector("#recipient option[value=host]", {state: "attached"});
  check("Send is off until files are chosen", await tab.isDisabled("#send-go"));
  const [picker] = await Promise.all([tab.waitForEvent("filechooser"), tab.click("#send-drop")]);
  check("the picker takes several files", picker.isMultiple()); await picker.setFiles(files);
  check("it says how many", (await tab.textContent("#send-drop")).startsWith("5 files chosen, 50 MiB"), await tab.textContent("#send-drop"));
  await tab.selectOption("#recipient", "host"); await tab.click("#send-go");
  check("one card, waiting for a yes", await sees("Waiting for Pixel to accept"), (await card())[0]);
  check("one question to the hub for all of them, no digest yet", log.asked.length === 1 && log.asked[0].files.length === 5 && log.asked[0].files.every(file => file.sha256 === ""));
  await tab.waitForFunction(() => document.querySelectorAll("#sending .pieces i").length === 4, null, {timeout: 8000}).catch(() => {});
  check("a piece for each file that was accepted", await tab.locator("#sending .pieces i").count() === 4, await tab.locator("#sending .pieces i").count());
  // The hub's phone is out of reach for a while in the middle of the film.
  while (!offers.some(o => o.name === "film.mp4" && o.offset > 8 * MB)) await wait(20);
  log.silent = true;
  check("a silent hub is said, not a failure", await sees("The hub isn't answering"), (await card())[0]);
  await tab.screenshot({path: path.join(out, "silent.png")}); log.silent = false;
  check("it goes on by itself and all of it is sent", await sees("Finished", 1) || await tab.waitForSelector("#sending .send.quiet", {timeout: 30000}).then(() => true, () => false), (await card())[0]);
  const sent = offers.filter(o => o.from === "lap" && o.status === "complete");
  check("every file arrived whole", sent.length === 4 && sent.every(o => o.whole && o.parts.reduce((n, p) => n + p.length, 0) === o.size));
  check("8 MiB pieces", Math.max(...log.pieces) === 8 * MB);

  // One doesn't check out: Retry sends it again, alone, on the same card.
  log.spoil.add("IMG_2.jpg");
  await tab.setInputFiles("#send-file", files.slice(0, 3)); await tab.click("#send-go");
  check("what didn't go is said, with why", await sees("1 file didn't go. The file didn't check out"), (await card())[0]);
  await tab.click("#sending .send-open"); await tab.screenshot({path: path.join(out, "failed.png")});
  await tab.getByRole("button", {name: "Retry"}).click(); await tab.waitForFunction(() => document.querySelectorAll("#sending .send.quiet").length === 2, null, {timeout: 20000}).catch(() => {});
  const again = log.asked[log.asked.length - 1];
  check("Retry sends only that one, as the same send", again.files.length === 1 && again.files[0].name === "IMG_2.jpg" && again.files[0].at === 2 && again.send.id === log.asked[1].send.id && await tab.locator("#sending .send.quiet").count() === 2);
  await tab.getByRole("button", {name: "Clear"}).click();
  check("Clear takes the finished ones off", await tab.locator("#sending .send").count() === 0);

  // The page is opened again in the middle.
  await tab.setInputFiles("#send-file", files.slice(1, 3)); await tab.click("#send-go");
  while (!offers[1]?.offset || offers.length < 9 || !offers.slice(0, 2).some(o => o.offset > 8 * MB)) await wait(20);
  await tab.reload();
  check("a reloaded page asks for the same files", await sees("Choose the same files to go on"));
  const before = offers.slice(0, 2).reduce((n, o) => n + o.offset, 0);
  const [same] = await Promise.all([tab.waitForEvent("filechooser"), tab.getByRole("button", {name: "Choose files", exact: true}).click()]); await same.setFiles(files.slice(1, 3));
  while (offers.slice(0, 2).some(o => o.status !== "complete" && o.status !== "failed")) await wait(50);
  check("and they go on from where the hub has them", before > 0 && offers.slice(0, 2).every(o => o.whole));

  // 2.2.1: the file going now is stopped by itself, from the opened card, and the rest goes on.
  await tab.waitForSelector("#sending .send.quiet", {timeout: 8000}).catch(() => {});
  const earlier = offers.length;
  await tab.selectOption("#recipient", "host"); await tab.setInputFiles("#send-file", [files[1], files[4], files[2]]); await tab.click("#send-go");
  while (offers.length < earlier + 3 || !offers.slice(0, 3).some(o => o.name === "film.mp4" && o.offset > 0)) await wait(20);
  await tab.click("#sending .send:not(.quiet) .send-open"); await tab.screenshot({path: path.join(out, "stop-one.png")});
  await tab.getByRole("button", {name: "Stop film.mp4"}).click();
  const three = offers.slice(0, 3), film = three.find(o => o.name === "film.mp4");
  while (three.some(o => o !== film && o.status !== "complete" && o.status !== "failed")) await wait(50);
  check("Stop on the file going now takes only that one out", film.status === "declined" && film.ended === "out" && !film.whole && three.every(o => o === film || o.whole), three.map(o => o.name + " " + o.status).join(", "));
  check("and its card counts the two that went", await sees("2 photos", 8000) && await tab.waitForFunction(() => !document.querySelector("#sending .send:not(.quiet)"), null, {timeout: 8000}).then(() => true, () => false), (await card())[0]);

  // Dropped on the form.
  const dropped = await tab.evaluateHandle(() => { const d = new DataTransfer(); for (const n of ["a.txt", "b.txt"]) d.items.add(new File([n], n, {type: "text/plain"})); return d; });
  await tab.dispatchEvent("#offer-form", "drop", {dataTransfer: dropped});
  await tab.waitForFunction(() => document.getElementById("send-drop").textContent.startsWith("2 files chosen"), null, {timeout: 3000}).catch(() => {});
  check("files can be dropped", (await tab.textContent("#send-drop")).startsWith("2 files chosen"), await tab.textContent("#send-drop"));

  // Something for this browser: accepted in part, then saved.
  const came = [0, 1, 2].map(at => offer("host", "lap", {id: "s", files: 3, bytes: 300, title: ""}, {name: `Holiday ${at}.jpg`, mime: "image/jpeg", size: 100, at, bytes: Buffer.alloc(100, at)}));
  check("Receive says that something waits", await tab.waitForSelector("#receive-badge.waits:not([hidden])", {timeout: 5000}).then(() => true, () => false));
  await tab.click("[data-view=receive]"); await sees("Pixel wants to send you this"); await tab.click("#incoming .send-open");
  await tab.getByLabel("Holiday 1.jpg").uncheck(); check("it says how many are picked", await sees("2 of 3 picked"));
  await tab.getByRole("button", {name: "Accept 2"}).click();
  check("yes to two, no to the third", await sees("All here. Save them on this device") && came.map(o => o.status).join() === "complete,declined,complete", came.map(o => o.status).join());
  const saved = []; tab.on("download", d => saved.push(d.suggestedFilename()));
  await tab.getByRole("button", {name: "Save all"}).click();
  check("saved, and the card is over", await tab.waitForSelector("#incoming .send.quiet", {timeout: 8000}).then(() => true, () => false) && saved.sort().join() === "Holiday 0.jpg,Holiday 2.jpg", saved.join());
  check("the mark on Receive is gone", await tab.isHidden("#receive-badge"));
} catch (error) { check("the check ran through", false, error.message.split("\n")[0]); } finally {
  await browser.close(); server.close(); server.closeAllConnections();
  for (const file of files) fs.rmSync(file, {force: true});
}
process.exit(failed ? 1 : 0);
