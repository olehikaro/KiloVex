"""
Processes heatsy-app/heatsy-body-model (CC BY-SA 4.0) into an ultra-clean,
de-quantized, static WebGL2-ready GLB with all anatomical vertex attributes
preserved (_PART_ID, _FIBER, _TENDON), plus muscles_ru.json for KiloVex.
"""
import json
import os
import struct

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SRC_GLB = os.path.join(ROOT, "third_party", "heatsy-body-model", "body_superficial.app5m.glb")
SRC_MUSCLES = os.path.join(ROOT, "third_party", "heatsy-body-model", "muscles.json")
OUT_DIR = os.path.join(ROOT, "app", "src", "main", "assets", "viewer3d")
OUT_GLB = os.path.join(OUT_DIR, "body.glb")
OUT_MUSCLES = os.path.join(OUT_DIR, "muscles_ru.json")

os.makedirs(OUT_DIR, exist_ok=True)

# Component type info: (struct_char, byte_size)
COMP_INFO = {
    5120: ("b", 1),  # BYTE
    5121: ("B", 1),  # UNSIGNED_BYTE
    5122: ("h", 2),  # SHORT
    5123: ("H", 2),  # UNSIGNED_SHORT
    5125: ("I", 4),  # UNSIGNED_INT
    5126: ("f", 4),  # FLOAT
}
TYPE_N = {"SCALAR": 1, "VEC2": 2, "VEC3": 3, "VEC4": 4, "MAT4": 16}


def read_glb(path):
    with open(path, "rb") as f:
        magic, version, total_len = struct.unpack("<III", f.read(12))
        assert magic == 0x46546C67 and version == 2, f"Invalid GLB: {hex(magic)} v{version}"
        json_len, json_type = struct.unpack("<II", f.read(8))
        assert json_type == 0x4E4F534A
        gltf = json.loads(f.read(json_len).decode("utf-8"))
        bin_len, bin_type = struct.unpack("<II", f.read(8))
        assert bin_type == 0x004E4942
        bin_data = f.read(bin_len)
    return gltf, bin_data


def read_accessor_bytes(gltf, bin_data, acc_idx):
    acc = gltf["accessors"][acc_idx]
    bv = gltf["bufferViews"][acc["bufferView"]]
    fmt_c, c_sz = COMP_INFO[acc["componentType"]]
    n_comp = TYPE_N[acc["type"]]
    count = acc["count"]
    offset = bv.get("byteOffset", 0) + acc.get("byteOffset", 0)
    stride = bv.get("byteStride", 0) or (c_sz * n_comp)
    item_sz = c_sz * n_comp
    if stride == item_sz:
        return bin_data[offset : offset + count * item_sz], acc
    out = bytearray(count * item_sz)
    for i in range(count):
        src_pos = offset + i * stride
        out[i * item_sz : (i + 1) * item_sz] = bin_data[src_pos : src_pos + item_sz]
    return bytes(out), acc


def pad4(buf: bytearray):
    rem = len(buf) % 4
    if rem:
        buf.extend(b"\x00" * (4 - rem))


def build_clean_glb():
    gltf, bin_data = read_glb(SRC_GLB)
    extras = gltf.get("extras", {})
    pos_unit = extras.get("app_model", {}).get("position_unit_m", 0.0001)
    print(f"Source extras: {extras}")
    print(f"Position unit: {pos_unit} m")

    mesh = gltf["meshes"][0]
    prim = mesh["primitives"][0]
    attrs = prim["attributes"]
    print("Source attributes:", list(attrs.keys()))
    for k, idx in attrs.items():
        a = gltf["accessors"][idx]
        print(f"  {k}: count={a['count']} type={a['type']} comp={a['componentType']} norm={a.get('normalized', False)}")

    # Read and de-quantize POSITION -> FLOAT32 meters
    pos_raw, pos_acc = read_accessor_bytes(gltf, bin_data, attrs["POSITION"])
    vcount = pos_acc["count"]
    fmt_c, _ = COMP_INFO[pos_acc["componentType"]]
    raw_vals = struct.unpack(f"<{vcount * 3}{fmt_c}", pos_raw)
    scale = pos_unit if pos_acc["componentType"] != 5126 else 1.0

    xs = [raw_vals[i * 3] * scale for i in range(vcount)]
    ys = [raw_vals[i * 3 + 1] * scale for i in range(vcount)]
    zs = [raw_vals[i * 3 + 2] * scale for i in range(vcount)]

    min_x, max_x = min(xs), max(xs)
    min_y, max_y = min(ys), max(ys)
    min_z, max_z = min(zs), max(zs)
    cx = 0.5 * (min_x + max_x)
    cz = 0.5 * (min_z + max_z)
    print(f"Raw bounds X:[{min_x:.3f},{max_x:.3f}] Y:[{min_y:.3f},{max_y:.3f}] Z:[{min_z:.3f},{max_z:.3f}]")

    pos_f32 = bytearray(vcount * 12)
    bmin = [1e9, 1e9, 1e9]
    bmax = [-1e9, -1e9, -1e9]
    for i in range(vcount):
        x = xs[i] - cx
        y = ys[i] - min_y
        z = zs[i] - cz
        struct.pack_into("<fff", pos_f32, i * 12, x, y, z)
        if x < bmin[0]: bmin[0] = x
        if y < bmin[1]: bmin[1] = y
        if z < bmin[2]: bmin[2] = z
        if x > bmax[0]: bmax[0] = x
        if y > bmax[1]: bmax[1] = y
        if z > bmax[2]: bmax[2] = z
    print(f"Centered bounds X:[{bmin[0]:.3f},{bmax[0]:.3f}] Y:[{bmin[1]:.3f},{bmax[1]:.3f}] Z:[{bmin[2]:.3f},{bmax[2]:.3f}]")

    # Build clean GLB binary buffer (static, no skins/joints/weights)
    new_bin = bytearray()
    buffer_views = []
    accessors = []

    def push_accessor(raw: bytes, target: int, comp_type: int, acc_type: str, count: int,
                      normalized: bool = False, amin=None, amax=None):
        pad4(new_bin)
        bv_idx = len(buffer_views)
        buffer_views.append({
            "buffer": 0,
            "byteOffset": len(new_bin),
            "byteLength": len(raw),
            "target": target,
        })
        new_bin.extend(raw)
        acc = {
            "bufferView": bv_idx,
            "componentType": comp_type,
            "count": count,
            "type": acc_type,
        }
        if normalized:
            acc["normalized"] = True
        if amin is not None:
            acc["min"] = amin
        if amax is not None:
            acc["max"] = amax
        idx = len(accessors)
        accessors.append(acc)
        return idx

    out_attrs = {}
    out_attrs["POSITION"] = push_accessor(bytes(pos_f32), 34962, 5126, "VEC3", vcount, False, bmin, bmax)

    # Preserve NORMAL cleanly (decode if BYTE/SHORT normalized -> FLOAT32 for widest WebGL2/Blender compatibility)
    if "NORMAL" in attrs:
        n_raw, n_acc = read_accessor_bytes(gltf, bin_data, attrs["NORMAL"])
        nc = n_acc["componentType"]
        if nc == 5126:
            out_attrs["NORMAL"] = push_accessor(n_raw, 34962, 5126, "VEC3", vcount)
        else:
            nf, _ = COMP_INFO[nc]
            div = 127.0 if nc == 5120 else (32767.0 if nc == 5122 else 1.0)
            vals = struct.unpack(f"<{vcount * 3}{nf}", n_raw)
            n_f32 = bytearray(vcount * 12)
            for i in range(vcount):
                nx, ny, nz = vals[i * 3] / div, vals[i * 3 + 1] / div, vals[i * 3 + 2] / div
                l = (nx * nx + ny * ny + nz * nz) ** 0.5 or 1.0
                struct.pack_into("<fff", n_f32, i * 12, nx / l, ny / l, nz / l)
            out_attrs["NORMAL"] = push_accessor(bytes(n_f32), 34962, 5126, "VEC3", vcount)

    # Preserve _PART_ID as FLOAT32 (safe in WebGL2 GLSL attribute float without integer vertex attrib headaches)
    if "_PART_ID" in attrs:
        p_raw, p_acc = read_accessor_bytes(gltf, bin_data, attrs["_PART_ID"])
        pf, _ = COMP_INFO[p_acc["componentType"]]
        vals = struct.unpack(f"<{vcount}{pf}", p_raw)
        p_f32 = struct.pack(f"<{vcount}f", *[float(v) for v in vals])
        out_attrs["_PART_ID"] = push_accessor(p_f32, 34962, 5126, "SCALAR", vcount)
        print(f"  _PART_ID range: min={min(vals)} max={max(vals)} unique={len(set(vals))}")

    # Preserve _FIBER as FLOAT32 VEC3 (normalized muscle fiber direction)
    if "_FIBER" in attrs:
        f_raw, f_acc = read_accessor_bytes(gltf, bin_data, attrs["_FIBER"])
        fc = f_acc["componentType"]
        if fc == 5126:
            out_attrs["_FIBER"] = push_accessor(f_raw, 34962, 5126, "VEC3", vcount)
        else:
            ff, _ = COMP_INFO[fc]
            div = 127.0 if fc == 5120 else (32767.0 if fc == 5122 else 1.0)
            vals = struct.unpack(f"<{vcount * 3}{ff}", f_raw)
            f_f32 = bytearray(vcount * 12)
            for i in range(vcount):
                fx, fy, fz = vals[i * 3] / div, vals[i * 3 + 1] / div, vals[i * 3 + 2] / div
                l = (fx * fx + fy * fy + fz * fz) ** 0.5
                if l > 1e-4:
                    struct.pack_into("<fff", f_f32, i * 12, fx / l, fy / l, fz / l)
                else:
                    struct.pack_into("<fff", f_f32, i * 12, 0.0, 1.0, 0.0)
            out_attrs["_FIBER"] = push_accessor(bytes(f_f32), 34962, 5126, "VEC3", vcount)

    # Preserve _TENDON as FLOAT32 SCALAR in [0..1]
    if "_TENDON" in attrs:
        t_raw, t_acc = read_accessor_bytes(gltf, bin_data, attrs["_TENDON"])
        tc = t_acc["componentType"]
        if tc == 5126:
            out_attrs["_TENDON"] = push_accessor(t_raw, 34962, 5126, "SCALAR", vcount)
        else:
            tf, _ = COMP_INFO[tc]
            div = 255.0 if tc == 5121 else (65535.0 if tc == 5123 else 1.0)
            vals = struct.unpack(f"<{vcount}{tf}", t_raw)
            t_f32 = struct.pack(f"<{vcount}f", *[min(1.0, max(0.0, v / div)) for v in vals])
            out_attrs["_TENDON"] = push_accessor(t_f32, 34962, 5126, "SCALAR", vcount)

    # Indices
    idx_raw, idx_acc = read_accessor_bytes(gltf, bin_data, prim["indices"])
    indices_idx = push_accessor(idx_raw, 34963, idx_acc["componentType"], "SCALAR", idx_acc["count"])
    print(f"Triangles: {idx_acc['count'] // 3}")

    pad4(new_bin)

    out_gltf = {
        "asset": {"version": "2.0", "generator": "KiloVex prepare_body_glb.py (from Heatsy/Z-Anatomy/BodyParts3D CC BY-SA 4.0)"},
        "scene": 0,
        "scenes": [{"nodes": [0]}],
        "nodes": [{"name": "KiloVexBody", "mesh": 0}],
        "materials": [{
            "name": "MuscleBase",
            "pbrMetallicRoughness": {
                "baseColorFactor": [0.22, 0.25, 0.32, 1.0],
                "metallicFactor": 0.15,
                "roughnessFactor": 0.42
            }
        }],
        "meshes": [{
            "name": "KiloVexBodyMesh",
            "primitives": [{
                "attributes": out_attrs,
                "indices": indices_idx,
                "material": 0,
                "mode": 4
            }]
        }],
        "buffers": [{"byteLength": len(new_bin)}],
        "bufferViews": buffer_views,
        "accessors": accessors,
    }

    json_bytes = json.dumps(out_gltf, separators=(",", ":")).encode("utf-8")
    while len(json_bytes) % 4 != 0:
        json_bytes += b" "

    total_len = 12 + 8 + len(json_bytes) + 8 + len(new_bin)
    with open(OUT_GLB, "wb") as f:
        f.write(struct.pack("<III", 0x46546C67, 2, total_len))
        f.write(struct.pack("<II", len(json_bytes), 0x4E4F534A))
        f.write(json_bytes)
        f.write(struct.pack("<II", len(new_bin), 0x004E4942))
        f.write(new_bin)

    print(f"Wrote {OUT_GLB} ({os.path.getsize(OUT_GLB) / (1024*1024):.2f} MB)")


# === Russian muscle vocabulary mapping ===
KILOVEX_GROUPS = [
    "none",        # 0
    "chest",       # 1
    "front_delts", # 2
    "side_delts",  # 3
    "rear_delts",  # 4
    "biceps",      # 5
    "triceps",     # 6
    "forearms",    # 7
    "abs",         # 8
    "traps",       # 9
    "lats",        # 10
    "mid_back",    # 11
    "lower_back",  # 12
    "glutes",      # 13
    "quads",       # 14
    "hamstrings",  # 15
    "calves",      # 16
]

RU_NAME_MAP = {
    "sternocleidomastoid": "Грудино-ключично-сосцевидная",
    "scalenes": "Лестничные мышцы",
    "splenius_capitis": "Ременная мышца головы",
    "splenius_cervicis": "Ременная мышца шеи",
    "levator_scapulae": "Поднимающая лопатку",
    "deltoid_anterior": "Передняя дельта",
    "deltoid_lateral": "Средняя дельта",
    "deltoid_posterior": "Задняя дельта",
    "supraspinatus": "Надостная мышца",
    "infraspinatus": "Подостная мышца",
    "teres_minor": "Малая круглая мышца",
    "subscapularis": "Подлопаточная мышца",
    "pectoralis_major_clavicular": "Большая грудная (верх)",
    "pectoralis_major_sternocostal": "Большая грудная (середина)",
    "pectoralis_major_abdominal": "Большая грудная (низ)",
    "pectoralis_minor": "Малая грудная",
    "serratus_anterior": "Передняя зубчатая",
    "trapezius_upper": "Верх трапеции",
    "trapezius_middle": "Середина трапеции",
    "trapezius_lower": "Низ трапеции",
    "latissimus_dorsi": "Широчайшая мышца спины",
    "teres_major": "Большая круглая мышца",
    "rhomboid_major": "Большая ромбовидная",
    "rhomboid_minor": "Малая ромбовидная",
    "iliocostalis": "Подвздошно-рёберная (разгибатель)",
    "longissimus": "Длиннейшая мышца спины",
    "spinalis": "Остистая мышца спины",
    "erector_spinae": "Разгибатель позвоночника",
    "quadratus_lumborum": "Квадратная поясницы",
    "rectus_abdominis": "Прямая мышца живота",
    "external_oblique": "Наружная косая живота",
    "internal_oblique": "Внутренняя косая живота",
    "transversus_abdominis": "Поперечная живота",
    "gluteus_maximus": "Большая ягодичная",
    "gluteus_medius": "Средняя ягодичная",
    "gluteus_minimus": "Малая ягодичная",
    "tensor_fasciae_latae": "Напрягатель широкой фасции",
    "rectus_femoris": "Прямая мышца бедра",
    "vastus_lateralis": "Латеральная головка квадрицепса",
    "vastus_medialis": "Медиальная головка квадрицепса",
    "vastus_intermedius": "Промежуточная головка квадрицепса",
    "sartorius": "Портняжная мышца",
    "adductor_longus": "Длинная приводящая",
    "adductor_brevis": "Короткая приводящая",
    "adductor_magnus": "Большая приводящая",
    "gracilis": "Тонкая мышца бедра",
    "pectineus": "Гребенчатая мышца",
    "biceps_femoris_long": "Бицепс бедра (длинная)",
    "biceps_femoris_short": "Бицепс бедра (короткая)",
    "semitendinosus": "Полусухожильная мышца",
    "semimembranosus": "Полуперепончатая мышца",
    "gastrocnemius_medial": "Икроножная (медиальная)",
    "gastrocnemius_lateral": "Икроножная (латеральная)",
    "soleus": "Камбаловидная мышца",
    "tibialis_anterior": "Передняя большеберцовая",
    "peroneus_longus": "Длинная малоберцовая",
    "fibularis_longus": "Длинная малоберцовая",
    "biceps_brachii_long": "Бицепс (длинная головка)",
    "biceps_brachii_short": "Бицепс (короткая головка)",
    "brachialis": "Брахиалис (плечевая)",
    "coracobrachialis": "Клювовидно-плечевая",
    "triceps_long": "Трицепс (длинная головка)",
    "triceps_lateral": "Трицепс (латеральная)",
    "triceps_medial": "Трицепс (медиальная)",
    "brachioradialis": "Плечелучевая (предплечье)",
    "flexor_carpi_radialis": "Сгибатель запястья",
    "flexor_carpi_ulnaris": "Локтевой сгибатель запястья",
    "extensor_carpi_radialis_longus": "Разгибатель запястья",
    "extensor_digitorum": "Разгибатель пальцев",
    "pronator_teres_humeral": "Круглый пронатор",
    "pronator_teres_ulnar": "Круглый пронатор",
}


def map_group_id(part_id: str, muscle_id: str, group: str) -> str:
    if part_id == "deltoid_anterior": return "front_delts"
    if part_id == "deltoid_lateral": return "side_delts"
    if part_id == "deltoid_posterior": return "rear_delts"
    if muscle_id in ("supraspinatus", "infraspinatus", "teres_minor"): return "rear_delts"
    if muscle_id == "subscapularis": return "front_delts"
    if muscle_id in ("trapezius",): return "traps"
    if muscle_id in ("latissimus_dorsi", "teres_major"): return "lats"
    if muscle_id in ("rhomboids", "semispinalis", "serratus_posterior_superior", "serratus_posterior_inferior"): return "mid_back"
    if group == "chest": return "chest"
    if group == "neck": return "traps"
    if group == "lower_back": return "lower_back"
    if group == "abs": return "abs"
    if group == "arms_front": return "biceps"
    if group == "arms_back": return "triceps"
    if group in ("forearms", "hands"): return "forearms"
    if group == "glutes": return "glutes"
    if group in ("quads", "hip_flexors", "adductors"): return "quads"
    if group == "hamstrings": return "hamstrings"
    if group in ("calves", "shins"): return "calves"
    if group == "upper_back": return "mid_back"
    return "none"


def build_muscles_ru():
    with open(SRC_MUSCLES, "r", encoding="utf-8") as f:
        data = json.load(f)

    muscles_by_id = {m["id"]: m for m in data["muscles"]}
    parts_out = {}
    for leaf_idx, p in enumerate(data["parts"]):
        pid = p["id"]
        mid = p.get("muscle", pid)
        m = muscles_by_id.get(mid, {})
        orig_group = m.get("group", "")
        kv_group = map_group_id(pid, mid, orig_group)
        kv_idx = KILOVEX_GROUPS.index(kv_group) if kv_group in KILOVEX_GROUPS else 0

        en_name = (p.get("names", {}).get("en", {}).get("primary")
                   or m.get("names", {}).get("en", {}).get("primary")
                   or pid.replace("_", " ").title())
        latin = p.get("latin") or m.get("latin") or ""
        ru_base = RU_NAME_MAP.get(pid) or RU_NAME_MAP.get(mid) or en_name

        for side in (0, 1):
            code = 1 + 2 * leaf_idx + side
            side_ru = "левая" if side == 0 else "правая"
            parts_out[str(code)] = {
                "groupId": kv_group,
                "groupIndex": kv_idx,
                "nameRu": f"{ru_base} ({side_ru})",
                "latin": latin,
                "side": "L" if side == 0 else "R",
            }

    out = {"groups": KILOVEX_GROUPS, "parts": parts_out}
    with open(OUT_MUSCLES, "w", encoding="utf-8") as f:
        json.dump(out, f, ensure_ascii=False, separators=(",", ":"))
    print(f"Wrote {OUT_MUSCLES} ({len(parts_out)} encoded part IDs)")


if __name__ == "__main__":
    build_clean_glb()
    build_muscles_ru()
