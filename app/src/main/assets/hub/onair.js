// 2.2.1: what this browser's broadcast can do while it's on, as the app's Broadcast page has it: its password in a row of
// its own (see, copy, add, change, take away) and its videos on a page of their own (search, order, add, tick and remove).
// golive.js runs the broadcast and does the work ([run]); this shows it and asks.
import {by,node,notify,busy,bytes,copyText,plainLink,setOptions} from "./ui.js";
import {t,num} from "./lang.js";

/** A password as the hub's phone keeps it (CastPassword.clean), so what's shown here is what viewers have to type. */
export const cleanWord = text => text.normalize("NFC").replace(/\p{Cc}/gu, "").trim().slice(0, 64);
/** As many dots for every password: they don't tell how long it is. */
const DOTS = "•".repeat(8);
const STRIP = 4;
const shownName = file => file.slice(0, file.lastIndexOf(".") > 0 ? file.lastIndexOf(".") : undefined);
const clock = ms => { const s = Math.floor(ms / 1000), h = Math.floor(s / 3600), two = n => String(n).padStart(2, "0"); return num(h ? h + ":" + two(Math.floor(s % 3600 / 60)) + ":" + two(s % 60) : Math.floor(s / 60) + ":" + two(s % 60)); };
const icon = name => { const svg = document.createElementNS("http://www.w3.org/2000/svg", "svg"), use = document.createElementNS("http://www.w3.org/2000/svg", "use"); svg.setAttribute("aria-hidden", "true"); use.setAttribute("href", "#i-" + name); svg.append(use); return svg; };
/** An eye that shows and hides what's typed in [field]. */
export function wireEye(eye, field) {
  eye.addEventListener("click", () => {
    const shown = field.type === "password"; field.type = shown ? "text" : "password";
    eye.setAttribute("aria-pressed", String(shown)); eye.setAttribute("aria-label", shown ? t("Hide the password") : t("Show the password")); field.focus();
  });
}

/** [run]: lock(word), take(ids), choose() for more videos, stop() for the whole broadcast. */
export function createOnAir(run) {
  /** The broadcast that's on in this page (golive.js); null without one. */
  let cast = null, shown = false, listing = false, words = "", order = "added", drawn = "";
  const ticked = new Set(), tiles = new Map();
  const wordDialog = by("word-dialog"), next = by("word-next"), stopDialog = by("stop-dialog"), list = by("videos-list");
  const still = () => matchMedia("(prefers-reduced-motion:reduce)").matches;

  // ---------- the password ----------
  function paintWord() {
    const has = !!cast.word;
    by("onair-word").classList.toggle("none", !has);
    by("onair-word-label").textContent = has ? t("Password") : t("No password");
    const value = by("onair-word-value");
    value.textContent = !has ? t("Everyone on the hub can watch") : shown ? cast.word : DOTS;
    if (has && !shown) { value.setAttribute("role", "img"); value.setAttribute("aria-label", t("Hidden")); } else { value.removeAttribute("role"); value.removeAttribute("aria-label"); }
    const eye = by("onair-word-show"); eye.hidden = by("onair-word-copy").hidden = !has;
    eye.setAttribute("aria-pressed", String(shown)); eye.setAttribute("aria-label", shown ? t("Hide the password") : t("Show the password"));
    const change = by("onair-word-change"); change.textContent = has ? t("Change") : t("Add"); change.setAttribute("aria-label", has ? t("Change the password") : t("Add a password"));
  }
  function askWord() {
    const has = !!cast.word;
    by("word-title").textContent = has ? t("Change the password") : t("Add a password");
    by("word-next-label").textContent = has ? t("New password") : t("Password");
    next.value = ""; next.type = "password"; by("word-next-show").setAttribute("aria-pressed", "false"); by("word-next-show").setAttribute("aria-label", t("Show the password"));
    by("word-remove").hidden = !has; typed(); wordDialog.showModal(); next.focus();
  }
  const typed = () => { by("word-save").disabled = !cleanWord(next.value); by("word-plain").hidden = !(plainLink() && next.value); };
  const setWord = word => { wordDialog.close(); void busy(by("onair-word-change"), async () => {
    const had = !!cast?.word; await run.lock(word); shown = false; if (cast) paintWord();
    notify(!word ? t("Password removed. Everyone on the hub can watch") : had ? t("Password changed") : t("Password added"));
  }); };
  by("onair-word-show").addEventListener("click", () => { shown = !shown; paintWord(); });
  by("onair-word-copy").addEventListener("click", event => void busy(event.currentTarget, async () => { await copyText(cast.word); notify(t("Copied.")); }));
  by("onair-word-change").addEventListener("click", askWord);
  next.addEventListener("input", typed); wireEye(by("word-next-show"), next);
  by("word-form").addEventListener("submit", event => { event.preventDefault(); const word = cleanWord(next.value); if (word) setWord(word); });
  by("word-remove").addEventListener("click", () => setWord(""));
  wordDialog.addEventListener("close", () => { next.value = ""; });

  // ---------- the videos ----------
  /** How many play video [id] now. */
  const watching = id => cast.watched?.[id] || 0;
  function onNow() {
    const all = cast.files.size, seen = [...cast.files.keys()].filter(watching).length;
    return seen ? t("{} on now · {} being watched", all, seen) : t("{} on now", all);
  }
  /** A place for a video's picture; [draw] puts it in once there is one. */
  function place(id) { const cell = node("span", null, "video-pic"); cell.append(icon("film")); draw(cell, id); return cell; }
  function draw(cell, id) {
    if (!cast.about.get(id)?.picture || cell.querySelector("img")) return;
    const image = node("img"); image.alt = ""; image.loading = "lazy"; image.decoding = "async"; image.addEventListener("error", () => image.remove());
    image.src = "/api/page/" + encodeURIComponent(cast.id) + "/thumb/" + encodeURIComponent(id); cell.firstElementChild.after(image);
  }
  /** The card on the Broadcast page: how many are on and a few of their pictures. The last place counts the ones that don't show. */
  function paintCard() {
    const ids = [...cast.files.keys()], first = ids.slice(0, ids.length > STRIP ? STRIP - 1 : STRIP);
    by("onair-videos-line").textContent = onNow();
    const key = JSON.stringify([cast.id, ids.length, first.map(id => [id, !!cast.about.get(id)?.picture])]);
    if (key === drawn) return; drawn = key;
    by("onair-strip").replaceChildren(...first.map(place), ...(ids.length > first.length ? [node("span", num("+" + (ids.length - first.length)), "video-pic more")] : []));
  }
  const ORDERS = () => [["added", t("Order added")], ["name", t("Name A–Z")], ["nameDown", t("Name Z–A")], ["largest", t("Largest first")], ["smallest", t("Smallest first")], ["longest", t("Longest first")], ["shortest", t("Shortest first")]];
  /** Names as people count: "Part 2" before "Part 10". */
  const named = (a, b) => shownName(a[1].name).localeCompare(shownName(b[1].name), undefined, {numeric: true, sensitivity: "base"});
  const long = ([id]) => cast.about.get(id)?.durationMs || 0;
  const SORT = {added: null, name: named, nameDown: (a, b) => named(b, a), largest: (a, b) => b[1].size - a[1].size, smallest: (a, b) => a[1].size - b[1].size,
    longest: (a, b) => long(b) - long(a), shortest: (a, b) => long(a) - long(b)};
  function found() {
    const text = words.trim().toLowerCase(), here = [...cast.files].filter(([, file]) => !text || shownName(file.name).toLowerCase().includes(text));
    return SORT[order] ? here.sort(SORT[order]) : here;
  }
  /** A video's tile, made once and brought up to date in place, so a tick or the keyboard's place in the list is never lost. */
  function tile(id, file) {
    let it = tiles.get(id);
    if (!it) {
      const wrap = node("label", null, "video"), tick = node("input"), pic = place(id), length = node("b", null, "video-length"), eye = node("span", null, "video-watched"), seen = node("span");
      tick.type = "checkbox"; tick.setAttribute("aria-label", t("Pick {}", shownName(file.name)));
      tick.addEventListener("change", () => { if (tick.checked) ticked.add(id); else ticked.delete(id); paintBar(); });
      eye.append(icon("eye"), seen); pic.append(length, eye);
      wrap.append(tick, pic, node("span", shownName(file.name), "video-name"), node("span", bytes(file.size), "video-meta"));
      it = {wrap, tick, pic, length, eye, seen}; tiles.set(id, it);
    }
    const about = cast.about.get(id), many = watching(id);
    draw(it.pic, id); it.length.hidden = !about?.durationMs; if (about?.durationMs) it.length.textContent = clock(about.durationMs);
    it.eye.hidden = !many; it.seen.textContent = num(many); it.tick.checked = ticked.has(id);
    return it.wrap;
  }
  function paintList() {
    for (const [id, it] of tiles) if (!cast.files.has(id)) { it.wrap.remove(); tiles.delete(id); ticked.delete(id); }
    const here = found(), wraps = here.map(([id, file]) => tile(id, file));
    if (wraps.length !== list.children.length || wraps.some((wrap, i) => list.children[i] !== wrap)) {
      // Moving what has the keyboard's place would lose it.
      const at = list.contains(document.activeElement) ? document.activeElement : null; list.replaceChildren(...wraps); if (at?.isConnected) at.focus({preventScroll: true});
    }
    by("videos-count").textContent = onNow();
    const none = by("videos-none"); none.hidden = !!here.length; none.lastElementChild.textContent = t("Nothing here is called anything like \"{}\".", words.trim());
    by("videos-order").parentElement.hidden = cast.files.size < 2;
    paintBar();
  }
  /** The bar at the bottom: the order and Add, or with something ticked how many, whom it stops, and Remove. */
  function paintBar() {
    const some = ticked.size; by("videos-bar").hidden = !!some; by("videos-pick").hidden = !some;
    if (!some) return;
    const stops = [...ticked].reduce((all, id) => all + watching(id), 0);
    by("videos-picked").textContent = t("{} picked", some);
    by("videos-stops").textContent = stops === 0 ? t("Nobody is watching") : stops === 1 ? t("Stops for 1 viewer") : t("Stops for {} viewers", stops);
  }
  const clear = () => { ticked.clear(); paintList(); };
  const gone = (count, seen) => count === 1 ? (seen === 0 ? t("Removed from the broadcast") : seen === 1 ? t("Removed from the broadcast. It stopped for 1 viewer") : t("Removed from the broadcast. It stopped for {} viewers", seen))
    : seen === 0 ? t("{} videos removed", count) : seen === 1 ? t("{} videos removed. They stopped for 1 viewer", count) : t("{} videos removed. They stopped for {} viewers", count, seen);
  async function remove() {
    const ids = [...ticked], seen = ids.reduce((all, id) => all + watching(id), 0);
    if (ids.length >= cast.files.size) { stopDialog.showModal(); return; }
    await run.take(ids); ticked.clear();
    if (!cast) return;
    paintCard(); paintList(); by("videos-title").focus({preventScroll: true}); notify(gone(ids.length, seen));
  }

  // The list is a page of its own: the browser's Back leaves it, not the hub (which would end the broadcast).
  function show(on, focus = true) {
    if (listing === on) return;
    listing = on; document.body.classList.toggle("listing", on);
    if (on) { words = ""; by("videos-find").value = ""; ticked.clear(); setOptions(by("videos-order"), ORDERS(), "", order); paintList(); scrollTo({top: 0}); if (focus) by("videos-title").focus({preventScroll: true}); }
    else { ticked.clear(); tiles.clear(); list.replaceChildren(); if (focus && cast) by("onair-videos").focus({preventScroll: true}); }
  }
  const back = () => { if (history.state?.videos) history.back(); else show(false); };
  addEventListener("popstate", event => show(!!event.state?.videos && !!cast && !cast.share));
  by("onair-videos").addEventListener("click", () => { history.pushState({videos: true}, ""); show(true); });
  by("videos-back").addEventListener("click", back);
  by("videos-page").addEventListener("keydown", event => { if (event.key !== "Escape" || event.target === by("videos-find") && words) return; event.preventDefault(); if (ticked.size) clear(); else back(); });
  by("videos-find").addEventListener("input", event => { words = event.target.value; paintList(); });
  by("videos-order").addEventListener("change", event => { order = event.target.value; paintList(); });
  by("videos-add").addEventListener("click", () => run.choose());
  by("videos-clear").addEventListener("click", () => { clear(); by("videos-title").focus({preventScroll: true}); });
  by("videos-remove").addEventListener("click", event => void busy(event.currentTarget, remove));
  by("stop-keep").addEventListener("click", () => stopDialog.close());
  by("stop-all").addEventListener("click", () => { stopDialog.close(); void busy(by("videos-remove"), run.stop); });
  for (const [dialog, close] of [[wordDialog, "word-close"], [stopDialog, "stop-close"]]) by(close).addEventListener("click", () => dialog.close());

  return {
    /** Brings it up to date with the broadcast [now]; null when it's over. */
    paint(now) {
      if (now !== cast) {
        cast = now; shown = false; drawn = "";
        if (wordDialog.open) wordDialog.close(); if (stopDialog.open) stopDialog.close();
        if (listing) { const marked = history.state?.videos; show(false, false); if (marked) history.back(); }
      }
      by("onair-word").hidden = !cast; by("onair-videos").hidden = !cast || !!cast.share;
      if (!cast) { by("onair-word-value").textContent = ""; return; }
      paintWord(); if (cast.share) return;
      paintCard(); if (listing) paintList();
    },
    /** Something became known about one video: its tile alone, unless the order goes by it. */
    learned(id) { if (!cast || cast.share) return; paintCard(); if (!listing) return; if (order === "longest" || order === "shortest") paintList(); else if (tiles.has(id)) tile(id, cast.files.get(id)); },
    home() { if (listing) back(); },
    /** While more videos are being added. */
    adding(on) { const add = by("videos-add"); add.disabled = on; add.lastElementChild.textContent = on ? t("Adding videos…") : t("Add videos"); },
  };
}
