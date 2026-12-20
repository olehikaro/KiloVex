"""
Renders Front / 3/4 / Back side-by-side studio preview PNG of body_female.glb
using Blender EEVEE so we can visually inspect proportions before bundling.
Output: docs/preview_female_front.png, docs/preview_female_34.png, docs/preview_female_back.png
"""
import os
import bpy
from mathutils import Vector

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
GLB = os.path.join(ROOT, "app", "src", "main", "assets", "viewer3d", "body_female.glb")
OUT_DIR = os.path.join(ROOT, "docs")
os.makedirs(OUT_DIR, exist_ok=True)

bpy.ops.wm.read_factory_settings(use_empty=True)
bpy.ops.import_scene.gltf(filepath=GLB)
mesh_obj = next(o for o in bpy.context.scene.objects if o.type == "MESH")
me = mesh_obj.data

part_attr = me.attributes.get("_PART_ID") or me.attributes.get("_part_id")
v_part_ids = [int(round(part_attr.data[i].value)) for i in range(len(me.vertices))]

col_attr = me.color_attributes.new(name="PrevCol", type="BYTE_COLOR", domain="CORNER")
buf = [0.0] * (len(me.loops) * 4)
for i, lp in enumerate(me.loops):
    pid = v_part_ids[lp.vertex_index]
    off = i * 4
    if pid <= 0:
        buf[off:off+4] = (0.045, 0.055, 0.080, 1.0)
    else:
        buf[off:off+4] = (0.28, 0.34, 0.44, 1.0)
col_attr.data.foreach_set("color", buf)
me.update()

mat = bpy.data.materials.new("PrevMat")
mat.use_nodes = True
nt = mat.node_tree
bsdf = nt.nodes.get("Principled BSDF")
bsdf.inputs["Roughness"].default_value = 0.34
vc = nt.nodes.new("ShaderNodeVertexColor")
vc.layer_name = "PrevCol"
nt.links.new(vc.outputs["Color"], bsdf.inputs["Base Color"])
me.materials.clear()
me.materials.append(mat)

world = bpy.data.worlds.new("Studio")
bpy.context.scene.world = world
world.use_nodes = True
world.node_tree.nodes["Background"].inputs["Color"].default_value = (0.012, 0.018, 0.030, 1.0)

def add_light(name, loc, target_z, energy, color):
    ld = bpy.data.lights.new(name, type="AREA")
    ld.energy = energy
    ld.color = color
    ld.size = 2.0
    lo = bpy.data.objects.new(name, ld)
    lo.location = loc
    bpy.context.scene.collection.objects.link(lo)
    lo.rotation_euler = (Vector((0, 0, target_z)) - Vector(loc)).to_track_quat("-Z", "Y").to_euler()

add_light("KeyF", (1.4, -2.6, 1.9), 0.9, 65.0, (1.0, 0.97, 0.94))
add_light("FillF", (-1.6, -2.2, 0.8), 0.9, 30.0, (0.58, 0.78, 1.0))
add_light("KeyB", (-1.4, 2.6, 1.9), 0.9, 65.0, (1.0, 0.97, 0.94))
add_light("FillB", (1.6, 2.2, 0.8), 0.9, 30.0, (0.58, 0.78, 1.0))

cam_data = bpy.data.cameras.new("Cam")
cam_data.lens = 50
cam = bpy.data.objects.new("Cam", cam_data)
bpy.context.scene.collection.objects.link(cam)
bpy.context.scene.camera = cam

scene = bpy.context.scene
scene.render.engine = "BLENDER_EEVEE"
scene.render.resolution_x = 512
scene.render.resolution_y = 768
scene.view_settings.view_transform = "Standard"

for name, loc in [
    ("front", (0.0, -3.15, 0.88)),
    ("34", (1.55, -2.70, 0.92)),
    ("back", (0.0, 3.15, 0.88)),
]:
    cam.location = loc
    cam.rotation_euler = (Vector((0.0, 0.0, 0.86)) - cam.location).to_track_quat("-Z", "Y").to_euler()
    scene.render.filepath = os.path.join(OUT_DIR, f"preview_female_{name}.png")
    bpy.ops.render.render(write_still=True)
print("DONE: Female previews saved.")
