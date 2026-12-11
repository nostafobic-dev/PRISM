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
