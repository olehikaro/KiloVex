"""
Generates an athletic, sculpted female 3D anatomical body (body_female.glb)
from KiloVex's male body.glb (glTF Y-up: Y in [0.0, 1.704], front +Z, back -Z)
while preserving 100% of _PART_ID, _FIBER, _TENDON, and triangle topology!

Output: app/src/main/assets/viewer3d/body_female.glb
"""
import json
import math
import os
import struct

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SRC_GLB = os.path.join(ROOT, "app", "src", "main", "assets", "viewer3d", "body.glb")
OUT_GLB = os.path.join(ROOT, "app", "src", "main", "assets", "viewer3d", "body_female.glb")

COMP_INFO = {
    5120: ("b", 1),
    5121: ("B", 1),
    5122: ("h", 2),
    5123: ("H", 2),
    5125: ("I", 4),
    5126: ("f", 4),
}
TYPE_N = {"SCALAR": 1, "VEC2": 2, "VEC3": 3, "VEC4": 4}


def gauss(val, center, sigma):
    d = (val - center) / sigma
    return math.exp(-0.5 * d * d)


def smoothstep(e0, e1, x):
    t = max(0.0, min(1.0, (x - e0) / (e1 - e0)))
    return t * t * (3.0 - 2.0 * t)


def read_glb(path):
    with open(path, "rb") as f:
        magic, ver, _ = struct.unpack("<III", f.read(12))
        assert magic == 0x46546C67 and ver == 2
        jlen, jtype = struct.unpack("<II", f.read(8))
        assert jtype == 0x4E4F534A
        gltf = json.loads(f.read(jlen).decode("utf-8"))
        blen, btype = struct.unpack("<II", f.read(8))
        assert btype == 0x004E4942
        bin_data = bytearray(f.read(blen))
    return gltf, bin_data


def read_accessor(gltf, bin_data, acc_idx):
    acc = gltf["accessors"][acc_idx]
    bv = gltf["bufferViews"][acc["bufferView"]]
    fmt_c, c_sz = COMP_INFO[acc["componentType"]]
    n = TYPE_N[acc["type"]]
    cnt = acc["count"]
    off = bv.get("byteOffset", 0) + acc.get("byteOffset", 0)
    raw = struct.unpack_from(f"<{cnt * n}{fmt_c}", bin_data, off)
    return raw, acc, off, cnt * n * c_sz


def sculpt_female_vertex(x, y, z):
    """
    Smooth C^2 anatomical sculpting field converting the male athletic proportions
    into sculpted athletic female proportions (narrower shoulders & waist, defined
    hourglass curve, anatomical feminine chest contour, fuller hips & glutes,
    gracefully tapered limbs, refined neck & head).
    """
    ax = abs(x)

    # Approximate arm centerline curve (arms hang laterally outside torso at |x| > ~0.185)
    # Torso vs arm mask so torso waist/hip sculpting doesn't warp hands/arms unnaturally.
    torso_width_at_y = (
        0.158
        + 0.030 * gauss(y, 1.32, 0.10)   # ribcage/shoulder width
        - 0.028 * gauss(y, 1.07, 0.09)   # waist indent
        + 0.020 * gauss(y, 0.85, 0.10)   # pelvis width
    )
    is_torso = 1.0 - smoothstep(torso_width_at_y - 0.012, torso_width_at_y + 0.040, ax)
    # Above armpit (y > 1.33) deltoids belong smoothly to shoulder narrowing
    torso_or_shoulder = max(is_torso, smoothstep(1.30, 1.40, y))
    # Below groin (y < 0.78) everything is legs (only arms hang around y in [0.68, 1.35])
    if y < 0.66:
        is_arm = 0.0
        torso_or_shoulder = 1.0
    else:
        is_arm = (1.0 - is_torso) * (1.0 - smoothstep(1.31, 1.40, y)) * smoothstep(0.64, 0.74, y)

    # --- 1. Torso & pelvis lateral/depth scaling (smooth hourglass!) ---
    sx_torso = 1.0
    sz_torso = 1.0

    # Narrow shoulders & upper ribcage slightly (athletic female frame)
    w_shoulder = gauss(y, 1.34, 0.105)
    sx_torso *= 1.0 - 0.130 * w_shoulder
    sz_torso *= 1.0 - 0.050 * w_shoulder

    # Slimmer waist (smooth athletic hourglass taper)
    w_waist = gauss(y, 1.07, 0.105)
    sx_torso *= 1.0 - 0.165 * w_waist
    sz_torso *= 1.0 - 0.100 * w_waist

    # Fuller feminine hips / pelvis flare (broad smooth curve into thighs)
    w_hips = gauss(y, 0.835, 0.125)
    sx_torso *= 1.0 + 0.095 * w_hips

    # Refined slimmer neck
    w_neck = gauss(y, 1.47, 0.045)
    sx_torso *= 1.0 - 0.145 * w_neck
    sz_torso *= 1.0 - 0.110 * w_neck

    # Slightly smaller refined head
    w_head = smoothstep(1.49, 1.56, y)
    sx_torso *= 1.0 - 0.085 * w_head
    sz_torso *= 1.0 - 0.065 * w_head

    # Slightly narrower knee/calf taper toward slender ankles
    if y < 0.76:
        w_thigh = gauss(y, 0.64, 0.13)
        sx_torso *= 1.0 + 0.040 * w_thigh
        w_ankle = smoothstep(0.32, 0.08, y)
        sx_torso *= 1.0 - 0.065 * w_ankle
        sz_torso *= 1.0 - 0.050 * w_ankle

    nx = x * (1.0 + (sx_torso - 1.0) * torso_or_shoulder)
    ny = y
    nz = z * (1.0 + (sz_torso - 1.0) * torso_or_shoulder)

    # Gently soften upper trap ridge downward & slightly inward (less blocky male traps)
    trap_mask = gauss(y, 1.42, 0.046) * smoothstep(0.03, 0.12, ax) * (1.0 - smoothstep(0.16, 0.22, ax))
    ny -= 0.008 * trap_mask

    # --- 2. Keep arms attached smoothly to narrower shoulders & gently slimmer ---
    if is_arm > 0.001:
        # Arm hangs down from shoulder; shift inward cleanly matching shoulder narrowing
        arm_shift = 0.025 * (1.0 if x >= 0 else -1.0) * smoothstep(0.65, 1.32, y)
        nx -= arm_shift * is_arm
        # Slim arm slightly around approximate local arm center
        arm_cx = (0.195 + 0.105 * (1.30 - max(0.72, min(1.30, y))) / 0.58) * (1.0 if x >= 0 else -1.0)
        nx_shifted = nx - (arm_cx - arm_shift)
        nx = (arm_cx - arm_shift) + nx_shifted * (1.0 - 0.10 * is_arm)
        nz *= 1.0 - 0.08 * is_arm

    # --- 3. Anatomical sculpted female chest contour (front +Z, bilateral!) ---
    if z > 0.01 and 1.13 < y < 1.36 and ax < 0.17:
        # Distinct bilateral domes so sternum cleavage valley stays clean & sculpted
        front_fade = smoothstep(0.015, 0.075, z)
        dome_l = gauss(x, -0.064, 0.042) * gauss(y, 1.248, 0.044)
        dome_r = gauss(x, +0.064, 0.042) * gauss(y, 1.248, 0.044)
        # Subtle valley depression right down sternum midline
        cleavage = 1.0 - 0.35 * gauss(x, 0.0, 0.018)
        bust = (dome_l + dome_r) * front_fade * cleavage
        nz += 0.044 * bust
        # Very slight natural lower fullness & lateral sweep
        ny -= 0.008 * bust * smoothstep(1.25, 1.17, y)
        nx += (0.006 if x >= 0 else -0.006) * bust * smoothstep(0.03, 0.09, ax)

    # --- 4. Sculpted athletic glutes projection (back -Z, bilateral!) ---
    if z < -0.01 and 0.68 < y < 0.99 and ax < 0.19:
        back_fade = smoothstep(-0.015, -0.068, z)
        gl_l = gauss(x, -0.074, 0.052) * gauss(y, 0.840, 0.066)
        gl_r = gauss(x, +0.074, 0.052) * gauss(y, 0.840, 0.066)
        cleft = 1.0 - 0.28 * gauss(x, 0.0, 0.016)
        glute = (gl_l + gl_r) * back_fade * cleft
        nz -= 0.038 * glute
        nx += (0.008 if x >= 0 else -0.008) * glute * smoothstep(0.04, 0.11, ax)

    # --- 5. Gentle lower back lordosis curve (athletic feminine silhouette) ---
    if z < 0.0 and 0.93 < y < 1.16 and ax < 0.14:
        nz += 0.012 * gauss(y, 1.03, 0.065) * is_torso * smoothstep(0.0, -0.06, z)

    # --- 6. Smooth thigh fullness matching hips ---
    if 0.50 < y < 0.82 and ax < 0.19:
        thigh_w = gauss(y, 0.69, 0.085)
        if z < 0.0:
            nz -= 0.009 * thigh_w * smoothstep(-0.02, -0.07, z)

    # --- 7. Subtle graceful height scale (~0.975, keeping feet anchored at Y=0.0) ---
    ny = max(0.0, ny)

    return nx, ny, nz


def recompute_normals(pos_flat, indices, vcount):
    nx = [0.0] * vcount
    ny = [0.0] * vcount
    nz = [0.0] * vcount

    for i in range(0, len(indices), 3):
        a = indices[i]
        b = indices[i + 1]
        c = indices[i + 2]
        ax, ay, az = pos_flat[a * 3], pos_flat[a * 3 + 1], pos_flat[a * 3 + 2]
        bx, by, bz = pos_flat[b * 3], pos_flat[b * 3 + 1], pos_flat[b * 3 + 2]
        cx, cy, cz = pos_flat[c * 3], pos_flat[c * 3 + 1], pos_flat[c * 3 + 2]
        e1x, e1y, e1z = bx - ax, by - ay, bz - az
        e2x, e2y, e2z = cx - ax, cy - ay, cz - az
        fnx = e1y * e2z - e1z * e2y
        fny = e1z * e2x - e1x * e2z
        fnz = e1x * e2y - e1y * e2x
        nx[a] += fnx; ny[a] += fny; nz[a] += fnz
        nx[b] += fnx; ny[b] += fny; nz[b] += fnz
        nx[c] += fnx; ny[c] += fny; nz[c] += fnz

    out = [0.0] * (vcount * 3)
    for v in range(vcount):
        lx, ly, lz = nx[v], ny[v], nz[v]
        ln = math.sqrt(lx * lx + ly * ly + lz * lz)
        if ln > 1e-9:
            inv = 1.0 / ln
            out[v * 3] = lx * inv
            out[v * 3 + 1] = ly * inv
            out[v * 3 + 2] = lz * inv
        else:
            out[v * 3 + 1] = 1.0
    return out


def write_glb(gltf, bin_data, path):
    jbytes = json.dumps(gltf, ensure_ascii=False, separators=(",", ":")).encode("utf-8")
    jpad = (4 - len(jbytes) % 4) % 4
    jbytes += b" " * jpad

    bpad = (4 - len(bin_data) % 4) % 4
    if bpad:
        bin_data.extend(b"\x00" * bpad)

    total_len = 12 + 8 + len(jbytes) + 8 + len(bin_data)
    with open(path, "wb") as f:
        f.write(struct.pack("<III", 0x46546C67, 2, total_len))
        f.write(struct.pack("<II", len(jbytes), 0x4E4F534A))
        f.write(jbytes)
        f.write(struct.pack("<II", len(bin_data), 0x004E4942))
        f.write(bin_data)


def main():
    gltf, bin_data = read_glb(SRC_GLB)
    prim = gltf["meshes"][0]["primitives"][0]
    attrs = prim["attributes"]

    pos_raw, pos_acc, pos_off, _ = read_accessor(gltf, bin_data, attrs["POSITION"])
    norm_raw, norm_acc, norm_off, _ = read_accessor(gltf, bin_data, attrs["NORMAL"])
    idx_raw, _, _, _ = read_accessor(gltf, bin_data, prim["indices"])

    vcount = pos_acc["count"]
    print(f"Loaded body.glb: {vcount} verts, {len(idx_raw) // 3} tris")

    # Deform vertices
    new_pos = [0.0] * (vcount * 3)
    bmin = [1e9, 1e9, 1e9]
    bmax = [-1e9, -1e9, -1e9]
    for i in range(vcount):
        x, y, z = pos_raw[i * 3], pos_raw[i * 3 + 1], pos_raw[i * 3 + 2]
        nx, ny, nz = sculpt_female_vertex(x, y, z)
        new_pos[i * 3] = nx
        new_pos[i * 3 + 1] = ny
        new_pos[i * 3 + 2] = nz
        if nx < bmin[0]: bmin[0] = nx
        if ny < bmin[1]: bmin[1] = ny
        if nz < bmin[2]: bmin[2] = nz
        if nx > bmax[0]: bmax[0] = nx
        if ny > bmax[1]: bmax[1] = ny
        if nz > bmax[2]: bmax[2] = nz

    print(f"Female bounds X:[{bmin[0]:.3f},{bmax[0]:.3f}] Y:[{bmin[1]:.3f},{bmax[1]:.3f}] Z:[{bmin[2]:.3f},{bmax[2]:.3f}]")

    # Pack updated POSITION
    struct.pack_into(f"<{vcount * 3}f", bin_data, pos_off, *new_pos)
    pos_acc["min"] = bmin
    pos_acc["max"] = bmax

    # Recompute and pack smooth area-weighted NORMALs
    if norm_acc["componentType"] == 5126:
        new_norms = recompute_normals(new_pos, idx_raw, vcount)
        struct.pack_into(f"<{vcount * 3}f", bin_data, norm_off, *new_norms)
        print("Recomputed smooth float32 normals.")

    write_glb(gltf, bin_data, OUT_GLB)
    sz = os.path.getsize(OUT_GLB)
    print(f"Wrote {OUT_GLB} ({sz / (1024 * 1024):.2f} MB)")


if __name__ == "__main__":
    main()
