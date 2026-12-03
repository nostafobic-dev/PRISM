import json, sys, math
from PIL import Image, ImageDraw
shapes = json.load(open(sys.argv[1]))
out = sys.argv[2]
def mid(a, b): return ((a[0]+b[0])/2, (a[1]+b[1])/2)
def f(v): 
    s = f"{v:.1f}"
    return s[:-2] if s.endswith('.0') else s
paths, curves = [], []
for poly in shapes:
    n = len(poly)
    start = mid(poly[-1], poly[0])
    d = f"M{f(start[0])},{f(start[1])}"
    segs = []
    for i in range(n):
        v = poly[i]; m = mid(poly[i], poly[(i+1) % n])
        d += f"Q{f(v[0])},{f(v[1])} {f(m[0])},{f(m[1])}"
        segs.append((v, m))
    paths.append(d + "Z")
    curves.append((start, segs))
# Centroid of each piece (polygon area centroid) for the opening animation.
cents = []
for poly in shapes:
    a = cx = cy = 0
    for i in range(len(poly)):
        x0, y0 = poly[i]; x1, y1 = poly[(i+1) % len(poly)]
        c = x0*y1 - x1*y0; a += c; cx += (x0+x1)*c; cy += (y0+y1)*c
    a /= 2; cents.append((cx/(6*a), cy/(6*a)))
json.dump({"paths": paths, "centroids": cents}, open(out + "/mark.json", "w"), indent=1)
def sample(scale, ox, oy):
    polys = []
    for start, segs in curves:
        pts = []; p0 = start
        for c, p1 in segs:
            for k in range(1, 9):
                t = k/8
                x = (1-t)**2*p0[0] + 2*(1-t)*t*c[0] + t*t*p1[0]
                y = (1-t)**2*p0[1] + 2*(1-t)*t*c[1] + t*t*p1[1]
                pts.append((ox + x*scale, oy + y*scale))
            p0 = p1
        polys.append(pts)
    return polys
def tile(size, glyph, radius, bg, fg, border=None):
    ss = 4; S = size*ss
    im = Image.new("RGBA", (S, S), (0, 0, 0, 0)); d = ImageDraw.Draw(im)
    d.rounded_rectangle([0, 0, S-1, S-1], radius=radius*S, fill=bg, outline=border, width=ss*2 if border else 0)
    g = glyph*S; o = (S-g)/2
    for p in sample(g/100, o, o): d.polygon(p, fill=fg)
    return im.resize((size, size), Image.LANCZOS)
tile(256, .58, .23, (23, 26, 30, 255), (255, 255, 255, 255)).save(out + "/brand.png", optimize=True)
tile(512, .58, .23, (23, 26, 30, 255), (255, 255, 255, 255)).save(out + "/preview-tile.png")
print([len(p) for p in paths], cents)
