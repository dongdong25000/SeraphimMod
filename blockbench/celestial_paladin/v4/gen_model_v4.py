import json, os, sys

BASE = os.path.dirname(os.path.abspath(__file__))
if BASE not in sys.path:
    sys.path.insert(0, BASE)

from palette_canvas import TRANSPARENT, write_png, pack_regions
from regions import build_regions
from geometry import build_cubes

ATLAS = 256


def main():
    regs = build_regions()
    cubes, info = build_cubes()
    used = set()
    for c in cubes:
        for k, v in c['faces'].items():
            if k not in ('n', 's', 'e', 'w', 'u', 'd'):
                raise RuntimeError('bad face key %s on %s' % (k, c['name']))
            used.add(v)
    missing = sorted(used - set(regs))
    if missing:
        raise RuntimeError('missing regions: %s' % missing)
    unused = sorted(set(regs) - used)
    used_regs = {k: regs[k] for k in sorted(used)}
    placed, max_y = pack_regions(used_regs, ATLAS, ATLAS, pad=1)
    canvas = [[TRANSPARENT for _ in range(ATLAS)] for _ in range(ATLAS)]
    for name, rr in used_regs.items():
        x, y, x2, y2 = placed[name]
        for yy in range(rr.h):
            for xx in range(rr.w):
                canvas[y + yy][x + xx] = rr.d[yy][xx]
    tex_path = os.path.join(BASE, 'celestial_paladin_texture_v4.png')
    write_png(tex_path, canvas, ATLAS, ATLAS)
    with open(os.path.join(BASE, 'uv_regions.json'), 'w') as f:
        json.dump(placed, f, indent=1)
    with open(os.path.join(BASE, 'cubes_v4.json'), 'w') as f:
        json.dump(cubes, f, indent=1)
    with open(os.path.join(BASE, 'build_info.json'), 'w') as f:
        json.dump({'cubes': len(cubes), 'regions_used': len(used_regs), 'unused': unused,
                   'atlas_max_y': max_y, 'ik': info}, f, indent=1)
    print('cubes', len(cubes), 'regions used', len(used_regs), 'unused', len(unused), 'atlas max_y', max_y)
    print('unused:', unused)


if __name__ == '__main__':
    main()
