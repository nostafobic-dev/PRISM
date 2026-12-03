// PRISM broadcast player: OTP gate, file manager and a full media player (audit F-11).
const by = id => document.getElementById(id);
const id = decodeURIComponent(location.pathname.split("/")[2] || "");
const base = "/api/b/" + encodeURIComponent(id);
const store = (() => { try { return window.sessionStorage; } catch { return null; } })();

let state = null, items = [], folder = "", view = "grid", sortBy = "name", query = "";
let selecting = false; const selected = new Set();
let queue = [], index = -1, shuffle = false, loop = false;
let media = by("video"), wakeLock = null, sleepTimer = null, fadeTimer = null, sleepAtEnd = false, pollTimer = null;
let party = null, partyAt = 0, following = true;

// ---------- network ----------
async function api(path, options = {}) {
  const method = options.method || "GET";
  const headers = new Headers(options.headers);
  if (method !== "GET") { headers.set("X-PRISM", "1"); headers.set("Content-Type", "application/json"); }
  const response = await fetch(base + path, {method, headers, body: options.body, cache: "no-store", credentials: "same-origin", redirect: "error"});
  let data = {};
  try { data = await response.json(); } catch {}
  if (!response.ok) { const error = Error(data.error || "The host did not answer."); error.status = response.status; throw error; }
  return data;
}

// ---------- screens ----------
function show(name) {
  for (const screen of ["loading", "gate", "ended", "room"]) by(screen).hidden = screen !== name;
}
function toast(text) {
  const t = by("toast"); t.textContent = text; t.hidden = false;
  clearTimeout(toast.timer); toast.timer = setTimeout(() => { t.hidden = true; }, 3500);
}
function ended(text) {
  stopPolling(); pause(); show("ended");
  by("ended-text").textContent = text || "The host stopped this broadcast or removed you.";
  by("leave").hidden = true; by("viewer").hidden = true;
}

async function boot() {
  show("loading");
  if (!/^[A-Za-z0-9_-]{8,40}$/.test(id)) return ended("This link is not a PRISM broadcast.");
  let info;
  try { info = await api("/info"); } catch (e) { return ended(e.status === 404 ? "This broadcast has ended." : e.message); }
  by("title").textContent = info.title; document.title = info.title + " · PRISM";
  try { enter(await api("/state")); } catch (e) {
    if (e.status === 410) return ended();
    by("gate-title").textContent = info.title;
    by("code-row").hidden = !info.otp;
    by("gate-hint").textContent = info.otp
      ? "Ask the host for the viewer code. It lasts 15 seconds and works once."
      : "This broadcast is open to everyone on this network.";
    by("name").value = store?.getItem("prism-name") || "";
    show("gate");
    (info.otp ? by("code") : by("name")).focus();
  }
}

by("code").addEventListener("input", e => { e.target.value = e.target.value.toUpperCase().replace(/[^A-Z0-9]/g, "").slice(0, 8); });
by("join-form").addEventListener("submit", async event => {
  event.preventDefault();
  const message = by("gate-message"); message.hidden = true;
  const name = by("name").value.trim();
  const code = by("code").value.trim();
  if (!by("code-row").hidden && code.length !== 8) { message.textContent = "Enter all 8 characters of the code."; message.hidden = false; return; }
  const button = event.submitter; if (button) button.disabled = true;
  try {
    store?.setItem("prism-name", name);
    enter(await api("/join", {method: "POST", body: JSON.stringify({code, name})}));
  } catch (e) {
    message.textContent = e.status === 403 ? "That code is wrong, used or expired. Ask the host for a fresh one." : e.message;
    message.hidden = false; by("code").value = ""; by("code").focus();
  } finally { if (button) button.disabled = false; }
});
by("retry").addEventListener("click", boot);
by("leave").addEventListener("click", async () => {
  try { await api("/leave", {method: "POST", body: "{}"}); } catch {}
  ended("You left the broadcast.");
});

function enter(data) {
  state = data; items = data.items || [];
  by("title").textContent = data.title;
  by("viewer").textContent = data.viewer; by("viewer").hidden = false; by("leave").hidden = false;
  show("room"); render(); applyParty(data.party || null); startPolling();
}

function startPolling() {
  stopPolling();
  const tick = async () => {
    try {
      const playing = queue[index]?.id || "";
      const data = await api("/state" + (playing ? "?watching=" + encodeURIComponent(playing) : ""));
      const changed = JSON.stringify(data.items) !== JSON.stringify(items);
      state = data; items = data.items || [];
      if (changed) render();
      applyParty(data.party || null);
    } catch (e) {
      if (e.status === 401 || e.status === 410) return ended(e.status === 401 ? "The host removed you or your session expired." : undefined);
    }
    pollTimer = setTimeout(tick, party ? 1000 : document.hidden ? 15000 : 5000);
  };
  pollTimer = setTimeout(tick, party ? 1000 : 5000);
}
function stopPolling() { clearTimeout(pollTimer); }

// ---------- watch party: follow the host's item, play state and position ----------
function applyParty(next) {
  const banner = by("party");
  if (!next) {
    if (party) { media.playbackRate = Number(by("speed").value); toast("The watch party ended."); }
    party = null; following = true; banner.hidden = true; return;
  }
  const started = !party;
  party = next; partyAt = Date.now();
  banner.hidden = false;
  by("party-text").textContent = following ? "Watch party · in sync with the host" : "Watch party · you're watching on your own";
  by("party-toggle").textContent = following ? "Watch on my own" : "Follow the host";
  if (started) toast("The host started a watch party.");
  if (following) syncParty();
}
function partyPosition() { return (party.positionMs + (party.playing ? Date.now() - partyAt : 0)) / 1000; }
function syncParty() {
  if (!party || !following) return;
  const item = items.find(i => i.id === party.item);
  if (!item) return;
  if (queue[index]?.id !== item.id) { queue = [item]; load(0); media.addEventListener("loadedmetadata", syncParty, {once: true}); return; }
  if (media.readyState < 1) return;
  const target = partyPosition(), drift = media.currentTime - target;
  if (Math.abs(drift) > 1.2) media.currentTime = Math.max(0, target);
  // Small drift is absorbed by playing 5 % faster or slower instead of jumping.
  media.playbackRate = party.playing && Math.abs(drift) > 0.25 && Math.abs(drift) <= 1.2 ? (drift > 0 ? 0.95 : 1.05) : 1;
  if (party.playing && media.paused) media.play().then(() => { by("party-join").hidden = true; }).catch(() => { by("party-join").hidden = false; });
  if (!party.playing && !media.paused) media.pause();
}
by("party-toggle").addEventListener("click", () => {
  following = !following;
  if (!following) media.playbackRate = Number(by("speed").value);
  applyParty(party);
});
by("party-join").addEventListener("click", () => { by("party-join").hidden = true; syncParty(); });

// ---------- file manager ----------
const fmtSize = n => { if (!(n >= 0)) return ""; const u = ["B", "KB", "MB", "GB"]; let i = 0; while (n >= 1024 && i < 3) { n /= 1024; i++; } return (n >= 10 || i === 0 ? Math.round(n) : n.toFixed(1)) + " " + u[i]; };
const fmtTime = s => { if (!isFinite(s) || s < 0) s = 0; s = Math.floor(s); const h = Math.floor(s / 3600), m = Math.floor(s % 3600 / 60), x = String(s % 60).padStart(2, "0"); return h ? h + ":" + String(m).padStart(2, "0") + ":" + x : m + ":" + x; };
const ext = name => (name.split(".").pop() || "").toLowerCase();

function visible() {
  let list;
  if (query) list = items.filter(i => (i.folder + "/" + i.name).toLowerCase().includes(query));
  else list = items.filter(i => i.folder === folder);
  const cmp = {
    name: (a, b) => a.name.localeCompare(b.name, undefined, {numeric: true, sensitivity: "base"}),
    date: (a, b) => (b.modified || 0) - (a.modified || 0),
    size: (a, b) => (b.size || 0) - (a.size || 0),
    type: (a, b) => ext(a.name).localeCompare(ext(b.name)) || a.name.localeCompare(b.name, undefined, {numeric: true}),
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
    const b = document.createElement("button"); b.type = "button"; b.textContent = label;
    if (current) b.setAttribute("aria-current", "page");
    b.addEventListener("click", () => { folder = path; query = ""; by("search").value = ""; render(); });
    crumbs.append(b);
  };
  add("All files", "", parts.length === 0);
  parts.forEach((p, i) => { const sep = document.createElement("span"); sep.textContent = "›"; crumbs.append(sep); add(p, parts.slice(0, i + 1).join("/"), i === parts.length - 1); });

  const target = by("files"); target.className = "files " + view; target.replaceChildren();
  for (const name of subfolders()) {
    const path = folder ? folder + "/" + name : name;
    const tile = document.createElement("button"); tile.type = "button"; tile.className = "tile folder";
    tile.innerHTML = '<div class="thumb"><span class="kind" aria-hidden="true">▤</span></div><div><div class="name"></div><div class="meta"></div></div>';
    tile.querySelector(".name").textContent = name;
    const n = countIn(path); tile.querySelector(".meta").textContent = n + (n === 1 ? " file" : " files");
    tile.addEventListener("click", () => { folder = path; render(); });
    target.append(tile);
  }
  const list = visible();
  for (const item of list) target.append(fileTile(item, list));
  by("empty").hidden = target.childElementCount > 0;
  by("play-all").disabled = list.length === 0;
  by("selection-bar").hidden = !selecting;
  by("selection-count").textContent = selected.size + " selected";
}

function fileTile(item, list) {
  const tile = document.createElement("div"); tile.className = "tile"; tile.tabIndex = 0; tile.setAttribute("role", "button");
  if (queue[index]?.id === item.id) tile.classList.add("playing");
  const thumb = document.createElement("div"); thumb.className = "thumb";
  const glyph = document.createElement("span"); glyph.className = "kind"; glyph.textContent = item.audio ? "♪" : "▶︎"; glyph.setAttribute("aria-hidden", "true");
  const img = new Image(); img.alt = ""; img.loading = "lazy"; img.decoding = "async";
  img.addEventListener("load", () => glyph.remove()); img.addEventListener("error", () => img.remove());
  img.src = base + "/thumb/" + encodeURIComponent(item.id);
  thumb.append(glyph, img);
  if (item.durationMs > 0) { const b = document.createElement("span"); b.className = "badge"; b.textContent = fmtTime(item.durationMs / 1000); thumb.append(b); }
  const text = document.createElement("div");
  const name = document.createElement("div"); name.className = "name"; name.textContent = item.name;
  const meta = document.createElement("div"); meta.className = "meta";
  meta.textContent = [query && item.folder ? item.folder : "", fmtSize(item.size), ext(item.name).toUpperCase(), item.subtitles ? "CC" : ""].filter(Boolean).join(" · ");
  text.append(name, meta);
  tile.append(thumb, text);
  if (selecting) {
    const check = document.createElement("input"); check.type = "checkbox"; check.className = "check";
    check.checked = selected.has(item.id); check.setAttribute("aria-label", "Select " + item.name);
    check.addEventListener("click", e => e.stopPropagation());
    check.addEventListener("change", () => { check.checked ? selected.add(item.id) : selected.delete(item.id); by("selection-count").textContent = selected.size + " selected"; });
    tile.append(check);
  }
  const open = () => {
    if (selecting) { const c = tile.querySelector(".check"); c.checked = !c.checked; c.dispatchEvent(new Event("change")); return; }
    playList(list, list.indexOf(item));
  };
  tile.addEventListener("click", open);
  tile.addEventListener("keydown", e => { if (e.key === "Enter" || e.key === " ") { e.preventDefault(); open(); } });
  return tile;
}

by("search").addEventListener("input", e => { query = e.target.value.trim().toLowerCase(); render(); });
by("sort").addEventListener("change", e => { sortBy = e.target.value; render(); });
for (const [button, mode] of [["as-grid", "grid"], ["as-list", "list"]]) by(button).addEventListener("click", () => {
  view = mode; by("as-grid").setAttribute("aria-pressed", mode === "grid"); by("as-list").setAttribute("aria-pressed", mode === "list"); render();
});
by("select").addEventListener("click", () => { selecting = !selecting; selected.clear(); by("select").setAttribute("aria-pressed", selecting); render(); });
by("play-all").addEventListener("click", () => playList(visible(), 0));
by("play-selected").addEventListener("click", () => {
  const list = items.filter(i => selected.has(i.id));
  if (!list.length) return toast("Choose files first.");
  selecting = false; selected.clear(); by("select").setAttribute("aria-pressed", "false"); playList(list, 0);
});

// ---------- player ----------
function playList(list, start) {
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
  by("stage").hidden = false;
  by("screen").classList.toggle("audio", audio);
  by("art").hidden = !audio;
  by("art-img").hidden = true;
  by("art-img").onload = () => { by("art-img").hidden = false; by("art-glyph").hidden = true; };
  by("art-img").onerror = () => { by("art-img").hidden = true; by("art-glyph").hidden = false; };
  if (audio) by("art-img").src = base + "/thumb/" + encodeURIComponent(item.id);
  by("media-error").hidden = true;
  by("now-title").textContent = item.name;
  by("now-sub").textContent = (i + 1) + " of " + queue.length + (item.folder ? " · " + item.folder : "");
  by("captions").hidden = !item.subtitles;
  by("pip").hidden = audio || !(document.pictureInPictureEnabled || by("video").webkitSupportsPresentationMode?.("picture-in-picture"));
  if (item.subtitles && !audio) {
    const track = document.createElement("track");
    track.kind = "subtitles"; track.label = "Subtitles"; track.default = true; track.src = base + "/sub/" + encodeURIComponent(item.id);
    media.append(track);
    by("captions").setAttribute("aria-pressed", "true");
  }
  media.src = base + "/file/" + encodeURIComponent(item.id);
  media.playbackRate = Number(by("speed").value);
  media.volume = Number(by("volume").value);
  media.loop = loop && queue.length === 1;
  const resume = Number(store?.getItem(key(item)) || 0);
  media.addEventListener("loadedmetadata", () => { if (resume > 10 && resume < media.duration - 10) media.currentTime = resume; }, {once: true});
  media.play().catch(() => {});
  sessionMetadata(item);
  render();
  by("stage").scrollIntoView({behavior: matchMedia("(prefers-reduced-motion: reduce)").matches ? "auto" : "smooth", block: "start"});
}

const key = item => "prism-pos:" + id + ":" + item.id;
function savePosition() {
  const item = queue[index];
  if (!item || !isFinite(media.currentTime)) return;
  const near = media.duration && media.currentTime > media.duration - 10;
  store?.setItem(key(item), near ? "0" : String(Math.floor(media.currentTime)));
}

function playPause() { if (!queue.length) return playList(visible(), 0); media.paused ? media.play().catch(() => {}) : media.pause(); }
function pause() { media?.pause(); }
function skip(seconds) { if (isFinite(media.duration)) media.currentTime = Math.max(0, Math.min(media.duration, media.currentTime + seconds)); }
function next() { if (index + 1 < queue.length) load(index + 1); else if (loop && queue.length) load(0); }
function prev() { if (media.currentTime > 4) media.currentTime = 0; else load(Math.max(0, index - 1)); }

for (const element of [by("video"), by("audio")]) {
  element.addEventListener("play", () => { if (element === media) { by("play").textContent = "❚❚"; keepAwake(true); } });
  element.addEventListener("pause", () => { if (element === media) { by("play").textContent = "▶︎"; keepAwake(false); savePosition(); } });
  element.addEventListener("timeupdate", () => { if (element === media) progress(); });
  element.addEventListener("progress", () => { if (element === media) buffered(); });
  element.addEventListener("durationchange", () => { if (element === media) by("duration").textContent = fmtTime(media.duration); });
  element.addEventListener("ended", () => {
    if (element !== media) return;
    store?.setItem(key(queue[index]), "0");
    if (sleepAtEnd) { finishSleep(); return; }
    if (!media.loop) next();
  });
  element.addEventListener("error", () => {
    if (element !== media || !media.src) return;
    const item = queue[index];
    by("media-error").textContent = "This browser can't play " + (ext(item?.name || "") || "this").toUpperCase() +
      " files. Try Chrome or Safari, or ask the host to convert it to MP4 (video) or M4A (audio).";
    by("media-error").hidden = false;
  });
}
let lastSave = 0;
function progress() {
  const d = media.duration, t = media.currentTime;
  by("time").textContent = fmtTime(t);
  if (isFinite(d) && d > 0 && !seeking) { by("seek").value = Math.round(t / d * 1000); by("seek").style.setProperty("--played", (t / d * 100) + "%"); }
  if (Date.now() - lastSave > 5000) { lastSave = Date.now(); savePosition(); }
  if ("mediaSession" in navigator && isFinite(d)) try { navigator.mediaSession.setPositionState({duration: d, playbackRate: media.playbackRate, position: Math.min(t, d)}); } catch {}
}
function buffered() {
  const d = media.duration; if (!isFinite(d) || !media.buffered.length) return;
  let end = 0;
  for (let i = 0; i < media.buffered.length; i++) if (media.buffered.start(i) <= media.currentTime + 1) end = Math.max(end, media.buffered.end(i));
  by("buffered").style.width = (end / d * 100) + "%";
}
let seeking = false;
by("seek").addEventListener("input", () => { seeking = true; if (isFinite(media.duration)) by("time").textContent = fmtTime(by("seek").value / 1000 * media.duration); });
by("seek").addEventListener("change", () => { if (isFinite(media.duration)) media.currentTime = by("seek").value / 1000 * media.duration; seeking = false; });

by("play").addEventListener("click", playPause);
by("back").addEventListener("click", () => skip(-10));
by("ahead").addEventListener("click", () => skip(10));
by("next").addEventListener("click", next);
by("prev").addEventListener("click", prev);
by("speed").addEventListener("change", () => { media.playbackRate = Number(by("speed").value); });
by("volume").addEventListener("input", () => { media.volume = Number(by("volume").value); media.muted = false; by("mute").textContent = "♪"; });
by("mute").addEventListener("click", () => { media.muted = !media.muted; by("mute").textContent = media.muted ? "✕" : "♪"; by("mute").setAttribute("aria-pressed", media.muted); });
by("loop").addEventListener("click", () => { loop = !loop; media.loop = loop && queue.length === 1; by("loop").setAttribute("aria-pressed", loop); });
by("shuffle").addEventListener("click", () => {
  shuffle = !shuffle; by("shuffle").setAttribute("aria-pressed", shuffle);
  if (shuffle && queue.length > 1) { const current = queue.splice(index, 1)[0]; queue.sort(() => Math.random() - .5); queue.unshift(current); index = 0; }
});
by("captions").addEventListener("click", () => {
  const track = media.textTracks?.[0]; if (!track) return;
  track.mode = track.mode === "showing" ? "hidden" : "showing";
  by("captions").setAttribute("aria-pressed", track.mode === "showing");
});
by("pip").addEventListener("click", async () => {
  const video = by("video");
  try {
    if (document.pictureInPictureElement) await document.exitPictureInPicture();
    else if (document.pictureInPictureEnabled) await video.requestPictureInPicture();
    else if (video.webkitSetPresentationMode) video.webkitSetPresentationMode(video.webkitPresentationMode === "picture-in-picture" ? "inline" : "picture-in-picture");
  } catch { toast("Picture in picture is not available here."); }
});
by("full").addEventListener("click", () => {
  const screen = by("screen"), video = by("video");
  if (document.fullscreenElement) document.exitFullscreen();
  else if (screen.requestFullscreen) screen.requestFullscreen().catch(() => video.webkitEnterFullscreen?.());
  else video.webkitEnterFullscreen?.();
});

// Sleep timer: stop after N minutes or at the end of the item, fading out over 10 s.
by("sleep").addEventListener("change", () => {
  clearTimeout(sleepTimer); clearInterval(fadeTimer); sleepAtEnd = false;
  const value = by("sleep").value, status = by("sleep-status");
  if (!value) { status.hidden = true; return; }
  if (value === "end") { sleepAtEnd = true; status.textContent = "Stops at the end of this item."; status.hidden = false; return; }
  const until = Date.now() + Number(value) * 60000;
  status.textContent = "Stops at " + new Date(until).toLocaleTimeString([], {hour: "numeric", minute: "2-digit"}) + "."; status.hidden = false;
  sleepTimer = setTimeout(fadeOut, Number(value) * 60000 - 10000);
});
function fadeOut() {
  const start = media.volume; let step = 0;
  fadeTimer = setInterval(() => {
    step++; media.volume = Math.max(0, start * (1 - step / 20));
    if (step >= 20) { clearInterval(fadeTimer); finishSleep(); media.volume = start; }
  }, 500);
}
function finishSleep() { pause(); sleepAtEnd = false; by("sleep").value = ""; by("sleep-status").hidden = true; toast("Sleep timer ended playback."); }

// Keep the screen on while video plays; audio keeps playing in the background on its own.
async function keepAwake(on) {
  try {
    if (on && media === by("video") && "wakeLock" in navigator && !wakeLock) {
      wakeLock = await navigator.wakeLock.request("screen");
      wakeLock.addEventListener("release", () => { wakeLock = null; });
    } else if (!on && wakeLock) { await wakeLock.release(); wakeLock = null; }
  } catch {}
}
document.addEventListener("visibilitychange", () => { if (!document.hidden && !media.paused) keepAwake(true); });

// Media Session: lock screen / notification controls and background audio.
function sessionMetadata(item) {
  if (!("mediaSession" in navigator)) return;
  navigator.mediaSession.metadata = new MediaMetadata({
    title: item.name, artist: state?.title || "PRISM broadcast", album: item.folder || "PRISM",
    artwork: [{src: base + "/thumb/" + encodeURIComponent(item.id), sizes: "480x480", type: "image/jpeg"}],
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
  if (e.target.closest("input,select,textarea") || e.metaKey || e.ctrlKey || e.altKey || by("room").hidden) return;
  const k = e.key.toLowerCase();
  const actions = {
    " ": playPause, k: playPause, j: () => skip(-10), arrowleft: () => skip(-5), l: () => skip(10), arrowright: () => skip(5),
    f: () => by("full").click(), m: () => by("mute").click(), p: () => by("pip").click(), c: () => by("captions").click(),
    n: () => (e.shiftKey ? prev() : next()),
    ">": () => step(1), ".": () => step(1), "<": () => step(-1), ",": () => step(-1),
  };
  if (actions[k]) { e.preventDefault(); actions[k](); }
});
function step(direction) {
  const s = by("speed"); s.selectedIndex = Math.max(0, Math.min(s.options.length - 1, s.selectedIndex + direction));
  s.dispatchEvent(new Event("change")); toast("Speed " + s.value + "×");
}
window.addEventListener("pagehide", savePosition);

boot();
