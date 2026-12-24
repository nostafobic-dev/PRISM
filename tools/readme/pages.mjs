// The README's, guide's and install page's pictures, in the store listing's style (store.mjs): a banner, four tiles that
// link to their sections, a strip of themes, and a row of three screens for each part of the guide.
//
//   QEFTO_README_SHOTS=1 ./gradlew … :app:testDebugUnitTest --tests '*ReadmeShotsTest*' --rerun
//   node tools/readme/hub-page.mjs && node tools/readme/hub-page.mjs store
//   node tools/readme/pages.mjs [name,name]  → app/build/pages/*.png at twice the size
//   python3 tools/readme/shots.py            → docs/screenshots/*.webp
//
// In Bangla: the same four with QEFTO_SHOTS_LANG=bn before each (shots.py takes "bn" instead) → docs/screenshots/bn/*.webp
import {at, claim, draw, facet, lift, mark, phone, pic, say, scale, wall} from "./draw.mjs";

const LEMON = "#FCDA25", MINT = "#92D69F", BLUE = "#2346FF", PINK = "#FFB1C5", LIME = "#B1D180", CREAM = "#F5EFE3", INK = "#171A1E";

/** One of the README's four: two sit side by side with 20 between them, so each leaves 10 on its inner edge. */
const T = 750, TW = 520, TTOP = 212, TK = scale(TW);
const line = (y) => TTOP + TW * 0.022 + y * TK;       // where raw line [y], less the scroll, is on a tile
const tile = (inner, bg, ink, html) => ({size: [T + 10, 736], round: 36, pad: inner === "right" ? [3, 10, 3, 0] : [3, 0, 3, 10], bg, ink, html});
const words = (bold, plain, size = 66) => claim(bold, plain, `left:48px;top:44px;font-size:${size}px;line-height:70px`);

/** Three screens side by side that run off the bottom edge: [screen, first raw line shown, words over it]. */
const row = (bg, ink, behind, screens, height = 528) => ({size: [1400, height], round: 36, bg, ink, html: () => behind + screens.map(([screen, y, label], i) => {
  const w = 392, top = label ? 108 : 60, step = /^[\d১-৯] /.test(label || "");
  return (label ? `<h1 class="label" style="left:${76 + i * 428}px">${step ? `<span>${label[0]}</span>` : ""}<b>${step ? label.slice(2) : label}</b></h1>` : "") +
    `<div class="card" style="left:${72 + i * 428}px;top:${top}px;width:${w}px;height:${height - top + 40}px"><img src="${pic(screen)}" style="width:${w}px;top:${-y * w / 1233}px"></div>`;
}).join("")});

const scenes = {
  hero: {size: [1400, 500], round: 36, bg: INK, ink: "#FFFFFF", html: () => `<div style="position:absolute;left:730px;top:-960px;width:1100px;height:900px">${wall(300, 22)}</div>
    <div style="${at(64, 64)}">${mark(104, "#fff")}</div><h1 style="left:62px;top:186px;font-size:112px;line-height:116px"><b>Qefto</b></h1>
    <h1 style="left:66px;top:322px;font-size:48px;line-height:58px;letter-spacing:-.02em">${say("Download it. Back it up.<br>Beam it to any screen.", "ডাউনলোড করুন। ব্যাকআপ রাখুন।<br>যেকোনো স্ক্রিনে দেখুন।")}</h1>`},

  "tile-media": tile("right", LEMON, "#2A272C", () => facet("media", "#F3CC05", {size: 1400, left: -480, top: -60}) + words(say("Paste a link,", "লিংক দিন,"), say("keep the video", "ভিডিও রেখে দিন")) +
    phone({screen: "store-media", w: TW, ink: "#2A272C", scroll: 545, style: at((T - TW) / 2, TTOP)}) +
    lift({screen: "store-media", part: [48, 1384, 1137, 262], k: TK, grow: 1.2, middle: T / 2, top: line(1384 - 545) - 20, round: 72, line: "rgba(42,39,44,.10)", fill: "#FFFEF8"})),
  "tile-cloud": tile("left", MINT, "#0B3B30", () => facet("cloud", "#7FC98E", {size: 1400, left: -60, top: -420}) + words(say("Encrypted backup", "এনক্রিপ্ট করা ব্যাকআপ"), say("to your Telegram", "নিজের টেলিগ্রামে"), say(66, 60)) +
    phone({screen: "store-cloud-jade", w: TW, ink: "#F8F3E8", scroll: 368, style: at((T - TW) / 2, TTOP)}) +
    lift({screen: "store-cloud-jade", part: [47, 600, 1139, 752], k: TK, grow: 1.2, middle: T / 2, top: line(600 - 368) - 14, line: "rgba(248,243,232,.16)"})),
  "tile-files": tile("right", BLUE, "#FFFFFF", () => facet("files", "#3A5AFF", {size: 1400, left: -40, top: 0}) + words(say("Photos sorted", "ছবি গুছিয়ে যায়"), say("right on your phone", "আপনার ফোনেই")) +
    phone({screen: "store-albums", w: TW, ink: "#222222", scroll: 474, style: at((T - TW) / 2, TTOP)}) +
    lift({screen: "store-albums", part: [48, 612, 550, 516], k: TK, grow: 1.38, left: 64, top: line(612 - 474) - 16, line: "rgba(34,34,34,.08)"})),
  "tile-hub": tile("left", PINK, "#14151C", () => facet("hub", "#F79DB4", {size: 1400, left: -640, top: -160}) + words(say("Share nearby", "কাছেই শেয়ার,"), say("with just a browser", "লাগবে শুধু ব্রাউজার")) +
    `<div class="browser" style="left:48px;top:226px;transform:scale(.579);transform-origin:0 0"><div class="tabs"><i></i><i></i><i></i><span>qefto.local:31125</span></div><img src="${pic("store-hub-page")}"></div>` +
    phone({screen: "store-hub-code", w: 242, ink: "#F0EDF1", style: at(480, 298)}) +
    lift({screen: "store-hub-code", part: [66, 1842, 1096, 210], k: scale(242), grow: 1.95, left: 314, top: 632, round: 72, line: "rgba(240,237,241,.18)", fill: "#1F1F25"})),

  themes: {size: [1400, 400], round: 36, bg: CREAM, ink: "#222222", html: () => {
    const looks = [["linen", 0], ["orchid", 1], ["murano", 0], ["cobalt", 1], ["jade", 1], ["zest", 0], ["dark", 1], ["matcha", 0], ["light", 0], ["espresso", 1], ["pitlane", 0], ["radar", 1]];
    const w = 206, gap = 16, h = 226;
    return claim(say("Twelve themes", "বারোটি থিম"), say("for day and night", "দিনের আর রাতের"), "left:64px;top:120px;font-size:72px;line-height:78px") +
      `<div style="position:absolute;left:700px;top:-150px;transform:rotate(-12deg);transform-origin:0 0">` + looks.map(([look, night], i) =>
        `<div style="${at((i % 4) * (w + gap), Math.floor(i / 4) * (h + gap))};width:${w}px;height:${h}px;overflow:hidden;border-radius:23px">${phone({screen: "store-cloud-" + look, w, ink: night ? "#fff" : "#222"})}</div>`).join("") + `</div>`;
  }},

  sides: {size: [1400, 440], round: 36, bg: LEMON, ink: "#2A272C", html: () => facet("media", "#F3CC05", {left: -760, top: -500}) +
    claim(say("Hold the logo,", "লোগো চেপে ধরুন,"), say("slide to a side", "যেদিকে খুশি টানুন"), "left:64px;top:140px;font-size:72px;line-height:78px") +
    `<div class="card" style="left:800px;top:44px;width:480px;height:440px"><img src="${pic("sides")}" style="width:480px;top:${-705 * 480 / 1233}px"></div>`},
  media: row(LEMON, "#2A272C", facet("media", "#F3CC05", {left: -760, top: -500}), [["media-download", 0, say("1 Paste a link", "১ লিংক দিন")], ["store-media", 1345, say("2 Pick the quality", "২ কোয়ালিটি ঠিক করুন")], ["media-queue", 0, say("3 Watch it download", "৩ ডাউনলোড দেখুন")]]),
  cloud: row(MINT, "#0B3B30", facet("cloud", "#7FC98E", {left: 120, top: -1000}), [["cloud-connect", 0, say("1 Connect Telegram", "১ টেলিগ্রাম যুক্ত করুন")], ["store-cloud-jade", 100, say("2 See your files", "২ ফাইল দেখুন")], ["cloud-backup", 962, say("3 Turn on backup", "৩ ব্যাকআপ চালু করুন")]]),
  files: row(BLUE, "#FFFFFF", facet("files", "#3A5AFF", {left: 60, top: -800}), [["files-browse", 0, say("Browse by kind", "ধরন অনুযায়ী ফাইল")], ["store-albums", 100, say("Sorted into albums", "অ্যালবামে সাজানো")], ["files-freeup", 0, say("Free up space", "জায়গা খালি করুন")]]),
  hub: row(PINK, "#14151C", facet("hub", "#F79DB4", {left: -400, top: -900}), [["hub-running", 0, say("1 Start the hub", "১ হাব চালু করুন")], ["hub-page", 190, say("2 Type the code", "২ কোডটি লিখুন")], ["hub-share", 0, say("3 Share", "৩ শেয়ার করুন")]]),
  private: row(LIME, "#2D1238", facet("cloud", "#A2C46D", {left: 120, top: -1000}), [["store-safe", 496, say("The Safe", "সেফ")], ["app-lock", 560, say("App lock", "অ্যাপ লক")], ["privacy", 0, say("Privacy page", "গোপনীয়তার পাতা")]]),
  help: row(CREAM, "#222222", "", [["you", 0, say("Everything in You", "প্রোফাইলেই সব")], ["tips-walk", 0, say("Tips", "টিপস")], ["you-log", 1290, say("Troubleshooting log", "সমস্যার লগ")]]),
  install: row(INK, "#FFFFFF", "", [["tour-1", 740], ["tour-2", 740], ["tour-3", 740]], 470),

  // GitHub's preview for shared links, uploaded by hand (Settings › General › Social preview): not in the repository.
  // The logo and words keep clear of the 80 px border GitHub asks for; only the phones run past it.
  social: {size: [1280, 640], bg: INK, ink: "#FFFFFF", html: () => `<div style="position:absolute;left:652px;top:-1010px;width:1100px;height:900px">${wall(310, 24)}</div>
    <div style="${at(100, 120)}">${mark(116, "#fff")}</div><h1 style="left:98px;top:260px;font-size:118px;line-height:122px"><b>Qefto</b></h1>
    <h1 style="left:102px;top:408px;font-size:46px;line-height:58px;letter-spacing:-.02em">${say("Download it. Back it up.<br>Beam it to any screen.", "ডাউনলোড করুন। ব্যাকআপ রাখুন।<br>যেকোনো স্ক্রিনে দেখুন।")}</h1>`},
};
await draw("pages", scenes);
