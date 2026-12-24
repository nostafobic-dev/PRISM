// What the store listing's pictures (store.mjs) and the documents' (pages.mjs) share: a phone around one of the app's real
// screens, a piece of a screen lifted out, the logo's pieces, and the drawing itself. Raw pictures come from ReadmeShotsTest.
import {createRequire} from "node:module";
import fs from "node:fs";
import path from "node:path";
import {fileURLToPath, pathToFileURL} from "node:url";

const {chromium} = createRequire(import.meta.url)("playwright");
const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "../..");
const raw = path.join(root, "app/build/screenshots");
const only = process.argv[2];
/** 2.1.1: QEFTO_SHOTS_LANG=bn draws the Bangla edition, from the app's screens in Bangla (readme-bn-*.png), into its own folder. */
export const BN = process.env.QEFTO_SHOTS_LANG === "bn";
export const say = (english, bangla) => BN ? bangla : english;
export const pic = (name) => {
  const file = path.join(raw, `readme-${BN ? "bn-" : ""}${name}.png`);
  if (!fs.existsSync(file)) { console.error("Missing " + file + ": see the top of store.mjs and pages.mjs."); process.exit(2); }
  return pathToFileURL(file).href;
};
const font = (w) => pathToFileURL(path.join(root, `app/src/main/res/font/${/^\d/.test(w) ? "theme_host_grotesk_" + w : w}.ttf`)).href;

export const SCREEN = [1233, 2673];           // a raw picture's size: 411 × 891 dp at 3×
const launcher = fs.readFileSync(path.join(root, "app/src/main/res/drawable/ic_qefto_launcher.xml"), "utf8");
const pieces = [...launcher.matchAll(/pathData="([^"]+)"/g)].map((m) => m[1]);
const SIDE = {media: 0, files: 1, hub: 2, cloud: 3};

const icons = (c) => `<svg viewBox="0 0 96 30" width="96" height="30" fill="${c}"><path d="M15 26 1.5 9.5a21 21 0 0 1 27 0z"/><path d="M58 4v22H36z"/><path d="M75 5h3.5V2h6v3H88a2 2 0 0 1 2 2v17a2 2 0 0 1-2 2H75a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2z"/></svg>`;

/** A phone [w] wide: a metal edge, a black rim, the camera and a status bar over the app's screen, its page moved up by
 * [scroll] of the raw picture's pixels. */
export function phone({screen, w, ink, scroll = 0, style = ""}) {
  const rim = w * 0.0155, edge = w * 0.0065, sw = w - 2 * (rim + edge), k = sw / SCREEN[0], bar = 108 * k, r = w * 0.112;
  return `<div class="phone" style="width:${w}px;height:${SCREEN[1] * k + 2 * (rim + edge)}px;border-radius:${r}px;padding:${edge}px;${style}">
    <i class="key" style="top:${w * .36}px;height:${w * .2}px"></i><i class="key" style="top:${w * .64}px;height:${w * .11}px"></i>
    <div class="rim" style="border-radius:${r - edge}px;padding:${rim}px"><div class="screen" style="border-radius:${r - edge - rim}px">
      <img src="${pic(screen)}" style="margin-top:${-scroll * k}px">${scroll ? `<div class="top" style="height:${bar}px;background-image:url(${pic(screen)})"></div>` : ""}
      <div class="bar" style="height:${bar}px;color:${ink};font-size:${bar * .4}px;padding:0 ${sw * .075}px"><b>${say("12:30", "১২:৩০")}</b><span style="zoom:${bar / 88}">${icons(ink)}</span></div>
      <i class="lens" style="width:${bar * .46}px;height:${bar * .46}px;top:${bar * .27}px"></i>
    </div></div></div>`;
}

/** The part [x, y, width, height] of a raw picture, [grow] times as big as on the phone, its corners as round as the card's;
 * [more] adds room under it in the card's colour, [fill]. */
export function lift({screen, part: [x, y, w, h], k, grow, left, middle = 540, top, round = 84, line, fill = "none", more = 0}) {
  const s = k * grow;
  return `<div class="lift" style="left:${left ?? (middle * 2 - w * s) / 2}px;top:${top}px;width:${w * s}px;height:${(h + more) * s}px;border-radius:${round * s}px;background:${fill};box-shadow:0 0 0 1.5px ${line}, 0 10px 24px rgba(0,0,0,.16), 0 44px 90px rgba(0,0,0,.30)">
    <img src="${pic(screen)}" style="width:${SCREEN[0] * s}px;left:${-x * s}px;top:${-y * s}px;clip-path:inset(${y * s}px 0 ${(SCREEN[1] - y - h) * s}px 0)"></div>`;
}

export const facet = (side, fill, {size = 2300, left = 0, top = 0, turn = 0}) =>
  `<svg class="facet" viewBox="0 0 100 100" style="width:${size}px;height:${size}px;left:${left}px;top:${top}px;transform:rotate(${turn}deg)"><path fill="${fill}" d="${pieces[SIDE[side]]}"/></svg>`;
export const mark = (size, fill, style = "") => `<svg viewBox="0 0 100 100" width="${size}" height="${size}" style="${style}">${pieces.map((d) => `<path fill="${fill}" d="${d}"/>`).join("")}</svg>`;
export const claim = (bold, plain, style = "") => `<h1 style="${style}"><b>${bold}</b><br>${plain}</h1>`;

export const scale = (w) => w * (1 - 2 * (0.0155 + 0.0065)) / SCREEN[0];   // from a raw picture to the screen of a phone [w] wide
export const at = (left, top) => `position:absolute;left:${left}px;top:${top}px`;
/** Six screens, all four sides among them, in three columns that climb to the right. */
export const wall = (w, gap) => {
  const h = SCREEN[1] * scale(w) + w * 0.044, rows = [[["store-media", "#2A272C"], ["store-cloud-jade", "#F8F3E8"], ["store-albums", "#222222"]], [["store-safe", "#F6F1FC"], ["store-hub", "#F0EDF1"], ["store-player", "#481B17"]]];
  return `<div class="wall" style="width:${3 * w + 2 * gap}px">` + rows.flatMap((row, y) => row.map(([screen, ink], x) =>
    `<div style="${at(x * (w + gap), y * (h + gap) - x * w * 0.2)}">${phone({screen, w, ink})}</div>`)).join("") + `</div>`;
};

const css = `
@font-face{font-family:Bangla;font-weight:400;src:url(${font("anek_bangla_500")})} @font-face{font-family:Bangla;font-weight:600;src:url(${font("anek_bangla_800")})}
@font-face{font-family:Host;font-weight:400;src:url(${font(400)})} @font-face{font-family:Host;font-weight:600;src:url(${font(600)})}
*{box-sizing:border-box;margin:0;padding:0} body{width:100vw;height:100vh;overflow:hidden;position:relative;font-family:Host,Bangla;color:var(--ink)}
h1{position:absolute;left:84px;top:112px;font-size:98px;line-height:104px;font-weight:400;letter-spacing:-.03em;white-space:nowrap} h1 b{font-weight:600}
${BN ? "h1,.label{letter-spacing:0!important}" : ""}
.panel{position:absolute;overflow:hidden} .label{letter-spacing:-.015em;top:40px;font-size:36px;line-height:44px} .label span{opacity:.72;margin-right:.55em}
.card{position:absolute;overflow:hidden;border-radius:36px;box-shadow:0 0 0 1px rgba(20,21,28,.10),0 6px 14px rgba(0,0,0,.10),0 24px 50px rgba(0,0,0,.20)} .card img{position:absolute;left:0}
.facet{position:absolute}
.phone{position:relative;background:linear-gradient(90deg,#8d9096,#d9dbdf 3%,#6f7278 8%,#6f7278 92%,#d9dbdf 97%,#7d8086);box-shadow:0 8px 20px rgba(0,0,0,.14),0 50px 110px rgba(0,0,0,.28)}
.rim{width:100%;height:100%;background:#050506} .screen{position:relative;width:100%;height:100%;overflow:hidden} .screen img{display:block;width:100%} .top{position:absolute;left:0;right:0;top:0;background-size:100% auto}
.key{position:absolute;right:-5px;width:6px;border-radius:0 4px 4px 0;background:linear-gradient(90deg,#5e6167,#a9acb2)}
.bar{position:absolute;left:0;right:0;top:0;display:flex;align-items:center;justify-content:space-between} .bar b{font-weight:600} .bar span{display:flex}
.lens{position:absolute;left:50%;transform:translateX(-50%);border-radius:50%;background:radial-gradient(circle at 42% 40%,#27304a 0 16%,#0a0b0e 34%,#000 70%)}
.lift{position:absolute;overflow:hidden} .lift img{position:absolute;max-width:none}
.wall{position:absolute;left:-60px;top:700px;transform:rotate(-12deg);transform-origin:50% 40%}
.browser{position:absolute;left:236px;top:384px;width:760px;border-radius:26px;overflow:hidden;background:#0e0f14;box-shadow:0 0 0 1.5px rgba(20,21,28,.25),0 40px 90px rgba(20,21,28,.28)} .browser img{display:block;width:100%}
.tabs{height:64px;background:#26272f;display:flex;align-items:center;gap:12px;padding:0 24px} .tabs i{width:16px;height:16px;border-radius:50%;background:#4b4c56}
.tabs span{margin-left:20px;height:40px;line-height:40px;flex:1;border-radius:20px;background:#17181e;color:#f0edf1;font-size:22px;padding:0 22px}
`;

/** Draws every scene {size, bg, ink, html, round, pad} into app/build/[folder] at twice its size. With [round], the picture
 * is a panel with round corners on nothing, [pad] (top, right, bottom, left) away from the edges. */
export async function draw(folder, scenes) {
  const out = path.join(root, "app/build", folder + (BN ? "-bn" : ""));
  fs.mkdirSync(out, {recursive: true});
  const browser = await chromium.launch();
  await Promise.all(Object.entries(scenes).filter(([n]) => !only || only.split(",").includes(n)).map(async ([n, s]) => {
    const [width, height] = s.size, page = await browser.newPage({viewport: {width, height}, deviceScaleFactor: 2});
    const file = path.join(out, `${n}.html`), body = s.round
      ? `<body style="--ink:${s.ink}"><div class="panel" style="inset:${(s.pad || [0]).map((p) => p + "px").join(" ")};border-radius:${s.round}px;background:${s.bg}">${s.html()}</div>`
      : `<body style="background:${s.bg};--ink:${s.ink}">${s.html()}`;
    fs.writeFileSync(file, `<!doctype html><meta charset="utf-8"><style>${css}</style>${body}`);
    await page.goto(pathToFileURL(file).href, {waitUntil: "load"});
    await page.evaluate(() => document.fonts.ready);
    const right = await page.evaluate(() => Math.max(0, ...[...document.querySelectorAll("h1")].map((h) => { const r = document.createRange(); r.selectNodeContents(h); return r.getBoundingClientRect().right; })));
    if (right > width * 0.945) { console.error(`Picture ${n}: the words end at ${Math.round(right)} of ${width}`); process.exitCode = 1; }
    await page.screenshot({path: path.join(out, `${n}.png`), omitBackground: true});
    await page.close();
  }));
  await browser.close();
}
