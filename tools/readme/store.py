#!/usr/bin/env python3
"""The store listing's pictures (fastlane/metadata/android/en-US/images), from what tools/readme/store.mjs drew.

    python3 tools/readme/store.py            # after store.mjs has drawn app/build/store/*.png (its top says how)
    python3 tools/readme/store.py bn         # the same for the Bangla listing (bn-BD), from app/build/store-bn
    python3 tools/readme/store.py --check    # only check both listings: lengths, sizes, nothing missing

F-Droid takes PNG and JPEG only, so these aren't WebP. Commit them only when they're final: git keeps every version.
"""
import re
import sys

from PIL import Image

import shots

METADATA = shots.ROOT / "fastlane/metadata/android"
LISTING = METADATA / ("bn-BD" if "bn" in sys.argv else "en-US")
IMAGES = LISTING / "images"
INK = "#171A1E"
DRAWN = shots.ROOT / ("app/build/store-bn" if "bn" in sys.argv else "app/build/store")
PICTURES = 8             # Google Play takes at most eight; F-Droid any number
SIZE = (1080, 1920)
ALL_MAX = 3 * 1024 * 1024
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


def drawn(name, size, target):
    """Drawn at twice its size, so it's scaled down here; full colour detail, since the backgrounds are strong."""
    im = Image.open(DRAWN / f"{name}.png").convert("RGB").resize(size, Image.LANCZOS)
    im.save(target, quality=88, subsampling=0, optimize=True, progressive=True)


def screenshots():
    folder = IMAGES / "phoneScreenshots"
    folder.mkdir(parents=True, exist_ok=True)
    for n in range(1, PICTURES + 1):
        drawn(n, SIZE, folder / f"{n}.jpg")


def check(LISTING):
    IMAGES = LISTING / "images"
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
    phones = sorted((IMAGES / "phoneScreenshots").iterdir())
    if [p.name for p in phones] != [f"{n}.jpg" for n in range(1, PICTURES + 1)]:
        bad.append(f"phoneScreenshots holds {', '.join(p.name for p in phones)}, not 1.jpg to {PICTURES}.jpg")
    bad += [f"{p.name} isn't {SIZE[0]}x{SIZE[1]}" for p in phones if Image.open(p).size != SIZE]
    pictures = [p for p in IMAGES.rglob("*") if p.is_file()]
    print(f"{LISTING.name}: {len(pictures)} listing pictures, {sum(p.stat().st_size for p in pictures) // 1024} KB")
    if sum(p.stat().st_size for p in pictures) > ALL_MAX:
        bad.append(f"the pictures together are over {ALL_MAX // 1024} KB")
    return [f"{LISTING.name}: {b}" for b in bad]


if __name__ == "__main__":
    only_check = "--check" in sys.argv
    if not only_check:
        IMAGES.mkdir(parents=True, exist_ok=True)
        icon(), drawn("feature", (1024, 500), IMAGES / "featureGraphic.jpg"), screenshots()
    problems = [p for listing in (sorted(METADATA.iterdir()) if only_check else [LISTING]) for p in check(listing)]
    if problems:
        sys.exit("\n".join(problems))
