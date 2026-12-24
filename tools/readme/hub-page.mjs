// The README's picture of the hub's page in a browser: the app's own page (index.html, hub.css, hub.js) in Cobalt, with a
// made-up device name and code typed in. The themes come from Rc18TextureTest, so run it first:
//
//   ./gradlew … :app:testDebugUnitTest --tests '*Rc18TextureTest*'
//   node tools/readme/hub-page.mjs        → app/build/screenshots/readme-hub-page.png
//   node tools/readme/hub-page.mjs store  → readme-store-hub-page.png: a computer's window, with the code the phone shows in
//                                           readme-store-hub-code.png (both for tools/readme/store.mjs)
import {createRequire} from "node:module";
import http from "node:http";
import fs from "node:fs";
import path from "node:path";
import {fileURLToPath} from "node:url";
import {BN} from "./draw.mjs";

const {chromium} = createRequire(import.meta.url)("playwright");
const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "../..");
const assets = path.join(root, "app/src/main/assets/hub");
const themes = path.join(root, "app/build/hub-themes");
const out = path.join(root, "app/build/screenshots");
const sent = path.join(root, "app/build/hub-bangla");   // the page as a phone in Bangla sends it: run WebWordsTest first
if (!fs.existsSync(path.join(themes, "theme-cobalt.css"))) { console.error("Run Rc18TextureTest first (no " + themes + ")."); process.exit(2); }
if (BN && !fs.existsSync(path.join(sent, "words.js"))) { console.error("Run WebWordsTest first (no " + sent + ")."); process.exit(2); }

const types = {".html": "text/html", ".css": "text/css", ".js": "text/javascript", ".png": "image/png", ".woff2": "font/woff2", ".woff": "font/woff", ".webp": "image/webp", ".ttf": "font/ttf"};
const server = http.createServer((req, res) => {
  const name = path.basename(new URL(req.url, "http://x").pathname);
  if (req.url.startsWith("/api/")) { res.writeHead(401, {"content-type": "application/json"}); return res.end('{"error":"Pair first."}'); }
  if (BN && (req.url === "/" || name === "words.js" || req.url.startsWith("/theme.css"))) {
    const css = req.url.startsWith("/theme.css"), html = req.url === "/";
    res.writeHead(200, {"content-type": css ? "text/css" : html ? "text/html; charset=utf-8" : "text/javascript"});
    return res.end(css ? fs.readFileSync(path.join(themes, "theme-cobalt.css"), "utf8") + fs.readFileSync(path.join(sent, "letters-cobalt.css"), "utf8") : fs.readFileSync(path.join(sent, html ? "index.html" : name)));
  }
  const file = req.url === "/" ? path.join(assets, "index.html") : req.url.startsWith("/theme.css") ? path.join(themes, "theme-cobalt.css")
    : req.url.startsWith("/texture/") ? path.join(themes, "texture-" + name) : req.url.startsWith("/font/") ? path.join(root, "app/src/main/res/font", name) : path.join(assets, name);
  if (!fs.existsSync(file)) { res.writeHead(404); return res.end(); }
  res.writeHead(200, {"content-type": types[path.extname(file)] || "application/octet-stream"});
  fs.createReadStream(file).pipe(res);
});
await new Promise((r) => server.listen(0, "127.0.0.1", r));
const store = process.argv[2] === "store";
const browser = await chromium.launch();
// As tall as a phone's screen, so it stands beside the others.
const page = await browser.newPage(store ? {viewport: {width: 620, height: 660}, deviceScaleFactor: 2, colorScheme: "dark"}
  : {viewport: {width: 411, height: 891}, deviceScaleFactor: 3, colorScheme: "dark", isMobile: true, hasTouch: true});
await page.goto(`http://127.0.0.1:${server.address().port}/`, {waitUntil: "networkidle"});
await page.fill("#device-name", "Laptop");
await page.fill("#pair-code", store ? fs.readFileSync(path.join(out, BN ? "readme-bn-store-hub-code.txt" : "readme-store-hub-code.txt"), "utf8") : "K7M2QX4R");
await page.evaluate(() => document.activeElement?.blur());
if (store) await page.click("#plain-note button");   // the note once read and closed
await page.waitForTimeout(600);
fs.mkdirSync(out, {recursive: true});
await page.screenshot({path: path.join(out, `readme-${BN ? "bn-" : ""}${store ? "store-" : ""}hub-page.png`)});
await browser.close(); server.close();
