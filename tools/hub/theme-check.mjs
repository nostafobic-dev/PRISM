// rc18: checks the hub's pages with the themes' textures (N-286) in real Chromium: the real index.html, hub.css and
// theme.js, with each theme's /theme.css and /texture/<key>.webp as the phone serves them (written by
// Rc18TextureTest.theHubMakesEachTexturesImage into app/build/hub-themes). For a few themes at a phone, a zoomed phone
// (328×600 at DPR 3.9, as ColorOS's larger text does) and a desktop size it checks that the texture layer is in and
// drawn, that pairing still fits without scrolling and that the texture holds still when the page scrolls (rc21, owner:
// "remove the texture move when scrolling"; rc18 moved it at a quarter of the page's speed). 2.1.0 part 2 (N2, N3): the
// night themes had no texture (theirs is back since the rc5 list, Q3, N-345) and the named themes' pages no glows. 2.1.0 part 3 (N4): titles in sentence case and the
// text colour in every theme. 2.1.0 part 4 (N9): every page's text is Host Grotesk, loaded (the plain pages' own
// host-grotesk.woff2, a theme's /font/theme_host_grotesk_*.ttf). 2.1.0 rc3 list: the "Not encrypted" note's words on its
// band, 4.5:1 in every look. The calmer night (N-361, N-362): a night set's cards are solid, without a shadow, and its
// main button off-white with dark words. Checkup part 4 (E19a): where the mark, the title and the words stand. Pictures go
// to the out folder.
//
//   ./gradlew … :app:testDebugUnitTest --tests '*Rc18TextureTest*'   (once, to write the themes)
//   node tools/hub/theme-check.mjs [out-dir]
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
const out = path.resolve(process.argv[2] || "build/theme-check");
fs.mkdirSync(out, {recursive: true});
if (!fs.existsSync(path.join(themes, "theme-zest.css"))) { console.error("Run Rc18TextureTest first (no " + themes + ")."); process.exit(2); }

const types = {".html": "text/html", ".css": "text/css", ".js": "text/javascript", ".png": "image/png", ".woff2": "font/woff2", ".woff": "font/woff", ".webp": "image/webp", ".ttf": "font/ttf"};
let theme = "zest";
const server = http.createServer((req, res) => {
  const url = new URL(req.url, "http://x");
  let file;
  if (url.pathname === "/theme.css") file = path.join(themes, `theme-${theme}.css`);
  else if (url.pathname.startsWith("/texture/")) file = path.join(themes, "texture-" + path.basename(url.pathname));
  else if (url.pathname.startsWith("/font/")) file = path.join(fonts, path.basename(url.pathname));
  else if (url.pathname.startsWith("/api/")) { res.writeHead(401, {"content-type": "application/json"}); return res.end('{"error":"Pair first."}'); }
  else if (url.pathname.startsWith("/b/")) file = path.join(assets, "watch.html");
  else file = path.join(assets, url.pathname === "/" ? "index.html" : path.basename(url.pathname));
  if (!fs.existsSync(file)) { res.writeHead(404); return res.end(); }
  res.writeHead(200, {"content-type": types[path.extname(file)] || "application/octet-stream"});
  fs.createReadStream(file).pipe(res);
});
await new Promise((r) => server.listen(0, "127.0.0.1", r));
const origin = `http://127.0.0.1:${server.address().port}`;

const sizes = {phone: {width: 411, height: 891, deviceScaleFactor: 1}, zoomed: {width: 328, height: 600, deviceScaleFactor: 3.9}, desktop: {width: 1280, height: 800, deviceScaleFactor: 1}};
const runs = [["light", "light"], ["zest", "light"], ["murano", "light"], ["pitlane", "light"], ["dark", "dark"],
  // 2.1.0 rc3 list part 7 (N-339): night sets, then with light cards (their words on the cards checked below): Orchid,
  // Cobalt and Radar. The calmer night (N-362): their cards a solid step of the page; Cobalt's page the near-black navy;
  // Jade, the one set whose page is a mid tone (its cards step down).
  ["orchid", "dark"], ["cobalt", "dark"], ["radar", "dark"], ["jade", "dark"]];
const browser = await chromium.launch();
let failed = 0;
const ok = (good, what) => { console.log((good ? "ok   " : "FAIL ") + what); if (!good) failed++; };
for (const [key, scheme] of runs) {
  theme = key;
  // Rc18TextureTest writes a picture for each theme with a texture (2.1.0 part 2 took the night themes' away, N3; the rc5
  // list gave them back, Q3, N-345); a theme without one is checked for none.
  const textured = fs.existsSync(path.join(themes, `texture-${key}.webp`));
  const named = key !== "light" && key !== "dark";
  for (const [name, size] of Object.entries(sizes)) {
    for (const reducedMotion of name === "phone" ? ["no-preference", "reduce"] : ["no-preference"]) {
      const context = await browser.newContext({viewport: {width: size.width, height: size.height}, deviceScaleFactor: size.deviceScaleFactor,
        colorScheme: scheme, reducedMotion, isMobile: name !== "desktop", hasTouch: name !== "desktop"});
      const page = await context.newPage();
      await page.goto(origin + "/", {waitUntil: "networkidle"});
      if (name === "phone" && reducedMotion === "no-preference") {
        // The broadcast page has the layer too, under its ambient light.
        const watch = await context.newPage();
        await watch.goto(origin + "/b/testroom1234", {waitUntil: "networkidle"});
        const url = await watch.evaluate(() => { const l = document.querySelector(".qefto-texture"); return l && getComputedStyle(l).backgroundImage; });
        ok(textured ? url && url.includes(`/texture/${key}.webp`) : url === "none", `${key} watch page: ${textured ? "the texture layer is in" : "no texture at night"} (${url})`);
        const watchFont = await watch.evaluate(async () => { await document.fonts.ready;
          return {family: getComputedStyle(document.body).fontFamily, loaded: [...document.fonts].filter((f) => f.status === "loaded").map((f) => f.family)}; });
        ok(watchFont.loaded.some((f) => f.includes("Host Grotesk") || f.includes(" Text")) && /Host Grotesk| Text/.test(watchFont.family.split(",")[0]),
          `${key} watch page: the text is Host Grotesk (${watchFont.family.split(",")[0]}; loaded ${[...new Set(watchFont.loaded)].join(", ")})`);
        await watch.screenshot({path: path.join(out, `${key}-watch.png`)});
        await watch.close();
      }
      const look = await page.evaluate(async () => {
        await document.fonts.ready;
        const text = {family: getComputedStyle(document.body).fontFamily,
          loaded: [...document.fonts].filter((f) => f.status === "loaded").map((f) => f.family + " " + f.weight),
          sources: [...document.styleSheets].flatMap((sheet) => { try { return [...sheet.cssRules]; } catch { return []; } })
            .filter((r) => r instanceof CSSFontFaceRule && / Text"?$/.test(r.style.getPropertyValue("font-family"))).map((r) => r.style.getPropertyValue("src"))};
        const layer = document.querySelector(".qefto-texture");
        if (!layer) return null;
        const css = getComputedStyle(layer);
        const url = (css.backgroundImage.match(/url\("?([^")]+)"?\)/) || [])[1];
        const loaded = url ? await new Promise((r) => { const i = new Image(); i.onload = () => r(i.naturalWidth); i.onerror = () => r(0); i.src = url; }) : 0;
        const button = document.querySelector("#pair-form button[type=submit]").getBoundingClientRect();
        return {text, url, loaded, size: css.backgroundSize, z: css.zIndex, fixed: css.position, buttonBottom: button.bottom, height: innerHeight,
          scrollable: document.documentElement.scrollHeight > innerHeight + 4, image: css.backgroundImage,
          glow: getComputedStyle(document.body, "::before").backgroundImage,
          title: (() => { const h = getComputedStyle(document.querySelector("h1"));
            const ink = getComputedStyle(document.documentElement).getPropertyValue("--ink").trim();
            const probe = document.createElement("i"); probe.style.color = ink; document.body.append(probe);
            const inkRgb = getComputedStyle(probe).color; probe.remove();
            return {transform: h.textTransform, color: h.color, ink: inkRgb}; })()};
      });
      const tag = `${key} ${name}${reducedMotion === "reduce" ? " reduced" : ""}`;
      if (textured) {
        ok(look && look.url && look.url.endsWith(`/texture/${key}.webp`), `${tag}: the texture layer is in (${look?.url})`);
        ok(look && look.loaded === 1024 && look.fixed === "fixed" && look.z === "-2", `${tag}: drawn behind the page (${look?.loaded} px, ${look?.size})`);
      } else ok(look && look.image === "none", `${tag}: no texture at night (${look?.image})`);
      // 2.1.0 part 2 (N2): a theme's page has no glows of its colours behind it.
      if (named) ok(look && look.glow === "none", `${tag}: no glows behind the page (${look?.glow?.slice(0, 60)})`);
      // 2.1.0 part 3 (N4): the title as it's spelled, in the text colour.
      if (named) ok(look && look.title.transform === "none" && look.title.color === look.title.ink,
        `${tag}: the title in sentence case and the text colour (${look?.title.transform}, ${look?.title.color} vs ${look?.title.ink})`);
      // 2.1.0 part 4 (N9): the text is Host Grotesk, and it loaded (no fallback to the system's sans).
      const first = look?.text.family.split(",")[0].replace(/"/g, "");
      if (named) ok(look && /^QEFTO (Day|Night) Text$/.test(first) && look.text.loaded.some((f) => f.replace(/"/g, "").startsWith(first)) &&
        look.text.sources.length >= 3 && look.text.sources.every((src) => src.includes("/font/theme_host_grotesk_")),
        `${tag}: the text is Host Grotesk (${first}: ${look?.text.sources.map((s) => s.match(/theme_[a-z_0-9]+/)?.[0]).join(", ")})`);
      else ok(look && first === "Host Grotesk" && look.text.loaded.some((f) => f.replace(/"/g, "").startsWith("Host Grotesk")),
        `${tag}: the text is Host Grotesk (${first}; loaded ${[...new Set(look?.text.loaded)].join(", ")})`);
      ok(look && look.buttonBottom <= look.height, `${tag}: pairing fits without scrolling (${Math.round(look?.buttonBottom)} of ${look?.height})`);
      // Checkup part 4 (E19a, the owner): on a computer the mark on top, the title right under it (on one line; Cobalt's
      // wide font takes two), then the words, all on one middle line; on a phone the mark stays at the right of both.
      const intro = await page.evaluate(() => {
        const box = (s) => document.querySelector(s).getBoundingClientRect();
        const words = document.createRange(); words.selectNodeContents(document.querySelector(".intro h1"));
        return {art: box(".intro .art img"), title: words.getBoundingClientRect(), text: box(".intro>p"), card: box(".pairing"),
          lines: new Set([...words.getClientRects()].map((r) => Math.round(r.top))).size};
      });
      const middle = (r) => r.left + r.width / 2;
      if (name === "desktop") ok(intro.title.top >= intro.art.bottom && intro.title.top - intro.art.bottom < 40 && intro.lines <= (key === "cobalt" ? 2 : 1) &&
        intro.text.top >= intro.title.bottom - 4 && [intro.title, intro.text].every((r) => Math.abs(middle(r) - middle(intro.art)) <= 3) &&
        intro.title.right < intro.card.left,
        `${tag}: the mark, the title under it, then the words, on one middle line (${JSON.stringify(intro)})`);
      else ok(intro.art.left >= intro.title.right && intro.art.left >= intro.text.right && intro.text.top >= intro.title.bottom - 2,
        `${tag}: the mark at the right of the words (${JSON.stringify(intro)})`);
      await page.screenshot({path: path.join(out, `${key}-${name}${reducedMotion === "reduce" ? "-reduced" : ""}.png`)});
      // 2.1.0 rc3 list (owner, 2026-12-19): the floating "Not encrypted" note's words at 4.5:1 on its band (by day it kept
      // the night's dark band under Light's brown words). Shown for the check, whatever its 5 seconds did.
      if (reducedMotion === "no-preference") {
        const note = await page.evaluate(() => {
          const el = document.getElementById("plain-note"); el.hidden = false; el.classList.remove("gone");
          const rgba = (c) => { const n = (c.match(/[\d.]+/g) || []).map(Number);
            return c.startsWith("color(") ? [n[0] * 255, n[1] * 255, n[2] * 255, n.length > 3 ? n[3] : 1] : [n[0], n[1], n[2], n.length > 3 ? n[3] : 1]; };
          const over = (top, under) => top.map((v, i) => i < 3 ? v * top[3] + under[i] * (1 - top[3]) : 1);
          const lum = ([r, g, b]) => [r, g, b].map((v) => { v /= 255; return v <= 0.03928 ? v / 12.92 : ((v + 0.055) / 1.055) ** 2.4; })
            .reduce((sum, v, i) => sum + v * [0.2126, 0.7152, 0.0722][i], 0);
          const ratio = (a, b) => { const [x, y] = [lum(a), lum(b)].sort((p, q) => q - p); return (x + 0.05) / (y + 0.05); };
          const page = rgba(getComputedStyle(document.body).backgroundColor);
          const band = over(rgba(getComputedStyle(el).backgroundColor), page[3] ? page : [255, 255, 255, 1]);
          const words = over(rgba(getComputedStyle(el.querySelector("span")).color), band);
          const bold = over(rgba(getComputedStyle(el.querySelector("strong")).color), band);
          return {band: band.slice(0, 3).map(Math.round).join(","), words: ratio(words, band), bold: ratio(bold, band)};
        });
        ok(note.words >= 4.5 && note.bold >= 4.5, `${tag}: the Not encrypted note reads on its band (${note.words.toFixed(2)}:1, bold ${note.bold.toFixed(2)}:1 on ${note.band})`);
        await page.screenshot({path: path.join(out, `${key}-${name}-note.png`)});
        // 2.1.0 rc3 list part 7 (N-339): in a named theme, every word on the pairing card reads on the card's colour,
        // 4.5:1 (the night sets' cards are light on a dark page: the cards' own words, WebThemes.cardScope).
        const card = await page.evaluate(() => {
          const probe = (c) => { const i = document.createElement("i"); i.style.color = c; document.body.append(i); const v = getComputedStyle(i).color; i.remove(); return v; };
          const rgb = (c) => (c.match(/[\d.]+/g) || []).slice(0, 3).map(Number).map((v) => c.startsWith("color(") ? v * 255 : v);
          const lum = ([r, g, b]) => [r, g, b].map((v) => { v /= 255; return v <= 0.03928 ? v / 12.92 : ((v + 0.055) / 1.055) ** 2.4; })
            .reduce((sum, v, i) => sum + v * [0.2126, 0.7152, 0.0722][i], 0);
          const ratio = (a, b) => { const [x, y] = [lum(a), lum(b)].sort((p, q) => q - p); return (x + 0.05) / (y + 0.05); };
          const box = document.querySelector(".pairing");
          const fill = getComputedStyle(box).getPropertyValue("--card").trim();
          const back = rgb(probe(fill.startsWith("rgba") ? fill.replace(/,[^,]*\)$/, ")").replace("rgba", "rgb") : fill));
          const words = [...box.querySelectorAll("h1,h2,h3,p,label,legend,span,strong,small")]
            .filter((e) => e.offsetParent && e.textContent.trim() && !e.closest("input,button,select,textarea,.otp-boxes,.button"));
          const worst = words.map((e) => ({text: e.textContent.trim().slice(0, 24), ratio: ratio(rgb(getComputedStyle(e).color), back)}))
            .sort((a, b) => a.ratio - b.ratio)[0];
          return {fill, worst, count: words.length};
        });
        if (named) ok(card.count > 0 && card.worst.ratio >= 4.5, `${tag}: the pairing card's words read on it (${card.worst?.ratio.toFixed(2)}:1, "${card.worst?.text}" on ${card.fill})`);
        // The calmer night (N-361, N-362): a night set's card is solid and casts no shadow, and the main button (Pair) is
        // the off-white main fill with its dark words at 4.5:1 or more, not the bold colour.
        if (named && scheme === "dark") {
          const night = await page.evaluate(() => {
            const rgb = (c) => (c.match(/[\d.]+/g) || []).slice(0, 3).map(Number).map((v) => c.startsWith("color(") ? v * 255 : v);
            const lum = ([r, g, b]) => [r, g, b].map((v) => { v /= 255; return v <= 0.03928 ? v / 12.92 : ((v + 0.055) / 1.055) ** 2.4; })
              .reduce((sum, v, i) => sum + v * [0.2126, 0.7152, 0.0722][i], 0);
            const ratio = (a, b) => { const [x, y] = [lum(a), lum(b)].sort((p, q) => q - p); return (x + 0.05) / (y + 0.05); };
            const probe = (c) => { const i = document.createElement("i"); i.style.color = c; document.body.append(i); const v = getComputedStyle(i).color; i.remove(); return v; };
            const root = getComputedStyle(document.documentElement);
            const box = getComputedStyle(document.querySelector(".pairing"));
            const button = getComputedStyle(document.querySelector("#pair-form button[type=submit]"));
            return {card: root.getPropertyValue("--card").trim(), shadow: box.boxShadow, fill: button.backgroundColor,
              primary: probe(root.getPropertyValue("--primary").trim()), accent: probe(root.getPropertyValue("--accent").trim()),
              words: ratio(rgb(button.color), rgb(button.backgroundColor)), light: lum(rgb(button.backgroundColor))};
          });
          ok(night.card.startsWith("#") && night.shadow === "none", `${tag}: the cards solid, no shadow (${night.card}, ${night.shadow})`);
          ok(night.fill === night.primary && night.fill !== night.accent && night.light > 0.8 && night.words >= 4.5,
            `${tag}: Pair is the off-white main fill (${night.fill}, its words ${night.words.toFixed(2)}:1; the accent ${night.accent})`);
        }
      }
      // Scrolling: make room to scroll, then the layer is where it was, at the top of the window, its tile unmoved.
      const before = await page.evaluate(() => getComputedStyle(document.querySelector(".qefto-texture")).backgroundPosition);
      await page.evaluate(() => { document.body.style.minHeight = "300vh"; scrollTo(0, 400); });
      await page.waitForTimeout(120);
      const after = await page.evaluate(() => { const l = document.querySelector(".qefto-texture");
        return {at: getComputedStyle(l).backgroundPosition, top: l.getBoundingClientRect().top, scrolled: scrollY}; });
      ok(after.scrolled > 0 && after.at === before && after.top === 0, `${tag}: still while the page scrolls (${before} → ${after.at}, top ${after.top}, scrolled ${after.scrolled})`);
      await context.close();
    }
  }
}
await browser.close();
server.close();
console.log(failed ? `${failed} failed` : "all ok");
process.exit(failed ? 1 : 0);
