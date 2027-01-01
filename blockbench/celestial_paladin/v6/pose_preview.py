import json, math, struct, zlib, sys, os, itertools

BB_PATH = 'blockbench/celestial_paladin/celestial_paladin.bbmodel'
ANIM_PATH = os.environ.get('POSE_ANIM', 'blockbench/celestial_paladin/export/celestial_paladin.animation.json')
OUT_DIR = os.path.join(os.environ.get('TEMP', '.'), 'celestial_pose_preview')
os.makedirs(OUT_DIR, exist_ok=True)

bb = json.load(open(BB_PATH, encoding='utf-8'))
anims = json.load(open(ANIM_PATH, encoding='utf-8'))['animations']

groups = {g['name']: g for g in bb['groups']}
gname = {g['uuid']: g['name'] for g in bb['groups']}

parent_of = {}
cube_bone = {}
def walk(node, parent_name, current_group):
    if isinstance(node, str):
        if current_group is not None:
            cube_bone[node] = current_group
        return
    name = gname.get(node.get('uuid'))
    if name:
        parent_of[name] = parent_name
        parent_name = name
        current_group = name
    for ch in node.get('children', []):
        walk(ch, parent_name, current_group)
for o in bb['outliner']:
    walk(o, None, None)

cubes = []
for e in bb['elements']:
    if e.get('type') != 'cube':
        continue
    bone = cube_bone.get(e['uuid'])
    f = e['from']; t = e['to']; o = e['origin']
    rot = e.get('rotation') or [0, 0, 0]
    corners = [list(p) for p in itertools.product([f[0], t[0]], [f[1], t[1]], [f[2], t[2]])]
    cubes.append({'name': e.get('name', ''), 'bone': bone, 'origin': o, 'rot': rot, 'corners': corners})

FACES = [
    ((0, 0, 0), (0, 1, 0), (1, 1, 0), (1, 0, 0)),
    ((1, 0, 1), (1, 1, 1), (0, 1, 1), (0, 0, 1)),
    ((0, 0, 1), (0, 1, 1), (0, 1, 0), (0, 0, 0)),
    ((1, 0, 0), (1, 1, 0), (1, 1, 1), (1, 0, 1)),
    ((0, 1, 1), (0, 1, 0), (1, 1, 0), (1, 1, 1)),
    ((0, 0, 0), (1, 0, 0), (1, 0, 1), (0, 0, 1)),
]
CORNER_IDX = {}
for i, p in enumerate(itertools.product([0, 1], [0, 1], [0, 1])):
    CORNER_IDX[p] = i
FACES = [[CORNER_IDX[p] for p in face] for face in FACES]

BONE_COLORS = {
    'body': (196, 196, 204), 'head': (232, 232, 236), 'arm_left': (222, 180, 84),
    'arm_right': (222, 180, 84), 'sword': (150, 188, 226), 'wing_left': (206, 220, 232),
    'wing_right': (206, 220, 232), 'cape_front': (120, 160, 130), 'cape_back': (120, 160, 130),
    'leg_left': (170, 150, 130), 'leg_right': (170, 150, 130),
}

def mat_mul(a, b):
    return [[sum(a[i][k] * b[k][j] for k in range(4)) for j in range(4)] for i in range(4)]

def mat_trans(x, y, z):
    return [[1, 0, 0, x], [0, 1, 0, y], [0, 0, 1, z], [0, 0, 0, 1]]

def mat_rot(rx, ry, rz):
    rx, ry, rz = math.radians(rx), math.radians(ry), math.radians(rz)
    cx, sx = math.cos(rx), math.sin(rx)
    cy, sy = math.cos(ry), math.sin(ry)
    cz, sz = math.cos(rz), math.sin(rz)
    Rx = [[1, 0, 0, 0], [0, cx, -sx, 0], [0, sx, cx, 0], [0, 0, 0, 1]]
    Ry = [[cy, 0, sy, 0], [0, 1, 0, 0], [-sy, 0, cy, 0], [0, 0, 0, 1]]
    Rz = [[cz, -sz, 0, 0], [sz, cz, 0, 0], [0, 0, 1, 0], [0, 0, 0, 1]]
    return mat_mul(mat_mul(Rx, Ry), Rz)

def mat_apply(m, p):
    x, y, z = p
    return [m[0][0] * x + m[0][1] * y + m[0][2] * z + m[0][3],
            m[1][0] * x + m[1][1] * y + m[1][2] * z + m[1][3],
            m[2][0] * x + m[2][1] * y + m[2][2] * z + m[2][3]]

def vec_sub(a, b): return [a[i] - b[i] for i in range(3)]
def cross(a, b): return [a[1]*b[2]-a[2]*b[1], a[2]*b[0]-a[0]*b[2], a[0]*b[1]-a[1]*b[0]]
def dot(a, b): return sum(a[i]*b[i] for i in range(3))
def norm(a):
    l = math.sqrt(dot(a, a)) or 1.0
    return [a[i]/l for i in range(3)]

def key_vec(v):
    if isinstance(v, dict):
        v = v.get('vector', v.get('post', [0, 0, 0]))
    if isinstance(v, dict):
        v = [v.get('x', 0), v.get('y', 0), v.get('z', 0)]
    return [float(x) for x in v]

def sample_channel(keys, t):
    if not keys:
        return [0.0, 0.0, 0.0]
    ts = sorted((float(k), key_vec(v)) for k, v in keys.items())
    if t <= ts[0][0]:
        return list(ts[0][1])
    if t >= ts[-1][0]:
        return list(ts[-1][1])
    for i in range(len(ts) - 1):
        t0, v0 = ts[i]; t1, v1 = ts[i + 1]
        if t0 <= t <= t1:
            u = 0.0 if t1 == t0 else (t - t0) / (t1 - t0)
            return [v0[j] + (v1[j] - v0[j]) * u for j in range(3)]
    return [0.0, 0.0, 0.0]

def get_anim_pose(anim_name, t):
    a = anims.get(anim_name, {})
    bones = a.get('bones', {})
    pose = {}
    all_bones = set(groups.keys()) | set(bones.keys())
    for bn in all_bones:
        bd = bones.get(bn, {})
        rot_exp = sample_channel(bd.get('rotation'), t)
        pos_exp = sample_channel(bd.get('position'), t)
        rot_bb = [-rot_exp[0], -rot_exp[1], rot_exp[2]]
        pos_bb = [pos_exp[0], pos_exp[1], pos_exp[2]]
        pose[bn] = (rot_bb, pos_bb)
    return pose

def bone_world_matrices(pose):
    cache = {}
    def calc(bn):
        if bn in cache:
            return cache[bn]
        p = parent_of.get(bn)
        Wp = calc(p) if p else [[1, 0, 0, 0], [0, 1, 0, 0], [0, 0, 1, 0], [0, 0, 0, 1]]
        piv = groups.get(bn, {}).get('origin', [0, 0, 0])
        rot, pos = pose.get(bn, ([0, 0, 0], [0, 0, 0]))
        M = mat_mul(mat_trans(piv[0] + pos[0], piv[1] + pos[1], piv[2] + pos[2]),
                    mat_mul(mat_rot(*rot), mat_trans(-piv[0], -piv[1], -piv[2])))
        W = mat_mul(Wp, M)
        cache[bn] = W
        return W
    for bn in groups:
        calc(bn)
    return cache

def transformed_cubes(pose):
    W = bone_world_matrices(pose)
    out = []
    for c in cubes:
        bn = c['bone']
        Wb = W.get(bn)
        if Wb is None:
            continue
        o = c['origin']
        Rc = mat_rot(*c['rot'])
        pts = []
        for corner in c['corners']:
            rel = [corner[i] - o[i] for i in range(3)]
            r = mat_apply(Rc, rel)
            rest = [r[i] + o[i] for i in range(3)]
            pts.append(mat_apply(Wb, rest))
        out.append({'name': c['name'], 'bone': bn, 'pts': pts})
    return out

def write_png(path, w, h, buf):
    raw = bytearray()
    for y in range(h):
        raw.append(0)
        raw.extend(buf[y*w*3:(y+1)*w*3])
    def chunk(tag, data):
        c = struct.pack('>I', len(data)) + tag + data
        return c + struct.pack('>I', zlib.crc32(tag + data) & 0xffffffff)
    png = b'\x89PNG\r\n\x1a\n'
    png += chunk(b'IHDR', struct.pack('>IIBBBBB', w, h, 8, 2, 0, 0, 0))
    png += chunk(b'IDAT', zlib.compress(bytes(raw), 6))
    png += chunk(b'IEND', b'')
    open(path, 'wb').write(png)

def fill_poly(buf, w, h, pts, color, ox, oy):
    miny = max(0, int(math.floor(min(p[1] for p in pts))))
    maxy = min(h - 1, int(math.ceil(max(p[1] for p in pts))))
    n = len(pts)
    for y in range(miny, maxy + 1):
        yc = y + 0.5
        xs = []
        for i in range(n):
            x1, y1 = pts[i]; x2, y2 = pts[(i + 1) % n]
            if (y1 <= yc < y2) or (y2 <= yc < y1):
                x = x1 + (yc - y1) * (x2 - x1) / (y2 - y1)
                xs.append(x)
        xs.sort()
        for i in range(0, len(xs) - 1, 2):
            xa = max(0, int(math.ceil(xs[i] - 0.5)))
            xb = min(w - 1, int(math.floor(xs[i + 1] - 0.5)))
            for x in range(xa, xb + 1):
                idx = ((oy + y) * w + (ox + x)) * 3
                buf[idx] = color[0]; buf[idx + 1] = color[1]; buf[idx + 2] = color[2]

VIEWS = {
    'front': ((0, 24, -100), (0, 24, 0)),
    'back': ((0, 24, 100), (0, 24, 0)),
    'side': ((100, 24, 0), (0, 24, 0)),
    'oblique': ((62, 42, -82), (0, 23, 0)),
    'oblique_back': ((-60, 40, 76), (0, 23, 0)),
}
LIGHT = norm([-0.4, 0.8, -0.5])

def render_view(tcubes, view, cell, scale, center_world=(0, 24, 0)):
    pos, target = VIEWS[view]
    vdir = norm(vec_sub(target, pos))
    right = norm(cross(vdir, [0, 1, 0]))
    up = cross(right, vdir)
    w = h = cell
    buf = bytearray([250] * (w * h * 3))
    items = []
    for c in tcubes:
        cx = sum(p[0] for p in c['pts']) / 8.0
        cy = sum(p[1] for p in c['pts']) / 8.0
        cz = sum(p[2] for p in c['pts']) / 8.0
        depth = dot([cx - center_world[0], cy - center_world[1], cz - center_world[2]], vdir)
        items.append((depth, c))
    items.sort(key=lambda it: -it[0])
    for depth, c in items:
        base = BONE_COLORS.get(c['bone'], (200, 200, 200))
        for face in FACES:
            fp = [c['pts'][i] for i in face]
            nrm = norm(cross(vec_sub(fp[1], fp[0]), vec_sub(fp[2], fp[1])))
            if dot(nrm, vdir) > 0.02:
                continue
            shade = 0.55 + 0.45 * max(0.0, dot(nrm, LIGHT))
            if dot(nrm, LIGHT) < 0:
                shade = 0.55 + 0.25 * max(0.0, dot(nrm, [-LIGHT[0], -LIGHT[1], -LIGHT[2]]))
            col = (min(255, int(base[0] * shade)), min(255, int(base[1] * shade)), min(255, int(base[2] * shade)))
            pts = []
            for p in fp:
                rel = [p[0] - center_world[0], p[1] - center_world[1], p[2] - center_world[2]]
                sx = w / 2.0 + dot(rel, right) * scale
                sy = h / 2.0 - dot(rel, up) * scale
                pts.append((sx, sy))
            fill_poly(buf, w, h, pts, col, 0, 0)
    return buf

def contact_sheet(anim_name, times, views, cell=320, scale=4.0, name=None):
    cols = len(views); rows = len(times)
    W = cols * cell; H = rows * cell
    mag = bytearray([250] * (W * H * 3))
    for r, t in enumerate(times):
        pose = get_anim_pose(anim_name, t)
        tc = transformed_cubes(pose)
        for ci, view in enumerate(views):
            sub = render_view(tc, view, cell, scale)
            for y in range(cell):
                src = y * cell * 3
                dst = ((r * cell + y) * W + ci * cell) * 3
                mag[dst:dst + cell * 3] = sub[src:src + cell * 3]
    out = os.path.join(OUT_DIR, (name or anim_name) + '.png')
    write_png(out, W, H, mag)
    print('wrote', out, W, H)

if __name__ == '__main__':
    specs = {
        'attack': [0.0, 0.12, 0.24, 0.36, 0.6],
        'whirlwind': [0.0, 0.45, 0.75, 0.95, 1.12, 1.5],
        'thrust': [0.0, 0.42, 0.58, 0.82, 1.1],
        'heavy': [0.0, 0.7, 1.35, 1.55, 1.72, 1.95, 2.4],
    }
    want = sys.argv[1] if len(sys.argv) > 1 else 'all'
    for anim, times in specs.items():
        if want not in ('all', anim):
            continue
        contact_sheet(anim, times, ['front', 'side', 'oblique'])
