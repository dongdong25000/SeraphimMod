import math
from palette_canvas import *


def bevel_plate(rr, hi, light, base, sh, dark, inset=0):
    w, h = rr.w, rr.h
    x0, y0, x1, y1 = inset, inset, w - 1 - inset, h - 1 - inset
    if x1 < x0 or y1 < y0:
        return
    rr.rect(x0, y0, x1 - x0 + 1, y1 - y0 + 1, base)
    rr.hline(x0, y0, x1 - x0 + 1, hi)
    rr.vline(x0, y0, y1 - y0 + 1, hi)
    if x1 - x0 > 1:
        rr.hline(x0 + 1, y0 + 1, x1 - x0 - 1, light)
    if y1 - y0 > 1:
        rr.vline(x0 + 1, y0 + 1, y1 - y0 - 1, light)
    rr.hline(x0, y1, x1 - x0 + 1, dark)
    rr.vline(x1, y0, y1 - y0 + 1, dark)
    if x1 - x0 > 1:
        rr.hline(x0 + 1, y1 - 1, x1 - x0 - 1, sh)
    if y1 - y0 > 1:
        rr.vline(x1 - 1, y0 + 1, y1 - y0 - 1, sh)


def gold_frame(rr, x, y, w, h, t=1, outer=GD1, mid=G4, hi=G6, light=G5, sh=GD2):
    for i in range(t):
        xx, yy, ww, hh = x + i, y + i, w - 2 * i, h - 2 * i
        if ww <= 0 or hh <= 0:
            break
        rr.hline(xx, yy, ww, hi if i == 0 else light)
        rr.vline(xx, yy, hh, hi if i == 0 else light)
        rr.hline(xx, yy + hh - 1, ww, outer if i == t - 1 else sh)
        rr.vline(xx + ww - 1, yy, hh, outer if i == t - 1 else sh)
    if t >= 2:
        rr.hline(x + 1, y + 1, w - 2, mid)
        rr.vline(x + 1, y + 1, h - 2, mid)
        rr.hline(x + 1, y + h - 2, w - 2, sh)
        rr.vline(x + w - 2, y + 1, h - 2, sh)


def rivet(rr, x, y, c1=G6, c2=GD2):
    rr.px(x, y, c1); rr.px(x + 1, y, G5); rr.px(x, y + 1, G5); rr.px(x + 1, y + 1, c2)


def gem_px(rr, cx, cy, r, palette=(GE0, GE1, GE2, GE3, GE4)):
    hi, l, m, d, o = palette
    for yy in range(int(cy - r - 1), int(cy + r + 2)):
        for xx in range(int(cx - r - 1), int(cx + r + 2)):
            dd = abs(xx - cx) + abs(yy - cy)
            if dd <= r:
                if dd <= r * 0.35 and xx <= cx and yy <= cy:
                    c = hi
                elif dd <= r * 0.45:
                    c = l
                elif dd <= r * 0.78:
                    c = m
                else:
                    c = d if (xx - cx) + (yy - cy) >= 0 else m
                rr.px(xx, yy, c)
    rr.px(int(cx - r * 0.4), int(cy - r * 0.4), hi)


def sun_motif(rr, cx, cy, r, frame=G4, hi=G6, dark=GD2, core=(GE0, GE1, GE2, GE3, GE4)):
    for i in range(8):
        ang = i * math.pi / 4
        for t in range(int(r * 0.85), int(r * 1.35) + 1):
            x = int(round(cx + math.cos(ang) * t))
            y = int(round(cy + math.sin(ang) * t))
            if t <= int(r * 1.02):
                rr.px(x, y, hi)
            else:
                rr.px(x, y, frame if i % 2 == 0 else dark)
    rr.diamond(cx, cy, r * 0.85, r * 0.85, frame, edge=dark, hi=hi)
    gem_px(rr, cx, cy, r * 0.5, core)


def vertical_folds(rr, x, y, w, h, light=WH1, base=WH2, sh=WH3, period=6):
    rr.rect(x, y, w, h, base)
    for i in range(x + 2, x + w - 1, period):
        rr.vline(i, y, h, light)
        rr.vline(i + 1, y, h, WH0)
        rr.vline(i + 2, y, h, sh)
        rr.vline(i + 3, y, h, WH3)


def feather_region(w, h, style, part):
    """Ivory/cool-white feather with crisp rachis, shaded outer vane and pale-gold root."""
    rr = R(w, h)
    cx = w // 2
    warm = style == 'long'
    dark = CW4 if not warm else F4
    shade = CW3 if not warm else F3
    base = CW2 if not warm else F2
    light = CW1 if not warm else F1
    hi = CW0 if not warm else F0
    # vane silhouette with alpha-cut notches and pointed bottom corners
    for y in range(h):
        for x in range(w):
            rr.px(x, y, base)
    # outer-edge shading (right side darker, left side brighter)
    for y in range(h):
        for x in range(w):
            if x == 0:
                rr.px(x, y, hi if y > 1 else PG0)
            elif x == 1:
                rr.px(x, y, light)
            elif x == w - 1:
                rr.px(x, y, dark if y > 1 else PG2)
            elif x == w - 2:
                rr.px(x, y, shade)
    # notched alpha cutouts on both edges (deterministic irregular barbs)
    for y in range(3, h - 2, 5):
        rr.clear(0, y, 1, 1)
        rr.clear(w - 1, y + 2, 1, 1)
        if (y // 5) % 2 == 0:
            rr.clear(1, y + 3, 1, 1)
            rr.clear(w - 2, y + 1, 1, 1)
    # bottom corners cut for soft point
    bw = max(1, w // 4)
    for i in range(bw):
        rr.clear(0 + i, h - 1 - i, 1, i + 1)
        rr.clear(w - 1 - i, h - 1 - i, 1, i + 1)
    # rachis / central shaft
    for y in range(h):
        if y < 2:
            continue
        rr.px(cx, y, F0 if warm else CW0)
        if y < h - 2:
            rr.px(cx + 1, y, shade)
        if 1 < y < h - 3:
            rr.px(cx - 1, y - 1, light)
    # diagonal barbs (subtle grouped shadow/light clusters)
    for y in range(4, h - 4, 3):
        if (y // 3) % 2 == 0:
            rr.px(cx - 3, y, light); rr.px(cx - 4, y + 1, light)
            rr.px(cx + 3, y + 1, shade)
        else:
            rr.px(cx - 2, y, hi); rr.px(cx + 2, y + 2, shade)
    if part == 'body':
        # pale gold quill root band at top (roots only)
        root_h = max(3, min(6, h // 8))
        for y in range(0, root_h):
            for x in range(w):
                if rr.get(x, y)[3] == 0:
                    continue
                if y == 0:
                    rr.px(x, y, PG1 if 1 <= x < w - 1 else PG2)
                elif y < root_h - 1:
                    rr.px(x, y, PG0 if x < cx else PG1)
                else:
                    rr.px(x, y, PG2)
        # thin gold chevron line separating quill from vane
        for x in range(w):
            if rr.get(x, root_h)[3]:
                rr.px(x, root_h, PG2 if x != cx else PG0)
        # bright vane highlight cluster below root
        rr.vline(cx - 2, root_h + 2, min(6, h - root_h - 4), hi)
        rr.px(cx - 3, root_h + 3, hi)
    elif part == 'tip1':
        # gold-white tip accent band at very bottom
        for y in range(h - 3, h):
            for x in range(w):
                if rr.get(x, y)[3]:
                    rr.px(x, y, PG0 if y == h - 3 else (PG1 if y == h - 2 else PG2))
    elif part == 'tip2':
        # pointed final tip with bright gleam
        for y in range(h - 2, h):
            for x in range(w):
                if rr.get(x, y)[3]:
                    rr.px(x, y, PG1 if y == h - 2 else PG2)
        rr.px(cx, h - 1, PG0)
    return rr


def build_regions():
    RG = {}

    # ---------------- Tiles ----------------
    def tile(name, w, h, hi, light, base, sh, dark, rivets=False, extra=None):
        rr = R(w, h)
        bevel_plate(rr, hi, light, base, sh, dark)
        if rivets:
            rivet(rr, 2, 2); rivet(rr, w - 4, 2); rivet(rr, 2, h - 4); rivet(rr, w - 4, h - 4)
        if extra:
            extra(rr)
        RG[name] = rr

    RG['empty'] = R(8, 8)
    tile('w_plate', 16, 16, WH0, WH1, WH2, WH3, WH4)
    tile('w_hi', 16, 16, CW0, WH0, WH1, WH2, WH3)
    tile('w_sh', 16, 16, WH2, WH3, WH3, WH4, WH5)
    tile('w_dark', 16, 16, WH4, WH4, WH5, WH5, DM2)
    tile('g_plate', 16, 16, G6, G5, G4, G3, GD2)
    tile('g_hi', 16, 16, G6, G5, G5, G4, G3)
    tile('g_dark', 16, 16, G5, G4, G3, GD2, GD1)
    tile('g_bronze', 16, 16, G3, G3, GD2, GD1, GD0)
    tile('steel', 16, 16, CW0, CW1, CW2, CW3, CW4)
    tile('darkmetal', 16, 16, DM3, DM2, DM1, DM1, DM0)
    tile('brown', 16, 16, BR2, BR2, BR1, BR0, BR0)

    def _feat_side(rr):
        for y in range(3, rr.h, 5):
            rr.px(3, y, F0); rr.px(4, y + 1, F1)
            rr.px(rr.w - 4, y + 2, F4)
    tile('feather_side', 16, 16, F0, F1, F2, F3, F4, extra=_feat_side)
    tile('feather_edge', 16, 16, F1, F2, F3, F4, CW4)
    tile('cream', 16, 16, WH0, WH1, WH1, WH2, WH3)

    # ---------------- HEAD ----------------
    # helmet back shell
    rr = R(40, 28)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 40, 28, 1)
    rr.rect(15, 2, 10, 24, WH1)
    rr.vline(15, 2, 24, WH0); rr.vline(24, 2, 24, WH3)
    for y in (6, 10, 14, 18, 22):
        rr.hline(17, y, 6, WH2)
        rr.px(19, y, WH3)
    for sx in (5, 31):
        for y in (5, 8, 11, 14, 17, 20):
            rr.hline(sx, y, 4, WH4)
            rr.hline(sx, y - 1, 4, WH0)
    rivet(rr, 4, 4); rivet(rr, 34, 4); rivet(rr, 4, 22); rivet(rr, 34, 22)
    RG['helm_back'] = rr

    # exposed side panel of the helm core (vent flutes + gold temple strip)
    rr = R(28, 18)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 28, 18, 1)
    for x in (5, 9, 13):
        rr.vline(x, 4, 10, WH4)
        rr.vline(x + 1, 4, 10, WH0)
    for y in range(1, 17):
        rr.px(22, y, GD2); rr.px(23, y, G4); rr.px(24, y, G6); rr.px(25, y, G4); rr.px(26, y, GD2)
    rr.vline(27, 1, 16, GD1)
    rr.diamond(19, 9, 1.6, 2.2, GE1, edge=GE3, hi=GE0)
    rivet(rr, 3, 3); rivet(rr, 3, 13)
    RG['helmet_side'] = rr

    # single main face mask front: chin trim, gold nasal ridge, mouth grille, scrolls
    rr = R(36, 18)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    rr.hline(2, 1, 32, WH3)
    rr.vline(6, 3, 11, WH0); rr.vline(7, 3, 11, WH1)
    rr.vline(29, 3, 11, WH0); rr.vline(28, 3, 11, WH1)
    rr.vline(9, 3, 12, WH3); rr.vline(26, 3, 12, WH3)
    for gx in (10, 21):
        rr.rect(gx, 8, 5, 5, DM0)
        rr.hline(gx + 1, 8, 3, DM1); rr.hline(gx + 1, 12, 3, DM1)
        for gy in (9, 11):
            rr.hline(gx + 1, gy, 3, GD2)
            rr.px(gx + 2, gy, G4)
    for y in range(1, 15):
        rr.px(16, y, GD2); rr.px(17, y, G4); rr.px(18, y, G6); rr.px(19, y, G4)
    rr.diamond(17.5, 5, 1.6, 2.2, GE1, edge=GE3, hi=GE0)
    rr.hline(1, 15, 34, G4); rr.hline(1, 16, 34, GD2); rr.hline(1, 17, 34, GD1)
    rr.diamond(17.5, 16, 1.7, 1.7, GE1, edge=GE3, hi=GE0)
    rr.diamond(5, 11, 1.6, 2.0, G4, edge=GD2, hi=G6)
    rr.diamond(30, 11, 1.6, 2.0, G4, edge=GD2, hi=G6)
    rivet(rr, 3, 4); rivet(rr, 31, 4)
    RG['helmet_face'] = rr

    # narrow eye band: dark slit with two stern glowing gold eyes
    rr = R(40, 8, DM0)
    rr.hline(0, 0, 40, DM2); rr.vline(0, 0, 8, DM2)
    rr.hline(0, 7, 40, DM0); rr.vline(39, 0, 8, DM0)
    rr.rect(1, 1, 38, 6, DM0)
    rr.vline(19, 1, 6, DM2); rr.vline(20, 1, 6, DM1)

    def glow_eye(x0, outer_left, length=12):
        for i in range(length):
            x = x0 + i if outer_left else x0 - i
            t = i / (length - 1.0)
            top = 1 + int(round(t * 3))
            if i < 1: cols = (EO, EY, EO)
            elif i < 3: cols = (EY, E1, EY)
            elif i >= length - 2: cols = (E1, E1, EO)
            else: cols = (EY, E0, EY)
            for k, c in enumerate(cols):
                y = top + k
                if 1 <= y <= 6:
                    rr.px(x, y, c)
            if 3 <= i <= 8:
                rr.px(x, top, E0)

    glow_eye(3, True)
    glow_eye(36, False)
    RG['eye_band'] = rr

    # gold brow plate with stern swept V
    rr = R(48, 8)
    bevel_plate(rr, G6, G5, G4, G3, GD2)
    for x in range(48):
        t = abs(x - 23.5) / 24.0
        drop = int(round(t * 2))
        for y in range(0, drop):
            rr.px(x, y, GD1)
        if drop > 0:
            rr.px(x, drop, G6 if drop < 2 else G5)
    rr.hline(0, 7, 48, GD1)
    for x in range(3, 45, 4):
        rr.px(x, 6, GD1); rr.px(x + 1, 6, GD2)
    rr.diamond(23.5, 4, 2.6, 2.6, G5, edge=GD2, hi=G6)
    rr.diamond(23.5, 4, 1.3, 1.3, GE1, edge=GE3, hi=GE0)
    for i in range(9):
        rr.px(8 + i, 5 - i // 3, G5)
        rr.px(39 - i, 5 - i // 3, G5)
    rivet(rr, 3, 3); rivet(rr, 43, 3)
    RG['helm_brow'] = rr

    # cheek guard front trim strip
    rr = R(12, 28)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 12, 28, 1)
    rr.rect(2, 2, 8, 24, WH1)
    rr.vline(2, 2, 24, WH0); rr.vline(9, 2, 24, WH3)
    rr.hline(3, 3, 6, WH0)
    for i in range(5):
        rr.px(3 + i, 8 + i, G4); rr.px(3 + i, 9 + i, GD2)
    rr.hline(3, 14, 6, WH3); rr.hline(3, 15, 6, WH0)
    rr.diamond(5.5, 19, 1.8, 2.6, GE1, edge=GE3, hi=GE0)
    rivet(rr, 3, 4); rivet(rr, 7, 4)
    RG['cheek_front'] = rr

    # cheek guard outer face: gold emblem on white side plate
    rr = R(16, 28)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 16, 28, 1, outer=GD1, mid=G4, hi=G6, light=G5, sh=GD2)
    rr.rect(6, 2, 4, 24, G4)
    rr.vline(6, 2, 24, G5); rr.vline(7, 2, 24, G6); rr.vline(9, 2, 24, GD2)
    rr.diamond(7.5, 7, 2.6, 3.2, GE1, edge=GE3, hi=GE0)
    rr.diamond(7.5, 21, 2.4, 3.0, G5, edge=GD2, hi=G6)
    for y in (14, 16):
        rr.hline(2, y, 3, WH3); rr.hline(11, y, 3, WH3)
    RG['helm_side_plate'] = rr

    # crown circlet front: ivory enamel band with gold rims and gems
    rr = R(56, 8)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 56, 8, 1)
    for x in range(5, 51, 5):
        rr.vline(x, 2, 4, WH3); rr.vline(x + 1, 2, 4, WH0)
    for x in (9, 46):
        rr.diamond(x, 3.5, 1.8, 2.2, G4, edge=GD2, hi=G6)
    rr.diamond(27.5, 3.5, 3.2, 3.6, G4, edge=GD2, hi=G6)
    rr.diamond(27.5, 3.5, 1.7, 2.0, GE1, edge=GE3, hi=GE0)
    RG['crown_front'] = rr

    rr = R(56, 8)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 56, 8, 1)
    for x in range(5, 51, 5):
        rr.vline(x, 2, 4, WH3); rr.vline(x + 1, 2, 4, WH0)
    rr.diamond(27.5, 3.5, 2.4, 2.6, G4, edge=GD2, hi=G6)
    RG['crown_back'] = rr

    rr = R(56, 8)
    bevel_plate(rr, G6, G5, G4, G3, GD2)
    gold_frame(rr, 0, 0, 56, 8, 1)
    for x in range(6, 50, 8):
        rr.rect(x, 2, 4, 4, WH2)
        rr.hline(x, 2, 4, WH0); rr.hline(x + 1, 5, 3, WH3); rr.vline(x + 3, 3, 2, WH3)
    rr.diamond(27.5, 3.5, 2.0, 2.4, GE1, edge=GE3, hi=GE0)
    RG['crown_side'] = rr

    # top of the gold circlet
    rr = R(32, 32)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 32, 32, 4, outer=GD1, mid=G4, hi=G6, light=G5, sh=GD2)
    rr.inner_frame(6, 6, 20, 20, WH0, 1)
    rr.inner_frame(7, 7, 18, 18, WH3, 1)
    for (gx, gy) in ((10, 10), (21, 10), (10, 21), (21, 21)):
        rr.diamond(gx, gy, 2.0, 2.0, G4, edge=GD2, hi=G6)
    rr.diamond(15.5, 15.5, 5.0, 5.0, G4, edge=GD2, hi=G6)
    rr.diamond(15.5, 15.5, 2.6, 2.6, GE1, edge=GE3, hi=GE0)
    RG['crown_top'] = rr

    # central crown crest: stepped gold, glowing gem (painted taper at the top)
    rr = R(14, 24)
    bevel_plate(rr, G6, G5, G4, G3, GD2)
    for y in range(0, 12):
        cut = int(round((12 - y) * 0.45))
        for k in range(cut):
            rr.px(k, y, GD1)
            rr.px(13 - k, y, GD0 if k else GD2)
    rr.vline(6, 2, 20, G6); rr.vline(7, 2, 20, G5)
    rr.diamond(6.5, 8, 3.4, 5.6, G3, edge=GD2, hi=G5)
    rr.diamond(6.5, 8, 2.2, 3.8, GE1, edge=GE3, hi=GE0)
    rr.diamond(6.5, 18, 1.8, 2.4, G5, edge=GD2, hi=G6)
    rr.hline(2, 22, 10, G6); rr.hline(2, 23, 10, GD2)
    RG['crown_spire'] = rr

    rr = R(16, 16)
    bevel_plate(rr, G6, G5, G4, G3, GD2)
    for i in range(16):
        rr.px(i, max(0, 12 - i), G6)
        rr.px(i, max(0, 13 - i), G5)
    rr.diamond(8, 10, 2.4, 2.8, GE1, edge=GE3, hi=GE0)
    RG['crown_fin'] = rr

    rr = R(14, 14)
    gem_px(rr, 6.5, 6.5, 5.0)
    rr.frame(GD2, 1)
    RG['gem_small'] = rr

    rr = R(12, 24)
    bevel_plate(rr, G6, G5, G4, G3, GD2)
    for i in range(18):
        rr.px(min(11, 2 + i // 2), 22 - i, G6)
        rr.px(min(11, 4 + i // 2), 22 - i, G4)
    rr.diamond(6, 16, 2.2, 3.2, GE1, edge=GE3, hi=GE0)
    RG['gold_fin'] = rr

    # radiant halo disc: gold square frame, glowing diamond ring, rays and sun gem
    rr = R(48, 48, DM0)
    for y in range(48):
        for x in range(48):
            if (x + y) % 4 == 0:
                rr.px(x, y, DM1)
    gold_frame(rr, 0, 0, 48, 48, 2, outer=GD1, mid=G4, hi=G6, light=G5, sh=GD2)
    for y in range(48):
        for x in range(48):
            dd = abs(x - 23.5) + abs(y - 23.5)
            if 17.0 <= dd <= 19.5:
                c = E1 if dd < 18.0 else (G6 if dd < 18.6 else G4)
                rr.px(x, y, c)
            elif 8.0 <= dd <= 9.6:
                rr.px(x, y, G5 if dd < 9.0 else GD2)
    for i in range(8):
        ang = i * math.pi / 4
        for t in range(10, 17):
            x = int(round(23.5 + math.cos(ang) * t))
            y = int(round(23.5 + math.sin(ang) * t))
            rr.px(x, y, GD2 if i % 2 else G3)
        for t in range(20, 23):
            x = int(round(23.5 + math.cos(ang) * t))
            y = int(round(23.5 + math.sin(ang) * t))
            rr.px(x, y, E0 if t < 22 else GE1)
    rr.diamond(23.5, 23.5, 6.5, 6.5, G4, edge=GD2, hi=G6)
    rr.diamond(23.5, 23.5, 3.6, 3.6, GE1, edge=GE3, hi=GE0)
    rr.diamond(23.5, 23.5, 1.5, 1.5, E0)
    RG['halo_disc'] = rr

    # ---------------- BODY ----------------
    # main sculpted breastplate: one texture holds frame, inner borders, arches, flutes, lames and sun rays
    rr = R(56, 30)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 56, 30, 2, outer=GD1, mid=G4, hi=G6, light=G5, sh=GD2)
    rr.inner_frame(4, 4, 48, 22, WH0, 1)
    rr.inner_frame(5, 5, 46, 20, WH3, 1)
    for sx in (-1, 1):
        for i in range(11):
            x = 27 + sx * (8 + i)
            y = 9 + int(round(i * 0.55))
            rr.px(x, y, WH0); rr.px(x, y + 1, WH3)
    rr.hline(10, 5, 36, WH3)
    rr.hline(12, 6, 32, WH2)
    for x in (8, 47):
        rr.vline(x, 8, 15, WH0); rr.vline(x + 1, 8, 15, WH3)
    for y in (23, 26):
        rr.hline(10, y, 36, WH3); rr.hline(10, y + 1, 36, WH0)
    rr.vline(27, 23, 5, WH2); rr.vline(28, 23, 5, WH3)
    for cx in (13, 42):
        rr.diamond(cx, 13, 2.4, 2.8, G4, edge=GD2, hi=G6)
        rr.px(cx, 13, GE1)
    # painted halo + rays around the 3D emblem boss (extends beyond the diamond)
    for y in range(30):
        for x in range(56):
            dd = abs(x - 27.5) + abs(y - 14.5)
            if 12.6 <= dd <= 13.6:
                rr.px(x, y, G5 if (x + y) % 2 else G4)
            elif 14.2 <= dd <= 14.9:
                rr.px(x, y, GD2)
    for i in range(8):
        ang = i * math.pi / 4
        L = 17 if i % 2 == 0 else 15
        for t in range(12, L):
            x = int(round(27.5 + math.cos(ang) * t))
            y = int(round(14.5 + math.sin(ang) * t))
            rr.px(x, y, G4 if i % 2 == 0 else GD2)
            if i % 2 == 0 and t < L - 3:
                rr.px(x, y, G5)
    sun_motif(rr, 27.5, 14.5, 4.6)
    rivet(rr, 6, 6); rivet(rr, 49, 6); rivet(rr, 6, 23); rivet(rr, 49, 23)
    RG['chest_plate'] = rr

    # chest side
    rr = R(28, 24)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 28, 24, 1)
    for y in (5, 9, 13, 17):
        rr.hline(4, y, 20, WH3); rr.hline(4, y + 1, 20, WH1)
        rr.px(6, y, WH0); rr.px(21, y + 1, WH4)
    rr.diamond(14, 11, 3.6, 4.4, G4, edge=GD2, hi=G6)
    RG['chest_side'] = rr

    # chest back
    rr = R(60, 28)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 60, 28, 2)
    rr.inner_frame(4, 4, 52, 20, WH0, 1)
    for sx in (-1, 1):
        for i in range(4):
            for j in range(12):
                x = int(30 + sx * (6 + j))
                y = int(14 + (j * 0.35 - i * 2.5) * sx)
                if 5 <= y < 23:
                    rr.px(x, y, WH3 if (i + j) % 2 else WH0)
    rr.diamond(29.5, 13, 6.5, 7.5, G4, edge=GD2, hi=G6)
    rr.diamond(29.5, 13, 3.4, 4.0, GE1, edge=GE3, hi=GE0)
    for y in (8, 12, 16, 20):
        rr.hline(9, y, 10, WH2); rr.hline(41, y, 10, WH2)
        rr.hline(9, y + 1, 10, WH1); rr.hline(41, y + 1, 10, WH1)
    rivet(rr, 5, 5); rivet(rr, 53, 5); rivet(rr, 5, 21); rivet(rr, 53, 21)
    RG['chest_back'] = rr

    # back spine ridge
    rr = R(12, 40)
    for y in range(40):
        for x in range(12):
            if x in (0, 11): c = GD1
            elif x in (1, 10): c = G3
            elif x in (2, 9): c = G5 if y % 6 < 4 else G4
            elif x in (3, 8): c = G4
            elif x in (4, 7): c = G3
            elif x == 5: c = G6
            else: c = G5
            rr.px(x, y, c)
    for y in (5, 13, 21, 29, 37):
        rr.diamond(5.5, y, 2.4, 2.8, GE1, edge=GE3, hi=GE0)
    RG['chest_spine'] = rr

    # emblem boss face: dark gold deep frame + bright gold + faceted radiant gem
    rr = R(24, 24)
    rr.rect(0, 0, 24, 24, GD1)
    gold_frame(rr, 0, 0, 24, 24, 2, outer=GD0, mid=G4, hi=G6, light=G5, sh=GD2)
    rr.rect(3, 3, 18, 18, GD1)
    rr.inner_frame(3, 3, 18, 18, GD2, 1)
    rr.diamond(11.5, 11.5, 7.4, 7.4, G4, edge=GD2, hi=G6)
    gem_px(rr, 11.5, 11.5, 5.0)
    rr.vline(11, 4, 3, G6); rr.vline(12, 4, 3, G5)
    RG['emblem_gem'] = rr

    # collar
    rr = R(56, 8)
    bevel_plate(rr, G6, G5, G4, G3, GD2)
    gold_frame(rr, 0, 0, 56, 8, 1)
    for x in range(6, 50, 6):
        rr.vline(x, 2, 4, GD2); rr.px(x + 1, 2, G6)
        rr.px(x + 2, 4, G5)
    rr.diamond(27.5, 3.5, 3.0, 3.2, G3, edge=GD2, hi=G5)
    rr.diamond(27.5, 3.5, 1.8, 2.0, GE1, edge=GE3, hi=GE0)
    rivet(rr, 3, 3); rivet(rr, 50, 3)
    RG['collar_front'] = rr

    rr = R(56, 8)
    bevel_plate(rr, G5, G4, G3, GD2, GD1)
    gold_frame(rr, 0, 0, 56, 8, 1)
    for x in range(6, 50, 8):
        rr.rect(x, 3, 3, 2, GD1)
    RG['collar_back'] = rr

    rr = R(16, 8)
    bevel_plate(rr, G6, G5, G4, G3, GD2)
    gold_frame(rr, 0, 0, 16, 8, 1)
    rr.diamond(7.5, 3.5, 2.6, 2.4, GE1, edge=GE3, hi=GE0)
    RG['collar_side'] = rr

    # belt band front with integrated center buckle
    rr = R(56, 10)
    bevel_plate(rr, G6, G5, G4, G3, GD2)
    rr.hline(0, 3, 56, GD2); rr.hline(0, 7, 56, GD2)
    for x in range(3, 22, 4):
        rr.vline(x, 1, 8, G3); rr.vline(x + 1, 1, 8, G5)
    for x in range(31, 53, 4):
        rr.vline(x, 1, 8, G3); rr.vline(x + 1, 1, 8, G5)
    rr.rect(22, 0, 12, 10, G4)
    gold_frame(rr, 22, 0, 12, 10, 1, outer=GD1, mid=G5, hi=G6, sh=GD2)
    rr.diamond(27.5, 5, 4.2, 4.4, G3, edge=GD2, hi=G5)
    rr.diamond(27.5, 5, 2.2, 2.4, GE1, edge=GE3, hi=GE0)
    for x in (12, 43):
        rr.diamond(x, 5, 1.8, 2.2, GE1, edge=GE3, hi=GE0)
    RG['belt_front'] = rr

    rr = R(56, 10)
    bevel_plate(rr, G5, G4, G3, GD2, GD1)
    rr.hline(0, 3, 56, GD1); rr.hline(0, 7, 56, GD1)
    for x in range(4, 53, 5):
        rr.vline(x, 1, 8, GD2)
    rr.diamond(27.5, 5, 2.2, 2.4, G5, edge=GD2, hi=G6)
    RG['belt_back'] = rr

    rr = R(20, 10)
    bevel_plate(rr, G6, G5, G4, G3, GD2)
    rr.hline(0, 3, 20, GD2); rr.hline(0, 7, 20, GD2)
    rr.vline(3, 1, 8, G3); rr.vline(4, 1, 8, G5); rr.vline(15, 1, 8, G3); rr.vline(16, 1, 8, G5)
    rr.diamond(9.5, 5, 2.6, 3.0, GE1, edge=GE3, hi=GE0)
    RG['belt_side'] = rr

    # tabard main (vertical, gold borders, folds, sun emblem)
    rr = R(24, 44)
    vertical_folds(rr, 2, 0, 20, 44, WH0, WH1, WH2, 5)
    # gold side borders
    for y in range(44):
        for x in range(24):
            if x in (0, 1, 22, 23):
                c = GD1 if x in (0, 23) else (G4 if x in (1, 22) else G5)
                rr.px(x, y, c)
    rr.hline(0, 0, 24, G4); rr.hline(0, 1, 24, G5)
    rr.hline(0, 42, 24, GD2); rr.hline(0, 43, 24, GD1)
    # vertical inner trim lines
    rr.vline(4, 2, 40, G4); rr.vline(5, 2, 40, G5)
    rr.vline(19, 2, 40, G4); rr.vline(18, 2, 40, G5)
    # central emblem
    sun_motif(rr, 11.5, 15, 5.0)
    # vertical gold line + diamond
    rr.vline(11, 25, 14, G4); rr.vline(12, 25, 14, GD2)
    rr.diamond(11.5, 34, 2.2, 3.0, GE1, edge=GE3, hi=GE0)
    # bottom trim
    rr.hline(4, 40, 16, G3); rr.hline(4, 41, 16, GD2)
    RG['tabard_main'] = rr

    rr = R(20, 18)
    vertical_folds(rr, 2, 0, 16, 18, WH0, WH1, WH2, 5)
    for y in range(18):
        if y < 16:
            rr.px(0, y, G4); rr.px(1, y, G5); rr.px(18, y, G4); rr.px(19, y, GD2)
    # pointed lower shading
    for i in range(6):
        rr.hline(i, 12 + i // 2, 20 - 2 * i, WH2 if i % 2 else WH1)
    rr.hline(0, 16, 20, G4); rr.hline(0, 17, 20, GD2)
    rr.diamond(9.5, 6, 3.2, 4.0, G4, edge=GD2, hi=G6)
    rr.diamond(9.5, 6, 1.6, 2.0, GE1, edge=GE3, hi=GE0)
    RG['tabard_lower'] = rr

    rr = R(12, 12)
    rr.rect(0, 0, 12, 12, WH1)
    for y in range(12):
        rr.px(0, y, G4); rr.px(1, y, G5); rr.px(10, y, G4); rr.px(11, y, GD2)
    for i in range(6):
        rr.hline(i, 6 + i, 12 - 2 * i, WH2 if i % 2 else WH1)
    rr.hline(0, 10, 12, G4); rr.hline(0, 11, 12, GD2)
    rr.diamond(5.5, 4.5, 2.2, 2.6, G5, edge=GD2, hi=G6)
    RG['tabard_tip'] = rr

    rr = R(6, 44)
    bevel_plate(rr, G6, G5, G4, G3, GD2)
    for y in range(3, 41, 5):
        rr.px(2, y, G6); rr.px(3, y + 1, GD2); rr.px(2, y + 2, GE1)
    RG['tabard_trim'] = rr

    # back cape center
    rr = R(26, 52)
    vertical_folds(rr, 2, 0, 22, 52, WH0, WH1, WH2, 6)
    for y in range(52):
        rr.px(0, y, GD1); rr.px(1, y, G4); rr.px(2, y, G5)
        rr.px(23, y, G5); rr.px(24, y, G4); rr.px(25, y, GD1)
    rr.hline(0, 0, 26, G4); rr.hline(0, 1, 26, G5)
    rr.hline(0, 50, 26, GD2); rr.hline(0, 51, 26, GD1)
    rr.vline(5, 3, 46, G4); rr.vline(6, 3, 46, G5)
    rr.vline(20, 3, 46, G4); rr.vline(19, 3, 46, G5)
    # large winged sun emblem
    sun_motif(rr, 12.5, 16, 5.8)
    for sx in (-1, 1):
        for i in range(6):
            rr.px(int(12.5 + sx * (8 + i)), 16, G5 if i % 2 == 0 else G4)
            rr.px(int(12.5 + sx * (8 + i)), 17, GD2)
    rr.vline(12, 28, 17, G4); rr.vline(13, 28, 17, G3); rr.vline(12, 28, 17, G5)
    rr.diamond(12.5, 36, 2.6, 3.4, GE1, edge=GE3, hi=GE0)
    rr.diamond(12.5, 44, 2.0, 2.6, G4, edge=GD2, hi=G6)
    rr.hline(4, 48, 18, G3); rr.hline(4, 49, 18, GD2)
    RG['cape_back'] = rr

    rr = R(18, 46)
    vertical_folds(rr, 1, 0, 16, 46, WH0, WH1, WH2, 5)
    for y in range(46):
        rr.px(0, y, GD1); rr.px(1, y, G4); rr.px(2, y, G5)
        rr.px(15, y, G5); rr.px(16, y, G4); rr.px(17, y, GD1)
    rr.hline(0, 0, 18, G4); rr.hline(0, 1, 18, G5)
    rr.hline(0, 44, 18, GD2); rr.hline(0, 45, 18, GD1)
    rr.vline(4, 3, 40, G4); rr.vline(5, 3, 40, G5)
    rr.diamond(8.5, 12, 2.8, 3.6, G4, edge=GD2, hi=G6)
    rr.diamond(8.5, 12, 1.4, 1.8, GE1, edge=GE3, hi=GE0)
    for y in (24, 28, 32):
        rr.hline(5, y, 8, G4); rr.hline(5, y + 1, 8, G5)
    RG['cape_back_side'] = rr

    rr = R(14, 14)
    vertical_folds(rr, 1, 0, 12, 14, WH0, WH1, WH2, 4)
    for y in range(14):
        rr.px(0, y, G4); rr.px(1, y, G5); rr.px(12, y, G4); rr.px(13, y, GD2)
    for i in range(7):
        rr.hline(i, 7 + i, 14 - 2 * i, WH2 if i % 2 else WH1)
    rr.hline(0, 12, 14, G4); rr.hline(0, 13, 14, GD2)
    RG['cape_back_tip'] = rr

    # tasset side (hanging hip plate)
    rr = R(34, 28)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 34, 28, 2, outer=GD1, mid=G4, hi=G6, light=G5, sh=GD2)
    rr.inner_frame(5, 5, 24, 18, WH0, 1)
    rr.inner_frame(6, 6, 22, 16, WH3, 1)
    for y in (12, 19):
        rr.hline(4, y, 26, WH3); rr.hline(4, y + 1, 26, WH0)
    rr.diamond(16.5, 12, 5.6, 6.2, G4, edge=GD2, hi=G6)
    rr.diamond(16.5, 12, 2.8, 3.2, GE1, edge=GE3, hi=GE0)
    rivet(rr, 6, 5); rivet(rr, 26, 5); rivet(rr, 6, 21); rivet(rr, 26, 21)
    RG['tasset_side'] = rr

    # front fauld plates
    rr = R(18, 36)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 18, 36, 2)
    rr.inner_frame(5, 5, 8, 26, WH0, 1)
    for y in (12, 20, 28):
        rr.hline(3, y, 12, WH3); rr.hline(3, y + 1, 12, WH0)
    rr.diamond(8.5, 16, 3.6, 4.6, G4, edge=GD2, hi=G6)
    rr.diamond(8.5, 16, 1.8, 2.2, GE1, edge=GE3, hi=GE0)
    rivet(rr, 4, 4); rivet(rr, 12, 4); rivet(rr, 4, 31); rivet(rr, 12, 31)
    RG['fauld_front'] = rr

    # ---------------- PAULDRONS / ARMS ----------------
    rr = R(36, 20)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 36, 20, 2, outer=GD1, mid=G4, hi=G6, light=G5, sh=GD2)
    rr.inner_frame(5, 4, 26, 12, WH0, 1)
    rr.inner_frame(6, 5, 24, 10, WH3, 1)
    rr.diamond(17.5, 10, 6.0, 6.6, G4, edge=GD2, hi=G6)
    rr.diamond(17.5, 10, 3.0, 3.4, GE1, edge=GE3, hi=GE0)
    for sx in (8, 26):
        rr.vline(sx, 5, 10, WH3); rr.vline(sx + 1, 5, 10, WH0)
    rivet(rr, 5, 4); rivet(rr, 29, 4); rivet(rr, 5, 15); rivet(rr, 29, 15)
    RG['pauldron_main_front'] = rr
    RG['pauldron_main_back'] = rr

    rr = R(34, 34)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 34, 34, 2, outer=GD1, mid=G4, hi=G6, light=G5, sh=GD2)
    rr.inner_frame(5, 5, 24, 24, WH0, 1)
    rr.inner_frame(6, 6, 22, 22, WH3, 1)
    for y in (12, 15, 18, 21):
        rr.hline(8, y, 18, WH3); rr.hline(8, y + 1, 18, WH0)
    rr.diamond(16.5, 17, 7.4, 8.6, G4, edge=GD2, hi=G6)
    rr.diamond(16.5, 17, 4.0, 4.8, G5, edge=GD2, hi=G6)
    rr.diamond(16.5, 17, 2.0, 2.4, GE1, edge=GE3, hi=GE0)
    rivet(rr, 5, 5); rivet(rr, 27, 5); rivet(rr, 5, 27); rivet(rr, 27, 27)
    RG['pauldron_main_top'] = rr

    # pauldron outer side face: fan crest ridges + gem
    rr = R(36, 20)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 36, 20, 2, outer=GD1, mid=G4, hi=G6, light=G5, sh=GD2)
    rr.inner_frame(5, 4, 26, 12, WH0, 1)
    rr.inner_frame(6, 5, 24, 10, WH3, 1)
    for x in (10, 14, 21, 25):
        rr.vline(x, 5, 10, WH3); rr.vline(x + 1, 5, 10, WH0)
    rr.diamond(17.5, 10, 6.0, 6.2, G4, edge=GD2, hi=G6)
    rr.diamond(17.5, 10, 3.0, 3.2, GE1, edge=GE3, hi=GE0)
    rivet(rr, 5, 4); rivet(rr, 29, 4); rivet(rr, 5, 15); rivet(rr, 29, 15)
    RG['pauldron_side'] = rr

    # outer shoulder rim plate (tall side)
    rr = R(32, 24)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 32, 24, 2, outer=GD1, mid=G4, hi=G6, light=G5, sh=GD2)
    rr.inner_frame(5, 5, 22, 14, WH0, 1)
    rr.inner_frame(6, 6, 20, 12, WH3, 1)
    rr.diamond(15.5, 12, 6.4, 7.4, G4, edge=GD2, hi=G6)
    rr.diamond(15.5, 12, 3.2, 3.8, GE1, edge=GE3, hi=GE0)
    rivet(rr, 5, 5); rivet(rr, 25, 5); rivet(rr, 5, 17); rivet(rr, 25, 17)
    RG['pauldron_outer'] = rr

    rr = R(12, 24)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 12, 24, 1)
    for y in range(4, 21, 3):
        rr.px(3 + (y % 2), y, WH0); rr.px(8, y + 1, WH3)
    RG['pauldron_outer_edge'] = rr

    # upper arm: one block, gold shoulder band painted at the top
    rr = R(16, 30)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 16, 30, 1)
    rr.rect(1, 1, 14, 4, G4)
    rr.hline(1, 1, 14, G6); rr.hline(1, 5, 14, GD2); rr.hline(1, 6, 14, G3)
    rr.vline(1, 1, 4, G5); rr.vline(14, 1, 4, GD2)
    for y in (10, 17, 24):
        rr.hline(3, y, 10, WH3); rr.hline(3, y + 1, 10, WH0)
        rr.px(4, y - 1, WH0); rr.px(11, y + 2, WH4)
    rr.diamond(7.5, 13, 2.6, 3.4, G4, edge=GD2, hi=G6)
    rr.diamond(7.5, 13, 1.3, 1.6, GE1, edge=GE3, hi=GE0)
    RG['arm_upper'] = rr

    # vambrace: one block, cuff band and filigree painted
    rr = R(22, 32)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 22, 32, 2, outer=GD1, mid=G4, hi=G6, light=G5, sh=GD2)
    rr.inner_frame(5, 4, 12, 20, WH0, 1)
    rr.inner_frame(6, 5, 10, 18, WH3, 1)
    rr.vline(10, 6, 18, G4); rr.vline(11, 6, 18, G5); rr.vline(12, 6, 18, GD2)
    rr.diamond(10.5, 10, 3.2, 3.8, G4, edge=GD2, hi=G6)
    rr.diamond(10.5, 10, 1.5, 1.8, GE1, edge=GE3, hi=GE0)
    rr.diamond(10.5, 18, 2.4, 3.0, G4, edge=GD2, hi=G6)
    for y in (14, 22):
        rr.hline(5, y, 12, WH3); rr.hline(5, y + 1, 12, WH0)
    rr.rect(1, 25, 20, 5, G4)
    rr.hline(1, 25, 20, G6); rr.hline(1, 26, 20, G5); rr.hline(1, 29, 20, GD2); rr.hline(1, 30, 20, GD1)
    rr.vline(1, 25, 5, G5); rr.vline(20, 25, 5, GD2)
    rr.diamond(10.5, 27, 2.4, 2.0, GE1, edge=GE3, hi=GE0)
    rivet(rr, 4, 4); rivet(rr, 16, 4)
    RG['vambrace'] = rr

    # elbow cop: gold framed cop with gem
    rr = R(24, 10)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 24, 10, 1, outer=GD1, mid=G4, hi=G6, light=G5, sh=GD2)
    rr.hline(3, 2, 18, WH0); rr.hline(3, 7, 18, WH3)
    rr.diamond(11.5, 4.5, 3.6, 3.2, G4, edge=GD2, hi=G6)
    rr.diamond(11.5, 4.5, 1.7, 1.6, GE1, edge=GE3, hi=GE0)
    RG['elbow_cop'] = rr

    # gauntlet fist
    rr = R(20, 20)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 20, 20, 2, outer=GD1, mid=G4, hi=G6, light=G5, sh=GD2)
    for y in (6, 10, 14):
        rr.hline(4, y, 12, WH3); rr.hline(4, y + 1, 12, WH0)
        rr.px(6, y, WH4); rr.px(10, y, WH4); rr.px(14, y, WH4)
    rr.diamond(9.5, 10, 5.0, 5.4, G4, edge=GD2, hi=G6)
    rr.diamond(9.5, 10, 2.4, 2.8, GE1, edge=GE3, hi=GE0)
    RG['gauntlet_fist'] = rr

    # ---------------- LEGS ----------------
    rr = R(20, 32)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 20, 32, 2, outer=GD1, mid=G4, hi=G6, light=G5, sh=GD2)
    rr.inner_frame(5, 5, 10, 22, WH0, 1)
    rr.inner_frame(6, 6, 8, 20, WH3, 1)
    rr.diamond(9.5, 12, 3.4, 4.6, G4, edge=GD2, hi=G6)
    rr.diamond(9.5, 12, 1.6, 2.2, GE1, edge=GE3, hi=GE0)
    rr.hline(5, 22, 10, WH3); rr.hline(5, 23, 10, WH0)
    rr.diamond(9.5, 26, 2.2, 2.6, G4, edge=GD2, hi=G6)
    RG['thigh_front'] = rr

    rr = R(26, 32)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 26, 32, 2, outer=GD1, mid=G4, hi=G6, light=G5, sh=GD2)
    rr.inner_frame(5, 5, 16, 22, WH0, 1)
    rr.inner_frame(6, 6, 14, 20, WH3, 1)
    for y in (11, 18, 25):
        rr.hline(4, y, 18, WH3); rr.hline(4, y + 1, 18, WH0)
    rr.diamond(12.5, 14, 4.0, 5.0, G4, edge=GD2, hi=G6)
    rr.diamond(12.5, 14, 1.8, 2.2, GE1, edge=GE3, hi=GE0)
    RG['thigh_outer'] = rr

    rr = R(20, 30)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 20, 30, 1)
    for y in (7, 12, 17, 22):
        rr.hline(4, y, 12, WH3); rr.hline(4, y + 1, 12, WH0)
    rr.vline(9, 4, 22, WH2); rr.vline(10, 4, 22, WH3)
    RG['thigh_back'] = rr

    # knee poleyn front: broad white plate + gold diamond gem
    rr = R(26, 14)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 26, 14, 2, outer=GD1, mid=G4, hi=G6, light=G5, sh=GD2)
    rr.inner_frame(5, 4, 16, 6, WH0, 1)
    rr.diamond(12.5, 6.5, 5.0, 4.6, G4, edge=GD2, hi=G6)
    rr.diamond(12.5, 6.5, 2.6, 2.4, G5, edge=GD2, hi=G6)
    rr.diamond(12.5, 6.5, 1.3, 1.3, GE1, edge=GE3, hi=GE0)
    RG['knee_guard'] = rr

    rr = R(20, 8)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 20, 8, 1, outer=GD1, mid=G4, hi=G6, light=G5, sh=GD2)
    rr.hline(3, 2, 14, WH0); rr.hline(3, 5, 14, WH3)
    rr.diamond(9.5, 3.5, 2.4, 2.2, G4, edge=GD2, hi=G6)
    rr.diamond(9.5, 3.5, 1.1, 1.1, GE1, edge=GE3, hi=GE0)
    RG['knee_side'] = rr

    rr = R(20, 8)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 20, 8, 1)
    rr.hline(4, 3, 12, WH3); rr.hline(4, 4, 12, WH0)
    rr.vline(9, 2, 4, WH2); rr.vline(10, 2, 4, WH3)
    RG['knee_back'] = rr

    # greave front: full white shin plate + central gold shin ridge
    rr = R(26, 36)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 26, 36, 2, outer=GD1, mid=G4, hi=G6, light=G5, sh=GD2)
    rr.inner_frame(5, 5, 16, 26, WH0, 1)
    rr.inner_frame(6, 6, 14, 24, WH3, 1)
    rr.rect(11, 7, 4, 22, G4)
    rr.vline(11, 7, 22, G5); rr.vline(12, 7, 22, G6); rr.vline(14, 7, 22, GD2)
    rr.diamond(12.5, 10, 2.4, 3.0, GE1, edge=GE3, hi=GE0)
    rr.diamond(12.5, 18, 2.0, 2.6, G5, edge=GD2, hi=G6)
    rr.diamond(12.5, 25, 2.0, 2.4, G5, edge=GD2, hi=G6)
    for y in (15, 22, 30):
        rr.hline(6, y, 5, WH3); rr.hline(15, y, 5, WH3)
        rr.hline(6, y + 1, 5, WH0); rr.hline(15, y + 1, 5, WH0)
    RG['greave_front'] = rr

    rr = R(26, 32)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 26, 32, 2, outer=GD1, mid=G4, hi=G6, light=G5, sh=GD2)
    rr.inner_frame(5, 5, 16, 22, WH0, 1)
    rr.inner_frame(6, 6, 14, 20, WH3, 1)
    for y in (11, 17, 23):
        rr.hline(4, y, 18, WH3); rr.hline(4, y + 1, 18, WH0)
    rr.vline(12, 7, 18, G4); rr.vline(13, 7, 18, G5)
    rr.diamond(12.5, 10, 3.0, 3.6, GE1, edge=GE3, hi=GE0)
    RG['greave_side'] = rr

    rr = R(20, 28)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 20, 28, 1)
    rr.vline(9, 3, 22, G4); rr.vline(10, 3, 22, G5)
    for y in (7, 13, 19):
        rr.hline(4, y, 5, WH3); rr.hline(4, y + 1, 5, WH0)
        rr.hline(11, y, 5, WH3); rr.hline(11, y + 1, 5, WH0)
    RG['greave_back'] = rr

    # boot front: heavy white boot + gold toe trim + sole shadow
    rr = R(28, 20)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 28, 20, 2, outer=GD1, mid=G4, hi=G6, light=G5, sh=GD2)
    rr.inner_frame(5, 4, 18, 8, WH0, 1)
    rr.inner_frame(6, 5, 16, 6, WH3, 1)
    for x in (9, 18):
        rr.vline(x, 5, 8, WH3); rr.vline(x + 1, 5, 8, WH0)
    rr.diamond(13.5, 9, 3.2, 3.0, G4, edge=GD2, hi=G6)
    rr.diamond(13.5, 9, 1.6, 1.5, GE1, edge=GE3, hi=GE0)
    rr.rect(1, 14, 26, 3, G4)
    rr.hline(1, 14, 26, G6); rr.hline(1, 15, 26, G5); rr.hline(1, 16, 26, GD2)
    rr.rect(2, 18, 24, 2, DM1); rr.hline(2, 18, 24, DM2)
    RG['boot_front'] = rr

    # boot side: white boot + gold ankle band + gem + sole
    rr = R(32, 16)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 32, 16, 2, outer=GD1, mid=G4, hi=G6, light=G5, sh=GD2)
    rr.inner_frame(5, 4, 22, 7, WH0, 1)
    rr.rect(1, 2, 30, 2, G4)
    rr.hline(1, 2, 30, G6); rr.hline(1, 4, 30, GD2)
    rr.diamond(15.5, 9, 3.0, 3.2, G4, edge=GD2, hi=G6)
    rr.diamond(15.5, 9, 1.5, 1.6, GE1, edge=GE3, hi=GE0)
    for x in (7, 24):
        rr.vline(x, 6, 6, WH3); rr.vline(x + 1, 6, 6, WH0)
    rr.rect(2, 13, 28, 2, DM1); rr.hline(2, 13, 28, DM2)
    RG['boot_side'] = rr

    rr = R(18, 14)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 18, 14, 1, outer=GD1, mid=G4, hi=G6, light=G5, sh=GD2)
    rr.hline(4, 4, 10, WH3); rr.hline(4, 5, 10, WH0)
    rr.vline(8, 3, 5, WH2); rr.vline(9, 3, 5, WH3)
    rr.rect(1, 11, 16, 2, DM1); rr.hline(1, 11, 16, DM2)
    RG['boot_heel'] = rr

    # ---------------- SWORD ----------------
    rr = R(18, 10)
    bevel_plate(rr, G6, G5, G4, G3, GD2)
    gold_frame(rr, 0, 0, 18, 10, 1)
    rr.diamond(8.5, 5, 3.4, 4.2, GE1, edge=GE3, hi=GE0)
    RG['sword_pommel'] = rr

    rr = R(12, 40)
    # dark leather / antique gold spiral wrap
    rr.rect(0, 0, 12, 40, BR1)
    for y in range(40):
        for x in range(12):
            pass
    for i in range(-40, 48, 5):
        for t in range(12):
            y = i + t
            if 0 <= y < 40:
                rr.px(t, y, BR2 if (t % 3 != 0) else BR0)
        for t in range(12):
            y = i + 2 + t
            if 0 <= y < 40:
                if 0 < t < 11:
                    rr.px(t, y, GD2 if t < 9 else GD1)
        for t in range(3, 9):
            y = i + 1 + t
            if 0 <= y < 40:
                rr.px(t, y, G4 if t < 6 else GD2)
    for y in range(40):
        rr.px(0, y, GD1); rr.px(1, y, GD2); rr.px(10, y, GD2); rr.px(11, y, GD1)
    RG['grip_wrap'] = rr

    rr = R(14, 8)
    bevel_plate(rr, G6, G5, G4, G3, GD2)
    rr.hline(0, 2, 14, G6); rr.hline(0, 5, 14, GD2)
    RG['grip_ring'] = rr

    # crossguard main bar
    rr = R(64, 12)
    bevel_plate(rr, G6, G5, G4, G3, GD2)
    gold_frame(rr, 0, 0, 64, 12, 2)
    rr.hline(4, 4, 56, G6); rr.hline(4, 5, 56, G5)
    for x in range(8, 56, 6):
        rr.vline(x, 3, 6, G3); rr.vline(x + 1, 3, 6, GD2)
        rr.px(x, 3, G6)
    # center wings
    for sx in (1, -1):
        cx = 31.5 + sx * 12
        rr.diamond(cx, 6, 5.0, 4.4, G5, edge=GD2, hi=G6)
        rr.diamond(cx, 6, 2.2, 2.2, GE1, edge=GE3, hi=GE0)
    RG['guard_front'] = rr

    rr = R(20, 14)
    bevel_plate(rr, G6, G5, G4, G3, GD2)
    gold_frame(rr, 0, 0, 20, 14, 1)
    rr.diamond(9.5, 6.5, 4.6, 5.2, G5, edge=GD2, hi=G6)
    rr.diamond(9.5, 6.5, 2.4, 2.8, GE1, edge=GE3, hi=GE0)
    RG['quillon'] = rr

    rr = R(16, 16)
    bevel_plate(rr, G6, G5, G4, G3, GD2)
    gold_frame(rr, 0, 0, 16, 16, 1)
    rr.diamond(7.5, 7.5, 5.6, 5.6, GE2, edge=GE4, hi=GE1)
    rr.diamond(7.5, 7.5, 3.4, 3.4, GE1, edge=GE2, hi=GE0)
    rr.diamond(7.5, 7.5, 1.6, 1.6, GE0)
    RG['guard_boss'] = rr

    # blade cutting bevel (silver-white with crisp edge light)
    rr = R(8, 92)
    for y in range(92):
        for x in range(8):
            if x == 0: c = CW4
            elif x == 1: c = CW3
            elif x == 2: c = CW1
            elif x == 3: c = CW0
            elif x == 4: c = CW1
            elif x == 5: c = CW2
            elif x == 6: c = CW3
            else: c = CW4
            rr.px(x, y, c)
    # bright edge band
    rr.rect(3, 0, 1, 92, CW0)
    rr.vline(2, 0, 92, CW1)
    rr.vline(4, 0, 92, CW2)
    # cool shadow bands
    for y in range(0, 92, 14):
        rr.rect(0, y, 1, 6, CW5)
        rr.rect(6, y + 7, 2, 5, CW4)
    # tiny glints
    for y in (10, 36, 62, 84):
        rr.px(2, y, CW0); rr.px(3, y, CW0); rr.px(4, y, CW1)
    RG['blade_bevel'] = rr

    # central gold-filled fuller strip
    rr = R(16, 92)
    # white-silver central body sides, gold channel center
    for y in range(92):
        for x in range(16):
            if x in (0, 15): c = CW3
            elif x in (1, 14): c = CW1
            elif x in (2, 13): c = CW0
            elif x in (3, 12): c = CW2
            elif x in (4, 11): c = CW5
            elif x in (5, 10): c = GD1
            elif x in (6, 9): c = G4
            elif x in (7, 8): c = G5
            else: c = G4
            rr.px(x, y, c)
    # gold channel highlight/shading
    rr.vline(7, 2, 88, G6)
    rr.vline(8, 2, 88, G5)
    rr.vline(9, 2, 88, GD2)
    rr.vline(6, 2, 88, G3)
    # recurring diamond runes along channel
    for y in (8, 22, 36, 50, 64, 78):
        rr.diamond(7.5, y, 2.4, 3.6, GE1, edge=GE3, hi=GE0)
        rr.px(7, y - 1, GE0)
        rr.hline(5, y + 4, 6, GD2)
        rr.hline(5, y - 4, 6, G6)
    # white-silver edge vertical gleams
    rr.vline(2, 0, 92, CW0)
    rr.vline(13, 0, 92, CW1)
    RG['blade_core'] = rr

    rr = R(12, 24)
    for y in range(24):
        for x in range(12):
            if x in (0, 11): c = CW4
            elif x in (1, 10): c = CW3
            elif x in (2, 9): c = CW1
            elif x in (3, 8): c = CW0
            elif x in (4, 7): c = CW2
            elif x in (5, 6): c = G4
            rr.px(x, y, c)
    rr.vline(5, 0, 24, G5); rr.vline(6, 0, 24, GD2)
    rr.diamond(5.5, 10, 1.8, 4.0, GE1, edge=GE3, hi=GE0)
    rr.rect(0, 20, 12, 4, CW2)
    rr.hline(0, 20, 12, CW0); rr.hline(0, 23, 12, CW4)
    RG['blade_tip_bevel'] = rr

    rr = R(8, 24)
    for y in range(24):
        for x in range(8):
            if x in (0, 7): c = G3
            elif x in (1, 6): c = G4
            elif x in (2, 5): c = G5
            elif x in (3, 4): c = G6 if y < 18 else GE1
            rr.px(x, y, c)
    rr.diamond(3.5, 12, 2.0, 5.0, GE1, edge=GE3, hi=GE0)
    RG['blade_tip_core'] = rr

    # ---------------- WINGS ----------------
    RG['feather_long_body'] = feather_region(18, 64, 'long', 'body')
    RG['feather_long_tip1'] = feather_region(14, 20, 'long', 'tip1')
    RG['feather_long_tip2'] = feather_region(10, 14, 'long', 'tip2')
    RG['feather_mid_body'] = feather_region(16, 48, 'mid', 'body')
    RG['feather_mid_tip1'] = feather_region(12, 16, 'mid', 'tip1')
    RG['feather_mid_tip2'] = feather_region(8, 12, 'mid', 'tip2')
    RG['feather_short_body'] = feather_region(16, 30, 'short', 'body')
    RG['feather_short_tip'] = feather_region(12, 12, 'short', 'tip1')

    rr = R(28, 16)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 28, 16, 2)
    for x in range(5, 23, 4):
        rr.vline(x, 4, 8, G4); rr.px(x, 4, G6)
    rr.diamond(13.5, 8, 3.0, 3.6, GE1, edge=GE3, hi=GE0)
    RG['wing_arm_plate'] = rr

    rr = R(24, 18)
    bevel_plate(rr, G6, G5, G4, G3, GD2)
    gold_frame(rr, 0, 0, 24, 18, 1, outer=GD1, mid=G5, hi=G6, sh=GD2)
    rr.diamond(11.5, 8.5, 6.6, 7.2, G3, edge=GD1, hi=G5)
    rr.diamond(11.5, 8.5, 3.8, 4.2, GE1, edge=GE3, hi=GE0)
    RG['wing_root'] = rr

    rr = R(14, 18)
    bevel_plate(rr, G6, G5, G4, G3, GD2)
    for i in range(14):
        y = 15 - i
        rr.px(min(13, 4 + i // 2), y, G6)
        rr.px(min(13, 5 + i // 2), y, G5)
        rr.px(min(13, 6 + i // 2), y, G4)
    rr.diamond(6, 11, 2.4, 3.4, GE1, edge=GE3, hi=GE0)
    RG['wing_claw'] = rr

    return RG


if __name__ == '__main__':
    regs = build_regions()
    print(len(regs), 'regions')
    for k, v in sorted(regs.items()):
        print(k, v.w, v.h)
