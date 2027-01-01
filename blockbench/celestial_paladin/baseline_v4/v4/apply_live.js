(() => {
  const fs = require('fs');
  const base = 'C:/MinecraftDev/SeraphimMod/SeraphimMod_Static_1.21.1/blockbench/celestial_paladin/v4/';
  const cubes = JSON.parse(fs.readFileSync(base + 'cubes_v4.json', 'utf8'));
  const regs = JSON.parse(fs.readFileSync(base + 'uv_regions.json', 'utf8'));
  const info = JSON.parse(fs.readFileSync(base + 'build_info.json', 'utf8'));
  const tex = Texture.all[0];
  if (!tex) return { error: 'no texture' };
  Project.texture_width = 256;
  Project.texture_height = 256;
  tex.uv_width = 256;
  tex.uv_height = 256;
  const G = {};
  ['body', 'head', 'arm_left', 'arm_right', 'wing_left', 'wing_right', 'sword', 'leg_left', 'leg_right', 'cape_front', 'cape_back'].forEach(n => {
    const g = Group.all.find(x => x.name === n);
    if (g) G[n] = g;
  });
  const km = { n: 'north', s: 'south', e: 'east', w: 'west', u: 'up', d: 'down' };
  Undo.initEdit({ elements: Cube.all.slice(), textures: false, outliner: true });
  Cube.all.slice().forEach(c => c.remove());
  const errs = [];
  for (const cd of cubes) {
    const faces = {};
    for (const k of ['n', 's', 'e', 'w', 'u', 'd']) {
      const rn = cd.faces[k];
      if (!regs[rn]) { errs.push(cd.name + ':' + rn); continue; }
      faces[km[k]] = { uv: regs[rn].slice(), texture: tex.uuid };
    }
    const c = new Cube({ name: cd.name, from: cd.from.slice(), to: cd.to.slice(), origin: cd.origin.slice(), rotation: cd.rot.slice(), box_uv: false, faces: faces });
    c.init();
    if (!G[cd.group]) { errs.push('grp:' + cd.group); continue; }
    c.addTo(G[cd.group]);
    c.mesh.position.set(cd.origin[0], cd.origin[1], cd.origin[2]);
    c.mesh.rotation.set(cd.rot[0] * Math.PI / 180, cd.rot[1] * Math.PI / 180, cd.rot[2] * Math.PI / 180, 'XYZ');
  }
  const sp = info.ik && info.ik.H_L ? null : null;
  const swordCube = cubes.find(c => c.group === 'sword');
  if (swordCube && G.sword) G.sword.origin = swordCube.origin.slice();
  Cube.all.forEach(c => { try { Cube.preview_controller.updateUV(c, false); } catch (e) {} });
  Undo.finishEdit('v4 rebuild');
  return { cubes: Cube.all.length, errs: errs.slice(0, 20), swordOrigin: G.sword ? G.sword.origin : null };
})()
