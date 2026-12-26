import {node,button,bytes} from "./ui.js";
import {t,num,told,over} from "./lang.js";

/*
 * 2.1.1 part 3 (N-407): files as the app's Transfers shows them: one card for each send, however many files it has, its bar
 * with a piece for each file, and a tap unfolds the files in place. This is what a card says and how it's drawn;
 * transfer.js moves the files and answers.
 */

/** A bar's most pieces, and how many files of a group show before Show all. */
const PIECES = 44, FIRST = 3;
const GOES = ["accepted","transferring","uploading"];

/** What a send's files are: "42 photos and videos", "12 documents", a file's own name when it's one. */
function titleOf(files, folder) {
  if (folder) return folder;
  if (files.length === 1) return files[0].name;
  if (!files.length) return t("Files");
  const kind = ({mime}) => /^image\//.test(mime) ? "i" : /^video\//.test(mime) ? "v" : /^audio\//.test(mime) ? "a"
    : /^text\/|pdf|msword|officedocument|opendocument|ms-excel|ms-powerpoint|rtf|epub/.test(mime) ? "d" : "o";
  const kinds = [...new Set(files.map(kind))].sort().join(""), n = files.length;
  return kinds === "i" ? t("{} photos", n) : kinds === "v" ? t("{} videos", n) : kinds === "iv" ? t("{} photos and videos", n)
    : kinds === "a" ? t("{} songs", n) : kinds === "d" ? t("{} documents", n) : t("{} files", n);
}

/**
 * One file of a send. state: "next", "now", "done", "fail" (why) or "out" (left out of the send). here: on the hub, for this
 * browser to save; ready: and not saved yet. [page]: what this page knows of its own transfers (see [sendsOf]).
 */
function fileOf(item, mine, page) {
  const id = String(item.id), size = Math.max(0, Number(item.size) || 0), status = String(item.status || "pending").toLowerCase();
  const file = {id, name: item.name || t("File"), mime: item.mime || "", size, at: item.send?.at || 0, status, ended: item.ended || "", gone: 0, state: "next", why: "", here: false, ready: false};
  const read = Number(item.fetched) || 0;
  if (GOES.includes(status)) {
    const there = Math.min(size, Math.max(Number(item.offset) || 0, page.sent?.(id) || 0));
    // A file for another device goes up to the hub first, and down from it after: half each, as the app counts it.
    file.gone = mine && item.to !== "host" ? there / 2 : there;
    if (there > 0 || page.sent?.(id) === 0) file.state = "now";
    // All of it has gone out: its SHA-256, worked out beside the upload, may still take a moment with a large file.
    file.checking = mine && size > 0 && page.sent?.(id) === size;
  } else if (status === "complete" && !mine) {
    file.state = "done"; file.gone = size; file.here = !item.gone;
    file.ready = file.here && !(size > 0 ? read >= size : page.took?.(id));
  } else if (status === "complete") {
    // A Qefto phone says when it has a file; a browser has it once it has downloaded all of it.
    const browser = item.to !== "host" && !page.app?.(String(item.to));
    if (item.saveError) { file.state = "fail"; file.why = told(item.saveError); }
    else if (item.delivered || (browser && read >= size)) { file.state = "done"; file.gone = size; }
    else { file.state = "now"; file.gone = item.to === "host" ? size : (size + read) / 2; file.waits = browser && !read; }
  } else if (status === "expired") {
    file.state = "fail"; file.why = page.accepted?.(id) ? t("The transfer ended.") : t("Not accepted within 5 minutes.");
  } else if (status === "failed") {
    file.state = "fail"; file.why = mine ? t("The file didn't check out. Send it again.") : t("The file didn't check out.");
  } else if (file.ended === "out") file.state = "out";
  else if (file.ended === "to" && mine && page.accepted?.(id)) { file.state = "fail"; file.why = t("Stopped by {}", item.toName || t("the host phone")); }
  if (page.why?.(id) && file.state !== "done") { file.state = "fail"; file.why = page.why(id); }
  return file;
}

/** One send's card: its title, whom it's to or from, how far it is and how it stands. */
function cardOf(key, items, me, page) {
  const mine = String(items[0].from) === me, last = new Map();
  // A file sent again takes the place of its earlier try; the hub lists the newest first.
  for (const item of items) { const place = item.send?.files ? item.send.at : item.id; if (!last.has(place)) last.set(place, item); }
  const files = [...last.values()].map(item => fileOf(item, mine, page)).sort((a, b) => a.at - b.at);
  const no = files.filter(file => file.status === "declined" && file.ended === "to" && !page.accepted?.(file.id)), refused = no.length === files.length;
  // Said yes to some of them: the others are left out of the send.
  if (!refused) for (const file of no) file.state = "out";
  const {to, toName, from, fromName} = items[0], id = String(mine ? to : from);
  const card = {id: key, send: items[0].send?.id || String(items[0].id), to: String(to), mine, files, name: (mine ? toName : fromName) || (id === "host" ? t("the host phone") : t("a device")),
    folder: items[0].send?.title || "", bytes: 0, gone: 0, got: 0, fails: 0, left: 0, why: ""};
  card.title = titleOf(files.filter(file => file.state !== "out"), card.folder);
  card.whom = mine ? t("To {}", card.name) : t("From {}", card.name);
  for (const file of files) {
    if (file.state === "out") continue;
    card.bytes += file.size;
    if (file.state === "fail") { card.fails++; card.why ||= file.why; continue; }
    card.gone += file.gone;
    if (file.state === "done") card.got++; else card.left++;
  }
  card.count = card.got + card.fails + card.left;
  card.checking = card.left > 0 && files.filter(file => file.checking).length === card.left;
  const some = test => files.some(file => file.state !== "fail" && test(file)), asked = some(file => file.status === "pending");
  const going = some(file => GOES.includes(file.status) || (file.state === "now" && !file.waits));
  card.stage = asked && (!mine || (!going && !card.got)) ? "ask" : going || asked ? "go" : some(file => file.waits || file.ready) ? "ready"
    : refused ? "declined" : some(file => file.status === "declined" && file.state !== "out") ? "stopped" : "over";
  card.active = ["ask","go","ready"].includes(card.stage);
  card.asks = card.stage === "ask" && !mine;
  // Nothing goes on while the hub doesn't answer.
  card.waits = !!page.offline && card.stage === "go";
  card.share = card.bytes ? card.gone / card.bytes : card.count ? card.got / card.count : 0;
  card.trouble = !card.active && (card.fails > 0 || (mine && card.stage === "declined"));
  card.quiet = card.stage === "over" && !card.fails;
  card.rank = card.asks ? 0 : card.active ? 1 : card.trouble ? 2 : 3;
  return card;
}

/**
 * The hub's offers as sends, what needs an answer first, then the newest. [page]: sent(id) bytes this page has sent of a file
 * it's sending (undefined: it isn't), why(id) what went wrong here, accepted(id) whether it had been said yes to, took(id)
 * whether this page saved it, app(id) whether a device is a Qefto phone, offline: the hub doesn't answer, hidden: the cards
 * taken off the list.
 */
export function sendsOf(state, page = {}) {
  const groups = new Map();
  for (const item of state.offers) {
    const key = String(item.from) + "/" + (item.send?.id || item.id) + "/" + item.to;
    if (page.hidden?.has(key)) continue;
    if (!groups.has(key)) groups.set(key, []);
    groups.get(key).push(item);
  }
  return [...groups].map(([key, items]) => cardOf(key, items, String(state.self.id), page)).sort((a, b) => a.rank - b.rank);
}

/**
 * The bar's pieces, w wide and p full: one for each file, as wide as it's big; small neighbours share one when there are too
 * many. One that didn't go keeps its own, unless so many didn't that they'd fill the bar.
 */
export function pieces(files, most = PIECES) {
  const counted = files.filter(file => file.state !== "out"), known = counted.some(file => file.size > 0);
  const weight = file => known ? Math.max(file.size, 1) : 1, all = counted.reduce((sum, file) => sum + weight(file), 0);
  const least = counted.length > most ? all / most : 0, together = counted.filter(file => file.state === "fail").length > most / 2;
  const out = [];
  let wide = 0, full = 0, bad = false;
  const end = () => { if (wide) out.push({w: bad ? Math.max(wide, least) : wide, p: bad ? 0 : Math.min(1, full / wide), fail: bad}); wide = full = 0; };
  for (const file of counted) {
    const fail = file.state === "fail", w = weight(file);
    if (fail !== bad) end();
    bad = fail; wide += w; full += file.state === "done" ? w : file.size > 0 ? w * file.gone / file.size : 0;
    if (fail && !together || wide >= least) end();
  }
  end();
  return out;
}

/** How a send stands in one line, its percent, and the line's tone. [rate]: bytes a second. */
function words(card, rate) {
  const {stage, mine, name, got, count} = card, percent = num(Math.floor(card.share * 100) + "%");
  if (stage === "ask") return [mine ? t("Waiting for {} to accept", name) : t("{} wants to send you this, {}", name, bytes(card.files.reduce((sum, file) => sum + (file.status === "pending" ? file.size : 0), 0))), "", "waits"];
  if (stage === "ready" && mine) return [count === 1 ? t("Waiting for {} to save it", name) : t("Waiting for {} to save them", name), "", "waits"];
  if (stage === "ready") return [card.fails ? t("{} of {} are here. Save them on this device", got, count) : count === 1 ? t("It's here. Save it on this device") : t("All here. Save them on this device"), "", ""];
  if (card.waits) return [t("The hub isn't answering. It goes on by itself when it's back"), percent, "waits"];
  if (stage === "go") {
    if (card.checking) return [t("Checking the file…"), percent, ""];
    if (!card.bytes) return [t("{} of {}", got, count), percent, ""];
    const seconds = rate > 0 && card.gone < card.bytes ? (card.bytes - card.gone) / rate : 0;
    const left = seconds ? " · " + (seconds < 60 ? t("{} s left", Math.max(1, Math.round(seconds))) : t("{} min left", Math.round(seconds / 60))) : "";
    return [t("{} of {}", bytes(card.gone), bytes(card.bytes)) + left, percent, ""];
  }
  if (stage === "declined") return [mine ? t("{} declined", name) : t("You declined"), "", mine ? "bad" : ""];
  if (stage === "stopped") return [mine ? t("Stopped, {} of {} sent", got, count) : t("Stopped, {} of {} saved", got, count), "", ""];
  if (card.fails) return [mine ? t("{} of {} sent", got, count) : t("{} of {} saved", got, count), "", ""];
  return [mine ? t("Sent, {}", bytes(card.bytes)) : t("Saved, {}", bytes(card.bytes)), "", ""];
}
const failure = card => card.fails ? [card.fails === 1 ? t("1 file didn't go.") : t("{} files didn't go.", card.fails), card.why].filter(Boolean).join(" ") : "";
const part = file => t("{} of {}", bytes(file.gone), bytes(file.size));

/** A small drawn button; [name] is what it does, for who can't see the drawing. */
function drawn(mark, name, task) {
  const control = button("", task, "icon-button mark mark-" + mark);
  control.setAttribute("aria-label", name); control.title = name;
  return control;
}
/** Two lines, a title over a note. */
function lines(tag, title, note) {
  const text = node(tag, null, "send-name");
  text.append(node("strong", title), node("span", note));
  return text;
}
function answers(...controls) {
  const row = node("div", null, "send-answer");
  row.append(...controls);
  return row;
}

/**
 * A list of cards in [target]. [act] does what their buttons say: stop(card), retry(card), leave(card, file), answer(card, ids,
 * yes), save(files), play(file), again(card) (choose its files again, after the page was reloaded), clear(cards); draw() asks
 * for the list to be drawn again.
 */
export function createCards(target, act) {
  /** Which cards are unfolded, which groups show all their files, which files a card that asks is without, and their speeds. */
  const open = new Set(), whole = new Set(), without = new Map(), meters = new Map();
  const flip = (set, id) => { if (!set.delete(id)) set.add(id); act.draw(); };

  /** Bytes a second over the last seconds; 0 until there's a second to tell from. */
  function rate(card) {
    const now = performance.now(), seen = meters.get(card.id) || [], last = seen[seen.length - 1];
    if (card.stage !== "go" || card.waits || (last && last[1] > card.gone)) { meters.delete(card.id); return 0; }
    if (!last || last[1] !== card.gone) seen.push([now, card.gone]);
    while (seen.length > 2 && now - seen[0][0] > 8000) seen.shift();
    meters.set(card.id, seen);
    const end = seen[seen.length - 1], span = (end[0] - seen[0][0]) / 1000;
    return span >= 1 ? (end[1] - seen[0][1]) / span : 0;
  }

  /** The parts that move: the bar, the numbers, the line beside them. */
  function paint(element, card) {
    const set = (name, text) => { const el = element.querySelector(name); if (el && el.textContent !== text) el.textContent = text; return el; };
    const [line, percent, tone] = words(card, rate(card)), said = set(".send-line", line);
    if (!said) return;
    said.className = "send-line " + tone; set(".send-percent", percent);
    set(".send-fail", failure(card)).hidden = !card.fails;
    const bar = element.querySelector(".pieces"), now = bar ? pieces(card.files) : [];
    if (bar) {
      bar.setAttribute("aria-valuenow", String(Math.floor(card.share * 100)));
      if (bar.children.length !== now.length) bar.replaceChildren(...now.map(() => node("i")));
    }
    now.forEach((piece, n) => {
      const el = bar.children[n], fail = piece.fail ? "fail" : "";
      if (el.className !== fail) el.className = fail;
      el.style.flexGrow = String(piece.w); el.style.setProperty("--p", String(piece.p));
    });
    for (const note of element.querySelectorAll("[data-now]")) {
      const file = card.files.find(one => one.id === note.dataset.now);
      if (file) note.textContent = part(file);
    }
  }

  function groupHead(name, count, ...ends) {
    const row = node("div", null, "send-group"), title = node("h4", name);
    title.append(node("span", num(count))); row.append(title, ...ends);
    return row;
  }

  /** The files of a send that asks, each with a tick, so only some can be accepted. */
  function ticks(card) {
    const box = node("div", null, "send-files"), off = without.get(card.id) || new Set(), count = node("span", "", "send-picked"), asked = card.files.filter(file => file.status === "pending"), all = asked.length;
    without.set(card.id, off);
    const accept = button("", () => act.answer(card, asked.filter(file => !off.has(file.id)).map(file => file.id), true), "silver");
    const tell = () => {
      count.textContent = off.size ? t("{} of {} picked", all - off.size, all) : "";
      accept.textContent = off.size ? t("Accept {}", all - off.size) : t("Accept"); accept.disabled = off.size === all;
    };
    count.setAttribute("role", "status");
    box.append(groupHead(t("Files"), all, count));
    for (const file of asked) {
      const label = node("label", null, "send-file"), tick = node("input");
      tick.type = "checkbox"; tick.checked = !off.has(file.id);
      tick.addEventListener("change", () => { if (tick.checked) off.delete(file.id); else off.add(file.id); tell(); });
      label.append(lines("span", file.name, bytes(file.size)), tick); box.append(label);
    }
    tell();
    box.append(answers(button(t("Decline"), () => act.answer(card, [], false)), accept));
    return box;
  }

  /** The files of a send: what didn't go, what goes now, what's next, what's done. */
  function files(card) {
    const box = node("div", null, "send-files");
    const group = (state, name, first, ends) => {
      const list = card.files.filter(file => file.state === state);
      if (!list.length) return;
      const id = card.id + "/" + state, all = whole.has(id), more = [];
      if (list.length > first) {
        const show = button(all ? t("Show fewer") : first ? t("Show all") : t("Show"), () => flip(whole, id), "neutral plain");
        show.dataset.focus = id; show.setAttribute("aria-expanded", String(all)); more.push(show);
      }
      box.append(groupHead(name, list.length, ...more));
      for (const file of all ? list : list.slice(0, first)) {
        const row = node("div", null, "send-file"), text = lines("div", file.name, state === "fail" ? file.why : state === "now" ? part(file) : bytes(file.size));
        if (state === "fail") text.lastChild.className = "bad";
        if (state === "now") text.lastChild.dataset.now = file.id;
        row.append(text, ...(ends?.(file) || [])); box.append(row);
      }
    };
    group("fail", t("Didn't go"), FIRST);
    // 2.2.1: the one going now can be stopped by itself too, as in the app.
    const alone = (icon, words) => file => card.mine && card.active && card.files.length > 1 ? [drawn(icon, words(file), () => act.leave(card, file))] : [];
    group("now", t("Now"), FIRST, alone("stop", file => t("Stop {}", file.name)));
    group("next", card.stage === "stopped" ? t("Not sent") : card.stage === "declined" ? t("Files") : t("Next"), FIRST,
      alone("close", file => t("Leave out {}", file.name)));
    // What this browser can save is what the card is opened for; the rest of what's done is folded.
    group("done", over(), card.files.some(file => file.here) ? FIRST : 0, file => {
      if (!file.here) return [];
      const save = button(t("Save"), () => act.save([file])); save.setAttribute("aria-label", t("Save {}", file.name));
      return /^(video|audio)\//.test(file.mime) ? [button(t("Play"), () => act.play(file)), save] : [save];
    });
    return box;
  }

  function draw(card) {
    const wrap = node("article", null, "glass send" + (card.quiet ? " quiet" : "")), head = node("div", null, "send-head"), hit = node("button", null, "send-open");
    const well = node("span", null, "tile-icon icon-" + (card.mine ? "send" : "receive")), shown = open.has(card.id);
    well.setAttribute("aria-hidden", "true"); hit.type = "button"; hit.dataset.focus = card.id; hit.setAttribute("aria-expanded", String(shown));
    hit.append(well, lines("span", card.title, card.whom + (card.quiet && card.bytes ? " · " + bytes(card.bytes) : "")));
    hit.addEventListener("click", () => flip(open, card.id)); head.append(hit); wrap.append(head);
    if (card.quiet) {
      const done = node("span", null, "send-check"); done.setAttribute("role", "img"); done.setAttribute("aria-label", over()); head.append(done);
    } else {
      if (card.active && !card.asks && !(card.stage === "ready" && !card.mine)) head.append(drawn("stop", t("Stop {}", card.title), () => act.stop(card)));
      else if (card.again) head.append(button(t("Retry"), () => act.retry(card)));
      if (["go","stopped","over"].includes(card.stage) || (card.stage === "ready" && !card.mine)) {
        const bar = node("div", null, "pieces");
        for (const [name, value] of [["role","progressbar"],["aria-valuemin","0"],["aria-valuemax","100"],["aria-label",card.title]]) bar.setAttribute(name, value);
        wrap.append(bar);
      }
      const state = node("div", null, "send-state"); state.append(node("p", "", "send-line"), node("span", "", "send-percent"));
      wrap.append(state, node("p", "", "send-fail"));
    }
    if (card.lost) wrap.append(node("p", t("This page was opened again. Choose the same files to go on."), "send-line waits"), answers(button(t("Choose files"), () => act.again(card), "silver")));
    else if (card.asks && !shown) wrap.append(answers(button(t("Decline"), () => act.answer(card, [], false)), button(t("Accept"), () => act.answer(card, card.files.filter(file => file.status === "pending").map(file => file.id), true), "silver")));
    else if (card.stage === "ready" && !card.mine) wrap.append(answers(button(card.files.length === 1 ? t("Save") : t("Save all"), () => act.save(card.files.filter(file => file.ready)), "silver")));
    if (shown) wrap.append(card.asks ? ticks(card) : files(card));
    return wrap;
  }

  /** What a card is made of; whatever else changes only moves, and is painted onto the card that's there. */
  const shape = card => JSON.stringify([card.title, card.whom, card.stage, card.quiet, card.fails > 0, card.again, card.lost, open.has(card.id) && [card.files.map(file => file.id + file.state + file.here),
    ["fail","now","next","done"].map(state => whole.has(card.id + "/" + state))]]);

  /** Draws [cards]; one that only moved on keeps its place, its focus and what's unfolded in it. */
  function render(cards) {
    const old = new Map([...target.children].map(el => [el.dataset.id, el])), kept = [];
    const place = (id, made, make) => {
      let el = old.get(id);
      if (!el || el.dataset.shape !== made) {
        const fresh = make(), focus = el?.contains(document.activeElement) ? document.activeElement.dataset.focus : "";
        fresh.dataset.id = id; fresh.dataset.shape = made;
        if (el) el.replaceWith(fresh); else { fresh.classList.add("enter"); fresh.style.setProperty("--i", String(Math.min(kept.length, 8))); }
        el = fresh;
        if (focus) el.querySelector('[data-focus="' + CSS.escape(focus) + '"]')?.focus({preventScroll: true});
      }
      if (target.children[kept.length] !== el) target.insertBefore(el, target.children[kept.length] || null);
      kept.push(el);
      return el;
    };
    const ended = cards.filter(card => card.rank === 3), put = card => paint(place(card.id, shape(card), () => draw(card)), card);
    cards.filter(card => card.rank < 3).forEach(put);
    if (ended.length) place("finished", ended.map(card => card.id).join(" "), () => {
      const row = groupHead("", ended.length, button(t("Clear"), () => act.clear(ended), "neutral plain")), title = node("h2", t("Finished"));
      title.append(node("span", num(ended.length))); row.firstChild.replaceWith(title); row.classList.add("send-finished");
      return row;
    });
    ended.forEach(put);
    for (const el of [...target.children]) if (!kept.includes(el)) el.remove();
    const known = new Set(cards.map(card => card.id));
    for (const set of [open, without, meters]) for (const id of [...set.keys()]) if (!known.has(id)) set.delete(id);
  }
  return {render, reset() { open.clear(); whole.clear(); without.clear(); meters.clear(); target.replaceChildren(); }};
}
