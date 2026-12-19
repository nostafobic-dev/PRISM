// rc18: checks the hub's pages with the themes' textures (N-286) in real Chromium: the real index.html, hub.css and
// theme.js, with each theme's /theme.css and /texture/<key>.webp as the phone serves them (written by
// Rc18TextureTest.theHubMakesEachTexturesImage into app/build/hub-themes). For a few themes at a phone, a zoomed phone
// (328×600 at DPR 3.9, as ColorOS's larger text does) and a desktop size it checks that the texture layer is in and
// drawn, that pairing still fits without scrolling and that the texture holds still when the page scrolls (rc21, owner:
// "remove the texture move when scrolling"; rc18 moved it at a quarter of the page's speed). 2.1.0 part 2 (N2, N3): the
// night themes have no texture and the named themes' pages no glows. 2.1.0 part 3 (N4): titles in sentence case and the
// text colour in every theme. 2.1.0 part 4 (N9): every page's text is Host Grotesk, loaded (the plain pages' own
// host-grotesk.woff2, a theme's /font/theme_host_grotesk_*.ttf). Pictures go to the out folder.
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
  // rc19 (N-287): night themes, Velvet (rc30, N-303: a bold sans now, no longer italic) and Slate (in capitals until 2.1.0 part 3).
  ["obsidian", "dark"], ["velvet", "dark"], ["slate", "dark"]];
const browser = await chromium.launch();
let failed = 0;
const ok = (good, what) => { console.log((good ? "ok   " : "FAIL ") + what); if (!good) failed++; };
for (const [key, scheme] of runs) {
  theme = key;
  // 2.1.0 part 2 (N3, N-326): the night themes have no texture; Rc18TextureTest writes only the day themes' pictures.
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
      await page.screenshot({path: path.join(out, `${key}-${name}${reducedMotion === "reduce" ? "-reduced" : ""}.png`)});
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
