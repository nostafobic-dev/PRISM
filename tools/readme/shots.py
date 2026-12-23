#!/usr/bin/env python3
"""Turns raw app pictures into small README pictures.

    python3 tools/readme/shots.py            # build every scene in scenes.json
    python3 tools/readme/shots.py --check    # only check sizes and links (for CI)

Raw PNGs stay in app/build/ (ignored by git). Only the finished WebP files are committed.
Needs Pillow: pip install pillow
"""
import json
import re
import sys
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parents[2]
RAW = ROOT / "app/build/screenshots"
OUT = ROOT / "docs/screenshots"
SCENES = Path(__file__).with_name("scenes.json")
FONT = ROOT / "app/src/main/res/font/theme_host_grotesk_600.ttf"

PHONE_W = 400          # width of one phone in the finished file; shown at about half that, so it stays sharp
RADIUS = 34            # rounded screen corners
GAP = 28               # space between phones in a strip
LABEL_H = 64           # room over the phones for "1  Paste", when a scene has labels
QUALITY = 82           # WebP quality for photos of screens
ONE_MAX = 90 * 1024    # no single picture may be bigger than this
ALL_MAX = 900 * 1024   # nor all of them together


def phone(path, crop=None, width=PHONE_W):
    """One screen: cropped, scaled, corners rounded, with a hairline so it shows on white and on black."""
    im = Image.open(path).convert("RGB")
    if crop:  # [left, top, right, bottom] as parts of the picture, 0 to 1
        w, h = im.size
        im = im.crop((int(crop[0] * w), int(crop[1] * h), int(crop[2] * w), int(crop[3] * h)))
    size = (width, round(im.height * width / im.width))
    im = im.resize(size, Image.LANCZOS).convert("RGBA")
    big = (size[0] * 4, size[1] * 4)
    mask = Image.new("L", big, 0)
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, big[0] - 1, big[1] - 1), RADIUS * 4, fill=255)
    im.putalpha(mask.resize(size, Image.LANCZOS))
    ring = Image.new("RGBA", big, (0, 0, 0, 0))
    ImageDraw.Draw(ring).rounded_rectangle((2, 2, big[0] - 3, big[1] - 3), RADIUS * 4, outline=(128, 128, 136, 150), width=6)
    im.alpha_composite(ring.resize(size, Image.LANCZOS))
    return im


def label(text, width):
    """A dark pill with white words, readable on GitHub's white and black pages alike."""
    scale = 4
    font = ImageFont.truetype(str(FONT), 24 * scale)
    pill_w = int(font.getlength(text)) + 40 * scale
    im = Image.new("RGBA", (width * scale, LABEL_H * scale), (0, 0, 0, 0))
    draw = ImageDraw.Draw(im)
    left = (im.width - pill_w) // 2
    draw.rounded_rectangle((left, 0, left + pill_w, 46 * scale), 23 * scale, fill=(23, 26, 30, 255), outline=(128, 128, 136, 255), width=5)
    draw.text((im.width // 2, 23 * scale), text, font=font, fill="white", anchor="mm")
    return im.resize((width, LABEL_H), Image.LANCZOS)


def strip(phones, labels):
    """Phones side by side on a see-through background: one file, one download, one row in the README."""
    top = LABEL_H if any(labels) else 0
    height = max(p.height for p in phones) + top
    out = Image.new("RGBA", (sum(p.width for p in phones) + GAP * (len(phones) - 1), height), (0, 0, 0, 0))
    x = 0
    for p, words in zip(phones, labels):
        if words:
            out.paste(label(words, p.width), (x, 0))
        out.paste(p, (x, top))
        x += p.width + GAP
    return out


def build():
    OUT.mkdir(parents=True, exist_ok=True)
    missing = []
    for scene in json.loads(SCENES.read_text()):
        files = [RAW / s["file"] for s in scene["screens"]]
        gone = [f.name for f in files if not f.exists()]
        if gone:
            missing += gone
            continue
        image = strip([phone(f, s.get("crop"), scene.get("width", PHONE_W)) for f, s in zip(files, scene["screens"])], [s.get("label") for s in scene["screens"]])
        target = OUT / f"{scene['name']}.webp"
        for quality in range(QUALITY, 49, -6):  # step the quality down only if the file is over its limit
            image.save(target, "WEBP", quality=quality, method=6)
            if target.stat().st_size <= ONE_MAX:
                break
        print(f"{target.name:24} {image.width}x{image.height}  {target.stat().st_size / 1024:5.0f} KB  q{quality}")
    if missing:
        sys.exit("Missing raw pictures: " + ", ".join(missing))


def check():
    bad = []
    pictures = sorted(OUT.glob("*.webp"))
    for p in pictures:
        if p.stat().st_size > ONE_MAX:
            bad.append(f"{p.name} is {p.stat().st_size // 1024} KB (limit {ONE_MAX // 1024})")
    total = sum(p.stat().st_size for p in pictures)
    if total > ALL_MAX:
        bad.append(f"all pictures together are {total // 1024} KB (limit {ALL_MAX // 1024})")
    used = set()
    for doc in ("README.md", "INSTALL.md", "GUIDE.md"):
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
    print(f"{len(pictures)} pictures, {total // 1024} KB")
    if bad:
        sys.exit("\n".join(bad))


if __name__ == "__main__":
    check() if "--check" in sys.argv else (build(), check())
