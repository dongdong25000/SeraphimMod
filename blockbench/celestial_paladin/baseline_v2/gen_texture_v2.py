import zlib, struct, random, math, json, os

W = H = 128
canvas = [[(0, 0, 0, 0) for _ in range(W)] for _ in range(H)]

WHT = (242, 240, 234); WHH = (255, 254, 249); WHS = (207, 203, 194); WHD = (168, 164, 155)
G = (240, 186, 68); GH = (255, 218, 114); GD = (190, 134, 38); GDD = (146, 98, 24)
B = (246, 249, 246); BH = (255, 255, 255); BS = (205, 217, 220)
D = (20, 22, 28); D2 = (38, 42, 50); DD = (10, 11, 14)
E = (255, 176, 24); EH = (255, 240, 150)
GE = (255, 154, 22); GEH = (255, 230, 130)
GR = (58, 40, 34); GRH = (96, 70, 56); GRD = (36, 24, 20)
CR = (250, 247, 238); CRH = (255, 254, 248); CRS = (228, 222, 208)
GRAY = (128, 135, 144); GRAYH = (176, 184, 192)


def rgba(c):
    return (c[0], c[1], c[2], 255)


class R:
    def __init__(self, w, h, bg=None):
        self.w = w; self.h = h
        self.d = [[rgba(bg) if bg else (0, 0, 0, 0) for _ in range(w)] for _ in range(h)]

    def px(self, x, y, c):
        if 0 <= x < self.w and 0 <= y < self.h:
            self.d[y][x] = rgba(c)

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

    def dia(self, cx, cy, rx, ry, c, edge=None, hi=None):
        for yy in range(int(cy - ry - 1), int(cy + ry + 2)):
            for xx in range(int(cx - rx - 1), int(cx + rx + 2)):
                dd = abs(xx - cx) / rx + abs(yy - cy) / ry
                if dd <= 1.0:
                    col = c
                    if edge is not None and dd > 0.72:
                        col = edge
                    if hi is not None and dd <= 0.72 and (xx - cx) + (yy - cy) <= -0.5 * min(rx, ry):
                        col = hi
                    self.px(xx, yy, col)

    def noise(self, seed, base, hi=None, lo=None, ph=0.04, pl=0.04):
        rnd = random.Random(seed)
        for y in range(self.h):
            for x in range(self.w):
                r = rnd.random(); c = base
                if hi is not None and r < ph:
                    c = hi
                elif lo is not None and r > 1 - pl:
                    c = lo
                self.px(x, y, c)

    def blit(self, ox, oy):
        for y in range(self.h):
            for x in range(self.w):
                canvas[oy + y][ox + x] = self.d[y][x]


T = {}


def tile(col, row, name, base, hi=None, lo=None, seed=1, ph=0.05, pl=0.05, pat=None):
    rr = R(8, 8, base)
    rnd = random.Random(seed)
    for y in range(8):
        for x in range(8):
            r = rnd.random(); c = base
            if hi is not None and r < ph:
                c = hi
            elif lo is not None and r > 1 - pl:
                c = lo
            rr.px(x, y, c)
    if pat:
        for (x, y), c in pat.items():
            rr.px(x, y, c)
    rr.blit(col * 8, row * 8)
    T[name] = [col * 8, row * 8, col * 8 + 8, row * 8 + 8]


tile(0, 0, 'white', WHT, WHH, WHS, 1, 0.05, 0.05)
tile(1, 0, 'white_hi', WHH, None, WHT, 2, 0.02, 0.12)
tile(2, 0, 'white_sh', (216, 212, 203), WHS, (184, 180, 171), 3, 0.08, 0.08)
tile(3, 0, 'gold', G, GH, GD, 4, 0.07, 0.05)
tile(4, 0, 'gold_hi', (255, 224, 132), GH, (246, 196, 90), 5, 0.04, 0.08)
tile(5, 0, 'gold_dk', (206, 148, 46), G, (166, 110, 26), 6, 0.07, 0.08)
tile(6, 0, 'blade', B, BH, BS, 7, 0.06, 0.05)
tile(7, 0, 'blade_hi', BH, None, B, 8, 0.01, 0.10)
tile(8, 0, 'blade_sh', (216, 226, 228), B, BS, 9, 0.08, 0.08)
tile(9, 0, 'dark', D, D2, DD, 10, 0.06, 0.06)
tile(10, 0, 'eye', E, EH, (230, 140, 12), 11, 0.15, 0.05)
tile(11, 0, 'gem', GE, GEH, (220, 120, 16), 12, 0.15, 0.06)
tile(12, 0, 'grip', GR, GRH, GRD, 13, 0.06, 0.06)
tile(13, 0, 'gray', GRAY, GRAYH, (92, 98, 106), 14, 0.07, 0.07)
tile(14, 0, 'cream', CR, CRH, CRS, 15, 0.05, 0.05)
tile(15, 0, 'gold_pat', G, GH, GD, 16, 0.05, 0.05,
     pat={(3, 2): GH, (4, 2): GH, (2, 3): GH, (5, 3): GH, (3, 4): WHH, (4, 4): WHH, (3, 5): GD, (4, 5): GD})

# helmet front 32x28
r = R(32, 28, WHT); r.rect(0, 0, 32, 2, WHH); r.rect(0, 26, 32, 2, WHS)
r.rect(0, 0, 32, 4, G); r.hline(0, 0, 32, GH); r.hline(0, 3, 32, GD)
for x in (5, 10, 21, 26):
    r.vline(x, 1, 2, GD)
r.rect(3, 4, 26, 20, WHT); r.rect(3, 4, 26, 2, WHH); r.rect(3, 22, 26, 2, WHS)
r.rect(2, 9, 28, 3, G); r.hline(2, 9, 28, GH); r.hline(2, 11, 28, GD)
r.rect(3, 12, 26, 6, D); r.hline(3, 12, 26, DD)
r.rect(5, 13, 7, 4, E); r.hline(5, 13, 7, EH); r.px(6, 14, EH); r.px(7, 15, EH); r.px(10, 16, EH)
r.rect(20, 13, 7, 4, E); r.hline(20, 13, 7, EH); r.px(21, 14, EH); r.px(22, 15, EH); r.px(25, 16, EH)
r.rect(14, 9, 4, 16, G); r.vline(14, 9, 16, GH); r.vline(16, 9, 16, GH); r.vline(17, 9, 16, GD)
r.rect(0, 12, 4, 13, G); r.rect(28, 12, 4, 13, G); r.vline(1, 13, 11, GH); r.vline(30, 13, 11, GD)
r.rect(0, 24, 4, 2, GD); r.rect(28, 24, 4, 2, GD)
r.rect(4, 18, 10, 5, WHT); r.rect(18, 18, 10, 5, WHT)
for x in (8, 11, 20, 23):
    r.vline(x, 19, 3, WHS); r.px(x, 21, WHD)
r.rect(4, 23, 24, 4, G); r.hline(4, 23, 24, GH); r.hline(4, 26, 24, GD); r.rect(12, 25, 8, 2, D2)
r.px(4, 24, GD); r.px(27, 24, GD)
r.blit(84, 48); T['helmet_front'] = [84, 48, 116, 76]

# chest front 48x28
r = R(48, 28, WHT); r.noise(31, WHT, WHH, WHS, 0.025, 0.025)
r.rect(0, 0, 48, 4, G); r.hline(0, 0, 48, GH); r.hline(0, 3, 48, GD)
for x in (7, 15, 24, 33, 41):
    r.vline(x, 1, 2, GD)
r.rect(0, 0, 4, 28, G); r.rect(44, 0, 4, 28, G); r.vline(1, 4, 24, GH); r.vline(46, 4, 24, GD)
r.rect(4, 4, 40, 21, WHT); r.rect(6, 5, 36, 6, WHH); r.rect(6, 16, 36, 2, WHS); r.rect(6, 22, 36, 3, (228, 225, 216))
for i in range(8):
    r.px(7 + i, 15 + i // 3, WHS); r.px(40 - i, 15 + i // 3, WHS)
r.rect(6, 11, 10, 4, G); r.hline(6, 11, 10, GH); r.hline(6, 14, 10, GD)
r.rect(32, 11, 10, 4, G); r.hline(32, 11, 10, GH); r.hline(32, 14, 10, GD)
r.rect(22, 4, 4, 5, G); r.vline(22, 4, 5, GH); r.vline(25, 4, 5, GD)
r.rect(22, 20, 4, 4, G); r.vline(22, 20, 4, GH); r.vline(25, 20, 4, GD)
r.dia(24, 13.5, 7, 8, G, edge=GD, hi=GH)
r.dia(24, 13.5, 3.6, 4.5, GE, edge=(210, 116, 14), hi=GEH)
r.rect(4, 24, 40, 4, G); r.hline(4, 24, 40, GH); r.hline(4, 27, 40, GD)
r.blit(32, 76); T['chest_front'] = [32, 76, 80, 104]

# chest back 40x24
r = R(40, 24, G)
r.frame(G, 2); r.hline(0, 0, 40, GH); r.vline(0, 0, 24, GH); r.hline(0, 23, 40, GD); r.vline(39, 0, 24, GD)
r.rect(2, 2, 36, 20, WHH)
r.hline(2, 2, 36, (228, 225, 216)); r.vline(2, 2, 20, (228, 225, 216)); r.hline(2, 21, 36, WHH); r.vline(37, 2, 20, WHH)
r.rect(5, 5, 30, 14, WHT); r.frame((216, 212, 203), 1)
for (x, y) in ((3, 3), (36, 3), (3, 20), (36, 20)):
    r.px(x, y, GH)
r.dia(20, 12, 5.5, 6.5, G, edge=GD, hi=GH)
r.dia(20, 12, 2.4, 3, GE, edge=(210, 116, 14), hi=GEH)
r.blit(80, 76); T['chest_back'] = [80, 76, 120, 100]

# tabard front 16x40
r = R(16, 40, CR); r.noise(41, CR, CRH, CRS, 0.03, 0.03)
for x in (4, 5, 11, 12):
    r.vline(x, 14, 22, CRS)
r.rect(0, 0, 2, 40, G); r.rect(14, 0, 2, 40, G); r.rect(0, 36, 16, 4, G)
r.vline(1, 0, 40, GH); r.vline(15, 0, 40, GD); r.hline(0, 37, 16, GH); r.hline(0, 39, 16, GD)
r.rect(2, 0, 12, 2, G); r.hline(2, 0, 12, GH); r.hline(2, 1, 12, GD)
r.rect(7, 18, 2, 18, G); r.vline(7, 18, 18, GH); r.vline(8, 18, 18, GD)
r.dia(8, 10, 4.2, 5.2, G, edge=GD, hi=GH); r.dia(8, 10, 1.9, 2.4, GE, edge=(210, 116, 14), hi=GEH)
r.dia(8, 33, 1.8, 2.2, GH)
r.blit(52, 16); T['tabard_front'] = [52, 16, 68, 56]

# tabard back 16x28
r = R(16, 28, CR); r.noise(42, CR, CRH, CRS, 0.03, 0.03)
for x in (4, 11):
    r.vline(x, 12, 12, CRS)
r.rect(0, 0, 2, 28, G); r.rect(14, 0, 2, 28, G); r.rect(0, 24, 16, 4, G)
r.vline(1, 0, 28, GH); r.vline(15, 0, 28, GD); r.hline(0, 25, 16, GH); r.hline(0, 27, 16, GD)
r.rect(2, 0, 12, 2, G); r.hline(2, 0, 12, GH); r.hline(2, 1, 12, GD)
r.dia(8, 10, 4.2, 5.2, G, edge=GD, hi=GH); r.dia(8, 10, 1.9, 2.4, GE, edge=(210, 116, 14), hi=GEH)
r.rect(7, 17, 2, 6, G); r.vline(7, 17, 6, GH)
r.blit(68, 48); T['tabard_back'] = [68, 48, 84, 76]

# hip 48x12
r = R(48, 12, WHT); r.noise(51, WHT, WHH, WHS, 0.03, 0.03)
r.rect(0, 0, 48, 2, WHH); r.hline(0, 1, 48, WHS)
r.rect(0, 2, 48, 6, G); r.hline(0, 2, 48, GH); r.hline(0, 7, 48, GD)
for x in (6, 12, 34, 40):
    r.vline(x, 3, 4, GD); r.px(x + 1, 3, GH)
r.rect(0, 8, 48, 4, WHT); r.rect(0, 8, 3, 4, G); r.rect(45, 8, 3, 4, G)
r.vline(1, 8, 4, GH); r.vline(46, 8, 4, GD); r.hline(0, 11, 48, WHS)
r.rect(19, 1, 10, 10, G); r.frame(GD, 1); r.hline(20, 2, 8, GH); r.vline(20, 2, 8, GH)
r.dia(24, 5.5, 3.2, 4, GE, edge=(210, 116, 14), hi=GEH)
for (x, y) in ((17, 4), (30, 4), (17, 7), (30, 7)):
    r.px(x, y, GH)
r.blit(32, 104); T['hip'] = [32, 104, 80, 116]

# pauldron front 32x24
r = R(32, 24, WHT); r.noise(61, WHT, WHH, WHS, 0.03, 0.03)
r.rect(2, 3, 28, 5, WHH); r.rect(2, 8, 28, 1, WHS); r.rect(2, 14, 28, 1, WHS)
r.rect(2, 15, 28, 5, (236, 234, 226)); r.rect(2, 20, 28, 1, WHD)
r.rect(0, 0, 32, 3, G); r.hline(0, 0, 32, GH); r.hline(0, 2, 32, GD)
r.rect(0, 21, 32, 3, G); r.hline(0, 21, 32, GH); r.hline(0, 23, 32, GD)
for x in (5, 10, 21, 26):
    r.vline(x, 1, 2, GD); r.vline(x, 22, 1, GD)
r.dia(16, 12, 4.6, 5.4, G, edge=GD, hi=GH); r.dia(16, 12, 2.0, 2.5, GE, edge=(210, 116, 14), hi=GEH)
for (x, y) in ((3, 5), (28, 5), (3, 18), (28, 18)):
    r.px(x, y, GH)
r.blit(0, 84); T['pauldron_front'] = [0, 84, 32, 108]

# limb 24x32
r = R(24, 32, WHT); r.noise(71, WHT, WHH, WHS, 0.025, 0.025)
r.rect(3, 4, 18, 7, WHH); r.hline(3, 12, 18, WHS); r.hline(3, 13, 18, (228, 225, 216))
r.rect(3, 22, 18, 4, WHS); r.rect(3, 23, 18, 1, WHT)
r.rect(0, 0, 24, 3, G); r.hline(0, 0, 24, GH); r.hline(0, 2, 24, GD)
r.rect(0, 27, 24, 5, G); r.hline(0, 27, 24, GH); r.hline(0, 29, 24, GH); r.hline(0, 31, 24, GD)
r.rect(0, 3, 2, 24, G); r.rect(22, 3, 2, 24, G); r.vline(1, 3, 24, GH); r.vline(22, 3, 24, GD)
r.dia(12, 16.5, 2.4, 3.2, G, edge=GD, hi=GH); r.dia(12, 16.5, 1.0, 1.4, GE, edge=(210, 116, 14), hi=GEH)
for (x, y) in ((5, 6), (18, 6), (5, 24), (18, 24)):
    r.px(x, y, GH)
r.blit(68, 16); T['limb'] = [68, 16, 92, 48]

# greave 20x32
r = R(20, 32, WHT); r.noise(72, WHT, WHH, WHS, 0.025, 0.025)
r.rect(2, 6, 7, 18, WHH); r.rect(13, 6, 5, 18, WHH)
r.vline(2, 6, 18, WHS); r.vline(15, 6, 18, WHS); r.vline(16, 6, 18, WHS)
r.rect(0, 0, 20, 5, G); r.hline(0, 0, 20, GH); r.hline(0, 1, 20, GH); r.hline(0, 4, 20, GD)
r.rect(0, 27, 20, 5, G); r.hline(0, 27, 20, GH); r.hline(0, 31, 20, GD)
r.rect(8, 5, 4, 22, G); r.vline(8, 5, 22, GH); r.vline(9, 5, 22, GH); r.vline(11, 5, 22, GD)
for (x, y) in ((4, 10), (4, 18), (15, 10), (15, 18)):
    r.px(x, y, GH)
r.blit(36, 72); T['greave'] = [36, 72, 56, 104]

# boot 28x20
r = R(28, 20, WHT); r.noise(73, WHT, WHH, WHS, 0.025, 0.025)
r.rect(0, 0, 28, 2, WHH); r.hline(0, 1, 28, (228, 225, 216))
r.rect(0, 16, 28, 4, GDD); r.hline(0, 16, 28, GD); r.hline(0, 19, 28, (110, 72, 16))
r.rect(0, 2, 6, 14, G); r.vline(1, 2, 14, GH); r.vline(5, 2, 14, GD); r.hline(0, 3, 6, GH); r.px(2, 5, GH)
r.rect(24, 4, 4, 12, GDD); r.vline(24, 4, 12, GD)
r.rect(13, 2, 3, 14, G); r.vline(13, 2, 14, GH); r.vline(15, 2, 14, GD)
for (x, y) in ((8, 6), (8, 12), (22, 6), (22, 12)):
    r.px(x, y, GH)
r.blit(32, 56); T['boot'] = [32, 56, 60, 76]


# gauntlet_l 24x16 (hand left, cuff right)
def gauntlet(mirror=False):
    r = R(24, 16, WHT); r.noise(81 if not mirror else 82, WHT, WHH, WHS, 0.025, 0.025)
    r.rect(0, 0, 24, 2, G); r.hline(0, 0, 24, GH); r.hline(0, 1, 24, GD)
    r.rect(0, 14, 24, 2, G); r.hline(0, 14, 24, GH); r.hline(0, 15, 24, GD)
    r.rect(6, 2, 12, 12, WHH); r.hline(6, 8, 12, WHS); r.vline(11, 2, 12, WHS)
    r.rect(18, 2, 4, 12, G); r.vline(18, 2, 12, GH); r.vline(21, 2, 12, GD)
    r.rect(2, 3, 3, 10, WHS)
    for y in (4, 7, 10, 13):
        r.px(3, y, WHD)
    r.rect(0, 3, 2, 10, WHS); r.px(1, 4, WHH); r.px(1, 11, WHH)
    r.vline(5, 2, 12, G); r.px(5, 3, GH); r.px(5, 12, GD)
    if mirror:
        rr = R(24, 16)
        for y in range(16):
            for x in range(24):
                rr.px(23 - x, y, r.d[y][x][:3])
        return rr
    return r


gauntlet(False).blit(80, 100); T['gauntlet_l'] = [80, 100, 104, 116]
gauntlet(True).blit(104, 100); T['gauntlet_r'] = [104, 100, 128, 116]

# grip 12x32
r = R(12, 32, GR); r.noise(91, GR, GRH, GRD, 0.05, 0.07)
for y in (5, 8, 11, 18, 21):
    for x in range(1, 11):
        if (x + y) % 3 == 0:
            r.px(x, y, GRH)
    r.px(3, y, GRH); r.px(8, y + 1, GRD)
r.rect(0, 0, 12, 3, G); r.hline(0, 0, 12, GH); r.hline(0, 2, 12, GD)
r.rect(0, 14, 12, 2, G); r.hline(0, 14, 12, GH); r.hline(0, 15, 12, GD)
r.rect(0, 24, 12, 8, G); r.hline(0, 24, 12, GH); r.hline(0, 25, 12, GH); r.hline(0, 31, 12, GDD)
r.vline(0, 24, 8, GD); r.vline(11, 24, 8, GD)
r.rect(5, 27, 2, 3, GE); r.px(5, 27, GEH); r.px(6, 28, GEH); r.px(6, 29, (200, 110, 14))
r.blit(112, 16); T['grip'] = [112, 16, 124, 48]

# guard 40x10
r = R(40, 10, G)
r.hline(0, 0, 40, GH); r.hline(0, 1, 40, GH); r.hline(0, 8, 40, GD); r.hline(0, 9, 40, GDD)
r.rect(0, 2, 4, 6, GH); r.rect(36, 2, 4, 6, GH); r.vline(4, 1, 8, GD); r.vline(35, 1, 8, GD)
for x in (8, 12, 28, 32):
    r.vline(x, 2, 6, GD); r.px(x + 1, 2, GH)
r.dia(20, 5, 7.5, 4.6, GDD); r.dia(20, 5, 6.2, 4.0, GD)
r.dia(20, 5, 4.4, 3.4, GE, edge=(206, 112, 14), hi=GEH)
r.px(18, 3, WHH); r.px(19, 3, GEH); r.px(18, 4, GEH)
r.blit(0, 116); T['guard'] = [0, 116, 40, 126]

# blade 16x68 (main 0..56, tip 56..68)
r = R(16, 68, B); r.noise(101, B, BH, BS, 0.06, 0.05)
r.vline(0, 0, 68, B); r.vline(1, 0, 68, BH); r.vline(2, 0, 68, BH); r.vline(3, 0, 68, BS)
r.vline(12, 0, 68, BS); r.vline(13, 0, 68, B); r.vline(14, 0, 68, BH); r.vline(15, 0, 68, BS)
r.rect(6, 0, 4, 56, G); r.vline(6, 0, 56, GH); r.vline(7, 0, 56, GH); r.vline(9, 0, 56, GD)
for y in (8, 18, 28, 38, 48):
    r.rect(7, y, 2, 3, GH); r.px(7, y + 1, WHH); r.px(8, y, WHH); r.px(8, y + 2, GD)
r.vline(5, 0, 56, WHH); r.vline(11, 0, 56, BH)
r.rect(5, 54, 6, 2, GH)
r.rect(0, 56, 16, 12, B)
r.vline(0, 56, 12, BS); r.vline(1, 56, 12, BH); r.vline(2, 56, 12, BH); r.vline(3, 56, 12, BS)
r.vline(12, 56, 12, BS); r.vline(13, 56, 12, B); r.vline(14, 56, 12, BH); r.vline(15, 56, 12, BS)
r.rect(6, 56, 4, 8, G); r.vline(6, 56, 8, GH); r.vline(7, 56, 8, GH); r.vline(9, 56, 8, GD)
r.rect(7, 64, 2, 2, GH); r.px(7, 64, WHH); r.px(8, 66, GD)
r.rect(5, 64, 6, 1, GH); r.rect(6, 65, 4, 1, G); r.rect(7, 66, 2, 2, GH)
r.blit(0, 16); T['blade'] = [0, 16, 16, 84]; T['blade_tip'] = [0, 72, 16, 84]


# wing_long 16x64
def long_feather(r, x0, x1, top, tip, tip_h=5, base=WHT):
    cx = (x0 + x1) / 2.0; half = (x1 - x0) / 2.0
    for y in range(top, tip + 1):
        rem = tip - y
        if rem < 4:
            hw = max(0.6, half * (0.35 + rem * 0.18))
        else:
            hw = half
        for x in range(int(math.floor(cx - hw)), int(math.ceil(cx + hw)) + 1):
            if x < x0 or x >= x1:
                continue
            c = base
            if x == int(math.floor(cx - hw)):
                c = WHH
            elif x == int(math.ceil(cx + hw)) - 1:
                c = WHS
            elif abs(x - cx) < 0.6:
                c = WHH
            if y >= tip - tip_h + 1:
                frac = (y - (tip - tip_h + 1)) / max(1, tip_h - 1)
                c = GH if frac < 0.25 else (G if frac < 0.65 else GD)
            r.px(x, y, c)


r = R(16, 64, (220, 219, 212))
long_feather(r, 10, 16, 2, 55, 5, WHT)
long_feather(r, 0, 7, 0, 59, 6, WHT)
long_feather(r, 6, 12, 3, 63, 6, WHH)
long_feather(r, 3, 8, 10, 48, 4, (238, 236, 229))
for y in range(0, 64, 7):
    r.px(0, y, WHS)
for y in range(0, 28):
    r.px(0, y, GD if y % 5 else GH)
r.blit(16, 16); T['wing_long'] = [16, 16, 32, 80]


# wing_cover 20x40
def short_feather(r, x0, x1, top, tip, tip_h=3, base=WHH):
    cx = (x0 + x1) / 2.0; half = (x1 - x0) / 2.0
    for y in range(top, tip + 1):
        rem = tip - y
        if rem < 3:
            hw = max(0.5, half * (0.4 + rem * 0.2))
        else:
            hw = half
        xa = int(math.floor(cx - hw)); xb = int(math.ceil(cx + hw))
        for x in range(xa, xb):
            if x < x0 or x >= x1:
                continue
            c = base
            if x == xa:
                c = WHH
            elif x == xb - 1:
                c = WHS
            elif abs(x - cx) < 0.55:
                c = WHT
            if y >= tip - tip_h + 1:
                c = GH if y == tip - tip_h + 1 else (G if y < tip else GD)
            r.px(x, y, c)


r = R(20, 40, (214, 212, 204))
short_feather(r, 0, 8, 0, 12, 2, WHT); short_feather(r, 12, 20, 0, 11, 2, WHT); short_feather(r, 6, 14, 1, 14, 3, WHH)
short_feather(r, 0, 7, 10, 24, 3, WHT); short_feather(r, 13, 20, 10, 23, 3, WHT); short_feather(r, 6, 15, 10, 27, 3, WHH)
short_feather(r, 0, 8, 22, 37, 4, WHH); short_feather(r, 12, 20, 22, 36, 4, WHT); short_feather(r, 6, 14, 23, 39, 4, WHT)
r.blit(32, 16); T['wing_cover'] = [32, 16, 52, 56]

raw = b''
for row in canvas:
    raw += b'\x00' + b''.join(bytes(p) for p in row)


def chunk(t, d):
    return struct.pack('>I', len(d)) + t + d + struct.pack('>I', zlib.crc32(t + d) & 0xffffffff)


png = b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', W, H, 8, 6, 0, 0, 0)) + chunk(b'IDAT', zlib.compress(raw, 9)) + chunk(b'IEND', b'')
base = os.path.dirname(os.path.abspath(__file__))
path = os.path.join(base, 'celestial_paladin_texture.png')
open(path, 'wb').write(png)
open(os.path.join(base, 'uv_regions.json'), 'w').write(json.dumps(T, indent=1))
print('wrote', path, len(png), 'regions', len(T))
for k, v in T.items():
    print(k, v)
