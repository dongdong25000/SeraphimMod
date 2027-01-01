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
    # vertical center panel
    rr.rect(15, 2, 10, 24, WH1)
    rr.vline(15, 2, 24, WH0); rr.vline(24, 2, 24, WH3)
    for y in (6, 10, 14, 18, 22):
        rr.hline(17, y, 6, WH2)
        rr.px(19, y, WH3)
    # side vent lines
    for sx in (5, 31):
        for y in (5, 8, 11, 14, 17, 20):
            rr.hline(sx, y, 4, WH4)
            rr.hline(sx, y - 1, 4, WH0)
    rivet(rr, 4, 4); rivet(rr, 34, 4); rivet(rr, 4, 22); rivet(rr, 34, 22)
    RG['helm_back'] = rr

    rr = R(10, 44)
    for y in range(44):
        for x in range(10):
            if x == 0: c = GD1
            elif x == 1: c = G4
            elif x == 2: c = G6
            elif x in (3, 4): c = G5 if (y // 3) % 2 == 0 else G4
            elif x == 5: c = G4
            elif x == 6: c = G3
            elif x == 7: c = GD2
            elif x == 8: c = GD1
            else: c = GD0
            rr.px(x, y, c)
    for y in (4, 10, 16, 22, 28, 34, 40):
        rr.diamond(4.5, y, 2.2, 2.2, GE1, edge=GE3, hi=GE0)
    RG['helm_back_spine'] = rr

    # brow plate: stern swept V-shape gold
    rr = R(40, 12)
    for y in range(12):
        for x in range(40):
            t = abs(x - 19.5) / 20.0
            drop = int(round((1 - t) * 3))
            if y < drop:
                rr.px(x, y, GD1)
            elif y == drop:
                rr.px(x, y, G6)
            elif y < 10:
                rr.px(x, y, G4 if y < 8 else G3)
            else:
                rr.px(x, y, GD2)
    # central crest notch
    rr.diamond(19.5, 6, 3.2, 3.2, G5, edge=GD2, hi=G6)
    rr.diamond(19.5, 6, 1.4, 1.4, GE1, edge=GE3, hi=GE0)
    for x in (6, 33):
        rivet(rr, x, 5)
    RG['helm_brow'] = rr

    rr = R(18, 8)
    bevel_plate(rr, G6, G5, G4, G3, GD2)
    rr.hline(2, 3, 14, G5)
    rg = 18  # noqa
    for x in range(3, 15, 3):
        rr.px(x, 4, GD2)
    RG['brow_wing'] = rr

    # dark visor recess
    rr = R(44, 12, DM0)
    bevel_plate(rr, DM3, DM2, DM1, DM1, DM0)
    rr.frame(DM0, 1)
    for x in range(3, 41, 4):
        rr.vline(x, 2, 8, DM2)
        rr.px(x, 2, DM3)
    rr.hline(3, 10, 38, DM0)
    RG['helm_visor'] = rr

    # glowing narrow eye slit
    rr = R(28, 7)
    for y in range(7):
        for x in range(28):
            if y in (0, 6):
                c = EO
            elif y in (1, 5):
                c = EY
            elif y in (2, 4):
                c = GE1
            else:
                c = GE0
            rr.px(x, y, c)
    # dark amber tips, hot white-gold core slightly inward from the outer end
    for y in range(7):
        rr.px(0, y, EO); rr.px(1, y, EO); rr.px(26, y, EO); rr.px(27, y, EO)
    rr.px(2, 3, EY); rr.px(25, 3, EY)
    rr.rect(10, 3, 9, 1, E1)
    rr.rect(13, 3, 4, 1, E0)
    RG['eye_slit'] = rr

    # cheek plate (nested white layers)
    rr = R(20, 30)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 20, 30, 1)
    # diagonal cheek ridge lines
    for i in range(8):
        rr.px(3 + i, 22 - i, WH0); rr.px(4 + i, 22 - i, WH3)
        rr.px(10 + i, 22 - i, WH0); rr.px(11 + i, 22 - i, WH3)
    for y in (6, 12, 18):
        rr.hline(3, y, 14, WH2)
        rr.hline(3, y + 1, 14, WH3)
    rivet(rr, 3, 4); rivet(rr, 15, 4); rivet(rr, 3, 24); rivet(rr, 15, 24)
    RG['helmet_cheek'] = rr

    rr = R(18, 20)
    bevel_plate(rr, CW0, WH1, WH1, WH2, WH3)
    gold_frame(rr, 0, 0, 18, 20, 1)
    rr.diamond(9, 10, 5.5, 7.0, WH2, edge=WH3, hi=WH0)
    rr.vline(9, 3, 14, WH0); rr.vline(10, 3, 14, WH3)
    RG['helmet_cheek_layer'] = rr

    # mouth grille
    rr = R(14, 8, DM0)
    rr.frame(DM2, 1)
    for x in (3, 6, 9, 12):
        rr.vline(x, 1, 6, G4 if x != 6 else G5)
        rr.px(x, 1, G6)
    RG['helmet_mouth'] = rr

    # chin guard
    rr = R(32, 10)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 32, 10, 1)
    rr.rect(11, 2, 10, 6, G4)
    rr.hline(12, 2, 8, G6); rr.vline(12, 2, 6, G5)
    rr.diamond(15.5, 5, 2.6, 2.6, GE1, edge=GE3, hi=GE0)
    RG['helmet_chin'] = rr

    # nasal ridge
    rr = R(8, 30)
    for y in range(30):
        for x in range(8):
            if x == 0: c = GD1
            elif x == 1: c = G3
            elif x == 2: c = G5
            elif x == 3: c = G6
            elif x == 4: c = G5
            elif x == 5: c = G4
            elif x == 6: c = G3
            else: c = GD2
            rr.px(x, y, c)
    rr.diamond(3.5, 8, 2.6, 3.2, GE1, edge=GE3, hi=GE0)
    RG['helmet_nasal'] = rr

    # side temple gold plate
    rr = R(26, 26)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 26, 26, 1, outer=GD1, mid=G4, hi=G6, sh=GD2)
    rr.diamond(13, 12, 6.5, 8.0, G4, edge=GD2, hi=G6)
    rr.diamond(13, 12, 3.0, 3.8, GE1, edge=GE3, hi=GE0)
    for y in range(4, 24, 4):
        rr.px(4, y, WH0); rr.px(21, y, WH3)
    RG['helmet_side_gold'] = rr

    rr = R(24, 20)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 24, 20, 1)
    for y in (5, 9, 13):
        rr.hline(4, y, 16, WH3)
        rr.hline(4, y + 1, 16, WH1)
    rivet(rr, 3, 3); rivet(rr, 19, 3); rivet(rr, 3, 15); rivet(rr, 19, 15)
    RG['helmet_side_lower'] = rr

    rr = R(14, 14)
    rr.diamond(6.5, 6.5, 6.5, 6.5, G4, edge=GD2, hi=G6)
    rr.diamond(6.5, 6.5, 3.4, 3.4, GE1, edge=GE3, hi=GE0)
    RG['helm_ear'] = rr

    # crown band front
    # crown band front: ivory-enamel circlet with gold rims and gems
    rr = R(48, 12)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 48, 12, 1)
    for x in range(4, 47, 6):
        rr.vline(x, 3, 6, WH3)
        rr.vline(x + 1, 3, 6, WH0)
    for x in (6, 41):
        rr.diamond(x, 6, 2.0, 2.4, G4, edge=GD2, hi=G6)
    rr.diamond(23.5, 6, 4.4, 5.2, G4, edge=GD2, hi=G6)
    rr.diamond(23.5, 6, 2.4, 3.0, GE1, edge=GE3, hi=GE0)
    RG['crown_front'] = rr

    rr = R(48, 12)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 48, 12, 1)
    for x in range(4, 47, 6):
        rr.vline(x, 3, 6, WH3)
        rr.vline(x + 1, 3, 6, WH0)
    RG['crown_back'] = rr

    rr = R(26, 12)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 26, 12, 1)
    for x in range(4, 25, 5):
        rr.px(x, 4, WH3); rr.px(x, 7, WH3); rr.px(x + 1, 4, WH0)
    RG['crown_side'] = rr

    # crown tiers
    rr = R(28, 12)
    bevel_plate(rr, G6, G5, G4, G3, GD2)
    # arch cutouts
    for i in range(3):
        ax = 4 + i * 9
        rr.rect(ax, 4, 5, 5, GD2)
        rr.rect(ax + 1, 5, 3, 3, GD1)
        rr.px(ax + 1, 5, G4)
    gold_frame(rr, 0, 0, 28, 12, 1)
    RG['crown_base'] = rr

    rr = R(14, 18)
    bevel_plate(rr, G6, G5, G4, G3, GD2)
    rr.vline(3, 3, 12, G6); rr.vline(10, 3, 12, GD2)
    rr.diamond(6.5, 8, 3.4, 5.4, GE1, edge=GE3, hi=GE0)
    RG['crown_spire'] = rr

    rr = R(10, 16)
    bevel_plate(rr, G6, G6, G5, G4, G3)
    rr.vline(3, 2, 12, G6); rr.vline(6, 2, 12, G4)
    rr.diamond(4.5, 8, 2.0, 3.6, GE1, edge=GE3, hi=GE0)
    RG['crown_spire_tip'] = rr

    rr = R(16, 16)
    bevel_plate(rr, G6, G5, G4, G3, GD2)
    # stepped diagonal shine
    for i in range(16):
        rr.px(i, max(0, 12 - i), G6)
        rr.px(i, max(0, 13 - i), G5)
    rr.diamond(8, 10, 2.4, 2.8, GE1, edge=GE3, hi=GE0)
    RG['crown_fin'] = rr

    # halo bright channel
    rr = R(40, 8)
    for y in range(8):
        for x in range(40):
            if y in (0, 7): c = GD2
            elif y in (1, 6): c = G4
            elif y in (2, 5): c = G6
            elif y in (3, 4): c = E1 if 4 < x < 35 else G5
            rr.px(x, y, c)
    for x in range(4, 36, 8):
        rr.px(x, 3, E0); rr.px(x + 1, 3, E1); rr.px(x, 4, E1)
    RG['halo_glow'] = rr

    rr = R(14, 14)
    gem_px(rr, 6.5, 6.5, 5.0)
    rr.frame(GD2, 1)
    RG['gem_small'] = rr

    # ---------------- BODY ----------------
    # chest outer layer
    rr = R(64, 28)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 64, 28, 2)
    # inner second white border
    rr.inner_frame(4, 4, 56, 20, WH0, 1)
    rr.inner_frame(5, 5, 54, 18, WH3, 1)
    # sculpted side flutes
    for sx in (8, 50):
        for y in range(7, 22):
            t = (y - 7) / 15.0
            x = int(sx + (3 if sx < 32 else -3) * math.sin(t * math.pi))
            rr.px(x, y, WH0); rr.px(x + 1, y, WH3)
    for y in (9, 13, 17, 21):
        rr.hline(13, y, 8, WH2); rr.hline(43, y, 8, WH2)
        rr.hline(13, y + 1, 8, WH0); rr.hline(43, y + 1, 8, WH0)
    rivet(rr, 5, 5); rivet(rr, 57, 5); rivet(rr, 5, 21); rivet(rr, 57, 21)
    RG['chest_outer'] = rr

    # chest mid sculpted breastplate
    rr = R(48, 26)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 48, 26, 1)
    # pectoral arch lines
    for sx in (1, -1):
        cx = 23.5 + sx * 11
        for i in range(8):
            rr.px(int(cx - sx * i), 6 + i, WH0)
            rr.px(int(cx - sx * i), 7 + i, WH3)
    # abdominal plates
    for y in (18, 21):
        rr.hline(8, y, 32, WH3)
        rr.hline(8, y + 1, 32, WH0)
    rr.vline(23, 16, 8, WH2); rr.vline(24, 16, 8, WH3)
    # upper center gem mount shadow ring (emblem covers most)
    rr.diamond(23.5, 11, 11.5, 10.5, WH1, edge=WH2, hi=WH0)
    rivet(rr, 3, 3); rivet(rr, 43, 3); rivet(rr, 3, 21); rivet(rr, 43, 21)
    RG['chest_mid'] = rr

    # small pec accent plate
    rr = R(24, 14)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 24, 14, 1)
    rr.diamond(11.5, 6.5, 4.0, 4.6, WH1, edge=WH3, hi=WH0)
    rr.diamond(11.5, 6.5, 1.6, 2.0, G4, edge=GD2, hi=G6)
    for x in (4, 19):
        rr.vline(x, 4, 6, WH3); rr.vline(x + 1, 4, 6, WH0)
    RG['chest_pec'] = rr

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
    # wing-like engraved lines from center
    for sx in (-1, 1):
        for i in range(4):
            for j in range(12):
                x = int(30 + sx * (6 + j))
                y = int(14 + (j * 0.35 - i * 2.5) * sx)
                if 5 <= y < 23:
                    rr.px(x, y, WH3 if (i + j) % 2 else WH0)
    # center medallion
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
            elif x in (5,): c = G6
            else: c = G5
            rr.px(x, y, c)
    for y in (5, 13, 21, 29, 37):
        rr.diamond(5.5, y, 2.4, 2.8, GE1, edge=GE3, hi=GE0)
    RG['chest_spine'] = rr

    # belt
    rr = R(52, 12)
    bevel_plate(rr, G6, G5, G4, G3, GD2)
    rr.hline(0, 3, 52, GD2); rr.hline(0, 8, 52, GD2)
    for x in range(4, 49, 5):
        rr.vline(x, 1, 9, G3); rr.vline(x + 1, 1, 9, G5)
    # center plate region for buckle covered; side studs
    for x in (11, 39):
        rr.diamond(x, 5.5, 2.2, 2.6, GE1, edge=GE3, hi=GE0)
    RG['belt_front'] = rr

    rr = R(52, 12)
    bevel_plate(rr, G5, G4, G3, GD2, GD1)
    rr.hline(0, 3, 52, GD1); rr.hline(0, 8, 52, GD1)
    for x in range(4, 49, 6):
        rr.vline(x, 1, 9, GD2)
    RG['belt_back'] = rr

    rr = R(28, 12)
    bevel_plate(rr, G6, G5, G4, G3, GD2)
    rr.hline(0, 3, 28, GD2); rr.hline(0, 8, 28, GD2)
    rr.diamond(13.5, 5.5, 3.2, 3.6, GE1, edge=GE3, hi=GE0)
    RG['belt_side'] = rr

    # belt buckle shield
    rr = R(18, 16)
    bevel_plate(rr, G6, G5, G4, G3, GD2)
    gold_frame(rr, 0, 0, 18, 16, 1)
    rr.diamond(8.5, 7.5, 6.2, 6.8, G3, edge=GD2, hi=G5)
    rr.diamond(8.5, 7.5, 3.7, 4.2, G5, edge=GD2, hi=G6)
    gem_px(rr, 8.5, 7.5, 2.6)
    RG['belt_buckle'] = rr

    rr = R(24, 24)
    # faceted diamond gem for chest core / belt
    rr.rect(0, 0, 24, 24, GE3)
    rr.diamond(11.5, 11.5, 11.5, 11.5, GE2, edge=GE4, hi=GE1)
    rr.diamond(11.5, 11.5, 8.0, 8.0, GE2, edge=GE3, hi=GE1)
    rr.diamond(11.5, 11.5, 5.0, 5.0, GE1, edge=GE2, hi=GE0)
    rr.diamond(11.5, 11.5, 2.4, 2.4, GE0)
    # facets
    for i in range(3):
        rr.px(7 + i, 5 + i, E0); rr.px(16 - i, 7 + i, GE3)
        rr.px(5 + i, 15 - i, GE2); rr.px(17 - i, 15 - i, GE4)
    RG['gem_diamond'] = rr

    # collar
    rr = R(44, 10)
    bevel_plate(rr, G6, G5, G4, G3, GD2)
    for x in range(4, 41, 5):
        rr.vline(x, 1, 8, GD2)
        rr.px(x + 1, 1, G6)
    rr.diamond(21.5, 5, 3.4, 3.8, GE1, edge=GE3, hi=GE0)
    rivet(rr, 3, 3); rivet(rr, 39, 3)
    RG['collar_front'] = rr

    rr = R(44, 10)
    bevel_plate(rr, G5, G4, G3, GD2, GD1)
    for x in range(4, 41, 6):
        rr.vline(x, 1, 8, GD1)
    RG['collar_back'] = rr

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
    rr = R(28, 34)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 28, 34, 2)
    rr.inner_frame(5, 5, 18, 24, WH0, 1)
    rr.inner_frame(6, 6, 16, 22, WH3, 1)
    # layered lames
    for y in (12, 20):
        rr.hline(3, y, 22, WH3); rr.hline(3, y + 1, 22, WH0)
    rr.diamond(13.5, 15, 5.4, 6.6, G4, edge=GD2, hi=G6)
    rr.diamond(13.5, 15, 2.6, 3.2, GE1, edge=GE3, hi=GE0)
    rivet(rr, 5, 5); rivet(rr, 21, 5); rivet(rr, 5, 27); rivet(rr, 21, 27)
    RG['tasset_side'] = rr

    rr = R(26, 12)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 26, 12, 1)
    rr.hline(4, 5, 18, WH3); rr.hline(4, 6, 18, WH0)
    rr.diamond(12.5, 6, 2.8, 3.2, G4, edge=GD2, hi=G6)
    RG['tasset_lame'] = rr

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

    rr = R(18, 14)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 18, 14, 1)
    rr.diamond(8.5, 7, 3.0, 3.4, G4, edge=GD2, hi=G6)
    rr.diamond(8.5, 7, 1.4, 1.6, GE1, edge=GE3, hi=GE0)
    RG['fauld_front_lower'] = rr

    # ---------------- ARMS ----------------
    rr = R(36, 20)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 36, 20, 2)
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
    gold_frame(rr, 0, 0, 34, 34, 2)
    rr.inner_frame(5, 5, 24, 24, WH0, 1)
    rr.inner_frame(6, 6, 22, 22, WH3, 1)
    # big shoulder fan crest
    for y in (12, 15, 18, 21):
        rr.hline(8, y, 18, WH3); rr.hline(8, y + 1, 18, WH0)
    rr.diamond(16.5, 17, 7.4, 8.6, G4, edge=GD2, hi=G6)
    rr.diamond(16.5, 17, 4.0, 4.8, G5, edge=GD2, hi=G6)
    rr.diamond(16.5, 17, 2.0, 2.4, GE1, edge=GE3, hi=GE0)
    rivet(rr, 5, 5); rivet(rr, 27, 5); rivet(rr, 5, 27); rivet(rr, 27, 27)
    RG['pauldron_main_top'] = rr

    rr = R(34, 20)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 34, 20, 2)
    rr.inner_frame(5, 4, 24, 12, WH0, 1)
    rr.diamond(16.5, 10, 5.4, 5.8, G4, edge=GD2, hi=G6)
    rr.diamond(16.5, 10, 2.6, 3.0, GE1, edge=GE3, hi=GE0)
    for y in (6, 10, 14):
        rr.hline(6, y, 6, WH3); rr.hline(22, y, 6, WH3)
    RG['pauldron_main_side'] = rr

    rr = R(30, 10)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 30, 10, 1)
    rr.hline(4, 4, 22, WH3); rr.hline(4, 5, 22, WH0)
    rr.diamond(14.5, 5, 3.2, 3.6, G4, edge=GD2, hi=G6)
    rr.diamond(14.5, 5, 1.4, 1.6, GE1, edge=GE3, hi=GE0)
    RG['pauldron_crest_front'] = rr

    rr = R(30, 28)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 30, 28, 2)
    rr.inner_frame(5, 5, 20, 18, WH0, 1)
    rr.inner_frame(6, 6, 18, 16, WH3, 1)
    rr.diamond(14.5, 14, 5.6, 6.6, G4, edge=GD2, hi=G6)
    rr.diamond(14.5, 14, 2.6, 3.2, GE1, edge=GE3, hi=GE0)
    RG['pauldron_crest_top'] = rr

    # outer shoulder plate (tall side)
    rr = R(32, 24)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 32, 24, 2)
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

    rr = R(24, 14)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 24, 14, 1)
    rr.hline(4, 4, 16, WH3); rr.hline(4, 5, 16, WH0)
    rr.diamond(11.5, 7, 3.4, 4.0, G4, edge=GD2, hi=G6)
    rr.diamond(11.5, 7, 1.6, 1.8, GE1, edge=GE3, hi=GE0)
    RG['pauldron_lame_front'] = rr

    rr = R(24, 14)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 24, 14, 1)
    for y in (4, 7, 10):
        rr.hline(4, y, 16, WH3); rr.hline(4, y + 1, 16, WH0)
    RG['pauldron_lame_side'] = rr

    rr = R(12, 24)
    bevel_plate(rr, G6, G5, G4, G3, GD2)
    for i in range(18):
        rr.px(min(11, 2 + i // 2), 22 - i, G6)
        rr.px(min(11, 4 + i // 2), 22 - i, G4)
    rr.diamond(6, 16, 2.2, 3.2, GE1, edge=GE3, hi=GE0)
    RG['gold_fin'] = rr

    # upper arm
    rr = R(16, 30)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 16, 30, 1)
    for y in (6, 13, 20):
        rr.hline(3, y, 10, WH3); rr.hline(3, y + 1, 10, WH0)
        rr.px(4, y - 1, WH0); rr.px(11, y + 2, WH4)
    rr.diamond(7.5, 24, 3.0, 3.6, G4, edge=GD2, hi=G6)
    rr.diamond(7.5, 24, 1.4, 1.6, GE1, edge=GE3, hi=GE0)
    RG['arm_upper'] = rr

    # vambrace main (gauntlet, ornate)
    rr = R(22, 32)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 22, 32, 2)
    rr.inner_frame(5, 5, 12, 22, WH0, 1)
    rr.inner_frame(6, 6, 10, 20, WH3, 1)
    # gold filigree spine
    rr.vline(10, 6, 20, G4); rr.vline(11, 6, 20, G5); rr.vline(12, 6, 20, GD2)
    rr.diamond(11, 10, 3.4, 4.2, G4, edge=GD2, hi=G6)
    rr.diamond(11, 10, 1.6, 2.0, GE1, edge=GE3, hi=GE0)
    rr.diamond(11, 20, 2.6, 3.2, G4, edge=GD2, hi=G6)
    for y in (15, 25):
        rr.hline(5, y, 12, WH3); rr.hline(5, y + 1, 12, WH0)
    rivet(rr, 4, 4); rivet(rr, 16, 4); rivet(rr, 4, 26); rivet(rr, 16, 26)
    RG['vambrace'] = rr

    rr = R(22, 10)
    bevel_plate(rr, G6, G5, G4, G3, GD2)
    gold_frame(rr, 0, 0, 22, 10, 1)
    rr.hline(3, 4, 16, G6); rr.hline(3, 5, 16, G5)
    rr.vline(10, 2, 6, GD2); rr.vline(11, 2, 6, GD2)
    RG['vambrace_cuff'] = rr

    rr = R(10, 26)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 10, 26, 1)
    rr.diamond(4.5, 13, 2.4, 4.4, G4, edge=GD2, hi=G6)
    rr.diamond(4.5, 13, 1.0, 1.8, GE1, edge=GE3, hi=GE0)
    RG['vambrace_ridge'] = rr

    # gauntlet fist
    rr = R(20, 20)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 20, 20, 2)
    # segmented finger plates
    for y in (6, 10, 14):
        rr.hline(4, y, 12, WH3); rr.hline(4, y + 1, 12, WH0)
        rr.px(6, y, WH4); rr.px(10, y, WH4); rr.px(14, y, WH4)
    rr.diamond(9.5, 10, 5.0, 5.4, G4, edge=GD2, hi=G6)
    rr.diamond(9.5, 10, 2.4, 2.8, GE1, edge=GE3, hi=GE0)
    RG['gauntlet_fist'] = rr

    rr = R(14, 14)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 14, 14, 1)
    rr.diamond(6.5, 6.5, 5.0, 5.0, G4, edge=GD2, hi=G6)
    rr.diamond(6.5, 6.5, 2.6, 2.6, GE1, edge=GE3, hi=GE0)
    RG['elbow_cop'] = rr

    # ---------------- LEGS ----------------
    rr = R(20, 32)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 20, 32, 2)
    rr.inner_frame(5, 5, 10, 22, WH0, 1)
    rr.inner_frame(6, 6, 8, 20, WH3, 1)
    rr.diamond(9.5, 12, 3.4, 4.6, G4, edge=GD2, hi=G6)
    rr.diamond(9.5, 12, 1.6, 2.2, GE1, edge=GE3, hi=GE0)
    rr.hline(5, 22, 10, WH3); rr.hline(5, 23, 10, WH0)
    rr.diamond(9.5, 26, 2.2, 2.6, G4, edge=GD2, hi=G6)
    RG['thigh_front'] = rr

    rr = R(26, 32)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 26, 32, 2)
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

    rr = R(22, 16)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 22, 16, 2)
    rr.diamond(10.5, 7.5, 5.6, 6.2, G4, edge=GD2, hi=G6)
    rr.diamond(10.5, 7.5, 3.0, 3.4, G5, edge=GD2, hi=G6)
    rr.diamond(10.5, 7.5, 1.4, 1.6, GE1, edge=GE3, hi=GE0)
    RG['knee_guard'] = rr

    rr = R(14, 8)
    bevel_plate(rr, G6, G5, G4, G3, GD2)
    rr.diamond(6.5, 3.5, 3.2, 3.6, GE1, edge=GE3, hi=GE0)
    RG['knee_point'] = rr

    rr = R(14, 18)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 14, 18, 1)
    rr.diamond(6.5, 9, 3.0, 4.4, G4, edge=GD2, hi=G6)
    rr.diamond(6.5, 9, 1.4, 2.0, GE1, edge=GE3, hi=GE0)
    RG['knee_wing'] = rr

    rr = R(20, 36)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 20, 36, 2)
    rr.inner_frame(5, 5, 10, 26, WH0, 1)
    rr.inner_frame(6, 6, 8, 24, WH3, 1)
    # central gold shin ridge
    rr.rect(8, 7, 4, 24, G4)
    rr.vline(8, 7, 24, G5); rr.vline(9, 7, 24, G6); rr.vline(11, 7, 24, GD2)
    rr.diamond(9.5, 11, 2.8, 3.6, GE1, edge=GE3, hi=GE0)
    rr.diamond(9.5, 20, 2.4, 3.0, G5, edge=GD2, hi=G6)
    rr.diamond(9.5, 28, 2.4, 2.8, G5, edge=GD2, hi=G6)
    for y in (16, 24, 32):
        rr.hline(4, y, 12, G3); rr.hline(4, y + 1, 12, GD2)
    RG['greave_front'] = rr

    rr = R(26, 32)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 26, 32, 2)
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

    # boots
    rr = R(22, 8)
    bevel_plate(rr, G6, G5, G4, G3, GD2)
    gold_frame(rr, 0, 0, 22, 8, 1)
    rr.hline(3, 3, 16, G6); rr.hline(3, 4, 16, G5)
    RG['boot_ankle'] = rr

    rr = R(24, 14)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 24, 14, 2)
    rr.inner_frame(5, 4, 14, 6, WH0, 1)
    rr.inner_frame(6, 5, 12, 4, WH3, 1)
    rr.diamond(11.5, 7, 3.4, 3.6, G4, edge=GD2, hi=G6)
    rr.diamond(11.5, 7, 1.6, 1.8, GE1, edge=GE3, hi=GE0)
    for x in (4, 19):
        rr.vline(x, 9, 3, G4)
    RG['boot_front'] = rr

    rr = R(30, 14)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 30, 14, 2)
    rr.inner_frame(5, 4, 20, 6, WH0, 1)
    for y in (4, 7):
        rr.hline(7, y, 16, WH3); rr.hline(7, y + 1, 16, WH0)
    rr.diamond(14.5, 7, 3.8, 3.6, G4, edge=GD2, hi=G6)
    rr.diamond(14.5, 7, 1.6, 1.6, GE1, edge=GE3, hi=GE0)
    RG['boot_side'] = rr

    rr = R(24, 14)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 24, 14, 1)
    for y in (5, 9):
        rr.hline(4, y, 16, WH3); rr.hline(4, y + 1, 16, WH0)
    rr.vline(11, 4, 8, G4); rr.vline(12, 4, 8, G5)
    RG['boot_back'] = rr

    rr = R(24, 10)
    bevel_plate(rr, CW0, WH0, WH1, WH2, WH3)
    gold_frame(rr, 0, 0, 24, 10, 2)
    for x in range(4, 20, 4):
        rr.hline(x, 4, 2, WH3); rr.px(x, 5, WH0)
    RR = 0
    RG['boot_toe_front'] = rr

    rr = R(14, 10)
    bevel_plate(rr, WH0, WH1, WH2, WH3, WH4)
    gold_frame(rr, 0, 0, 14, 10, 1)
    rr.hline(3, 4, 8, WH0); rr.hline(3, 5, 8, WH3)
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
