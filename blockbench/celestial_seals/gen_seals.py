import json, math, os, struct, zlib

OUT = os.path.dirname(os.path.abspath(__file__))


def hexc(c, a=255):
    c = c.lstrip('#')
    return (int(c[0:2], 16), int(c[2:4], 16), int(c[4:6], 16), a)


def write_png(path, w, h, px):
    raw = bytearray()
    for y in range(h):
        raw.append(0)
        for x in range(w):
            r, g, b, a = px[y][x]
            raw.extend((r, g, b, a))

    def chunk(tag, data):
        c = struct.pack('>I', len(data)) + tag + data
        return c + struct.pack('>I', zlib.crc32(tag + data) & 0xffffffff)

    png = b'\x89PNG\r\n\x1a\n'
    png += chunk(b'IHDR', struct.pack('>IIBBBBB', w, h, 8, 6, 0, 0, 0))
    png += chunk(b'IDAT', zlib.compress(bytes(raw), 9))
    png += chunk(b'IEND', b'')
    open(path, 'wb').write(png)


class Canvas:
    def __init__(self, w, h):
        self.w, self.h = w, h
        self.px = [[(0, 0, 0, 0) for _ in range(w)] for _ in range(h)]

    def set(self, x, y, c):
        if 0 <= x < self.w and 0 <= y < self.h:
            self.px[y][x] = c

    def get(self, x, y):
        if 0 <= x < self.w and 0 <= y < self.h:
            return self.px[y][x]
        return (0, 0, 0, 0)

    def scale_rgb(self, x, y, f):
        r, g, b, a = self.get(x, y)
        if a == 0:
            return
        self.set(x, y, (max(0, min(255, int(r * f))), max(0, min(255, int(g * f))), max(0, min(255, int(b * f))), a))

    def blend(self, x, y, c, t):
        r, g, b, a = self.get(x, y)
        if a == 0:
            self.set(x, y, c)
            return
        self.set(x, y, (int(r + (c[0] - r) * t), int(g + (c[1] - g) * t), int(b + (c[2] - b) * t), a))


def make_patch(light, base, shade, deep, accent=None):
    img = [[None] * 8 for _ in range(8)]
    for y in range(8):
        for x in range(8):
            if y == 0:
                c = light
            elif y == 1:
                c = light if x < 4 else base
            elif y == 6:
                c = shade
            elif y == 7:
                c = deep
            else:
                c = base
                if x == 1:
                    c = light
                elif x == 5:
                    c = shade
                elif x == 3 and y in (3, 4):
                    c = accent if accent is not None else light
            img[y][x] = c
    img[1][0] = deep
    img[1][7] = deep
    img[6][0] = deep
    img[6][7] = deep
    return img


def patch_rect(idx):
    return ((idx % 8) * 8, 32 + (idx // 8) * 8)


def rim_shade(canvas, layers, size=32, strength=0.88, hi=0.18):
    src = [[canvas.px[y][x] for x in range(size)] for y in range(size)]
    for y in range(size):
        for x in range(size):
            if src[y][x][3] == 0:
                continue
            cx, cy = x // 2, y // 2
            l = layers[cy][cx]
            if l == 0:
                continue
            lx, ly = x % 2, y % 2
            edge = False
            top = False
            if lx == 0 and layers[cy][cx - 1] != l:
                edge = True
            if lx == 1 and layers[cy][cx + 1] != l:
                edge = True
            if ly == 0 and layers[cy - 1][cx] != l:
                edge = True
                top = True
            if ly == 1 and layers[cy + 1][cx] != l:
                edge = True
            r, g, b, a = src[y][x]
            if edge:
                if top:
                    r = int(r + (255 - r) * hi)
                    g = int(g + (255 - g) * hi)
                    b = int(b + (255 - b) * hi)
                else:
                    r, g, b = int(r * strength), int(g * strength), int(b * strength)
                canvas.set(x, y, (r, g, b, a))


def build_cubes(layers, y_shift, z_front):
    z_back = 10.0
    zf = [None] + z_front
    cubes = []
    max_l = max(max(row) for row in layers)
    for l in range(1, max_l + 1):
        grid = [[1 if layers[cy][cx] >= l else 0 for cx in range(16)] for cy in range(16)]
        visited = [[False] * 16 for _ in range(16)]
        for cy in range(16):
            for cx in range(16):
                if not grid[cy][cx] or visited[cy][cx]:
                    continue
                x2 = cx
                while x2 + 1 < 16 and grid[cy][x2 + 1] and not visited[cy][x2 + 1]:
                    x2 += 1
                y2 = cy
                while y2 + 1 < 16 and all(grid[y2 + 1][x] and not visited[y2 + 1][x] for x in range(cx, x2 + 1)):
                    y2 += 1
                for yy in range(cy, y2 + 1):
                    for xx in range(cx, x2 + 1):
                        visited[yy][xx] = True
                zb = zf[l]
                zt = z_back if l == 1 else zf[l - 1]
                if l == 1:
                    zt = z_back - 0.02
                    zb = z_front[0]
                y_top = 16.0 - cy + y_shift
                y_bot = 15.0 - y2 + y_shift
                cubes.append({
                    'name': 'L%d_c%d_%d' % (l, cx, cy),
                    'layer': l,
                    'cell': [cx, cy],
                    'from': [float(cx), y_bot, zb],
                    'to': [float(x2 + 1), y_top, zt],
                    'uv_slice': [cx, cy, x2 + 1, y2 + 1],
                })
    return cubes


def finalize_cube_faces(cubes, side_patches):
    for c in cubes:
        l = c['layer']
        cx, cy, cx2, cy2 = c['uv_slice']
        f = c['from']
        t = c['to']
        if l == 1:
            f[2] = 8.0
        faces = {}
        front_uv = [2 * cx, 2 * cy, 2 * cx2, 2 * (cy2 + 1)]
        faces['north'] = {'uv': front_uv, 'texture': '#0'}
        if l == 1:
            back_uv = [32 + 2 * cx, 2 * cy, 32 + 2 * cx2, 2 * (cy2 + 1)]
            faces['south'] = {'uv': back_uv, 'texture': '#0'}
        side_r = patch_rect(side_patches[l][0])
        up_r = patch_rect(side_patches[l][1])
        for face, r in (('east', side_r), ('west', side_r), ('down', side_r), ('up', up_r)):
            faces[face] = {'uv': [r[0], r[1], r[0] + 8, r[1] + 8], 'texture': '#0'}
        c['faces'] = faces
        c.pop('uv_slice', None)
        c.pop('layer', None)
        c.pop('cell', None)
    return cubes


def cell_center(dx, dy):
    return None


# ---------------- Observation Seal (圣辉) ----------------
def gen_observation():
    P = {
        'w_hi': '#FFFFFF', 'w_base': '#FAF7EE', 'w_shade': '#E4DCC8', 'w_deep': '#CFC4A8',
        'iv_hi': '#FFFDF4', 'iv_base': '#F3ECD9', 'iv_shade': '#DCD1B4', 'iv_deep': '#C4B694',
        'pg_hi': '#FFF1C2', 'pg_base': '#ECD79A', 'pg_shade': '#CDAE66', 'pg_deep': '#A98A45',
        'g_hi': '#FFF8D6', 'g_base': '#F6D778', 'g_shade': '#D6A842', 'g_deep': '#A97B28',
        'eye_o': '#7C5A1E', 'eye_w': '#FFFDF2', 'eye_l': '#F4E6BC', 'eye_i': '#FFD45C', 'eye_ih': '#FFE999',
        'eye_p': '#8A5C18', 'eye_g': '#FFFFFF',
    }
    layers = [[0] * 16 for _ in range(16)]
    cat = [[0] * 16 for _ in range(16)]  # 1 eye, 2 ray_v, 3 ray_h
    for cy in range(1, 15):
        for cx in range(16):
            dx = cx - 7.5
            dy = cy - 7.5
            r = math.sqrt((dx / 6.0) ** 2 + (dy / 6.9) ** 2)
            if r > 1.0:
                continue
            if r > 0.84:
                layers[cy][cx] = 1
            elif r > 0.62:
                layers[cy][cx] = 2
            else:
                layers[cy][cx] = 3
    eye_cells = set()
    for cy in (6, 9):
        for cx in range(5, 11):
            eye_cells.add((cx, cy))
    for cy in (7, 8):
        for cx in range(4, 12):
            eye_cells.add((cx, cy))
    ray_v = set()
    for cy in list(range(2, 6)) + list(range(10, 14)):
        for cx in range(6, 10):
            ray_v.add((cx, cy))
    ray_h = set()
    for cy in (7, 8):
        for cx in (2, 3, 12, 13):
            ray_h.add((cx, cy))
    for (cx, cy) in eye_cells:
        layers[cy][cx] = 4
        cat[cy][cx] = 1
    for (cx, cy) in ray_v:
        if layers[cy][cx] != 0:
            layers[cy][cx] = 4
            cat[cy][cx] = 2
    for (cx, cy) in ray_h:
        if layers[cy][cx] != 0:
            layers[cy][cx] = 4
            cat[cy][cx] = 3

    front = Canvas(32, 32)
    eye_rows = [set(range(6, 10)), set(range(4, 12)), set(range(2, 14)), set(range(0, 16)),
                set(range(0, 16)), set(range(2, 14)), set(range(4, 12)), set(range(6, 10))]
    for ty in range(32):
        for tx in range(32):
            cx, cy = tx // 2, ty // 2
            l = layers[cy][cx]
            if l == 0:
                continue
            c = cat[cy][cx]
            dx = (tx + 0.5) - 16.0
            dy = (ty + 0.5) - 16.0
            rr = math.sqrt((dx / 12.0) ** 2 + (dy / 13.8) ** 2)
            ang = math.degrees(math.atan2(dy, dx)) % 45.0
            near_ray = min(ang, 45.0 - ang) < 1.4 and rr > 0.30
            if c == 1:
                ex = tx - 2 * 4
                ey = ty - 2 * 6
                ecol = None
                inmask = ey in range(8) and ex in eye_rows[ey]
                if not inmask:
                    ecol = P['eye_o']
                else:
                    border = False
                    for ddx, ddy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                        nx, ny = ex + ddx, ey + ddy
                        if not (ny in range(8) and nx in eye_rows[ny]):
                            border = True
                    if border:
                        ecol = P['eye_o']
                    else:
                        ix = (ex - 7.5) / 2.9
                        iy = (ey - 3.5) / 2.45
                        ir = math.sqrt(ix * ix + iy * iy)
                        if ir <= 1.0:
                            if ex in (7, 8) and ey in (2, 3, 4, 5):
                                ecol = P['eye_g'] if (ex == 7 and ey == 2) else P['eye_p']
                            elif ir > 0.72:
                                ecol = P['g_shade'] if ey > 3.5 else P['eye_i']
                            else:
                                ecol = P['eye_ih'] if ey <= 3.5 else P['eye_i']
                        else:
                            if ir <= 1.22:
                                ecol = P['g_base']
                            elif ey >= 3 and ex in range(1, 15):
                                ecol = P['eye_l'] if ey >= 4 else P['eye_w']
                            else:
                                ecol = P['eye_w']
                front.set(tx, ty, hexc(ecol))
            elif c == 2:
                col_in = tx % 2
                if cx in (6, 9) and col_in == (0 if cx == 6 else 1):
                    col = P['g_shade']
                elif 7 <= tx // 2 <= 8 and tx in (14, 15, 16, 17):
                    if tx in (15, 16):
                        col = P['g_hi']
                    else:
                        col = P['g_base']
                else:
                    col = P['g_base']
                if (ty % 4 == 0) and tx in (15, 16):
                    col = P['g_shade']
                front.set(tx, ty, hexc(col))
            elif c == 3:
                if ty in (15, 16):
                    col = P['g_hi']
                elif ty in (14, 17):
                    col = P['g_base']
                else:
                    col = P['g_shade']
                if (tx % 4 == 0) and ty in (15, 16):
                    col = P['g_shade']
                front.set(tx, ty, hexc(col))
            elif l == 3:
                if near_ray:
                    col = P['g_shade'] if rr < 0.55 else P['pg_shade']
                else:
                    band = int((dx * dx + dy * dy) ** 0.5 / 2.0) % 2
                    col = P['iv_base'] if band == 0 else P['pg_base']
                front.set(tx, ty, hexc(col))
            elif l == 2:
                if near_ray:
                    col = P['pg_shade']
                else:
                    col = P['iv_hi'] if (dx + dy) < -2.0 else P['iv_base']
                    if (dx - dy) > 6.0 or (dx + dy) > 8.0:
                        col = P['iv_shade']
                    if abs(dx) > 7.0 or (dx * dx + dy * dy) > 41.0:
                        col = P['iv_base'] if (dx + dy) < 4.0 else P['iv_shade']
                front.set(tx, ty, hexc(col))
            else:
                if near_ray:
                    col = P['pg_hi']
                elif dx + dy < -5.0:
                    col = P['w_hi']
                elif dx + dy > 5.0 or dx > 5.0:
                    col = P['w_shade']
                else:
                    col = P['w_base']
                front.set(tx, ty, hexc(col))
    rim_shade(front, layers, 32, 0.86, 0.22)

    back_layers = [[0] * 16 for _ in range(16)]
    for cy in range(16):
        for cx in range(16):
            back_layers[cy][cx] = 1 if layers[cy][cx] > 0 else 0
    back = Canvas(32, 32)
    for ty in range(32):
        for tx in range(32):
            cx, cy = tx // 2, ty // 2
            if layers[cy][cx] == 0:
                continue
            dx = (tx + 0.5) - 16.0
            dy = (ty + 0.5) - 16.0
            rr = math.sqrt((dx / 12.0) ** 2 + (dy / 13.8) ** 2)
            ang = math.degrees(math.atan2(dy, dx)) % 45.0
            near_ray = min(ang, 45.0 - ang) < 1.3 and rr > 0.24
            if rr > 0.86:
                col = P['w_base'] if (dx + dy) < 5.0 else P['w_shade']
            elif rr > 0.68:
                col = P['w_hi'] if near_ray else P['pg_base']
                if (dx + dy) > 8.0:
                    col = P['pg_shade']
            elif rr > 0.44:
                if near_ray:
                    col = P['g_shade']
                elif (dx + dy) < -3.0:
                    col = P['iv_hi']
                else:
                    col = P['iv_base']
                bnd = int(rr * 100) % 7
                if bnd == 0:
                    col = P['pg_base']
            else:
                if near_ray and rr > 0.16:
                    col = P['g_base']
                elif abs(dx) + abs(dy) < 2.8:
                    col = P['g_hi'] if (dx + dy) < 0 else P['g_base']
                elif abs(dx) + abs(dy) < 3.8:
                    col = P['g_shade']
                else:
                    col = P['pg_hi'] if (dx + dy) < 0 else P['pg_base']
            back.set(tx, ty, hexc(col))
    for tx, ty in ((15, 15), (16, 15), (15, 16), (16, 16)):
        back.set(tx, ty, hexc(P['eye_w']))
    rim_shade(back, back_layers, 32, 0.85, 0.2)

    patches = {
        1: (make_patch(hexc(P['w_hi']), hexc(P['w_base']), hexc(P['w_shade']), hexc(P['w_deep'])),
            make_patch(hexc('#FFFFFF'), hexc('#FCFAF4'), hexc('#EDE7D8'), hexc(P['w_shade']))),
        2: (make_patch(hexc(P['iv_hi']), hexc(P['iv_base']), hexc(P['iv_shade']), hexc(P['iv_deep'])),
            make_patch(hexc('#FFFFFF'), hexc(P['iv_hi']), hexc(P['iv_base']), hexc(P['iv_shade']))),
        3: (make_patch(hexc(P['pg_hi']), hexc(P['pg_base']), hexc(P['pg_shade']), hexc(P['pg_deep'])),
            make_patch(hexc('#FFF8DC'), hexc(P['pg_hi']), hexc(P['pg_base']), hexc(P['pg_shade']), hexc(P['g_hi']))),
        4: (make_patch(hexc(P['g_hi']), hexc(P['g_base']), hexc(P['g_shade']), hexc(P['g_deep']), hexc(P['eye_w'])),
            make_patch(hexc('#FFFBEA'), hexc(P['g_hi']), hexc(P['g_base']), hexc(P['g_shade']), hexc(P['eye_g']))),
    }
    side_idx = {1: (0, 1), 2: (2, 3), 3: (4, 5), 4: (6, 7)}
    cubes = build_cubes(layers, 0.0, [8.0, 7.25, 6.5, 6.0])
    finalize_cube_faces(cubes, side_idx)
    return {'name': 'observation_seal', 'resource': 'eye_seal', 'front': front, 'back': back, 'patches': patches, 'cubes': cubes,
            'layers': layers, 'side_idx': side_idx}


# ---------------- Judgment Seal (审判) ----------------
def gen_judgment():
    P = {
        'd_hi': '#B88832', 'd_base': '#8A5E1C', 'd_shade': '#5E3E10', 'd_deep': '#3E290A',
        'r_hi': '#E8B64E', 'r_base': '#C9912B', 'r_shade': '#9A6A1C', 'r_deep': '#6E4A12',
        'b_hi': '#FFD978', 'b_base': '#E7B247', 'b_shade': '#B58227', 'b_deep': '#7E5916',
        'e_hi': '#FFEBA6', 'e_base': '#F4C95F', 'e_shade': '#C08E2E', 'e_deep': '#7A5316',
        'red_hi': '#E8614A', 'red': '#C0392B', 'red_d': '#7A1F16',
    }
    layers = [[0] * 16 for _ in range(16)]
    widths = [2, 4, 6, 8, 10, 12, 12, 14, 12, 12, 10, 8, 6, 4, 2]
    for cy in range(15):
        w = widths[cy]
        x0 = 8 - w // 2
        for k in range(w):
            layers[cy][x0 + k] = 2
    emblem = set()
    for cy in range(2, 13):
        for cx in (7, 8):
            emblem.add((cx, cy))
    for cy in (7, 8):
        for cx in range(5, 11):
            emblem.add((cx, cy))
    for cy in range(6, 10):
        for cx in range(6, 10):
            emblem.add((cx, cy))
    for (cx, cy) in list(emblem):
        if layers[cy][cx] == 0:
            emblem.discard((cx, cy))
    delta = set()
    for (cx, cy) in emblem:
        for ddx, ddy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            nx, ny = cx + ddx, cy + ddy
            if 0 <= nx < 16 and 0 <= ny < 16 and layers[ny][nx] != 0 and (nx, ny) not in emblem:
                delta.add((nx, ny))
    for cy in range(16):
        for cx in range(16):
            if layers[cy][cx] == 0:
                continue
            border = False
            for ddx, ddy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                nx, ny = cx + ddx, cy + ddy
                if not (0 <= nx < 16 and 0 <= ny < 16) or layers[ny][nx] == 0:
                    border = True
            if border:
                layers[cy][cx] = 1
            elif (cx, cy) in emblem:
                layers[cy][cx] = 4
            elif (cx, cy) in delta:
                layers[cy][cx] = 3
            else:
                layers[cy][cx] = 2

    def draw_side(canvas, layers_ref, detail=False):
        for ty in range(32):
            for tx in range(32):
                cx, cy = tx // 2, ty // 2
                l = layers_ref[cy][cx]
                if l == 0:
                    continue
                dx = (tx + 0.5) - 16.0
                dy = (ty + 0.5) - 15.0
                m = abs(dx) + abs(dy)
                if l == 1:
                    col = P['d_hi'] if (dx + dy) < -2 else P['d_base']
                    if (dx + dy) > 8:
                        col = P['d_shade']
                    if detail and m % 6 < 1.2 and m > 10:
                        col = P['d_deep']
                elif l == 2:
                    col = P['r_hi'] if (dx + dy) < -3 else P['r_base']
                    if (dx + dy) > 6:
                        col = P['r_shade']
                    groove = m % 6
                    if groove < 1.3:
                        col = P['d_base'] if detail else P['r_shade']
                    elif groove < 2.4:
                        col = P['r_hi']
                elif l == 3:
                    col = P['b_hi'] if (dx + dy) < 0 else P['b_base']
                    if (dx + dy) > 7:
                        col = P['b_shade']
                    if m % 6 < 1.3:
                        col = P['b_shade']
                else:
                    col = P['e_hi'] if (dx + dy) < -1 else P['e_base']
                    if (dx + dy) > 5:
                        col = P['e_shade']
                    if abs(dx) < 0.9 and abs(dy) < 5.5 and not detail:
                        col = P['e_hi']
                    if m % 6 < 1.2:
                        col = P['e_shade']
                if detail:
                    if abs(dx) + abs(dy * 1.0) < 2.6:
                        col = P['red'] if (dx + dy) < 0 else P['red_d']
                        if abs(dx) < 1.1 and dy < -0.2:
                            col = P['red_hi']
                    elif abs(dy) < 1.1 and abs(dx) > 5.0 and abs(dx) < 6.6:
                        col = P['red_d']
                    elif abs(dx) < 1.1 and abs(dy) > 5.5 and abs(dy) < 7.0:
                        col = P['red_d']
                canvas.set(tx, ty, hexc(col))

    front = Canvas(32, 32)
    draw_side(front, layers, True)
    # crisp highlight core of emblem
    for ty in range(32):
        for tx in range(32):
            cx, cy = tx // 2, ty // 2
            if layers[cy][cx] != 4:
                continue
            if tx in (15, 16) and 5 <= ty <= 25:
                front.set(tx, ty, hexc(P['e_hi']))
            if ty in (15, 16) and 11 <= tx <= 20 and tx not in (15, 16):
                front.set(tx, ty, hexc(P['e_base']))
    rim_shade(front, layers, 32, 0.84, 0.22)
    # red center gem over rim shading
    for ty in range(14, 18):
        for tx in range(14, 18):
            if (tx in (14, 17)) and (ty in (14, 17)):
                continue
            c = P['red']
            if ty == 14 or tx == 14:
                c = P['red_hi']
            if ty == 17 or tx == 17:
                c = P['red_d']
            front.set(tx, ty, hexc(c))
    # red inlay at crossbar tips
    for (tx, ty) in ((11, 15), (11, 16), (20, 15), (20, 16)):
        front.set(tx, ty, hexc(P['red_hi'] if tx == 11 else P['red']))
    for (tx, ty) in ((11, 14), (11, 17), (20, 14), (20, 17)):
        front.set(tx, ty, hexc(P['red_d']))

    back_layers = [[1 if layers[cy][cx] > 0 else 0 for cx in range(16)] for cy in range(16)]
    back = Canvas(32, 32)
    for ty in range(32):
        for tx in range(32):
            cx, cy = tx // 2, ty // 2
            if layers[cy][cx] == 0:
                continue
            dx = (tx + 0.5) - 16.0
            dy = (ty + 0.5) - 15.0
            m = abs(dx) + abs(dy)
            col = P['d_base'] if (dx + dy) < 6 else P['d_shade']
            if m > 15:
                col = P['d_hi'] if (dx + dy) < 0 else P['d_base']
            if abs(dx) < 7.2 and abs(dy) < 1.6:
                col = P['e_base'] if abs(dx) > 1.6 else P['e_hi']
            if abs(dx) < 1.6 and abs(dy) < 9.5:
                col = P['e_base']
            if abs(dx) < 4.0 and abs(dy) < 4.0 and (abs(dx) + abs(dy)) < 6.0:
                col = P['b_base']
                if abs(dx) + abs(dy) < 2.0:
                    col = P['red'] if (dx + dy) < 0 else P['red_d']
            if m % 6 < 1.1 and m > 3:
                col = P['r_shade'] if col.startswith('#d') else P['e_shade']
            back.set(tx, ty, hexc(col))
    rim_shade(back, back_layers, 32, 0.82, 0.2)
    for ty in range(14, 17):
        for tx in range(15, 18):
            if (tx, ty) in ((15, 14), (17, 14), (15, 16), (17, 16)):
                continue
            back.set(tx, ty, hexc(P['red_hi'] if tx == 15 and ty == 15 else P['red_d'] if tx == 17 else P['red']))

    patches = {
        1: (make_patch(hexc(P['d_hi']), hexc(P['d_base']), hexc(P['d_shade']), hexc(P['d_deep'])),
            make_patch(hexc('#C89838'), hexc(P['d_hi']), hexc(P['d_base']), hexc(P['d_shade']), hexc(P['r_base']))),
        2: (make_patch(hexc(P['r_hi']), hexc(P['r_base']), hexc(P['r_shade']), hexc(P['r_deep']), hexc(P['b_hi'])),
            make_patch(hexc(P['b_hi']), hexc(P['r_hi']), hexc(P['r_base']), hexc(P['r_shade']), hexc(P['b_base']))),
        3: (make_patch(hexc(P['b_hi']), hexc(P['b_base']), hexc(P['b_shade']), hexc(P['b_deep']), hexc(P['e_hi'])),
            make_patch(hexc('#FFF4C4'), hexc(P['b_hi']), hexc(P['b_base']), hexc(P['b_shade']), hexc(P['e_base']))),
        4: (make_patch(hexc(P['e_hi']), hexc(P['e_base']), hexc(P['e_shade']), hexc(P['e_deep']), hexc(P['red_hi'])),
            make_patch(hexc('#FFF8D8'), hexc(P['e_hi']), hexc(P['e_base']), hexc(P['e_shade']), hexc(P['red_hi']))),
    }
    side_idx = {1: (0, 1), 2: (2, 3), 3: (4, 5), 4: (6, 7)}
    cubes = build_cubes(layers, -0.5, [8.0, 7.25, 6.5, 6.0])
    finalize_cube_faces(cubes, side_idx)
    return {'name': 'judgment_seal', 'resource': 'judgment_seal', 'front': front, 'back': back, 'patches': patches,
            'cubes': cubes, 'layers': layers, 'side_idx': side_idx}


# ---------------- Redemption Seal (慈悲) ----------------
def gen_redemption():
    P = {
        's_hi': '#F6FAFE', 's_base': '#D3E0EC', 's_shade': '#A3B9CE', 's_deep': '#7590AA', 's_out': '#587590',
        'w_hi': '#FFFFFF', 'w_base': '#E6F2FC', 'w_shade': '#BCD9EF', 'w_deep': '#8FB6D5', 'w_out': '#6A93B3',
        'c_hi': '#FFFFFF', 'c_base': '#E9F7FF', 'c_shade': '#BFE6FC', 'c_deep': '#93C8EA', 'c_out': '#6BA3C8',
    }
    layers = [[0] * 16 for _ in range(16)]
    wing = set()
    left_wing = {
        1: [2, 3], 2: [1, 2, 3, 4], 3: [1, 2, 3, 4], 4: [1, 2, 3], 5: [1, 2, 3],
        6: [1, 2, 3], 7: [2, 3, 4], 8: [2, 3, 4], 9: [2, 3, 4], 10: [3, 4, 5],
        11: [3, 4, 5], 12: [4, 5, 6], 13: [4, 5, 6, 7, 8, 9, 10, 11], 14: [6, 7, 8, 9],
    }
    for cy, cols in left_wing.items():
        for cx in cols:
            wing.add((cx, cy))
            wing.add((15 - cx, cy))
    drop = set()
    for cy in (2, 3):
        drop.add((7, cy)); drop.add((8, cy))
    for cy in (4, 5):
        for cx in range(6, 10):
            drop.add((cx, cy))
    for cy in range(6, 9):
        for cx in range(5, 11):
            drop.add((cx, cy))
    for cy in (9, 10, 11):
        for cx in range(6, 10):
            drop.add((cx, cy))
    for cy in (12,):
        for cx in (7, 8):
            drop.add((cx, cy))
    core = set()
    for cy in (5, 6, 7, 8, 9):
        for cx in range(6, 10):
            core.add((cx, cy))
    for cy in (4, 10):
        core.add((7, cy)); core.add((8, cy))
    core &= drop
    for (cx, cy) in wing:
        layers[cy][cx] = 2
    for (cx, cy) in wing:
        if cx <= 2 or cy <= 2 or cy >= 14:
            layers[cy][cx] = 1
    for (cx, cy) in drop:
        layers[cy][cx] = 3
    for (cx, cy) in core:
        layers[cy][cx] = 4

    def is_drop(cx, cy):
        return (cx, cy) in drop

    def is_wing(cx, cy):
        return (cx, cy) in wing and layers[cy][cx] != 4

    front = Canvas(32, 32)
    for ty in range(32):
        for tx in range(32):
            cx, cy = tx // 2, ty // 2
            l = layers[cy][cx]
            if l == 0:
                continue
            dx = (tx + 0.5) - 16.0
            dy = (ty + 0.5) - 16.0
            if (cx, cy) in drop:
                if (cx, cy) in core:
                    col = P['c_deep'] if (dx + dy) > 7 else P['c_shade']
                    if (dx + dy) <= 2:
                        col = P['c_base'] if (dx + dy) <= -2 else P['c_shade']
                    if abs(dx) < 1.2 and dy < 3.0:
                        col = P['c_hi']
                    if abs(dx) < 2.5 and dy < -4.0:
                        col = P['c_base'] if abs(dx) > 1.2 else P['c_hi']
                    if dy > 5.0:
                        col = P['c_deep']
                else:
                    col = P['s_base']
                    if (dx + dy) < -3:
                        col = P['s_hi']
                    elif (dx + dy) > 5:
                        col = P['s_shade']
                    if abs(dx) > 6:
                        col = P['s_shade'] if dy > 0 else P['s_hi']
                front.set(tx, ty, hexc(col))
            else:
                # wing feathers: concentric arcs around a point below the drop
                fx = tx + 0.5
                fy = ty + 0.5
                dist = math.sqrt((fx - 16.0) ** 2 * 1.15 + (fy - 29.0) ** 2)
                band = int(dist / 2.3) % 3
                if l == 1:
                    col = P['s_hi'] if band == 0 else P['s_base']
                    if band == 2:
                        col = P['s_shade']
                else:
                    col = P['w_hi'] if band == 0 else P['w_base']
                    if band == 2:
                        col = P['w_shade']
                # silver flow lines
                if abs((dist % 4.6) - 0.4) < 0.55:
                    col = P['s_shade'] if l == 2 else P['s_base']
                if abs((dist % 4.6) - 1.6) < 0.45:
                    col = P['w_hi']
                front.set(tx, ty, hexc(col))
    rim_shade(front, layers, 32, 0.84, 0.24)
    # crisp outlines: drop outline & core outline
    for ty in range(32):
        for tx in range(32):
            cx, cy = tx // 2, ty // 2
            if layers[cy][cx] == 0:
                continue
            is_d = (cx, cy) in drop
            is_c = (cx, cy) in core
            if is_d and not is_c:
                border = False
                for ddx, ddy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    nx, ny = cx + ddx, cy + ddy
                    if not is_drop(nx, ny):
                        border = True
                if border and ((tx % 2 == (0 if cx < 8 else 1)) or (ty % 2 == (0 if cy < 8 else 1))):
                    front.set(tx, ty, hexc(P['s_out']))
            if is_c:
                border = False
                for ddx, ddy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    nx, ny = cx + ddx, cy + ddy
                    if not ((nx, ny) in core):
                        border = True
                if border:
                    bx = (tx % 2 == 0) if cx < 8 else (tx % 2 == 1)
                    by = (ty % 2 == 0) if cy < 8 else (ty % 2 == 1)
                    if (bx or by) and not (abs((tx + 0.5) - 16) < 2 and (ty + 0.5) < 18):
                        front.set(tx, ty, hexc(P['c_out']))
    # centered crystal highlight column
    for ty in range(11, 20):
        for tx in (15, 16):
            if layers[ty // 2][tx // 2] == 4:
                front.set(tx, ty, hexc(P['c_hi']))
    for ty in range(10, 23):
        for tx in (14, 17):
            if layers[ty // 2][tx // 2] == 4 and ty % 3 != 0:
                front.set(tx, ty, hexc(P['c_base']))

    back_layers = [[1 if layers[cy][cx] > 0 else 0 for cx in range(16)] for cy in range(16)]
    back = Canvas(32, 32)
    for ty in range(32):
        for tx in range(32):
            cx, cy = tx // 2, ty // 2
            if layers[cy][cx] == 0:
                continue
            dx = (tx + 0.5) - 16.0
            dy = (ty + 0.5) - 16.0
            if (cx, cy) in drop:
                if (cx, cy) in core:
                    col = P['c_shade'] if (dx + dy) < 4 else P['c_deep']
                    if abs(dx) < 1.2 and -4.0 < dy < 3.0:
                        col = P['c_hi']
                else:
                    col = P['s_base'] if (dx + dy) < 2 else P['s_shade']
            else:
                fx, fy = tx + 0.5, ty + 0.5
                dist = math.sqrt((fx - 16.0) ** 2 * 1.15 + (fy - 29.0) ** 2)
                band = int(dist / 2.6) % 3
                col = [P['s_hi'], P['w_base'], P['s_shade']][band]
                if abs((dist % 5.2) - 0.5) < 0.55:
                    col = P['s_deep']
            back.set(tx, ty, hexc(col))
    rim_shade(back, back_layers, 32, 0.82, 0.2)

    patches = {
        1: (make_patch(hexc(P['s_hi']), hexc(P['s_base']), hexc(P['s_shade']), hexc(P['s_deep']), hexc(P['w_hi'])),
            make_patch(hexc('#FFFFFF'), hexc(P['s_hi']), hexc(P['s_base']), hexc(P['s_shade']), hexc(P['w_hi']))),
        2: (make_patch(hexc(P['w_hi']), hexc(P['w_base']), hexc(P['w_shade']), hexc(P['w_deep']), hexc(P['s_hi'])),
            make_patch(hexc('#FFFFFF'), hexc(P['w_hi']), hexc(P['w_base']), hexc(P['w_shade']), hexc(P['s_hi']))),
        3: (make_patch(hexc(P['s_hi']), hexc(P['s_base']), hexc(P['s_shade']), hexc(P['s_out']), hexc(P['c_base'])),
            make_patch(hexc('#FFFFFF'), hexc(P['s_hi']), hexc(P['s_base']), hexc(P['s_shade']), hexc(P['c_base']))),
        4: (make_patch(hexc(P['c_base']), hexc(P['c_shade']), hexc(P['c_deep']), hexc(P['c_out']), hexc(P['c_hi'])),
            make_patch(hexc('#FFFFFF'), hexc(P['c_base']), hexc(P['c_shade']), hexc(P['c_deep']), hexc(P['c_hi']))),
    }
    side_idx = {1: (0, 1), 2: (2, 3), 3: (4, 5), 4: (6, 7)}
    cubes = build_cubes(layers, 0.0, [8.0, 7.25, 6.5, 6.0])
    finalize_cube_faces(cubes, side_idx)
    return {'name': 'redemption_seal', 'resource': 'redemption_seal', 'front': front, 'back': back, 'patches': patches,
            'cubes': cubes, 'layers': layers, 'side_idx': side_idx}


def export_seal(data):
    name = data['name']
    atlas = Canvas(64, 64)
    for ty in range(32):
        for tx in range(32):
            atlas.set(tx, ty, data['front'].get(tx, ty))
            atlas.set(32 + tx, ty, data['back'].get(tx, ty))
    for l, (side, up) in data['patches'].items():
        for idx, patch in (data['side_idx'][l][0], side), (data['side_idx'][l][1], up):
            px, py = patch_rect(idx)
            for y in range(8):
                for x in range(8):
                    atlas.set(px + x, py + y, patch[y][x])
    write_png(os.path.join(OUT, name + '.png'), 64, 64, atlas.px)
    cubes = data['cubes']
    out = {
        'name': name,
        'resource': data['resource'],
        'texture': name + '.png',
        'texture_size': [64, 64],
        'cubes': [{'name': c['name'], 'from': c['from'], 'to': c['to'], 'faces': c['faces']} for c in cubes],
    }
    with open(os.path.join(OUT, name + '.json'), 'w', encoding='utf-8') as f:
        json.dump(out, f, ensure_ascii=False, indent=1)
    xs = [c['from'][0] for c in cubes] + [c['to'][0] for c in cubes]
    ys = [c['from'][1] for c in cubes] + [c['to'][1] for c in cubes]
    zs = [c['from'][2] for c in cubes] + [c['to'][2] for c in cubes]
    counts = {}
    for c in data['layers']:
        pass
    print(name, 'cubes', len(cubes), 'bbox', [min(xs), min(ys), min(zs)], [max(xs), max(ys), max(zs)])


if __name__ == '__main__':
    for gen in (gen_observation, gen_judgment, gen_redemption):
        export_seal(gen())
