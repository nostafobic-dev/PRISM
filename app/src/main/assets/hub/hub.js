import {by,node,button,busy,notify,message,setOptions,row,rows,readCode,wireCode,turnOffPlayer,copyText,plainLink} from "./ui.js";
import {createTransfers,targets} from "./transfer.js";
import {followTheme} from "./theme.js";
import {t,num,told} from "./lang.js";
import {createGoLive} from "./golive.js";

let current = null, sessionEpoch = 0, pendingRefresh = null, refreshAgain = false;
// Downloads, the queue, the shared library and the converter were removed in beta10: downloading belongs in the
// QEFTO app, and the library duplicated sending a file.
let view = "transfers";
const api = {request,action,state:()=>current,refresh,view:()=>view,waiting:0,offline:false};
// beta91 (owner): texts and a broadcast starting are announced like files. What this page has already seen: the texts
// (those on the clipboard when it paired aren't news) and the broadcast it was told about or dismissed.
let seenTexts = null;
const liveSeen = new Set(), liveDismissed = new Set();
const toldTexts = new Set();
const transfers = createTransfers(api);
/** 2.1.1 (N-406): broadcasting from this browser. */
const golive = createGoLive(api);

function sessionState(label, state = "") {
  const status = by("session-status");
  status.className = "connection" + (state ? " " + state : "");
  status.querySelector("span").textContent = label; status.title = label;
}
function resetSession(ended) {
  sessionEpoch++; current = null;
  transfers.reset(); golive.reset();
  for (const dialog of document.querySelectorAll("dialog[open]")) dialog.close();
  turnOffPlayer();
  by("workspace").hidden = true; by("gate").hidden = false;
  by("pair-code").value = "";
  by("devices").replaceChildren(); by("credential-value").replaceChildren();
  setOptions(by("recipient"),[]); by("clip-to").value = ""; setOptions(by("clip-to"),[["all",t("Everyone")]],"","all");
  view = "transfers";
  seenTexts = null; toldTexts.clear(); liveSeen.clear(); liveDismissed.clear(); by("casts").replaceChildren(); by("live-banner").hidden = true; by("live-dot").hidden = true;
  by("received-texts").replaceChildren(); by("texts-head").hidden = true;
  sessionState(t("Awaiting pairing"));
  if (ended) {message(by("pair-message"),t("Your session ended. Get a new pairing code from the host.")); by("pair-code").focus();}
}
/** 2.1.1 (N-410): the hub stopped taking http:// while this page was open. Its answer says where to go; the address in it is a link. */
function leadOn(words, address) {
  const target = by("pair-message"), [before, after = ""] = words.split(address), link = node("a", address);
  link.href = address; message(target, before, true); target.append(link, after);
}
async function request(path, options = {}) {
  if (!path.startsWith("/api/")) throw Error("Invalid host request.");
  const method = options.method || "GET";
  const controller = new AbortController();
  const outer = options.signal;
  const abort = () => controller.abort();
  if (outer?.aborted) controller.abort();
  outer?.addEventListener("abort",abort,{once:true});
  let timedOut = false;
  const timer = setTimeout(()=>{timedOut=true; controller.abort();},path === "/api/action" ? 150000 : 60000);
  try {
    const headers = new Headers(options.headers);
    if (method !== "GET") headers.set("X-QEFTO","1");
    const response = await fetch(path,{...options,method,headers,signal:controller.signal,cache:"no-store",credentials:"same-origin",redirect:"error"});
    followTheme(response);
    let data = {};
    if (response.status !== 204) {
      try { data = await response.json(); } catch {
        if (response.ok) throw Error(t("This page could not read the local host."));
      }
    }
    if (!response.ok) {
      const invalid = response.status === 401 && path !== "/api/pair";
      if (invalid && current) resetSession(true);
      const error = Error(typeof data?.error === "string" ? told(data.error) : (response.status === 401 ? t("Pair this device to continue.") : t("The host could not complete the request.")));
      error.status = response.status;
      if (/^https:\/\/[0-9a-z.:[\]-]+$/i.test(data?.secure)) { error.secure = data.secure; if (invalid) leadOn(error.message, error.secure); }
      throw error;
    }
    return data || {};
  } catch (error) {
    if (timedOut) throw Error(t("The host took too long to respond. Check the local connection."));
    throw error;
  } finally {
    clearTimeout(timer); outer?.removeEventListener("abort",abort);
  }
}
function post(path, payload) {
  return request(path,{method:"POST",headers:{"Content-Type":"application/json"},body:JSON.stringify(payload)});
}
function action(op, payload = {}) {return post("/api/action",{op,...payload});}
function refresh() {
  if (pendingRefresh) { refreshAgain = true; return pendingRefresh; }
  pendingRefresh = (async () => {
    do {
      refreshAgain = false;
      const epoch = sessionEpoch, data = await request("/api/state" + (document.hidden ? "?hidden=1" : ""));
      if (epoch !== sessionEpoch) continue;
      if (!data.self?.id) throw Error(t("The phone returned an invalid session."));
      current = {...data,devices:data.devices || [],offers:data.offers || []}; api.offline = false;
      render(current);
    } while (refreshAgain);
  })().finally(()=>{pendingRefresh=null;});
  return pendingRefresh;
}
function selectView(name, focus = false) {
  if (name === "devices" && !current?.self.host) name = "transfers";
  view = name;
  for (const pane of document.querySelectorAll("[data-pane]")) pane.hidden = pane.dataset.pane !== name;
  for (const nav of document.querySelectorAll("[data-view]")) {
    if (nav.dataset.view === name) nav.setAttribute("aria-current","page");
    else nav.removeAttribute("aria-current");
  }
  moveGlow();
  if (current) { renderTexts(current); renderBroadcast(current); }
  if (focus) {
    const heading = document.querySelector('[data-pane="' + name + '"] h1');
    heading?.focus({preventScroll:true});
    if (heading && window.scrollY > heading.getBoundingClientRect().height + 120) window.scrollTo({top:0});
  }
}
/**
 * beta53: the rail's highlight slides to the page you pick (its leading edge first), instead of jumping; it follows
 * the rail whether it stands (wide screens) or lies across the top (phones).
 */
function moveGlow() {
  const rail = document.querySelector(".rail"), glow = rail.querySelector(".rail-glow");
  const on = rail.querySelector("[aria-current=page]");
  if (!glow || !on || rail.offsetParent === null) return;
  rail.classList.add("has-glow");
  glow.style.width = on.offsetWidth + "px"; glow.style.height = on.offsetHeight + "px";
  glow.style.transform = "translate(" + on.offsetLeft + "px," + on.offsetTop + "px)";
  if (!glow.classList.contains("ready")) requestAnimationFrame(() => glow.classList.add("ready"));
}
addEventListener("resize", moveGlow);
document.querySelector(".rail").addEventListener("click",event=>{
  const nav = event.target.closest("[data-view]"); if (!nav) return;
  // A tap on Broadcast from its videos' page goes back to it.
  if (nav.dataset.view === "live" && view === "live") golive.home();
  selectView(nav.dataset.view,true);
});
function defaultDevice() {
  const agent = navigator.userAgent;
  if (/iPad/.test(agent) || (/Macintosh/.test(agent) && navigator.maxTouchPoints > 1)) return "iPad";
  if (/iPhone/.test(agent)) return "iPhone";
  if (/Android/.test(agent)) return "Android device";
  if (/Windows/.test(agent)) return "Windows PC";
  if (/Macintosh/.test(agent)) return "Mac";
  if (/CrOS/.test(agent)) return "Chromebook";
  if (/Linux/.test(agent)) return "Linux device";
  return "Web browser";
}
by("device-name").value = defaultDevice(); wireCode(by("pair-code"));
// rc8 (owner: "Add a dismiss button and it'll stop showing warning after 5 sec"): the note goes by itself after 5 seconds,
// or at once with its ×.
{const note = by("plain-note");
 note.hidden = !plainLink();
 const hide = () => { if (note.hidden || note.classList.contains("gone")) return; note.classList.add("gone"); setTimeout(leave, 320); };
 // Checkup part 4 (A2): a message above the note glides down into the room it leaves.
 const leave = () => {
   const toast = by("toast"), from = toast.getBoundingClientRect().top;
   note.hidden = true;
   if (toast.hidden || matchMedia("(prefers-reduced-motion:reduce)").matches) return;
   toast.animate([{transform:"translateY(" + (from - toast.getBoundingClientRect().top) + "px)"},{transform:"none"}],{duration:220,easing:"cubic-bezier(.2,.8,.2,1)"});
 };
 by("plain-note-close").addEventListener("click", hide);
 if (!note.hidden) setTimeout(hide, 5000);}
// A QEFTO phone's Receive QR code carries its pairing code (beta11): fill it in, then drop it from the address bar.
{const m = /(?:^|[#&])pair=([A-Za-z0-9]{8})(?:&|$)/.exec(location.hash);
 if (m) {const input = by("pair-code"); input.value = m[1]; input.dispatchEvent(new Event("input")); history.replaceState(null,"",location.pathname+location.search);}}
by("pair-form").addEventListener("submit",event=>{
  event.preventDefault();
  busy(event.currentTarget.querySelector("button"),async()=>{
    const name = by("device-name").value.trim(), code = readCode(by("pair-code"));
    if (!name) throw Error(t("Give this device a name."));
    message(by("pair-message"),t("Pairing…"));
    await post("/api/pair",{name,code}); sessionEpoch++;
    by("pair-code").value = ""; await refresh();
    message(by("pair-message")); selectView(view,true);
  },error=>error.secure ? leadOn(error.message,error.secure) : message(by("pair-message"),error.message,true));
});

by("credential-close").addEventListener("click",()=>by("credential-dialog").close());
by("credential-dialog").addEventListener("close",()=>by("credential-value").replaceChildren());
by("player-close").addEventListener("click",()=>by("player").close());
by("live-banner-close").addEventListener("click",()=>{ for (const cast of casts(current)) liveDismissed.add(cast.id); by("live-banner").hidden = true; });
by("live-banner-watch").addEventListener("click",event=>{
  event.preventDefault();
  const cast = casts(current).find(c => c.id === event.currentTarget.dataset.cast);
  if (cast) void busy(event.currentTarget, () => watch(cast));
});
by("player").addEventListener("close",()=>turnOffPlayer());

function renderDevices(state) {
  const devices=state.devices.filter(d=>String(d.id)!==String(state.self.id));
  rows(by("devices"),devices,JSON.stringify,item=>{
    const tile=row(item.name || t("Paired device"),t("Connected"),"devices");
    tile.controls.append(button(t("End session"),async()=>{
      await action("revoke",{id:item.id});
      window.qeftoRevokeViewer(String(item.id)); await refresh(); notify(t("Session ended."));
    })); return tile.wrap;
  },t("No paired devices"),t("Devices appear here after they enter a pairing code."));
}
/** 373 (owner): who a text is for, like Send's recipient, with Everyone first. When the chosen one leaves it asks again: a text meant for one device never goes to all of them instead. */
function renderClipTo(state) {
  const select = by("clip-to"), others = targets(state);
  const chosen = select.value === "all" || others.some(([id]) => id === select.value);
  setOptions(select, [["all",t("Everyone")],...others], chosen ? "" : t("Choose who gets it"), chosen ? select.value : "");
}
const audience = item => item.audience ? " · " + told(item.audience) : "";
/** Whose text it is. */
const sender = item => item.from === "host" ? t("From the host phone") : item.fromName ? t("From {}", item.fromName) : t("From a device");
/** Shared clipboard: newest first; copy or open links; remove your own posts. */
function renderClips(state) {
  renderClipTo(state);
  rows(by("clips"), state.clips || [], item => JSON.stringify([item.id, item.text]), item => {
    const own = String(item.from) === String(state.self.id);
    const tile = row((own ? t("From this device") : sender(item)) + audience(item), "", "send");
    const text = node("p", item.text, "clip-text");
    tile.body.insertBefore(text, tile.controls);
    tile.controls.append(button(t("Copy"), async () => { await copyText(item.text); notify(t("Copied.")); }));
    if (/^https?:\/\/\S+$/i.test(item.text.trim())) {
      const open = node("a", t("Open"), "button neutral"); open.href = item.text.trim(); open.target = "_blank"; open.rel = "noopener noreferrer";
      tile.controls.append(open);
    }
    if (String(item.from) === String(state.self.id) || state.self.host) tile.controls.append(button(t("Remove"), async () => { await action("clipRemove", {id:item.id}); await refresh(); }));
    return tile.wrap;
  }, t("Nothing shared yet"), t("Text sent from the phone or another device appears here."));
}
by("clip-form").addEventListener("submit", event => {
  event.preventDefault();
  busy(event.submitter || by("clip-form").querySelector("button"), async () => {
    const text = by("clip-text").value.trim();
    if (!text) throw Error(t("Type something to share."));
    const to = by("clip-to"), everyone = to.value === "all";
    if (!to.value) throw Error(t("Choose who gets it."));
    const name = to.selectedOptions[0].textContent;
    await action("clip", everyone ? {text} : {text, to:[to.value]});
    by("clip-text").value = ""; await refresh(); notify(everyone ? t("Shared with everyone in the hub.") : t("Sent to {}.", name));
  });
});
/** Texts from the phone and other devices on Receive, newest first, with Copy; unseen ones count on the tab. */
function renderTexts(state) {
  const self = String(state.self.id);
  const theirs = (state.clips || []).filter(item => String(item.from) !== self);
  if (seenTexts === null) seenTexts = new Set(theirs.map(item => item.id));
  const fresh = theirs.filter(item => !seenTexts.has(item.id));
  for (const item of fresh) {
    if (view === "receive" && !document.hidden) seenTexts.add(item.id);
    else if (!toldTexts.has(item.id)) { toldTexts.add(item.id); notify(item.from === "host" ? t("Text from the host phone · open Receive to copy it.") : item.fromName ? t("Text from {} · open Receive to copy it.", item.fromName) : t("Text from a device · open Receive to copy it.")); }
  }
  const unseen = theirs.filter(item => !seenTexts.has(item.id));
  // N-407: a red mark while a send asks, or is here and not saved yet; with new texts too it's their number, sends counted in.
  const badge = by("receive-badge"), waiting = view === "receive" ? 0 : api.waiting, total = waiting + unseen.length;
  badge.hidden = total === 0; badge.textContent = unseen.length ? num(total) : "";
  badge.className = "nav-badge" + (waiting ? " waits" : "") + (unseen.length ? "" : " bare");
  if (unseen.length) badge.removeAttribute("aria-label"); else badge.setAttribute("aria-label", t("Something waits for you"));
  by("texts-head").hidden = theirs.length === 0;
  rows(by("received-texts"), theirs.slice(0, 20), item => JSON.stringify([item.id, item.text, unseen.includes(item)]), item => {
    const tile = row(sender(item) + audience(item), "", "list");
    if (unseen.includes(item)) tile.wrap.classList.add("unseen");
    tile.body.insertBefore(node("p", item.text, "clip-text"), tile.controls);
    tile.controls.append(button(t("Copy"), async () => { await copyText(item.text); notify(t("Copied.")); }));
    if (/^https?:\/\/\S+$/i.test(item.text.trim())) {
      const open = node("a", t("Open"), "button neutral"); open.href = item.text.trim(); open.target = "_blank"; open.rel = "noopener noreferrer";
      tile.controls.append(open);
    }
    return tile.wrap;
  }, "", "");
}
function render(state) {
  const first = by("workspace").hidden;
  by("gate").hidden=true; by("workspace").hidden=false;
  if (first) requestAnimationFrame(moveGlow);
  sessionState(state.self.host ? t("Host phone") : state.self.name || t("Paired"), "online");
  for(const item of document.querySelectorAll(".host-only")) item.hidden=!state.self.host;
  selectView(view); transfers.render(state); renderBroadcast(state); renderClips(state); renderTexts(state);
  if(state.self.host) renderDevices(state);
}
/** What the other devices on this hub have on; an older phone's page only knows the hub's own. */
function casts(state) {
  const self = String(state?.self?.id || "");
  const all = state?.casts || (state?.broadcast?.active ? [{...state.broadcast, by:"host", address:""}] : []);
  return all.filter(cast => String(cast.by) !== self);
}
const caster = cast => cast.by === "host" ? t("Host phone") : cast.byName || t("A device");
const amount = cast => cast.screen ? t("Live screen") : cast.files === 1 ? t("1 video") : t("{} videos", cast.files);
/**
 * Opens a broadcast in its player page. The hub's own is here; another device's (2.1.1, N-404) is on that device, and
 * the hub gives this browser a ticket to it. A password is asked for there, where it's checked, never by the hub.
 */
async function watch(cast) {
  liveSeen.add(cast.id); liveDismissed.add(cast.id);
  // N-406: leaving this page would end what it broadcasts, so then it opens beside it; asked for now, while it's still the tap.
  const beside = golive.live() ? window.open("", "_blank") : null;
  if (beside) beside.opener = null;
  const go = url => { if (beside) beside.location.replace(url); else location.href = url; };
  if (!cast.address) { go(location.origin + "/b/" + encodeURIComponent(cast.id)); return; }
  const way = await action("castTicket", {id:cast.id}).catch(error => { beside?.close(); throw error; });
  if (!/^[0-9a-z.:[\]-]+$/i.test(way.address)) throw Error(t("The host could not complete the request."));
  go(location.protocol + "//" + way.address + "/b/" + encodeURIComponent(cast.id) + "#" + new URLSearchParams({t:way.ticket, h:location.origin}));
}
/** A small sign drawn here: "lock" beside the title of a broadcast with a password (the line under it says so in words), "film" where there's no picture. */
function sign(what) {
  const make = (tag, set) => { const e = document.createElementNS("http://www.w3.org/2000/svg", tag); for (const k in set) e.setAttribute(k, set[k]); return e; };
  const film = what === "film", svg = make("svg", {viewBox:film ? "0 0 24 24" : "0 0 14 16", "aria-hidden":"true"});
  if (film) svg.append(make("path", {d:"M3.5 6.5h12v11h-12zM15.5 10.5l5-3v9l-5-3", fill:"none", stroke:"currentColor", "stroke-width":"1.6", "stroke-linejoin":"round"}));
  else svg.append(make("path", {d:"M3.6 7V5a3.4 3.4 0 0 1 6.8 0v2", fill:"none", stroke:"currentColor", "stroke-width":"1.7"}), make("rect", {x:"1", y:"7", width:"12", height:"8.2", rx:"2", fill:"currentColor"}));
  return svg;
}
/** Who is live, as cards, then going live from here; a dot on Broadcast until you look, and a banner with Watch on the other pages until you dismiss it. */
function renderBroadcast(state) {
  const live = casts(state);
  golive.render(state);
  if (view === "live") for (const cast of live) liveSeen.add(cast.id);
  by("live-dot").hidden = live.every(cast => liveSeen.has(cast.id)) || state.self.host;
  const fresh = live.find(cast => !liveDismissed.has(cast.id)), banner = by("live-banner");
  banner.hidden = !fresh || state.self.host || view === "live";
  if (!banner.hidden) {
    by("live-banner-title").textContent = t("{} is live", caster(fresh)) + " · " + (fresh.title || t("Broadcast"));
    by("live-banner-detail").textContent = fresh.locked ? t("Asks for a password") : fresh.party ? t("Watch party") : amount(fresh);
    by("live-banner-watch").dataset.cast = fresh.id;
  }
  rows(by("casts"), live, cast => JSON.stringify([cast.id, cast.title, cast.files, cast.party, cast.locked, cast.watching, cast.address, cast.picture]), cast => {
    const watching = cast.locked ? t("Asks for a password") : cast.party ? t("Watch party on") : cast.watching === 1 ? t("1 watching") : cast.watching > 1 ? t("{} watching", cast.watching) : t("Nobody watching yet");
    const tile = row(cast.title || t("Broadcast"), caster(cast) + " · " + amount(cast), "live");
    tile.body.insertBefore(node("p", watching), tile.controls);
    const picture = node("span", null, "cast-pic" + (cast.screen ? " screen" : "")); picture.setAttribute("aria-hidden", "true");
    if (cast.picture) { const image = node("img"); image.alt = ""; image.src = "/api/cast/" + encodeURIComponent(cast.id); image.addEventListener("error", () => image.remove()); picture.append(image); }
    if (cast.screen) picture.append(node("b", t("LIVE")));
    else if (!cast.picture) picture.append(sign(cast.locked ? "lock" : "film"));
    tile.wrap.firstElementChild.replaceWith(picture);
    tile.wrap.classList.add("cast"); if (cast.locked) tile.body.querySelector("h3").append(sign("lock"));
    const open = button(t("Watch"), () => watch(cast), "silver"); open.setAttribute("aria-label", t("Watch {}", cast.title || t("Broadcast")));
    tile.wrap.append(open); tile.controls.remove();
    return tile.wrap;
  }, t("Nobody is live"), t("When a device on this hub goes live, it shows here."));
  by("casts").hidden = !live.length && golive.on();
}
async function start() {
  try {
    await refresh();
  } catch(error) {
    if (error.status===401) sessionState(t("Awaiting pairing"));
    else {
      sessionState(t("Host unavailable"),"offline");
      message(by("pair-message"),error.message || t("Open the address shown on the host phone."),true);
    }
  }
}
async function poll() {
  if (current) {
    try { await refresh(); } catch (error) {
      // The cards say it too: what was going goes on by itself once the hub answers again.
      if (current) { sessionState(t("Reconnecting"),"offline"); api.offline = true; transfers.render(current); }
    }
  }
  setTimeout(poll,document.hidden ? 5500 : 2100);
}
// Asked at both turns: a hidden tab asks less often, and says so, or the hub would take it for gone (2.1.1, N-399).
document.addEventListener("visibilitychange",()=>{if (current) refresh().catch(()=>{});});
// Closing the page says so at once; a page that's only reloading is back with its next question.
addEventListener("pagehide",()=>{
  if (current) fetch("/api/action",{method:"POST",keepalive:true,credentials:"same-origin",headers:{"Content-Type":"application/json","X-QEFTO":"1"},body:'{"op":"closing"}'}).catch(()=>{});
});
await start(); void poll();
