import {by,node,button,busy,bytes,notify,message,setOptions,row,rows,readCode,wireCode,showPlayer,showCredential,turnOffPlayer,checkable,idPath} from "./ui.js";
import {createTransfers} from "./transfer.js";

let current = null, sessionEpoch = 0, pendingRefresh = null, refreshAgain = false;
let view = "downloads", activeFile = "", unlockedFile = "", inspected = null, inspectGeneration = 0;
let kind = "video";
const choices = {video:{format:"",quality:null}, audio:{format:"",quality:null}};
const videoFormats = [["mp4","MP4"],["mkv","MKV"]], audioFormats = [["mp3","MP3"],["m4a","M4A"],["opus","Opus"],["flac","FLAC"],["wav","WAV"]];
const api = {request,action,state:()=>current,refresh};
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
  turnOffPlayer(); activeFile = ""; unlockedFile = "";
  by("workspace").hidden = true; by("gate").hidden = false;
  by("vault-password").value = ""; by("media-url").value = ""; by("pair-code").value = "";
  by("vault-note").value = ""; by("jobs").replaceChildren(); by("files").replaceChildren();
  by("devices").replaceChildren(); by("tool-notices").replaceChildren(); by("convert-sources").replaceChildren();
  by("convert-sources").removeAttribute("data-files"); by("credential-value").replaceChildren();
  for (const field of ["vault-file","vault-payload","recipient","library-offer-file"]) setOptions(by(field),[]);
  inspected = null; inspectGeneration++; by("media-inspection").hidden = true; by("media-title").textContent = "";
  by("caption-list").replaceChildren(); view = "downloads";
  Object.assign(choices.video,{format:"",quality:null}); Object.assign(choices.audio,{format:"",quality:null});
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
    if (method !== "GET") headers.set("X-PRISM","1");
    const response = await fetch(path,{...options,method,headers,signal:controller.signal,cache:"no-store",credentials:"same-origin",redirect:"error"});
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
      current = {...data,devices:data.devices || [], jobs:data.jobs || [], files:data.files || [],offers:data.offers || [],presets:data.presets || {},notices:data.notices || []};
      render(current);
    } while (refreshAgain);
  })().finally(()=>{pendingRefresh=null;});
  return pendingRefresh;
}
function selectView(name, focus = false) {
  if (name === "devices" && !current?.self.host) name = "downloads";
  view = name;
  for (const pane of document.querySelectorAll("[data-pane]")) pane.hidden = pane.dataset.pane !== name;
  for (const nav of document.querySelectorAll("[data-view]")) {
    if (nav.dataset.view === name) nav.setAttribute("aria-current","page");
    else nav.removeAttribute("aria-current");
  }
  if (focus) {
    const heading = document.querySelector('[data-pane="' + name + '"] h1');
    heading?.focus({preventScroll:true});
    if (heading && window.scrollY > heading.getBoundingClientRect().height + 120) window.scrollTo({top:0});
  }
}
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

function url() {
  const value = by("media-url").value.trim();
  let parsed;
  try { parsed = new URL(value); } catch { throw Error("Enter a complete HTTP or HTTPS media link."); }
  if (!["http:","https:"].includes(parsed.protocol) || parsed.username || parsed.password) throw Error("Enter an HTTP or HTTPS media link.");
  return value;
}
function formatControls() {
  const audio = kind === "audio", saved = choices[kind], preset = current?.presets || {};
  const configured = preset[kind];
  const preferred = typeof configured === "string" ? configured : configured?.format;
  const formats = audio ? audioFormats : videoFormats;
  setOptions(by("format"),formats,"",saved.format || preferred || formats[0][0]);
  const quality = audio ? [["","Best available"],["320","320 kbps"],["256","256 kbps"],["192","192 kbps"],["128","128 kbps"]] :
    [["0","Best available"],...Array.from(new Set(inspected?.heights?.length ? inspected.heights.map(Number) : [2160,1440,1080,720,480,360])).filter(Number.isFinite).filter(n=>n>0).sort((a,b)=>b-a).map(n=>[String(n),n+"p"])];
  by("quality-label").textContent = audio ? "Bitrate" : "Resolution";
  by("quality-field").hidden = audio && ["flac","wav"].includes(by("format").value);
  const best = audio ? "" : "0";
  const preferredQuality = (typeof configured === "object" ? configured?.quality : undefined) ?? (audio ? preset.bitrate : preset.height) ?? best;
  setOptions(by("quality"),quality,"",saved.quality ?? String(preferredQuality));
  by("kind-video").setAttribute("aria-pressed",String(!audio)); by("kind-audio").setAttribute("aria-pressed",String(audio));
  by("caption-field").hidden = audio || !inspected?.captions?.length;
}
function setKind(value) { kind=value; formatControls(); }
by("kind-video").addEventListener("click",()=>setKind("video")); by("kind-audio").addEventListener("click",()=>setKind("audio"));
by("format").addEventListener("change",()=>{choices[kind].format=by("format").value; formatControls();});
by("quality").addEventListener("change",()=>{choices[kind].quality=by("quality").value;});
by("media-url").addEventListener("input",()=>{
  inspectGeneration++; inspected=null; by("media-inspection").hidden=true; by("caption-list").replaceChildren(); formatControls();
});
by("inspect").addEventListener("click",()=>busy(by("inspect"),async()=>{
  const link = url(), epoch = inspectGeneration, session = sessionEpoch;
  by("inspect").textContent = "Inspecting…";
  try {
    const data = await action("analyze",{url:link});
    if (epoch !== inspectGeneration || session !== sessionEpoch || by("media-url").value.trim() !== link) return;
    inspected = data; by("media-title").textContent = data.title || "Link inspected";
    by("media-inspection").hidden=false;
    by("caption-list").replaceChildren(...(data.captions || []).map(track=>checkable(track.name || track.key,track.key,"caption")));
    const languages = (data.languages || []).map(item=>typeof item === "string" ? [item,item] : [item.key || item.code,item.name || item.code]);
    by("language-row").hidden=languages.length < 2;
    setOptions(by("language"),[["","Original"],...languages]);
    formatControls();
  } finally { by("inspect").textContent = "Inspect link"; }
}));
by("download-form").addEventListener("submit",event=>{
  event.preventDefault(); busy(event.currentTarget.querySelector("button[type=submit]"),async()=>{
    const captionKeys = kind === "video" && inspected ? Array.from(by("caption-list").querySelectorAll("input:checked"),item=>item.value) : [];
    if (captionKeys.length > 12) throw Error("Choose up to twelve subtitle tracks.");
    const result = await action("enqueue", {url:url(),kind,format:by("format").value,quality:by("quality-field").hidden ? "" : by("quality").value,
      language:inspected && !by("language-row").hidden ? by("language").value : "", title:inspected?.title || "", subtitles:captionKeys.length>0,captionKeys});
    await refresh(); selectView("queue",true); notify(result.message || "Download added to the queue.");
  });
});
function renderJobs(state) {
  rows(by("jobs"),state.jobs,JSON.stringify,item=>{
    const tile = row(item.title || "Download",[item.status,item.detail].filter(Boolean).join(" · "),"down");
    if (Number(item.percent)>0 && Number(item.percent)<100 && !item.dismissible) {
      const p = node("progress"); p.max=100; p.value=Number(item.percent); p.setAttribute("aria-label","Download progress"); tile.body.append(p);
    }
    const retry = item.retryable || ["failed","cancelled","canceled"].includes(String(item.status).toLowerCase());
    if (retry) tile.controls.append(button("Retry",async()=>{await action("retry",{id:item.id}); await refresh();}));
    if (["queued","downloading","processing"].includes(String(item.status).toLowerCase())) tile.controls.append(button("Cancel",async()=>{await action("cancel",{id:item.id}); await refresh();}));
    if (item.fileId) tile.controls.append(button("Show in Library",()=>{
      selectView("files",true);
      const found = Array.from(by("files").children).find(child=>child.dataset.id===String(item.fileId));
      const target = found?.querySelector("button,a");
      if (target) {target.focus({preventScroll:true}); found.scrollIntoView({block:"nearest"});}
    }));
    if (item.retryCaptions) tile.controls.append(button("Retry subtitles",async()=>{await action("retryCaptions",{id:item.id}); await refresh();}));
    if (item.dismissible) {
      const close = button("×",async()=>{await action("dismiss",{id:item.id}); await refresh();},"icon-button");
      close.setAttribute("aria-label","Dismiss " + (item.title || "download")); tile.wrap.append(close);
    }
    return tile.wrap;
  },"Your queue is empty","Add a video or audio link from Download.");
}
function openUnlock(file) {
  unlockedFile=String(file.id);
  by("unlock-filename").textContent=file.name; by("unlock-code").value=""; message(by("unlock-message"));
  by("code-dialog").showModal(); by("unlock-code").focus();
}
wireCode(by("unlock-code"));
by("unlock-form").addEventListener("submit",event=>{
  event.preventDefault(); busy(event.currentTarget.querySelector("button[type=submit]"),async()=>{
    await action("unlockFile",{id:unlockedFile,code:readCode(by("unlock-code"))});
    by("code-dialog").close(); await refresh(); notify("File unlocked for this session.");
  },error=>message(by("unlock-message"),error.message,true));
});
by("unlock-close").addEventListener("click",()=>by("code-dialog").close());
by("code-dialog").addEventListener("close",()=>{unlockedFile=""; by("unlock-code").value=""; message(by("unlock-message"));});
by("credential-close").addEventListener("click",()=>by("credential-dialog").close());
by("credential-dialog").addEventListener("close",()=>by("credential-value").replaceChildren());
by("player-close").addEventListener("click",()=>by("player").close());
by("player").addEventListener("close",()=>{activeFile=""; turnOffPlayer();});

function renderFiles(state) {
  const permitted = file => state.self.host || !file.private || file.allowed;
  const available = state.files.filter(permitted), options = available.map(f=>[f.id,f.name]);
  if (activeFile && !available.some(f=>String(f.id) === activeFile) && by("player").open) by("player").close();
  rows(by("files"),state.files,item=>JSON.stringify([item,state.self.host]),item=>{
    const isAudio = (item.mime || "").startsWith("audio/"), isVideo = (item.mime || "").startsWith("video/");
    const tile = row(item.name,[bytes(Number(item.size)),item.private ? "Private" : "Shared",item.mime].filter(Boolean).join(" · "),item.private ? "key" : "folder");
    if (!permitted(item)) {tile.controls.append(button("Enter viewing code",()=>openUnlock(item))); return tile.wrap;}
    const path = "/api/file/" + idPath(item.id);
    if (isVideo || isAudio) tile.controls.append(button(isAudio ? "Listen" : "Play",()=>{activeFile=String(item.id); showPlayer(item.name,path,isAudio);},"silver"));
    const save = node("a","Save file","neutral"); save.href=path+"?download=1"; save.download=item.name; tile.controls.append(save);
    if (item.private && state.self.host) tile.controls.append(button("Viewer code",async()=>{
      const result=await action("fileCode",{id:item.id}); showCredential("File viewing code",item.name,result.code,result.ttlMs);
    }));
    return tile.wrap;
  },"No shared files","The host can add files from Local Hub on the phone.");
  setOptions(by("vault-file"),options,"Choose a file"); setOptions(by("vault-payload"),options,"Choose a file");
  const sourceList = by("convert-sources"), signature = JSON.stringify(options);
  if (sourceList.dataset.files !== signature) {
    const selected = new Set(Array.from(sourceList.querySelectorAll("input:checked"),el=>el.value));
    sourceList.replaceChildren(...options.map(([id,name])=>{
      const label=checkable(name,id,"convert"); label.querySelector("input").checked=selected.has(String(id)); return label;
    }));
    if (!options.length) sourceList.append(node("p","No accessible files","hint"));
    sourceList.dataset.files=signature;
  }
  const notices = by("tool-notices"), list = state.notices.map(n=>typeof n==="string"?n:n.message).filter(Boolean);
  if (notices.dataset.items!==JSON.stringify(list)) {
    notices.replaceChildren(...list.map(line=>node("p",line))); notices.dataset.items=JSON.stringify(list);
  }
}
by("convert-form").addEventListener("submit",event=>{
  event.preventDefault(); busy(event.currentTarget.querySelector("button[type=submit]"),async()=>{
    const selected=Array.from(by("convert-sources").querySelectorAll("input:checked"));
    if (!selected.length) throw Error("Select one or more files.");
    const format=by("convert-format").value;
    const ids=selected.map(input=>input.value);
    await action("convert",ids.length===1 ? {id:ids[0],format} : {ids,format});
    selected.forEach(input=>{input.checked=false;});
    await refresh(); notify(ids.length === 1 ? "Conversion submitted." : ids.length+" conversions submitted.");
  });
});
by("vault-mode").addEventListener("change",()=>{
  const create=by("vault-mode").value==="enc";
  by("vault-source-label").textContent=create ? "Carrier video" : "Vault video";
  by("vault-payload-row").hidden=!create; by("vault-payload").required=create;
});
by("vault-form").addEventListener("submit",event=>{
  event.preventDefault(); busy(event.currentTarget.querySelector("button[type=submit]"),async()=>{
    const mode=by("vault-mode").value, id=by("vault-file").value, payload={id,mode,password:by("vault-password").value};
    if (mode==="enc") {
      if (id===by("vault-payload").value) throw Error("Choose a separate file to protect.");
      payload.payloadId=by("vault-payload").value; payload.note=by("vault-note").value;
    }
    const result=await action("vault",payload);
    by("vault-password").value=""; by("vault-note").value="";
    await refresh(); notify(result.message || "Vault operation submitted.");
  });
});
function renderDevices(state) {
  const devices=state.devices.filter(d=>String(d.id)!==String(state.self.id));
  rows(by("devices"),devices,JSON.stringify,item=>{
    const tile=row(item.name || "Paired device","Connected","devices");
    tile.controls.append(button("End session",async()=>{
      await action("revoke",{id:item.id});
      window.prismRevokeViewer(String(item.id)); await refresh(); notify("Session ended.");
    })); return tile.wrap;
  },"No paired devices","Devices appear here after they enter a pairing code.");
}
/** Shared clipboard: newest first; copy or open links; remove your own posts. */
function renderClips(state) {
  rows(by("clips"), state.clips || [], item => JSON.stringify([item.id, item.text]), item => {
    const tile = row(item.from === "host" ? "From the host phone" : "From " + (item.fromName || "a device"), "", "send");
    const text = node("p", item.text, "clip-text");
    tile.body.insertBefore(text, tile.controls);
    if (navigator.clipboard?.writeText) tile.controls.append(button("Copy", async () => { await navigator.clipboard.writeText(item.text); notify("Copied."); }));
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
    await action("clip", {text}); by("clip-text").value = ""; await refresh(); notify("Shared with your devices.");
  });
});
function render(state) {
  by("gate").hidden=true; by("workspace").hidden=false;
  sessionState(state.self.host ? "Host phone" : state.self.name || "Paired", "online");
  for(const item of document.querySelectorAll(".host-only")) item.hidden=!state.self.host;
  selectView(view); formatControls(); renderJobs(state); renderFiles(state); transfers.render(state); renderBroadcast(state); renderClips(state);
  if(state.self.host) renderDevices(state);
}
/** A running broadcast opens in its own player page; viewers there need the host's 15-second code. */
function renderBroadcast(state) {
  const b = state.broadcast || {};
  by("broadcast-idle").hidden = !!b.active;
  by("broadcast-live").hidden = !b.active;
  if (!b.active) return;
  by("broadcast-title").textContent = b.title || "Broadcast";
  by("broadcast-detail").textContent = [b.screen ? "Live screen" : b.files + (b.files === 1 ? " file" : " files"),
    b.otp ? "Ask the host for a viewer code" : "Open to everyone on this network"].join(" · ");
  by("broadcast-open").href = "/b/" + encodeURIComponent(b.id);
}
async function start() {
  try {
    await refresh();
  } catch(error) {
    if (error.status===401) sessionState("Awaiting pairing");
    else {
      sessionState("Host unavailable","offline");
      message(by("pair-message"),error.message || "Open the HTTPS address shown on the host phone.",true);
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
