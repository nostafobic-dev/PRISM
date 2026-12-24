import {t,num} from "./lang.js";

export const by = id => document.getElementById(id);
/**
 * Copies text. beta71 (N-161): on plain http:// browsers hide navigator.clipboard, so the older copy command is the
 * fallback; Copy buttons work on both.
 */
export async function copyText(text) {
  if (navigator.clipboard?.writeText && window.isSecureContext) return navigator.clipboard.writeText(text);
  const area = node("textarea", text);
  area.setAttribute("readonly", ""); area.style.position = "fixed"; area.style.opacity = "0"; area.style.inset = "0";
  document.body.append(area); area.select();
  try { if (!document.execCommand("copy")) throw Error(t("This browser couldn't copy. Select the text and copy it.")); }
  finally { area.remove(); }
}
/** True on the hub's plain http:// address, unless it's a Tailscale address (100.64.0.0/10), which Tailscale encrypts. */
export function plainLink() {
  if (location.protocol !== "http:") return false;
  const m = /^100\.(\d+)\.\d+\.\d+$/.exec(location.hostname);
  return !(m && Number(m[1]) >= 64 && Number(m[1]) <= 127);
}
export function node(tag, text, className) {
  const element = document.createElement(tag);
  if (text !== undefined && text !== null) element.textContent = text;
  if (className) element.className = className;
  return element;
}
export function message(target, text = "", bad = false) {
  target.hidden = !text;
  target.textContent = text;
  target.classList.toggle("error", bad);
}
let toastTimer;
export function notify(text, bad = false) {
  const target = by("toast");
  clearTimeout(toastTimer);
  message(target, text, bad);
  toastTimer = setTimeout(() => message(target), bad ? 8000 : 4500);
}
export async function busy(button, task, report = error => notify(error.message, true)) {
  if (button.dataset.working) return;
  button.dataset.working = "1";
  button.disabled = true;
  button.setAttribute("aria-busy", "true");
  try { await task(); } catch (error) {
    if (error.name !== "AbortError") report(error);
  } finally {
    delete button.dataset.working;
    button.disabled = false;
    button.removeAttribute("aria-busy");
  }
}
export function button(text, task, className = "neutral") {
  const control = node("button", text, className);
  control.type = "button";
  control.addEventListener("click", () => busy(control, task));
  return control;
}
export function bytes(value) {
  if (!Number.isFinite(value) || value < 0) return t("Unknown size");
  if (value < 1024) return num(value) + " B";
  const units = ["KiB","MiB","GiB","TiB"];
  let n = value / 1024, i = 0;
  while (n >= 1024 && i < units.length - 1) { n /= 1024; i++; }
  return num(n.toLocaleString(undefined, {maximumFractionDigits: n >= 10 ? 0 : 1})) + " " + units[i];
}
export function setOptions(select, choices, placeholder = "", want = select.value) {
  const signature = JSON.stringify([choices, placeholder]);
  if (select.dataset.choices !== signature) {
    select.dataset.choices = signature;
    const options = choices.map(([value, label]) => new Option(label, String(value)));
    if (placeholder) options.unshift(new Option(placeholder, ""));
    select.replaceChildren(...options);
  }
  if (Array.from(select.options).some(option => option.value === String(want))) select.value = String(want);
}
export function row(title, detail, icon) {
  const wrap = node("article", null, "glass row");
  const emblem = node("span", null, "tile-icon icon-" + icon);
  emblem.setAttribute("aria-hidden", "true");
  const body = node("div", null, "row-text");
  const description = node("p", detail);
  description.hidden = !detail;
  const controls = node("div", null, "actions");
  body.append(node("h3", title), description, controls);
  wrap.append(emblem, body);
  return {wrap, body, controls};
}
export function rows(target, items, signature, render, emptyTitle, emptyDetail) {
  if (!items.length) {
    // beta53: a list with no empty message (the Send page's transfers in progress) is simply empty.
    if (!emptyTitle) { target.replaceChildren(); return; }
    if (!target.firstElementChild?.classList.contains("empty")) {
      const empty = node("div", null, "empty");
      empty.append(node("h3", emptyTitle), node("p", emptyDetail)); target.replaceChildren(empty);
    }
    return;
  }
  const old = new Map(Array.from(target.children).map(el => [el.dataset.id, el]));
  const seen = new Set();
  items.forEach((item, index) => {
    const id = String(item.id), key = signature(item);
    let element = old.get(id);
    if (!element || key !== element.dataset.signature) {
      const fresh = render(item);
      fresh.dataset.id = id;
      fresh.dataset.signature = key;
      // beta53: a row that's new slides in (staggered); one that only changed is swapped in place, without moving.
      if (!element) { fresh.classList.add("enter"); fresh.style.setProperty("--i", String(Math.min(index, 8))); }
      if (element) element.replaceWith(fresh); element = fresh;
    }
    seen.add(element);
    if (target.children[index] !== element) target.insertBefore(element, target.children[index] || null);
  });
  for (const child of Array.from(target.children)) if (!seen.has(child)) child.remove();
}
export const validCode = value => /^(?=[A-Z0-9]*[A-Z])(?=[A-Z0-9]*[0-9])[A-Z0-9]{8}$/.test(value);
/**
 * A code field: spaces, dashes and lower case are cleaned away, including in pasted codes ("ABCD EFGH" works), and
 * when the field sits in an .otp box row each character is drawn in its own box.
 */
export function wireCode(input) {
  input.maxLength = 24;
  const wrap = input.closest(".otp"), boxes = wrap ? [...wrap.querySelectorAll(".otp-boxes span")] : [];
  const paint = () => boxes.forEach((box, i) => {
    box.textContent = input.value[i] || "";
    box.classList.toggle("filled", !!input.value[i]);
    box.classList.toggle("current", i === Math.min(input.value.length, 7) && document.activeElement === input);
  });
  const clean = () => { input.value = input.value.toUpperCase().replace(/[^A-Z0-9]/g, "").slice(0,8); input.setCustomValidity(""); paint(); };
  input.addEventListener("input", clean);
  input.addEventListener("paste", event => {
    const text = event.clipboardData?.getData("text");
    if (text == null) return;
    event.preventDefault(); input.value = text; clean();
  });
  if (wrap) {
    input.addEventListener("focus", () => { wrap.classList.add("focused"); paint(); });
    input.addEventListener("blur", () => { wrap.classList.remove("focused"); paint(); });
    input.addEventListener("keyup", paint);
  }
}
export function readCode(input) {
  const value = input.value.toUpperCase().trim();
  if (!validCode(value)) {
    input.setCustomValidity(t("Enter all eight letters and numbers from the code."));
    input.reportValidity();
    throw Error(t("Check the eight-character code."));
  }
  return value;
}
const expiryTimers = new WeakMap();
/**
 * Shows a one-time code. ttlMs is relative to when the host answered, so phones with different
 * clocks still agree on the countdown.
 */
export function credential(target, code, hint, ttlMs) {
  if (!validCode(code)) throw Error(t("The host did not return a valid code."));
  target.hidden = false;
  clearInterval(expiryTimers.get(target));
  const children = [];
  if (hint) children.push(node("p", hint, "hint"));
  // One box per character: copying the code never picks up a space (owner, beta10).
  const shown = node("span", "", "code-boxes"); shown.setAttribute("aria-label", t("Code {}", code.split("").join(" ")));
  for (const [i, ch] of [...code].entries()) { const box = node("span", ch, "code-box"); box.style.animationDelay = (i * 35) + "ms"; shown.append(box); }
  children.push(shown);
  children.push(button(t("Copy"), async () => { await copyText(code); notify(t("Code copied.")); }));
  if (Number.isFinite(ttlMs)) {
    const expires = Date.now() + ttlMs;
    const left = node("p", "", "hint countdown");
    children.push(left);
    const tick = () => {
      const seconds = Math.ceil((expires - Date.now()) / 1000);
      if (!target.isConnected) return clearInterval(expiryTimers.get(target));
      if (seconds <= 0) {
        clearInterval(expiryTimers.get(target));
        target.replaceChildren(node("p", t("Code expired. Request a new one."), "hint"));
      } else left.textContent = seconds < 120 ? t("Expires in {} s", seconds) : t("Expires in {} min", Math.ceil(seconds / 60));
    };
    tick();
    expiryTimers.set(target, setInterval(tick, 500));
  }
  target.replaceChildren(...children);
}
export function showCredential(title, name, code, ttlMs) {
  by("credential-title").textContent = title;
  by("credential-name").textContent = name;
  credential(by("credential-value"), code, t("Single-use code"), ttlMs);
  by("credential-dialog").showModal();
}
export function showPlayer(title, src, isAudio) {
  const media = node(isAudio ? "audio" : "video");
  media.controls = true; media.playsInline = true; media.preload = "metadata";
  by("player-title").textContent = title;
  message(by("player-status"));
  media.addEventListener("error", () => message(by("player-status"), t("This browser could not play the media. Check host access and codec support."), true));
  by("player-body").replaceChildren(media);
  by("player").showModal();
  media.src = src;
  media.play().catch(() => {});
}
export function turnOffPlayer() {
  const media = by("player-body").firstElementChild;
  if (media) { media.pause(); media.removeAttribute("src"); media.load(); media.remove(); }
  message(by("player-status"));
}
export const idPath = id => encodeURIComponent(String(id));
export function checkable(text, value, name) {
  const label = node("label");
  const input = node("input");
  input.type = "checkbox"; input.name = name; input.value = value;
  label.append(input, node("span", text)); return label;
}
