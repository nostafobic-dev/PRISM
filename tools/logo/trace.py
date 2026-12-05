import json, sys
EPS = float(sys.argv[2]) if len(sys.argv) > 2 else 0.6
from collections import deque
from PIL import Image
src = sys.argv[1]
im = Image.open(src).convert('L')
W, H = im.size
px = im.load()
white = [[px[x, y] > 128 for x in range(W)] for y in range(H)]
# Tile colour: median of dark pixels near the centre band.
rgb = Image.open(src).convert('RGB')
samples = sorted(rgb.getpixel((x, 200)) for x in range(200, 900, 7))
print('tile colour sample', samples[len(samples)//2])
seen = [[False]*W for _ in range(H)]
def flood(sx, sy):
    q = deque([(sx, sy)]); seen[sy][sx] = True; pts = []
    while q:
        x, y = q.popleft(); pts.append((x, y))
        for nx, ny in ((x+1,y),(x-1,y),(x,y+1),(x,y-1)):
            if 0 <= nx < W and 0 <= ny < H and not seen[ny][nx] and white[ny][nx]:
                seen[ny][nx] = True; q.append((nx, ny))
    return pts
# Everything white connected to the image border is the margin outside the tile.
for x in range(W):
    for y in (0, H-1):
        if white[y][x] and not seen[y][x]: flood(x, y)
for y in range(H):
    for x in (0, W-1):
        if white[y][x] and not seen[y][x]: flood(x, y)
pieces = []
for y in range(H):
    for x in range(W):
        if white[y][x] and not seen[y][x]:
            pts = flood(x, y)
            if len(pts) > 2000: pieces.append(pts)
print('pieces', len(pieces), [len(p) for p in pieces])
def hull(points):
    points = sorted(set(points))
    def cross(o, a, b): return (a[0]-o[0])*(b[1]-o[1]) - (a[1]-o[1])*(b[0]-o[0])
    lower, upper = [], []
    for p in points:
        while len(lower) >= 2 and cross(lower[-2], lower[-1], p) <= 0: lower.pop()
        lower.append(p)
    for p in reversed(points):
        while len(upper) >= 2 and cross(upper[-2], upper[-1], p) <= 0: upper.pop()
        upper.append(p)
    return lower[:-1] + upper[:-1]
def rdp(pts, eps):
    if len(pts) < 3: return pts
    (x1, y1), (x2, y2) = pts[0], pts[-1]
    dx, dy = x2-x1, y2-y1; n = (dx*dx+dy*dy) ** 0.5 or 1
    best, idx = 0, 0
    for i in range(1, len(pts)-1):
        d = abs(dy*pts[i][0] - dx*pts[i][1] + x2*y1 - y2*x1) / n
        if d > best: best, idx = d, i
    if best > eps: return rdp(pts[:idx+1], eps)[:-1] + rdp(pts[idx:], eps)
    return [pts[0], pts[-1]]
shapes = []
dense = []
for p in pieces:
    # Pixel corners, so the outline sits on the edge of the white area rather than on pixel centres.
    edge = []
    s = set(p)
    for (x, y) in p:
        if (x+1, y) not in s or (x-1, y) not in s or (x, y+1) not in s or (x, y-1) not in s:
            edge += [(x, y), (x+1, y), (x, y+1), (x+1, y+1)]
    h = hull(edge)
    dense.append(h)
    # Split the closed outline at the point farthest from the first, then simplify both halves.
    far = max(range(len(h)), key=lambda i: (h[i][0]-h[0][0])**2 + (h[i][1]-h[0][1])**2)
    a = rdp(h[:far+1], EPS); b = rdp(h[far:] + [h[0]], EPS)
    simple = a[:-1] + b[:-1]
    shapes.append(simple)
xs = [x for s in shapes for x, _ in s]; ys = [y for s in shapes for _, y in s]
minx, maxx, miny, maxy = min(xs), max(xs), min(ys), max(ys)
side = max(maxx-minx, maxy-miny)
ox = minx - (side - (maxx-minx)) / 2; oy = miny - (side - (maxy-miny)) / 2
norm = [[(round((x-ox)/side*100, 2), round((y-oy)/side*100, 2)) for x, y in s] for s in shapes]
print('glyph box px', minx, miny, maxx, maxy, 'tile', W, H, 'points', [len(s) for s in norm])
json.dump(norm, open('glyph.json', 'w'))
# The full pixel outline of each piece in the same box, for geometry.py's fit (beta66).
json.dump([[(round((x-ox)/side*100, 3), round((y-oy)/side*100, 3)) for x, y in h] for h in dense], open('outline.json', 'w'))
