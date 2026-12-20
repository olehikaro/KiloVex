"""
Renders 16 crisp studio 3D anatomical muscle category badges (256x256 PNG)
directly from KiloVex's real Blender body.glb mesh + muscles_ru.json mapping.
Output: app/src/main/res/drawable-nodpi/cat_<category_id>.png
"""
import json
import os
import bpy
from mathutils import Vector

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
GLB = os.path.join(ROOT, "app", "src", "main", "assets", "viewer3d", "body.glb")
MUSCLES_JSON = os.path.join(ROOT, "app", "src", "main", "assets", "viewer3d", "muscles_ru.json")
OUT_DIR = os.path.join(ROOT, "app", "src", "main", "res", "drawable-nodpi")
os.makedirs(OUT_DIR, exist_ok=True)

with open(MUSCLES_JSON, "r", encoding="utf-8") as f:
    mdb = json.load(f)

PART_TO_GROUP = {int(k): v["groupId"] for k, v in mdb["parts"].items()}

# (category_id, target_group_ids, view: 'front'|'back', target_z, ortho_scale)
# After glTF import into Blender Z-up: body spans Z in [0.0, 1.704], front faces -Y, back faces +Y.
BADGES = [
    ("neck",       {"neck"},                                   "front", 1.48, 0.44),
    ("traps",      {"traps"},                                  "back",  1.38, 0.56),
    ("shoulders",  {"front_delts", "side_delts", "rear_delts"},"front", 1.32, 0.62),
    ("chest",      {"chest"},                                  "front", 1.28, 0.56),
    ("lats",       {"lats"},                                   "back",  1.20, 0.64),
    ("mid_back",   {"mid_back"},                               "back",  1.24, 0.60),
    ("lower_back", {"lower_back"},                             "back",  1.06, 0.56),
    ("biceps",     {"biceps"},                                 "front", 1.15, 0.66),
    ("triceps",    {"triceps"},                                "back",  1.15, 0.66),
    ("forearms",   {"forearms"},                               "front", 0.96, 0.72),
    ("abs",        {"abs"},                                    "front", 1.07, 0.58),
    ("glutes",     {"glutes"},                                 "back",  0.84, 0.56),
    ("quads",      {"quads"},                                  "front", 0.66, 0.62),
    ("adductors",  {"adductors"},                              "front", 0.69, 0.56),
    ("hamstrings", {"hamstrings"},                             "back",  0.66, 0.62),
    ("calves",     {"calves"},                                 "back",  0.29, 0.52),
]

bpy.ops.wm.read_factory_settings(use_empty=True)
bpy.ops.import_scene.gltf(filepath=GLB)

mesh_obj = next(o for o in bpy.context.scene.objects if o.type == "MESH")
me = mesh_obj.data

# Extract _PART_ID per vertex safely
part_attr = me.attributes.get("_PART_ID") or me.attributes.get("_part_id")
assert part_attr is not None, f"_PART_ID attribute missing! Found: {[a.name for a in me.attributes]}"
v_part_ids = [int(round(part_attr.data[i].value)) for i in range(len(me.vertices))]

# Create reusable vertex color attribute for crisp per-badge highlighting
col_attr = me.color_attributes.get("BadgeCol")
if col_attr is None:
    col_attr = me.color_attributes.new(name="BadgeCol", type="BYTE_COLOR", domain="CORNER")
emit_attr = me.color_attributes.get("BadgeEmit")
if emit_attr is None:
    emit_attr = me.color_attributes.new(name="BadgeEmit", type="BYTE_COLOR", domain="CORNER")

# Build vertex->loop cache for fast color updates
loop_vidx = [lp.vertex_index for lp in me.loops]
n_loops = len(loop_vidx)
loop_pids = [v_part_ids[vi] for vi in loop_vidx]
loop_pos = [me.vertices[vi].co for vi in loop_vidx]
loop_gids = [PART_TO_GROUP.get(v_part_ids[vi], "none") for vi in loop_vidx]
loop_is_mann = [v_part_ids[vi] <= 0 for vi in loop_vidx]

MID_BACK_PIDS = {51, 52, 27, 28}

# Studio material using BadgeCol + BadgeEmit
mat = bpy.data.materials.new("BadgeMat")
mat.use_nodes = True
nt = mat.node_tree
nt.nodes.clear()
out_n = nt.nodes.new("ShaderNodeOutputMaterial")
bsdf = nt.nodes.new("ShaderNodeBsdfPrincipled")
bsdf.inputs["Roughness"].default_value = 0.34
if "Specular IOR Level" in bsdf.inputs:
    bsdf.inputs["Specular IOR Level"].default_value = 0.58
if "Coat Weight" in bsdf.inputs:
    bsdf.inputs["Coat Weight"].default_value = 0.22
if "Emission Strength" in bsdf.inputs:
    bsdf.inputs["Emission Strength"].default_value = 0.65

vc_base = nt.nodes.new("ShaderNodeVertexColor")
vc_base.layer_name = "BadgeCol"
vc_emit = nt.nodes.new("ShaderNodeVertexColor")
vc_emit.layer_name = "BadgeEmit"

nt.links.new(vc_base.outputs["Color"], bsdf.inputs["Base Color"])
if "Emission Color" in bsdf.inputs:
    nt.links.new(vc_emit.outputs["Color"], bsdf.inputs["Emission Color"])
nt.links.new(bsdf.outputs["BSDF"], out_n.inputs["Surface"])

me.materials.clear()
me.materials.append(mat)

# Dark studio background (#0D121C)
world = bpy.data.worlds.new("BadgeStudio")
bpy.context.scene.world = world
world.use_nodes = True
bg = world.node_tree.nodes.get("Background")
if bg:
    bg.inputs["Color"].default_value = (0.008, 0.012, 0.022, 1.0)
    bg.inputs["Strength"].default_value = 1.0

def add_light(name, loc, target_z, energy, color, size=1.8):
    ld = bpy.data.lights.new(name, type="AREA")
    ld.energy = energy
    ld.color = color
    ld.size = size
    lo = bpy.data.objects.new(name, ld)
    lo.location = loc
    bpy.context.scene.collection.objects.link(lo)
    lo.rotation_euler = (Vector((0.0, 0.0, target_z)) - Vector(loc)).to_track_quat("-Z", "Y").to_euler()
    return lo

# Balanced front + back lights so both camera orientations look heroic
add_light("KeyFront", (1.2, -2.4, 2.0), 1.0, 58.0, (1.0, 0.97, 0.95), 2.2)
add_light("FillFront", (-1.5, -2.0, 0.8), 0.9, 26.0, (0.55, 0.74, 1.0), 2.2)
add_light("KeyBack", (-1.2, 2.4, 2.0), 1.0, 58.0, (1.0, 0.97, 0.95), 2.2)
add_light("FillBack", (1.5, 2.0, 0.8), 0.9, 26.0, (0.55, 0.74, 1.0), 2.2)
add_light("RimTop", (0.0, 0.0, 2.6), 1.2, 42.0, (0.72, 0.86, 1.0), 2.4)

cam_data = bpy.data.cameras.new("BadgeCam")
cam_data.type = "ORTHO"
cam = bpy.data.objects.new("BadgeCam", cam_data)
bpy.context.scene.collection.objects.link(cam)
bpy.context.scene.camera = cam

scene = bpy.context.scene
scene.render.engine = "BLENDER_EEVEE"
scene.render.resolution_x = 256
scene.render.resolution_y = 256
scene.render.image_settings.file_format = "PNG"
scene.render.image_settings.color_mode = "RGB"
scene.view_settings.view_transform = "Standard"
scene.view_settings.look = "None"
scene.view_settings.exposure = 0.0

# Deep satin obsidian-steel idle + saturated electric crimson highlight
COL_MANN = (0.032, 0.040, 0.058, 1.0)
COL_IDLE = (0.105, 0.128, 0.175, 1.0)
COL_HOT  = (0.880, 0.018, 0.065, 1.0)
EMIT_OFF = (0.0, 0.0, 0.0, 1.0)
EMIT_HOT = (0.850, 0.015, 0.055, 1.0)

base_buf = [0.0] * (n_loops * 4)
emit_buf = [0.0] * (n_loops * 4)

for cat_id, target_groups, view, tz, ortho_scale in BADGES:
    for i in range(n_loops):
        off = i * 4
        if cat_id == "mid_back":
            if loop_pids[i] in MID_BACK_PIDS:
                c, e = COL_HOT, EMIT_HOT
            elif loop_is_mann[i]:
                c, e = COL_MANN, EMIT_OFF
            else:
                c, e = COL_IDLE, EMIT_OFF
        elif cat_id == "lower_back":
            p = loop_pos[i]
            if 0.94 <= p.z <= 1.155 and p.y > 0.035 and abs(p.x) <= 0.092 and loop_gids[i] != "glutes":
                c, e = COL_HOT, EMIT_HOT
            elif loop_is_mann[i]:
                c, e = COL_MANN, EMIT_OFF
            else:
                c, e = COL_IDLE, EMIT_OFF
        else:
            if loop_is_mann[i]:
                c, e = COL_MANN, EMIT_OFF
            elif loop_gids[i] in target_groups:
                c, e = COL_HOT, EMIT_HOT
            else:
                c, e = COL_IDLE, EMIT_OFF
        base_buf[off:off+4] = c
        emit_buf[off:off+4] = e

    col_attr.data.foreach_set("color", base_buf)
    emit_attr.data.foreach_set("color", emit_buf)
    me.update()

    cam_data.ortho_scale = ortho_scale
    if view == "front":
        cam.location = (0.06, -2.15, tz + 0.03)
    else:
        cam.location = (-0.06, 2.15, tz + 0.03)
    cam.rotation_euler = (Vector((0.0, 0.0, tz)) - cam.location).to_track_quat("-Z", "Y").to_euler()

    out_path = os.path.join(OUT_DIR, f"cat_{cat_id}.png")
    scene.render.filepath = out_path
    bpy.ops.render.render(write_still=True)
    print(f"Rendered {out_path}")

print("DONE: All 16 3D Blender category badges rendered.")
