// 2.1.0 (371; the owner's points 7 and 8): checks the web broadcast page (watch.html) in real Chromium against a made-up
// broadcast: no Up next and no select button, "All videos" ("All files" only with songs in it), the next file still
// plays at the end, Previous and Next, Repeat and Shuffle from the settings menu, and a search bar that's one piece in
// every theme, the order at the bottom left (2.2.1), and the length on a picture easy to read (4.5:1), at a phone, a zoomed phone (328×600 at DPR 3.9, as ColorOS's larger text does) and a desktop size.
// Pictures go to the out folder.
//
//   ./gradlew … :app:testDebugUnitTest --tests '*Rc18TextureTest*'   (once, to write the themes)
//   node tools/hub/watch-check.mjs [out-dir]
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
const out = path.resolve(process.argv[2] || path.resolve(here, "../../app/build/watch-check"));
fs.mkdirSync(out, {recursive: true});

/** Half a second of silence: a file every Chromium plays, in a video element too. */
const wav = (() => {
  const rate = 8000, n = rate / 2, b = Buffer.alloc(44 + n, 128);
  b.write("RIFF", 0); b.writeUInt32LE(36 + n, 4); b.write("WAVEfmt ", 8); b.writeUInt32LE(16, 16); b.writeUInt16LE(1, 20); b.writeUInt16LE(1, 22);
  b.writeUInt32LE(rate, 24); b.writeUInt32LE(rate, 28); b.writeUInt16LE(1, 32); b.writeUInt16LE(8, 34); b.write("data", 36); b.writeUInt32LE(n, 40);
  return b;
})();
const item = (id, name, folder = "", audio = false) => ({id, name, folder, audio, size: 48e6, modified: 1, durationMs: 500, subtitles: false});
const videos = [item("v1", "01 Harbour.mp4"), item("v2", "02 Ridge.mp4"), {...item("v3", "03 Valley.mp4"), subtitles: true}, item("v4", "Night market.mp4", "Trips")];
const song = item("s1", "Evening.mp3", "", true);
let items = videos;
const types = {".html": "text/html", ".css": "text/css", ".js": "text/javascript", ".png": "image/png", ".woff2": "font/woff2", ".webp": "image/webp", ".ttf": "font/ttf"};
/** One server for each theme, so the themes can be looked at side by side. */
const serve = async (theme) => {
const server = http.createServer((req, res) => {
  const at = new URL(req.url, "http://x").pathname;
  const json = (data) => { res.writeHead(200, {"content-type": "application/json"}); res.end(JSON.stringify(data)); };
  if (at.startsWith("/api/b/")) {
    if (at.endsWith("/join") || at.endsWith("/state")) return json({title: "Broadcast", viewer: "Laptop", items});
    if (at.includes("/tracks/")) return json({audio: [], text: []});
    if (at.includes("/file/")) {
      // Chromium only goes back to a file's start with ranges.
      const [from, to] = (req.headers.range?.match(/^bytes=(\d+)-(\d*)$/) || [0, 0, ""]).slice(1).map((v, i) => v === "" ? wav.length - 1 : Number(v) || (i ? wav.length - 1 : 0));
      const part = wav.subarray(from, to + 1);
      res.writeHead(req.headers.range ? 206 : 200, {"content-type": "audio/wav", "accept-ranges": "bytes", "content-length": part.length,
        ...(req.headers.range ? {"content-range": `bytes ${from}-${to}/${wav.length}`} : {})});
      return res.end(part);
    }
    res.writeHead(404); return res.end();
  }
  const file = at === "/theme.css" ? path.join(themes, `theme-${theme}.css`) : at.startsWith("/texture/") ? path.join(themes, "texture-" + path.basename(at))
    : at.startsWith("/font/") ? path.join(fonts, path.basename(at)) : at.startsWith("/b/") ? path.join(assets, "watch.html") : path.join(assets, path.basename(at));
  if (!fs.existsSync(file) || !fs.statSync(file).isFile()) { res.writeHead(404); return res.end(); }
  res.writeHead(200, {"content-type": types[path.extname(file)] || "application/octet-stream"});
  fs.createReadStream(file).pipe(res);
});
await new Promise((r) => server.listen(0, "127.0.0.1", r));
return {origin: `http://127.0.0.1:${server.address().port}`, close: () => server.close()};
};
const plain = await serve("light");
const sizes = {phone: {width: 411, height: 891, deviceScaleFactor: 1}, zoomed: {width: 328, height: 600, deviceScaleFactor: 3.9}, desktop: {width: 1280, height: 800, deviceScaleFactor: 1}};
const night = ["dark", "orchid", "cobalt", "espresso", "radar", "jade"];
const day = ["light", "linen", "matcha", "murano", "zest", "pitlane"];
const browser = await chromium.launch({args: ["--autoplay-policy=no-user-gesture-required"]});
let failed = 0;
const ok = (good, what) => { console.log((good ? "ok   " : "FAIL ") + what); if (!good) failed++; };
const open = async (size, scheme, origin = plain.origin) => {
  const context = await browser.newContext({viewport: {width: size.width, height: size.height}, deviceScaleFactor: size.deviceScaleFactor,
    colorScheme: scheme, isMobile: size !== sizes.desktop, hasTouch: size !== sizes.desktop});
  const page = await context.newPage();
  page.on("pageerror", (e) => ok(false, "a script error: " + e.message));
  await page.goto(origin + "/b/testroom1234", {waitUntil: "load"});
  await page.waitForSelector("#files .tile");
  return page;
};

// ---------- what's there, and what plays (7) ----------
{
  const page = await open(sizes.desktop, "light");
  const crumb = () => page.textContent("#crumbs button:first-child");
  ok(await page.locator("#upnext,#select,#selection-bar").count() === 0, "no Up next and no select button on the page");
  ok(await crumb() === "All videos", `only videos: "${await crumb()}"`);
  const now = () => page.textContent("#now-title");
  const until = (name) => page.waitForFunction((n) => document.getElementById("now-title").textContent === n, name, {timeout: 8000}).then(() => true, () => false);
  await page.click("#files .tile:not(.folder)");
  ok(await until("02 Ridge.mp4"), "the next video in the folder plays at the end");
  ok(await until("03 Valley.mp4"), "and the one after it");
  await page.waitForTimeout(1200);
  ok(await now() === "03 Valley.mp4", `the last one stays, Trips isn't touched ("${await now()}")`);
  ok(await page.textContent("#now-sub") === "3 of 3", `it says where it is (${await page.textContent("#now-sub")})`);
  await page.screenshot({path: path.join(out, "playing-desktop.png")});
  const room = await page.evaluate(() => ({stage: document.getElementById("stage").getBoundingClientRect().width, page: document.getElementById("room").getBoundingClientRect().width}));
  ok(Math.abs(room.stage - room.page) < 2, `the picture has the whole width (${Math.round(room.stage)} of ${Math.round(room.page)})`);
  const menu = async (label) => { await page.evaluate(() => document.getElementById("settings").click()); await page.locator("#menu button", {hasText: label}).click(); };
  await menu("Repeat");
  await page.evaluate(() => document.getElementById("next").click());
  ok(await now() === "01 Harbour.mp4", `Repeat, from the settings menu: after the last comes the first ("${await now()}")`);
  await page.evaluate(() => document.getElementById("video").pause());
  await menu("Shuffle");
  ok(await now() === "01 Harbour.mp4" && await page.textContent("#toast") === "Shuffle on", `Shuffle, from the settings menu, keeps what's playing`);
  const seen = new Set([await now()]);
  for (let i = 0; i < 2; i++) { await page.evaluate(() => { document.getElementById("next").click(); document.getElementById("video").pause(); }); seen.add(await now()); }
  ok(seen.size === 3, `and Next goes through all three (${[...seen].join(", ")})`);
  await page.context().close();
  items = [...videos, song];
  const mixed = await open(sizes.desktop, "light");
  ok(await mixed.textContent("#crumbs button:first-child") === "All files", `with a song: "${await mixed.textContent("#crumbs button:first-child")}"`);
  await mixed.context().close();
  items = videos;
}

/** The least contrast of a badge's words, over any picture: a white one or a black one shows through its fill. */
const badges = (page) => page.evaluate(() => [...document.querySelectorAll("#files .badge")].map((e) => {
  const s = getComputedStyle(e), of = (c) => { const v = c.match(/[\d.]+/g).map(Number); return [v.slice(0, 3), v[3] ?? 1]; };
  const lum = (c) => { const [r, g, b] = c.map((v) => (v /= 255) <= .04045 ? v / 12.92 : ((v + .055) / 1.055) ** 2.4); return .2126 * r + .7152 * g + .0722 * b; };
  const [text] = of(s.color), [fill, alpha] = of(s.backgroundColor);
  return {words: e.textContent, least: Math.min(...[0, 255].map((under) => {
    const [a, b] = [lum(text), lum(fill.map((v) => v * alpha + under * (1 - alpha)))]; return (Math.max(a, b) + .05) / (Math.min(a, b) + .05);
  }))};
}));

// ---------- the order at the bottom left (2.2.1) ----------
for (const [name, size] of Object.entries(sizes)) {
  for (const many of [4, 40]) {
    items = many === 4 ? videos : Array.from({length: many}, (_, i) => ({...item("n" + i, `Clip ${i}.mp4`), size: (i * 7919) % 5000 * 1e4 + 1e6, modified: i}));
    const page = await open(size, "dark"), say = `${name}, ${many} videos: `;
    const at = () => page.evaluate(() => {
      const b = document.getElementById("sort").getBoundingClientRect(), l = document.getElementById("library").getBoundingClientRect(), m = document.getElementById("menu").getBoundingClientRect();
      return {left: b.left - l.left, below: innerHeight - b.bottom, height: b.height, menu: b.top - m.bottom, side: m.left - b.left, wide: document.documentElement.scrollWidth - innerWidth, scroll: document.documentElement.scrollHeight - innerHeight,
        rem: parseFloat(getComputedStyle(document.documentElement).fontSize), rows: new Set([...document.querySelectorAll(".crumbs,.search,#play-all")].map((e) => Math.round(e.getBoundingClientRect().top / 20))).size};
    });
    const rest = await at();
    ok(Math.abs(rest.left) < 1 && rest.below >= 0 && rest.below < 4 * rest.rem && rest.height >= 2.7 * rest.rem && rest.wide <= 0, say + `the order stands at the bottom left (${Math.round(rest.below)} px from the bottom, ${Math.round(rest.height)} high)`);
    if (many === 4 && name !== "zoomed") ok(rest.scroll <= 0, say + `a short list doesn't scroll (${rest.scroll})`);
    if (name !== "desktop") ok(rest.rows <= 2, say + `the tools take two rows (${rest.rows})`);
    await page.click("#sort"); await page.waitForTimeout(450);
    const open_ = await at(); ok(open_.menu >= 0 && open_.menu < 24 && Math.abs(open_.side) < 1, say + `its menu stands on it, not over it (${Math.round(open_.menu)} px above)`);
    await page.locator("#menu button", {hasText: "Size"}).click();
    const sizesNow = await page.$$eval("#files .tile:not(.folder) .meta", (all) => all.length);
    ok(await page.textContent("#sort-by") === "Size" && await page.getAttribute("#sort", "aria-label") === "Sort by: Size" && await page.evaluate(() => document.activeElement.id) === "sort" && sizesNow > 0, say + "it names the order, and the keyboard is back on it");
    if (many === 40) {
      const [first] = await page.$$eval("#files .tile .name", (all) => all.map((e) => e.textContent)), want = [...items].sort((a, b) => b.size - a.size)[0].name;
      ok(first === want, say + `the largest is first (${first})`);
      await page.evaluate(() => scrollTo(0, 1e6)); await page.waitForTimeout(200);
      const under = await page.evaluate(() => { const b = document.getElementById("sort").getBoundingClientRect(); return [...document.querySelectorAll("#files .tile")].some((t) => t.getBoundingClientRect().bottom > b.top + 1); });
      ok(!under, say + "at the end it stands under the last row, not on it");
    }
    await page.context().close();
  }
}
items = [videos[0]];
{ const page = await open(sizes.phone, "dark"); ok(!await page.isVisible("#sort"), "one video has no order"); await page.context().close(); }
items = videos;

// ---------- the search bar (8) and the length on a picture, in every theme ----------
const inTheme = async (key) => {
  const hub = await serve(key);
  for (const [name, size] of Object.entries(sizes)) {
    const page = await open(size, day.includes(key) ? "light" : "dark", hub.origin);
    const look = () => page.evaluate(() => {
      const css = (e) => { const s = getComputedStyle(e); return {fill: s.backgroundColor, image: s.backgroundImage, shadow: s.boxShadow, border: s.borderTopWidth, outline: s.outlineStyle}; };
      const box = document.querySelector(".search").getBoundingClientRect(), field = document.getElementById("search").getBoundingClientRect();
      return {bar: css(document.querySelector(".search")), field: css(document.getElementById("search")), inside: field.left >= box.left && field.right <= box.right + .5 && field.height <= box.height + .5,
        height: box.height, wide: document.documentElement.scrollWidth - innerWidth};
    });
    const clear = (l) => /rgba\(0, 0, 0, 0\)|transparent/.test(l.field.fill) && l.field.image === "none" && l.field.shadow === "none" && l.field.border === "0px" && l.field.outline === "none";
    const rest = await look();
    const marks = await badges(page), least = Math.min(...marks.map((m) => m.least));
    ok(marks.some((m) => m.words === "CC") && marks.length === 4 && least >= 4.5, `${key} ${name}: the length and CC on a picture are easy to read (${least.toFixed(1)}:1 at least)`);
    if (name === "phone") await page.locator("#files").screenshot({path: path.join(out, `files-${key}.png`)});
    await page.locator("#search").fill("ridge");
    await page.waitForTimeout(260);
    const typing = await look();
    ok(clear(rest) && clear(typing) && rest.inside && rest.wide <= 0,
      `${key} ${name}: one search bar (field ${typing.field.fill}, ${typing.field.shadow}; ${Math.round(rest.height)} px high, ${rest.wide} px too wide)`);
    ok(typing.bar.shadow !== rest.bar.shadow, `${key} ${name}: the bar shows it's in use (${typing.bar.shadow})`);
    ok(await page.locator("#files .tile").count() === 1, `${key} ${name}: it finds the file`);
    await page.locator(".toolbar").screenshot({path: path.join(out, `search-${key}-${name}.png`)});
    if (name === "phone" || key === "zest") await page.screenshot({path: path.join(out, `page-${key}-${name}.png`)});
    await page.context().close();
  }
  hub.close();
};
// Four at a time: every theme at once would be too much for the computer.
const queue = [...day, ...night];
await Promise.all(Array.from({length: 4}, async () => { for (let key; (key = queue.shift());) await inTheme(key).catch((e) => ok(false, key + ": " + String(e).slice(0, 300))); }));
await browser.close(); plain.close();
console.log(failed ? `${failed} failed` : "all ok");
process.exit(failed ? 1 : 0);
