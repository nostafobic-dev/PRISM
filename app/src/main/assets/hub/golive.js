// 2.1.1 (N-406): broadcasting from this browser. The hub's phone runs the broadcast and this page stands behind it: it
// asks the hub what the viewers want ("ask", held open until there's something) and sends just that: pieces of the chosen
// videos, or the computer's screen (screen.js). Closing the page ends it. Nothing here waits for a timer, since browsers
// slow a hidden tab's timers down; one answer brings the next question.
import {by,node,notify,busy,button,plainLink} from "./ui.js";
import {t} from "./lang.js";
import {ScreenShare,screenCodec} from "./screen.js";
import {createOnAir,cleanWord,wireEye} from "./onair.js";

const ENDINGS = new Set(["mp4","m4v","mov","mkv","webm","3gp","avi","ts","m2ts","mpg","mpeg","ogv","wmv","flv"]);
const isVideo = file => file.type.startsWith("video/") || (!file.type.startsWith("audio/") && ENDINGS.has(file.name.split(".").pop().toLowerCase()));
const MOST = 2000;
/** One part of a long list, well under what the hub takes at once. */
const PART = 90 * 1024;
/** Pieces on their way at once: enough to keep a fast Wi-Fi busy, few enough to leave the page its other connections. */
const AT_ONCE = 2;
const pause = ms => new Promise(done => setTimeout(done, ms));

export function createGoLive(api) {
  /** This page's broadcast: {id, title, word, watching, watched, files, about, share}; null without one. */
  let mine = null, kind = "videos", codec = null, self = null, elsewhere = null, secureOffered = false;
  /** Ended here: the hub's list may still have them for a moment. */
  const over = new Set();
  const panel = by("golive"), form = by("golive-form"), title = by("golive-title"), word = by("golive-word"), files = by("golive-files"), go = by("golive-go");
  const computer = !/Android|iPhone|iPad|Mobile/.test(navigator.userAgent) && !(/Macintosh/.test(navigator.userAgent) && navigator.maxTouchPoints > 1);
  // Known before the tap: a browser lets a page ask for the screen only right after it.
  if (window.isSecureContext && computer) screenCodec().then(found => { codec = found; paint(); });

  /** Its password and its videos while it's on. */
  const onair = createOnAir({lock, take, choose: () => files.click(), stop: () => stop()});

  const standard = () => kind === "screen" ? t("{}'s screen", self?.name || t("A device")) : t("{}'s videos", self?.name || t("A device"));

  function paint() {
    const on = mine || elsewhere, card = by("onair");
    by("golive-kind").hidden = !computer;
    panel.hidden = !!on || !self; card.hidden = !on;
    for (const one of by("golive-kind").children) one.setAttribute("aria-pressed", String(one.dataset.kind === kind));
    const screen = kind === "screen", can = !screen || (window.isSecureContext && !!codec);
    form.hidden = !can; by("golive-cant").hidden = can;
    if (!can) cant();
    title.placeholder = standard();
    by("golive-plain").hidden = !(plainLink() && word.value);
    by("golive-about").textContent = screen ? t("The browser asks which screen or window to share.")
      : computer ? t("Videos play from this computer, through the hub, while this page is open.") : t("Videos play from this device, through the hub, while this page is open.");
    if (!go.dataset.working) go.textContent = screen ? t("Share this screen") : t("Choose videos");
    onair.paint(mine);
    if (!on) return;
    const count = mine ? mine.files?.size : on.count, viewers = on.watching === 1 ? t("1 viewer") : t("{} viewers", on.watching || 0), videos = count === 1 ? t("1 video") : t("{} videos", count);
    by("onair-title").textContent = on.title;
    by("onair-live").hidden = !on.screen; by("onair-dot").hidden = !!on.screen; by("onair-lock").hidden = !!mine || !on.locked;
    by("onair-count").textContent = on.screen ? viewers : videos + " · " + viewers;
    by("onair-note").textContent = mine ? t("Keep this page open: closing it ends the broadcast.") : t("It runs in another tab of this browser.");
  }

  /** Why this browser can't share its screen from here, and what to do about it. */
  function cant() {
    const say = by("golive-cant");
    if (window.isSecureContext) { say.textContent = t("This browser can't share a screen. Chrome, Edge and Brave can."); return; }
    const mark = "\u0001", address = "https://" + location.host;
    const [before, after] = (secureOffered ? t("Browsers share a screen only over https. Open {} on this computer.", mark)
      : t("Browsers share a screen only over https. On the hub's phone, turn on “Let browsers use https://” in Hub › Browser setup, then open {} on this computer.", mark)).split(mark);
    if (say.dataset.said === before) return;
    say.dataset.said = before;
    const link = node("a", address); link.href = address + "/"; link.target = "_blank"; link.rel = "noopener";
    say.replaceChildren(before, link, after);
  }

  const facts = file => ({name: file.name, size: file.size, mime: file.type, modified: file.lastModified});
  /** The list in parts the hub takes. */
  function parts(list) {
    const all = [[]]; let size = 0;
    for (const file of list) {
      const weight = JSON.stringify(facts(file)).length * 3;
      if (size && size + weight > PART * 3) { all.push([]); size = 0; }
      all[all.length - 1].push(file); size += weight;
    }
    return all;
  }

  function begin(cast) {
    mine = cast; paint();
    by("casts").hidden = !by("casts").querySelector(".cast"); by("onair-stop").focus({preventScroll: true});
    // What went wrong before is settled now.
    notify("");
    void follow(cast);
  }
  async function shareVideos(chosen) {
    const videos = chosen.filter(isVideo);
    if (!videos.length) throw Error(t("Choose at least one video."));
    if (videos.length > MOST) throw Error(t("A broadcast can hold up to {} files.", MOST));
    const called = title.value.trim() || standard(), secret = cleanWord(word.value), [first, ...rest] = parts(videos);
    const answer = await api.action("page", {title: called, password: secret, files: first.map(facts)});
    const cast = {id: answer.id, title: called, word: secret, watching: 0, watched: {}, files: new Map(), about: new Map(), sending: new Set(), line: []};
    keep(cast, first, answer.items);
    begin(cast);
    await put(cast, rest);
  }
  const keep = (cast, part, ids) => part.forEach((file, i) => { if (ids[i]) cast.files.set(ids[i], file); });
  /** Puts more videos, in [parts], on the broadcast that's on; how many it didn't have yet. */
  async function put(cast, parts) {
    const before = cast.files.size;
    onair.adding(true);
    try {
      for (const part of parts) {
        const {items} = await api.action("pageAdd", {cast: cast.id, files: part.map(facts)});
        if (mine !== cast) return 0;
        keep(cast, part, items); paint();
      }
    } finally { onair.adding(false); if (mine === cast) void describe(cast); }
    return cast.files.size - before;
  }
  /** 2.2.1: more videos while it's on. */
  async function addVideos(chosen) {
    const cast = mine, videos = chosen.filter(isVideo);
    if (!videos.length) throw Error(t("Choose at least one video."));
    const fresh = await put(cast, parts(videos));
    if (mine === cast) notify(fresh === 0 ? t("Those videos are already in the broadcast") : fresh === 1 ? t("Added 1 video. Viewers see it in a moment") : t("Added {} videos. Viewers see them in a moment", fresh));
  }
  /** 2.2.1: takes videos out; the others play on. */
  async function take(ids) {
    const cast = mine; if (!cast) return;
    await api.action("pageTake", {cast: cast.id, ids});
    for (const id of ids) { cast.files.delete(id); cast.about.delete(id); }
    if (mine === cast) paint();
  }
  /** 2.2.1: another password while it's on, or with "" none. Who's watching stays. */
  async function lock(secret) {
    const cast = mine; if (!cast) return;
    await api.action("pageLock", {cast: cast.id, password: secret}); cast.word = secret;
  }
  async function shareScreen() {
    const share = await ScreenShare.ask(codec);
    if (!share) return;
    try {
      const called = title.value.trim() || standard(), secret = cleanWord(word.value);
      const answer = await api.action("page", {title: called, password: secret, screen: {audio: share.sound}});
      const cast = {id: answer.id, title: called, word: secret, watching: 0, screen: true, share};
      share.start(body => send(cast, "frames", body), why => { if (mine === cast) void stop(why); });
      begin(cast);
    } catch (error) { share.stop(); throw error; }
  }

  const post = (cast, path, body, type) => api.request("/api/page/" + encodeURIComponent(cast.id) + "/" + path + (document.hidden ? "?hidden=1" : ""),
    {method: "POST", headers: {"Content-Type": type}, body});
  const send = (cast, path, body) => post(cast, path, body, "application/octet-stream");

  /** What the hub wants of this page, one question after another until the broadcast is over. */
  async function follow(cast) {
    let misses = 0;
    while (mine === cast) {
      let told;
      try {
        told = await post(cast, "ask", JSON.stringify({watching: misses ? -1 : cast.watching, watched: cast.watched, on: !!cast.share?.on}), "application/json"); misses = 0;
      } catch (error) {
        if (mine !== cast) return;
        if ([401, 404, 410].includes(error.status)) { ended(cast); notify(t("Your broadcast ended."), true); return; }
        // The answer that was lost may have asked for a key frame.
        cast.share?.key(); await pause(Math.min(4000, 400 * ++misses)); continue;
      }
      if (mine !== cast) return;
      if (told.watching !== cast.watching || JSON.stringify(told.watched) !== JSON.stringify(cast.watched)) { cast.watching = told.watching; cast.watched = told.watched; paint(); }
      cast.share?.told(told.on, told.key);
      for (const piece of told.pieces) if (!cast.sending.has(piece.ask)) { cast.sending.add(piece.ask); cast.line.push(piece); }
      if (!cast.share) for (let i = cast.busy || 0; i < AT_ONCE; i++) void give(cast);
    }
  }
  /** Sends the pieces in line, one after another. */
  async function give(cast) {
    cast.busy = (cast.busy || 0) + 1;
    try {
      for (let piece; mine === cast && (piece = cast.line.shift());) {
        const file = cast.files.get(piece.id);
        try {
          let data = null;
          if (file) { try { data = await file.slice(piece.at, piece.at + piece.size).arrayBuffer(); } catch { data = null; } }
          if (data?.byteLength === piece.size) await send(cast, "piece/" + piece.ask, data);
          else if (file) await lost(cast, piece.id, file.name);
        } catch { /* the hub asks for it again */ } finally { cast.sending.delete(piece.ask); }
      }
    } finally { cast.busy--; }
  }
  /** A video moved, changed or deleted since it was chosen: the browser won't read it any more. */
  async function lost(cast, id, name) {
    cast.files.delete(id); cast.about.delete(id); paint();
    notify(t("{} can't be read any more, so it left the broadcast.", name), true);
    await api.action("pageTake", {cast: cast.id, id});
  }

  /** How long each video is, and a small picture of it, made here one by one; the viewers see them as they come. */
  async function describe(cast) {
    // One at a time; videos added meanwhile are in the same list, so whoever goes through it comes to them.
    if (cast.describing) return;
    cast.describing = true;
    try {
      for (const [id, file] of cast.files) {
        if (mine !== cast) return;
        if (cast.about.has(id)) continue;
        cast.about.set(id, {});
        const about = await look(file).catch(() => null);
        if (!about || mine !== cast || !cast.files.has(id)) continue;
        const told = await api.action("pageAbout", {cast: cast.id, id, ...about}).catch(() => null);
        if (told && cast.files.has(id)) { cast.about.set(id, {durationMs: about.durationMs, picture: !!about.picture}); if (mine === cast) onair.learned(id); }
      }
    } finally { cast.describing = false; }
  }
  async function look(file) {
    // Its address stands for a video or for nothing said, whatever the file calls itself: never for a page.
    const type = file.type.startsWith("video/") ? file.type : "";
    const video = node("video"), url = URL.createObjectURL(new Blob([file], {type}));
    const come = event => new Promise((good, bad) => {
      const timer = setTimeout(() => bad(Error("slow")), 8000);
      video.addEventListener(event, () => { clearTimeout(timer); good(); }, {once: true}); video.addEventListener("error", () => { clearTimeout(timer); bad(Error("unplayable")); }, {once: true});
    });
    try {
      video.muted = true; video.preload = "auto"; const loaded = come("loadeddata"); video.src = url; await loaded;
      const long = Number.isFinite(video.duration) ? video.duration : 0, seen = come("seeked"); video.currentTime = Math.min(long / 5, 20); await seen;
      const about = {durationMs: Math.round(long * 1000)}, w = video.videoWidth, h = video.videoHeight;
      if (!w) return about;
      const canvas = node("canvas"), scale = Math.min(1, 320 / Math.max(w, h)); canvas.width = Math.round(w * scale); canvas.height = Math.round(h * scale);
      canvas.getContext("2d").drawImage(video, 0, 0, canvas.width, canvas.height);
      const jpeg = canvas.toDataURL("image/jpeg", .7);
      return {...about, wide: w > h, ...(jpeg.startsWith("data:image/jpeg") ? {picture: jpeg.slice(jpeg.indexOf(",") + 1)} : {})};
    } finally { video.removeAttribute("src"); video.load(); URL.revokeObjectURL(url); }
  }

  function ended(cast) {
    over.add(cast.id); cast.share?.stop();
    if (mine === cast) { mine = null; title.value = ""; word.value = ""; }
    paint();
  }
  async function stop(why = "") {
    const cast = mine || elsewhere; if (!cast) return;
    const here = document.activeElement === by("onair-stop") || !!mine;
    ended(cast); elsewhere = null; paint(); if (here && !form.hidden) go.focus({preventScroll: true});
    await api.action("pageEnd", {cast: cast.id}).catch(error => { if (error.status !== 410) throw error; });
    notify(why || t("Broadcast stopped"), !!why);
  }

  for (const one of by("golive-kind").children) one.addEventListener("click", () => { kind = one.dataset.kind; paint(); });
  word.addEventListener("input", paint);
  wireEye(by("golive-show"), word);
  form.addEventListener("submit", event => { event.preventDefault(); if (kind === "screen") void busy(go, shareScreen); else files.click(); });
  files.addEventListener("change", () => { const chosen = [...files.files]; files.value = ""; if (chosen.length) void (mine ? busy(by("videos-add"), () => addVideos(chosen)) : busy(go, () => shareVideos(chosen))); });
  by("onair-stop").addEventListener("click", () => void busy(by("onair-stop"), () => stop()));
  addEventListener("beforeunload", event => { if (mine) { event.preventDefault(); event.returnValue = ""; } });
  addEventListener("pagehide", () => {
    if (mine) fetch("/api/action", {method: "POST", keepalive: true, credentials: "same-origin", headers: {"Content-Type": "application/json", "X-QEFTO": "1"}, body: JSON.stringify({op: "pageEnd", cast: mine.id})}).catch(() => {});
  });

  return {
    /** Whether leaving this page would end a broadcast. */
    live: () => !!mine,
    /** Back to the Broadcast page from its videos'. */
    home: () => onair.home(),
    /** Whether this browser broadcasts, here or in another tab. */
    on: () => !!(mine || elsewhere),
    render(state) {
      self = state.self; secureOffered = !!state.https;
      const other = (state.casts || []).find(cast => String(cast.by) === String(self.id) && !cast.address && !over.has(cast.id) && cast.id !== mine?.id);
      elsewhere = mine || !other ? null : {id: other.id, title: other.title, locked: other.locked, watching: other.watching, count: other.files, screen: other.screen};
      paint();
    },
    /** The session is over: so is what ran on it. */
    reset() { if (mine) ended(mine); elsewhere = null; self = null; title.value = ""; word.value = ""; paint(); },
  };
}
