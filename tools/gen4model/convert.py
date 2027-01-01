#!/usr/bin/env python3
"""Convert Justin-supplied VTX 2025 MT-09 SP V4 GLB (CC BY-NC-SA) into the
game's compact Gen4 model asset + single texture atlas.

Input is untrusted: this script only parses zip/GLB/PNG data, executes
nothing from the archive. Run it sandboxed, e.g.
  run-sandboxed --input model.zip --input tools/gen4model/convert.py \
      --output /tmp/gen4-out/ -- python3 tools/gen4model/convert.py \
      model.zip /tmp/gen4-out
Outputs: gen4_vtx.bin, gen4_vtx_atlas.png, report.json
"""
import zipfile, json, struct, sys, os, io, math, heapq, collections
import numpy as np
from PIL import Image

# groups
BODY, STEER, FORK, WHEEL_F, SWING, WHEEL_R = range(6)
GROUP_NAMES = ["body", "steer-upper", "fork-lower", "wheel-front",
               "swingarm", "wheel-rear"]
# dominant joint index -> group (joint names in report)
JOINT_GROUP = {
    0: BODY,    # chassis
    7: STEER,   # handlebars
    8: STEER,   # extra_1 (bar-end mirrors)
    11: STEER,  # forks_u
    12: FORK,   # forks_l
    14: WHEEL_F,  # bikedisc_f
    19: STEER, 20: STEER, 21: STEER, 22: STEER, 23: STEER,  # lights/cowl
    24: STEER,  # extra_2 front cowl/screen
    25: STEER,  # misc_a speedo surround
    26: STEER, 28: STEER, 29: STEER, 30: STEER, 31: STEER,
    32: STEER, 33: STEER, 34: STEER,  # dials + digits
    35: BODY, 36: BODY, 37: BODY, 38: BODY,  # tail/brake lights
    39: BODY,   # misc_b exhaust
    42: BODY,   # misc_c
    43: BODY,   # misc_d
    44: BODY, 45: BODY,  # front indicators (static in source rig)
    46: BODY,   # misc_e engine
    47: SWING,  # swingarm
    49: WHEEL_R,  # bikedisc_r
    50: SWING,  # misc_f chain
    58: BODY,   # bodyshell
}
# material index -> (tint rgb, paintMask, emissive, rough, metal, alpha, image or None)
# paintMask: 0 none, 1 primary, 2 secondary, 3 wheel, 5 fork (SP gold/std dark),
# 6 tyre (plain matte black, no texture; shader bypasses atlas for mask 6)
def M(tint, mask=0, emis=0.0, rough=0.6, metal=0.0, alpha=1.0, img=None):
    return (tint, mask, emis, rough, metal, alpha, img)
WHITE = (1, 1, 1)
MAT = {
    0:  M(WHITE, emis=0.9, rough=0.3, img=0),          # dial digits
    1:  M(WHITE, rough=0.35, metal=0.85, img=3),      # front disc
    2:  M(WHITE, rough=0.35, metal=0.85, img=3),      # rear disc
    3:  M((0.75, 0.85, 0.92), rough=0.06, metal=0.1, alpha=0.32),  # glass
    4:  M((0.055, 0.055, 0.06), rough=0.8),           # black
    5:  M(WHITE, rough=0.3, metal=0.4, img=6),        # logo panels
    6:  M((0.04, 0.04, 0.045), rough=0.72),           # black.001
    7:  M(WHITE, mask=1, rough=0.28, metal=0.25),     # PRIMARY paint
    8:  M(WHITE, mask=2, rough=0.32, metal=0.25),     # SECONDARY paint
    9:  M((0.10, 0.10, 0.11), rough=0.3, metal=0.65), # dark metal (tiled tex dropped)
    10: M((0.62, 0.05, 0.07), rough=0.4),             # red
    11: M((0.16, 0.16, 0.16), rough=0.75),            # grey (tiled tex dropped)
    12: M((0.55, 0.58, 0.62), rough=0.32, metal=0.9), # silver_metal
    13: M((0.05, 0.20, 0.55), rough=0.4),             # blue
    14: M(WHITE, emis=1.1, rough=0.25, img=13),       # taillight
    15: M((0.07, 0.075, 0.08), rough=0.65),           # dinghyblack
    16: M((0.05, 0.05, 0.055), rough=0.85),           # plastic_black
    17: M(WHITE, emis=0.55, rough=0.3, img=0),        # dials
    18: M(WHITE, emis=0.9, rough=0.3, img=0),
    19: M(WHITE, emis=0.55, rough=0.3, img=0),
    20: M((0.75, 0.85, 0.92), rough=0.06, alpha=0.30),# glass1 screen
    21: M((0.09, 0.09, 0.10), rough=0.3, metal=0.65), # winglet dark metal
    22: M(WHITE, emis=1.15, rough=0.25, img=17),      # drl
    23: M(WHITE, rough=0.35, metal=0.4, img=6),       # logo
    24: M(WHITE, emis=0.5, rough=0.3, img=19),        # fork reflectors
    25: M((0.05, 0.05, 0.055), rough=0.7),            # black.002
    26: M(WHITE, mask=5, rough=0.28, metal=0.85),     # gold forks (variant)
    27: M((0.10, 0.10, 0.11), rough=0.28, metal=0.65),
    28: M((0.75, 0.85, 0.92), rough=0.06, alpha=0.32),# glass
    29: M((0.45, 0.26, 0.04), rough=0.25, alpha=0.92),# oil sight glass
    30: M((1.0, 0.55, 0.08), emis=0.85, rough=0.3),   # indicators amber
    31: M(WHITE, emis=0.7, rough=0.3, img=25),        # speedo face
    32: M((0.72, 0.55, 0.18), rough=0.35, metal=0.85),# gold.001
    33: M((0.08, 0.08, 0.09), rough=0.45, img=26),    # carbon
    34: M((0.30, 0.22, 0.16), rough=0.55, metal=0.6), # brown/heat
    35: M(WHITE, rough=0.4, img=28),                  # logo2
    36: M((0.09, 0.09, 0.10), rough=0.84),
    37: M((0.10, 0.10, 0.11), rough=0.28, metal=0.65),
    38: M(WHITE, rough=0.55, metal=0.5, img=29),      # radiator
    39: M(WHITE, rough=0.4, metal=0.8, img=31),       # gear/sprocket
    40: M(WHITE, rough=0.45, metal=0.8, img=33),      # chain
    41: M(WHITE, mask=3, rough=0.3, metal=0.6),       # front rim (was orange)
    42: M(WHITE, mask=3, rough=0.32, metal=0.6, img=35),  # rim detail
    43: M((0.035, 0.035, 0.037), mask=6, rough=0.96),  # front tyre: plain matte black, no texture
    44: M(WHITE, mask=3, rough=0.3, metal=0.6),       # rear rim
    45: M((0.035, 0.035, 0.037), mask=6, rough=0.96),  # rear tyre: plain matte black, no texture
}
# atlas tile sizes per image index
TILE = {0: (512, 256), 3: (448, 448), 6: (640, 640), 13: (448, 400),
        17: (640, 360), 19: (384, 384), 25: (448, 240), 26: (128, 128),
        28: (384, 384), 29: (448, 352), 31: (384, 384), 33: (256, 256),
        35: (448, 448)}  # tyre images 36/39 unused since v1.9.1 (plain matte black)
SKIP_MESHES = {115, 117, 119, 121}  # exact duplicate wheel copies
WHEEL_MESH_GROUP = {116: WHEEL_F, 118: WHEEL_F, 120: WHEEL_R, 122: WHEEL_R}
FRONT_CENTRE = np.array([0.0, 0.307, -0.72])
REAR_CENTRE = np.array([0.0, 0.321, 0.72])

CT = {5120: ('b', 1), 5121: ('B', 1), 5122: ('h', 2), 5123: ('H', 2),
      5125: ('I', 4), 5126: ('f', 4)}
NC = {'SCALAR': 1, 'VEC2': 2, 'VEC3': 3, 'VEC4': 4, 'MAT4': 16}
DT = {'b': np.int8, 'B': np.uint8, 'h': np.int16, 'H': np.uint16,
      'I': np.uint32, 'f': np.float32}

def load_glb(zpath):
    z = zipfile.ZipFile(zpath)
    for info in z.infolist():
        n = info.filename
        if n.startswith('/') or '..' in n.split('/'):
            raise ValueError('unsafe zip path ' + n)
    names = [n for n in z.namelist() if n.lower().endswith('.glb')]
    if len(names) != 1:
        raise ValueError('expected one GLB, got %r' % names)
    data = z.read(names[0])
    magic, ver, length = struct.unpack('<III', data[:12])
    if data[:4] != b'glTF' or ver != 2:
        raise ValueError('not GLB v2')
    off, js, binb = 12, None, None
    while off < len(data):
        cl, ct = struct.unpack('<II', data[off:off + 8]); off += 8
        chunk = data[off:off + cl]; off += cl
        if ct == 0x4E4F534A: js = json.loads(chunk)
        elif ct == 0x004E4942: binb = chunk
    return js, binb, names[0], len(data)

class Reader:
    def __init__(self, js, binb):
        self.js, self.binb = js, binb
    def acc(self, i):
        a = self.js['accessors'][i]
        bv = self.js['bufferViews'][a['bufferView']]
        fmt, sz = CT[a['componentType']]
        n = NC[a['type']]
        stride = bv.get('byteStride', sz * n)
        base = bv.get('byteOffset', 0) + a.get('byteOffset', 0)
        raw = np.frombuffer(self.binb, dtype=np.uint8,
                            count=stride * a['count'], offset=base)
        raw = raw.reshape(a['count'], stride)[:, :sz * n]
        return raw.copy().view(DT[fmt]).reshape(a['count'], n)

def pack_atlas(js, binb, used_images):
    size = 2048
    tiles = []
    for img_idx in sorted(used_images):
        w, h = TILE.get(img_idx, (256, 256))
        tiles.append((img_idx, w, h))
    tiles.sort(key=lambda t: -t[2])
    atlas = Image.new('RGBA', (size, size), (255, 255, 255, 255))
    rects = {}
    x = y = shelf_h = 0
    for img_idx, w, h in tiles:
        if x + w > size:
            x = 0; y += shelf_h + 4; shelf_h = 0
        if y + h > size:
            raise ValueError('atlas overflow')
        im_info = js['images'][img_idx]
        bv = js['bufferViews'][im_info['bufferView']]
        raw = binb[bv.get('byteOffset', 0):bv.get('byteOffset', 0) + bv['byteLength']]
        img = Image.open(io.BytesIO(raw)).convert('RGBA').resize((w, h), Image.LANCZOS)
        atlas.paste(img, (x, y))
        rects[img_idx] = (x / size, y / size, w / size, h / size)
        x += w + 4; shelf_h = max(shelf_h, h)
    return atlas, rects

def split_uv_wrap(pos, norm, uv, faces):
    """Split triangles crossing integer UV boundaries (tiling textures)."""
    out_v = [pos, norm, uv]
    verts = list(zip(pos.tolist(), norm.tolist(), uv.tolist()))
    def add_vert(p, n, t):
        verts.append((p, n, t)); return len(verts) - 1
    def clip(poly, axis, val, keep_below):
        if not poly: return poly
        res = []
        for i in range(len(poly)):
            cur, prv = poly[i], poly[i - 1]
            dc = cur[2][axis] - val; dp = prv[2][axis] - val
            cin = dc <= 0 if keep_below else dc >= 0
            pin = dp <= 0 if keep_below else dp >= 0
            if cin != pin:
                t = dp / (dp - dc) if dp != dc else 0.5
                p = [prv[0][k] + (cur[0][k] - prv[0][k]) * t for k in range(3)]
                n = [prv[1][k] + (cur[1][k] - prv[1][k]) * t for k in range(3)]
                u = [prv[2][k] + (cur[2][k] - prv[2][k]) * t for k in range(2)]
                res.append((p, n, u))
            if cin: res.append(cur)
        return res
    new_faces = []
    for f in faces:
        poly = [verts[i] for i in f]
        polys = [poly]
        for axis in (0, 1):
            nxt = []
            for poly in polys:
                vals = [p[2][axis] for p in poly]
                lo, hi = math.floor(min(vals)) + 1, math.ceil(max(vals)) - 1
                if hi < lo or hi - lo > 6:
                    nxt.append(poly); continue
                pieces = [poly]
                for k in range(int(lo), int(hi) + 1):
                    pieces = [q for piece in pieces
                              for q in (clip(piece, axis, k, True),
                                        clip(piece, axis, k, False)) if len(q) >= 3]
                nxt.extend(pieces)
            polys = nxt
        for poly in polys:
            idx = [add_vert(p, n, t) for p, n, t in poly]
            for i in range(1, len(idx) - 1):
                new_faces.append((idx[0], idx[i], idx[i + 1]))
    pos2 = np.array([v[0] for v in verts], dtype=np.float64)
    norm2 = np.array([v[1] for v in verts], dtype=np.float64)
    uv2 = np.array([v[2] for v in verts], dtype=np.float64)
    return pos2, norm2, uv2, new_faces

# ---------------------------------------------------------- decimation
def decimate(pos, norm, uv, faces, target_faces):
    """Quadric edge collapse. Returns (pos, norm, uv, faces)."""
    if len(faces) <= target_faces:
        return pos, norm, uv, faces
    # weld exact duplicates
    key_to_id = {}
    remap = np.zeros(len(pos), dtype=np.int64)
    P, N, U = [], [], []
    for i in range(len(pos)):
        k = (tuple(np.round(pos[i], 5)), tuple(np.round(norm[i], 4)),
             tuple(np.round(uv[i], 5)))
        j = key_to_id.get(k)
        if j is None:
            j = len(P); key_to_id[k] = j
            P.append(pos[i]); N.append(norm[i]); U.append(uv[i])
        remap[i] = j
    P = [p.copy() for p in P]; N = N; U = U
    F = []
    for a, b, c in faces:
        a, b, c = int(remap[a]), int(remap[b]), int(remap[c])
        if a != b and b != c and a != c:
            F.append([a, b, c])
    nv = len(P)
    quad = [np.zeros((4, 4)) for _ in range(nv)]
    vert_faces = [set() for _ in range(nv)]
    face_alive = [True] * len(F)
    for fi, (a, b, c) in enumerate(F):
        for v in (a, b, c): vert_faces[v].add(fi)
        pa, pb, pc = P[a], P[b], P[c]
        n = np.cross(pb - pa, pc - pa)
        area2 = np.linalg.norm(n)
        if area2 < 1e-12: continue
        n = n / area2
        d = -float(np.dot(n, pa))
        plane = np.array([n[0], n[1], n[2], d])
        q = np.outer(plane, plane) * (area2 * 0.5)
        for v in (a, b, c): quad[v] = quad[v] + q
    # boundary vertices: edge used by a single face
    edge_count = collections.Counter()
    for a, b, c in F:
        for e in ((a, b), (b, c), (c, a)):
            edge_count[(min(e), max(e))] += 1
    boundary = [False] * nv
    for (a, b), cnt in edge_count.items():
        if cnt == 1:
            boundary[a] = boundary[b] = True
    alive_v = [True] * nv
    version = [0] * nv
    def collapse_cost(a, b):
        q = quad[a] + quad[b]
        best = None
        for t in (0.0, 0.5, 1.0):
            p = P[a] * (1 - t) + P[b] * t
            v = np.array([p[0], p[1], p[2], 1.0])
            cost = float(v @ q @ v)
            if best is None or cost < best[0]:
                best = (cost, p)
        cost, p = best
        # attribute seam / boundary protection
        duv = float(np.sum((np.array(U[a]) - np.array(U[b])) ** 2))
        dn = float(np.sum((np.array(N[a]) - np.array(N[b])) ** 2))
        cost += duv * 0.002 + dn * 0.0004
        if boundary[a] or boundary[b]:
            cost = cost * 6.0 + 1e-6
        return cost, p
    heap = []
    seen = set()
    for a, b, c in F:
        for e in ((a, b), (b, c), (c, a)):
            e = (min(e), max(e))
            if e not in seen:
                seen.add(e)
                cost, _ = collapse_cost(*e)
                heapq.heappush(heap, (cost, e[0], e[1], 0, 0))
    faces_left = len(F)
    while faces_left > target_faces and heap:
        cost, a, b, va, vb = heapq.heappop(heap)
        if not (alive_v[a] and alive_v[b]):
            continue
        if va != version[a] or vb != version[b]:
            continue
        # keep the vertex with more faces as survivor
        if len(vert_faces[b]) > len(vert_faces[a]):
            a, b = b, a
        _, p = collapse_cost(a, b)
        # normal/uv: area-ish average (survivor weighted)
        P[a] = p
        na = np.array(N[a]) + np.array(N[b])
        ln = np.linalg.norm(na)
        if ln > 1e-9: N[a] = (na / ln).tolist()
        U[a] = ((np.array(U[a]) + np.array(U[b])) * 0.5).tolist()
        quad[a] = quad[a] + quad[b]
        boundary[a] = boundary[a] or boundary[b]
        alive_v[b] = False
        version[a] += 1
        for fi in list(vert_faces[b]):
            if not face_alive[fi]:
                continue
            f = F[fi]
            if a in f:
                face_alive[fi] = False
                faces_left -= 1
                for v in f: vert_faces[v].discard(fi)
            else:
                F[fi] = [a if v == b else v for v in f]
                vert_faces[a].add(fi)
        vert_faces[b] = set()
        # push refreshed edges around a
        nbrs = set()
        for fi in vert_faces[a]:
            if face_alive[fi]:
                for v in F[fi]:
                    if v != a: nbrs.add(v)
        for v in nbrs:
            c2, _ = collapse_cost(a, v)
            heapq.heappush(heap, (c2, a, v, version[a], version[v]))
    # compact
    used = set()
    for fi, f in enumerate(F):
        if face_alive[fi]: used.update(f)
    idmap = {}
    P2, N2, U2 = [], [], []
    for i in range(nv):
        if alive_v[i] and i in used:
            idmap[i] = len(P2)
            P2.append(P[i]); N2.append(N[i]); U2.append(U[i])
    F2 = []
    for fi, f in enumerate(F):
        if face_alive[fi]:
            g = tuple(idmap[v] for v in f)
            if len(set(g)) == 3:
                F2.append(g)
    return (np.array(P2), np.array(N2, dtype=np.float64),
            np.array(U2, dtype=np.float64), F2)

def main():
    zpath, outdir = sys.argv[1], sys.argv[2]
    os.makedirs(outdir, exist_ok=True)
    js, binb, glb_name, glb_len = load_glb(zpath)
    rd = Reader(js, binb)
    joints = js['skins'][0]['joints']
    joint_names = [js['nodes'][j].get('name') for j in joints]
    used_images = set(v[6] for v in MAT.values() if v[6] is not None)
    atlas, rects = pack_atlas(js, binb, used_images)
    atlas.save(os.path.join(outdir, 'gen4_vtx_atlas.png'), optimize=True)

    meshes = []  # dict group, mat, pos, norm, uv(atlas), faces, name
    total_src = 0
    for mi, mesh in enumerate(js['meshes']):
        if mi in SKIP_MESHES:
            continue
        prim = mesh['primitives'][0]
        mat = prim.get('material', 4)
        pos = rd.acc(prim['attributes']['POSITION']).astype(np.float64)
        norm = rd.acc(prim['attributes']['NORMAL']).astype(np.float64)
        uv = rd.acc(prim['attributes']['TEXCOORD_0']).astype(np.float64)
        idx = rd.acc(prim['indices']).reshape(-1).astype(np.int64)
        faces = [tuple(int(x) for x in idx[i:i + 3])
                 for i in range(0, len(idx), 3)]
        total_src += len(faces)
        if mi in WHEEL_MESH_GROUP:
            group = WHEEL_MESH_GROUP[mi]
            centre = FRONT_CENTRE if group == WHEEL_F else REAR_CENTRE
            # wheel meshes are local, centred on axle; keep local, renderer
            # translates to centre and spins. Local axes already x=axle.
            pos = pos.copy()
        else:
            J = rd.acc(prim['attributes']['JOINTS_0'])
            W = rd.acc(prim['attributes']['WEIGHTS_0']).astype(np.float64)
            dom = J[np.arange(len(J)), np.argmax(W, axis=1)]
            joint = int(collections.Counter(dom.tolist()).most_common(1)[0][0])
            group = JOINT_GROUP.get(joint, BODY)
            # model coords -> game coords (+x right, +y up, -z forward)
            pos = np.column_stack([pos[:, 0], pos[:, 1] + 0.507,
                                   (pos[:, 2] + 0.1545) * 0.9828])
            if group == WHEEL_F:
                pos = pos - FRONT_CENTRE
            elif group == WHEEL_R:
                pos = pos - REAR_CENTRE
        tint, mask, emis, rough, metal, alpha, img = MAT.get(mat, MAT[4])
        # Source SP bodywork shells are black/dark materials layered
        # over the GTA PRIMARY panels; without this, factory colourways
        # barely show. Bodyshell panels become primary paint.
        if (mesh.get('name') or '').startswith('bodyshell') and mat in (4, 5, 6, 9, 11, 23):
            tint, mask, img = WHITE, 1, None
            rough, metal = 0.28, 0.25
        if img is not None:
            pos, norm, uv, faces = split_uv_wrap(pos, norm, uv, faces)
            rx, ry, rw, rh = rects[img]
            inset_u, inset_v = 1.5 / 2048, 1.5 / 2048
            uv = np.column_stack([
                rx + inset_u + np.mod(uv[:, 0], 1.0) * (rw - 2 * inset_u),
                ry + inset_v + np.mod(uv[:, 1], 1.0) * (rh - 2 * inset_v)])
        else:
            uv = np.zeros_like(uv) + 0.998  # white atlas corner (bottom-right)
        meshes.append(dict(name=mesh.get('name'), group=group, mat=mat,
                           pos=pos, norm=norm, uv=uv, faces=faces,
                           tint=tint, mask=mask, emis=emis, rough=rough,
                           metal=metal, alpha=alpha))
    print('source tris kept', total_src, 'meshes', len(meshes))

    targets = [58000, 24000, 7600]
    # per-mesh LOD targets, weighted so small detail parts survive
    weights = np.array([max(len(m['faces']), 1) ** 0.78 for m in meshes])
    lod_meshes = []
    current = [(m['pos'], m['norm'], m['uv'], m['faces']) for m in meshes]
    for lod, total in enumerate(targets):
        alloc = np.maximum(24, (weights / weights.sum() * total)).astype(int)
        # never grow, keep tiny meshes whole at LOD0
        out = []
        for i, m in enumerate(meshes):
            src_faces = len(current[i][3])
            tgt = min(src_faces, int(alloc[i]))
            if lod == 0 and len(m['faces']) < 350:
                tgt = src_faces
            p, n, u, f = decimate(current[i][0], current[i][1],
                                  current[i][2], current[i][3], tgt)
            out.append((p, n, u, f))
            print('lod%d %s %d -> %d' % (lod, m['name'], src_faces, len(f)))
        lod_meshes.append(out)
        current = out
        print('LOD%d total tris %d' % (lod, sum(len(o[3]) for o in out)))

    # merge per (group, transparent) per LOD, write binary
    # vertex: pos3 norm3 uv2 tint3 data4(mask,emis,rough,metal) alpha in tint? no:
    # data = mask, emis, rough, metal ; alpha separate via group transparent + tint alpha packed in uv? use 16 floats: +alpha pad
    buf = io.BytesIO()
    buf.write(b'MT09G4V1')
    buf.write(struct.pack('<I', 3))  # lod count
    report = dict(source_glb=glb_name, source_bytes=glb_len,
                  source_tris=int(total_src), joints=joint_names,
                  materials=[m.get('name') for m in js['materials']],
                  lods=[])
    for lod in range(3):
        groups = {}
        for i, m in enumerate(meshes):
            p, n, u, f = lod_meshes[lod][i]
            key = (m['group'], 1 if m['alpha'] < 0.99 else 0)
            g = groups.setdefault(key, dict(verts=[], faces=[], base=0))
            tint = np.tile(np.array(m['tint']), (len(p), 1))
            data = np.tile(np.array([m['mask'], m['emis'], m['rough'],
                                     m['metal'], m['alpha']]), (len(p), 1))
            verts = np.hstack([p, n, u, tint, data]).astype(np.float32)
            g['verts'].append(verts)
            g['faces'].append(np.array(f, dtype=np.int64) + g['base'])
            g['base'] += len(p)
        keys = sorted(groups.keys(), key=lambda k: (k[1], k[0]))
        buf.write(struct.pack('<I', len(keys)))
        lod_info = dict(tris=0, groups={})
        for key in keys:
            g = groups[key]
            verts = np.vstack(g['verts'])
            faces = np.vstack(g['faces']).astype(np.int32)
            buf.write(struct.pack('<BBII', key[0], key[1],
                                  len(verts), len(faces) * 3))
            buf.write(verts.tobytes())
            buf.write(faces.tobytes())
            lod_info['tris'] += int(len(faces))
            lod_info['groups'][GROUP_NAMES[key[0]] +
                               ('-transparent' if key[1] else '')] = int(len(faces))
        report['lods'].append(lod_info)
        print('wrote LOD%d tris %d groups %d' % (lod, lod_info['tris'], len(keys)))
    with open(os.path.join(outdir, 'gen4_vtx.bin'), 'wb') as fh:
        fh.write(buf.getvalue())
    with open(os.path.join(outdir, 'report.json'), 'w') as fh:
        json.dump(report, fh, indent=1)
    print('bin bytes', len(buf.getvalue()))

if __name__ == '__main__':
    main()
