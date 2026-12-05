import {by,node,button,busy,notify,message,row,rows,bytes,setOptions,readCode,wireCode,credential,showPlayer,idPath} from "./ui.js";

const chunkSize = 1024 * 1024;
const active = status => ["accepted","uploading","transferring"].includes(status);
const done = status => ["complete","completed","ready"].includes(status);
const waiting = status => ["pending","offered"].includes(status);
const statusOf = item => String(item.status || "pending").toLowerCase();

export function createTransfers(api) {
  const sources = new Map(), codes = new Map(), workers = new Set(), inflight = new Map(), paused = new Map();
  // beta53 (owner): what this device is sending sits under the form; everything sent to it is on the Receive page.
  const target = by("sending"), inbox = by("incoming");
  const form = by("offer-form");
  let generation = 0;
  let observed = new Set();
  const announced = new Set();
  let sourceSession = "";

  function digest(input, progress) {
    return new Promise((resolve, reject) => {
      const worker = new Worker(new URL("./digest.js", import.meta.url));
      const job = {worker, stop: () => finish(reject, new DOMException("Stopped", "AbortError"))};
      function finish(callback, value) { workers.delete(job); worker.terminate(); callback(value); }
      workers.add(job);
      worker.onmessage = ({data}) => {
        if (data.error) finish(reject, Error(data.error));
        else if (data.hash) finish(resolve, data.hash);
        else progress?.(data.read, data.size);
      };
      worker.onerror = () => finish(reject, Error("Could not read the selected file."));
      worker.postMessage(input);
    });
  }


  form.addEventListener("submit", event => {
    event.preventDefault();
    busy(form.querySelector("button[type=submit]"), async () => {
      const version = generation;
      const to = by("recipient").value, state = api.state();
      const recipient = state.devices.find(device => String(device.id) === to) || (to === "host" && {name:"the host phone"});
      if (!recipient) throw Error("Choose a connected recipient.");
      // Files are sent from this device only; the shared library was removed in beta10 (it duplicated sending).
      const file = by("send-file").files[0];
      if (!file) throw Error("Choose a file to send.");
      message(by("offer-progress"), "Checking file integrity…");
      const hash = await digest({blob:file}, (read,size) => message(by("offer-progress"), "Checking file integrity · " + bytes(read) + " of " + bytes(size)));
      if (version !== generation) return;
      const result = await api.action("offer", {to, name:file.name, size:file.size, mime:file.type || "application/octet-stream", sha256:hash});
      if (version !== generation) return;
      if (!result.id || !result.code) throw Error("The host could not create this offer.");
      const id = String(result.id);
      if (file) sources.set(id, {file,hash});
      codes.set(id, {code:result.code, expires:Date.now() + Number(result.ttlMs)});
      by("send-file").value = "";
      message(by("offer-progress"), "Give the code below to " + recipient.name + ".");
      await api.refresh();
    }, error => message(by("offer-progress"), error.message, true));
  });

  async function send(item) {
    const id = String(item.id), source = sources.get(id);
    if (!source || inflight.has(id)) return;
    const abort = new AbortController();
    inflight.set(id, abort);
    const version = generation;
    try {
      let offset = Number(item.offset || 0);
      if (!Number.isSafeInteger(offset) || offset < 0 || offset > source.file.size) throw Error("Host returned an invalid resume position.");
      while (offset < source.file.size) {
        const end = Math.min(offset + chunkSize, source.file.size);
        const result = await api.request("/api/chunk/" + idPath(id) + "?offset=" + offset, {
          method:"PATCH", headers:{"Content-Type":"application/octet-stream"}, body:source.file.slice(offset,end), signal:abort.signal
        });
        if (Number(result.offset) !== end) throw Error("The file position changed. Resume to synchronize with the host.");
        offset = end;
      }
      if (abort.signal.aborted || version !== generation) return;
      await api.action("finish", {id, sha256:source.hash});
      notify("Transfer complete · " + item.name);
      sources.delete(id); paused.delete(id);
    } catch (error) {
      if (version === generation && !abort.signal.aborted) {
        paused.set(id, error.message);
        notify("Transfer paused. " + error.message, true);
      }
    } finally {
      if (inflight.get(id) === abort) inflight.delete(id);
      if (version === generation) await api.refresh().catch(() => {});
    }
  }

  async function reattach(file, item) {
    if (!file || file.size !== Number(item.size)) throw Error("Choose the original file with the same size.");
    const hash = await digest({blob:file});
    if (!/^[a-f0-9]{64}$/.test(String(item.sha256).toLowerCase())) throw Error("Create a new offer to verify this file.");
    if (hash !== String(item.sha256).toLowerCase()) throw Error("The selected file has a different SHA-256 digest.");
    sources.set(String(item.id), {file,hash}); paused.delete(String(item.id));
    await api.refresh();
  }
  function statusText(item) {
    const status = statusOf(item);
    if (waiting(status)) return "Waiting for recipient";
    if (done(status)) return "Verified by host";
    if (active(status)) return bytes(Number(item.offset || 0)) + " of " + bytes(Number(item.size));
    return ({declined:"Declined",expired:"Expired",failed:"Failed",cancelled:"Cancelled",canceled:"Cancelled"})[status] || status;
  }

  function offerRow(item, state) {
    const id = String(item.id), mine = String(item.from) === String(state.self.id), status = statusOf(item);
    const party = mine ? "To " + (item.toName || (item.to === "host" ? "host phone" : "recipient")) : "From " + (item.fromName || (item.from === "host" ? "host phone" : "sender"));
    const tile = row(item.name || "File", [party, bytes(Number(item.size)), statusText(item)].join(" · "), "send");
    if (mine && waiting(status) && codes.has(id)) {
      const field = node("div",null,"credential");
      const offerCode = codes.get(id); credential(field, offerCode.code, "Recipient code", offerCode.expires - Date.now());
      tile.body.append(field);
    }
    if (!mine && waiting(status)) {
      const accept = node("form",null,"actions");
      const code = node("input",null,"code-input row-code");
      code.type = "text"; code.placeholder = "Offer code"; code.maxLength = 8; code.required = true;
      code.setAttribute("aria-label", "Offer code for " + (item.name || "file"));
      code.autocomplete = "one-time-code"; code.autocapitalize = "characters"; code.spellcheck = false;
      wireCode(code);
      const confirm = node("button","Accept","silver"); confirm.type = "submit";
      accept.append(code,confirm); tile.body.append(accept);
      accept.addEventListener("submit", e => {
        e.preventDefault(); busy(confirm, async () => {
          await api.action("accept", {id,code:readCode(code)}); code.value = ""; await api.refresh();
        });
      });
    }
    if (waiting(status)) {
      tile.controls.append(button(mine ? "Cancel offer" : "Decline", async () => {
        await api.action("decline", {id}); await api.refresh();
      }));
    }
    if (active(status)) {
      const bar = node("progress");
      bar.max = Math.max(1, Number(item.size)); bar.value = Number(item.offset || 0);
      bar.setAttribute("aria-label", "File transfer progress"); tile.body.append(bar);
      if (mine && !item.fileId && !item.sourceFileId) {
        if (!sources.has(id)) {
          const pick = node("input"); pick.type = "file"; pick.setAttribute("aria-label", "Choose original file to resume");
          pick.addEventListener("change", () => busy(pick, () => reattach(pick.files[0], item), e => {notify(e.message,true); pick.value="";}));
          tile.body.append(node("p","Select the original file to resume from the host’s saved position."),pick);
        } else if (paused.has(id)) {
          tile.body.append(node("p",paused.get(id)));
          tile.controls.append(button("Resume", async () => { paused.delete(id); await api.refresh(); }));
        } else {
          tile.controls.append(button("Pause", async () => {
            paused.set(id,"Paused on this device.");
            inflight.get(id)?.abort(); render(api.state());
          }));
        }
      }
    }
    if (done(status) && !mine) {
      const path = "/api/received/" + idPath(id);
      const link = node("a","Save file","neutral"); link.href = path+"?download=1"; link.download = item.name || "transfer";
      tile.controls.append(link);
      if (/^(video|audio)\//.test(item.mime || "")) {
        tile.controls.append(button("Play", () => showPlayer(item.name, path, item.mime.startsWith("audio/"))));
      }
      if (/^[a-fA-F0-9]{64}$/.test(item.sha256 || "")) {
        tile.controls.append(button("Verify bytes", async () => {
          const hash = await digest({url:path});
          if (hash !== item.sha256.toLowerCase()) throw Error("File integrity check failed.");
          notify("SHA-256 verified on this device.");
        }));
      }
    }
    return tile.wrap;
  }

  function render(state) {
    if (!state?.self) return;
    const id = String(state.self.id);
    const targets = state.devices.filter(device => String(device.id) !== id);
    if (id !== "host" && !targets.some(device => device.id === "host")) targets.unshift({id:"host",name:"Host phone"});
    setOptions(by("recipient"),targets.map(device => [device.id,device.name]),"Choose a recipient");
    for (const item of state.offers) {
      const status = statusOf(item), key = String(item.id);
      if (!waiting(status)) codes.delete(key);
      if (!waiting(status) && !active(status)) { inflight.get(key)?.abort(); sources.delete(key); paused.delete(key); }
    }
    const available = new Set(state.offers.map(item=>String(item.id)));
    for (const key of observed) {
      if (!available.has(key)) { inflight.get(key)?.abort(); sources.delete(key); paused.delete(key); codes.delete(key); }
    }
    observed = available;
    const signature = item => JSON.stringify([{...item, ttlMs: undefined},codes.has(String(item.id)),sources.has(String(item.id)),paused.get(String(item.id))]);
    const mine = item => String(item.from) === id;
    rows(target, state.offers.filter(item => mine(item) && (waiting(statusOf(item)) || active(statusOf(item)))), signature, item => offerRow(item,state), "", "");
    const incoming = state.offers.filter(item => !mine(item));
    rows(inbox, incoming, signature, item => offerRow(item,state),
      "Nothing received yet","Files sent to this device appear here. Accept one with the sender's code.");
    // A badge on Receive while a file waits for its code there, and a nudge when a new one arrives elsewhere.
    const pending = incoming.filter(item => waiting(statusOf(item)));
    const badge = by("receive-badge");
    badge.hidden = pending.length === 0; badge.textContent = String(pending.length);
    for (const item of pending) if (!announced.has(String(item.id))) {
      announced.add(String(item.id));
      if (api.view() !== "receive") notify("New file from " + (item.fromName || "a device") + " · open Receive to accept it.");
    }
    for (const item of state.offers) {
      const key = String(item.id);
      if (inflight.size < 2 && String(item.from) === id && active(statusOf(item)) && sources.has(key) && !paused.has(key) && !inflight.has(key)) void send(item);
    }
  }

  function reset() {
    generation++; sourceSession="";
    for (const task of workers) task.stop();
    for (const transfer of inflight.values()) transfer.abort();
    inflight.clear(); sources.clear(); paused.clear(); codes.clear(); observed.clear();
    form.reset(); target.replaceChildren(); inbox.replaceChildren(); announced.clear(); by("receive-badge").hidden = true; message(by("offer-progress"));
  }
  return {render,reset};
}
