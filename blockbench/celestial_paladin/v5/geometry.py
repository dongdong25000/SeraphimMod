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
    # one-piece helm shell: white side plates, framed back, dark interior front
    box(C, 'helm_core', head, -4.6, 30.4, -4.1, 4.6, 36.5, 4.4, default='w_sh', n='darkmetal', s='helm_back', e='helmet_side', w='helmet_side', u='w_sh', d='darkmetal')
    # single flat main face mask (chin, nasal ridge, mouth grille, scrolls painted)
    box(C, 'helm_face', head, -3.9, 29.9, -5.25, 3.9, 33.85, -4.0, default='w_sh', n='helmet_face', u='w_hi', d='w_sh', e='w_sh', w='w_sh')
    # narrow recessed glowing eye band between mask and brow
    box(C, 'eye_band', head, -3.84, 33.2, -5.34, 3.84, 34.9, -3.95, default='darkmetal', n='eye_band', u='darkmetal', d='darkmetal', e='darkmetal', w='darkmetal')
    # gold brow plate (stern swept V painted on the front)
    box(C, 'helm_brow', head, -5.05, 34.7, -5.58, 5.05, 36.35, -4.05, default='g_plate', n='helm_brow', u='g_hi', d='g_dark', e='g_dark', w='g_dark')
    # symmetric cheek / side guards: front trim + gold side emblem
    pair(C, 'helm_cheek_l', head, 3.95, 30.55, -5.3, 5.25, 35.15, -2.95, default='w_plate', n='cheek_front', e='helm_side_plate', u='w_hi', d='w_sh', s='w_sh', w='w_sh')
    # gold circlet band wrapping the helm top
    box(C, 'crown_band', head, -5.35, 36.2, -5.45, 5.35, 37.75, 5.45, default='g_plate', n='crown_front', s='crown_back', e='crown_side', w='crown_side', u='crown_top', d='g_dark')
    # single central crown crest (front + back painted, gem included)
    box(C, 'crown_spire', head, -1.4, 37.45, -4.65, 1.4, 42.4, -3.5, default='g_plate', n='crown_spire', s='crown_spire', u='g_hi', d='g_dark', e='g_dark', w='g_dark')
    # one symmetric pair of tilted crown side fins
    box(C, 'crown_fin_l', head, 1.25, 37.6, -4.3, 3.55, 39.55, -3.58,
        origin=[1.35, 37.75, -3.94], rot=[0, 0, 24], default='g_hi', n='crown_fin', s='g_plate', e='g_dark', w='g_dark', u='g_hi', d='g_dark')
    box(C, 'crown_fin_r', head, -3.55, 37.6, -4.3, -1.25, 39.55, -3.58,
        origin=[-1.35, 37.75, -3.94], rot=[0, 0, -24], default='g_hi', n='crown_fin', s='g_plate', e='g_dark', w='g_dark', u='g_hi', d='g_dark')
    # radiant halo slab behind the head (ring, rays and gem painted)
    box(C, 'halo', head, -5.9, 34.2, 5.62, 5.9, 44.3, 6.35, default='g_plate', s='halo_disc', n='halo_disc', u='g_hi', d='g_dark', e='g_dark', w='g_dark')

    # ======================= BODY =======================
    body = 'body'
    # torso: core block + sculpted breastplate + back plate + dorsal gold ridge
    box(C, 'torso_core', body, -8.0, 19.0, -4.5, 8.0, 28.8, 4.5, default='w_sh', n='darkmetal', s='w_sh', e='chest_side', w='chest_side', u='w_sh', d='w_sh')
    box(C, 'chest_plate', body, -8.2, 18.95, -5.9, 8.2, 28.7, -4.4, default='w_plate', n='chest_plate', u='w_hi', d='w_sh', e='g_plate', w='g_plate')
    box(C, 'chest_back_plate', body, -7.8, 19.6, 4.42, 7.8, 28.7, 5.58, default='w_plate', s='chest_back', u='w_hi', d='w_sh', e='g_dark', w='g_dark', n='w_sh')
    box(C, 'chest_spine', body, -1.0, 19.8, 5.0, 1.0, 29.2, 6.1, default='g_plate', s='chest_spine', n='g_dark', u='g_hi', d='g_dark', e='g_dark', w='g_dark')
    # neck + gold collar ring
    box(C, 'neck_core', body, -2.6, 29.2, -2.6, 2.6, 30.6, 2.6, default='darkmetal')
    box(C, 'collar', body, -5.8, 28.95, -4.9, 5.8, 30.15, 4.9, default='g_plate', n='collar_front', s='collar_back', e='collar_side', w='collar_side', u='g_hi', d='g_dark')
    # single 3D diamond emblem boss; sun rays and halo painted on chest_plate
    em_cy = 23.7
    box(C, 'emblem_boss', body, -2.25, em_cy - 2.25, -6.5, 2.25, em_cy + 2.25, -5.8,
        origin=[0, em_cy, -6.15], rot=[0, 0, 45], default='g_plate', n='emblem_gem', s='emblem_gem', e='g_plate', w='g_plate', u='g_dark', d='g_dark')
    # hips + gold belt band (buckle painted on belt_front)
    box(C, 'hip_core', body, -6.8, 12.2, -4.1, 6.8, 19.2, 4.1, default='w_sh', n='w_plate', s='w_plate', e='w_sh', w='w_sh', u='w_sh', d='w_sh')
    box(C, 'belt', body, -7.55, 16.2, -5.25, 7.55, 17.95, 5.25, default='g_plate', n='belt_front', s='belt_back', e='belt_side', w='belt_side', u='g_hi', d='g_dark')
    # hanging side tassets and front fauld plates
    pair(C, 'tasset_side_l', body, 6.78, 11.6, -4.15, 8.5, 16.9, 3.9, default='w_plate', e='tasset_side', n='w_sh', s='w_sh', u='w_hi', d='w_sh', w='w_sh')
    pair(C, 'fauld_front_l', body, 3.5, 11.3, -5.1, 6.85, 16.35, -4.2, default='w_plate', n='fauld_front', u='w_hi', d='w_sh', e='g_dark', w='g_dark')
    # pauldrons: one broad dome block + one outer flared rim per side
    pair(C, 'pauldron_main_l', body, 7.4, 28.6, -4.6, 16.0, 33.8, 4.6, default='w_sh', n='pauldron_main_front', s='pauldron_main_back', u='pauldron_main_top', e='pauldron_side', w='w_sh', d='w_sh')
    pair(C, 'pauldron_outer_l', body, 14.2, 26.0, -4.1, 17.6, 32.4, 4.1, default='w_sh', e='pauldron_outer', n='pauldron_outer_edge', s='pauldron_outer_edge', u='g_plate', d='g_dark', w='w_sh')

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
        sfx = '_l' if side > 0 else '_r'
        out_k = 'e' if side > 0 else 'w'
        in_k = 'w' if side > 0 else 'e'

        def lbox(name, a, y1, z1, b, y2, z2, **kw):
            xa, xb = (min(cx + a, cx + b), max(cx + a, cx + b))
            box(C, name + sfx, grp, xa, y1, z1, xb, y2, z2, **kw)

        # thigh: one full armored block
        lbox('thigh', -2.35, 9.9, -2.75, 2.35, 17.6, 2.75, default='w_sh', n='thigh_front', s='thigh_back', u='w_hi', d='w_sh', **{out_k: 'thigh_outer', in_k: 'w_sh'})
        # knee: one broad poleyn block wrapping the joint
        lbox('knee', -2.5, 8.7, -3.9, 2.5, 10.9, 2.6, default='w_sh', n='knee_guard', s='knee_back', u='g_hi', d='w_sh', **{out_k: 'knee_side', in_k: 'w_sh'})
        # greave: one full shin block
        lbox('greave', -2.15, 3.6, -2.65, 2.15, 9.3, 2.65, default='w_sh', n='greave_front', s='greave_back', u='w_hi', d='w_sh', **{out_k: 'greave_side', in_k: 'w_sh'})
        # boot: one heavy boot block (toe cap, ankle band, sole painted)
        lbox('boot', -2.6, 0.0, -5.0, 2.6, 4.4, 3.25, default='w_plate', n='boot_front', s='boot_heel', u='w_hi', d='brown', **{out_k: 'boot_side', in_k: 'w_sh'})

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

        def segbox(name, origin, rot, ox, y1, z1, ox2, y2, z2, **kw):
            box(C, name + sfx, grp, origin[0] + ox, origin[1] + y1, origin[2] + z1,
                origin[0] + ox2, origin[1] + y2, origin[2] + z2, origin=origin, rot=rot, **kw)

        # upper arm: one armored block (gold shoulder band painted)
        segbox('upper_arm', S, rot1, -2.35, -9.35, -2.35, 2.35, -1.15, 2.35, default='w_sh', n='arm_upper', s='arm_upper', e='arm_upper', w='arm_upper', u='w_sh', d='w_sh')
        # elbow: one gold cop block bridging the joint
        box(C, 'elbow_cop' + sfx, grp, E[0] - 2.3, E[1] - 0.95, E[2] - 2.3, E[0] + 2.3, E[1] + 0.95, E[2] + 2.3, origin=E, default='g_plate', n='elbow_cop', s='elbow_cop', e='elbow_cop', w='elbow_cop', u='g_hi', d='g_dark')
        # forearm: one full vambrace (cuff + filigree painted)
        segbox('vambrace', E, rot2, -2.5, -10.15, -2.5, 2.5, -1.15, 2.5, default='w_sh', n='vambrace', s='vambrace', e='vambrace', w='vambrace', u='g_dark', d='w_sh')
        # heavy gauntlet fist closed around the grip
        box(C, 'fist' + sfx, grp, H[0] - 2.15, H[1] - 1.65, H[2] - 2.2, H[0] + 2.15, H[1] + 1.65, H[2] + 2.2,
            origin=H, rot=[0, 0, SWORD_ANGLE], default='gauntlet_fist', n='gauntlet_fist', s='gauntlet_fist', e='gauntlet_fist', w='gauntlet_fist', u='g_dark', d='g_dark')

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
