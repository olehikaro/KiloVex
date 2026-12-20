"""
Blender 5.2 verification & dark studio preview render for KiloVex body.glb
"""
import os
import bpy
from mathutils import Vector

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
GLB = os.path.join(ROOT, "app", "src", "main", "assets", "viewer3d", "body.glb")
OUT = os.path.join(ROOT, "docs", "blender_preview.png")

bpy.ops.wm.read_factory_settings(use_empty=True)
bpy.ops.import_scene.gltf(filepath=GLB)

objs = [o for o in bpy.context.scene.objects if o.type == "MESH"]
print(f"Imported mesh objects: {len(objs)}")
for o in objs:
    me = o.data
    print(f"  {o.name}: verts={len(me.vertices)} polys={len(me.polygons)} attrs={[a.name for a in me.attributes]}")
    bb = [o.matrix_world @ Vector(c) for c in o.bound_box]
    xs, ys, zs = [v.x for v in bb], [v.y for v in bb], [v.z for v in bb]
    print(f"  bbox X:[{min(xs):.3f},{max(xs):.3f}] Y:[{min(ys):.3f},{max(ys):.3f}] Z:[{min(zs):.3f},{max(zs):.3f}]")

    # Sculpted dark athletic material for preview
    mat = bpy.data.materials.new("PreviewMuscle")
    mat.use_nodes = True
    bsdf = mat.node_tree.nodes.get("Principled BSDF")
    if bsdf:
        bsdf.inputs["Base Color"].default_value = (0.55, 0.14, 0.18, 1.0)
        bsdf.inputs["Roughness"].default_value = 0.36
        if "Specular IOR Level" in bsdf.inputs:
            bsdf.inputs["Specular IOR Level"].default_value = 0.55
    o.data.materials.clear()
    o.data.materials.append(mat)

# Dark obsidian world
world = bpy.data.worlds.new("Studio")
bpy.context.scene.world = world
world.use_nodes = True
bg = world.node_tree.nodes.get("Background")
if bg:
    bg.inputs["Color"].default_value = (0.015, 0.02, 0.032, 1.0)
    bg.inputs["Strength"].default_value = 1.0

# 3-point studio lighting (Blender Z-up after glTF import)
def add_light(name, ltype, loc, energy, color, size=1.5):
    ld = bpy.data.lights.new(name, type=ltype)
    ld.energy = energy
    ld.color = color
    if ltype == "AREA":
        ld.size = size
    lo = bpy.data.objects.new(name, ld)
    lo.location = loc
    bpy.context.scene.collection.objects.link(lo)
    direction = Vector((0.0, 0.0, 0.95)) - Vector(loc)
    lo.rotation_euler = direction.to_track_quat("-Z", "Y").to_euler()

add_light("Key", "AREA", (1.6, -2.2, 2.2), 180.0, (1.0, 0.95, 0.9), 2.0)
add_light("RimCool", "AREA", (-2.0, 1.2, 1.8), 220.0, (0.35, 0.78, 1.0), 1.8)
add_light("Fill", "AREA", (-1.5, -2.0, 0.9), 45.0, (0.7, 0.75, 0.95), 2.2)

# Camera (3/4 heroic view)
cam_data = bpy.data.cameras.new("Cam")
cam_data.lens = 45
cam = bpy.data.objects.new("Cam", cam_data)
cam.location = (0.9, -2.65, 1.08)
cam.rotation_euler = (Vector((0.0, 0.0, 0.90)) - cam.location).to_track_quat("-Z", "Y").to_euler()
bpy.context.scene.collection.objects.link(cam)
bpy.context.scene.camera = cam

scene = bpy.context.scene
scene.render.engine = "BLENDER_EEVEE"
scene.render.resolution_x = 720
scene.render.resolution_y = 1080
scene.render.filepath = OUT
bpy.ops.render.render(write_still=True)
print(f"Rendered {OUT}")
