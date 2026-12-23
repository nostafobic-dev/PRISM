import {by,node,button,busy,notify,message,setOptions,row,rows,readCode,wireCode,turnOffPlayer,copyText,plainLink} from "./ui.js";
import {createTransfers,targets} from "./transfer.js";
import {followTheme} from "./theme.js";

let current = null, sessionEpoch = 0, pendingRefresh = null, refreshAgain = false;
// Downloads, the queue, the shared library and the converter were removed in beta10: downloading belongs in the
// QEFTO app, and the library duplicated sending a file.
let view = "transfers";
const api = {request,action,state:()=>current,refresh,view:()=>view,pendingFiles:0};
// beta91 (owner): texts and a broadcast starting are announced like files. What this page has already seen: the texts
// (those on the clipboard when it paired aren't news) and the broadcast it was told about or dismissed.
let seenTexts = null, liveSeen = "", liveDismissed = "";
const toldTexts = new Set();
const transfers = createTransfers(api);

function sessionState(label, state = "") {
  const status = by("session-status");
  status.className = "connection" + (state ? " " + state : "");
  status.querySelector("span").textContent = label; status.title = label;
}
function resetSession(ended) {
  sessionEpoch++; current = null;
  transfers.reset();
  for (const dialog of document.querySelectorAll("dialog[open]")) dialog.close();
  turnOffPlayer();
  by("workspace").hidden = true; by("gate").hidden = false;
  by("pair-code").value = "";
  by("devices").replaceChildren(); by("credential-value").replaceChildren();
  setOptions(by("recipient"),[]); by("clip-to").value = ""; setOptions(by("clip-to"),[["all","Everyone"]],"","all");
  view = "transfers";
  seenTexts = null; toldTexts.clear(); liveSeen = ""; liveDismissed = ""; by("live-banner").hidden = true; by("live-dot").hidden = true;
  by("received-texts").replaceChildren(); by("texts-head").hidden = true;
  sessionState("Awaiting pairing");
  if (ended) {message(by("pair-message"),"Your session ended. Get a new pairing code from the host."); by("pair-code").focus();}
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
        if (response.ok) throw Error("This page could not read the local host.");
      }
    }
    if (!response.ok) {
      const invalid = response.status === 401 && path !== "/api/pair";
      if (invalid && current) resetSession(true);
      const error = Error(typeof data?.error === "string" ? data.error : (response.status === 401 ? "Pair this device to continue." : "The host could not complete the request."));
      error.status = response.status; throw error;
    }
    return data || {};
  } catch (error) {
    if (timedOut) throw Error("The host took too long to respond. Check the local connection.");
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
      const epoch = sessionEpoch, data = await request("/api/state");
      if (epoch !== sessionEpoch) continue;
      if (!data.self?.id) throw Error("The phone returned an invalid session.");
      current = {...data,devices:data.devices || [],offers:data.offers || []};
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
  const nav = event.target.closest("[data-view]"); if (nav) selectView(nav.dataset.view,true);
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
    if (!name) throw Error("Give this device a name.");
    message(by("pair-message"),"Pairing…");
    await post("/api/pair",{name,code}); sessionEpoch++;
    by("pair-code").value = ""; await refresh();
    message(by("pair-message")); selectView(view,true);
  },error=>message(by("pair-message"),error.message,true));
});

by("credential-close").addEventListener("click",()=>by("credential-dialog").close());
by("credential-dialog").addEventListener("close",()=>by("credential-value").replaceChildren());
by("player-close").addEventListener("click",()=>by("player").close());
by("live-banner-close").addEventListener("click",()=>{ liveDismissed = current?.broadcast?.id || ""; by("live-banner").hidden = true; });
by("live-banner-watch").addEventListener("click",()=>{ liveDismissed = liveSeen = current?.broadcast?.id || ""; });
by("player").addEventListener("close",()=>turnOffPlayer());

function renderDevices(state) {
  const devices=state.devices.filter(d=>String(d.id)!==String(state.self.id));
  rows(by("devices"),devices,JSON.stringify,item=>{
    const tile=row(item.name || "Paired device","Connected","devices");
    tile.controls.append(button("End session",async()=>{
      await action("revoke",{id:item.id});
      window.qeftoRevokeViewer(String(item.id)); await refresh(); notify("Session ended.");
    })); return tile.wrap;
  },"No paired devices","Devices appear here after they enter a pairing code.");
}
/** 373 (owner): who a text is for, like Send's recipient, with Everyone first. When the chosen one leaves it asks again: a text meant for one device never goes to all of them instead. */
function renderClipTo(state) {
  const select = by("clip-to"), others = targets(state);
  const chosen = select.value === "all" || others.some(([id]) => id === select.value);
  setOptions(select, [["all","Everyone"],...others], chosen ? "" : "Choose who gets it", chosen ? select.value : "");
}
const audience = item => item.audience ? " · " + item.audience : "";
/** Shared clipboard: newest first; copy or open links; remove your own posts. */
function renderClips(state) {
  renderClipTo(state);
  rows(by("clips"), state.clips || [], item => JSON.stringify([item.id, item.text]), item => {
    const own = String(item.from) === String(state.self.id);
    const tile = row((own ? "From this device" : item.from === "host" ? "From the host phone" : "From " + (item.fromName || "a device")) + audience(item), "", "send");
    const text = node("p", item.text, "clip-text");
    tile.body.insertBefore(text, tile.controls);
    tile.controls.append(button("Copy", async () => { await copyText(item.text); notify("Copied."); }));
    if (/^https?:\/\/\S+$/i.test(item.text.trim())) {
      const open = node("a", "Open", "button neutral"); open.href = item.text.trim(); open.target = "_blank"; open.rel = "noopener noreferrer";
      tile.controls.append(open);
    }
    if (String(item.from) === String(state.self.id) || state.self.host) tile.controls.append(button("Remove", async () => { await action("clipRemove", {id:item.id}); await refresh(); }));
    return tile.wrap;
  }, "Nothing shared yet", "Text sent from the phone or another device appears here.");
}
by("clip-form").addEventListener("submit", event => {
  event.preventDefault();
  busy(event.submitter || by("clip-form").querySelector("button"), async () => {
    const text = by("clip-text").value.trim();
    if (!text) throw Error("Type something to share.");
    const to = by("clip-to"), everyone = to.value === "all";
    if (!to.value) throw Error("Choose who gets it.");
    const name = to.selectedOptions[0].textContent;
    await action("clip", everyone ? {text} : {text, to:[to.value]});
    by("clip-text").value = ""; await refresh(); notify(everyone ? "Shared with everyone in the hub." : "Sent to " + name + ".");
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
    else if (!toldTexts.has(item.id)) { toldTexts.add(item.id); notify("Text from " + (item.from === "host" ? "the host phone" : item.fromName || "a device") + " · open Receive to copy it."); }
  }
  const unseen = theirs.filter(item => !seenTexts.has(item.id));
  const badge = by("receive-badge"), total = (api.pendingFiles || 0) + unseen.length;
  badge.hidden = total === 0; badge.textContent = String(total);
  by("texts-head").hidden = theirs.length === 0;
  rows(by("received-texts"), theirs.slice(0, 20), item => JSON.stringify([item.id, item.text, unseen.includes(item)]), item => {
    const tile = row((item.from === "host" ? "From the host phone" : "From " + (item.fromName || "a device")) + audience(item), "", "list");
    if (unseen.includes(item)) tile.wrap.classList.add("unseen");
    tile.body.insertBefore(node("p", item.text, "clip-text"), tile.controls);
    tile.controls.append(button("Copy", async () => { await copyText(item.text); notify("Copied."); }));
    if (/^https?:\/\/\S+$/i.test(item.text.trim())) {
      const open = node("a", "Open", "button neutral"); open.href = item.text.trim(); open.target = "_blank"; open.rel = "noopener noreferrer";
      tile.controls.append(open);
    }
    return tile.wrap;
  }, "", "");
}
function render(state) {
  const first = by("workspace").hidden;
  by("gate").hidden=true; by("workspace").hidden=false;
  if (first) requestAnimationFrame(moveGlow);
  sessionState(state.self.host ? "Host phone" : state.self.name || "Paired", "online");
  for(const item of document.querySelectorAll(".host-only")) item.hidden=!state.self.host;
  selectView(view); transfers.render(state); renderBroadcast(state); renderClips(state); renderTexts(state);
  if(state.self.host) renderDevices(state);
}
/** A running broadcast opens in its own player page; this paired browser joins it as it is (beta69: no codes, no links). */
function renderBroadcast(state) {
  const b = state.broadcast || {};
  by("broadcast-idle").hidden = !!b.active;
  by("broadcast-live").hidden = !b.active;
  // beta91: a dot on Broadcast until you look, and a Watch banner on the other pages until you dismiss it.
  if (b.active && view === "live") liveSeen = b.id;
  by("live-dot").hidden = !b.active || liveSeen === b.id || state.self.host;
  const banner = by("live-banner");
  banner.hidden = !b.active || state.self.host || view === "live" || liveDismissed === b.id;
  if (!b.active) return;
  if (!banner.hidden) {
    by("live-banner-title").textContent = (b.screen ? "The host phone is live" : "A broadcast started") + " · " + (b.title || "Broadcast");
    by("live-banner-detail").textContent = b.screen ? "Live screen" : b.party ? "Watch party" : b.files + (b.files === 1 ? " video" : " videos");
    by("live-banner-watch").href = "/b/" + encodeURIComponent(b.id);
  }
  by("broadcast-title").textContent = b.title || "Broadcast";
  by("broadcast-detail").textContent = [b.screen ? "Live screen" : b.files + (b.files === 1 ? " file" : " files"),
    b.party ? "Watch party on" : "For devices paired with this hub"].join(" · ");
  by("broadcast-open").href = "/b/" + encodeURIComponent(b.id);
}
async function start() {
  try {
    await refresh();
  } catch(error) {
    if (error.status===401) sessionState("Awaiting pairing");
    else {
      sessionState("Host unavailable","offline");
      message(by("pair-message"),error.message || "Open the address shown on the host phone.",true);
    }
  }
}
async function poll() {
  if (current) {
    try { await refresh(); } catch (error) {
      if (current) sessionState("Reconnecting","offline");
    }
  }
  setTimeout(poll,document.hidden ? 5500 : 2100);
}
document.addEventListener("visibilitychange",()=>{if (!document.hidden && current) refresh().catch(()=>{});});
await start(); void poll();
