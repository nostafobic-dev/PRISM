// beta94 (owner: "changing theme inside the app doesn't change the webpage theme… it should dynamically change"):
// every answer from the phone carries the tag of the theme it shows (X-Prism-Theme). When that differs from the
// stylesheet this page has, the new stylesheet is loaded next to the old one and the old one goes once it's in, so the
// page restyles itself without a reload and without a flash.
let shown = null, loading = null;

export function followTheme(response) {
  const tag = response?.headers?.get("X-Prism-Theme");
  if (!tag) return;
  // The first answer: the page came with the stylesheet of this moment.
  if (shown === null) { shown = tag; return; }
  if (tag === shown || tag === loading) return;
  loading = tag;
  const old = document.querySelector('link[rel="stylesheet"][href^="/theme.css"]');
  const next = document.createElement("link");
  next.rel = "stylesheet";
  next.href = "/theme.css?v=" + encodeURIComponent(tag.replace(/"/g, ""));
  next.onload = () => { if (loading === tag) { old?.remove(); shown = tag; loading = null; } else next.remove(); };
  next.onerror = () => { next.remove(); if (loading === tag) loading = null; };
  if (old) old.after(next); else document.head.append(next);
}

// rc18 (owner, N-284/N-286): the theme's texture behind the page (the stylesheet names it, --texture), in a layer of its
// own so moving it repaints only itself. It moves at a quarter of the page's scrolling (parallax), like the app's, and
// holds still when the browser or phone asks for less motion.
const layer = document.createElement("div");
layer.className = "prism-texture";
layer.setAttribute("aria-hidden", "true");
const field = document.querySelector("body > .field");
if (field) field.after(layer); else document.body.prepend(layer);
const still = matchMedia("(prefers-reduced-motion: reduce)");
// Only the page's own scrolling moves it, not a list or dialog scrolling inside it.
let queued = false;
function place() {
  queued = false;
  layer.style.setProperty("--texture-y", still.matches ? "0px" : (-0.25 * scrollY).toFixed(1) + "px");
}
addEventListener("scroll", () => { if (!queued) { queued = true; requestAnimationFrame(place); } }, {passive: true});
still.addEventListener?.("change", place);
