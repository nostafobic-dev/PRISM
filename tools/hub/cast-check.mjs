// 2.1.1 (N-404): checks the browser's side of broadcasts on any device, in real Chromium against a made-up hub and a
// made-up phone that broadcasts on it, on another address: the list of who is live, Watch with a ticket (which leaves the
// address bar at once), the password with a wrong one first, a reload that doesn't ask again, the way back to the hub, and
// that the hub never sees the password. At a phone, a zoomed phone (328×600 at DPR 3.9) and a desktop size.
//
//   ./gradlew … :app:testDebugUnitTest --tests '*Rc18TextureTest*'   (once, to write the themes)
//   node tools/hub/cast-check.mjs [out-dir]
import {createRequire} from "node:module";
import http from "node:http";
import fs from "node:fs";
import path from "node:path";
import {fileURLToPath} from "node:url";

const {chromium} = createRequire(import.meta.url)("playwright");
const here = path.dirname(fileURLToPath(import.meta.url));
const assets = path.resolve(here, "../../app/src/main/assets/hub");
const themes = path.resolve(here, "../../app/build/hub-themes");
const fonts = path.resolve(here, "../../app/src/main/res/font");
const out = path.resolve(process.argv[2] || path.resolve(here, "../../app/build/cast-check"));
fs.mkdirSync(out, {recursive: true});
const types = {".html": "text/html", ".css": "text/css", ".js": "text/javascript", ".png": "image/png", ".woff2": "font/woff2", ".woff": "font/woff", ".webp": "image/webp", ".ttf": "font/ttf"};
let theme = "jade", failed = 0;
const ok = (good, what) => { console.log((good ? "ok   " : "FAIL ") + what); if (!good) failed++; };
const files = (at, page, res) => {
  const file = at === "/theme.css" ? path.join(themes, `theme-${theme}.css`) : at.startsWith("/texture/") ? path.join(themes, "texture-" + path.basename(at))
    : at.startsWith("/font/") ? path.join(fonts, path.basename(at)) : path.join(assets, page || path.basename(at));
  if (!fs.existsSync(file) || !fs.statSync(file).isFile()) { res.writeHead(404); return res.end(); }
  res.writeHead(200, {"content-type": types[path.extname(file)] || "application/octet-stream"}); fs.createReadStream(file).pipe(res);
};
const read = req => new Promise(done => { let text = ""; req.on("data", d => text += d); req.on("end", () => done(text)); });
const json = (res, code, data, headers = {}) => { res.writeHead(code, {"content-type": "application/json", ...headers}); res.end(JSON.stringify(data)); };
const jpeg = Buffer.from("/9j/4AAQSkZJRgABAQEASABIAAD/2wBDAAMCAgICAgMCAgIDAwMDBAYEBAQEBAgGBgUGCQgKCgkICQkKDA8MCgsOCwkJDRENDg8QEBEQCgwSExIQEw8QEBD/yQALCAABAAEBAREA/8wABgAQEAX/2gAIAQEAAD8A0s8g/9k=", "base64");

// ---------- the hub, and a phone that broadcasts ----------
let casts = [], heard = [], tries = 0, given = new Set(), asked = [];
const hub = http.createServer(async (req, res) => {
  const at = new URL(req.url, "http://x").pathname;
  if (at === "/api/state") return json(res, 200, {self: {id: "lap", name: "Laptop"}, devices: [], offers: [], clips: [], casts});
  if (at === "/api/action") { const body = await read(req); heard.push(body); const data = JSON.parse(body);
    if (data.op === "castTicket") { const ticket = "ticket-" + given.size; given.add(ticket); return json(res, 200, {address: phone.at, leaf: "", ticket}); } return json(res, 200, {ok: true}); }
  if (at.startsWith("/api/cast/")) { res.writeHead(200, {"content-type": "image/jpeg"}); return res.end(jpeg); }
  files(at, at === "/" ? "index.html" : "", res);
});
const phone = http.createServer(async (req, res) => {
  const at = new URL(req.url, "http://x").pathname, session = (req.headers.cookie || "").includes("qefto=guest");
  if (at === "/api/ticket") { const {ticket} = JSON.parse(await read(req)); if (!given.delete(ticket)) return json(res, 403, {error: "That way in is over. Open the broadcast again."});
    return json(res, 200, {ok: true}, {"set-cookie": "qefto=guest; Path=/; HttpOnly; SameSite=Strict"}); }
  if (at.endsWith("/join")) { const data = JSON.parse(await read(req)); asked.push(data);
    if (!session) return json(res, 401, {error: "Pair this device to continue."});
    if (data.password === "beach" || data.pass === "pass-1") return json(res, 200, {title: "Trip videos", viewer: "Laptop", items: [{id: "v1", name: "Harbour.mp4", folder: "", size: 5e6, durationMs: 60000}], pass: "pass-1"});
    if (!data.password) return json(res, 412, {error: "This broadcast asks for a password."});
    return ++tries >= 5 ? json(res, 429, {error: "Too many tries. Wait a minute, then try again."}) : json(res, 412, {error: `That's not the password. ${5 - tries} tries left.`}); }
  if (at.endsWith("/info")) return json(res, session ? 200 : 401, {title: "Trip videos", locked: true});
  if (at.endsWith("/state")) return json(res, 200, {title: "Trip videos", viewer: "Laptop", items: []});
  if (at.startsWith("/api/")) { res.writeHead(404); return res.end(); }
  files(at, at.startsWith("/b/") ? "watch.html" : "", res);
});
await Promise.all([[hub, "127.0.0.1"], [phone, "127.0.0.2"]].map(([s, host]) => new Promise(r => s.listen(0, host, r))));
hub.at = "127.0.0.1:" + hub.address().port; phone.at = "127.0.0.2:" + phone.address().port;
const all = () => [{id: "tripvideos1", by: "old", byName: "Old phone", title: "Trip videos", files: 9, locked: true, watching: 0, address: phone.at, picture: false},
  {id: "movienight1", by: "host", byName: "", title: "Movie night with a rather long name", files: 14, locked: false, watching: 2, address: "", picture: true},
  {id: "theirscreen", by: "desk", byName: "Desktop phone", title: "Desktop phone's screen", files: 0, screen: true, watching: 1, address: phone.at, picture: false},
  {id: "myownthing1", by: "lap", byName: "Laptop", title: "This browser's own", files: 1, address: phone.at}];

const sizes = {phone: {width: 411, height: 891, deviceScaleFactor: 1}, zoomed: {width: 328, height: 600, deviceScaleFactor: 3.9}, desktop: {width: 1280, height: 800, deviceScaleFactor: 1}};
const browser = await chromium.launch();
const check = async (name, size) => {
  casts = []; heard = []; tries = 0; asked = [];
  const context = await browser.newContext({viewport: {width: size.width, height: size.height}, deviceScaleFactor: size.deviceScaleFactor, isMobile: size !== sizes.desktop, hasTouch: size !== sizes.desktop});
  const page = await context.newPage(); page.on("pageerror", e => ok(false, name + ": a script error: " + e.message));
  page.on("console", m => { if (m.type() === "error" && /Content Security/.test(m.text())) ok(false, name + ": " + m.text().slice(0, 140)); });
  await page.goto("http://" + hub.at + "/", {waitUntil: "load"}); await page.waitForSelector("#workspace:not([hidden])");
  casts = all();
  await page.waitForSelector("#live-banner:not([hidden])", {timeout: 6000}); ok((await page.textContent("#live-banner-title")).includes("Old phone is live"), name + ": the banner says who is live");
  await page.click("[data-view=live]"); await page.waitForSelector("#casts .cast");
  ok(await page.locator("#casts .cast").count() === 3, name + ": three others are live, this browser's own isn't listed");
  const text = await page.textContent("#casts"); ok(["Old phone · 9 videos", "Asks for a password", "Host phone · 14 videos", "2 watching", "1 watching", "LIVE"].every(t => text.includes(t)), name + ": what each has on");
  ok(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth), name + ": nothing wider than the screen"); await page.waitForTimeout(500); await page.screenshot({path: path.join(out, name + "-list.png")});
  await page.locator("#casts .cast").first().getByRole("button").click();
  await page.waitForSelector("#locked:not([hidden])"); ok(page.url() === `http://${phone.at}/b/tripvideos1`, name + ": it's on that phone, and the ticket has left the address");
  ok(await page.isVisible("#word-plain"), name + ": over http it says that others could read the password");
  ok(await page.evaluate(() => document.activeElement.id === "word" && document.getElementById("word-go").getBoundingClientRect().bottom <= innerHeight), name + ": ready to type, Watch in sight");
  ok((await page.textContent("#locked-title")) === "Trip videos", name + ": it names the broadcast");
  await page.fill("#word", "sea"); await page.keyboard.press("Enter"); await page.waitForSelector("#word-error:not([hidden])");
  ok((await page.textContent("#word-error")).includes("4 tries left"), name + ": a wrong one says so"); await page.waitForTimeout(500); await page.screenshot({path: path.join(out, name + "-password.png")});
  await page.click("#word-show"); ok(await page.getAttribute("#word", "type") === "text", name + ": the eye shows it");
  await page.fill("#word", "beach"); await page.click("#word-go"); await page.waitForSelector("#files .tile"); ok(true, name + ": the right one opens it");
  const before = asked.length; await page.reload({waitUntil: "load"}); await page.waitForSelector("#files .tile"); ok(asked.slice(before).every(a => !a.password && a.pass === "pass-1"), name + ": a reload doesn't ask again");
  ok(heard.every(h => !/beach|sea/.test(h)), name + ": the hub never heard the password");
  // Its session there is over: back to the hub's page.
  await context.clearCookies(); await page.reload({waitUntil: "load"}); await page.waitForSelector("#to-hub:not([hidden])"); await page.click("#to-hub"); await page.waitForURL(`http://${hub.at}/`); ok(true, name + ": the way back is the hub's page");
  await context.close();
};
// The three sizes don't share anything but the servers' answers, so one after another; each takes a few seconds.
for (const [name, size] of Object.entries(sizes)) await check(name, size);
for (const look of ["light", "espresso", "matcha"]) { theme = look; casts = all();
  const page = await browser.newPage({viewport: {width: 900, height: 620}, colorScheme: ["light", "matcha"].includes(look) ? "light" : "dark"}); await page.goto("http://" + hub.at + "/", {waitUntil: "load"}); await page.click("[data-view=live]"); await page.waitForSelector("#casts .cast"); await page.waitForTimeout(500);
  await page.screenshot({path: path.join(out, "theme-" + look + ".png")}); await page.close(); }
await browser.close(); hub.close(); phone.close();
console.log(failed ? failed + " failed" : "all passed"); process.exit(failed ? 1 : 0);
