import math

# Coordinate system: +X = character's left, -Z = front, +Y = up.
# Pivots preserved from v3:
G_ORIGINS = {
    'body': [0, 19, 0],
    'head': [0, 30, 0],
    'arm_left': [10, 27.5, 0],
    'arm_right': [-10, 27.5, 0],
    'wing_left': [7, 29, 4],
    'wing_right': [-7, 29, 4],
    'sword': None,
    'leg_left': [3.8, 18, 0],
    'leg_right': [-3.8, 18, 0],
    'cape_front': [0, 19, -4],
    'cape_back': [0, 19, 4],
}

SWORD_P = [1.91, 16.2, -10.4]
SWORD_ANGLE = -45.0
ARM_L1 = 10.0
ARM_L2 = 11.0
HAND_LOCAL_Y = 1.8


def sub(a, b):
    return [a[0] - b[0], a[1] - b[1], a[2] - b[2]]


def add(a, b):
    return [a[0] + b[0], a[1] + b[1], a[2] + b[2]]


def mul(a, s):
    return [a[0] * s, a[1] * s, a[2] * s]


def dot(a, b):
    return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]


def vlen(a):
    return math.sqrt(dot(a, a))


def vnorm(a):
    l = vlen(a)
    return [a[0] / l, a[1] / l, a[2] / l] if l else [0, 0, 0]


def sword_local(lx, ly, lz):
    a = math.radians(SWORD_ANGLE)
    ca, sa = math.cos(a), math.sin(a)
    return [SWORD_P[0] + lx * ca - ly * sa, SWORD_P[1] + lx * sa + ly * ca, SWORD_P[2] + lz]


def sword_hand(local_y):
    return sword_local(0, local_y, 0)


def seg_rot(d):
    dx, dy, dz = vnorm(d)
    rx = math.degrees(math.asin(max(-1.0, min(1.0, -dz))))
    rz = math.degrees(math.atan2(dx, -dy))
    return [round(rx, 4), 0.0, round(rz, 4)]


def ik_elbow(S, H, L1, L2, hint):
    d = sub(H, S)
    L = vlen(d)
    if L > L1 + L2 - 1e-4 or L < abs(L1 - L2) + 1e-4:
        raise RuntimeError('IK unreachable L=%.3f reach=%.3f' % (L, L1 + L2))
    dr = vnorm(d)
    a = (L1 * L1 - L2 * L2 + L * L) / (2 * L)
    h = math.sqrt(max(0.0, L1 * L1 - a * a))
    base = add(S, mul(dr, a))
    q = sub(hint, mul(dr, dot(hint, dr)))
    qn = vnorm(q)
    return add(base, mul(qn, h))


def mkfaces(default, **kw):
    f = {k: default for k in ('n', 's', 'e', 'w', 'u', 'd')}
    for k, v in kw.items():
        if k not in f:
            raise KeyError(k)
        if v is not None:
            f[k] = v
    return f


def box(out, name, group, x1, y1, z1, x2, y2, z2, origin=None, rot=None,
        default='w_plate', **faces):
    if x1 > x2:
        x1, x2 = x2, x1
    if y1 > y2:
        y1, y2 = y2, y1
    if z1 > z2:
        z1, z2 = z2, z1
    if rot is None:
        rot = [0, 0, 0]
    if origin is None:
        origin = [(x1 + x2) / 2.0, (y1 + y2) / 2.0, (z1 + z2) / 2.0]
    out.append({
        'name': name, 'group': group,
        'from': [round(x1, 4), round(y1, 4), round(z1, 4)],
        'to': [round(x2, 4), round(y2, 4), round(z2, 4)],
        'origin': [round(origin[0], 4), round(origin[1], 4), round(origin[2], 4)],
        'rot': [round(rot[0], 4), round(rot[1], 4), round(rot[2], 4)],
        'faces': mkfaces(default, **faces),
    })


def mirror_cube(c):
    f = c['from']; t = c['to']; o = c['origin']; r = c['rot']
    face_k = {'n': 'n', 's': 's', 'e': 'w', 'w': 'e', 'u': 'u', 'd': 'd'}
    return {
        'name': c['name'][:-2] + '_r' if c['name'].endswith('_l') else c['name'] + '_r',
        'group': c['group'],
        'from': [-t[0], f[1], f[2]],
        'to': [-f[0], t[1], t[2]],
        'origin': [-o[0], o[1], o[2]],
        'rot': [r[0], -r[1], -r[2]],
        'faces': {k: c['faces'][face_k[k]] for k in ('n', 's', 'e', 'w', 'u', 'd')},
    }


def pair(out, name, group, x1, y1, z1, x2, y2, z2, **kw):
    tmp = []
    box(tmp, name + '_l', group, x1, y1, z1, x2, y2, z2, **kw)
    out.append(tmp[0])
    out.append(mirror_cube(tmp[0]))


def build_cubes():
    C = []

    # ======================= HEAD =======================
    head = 'head'
    box(C, 'helm_core', head, -4.4, 30.4, -4.0, 4.4, 36.4, 4.0, default='w_sh', n='helm_visor')
    box(C, 'helm_back_plate', head, -5.0, 30.6, 4.0, 5.0, 37.0, 5.2, default='w_plate', s='helm_back', u='w_hi', d='w_sh', e='w_sh', w='w_sh')
    box(C, 'helm_back_spine', head, -0.9, 31.0, 5.15, 0.9, 37.4, 6.0, default='g_plate', s='helm_back_spine', n='g_dark', u='g_hi', d='g_dark')
    box(C, 'helm_brow', head, -5.05, 35.0, -5.4, 5.05, 36.6, -4.0, default='g_plate', n='helm_brow', u='g_hi', d='g_dark', e='g_dark', w='g_dark')
    # angled brow wings
    box(C, 'helm_brow_wing_l', head, 1.4, 36.0, -5.3, 6.3, 37.35, -4.55,
        origin=[2.0, 36.3, -4.92], rot=[0, 0, 12], default='g_hi', n='brow_wing', s='g_plate', e='g_dark', w='g_dark')
    box(C, 'helm_brow_wing_r', head, -6.3, 36.0, -5.3, -1.4, 37.35, -4.55,
        origin=[-2.0, 36.3, -4.92], rot=[0, 0, -12], default='g_hi', n='brow_wing', s='g_plate', e='g_dark', w='g_dark')
    box(C, 'helm_visor_recess', head, -4.2, 33.15, -5.0, 4.2, 35.1, -4.0, default='darkmetal', n='helm_visor', u='darkmetal', d='darkmetal')
    # glowing slanted eyes
    box(C, 'eye_slit_l', head, 1.15, 33.72, -5.56, 4.05, 34.36, -4.92,
        origin=[2.6, 34.04, -5.24], rot=[0, 0, 7], default='darkmetal', n='eye_slit', u='darkmetal', d='darkmetal')
    box(C, 'eye_slit_r', head, -4.05, 33.72, -5.56, -1.15, 34.36, -4.92,
        origin=[-2.6, 34.04, -5.24], rot=[0, 0, -7], default='darkmetal', n='eye_slit', u='darkmetal', d='darkmetal')
    # cheek layered plates
    pair(C, 'helm_cheek_l', head, 3.0, 31.0, -5.1, 5.15, 34.6, -4.2, default='w_plate', n='helmet_cheek', u='w_hi', d='w_sh', e='g_dark', w='w_sh')
    pair(C, 'helm_cheek_layer_l', head, 2.55, 31.45, -5.55, 4.1, 34.15, -5.02, default='w_hi', n='helmet_cheek_layer', u='w_hi', d='w_sh', e='w_sh', w='w_sh')
    # nasal ridge, grille, chin
    box(C, 'helm_nasal', head, -0.85, 31.3, -5.85, 0.85, 35.45, -5.0, default='g_plate', n='helmet_nasal', e='g_dark', w='g_dark', u='g_hi', d='g_dark')
    box(C, 'helm_mouth', head, -1.55, 31.55, -5.35, 1.55, 32.85, -4.55, default='darkmetal', n='helmet_mouth')
    box(C, 'helm_chin', head, -4.15, 29.85, -5.25, 4.15, 31.25, -4.25, default='w_plate', n='helmet_chin', u='w_hi', d='w_sh', e='w_sh', w='w_sh')
    # temple + side plates + ear medallion
    pair(C, 'helm_temple_gold_l', head, 4.6, 33.0, -3.6, 5.6, 36.0, 2.1, default='g_plate', e='helmet_side_gold', u='g_hi', d='g_dark', n='g_dark', s='g_dark')
    pair(C, 'helm_side_lower_l', head, 4.45, 30.8, -2.4, 5.4, 33.05, 3.25, default='w_plate', e='helmet_side_lower', u='w_hi', d='w_sh', n='w_sh', s='w_sh')
    pair(C, 'helm_ear_l', head, 5.4, 33.35, -0.75, 6.02, 34.55, 0.87, default='g_plate', e='helm_ear', u='g_hi', d='g_dark')
    # crown circlet ring
    box(C, 'crown_band_front', head, -5.2, 36.35, -5.55, 5.2, 37.75, -4.12, default='g_plate', n='crown_front', u='g_hi', d='g_dark', e='g_dark', w='g_dark', s='g_dark')
    box(C, 'crown_band_back', head, -5.2, 36.35, 4.12, 5.2, 37.75, 5.55, default='g_plate', s='crown_back', u='g_hi', d='g_dark', e='g_dark', w='g_dark', n='g_dark')
    pair(C, 'crown_band_side_l', head, 4.32, 36.28, -4.3, 5.55, 37.83, 4.3, default='g_plate', e='crown_side', u='g_hi', d='g_dark', n='g_dark', s='g_dark', w='g_dark')
    # crown tiered base
    box(C, 'crown_base_front', head, -3.6, 37.45, -4.85, 3.6, 39.0, -3.72, default='g_plate', n='crown_base', u='g_hi', d='g_dark', e='g_dark', w='g_dark')
    box(C, 'crown_base_back', head, -3.6, 37.45, 3.72, 3.6, 39.0, 4.85, default='g_plate', s='crown_base', u='g_hi', d='g_dark', e='g_dark', w='g_dark')
    pair(C, 'crown_base_side_l', head, 3.5, 37.38, -3.82, 4.65, 39.07, 3.82, default='g_plate', e='crown_side', u='g_hi', d='g_dark', n='g_dark', s='g_dark', w='g_dark')
    # central spires front/back
    box(C, 'crown_spire_front', head, -1.5, 38.9, -4.62, 1.5, 41.25, -3.42, default='g_plate', n='crown_spire', u='g_hi', d='g_dark', e='g_dark', w='g_dark')
    box(C, 'crown_spire_tip_front', head, -0.95, 41.1, -4.38, 0.95, 42.75, -3.55, default='g_hi', n='crown_spire_tip', u='g_hi', d='g_dark', e='g_dark', w='g_dark')
    box(C, 'crown_gem_top', head, -0.5, 42.65, -4.25, 0.5, 43.35, -3.72, default='g_dark', n='gem_small', s='gem_small', e='g_hi', w='g_hi', u='g_hi')
    box(C, 'crown_spire_back', head, -1.5, 38.9, 3.42, 1.5, 41.25, 4.62, default='g_plate', s='crown_spire', u='g_hi', d='g_dark', e='g_dark', w='g_dark')
    box(C, 'crown_spire_tip_back', head, -0.95, 41.1, 3.55, 0.95, 42.75, 4.38, default='g_hi', s='crown_spire_tip', u='g_hi', d='g_dark', e='g_dark', w='g_dark')
    # stepped side fins front (rotated) + back
    for i, (ox, oy, L, hgt, deg) in enumerate(((1.45, 38.72, 1.55, 1.7, 12), (2.75, 38.68, 1.35, 1.35, 24), (3.95, 38.62, 1.25, 1.05, 34))):
        box(C, 'crown_fin_f%d_l' % (i + 1), head, ox, oy, -4.35, ox + L, oy + hgt, -3.58,
            origin=[ox, oy, -3.97], rot=[0, 0, deg], default='g_hi', n='crown_fin', s='g_plate', e='g_dark', w='g_dark')
        box(C, 'crown_fin_f%d_r' % (i + 1), head, -ox - L, oy, -4.35, -ox, oy + hgt, -3.58,
            origin=[-ox, oy, -3.97], rot=[0, 0, -deg], default='g_hi', n='crown_fin', s='g_plate', e='g_dark', w='g_dark')
        box(C, 'crown_fin_b%d_l' % (i + 1), head, ox, oy, 3.58, ox + L, oy + hgt, 4.35,
            origin=[ox, oy, 3.97], rot=[0, 0, deg], default='g_hi', s='crown_fin', n='g_plate', e='g_dark', w='g_dark')
        box(C, 'crown_fin_b%d_r' % (i + 1), head, -ox - L, oy, 3.58, -ox, oy + hgt, 4.35,
            origin=[-ox, oy, 3.97], rot=[0, 0, -deg], default='g_hi', s='crown_fin', n='g_plate', e='g_dark', w='g_dark')
    # radiant halo behind head
    box(C, 'halo_top', head, -5.35, 42.65, 5.56, 5.35, 43.75, 6.50, default='g_plate', n='halo_glow', s='halo_glow', u='g_hi', d='g_dark', e='g_dark', w='g_dark')
    box(C, 'halo_bottom', head, -4.55, 34.55, 5.56, 4.55, 35.45, 6.50, default='g_plate', n='halo_glow', s='halo_glow', u='g_hi', d='g_dark', e='g_dark', w='g_dark')
    pair(C, 'halo_side_l', head, 4.85, 34.95, 5.62, 5.55, 43.25, 6.44, default='g_plate', n='halo_glow', s='halo_glow', u='g_hi', d='g_dark', e='g_dark', w='g_dark')
    box(C, 'halo_ray_top', head, -0.8, 43.55, 5.75, 0.8, 44.75, 6.35, default='g_hi', n='halo_glow', s='halo_glow', u='g_hi', d='g_dark', e='g_dark', w='g_dark')
    pair(C, 'halo_ray_side_l', head, 5.42, 38.7, 5.78, 6.65, 39.6, 6.32, default='g_hi', n='halo_glow', s='halo_glow', u='g_hi', d='g_dark', e='g_bronze', w='g_dark')
    C[-2]['faces']['n'] = 'halo_ray_side' if False else C[-2]['faces']['n']

    # ======================= BODY =======================
    body = 'body'
    box(C, 'waist_core', body, -6.6, 15.2, -4.0, 6.6, 19.15, 4.0, default='w_sh', n='w_plate', s='w_plate', e='w_sh', w='w_sh')
    box(C, 'ab_lame_upper', body, -4.9, 16.7, -4.78, 4.9, 18.85, -3.92, default='w_plate', n='w_hi', u='w_hi', d='w_sh', e='g_dark', w='g_dark')
    box(C, 'ab_lame_lower', body, -4.5, 15.35, -4.56, 4.5, 17.05, -3.94, default='w_plate', n='w_plate', u='w_hi', d='w_sh', e='g_dark', w='g_dark')
    box(C, 'hips_core', body, -7.0, 11.0, -4.2, 7.0, 16.2, 4.2, default='w_sh', n='w_plate', s='w_plate', e='w_sh', w='w_sh')
    box(C, 'chest_core', body, -8.0, 19.0, -4.5, 8.0, 28.7, 4.5, default='w_plate', n='w_sh', s='w_sh', e='w_sh', w='w_sh')
    box(C, 'chest_outer', body, -8.2, 20.2, -5.5, 8.2, 28.8, -4.45, default='w_plate', n='chest_outer', u='w_hi', d='w_sh', e='g_dark', w='g_dark')
    box(C, 'chest_mid', body, -6.0, 21.6, -6.35, 6.0, 27.4, -5.45, default='w_plate', n='chest_mid', u='w_hi', d='w_sh', e='w_sh', w='w_sh')
    pair(C, 'chest_pec_l', body, 1.95, 25.0, -6.75, 5.35, 26.95, -6.30, default='w_plate', n='chest_pec', u='w_hi', d='w_sh', e='w_sh', w='w_sh')
    pair(C, 'chest_rib_l', body, 7.88, 20.4, -4.8, 8.92, 28.35, 3.25, default='w_plate', e='chest_side', n='w_sh', s='w_sh', u='w_hi', d='w_sh', w='w_sh')
    box(C, 'chest_back_plate', body, -7.6, 20.4, 4.45, 7.6, 28.6, 5.55, default='w_plate', s='chest_back', u='w_hi', d='w_sh', e='g_dark', w='g_dark')
    box(C, 'chest_spine', body, -0.95, 19.6, 5.5, 0.95, 29.3, 6.4, default='g_plate', s='chest_spine', n='g_dark', u='g_hi', d='g_dark', e='g_dark', w='g_dark')
    # neck + collar
    box(C, 'neck_core', body, -2.6, 29.4, -2.6, 2.6, 30.9, 2.6, default='darkmetal')
    box(C, 'collar_base', body, -5.6, 29.0, -4.6, 5.6, 30.15, 4.6, default='g_plate', n='collar_front', s='collar_back', u='g_hi', d='g_dark', e='g_dark', w='g_dark')
    # 3D chest emblem (rotated layers)
    em_cy = 23.6
    box(C, 'emblem_frame', body, -2.15, em_cy - 2.15, -7.0, 2.15, em_cy + 2.15, -6.30,
        origin=[0, em_cy, -6.65], rot=[0, 0, 45], default='g_dark')
    box(C, 'emblem_inner', body, -1.5, em_cy - 1.5, -7.32, 1.5, em_cy + 1.5, -6.88,
        origin=[0, em_cy, -7.10], rot=[0, 0, 45], default='g_hi')
    box(C, 'emblem_core', body, -0.85, em_cy - 0.85, -7.66, 0.85, em_cy + 0.85, -7.2,
        origin=[0, em_cy, -7.43], rot=[0, 0, 45], default='gem_diamond')
    box(C, 'emblem_ray_top', body, -0.45, 26.55, -6.9, 0.45, 27.72, -6.30, default='g_hi', u='g_hi', d='g_dark')
    box(C, 'emblem_ray_bottom', body, -0.45, 19.48, -6.9, 0.45, 20.65, -6.30, default='g_hi', u='g_hi', d='g_dark')
    pair(C, 'emblem_ray_side_l', body, 3.0, 23.15, -6.9, 4.15, 24.05, -6.30, default='g_hi', u='g_hi', d='g_dark', e='g_dark')
    # belt
    box(C, 'belt_front', body, -7.4, 16.3, -5.05, 7.4, 17.9, -4.15, default='g_plate', n='belt_front', u='g_hi', d='g_dark', e='g_dark', w='g_dark')
    box(C, 'belt_back', body, -7.4, 16.3, 4.15, 7.4, 17.9, 5.05, default='g_plate', s='belt_back', u='g_hi', d='g_dark', e='g_dark', w='g_dark')
    pair(C, 'belt_side_l', body, 6.55, 16.24, -4.25, 7.55, 17.96, 4.25, default='g_plate', e='belt_side', u='g_hi', d='g_dark', n='g_dark', s='g_dark', w='g_dark')
    box(C, 'belt_buckle', body, -1.7, 15.85, -5.78, 1.7, 18.8, -5.0, default='g_hi', n='belt_buckle', u='g_hi', d='g_dark', e='g_dark', w='g_dark')
    # front faulds + lower lames
    pair(C, 'fauld_front_l', body, 3.5, 11.2, -5.1, 6.7, 16.45, -4.3, default='w_plate', n='fauld_front', u='w_hi', d='w_sh', e='g_dark', w='g_dark')
    pair(C, 'fauld_front_lower_l', body, 3.72, 9.55, -4.95, 6.5, 11.45, -4.2, default='w_plate', n='fauld_front_lower', u='w_hi', d='w_sh', e='g_dark', w='g_dark')
    # side tassets + lower lames
    pair(C, 'tasset_side_l', body, 6.5, 10.46, -4.0, 8.15, 16.9, 3.8, default='w_plate', e='tasset_side', n='w_sh', s='w_sh', u='w_hi', d='w_sh', w='w_sh')
    pair(C, 'tasset_lame_l', body, 6.72, 8.55, -3.8, 8.05, 10.78, 3.6, default='w_plate', e='tasset_lame', n='w_sh', s='w_sh', u='w_hi', d='w_sh', w='w_sh')
    # shoulder sockets
    pair(C, 'shoulder_socket_l', body, 6.9, 26.1, -3.4, 10.6, 29.3, 3.4, default='darkmetal', n='darkmetal', s='darkmetal', e='darkmetal', u='darkmetal')
    # pauldrons
    pair(C, 'pauldron_main_l', body, 7.6, 28.8, -4.3, 15.8, 33.4, 4.3, default='w_sh', n='pauldron_main_front', s='pauldron_main_back', u='pauldron_main_top', e='pauldron_main_side', w='w_sh')
    pair(C, 'pauldron_crest_l', body, 9.0, 33.1, -3.6, 16.4, 34.85, 3.6, default='g_dark', n='pauldron_crest_front', s='pauldron_crest_front', u='pauldron_crest_top', e='g_plate', w='g_dark')
    pair(C, 'pauldron_outer_l', body, 15.5, 26.2, -3.9, 17.7, 32.3, 3.9, default='w_sh', e='pauldron_outer', n='pauldron_outer_edge', s='pauldron_outer_edge', u='g_plate', d='g_dark', w='w_sh')
    pair(C, 'pauldron_lame_l', body, 12.6, 26.0, -3.5, 17.15, 29.25, 3.5, default='w_plate', n='pauldron_lame_front', s='pauldron_lame_front', e='pauldron_lame_side', u='w_hi', d='w_sh', w='w_sh')
    box(C, 'pauldron_fin_l', body, 17.0, 33.3, -0.72, 18.95, 35.05, 0.72,
        origin=[17.2, 33.35, 0], rot=[0, 0, 18], default='g_hi', n='gold_fin', s='gold_fin', e='g_plate', w='g_plate', u='g_hi', d='g_dark')
    box(C, 'pauldron_fin_r', body, -18.95, 33.3, -0.72, -17.0, 35.05, 0.72,
        origin=[-17.2, 33.35, 0], rot=[0, 0, -18], default='g_hi', n='gold_fin', s='gold_fin', e='g_plate', w='g_plate', u='g_hi', d='g_dark')

    # ======================= CAPE FRONT (tabard) =======================
    cf = 'cape_front'
    box(C, 'tabard_main', cf, -2.65, 8.9, -4.9, 2.65, 17.35, -4.15, default='w_sh', n='tabard_main', u='w_hi', d='w_sh', e='g_dark', w='g_dark')
    pair(C, 'tabard_trim_l', cf, 2.55, 8.85, -4.97, 3.35, 17.4, -4.1, default='g_plate', n='tabard_trim', u='g_hi', d='g_dark', e='g_dark', w='g_dark')
    box(C, 'tabard_lower', cf, -2.2, 5.8, -5.05, 2.2, 9.15, -4.3, default='w_plate', n='tabard_lower', u='w_hi', d='w_sh', e='g_dark', w='g_dark')
    box(C, 'tabard_tip', cf, -1.15, 4.4, -5.15, 1.15, 5.95, -4.4, default='w_plate', n='tabard_tip', u='w_hi', d='g_dark', e='g_dark', w='g_dark')

    # ======================= CAPE BACK =======================
    cb = 'cape_back'
    box(C, 'cape_center', cb, -3.4, 5.2, 5.12, 3.4, 18.2, 6.12, default='g_plate', s='cape_back', n='w_sh', u='w_plate', d='g_plate')
    box(C, 'cape_center_tip', cb, -1.9, 3.7, 5.22, 1.9, 5.35, 6.2, default='w_plate', s='cape_back_tip', n='w_sh', u='g_plate', d='g_plate', e='g_dark', w='g_dark')
    box(C, 'cape_clasp', cb, -1.2, 17.55, 4.95, 1.2, 18.85, 6.3, default='g_plate', s='gem_small', n='w_sh', u='g_hi', d='g_dark', e='g_dark', w='g_dark')
    box(C, 'cape_tail_l', cb, 3.0, 6.4, 5.18, 6.2, 18.1, 6.02,
        origin=[3.05, 18.1, 5.6], rot=[0, 0, 5], default='g_plate', s='cape_back_side', n='w_sh', u='w_plate', d='g_plate', e='g_dark')
    box(C, 'cape_tail_r', cb, -6.2, 6.4, 5.18, -3.0, 18.1, 6.02,
        origin=[-3.05, 18.1, 5.6], rot=[0, 0, -5], default='g_plate', s='cape_back_side', n='w_sh', u='w_plate', d='g_plate', w='g_dark')

    # ======================= LEGS =======================
    for side, cx, grp in ((1, 3.8, 'leg_left'), (-1, -3.8, 'leg_right')):
        def lx(a, b):
            return (min(cx + a, cx + b), max(cx + a, cx + b))
        sfx = '_l' if side > 0 else '_r'
        def lbox(name, a, y1, z1, b, y2, z2, **kw):
            xa, xb = lx(a, b)
            box(C, name + sfx, grp, xa, y1, z1, xb, y2, z2, **kw)
        lbox('thigh_core', -2.3, 9.8, -2.5, 2.3, 17.6, 2.5, default='w_sh', n='w_sh', s='w_sh', e='w_sh', w='w_sh')
        lbox('thigh_front', -1.9, 10.8, -3.35, 1.9, 17.4, -2.45, default='w_plate', n='thigh_front', u='w_hi', d='w_sh', e='g_dark', w='g_dark')
        lbox('thigh_outer', 2.25, 10.45, -2.7, 3.12, 17.3, 2.7, default='w_plate', e='thigh_outer', n='w_sh', s='w_sh', u='w_hi', d='w_sh', w='w_sh')
        lbox('thigh_back', -1.9, 10.8, 2.45, 1.9, 17.2, 3.25, default='w_plate', s='thigh_back', u='w_hi', d='w_sh', e='w_sh', w='w_sh')
        lbox('thigh_band', -2.45, 16.6, -2.7, 2.45, 17.8, 2.7, default='g_plate', n='g_hi', s='g_hi', u='g_hi', d='g_dark')
        lbox('knee_guard', -2.22, 8.82, -4.2, 2.22, 10.92, -2.3, default='w_plate', n='knee_guard', u='g_hi', d='w_sh', e='g_dark', w='g_dark')
        lbox('knee_point', -1.1, 8.3, -4.5, 1.1, 9.35, -3.7, default='g_hi', n='knee_point', u='g_hi', d='g_dark', e='g_dark', w='g_dark')
        lbox('knee_wing', 2.0, 8.8, -3.4, 3.25, 10.6, -2.4, default='g_plate', e='knee_wing', n='g_hi', s='g_hi', u='g_hi', d='g_dark', w='g_dark')
        lbox('greave_core', -2.1, 1.0, -2.4, 2.1, 9.2, 2.4, default='w_sh', n='w_sh', s='w_sh', e='w_sh', w='w_sh')
        lbox('greave_front', -1.7, 1.4, -3.3, 1.7, 9.0, -2.35, default='w_plate', n='greave_front', u='w_hi', d='w_sh', e='g_dark', w='g_dark')
        lbox('greave_side', 2.05, 1.6, -2.56, 2.85, 8.9, 2.56, default='w_plate', e='greave_side', n='w_sh', s='w_sh', u='w_hi', d='w_sh', w='w_sh')
        lbox('greave_inner', -2.8, 1.8, -2.45, -2.05, 8.8, 2.45, default='w_plate', w='w_plate', e='w_sh', n='w_sh', s='w_sh', u='w_sh', d='w_sh')
        lbox('greave_back', -1.7, 1.5, 2.35, 1.7, 8.6, 3.05, default='w_plate', s='greave_back', u='w_hi', d='w_sh', e='w_sh', w='w_sh')
        lbox('boot_shaft', -2.35, 2.0, -2.75, 2.35, 4.6, 2.75, default='w_plate', n='boot_front', s='boot_back', e='boot_side', w='w_plate', u='w_hi', d='w_sh')
        lbox('boot_ankle', -2.55, 4.2, -2.95, 2.95, 4.95, 2.95, default='g_plate', n='boot_ankle', s='boot_ankle', e='boot_ankle', w='boot_ankle', u='g_hi', d='g_dark')
        lbox('boot_foot', -2.45, 0.35, -4.2, 2.45, 2.15, 2.9, default='w_plate', n='boot_toe_front', s='boot_heel', e='boot_side', w='w_plate', u='w_hi', d='brown')
        lbox('boot_toe_cap', -2.05, 0.15, -5.1, 2.05, 1.55, -4.05, default='w_plate', n='boot_toe_front', u='w_hi', d='w_sh', e='g_dark', w='g_dark')
        lbox('boot_toe_gold', -1.6, 0.35, -5.22, 1.6, 1.3, -5.09, default='g_plate', n='g_hi', u='g_hi', d='g_dark', e='g_dark', w='g_dark')
        lbox('boot_heel', -1.9, 0.2, 2.75, 1.9, 1.9, 3.46, default='w_plate', s='boot_heel', e='w_sh', w='w_sh', u='w_hi', d='brown')
        lbox('boot_sole', -2.5, 0.0, -5.05, 2.5, 0.55, 3.4, default='darkmetal', n='brown', s='brown', e='darkmetal', w='darkmetal', u='w_sh')

    # ======================= ARMS (IK two-handed grip) =======================
    H_L = sword_hand(-HAND_LOCAL_Y)
    H_R = sword_hand(HAND_LOCAL_Y)
    S_L = G_ORIGINS['arm_left']
    S_R = G_ORIGINS['arm_right']
    E_L = ik_elbow(S_L, H_L, ARM_L1, ARM_L2, [1.15, -0.35, -0.75])
    E_R = ik_elbow(S_R, H_R, ARM_L1, ARM_L2, [-1.05, -0.2, -0.9])
    info = {'H_L': H_L, 'H_R': H_R, 'E_L': E_L, 'E_R': E_R,
            'len_L': vlen(sub(H_L, S_L)), 'len_R': vlen(sub(H_R, S_R))}

    for grp, side, S, E, H, bend_sign in (('arm_left', 1, S_L, E_L, H_L, 1), ('arm_right', -1, S_R, E_R, H_R, -1)):
        rot1 = seg_rot(sub(E, S))
        rot2 = seg_rot(sub(H, E))
        sfx = '_l' if side > 0 else '_r'
        hl = 2.35 if grp == 'arm_left' else -2.35

        def segbox(name, origin, rot, ox, y1, z1, ox2, y2, z2, **kw):
            box(C, name + sfx, grp, origin[0] + ox, origin[1] + y1, origin[2] + z1,
                origin[0] + ox2, origin[1] + y2, origin[2] + z2, origin=origin, rot=rot, **kw)

        # upper arm (canonical hangs from S, rotated)
        segbox('upper_arm', S, rot1, -2.35, -9.35, -2.35, 2.35, -1.15, 2.35, default='w_sh', n='arm_upper', s='arm_upper', e='arm_upper', w='arm_upper', u='w_sh', d='w_sh')
        segbox('upper_arm_band', S, rot1, -2.58, -2.7, -2.58, 2.58, -1.45, 2.58, default='g_plate', n='g_plate', s='g_plate', e='g_plate', w='g_plate', u='g_hi', d='g_dark')
        # elbow joint
        box(C, 'elbow_core' + sfx, grp, E[0] - 1.95, E[1] - 1.95, E[2] - 1.95, E[0] + 1.95, E[1] + 1.95, E[2] + 1.95, origin=E, default='darkmetal')
        box(C, 'elbow_cop' + sfx, grp, E[0] - 2.35, E[1] - 0.75, E[2] - 2.35, E[0] + 2.35, E[1] + 0.95, E[2] + 2.35, origin=E, default='g_plate', n='elbow_cop', s='elbow_cop', e='elbow_cop', w='elbow_cop', u='g_hi', d='g_dark')
        # forearm (canonical hangs from E, rotated)
        segbox('vambrace', E, rot2, -2.5, -10.15, -2.5, 2.5, -1.15, 2.5, default='w_sh', n='vambrace', s='vambrace', e='vambrace', w='vambrace', u='g_dark', d='w_sh')
        segbox('vambrace_ridge_out', E, rot2, 2.42, -9.1, -0.78, 2.86, -2.2, 0.78, default='g_hi', e='vambrace_ridge', n='g_dark', s='g_dark', u='g_hi', d='g_dark')
        segbox('vambrace_ridge_in', E, rot2, -2.86, -9.1, -0.78, -2.42, -2.2, 0.78, default='g_hi', w='vambrace_ridge', n='g_dark', s='g_dark', u='g_hi', d='g_dark')
        segbox('vambrace_cuff', E, rot2, -2.72, -10.3, -2.72, 2.72, -9.25, 2.72, default='g_plate', n='vambrace_cuff', s='vambrace_cuff', e='vambrace_cuff', w='vambrace_cuff', u='g_hi', d='g_dark')
        # gauntlet fist aligned with sword grip
        box(C, 'fist' + sfx, grp, H[0] - 2.15, H[1] - 1.65, H[2] - 2.2, H[0] + 2.15, H[1] + 1.65, H[2] + 2.2,
            origin=H, rot=[0, 0, SWORD_ANGLE], default='gauntlet_fist', n='gauntlet_fist', s='gauntlet_fist', e='gauntlet_fist', w='gauntlet_fist', u='g_dark', d='g_dark')
        box(C, 'fist_band' + sfx, grp, H[0] - 2.24, H[1] - 0.66, H[2] - 2.29, H[0] + 2.24, H[1] + 0.66, H[2] + 2.29,
            origin=H, rot=[0, 0, SWORD_ANGLE], default='g_hi', e='g_plate', w='g_plate', u='g_hi', d='g_dark')

    # ======================= SWORD (origin SWORD_P, rot Z -45) =======================
    sw_rot = [0, 0, SWORD_ANGLE]
    def sw(name, lx1, ly1, lz1, lx2, ly2, lz2, default='g_plate', **faces):
        box(C, name, 'sword', SWORD_P[0] + lx1, SWORD_P[1] + ly1, SWORD_P[2] + lz1,
            SWORD_P[0] + lx2, SWORD_P[1] + ly2, SWORD_P[2] + lz2, origin=SWORD_P, rot=sw_rot, default=default, **faces)

    sw('pommel_core', -2.1, -8.7, -1.5, 2.1, -6.45, 1.5, default='g_plate', n='sword_pommel', s='sword_pommel', u='g_hi', d='g_dark', e='g_dark', w='g_dark')
    sw('pommel_tip', -1.0, -9.65, -1.0, 1.0, -8.62, 1.0, default='g_hi', n='gem_small', s='gem_small', u='g_dark', d='g_hi', e='g_hi', w='g_hi')
    sw('pommel_stud_l', 2.08, -8.25, -0.9, 2.9, -7.1, 0.9, default='g_hi', n='g_plate', s='g_plate', u='g_hi', d='g_dark', e='g_plate')
    sw('pommel_stud_r', -2.9, -8.25, -0.9, -2.08, -7.1, 0.9, default='g_hi', n='g_plate', s='g_plate', u='g_hi', d='g_dark', w='g_plate')
    sw('grip_core', -1.15, -5.8, -1.15, 1.15, 4.35, 1.15, default='brown', n='grip_wrap', s='grip_wrap', e='grip_wrap', w='grip_wrap', u='g_dark', d='g_dark')
    sw('grip_ring_low', -1.42, -6.5, -1.42, 1.42, -5.72, 1.42, default='g_hi', n='grip_ring', s='grip_ring', e='grip_ring', w='grip_ring', u='g_hi', d='g_dark')
    sw('grip_ring_mid', -1.42, -4.2, -1.42, 1.42, -3.5, 1.42, default='g_hi', n='grip_ring', s='grip_ring', e='grip_ring', w='grip_ring', u='g_hi', d='g_dark')
    sw('grip_ring_up', -1.48, 4.0, -1.48, 1.48, 4.95, 1.48, default='g_hi', n='grip_ring', s='grip_ring', e='grip_ring', w='grip_ring', u='g_hi', d='g_dark')
    # crossguard
    sw('guard_bar', -6.6, 4.8, -1.15, 6.6, 7.6, 1.15, default='g_plate', n='guard_front', s='guard_front', u='g_dark', d='g_dark', e='g_dark', w='g_dark')
    sw('quillon_l', 6.5, 4.9, -1.32, 8.0, 7.5, 1.32, default='g_hi', n='quillon', s='quillon', u='g_hi', d='g_dark', e='g_plate')
    sw('quillon_r', -8.0, 4.9, -1.32, -6.5, 7.5, 1.32, default='g_hi', n='quillon', s='quillon', u='g_hi', d='g_dark', w='g_plate')
    sw('guard_boss_front', -1.85, 4.55, -2.25, 1.85, 7.85, -1.1, default='g_hi', n='guard_boss', u='g_hi', d='g_dark', e='g_dark', w='g_dark')
    sw('guard_boss_back', -1.85, 4.55, 1.1, 1.85, 7.85, 2.25, default='g_hi', s='guard_boss', u='g_hi', d='g_dark', e='g_dark', w='g_dark')
    sw('guard_fin_l', 3.3, 7.42, -0.78, 4.5, 8.95, 0.78, default='g_hi', n='quillon', s='quillon', u='g_hi', d='g_dark', e='g_dark', w='g_dark')
    sw('guard_fin_r', -4.5, 7.42, -0.78, -3.3, 8.95, 0.78, default='g_hi', n='quillon', s='quillon', u='g_hi', d='g_dark', e='g_dark', w='g_dark')
    # blade body
    sw('blade_core_strip', -1.25, 7.3, -1.1, 1.25, 28.0, 1.1, default='steel', n='blade_core', s='blade_core', u='g_hi', d='g_dark', e='steel', w='steel')
    sw('blade_bevel_l', 1.15, 7.4, -0.85, 3.15, 27.9, 0.85, default='steel', n='blade_bevel', s='blade_bevel', u='steel', d='g_dark', e='steel', w='steel')
    sw('blade_bevel_r', -3.15, 7.4, -0.85, -1.15, 27.9, 0.85, default='steel', n='blade_bevel', s='blade_bevel', u='steel', d='g_dark', e='steel', w='steel')
    # ricasso ornaments
    sw('ricasso_front', -2.6, 7.7, -1.5, 2.6, 9.7, -1.08, default='g_hi', n='quillon', u='g_hi', d='g_dark', e='g_dark', w='g_dark')
    sw('ricasso_back', -2.6, 7.7, 1.08, 2.6, 9.7, 1.5, default='g_hi', s='quillon', u='g_hi', d='g_dark', e='g_dark', w='g_dark')
    sw('ricasso_edge_l', 3.12, 7.5, -0.95, 3.45, 10.4, 0.95, default='g_hi', n='g_dark', s='g_dark', e='g_plate', u='g_hi', d='g_dark')
    sw('ricasso_edge_r', -3.45, 7.5, -0.95, -3.12, 10.4, 0.95, default='g_hi', n='g_dark', s='g_dark', w='g_plate', u='g_hi', d='g_dark')
    # stepped blade tip (stages overlap slightly to avoid coplanar caps)
    tipl = ((0.85, 2.35, 0.8, 0.95, 27.8, 30.25), (0.55, 1.45, 0.72, 0.85, 30.05, 32.45), (0.25, 0.68, 0.62, 0.72, 32.25, 34.45))
    for i, (xi, xo, zd, zc, y0, y1) in enumerate(tipl):
        n = str(i + 1)
        sw('tip_side_l' + n, xi - 0.12, y0 + 0.05, -zd, xo, y1 - 0.04, zd, default='steel', n='blade_tip_bevel', s='blade_tip_bevel', u='steel', d='g_dark', e='steel', w='steel')
        sw('tip_side_r' + n, -xo, y0 + 0.05, -zd, -(xi - 0.12), y1 - 0.04, zd, default='steel', n='blade_tip_bevel', s='blade_tip_bevel', u='steel', d='g_dark', e='steel', w='steel')
        sw('tip_core' + n, -xi, y0, -zc, xi, y1, zc, default='g_plate', n='blade_tip_core', s='blade_tip_core', u='g_hi', d='g_dark', e='g_dark', w='g_dark')

    # ======================= WINGS =======================
    arch = [(8.8, 32.6), (11.6, 36.2), (15.0, 38.8), (19.0, 40.0), (23.0, 39.4), (26.6, 36.8), (29.2, 32.8)]
    # primaries: (anchor x, anchor y, angle deg, width, L, tip1 L, tip1 w, tip2 L, tip2 w, z base)
    prim = [
        (13.0, 37.55, 14, 3.8, 19.6, 4.6, 2.6, 3.2, 1.5, 7.22),
        (15.0, 38.75, 20, 4.0, 20.6, 4.6, 2.8, 3.4, 1.6, 7.0),
        (17.6, 39.75, 27, 4.2, 20.0, 4.4, 2.9, 3.2, 1.6, 8.1),
        (20.4, 40.15, 32, 4.2, 17.4, 4.2, 2.9, 3.2, 1.6, 7.62),
        (22.9, 39.5, 36, 4.0, 14.6, 4.0, 2.8, 3.0, 1.6, 6.55),
        (25.1, 37.55, 41, 3.6, 11.6, 3.6, 2.6, 2.8, 1.5, 6.98),
        (26.9, 35.05, 48, 3.2, 7.6, 3.0, 2.4, 2.6, 1.4, 8.32),
    ]
    sec = [
        (10.4, 34.7, 8, 4.2, 16.5, 3.8, 3.0, 2.6, 1.7, 6.08),
        (12.2, 36.4, 15, 4.4, 17.0, 3.8, 3.1, 2.6, 1.7, 5.86),
        (14.4, 37.8, 22, 4.4, 16.5, 3.6, 3.0, 2.4, 1.6, 6.4),
        (16.8, 38.8, 29, 4.2, 15.0, 3.4, 2.9, 2.3, 1.6, 5.44),
        (19.4, 39.4, 35, 4.0, 13.0, 3.2, 2.8, 2.2, 1.5, 6.84),
        (22.0, 39.2, 40, 3.8, 10.4, 3.0, 2.6, 2.1, 1.4, 6.18),
        (24.2, 38.0, 45, 3.4, 8.0, 2.6, 2.4, 2.0, 1.3, 6.62),
    ]
    cov = [
        (9.4, 33.5, 4, 4.6, 10.2, 2.8, 3.2, 0.0, 0.0, 4.7),
        (10.8, 35.3, 9, 4.8, 11.5, 2.9, 3.3, 0.0, 0.0, 4.48),
        (12.4, 36.9, 15, 4.8, 11.0, 2.8, 3.3, 0.0, 0.0, 4.84),
        (14.4, 38.1, 21, 4.6, 10.0, 2.6, 3.1, 0.0, 0.0, 4.4),
        (16.6, 38.9, 27, 4.4, 8.5, 2.4, 2.9, 0.0, 0.0, 5.16),
        (18.9, 39.3, 33, 4.0, 7.0, 2.2, 2.7, 0.0, 0.0, 4.62),
        (21.0, 39.1, 39, 3.6, 5.6, 2.0, 2.4, 0.0, 0.0, 4.96),
    ]

    def feather(out, grp, side, name, ax, ay, ang, w, L, t1L, t1w, t2L, t2w, z0, kind):
        if side < 0:
            ax = -ax
            ang = -ang
        o = [ax, ay, z0 + 0.5]
        rot = [0, 0, ang]
        body_reg = 'feather_%s_body' % kind
        t1_reg = 'feather_%s_tip%d' % (kind, 1 if not (kind == 'short') else 2)
        # body cube
        box(out, name + '_body' + ('_l' if side > 0 else '_r'), grp,
            ax - w / 2.0, ay - L, z0, ax + w / 2.0, ay, z0 + 1.0,
            origin=o, rot=rot, default='feather_edge', n=body_reg, s=body_reg, u='feather_edge', d='feather_edge')
        # tip 1 (inset z, narrower, continues downward in local frame)
        if kind == 'short':
            box(out, name + '_tip1' + ('_l' if side > 0 else '_r'), grp,
                ax - t1w / 2.0, ay - L - t1L, z0 + 0.1, ax + t1w / 2.0, ay - L + 0.12, z0 + 0.9,
                origin=o, rot=rot, default='feather_edge', n='feather_short_tip', s='feather_short_tip', u='feather_edge', d='feather_edge')
            return
        box(out, name + '_tip1' + ('_l' if side > 0 else '_r'), grp,
            ax - t1w / 2.0, ay - L - t1L, z0 + 0.1, ax + t1w / 2.0, ay - L + 0.12, z0 + 0.9,
            origin=o, rot=rot, default='feather_edge', n='%s_tip1' % kind if False else t1_reg, s=t1_reg, u='feather_edge', d='feather_edge')
        box(out, name + '_tip2' + ('_l' if side > 0 else '_r'), grp,
            ax - t2w / 2.0, ay - L - t1L - t2L, z0 + 0.2, ax + t2w / 2.0, ay - L - t1L + 0.05, z0 + 0.8,
            origin=o, rot=rot, default='feather_edge', n='feather_%s_tip2' % kind, s='feather_%s_tip2' % kind, u='feather_edge', d='feather_edge')

    for side, grp in ((1, 'wing_left'), (-1, 'wing_right')):
        sfx = '_l' if side > 0 else '_r'

        def wing_box(name, x1, y1, z1, x2, y2, z2, origin=None, rot=None, **kw):
            if side < 0:
                x1, x2 = -x2, -x1
                if origin is not None:
                    origin = [-origin[0], origin[1], origin[2]]
                if rot is not None:
                    rot = [rot[0], -rot[1], -rot[2]]
                kw = dict(kw)
                if 'e' in kw or 'w' in kw:
                    e_old = kw.get('e'); w_old = kw.get('w')
                    kw['e'] = w_old; kw['w'] = e_old
            box(C, name + sfx, grp, x1, y1, z1, x2, y2, z2, origin=origin, rot=rot, **kw)

        # root mount at back
        wing_box('wing_root_mount', 6.1, 29.1, 4.3, 10.3, 32.9, 6.25, default='g_plate', s='wing_root', n='w_sh', u='g_hi', d='g_dark', e='g_dark', w='g_dark')
        wing_box('wing_root_crest', 7.1, 30.1, 6.2, 9.5, 32.1, 6.95, default='g_hi', s='gem_small', n='g_dark', u='g_hi', d='g_dark', e='g_dark', w='g_dark')
        wing_box('wing_root_band', 6.25, 31.3, 4.2, 10.15, 32.35, 6.38, default='g_hi', s='g_plate', n='g_dark', u='g_hi', d='g_dark', e='g_dark', w='g_dark')
        # sculpted wing-arm spar segments along arch
        for i in range(len(arch) - 1):
            p0 = arch[i]; p1 = arch[i + 1]
            dx = p1[0] - p0[0]; dy = p1[1] - p0[1]
            L = math.sqrt(dx * dx + dy * dy)
            deg = math.degrees(math.atan2(dy, dx))
            w = 1.5 - i * 0.08
            z0 = 8.62 + i * 0.075
            wing_box('wing_spar%d' % (i + 1), p0[0], p0[1] - w / 2.0, z0, p0[0] + L, p0[1] + w / 2.0, z0 + 0.62,
                     origin=[p0[0], p0[1], z0 + 0.31], rot=[0, 0, deg],
                     default='feather_side', s='wing_arm_plate', n='w_hi', u='w_hi', d='g_dark', e='g_hi', w='g_dark')
            # gold joint knuckle at each arch point
            if i > 0:
                jz = z0 + 0.11
                wing_box('wing_joint%d' % (i + 1), p0[0] - 0.72, p0[1] - 0.72, jz - 0.16, p0[0] + 0.72, p0[1] + 0.72, jz + 0.78,
                         default='g_hi', s='g_plate', n='g_plate', u='g_hi', d='g_dark', e='g_plate', w='g_plate')
        # outer wing claw
        G = arch[-1]
        wing_box('wing_claw_base', G[0] - 0.5, G[1] - 0.75, 8.3, G[0] + 1.4, G[1] + 0.55, 9.05, default='g_hi', s='wing_claw', n='g_plate', u='g_hi', d='g_dark', e='g_plate', w='g_dark')
        wing_box('wing_claw_tip', G[0] + 1.25, G[1] - 0.5, 8.42, G[0] + 3.05, G[1] + 0.12, 8.95, default='g_hi', s='gold_fin', n='g_plate', u='g_hi', d='g_dark', e='g_dark', w='g_dark')

        # feathers
        for i, f in enumerate(prim):
            feather(C, grp, side, 'wf_p%d' % (i + 1), *f, kind='long')
        for i, f in enumerate(sec):
            feather(C, grp, side, 'wf_s%d' % (i + 1), *f, kind='mid')
        for i, f in enumerate(cov):
            feather(C, grp, side, 'wf_c%d' % (i + 1), *f, kind='short')

    return C, info


if __name__ == '__main__':
    cubes, info = build_cubes()
    print('cubes', len(cubes))
    from collections import Counter
    print(Counter(c['group'] for c in cubes))
    for k in ('H_L', 'H_R', 'E_L', 'E_R'):
        print(k, [round(v, 3) for v in info[k]])
    print('reach L', round(info['len_L'], 3), 'R', round(info['len_R'], 3))
    regs = set()
    for c in cubes:
        for v in c['faces'].values():
            regs.add(v)
    print('region refs', len(regs))
