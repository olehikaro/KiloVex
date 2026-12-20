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


# === Plain gym-native Russian muscle vocabulary (zero Latin in UI) ===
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
    "adductors",   # 17
    "neck",        # 18
]

# Maps leaf part_id (or muscle_id) -> (plain Russian name, short biomechanical function)
RU_PART_INFO = {
    # Neck
    "sternocleidomastoid": ("Передняя боковая шея", "Наклоняет и поворачивает голову"),
    "scalenus_anterior": ("Глубокие мышцы шеи", "Стабилизирует и наклоняет шею"),
    "scalenus_medius": ("Глубокие мышцы шеи", "Стабилизирует и наклоняет шею"),
    "scalenus_posterior": ("Глубокие мышцы шеи", "Стабилизирует и наклоняет шею"),
    "splenius_capitis": ("Задняя поверхность шеи", "Разгибает шею и держит осанку"),
    "splenius_cervicis": ("Задняя поверхность шеи", "Разгибает и поворачивает шею"),
    "levator_scapulae": ("Мышца между шеей и лопаткой", "Поднимает угол лопатки вверх"),
    "longus_colli": ("Глубокие сгибатели шеи", "Сгибает и стабилизирует шею"),
    "longus_capitis": ("Глубокие сгибатели шеи", "Сгибает голову вперёд"),
    # Shoulders
    "deltoid_anterior": ("Передние дельты", "Поднимает руку вперёд, помогает в жимах"),
    "deltoid_lateral": ("Средние дельты", "Отводит руку в сторону, даёт ширину плеч"),
    "deltoid_posterior": ("Задние дельты", "Отводит руку назад в тягах и махах"),
    "supraspinatus": ("Глубокая мышца плеча", "Запускает подъём руки и держит сустав"),
    "infraspinatus": ("Задняя стабилизирующая плеча", "Вращает плечо наружу, бережёт сустав"),
    "teres_minor": ("Задняя стабилизирующая плеча", "Стабилизирует и вращает плечо наружу"),
    "subscapularis": ("Внутренняя стабилизирующая плеча", "Вращает плечо внутрь и держит сустав"),
    # Chest
    "pectoralis_major_clavicular": ("Верх груди", "Сводит руки вперёд и вверх (наклонные жимы)"),
    "pectoralis_major_sternocostal": ("Середина груди", "Толкает вес вперёд и сводит руки"),
    "pectoralis_major_abdominal": ("Низ груди", "Опускает и сводит руки (брусья, нижний жим)"),
    "pectoralis_minor": ("Глубокая мышца груди", "Тянет лопатку вперёд и вниз"),
    "subclavius": ("Мышца под ключицей", "Стабилизирует ключицу в жимах и тягах"),
    "serratus_anterior": ("Боковая грудь (зубчатая)", "Прижимает лопатку к рёбрам в жимах"),
    "external_intercostals": ("Межрёберные мышцы", "Раскрывают грудную клетку на вдохе"),
    "internal_intercostals": ("Межрёберные мышцы", "Помогают жёсткому выдоху под нагрузкой"),
    "innermost_intercostals": ("Межрёберные мышцы", "Стабилизируют рёбра и корпус"),
    # Upper back
    "trapezius_upper": ("Верх трапеций", "Поднимает плечи вверх (шраги, становая)"),
    "trapezius_middle": ("Середина трапеций", "Сводит лопатки к позвоночнику в тягах"),
    "trapezius_lower": ("Низ трапеций", "Опускает лопатки и держит спину ровной"),
    "latissimus_dorsi": ("Широчайшие спины", "Тянет локоть вниз и к корпусу (подтягивания)"),
    "teres_major": ("Верх широчайших (под мышкой)", "Помогает тянуть локоть к телу и назад"),
    "rhomboid_major": ("Между лопатками (ромбовидные)", "Сводит лопатки в горизонтальных тягах"),
    "rhomboid_minor": ("Между лопатками (ромбовидные)", "Сводит и прижимает лопатки к спине"),
    "serratus_posterior_superior": ("Глубокий верх спины", "Стабилизирует верх грудной клетки"),
    "serratus_posterior_inferior": ("Глубокий низ грудной спины", "Стабилизирует низ рёбер в тягах"),
    "semispinalis": ("Глубокие мышцы спины", "Разгибают верх спины и шею"),
    # Lower back
    "iliocostalis": ("Поясница (столбы спины)", "Держит спину прямой в приседе и тяге"),
    "longissimus": ("Поясница (разгибатели)", "Разгибает корпус и держит нейтральную спину"),
    "spinalis": ("Вдоль позвоночника", "Стабилизирует позвоночник под весом"),
    "multifidus": ("Глубокая стабилизация поясницы", "Фиксирует позвонки от скручивания"),
    "rotatores": ("Глубокая стабилизация поясницы", "Держат позвонки при поворотах"),
    "quadratus_lumborum": ("Боковая поясница", "Стабилизирует таз и поясницу сбоку"),
    # Abs & core
    "rectus_abdominis": ("Прямой пресс (кубики)", "Сгибает корпус и держит напряжение кора"),
    "external_oblique": ("Косые мышцы живота", "Скручивают корпус и гасят наклон в сторону"),
    "internal_oblique": ("Глубокие косые живота", "Поворачивают корпус и держат кор жёстким"),
    "transversus_abdominis": ("Глубокий пресс (корсет)", "Стягивает живот и держит внутрибрюшное давление"),
    # Hip flexors
    "psoas_major": ("Сгибатель бедра (подвздошно-поясничная)", "Поднимает колено к груди"),
    "iliacus": ("Сгибатель бедра", "Поднимает бедро вперёд при ходьбе и беге"),
    "sartorius": ("Передняя диагональная мышца бедра", "Сгибает бедро и помогает в выпадах"),
    # Glutes
    "gluteus_maximus": ("Большая ягодичная", "Мощно разгибает таз в приседе, тяге и мостике"),
    "gluteus_medius": ("Верх/бок ягодиц", "Отводит бедро и не даёт колену заваливаться"),
    "gluteus_minimus": ("Бок ягодиц (глубокая)", "Стабилизирует таз в приседе и выпадах"),
    "tensor_fasciae_latae": ("Боковая мышца бедра", "Стабилизирует таз и колено снаружи"),
    "piriformis": ("Глубокая мышца ягодицы", "Вращает бедро наружу и держит таз"),
    "gemellus_superior": ("Глубокие мышцы ягодиц", "Стабилизируют тазобедренный сустав"),
    "obturator_internus": ("Глубокие мышцы ягодиц", "Вращают и фиксируют бедро в суставе"),
    "gemellus_inferior": ("Глубокие мышцы ягодиц", "Стабилизируют тазобедренный сустав"),
    "obturator_externus": ("Глубокие мышцы ягодиц", "Держат головку бедра в суставе"),
    "quadratus_femoris": ("Глубокие мышцы ягодиц", "Помогают вращать бедро наружу"),
    # Quads
    "rectus_femoris": ("Прямая мышца квадрицепса", "Разгибает колено и сгибает бедро (центр)"),
    "vastus_lateralis": ("Внешняя часть квадрицепса", "Разгибает колено, даёт ширину бедра"),
    "vastus_medialis": ("Внутренняя капля квадрицепса", "Разгибает и стабилизирует колено снизу"),
    "vastus_intermedius": ("Глубокая часть квадрицепса", "Разгибает колено в приседе и жиме ногами"),
    # Adductors (Inner thigh)
    "adductor_longus": ("Внутренняя часть бедра", "Сводит бедро к центру и стабилизирует присед"),
    "adductor_brevis": ("Внутренняя часть бедра", "Сводит ноги в тренажёре и глубоком приседе"),
    "adductor_magnus": ("Внутренняя часть бедра (крупная)", "Сводит бедро и мощно помогает вставать из приседа"),
    "gracilis": ("Внутренняя линия бедра", "Сводит бедро и слегка сгибает колено"),
    "pectineus": ("Верх внутренней части бедра", "Сводит и слегка поднимает бедро"),
    # Hamstrings
    "biceps_femoris_long": ("Внешний бицепс бедра", "Разгибает таз в тягах и сгибает колено"),
    "biceps_femoris_short": ("Внешний бицепс бедра (короткий)", "Сгибает колено в тренажёрах"),
    "semitendinosus": ("Внутренняя задняя часть бедра", "Сгибает колено и помогает в румынской тяге"),
    "semimembranosus": ("Внутренняя задняя часть бедра", "Мощно разгибает таз и сгибает колено"),
    # Calves & shins
    "gastrocnemius_medial": ("Внутренняя часть икры", "Поднимает на носок с прямыми ногами"),
    "gastrocnemius_lateral": ("Внешняя часть икры", "Поднимает на носок с прямыми ногами"),
    "soleus": ("Нижняя часть икры (камбаловидная)", "Работает в подъёмах на носки сидя"),
    "plantaris": ("Глубокая мышца голени", "Помогает сгибать стопу и колено"),
    "popliteus": ("Мышца под коленом", "Стабилизирует коленный сустав сзади"),
    "tibialis_posterior": ("Глубокая мышца голени", "Держит свод стопы и стабилизирует голеностоп"),
    "flexor_digitorum_longus": ("Глубокая мышца голени", "Помогает толкаться стопой от пола"),
    "flexor_hallucis_longus": ("Глубокая мышца голени", "Помогает мощно отталкиваться большим пальцем"),
    "tibialis_anterior": ("Передняя часть голени", "Тянет носок на себя и стабилизирует шаг"),
    "extensor_digitorum_longus": ("Передняя часть голени", "Поднимает стопу и пальцы вверх"),
    "extensor_hallucis_longus": ("Передняя часть голени", "Поднимает стопу вверх"),
    "fibularis_longus": ("Боковая часть голени", "Удерживает голеностоп от подворота"),
    "fibularis_brevis": ("Боковая часть голени", "Стабилизирует стопу снаружи"),
    "fibularis_tertius": ("Боковая часть голени", "Стабилизирует голеностоп"),
    # Biceps & front arm
    "biceps_brachii_long": ("Длинная головка бицепса", "Сгибает руку и формирует пик бицепса"),
    "biceps_brachii_short": ("Короткая головка бицепса", "Сгибает руку и даёт объём спереди"),
    "brachialis": ("Нижний бицепс (брахиалис)", "Мощно сгибает локоть, выталкивает бицепс вверх"),
    "coracobrachialis": ("Внутренний верх руки", "Приводит плечо к телу в жимах и сведениях"),
    # Triceps
    "triceps_long": ("Длинная головка трицепса", "Разгибает локоть, лучше всего тянется над головой"),
    "triceps_lateral": ("Внешняя головка трицепса", "Разгибает локоть, даёт подкову сбоку"),
    "triceps_medial": ("Внутренняя головка трицепса", "Дожимает локоть в конце каждого жима"),
    "anconeus": ("Мышца у локтя", "Помогает разгибать и стабилизировать локоть"),
    # Forearms & hands
    "brachioradialis": ("Верх предплечья", "Сгибает руку нейтральным хватом (молотки)"),
    "pronator_teres_humeral": ("Внутреннее предплечье", "Вращает кисть ладонью вниз"),
    "pronator_teres_ulnar": ("Внутреннее предплечье", "Вращает кисть ладонью вниз"),
    "flexor_carpi_radialis": ("Сгибатель запястья", "Укрепляет хват и сгибает кисть"),
    "palmaris_longus": ("Внутреннее предплечье", "Помогает жёсткому хвату штанги"),
    "flexor_carpi_ulnaris_humeral": ("Сгибатель запястья", "Держит жёсткий хват в тягах"),
    "flexor_carpi_ulnaris_ulnar": ("Сгибатель запястья", "Держит жёсткий хват в тягах"),
    "flexor_digitorum_superficialis_humeroulnar": ("Сгибатели пальцев", "Отвечают за силу хвата"),
    "flexor_digitorum_superficialis_radial": ("Сгибатели пальцев", "Отвечают за силу хвата"),
    "flexor_digitorum_profundus": ("Глубокие сгибатели пальцев", "Держат гриф и гантели на тяжёлых подходах"),
    "flexor_pollicis_longus": ("Мышца хвата (большой палец)", "Фиксирует замок хвата на грифе"),
    "pronator_quadratus": ("Глубокое запястье", "Стабилизирует предплечье у кисти"),
    "extensor_carpi_radialis_longus": ("Тыльная часть предплечья", "Держит кисть ровной в жимах"),
    "extensor_carpi_radialis_brevis": ("Тыльная часть предплечья", "Стабилизирует запястье"),
    "extensor_digitorum": ("Внешняя часть предплечья", "Разгибает пальцы и укрепляет баланс хвата"),
    "extensor_digiti_minimi": ("Внешняя часть предплечья", "Помогает разгибанию пальцев"),
    "extensor_carpi_ulnaris_humeral": ("Внешняя часть предплечья", "Фиксирует запястье от завала"),
    "extensor_carpi_ulnaris_ulnar": ("Внешняя часть предплечья", "Фиксирует запястье от завала"),
    "supinator": ("Глубокая мышца предплечья", "Разворачивает кисть ладонью вверх"),
    "abductor_pollicis_longus": ("Внешняя часть предплечья", "Фиксирует большой палец"),
    "extensor_pollicis_brevis": ("Тыльная часть предплечья", "Стабилизирует кисть"),
    "extensor_pollicis_longus": ("Тыльная часть предплечья", "Стабилизирует кисть"),
    "extensor_indicis": ("Тыльная часть предплечья", "Помогает разгибать кисть и пальцы"),
    "thenar_muscles": ("Мышцы ладони", "Помогают сжимать гриф"),
    "hypothenar_muscles": ("Мышцы ладони", "Помогают сжимать гриф"),
    "hand_interossei": ("Мелкие мышцы кисти", "Держат хват и баланс пальцев"),
}


def map_group_id(part_id: str, muscle_id: str, group: str) -> str:
    if part_id == "deltoid_anterior": return "front_delts"
    if part_id == "deltoid_lateral": return "side_delts"
    if part_id == "deltoid_posterior": return "rear_delts"
    if muscle_id in ("supraspinatus", "infraspinatus", "teres_minor"): return "rear_delts"
    if muscle_id == "subscapularis": return "front_delts"
    if muscle_id == "trapezius": return "traps"
    if part_id == "levator_scapulae": return "traps"
    if muscle_id in ("latissimus_dorsi", "teres_major"): return "lats"
    if muscle_id in ("rhomboids", "semispinalis", "serratus_posterior_superior", "serratus_posterior_inferior"): return "mid_back"
    if group == "chest": return "chest"
    if group == "neck": return "neck"
    if group == "lower_back": return "lower_back"
    if group == "abs": return "abs"
    if group == "arms_front": return "biceps"
    if group == "arms_back": return "triceps"
    if group in ("forearms", "hands"): return "forearms"
    if group == "glutes": return "glutes"
    if group == "adductors": return "adductors"
    if group in ("quads", "hip_flexors"): return "quads"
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

        ru_name, func_ru = RU_PART_INFO.get(
            pid,
            RU_PART_INFO.get(mid, ("Мышца тела", "Участвует в движении и стабилизации"))
        )
        pair_id = leaf_idx + 1  # 1..119, symmetric L+R pair

        for side in (0, 1):
            code = 1 + 2 * leaf_idx + side
            parts_out[str(code)] = {
                "groupId": kv_group,
                "groupIndex": kv_idx,
                "pairId": pair_id,
                "nameRu": ru_name,
                "funcRu": func_ru,
                "side": "L" if side == 0 else "R",
            }

    out = {"groups": KILOVEX_GROUPS, "parts": parts_out}
    with open(OUT_MUSCLES, "w", encoding="utf-8") as f:
        json.dump(out, f, ensure_ascii=False, separators=(",", ":"))
    print(f"Wrote {OUT_MUSCLES} ({len(parts_out)} encoded part IDs, {len(KILOVEX_GROUPS)} groups)")


if __name__ == "__main__":
    build_clean_glb()
    build_muscles_ru()
