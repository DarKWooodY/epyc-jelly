"""
EPYC Jelly logo: a glass jar of glowing raspberry jelly with a play button set in it.

Run headless, it never touches an open Blender session:
    blender -b --factory-startup -P design/jelly_logo.py -- <out_dir> <mode> [size] [frames]

mode "still": one transparent PNG (logo.png)
mode "anim" : a looping sequence packed into one sprite sheet (logo_sheet.png, 6 columns)
"""
import math
import os
import random
import sys

import bmesh
import bpy
from mathutils import Vector

argv = sys.argv[sys.argv.index("--") + 1:] if "--" in sys.argv else []
OUT = argv[0] if len(argv) > 0 else os.getcwd()
MODE = argv[1] if len(argv) > 1 else "still"
SIZE = int(argv[2]) if len(argv) > 2 else 1024
FRAMES = int(argv[3]) if len(argv) > 3 else 36
COLUMNS = 6

os.makedirs(OUT, exist_ok=True)
random.seed(7)

# ---------------------------------------------------------------- scene
bpy.ops.wm.read_factory_settings(use_empty=True)
scene = bpy.context.scene
scene.render.engine = "CYCLES"
scene.render.resolution_x = SIZE
scene.render.resolution_y = SIZE
scene.render.film_transparent = True
scene.render.image_settings.file_format = "PNG"
scene.render.image_settings.color_mode = "RGBA"
scene.cycles.samples = 160 if MODE == "still" else 72
scene.cycles.use_denoising = True
scene.cycles.max_bounces = 16
scene.cycles.transmission_bounces = 14
scene.cycles.glossy_bounces = 8
scene.cycles.caustics_refractive = False
scene.cycles.caustics_reflective = False
try:
    scene.view_settings.view_transform = "Standard"
    scene.view_settings.look = "None"
except Exception:
    pass

# Use the GPU when there is one
try:
    prefs = bpy.context.preferences.addons["cycles"].preferences
    for kind in ("OPTIX", "CUDA", "HIP", "ONEAPI"):
        try:
            prefs.compute_device_type = kind
            prefs.get_devices()
            devices = [d for d in prefs.devices if d.type == kind]
            if devices:
                for d in prefs.devices:
                    d.use = d.type == kind
                scene.cycles.device = "GPU"
                print("EPYC: rendering on", kind)
                break
        except Exception:
            continue
except Exception as err:
    print("EPYC: GPU setup skipped:", err)

world = bpy.data.worlds.new("World")
scene.world = world
world.use_nodes = True
background = world.node_tree.nodes["Background"]
background.inputs["Color"].default_value = (0.012, 0.02, 0.035, 1)
background.inputs["Strength"].default_value = 0.6


# ---------------------------------------------------------------- helpers
def principled(name, **values):
    mat = bpy.data.materials.new(name)
    mat.use_nodes = True
    node = mat.node_tree.nodes["Principled BSDF"]
    for key, value in values.items():
        if key in node.inputs:
            node.inputs[key].default_value = value
        else:
            print("EPYC: missing input", key)
    return mat, node


def lathe(name, profile, steps=96):
    """Revolves a list of (radius, height) points around Z."""
    mesh = bpy.data.meshes.new(name)
    bm = bmesh.new()
    verts = [bm.verts.new((r, 0, z)) for r, z in profile]
    edges = [bm.edges.new((verts[i], verts[i + 1])) for i in range(len(verts) - 1)]
    bmesh.ops.spin(bm, geom=verts + edges, cent=(0, 0, 0), axis=(0, 0, 1), angle=math.tau, steps=steps, use_duplicate=False)
    bmesh.ops.remove_doubles(bm, verts=bm.verts, dist=1e-5)
    bmesh.ops.recalc_face_normals(bm, faces=bm.faces)
    bm.to_mesh(mesh)
    bm.free()
    for poly in mesh.polygons:
        poly.use_smooth = True
    obj = bpy.data.objects.new(name, mesh)
    scene.collection.objects.link(obj)
    return obj


def add_subsurf(obj, levels=2):
    mod = obj.modifiers.new("Subdivision", "SUBSURF")
    mod.levels = levels
    mod.render_levels = levels


# Everything hangs from one pivot so the whole jar can sway
root = bpy.data.objects.new("JarRoot", None)
scene.collection.objects.link(root)

# ---------------------------------------------------------------- glass jar
glass_profile = [
    (0.0, 0.0), (0.74, 0.0), (0.87, 0.05), (0.92, 0.2), (0.92, 1.42), (0.89, 1.6), (0.76, 1.77), (0.67, 1.85),
    (0.67, 2.02), (0.7, 2.05), (0.7, 2.1), (0.66, 2.13),
    (0.6, 2.13), (0.6, 1.88), (0.68, 1.76), (0.82, 1.59), (0.855, 1.42), (0.855, 0.22), (0.82, 0.12), (0.72, 0.08), (0.0, 0.08),
]
jar = lathe("Jar", glass_profile)
add_subsurf(jar, 2)
glass, _ = principled(
    "Glass",
    **{"Base Color": (1, 1, 1, 1), "Roughness": 0.0, "IOR": 1.47, "Transmission Weight": 1.0, "Coat Weight": 0.4},
)
jar.data.materials.append(glass)
jar.parent = root

# ---------------------------------------------------------------- jelly
JELLY_TOP = 1.4
jelly_profile = [
    (0.0, 0.088), (0.71, 0.088), (0.81, 0.128), (0.846, 0.225), (0.846, JELLY_TOP - 0.03), (0.83, JELLY_TOP),
    (0.6, JELLY_TOP + 0.03), (0.3, JELLY_TOP + 0.01), (0.0, JELLY_TOP + 0.035),
]
jelly = lathe("Jelly", jelly_profile)
add_subsurf(jelly, 2)

jelly_mat, jelly_bsdf = principled(
    "JellyMat",
    **{"Roughness": 0.06, "IOR": 1.36, "Transmission Weight": 1.0, "Coat Weight": 0.6, "Emission Strength": 0.2},
)
tree = jelly_mat.node_tree
coords = tree.nodes.new("ShaderNodeTexCoord")
separate = tree.nodes.new("ShaderNodeSeparateXYZ")
ramp = tree.nodes.new("ShaderNodeValToRGB")
ramp.color_ramp.elements[0].position = 0.0
ramp.color_ramp.elements[0].color = (0.1, 0.0, 0.5, 1)      # deep violet at the bottom
ramp.color_ramp.elements[1].position = 1.0
ramp.color_ramp.elements[1].color = (1.0, 0.04, 0.28, 1)        # hot raspberry at the top
middle = ramp.color_ramp.elements.new(0.5)
middle.color = (0.6, 0.0, 0.42, 1)
tree.links.new(coords.outputs["Generated"], separate.inputs[0])
tree.links.new(separate.outputs["Z"], ramp.inputs["Fac"])
tree.links.new(ramp.outputs["Color"], jelly_bsdf.inputs["Base Color"])
tree.links.new(ramp.outputs["Color"], jelly_bsdf.inputs["Emission Color"])
jelly.data.materials.append(jelly_mat)
jelly.parent = root

# ---------------------------------------------------------------- play button
def rounded_triangle(name, radius=0.36, depth=0.16):
    mesh = bpy.data.meshes.new(name)
    bm = bmesh.new()
    # Pointing to +X, drawn in the XZ plane, extruded along Y
    points = [(radius, 0.0), (-radius * 0.55, radius * 0.92), (-radius * 0.55, -radius * 0.92)]
    front = [bm.verts.new((x, -depth / 2, z)) for x, z in points]
    back = [bm.verts.new((x, depth / 2, z)) for x, z in points]
    bm.faces.new(front)
    bm.faces.new(reversed(back))
    for i in range(3):
        j = (i + 1) % 3
        bm.faces.new((front[j], front[i], back[i], back[j]))
    bmesh.ops.recalc_face_normals(bm, faces=bm.faces)
    bm.to_mesh(mesh)
    bm.free()
    obj = bpy.data.objects.new(name, mesh)
    scene.collection.objects.link(obj)
    bevel = obj.modifiers.new("Bevel", "BEVEL")
    bevel.width = 0.075
    bevel.segments = 8
    for poly in mesh.polygons:
        poly.use_smooth = True
    return obj


play = rounded_triangle("Play")
play.location = (0.03, -0.5, 0.76)
play_mat, _ = principled(
    "PlayMat",
    **{"Base Color": (1, 1, 1, 1), "Roughness": 0.25, "Emission Color": (1, 0.96, 0.98, 1), "Emission Strength": 14.0},
)
play.data.materials.append(play_mat)
play.parent = root

# ---------------------------------------------------------------- bubbles
bubble_mat, _ = principled(
    "BubbleMat",
    **{"Base Color": (1, 0.8, 0.9, 1), "Roughness": 0.05, "Emission Color": (1, 0.75, 0.88, 1), "Emission Strength": 2.5},
)
bubbles = []
for index in range(16):
    bpy.ops.mesh.primitive_uv_sphere_add(segments=16, ring_count=8, radius=1)
    bubble = bpy.context.object
    bpy.ops.object.shade_smooth()
    angle = random.uniform(0, math.tau)
    distance = random.uniform(0.35, 0.72)
    bubble["base"] = (distance * math.cos(angle), distance * math.sin(angle))
    bubble["phase"] = random.random()
    bubble["size"] = random.uniform(0.018, 0.05)
    bubble.data.materials.append(bubble_mat)
    bubble.parent = root
    bubbles.append(bubble)

# ---------------------------------------------------------------- lid
lid_profile = [
    (0.0, 2.3), (0.5, 2.3), (0.7, 2.285), (0.765, 2.25), (0.78, 2.2), (0.78, 2.02), (0.765, 1.985), (0.72, 1.975),
    (0.72, 2.11), (0.0, 2.11),
]
lid = lathe("Lid", lid_profile)
bevel = lid.modifiers.new("Bevel", "BEVEL")
bevel.width = 0.012
bevel.segments = 3
lid_mat, _ = principled(
    "LidMat",
    **{"Base Color": (0.97, 0.95, 0.98, 1), "Metallic": 0.0, "Roughness": 0.24, "Coat Weight": 1.0},
)
lid.data.materials.append(lid_mat)
lid.parent = root

# Knurled grip around the lid
for index in range(40):
    angle = index / 40 * math.tau
    bpy.ops.mesh.primitive_cylinder_add(vertices=10, radius=0.022, depth=0.16)
    rib = bpy.context.object
    bpy.ops.object.shade_smooth()
    rib.location = (0.785 * math.cos(angle), 0.785 * math.sin(angle), 2.11)
    rib.data.materials.append(lid_mat)
    rib.parent = root

# ---------------------------------------------------------------- jelly running down the glass
drip_data = bpy.data.metaballs.new("Drips")
drip_data.resolution = 0.018
drip_data.render_resolution = 0.012
drip_data.threshold = 0.6
drips = bpy.data.objects.new("Drips", drip_data)
scene.collection.objects.link(drips)
drips.parent = root


def surface_radius(z):
    """Outer radius of the glass at a height, to keep the drips on it."""
    points = [(2.0, 0.67), (1.85, 0.67), (1.77, 0.76), (1.6, 0.89), (1.42, 0.92), (0.2, 0.92)]
    for (z0, r0), (z1, r1) in zip(points, points[1:]):
        if z1 <= z <= z0:
            t = (z0 - z) / (z0 - z1) if z0 != z1 else 0
            return r0 + (r1 - r0) * t
    return 0.92


def add_drip(angle_deg, top, bottom, width):
    angle = math.radians(angle_deg)
    steps = max(4, int((top - bottom) / 0.045))
    for step in range(steps + 1):
        t = step / steps
        z = top + (bottom - top) * t
        radius = surface_radius(z) + 0.012
        element = drip_data.elements.new()
        element.co = (radius * math.sin(angle), -radius * math.cos(angle), z)
        # Thin trail ending in a fat drop
        element.radius = width * (0.75 + 0.2 * math.sin(t * 3.0)) if t < 0.86 else width * 1.55


add_drip(34, 1.99, 1.33, 0.085)
add_drip(18, 1.99, 1.7, 0.07)
add_drip(-52, 1.99, 1.58, 0.075)
add_drip(62, 1.99, 1.78, 0.06)
# Blob squeezed out under the lid
for angle_deg in range(-64, 76, 14):
    angle = math.radians(angle_deg)
    element = drip_data.elements.new()
    element.co = (0.7 * math.sin(angle), -0.7 * math.cos(angle), 1.985)
    element.radius = 0.07

drip_mat, _ = principled(
    "DripMat",
    **{
        "Base Color": (1.0, 0.07, 0.36, 1), "Roughness": 0.08, "Coat Weight": 1.0, "Subsurface Weight": 0.6,
        "Emission Color": (1.0, 0.05, 0.3, 1), "Emission Strength": 0.35,
    },
)
drip_data.materials.append(drip_mat)

# ---------------------------------------------------------------- lights and camera
def area(name, location, energy, color, size, size_y=None):
    data = bpy.data.lights.new(name, "AREA")
    data.energy = energy
    data.color = color
    data.size = size
    if size_y:
        data.shape = "RECTANGLE"
        data.size_y = size_y
    obj = bpy.data.objects.new(name, data)
    obj.location = location
    scene.collection.objects.link(obj)
    direction = Vector((0, 0, 1.05)) - Vector(location)
    obj.rotation_euler = direction.to_track_quat("-Z", "Y").to_euler()
    return obj


area("Key", (-2.2, -4.2, 4.6), 420, (1, 0.97, 0.95), 2.4)
area("Strip", (-2.6, -2.6, 1.3), 95, (1, 1, 1), 0.22, 3.0)          # the tall glint on the glass
rim_cyan = area("RimCyan", (4.6, 0.7, 1.5), 900, (0.15, 0.85, 1.0), 0.9, 4.2)
rim_pink = area("RimPink", (-4.6, 0.9, 1.2), 700, (1.0, 0.15, 0.6), 0.9, 4.2)
area("Under", (0.4, -2.4, -1.6), 140, (0.7, 0.3, 1.0), 2.0)

camera_data = bpy.data.cameras.new("Camera")
camera_data.lens = 85
camera = bpy.data.objects.new("Camera", camera_data)
camera.location = (0.0, -8.3, 2.25)
scene.collection.objects.link(camera)
camera.rotation_euler = (Vector((0, 0, 1.16)) - camera.location).to_track_quat("-Z", "Y").to_euler()
scene.camera = camera


# ---------------------------------------------------------------- pose for a moment of the loop
def pose(t):
    """t in [0, 1): one full loop."""
    swing = math.sin(t * math.tau)
    root.rotation_euler = (math.radians(2.5) * math.sin(t * math.tau * 2), math.radians(3.0) * swing, math.radians(16) * swing + math.radians(-8))
    root.location.z = 0.035 * math.sin(t * math.tau * 2)
    pulse = 1.0 + 0.07 * math.sin(t * math.tau * 2)
    play.scale = (pulse, pulse, pulse)
    for bubble in bubbles:
        progress = (t + bubble["phase"]) % 1.0
        x, y = bubble["base"]
        fade = min(progress / 0.12, (1 - progress) / 0.12, 1.0)
        size = bubble["size"] * max(fade, 0.0)
        bubble.scale = (size, size, size)
        bubble.location = (x + 0.02 * math.sin(progress * 12), y, 0.2 + progress * (JELLY_TOP - 0.3))


# ---------------------------------------------------------------- render
if MODE == "still":
    pose(0.08)
    scene.render.filepath = os.path.join(OUT, "logo.png")
    bpy.ops.render.render(write_still=True)
else:
    import numpy as np

    rows = math.ceil(FRAMES / COLUMNS)
    sheet = np.zeros((rows * SIZE, COLUMNS * SIZE, 4), dtype=np.float32)
    for frame in range(FRAMES):
        pose(frame / FRAMES)
        path = os.path.join(OUT, "frames", f"f{frame:03d}.png")
        scene.render.filepath = path
        bpy.ops.render.render(write_still=True)
        image = bpy.data.images.load(path)
        pixels = np.empty(SIZE * SIZE * 4, dtype=np.float32)
        image.pixels.foreach_get(pixels)
        bpy.data.images.remove(image)
        # Blender stores rows bottom-up, the sheet is laid out top-down
        tile = pixels.reshape(SIZE, SIZE, 4)
        row = rows - 1 - frame // COLUMNS
        col = frame % COLUMNS
        sheet[row * SIZE:(row + 1) * SIZE, col * SIZE:(col + 1) * SIZE] = tile
        print(f"EPYC: frame {frame + 1}/{FRAMES}")

    out = bpy.data.images.new("sheet", COLUMNS * SIZE, rows * SIZE, alpha=True)
    out.pixels.foreach_set(sheet.ravel())
    out.filepath_raw = os.path.join(OUT, "logo_sheet.png")
    out.file_format = "PNG"
    out.save()

print("EPYC: done")
