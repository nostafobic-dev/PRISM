"""Render the three solid optical blades. Run with Blender 4.3 in background mode.

blender -b -t 2 -P app/motion/render_optics.py -- --out /path/to/plates
Use --frames 92,112,132 for a proof. The full sequence runs at 48 fps.
"""

import argparse
import math
from pathlib import Path
import sys

import bpy
import numpy as np
from mathutils import Euler, Vector

parser = argparse.ArgumentParser()
parser.add_argument("--out", type=Path, required=True)
parser.add_argument("--frames", default="75-143")
parser.add_argument("--scale", type=int, default=100)
parser.add_argument("--samples", type=int, default=26)
args = parser.parse_args(sys.argv[sys.argv.index("--") + 1 :] if "--" in sys.argv else [])
args.out.mkdir(parents=True, exist_ok=True)


def smooth(a, b, x):
    p = max(0, min(1, (x - a) / (b - a)))
    return p * p * (3 - 2 * p)


# Each pair follows an outer and inner edge of one blade of the PRISM iris.
# The third dimension is shaped independently across six rails and two back rails.
profiles = [
    (
        [
            (114, 187),
            (126, 114),
            (137, 91),
            (239, 19),
            (315, 77),
            (337, 107),
            (348, 153),
            (363, 210),
            (331, 251),
            (300, 278),
            (278, 292),
        ],
        [
            (120, 194),
            (132, 192),
            (149, 189),
            (173, 190),
            (196, 194),
            (217, 199),
            (238, 210),
            (256, 230),
            (269, 251),
            (275, 273),
            (278, 293),
        ],
    ),
    (
        [
            (235, 203),
            (204, 190),
            (153, 193),
            (111, 207),
            (75, 236),
            (45, 276),
            (28, 314),
            (19, 371),
            (73, 419),
            (119, 452),
            (167, 439),
            (215, 419),
        ],
        [
            (235, 205),
            (226, 220),
            (213, 238),
            (199, 261),
            (189, 284),
            (181, 311),
            (181, 335),
            (185, 355),
            (194, 376),
            (204, 395),
            (213, 409),
            (217, 418),
        ],
    ),
    (
        [
            (183, 324),
            (185, 350),
            (197, 383),
            (218, 412),
            (260, 439),
            (304, 457),
            (348, 448),
            (419, 421),
            (441, 357),
            (457, 302),
            (431, 266),
            (392, 233),
            (366, 213),
        ],
        [
            (184, 323),
            (202, 319),
            (222, 313),
            (245, 307),
            (267, 298),
            (285, 287),
            (301, 273),
            (316, 255),
            (328, 239),
            (339, 227),
            (352, 218),
            (359, 214),
            (366, 214),
        ],
    ),
]

bpy.ops.wm.read_factory_settings(use_empty=True)
scene = bpy.context.scene
scene.render.engine = "CYCLES"
scene.cycles.device = "CPU"
scene.cycles.samples = args.samples
scene.cycles.use_denoising = False
scene.cycles.use_adaptive_sampling = False
scene.cycles.seed = 9
scene.cycles.max_bounces = 8
scene.cycles.transmission_bounces = 6
scene.cycles.glossy_bounces = 6
scene.cycles.diffuse_bounces = 1
scene.render.threads_mode = "FIXED"
scene.render.threads = 2
scene.render.resolution_x, scene.render.resolution_y = 960, 640
scene.render.resolution_percentage = args.scale
scene.render.image_settings.file_format = "PNG"
scene.render.image_settings.color_mode = "RGB"
scene.render.image_settings.color_depth = "8"
scene.render.film_transparent = False
scene.view_settings.view_transform = "AgX"
scene.view_settings.exposure = 0.15
scene.render.fps = 48
scene.frame_start, scene.frame_end = 0, 143

# A procedural HDR studio. Rectangular softboxes in an otherwise dark room
# create continuous highlights in the polished facets as each blade rotates.
w, h = 1024, 512
u = (np.arange(w, dtype=np.float32) + 0.5) / w
v = (np.arange(h, dtype=np.float32) + 0.5) / h
uu, vv = np.meshgrid(u, v)
lat = (vv - 0.5) * math.pi
env = np.zeros((h, w, 4), dtype=np.float32)
env[:, :, :3] = (0.069 + 0.097 * np.maximum(0, np.sin(lat)))[:, :, None] * np.array(
    [0.60, 0.74, 1.0]
)
env[:, :, 3] = 1


def box(az, elevation, wide, tall, angle, color, strength, softness=0.08):
    x = ((uu - az + 0.5) % 1 - 0.5) * 360 * max(0.4, math.cos(math.radians(elevation)))
    y = (vv - 0.5) * 180 - elevation
    r = math.radians(angle)
    sx, sy = x * math.cos(r) + y * math.sin(r), y * math.cos(r) - x * math.sin(r)
    dist = np.maximum(abs(sx) / (wide / 2), abs(sy) / (tall / 2))
    weight = np.clip((1 + softness - dist) / (2 * softness), 0, 1)
    weight = weight * weight * (3 - 2 * weight)
    env[:, :, :3] += (strength * weight)[:, :, None] * np.array(color)


for light in [
    (0.14, 32, 49, 28, -18, (0.88, 0.96, 1), 3.1, 0.12),
    (0.145, 28, 3.5, 85, -17, (0.84, 0.93, 1), 10, 0.17),
    (0.28, -18, 10, 76, 32, (0.58, 0.85, 1), 3.2, 0.18),
    (0.46, 22, 22, 48, 28, (1, 0.93, 0.83), 5, 0.12),
    (0.64, 6, 24, 44, -32, (0.79, 0.85, 1), 4.3, 0.18),
    (0.72, -32, 4, 62, -22, (0.83, 0.90, 1), 9, 0.16),
    (0.83, 50, 53, 17, -16, (0.78, 0.85, 1), 4.4, 0.15),
    (0.93, -13, 3.2, 72, 32, (0.25, 0.90, 1), 3.3, 0.20),
    (0.02, -14, 7, 24, 35, (0.73, 0.14, 1), 2.2, 0.23),
    (0.46, -43, 14, 9, 0, (1, 0.39, 0.15), 2.4, 0.15),
    (0.29, 68, 97, 20, -2, (0.83, 0.90, 1), 2, 0.22),
]:
    box(*light)
img = bpy.data.images.new("PRISM stripbox studio", width=w, height=h, alpha=True, float_buffer=True)
img.pixels.foreach_set(env.ravel())
world = bpy.data.worlds.new("Optical studio")
scene.world = world
world.use_nodes = True
nodes = world.node_tree.nodes
links = world.node_tree.links
nodes.clear()


def connect(source, out, target, into):
    links.new(source.outputs[out], target.inputs[into])


tex = nodes.new("ShaderNodeTexEnvironment")
tex.image = img
coord = nodes.new("ShaderNodeTexCoord")
rotation = nodes.new("ShaderNodeMapping")
connect(coord, "Generated", rotation, "Vector")
connect(rotation, "Vector", tex, "Vector")
studio = nodes.new("ShaderNodeBackground")
connect(tex, "Color", studio, "Color")
dark = nodes.new("ShaderNodeBackground")
dark.inputs["Color"].default_value = (0, 0, 0, 1)
rays = nodes.new("ShaderNodeLightPath")
mix = nodes.new("ShaderNodeMixShader")
connect(rays, "Is Camera Ray", mix, 0)
connect(studio, 0, mix, 1)
connect(dark, 0, mix, 2)
out = nodes.new("ShaderNodeOutputWorld")
connect(mix, 0, out, "Surface")


def material(name, tint, glass_weight, roughness, accent=False):
    mat = bpy.data.materials.new(name)
    mat.use_nodes = True
    tree = mat.node_tree
    tree.nodes.clear()
    g = tree.nodes.new("ShaderNodeBsdfGlass")
    g.inputs["Color"].default_value = (*tint, 1)
    g.inputs["Roughness"].default_value = 0.008
    g.inputs["IOR"].default_value = 1.53
    coat = tree.nodes.new("ShaderNodeBsdfPrincipled")
    coat.inputs["Base Color"].default_value = (*tint, 1)
    coat.inputs["Metallic"].default_value = 0.92
    coat.inputs["Roughness"].default_value = roughness
    coat.inputs["Coat Weight"].default_value = 0.32
    coat.inputs["Coat Roughness"].default_value = 0.04
    blend = tree.nodes.new("ShaderNodeMixShader")
    blend.inputs[0].default_value = glass_weight
    tree.links.new(coat.outputs[0], blend.inputs[1])
    tree.links.new(g.outputs[0], blend.inputs[2])
    out = tree.nodes.new("ShaderNodeOutputMaterial")
    tree.links.new(blend.outputs[0], out.inputs["Surface"])
    return mat


glass = material("Crown glass", (0.94, 0.97, 1.0), 0.80, 0.075)
silver = material("Polished bevel", (0.91, 0.95, 1.0), 0.30, 0.065)
smoke = material("Deep glass", (0.70, 0.79, 0.93), 0.71, 0.095)
# Spectral layers beneath a real refracting cover. The thin colored strip follows
# a diagonal cut through the lower blade, like the dispersion in the launcher.
spectrum = [
    (0.10, 0.60, 1),
    (0.055, 1, 0.92),
    (0.25, 0.59, 1),
    (0.47, 0.16, 1),
    (0.90, 0.15, 0.86),
    (1, 0.39, 0.20),
    (1, 0.72, 0.26),
]


def iris_coating():
    mat = bpy.data.materials.new("Dichroic internal cut")
    mat.use_nodes = True
    nodes = mat.node_tree.nodes
    links = mat.node_tree.links
    nodes.clear()
    uv = nodes.new("ShaderNodeTexCoord")
    xyz = nodes.new("ShaderNodeSeparateXYZ")
    links.new(uv.outputs["UV"], xyz.inputs[0])
    ramp = nodes.new("ShaderNodeValToRGB")
    cr = ramp.color_ramp
    cr.elements.remove(cr.elements[1])
    for i, color in enumerate(spectrum):
        e = cr.elements[0] if i == 0 else cr.elements.new(i / (len(spectrum) - 1))
        e.color = (*color, 1)
    links.new(xyz.outputs["X"], ramp.inputs[0])
    shader = nodes.new("ShaderNodeBsdfPrincipled")
    links.new(ramp.outputs[0], shader.inputs["Base Color"])
    shader.inputs["Metallic"].default_value = 0.68
    shader.inputs["Roughness"].default_value = 0.10
    links.new(ramp.outputs[0], shader.inputs["Emission Color"])
    shader.inputs["Emission Strength"].default_value = 0.28
    out = nodes.new("ShaderNodeOutputMaterial")
    links.new(shader.outputs[0], out.inputs[0])
    return mat


coat = iris_coating()
blades = []
anchors = []


def surface_xy(outer, inner, i, b):
    ox, oy = outer[i]
    ix, iy = inner[i]
    return ((ix + (ox - ix) * b - 234) / 116, (234 - iy - (oy - iy) * b) / 116)


def create_blade(outer, inner, index):
    vertices = []
    uv = []
    faces = []
    mats = []
    count = len(outer)
    # Convex front, thick sides, a narrower rear face. Twisting the crest across
    # the sweep gives each piece a changing normal rather than a flat extrusion.
    for i in range(count):
        s = i / (count - 1)
        q = math.sin(math.pi * s) ** 0.70
        ridge = 0.44 + 0.12 * math.sin(s * 4.1 + index * 0.40)
        rings = [
            (0.035, 0.015),
            (0.12, 0.135),
            (ridge, 0.34),
            (0.86, 0.215),
            (0.965, 0.086),
            (1.0, -0.015),
            (0.91, -0.19),
            (0.22, -0.21),
            (0.0, -0.045),
        ]
        for b, z in rings:
            x, y = surface_xy(outer, inner, i, b)
            vertices.append((x, y, 0.055 * math.sin(2.1 * s + index * 0.2) + z * (0.22 + 0.78 * q)))
            uv.append((s, b))
    stride = len(rings)

    def face(points, material_id):
        faces.append(points)
        mats.append(material_id)

    for i in range(count - 1):
        for k in range(stride):
            n = (k + 1) % stride
            a = i * stride + k
            b = (i + 1) * stride + k
            c = (i + 1) * stride + n
            d = i * stride + n
            mat = 1 if k in (0, 3, 4, 5) else 2 if k in (6, 7, 8) else 0
            # A few deliberate pavilion cuts catch the strip lights independently.
            if k in (1, 2) and (i + index) % 3 == 1:
                face((a, b, d), mat)
                face((b, c, d), mat)
            else:
                face((a, b, c, d), mat)
    face(tuple(range(stride - 1, -1, -1)), 1)
    face(tuple((count - 1) * stride + k for k in range(stride)), 1)
    mesh = bpy.data.meshes.new("Solid blade")
    mesh.from_pydata(vertices, [], faces)
    mesh.update()
    # Recalculate consistency even where a blade sweeps in the opposite direction.
    import bmesh

    bm = bmesh.new()
    bm.from_mesh(mesh)
    bmesh.ops.recalc_face_normals(bm, faces=list(bm.faces))
    bm.to_mesh(mesh)
    bm.free()
    obj = bpy.data.objects.new(["Crown", "West", "East"][index], mesh)
    scene.collection.objects.link(obj)
    for m in (glass, silver, smoke):
        obj.data.materials.append(m)
    for poly, slot in zip(mesh.polygons, mats):
        poly.material_index = slot
        poly.use_smooth = True
    # Split normals along large changes of plane while keeping each glass face polished.
    mesh.set_sharp_from_angle(angle=0.39)
    bevel = obj.modifiers.new("Hand cut edge", "BEVEL")
    bevel.width = 0.019
    bevel.segments = 2
    bevel.limit_method = "ANGLE"
    bevel.angle_limit = 0.30
    normal = obj.modifiers.new("Optical normals", "WEIGHTED_NORMAL")
    normal.keep_sharp = True
    normal.weight = 36
    center = Vector(tuple(sum(p[d] for p in vertices) / len(vertices) for d in range(3)))
    for v in mesh.vertices:
        v.co -= center
    obj.location = center
    parent = bpy.data.objects.new(obj.name + " carrier", None)
    scene.collection.objects.link(parent)
    parent.location = center
    obj.parent = parent
    obj.location = (0, 0, 0)
    # A narrow steeply cut inclusion in the glass catches an iridescent line.
    if index == 2:
        pts = []
        faces2 = []
        coords = []
        for i in range(1, count - 1):
            s = i / (count - 1)
            b = 0.12 + 0.70 * s
            breadth = 0.041 * (math.sin(math.pi * s) ** 1.4)
            for frac in (b - breadth, b + breadth):
                x, y = surface_xy(outer, inner, i, frac)
                # layer below the front polished surface, above the back facets
                pts.append(tuple(Vector((x, y, 0.085 + 0.055 * math.sin(math.pi * s))) - center))
                coords.append((s, frac))
        for i in range(count - 3):
            faces2.append((2 * i, 2 * i + 1, 2 * i + 3, 2 * i + 2))
        sub = bpy.data.meshes.new("Internal dichroic strip")
        sub.from_pydata(pts, [], faces2)
        sub.update()
        layer = sub.uv_layers.new(name="Spectral travel")
        for loop in sub.loops:
            layer.data[loop.index].uv = coords[loop.vertex_index]
        seam = bpy.data.objects.new("Spectrum inclusion", sub)
        scene.collection.objects.link(seam)
        seam.parent = parent
        sub.materials.append(coat)
    return parent, center


for idx, (o, i) in enumerate(profiles):
    part, anchor = create_blade(o, i, idx)
    blades.append(part)
    anchors.append(anchor)

camera_data = bpy.data.cameras.new("Portrait film camera")
camera = bpy.data.objects.new("Camera", camera_data)
scene.collection.objects.link(camera)
scene.camera = camera
camera_data.lens = 60
camera_data.sensor_width = 36
camera_data.sensor_fit = "HORIZONTAL"
camera.location = (0, 0, 13.6)
# Looking down local -Z with screen up along world Y.
starts = [(-1.68, 1.25, 0.83), (-1.24, -1.12, 1.75), (1.74, -0.70, 1.24)]
turns = [(57, -49, -37), (-66, 39, 54), (69, 44, -62)]


def animate(frame):
    t = frame / 48.0
    for j, part in enumerate(blades):
        q = smooth(1.62 + j * 0.052, 2.61 + j * 0.044, t)
        remain = 1 - q
        p = Vector(starts[j]) * remain
        p.x += math.sin(math.pi * q) * (0.45, -0.26, 0.27)[j]
        p.y += math.sin(math.pi * q) * (0.36, -0.20, -0.25)[j]
        p.z += math.sin(math.pi * q) * (0.75, 0.95, 0.64)[j]
        part.location = anchors[j] + p
        ax, ay, az = turns[j]
        part.rotation_euler = Euler(tuple(math.radians(n * remain) for n in (ax, ay, az)), "XYZ")
    travel = smooth(1.55, 2.88, t)
    camera.location = (0.21 * (1 - travel), -0.12 * (1 - travel), 13.6 + 4.8 * (1 - travel))
    rotation.inputs["Rotation"].default_value[2] = math.radians(
        -23 + 30 * travel + 8 * smooth(2.47, 2.98, t)
    )
    bpy.context.view_layer.update()


def parse(spec):
    for token in spec.split(","):
        pair = token.split("-")
        if len(pair) == 1:
            yield int(pair[0])
        else:
            yield from range(int(pair[0]), int(pair[1]) + 1)


for frame in parse(args.frames):
    scene.frame_set(frame)
    animate(frame)
    scene.render.filepath = str(args.out / f"glass-{frame:03}.png")
    bpy.ops.render.render(write_still=True)
