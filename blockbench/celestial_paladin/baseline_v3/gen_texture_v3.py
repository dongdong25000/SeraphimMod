import zlib, struct, math, json, os

W = H = 128
WHT = (242, 240, 234); WHH = (255, 254, 250); WHM = (226, 224, 217); WHS = (202, 199, 191); WHD = (168, 166, 159)
G = (242, 190, 74); GH = (255, 226, 130); GL = (252, 208, 104); GS = (202, 144, 42); GD = (158, 104, 26); GO = (108, 70, 16)
B = (240, 244, 246); BH = (255, 255, 255); BM = (214, 224, 230); BS = (182, 198, 208); BD = (140, 160, 174)
DK = (20, 22, 28); DK2 = (38, 42, 52); DK3 = (14, 16, 20)
EY = (255, 176, 24); EYH = (255, 240, 150); EYD = (208, 122, 12)
GE = (255, 156, 24); GEH = (255, 232, 146); GED = (204, 108, 16); GEO = (140, 72, 10)
GRIP = (62, 44, 36); GRIPH = (98, 72, 58); GRIPD = (38, 26, 22)
CRM = (250, 246, 236); CRMH = (255, 254, 250); CRMS = (226, 220, 206)
GRAY = (150, 158, 168); GRAYH = (196, 202, 210); GRAYD = (100, 108, 120); GRAYO = (72, 80, 92)


def rgba(c):
    return (c[0], c[1], c[2], 255) if c is not None else (0, 0, 0, 0)


class R:
    def __init__(self, w, h, bg=None):
        self.w = w; self.h = h
        self.d = [[rgba(bg) for _ in range(w)] for _ in range(h)]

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

    def band_h(self, x, y, w, h, base, hi, light, sh, dk):
        self.rect(x, y, w, h, base)
        if h >= 1: self.hline(x, y, w, hi)
        if h >= 3: self.hline(x, y + 1, w, light); self.hline(x, y + h - 2, w, sh)
        if h >= 2: self.hline(x, y + h - 1, w, dk)

    def bevel(self, x, y, w, h, base, hi, sh, dk=None):
        self.rect(x, y, w, h, base)
        self.hline(x, y, w, hi); self.vline(x, y, h, hi)
        self.hline(x, y + h - 1, w, dk or sh); self.vline(x + w - 1, y, h, sh)

    def dia(self, cx, cy, rx, ry, c, edge=None, hi=None):
        for yy in range(int(cy - ry - 1), int(cy + ry + 2)):
            for xx in range(int(cx - rx - 1), int(cx + rx + 2)):
                dd = abs(xx - cx) / rx + abs(yy - cy) / ry
                if dd <= 1.0:
                    col = c
                    if edge is not None and dd > 0.72: col = edge
                    if hi is not None and dd <= 0.72 and (xx - cx) + (yy - cy) <= -0.55 * min(rx, ry): col = hi
                    self.px(xx, yy, col)


def TILE(name, base, hi, sh, dk):
    r = R(8, 8, base)
    r.bevel(0, 0, 8, 8, base, hi, sh, dk)
    tiles[name] = r

tiles = {}
TILE("white", WHT, WHH, WHS, WHD)
TILE("white_hi", WHH, WHH, WHM, WHS)
TILE("white_sh", (214, 212, 204), WHM, (188, 186, 178), WHD)
TILE("gold", G, GH, GS, GD)
TILE("gold_hi", GL, (255, 236, 160), G, GS)
TILE("gold_dk", (204, 148, 48), GS, (164, 110, 28), GO)
TILE("blade", B, BH, BM, BS)
TILE("blade_hi", BH, BH, B, BM)
TILE("blade_sh", BS, BM, BD, (110, 130, 146))
TILE("dark", DK, DK2, (12, 14, 18), (6, 7, 10))
TILE("gray", GRAY, GRAYH, GRAYD, GRAYO)
TILE("cream", CRM, CRMH, CRMS, (202, 196, 182))
r = R(8, 8, GE); r.rect(0, 0, 4, 3, GEH); r.rect(1, 0, 3, 2, GEH); r.px(2, 1, WHH); r.rect(4, 4, 4, 4, GED); r.rect(5, 5, 2, 2, GED); r.px(5, 2, GE); r.px(6, 3, GEH); r.hline(0, 0, 8, GEH); r.hline(0, 7, 8, GED); r.vline(0, 0, 8, GEH); r.vline(7, 0, 8, GED)
tiles["gem"] = r
r = R(8, 8, GRIP)
for y in range(8):
    for x in range(8):
        m = (x + y) % 4
        if m == 0: r.px(x, y, GRIPH)
        elif m == 3: r.px(x, y, GRIPD)
r.vline(0, 0, 8, GRIPD); r.vline(7, 0, 8, GRIPD)
tiles["grip"] = r
r = R(8, 8, G); r.hline(0, 0, 8, GH); r.hline(0, 1, 8, GL); r.hline(0, 6, 8, GS); r.hline(0, 7, 8, GD); r.vline(0, 0, 8, GH); r.vline(7, 0, 8, GS)
tiles["gold_trim"] = r
tiles["empty"] = R(8, 8, None)


# ---------------- helmet front 32x28 ----------------
r = R(32, 28, WHT)
r.rect(2, 4, 28, 20, WHT); r.hline(2, 4, 28, WHH); r.hline(2, 5, 28, WHH); r.hline(2, 22, 28, WHS); r.hline(2, 23, 28, WHM)
r.band_h(0, 0, 32, 4, G, GH, GL, GS, GD)
for x in (5, 10, 16, 21, 26):
    r.px(x, 1, GS); r.px(x, 2, GS)
r.px(16, 2, GE); r.px(16, 1, GEH); r.px(15, 2, GEH); r.px(17, 2, GED)
r.band_h(2, 8, 28, 3, G, GH, GL, GS, GD)
r.rect(3, 11, 26, 7, DK); r.hline(3, 11, 26, DK3); r.hline(3, 12, 26, (28, 30, 38))
r.rect(5, 14, 7, 4, EY); r.hline(5, 14, 7, EYH); r.hline(5, 14, 7, EYH); r.px(5, 17, EYD); r.px(11, 17, EYD); r.px(6, 15, EYH); r.hline(5, 16, 7, (255, 206, 90)); r.px(8, 15, WHH); r.px(9, 16, EYH)
r.rect(20, 14, 7, 4, EY); r.hline(20, 14, 7, EYH); r.px(26, 17, EYD); r.px(20, 17, EYD); r.px(21, 15, EYH); r.hline(20, 16, 7, (255, 206, 90)); r.px(23, 15, WHH); r.px(24, 16, EYH)
r.vline(14, 10, 16, GH); r.vline(15, 10, 16, G); r.vline(16, 10, 16, G); r.vline(17, 10, 16, GS)
r.vline(0, 12, 14, GH); r.vline(1, 12, 14, G); r.vline(2, 12, 14, G); r.vline(3, 12, 14, GS)
r.vline(31, 12, 14, GS); r.vline(30, 12, 14, G); r.vline(29, 12, 14, G); r.vline(28, 12, 14, GH)
r.rect(0, 24, 4, 2, GS); r.rect(28, 24, 4, 2, GS)
r.rect(4, 18, 10, 5, WHT); r.rect(18, 18, 10, 5, WHT); r.hline(4, 18, 10, WHH); r.hline(18, 18, 10, WHH); r.hline(4, 22, 10, WHM); r.hline(18, 22, 10, WHM)
for x in (7, 10, 21, 24):
    r.vline(x, 19, 3, WHD); r.px(x, 19, WHS)
r.band_h(4, 23, 24, 5, G, GH, GL, GS, GD)
r.rect(11, 25, 10, 2, DK2); r.hline(11, 25, 10, DK3); r.px(11, 26, GO); r.px(20, 26, GO)
for x in (4, 27): r.px(x, 24, GS)
r.px(1, 13, GH); r.px(30, 13, GH)
regions = {"helmet_front": r}

# ---------------- helmet side 16x14 ----------------
r = R(16, 14, WHT)
r.rect(1, 3, 14, 8, WHT); r.hline(1, 3, 14, WHH); r.hline(1, 4, 14, WHH); r.hline(1, 10, 14, WHS)
r.rect(0, 0, 16, 2, G); r.hline(0, 0, 16, GH); r.hline(0, 1, 16, GL)
r.rect(0, 12, 16, 2, G); r.hline(0, 12, 16, GH); r.hline(0, 13, 16, GS)
r.rect(6, 2, 4, 10, G); r.vline(6, 2, 10, GH); r.vline(7, 2, 10, GL); r.vline(9, 2, 10, GS)
for yy in (5, 8):
    r.rect(2, yy, 3, 1, WHD); r.rect(11, yy, 3, 1, WHD)
r.px(2, 4, WHH); r.px(13, 4, WHS); r.px(8, 6, GE); r.px(8, 5, GEH); r.px(7, 6, GEH); r.px(8, 7, GED)
long = R(16, 14, WHR) if False else None
regions["helmet_side"] = r

# ---------------- helmet back 16x14 ----------------
r = R(16, 14, WHT)
r.rect(1, 2, 14, 10, WHT); r.hline(1, 2, 14, WHH); r.hline(1, 11, 14, WHS); r.vline(1, 2, 10, WHH); r.vline(14, 2,10, WHS)
r.rect(0, 0, 16, 2, G); r.hline(0, 0, 16, GH); r.hline(0, 1, 16, GL)
r.rect(0, 12, 16, 2, G); r.hline(0, 12, 16, GH); r.hline(0, 13, 16, GS)
r.rect(6, 2, 4, 10, G); r.vline(6, 2, 10, GH); r.vline(7, 2, 10, GL); r.vline(9, 2, 10, GS)
r.hline(2, 6, 4, WHS); r.hline(10, 6, 4, WHS); r.hline(2, 5, 4, WHH); r.hline(10, 5, 4, WHH)
r.rect(6, 7, 4, 3, GE); r.px(6, 7, GEH); r.px(7, 7, GEH); r.px(9, 9, GED); r.px(7, 8, GEH)
regions["helmet_back"] = r

# ---------------- chest front 48x28 ----------------
r = R(48, 28, WHT)
r.rect(4, 4, 40, 20, WHT)
r.rect(5, 5, 18, 7, WHH); r.rect(25, 5, 18, 7, WHH)
r.rect(5, 12, 18, 4, WHM); r.rect(25, 12, 18, 4, WHM)
r.rect(5, 16, 18, 2, WHS); r.rect(25, 16, 18, 2, WHS)
r.rect(5, 18, 18, 4, WHT); r.rect(25, 18, 18, 4, WHT)
r.hline(5, 18, 18, WHH); r.hline(25, 18, 18, WHH); r.hline(5, 21, 18, WHS); r.hline(25, 21, 18, WHS)
r.vline(23, 4, 20, WHS); r.vline(24, 4, 20, WHH)
r.band_h(0, 0, 48, 4, G, GH, GL, GS, GD)
for x in (8, 16, 24, 32, 40):
    r.rect(x, 1, 1, 2, GS); r.px(x, 1, GD)
r.vline(0, 4, 24, GH); r.vline(1, 4, 24, G); r.vline(2, 4, 24, G); r.vline(3, 4, 24, GS)
r.vline(47, 4, 24, GS); r.vline(46, 4, 24, G); r.vline(45, 4, 24, G); r.vline(44, 4, 24, GH)
r.band_h(0, 24, 48, 4, G, GH, GL, GS, GD)
for x in (6, 17, 31, 42):
    r.px(x, 26, GD); r.px(x + 1, 26, GD)
r.rect(6, 10, 10, 4, G); r.hline(6, 10, 10, GH); r.hline(6, 13, 10, GS); r.vline(6, 10, 4, GH)
r.rect(32, 10, 10, 4, G); r.hline(32, 10, 10, GH); r.hline(32, 13, 10, GS); r.vline(32, 10, 4, GH)
r.rect(22, 4, 4, 4, G); r.vline(22, 4, 4, GH); r.vline(23, 4, 4, GL); r.vline(25, 4, 4, GS); r.hline(22, 4, 4, GH)
r.rect(22, 19, 4, 4, G); r.vline(22, 19, 4, GH); r.vline(23, 19, 4, GL); r.vline(25, 19, 4, GS); r.hline(22, 22, 4, GS)
r.dia(24, 13.5, 8.0, 9.2, G, edge=GD, hi=GH)
r.dia(24, 13.5, 6.6, 7.8, G, edge=GO, hi=GH)
r.dia(24, 13.5, 6.0, 7.2, G, edge=GS, hi=GH)
r.dia(24, 13.5, 4.3, 5.3, GEO, edge=GEO)
r.dia(24, 13.5, 3.7, 4.7, GE, edge=GED, hi=GEH)
r.px(22, 11, WHH); r.px(23, 10, GEH); r.px(21, 12, GEH); r.px(22, 12, GEH)
regions["chest_front"] = r

# ---------------- chest back 40x24 ----------------
r = R(40, 24, G)
r.bevel(0, 0, 40, 24, G, GH, GS, GO)
r.rect(2, 2, 36, 20, WHH)
r.hline(2, 2, 36, WHT); r.vline(2, 2, 20, WHT); r.hline(2, 21, 36, WHS); r.vline(37, 2, 20, WHS)
r.bevel(4, 4, 32, 16, WHH, WHM, WHM, WHM)
r.rect(6, 6, 28, 12, (238, 237, 231)); r.hline(6, 6, 28, WHH); r.hline(6, 17, 28, WHM); r.vline(6, 6, 12, WHH); r.vline(33, 6, 12, WHM)
for (x, y) in ((2, 2), (37, 2), (2, 21), (37, 21)):
    r.px(x, y, GE)
r.rect(9, 11, 6, 2, G); r.hline(9, 11, 6, GH); r.hline(9, 12, 6, GS)
r.rect(25, 11, 6, 2, G); r.hline(25, 11, 6, GH); r.hline(25, 12, 6, GS)
r.rect(19, 4, 2, 3, G); r.vline(19, 4, 3, GH); r.vline(20, 4, 3, GS)
r.dia(20, 12, 6.2, 6.8, G, edge=GD, hi=GH)
r.dia(20, 12, 4.8, 5.4, G, edge=GO, hi=GH)
r.dia(20, 12, 3.0, 3.5, GEO)
r.dia(20, 12, 2.4, 2.9, GE, edge=GED, hi=GEH)
r.px(18, 10, WHH); r.px(19, 10, GEH)
regions["chest_back"] = r

# ---------------- pauldron front 32x24 ----------------
r = R(32, 24, WHT)
r.rect(2, 3, 28, 18, WHT)
r.rect(3, 3, 26, 2, WHH); r.hline(3, 9, 26, WHS); r.rect(3, 10, 26, 2, WHH); r.hline(3, 12, 26, WHT)
r.hline(3, 16, 26, WHS); r.rect(3, 17, 26, 2, WHH); r.hline(3, 19, 26, WHT)
r.vline(2, 3, 18, WHH); r.vline(29, 3, 18, WHS)
r.band_h(0, 0, 32, 3, G, GH, GL, GS, GD)
r.band_h(0, 21, 32, 3, G, GH, GL, GS, GD)
r.vline(0, 3, 18, GH); r.vline(1, 3, 18, G)
r.vline(31, 3, 18, GS); r.vline(30, 3, 18, G)
for x in (6, 12, 19, 25):
    r.vline(x, 1, 1, GS); r.vline(x, 22, 1, GS)
r.dia(16, 12, 5.0, 5.8, G, edge=GD, hi=GH)
r.dia(16, 12, 3.8, 4.6, G, edge=GO, hi=GH)
r.dia(16, 12, 2.3, 2.9, GE, edge=GED, hi=GEH)
r.px(14, 10, WHH); r.px(15, 10, GEH)
for (x, y) in ((4, 5), (27, 5), (4, 18), (27, 18)):
    r.px(x, y, GH); r.px(x, y + 1, GS)
regions["pauldron_front"] = r

# ---------------- pauldron top 24x16 ----------------
r = R(24, 16, G)
r.bevel(0, 0, 24, 16, G, GH, GS, GO)
r.bevel(3, 3, 18, 10, WHH, WHH, WHT, WHM)
r.rect(5, 5, 14, 6, WHH); r.hline(5, 10, 14, WHT)
r.dia(12, 8, 4.0, 4.0, G, edge=GD, hi=GH)
r.dia(12, 8, 2.0, 2.0, GE, edge=GED, hi=GEH)
for (x, y) in ((1, 1), (22, 1), (1, 14), (22, 14)):
    r.px(x, y, GS); r.px(x + 0, y, GL)
regions["pauldron_top"] = r

# ---------------- tabard front 16x40 ----------------
r = R(16, 40, CRM)
r.rect(2, 2, 12, 33, CRM)
r.vline(4, 14, 21, CRMS); r.vline(5, 14, 21, CRMS); r.vline(3, 14, 21, CRMH)
r.vline(11, 14, 21, CRMS); r.vline(12, 14, 21, CRMS); r.vline(10, 14, 21, CRMH)
r.rect(0, 0, 2, 40, G); r.vline(0, 0, 40, GH); r.vline(1, 0, 40, G)
r.rect(14, 0, 2, 40, G); r.vline(14, 0, 40, G); r.vline(15, 0, 40, GS)
r.band_h(0, 36, 16, 4, G, GH, GL, GS, GD)
r.band_h(0, 0, 16, 2, G, GH, GL, GS, GD)
for x in (4, 8, 12):
    r.px(x, 38, GD); r.rect(x - 1, 37, 3, 1, GL) if False else None
r.vline(7, 18, 18, GH); r.vline(8, 18, 18, GS)
r.rect(7, 31, 2, 2, GL); r.px(8, 32, GS)
r.dia(8, 10, 4.6, 5.6, G, edge=GD, hi=GH)
r.dia(8, 10, 3.4, 4.4, G, edge=GO, hi=GH)
r.dia(8, 10, 2.0, 2.6, GE, edge=GED, hi=GEH)
r.px(6, 8, WHH); r.px(7, 8, GEH)
regions["tabard_front"] = r

# ---------------- tabard back 16x28 ----------------
r = R(16, 28, CRM)
r.rect(2, 2, 12, 21, CRM)
r.vline(4, 12, 11, CRMS); r.vline(5, 12, 11, CRMS); r.vline(3, 12, 11, CRMH)
r.vline(11, 12, 11, CRMS); r.vline(10, 12, 11, CRMH)
r.rect(0, 0, 2, 28, G); r.vline(0, 0, 28, GH); r.vline(1, 0, 28, G)
r.rect(14, 0, 2, 28, G); r.vline(14, 0, 28, G); r.vline(15, 0, 28, GS)
r.band_h(0, 24, 16, 4, G, GH, GL, GS, GD)
r.band_h(0, 0, 16, 2, G, GH, GL, GS, GD)
for x in (4, 8, 12):
    r.px(x, 26, GD)
r.vline(7, 17, 6, GH); r.vline(8, 17, 6, GS)
r.dia(8, 10, 4.6, 5.6, G, edge=GD, hi=GH)
r.dia(8, 10, 3.4, 4.4, G, edge=GO, hi=GH)
r.dia(8, 10, 2.0, 2.6, GE, edge=GED, hi=GEH)
r.px(6, 8, WHH); r.px(7, 8, GEH)
regions["tabard_back"] = r

# ---------------- hip 48x12 ----------------
r = R(48, 12, WHT)
r.rect(0, 0, 48, 2, WHH); r.hline(0, 1, 48, WHM)
r.band_h(0, 2, 48, 6, G, GH, GL, GS, GD)
for x in (5, 11, 36, 42):
    r.rect(x, 3, 1, 3, GS); r.px(x, 3, GD); r.px(x + 1, 3, GL)
r.rect(0, 8, 48, 4, WHT); r.hline(0, 8, 48, WHH); r.hline(0, 11, 48, WHS)
r.rect(0, 8, 3, 4, G); r.vline(0, 8, 4, GH); r.vline(1, 8, 4, G); r.vline(2, 8, 4, GS)
r.rect(45, 8, 3, 4, G); r.vline(45, 8, 4, GH); r.vline(46, 8, 4, G); r.vline(47, 8, 4, GS)
for x in (15, 32):
    r.vline(x, 8, 4, WHS); r.vline(x + 1, 8, 4, WHH)
r.bevel(18, 0, 12, 12, G, GH, GS, GD)
r.rect(20, 2, 8, 8, GL); r.hline(20, 2, 8, GH); r.hline(20, 9, 8, G); r.vline(20, 2, 8, GH); r.vline(27, 2, 8, GS)
r.dia(24, 5.5, 4.0, 4.6, GEO)
r.dia(24, 5.5, 3.3, 3.9, GE, edge=GED, hi=GEH)
r.px(22, 4, WHH); r.px(23, 4, GEH); r.px(24, 3, GEH)
for (x, y) in ((16, 4), (31, 4), (16, 7), (31, 7)):
    r.px(x, y, GH); r.px(x, y + 1, GS)
regions["hip"] = r

# ---------------- limb 16x32 ----------------
r = R(16, 32, WHT)
r.rect(2, 4, 12, 22, WHT)
r.rect(2, 4, 12, 2, WHH); r.vline(2, 4, 22, WHH); r.vline(13, 4, 22, WHS)
r.rect(2, 20, 12, 6, WHM); r.hline(2, 21, 12, WHM); r.vline(2, 20, 6, WHT)
r.hline(2, 13, 12, WHS); r.hline(2, 14, 12, WHH)
r.band_h(0, 0, 16, 4, G, GH, GL, GS, GD)
r.band_h(0, 27, 16, 5, G, GH, GL, GS, GD)
r.rect(0, 4, 2, 23, G); r.vline(0, 4, 23, GH); r.vline(1, 4, 23, G)
r.rect(14, 4, 2, 23, G); r.vline(14, 4, 23, G); r.vline(15, 4, 23, GS)
r.dia(8, 17, 2.6, 3.4, G, edge=GD, hi=GH)
r.dia(8, 17, 1.4, 1.9, GE, edge=GED, hi=GEH)
for (x, y) in ((4, 6), (11, 6), (4, 24), (11, 24)):
    r.px(x, y, GH); r.px(x, y + 1, GS)
regions["limb"] = r

# ---------------- greave 14x30 ----------------
r = R(14, 30, WHT)
r.rect(1, 5, 12, 19, WHT)
r.rect(1, 5, 12, 2, WHH); r.vline(1, 5, 19, WHH); r.vline(12, 5, 19, WHS)
r.rect(1, 19, 12, 5, WHM); r.vline(1, 19, 5, WHT)
r.band_h(0, 0, 14, 6, G, GH, GL, GS, GD)
r.band_h(0, 24, 14, 6, G, GH, GL, GS, GD)
r.hline(3, 1, 8, GH); r.hline(3, 2, 8, GH); r.rect(5, 2, 4, 2, GL); r.hline(5, 3, 4, GH)
r.vline(6, 6, 18, GS); r.vline(7, 6, 18, GH); r.vline(7, 6, 18, GH)
r.vline(5, 6, 18, GD); r.vline(8, 6, 18, G)
r.rect(6, 11, 2, 2, GL); r.rect(6, 17, 2, 2, GL); r.rect(6, 23, 2, 1, GL)
for (x, y) in ((2, 8), (11, 8), (2, 21), (11, 21)):
    r.px(x, y, GH); r.px(x, y + 1, GS)
regions["greave"] = r

# ---------------- boot 28x20 ----------------
r = R(28, 20, WHT)
r.rect(0, 0, 28, 16, WHT)
r.rect(0, 0, 28, 2, WHH); r.hline(0, 1, 28, WHM)
r.rect(7, 4, 5, 4, WHH); r.rect(17, 9, 5, 4, WHH); r.hline(7, 15, 18, WHS)
r.rect(0, 16, 28, 4, GS); r.hline(0, 16, 28, G); r.hline(0, 17, 28, GS); r.rect(0, 18, 28, 1, GD); r.hline(0, 19, 28, GO)
r.rect(0, 2, 6, 14, G); r.vline(0, 2, 14, GH); r.hline(0, 2, 6, GH); r.hline(0, 3, 6, GL); r.vline(5, 2, 14, GS); r.hline(0, 15, 6, GS); r.rect(1, 5, 2, 4, GL)
r.rect(24, 5, 4, 11, GS); r.vline(24, 5, 11, G); r.vline(25, 5, 11, G); r.vline(27, 5, 11, GD); r.hline(24, 5, 4, GS); r.hline(24, 15, 4, GD)
r.rect(13, 0, 3, 16, G); r.vline(13, 0, 16, GH); r.vline(14, 0, 16, GL); r.vline(15, 0, 16, GS); r.hline(13, 0, 3, GH); r.hline(13, 15, 3, GS)
for (x, y) in ((8, 6), (21, 6), (9, 12), (20, 12)):
    r.px(x, y, GH); r.px(x, y + 1, GS)
regions["boot"] = r

# ---------------- gauntlet 12x24 ----------------
r = R(12, 24, WHT)
r.band_h(0, 0, 12, 5, G, GH, GL, GS, GD)
r.rect(1, 5, 10, 9, WHT)
r.vline(1, 5, 9, WHH); r.vline(2, 5, 9, WHH); r.vline(10, 5, 9, WHS); r.hline(1, 12, 10, WHM); r.hline(1, 13, 10, WHS)
r.rect(0, 5, 1, 9, G); r.rect(11, 5, 1, 9, GS)
r.band_h(0, 14, 12, 4, G, GH, GL, GS, GD)
r.rect(0, 18, 12, 6, GRAY); r.hline(0, 18, 12, GRAYH); r.rect(1, 19, 10, 2, GRAY); r.hline(1, 21, 10, GRAYD); r.hline(1, 23, 10, GRAYO)
r.vline(0, 18, 6, G); r.vline(1, 18, 6, GS); r.vline(10, 18, 6, GS); r.vline(11, 18, 6, GD)
r.rect(4, 19, 1, 4, GRAYH); r.px(4, 19, WHH); r.px(4, 22, GRAYD)
r.hline(3, 21, 6, GRAYD); r.hline(3, 23, 6, GRAYO)
for (x, y) in ((2, 7), (9, 7)):
    r.px(x, y, GL); r.px(x, y + 1, GS)
regions["gauntlet"] = r

# ---------------- grip 12x32 ----------------
r = R(12, 32, GRIP)
for y in range(4, 24):
    for x in range(12):
        m = (x + y) % 4
        c = GRIP
        if m == 0: c = GRIPH
        elif m == 3: c = GRIPD
        if x == 0: c = GRIPD
        if x == 11: c = GRIPD
        r.px(x, y, c)
r.rect(1, 4, 2, 20, GRIPH) if False else None
r.band_h(0, 0, 12, 4, G, GH, GL, GS, GD)
r.rect(0, 14, 12, 2, G); r.hline(0, 14, 12, GH); r.hline(0, 15, 12, GS)
r.band_h(0, 24, 12, 8, G, GH, GL, GS, GD)
r.hline(0, 25, 12, GH); r.vline(0, 24, 8, GH); r.vline(11, 24, 8, GS); r.vline(1, 27, 5, GL); r.vline(10, 27, 5, GS); r.hline(0, 31, 12, GO)
r.dia(6, 28, 2.4, 2.8, GEO)
r.dia(6, 28, 1.8, 2.2, GE, edge=GED, hi=GEH)
r.px(5, 27, WHH); r.px(5, 28, GEH)
regions["grip"] = r

# ---------------- guard 40x10 ----------------
r = R(40, 10, G)
r.bevel(0, 0, 40, 10, G, GH, GS, GO)
r.hline(0, 1, 40, GL); r.hline(0, 8, 40, GS)
r.bevel(0, 1, 4, 7, GL, GH, G, GS)
r.bevel(36, 1, 4, 7, GL, GH, G, GS)
r.vline(4, 1, 8, GD); r.vline(35, 1, 8, GD)
for x in (8, 11, 29, 32):
    r.vline(x, 2, 6, GS); r.px(x + 1, 2, GH)
r.dia(20, 5, 8.2, 4.8, GO)
r.dia(20, 5, 7.2, 4.2, GS)
r.dia(20, 5, 4.8, 3.3, GEO)
r.dia(20, 5, 4.2, 2.8, GE, edge=GED, hi=GEH)
r.px(18, 4, WHH); r.px(19, 3, GEH); r.px(18, 5, GEH); r.px(19, 4, GEH)
regions["guard"] = r

# ---------------- blade 16x68 ----------------
r = R(16, 68, None)
r.rect(0, 0, 16, 56, BM)
r.vline(0, 0, 56, BS); r.vline(1, 0, 56, BH); r.vline(2, 0, 56, BH); r.vline(3, 0, 56, B)
r.vline(12, 0, 56, B); r.vline(13, 0, 56, BH); r.vline(14, 0, 56, BH); r.vline(15, 0, 56, BS)
r.vline(4, 0, 56, BS); r.vline(11, 0, 56, BD)
r.rect(6, 0, 4, 56, G); r.vline(6, 0, 56, GH); r.vline(7, 0, 56, (255, 238, 176)); r.vline(8, 0, 56, G); r.vline(9, 0, 56, GS)
r.vline(5, 0, 56, BS); r.vline(10, 0, 56, BD)
for cy in (9, 20, 31, 42, 51):
    r.dia(7.5, cy, 2.4, 2.4, GH, edge=(255, 244, 190), hi=WHH)
    r.px(6, cy, WHH); r.px(9, cy, GS)
for y in (15, 26, 37, 47):
    r.px(3, y, BD); r.px(12, y, BD)
r.rect(6, 54, 4, 2, GH); r.hline(6, 54, 4, (255, 244, 190)); r.px(9, 55, GS)
for i in range(12):
    y = 56 + i
    frac = i / 11.0
    halfw = 1.2 + 6.8 * (frac ** 0.8)
    xa = max(0, int(round(8 - halfw))); xb = min(16, int(round(8 + halfw)))
    for x in range(xa, xb):
        c = B
        if i < 2:
            c = BH
        else:
            if x == xa: c = BH
            elif x == xb - 1: c = BD
            elif x <= xa + 1: c = BH
            elif x >= xb - 2: c = BS
            if 6 <= x <= 9 and i >= 3:
                c = GH if x <= 7 else (G if x == 8 else GS)
                if x == 7 and i < 5: c = (255, 240, 180)
        r.px(x, y, c)
regions["blade"] = r


# ---------------- wing_long 18x64 (cutout) ----------------
def feather(r, x0, x1, top, tip, base, hi, sh, tip_h=6, shaft=True):
    cx = (x0 + x1 - 1) / 2.0
    half = (x1 - x0) / 2.0
    for y in range(top, tip + 1):
        rem = tip - y
        if rem < 5:
            hw = half * (0.22 + 0.78 * ((rem + 1) / 6.0)) ** 0.75
        else:
            hw = half
        xa = int(math.ceil(cx - hw + 0.001)); xb = int(math.floor(cx + hw - 0.001)) + 1
        xa = max(xa, x0); xb = min(xb, x1)
        if xb <= xa:
            xa = int(round(cx - 0.5)); xb = xa + 1
        for x in range(xa, xb):
            c = base
            if x == xa: c = hi
            elif x == xb - 1: c = sh
            elif shaft and abs(x - cx) < 0.6: c = hi
            if y >= tip - tip_h + 1:
                k = int((y - (tip - tip_h + 1)) * 6 / max(1, tip_h - 1))
                k = min(5, max(0, k))
                c = (GH, GH, GL, G, GS, GD)[k]
                if x == xb - 1: c = GS if k < 4 else GD
                if x == xa: c = GH
            r.px(x, y, c)


r = R(18, 64, None)
feather(r, 0, 8, 0, 49, WHT, WHH, WHS, 6)
feather(r, 10, 18, 0, 52, WHT, WHH, WHS, 6)
feather(r, 5, 13, 1, 63, WHH, WHH, WHS, 7)
for y in range(2, 44, 6):
    r.px(0, y, WHS) if False else None
r.px(0, 2, G); r.px(1, 2, GH); r.px(0, 3, GH); r.px(2, 2, GL)
r.px(17, 2, G); r.px(16, 2, GH); r.px(17, 3, GS); r.px(15, 2, GL)
regions["wing_long"] = r

# ---------------- wing_cover 20x40 (cutout) ----------------
r = R(20, 40, None)
feather(r, 0, 9, 0, 11, WHT, WHH, WHS, 3, False)
feather(r, 11, 20, 0, 11, WHT, WHH, WHS, 3, False)
feather(r, 5, 15, 0, 14, WHH, WHH, WHS, 4, False)
feather(r, 0, 9, 10, 24, WHT, WHH, WHS, 4, False)
feather(r, 11, 20, 10, 23, WHT, WHH, WHS, 4, False)
feather(r, 5, 15, 10, 27, WHH, WHH, WHS, 4, False)
feather(r, 0, 10, 22, 37, WHT, WHH, WHS, 4, False)
feather(r, 10, 20, 22, 36, WHT, WHH, WHS, 4, False)
feather(r, 4, 16, 23, 39, WHH, WHH, WHS, 5, False)
regions["wing_cover"] = r

# ---------------- packing ----------------
placed = [(0, 0, 128, 8)]
T = {}
for i, name in enumerate(["white", "white_hi", "white_sh", "gold", "gold_hi", "gold_dk", "blade", "blade_hi", "blade_sh", "dark", "gray", "gem", "grip", "cream", "gold_trim", "empty"]):
    T[name] = [i * 8, 0, i * 8 + 8, 8]


def fits(x, y, w, h):
    if x + w > W or y + h > H: return False
    for (px, py, pw, ph) in placed:
        if not (x + w <= px or px + pw <= x or y + h <= py or py + ph <= y):
            return False
    return True


order = sorted(regions.items(), key=lambda kv: (-max(kv[1].w, kv[1].h), -kv[1].w * kv[1].h, kv[0]))
for name, r in order:
    ok = False
    for y in range(8, H - r.h + 1):
        for x in range(0, W - r.w + 1):
            if fits(x, y, r.w, r.h):
                placed.append((x, y, r.w, r.h)); T[name] = [x, y, x + r.w, y + r.h]; ok = True; break
        if ok: break
    if not ok:
        raise SystemExit("PACK FAILED for " + name + " %dx%d" % (r.w, r.h))

canvas = [[(0, 0, 0, 0) for _ in range(W)] for _ in range(H)]
for i, name in enumerate(["white", "white_hi", "white_sh", "gold", "gold_hi", "gold_dk", "blade", "blade_hi", "blade_sh", "dark", "gray", "gem", "grip", "cream", "gold_trim", "empty"]):
    tr = tiles[name]
    for y in range(8):
        for x in range(8):
            canvas[y][i * 8 + x] = tr.d[y][x]
for name, r in regions.items():
    ox, oy = T[name][0], T[name][1]
    for y in range(r.h):
        for x in range(r.w):
            canvas[oy + y][ox + x] = r.d[y][x]

raw = b''
for row in canvas:
    raw += b'\x00' + b''.join(bytes(p) for p in row)


def chunk(t, d):
    return struct.pack('>I', len(d)) + t + d + struct.pack('>I', zlib.crc32(t + d) & 0xffffffff)


png = b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', W, H, 8, 6, 0, 0, 0)) + chunk(b'IDAT', zlib.compress(raw, 9)) + chunk(b'IEND', b'')
base = os.path.dirname(os.path.abspath(__file__))
open(os.path.join(base, 'celestial_paladin_texture.png'), 'wb').write(png)
open(os.path.join(base, 'uv_regions.json'), 'w').write(json.dumps(T, indent=1))
print('wrote', len(png), 'regions', len(T), 'fill rows maxY', max(p[1] + p[3] for p in placed))
for k, v in T.items():
    print(k, v)
