// QEFTO broadcast player: file library, a full media player (audit F-11), the live screen (N-28) and, since beta69, a
// watch party that plays live. Only browsers paired with the hub can watch (beta69, owner: connect first, then watch).
import {LiveScreen, liveSupported} from "/live.js";
import {followTheme} from "/theme.js";
import {t as say, num, told, spoken} from "/lang.js";

const by = id => document.getElementById(id);
const id = decodeURIComponent(location.pathname.split("/")[2] || "");
const base = "/api/b/" + encodeURIComponent(id);
const store = (() => { try { return window.sessionStorage; } catch { return null; } })();
const local = (() => { try { return window.localStorage; } catch { return null; } })();
const reduced = matchMedia("(prefers-reduced-motion: reduce)").matches;
const touch = matchMedia("(hover: none)").matches;

let state = null, items = [], folder = "", view = local?.getItem("qefto-view") || "grid", sortBy = "name", query = "";
let queue = [], index = -1, shuffle = false, loop = false;
let media = by("video"), wakeLock = null, sleepTimer = null, fadeTimer = null, sleepAtEnd = false, sleepUntil = 0, pollTimer = null;
let party = null, partyAt = 0;
let live = null, liveMode = false;
let volume = Number(local?.getItem("qefto-volume") ?? 1), muted = false, speed = 1;

// ---------- network ----------
async function api(path, options = {}) {
  const method = options.method || "GET";
  const headers = new Headers(options.headers);
  if (method !== "GET") { headers.set("X-QEFTO", "1"); headers.set("Content-Type", "application/json"); }
  const response = await fetch(base + path, {method, headers, body: options.body, cache: "no-store", credentials: "same-origin", redirect: "error"});
  followTheme(response);
  let data = {};
  try { data = await response.json(); } catch {}
  if (!response.ok) { const error = Error(told(data.error) || say("The host did not answer.")); error.status = response.status; throw error; }
  return data;
}

// ---------- small helpers ----------
const fmtSize = n => { if (!(n >= 0)) return ""; const u = ["B", "KB", "MB", "GB"]; let i = 0; while (n >= 1024 && i < 3) { n /= 1024; i++; } return num(n >= 10 || i === 0 ? Math.round(n) : n.toFixed(1)) + " " + u[i]; };
const clock = at => num(new Date(at).toLocaleTimeString([], {hour: "numeric", minute: "2-digit"}));
const fmtTime = s => { if (!isFinite(s) || s < 0) s = 0; s = Math.floor(s); const h = Math.floor(s / 3600), m = Math.floor(s % 3600 / 60), x = String(s % 60).padStart(2, "0"); return num(h ? h + ":" + String(m).padStart(2, "0") + ":" + x : m + ":" + x); };
by("time").textContent = by("duration").textContent = by("hover-time").textContent = fmtTime(0); by("speed-label").textContent = num(1) + "×";
const ext = name => (name.split(".").pop() || "").toLowerCase();
const icon = (name, cls = "") => { const s = document.createElementNS("http://www.w3.org/2000/svg", "svg"); if (cls) s.setAttribute("class", cls); const u = document.createElementNS("http://www.w3.org/2000/svg", "use"); u.setAttribute("href", "#i-" + name); s.append(u); return s; };
const setIcon = (button, name) => button.querySelector("use")?.setAttribute("href", "#i-" + name);
const el = (tag, cls, text) => { const e = document.createElement(tag); if (cls) e.className = cls; if (text != null) e.textContent = text; return e; };
const thumbUrl = item => base + "/thumb/" + encodeURIComponent(item.id);
const overlayRoot = () => document.fullscreenElement || document.webkitFullscreenElement || document.body;

// ---------- screens ----------
function show(name) { for (const screen of ["loading", "locked", "ended", "room"]) by(screen).hidden = screen !== name; }
function toast(text, iconName) {
  const t = by("toast");
  overlayRoot().append(t);
  t.replaceChildren(); if (iconName) t.append(icon(iconName)); t.append(document.createTextNode(text));
  t.classList.remove("out"); t.hidden = false;
  clearTimeout(toast.timer); clearTimeout(toast.hide);
  toast.timer = setTimeout(() => { t.classList.add("out"); toast.hide = setTimeout(() => { t.hidden = true; }, 300); }, 3200);
}
/**
 * The end screen. beta53 (owner: Try again went round in a loop once a broadcast was over): [retry] is a label only
 * where trying again can help (the host couldn't be reached, or you left or were removed from a broadcast that's
 * still on); a finished broadcast offers Exit alone.
 */
function ended(text, title, retry = "") {
  stopPolling(); pause(); stopLive(); stopPrep(); show("ended");
  by("ended-title").textContent = title || (liveMode ? say("Screen sharing ended") : say("Broadcast ended"));
  by("ended-text").textContent = text || say("The host stopped this broadcast or removed you.");
  by("retry").hidden = !retry; by("retry").textContent = retry || say("Try again");
  by("exit").hidden = false; by("to-hub").hidden = true;
  by("leave").hidden = true; by("viewer").hidden = true; by("subtitle").hidden = true;
}
/** Leaves the page: back to where the link was opened, else closes the tab, else says it can be closed. */
function exitPage() {
  stopPolling(); pause(); stopLive();
  if (history.length > 1) history.back(); else window.close();
  setTimeout(() => {
    show("ended");
    by("ended-title").textContent = say("All done");
    by("ended-text").textContent = say("You can close this tab.");
    by("retry").hidden = true; by("exit").hidden = true;
  }, 450);
}

/** beta69: broadcasts are for browsers paired with the hub; others are sent to pair first on the hub page. */
function pairFirst(text) {
  ended(text || say("Broadcasts play on devices paired with the hub. Open the hub page, pair with the code shown on the phone, then open Broadcast there."),
    say("Pair this browser first"));
  by("exit").hidden = true; by("to-hub").hidden = false;
}

// 2.1.1 (N-404): what a right password gave this tab for this broadcast, so a reload doesn't ask again.
const passKey = "qefto-pass-" + id;
const join = (password = "") => api("/join", {method: "POST", body: JSON.stringify(password ? {password} : {pass: store?.getItem(passKey) || ""})});
/**
 * N-404: a broadcast of another device than the hub's phone is on that device. The hub's page sent this browser with a
 * ticket ("t") and its own address ("h"), to go back to; both leave the address bar at once.
 */
let hubPage = store?.getItem("qefto-hub-page") || "";
async function arrive() {
  const hash = new URLSearchParams(location.hash.slice(1)), ticket = hash.get("t");
  if (!ticket) return;
  history.replaceState(null, "", location.pathname + location.search);
  try { const from = new URL(hash.get("h") || ""); if (/^https?:$/.test(from.protocol)) { hubPage = from.origin + "/"; store?.setItem("qefto-hub-page", hubPage); } } catch {}
  const answer = await fetch("/api/ticket", {method: "POST", headers: {"X-QEFTO": "1", "Content-Type": "application/json"}, body: JSON.stringify({ticket}), cache: "no-store", credentials: "same-origin", redirect: "error"});
  if (!answer.ok) { const data = await answer.json().catch(() => ({})), error = Error(told(data.error) || say("The host did not answer.")); error.status = answer.status === 403 ? 401 : answer.status; throw error; }
}
async function boot() {
  show("loading");
  if (!/^[A-Za-z0-9_-]{8,40}$/.test(id)) return ended(say("This isn't a Qefto broadcast page."), say("Not a broadcast"));
  // Joining is the browser's pairing: no code to type. Opening the page again keeps this browser's one place.
  try { await arrive(); enter(await join()); } catch (e) { refused(e); }
}
/** Asks for the password; [error]: why the last one didn't do. */
function askWord(error = "") {
  show("locked");
  const word = by("word"), note = by("word-error");
  word.value = ""; note.textContent = error; note.hidden = !error; word.setAttribute("aria-invalid", String(!!error));
  by("word-plain").hidden = location.protocol !== "http:";
  word.focus();
}
by("locked-form").addEventListener("submit", async e => {
  e.preventDefault();
  const word = by("word").value, go = by("word-go");
  if (!word.trim() || go.disabled) return;
  go.disabled = true;
  try { enter(await join(word)); } catch (why) {
    if (why.status === 412 || why.status === 429) askWord(why.message); else refused(why);
  } finally { go.disabled = false; }
});
by("word-show").addEventListener("click", () => {
  const word = by("word"), shown = word.type === "password";
  word.type = shown ? "text" : "password"; by("word-show").setAttribute("aria-pressed", String(shown));
  by("word-show").setAttribute("aria-label", shown ? say("Hide the password") : say("Show the password")); word.focus();
});
by("word-exit").addEventListener("click", exitPage);
/** Why this browser can't join; [unpaired]: what to say when it isn't paired. */
function refused(e, unpaired) {
  if (e.status === 412) {
    store?.removeItem(passKey);
    api("/info").then(info => { by("locked-title").textContent = info.title || say("Broadcast"); }).catch(() => {});
    return askWord();
  }
  if (e.status === 401 && hubPage) {
    ended(say("Open the hub's page again and tap Watch there."), say("That way in is over"));
    by("exit").hidden = true; by("to-hub").hidden = false; return;
  }
  if (e.status === 401) return pairFirst(unpaired);
  if (e.status === 403) return ended(e.message, say("You were removed"));
  if (e.status === 404 || e.status === 410) return ended(say("The host stopped this broadcast."));
  if (e.status === 409) return ended(e.message, say("Broadcast full"), say("Try again"));
  return ended(e.status ? e.message : say("The host phone didn't answer. Check you're on the same Wi-Fi."), say("Can't reach the host"), say("Try again"));
}

by("retry").addEventListener("click", boot);
by("exit").addEventListener("click", exitPage);
by("leave").addEventListener("click", async () => {
  // 376: an answer still on its way found this browser gone from the broadcast and said "Pair this browser first".
  stopPolling();
  try { await api("/leave", {method: "POST", body: "{}"}); } catch {}
  ended(say("You left the broadcast."), say("You left"), say("Join again"));
});
by("brand").addEventListener("click", e => { e.preventDefault(); if (!by("room").hidden && !liveMode && !party) { folder = ""; query = ""; by("search").value = ""; render(); by("library").scrollIntoView({behavior: reduced ? "auto" : "smooth"}); } });

function enter(data) {
  state = data; items = data.items || [];
  if (data.pass) store?.setItem(passKey, data.pass);
  by("title").textContent = data.title;
  by("viewer-name").textContent = data.viewer; by("avatar").textContent = (data.viewer || "V").trim().charAt(0).toUpperCase();
  by("viewer").hidden = false; by("leave").hidden = false;
  show("room");
  if (data.screen) startLive(data);
  else {
    by("subtitle").textContent = countFiles(); by("subtitle").hidden = false;
    render(); applyParty(data.party || null);
  }
  startPolling();
}

/** Which run of polling is on: an answer to one that has stopped is dropped, and doesn't set it going again (376). */
let polling = 0;
/** Asks the hub now instead of at the next turn; done once its answer is in. */
let askNow = () => Promise.resolve();
function startPolling() {
  stopPolling();
  const mine = polling;
  const tick = async () => {
    try {
      const playing = liveMode ? "" : queue[index]?.id || "";
      const data = await api("/state?" + new URLSearchParams({...(playing && {watching: playing}), ...(document.hidden && {hidden: "1"})}));
      if (mine !== polling) return;
      if (liveMode && !data.screen?.live) return ended(say("The host stopped sharing their screen."));
      const changed = JSON.stringify(data.items) !== JSON.stringify(items);
      state = data; items = data.items || [];
      if (changed && !liveMode) { dropGone(); render(); }
      if (!liveMode) applyParty(data.party || null);
    } catch (e) {
      if (mine !== polling) return;
      // 376: its place is gone, not always its pairing: left in another tab it takes the place back and plays on, and one
      // the host removed is told so.
      if (e.status === 401) {
        try { await join(); } catch (why) {
          if (mine === polling) refused(why, say("This browser isn't paired with the hub any more, or the host ended its session. Pair again on the hub page."));
          return;
        }
        if (mine !== polling) return;
      }
      if (e.status === 410 || e.status === 404) return ended(say("The host stopped this broadcast."));
    }
    pollTimer = setTimeout(tick, party ? 1000 : document.hidden ? 15000 : 5000);
  };
  askNow = () => { clearTimeout(pollTimer); return mine === polling ? tick() : Promise.resolve(); };
  pollTimer = setTimeout(tick, party ? 1000 : 5000);
}
function stopPolling() { clearTimeout(pollTimer); polling++; }
/** 2.1.1 (N-400): the host took files out. They leave what plays next; the one that was playing closes, and says why. */
function dropGone() {
  const here = new Set(items.map(i => i.id)), playing = queue[index];
  queue = queue.filter(i => here.has(i.id));
  if (!playing) { by("subtitle").textContent = countFiles(); return; }
  if (here.has(playing.id)) { index = queue.findIndex(i => i.id === playing.id); if (!party) nowSub(playing); return; }
  stopPrep(); media.pause(); media.removeAttribute("src"); media.load();
  queue = []; index = -1;
  if (document.fullscreenElement) document.exitFullscreen().catch(() => {});
  by("theater").hidden = true; by("media-error").hidden = true; by("subtitle").textContent = countFiles();
  toast(say("The host took {} out of the broadcast.", playing.name), playing.audio ? "music" : "film");
}
function countFiles() { return items.length === 1 ? say("1 file") : say("{} files", items.length); }

// ---------- watch party: plays live, as the host plays it ----------
// beta69 (owner): "remove every control from the watch party player as it's playing live, just a live logo at the top
// right corner... still keep the seek bar so the user can see the time". In a party nothing here changes playback:
// LIVE at the top right, the time bar shows where the party is, and only sound, full screen and leaving remain.
function applyParty(next) {
  if (!next) {
    if (party) { leaveParty(); toast(say("The watch party ended."), "party"); }
    party = null; return;
  }
  const started = !party;
  party = next; partyAt = Date.now();
  if (started) enterParty();
  syncParty();
}
function enterParty() {
  stage.classList.add("party");
  by("library").hidden = true; by("theater").hidden = false;
  by("live-top").hidden = false; by("live-stats").textContent = "";
  closeMenu(); media.playbackRate = 1;
  // The lock screen and media keys can't pause or jump a party either.
  if ("mediaSession" in navigator) for (const action of ["play", "pause", "seekbackward", "seekforward", "previoustrack", "nexttrack", "seekto"])
    try { navigator.mediaSession.setActionHandler(action, null); } catch {}
  toast(say("Watch party: you're watching live with the host."), "party");
  wake();
}
function leaveParty() {
  stage.classList.remove("party");
  by("library").hidden = false; by("live-top").hidden = true; by("party-sound").hidden = true;
  media.playbackRate = speed; pause();
}
function partyPosition() { return (party.positionMs + (party.playing ? Date.now() - partyAt : 0)) / 1000; }
function syncParty() {
  if (!party) return;
  const item = items.find(i => i.id === party.item);
  if (!item) return;
  if (queue[index]?.id !== item.id) { queue = [item]; load(0); media.addEventListener("loadedmetadata", syncParty, {once: true}); return; }
  if (media.readyState < 1) return;
  const target = partyPosition(), drift = media.currentTime - target;
  if (Math.abs(drift) > (party.playing ? 1.5 : 0.4)) media.currentTime = Math.max(0, target);
  // Small drift is absorbed by playing 5 % faster or slower instead of jumping.
  media.playbackRate = party.playing && Math.abs(drift) > 0.25 && Math.abs(drift) <= 1.5 ? (drift > 0 ? 0.95 : 1.05) : 1;
  if (party.playing && media.paused) media.play().catch(() => {
    // Browsers only start sound after a tap: play muted, then one tap brings the sound.
    muted = true; applyVolume();
    media.play().then(() => { by("party-sound").hidden = false; }).catch(() => {});
  });
  if (!party.playing && !media.paused) media.pause();
}
by("party-sound").addEventListener("click", e => { e.stopPropagation(); muted = false; if (volume === 0) volume = .5; applyVolume(); by("party-sound").hidden = true; toast(say("Sound on"), "volume"); });

// ---------- library ----------
function visible() {
  let list;
  if (query) list = items.filter(i => (i.folder + "/" + i.name).toLowerCase().includes(query));
  else list = items.filter(i => i.folder === folder);
  const cmp = {
    name: (a, b) => a.name.localeCompare(b.name, undefined, {numeric: true, sensitivity: "base"}),
    date: (a, b) => (b.modified || 0) - (a.modified || 0),
    size: (a, b) => (b.size || 0) - (a.size || 0),
    type: (a, b) => ext(a.name).localeCompare(ext(b.name)) || a.name.localeCompare(b.name, undefined, {numeric: true}),
    length: (a, b) => (b.durationMs || 0) - (a.durationMs || 0),
  }[sortBy];
  return list.slice().sort(cmp);
}
function subfolders() {
  if (query) return [];
  const prefix = folder ? folder + "/" : "";
  const names = new Set();
  for (const item of items) if (item.folder.startsWith(prefix) && item.folder !== folder) names.add(item.folder.slice(prefix.length).split("/")[0]);
  return [...names].sort((a, b) => a.localeCompare(b, undefined, {numeric: true}));
}
function countIn(path) { return items.filter(i => i.folder === path || i.folder.startsWith(path + "/")).length; }

function render() {
  const crumbs = by("crumbs"); crumbs.replaceChildren();
  const parts = folder ? folder.split("/") : [];
  const add = (label, path, current) => {
    const b = el("button", "", label); b.type = "button";
    if (current) b.setAttribute("aria-current", "page");
    b.addEventListener("click", () => { folder = path; query = ""; by("search").value = ""; render(); });
    crumbs.append(b);
  };
  add(query ? say("Search results") : items.some(i => i.audio) ? say("All files") : say("All videos"), "", parts.length === 0);
  if (!query) parts.forEach((p, i) => { crumbs.append(el("span", "sep", "›")); add(p, parts.slice(0, i + 1).join("/"), i === parts.length - 1); });

  const target = by("files"); target.className = "files " + view; target.replaceChildren();
  let n = 0;
  for (const name of subfolders()) {
    const path = folder ? folder + "/" + name : name;
    const tile = el("button", "tile folder"); tile.type = "button"; tile.style.setProperty("--i", String(Math.min(n++, 24)));
    const thumb = el("div", "thumb"); const k = el("span", "kind"); k.append(icon("folder")); thumb.append(k);
    const text = el("div"); text.append(el("div", "name", name));
    const count = countIn(path); text.append(el("div", "meta", count === 1 ? say("1 file") : say("{} files", count)));
    tile.append(thumb, text);
    tile.addEventListener("click", () => { folder = path; render(); });
    target.append(tile);
  }
  const list = visible();
  for (const item of list) target.append(fileTile(item, list, n++));
  by("empty").hidden = target.childElementCount > 0;
  by("play-all").disabled = list.length === 0;
  by("sort").hidden = items.length < 2; by("sort-by").textContent = ORDERS[sortBy]; by("sort").setAttribute("aria-label", say("Sort by") + ": " + ORDERS[sortBy]);
  by("as-grid").setAttribute("aria-pressed", view === "grid"); by("as-list").setAttribute("aria-pressed", view === "list");
}

function resumeFraction(item) {
  const at = Number(store?.getItem(key(item)) || 0);
  return item.durationMs > 0 && at > 10 ? Math.min(1, at / (item.durationMs / 1000)) : 0;
}

function fileTile(item, list, n) {
  const tile = el("div", "tile"); tile.tabIndex = 0; tile.setAttribute("role", "button");
  tile.setAttribute("aria-label", item.audio ? say("Play song {}", item.name) : say("Play video {}", item.name));
  tile.style.setProperty("--i", String(Math.min(n, 24)));
  if (queue[index]?.id === item.id) tile.classList.add("playing");
  const thumb = el("div", "thumb");
  const glyph = el("span", "kind"); glyph.append(icon(item.audio ? "music" : "film"));
  const img = new Image(); img.alt = ""; img.loading = "lazy"; img.decoding = "async";
  img.addEventListener("load", () => { img.classList.add("ready"); glyph.remove(); }); img.addEventListener("error", () => img.remove());
  img.src = thumbUrl(item);
  const hover = el("div", "play-hover"); const ring = el("span"); ring.append(icon("play")); hover.append(ring);
  thumb.append(glyph, img, hover);
  if (item.durationMs > 0) thumb.append(el("span", "badge", fmtTime(item.durationMs / 1000)));
  if (item.subtitles) thumb.append(el("span", "badge cc", "CC"));
  const done = resumeFraction(item);
  if (done > 0) { const bar = el("div", "resume"); const fill = el("i"); fill.style.width = (done * 100) + "%"; bar.append(fill); thumb.append(bar); }
  const text = el("div");
  text.append(el("div", "name", item.name));
  text.append(el("div", "meta", [query && item.folder ? item.folder : "", fmtSize(item.size), ext(item.name).toUpperCase()].filter(Boolean).join(" · ")));
  tile.append(thumb, text, el("span", "dur", item.durationMs > 0 ? fmtTime(item.durationMs / 1000) : ""));
  const open = () => playList(list, list.indexOf(item));
  tile.addEventListener("click", open);
  tile.addEventListener("keydown", e => { if (e.key === "Enter" || e.key === " ") { e.preventDefault(); open(); } });
  return tile;
}

by("search").addEventListener("input", e => { query = e.target.value.trim().toLowerCase(); render(); });
const ORDERS = {name: say("Name"), date: say("Date added"), size: say("Size"), length: say("Length"), type: say("Type")};
by("sort").addEventListener("click", e => openMenu(e.currentTarget, [
  {title: say("Sort by")},
  ...Object.entries(ORDERS).map(([k, label]) => ({label, checked: sortBy === k, action: () => { sortBy = k; render(); by("sort").focus({preventScroll: true}); }})),
], {start: true}));
for (const [button, mode] of [["as-grid", "grid"], ["as-list", "list"]]) by(button).addEventListener("click", () => { view = mode; local?.setItem("qefto-view", mode); render(); });
by("play-all").addEventListener("click", () => playList(visible(), 0));

// ---------- menus ----------
let menuFor = null;
function openMenu(anchor, entries, options = {}) {
  const menu = by("menu");
  if (menuFor === anchor && !menu.hidden) return closeMenu();
  overlayRoot().append(menu);
  menu.replaceChildren();
  for (const entry of entries) {
    if (entry.title) { menu.append(el("div", "menu-title", entry.title)); continue; }
    if (entry.divider) { menu.append(el("hr")); continue; }
    const b = el("button"); b.type = "button";
    b.setAttribute("role", entry.checked != null ? "menuitemradio" : "menuitem");
    if (entry.checked != null) b.setAttribute("aria-checked", String(entry.checked));
    if (entry.icon) b.append(icon(entry.icon));
    b.append(el("span", "lbl", entry.label));
    if (entry.value) b.append(el("span", "val", entry.value));
    if (entry.checked != null) b.append(icon("check", "tick"));
    b.addEventListener("click", ev => { ev.stopPropagation(); closeMenu(); entry.action?.(); });
    menu.append(b);
  }
  menu.hidden = false; menuFor = anchor;
  // Its own size, not the one it has while it grows into place: it would stand on its button.
  const r = anchor.getBoundingClientRect(), m = {width: menu.offsetWidth, height: menu.offsetHeight};
  const left = Math.max(8, Math.min(innerWidth - m.width - 8, options.start ? r.left : r.right - m.width));
  const above = r.top - m.height - 8 > 8;
  const top = above ? r.top - m.height - 8 : Math.min(innerHeight - m.height - 8, r.bottom + 8);
  menu.style.left = left + "px"; menu.style.top = top + "px";
  menu.style.setProperty("--origin", (above ? "bottom " : "top ") + (options.start ? "left" : left + m.width - r.right < 20 ? "right" : "center"));
  menu.querySelector("button")?.focus({preventScroll: true});
  keepChrome(true);
}
function closeMenu() { by("menu").hidden = true; menuFor = null; keepChrome(false); }
document.addEventListener("pointerdown", e => { if (!by("menu").hidden && !e.target.closest("#menu") && !e.target.closest("[aria-haspopup]")) closeMenu(); }, true);

// ---------- player ----------
const stage = by("stage");
function playList(list, start) {
  if (!list.length) return;
  queue = list.slice();
  if (shuffle) { const first = queue.splice(start, 1)[0]; queue.sort(() => Math.random() - .5); queue.unshift(first); start = 0; }
  load(start);
}

function load(i) {
  if (i < 0 || i >= queue.length) return;
  savePosition();
  index = i;
  const item = queue[i];
  const audio = item.audio;
  const next = audio ? by("audio") : by("video");
  if (media !== next) { media.pause(); media.removeAttribute("src"); media.load(); }
  media = next;
  for (const t of [...media.querySelectorAll("track")]) t.remove();
  by("theater").hidden = false;
  stage.classList.toggle("audio", audio);
  stage.classList.add("paused");
  by("poster").hidden = !audio;
  by("media-error").hidden = true;
  by("now-title").textContent = item.name;
  nowSub(item);
  by("poster-title").textContent = item.name;
  by("poster-sub").textContent = [item.folder, ext(item.name).toUpperCase()].filter(Boolean).join(" · ");
  by("subtitle").textContent = say("Now playing · {}", item.name);
  artwork(item, audio);
  // The tracks menu is there for every video: a subtitle file can be loaded from this device even without one (beta10).
  by("captions").hidden = audio;
  for (const t of media.querySelectorAll("track")) { if (t.dataset.local) URL.revokeObjectURL(t.src); t.remove(); }
  by("pip").hidden = audio || !(document.pictureInPictureEnabled || by("video").webkitSupportsPresentationMode?.("picture-in-picture"));
  if (item.subtitles && !audio) {
    const track = document.createElement("track");
    track.kind = "subtitles"; track.label = say("Subtitles"); track.default = true; track.src = base + "/sub/" + encodeURIComponent(item.id);
    media.append(track);
    by("captions").setAttribute("aria-pressed", "true");
  }
  stopPrep(); tracks = null; audioTrack = -1; readTracks(item);
  media.src = base + "/file/" + encodeURIComponent(item.id);
  media.playbackRate = speed; applyVolume();
  media.loop = loop && queue.length === 1;
  const resume = Number(store?.getItem(key(item)) || 0);
  media.addEventListener("loadedmetadata", () => {
    if (!party && resume > 10 && resume < media.duration - 10) { media.currentTime = resume; toast(say("Resumed at {}", fmtTime(resume)), "play"); }
  }, {once: true});
  media.play().catch(() => {});
  sessionMetadata(item);
  render();
  wake();
  if (by("theater").getBoundingClientRect().top < 0 || by("theater").getBoundingClientRect().top > innerHeight * .5)
    by("theater").scrollIntoView({behavior: reduced ? "auto" : "smooth", block: "start"});
}

/** Where [item] is in what plays: "2 of 9", and its folder. */
function nowSub(item) { by("now-sub").textContent = say("{} of {}", index + 1, queue.length) + (item.folder ? " · " + item.folder : ""); }

/** Cover art: the poster for songs, and the page's ambient light tinted by it. */
function artwork(item, audio) {
  const img = by("art-img");
  img.hidden = true; by("art-glyph").hidden = false; by("poster-bg").style.backgroundImage = "";
  img.onload = () => {
    img.hidden = false; by("art-glyph").hidden = true;
    if (audio) by("poster-bg").style.backgroundImage = "url(\"" + img.src + "\")";
    tint(img);
  };
  img.onerror = () => { img.hidden = true; by("art-glyph").hidden = false; by("ambient").classList.remove("on"); };
  img.src = thumbUrl(item);
}
function tint(img) {
  try {
    const c = document.createElement("canvas"); c.width = c.height = 8;
    const g = c.getContext("2d", {willReadFrequently: true}); g.drawImage(img, 0, 0, 8, 8);
    const d = g.getImageData(0, 0, 8, 8).data; let r = 0, gg = 0, b = 0;
    for (let i = 0; i < d.length; i += 4) { r += d[i]; gg += d[i + 1]; b += d[i + 2]; }
    const n = d.length / 4; r = Math.round(r / n); gg = Math.round(gg / n); b = Math.round(b / n);
    const amb = by("ambient");
    amb.style.background = `radial-gradient(50% 45% at 30% 20%, rgba(${r},${gg},${b},.55), transparent 70%), radial-gradient(45% 40% at 80% 70%, rgba(${b},${r},${gg},.25), transparent 70%)`;
    amb.classList.add("on");
  } catch {}
}

const key = item => "qefto-pos:" + id + ":" + item.id;
function savePosition() {
  const item = queue[index];
  if (!item || !isFinite(media.currentTime) || liveMode) return;
  const near = media.duration && media.currentTime > media.duration - 10;
  store?.setItem(key(item), near ? "0" : String(Math.floor(media.currentTime)));
}

function playPause() {
  if (liveMode || party) return;
  if (!queue.length) return playList(visible(), 0);
  media.paused ? media.play().catch(() => {}) : media.pause();
  flash(media.paused ? "pause" : "play");
}
function pause() { media?.pause(); }
function skip(seconds) {
  if (liveMode || party || !isFinite(media.duration)) return;
  media.currentTime = Math.max(0, Math.min(media.duration, media.currentTime + seconds));
  wake();
}
function next() { if (party) return; if (index + 1 < queue.length) load(index + 1); else if (loop && queue.length) load(0); }
function prev() { if (party) return; if (media.currentTime > 4) media.currentTime = 0; else load(Math.max(0, index - 1)); }

function flash(name) {
  if (reduced) return;
  const f = by("flash"); setIcon(f, name);
  f.classList.remove("go"); void f.offsetWidth; f.classList.add("go");
}
// beta91 (owner: a "+10 seconds" text popped over the button): the skip buttons answer on their own. The arrow turns a
// quarter and springs back, and quick taps add up in the icon (10, 20, 30…) until you pause. Double taps on the picture
// keep their side flash, which counts up the same way.
const runs = {};
function run(name, change) {
  const r = runs[name] || (runs[name] = {total: 0, timer: 0});
  r.total += 10; change(r.total);
  clearTimeout(r.timer);
  r.timer = setTimeout(() => { r.total = 0; change(0); }, 900);
}
function skipButton(side) {
  if (liveMode || party) return;
  skip(side * 10);
  const button = by(side < 0 ? "back" : "ahead"), count = button.querySelector(".skip-count");
  run(side < 0 ? "back" : "ahead", total => {
    count.textContent = num(total || 10);
    if (!total) { button.classList.remove("turn"); return; }
    button.classList.remove("turn"); void button.offsetWidth; button.classList.add("turn");
    button.setAttribute("aria-label", side < 0 ? say("Back 10 seconds (J)") : say("Forward 10 seconds (L)"));
  });
}
function ripple(side) {
  const r = by(side < 0 ? "ripple-left" : "ripple-right");
  run(side < 0 ? "ripple-left" : "ripple-right", total => {
    if (total) r.querySelector("span").textContent = say("{} seconds", total);
  });
  r.classList.remove("go"); void r.offsetWidth; r.classList.add("go");
}

for (const element of [by("video"), by("audio")]) {
  element.addEventListener("play", () => { if (element === media) { stage.classList.remove("paused"); setIcon(by("play"), "pause"); by("play").setAttribute("aria-label", say("Pause (Space)")); keepAwake(true); wake(); } });
  element.addEventListener("pause", () => { if (element === media) { stage.classList.add("paused"); setIcon(by("play"), "play"); by("play").setAttribute("aria-label", say("Play (Space)")); keepAwake(false); savePosition(); wake(); } });
  element.addEventListener("timeupdate", () => { if (element === media) progress(); });
  element.addEventListener("progress", () => { if (element === media) buffered(); });
  element.addEventListener("waiting", () => { if (element === media) by("spinner").hidden = false; });
  element.addEventListener("playing", () => { if (element === media) by("spinner").hidden = true; });
  element.addEventListener("canplay", () => { if (element === media) by("spinner").hidden = true; });
  element.addEventListener("durationchange", () => { if (element === media) by("duration").textContent = fmtTime(media.duration); });
  element.addEventListener("ended", () => {
    if (element !== media) return;
    store?.setItem(key(queue[index]), "0");
    if (sleepAtEnd) { finishSleep(); return; }
    if (!media.loop) next();
  });
  element.addEventListener("error", () => {
    if (element !== media || !media.src) return;
    by("spinner").hidden = true;
    const item = queue[index];
    // A file the host has just taken out breaks off too: the hub is asked first, so it isn't blamed on the browser.
    askNow().then(() => { if (element === media && item && queue[index] === item) cannotPlay(item); });
  });
}
function cannotPlay(item) {
  by("media-error").textContent = ext(item?.name || "")
    ? say("This browser can't play {} files. Try Chrome or Safari, or ask the host to convert it to MP4 (video) or M4A (audio).", ext(item.name).toUpperCase())
    : say("This browser can't play this file. Try Chrome or Safari, or ask the host to convert it to MP4 (video) or M4A (audio).");
  by("media-error").hidden = false;
}

let lastSave = 0, dragging = false;
function progress() {
  const d = media.duration, t = media.currentTime;
  by("time").textContent = fmtTime(t);
  if (isFinite(d) && d > 0 && !dragging) paintSeek(t / d);
  if (Date.now() - lastSave > 5000) { lastSave = Date.now(); savePosition(); }
  if ("mediaSession" in navigator && isFinite(d)) try { navigator.mediaSession.setPositionState({duration: d, playbackRate: media.playbackRate, position: Math.min(t, d)}); } catch {}
}
function paintSeek(f) {
  f = Math.max(0, Math.min(1, f));
  by("played").style.width = (f * 100) + "%";
  by("knob").style.left = (f * 100) + "%";
  by("track").setAttribute("aria-valuenow", String(Math.round(f * 100)));
  by("track").setAttribute("aria-valuetext", fmtTime(f * (media.duration || 0)));
}
function buffered() {
  const d = media.duration; if (!isFinite(d) || !media.buffered.length) return;
  let end = 0;
  for (let i = 0; i < media.buffered.length; i++) if (media.buffered.start(i) <= media.currentTime + 1) end = Math.max(end, media.buffered.end(i));
  by("buffered").style.width = (end / d * 100) + "%";
}

// Seek track: drag anywhere, hover shows the time under the pointer.
const track = by("track"), hoverTime = by("hover-time");
const fraction = e => { const r = track.getBoundingClientRect(); return Math.max(0, Math.min(1, (e.clientX - r.left) / r.width)); };
track.addEventListener("pointerdown", e => {
  if (party || !isFinite(media.duration)) return;
  dragging = true; track.classList.add("dragging"); track.setPointerCapture(e.pointerId);
  paintSeek(fraction(e)); by("time").textContent = fmtTime(fraction(e) * media.duration); keepChrome(true);
});
track.addEventListener("pointermove", e => {
  if (party || !isFinite(media.duration)) return;
  const f = fraction(e);
  hoverTime.hidden = false; hoverTime.textContent = fmtTime(f * media.duration); hoverTime.style.left = (f * 100) + "%";
  if (dragging) { paintSeek(f); by("time").textContent = fmtTime(f * media.duration); }
});
track.addEventListener("pointerleave", () => { if (!dragging) hoverTime.hidden = true; });
const endDrag = e => {
  if (!dragging) return;
  dragging = false; track.classList.remove("dragging"); hoverTime.hidden = true;
  if (isFinite(media.duration)) media.currentTime = fraction(e) * media.duration;
  keepChrome(false); wake();
};
track.addEventListener("pointerup", endDrag); track.addEventListener("pointercancel", endDrag);
track.addEventListener("keydown", e => {
  if (party) return;
  const step = {ArrowLeft: -5, ArrowRight: 5, PageDown: -30, PageUp: 30}[e.key];
  if (step) { e.preventDefault(); e.stopPropagation(); skip(step); }
  if (e.key === "Home") { e.preventDefault(); media.currentTime = 0; }
  if (e.key === "End" && isFinite(media.duration)) { e.preventDefault(); media.currentTime = media.duration - 1; }
});

// Overlay controls: hide after a moment of stillness while playing; any movement brings them back.
let idleTimer = null, pinned = 0;
function wake() {
  stage.classList.remove("idle");
  clearTimeout(idleTimer);
  const playing = liveMode ? true : !media.paused;
  if (playing && !pinned && !stage.classList.contains("audio")) idleTimer = setTimeout(() => stage.classList.add("idle"), touch ? 3200 : 2600);
}
function keepChrome(on) { pinned = Math.max(0, pinned + (on ? 1 : -1)); wake(); }
stage.addEventListener("pointermove", e => { if (e.pointerType === "mouse") wake(); });
stage.addEventListener("pointerleave", e => { if (e.pointerType === "mouse" && (liveMode || !media.paused) && !pinned) stage.classList.add("idle"); });

// Taps on the picture: mouse click plays/pauses, double click goes full screen; touch tap shows/hides the controls,
// double tap on the left or right third skips 10 s.
let lastTap = 0, tapTimer = null;
stage.addEventListener("click", e => {
  if (e.target.closest(".controls, .seek, button, #media-error")) return;
  if (e.pointerType === "touch" || touch) {
    const r = stage.getBoundingClientRect(), x = (e.clientX - r.left) / r.width;
    const now = Date.now();
    if (now - lastTap < 300 && !liveMode && !party && !stage.classList.contains("audio")) {
      clearTimeout(tapTimer); lastTap = 0;
      if (x < 1 / 3) { skip(-10); ripple(-1); } else if (x > 2 / 3) { skip(10); ripple(1); } else playPause();
      return;
    }
    lastTap = now;
    tapTimer = setTimeout(() => { stage.classList.contains("idle") ? wake() : (liveMode || party || !media.paused) && stage.classList.add("idle"); }, 300);
    return;
  }
  if (party) { wake(); return; }
  if (!stage.classList.contains("audio")) playPause();
});
stage.addEventListener("dblclick", e => { if (!touch && !e.target.closest(".controls, .seek, button")) toggleFullscreen(); });

by("play").addEventListener("click", playPause);
by("back").addEventListener("click", () => skipButton(-1));
by("ahead").addEventListener("click", () => skipButton(1));
by("next").addEventListener("click", next);
by("prev").addEventListener("click", prev);

// Volume (remembered on this device).
function applyVolume() {
  media.volume = volume; media.muted = muted;
  live?.setVolume(volume, muted);
  const v = by("volume"); v.value = String(volume); v.style.setProperty("--fill", (muted ? 0 : volume * 100) + "%");
  setIcon(by("mute"), muted || volume === 0 ? "mute" : volume < .5 ? "volume-low" : "volume");
  by("mute").setAttribute("aria-label", muted ? say("Unmute (M)") : say("Mute (M)"));
}
by("volume").addEventListener("input", () => { volume = Number(by("volume").value); muted = volume === 0; local?.setItem("qefto-volume", String(volume)); applyVolume(); });
by("mute").addEventListener("click", () => { if (muted && volume === 0) volume = .5; muted = !muted; applyVolume(); });
function nudgeVolume(d) { volume = Math.max(0, Math.min(1, Math.round((volume + d) * 20) / 20)); muted = volume === 0; local?.setItem("qefto-volume", String(volume)); applyVolume(); toast(say("Volume {}%", Math.round(volume * 100)), muted ? "mute" : "volume"); }

// Speed and settings menus.
const SPEEDS = [0.5, 0.75, 1, 1.25, 1.5, 1.75, 2];
function setSpeed(value) { speed = value; media.playbackRate = value; by("speed-label").textContent = num(value) + "×"; }
by("speed").addEventListener("click", e => openMenu(e.currentTarget, [{title: say("Speed")}, ...SPEEDS.map(s => ({label: s === 1 ? say("Normal") : num(s) + "×", checked: speed === s, action: () => setSpeed(s)}))]));
by("settings").addEventListener("click", e => {
  const sleepLabel = sleepAtEnd ? say("End of item") : sleepUntil ? say("Until {}", clock(sleepUntil)) : say("Off");
  openMenu(e.currentTarget, [
    {label: say("Repeat"), icon: "repeat", checked: loop, action: toggleLoop},
    {label: say("Shuffle"), icon: "shuffle", checked: shuffle, action: toggleShuffle},
    {divider: true},
    {title: say("Sleep timer · {}", sleepLabel)},
    ...[["", say("Off")], ["15", say("15 minutes")], ["30", say("30 minutes")], ["45", say("45 minutes")], ["60", say("1 hour")], ["end", say("End of item")]].map(([v, label]) => ({
      label, checked: v === "" ? !sleepAtEnd && !sleepUntil : v === "end" ? sleepAtEnd : false, action: () => setSleep(v),
    })),
    ...(touch ? [] : [{divider: true}, {label: say("Keyboard shortcuts"), icon: "keyboard", value: "?", action: () => by("keys").showModal()}]),
  ]);
});
function toggleLoop() { loop = !loop; media.loop = loop && queue.length === 1; toast(loop ? say("Repeat on") : say("Repeat off"), "repeat"); }
function toggleShuffle() {
  shuffle = !shuffle;
  if (shuffle && queue.length > 1) { const current = queue.splice(index, 1)[0]; queue.sort(() => Math.random() - .5); queue.unshift(current); index = 0; nowSub(current); }
  toast(shuffle ? say("Shuffle on") : say("Shuffle off"), "shuffle");
}
// Tracks (beta10): subtitles off, the phone's subtitle file, one loaded from this device (SRT or VTT), and audio
// languages where the browser can switch them (Safari; most browsers play the default one only).
const subPicker = document.createElement("input");
subPicker.type = "file"; subPicker.accept = ".srt,.vtt,text/vtt,application/x-subrip"; subPicker.hidden = true; document.body.append(subPicker);
const srtToVtt = text => "WEBVTT\n\n" + text.replace(/\r/g, "").replace(/^\uFEFF/, "").replace(/(\d{1,2}:\d{2}:\d{2}),(\d{3})/g, "$1.$2");
function showSubtitle(n) {
  [...(media.textTracks || [])].forEach((t, i) => { t.mode = i === n ? "showing" : "disabled"; });
  by("captions").setAttribute("aria-pressed", String(n >= 0));
}
subPicker.addEventListener("change", async () => {
  const file = subPicker.files?.[0]; subPicker.value = "";
  if (!file) return;
  if (file.size > 4_000_000) { toast(say("That subtitle file is too big."), "cc"); return; }
  const text = await file.text();
  const vtt = text.trimStart().replace(/^\uFEFF/, "").startsWith("WEBVTT") ? text : srtToVtt(text);
  for (const t of media.querySelectorAll("track[data-local]")) { URL.revokeObjectURL(t.src); t.remove(); }
  const track = document.createElement("track");
  track.kind = "subtitles"; track.label = file.name.replace(/\.[^.]+$/, "").slice(0, 40); track.dataset.local = "1";
  track.src = URL.createObjectURL(new Blob([vtt], {type: "text/vtt"}));
  media.append(track);
  track.addEventListener("load", () => showSubtitle([...media.textTracks].length - 1), {once: true});
  showSubtitle(media.textTracks.length - 1);
  toast(say("Subtitles: {}", track.label), "cc");
});
by("captions").setAttribute("aria-haspopup", "menu");
by("captions").addEventListener("click", e => {
  const subs = [...(media.textTracks || [])];
  const inside = tracks?.subtitles || [];
  const audioList = tracks?.audio || [];
  const current = audioTrack >= 0 ? audioTrack : tracks?.original ?? -1;
  // Subtitles inside the video that aren't loaded yet; loaded ones are among the text tracks above.
  const notLoaded = inside.filter(t => !subs.some(x => x.id === "inside-" + t.n));
  openMenu(e.currentTarget, [
    {title: say("Subtitles")},
    {label: say("Off"), checked: subs.every(t => t.mode !== "showing"), action: () => showSubtitle(-1)},
    ...subs.map((t, i) => ({label: t.label || t.language || say("Track {}", i + 1), checked: t.mode === "showing", action: () => showSubtitle(i)})),
    ...notLoaded.map(t => ({label: t.label, action: () => loadInsideSubtitle(t)})),
    {label: say("Load from this device…"), action: () => subPicker.click()},
    ...(audioList.length > 1 || (audioList.length === 1 && !audioList[0].web) ? [{divider: true}, {title: say("Audio")}, ...audioList.map(a => ({
      label: a.label + (a.n === tracks.original && !a.web ? " · " + say("may be silent here") : ""), checked: a.n === current,
      action: () => pickAudio(a),
    }))] : []),
    ...(tracks?.error ? [{divider: true}, {title: tracks.error}] : []),
  ]);
});

// ---------- beta53 (owner): audio and subtitles inside the video, prepared by the host phone ----------
let tracks = null, audioTrack = -1, prepTimer = null, prepFor = null;
async function readTracks(item) {
  if (item.audio) return;
  try { const t = await api("/tracks/" + encodeURIComponent(item.id)); for (const one of [...(t.audio || []), ...(t.subtitles || [])]) one.label = spoken(one.label, one.language);
    if (queue[index]?.id === item.id) tracks = t; } catch {}
}
/** Subtitles inside the video: the host phone turns them into WebVTT (a few seconds the first time). */
function loadInsideSubtitle(t) {
  if (!t.text) return toast(say("These subtitles are pictures, which a browser can't show. Qefto's app can."), "cc");
  const item = queue[index]; if (!item) return;
  const track = document.createElement("track");
  track.kind = "subtitles"; track.label = t.label; track.id = "inside-" + t.n;
  if (t.language && t.language !== "und") track.srclang = t.language.slice(0, 3);
  track.src = base + "/sub/" + encodeURIComponent(item.id) + "?track=" + t.n;
  media.append(track);
  const n = media.textTracks.length - 1;
  toast(say("Loading subtitles…"), "cc");
  track.addEventListener("load", () => { showSubtitle([...media.textTracks].findIndex(x => x.id === track.id)); toast(say("Subtitles: {}", t.label), "cc"); }, {once: true});
  track.addEventListener("error", () => { track.remove(); showSubtitle(-1); toast(say("The host phone couldn't read these subtitles."), "cc"); }, {once: true});
  showSubtitle(n);
}
/** Another audio track: the original file where it's the one it plays, else the host phone's copy with it. */
async function pickAudio(a) {
  const item = queue[index]; if (!item || !tracks) return;
  const current = audioTrack >= 0 ? audioTrack : tracks.original;
  if (a.n === current && (a.web || audioTrack >= 0)) return;
  stopPrep();
  if (a.n === tracks.original && a.web) { switchSource(-1, a); return; }
  prepFor = {item: item.id, n: a.n};
  showPrep(a, 0);
  const poll = async () => {
    if (prepFor?.item !== item.id || prepFor?.n !== a.n) return;
    try {
      const p = await api("/audio/" + encodeURIComponent(item.id), {method: "POST", body: JSON.stringify({track: a.n})});
      if (prepFor?.item !== item.id || prepFor?.n !== a.n) return;
      if (p.state === "ready") { hidePrep(); switchSource(a.n, a); return; }
      if (p.state === "failed") { hidePrep(); prepFor = null; toast(told(p.error) || say("The host phone couldn't prepare this audio track."), "volume"); return; }
      showPrep(a, p.progress || 0, p.state === "waiting");
    } catch (e) { hidePrep(); prepFor = null; toast(e.message, "volume"); return; }
    prepTimer = setTimeout(poll, 800);
  };
  poll();
}
/** Plays the same moment from [n]'s copy (-1: the original file), keeping play or pause. */
function switchSource(n, a) {
  const item = queue[index]; if (!item) return;
  const at = media.currentTime, playing = !media.paused;
  audioTrack = n;
  media.src = base + "/file/" + encodeURIComponent(item.id) + (n >= 0 ? "?audio=" + n : "");
  media.addEventListener("loadedmetadata", () => {
    media.currentTime = Math.min(at, isFinite(media.duration) ? media.duration - 1 : at);
    if (playing) media.play().catch(() => {});
    if (party) syncParty();
  }, {once: true});
  media.playbackRate = speed; applyVolume();
  toast(say("Audio: {}", a.label), "volume");
}
function showPrep(a, progress, waiting = false) {
  const box = by("prep"); overlayRoot().contains(box) || stage.append(box);
  box.hidden = false; box.classList.add("in");
  by("prep-title").textContent = say("Preparing {} audio", a.label.split(" · ")[0]);
  by("prep-detail").textContent = waiting ? say("Waiting for the host phone…") : say("On the host phone · {}%", Math.round(progress * 100));
  by("prep-arc").style.strokeDashoffset = String(119.4 * (1 - Math.max(0.03, progress)));
  box.classList.toggle("waiting", waiting || progress <= 0);
  keepChrome(true);
}
function hidePrep() { if (!by("prep").hidden) { by("prep").hidden = true; keepChrome(false); } clearTimeout(prepTimer); }
function stopPrep() {
  clearTimeout(prepTimer);
  const p = prepFor; prepFor = null;
  if (!by("prep").hidden) { by("prep").hidden = true; keepChrome(false); }
  return p;
}
by("prep-cancel").addEventListener("click", e => {
  e.stopPropagation();
  const p = stopPrep();
  if (p) api("/audio/" + encodeURIComponent(p.item), {method: "POST", body: JSON.stringify({track: p.n, cancel: true})}).catch(() => {});
  toast(say("Kept the current audio"), "volume");
});

// Picture in picture: the video, or for a live screen a stream of the canvas.
by("pip").addEventListener("click", async () => {
  try {
    if (document.pictureInPictureElement) return await document.exitPictureInPicture();
    if (liveMode) {
      const pipVideo = by("live-pip");
      if (!pipVideo.srcObject) pipVideo.srcObject = by("live").captureStream(30);
      await pipVideo.play(); await pipVideo.requestPictureInPicture(); return;
    }
    const video = by("video");
    if (document.pictureInPictureEnabled) await video.requestPictureInPicture();
    else if (video.webkitSetPresentationMode) video.webkitSetPresentationMode(video.webkitPresentationMode === "picture-in-picture" ? "inline" : "picture-in-picture");
  } catch { toast(say("Picture in picture isn't available here.")); }
});
function toggleFullscreen() {
  const video = by("video");
  if (document.fullscreenElement || document.webkitFullscreenElement) (document.exitFullscreen || document.webkitExitFullscreen).call(document);
  else if (stage.requestFullscreen) stage.requestFullscreen({navigationUI: "hide"}).catch(() => video.webkitEnterFullscreen?.());
  else if (stage.webkitRequestFullscreen) stage.webkitRequestFullscreen();
  else video.webkitEnterFullscreen?.();
}
by("full").addEventListener("click", toggleFullscreen);
for (const ev of ["fullscreenchange", "webkitfullscreenchange"]) document.addEventListener(ev, () => {
  const on = !!(document.fullscreenElement || document.webkitFullscreenElement);
  setIcon(by("full"), on ? "full-exit" : "full"); by("full").setAttribute("aria-label", on ? say("Exit full screen (F)") : say("Full screen (F)"));
  if (on) screen.orientation?.lock?.("landscape").catch(() => {});
  closeMenu(); wake();
});

// Sleep timer: stop after N minutes or at the end of the item, fading out over 10 s.
function setSleep(value) {
  clearTimeout(sleepTimer); clearInterval(fadeTimer); sleepAtEnd = false; sleepUntil = 0;
  if (!value) return toast(say("Sleep timer off"), "moon");
  if (value === "end") { sleepAtEnd = true; return toast(say("Stops at the end of this item"), "moon"); }
  sleepUntil = Date.now() + Number(value) * 60000;
  toast(say("Stops at {}", clock(sleepUntil)), "moon");
  sleepTimer = setTimeout(fadeOut, Number(value) * 60000 - 10000);
}
function fadeOut() {
  const start = volume; let step = 0;
  fadeTimer = setInterval(() => {
    step++; media.volume = Math.max(0, start * (1 - step / 20));
    if (step >= 20) { clearInterval(fadeTimer); finishSleep(); media.volume = start; }
  }, 500);
}
function finishSleep() { pause(); sleepAtEnd = false; sleepUntil = 0; toast(say("Sleep timer ended playback."), "moon"); }

// Keep the screen on while video plays; audio keeps playing in the background on its own.
async function keepAwake(on) {
  try {
    if (on && (media === by("video") || liveMode) && "wakeLock" in navigator && !wakeLock) {
      wakeLock = await navigator.wakeLock.request("screen");
      wakeLock.addEventListener("release", () => { wakeLock = null; });
    } else if (!on && wakeLock) { await wakeLock.release(); wakeLock = null; }
  } catch {}
}
document.addEventListener("visibilitychange", () => {
  if (!document.hidden && (liveMode || !media.paused)) keepAwake(true);
  // The hub hears of both turns at once: a hidden tab asks less often (2.1.1, N-399).
  if (state) askNow();
});

// Media Session: lock screen / notification controls and background audio.
function sessionMetadata(item) {
  if (!("mediaSession" in navigator)) return;
  if (party) { navigator.mediaSession.metadata = new MediaMetadata({title: item.name, artist: (state?.title || "Qefto") + " · " + say("LIVE")}); return; }
  navigator.mediaSession.metadata = new MediaMetadata({
    title: item.name, artist: state?.title || say("Qefto broadcast"), album: item.folder || "Qefto",
    artwork: [{src: thumbUrl(item), sizes: "480x480", type: "image/jpeg"}],
  });
  const handlers = {
    play: () => media.play(), pause: () => media.pause(),
    seekbackward: d => skip(-(d.seekOffset || 10)), seekforward: d => skip(d.seekOffset || 10),
    previoustrack: prev, nexttrack: next,
    seekto: d => { if (d.fastSeek && media.fastSeek) media.fastSeek(d.seekTime); else media.currentTime = d.seekTime; },
  };
  for (const [action, handler] of Object.entries(handlers)) try { navigator.mediaSession.setActionHandler(action, handler); } catch {}
}

// Keyboard shortcuts.
document.addEventListener("keydown", e => {
  if (e.key === "Escape" && !by("menu").hidden) { closeMenu(); return; }
  if (e.target.closest("input,select,textarea,#menu") || e.metaKey || e.ctrlKey || e.altKey || by("room").hidden) return;
  const k = e.key.toLowerCase();
  const actions = {
    " ": playPause, k: playPause, j: () => skipButton(-1), arrowleft: () => skip(-5), l: () => skipButton(1), arrowright: () => skip(5),
    arrowup: () => nudgeVolume(.05), arrowdown: () => nudgeVolume(-.05),
    f: toggleFullscreen, m: () => by("mute").click(), p: () => by("pip").click(), c: () => by("captions").click(),
    n: () => (e.shiftKey ? prev() : next()), "?": () => by("keys").showModal(),
    ">": () => step(1), ".": () => step(1), "<": () => step(-1), ",": () => step(-1),
  };
  // A party plays live: only full screen and sound from the keyboard.
  if (party && !["f", "m", "?"].includes(k)) return;
  if (/^[0-9]$/.test(k) && isFinite(media.duration) && !liveMode) { e.preventDefault(); media.currentTime = media.duration * Number(k) / 10; wake(); return; }
  if (actions[k] && (queue.length || liveMode || party || k === "?")) { e.preventDefault(); actions[k](); wake(); }
});
function step(direction) {
  if (liveMode) return;
  const i = Math.max(0, Math.min(SPEEDS.length - 1, SPEEDS.indexOf(speed) + direction));
  setSpeed(SPEEDS[i]); toast(say("Speed {}×", num(SPEEDS[i])), "speed");
}
by("keys-open").addEventListener("click", () => by("keys").showModal());
by("keys-close").addEventListener("click", () => by("keys").close());
by("keys").addEventListener("click", e => { if (e.target === by("keys")) by("keys").close(); });
window.addEventListener("pagehide", () => {
  savePosition();
  // Closing the page says so at once (2.1.1, N-399), as the hub's page does.
  if (state) fetch("/api/action", {method: "POST", keepalive: true, credentials: "same-origin", headers: {"Content-Type": "application/json", "X-QEFTO": "1"}, body: '{"op":"closing"}'}).catch(() => {});
});

// ---------- live screen (N-28) ----------
function startLive(data) {
  liveMode = true;
  by("library").hidden = true;
  by("theater").hidden = false;
  stage.classList.add("live"); stage.classList.remove("audio", "paused");
  by("video").hidden = true; by("poster").hidden = true;
  by("live").hidden = false; by("live-top").hidden = false;
  by("now-title").textContent = data.title; by("now-sub").textContent = say("Live screen");
  by("subtitle").textContent = say("Live screen"); by("subtitle").hidden = false;
  by("pip").hidden = !(document.pictureInPictureEnabled && by("live").captureStream);
  if (!liveSupported()) {
    // beta71 (N-161): browsers only decode a live screen on an encrypted page; on plain http:// say so and how.
    by("media-error").textContent = !window.isSecureContext
      ? say("Browsers show a live screen only on an encrypted page. Watch it in the Qefto app, or open the hub with https:// (Hub › Browser setup on the phone shows how).")
      : say("This browser can't show a live screen. Use a recent Chrome, Edge, Firefox or Safari (16.4 or newer).");
    by("media-error").hidden = false; return;
  }
  by("spinner").hidden = false;
  live = new LiveScreen(by("live"), {
    onStatus: s => { by("spinner").hidden = s === "live"; if (s === "reconnecting") by("live-stats").textContent = say("Reconnecting…"); },
    onStats: s => {
      if (s.fps > 0) by("spinner").hidden = true;
      by("live-stats").textContent = num((s.width && s.height ? s.width + "×" + s.height + " · " : "") + s.fps + " fps · " + s.mbps.toFixed(1) + " Mbps");
    },
    onSoundNeeded: need => { by("live-sound").hidden = !need; },
    onEnd: reason => ended(reason, say("Screen sharing ended")),
  });
  applyVolume();
  live.start(base + "/live");
  keepAwake(true); wake();
  stage.focus({preventScroll: true});
}
by("live-sound").addEventListener("click", async e => { e.stopPropagation(); if (await live?.enableSound()) toast(say("Sound on"), "volume"); });
function stopLive() { live?.stop(); live = null; keepAwake(false); }

applyVolume();
by("to-hub").addEventListener("click", () => { location.href = hubPage || "/"; });
boot();
