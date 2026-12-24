// The store listing's pictures (F-Droid, and any other store): a claim, a phone with the app's real screen, and one piece
// of that screen lifted out. Each background is a colour of the theme on the screen, and behind the phone stands the
// logo's piece for that side (Media top, Hub right, Cloud bottom, Files left), as in the app's sides menu.
//
//   QEFTO_README_SHOTS=1 ./gradlew … :app:testDebugUnitTest --tests '*ReadmeShotsTest.store*' --rerun
//   node tools/readme/hub-page.mjs store   → the browser's page, with the pairing code the phone shows
//   node tools/readme/store.mjs            → app/build/store/*.png at twice the size
//   python3 tools/readme/store.py          → fastlane/metadata/android/en-US/images
//
// In Bangla: the same with QEFTO_SHOTS_LANG=bn before each (store.py takes "bn" instead) → fastlane/metadata/android/bn-BD/images
import {at, claim, draw, facet, lift, mark, phone, pic, say, scale, wall} from "./draw.mjs";

const [W, H] = [1080, 1920];
// What is lifted out, in a raw picture's pixels: measure again when a screen changes.
const MEDIA = [48, 1384, 1137, 664], ART = [84, 540, 1064, 1060], ALBUM = [48, 612, 550, 516], PIN = [48, 543, 1137, 324], CODE = [66, 1842, 1096, 210];
const PW = 820, K = scale(PW), TOP = 408;                           // the phone most pictures use
const straight = at((W - PW) / 2, TOP);
/** Where raw line [y] of the straight phone's screen is on the picture. */
const line = (y, w = PW, top = TOP) => top + w * (0.0155 + 0.0065) + y * scale(w);


const scenes = {
  1: {bg: "#171A1E", ink: "#FFFFFF", html: () => {
    return wall(404, 28) + `
      <div style="${at(80, 104)}">${mark(112, "#fff")}</div>${claim(say("Four tools", "চারটি দরকারি টুল"), say("in one free app", "এক ফ্রি অ্যাপে"), "top:244px")}`;
  }},
  2: {bg: "#FCDA25", ink: "#2A272C", html: () => facet("media", "#F3CC05", {left: -830, top: 40}) + claim(say("Paste a link,", "লিংক দিন,"), say("keep the video", "ভিডিও রেখে দিন")) +
    phone({screen: "store-media", w: PW, ink: "#2A272C", style: straight}) +
    lift({screen: "store-media", part: MEDIA, k: K, grow: 1.17, top: line(MEDIA[1]) - 14, line: "rgba(42,39,44,.10)", fill: "#FFFEF8", more: 16})},
  3: {bg: "#DCA997", ink: "#4A0F0C", html: () => {
    const w = 716, k = scale(w), top = 424;
    return facet("media", "#D19A86", {left: -830, top: 40}) + claim(say("Keep listening", "স্ক্রিন বন্ধ,"), say("with the screen off", "তবু গান চলবে")) +
      phone({screen: "store-player", w, ink: "#481B17", style: at((W - w) / 2, top)}) +
      lift({screen: "store-player", part: ART, k, grow: 1.3, top: line(ART[1], w, top) - 70, round: 96, line: "rgba(74,15,12,.06)"});
  }},
  4: {bg: "#92D69F", ink: "#0B3B30", html: () => facet("cloud", "#7FC98E", {left: -130, top: -560}) + claim(say("Encrypted backup", "এনক্রিপ্ট করা ব্যাকআপ"), say("to your Telegram", "নিজের টেলিগ্রামে"), say("", "font-size:88px")) +
    phone({screen: "store-cloud-jade", w: PW, ink: "#F8F3E8", style: straight}) +
    lift({screen: "store-cloud-jade", part: [47, 600, 1139, 752], k: K, grow: 1.17, top: line(600) - 24, line: "rgba(248,243,232,.16)"})},
  5: {bg: "#2346FF", ink: "#FFFFFF", html: () => facet("files", "#3A5AFF", {left: -60, top: 100}) + claim(say("Photos sorted", "ছবি গুছিয়ে যায়"), say("right on your phone", "আপনার ফোনেই")) +
    phone({screen: "store-albums", w: PW, ink: "#222222", style: straight}) +
    lift({screen: "store-albums", part: ALBUM, k: K, grow: 1.3, left: 84, top: line(ALBUM[1]) - 62, line: "rgba(34,34,34,.08)"})},
  6: {bg: "#B1D180", ink: "#2D1238", html: () => facet("cloud", "#A2C46D", {left: -130, top: -560}) + claim(say("A second lock", "বাড়তি এক লক"), say("for private files", "গোপন ফাইলের জন্য")) +
    phone({screen: "store-safe", w: PW, ink: "#F6F1FC", style: straight}) +
    lift({screen: "store-safe", part: PIN, k: K, grow: 1.17, top: line(PIN[1]) - 34, line: "rgba(246,241,252,.16)", fill: "#35203D", more: 22})},
  7: {bg: "#FFB1C5", ink: "#14151C", html: () => facet("hub", "#F79DB4", {left: -1000, top: -300}) + claim(say("Share nearby", "কাছেই শেয়ার,"), say("with just a browser", "লাগবে শুধু ব্রাউজার")) +
    `<div class="browser"><div class="tabs"><i></i><i></i><i></i><span>qefto.local:31125</span></div><img src="${pic("store-hub-page")}"></div>` +
    phone({screen: "store-hub-code", w: 540, ink: "#F0EDF1", style: at(84, 968)}) +
    lift({screen: "store-hub-code", part: CODE, k: scale(540), grow: 1.955, left: 100, top: 1668, round: 72, line: "rgba(240,237,241,.18)", fill: "#1F1F25"})},
  8: {bg: "#F5EFE3", ink: "#222222", html: () => {
    const looks = [["light", 0], ["jade", 1], ["zest", 0], ["orchid", 1], ["cobalt", 1], ["linen", 0], ["espresso", 1], ["matcha", 0], ["murano", 0], ["radar", 1], ["pitlane", 0], ["dark", 1]];
    const w = 316, gap = 26, h = 686;
    // Three columns of four, each column starting a little lower than the last.
    return claim(say("Twelve themes", "বারোটি থিম"), say("for day and night", "দিনের আর রাতের")) + looks.map(([look, night], i) => {
      const col = i % 3, row = Math.floor(i / 3);
      return `<div style="${at(40 + col * (w + gap), 400 + row * 366)};width:${w}px;height:${row === 3 ? h : 340}px;overflow:hidden;border-radius:34px 34px ${row === 3 ? "0 0" : "34px 34px"}">${phone({screen: "store-cloud-" + look, w, ink: night ? "#fff" : "#222"})}</div>`;
    }).join("");
  }},
  // The wide banner over the listing.
  feature: {size: [1024, 500], bg: "#171A1E", ink: "#FFFFFF", html: () => `<div style="position:absolute;left:500px;top:-930px;width:900px;height:900px">${wall(232, 18)}</div>
    <div style="${at(56, 92)}">${mark(84, "#fff")}</div><h1 style="left:56px;top:196px;font-size:84px;line-height:88px"><b>Qefto</b></h1>
    <h1 style="left:58px;top:304px;font-size:${say(36, 31)}px;line-height:46px;letter-spacing:-.015em">${say("Save it, back it up,<br>share it nearby", "ডাউনলোড করুন, ব্যাকআপ রাখুন,<br>কাছেই শেয়ার করুন")}</h1>`},
};

for (const s of Object.values(scenes)) s.size ??= [W, H];
await draw("store", scenes);
