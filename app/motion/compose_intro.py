"""Composite the kinetic lettering, spectral trajectories and rendered optics.

Render the plates with render_optics.py, denoise them with polish_plates.py, then
run this script with --plates and --out. Rendered frames are 960 by 640 at 48 fps.
"""

import argparse
import math
from pathlib import Path
import numpy as np
from PIL import Image, ImageDraw, ImageFont, ImageFilter
from scipy.ndimage import distance_transform_edt, gaussian_filter, maximum_filter

W, H, FPS, COUNT = 960, 640, 48, 144
RES = Path(__file__).resolve().parents[1] / "src/main/res"
PALETTE = np.float32(
    [
        [80, 229, 247],
        [118, 220, 255],
        [102, 154, 255],
        [168, 145, 255],
        [227, 145, 250],
        [255, 150, 192],
        [255, 192, 124],
        [221, 249, 213],
        [80, 229, 247],
    ]
)


def ease(a, b, v):
    q = np.clip((v - a) / (b - a), 0, 1)
    return q * q * (3 - 2 * q)


def colors(v):
    z = np.mod(v, 1.0) * (len(PALETTE) - 1)
    k = z.astype(np.int32)
    frac = (z - k)[..., None]
    return PALETTE[k] + (PALETTE[np.minimum(k + 1, len(PALETTE) - 1)] - PALETTE[k]) * frac


def glyph(char, font):
    l, t, r, b = font.getbbox(char, anchor="ls")
    pad = 16
    im = Image.new("L", (r - l + 2 * pad, b - t + 2 * pad))
    ImageDraw.Draw(im).text((pad - l, pad - t), char, font=font, anchor="ls", fill=255)
    im = im.resize((int(round(im.width / 2)), int(round(im.height / 2))), Image.Resampling.LANCZOS)
    mask = np.asarray(im, dtype=np.float32) / 255
    dist = distance_transform_edt(mask > 0.49).astype(np.float32)
    yy, xx = np.mgrid[: mask.shape[0], : mask.shape[1]].astype(np.float32)
    normals = np.gradient(gaussian_filter(dist, 0.8))
    return dict(
        mask=mask,
        dist=dist,
        x=xx,
        y=yy,
        ny=normals[0],
        nx=normals[1],
        left=(l - pad) / 2,
        top=(t - pad) / 2,
        advance=font.getlength(char) / 2,
    )


def over(dst, source, opacity, x, y):
    x, y = int(round(x)), int(round(y))
    h, w = opacity.shape
    l = max(0, -x)
    t = max(0, -y)
    r = min(w, W - x)
    b = min(h, H - y)
    if l >= r or t >= b:
        return
    alpha = np.clip(opacity[t:b, l:r], 0, 1)[..., None]
    crop = dst[y + t : y + b, x + l : x + r]
    fg = source[t:b, l:r] if isinstance(source, np.ndarray) and source.ndim == 3 else source
    crop += alpha * (fg - crop)


def line_weights(text):
    ft = ImageFont.truetype(str(RES / "font/geist_regular.ttf"), 88)
    return glyph(text, ft)


wordfont = ImageFont.truetype(str(RES / "font/prism_vector.ttf"), 372)
letters = [glyph(c, wordfont) for c in "PRISM"]
tracking = 7.0
pen = 0
for g in letters:
    g["pos"] = pen + g["left"]
    pen += g["advance"] + tracking
lo = min(x["pos"] + np.where(x["mask"] > 0.4)[1].min() for x in letters)
hi = max(x["pos"] + np.where(x["mask"] > 0.4)[1].max() for x in letters)
for g in letters:
    g["pos"] += (W - hi - lo) / 2
lines = [line_weights(s) for s in ("Processing, Retrieval, Integration,", "Storage & Management")]


def title_baseline(t):
    return 367 - 71 * float(ease(0.44, 0.84, t))


def name_coverage(g, j, t):
    # A diagonal leading edge exposes each individually timed rigid glyph.
    p = ease(0.045 + j * 0.046, 0.37 + j * 0.046, t)
    pos = g["x"] - 0.26 * g["y"]
    border = (pos.min() - 8) + (pos.max() - pos.min() + 16) * p
    lead = ease(-2.0, 7.0, border - pos)
    erase_time = 1.55 + 0.35 * (g["pos"] + g["x"]) / W + 0.042 * g["y"] / 150
    stay = 1 - ease(erase_time, erase_time + 0.16, t)
    return p, lead, stay, border - pos


def draw_title(dst, t):
    for j, g in enumerate(letters):
        p, lead, stay, edge = name_coverage(g, j, t)
        if p <= 0 or np.max(stay) <= 0:
            continue
        dx = -(1 - p) * (25 + 4 * (j % 2))
        dy = (1 - p) * (16 + 3 * j)
        x0 = g["pos"] + dx
        y0 = title_baseline(t) + g["top"] + dy
        a = g["mask"] * lead * stay
        x = g["x"]
        y = g["y"]
        yn = y / max(1, a.shape[0] - 1)
        phase = (
            0.002
            + 0.88 * (x + g["pos"]) / W
            + 0.13 * yn
            - 0.085 * t
            + 0.047 * np.sin(4.5 * yn + 1.8 * t)
        )
        color = colors(phase)
        frost = 0.13 + 0.45 * np.exp(-(((yn - 0.205 - 0.05 * np.sin(phase * 7 + t)) / 0.13) ** 2))
        color = color * (1 - frost[..., None]) + np.array([242, 248, 255]) * frost[..., None]
        chrome = (
            0.94
            + 0.13 * np.exp(-(((yn - 0.25) / 0.27) ** 2))
            - 0.23 * ease(0.41, 0.62, yn)
            + 0.20 * ease(0.62, 0.93, yn)
        )
        color *= chrome[..., None]
        bevel = np.clip(1 - g["dist"] / 5.2, 0, 1)
        light = -g["ny"] * 0.77 - g["nx"] * 0.38
        color += bevel[..., None] * (25 + 58 * light[..., None])
        # A narrow front travels through the fill, with a separate undercut.
        streak = 1.4 * (x + g["pos"]) / W + 0.28 * yn - (0.03 + 0.84 * t)
        color += np.exp(-((streak / 0.065) ** 2))[..., None] * 31
        color += np.exp(-(((edge - 2.0) / 4.2) ** 2))[..., None] * 68 * (1 - p)
        # Individual hard sidewalls give the title a restrained extruded edge.
        for depth in (6, 3):
            over(
                dst,
                np.float32([37, 55, 84]) * (1.18 if depth == 3 else 0.68),
                a * 0.96,
                x0 + depth * 0.46,
                y0 + depth,
            )
        over(dst, np.clip(color, 0, 255), a, x0, y0)


def draw_slogan(dst, t):
    for j, g in enumerate(lines):
        show = ease(0.53 + j * 0.085, 0.75 + j * 0.085, t)
        if show <= 0:
            continue
        w = g["mask"].shape[1]
        x = (W - w) / 2
        baseline = 381 + 54 * j + 9 * (1 - show)
        y = baseline + g["top"]
        fade = 1 - ease(1.73 + 0.13 * (x + g["x"]) / W, 1.97 + 0.11 * (x + g["x"]) / W, t)
        alpha = g["mask"] * show * fade
        if np.max(alpha) <= 0:
            continue
        tints = colors(0.12 + 0.78 * (x + g["x"]) / W + 0.09 * j - 0.036 * t)
        ir = 0.35 + 0.34 * np.exp(-(((g["x"] / W + 0.32 - 0.47 * t) / 0.15) ** 2))
        front = np.array([229, 238, 248]) * (1 - ir[..., None]) + tints * ir[..., None]
        over(dst, front, alpha, x, y)


# Actual glyph-edge samples feed the disassembly. Every moving splinter starts
# on a letter and follows one of three trajectories into the corresponding mesh.
rng = np.random.default_rng(26)
samples = []
for idx, g in enumerate(letters + lines):
    ys, xs = np.where((g["mask"] > 0.70) & (g["dist"] < 3.4))
    n = 62 if idx < 5 else 63
    taken = rng.choice(len(xs), n, replace=False)
    for k in taken:
        xx, yy = xs[k], ys[k]
        if idx < 5:
            x = g["pos"] + xx
            y = 296 + g["top"] + yy
            start = 1.55 + 0.35 * x / W + 0.042 * yy / 150
        else:
            x = (W - g["mask"].shape[1]) / 2 + xx
            y = 381 + 54 * (idx - 5) + g["top"] + yy
            start = 1.745 + 0.13 * x / W
        branch = int((x / W * 3 + rng.uniform(-0.23, 0.23)) % 3)
        anchors = [(455, 137), (310, 408), (627, 399)]
        tx, ty = anchors[branch]
        tx += rng.normal(0, 15)
        ty += rng.normal(0, 15)
        c1 = (x + rng.uniform(-24, 48), y + (-45, 40, 40)[branch] + rng.normal(0, 16))
        c2 = (
            tx + (-88, -74, 94)[branch] + rng.normal(0, 13),
            ty + (20, -75, -49)[branch] + rng.normal(0, 16),
        )
        samples.append(
            (
                (x, y),
                c1,
                c2,
                (tx, ty),
                start + rng.uniform(0.005, 0.10),
                rng.uniform(0.34, 0.57),
                colors(np.array(0.86 * x / W + 0.07)),
                rng.uniform(0.45, 0.93),
            )
        )
S = np.array([[*q[0], *q[1], *q[2], *q[3], q[4], q[5], q[7]] for q in samples], dtype=np.float32)
TC = np.float32([q[6] for q in samples])


def bezier(p, a, b, c, d):
    p = np.asarray(p)[..., None]
    u = 1 - p
    return u**3 * a + 3 * u * u * p * b + 3 * u * p * p * c + p**3 * d


def render_traces(t):
    # Draw at double resolution, then optically bloom the light below the lettering.
    mag = 2
    im = Image.new("RGB", (W * mag, H * mag))
    paint = ImageDraw.Draw(im)

    def path(points, col, size):
        p = [(round(x * mag), round(y * mag)) for x, y in points]
        paint.line(p, fill=tuple(int(v) for v in np.clip(col, 0, 255)), width=round(size * mag))

    if 0.012 < t < 0.71:
        head = float(ease(0.012, 0.47, t))
        stop = float(ease(0.15, 0.68, t))
        for i, (end, col) in enumerate(
            [(249, [87, 226, 250]), (269, [171, 150, 250]), (288, [252, 168, 202])]
        ):
            a = np.float32([70, 341])
            b = np.float32([190, 338])
            c = np.float32([378, 270 + 13 * i])
            d = np.float32([895, end])
            params = np.linspace(stop, head, 52)
            points = bezier(params, a, b, c, d)
            for k in range(0, len(points) - 1, 3):
                power = (0.09 + 0.78 * (k / (len(points) - 1)) ** 2) * math.sin(
                    math.pi * min(1, max(0, (t - 0.012) / 0.7))
                ) ** 0.48
                path(points[k : k + 4], np.array(col) * power, 1.15 if i == 1 else 0.7)
    if 1.50 < t < 2.65:
        f = (t - S[:, 8]) / S[:, 9]
        ids = np.nonzero((f > 0) & (f < 1))[0]
        r = f[ids]
        if len(ids):
            e = r * r * (3 - 2 * r)
            previous = np.maximum(0, r - 0.056)
            e0 = previous * previous * (3 - 2 * previous)
            args = [S[ids, c : c + 2] for c in (0, 2, 4, 6)]
            start = bezier(e0, *args)
            end = bezier(e, *args)
            power = np.sin(np.pi * r) ** 0.68 * S[ids, 10]
            for k, i in enumerate(ids):
                path([start[k], end[k]], TC[i] * power[k], 0.8 if i % 4 else 1.25)
    im = im.resize((W, H), Image.Resampling.LANCZOS)
    bloom = im.filter(ImageFilter.GaussianBlur(4))
    haze = im.filter(ImageFilter.GaussianBlur(14))
    return (
        np.asarray(im, dtype=np.float32) * 0.91
        + np.asarray(bloom, dtype=np.float32) * 0.82
        + np.asarray(haze, dtype=np.float32) * 0.45
    )


def production_mark(locked_plate):
    # Use the launcher artwork for the final polished hold. It is registered
    # against the seated 3D geometry, with no transform applied during the hold.
    ref = Image.open(RES / "drawable-nodpi/prism_glass.webp").convert("RGBA")
    ref = Image.alpha_composite(Image.new("RGBA", ref.size, (0, 0, 0, 255)), ref).convert("RGB")
    pix = np.asarray(ref)
    yr, xr = np.where(pix.max(2) > 26)
    ref = ref.crop((xr.min(), yr.min(), xr.max() + 1, yr.max() + 1))
    yy, xx = np.where(locked_plate.max(2) > 23)
    l, r = xx.min(), xx.max() + 1
    t, b = yy.min(), yy.max() + 1
    stage = Image.new("RGB", (W, H))
    stage.paste(ref.resize((r - l, b - t), Image.Resampling.LANCZOS), (l, t))
    return np.asarray(stage, dtype=np.float32)


def compose(args):
    locked = np.array(
        Image.open(args.plates / "glass-143.png")
        .convert("RGB")
        .resize((W, H), Image.Resampling.LANCZOS)
    )
    mark = production_mark(locked)
    xx = np.arange(W, dtype=np.float32)[None, :]
    ids = range(COUNT) if args.frames is None else [int(v) for v in args.frames.split(",")]
    args.out.mkdir(parents=True, exist_ok=True)
    for frame in ids:
        t = frame / FPS
        light = render_traces(t)
        dst = light * 0.62
        draw_title(dst, t)
        draw_slogan(dst, t)
        if frame >= 75:
            plate = np.asarray(
                Image.open(args.plates / f"glass-{frame:03}.png")
                .convert("RGB")
                .resize((W, H), Image.Resampling.LANCZOS),
                dtype=np.float32,
            )
            settle = ease(2.57 + (xx / W - 0.5) * 0.18, 2.85 + (xx / W - 0.5) * 0.18, t)
            plate = plate * (1 - settle[..., None]) + mark * settle[..., None]
            show = ease(1.64, 2.02, t)
            # A dark facet also occludes the flying type particles passing behind it.
            matte = ease(2, 18, maximum_filter(plate.max(2), size=3)) * show
            dst = dst * (1 - matte[..., None]) + plate * show
        dst += light * 0.38
        Image.fromarray(np.uint8(np.clip(dst + 0.5, 0, 255))).save(
            args.out / f"frame-{frame:03}.png", compress_level=2
        )


if __name__ == "__main__":
    p = argparse.ArgumentParser()
    p.add_argument("--plates", type=Path, required=True)
    p.add_argument("--out", type=Path, required=True)
    p.add_argument("--frames")
    compose(p.parse_args())
