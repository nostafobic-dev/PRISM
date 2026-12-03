"""Compile the original PRISM Vector title face. Requires Python 3 and fontTools.

All points below describe unslanted pen-space silhouettes in font units.
The terminal cuts are drawn into the shapes. Negative contours begin with "!".
Run: python3 build_vector_font.py
Brotli support in fontTools additionally produces a WOFF2.
"""

from importlib.util import find_spec
from pathlib import Path
from math import tan, radians
import json

from fontTools.fontBuilder import FontBuilder
from fontTools.pens.ttGlyphPen import TTGlyphPen
from fontTools.pens.boundsPen import BoundsPen
from fontTools.ttLib import TTFont
from fontTools.feaLib.builder import addOpenTypeFeaturesFromString

ROOT = Path(__file__).resolve().parent
CAP = 720
CANT = 12
SIDE = 76
ORIGIN = 28
GLYPHS = {}


def glyph(character, width, *contours):
    GLYPHS[character] = (width, contours)


# The open right flank of each bowl forms a visible channel through the letter.
glyph(
    "P",
    760,
    "0,0 0,619 102,720 642,720 757,605 757,526 601,526 601,544 565,580 159,580 159,431 545,431 591,477 751,477 751,439 603,291 159,291 159,45 114,0",
)
glyph(
    "R",
    804,
    "0,0 0,619 102,720 642,720 757,605 757,526 601,526 601,544 565,580 159,580 159,431 545,431 591,477 751,477 751,439 633,321 545,321 801,0 597,0 392,291 159,291 159,45 114,0",
)
glyph(
    "I",
    327,
    "0,0 0,62 68,130 96,130 96,590 13,590 143,720 327,720 327,654 263,590 251,590 251,130 324,130 194,0",
)
glyph(
    "S",
    748,
    "0,0 0,59 83,142 545,142 584,181 584,249 547,286 132,286 7,411 7,596 131,720 748,720 748,664 664,580 205,580 165,540 165,486 203,448 620,448 744,324 744,129 615,0",
)
glyph(
    "M",
    913,
    "0,0 0,620 100,720 201,720 458,401 704,720 913,720 913,88 825,0 755,0 755,487 498,162 414,162 158,477 158,49 109,0",
)

glyph(
    "A",
    818,
    "0,0 264,609 375,720 555,720 818,0 643,0 589,157 234,157 163,0",
    "!292,296 540,296 432,593",
)
glyph(
    "B",
    770,
    "0,0 0,619 101,720 638,720 747,611 747,486 651,391 762,287 762,126 636,0",
    "!158,424 536,424 591,479 591,540 551,580 158,580",
    "!158,140 559,140 604,185 604,245 558,291 158,291",
)
glyph(
    "C",
    772,
    "119,0 0,119 0,600 120,720 651,720 766,605 766,480 611,480 611,545 576,580 197,580 159,542 159,180 198,141 574,141 610,177 610,232 765,232 765,116 649,0",
)
glyph(
    "D",
    781,
    "0,0 0,619 100,720 603,720 777,546 777,401 618,401 618,488 527,580 159,580 159,141 527,141 618,232 618,348 777,348 777,174 602,0",
)
glyph(
    "E",
    711,
    "0,0 0,617 103,720 711,720 711,663 626,578 159,578 159,437 630,437 630,371 550,290 159,290 159,142 710,142 710,63 647,0",
)
glyph(
    "F",
    700,
    "0,0 0,617 103,720 700,720 700,664 614,578 159,578 159,431 608,431 608,372 526,290 159,290 159,45 114,0",
)
glyph(
    "G",
    785,
    "119,0 0,119 0,600 120,720 656,720 773,603 773,495 617,495 617,544 579,580 198,580 159,541 159,180 198,141 581,141 621,181 621,283 399,283 399,347 472,420 779,420 779,120 658,0",
)
glyph(
    "H",
    771,
    "0,0 0,620 100,720 158,720 158,439 608,439 608,664 664,720 767,720 767,64 703,0 608,0 608,290 158,290 158,47 111,0",
)
glyph(
    "J",
    725,
    "108,0 0,108 0,246 158,246 158,185 202,141 470,141 558,229 558,667 611,720 720,720 720,167 553,0",
)
glyph(
    "K",
    814,
    "0,0 0,620 100,720 159,720 159,437 258,437 551,720 774,720 774,690 421,366 812,0 580,0 274,292 159,292 159,47 112,0",
)
glyph("L", 687, "0,0 0,618 102,720 159,720 159,142 687,142 687,75 612,0")
glyph(
    "N",
    787,
    "0,0 0,620 100,720 178,720 624,250 624,668 676,720 783,720 783,81 702,0 632,0 158,481 158,48 110,0",
)
glyph(
    "O",
    786,
    "117,0 0,117 0,599 121,720 659,720 782,597 782,396 624,396 624,543 587,580 197,580 158,541 158,176 193,141 585,141 624,180 624,343 782,343 782,122 660,0",
)
glyph(
    "Q",
    842,
    "118,0 0,118 0,599 121,720 659,720 782,597 782,397 624,397 624,543 587,580 197,580 158,541 158,177 194,141 485,141 408,216 408,272 562,272 620,215 624,218 624,343 782,343 782,131 744,93 841,0 648,0 600,46 554,0",
)
glyph("T", 771, "0,578 0,620 100,720 771,720 771,661 688,578 457,578 457,50 406,0 299,0 299,578")
glyph(
    "U",
    773,
    "121,0 0,121 0,620 100,720 160,720 160,186 205,141 566,141 610,185 610,664 666,720 770,720 770,121 649,0",
)
glyph("V", 802, "281,0 0,704 0,720 170,720 391,156 597,655 661,720 802,720 504,71 431,0")
glyph(
    "W",
    1038,
    "189,0 0,720 167,720 291,226 463,575 565,575 747,228 883,625 980,720 1038,720 815,63 752,0 656,0 509,312 350,0",
)
glyph(
    "X",
    792,
    "0,0 0,32 301,361 3,686 3,720 196,720 397,478 586,693 614,720 781,720 781,690 491,362 792,28 792,0 591,0 392,246 190,0",
)
glyph(
    "Y",
    815,
    "327,0 327,280 0,690 0,720 186,720 410,429 633,692 663,720 815,720 815,680 485,282 485,47 438,0",
)
glyph("Z", 756, "0,0 0,115 489,580 0,580 0,645 77,720 753,720 753,607 261,141 753,141 753,73 680,0")

glyph(
    "0",
    759,
    "119,0 0,119 0,599 120,720 637,720 755,602 755,120 635,0",
    "!158,246 478,580 198,580 158,540",
    "!274,140 556,140 598,182 598,469",
)
glyph(
    "1",
    518,
    "0,393 0,565 177,720 379,720 379,142 516,142 516,70 446,0 79,0 79,65 156,142 219,142 219,559",
)
glyph(
    "2",
    744,
    "0,0 0,272 108,381 525,446 579,498 579,543 541,580 198,580 159,541 159,489 4,489 4,601 123,720 624,720 738,606 738,436 622,320 203,252 159,209 159,142 741,142 741,71 670,0",
)
glyph(
    "3",
    743,
    "0,0 0,61 81,142 534,142 579,187 579,253 535,297 188,297 188,360 260,432 538,432 579,473 579,543 542,580 0,580 0,646 74,720 618,720 736,602 736,441 651,365 737,283 737,118 619,0",
)
glyph(
    "4",
    758,
    "0,183 0,298 413,720 623,720 623,324 751,324 751,252 683,183 623,183 623,52 570,0 463,0 463,183",
    "!202,324 463,324 463,579",
)
glyph(
    "5",
    752,
    "0,0 0,61 81,142 546,142 589,185 589,325 551,363 0,363 0,618 102,720 741,720 741,654 667,580 159,580 159,507 629,507 746,389 746,124 621,0",
)
glyph(
    "6",
    750,
    "115,0 0,115 0,519 200,720 708,720 708,659 629,580 265,580 157,473 157,435 626,435 744,318 744,119 625,0",
    "!157,181 198,140 549,140 586,177 586,253 546,294 157,294",
)
glyph("7", 724, "79,0 79,64 487,579 0,579 0,649 72,720 719,720 719,605 259,31 228,0")
glyph(
    "8",
    755,
    "114,0 0,113 0,274 87,363 4,445 4,605 119,720 628,720 744,604 744,444 658,362 746,277 746,116 630,0",
    "!160,477 199,438 547,438 586,477 586,542 549,580 198,580 160,541",
    "!158,178 196,140 550,140 588,178 588,253 550,293 198,293 158,253",
)
glyph(
    "9",
    750,
    "40,0 40,61 120,141 486,141 590,244 590,279 124,279 5,397 5,596 128,720 630,720 748,602 748,197 551,0",
    "!164,458 202,421 590,421 590,542 552,580 206,580 164,539",
)

glyph(".", 146, "0,0 0,94 44,138 146,138 146,48 98,0")
glyph(",", 149, "-51,-101 0,20 0,92 44,138 149,138 149,47 56,-101")
glyph(":", 146, "0,0 0,94 44,138 146,138 146,48 98,0", "0,353 0,447 44,491 146,491 146,401 98,353")
glyph(
    ";",
    149,
    "-51,-101 0,20 0,92 44,138 149,138 149,47 56,-101",
    "0,353 0,447 44,491 146,491 146,401 98,353",
)
glyph(
    "!", 164, "13,202 2,619 103,720 164,720 149,249 102,202", "0,0 0,94 44,138 146,138 146,48 98,0"
)
glyph(
    "?",
    637,
    "212,208 212,325 306,418 434,444 471,481 471,544 434,580 160,580 119,539 119,496 0,496 0,608 111,720 522,720 633,609 633,412 527,308 381,275 329,223 329,208",
    "198,0 198,92 245,138 344,138 344,45 299,0",
)
glyph("/", 438, "0,-55 0,2 296,724 338,765 438,765 438,706 140,-14 98,-55")
glyph("\\", 438, "0,765 96,765 139,720 438,-4 438,-55 335,-55 296,-18 0,706")
glyph("-", 432, "0,280 0,348 66,414 432,414 432,348 364,280")
glyph("_", 631, "0,-79 0,-17 52,37 631,37 631,-24 575,-79")
glyph(
    "+",
    510,
    "0,265 0,384 193,384 193,578 309,578 309,384 504,384 504,265 309,265 309,71 193,71 193,265",
)
glyph(
    "=",
    510,
    "0,177 0,271 40,311 504,311 504,217 464,177",
    "0,392 0,484 42,526 504,526 504,434 462,392",
)
glyph("(", 271, "179,-95 0,83 0,568 178,746 271,746 271,678 139,544 139,110 271,-23 271,-95")
glyph(")", 271, "0,-95 0,-21 132,111 132,541 0,674 0,746 91,746 271,566 271,81 92,-95")
glyph("[", 302, "0,-79 0,670 76,746 302,746 302,665 254,618 135,618 135,49 302,49 302,-31 253,-79")
glyph("]", 302, "0,-79 0,0 49,49 167,49 167,618 0,618 0,700 47,746 302,746 302,-4 226,-79")
glyph("|", 137, "0,-121 0,697 61,758 135,758 135,-60 74,-121")
glyph("'", 137, "0,455 0,665 55,720 137,720 137,579 55,455")
glyph(
    '"',
    345,
    "0,455 0,665 55,720 137,720 137,579 55,455",
    "206,455 206,665 261,720 343,720 343,579 261,455",
)
glyph(
    "*",
    497,
    "32,295 137,421 0,469 28,578 177,536 173,685 292,685 291,536 440,578 468,469 327,421 433,296 339,224 234,357 124,222",
)
glyph(
    "#",
    683,
    "44,0 83,172 0,172 27,291 112,291 145,436 62,436 90,554 173,554 214,720 346,720 305,554 465,554 506,720 639,720 598,554 682,554 653,436 569,436 533,291 618,291 589,172 507,172 465,0 332,0 373,172 216,172 177,0",
    "!245,291 402,291 438,436 281,436",
)
glyph(
    "&",
    823,
    "114,0 0,114 0,284 139,420 85,475 85,602 203,720 520,720 632,607 632,493 402,347 575,202 670,308 831,308 831,273 690,120 813,17 813,0 604,0 565,35 512,0",
    "!161,173 197,138 431,138 466,158 251,329 161,246",
    "!236,522 289,470 476,565 445,591 274,591 236,554",
)
glyph(
    "%",
    836,
    "75,0 75,42 636,720 762,720 762,675 202,0",
    "75,405 0,480 0,645 75,720 254,720 327,647 327,482 250,405",
    "!101,520 119,502 207,502 226,521 226,604 208,623 120,623 101,604",
    "567,0 492,76 492,239 568,316 749,316 823,242 823,77 746,0",
    "!594,117 612,98 698,98 723,120 723,198 702,219 614,219 594,198",
)
glyph("–", 670, "0,280 0,348 66,414 670,414 670,348 602,280")
glyph("—", 900, "0,280 0,348 66,414 900,414 900,348 832,280")

# Minimize a few optical gaps at acute joins. These pairs avoid altering PRISM's measured default placement.
PAIRS = {
    ("A", "V"): -42,
    ("A", "W"): -33,
    ("A", "T"): -38,
    ("A", "Y"): -46,
    ("T", "A"): -44,
    ("T", "V"): -20,
    ("V", "A"): -48,
    ("W", "A"): -36,
    ("Y", "A"): -49,
    ("L", "T"): -42,
    ("L", "V"): -51,
    ("L", "Y"): -54,
    ("F", "A"): -25,
}
PUNCTUATION = {
    ".": "period",
    ",": "comma",
    ":": "colon",
    ";": "semicolon",
    "!": "exclam",
    "?": "question",
    "/": "slash",
    "\\": "backslash",
    "-": "hyphen",
    "_": "underscore",
    "+": "plus",
    "=": "equal",
    "(": "parenleft",
    ")": "parenright",
    "[": "bracketleft",
    "]": "bracketright",
    "|": "bar",
    "'": "quotesingle",
    '"': "quotedbl",
    "*": "asterisk",
    "#": "numbersign",
    "&": "ampersand",
    "%": "percent",
    "–": "endash",
    "—": "emdash",
}
NAMES = {c: PUNCTUATION.get(c, c) for c in GLYPHS}
NAMES.update(zip("0123456789", "zero one two three four five six seven eight nine".split()))


def draw_contour(pen, contour):
    negative = contour.startswith("!")
    points = [tuple(map(int, pair.split(","))) for pair in contour.lstrip("!").split()]
    area = sum(
        x * points[(i + 1) % len(points)][1] - y * points[(i + 1) % len(points)][0]
        for i, (x, y) in enumerate(points)
    )
    # TrueType uses clockwise filled contours, counterclockwise counters.
    if (area > 0) != negative:
        points.reverse()
    points = [(round(x + ORIGIN + tan(radians(CANT)) * y), y) for x, y in points]
    pen.moveTo(points[0])
    for p in points[1:]:
        pen.lineTo(p)
    pen.closePath()


def build():
    builder = FontBuilder(1000, isTTF=True)
    order = [".notdef", "space", *NAMES.values()]
    builder.setupGlyphOrder(order)
    glyphs, metrics = {}, {}
    for c, (width, contours) in GLYPHS.items():
        pen = TTGlyphPen(None)
        for contour in contours:
            draw_contour(pen, contour)
        shape = pen.glyph()
        name = NAMES[c]
        glyphs[name] = shape
        metrics[name] = (width + SIDE, min(x for x, y in shape.coordinates))
    for name, advance in ((".notdef", 500), ("space", 360)):
        glyphs[name] = TTGlyphPen(None).glyph()
        metrics[name] = (advance, 0)
    cmap = {ord(c): n for c, n in NAMES.items()}
    cmap.update(
        {
            32: "space",
            160: "space",
            8216: "quotesingle",
            8217: "quotesingle",
            8220: "quotedbl",
            8221: "quotedbl",
            8722: "hyphen",
            8209: "hyphen",
        }
    )
    builder.setupCharacterMap(cmap)
    builder.setupGlyf(glyphs)
    builder.setupHorizontalMetrics(metrics)
    builder.setupHorizontalHeader(
        ascent=840, descent=-160, lineGap=0, caretSlopeRise=1000, caretSlopeRun=213
    )
    builder.setupNameTable(
        {
            "familyName": "PRISM Vector",
            "styleName": "Bold Italic",
            "fullName": "PRISM Vector Bold Italic",
            "psName": "PRISMVector-BoldItalic",
            "uniqueFontIdentifier": "PRISM Vector 1.000",
            "version": "Version 1.000",
            "copyright": "Original display lettering for PRISM by nostafobic-dev",
            "description": "A wide, forward-canted display face with cut shoulders and vented bowls.",
        }
    )
    builder.setupOS2(
        usWeightClass=720,
        usWidthClass=7,
        fsSelection=33,
        sTypoAscender=840,
        sTypoDescender=-160,
        sTypoLineGap=0,
        usWinAscent=840,
        usWinDescent=160,
        sCapHeight=CAP,
        sxHeight=520,
    )
    builder.setupPost(italicAngle=-CANT)
    builder.setupHead(macStyle=3, created=3850000000, modified=3850000000)
    font = builder.font
    font.recalcTimestamp = False
    features = "languagesystem DFLT dflt; feature kern {\n"
    for (a, b), amount in PAIRS.items():
        features += f"  pos {a} {b} {amount};\n"
    addOpenTypeFeaturesFromString(font, features + "} kern;")
    stem = ROOT / "prism-vector"
    builder.save(stem.with_suffix(".ttf"))
    browser = TTFont(stem.with_suffix(".ttf"), recalcTimestamp=False)
    browser.flavor = "woff2" if find_spec("brotli") else "woff"
    browser.save(stem.with_suffix("." + browser.flavor))
    display = "PRISM"
    pen = BoundsPen(font.getGlyphSet())
    p = 0
    from fontTools.pens.transformPen import TransformPen

    placement = []
    for c in display:
        shape = font.getGlyphSet()[c]
        placement.append({"letter": c, "origin": p, "advance": metrics[c][0]})
        shape.draw(TransformPen(pen, (1, 0, 0, 1, p, 0)))
        p += metrics[c][0]
    report = {
        "family": "PRISM Vector",
        "unitsPerEm": 1000,
        "capHeight": CAP,
        "ascent": 840,
        "descent": -160,
        "lineGap": 0,
        "italicAngle": -CANT,
        "word": display,
        "wordAdvance": p,
        "wordInkBounds": list(pen.bounds),
        "glyphPositions": placement,
        "characters": len(cmap),
    }
    (ROOT / "metrics.json").write_text(json.dumps(report, indent=2) + "\n")
    print(json.dumps(report))


if __name__ == "__main__":
    build()
