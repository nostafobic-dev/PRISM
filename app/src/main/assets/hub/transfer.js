import {by,node,button,busy,notify,message,row,rows,bytes,setOptions,readCode,wireCode,credential,showPlayer,idPath} from "./ui.js";
import {t} from "./lang.js";

// beta83: 8 MiB pieces (from 1 MiB), so a browser makes eight times fewer round trips.
const chunkSize = 8 * 1024 * 1024;
/** Who this device can send to, for a select: the others in the hub, the hub's phone always. */
export function targets(state) {
  const id = String(state.self.id), others = state.devices.filter(device => String(device.id) !== id);
  if (id !== "host" && !others.some(device => device.id === "host")) others.unshift({id:"host",name:t("Host phone")});
  return others.map(device => [String(device.id),device.name]);
}
const active = status => ["accepted","uploading","transferring"].includes(status);
const done = status => ["complete","completed","ready"].includes(status);
const waiting = status => ["pending","offered"].includes(status);
const statusOf = item => String(item.status || "pending").toLowerCase();

export function createTransfers(api) {
  const sources = new Map(), codes = new Map(), workers = new Set(), inflight = new Map(), paused = new Map();
  // beta83 (owner: the sender couldn't see the progress): what this page has sent of each upload, painted per piece.
  const live = new Map();
  // beta53 (owner): what this device is sending sits under the form; everything sent to it is on the Receive page.
  const target = by("sending"), inbox = by("incoming");
  const form = by("offer-form");
  let generation = 0;
  let observed = new Set();
  const announced = new Set();
  let sourceSession = "";

  function digest(input, progress) {
    let stop = () => {};
    const promise = new Promise((resolve, reject) => {
      const worker = new Worker(new URL("./digest.js", import.meta.url));
      const job = {worker, stop: () => finish(reject, new DOMException(t("Stopped"), "AbortError"))};
      stop = job.stop;
      function finish(callback, value) { workers.delete(job); worker.terminate(); callback(value); }
      workers.add(job);
      worker.onmessage = ({data}) => {
        if (data.error) finish(reject, Error(data.error));
        else if (data.hash) finish(resolve, data.hash);
        else progress?.(data.read, data.size);
      };
      worker.onerror = () => finish(reject, Error(t("Could not read the selected file.")));
      worker.postMessage(input);
    });
    promise.stop = () => stop();
    return promise;
  }

  /**
   * beta83 (owner: "it first checks the integrity, and then sends … it takes twice"): the file's SHA-256 is worked out
   * in the background from the moment it's offered, while the recipient accepts and the bytes go up; the hub hashes
   * what arrives and compares the two at the end, so the check is as strict as before without its own wait.
   */
  function fingerprint(file) {
    const source = {file, hashed: 0, id: ""};
    source.hash = digest({blob:file}, read => { source.hashed = read; if (source.id) paint(source.id); });
    source.hash.catch(() => {});
    return source;
  }

  /** Forgets a file this page was sending, and stops checking it if that's still going (beta83). */
  function drop(key) {
    sources.get(key)?.hash?.stop?.();
    sources.delete(key); live.delete(key);
  }

  /** Updates an upload's row in place (bar, numbers, speed), without rebuilding it. */
  function paint(id) {
    const tile = target.querySelector('[data-id="' + CSS.escape(id) + '"]');
    const item = api.state()?.offers.find(offer => String(offer.id) === id);
    if (!tile || !item) return;
    const bar = tile.querySelector("progress"), text = tile.querySelector(".transfer-progress");
    const now = progressOf(item);
    if (bar) { bar.max = Math.max(1, Number(item.size)); bar.value = now.done; }
    if (text) text.textContent = now.text;
  }

  /** How far an upload of this page's is, in bytes and words: sent, speed, time left, then the final check. */
  function progressOf(item) {
    const id = String(item.id), size = Number(item.size), state = live.get(id), source = sources.get(id);
    const done = Math.max(Number(item.offset || 0), state?.sent || 0);
    if (state?.checking) {
      const left = source && size > 0 && source.hashed < size ? t("Checking the file · {}%…", Math.floor(100 * source.hashed / size)) : t("Checking the file…");
      return {done: size, text: left};
    }
    let text = t("{} of {}", bytes(done), bytes(size));
    if (state && state.sent > state.from) {
      const seconds = (performance.now() - state.started) / 1000;
      const rate = (state.sent - state.from) / Math.max(seconds, 0.25);
      text += " · " + bytes(rate) + "/s";
      const left = (size - done) / Math.max(rate, 1);
      if (done < size && seconds > 1.5) text += " · " + (left < 60 ? t("{} s left", Math.max(1, Math.round(left))) : t("{} min left", Math.round(left / 60)));
    }
    return {done, text};
  }


  form.addEventListener("submit", event => {
    event.preventDefault();
    busy(form.querySelector("button[type=submit]"), async () => {
      const version = generation;
      const to = by("recipient").value, state = api.state();
      const recipient = state.devices.find(device => String(device.id) === to) || (to === "host" && {name:"", host:true});
      if (!recipient) throw Error(t("Choose a connected recipient."));
      // Files are sent from this device only; the shared library was removed in beta10 (it duplicated sending).
      const file = by("send-file").files[0];
      if (!file) throw Error(t("Choose a file to send."));
      // beta83: offered at once; the integrity check runs beside the upload (see fingerprint).
      const source = fingerprint(file);
      let result;
      try { result = await api.action("offer", {to, name:file.name, size:file.size, mime:file.type || "application/octet-stream", sha256:""}); }
      catch (error) { source.hash.stop(); throw error; }
      if (version !== generation) { source.hash.stop(); return; }
      if (!result.id) { source.hash.stop(); throw Error(t("The host could not create this offer.")); }
      const id = String(result.id);
      source.id = id;
      sources.set(id, source);
      by("send-file").value = "";
      // beta55 (owner): no transfer code; the recipient is asked and accepts.
      message(by("offer-progress"), recipient.host || !recipient.name ? t("Sent. Waiting for the host phone to accept.") : t("Sent. Waiting for {} to accept.", recipient.name));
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
      if (!Number.isSafeInteger(offset) || offset < 0 || offset > source.file.size) throw Error(t("Host returned an invalid resume position."));
      live.set(id, {sent: offset, from: offset, started: performance.now(), checking: false});
      // The form's line said "waiting to accept"; the row under it shows the upload now.
      message(by("offer-progress"));
      while (offset < source.file.size) {
        const end = Math.min(offset + chunkSize, source.file.size);
        const result = await api.request("/api/chunk/" + idPath(id) + "?offset=" + offset, {
          method:"PATCH", headers:{"Content-Type":"application/octet-stream"}, body:source.file.slice(offset,end), signal:abort.signal
        });
        if (Number(result.offset) !== end) throw Error(t("The file position changed. Resume to synchronize with the host."));
        offset = end;
        live.get(id).sent = end; paint(id);
      }
      if (abort.signal.aborted || version !== generation) return;
      live.get(id).checking = true; paint(id);
      const hash = await source.hash;
      if (abort.signal.aborted || version !== generation) return;
      await api.action("finish", {id, sha256:hash});
      notify(t("Transfer complete · {}", item.name));
      sources.delete(id); paused.delete(id);
    } catch (error) {
      if (version === generation && !abort.signal.aborted) {
        paused.set(id, error.message);
        notify(t("Transfer paused. {}", error.message), true);
      }
    } finally {
      if (inflight.get(id) === abort) inflight.delete(id);
      live.delete(id);
      if (version === generation) await api.refresh().catch(() => {});
    }
  }

  async function reattach(file, item) {
    if (!file || file.size !== Number(item.size)) throw Error(t("Choose the original file with the same size."));
    const id = String(item.id);
    if (/^[a-f0-9]{64}$/i.test(String(item.sha256 || ""))) {
      // Offered with its digest (before beta83): check it's the same file before going on.
      const hash = await digest({blob:file});
      if (hash !== String(item.sha256).toLowerCase()) throw Error(t("The selected file has a different SHA-256 digest."));
      sources.set(id, {file, hash: Promise.resolve(hash), hashed: file.size, id});
    } else {
      // beta83: checked at the end with the rest; a different file of the same size fails there.
      const source = fingerprint(file); source.id = id; sources.set(id, source);
    }
    paused.delete(id);
    await api.refresh();
  }
  function statusText(item, mine) {
    const status = statusOf(item);
    if (waiting(status)) return mine ? t("Waiting for them to accept") : t("Wants to send you this");
    // 2.1.0 (371): saved here, and the copy the phone made for sending it is gone.
    if (done(status)) return !mine && item.gone ? t("Saved") : t("Checked");
    if (active(status)) return mine ? t("Sending") : t("{} of {}", bytes(Number(item.offset || 0)), bytes(Number(item.size)));
    return ({declined:t("Declined"),expired:t("Expired"),failed:t("Failed"),cancelled:t("Cancelled"),canceled:t("Cancelled")})[status] || status;
  }

  function offerRow(item, state) {
    const id = String(item.id), mine = String(item.from) === String(state.self.id), status = statusOf(item);
    const party = mine ? (item.toName ? t("To {}", item.toName) : item.to === "host" ? t("To the host phone") : t("To a device"))
      : item.fromName ? t("From {}", item.fromName) : item.from === "host" ? t("From the host phone") : t("From a device");
    const tile = row(item.name || t("File"), [party, bytes(Number(item.size)), statusText(item, mine)].join(" · "), "send");
    // beta55 (owner): no code to read out; the recipient simply accepts or declines.
    if (!mine && waiting(status)) {
      const accept = button(t("Accept"), async () => { await api.action("accept", {id}); await api.refresh(); notify(item.name ? t("Receiving {}.", item.name) : t("Receiving the file.")); }, "silver");
      tile.controls.append(accept);
    }
    if (waiting(status)) {
      tile.controls.append(button(mine ? t("Cancel") : t("Decline"), async () => {
        await api.action("decline", {id}); await api.refresh();
      }));
    }
    if (active(status)) {
      const bar = node("progress");
      const now = mine ? progressOf(item) : {done: Number(item.offset || 0)};
      bar.max = Math.max(1, Number(item.size)); bar.value = now.done;
      bar.setAttribute("aria-label", t("File transfer progress")); tile.body.insertBefore(bar, tile.controls);
      // beta83: the sender's own numbers, updated with every piece (speed and time left), above the buttons.
      if (mine) { const text = node("p", now.text, "transfer-progress"); text.setAttribute("aria-live", "polite"); tile.body.insertBefore(text, tile.controls); }
      if (mine && !item.fileId && !item.sourceFileId) {
        if (!sources.has(id)) {
          const pick = node("input"); pick.type = "file"; pick.setAttribute("aria-label", t("Choose original file to resume"));
          pick.addEventListener("change", () => busy(pick, () => reattach(pick.files[0], item), e => {notify(e.message,true); pick.value="";}));
          tile.body.append(node("p",t("Select the original file to resume from the host’s saved position.")),pick);
        } else if (paused.has(id)) {
          tile.body.append(node("p",paused.get(id)));
          tile.controls.append(button(t("Resume"), async () => { paused.delete(id); await api.refresh(); }));
        } else {
          tile.controls.append(button(t("Pause"), async () => {
            paused.set(id,t("Paused on this device."));
            inflight.get(id)?.abort(); render(api.state());
          }));
        }
      }
    }
    if (done(status) && !mine && !item.gone) {
      const path = "/api/received/" + idPath(id);
      const link = node("a",t("Save file"),"neutral"); link.href = path+"?download=1"; link.download = item.name || "transfer";
      tile.controls.append(link);
      if (/^(video|audio)\//.test(item.mime || "")) {
        tile.controls.append(button(t("Play"), () => showPlayer(item.name, path, item.mime.startsWith("audio/"))));
      }
      if (/^[a-fA-F0-9]{64}$/.test(item.sha256 || "")) {
        tile.controls.append(button(t("Check again"), async () => {
          const hash = await digest({url:path});
          if (hash !== item.sha256.toLowerCase()) throw Error(t("This copy isn't the same as the original. Save it again."));
          notify(t("Checked on this device. It's the same file."));
        }));
      }
    }
    return tile.wrap;
  }

  function render(state) {
    if (!state?.self) return;
    const id = String(state.self.id);
    setOptions(by("recipient"),targets(state),t("Choose a recipient"));
    for (const item of state.offers) {
      const status = statusOf(item), key = String(item.id);
      if (!waiting(status)) codes.delete(key);
      if (!waiting(status) && !active(status)) { inflight.get(key)?.abort(); drop(key); paused.delete(key); }
    }
    const available = new Set(state.offers.map(item=>String(item.id)));
    for (const key of observed) {
      if (!available.has(key)) { inflight.get(key)?.abort(); drop(key); paused.delete(key); codes.delete(key); }
    }
    observed = available;
    const signature = item => JSON.stringify([{...item, ttlMs: undefined},codes.has(String(item.id)),sources.has(String(item.id)),paused.get(String(item.id))]);
    const mine = item => String(item.from) === id;
    rows(target, state.offers.filter(item => mine(item) && (waiting(statusOf(item)) || active(statusOf(item)))), signature, item => offerRow(item,state), "", "");
    const incoming = state.offers.filter(item => !mine(item));
    rows(inbox, incoming, signature, item => offerRow(item,state),
      t("Nothing received yet"),t("Files sent to this device appear here, for you to accept or decline."));
    // A badge on Receive while a file waits for its code there, and a nudge when a new one arrives elsewhere.
    const pending = incoming.filter(item => waiting(statusOf(item)));
    // (beta55) Accept right on the row; no code.
    // beta91: hub.js adds the texts that came in and shows the total on the tab.
    api.pendingFiles = pending.length;
    for (const item of pending) if (!announced.has(String(item.id))) {
      announced.add(String(item.id));
      if (api.view() !== "receive") notify(item.fromName ? t("{} wants to send you a file · open Receive to accept it.", item.fromName) : t("A device wants to send you a file · open Receive to accept it."));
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
    form.reset(); target.replaceChildren(); inbox.replaceChildren(); announced.clear(); api.pendingFiles = 0; by("receive-badge").hidden = true; message(by("offer-progress"));
  }
  return {render,reset};
}
