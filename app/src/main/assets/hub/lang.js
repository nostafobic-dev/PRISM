/**
 * 2.1.1 (N-393): the page speaks the phone's language, as it wears the phone's theme. What's in the page itself is written
 * by the phone; what these scripts say goes through t(), and what the hub answers, always in English, through told().
 */
import {words} from "./words.js";

const PLACE = /\{(=?)(\d*)\}/g;
const bangla = words.lang === "bn";
/** Digits in the page's language: "1:23" and "45%" written out by a script. */
export const num = text => bangla ? String(text).replace(/[0-9]/g, d => String.fromCharCode(0x09E6 + Number(d))) : String(text);
function filled(line, parts) {
  let next = 0;
  return line.replace(PLACE, (all, same, at) => {
    const part = parts[at ? Number(at) - 1 : next++];
    return typeof part === "number" && !same ? num(part) : String(part);
  });
}
/** [text] in the page's language, each "{}" one of [parts] in order ("{2}": the second); a number gets its digits. */
export function t(text, ...parts) {
  return filled(words.lines[text] || text, parts);
}
/** What's over: "Done" by itself is a button's word in Bangla. */
export const over = () => bangla ? t("Completed") : t("Done");
const patterns = words.kept.map(text => [new RegExp("^" + text.split(/\{=?\d*\}/).map(s => s.replace(/[.*+?^${}()|[\]\\]/g, "\\$&")).join("(.+?)") + "$"), text]);
const AMOUNT = /^[0-9][0-9.,:/ ]*(?:%| ?(?:B|kB|KB|MB|GB|TB))?$/;
/** What the hub answered, in the page's language; as it came when it isn't one of the hub's own sentences. */
export function told(text) {
  if (!bangla || !text) return text;
  if (words.lines[text]) return words.lines[text];
  if (text.includes(" · ")) return text.split(" · ").map(told).join(" · ");
  if (AMOUNT.test(text)) return num(text);
  for (const [pattern, english] of patterns) {
    const parts = pattern.exec(text)?.slice(1);
    if (parts) return filled(words.lines[english], parts.map(part => AMOUNT.test(part) ? num(part) : part));
  }
  return text;
}
/** A track's name from the phone ("Hindi · Stereo"), its language by its name here; [code] is that language's. */
export function spoken(label, code) {
  if (!bangla || !label) return label;
  const named = tag => { try { return new Intl.DisplayNames([tag], {type: "language"}).of(code); } catch { return ""; } };
  const english = code ? named("en") : "";
  return label.split(" · ").map(part => part === english ? named("bn") || part : told(part)).join(" · ");
}
