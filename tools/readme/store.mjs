// The store listing's pictures (F-Droid, and any other store): a claim, a phone with the app's real screen, and one piece
// of that screen lifted out. Each background is a colour of the theme on the screen, and behind the phone stands the
// logo's piece for that side (Media top, Hub right, Cloud bottom, Files left), as in the app's sides menu.
//
//   QEFTO_README_SHOTS=1 ./gradlew … :app:testDebugUnitTest --tests '*ReadmeShotsTest.store*' --rerun
//   node tools/readme/hub-page.mjs store   → the browser's page, with the pairing code the phone shows
//   node tools/readme/store.mjs            → app/build/store/*.png at twice the size
//   python3 tools/readme/store.py          → fastlane/metadata/android/en-US/images
import {createRequire} from "node:module";
import fs from "node:fs";
import path from "node:path";
import {fileURLToPath, pathToFileURL} from "node:url";

const {chromium} = createRequire(import.meta.url)("playwright");
const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "../..");
const raw = path.join(root, "app/build/screenshots");
const out = path.join(root, "app/build/store");
const only = process.argv[2];
const pic = (name) => {
  const file = path.join(raw, `readme-store-${name}.png`);
  if (!fs.existsSync(file)) { console.error("Missing " + file + ": see the top of store.mjs."); process.exit(2); }
  return pathToFileURL(file).href;
};
const font = (w) => pathToFileURL(path.join(root, `app/src/main/res/font/theme_host_grotesk_${w}.ttf`)).href;

const SCREEN = [1233, 2673];           // a raw picture's size: 411 × 891 dp at 3×
const [W, H] = [1080, 1920];
// What is lifted out, in a raw picture's pixels: measure again when a screen changes.
const MEDIA = [48, 1384, 1137, 664], ART = [84, 540, 1064, 1060], ALBUM = [48, 612, 550, 516], PIN = [48, 543, 1137, 324], CODE = [66, 1842, 1096, 210];
const launcher = fs.readFileSync(path.join(root, "app/src/main/res/drawable/ic_qefto_launcher.xml"), "utf8");
const pieces = [...launcher.matchAll(/pathData="([^"]+)"/g)].map((m) => m[1]);
const SIDE = {media: 0, files: 1, hub: 2, cloud: 3};

const icons = (c) => `<svg viewBox="0 0 96 30" width="96" height="30" fill="${c}"><path d="M15 26 1.5 9.5a21 21 0 0 1 27 0z"/><path d="M58 4v22H36z"/><path d="M75 5h3.5V2h6v3H88a2 2 0 0 1 2 2v17a2 2 0 0 1-2 2H75a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2z"/></svg>`;

/** A phone [w] wide: a metal edge, a black rim, the camera and a status bar over the app's screen. */
function phone({screen, w, ink, inside = "", style = ""}) {
  const rim = w * 0.0155, edge = w * 0.0065, sw = w - 2 * (rim + edge), k = sw / SCREEN[0], bar = 108 * k, r = w * 0.112;
  return `<div class="phone" style="width:${w}px;height:${SCREEN[1] * k + 2 * (rim + edge)}px;border-radius:${r}px;padding:${edge}px;${style}">
    <i class="key" style="top:${w * .36}px;height:${w * .2}px"></i><i class="key" style="top:${w * .64}px;height:${w * .11}px"></i>
    <div class="rim" style="border-radius:${r - edge}px;padding:${rim}px"><div class="screen" style="border-radius:${r - edge - rim}px">
      ${inside || `<img src="${pic(screen)}">`}
      <div class="bar" style="height:${bar}px;color:${ink};font-size:${bar * .4}px;padding:0 ${sw * .075}px"><b>12:30</b><span style="zoom:${bar / 88}">${icons(ink)}</span></div>
      <i class="lens" style="width:${bar * .46}px;height:${bar * .46}px;top:${bar * .27}px"></i>
    </div></div></div>`;
}

/** The part [x, y, width, height] of a raw picture, [grow] times as big as on the phone, its corners as round as the card's;
 * [more] adds room under it in the card's colour, [fill]. */
function lift({screen, part: [x, y, w, h], k, grow, left, top, round = 84, line, fill = "none", more = 0}) {
  const s = k * grow;
  return `<div class="lift" style="left:${left ?? (W - w * s) / 2}px;top:${top}px;width:${w * s}px;height:${(h + more) * s}px;border-radius:${round * s}px;background:${fill};box-shadow:0 0 0 1.5px ${line}, 0 10px 24px rgba(0,0,0,.16), 0 44px 90px rgba(0,0,0,.30)">
    <img src="${pic(screen)}" style="width:${SCREEN[0] * s}px;left:${-x * s}px;top:${-y * s}px;clip-path:inset(${y * s}px 0 ${(SCREEN[1] - y - h) * s}px 0)"></div>`;
}

const facet = (side, fill, {size = 2300, left = 0, top = 0, turn = 0}) =>
  `<svg class="facet" viewBox="0 0 100 100" style="width:${size}px;height:${size}px;left:${left}px;top:${top}px;transform:rotate(${turn}deg)"><path fill="${fill}" d="${pieces[SIDE[side]]}"/></svg>`;
const mark = (size, fill, style = "") => `<svg viewBox="0 0 100 100" width="${size}" height="${size}" style="${style}">${pieces.map((d) => `<path fill="${fill}" d="${d}"/>`).join("")}</svg>`;
const claim = (bold, plain, style = "") => `<h1 style="${style}"><b>${bold}</b><br>${plain}</h1>`;

const scale = (w) => w * (1 - 2 * (0.0155 + 0.0065)) / SCREEN[0];   // from a raw picture to the screen of a phone [w] wide
const PW = 820, K = scale(PW), TOP = 408;                           // the phone most pictures use
const at = (left, top) => `position:absolute;left:${left}px;top:${top}px`;
const straight = at((W - PW) / 2, TOP);
/** Where raw line [y] of the straight phone's screen is on the picture. */
const line = (y, w = PW, top = TOP) => top + w * (0.0155 + 0.0065) + y * scale(w);

/** Six screens, all four sides among them, in three columns that climb to the right. */
const wall = (w, gap) => {
  const h = SCREEN[1] * scale(w) + w * 0.044, rows = [[["media", "#2A272C"], ["cloud-jade", "#F8F3E8"], ["albums", "#222222"]], [["safe", "#F6F1FC"], ["hub", "#F0EDF1"], ["player", "#481B17"]]];
  return `<div class="wall" style="width:${3 * w + 2 * gap}px">` + rows.flatMap((row, y) => row.map(([screen, ink], x) =>
    `<div style="${at(x * (w + gap), y * (h + gap) - x * w * 0.2)}">${phone({screen, w, ink})}</div>`)).join("") + `</div>`;
};

const scenes = {
  1: {bg: "#171A1E", ink: "#FFFFFF", html: () => {
    return wall(404, 28) + `
      <div style="${at(80, 104)}">${mark(112, "#fff")}</div>${claim("Four tools", "in one free app", "top:244px")}`;
  }},
  2: {bg: "#FCDA25", ink: "#2A272C", html: () => facet("media", "#F3CC05", {left: -830, top: 40}) + claim("Paste a link,", "keep the video") +
    phone({screen: "media", w: PW, ink: "#2A272C", style: straight}) +
    lift({screen: "media", part: MEDIA, k: K, grow: 1.17, top: line(MEDIA[1]) - 14, line: "rgba(42,39,44,.10)", fill: "#FFFEF8", more: 16})},
  3: {bg: "#DCA997", ink: "#4A0F0C", html: () => {
    const w = 716, k = scale(w), top = 424;
    return facet("media", "#D19A86", {left: -830, top: 40}) + claim("Keep listening", "with the screen off") +
      phone({screen: "player", w, ink: "#481B17", style: at((W - w) / 2, top)}) +
      lift({screen: "player", part: ART, k, grow: 1.3, top: line(ART[1], w, top) - 70, round: 96, line: "rgba(74,15,12,.06)"});
  }},
  4: {bg: "#92D69F", ink: "#0B3B30", html: () => facet("cloud", "#7FC98E", {left: -130, top: -560}) + claim("Encrypted backup", "to your Telegram") +
    phone({screen: "cloud-jade", w: PW, ink: "#F8F3E8", style: straight}) +
    lift({screen: "cloud-jade", part: [47, 600, 1139, 752], k: K, grow: 1.17, top: line(600) - 24, line: "rgba(248,243,232,.16)"})},
  5: {bg: "#2346FF", ink: "#FFFFFF", html: () => facet("files", "#3A5AFF", {left: -60, top: 100}) + claim("Photos sorted", "right on your phone") +
    phone({screen: "albums", w: PW, ink: "#222222", style: straight}) +
    lift({screen: "albums", part: ALBUM, k: K, grow: 1.3, left: 84, top: line(ALBUM[1]) - 62, line: "rgba(34,34,34,.08)"})},
  6: {bg: "#B1D180", ink: "#2D1238", html: () => facet("cloud", "#A2C46D", {left: -130, top: -560}) + claim("A second lock", "for private files") +
    phone({screen: "safe", w: PW, ink: "#F6F1FC", style: straight}) +
    lift({screen: "safe", part: PIN, k: K, grow: 1.17, top: line(PIN[1]) - 34, line: "rgba(246,241,252,.16)", fill: "#35203D", more: 22})},
  7: {bg: "#FFB1C5", ink: "#14151C", html: () => facet("hub", "#F79DB4", {left: -1000, top: -300}) + claim("Share nearby", "with just a browser") +
    `<div class="browser"><div class="tabs"><i></i><i></i><i></i><span>qefto.local:31125</span></div><img src="${pic("hub-page")}"></div>` +
    phone({screen: "hub-code", w: 540, ink: "#F0EDF1", style: at(84, 968)}) +
    lift({screen: "hub-code", part: CODE, k: scale(540), grow: 1.955, left: 100, top: 1668, round: 72, line: "rgba(240,237,241,.18)", fill: "#1F1F25"})},
  8: {bg: "#F5EFE3", ink: "#222222", html: () => {
    const looks = [["light", 0], ["jade", 1], ["zest", 0], ["orchid", 1], ["cobalt", 1], ["linen", 0], ["espresso", 1], ["matcha", 0], ["murano", 0], ["radar", 1], ["pitlane", 0], ["dark", 1]];
    const w = 316, gap = 26, h = 686;
    // Three columns of four, each column starting a little lower than the last.
    return claim("Twelve themes", "for day and night") + looks.map(([look, night], i) => {
      const col = i % 3, row = Math.floor(i / 3);
      return `<div style="${at(40 + col * (w + gap), 400 + row * 366)};width:${w}px;height:${row === 3 ? h : 340}px;overflow:hidden;border-radius:34px 34px ${row === 3 ? "0 0" : "34px 34px"}">${phone({screen: "cloud-" + look, w, ink: night ? "#fff" : "#222"})}</div>`;
    }).join("");
  }},
  // The wide banner over the listing.
  feature: {size: [1024, 500], bg: "#171A1E", ink: "#FFFFFF", html: () => `<div style="position:absolute;left:500px;top:-930px;width:900px;height:900px">${wall(232, 18)}</div>
    <div style="${at(56, 92)}">${mark(84, "#fff")}</div><h1 style="left:56px;top:196px;font-size:84px;line-height:88px"><b>Qefto</b></h1>
    <h1 style="left:58px;top:304px;font-size:36px;line-height:46px;letter-spacing:-.015em">Save it, back it up,<br>share it nearby</h1>`},
};

const css = `
@font-face{font-family:Host;font-weight:400;src:url(${font(400)})} @font-face{font-family:Host;font-weight:600;src:url(${font(600)})}
*{box-sizing:border-box;margin:0;padding:0} body{width:100vw;height:100vh;overflow:hidden;position:relative;font-family:Host;background:var(--bg);color:var(--ink)}
h1{position:absolute;left:84px;top:112px;font-size:98px;line-height:104px;font-weight:400;letter-spacing:-.03em;white-space:nowrap} h1 b{font-weight:600}
.facet{position:absolute}
.phone{position:relative;background:linear-gradient(90deg,#8d9096,#d9dbdf 3%,#6f7278 8%,#6f7278 92%,#d9dbdf 97%,#7d8086);box-shadow:0 8px 20px rgba(0,0,0,.14),0 50px 110px rgba(0,0,0,.28)}
.rim{width:100%;height:100%;background:#050506} .screen{position:relative;width:100%;height:100%;overflow:hidden} .screen img{display:block;width:100%}
.key{position:absolute;right:-5px;width:6px;border-radius:0 4px 4px 0;background:linear-gradient(90deg,#5e6167,#a9acb2)}
.bar{position:absolute;left:0;right:0;top:0;display:flex;align-items:center;justify-content:space-between} .bar b{font-weight:600} .bar span{display:flex}
.lens{position:absolute;left:50%;transform:translateX(-50%);border-radius:50%;background:radial-gradient(circle at 42% 40%,#27304a 0 16%,#0a0b0e 34%,#000 70%)}
.lift{position:absolute;overflow:hidden} .lift img{position:absolute;max-width:none}
.wall{position:absolute;left:-60px;top:700px;transform:rotate(-12deg);transform-origin:50% 40%}
.browser{position:absolute;left:236px;top:384px;width:760px;border-radius:26px;overflow:hidden;background:#0e0f14;box-shadow:0 0 0 1.5px rgba(20,21,28,.25),0 40px 90px rgba(20,21,28,.28)} .browser img{display:block;width:100%}
.tabs{height:64px;background:#26272f;display:flex;align-items:center;gap:12px;padding:0 24px} .tabs i{width:16px;height:16px;border-radius:50%;background:#4b4c56}
.tabs span{margin-left:20px;height:40px;line-height:40px;flex:1;border-radius:20px;background:#17181e;color:#f0edf1;font-size:22px;padding:0 22px}
`;

fs.mkdirSync(out, {recursive: true});
const browser = await chromium.launch();
await Promise.all(Object.entries(scenes).filter(([n]) => !only || only.split(",").includes(n)).map(async ([n, s]) => {
  const page = await browser.newPage({viewport: {width: (s.size || [W, H])[0], height: (s.size || [W, H])[1]}, deviceScaleFactor: 2});
  const file = path.join(out, `${n}.html`);
  fs.writeFileSync(file, `<!doctype html><meta charset="utf-8"><style>${css}</style><body style="--bg:${s.bg};--ink:${s.ink}">${s.html()}`);
  await page.goto(pathToFileURL(file).href, {waitUntil: "load"});
  await page.evaluate(() => document.fonts.ready);
  const right = await page.evaluate(() => { const r = document.createRange(); r.selectNodeContents(document.querySelector("h1")); return r.getBoundingClientRect().right; });
  if (right > W - 60) { console.error(`Picture ${n}: the words end at ${Math.round(right)} of ${W}`); process.exitCode = 1; }
  await page.screenshot({path: path.join(out, `${n}.png`)});
  await page.close();
}));
await browser.close();
