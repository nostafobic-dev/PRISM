"""Cut Q, E, F, T and O into the QEFTO Inlay lettering, and write the hub's copy (wordmark.woff).

2.0.1 part 6 (the rename PRISM -> QEFTO): the Inlay face was drawn for the five letters of PRISM only. These five
follow its construction: cap height 700, stems 143 wide, bars 124 thick, a 45-degree cut at a stem's top left, bar
ends cut on the slant of S's terminals (77 across for 124 up), round corners from P's bowl, Q's tail on R's leg.
Running it again rebuilds the same letters. Needs Python 3, fontTools and skia-pathops (for Q's merged outline).
Run: python3 add_inlay_letters.py
"""

from pathlib import Path

import pathops
from fontTools.pens.ttGlyphPen import TTGlyphPen
from fontTools.ttLib import TTFont

ROOT = Path(__file__).resolve().parent
FONT = ROOT.parent / "src/main/res/font/qefto_inlay.ttf"
WOFF = ROOT.parent / "src/main/assets/hub/wordmark.woff"

CAP, STEM, BAR, CUT, SLANT = 700, 143, 124, 82, 77
LEFT = 60  # a stem's left edge, as in P, R and M


def polygon(path, points):
    path.moveTo(points[0])
    for p in points[1:]:
        path.lineTo(p)
    path.closePath()


def rounded(path, x0, y0, x1, y1, rh, rv, clockwise):
    """A box with one quadratic curve per corner, like P's bowl. Starts halfway up its left side."""
    corners = [  # clockwise, y up: (corner, where the curve ends)
        ((x0, y1), (x0 + rh, y1)), ((x1, y1), (x1, y1 - rv)), ((x1, y0), (x1 - rh, y0)), ((x0, y0), (x0, y0 + rv)),
    ]
    starts = [(x0, y1 - rv), (x1 - rh, y1), (x1, y0 + rv), (x0 + rh, y0)]
    middle = (x0, (y0 + y1) // 2)
    path.moveTo(middle)
    if clockwise:
        for begin, (corner, finish) in zip(starts, corners):
            path.lineTo(begin)
            path.qCurveTo(corner, finish)
    else:  # the same corners the other way round, for a hole
        for begin, corner, finish in [
            ((x0, y0 + rv), (x0, y0), (x0 + rh, y0)), ((x1 - rh, y0), (x1, y0), (x1, y0 + rv)),
            ((x1, y1 - rv), (x1, y1), (x1 - rh, y1)), ((x0 + rh, y1), (x0, y1), (x0, y1 - rv)),
        ]:
            path.lineTo(begin)
            path.qCurveTo(corner, finish)
    path.closePath()


def letter_e(path):
    right = LEFT + STEM
    middle = 289
    polygon(path, [
        (LEFT, 0), (LEFT, CAP - CUT), (LEFT + CUT - 1, CAP), (660, CAP), (660 - SLANT, CAP - BAR),
        (right, CAP - BAR), (right, middle + BAR - 2), (600, middle + BAR - 2), (600 - SLANT, middle),
        (right, middle), (right, BAR), (660, BAR), (660 - SLANT, 0),
    ])


def letter_f(path):
    right = LEFT + STEM
    middle = 289
    polygon(path, [
        (LEFT, 0), (LEFT, CAP - CUT), (LEFT + CUT - 1, CAP), (660, CAP), (660 - SLANT, CAP - BAR),
        (right, CAP - BAR), (right, middle + BAR - 2), (600, middle + BAR - 2), (600 - SLANT, middle),
        (right, middle), (right, 0),
    ])


def letter_t(path):
    left, right = 30, 700
    stem = (left + SLANT + right) // 2 - STEM // 2 - 20
    polygon(path, [
        (left, CAP - BAR), (left + SLANT, CAP), (right, CAP), (right - SLANT, CAP - BAR),
        (stem + STEM, CAP - BAR), (stem + STEM, 0), (stem, 0), (stem, CAP - BAR),
    ])


O_BOX = (52, 0, 732, CAP)


def letter_o(path):
    x0, y0, x1, y1 = O_BOX
    rounded(path, x0, y0, x1, y1, 240, 220, clockwise=True)
    rounded(path, x0 + 145, y0 + BAR, x1 - 145, y1 - BAR, 118, 104, clockwise=False)


def letter_q(path):
    ring = pathops.Path()
    letter_o(ring.getPen())
    tail = pathops.Path()
    # R's leg runs 221 across for 275 down; the tail takes that slope through the ring's lower right.
    top, bottom, width = 250, -40, 175
    shift = round((top - bottom) * 221 / 275)
    polygon(tail.getPen(), [(430, top), (430 + width, top), (430 + width + shift, bottom), (430 + shift, bottom)])
    merged = pathops.op(ring, tail, pathops.PathOp.UNION)
    merged.draw(path)


LETTERS = {"E": (letter_e, 705), "F": (letter_f, 690), "T": (letter_t, 730), "O": (letter_o, 784), "Q": (letter_q, 800)}


def main():
    font = TTFont(FONT)
    glyf, hmtx, cmap = font["glyf"], font["hmtx"], font["cmap"]
    order = font.getGlyphOrder()
    for name, (draw, advance) in LETTERS.items():
        pen = TTGlyphPen(None)
        draw(pen)
        glyph = pen.glyph()
        glyph.recalcBounds(glyf)
        glyf[name] = glyph
        hmtx[name] = (advance, glyph.xMin)
        if name not in order:
            order.append(name)
        for table in cmap.tables:
            if table.isUnicode():
                table.cmap[ord(name)] = name
    font.setGlyphOrder(order)
    font["maxp"].recalc(font)
    font["head"].xMin = min(glyf[g].xMin for g in order if hasattr(glyf[g], "xMin"))
    font["head"].yMin = min(glyf[g].yMin for g in order if hasattr(glyf[g], "yMin"))
    font["head"].xMax = max(glyf[g].xMax for g in order if hasattr(glyf[g], "xMax"))
    font["head"].yMax = max(glyf[g].yMax for g in order if hasattr(glyf[g], "yMax"))
    for record in font["name"].names:
        text = record.toUnicode().replace("PRISM", "QEFTO")
        record.string = text
    font.save(FONT)
    woff = TTFont(FONT)
    woff.flavor = "woff"
    woff.save(WOFF)
    print("wrote", FONT.name, "and", WOFF.name, "with", "".join(sorted(chr(c) for c in font.getBestCmap())))


if __name__ == "__main__":
    main()
