import {by,node,notify,message,setOptions,showPlayer,idPath,bytes} from "./ui.js";
import {createCards,sendsOf} from "./sends.js";
import {t} from "./lang.js";

// beta83: 8 MiB pieces (from 1 MiB), so a browser makes eight times fewer round trips.
const chunkSize = 8 * 1024 * 1024;
/** Files going up at once, and how often one that keeps stopping without getting further is tried before it counts as failed. */
const AT_ONCE = 2, TRIES = 6;
/** Who this device can send to, for a select: the others in the hub, the hub's phone always. */
export function targets(state) {
  const id = String(state.self.id), others = state.devices.filter(device => String(device.id) !== id);
  if (id !== "host" && !others.some(device => device.id === "host")) others.unshift({id:"host",name:t("Host phone")});
  return others.map(device => [String(device.id),device.name]);
}
const statusOf = item => String(item.status || "pending").toLowerCase();
const active = item => ["accepted","uploading","transferring"].includes(statusOf(item));
/** Not over yet: waiting for a yes, or for its bytes. */
const OPEN = ["pending","accepted","uploading","transferring"];

/** The files in what was dropped, a folder's own in the order they're in it, and the folder's name when it's one folder. */
async function dropped(data) {
  const entries = [...data.items || []].map(item => item.webkitGetAsEntry?.()).filter(Boolean);
  if (!entries.some(entry => entry.isDirectory)) return {files: [...data.files], folder: ""};
  const files = [];
  const walk = async entry => {
    if (entry.isFile) return void files.push(await new Promise((resolve, reject) => entry.file(resolve, reject)));
    const reader = entry.createReader();
    // A folder is read about a hundred at a time, until nothing more comes.
    for (;;) {
      const some = await new Promise((resolve, reject) => reader.readEntries(resolve, reject));
      if (!some.length) return;
      for (const one of some) await walk(one);
    }
  };
  for (const entry of entries) await walk(entry);
  return {files, folder: entries.length === 1 ? entries[0].name : ""};
}

/**
 * Sending from this browser and what's sent to it (2.1.1 part 3, N-407: many files at once, one card for each send; see
 * sends.js). The files stay in the page: closing it ends what it was sending, reloading it asks for the files again.
 */
export function createTransfers(api) {
  /** Every file this page can send, by its offer: {file, send, at}. A send's own (by send) serve Retry. */
  const sources = new Map(), sends = new Map();
  /** The uploads going on now ([AbortController]), and how much of each has gone out. */
  const inflight = new Map(), sent = new Map();
  /** What stopped here and why, how often each was tried and when it may be tried again. */
  const broken = new Map(), tries = new Map();
  /** Offers that were said yes to, files this page took or finished sending, cards cleared off the list. */
  const accepted = new Set(), took = new Set(), finished = new Set(), hidden = new Set(), announced = new Set();
  const workers = new Set(), idle = [];
  const form = by("offer-form"), picker = by("send-file"), drop = by("send-drop"), go = by("send-go"), note = by("offer-progress");
  let generation = 0, chosen = [], folder = "", painting = 0, observed = new Set();

  const page = {sent: id => sent.get(id), why: id => broken.get(id), accepted: id => accepted.has(id), took: id => took.has(id),
    app: id => !!api.state()?.devices.find(device => String(device.id) === id)?.app, hidden, get offline() { return !!api.offline; }};
  const actions = {stop, retry, leave, answer, save, again, draw: () => render(api.state()),
    play: async file => showPlayer(file.name, "/api/received/" + idPath(file.id), file.mime.startsWith("audio/")),
    clear: async cards => { for (const card of cards) hidden.add(card.id); render(api.state()); }};
  const outbox = createCards(by("sending"), actions), inbox = createCards(by("incoming"), actions);

  /** The file's SHA-256, worked out beside the page; a worker that's done takes the next file, so a hundred small ones don't start a hundred. */
  function digest(file) {
    let stop = () => {};
    const promise = new Promise((resolve, reject) => {
      const worker = idle.pop() || new Worker(new URL("./digest.js", import.meta.url));
      const job = {stop: () => finish(reject, new DOMException(t("Stopped"), "AbortError"))};
      stop = job.stop;
      function finish(callback, value) {
        if (!workers.delete(job)) return;
        if (callback === resolve) idle.push(worker); else worker.terminate();
        callback(value);
      }
      workers.add(job);
      worker.onmessage = ({data}) => { if (data.error) finish(reject, Error(data.error)); else if (data.hash) finish(resolve, data.hash); };
      worker.onerror = () => finish(reject, Error(t("Could not read the selected file.")));
      worker.postMessage({blob: file});
    });
    promise.stop = () => stop();
    promise.catch(() => {});
    return promise;
  }
  /** Whether the browser still has the file: one that was changed, moved or deleted since it was chosen can't be read. */
  const readable = file => file.slice(0, 1).arrayBuffer().then(() => true, () => false);

  // ---- Choosing ----
  function choose(files, name = "") {
    chosen = [...files]; folder = name;
    drop.textContent = !chosen.length ? t("Choose files, or drop them here")
      : chosen.length === 1 ? chosen[0].name + ", " + bytes(chosen[0].size) : t("{} files chosen, {}", chosen.length, bytes(chosen.reduce((sum, file) => sum + file.size, 0)));
    go.disabled = !chosen.length;
    message(note);
  }
  drop.addEventListener("click", () => picker.click());
  picker.addEventListener("change", () => { if (picker.files.length) choose(picker.files); picker.value = ""; });
  for (const kind of ["dragenter","dragover"]) form.addEventListener(kind, event => {
    if (![...event.dataTransfer?.types || []].includes("Files")) return;
    event.preventDefault(); drop.classList.add("over");
  });
  form.addEventListener("dragleave", event => { if (!form.contains(event.relatedTarget)) drop.classList.remove("over"); });
  form.addEventListener("drop", async event => {
    drop.classList.remove("over");
    if (![...event.dataTransfer?.types || []].includes("Files")) return;
    event.preventDefault();
    try { const got = await dropped(event.dataTransfer); choose(got.files, got.folder); } catch { message(note, t("Could not read the selected file."), true); }
  });

  // ---- Offering ----
  /** Offers [files] ({file, at}) as the send [tag] to [to]; what the hub wouldn't take is said, and the rest goes. */
  async function offer(to, tag, files) {
    const version = generation;
    const result = await api.action("offers", {to, send: tag, files: files.map(({file, at}) => ({name: file.name, size: file.size, mime: file.type || "application/octet-stream", sha256: "", at}))});
    if (version !== generation) return 0;
    let why = "", missed = 0;
    (result.offers || []).forEach((one, i) => {
      if (one.id) sources.set(String(one.id), {file: files[i].file, at: files[i].at, send: tag.id}); else { missed++; why ||= one.error; }
    });
    if (missed === files.length) throw Error(why || t("The host could not create this offer."));
    message(note, missed ? t("{} of {} files can't go. {}", missed, files.length, why || "") : "", !!missed);
    await api.refresh();
  }
  form.addEventListener("submit", event => {
    event.preventDefault();
    if (go.dataset.working || !chosen.length) return;
    void (async () => {
      go.dataset.working = "1"; go.disabled = true;
      const files = chosen.map((file, at) => ({file, at})), title = folder;
      try {
        const to = by("recipient").value;
        if (!to) throw Error(t("Choose a connected recipient."));
        const tag = {id: crypto.getRandomValues(new Uint32Array(4)).reduce((id, part) => id + part.toString(16).padStart(8, "0"), ""), files: files.length, bytes: files.reduce((sum, {file}) => sum + file.size, 0), title};
        sends.set(tag.id, {tag, files});
        choose([]);
        try { await offer(to, tag, files); } catch (error) { if (![...sources.values()].some(source => source.send === tag.id)) { sends.delete(tag.id); if (!chosen.length) choose(files.map(({file}) => file), title); } throw error; }
      } catch (error) { message(note, error.message, true); }
      finally { delete go.dataset.working; go.disabled = !chosen.length; }
    })();
  });

  // ---- Sending ----
  async function upload(item) {
    const id = String(item.id), {file} = sources.get(id), abort = new AbortController(), version = generation;
    const ours = () => version === generation && !abort.signal.aborted;
    inflight.set(id, abort);
    // beta83: the file is hashed beside its upload, not before it; the hub hashes what arrives and compares at the end.
    let hash = null;
    try {
      let offset = Number(item.offset || 0);
      if (!Number.isSafeInteger(offset) || offset < 0 || offset > file.size) throw Error(t("Host returned an invalid resume position."));
      sent.set(id, offset);
      hash = digest(file);
      while (offset < file.size) {
        const end = Math.min(offset + chunkSize, file.size);
        const result = await api.request("/api/chunk/" + idPath(id) + "?offset=" + offset, {
          method:"PATCH", headers:{"Content-Type":"application/octet-stream"}, body:file.slice(offset,end), signal:abort.signal
        });
        if (Number(result.offset) !== end) throw Error(t("The file position changed. Resume to synchronize with the host."));
        offset = end; tries.delete(id); sent.set(id, end); paint();
      }
      const sha256 = await hash;
      if (!ours()) return;
      await api.action("finish", {id, sha256});
      finished.add(id); sources.delete(id); tries.delete(id);
      // The hub is asked again every two seconds; until then the next file starts from what's known here.
      const now = api.state()?.offers.find(one => String(one.id) === id);
      if (now) { now.status = "complete"; now.offset = file.size; }
    } catch (error) {
      if (ours()) await trouble(id, error);
    } finally {
      hash?.stop();
      if (inflight.get(id) === abort) inflight.delete(id);
      sent.delete(id);
      if (version === generation) render(api.state());
    }
  }
  /**
   * An upload that stopped. The hub not answering, or a file cut short on its way, is tried again from where the hub has it,
   * by itself, as in the app; a file that can't be read, or that gets no further, didn't go.
   */
  async function trouble(id, error) {
    const file = sources.get(id)?.file, count = (tries.get(id)?.count || 0) + (error instanceof TypeError ? 0 : 1), there = !!file && await readable(file);
    if (!there || count >= TRIES) {
      broken.set(id, there ? error.message : t("This file has changed or moved. Choose it again."));
      await api.action("decline", {id}).catch(() => {});
    } else tries.set(id, {count, after: performance.now() + 1500});
    await api.refresh().catch(() => {});
  }
  function next(state) {
    if (api.offline) return;
    const id = String(state.self.id), now = performance.now();
    // The hub lists the newest first; a send's files go in their own order.
    for (let i = state.offers.length - 1; i >= 0 && inflight.size < AT_ONCE; i--) {
      const item = state.offers[i], key = String(item.id);
      if (String(item.from) === id && active(item) && sources.has(key) && !inflight.has(key) && !finished.has(key) && !broken.has(key) && !(tries.get(key)?.after > now)) void upload(item);
    }
  }

  // ---- What the cards' buttons do ----
  const going = card => card.files.filter(file => OPEN.includes(file.status) || file.waits || (file.state === "now" && file.status === "complete" && card.mine)).map(file => file.id);
  function halt(ids) { for (const id of ids) { inflight.get(id)?.abort(); inflight.delete(id); sent.delete(id); tries.delete(id); } }
  async function stop(card) {
    const ids = going(card); halt(ids);
    if (ids.length) await api.action("decline", {ids});
    await api.refresh();
  }
  async function leave(card, file) {
    halt([file.id]);
    await api.action("decline", {ids: [file.id], out: true}); await api.refresh();
  }
  /** Yes to [ids] and no to the send's others; a no to all of it with [yes] false. */
  async function answer(card, ids, yes) {
    const others = card.files.filter(file => file.status === "pending" && !(yes && ids.includes(file.id))).map(file => file.id);
    if (yes && ids.length) await api.action("accept", {ids});
    if (others.length) await api.action("decline", {ids: others});
    await api.refresh();
  }
  /** Sends again what didn't go; the files that did stay as they are. */
  async function retry(card) {
    const {tag, files} = sends.get(card.send), want = new Set(card.files.filter(file => file.state === "fail" || file.state === "next").map(file => file.at));
    await offer(card.to, tag, files.filter(({at}) => want.has(at)));
  }
  /** Saves files with the browser's own download, one after the other (it asks once before it lets a page save several). */
  async function save(files) {
    for (const [i, file] of files.entries()) {
      if (i) await new Promise(resolve => setTimeout(resolve, 350));
      const link = node("a"); link.href = "/api/received/" + idPath(file.id) + "?download=1"; link.download = file.name;
      document.body.append(link); link.click(); link.remove();
      took.add(file.id);
    }
    notify(files.length === 1 ? t("Saving {} in this device's Downloads.", files[0].name) : t("Saving {} files in this device's Downloads.", files.length));
  }
  /** After the page was reloaded: the files of a send are matched by name and size, and go on from where the hub has them. */
  async function again(card) {
    const pick = node("input"); pick.type = "file"; pick.multiple = true;
    pick.addEventListener("change", () => {
      const free = [...pick.files];
      let found = 0;
      for (const one of card.files) {
        const i = free.findIndex(file => file.name === one.name && file.size === one.size);
        if (i < 0 || !OPEN.includes(one.status)) continue;
        sources.set(one.id, {file: free.splice(i, 1)[0], at: one.at, send: card.send}); found++;
      }
      if (!found) notify(t("Those aren't the files of this send."), true);
      render(api.state());
    });
    pick.click();
  }

  // ---- Showing ----
  function paint() {
    if (!painting) painting = requestAnimationFrame(() => { painting = 0; render(api.state()); });
  }
  function render(state) {
    if (!state?.self) return;
    setOptions(by("recipient"),targets(state),t("Choose a recipient"));
    const listed = new Set();
    for (const item of state.offers) {
      const id = String(item.id); listed.add(id);
      if (active(item)) accepted.add(id);
      else if (["declined","expired","failed"].includes(statusOf(item))) { halt([id]); sources.delete(id); }
    }
    // What the hub listed and doesn't any more is over; one offered a moment ago may not be on this list yet.
    for (const id of observed) if (!listed.has(id)) { halt([id]); for (const known of [sources, broken, accepted, took, finished]) known.delete(id); }
    observed = listed;
    next(state);
    const cards = sendsOf(state, page), mine = cards.filter(card => card.mine), came = cards.filter(card => !card.mine);
    for (const card of mine) {
      card.again = !card.active && card.files.some(file => file.state === "fail" || file.state === "next") && sends.has(card.send);
      card.lost = card.files.some(file => OPEN.includes(file.status)) && !card.files.some(file => sources.has(file.id) || inflight.has(file.id) || finished.has(file.id));
    }
    outbox.render(mine); inbox.render(came);
    by("nothing-received").hidden = came.length > 0;
    // Receive says when something waits there: a send that asks, or one that's here and not saved. hub.js draws it on the tab.
    api.waiting = came.filter(card => card.asks || card.stage === "ready").length;
    for (const card of came) if (card.asks && !announced.has(card.id)) {
      announced.add(card.id);
      if (api.view() !== "receive") notify(card.files.length === 1 ? t("{} wants to send you a file · open Receive to accept it.", card.name) : t("{} wants to send you {} files · open Receive to accept them.", card.name, card.files.length));
    }
  }

  function reset() {
    generation++;
    for (const job of workers) job.stop();
    halt([...inflight.keys()]);
    for (const known of [sources, sends, sent, broken, tries, accepted, took, finished, hidden, announced]) known.clear();
    observed = new Set(); choose([]); outbox.reset(); inbox.reset(); by("nothing-received").hidden = false; api.waiting = 0; by("receive-badge").hidden = true;
  }
  choose([]);
  return {render,reset};
}
