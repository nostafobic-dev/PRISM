#!/usr/bin/env python3
"""
rc18 (owner: "add different textures for each theme … make sure it follows qefto's current blur effects with a texture
based bg"; N-284): QEFTO's theme textures, drawn from scratch with numpy. No AI service and no outside images: every
pattern is built here from periodic noise, weaves, cells and veins, so each tile repeats without a seam.

Each texture is a grey relief: mid grey (128) leaves the page colour as it is, lighter grey becomes white light and
darker grey becomes black shade. The app turns it into light and shade at the strengths each theme sets in
design/Textures.kt (kept under the contrast its text needs; Rc18Test checks), and the hub's web pages get the same
picture from the phone.

    python3 tools/textures/textures.py            # writes app/src/main/res/raw/texture_linen.webp
    python3 tools/textures/textures.py --preview DIR   # also a phone-sized picture of it over each theme's page colour

rc22 (owner: "no more different texture. Make every theme's texture like linen", N-290): every theme draws Linen's
tile, so only that one is written; design/Textures.kt sets each theme's strengths. The other makers below are rc18's and
rc19's own textures, kept for the record (`--only` still writes them).

Needs numpy and Pillow (with WebP). Same seeds, same pictures.
"""
import argparse
import math
import os
import re

import numpy as np
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.normpath(os.path.join(HERE, "..", ".."))
OUT = os.path.join(ROOT, "app", "src", "main", "res", "raw")
DESIGN = os.path.join(ROOT, "app", "src", "main", "java", "dev", "nostafobic", "qefto", "design")


# ---------------------------------------------------------------------------------------------------------------------
# Periodic building blocks: everything is computed on a torus, so the tile's edges meet.
# ---------------------------------------------------------------------------------------------------------------------

def freqs(n):
    f = np.fft.fftfreq(n) * n  # cycles per tile
    return np.meshgrid(f, f)  # fx varies along x (columns), fy along y (rows)


def band(n, lo, hi, seed, stretch=1.0, angle=0.0, power=0.0):
    """Noise with features between lo and hi cycles per tile; [stretch] > 1 makes them long along [angle] (radians)."""
    rng = np.random.default_rng(seed)
    fx, fy = freqs(n)
    c, s = math.cos(angle), math.sin(angle)
    u = fx * c + fy * s          # across the long direction
    v = -fx * s + fy * c
    r = np.sqrt((u * stretch) ** 2 + v ** 2)
    shape = np.exp(-((np.log(np.maximum(r, 1e-6)) - math.log(math.sqrt(lo * hi))) ** 2) / (2 * (math.log(hi / lo) / 2.5) ** 2))
    shape *= np.maximum(r, 1e-6) ** (-power)
    shape[0, 0] = 0
    spectrum = np.fft.fft2(rng.standard_normal((n, n))) * shape
    out = np.real(np.fft.ifft2(spectrum))
    return out / (out.std() + 1e-12)


def blur(img, sigma):
    """Gaussian blur of [sigma] pixels, wrapping round the edges."""
    if sigma <= 0:
        return img
    n = img.shape[0]
    fx, fy = freqs(n)
    g = np.exp(-2 * (math.pi * sigma / n) ** 2 * (fx ** 2 + fy ** 2))
    return np.real(np.fft.ifft2(np.fft.fft2(img) * g))


def sample(img, x, y):
    """Bilinear lookup at (x, y) pixels, wrapping."""
    n = img.shape[0]
    x0 = np.floor(x).astype(int); y0 = np.floor(y).astype(int)
    tx = x - x0; ty = y - y0
    x0 %= n; y0 %= n
    x1 = (x0 + 1) % n; y1 = (y0 + 1) % n
    return (img[y0, x0] * (1 - tx) * (1 - ty) + img[y0, x1] * tx * (1 - ty) +
            img[y1, x0] * (1 - tx) * ty + img[y1, x1] * tx * ty)


def warp(img, dx, dy):
    n = img.shape[0]
    yy, xx = np.mgrid[0:n, 0:n].astype(float)
    return sample(img, xx + dx, yy + dy)


def relief(h, light=(-0.6, -0.8), depth=1.0):
    """How a surface of heights [h] catches light from [light] (x, y; up-left by default): 0 = flat, + lit, - shaded."""
    gx = (np.roll(h, -1, axis=1) - np.roll(h, 1, axis=1)) * 0.5 * depth
    gy = (np.roll(h, -1, axis=0) - np.roll(h, 1, axis=0)) * 0.5 * depth
    lx, ly = light
    lz = 0.7
    norm = math.sqrt(lx * lx + ly * ly + lz * lz)
    lx, ly, lz = lx / norm, ly / norm, lz / norm
    nz = 1.0 / np.sqrt(gx * gx + gy * gy + 1.0)
    lit = (-gx * lx - gy * ly + 1.0 * lz) * nz
    return lit - lz


def lines(n, count, length, seed, width=1.0, angle=None, spread=math.pi, curl=0.0, weight=(0.4, 1.0)):
    """[count] thin strokes about [length] px long, drawn wrapping round the tile (fibres)."""
    rng = np.random.default_rng(seed)
    acc = np.zeros((n, n))
    for _ in range(count):
        x, y = rng.uniform(0, n, 2)
        a = (angle if angle is not None else 0.0) + rng.uniform(-spread / 2, spread / 2)
        steps = max(2, int(length * rng.uniform(0.5, 1.5)))
        w = rng.uniform(*weight)
        bend = rng.normal(0, curl)
        for _ in range(steps):
            acc[int(y) % n, int(x) % n] += w
            a += bend
            x += math.cos(a); y += math.sin(a)
    return blur(acc, width)


def dots(n, cells, seed, jitter=0.9):
    """Worley distances: for each pixel, how far the nearest of [cells]² jittered points is (in cells)."""
    rng = np.random.default_rng(seed)
    pts = (np.stack(np.meshgrid(np.arange(cells), np.arange(cells)), -1).reshape(-1, 2) + 0.5 +
           rng.uniform(-jitter / 2, jitter / 2, (cells * cells, 2))) * (n / cells)
    yy, xx = np.mgrid[0:n, 0:n].astype(float)
    best = np.full((n, n), 1e9)
    cell = n / cells
    for px, py in pts:
        dx = np.abs(xx - px); dx = np.minimum(dx, n - dx)
        dy = np.abs(yy - py); dy = np.minimum(dy, n - dy)
        best = np.minimum(best, np.hypot(dx, dy))
    return best / cell


def normalise(v, lo=0.5, hi=99.5):
    """Scales [v] into -1 … 1 with 0 kept as 0 (the page colour), so its rare extremes sit at the ends."""
    a, b = np.percentile(v, [lo, hi])
    scale = max(abs(a), abs(b), 1e-9)
    return np.clip(v / scale, -1, 1)


def unit(v):
    v = v - v.min()
    return v / (v.max() + 1e-12)


# ---------------------------------------------------------------------------------------------------------------------
# The textures. Each returns relief values in -1 … 1 (before the theme's strengths).
# ---------------------------------------------------------------------------------------------------------------------

def paper(n):
    """Light: paper fibres. A soft tooth, short pale fibres lying in the sheet, a faint cloudy formation."""
    tooth = blur(band(n, 90, 240, 11), 0.8)
    fibres = lines(n, 1300, 34, 12, width=1.0, curl=0.012, weight=(0.3, 0.8))
    fibres = np.tanh(fibres / (fibres.std() + 1e-9) * 0.6)
    cloud = band(n, 3, 9, 13)
    return normalise(0.35 * relief(tooth, depth=3.0) + 0.6 * fibres + 0.2 * relief(blur(fibres, 1.0), depth=1.5) - 0.3 * cloud)


def foam(n):
    """Crema: latte-foam swirls. Broad creamy bands folding round slow eddies, a fine bubbly surface."""
    base = band(n, 1.2, 3.0, 21)
    swirl = warp(base, band(n, 1, 3, 22) * n * 0.08, band(n, 1, 3, 23) * n * 0.08)
    swirl = warp(swirl, band(n, 2, 5, 24) * n * 0.025, band(n, 2, 5, 25) * n * 0.025)
    bands = np.sin(swirl * 4.5)
    h = blur(bands, 3.0)
    bubbles = dots(n, 90, 27, jitter=1.0)
    pits = -np.exp(-(bubbles / 0.2) ** 2)
    return normalise(0.55 * bands + relief(h, depth=14.0) + 0.18 * relief(blur(pits, 0.7), depth=2.0))


def weave(n, threads, seed, slub=0.5, fuzz=0.35, coarse=False):
    """A plain weave: [threads] threads each way over and under, uneven thickness (slubs), fuzz between them."""
    yy, xx = np.mgrid[0:n, 0:n].astype(float)
    rng = np.random.default_rng(seed)
    # Each thread wanders a little and swells along its length.
    wob_x = band(n, 2, 6, seed + 1) * (n / threads) * 0.12
    wob_y = band(n, 2, 6, seed + 2) * (n / threads) * 0.12
    px = (xx + wob_x) * threads / n   # position across vertical threads
    py = (yy + wob_y) * threads / n
    swell_v = 1 + slub * band(n, 8, 30, seed + 3, stretch=6, angle=0.0) * 0.35
    swell_h = 1 + slub * band(n, 8, 30, seed + 4, stretch=6, angle=math.pi / 2) * 0.35
    across_v = np.cos(2 * math.pi * px)      # 1 at a vertical thread's middle
    across_h = np.cos(2 * math.pi * py)
    over = np.sign(np.sin(math.pi * px) * np.sin(math.pi * py))   # which thread is on top in each crossing
    along_v = np.abs(np.sin(math.pi * py))   # a thread rises where it crosses over
    along_h = np.abs(np.sin(math.pi * px))
    vert = np.clip(across_v * swell_v, 0, None) ** 0.7 * (0.55 + 0.45 * along_v)
    horiz = np.clip(across_h * swell_h, 0, None) ** 0.7 * (0.55 + 0.45 * along_h)
    h = np.where(over > 0, np.maximum(vert, 0.6 * horiz), np.maximum(horiz, 0.6 * vert))
    h = h + fuzz * band(n, 150, 400, seed + 5) * 0.3
    if coarse:
        h = h + 0.25 * band(n, 4, 12, seed + 6)
    return h


def linen(n):
    """Linen: woven linen, fine and even, with the odd thicker thread.

    2.1.0 part 2 (N3, N-326: "finer and fainter by day"): 168 threads a tile where rc22 had 112 (a thread every 2.1 dp
    on a phone, was 3.2), and half the slow mottling (0.08, was 0.15), so it reads as a fine weave, not grey clouds.
    design/Textures.kt halved the day themes' strengths with it; the night themes have none.
    """
    h = weave(n, 168, 31, slub=0.9, fuzz=0.4)
    shade = relief(blur(h, 0.7), depth=3.0)
    return normalise(shade - 0.08 * band(n, 3, 9, 36))


def linen_night(n):
    """rc22's Linen, the night themes' tile again since the rc5 list (item 2, Q3, N-345: "night textures as they were
    before"): 112 threads a tile (a thread every 3.2 dp on a phone) and rc22's slow mottling (0.15), written at quality 82.
    """
    h = weave(n, 112, 31, slub=0.9, fuzz=0.4)
    shade = relief(blur(h, 0.7), depth=3.0)
    return normalise(shade - 0.15 * band(n, 3, 9, 36))


def washi(n):
    """Matcha: washi paper. Long, nearly straight pale fibres laid every way over a soft cloudy formation."""
    long_fibres = lines(n, 260, 220, 41, width=1.0, curl=0.003, weight=(0.4, 1.0))
    fine = lines(n, 900, 50, 42, width=0.7, curl=0.01, weight=(0.2, 0.5))
    f = long_fibres / (long_fibres.std() + 1e-9) + 0.5 * fine / (fine.std() + 1e-9)
    cloud = band(n, 2, 7, 43)
    return normalise(0.6 * np.tanh(f * 0.5) + 0.2 * relief(blur(f, 1.2), depth=1.2) - 0.25 * cloud + 0.1 * band(n, 140, 320, 44))


def peel(n):
    """Zest: citrus peel. Small round pores pressed into a gently uneven skin, lit from the top left."""
    d = dots(n, 58, 51, jitter=1.0)
    pores = -np.exp(-(d / 0.34) ** 2)
    skin = 0.35 * band(n, 4, 14, 52) + 0.08 * band(n, 60, 160, 53)
    h = blur(pores, 1.0) + skin * 0.6
    return normalise(relief(h, depth=9.0) + 0.1 * skin)


def marble(n):
    """Murano: marble veins. A soft cloudy body crossed by long dark veins that drift and wander, some soft, some hair-thin."""
    yy, xx = np.mgrid[0:n, 0:n].astype(float)

    def veins(a, b, wander, width, seed):
        # Whole numbers of veins across and down, so the tile's edges meet; the wander stays gentler
        # than the veins' own slope, so they bend without closing into loops.
        turb = band(n, 1, 3, seed) + 0.35 * band(n, 3, 8, seed + 1) + 0.12 * band(n, 8, 20, seed + 2)
        t = math.pi * (a * xx + b * yy) / n + wander * turb
        s = np.abs(np.sin(t))
        core = np.exp(-(s / width) ** 2)
        halo = np.exp(-(s / (width * 6)) ** 2)
        fade = 0.25 + 0.75 * unit(band(n, 1, 3, seed + 3)) ** 1.3     # veins thin out and come back
        return (core + 0.3 * halo) * fade

    v = veins(5, 2, 0.9, 0.05, 64) + 0.7 * veins(-2, 6, 0.8, 0.025, 68) + 0.45 * veins(7, 5, 0.7, 0.015, 72)
    body = band(n, 2, 6, 76)
    return normalise(-blur(v, 0.7) + 0.18 * body + 0.04 * band(n, 80, 240, 77), lo=0.2, hi=99.8)


def carbon(n):
    """Pitlane: carbon fibre. A 2×2 twill of flat tows, each with a sheen along its fibres."""
    cell = 16
    yy, xx = np.mgrid[0:n, 0:n].astype(float)
    i = (xx // cell).astype(int); j = (yy // cell).astype(int)
    horizontal = ((i + j) % 4) < 2   # 2/2 twill: the pattern steps one cell each row
    u = (xx % cell) / cell; v = (yy % cell) / cell
    across = np.where(horizontal, v, u)           # 0 … 1 across a tow
    profile = np.sin(math.pi * across) ** 0.6     # a tow is rounded
    streak_h = band(n, 120, 380, 81, stretch=12, angle=math.pi / 2)   # fibres along x
    streak_v = band(n, 120, 380, 82, stretch=12, angle=0.0)           # fibres along y
    streak = np.where(horizontal, streak_h, streak_v)
    # Light from the top left: tows across it shine, tows along it stay darker (that's what makes carbon read).
    sheen = np.where(horizontal, 0.45, -0.45)
    h = profile * (1 + 0.15 * streak)
    edge = relief(blur(h, 0.6), depth=2.5)
    return normalise(sheen * profile + 0.6 * edge + 0.12 * streak)


def canvas(n):
    """Gallery: raw canvas. A coarse, uneven plain weave with slubs and dark flecks of the raw fibre."""
    h = weave(n, 72, 91, slub=1.4, fuzz=0.6, coarse=True)
    flecks = lines(n, 260, 7, 92, width=0.8, curl=0.2, weight=(0.6, 1.0))
    flecks = flecks / (flecks.max() + 1e-9)
    return normalise(relief(blur(h, 0.8), depth=3.2) - 0.9 * flecks - 0.12 * band(n, 2, 6, 93))


def satin(n):
    """Dark: satin folds. A few long soft folds draped across the page, a sheen on their ridges."""
    yy, xx = np.mgrid[0:n, 0:n].astype(float)
    turb = band(n, 1, 2, 101)
    # Whole numbers of folds across and down, so the tile's edges meet.
    a = 2 * math.pi * (2 * xx + 1 * yy) / n + 1.1 * turb
    b = 2 * math.pi * (-1 * xx + 2 * yy) / n + 0.9 * band(n, 1, 2, 103)
    h = np.sin(a) + 0.35 * np.sin(b)
    h = warp(h, band(n, 1, 2, 104) * n * 0.04, band(n, 1, 2, 105) * n * 0.04)
    lit = relief(blur(h, 2.0), light=(-0.5, -0.9), depth=n / 5.0)
    sheen = np.sign(lit) * np.abs(lit) ** 0.75          # satin's light is sharper on the ridges
    return normalise(sheen + 0.015 * band(n, 200, 450, 106), lo=0.3, hi=99.7)


# ---- rc19 (N-287): the seven night themes ----------------------------------------------------------------------------

def ripples(n):
    """Obsidian: slow glassy ripples. A few broad ripples frozen in volcanic glass, a soft sheen along their crests."""
    flow = band(n, 1, 2.5, 111) + 0.25 * band(n, 2, 4, 112)
    flow = warp(flow, band(n, 1, 2, 113) * n * 0.06, band(n, 1, 2, 114) * n * 0.06)
    h = np.sin(flow * 3.2)
    lit = relief(blur(h, 4.0), light=(-0.7, -0.7), depth=n / 7.0)
    sheen = np.sign(lit) * np.abs(lit) ** 0.85
    return normalise(sheen + 0.1 * band(n, 2, 5, 115) + 0.01 * band(n, 200, 450, 116), lo=0.3, hi=99.7)


def velvet(n):
    """Velvet: deep velvet folds. Broad soft folds with a diffuse sheen on their ridges, over a fine, even pile."""
    yy, xx = np.mgrid[0:n, 0:n].astype(float)
    a = 2 * math.pi * (1 * xx + 2 * yy) / n + 1.2 * band(n, 1, 2, 121)
    b = 2 * math.pi * (3 * xx - 1 * yy) / n + 0.8 * band(n, 1, 2, 122)
    h = np.sin(a) + 0.4 * np.sin(b)
    h = warp(h, band(n, 1, 3, 123) * n * 0.05, band(n, 1, 3, 124) * n * 0.05)
    lit = relief(blur(h, 4.0), light=(-0.4, -0.9), depth=n / 5.0)
    crushed = blur(band(n, 6, 14, 125), 6.0)
    pile = blur(band(n, 260, 500, 126), 0.6)
    return normalise(np.tanh(lit * 1.6) + 0.12 * crushed + 0.05 * pile, lo=0.3, hi=99.7)


def caustics(n):
    """Tide: soft water caustics. A bright net of light where the swell focuses it, drifting over deep, uneven water."""
    def net(lo, hi, seed, width):
        f = band(n, lo, hi, seed)
        f = warp(f, band(n, 1, 4, seed + 1) * n * 0.04, band(n, 1, 4, seed + 2) * n * 0.04)
        return np.exp(-(f / width) ** 2)
    light = net(3, 6, 131, 0.16) + 0.6 * net(5, 10, 135, 0.12)
    light = blur(light, 2.2)
    deep = band(n, 1, 3, 139)
    return normalise(light - 0.35 - 0.25 * deep, lo=0.5, hi=99.5)


def aurora(n):
    """Aurora: ribbons of light with rays rising from them, and star-dust grain."""
    yy, xx = np.mgrid[0:n, 0:n].astype(float)
    rays = 0.55 + 0.45 * unit(band(n, 18, 50, 141, stretch=10, angle=0.0))
    glow = np.zeros((n, n))
    for (m, y0, amp, w, seed) in [(1, 0.22, 0.07, 0.035, 142), (2, 0.58, 0.05, 0.03, 143), (1, 0.83, 0.06, 0.025, 144)]:
        centre = n * (y0 + amp * np.sin(2 * math.pi * m * xx / n + seed) + 0.02 * band(n, 2, 4, seed))
        dy = (yy - centre + n / 2) % n - n / 2           # wraps, so the tile meets itself
        up = np.exp(-(np.minimum(dy, 0) / (w * n * 3.0)) ** 2)   # rays reach up from the ribbon
        down = np.exp(-(np.maximum(dy, 0) / (w * n * 0.6)) ** 2)  # and stop sharply below it
        glow += up * down * (0.6 + 0.4 * unit(band(n, 1, 3, seed + 10)))
    rng = np.random.default_rng(149)
    stars = np.zeros((n, n))
    pts = rng.integers(0, n, (900, 2))
    stars[pts[:, 0], pts[:, 1]] = rng.uniform(0.3, 1.0, 900) ** 2
    stars = blur(stars, 0.7)
    stars = stars / (stars.max() + 1e-9)
    return normalise(0.9 * glow * rays + 0.9 * stars - 0.3 + 0.04 * band(n, 200, 450, 150), lo=0.3, hi=99.8)


def shibori(n):
    """Indigo: shibori. Rings of undyed cotton where the cloth was bound, their edges bled, over a fine weave."""
    cells = 4
    yy, xx = np.mgrid[0:n, 0:n].astype(float)
    wx = xx + band(n, 6, 16, 151) * n * 0.006
    wy = yy + band(n, 6, 16, 152) * n * 0.006
    cell = n / cells
    u = (wx % cell) / cell - 0.5; v = (wy % cell) / cell - 0.5
    d = np.sqrt(u * u + v * v)
    rings = 0.5 + 0.5 * np.cos(2 * math.pi * d * 4.0)
    mask = np.clip((0.46 - d) / 0.08, 0, 1)
    # Diagonal folds between the bound spots (itajime creases).
    crease = np.exp(-((np.abs(u) - np.abs(v)) / 0.03) ** 2) * (1 - mask)
    resist = blur(rings * mask + 0.5 * crease, 3.0)
    cloth = weave(n, 150, 153, slub=0.6, fuzz=0.3)
    return normalise(resist - 0.35 + 0.18 * relief(blur(cloth, 0.6), depth=2.0) - 0.15 * band(n, 2, 6, 154), lo=0.5, hi=99.5)


def cells2(n, cells, seed, jitter=0.9):
    """Worley distances to the nearest and second-nearest of [cells]² jittered points (in cells)."""
    rng = np.random.default_rng(seed)
    pts = (np.stack(np.meshgrid(np.arange(cells), np.arange(cells)), -1).reshape(-1, 2) + 0.5 +
           rng.uniform(-jitter / 2, jitter / 2, (cells * cells, 2))) * (n / cells)
    yy, xx = np.mgrid[0:n, 0:n].astype(float)
    f1 = np.full((n, n), 1e9); f2 = np.full((n, n), 1e9)
    for px, py in pts:
        dx = np.abs(xx - px); dx = np.minimum(dx, n - dx)
        dy = np.abs(yy - py); dy = np.minimum(dy, n - dy)
        d = np.hypot(dx, dy)
        f2 = np.where(d < f1, f1, np.minimum(f2, d))
        f1 = np.minimum(f1, d)
    return f1 / (n / cells), f2 / (n / cells)


def leather(n):
    """Cognac: pebbled leather grain. Rounded pebbles of uneven size, fine creases between them, a soft mottle."""
    f1, f2 = cells2(n, 44, 161)
    edge = f2 - f1
    pebble = np.tanh(edge / 0.25)
    h = blur(pebble, 1.2) + 0.15 * band(n, 30, 80, 162)
    crease = np.exp(-(edge / 0.06) ** 2)
    return normalise(relief(h, depth=7.0) - 0.35 * blur(crease, 0.8) + 0.12 * band(n, 2, 6, 163), lo=0.4, hi=99.6)


def strata(n):
    """Slate: cleft slate layers. Bands split at different depths, each its own grey, a lit lip where one steps down."""
    yy, xx = np.mgrid[0:n, 0:n].astype(float)
    layers = 8
    t = (yy + band(n, 1, 3, 171) * n * 0.016 + band(n, 3, 8, 172, stretch=4, angle=0.0) * n * 0.006) * layers / n
    index = np.floor(t).astype(int) % layers          # whole layers across the tile, so it repeats
    tone = np.random.default_rng(176).uniform(-1, 1, layers)[index]
    step = t % 1.0
    lip = np.exp(-(step / 0.035) ** 2) - 0.8 * np.exp(-((1 - step) / 0.05) ** 2)   # the edge above lit, the one below shaded
    rough = band(n, 30, 90, 173, stretch=6, angle=0.0)
    grain = band(n, 140, 360, 174, stretch=3, angle=0.0)
    return normalise(0.45 * tone + 0.8 * blur(lip, 1.0) + 0.25 * rough + 0.12 * grain - 0.1 * band(n, 2, 6, 175), lo=0.4, hi=99.6)

# key → (maker, tile size in pixels). design/Textures.kt says how big each tile is drawn (dp) and how strong.
# rc22: only Linen's is in the app (WRITTEN); the rest are the earlier themes' own, for the record.
# The rc5 list (N-345): rc22's Linen again for the night themes, its own tile (written at rc22's quality).
WRITTEN = ["linen", "linen_night"]
QUALITY = {"linen_night": 82}
TEXTURES = {
    "linen_night": (linen_night, 1024),
    "light": (paper, 1024),
    "crema": (foam, 1024),
    "linen": (linen, 1024),
    "matcha": (washi, 1024),
    "zest": (peel, 1024),
    "murano": (marble, 1024),
    "pitlane": (carbon, 1024),
    "gallery": (canvas, 1024),
    "dark": (satin, 1024),
    # rc19 (N-287)
    "obsidian": (ripples, 1024),
    "velvet": (velvet, 1024),
    "tide": (caustics, 1024),
    "aurora": (aurora, 1024),
    "indigo": (shibori, 1024),
    "cognac": (leather, 1024),
    "slate": (strata, 1024),
}


def to_grey(v):
    return np.clip(np.round(128 + np.where(v >= 0, 127, 128) * v), 0, 255).astype(np.uint8)


# ---------------------------------------------------------------------------------------------------------------------
# Previews: each texture over its page colour at the strengths design/Textures.kt sets, the size a phone draws it.
# ---------------------------------------------------------------------------------------------------------------------

def kotlin_strengths():
    path = os.path.join(DESIGN, "Textures.kt")
    if not os.path.exists(path):
        return {}
    text = open(path).read()
    out = {}
    for key, res, tile, light, shade in re.findall(r'"(\w+)" to ThemeTexture\(R\.raw\.texture_(\w+), tileDp = (\d+)f?, light = ([\d.]+)f, shade = ([\d.]+)f', text):
        out[key] = (float(tile), float(light), float(shade), res)
    return out


def page_colours(keys):
    looks = open(os.path.join(DESIGN, "Looks.kt")).read()
    tokens = open(os.path.join(DESIGN, "Tokens.kt")).read()

    def pick(block, role):
        return re.search(role + r" = Color\(0xFF([0-9A-Fa-f]{6})\)", block).group(1)

    out = {"light": (pick(tokens[tokens.index("val LightPalette"):], "background"), pick(tokens[tokens.index("val LightPalette"):], "surface")),
           "dark": (pick(tokens[tokens.index("val DarkPalette"):], "background"), pick(tokens[tokens.index("val DarkPalette"):], "surface"))}
    for key in keys:
        if key in out:
            continue
        block = looks[looks.index('key = "%s"' % key):]
        out[key] = (pick(block, "background"), pick(block, "surface"))
    return out


def preview(key, grey, folder, strengths, colours, density=2.75):
    tile_dp, light, shade = strengths.get(key, (360.0, 0.1, 0.1, "linen"))[:3]
    bg, card = (np.array([int(c[i:i + 2], 16) for i in (0, 2, 4)], float) for c in colours[key])
    w, h = int(411 * density), int(560 * density)
    scale = tile_dp * density / grey.shape[0]
    yy, xx = np.mgrid[0:h, 0:w].astype(float)
    g = sample(grey.astype(float), xx / scale, yy / scale) - 128
    v = g / np.where(g >= 0, 127, 128)                   # as Textures.overlay reads it
    white = np.clip(v, 0, 1) * light
    black = np.clip(-v, 0, 1) * shade
    img = bg[None, None, :] * (1 - white - black)[..., None] + 255 * white[..., None]
    # A card, as the pages have, to see the texture beside a solid surface.
    y0, y1, x0, x1 = int(330 * density), int(470 * density), int(16 * density), int(395 * density)
    img[y0:y1, x0:x1] = card
    Image.fromarray(np.clip(img, 0, 255).astype(np.uint8)).save(os.path.join(folder, "texture-%s.png" % key))


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--preview", help="folder for phone-sized pictures of each texture over its page colour")
    parser.add_argument("--only", help="comma-separated theme keys")
    # 2.1.0 part 2: 75 (was 82) keeps the finer tile under Rc18Test's 400 KB; at half strength its error shows less.
    parser.add_argument("--quality", type=int, default=75)
    args = parser.parse_args()
    keys = args.only.split(",") if args.only else WRITTEN
    os.makedirs(OUT, exist_ok=True)
    strengths = kotlin_strengths() if args.preview else {}
    colours = page_colours(strengths) if args.preview else {}
    for key in keys:
        maker, n = TEXTURES[key]
        grey = to_grey(maker(n))
        path = os.path.join(OUT, "texture_%s.webp" % key)
        Image.fromarray(grey, "L").convert("RGB").save(path, "WEBP", quality=QUALITY.get(key, args.quality), method=6)
        print("%-8s %4d px  %6.1f KB" % (key, n, os.path.getsize(path) / 1024))
    if args.preview:
        # rc22: Linen's tile over every theme's page, at that theme's strengths (the rc5 list: the night themes' own tile).
        os.makedirs(args.preview, exist_ok=True)
        tiles = {}
        for key, (_, _, _, res) in strengths.items():
            if res not in tiles:
                tiles[res] = np.asarray(Image.open(os.path.join(OUT, "texture_%s.webp" % res)).convert("L"))
            preview(key, tiles[res], args.preview, strengths, colours)


if __name__ == "__main__":
    main()
