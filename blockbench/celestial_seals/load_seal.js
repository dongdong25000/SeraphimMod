(() => {
  const fs = require('fs');
  const dir = 'C:/MinecraftDev/SeraphimMod/SeraphimMod_Static_1.21.1/blockbench/celestial_seals/';
  const data = JSON.parse(fs.readFileSync(dir + SEAL + '.json', 'utf8'));
  const b64 = fs.readFileSync(dir + SEAL + '.png').toString('base64');
  Undo.initEdit({ elements: [], outliner: [], textures: [] });
  Cube.all.slice().forEach(c => c.remove());
  Texture.all.slice().forEach(t => t.remove());
  Project.texture_width = 64;
  Project.texture_height = 64;
  const tex = new Texture({ name: SEAL, width: 64, height: 64 }).add(false);
  tex.fromDataURL('data:image/png;base64,' + b64);
  tex.uv_width = 64;
  tex.uv_height = 64;
  tex.select();
  data.cubes.forEach(def => {
    const c = new Cube({ name: def.name, from: def.from, to: def.to, box_uv: false, faces: def.faces, origin: [8, 8, 8], shade: true }).init();
    c.applyTexture(tex, true);
    c.color = 0;
  });
  Undo.finishEdit('load seal ' + SEAL);
  try { Canvas.updateAll(); } catch (e) {}
  return { seal: SEAL, cubes: Cube.all.length, tex: Texture.all.length, res: [Project.texture_width, Project.texture_height] };
})()
