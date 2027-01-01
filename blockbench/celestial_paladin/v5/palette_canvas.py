import zlib, struct, math

# ---- Palette (crisp, deliberate pixel-art tones) ----
WH0 = (255, 253, 245); WH1 = (250, 247, 236); WH2 = (238, 234, 222)
WH3 = (214, 211, 202); WH4 = (182, 184, 190); WH5 = (146, 152, 164)
CW0 = (255, 255, 255); CW1 = (246, 249, 250); CW2 = (228, 235, 240)
CW3 = (202, 214, 224); CW4 = (168, 184, 198); CW5 = (132, 148, 168)
GD0 = (78, 46, 14); GD1 = (122, 74, 18); GD2 = (166, 108, 28)
G3 = (210, 150, 44); G4 = (236, 184, 66); G5 = (255, 222, 126); G6 = (255, 246, 196)
DM0 = (24, 27, 34); DM1 = (44, 48, 58); DM2 = (72, 78, 92); DM3 = (108, 116, 132)
BR0 = (36, 26, 22); BR1 = (62, 44, 34); BR2 = (94, 68, 50)
E0 = (255, 252, 224); E1 = (255, 236, 150); EY = (255, 176, 44); EO = (214, 116, 20)
GE0 = (255, 248, 210); GE1 = (255, 214, 104); GE2 = (255, 158, 36); GE3 = (204, 94, 18); GE4 = (120, 52, 12)
F0 = (255, 254, 248); F1 = (244, 242, 232); F2 = (228, 226, 214); F3 = (206, 207, 200); F4 = (176, 182, 188)
PG0 = (255, 242, 196); PG1 = (238, 212, 142); PG2 = (198, 164, 96); PG3 = (148, 112, 54)

TRANSPARENT = (0, 0, 0, 0)


def A(c):
    return (c[0], c[1], c[2], 255)


class R:
    def __init__(self, w, h, bg=None):
        self.w = w
        self.h = h
        self.d = [[A(bg) if bg is not None else TRANSPARENT for _ in range(w)] for _ in range(h)]

    def px(self, x, y, c):
        if 0 <= x < self.w and 0 <= y < self.h:
            self.d[y][x] = (c[0], c[1], c[2], 255) if len(c) == 3 else c

    def clear(self, x, y, w=1, h=1):
        for yy in range(y, y + h):
            for xx in range(x, x + w):
                if 0 <= xx < self.w and 0 <= yy < self.h:
                    self.d[yy][xx] = TRANSPARENT

    def get(self, x, y):
        return self.d[y][x]

    def rect(self, x, y, w, h, c):
        for yy in range(y, y + h):
            for xx in range(x, x + w):
                self.px(xx, yy, c)

    def hline(self, x, y, w, c):
        for xx in range(x, x + w):
            self.px(xx, y, c)

    def vline(self, x, y, h, c):
        for yy in range(y, y + h):
            self.px(x, yy, c)

    def frame(self, c, t=1):
        self.rect(0, 0, self.w, t, c); self.rect(0, self.h - t, self.w, t, c)
        self.rect(0, 0, t, self.h, c); self.rect(self.w - t, 0, t, self.h, c)

    def inner_frame(self, x, y, w, h, c, t=1):
        for i in range(t):
            self.hline(x + i, y + i, w - 2 * i, c)
            self.hline(x + i, y + h - 1 - i, w - 2 * i, c)
            self.vline(x + i, y + i, h - 2 * i, c)
            self.vline(x + w - 1 - i, y + i, h - 2 * i, c)

    def line(self, x0, y0, x1, y1, c, thick=1):
        dx = abs(x1 - x0); dy = abs(y1 - y0)
        sx = 1 if x0 < x1 else -1; sy = 1 if y0 < y1 else -1
        err = dx - dy
        while True:
            self.rect(x0, y0, thick, thick, c)
            if x0 == x1 and y0 == y1:
                break
            e2 = 2 * err
            if e2 > -dy:
                err -= dy; x0 += sx
            if e2 < dx:
                err += dx; y0 += sy

    def diamond(self, cx, cy, rx, ry, c, edge=None, hi=None, hi_off=0.55):
        for yy in range(int(math.floor(cy - ry - 1)), int(math.ceil(cy + ry + 2))):
            for xx in range(int(math.floor(cx - rx - 1)), int(math.ceil(cx + rx + 2))):
                dd = abs(xx - cx) / rx + abs(yy - cy) / ry
                if dd <= 1.0:
                    col = c
                    if edge is not None and dd > 0.72:
                        col = edge
                    if hi is not None and dd <= 0.72 and (xx - cx) + (yy - cy) <= -hi_off * min(rx, ry):
                        col = hi
                    self.px(xx, yy, col)

    def mirror_x(self):
        for y in range(self.h):
            for x in range(self.w // 2):
                self.d[y][self.w - 1 - x] = self.d[y][x]

    def blit_from(self, other, ox, oy):
        for y in range(other.h):
            for x in range(other.w):
                if oy + y < self.h and ox + x < self.w:
                    self.d[oy + y][ox + x] = other.d[y][x]


def write_png(path, canvas, W, H):
    raw = b''
    for row in canvas:
        raw += b'\x00' + b''.join(bytes(p) for p in row)

    def chunk(t, d):
        return struct.pack('>I', len(d)) + t + d + struct.pack('>I', zlib.crc32(t + d) & 0xffffffff)

    png = b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', W, H, 8, 6, 0, 0, 0)) + chunk(b'IDAT', zlib.compress(raw, 9)) + chunk(b'IEND', b'')
    open(path, 'wb').write(png)


def pack_regions(regions, W, H, pad=1):
    """MaxRects (best short side fit) packer with padding; no rotation."""
    items = sorted(regions.items(), key=lambda kv: (-max(kv[1].w, kv[1].h), -kv[1].w * kv[1].h, kv[0]))
    free = [(0, 0, W, H)]
    placed = {}
    max_y = 0
    for name, rr in items:
        rw, rh = rr.w + pad, rr.h + pad
        best = None
        for (fx, fy, fw, fh) in free:
            if rw <= fw and rh <= fh:
                ss = min(fw - rw, fh - rh)
                ls = max(fw - rw, fh - rh)
                sc = (ss, ls, fy, fx)
                if best is None or sc < best[0]:
                    best = (sc, fx, fy)
        if best is None:
            raise RuntimeError(f'atlas overflow at {name} {rr.w}x{rr.h}')
        _, px, py = best
        placed[name] = (px, py, px + rr.w, py + rr.h)
        max_y = max(max_y, py + rr.h)
        nx, ny = px, py
        new_free = []
        for (fx, fy, fw, fh) in free:
            if nx >= fx + fw or nx + rw <= fx or ny >= fy + fh or ny + rh <= fy:
                new_free.append((fx, fy, fw, fh))
                continue
            if nx > fx:
                new_free.append((fx, fy, nx - fx, fh))
            if nx + rw < fx + fw:
                new_free.append((nx + rw, fy, fx + fw - nx - rw, fh))
            if ny > fy:
                new_free.append((fx, fy, fw, ny - fy))
            if ny + rh < fy + fh:
                new_free.append((fx, ny + rh, fw, fy + fh - ny - rh))
        # prune contained rects
        new_free = [a for a in new_free if a[2] > 0 and a[3] > 0]
        nf = []
        for i, a in enumerate(new_free):
            contained = False
            for j, b in enumerate(new_free):
                if i != j and a[0] >= b[0] and a[1] >= b[1] and a[0] + a[2] <= b[0] + b[2] and a[1] + a[3] <= b[1] + b[3]:
                    if a != b or i > j:
                        contained = True
                        break
            if not contained:
                nf.append(a)
        free = nf
    return placed, max_y
