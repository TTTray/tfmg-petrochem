"""
Models and animates the flare's fire in Blender, then exports it for the game.

  flatpak run --filesystem=host org.blender.Blender -b --factory-startup -P tools/flame_blender.py -- OUT_DIR [--preview]

Writes  flame.blend          the animated model, to open and play in Blender (one shape key per frame)
        flare_flame.bin.gz   what the mod loads: assets/tfmgpetro/flame/flare_flame.bin.gz

The fire is one unit tall. Three nested bodies, each hotter than the one around it, and tongues that grow out of the
body, tear off and burn away. All motion repeats exactly after FRAMES frames.
"""
import gzip
import math
import struct
import sys
from pathlib import Path

import bpy
from mathutils import Vector, noise

ARGS = sys.argv[sys.argv.index("--") + 1:]
OUT = Path(ARGS[0])
FRAMES, FPS = 40, 14
TAU = math.tau
# name, segments, rings, radius, height, wobble, colour at the foot, colour at the tip, alpha
BODIES = [
    ("core",  12, 12, 0.100, 0.50, 0.04, (1.0, 1.0, 0.88), (1.0, 0.86, 0.36), 1.0),
    ("mid",   16, 14, 0.165, 0.78, 0.07, (1.0, 0.78, 0.22), (1.0, 0.42, 0.04), 0.58),
    ("outer", 18, 16, 0.230, 1.04, 0.095, (1.0, 0.44, 0.05), (0.80, 0.10, 0.01), 0.42),
]
TONGUES, T_SEG, T_RING = 13, 7, 8


def loop_noise(p, rise, t):
    """Noise that streams upwards and is the same at t = 0 and t = 1."""
    a = noise.noise(p - Vector((0, 0, rise * t)))
    b = noise.noise(p - Vector((0, 0, rise * (t - 1))))
    return a * (1 - t) + b * t


def sway(h, t):
    """The whole fire leans more the higher up it is."""
    return Vector((0.10 * math.sin(TAU * t + h * 2.6), 0.08 * math.sin(TAU * t + 1.9 + h * 3.1), 0)) * h * h


def body_point(b, ring, seg, t):
    _, segs, rings, radius, height, wobble, *_ = b
    v = ring / (rings - 1)
    ang = TAU * seg / segs
    out = Vector((math.cos(ang), math.sin(ang), 0))
    # pear shape: narrow at the burner, fat low down, drawn out to a point
    r = radius * (0.42 + 0.58 * math.sin(min(1, v * 3.2) * math.pi / 2)) * (1 - v ** 1.7) ** 0.85
    # separate peaks around the rim, each rising and falling in its own time
    peak = 0.5 + 0.5 * math.sin(3 * ang + 1.3 * radius * 40 + TAU * t) * math.sin(2 * ang - TAU * t)
    z = height * v * (1 - 0.34 * v * (1 - peak))
    n = loop_noise(Vector((out.x * 1.7, out.y * 1.7, v * 3.2)) + Vector((radius * 90, 0, 0)), 3.0, t)
    n2 = loop_noise(Vector((out.x * 3.6, out.y * 3.6, v * 7.0)) + Vector((0, radius * 70, 0)), 6.0, t)
    r *= 1 + (n * 4.2 + n2 * 2.0) * wobble * (0.6 + 2.2 * v)
    twist = 0.9 * v
    out.rotate(__import__("mathutils").Euler((0, 0, twist)))
    return out * max(0.0, r) + Vector((0, 0, z)) + sway(z, t)


def tongue_point(i, ring, seg, t):
    life = (t + i / TONGUES) % 1.0
    ang = i * 2.399963 + 0.7 * life
    size = math.sin(math.pi * min(1, life * 1.05)) ** 0.8 if life < 0.95 else 0.0
    climb = 0.24 + 0.86 * life ** 1.15
    away = 0.20 * (1 - 0.45 * life) * (0.75 + 0.25 * math.sin(i * 4.1))
    centre = Vector((math.cos(ang) * away, math.sin(ang) * away, climb))
    v = ring / (T_RING - 1)
    a = TAU * seg / T_SEG
    fat = 0.055 * size * math.sin(math.pi * v ** 0.75) ** 0.9 if 0 < v < 1 else 0.0
    long = 0.42 * size
    lick = 0.10 * size * math.sin(TAU * (t * 2 + i * 0.37) + v * 4) * v
    p = centre + Vector((math.cos(a) * fat, math.sin(a) * fat, (v - 0.35) * long)) + Vector((-math.sin(ang), math.cos(ang), 0)) * lick
    return p + sway(p.z, t)


def mix(a, b, k):
    return tuple(p + (q - p) * k for p, q in zip(a, b))


faces, colours, evaluators = [], [], []


def add_grid(segs, rings, point, colour):
    base = len(evaluators)
    for ring in range(rings):
        for seg in range(segs):
            evaluators.append(lambda t, r=ring, s=seg: point(r, s, t))
            colours.append(colour(ring / (rings - 1)))
    for ring in range(rings - 1):
        for seg in range(segs):
            n = (seg + 1) % segs
            faces.append((base + ring * segs + seg, base + ring * segs + n, base + (ring + 1) * segs + n, base + (ring + 1) * segs + seg))


# Inside first: the game draws faces in this order, so each layer glows through the next one.
for body in BODIES[:2]:
    add_grid(body[1], body[2], lambda r, s, t, b=body: body_point(b, r, s, t),
             lambda v, b=body: (*mix(b[6], b[7], v), b[8] * (1 - 0.35 * v)))
for i in range(TONGUES):
    add_grid(T_SEG, T_RING, lambda r, s, t, i=i: tongue_point(i, r, s, t), lambda v: (*mix((1, 0.66, 0.12), (0.90, 0.18, 0.01), v), 0.9 - 0.3 * v))
body = BODIES[2]
add_grid(body[1], body[2], lambda r, s, t, b=body: body_point(b, r, s, t), lambda v, b=body: (*mix(b[6], b[7], v), b[8] * (1 - 0.45 * v)))

frames = [[e(f / FRAMES) for e in evaluators] for f in range(FRAMES)]

# ---- the Blender scene: one mesh, a shape key per frame, keyed on and off
for o in list(bpy.data.objects):
    bpy.data.objects.remove(o)
mesh = bpy.data.meshes.new("FlareFlame")
mesh.from_pydata(frames[0], [], faces)
mesh.update()
obj = bpy.data.objects.new("FlareFlame", mesh)
bpy.context.scene.collection.objects.link(obj)
mesh.shade_smooth()
attr = mesh.color_attributes.new("Fire", "FLOAT_COLOR", "POINT")
for i, c in enumerate(colours):
    attr.data[i].color_srgb = c
obj.shape_key_add(name="Basis")
for f, points in enumerate(frames):
    key = obj.shape_key_add(name=f"frame_{f:02d}")
    for i, p in enumerate(points):
        key.data[i].co = p
    for at, value in ((f - 1, 0), (f, 1), (f + 1, 0)):
        key.value = value
        key.keyframe_insert("value", frame=at + 1)
    if f == 0:  # close the loop
        for at, value in ((FRAMES - 1, 0), (FRAMES, 1)):
            key.value = value
            key.keyframe_insert("value", frame=at + 1)

mat = bpy.data.materials.new("Fire")
mat.use_nodes = True
nodes, links = mat.node_tree.nodes, mat.node_tree.links
nodes.clear()
col = nodes.new("ShaderNodeVertexColor"); col.layer_name = "Fire"
emit = nodes.new("ShaderNodeEmission"); emit.inputs["Strength"].default_value = 1.0
clear = nodes.new("ShaderNodeBsdfTransparent")
facing = nodes.new("ShaderNodeLayerWeight"); facing.inputs["Blend"].default_value = 0.35
soft = nodes.new("ShaderNodeMath"); soft.operation = "MULTIPLY_ADD"; soft.inputs[1].default_value = -1; soft.inputs[2].default_value = 1
alpha = nodes.new("ShaderNodeMath"); alpha.operation = "MULTIPLY"
blend = nodes.new("ShaderNodeMixShader")
out = nodes.new("ShaderNodeOutputMaterial")
links.new(col.outputs["Color"], emit.inputs["Color"])
links.new(facing.outputs["Facing"], soft.inputs[0])
links.new(soft.outputs[0], alpha.inputs[0]); links.new(col.outputs["Alpha"], alpha.inputs[1])
links.new(alpha.outputs[0], blend.inputs["Fac"])
links.new(clear.outputs[0], blend.inputs[1]); links.new(emit.outputs[0], blend.inputs[2])
links.new(blend.outputs[0], out.inputs["Surface"])
mesh.materials.append(mat)

scene = bpy.context.scene
scene.frame_start, scene.frame_end, scene.render.fps = 1, FRAMES, FPS
cam = bpy.data.objects.new("Camera", bpy.data.cameras.new("Camera"))
cam.location, cam.rotation_euler = (0, -2.6, 0.62), (math.radians(88), 0, 0)
scene.collection.objects.link(cam)
scene.camera = cam
world = bpy.data.worlds.new("Night"); scene.world = world
world.use_nodes = True
world.node_tree.nodes["Background"].inputs[0].default_value = (0.004, 0.006, 0.014, 1)
OUT.mkdir(parents=True, exist_ok=True)
scene.frame_set(1)
bpy.ops.wm.save_as_mainfile(filepath=str(OUT / "flame.blend"), compress=True)

# ---- export: read the evaluated mesh back out of Blender, so the game shows exactly what Blender shows
depsgraph = bpy.context.evaluated_depsgraph_get()
raw = bytearray(b"FLAM") + struct.pack(">HHHH", FRAMES, FPS, len(colours), len(faces))
for c in colours:
    raw += bytes(max(0, min(255, round(v * 255))) for v in c)
for f in faces:
    raw += struct.pack(">4H", *f)
for f in range(FRAMES):
    scene.frame_set(f + 1)
    m = obj.evaluated_get(bpy.context.evaluated_depsgraph_get()).to_mesh()
    for v in m.vertices:  # Blender is z-up, Minecraft y-up
        raw += struct.pack(">3h3b", round(v.co.x * 16000), round(v.co.z * 16000), round(-v.co.y * 16000),
                           round(v.normal.x * 127), round(v.normal.z * 127), round(-v.normal.y * 127))
    obj.evaluated_get(depsgraph).to_mesh_clear()
(OUT / "flare_flame.bin.gz").write_bytes(gzip.compress(bytes(raw), 9, mtime=0))
print("FLAME", len(colours), "vertices", len(faces), "faces", FRAMES, "frames", (OUT / "flare_flame.bin.gz").stat().st_size, "bytes")

if "--preview" in ARGS:
    scene.render.engine = "CYCLES"
    scene.cycles.samples = 24
    scene.cycles.transparent_max_bounces = 24
    scene.render.resolution_x, scene.render.resolution_y = 300, 400
    scene.view_settings.view_transform = "Standard"
    for f in (1, 6, 11, 16, 26, 36):
        scene.frame_set(f)
        scene.render.filepath = str(OUT / f"preview_{f:02d}.png")
        bpy.ops.render.render(write_still=True)
