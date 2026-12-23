// 2.1.0 (373): checks the hub page's Clipboard in real Chromium with the real page and a stand-in hub: Send to starts at
// Everyone, one device can be chosen, and when the chosen one leaves the page asks again instead of sending to everyone.
// Pictures at a phone's size, a zoomed phone's and a desktop's, light and dark.
//
//   node tools/hub/clip-check.mjs [out-dir]        (needs Playwright's Chromium; the cloud container has it)
import {createRequire} from "node:module";
import http from "node:http";
import fs from "node:fs";
import path from "node:path";
import {fileURLToPath} from "node:url";

const {chromium} = createRequire(import.meta.url)("playwright");
const here = path.dirname(fileURLToPath(import.meta.url));
const assets = path.resolve(here, "../../app/src/main/assets/hub");
const out = path.resolve(process.argv[2] || "build/clip-check");
fs.mkdirSync(out, {recursive: true});

const host = {id: "host", name: "Qefto phone", host: true, app: true}, me = {id: "me", name: "Firefox on Windows"}, tab = {id: "t", name: "Galaxy Tab", app: true};
let state, posts;
const reset = () => { posts = []; state = {self: me, devices: [host, me, tab], offers: [], broadcast: {active: false}, clips: []}; };
const types = {".js": "text/javascript", ".css": "text/css", ".html": "text/html", ".woff2": "font/woff2", ".woff": "font/woff", ".png": "image/png"};
const server = http.createServer((req, res) => {
  const name = req.url.split("?")[0], json = data => { res.writeHead(200, {"Content-Type": "application/json"}); res.end(JSON.stringify(data)); };
  if (name === "/api/state") return json(state);
  if (name === "/api/action") {
    let body = ""; req.on("data", d => body += d);
    return req.on("end", () => {
      const data = JSON.parse(body); posts.push(data);
      if (data.op === "clip") state.clips.unshift({id: "c" + posts.length, from: "me", fromName: me.name, text: data.text, ageMs: 0,
        audience: data.to ? "to " + state.devices.find(d => d.id === data.to[0]).name : ""});
      json({ok: true});
    });
  }
  const file = path.join(assets, name === "/" ? "index.html" : path.basename(name));
  if (!fs.existsSync(file)) { res.writeHead(404); return res.end(); }
  res.writeHead(200, {"Content-Type": types[path.extname(file)] || "application/octet-stream"}); fs.createReadStream(file).pipe(res);
}).listen(0, "127.0.0.1");
await new Promise(r => server.once("listening", r));

let failed = false;
const check = (name, ok, detail = "") => { console.log((ok ? "ok   " : "FAIL ") + name + (detail ? " · " + detail : "")); if (!ok) failed = true; };
const sizes = {phone: {width: 393, height: 780, touch: true}, zoomed: {width: 328, height: 600, touch: true}, desktop: {width: 1280, height: 800}};
const browser = await chromium.launch();
try {
  for (const [size, {width, height, touch}] of Object.entries(sizes)) for (const colorScheme of ["light", "dark"]) {
    reset();
    const context = await browser.newContext({viewport: {width, height}, colorScheme, hasTouch: !!touch, isMobile: !!touch});
    const page = await context.newPage(), at = size + " " + colorScheme;
    page.on("pageerror", e => check(at + ": no error on the page", false, e.message));
    await page.goto(`http://127.0.0.1:${server.address().port}/`);
    await page.click("[data-view=clipboard]");
    const to = page.locator("#clip-to"), send = page.locator("#clip-form button[type=submit]");
    const options = () => to.locator("option").allTextContents();
    check(at + ": Everyone first, then the devices", JSON.stringify(await options()) === '["Everyone","Qefto phone","Galaxy Tab"]', JSON.stringify(await options()));
    await page.fill("#clip-text", "for everyone"); await send.click(); await page.waitForSelector("#clips article");
    await to.selectOption("t"); await page.fill("#clip-text", "for the tab"); await send.click();
    await page.waitForFunction(() => document.querySelectorAll("#clips article").length === 2);
    check(at + ": everyone, then only the tab", JSON.stringify(posts.map(p => p.to ?? null)) === '[null,["t"]]', JSON.stringify(posts.map(p => p.to ?? null)));
    check(at + ": the row says who got it", (await page.textContent("#clips article h3")) === "From this device · to Galaxy Tab", await page.textContent("#clips article h3"));
    const box = await send.boundingBox();
    check(at + ": Send without scrolling", box.y + box.height <= height, Math.round(box.y + box.height) + " of " + height);
    check(at + ": nothing wider than the page", await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth));
    await page.screenshot({path: path.join(out, `${size}-${colorScheme}.png`)});
    if (size === "phone") {
      // The tab leaves while it's chosen: the next text must not go to everyone.
      state.devices = [host, me];
      await page.waitForFunction(() => document.getElementById("clip-to").value === "", null, {timeout: 6000});
      check(at + ": asks again when the chosen one leaves", (await options())[0] === "Choose who gets it", JSON.stringify(await options()));
      await page.fill("#clip-text", "still private"); await send.click(); await page.waitForTimeout(300);
      check(at + ": and sends nothing until then", posts.length === 2, posts.length + " posts");
      await to.selectOption("all"); await page.waitForTimeout(2300);
      check(at + ": the question goes once answered", !(await options()).includes("Choose who gets it") && await to.inputValue() === "all");
    }
    await context.close();
  }
} finally { await browser.close(); server.close(); }
process.exit(failed ? 1 : 0);
