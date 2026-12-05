"""
beta66 (owner: the opening's logo "doesn't look fully clear and sharp"): rebuilds the four pieces as clean geometry.

The traced outlines (gen.py) follow the scanned artwork's pixels, so their corners are lumpy and their edges bend a
little; at the opening's size that reads as soft. Each piece is really a convex four-sided shape with rounded corners,
so this fits that: a straight line to each side (least squares over its middle, away from the corners), the corners
where those lines meet, and the circle radius at each corner that best matches the artwork there. The result has
truly straight edges and truly round corners, and stays within a fraction of a pixel of the artwork at 1024 px.

  python3 geometry.py outline.json .   # -> mark.json (paths, centroids), brand.png, preview-tile.png

outline.json comes from trace.py. emit.py then writes the app's files from mark.json, as before.
"""
import json, math, sys
from PIL import Image, ImageDraw

outlines = json.load(open(sys.argv[1]))
out = sys.argv[2]
SIDES = 4


def resample(poly, step=0.05):
    """Points every [step] units along the closed outline."""
    pts = []
    for i in range(len(poly)):
        (x0, y0), (x1, y1) = poly[i], poly[(i + 1) % len(poly)]
        n = max(1, int(math.hypot(x1 - x0, y1 - y0) / step))
        pts += [(x0 + (x1 - x0) * k / n, y0 + (y1 - y0) * k / n) for k in range(n)]
    return pts


def heading(a, b): return math.atan2(b[1] - a[1], b[0] - a[0])


def sides(pts):
    """The [SIDES] longest straight runs of the outline: (start, end) index ranges with a steady heading."""
    n = len(pts)
    w = 12  # ~0.6 units either side
    turn = []
    for i in range(n):
        h1 = heading(pts[(i - w) % n], pts[i]); h2 = heading(pts[i], pts[(i + w) % n])
        turn.append(abs((h2 - h1 + math.pi) % (2 * math.pi) - math.pi))
    straight = [t < 0.02 for t in turn]
    # Start somewhere bent so runs don't wrap.
    s0 = next(i for i in range(n) if not straight[i])
    runs, i = [], 0
    while i < n:
        j = (s0 + i) % n
        if straight[j]:
            k = i
            while k < n and straight[(s0 + k) % n]: k += 1
            runs.append(((s0 + i) % n, k - i)); i = k
        else: i += 1
    runs.sort(key=lambda r: -r[1])
    return sorted(runs[:SIDES], key=lambda r: (r[0] - s0) % n)


def fit_line(points):
    """Total least squares: a point on the line and its unit direction."""
    mx = sum(p[0] for p in points) / len(points); my = sum(p[1] for p in points) / len(points)
    sxx = sum((p[0] - mx) ** 2 for p in points); syy = sum((p[1] - my) ** 2 for p in points)
    sxy = sum((p[0] - mx) * (p[1] - my) for p in points)
    a = 0.5 * math.atan2(2 * sxy, sxx - syy)
    return (mx, my), (math.cos(a), math.sin(a))


def meet(l1, l2):
    (p, d), (q, e) = l1, l2
    den = d[0] * e[1] - d[1] * e[0]
    t = ((q[0] - p[0]) * e[1] - (q[1] - p[1]) * e[0]) / den
    return (p[0] + d[0] * t, p[1] + d[1] * t)


def unit(v):
    n = math.hypot(*v); return (v[0] / n, v[1] / n)


def corner_radius(v, prev, nxt, arc):
    """The radius whose circle, tangent to both sides at corner [v], best follows the artwork's [arc] points."""
    a = unit((prev[0] - v[0], prev[1] - v[1])); b = unit((nxt[0] - v[0], nxt[1] - v[1]))
    half = math.acos(max(-1, min(1, a[0] * b[0] + a[1] * b[1]))) / 2
    bis = unit((a[0] + b[0], a[1] + b[1]))
    def err(r):
        c = (v[0] + bis[0] * r / math.sin(half), v[1] + bis[1] * r / math.sin(half))
        return sum((math.hypot(p[0] - c[0], p[1] - c[1]) - r) ** 2 for p in arc)
    lo, hi = 0.2, 40.0
    for _ in range(80):  # golden-section search
        m1 = lo + (hi - lo) * 0.382; m2 = lo + (hi - lo) * 0.618
        if err(m1) < err(m2): hi = m2
        else: lo = m1
    return (lo + hi) / 2, a, b, half


def f(v): return f"{v:.2f}".rstrip('0').rstrip('.')


paths, shapes = [], []
for outline in outlines:
    pts = resample(outline)
    n = len(pts)
    runs = sides(pts)
    lines = []
    for start, length in runs:
        trim = int(length * 0.15)
        lines.append(fit_line([pts[(start + k) % n] for k in range(trim, length - trim)]))
    corners = []
    for i in range(SIDES):
        v = meet(lines[i - 1], lines[i])
        # The artwork between the end of the previous side and the start of this one is the rounded corner.
        end_prev = (runs[i - 1][0] + runs[i - 1][1]) % n; start = runs[i][0]
        arc = [pts[(end_prev + k) % n] for k in range((start - end_prev) % n)]
        prev_v = meet(lines[i - 2], lines[i - 1]); next_v = meet(lines[i], lines[(i + 1) % SIDES])
        r, a, b, half = corner_radius(v, prev_v, next_v, arc)
        corners.append((v, r, a, b, half))
    # Each side must hold both of its corners' curves, or the outline would fold over itself.
    for i in range(SIDES):
        (v1, r1, _, _, h1), (v2, r2, _, _, h2) = corners[i], corners[(i + 1) % SIDES]
        side = math.hypot(v2[0] - v1[0], v2[1] - v1[1])
        assert r1 / math.tan(h1) + r2 / math.tan(h2) < side, f"piece {len(paths)}: corners {i} and {i + 1} overlap"
    # The path: for each corner, the tangent point on the incoming side, a circular arc (one cubic), the tangent
    # point on the outgoing side; straight lines between corners.
    d, ring = "", []
    for i, (v, r, a, b, half) in enumerate(corners):
        t = r / math.tan(half)
        p1 = (v[0] + a[0] * t, v[1] + a[1] * t); p2 = (v[0] + b[0] * t, v[1] + b[1] * t)
        sweep = math.pi - 2 * half  # the arc's angle
        k = 4 / 3 * math.tan(sweep / 4) * r
        c1 = (p1[0] - a[0] * k, p1[1] - a[1] * k); c2 = (p2[0] - b[0] * k, p2[1] - b[1] * k)
        d += (f"M{f(p1[0])},{f(p1[1])}" if i == 0 else f"L{f(p1[0])},{f(p1[1])}")
        d += f"C{f(c1[0])},{f(c1[1])} {f(c2[0])},{f(c2[1])} {f(p2[0])},{f(p2[1])}"
        for s in range(9):  # sampled for the area centroid and the PNG
            u = s / 8
            x = (1-u)**3*p1[0] + 3*(1-u)**2*u*c1[0] + 3*(1-u)*u*u*c2[0] + u**3*p2[0]
            y = (1-u)**3*p1[1] + 3*(1-u)**2*u*c1[1] + 3*(1-u)*u*u*c2[1] + u**3*p2[1]
            ring.append((x, y))
    paths.append(d + "Z")
    shapes.append(ring)
    print("piece", len(paths) - 1, "corners", [(f(v[0]), f(v[1]), f(r)) for v, r, *_ in corners])

# How far the clean outline strays from the artwork (worst point), in units of the 100-unit box.
def dist_to_ring(p, ring):
    best = 1e9
    for i in range(len(ring)):
        (x0, y0), (x1, y1) = ring[i], ring[(i + 1) % len(ring)]
        dx, dy = x1 - x0, y1 - y0; L = dx * dx + dy * dy or 1
        t = max(0, min(1, ((p[0] - x0) * dx + (p[1] - y0) * dy) / L))
        best = min(best, math.hypot(p[0] - x0 - dx * t, p[1] - y0 - dy * t))
    return best
print("largest gap to the artwork (units):", [round(max(dist_to_ring(p, s) for p in resample(o, 0.5)), 2) for o, s in zip(outlines, shapes)])

cents = []
for poly in shapes:
    a = cx = cy = 0
    for i in range(len(poly)):
        x0, y0 = poly[i]; x1, y1 = poly[(i + 1) % len(poly)]
        c = x0 * y1 - x1 * y0; a += c; cx += (x0 + x1) * c; cy += (y0 + y1) * c
    a /= 2; cents.append((cx / (6 * a), cy / (6 * a)))
json.dump({"paths": paths, "centroids": cents}, open(out + "/mark.json", "w"), indent=1)


def tile(size, glyph, radius, bg, fg):
    ss = 4; S = size * ss
    im = Image.new("RGBA", (S, S), (0, 0, 0, 0)); d = ImageDraw.Draw(im)
    d.rounded_rectangle([0, 0, S - 1, S - 1], radius=radius * S, fill=bg)
    g = glyph * S; o = (S - g) / 2
    for ring in shapes: d.polygon([(o + x * g / 100, o + y * g / 100) for x, y in ring], fill=fg)
    return im.resize((size, size), Image.LANCZOS)


tile(256, .58, .23, (23, 26, 30, 255), (255, 255, 255, 255)).save(out + "/brand.png", optimize=True)
tile(512, .58, .23, (23, 26, 30, 255), (255, 255, 255, 255)).save(out + "/preview-tile.png")
