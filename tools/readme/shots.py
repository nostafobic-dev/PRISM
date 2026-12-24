#!/usr/bin/env python3
"""The README's, guide's and install page's pictures: small WebP files of what tools/readme/pages.mjs drew.

    python3 tools/readme/shots.py            # after pages.mjs (its top says how)
    python3 tools/readme/shots.py bn         # the same for the Bangla edition (docs/screenshots/bn)
    python3 tools/readme/shots.py --check    # only check both editions: sizes, links and alt text

The big PNGs stay in app/build/ (ignored by git). Needs Pillow: pip install pillow
"""
import re
import sys
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parents[2]
DRAWN = ROOT / "app/build/pages"
OUT = ROOT / "docs/screenshots"

SCALE = 1280 / 2800    # from drawn to finished: 1280 wide, about 1.5 times as wide as GitHub shows it
QUALITY = 68           # WebP quality, stepped down only for a file over its limit
ONE_MAX = 45 * 1024    # no single picture may be bigger than this
ALL_MAX = 400 * 1024   # nor all of them together
NOT_HERE = {"social"}  # uploaded to GitHub by hand


# Each edition: where it's drawn, where its pictures go, and the documents that show them.
EDITIONS = {
    "en": (DRAWN, OUT, ("README.md", "INSTALL.md", "GUIDE.md")),
    "bn": (ROOT / "app/build/pages-bn", OUT / "bn", ("README.bn.md", "INSTALL.bn.md", "GUIDE.bn.md")),
}


def build(language):
    DRAWN, OUT, _ = EDITIONS[language]
    OUT.mkdir(parents=True, exist_ok=True)
    drawn = [p for p in sorted(DRAWN.glob("*.png")) if p.stem not in NOT_HERE]
    if not drawn:
        sys.exit("Nothing drawn yet: run tools/readme/pages.mjs first")
    for old in OUT.glob("*.webp"):
        if old.stem not in {p.stem for p in drawn}:
            old.unlink()
    for p in drawn:
        image = Image.open(p).convert("RGBA")
        image = image.resize((round(image.width * SCALE), round(image.height * SCALE)), Image.LANCZOS)
        target = OUT / f"{p.stem}.webp"
        for quality in range(QUALITY, 49, -4):
            image.save(target, "WEBP", quality=quality, method=6)
            if target.stat().st_size <= ONE_MAX:
                break
        print(f"{target.name:16} {image.width}x{image.height}  {target.stat().st_size / 1024:5.1f} KB  q{quality}")


def check(language):
    _, OUT, documents = EDITIONS[language]
    bad = []
    pictures = sorted(OUT.glob("*.webp"))
    for p in pictures:
        if p.stat().st_size > ONE_MAX:
            bad.append(f"{p.name} is {p.stat().st_size // 1024} KB (limit {ONE_MAX // 1024})")
    total = sum(p.stat().st_size for p in pictures)
    if total > ALL_MAX:
        bad.append(f"all pictures together are {total // 1024} KB (limit {ALL_MAX // 1024})")
    used = set()
    for doc in documents:
        text = (ROOT / doc).read_text()
        for tag in re.findall(r"<img\b[^>]*>", text):
            if not re.search(r'\balt="[^"]+"', tag):
                bad.append(f"{doc}: a picture has no alt text: {tag[:70]}")
        for link in re.findall(r'(?:src|srcset)="(docs/[^"]+)"|!\[[^\]]*\]\((docs/[^)]+)\)', text):
            name = link[0] or link[1]
            used.add(name)
            if not (ROOT / name).exists():
                bad.append(f"{doc}: {name} doesn't exist")
    for p in pictures:
        if str(p.relative_to(ROOT)) not in used:
            bad.append(f"{p.name} is not used in any document")
    print(f"{language}: {len(pictures)} pictures, {total // 1024} KB")
    return bad


if __name__ == "__main__":
    chosen = "bn" if "bn" in sys.argv else "en"
    if "--check" not in sys.argv:
        build(chosen)
    problems = [p for language in (EDITIONS if "--check" in sys.argv else [chosen]) for p in check(language)]
    if problems:
        sys.exit("\n".join(problems))
