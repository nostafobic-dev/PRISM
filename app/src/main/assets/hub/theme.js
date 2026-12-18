// beta94 (owner: "changing theme inside the app doesn't change the webpage theme… it should dynamically change"):
// every answer from the phone carries the tag of the theme it shows (X-Qefto-Theme). When that differs from the
// stylesheet this page has, the new stylesheet is loaded next to the old one and the old one goes once it's in, so the
// page restyles itself without a reload and without a flash.
let shown = null, loading = null;

export function followTheme(response) {
  const tag = response?.headers?.get("X-Qefto-Theme");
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
// own. rc21 (owner: "remove the texture move when scrolling"): it holds still, as the app's does (rc18 moved it at a
// quarter of the page's scrolling).
const layer = document.createElement("div");
layer.className = "qefto-texture";
layer.setAttribute("aria-hidden", "true");
const field = document.querySelector("body > .field");
if (field) field.after(layer); else document.body.prepend(layer);
