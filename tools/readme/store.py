#!/usr/bin/env python3
"""The store listing's pictures (fastlane/metadata/android/en-US/images), from the same raw app pictures as the README's.

    python3 tools/readme/store.py            # after ReadmeShotsTest has drawn app/build/screenshots/readme-*.png
    python3 tools/readme/store.py --check    # only check the listing: lengths, sizes, nothing missing

F-Droid takes PNG and JPEG only, so these aren't WebP. Commit them only when they're final: git keeps every version.
"""
import re
import sys

from PIL import Image, ImageDraw, ImageFont

import shots

LISTING = shots.ROOT / "fastlane/metadata/android/en-US"
IMAGES = LISTING / "images"
INK = "#171A1E"
SCREENS = ["media-queue", "cloud-home-jade", "files-albums", "hub-running", "media-quality", "cloud-backup"]
LIMITS = {"title.txt": 50, "short_description.txt": 80, "full_description.txt": 4000}


def mark(size):
    """The logo's four white pieces on see-through, from the big original."""
    big = Image.open(shots.ROOT / "tools/logo/qefto-logo.png").convert("L")
    box = (47, 167, 1087, 1207)  # a square round the mark, inside the original's dark tile
    # The tile is almost black and the pieces white: stretch that to 0 to 255.
    pieces = big.crop(box).point(lambda v: max(0, min(255, (v - 60) * 255 // 170)))
    out = Image.new("RGBA", pieces.size, "white")
    out.putalpha(pieces)
    return out.resize((size, size), Image.LANCZOS)


def icon():
    im = Image.new("RGBA", (512, 512), INK)
    im.alpha_composite(mark(512))
    im.convert("RGB").save(IMAGES / "icon.png", optimize=True)


def feature():
    im = Image.new("RGBA", (1024, 500), INK)
    for x, name in ((560, "media-queue"), (790, "cloud-home-jade")):
        im.alpha_composite(shots.phone(shots.RAW / f"readme-{name}.png", width=208), (x, 24))
    im.alpha_composite(mark(150), (22, 78))
    draw = ImageDraw.Draw(im)
    font = lambda size: ImageFont.truetype(str(shots.FONT), size)
    draw.text((52, 214), "Qefto", font=font(76), fill="white")
    draw.text((54, 318), "Download it. Back it up.\nBeam it to any screen.", font=font(33), fill="#D8DADF", spacing=8)
    im.convert("RGB").save(IMAGES / "featureGraphic.jpg", quality=88, optimize=True)


def screenshots():
    folder = IMAGES / "phoneScreenshots"
    folder.mkdir(parents=True, exist_ok=True)
    for n, name in enumerate(SCREENS, 1):
        im = Image.open(shots.RAW / f"readme-{name}.png").convert("RGB")
        im.resize((720, round(im.height * 720 / im.width)), Image.LANCZOS).save(folder / f"{n}.jpg", quality=82, optimize=True)


def check():
    bad = []
    for name, limit in LIMITS.items():
        length = len((LISTING / name).read_text().strip())
        if not 0 < length <= limit:
            bad.append(f"{name}: {length} characters (limit {limit})")
    code = re.search(r"versionCode = (\d+)", (shots.ROOT / "app/build.gradle.kts").read_text())[1]
    notes = LISTING / f"changelogs/{code}.txt"
    if not notes.exists():
        bad.append(f"changelogs/{code}.txt is missing")
    for f in (LISTING / "changelogs").glob("*.txt"):
        if len(f.read_text().strip()) > 500:
            bad.append(f"{f.name}: over 500 characters")
    for name, size in (("icon.png", (512, 512)), ("featureGraphic.jpg", (1024, 500))):
        if Image.open(IMAGES / name).size != size:
            bad.append(f"{name} isn't {size[0]}x{size[1]}")
    pictures = [p for p in IMAGES.rglob("*") if p.is_file()]
    print(f"{len(pictures)} listing pictures, {sum(p.stat().st_size for p in pictures) // 1024} KB")
    if bad:
        sys.exit("\n".join(bad))


if __name__ == "__main__":
    if "--check" not in sys.argv:
        IMAGES.mkdir(parents=True, exist_ok=True)
        icon(), feature(), screenshots()
    check()
