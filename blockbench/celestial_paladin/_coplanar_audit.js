(() => {
  const RAD = Math.PI / 180;
  function rot(p, o, r) {
    const dx0 = p[0] - o[0], dy0 = p[1] - o[1], dz0 = p[2] - o[2];
    let dx = dx0, dy = dy0, dz = dz0;
    const rx = (r[0] || 0) * RAD, ry = (r[1] || 0) * RAD, rz = (r[2] || 0) * RAD;
    if (rx) { const c = Math.cos(rx), s = Math.sin(rx); const ny = dy * c - dz * s; dz = dy * s + dz * c; dy = ny; }
    if (ry) { const c = Math.cos(ry), s = Math.sin(ry); const nx = dx * c + dz * s; dz = -dx * s + dz * c; dx = nx; }
    if (rz) { const c = Math.cos(rz), s = Math.sin(rz); const nx = dx * c - dy * s; dy = dx * s + dy * c; dx = nx; }
    return [dx + o[0], dy + o[1], dz + o[2]];
  }
  function facePts(c, key) {
    const f = c.from, t = c.to;
    let pts;
    if (key === 'north') pts = [[f[0], t[1], f[2]], [t[0], t[1], f[2]], [t[0], f[1], f[2]], [f[0], f[1], f[2]]];
    else if (key === 'south') pts = [[f[0], f[1], t[2]], [t[0], f[1], t[2]], [t[0], t[1], t[2]], [f[0], t[1], t[2]]];
    else if (key === 'west') pts = [[f[0], f[1], f[2]], [f[0], f[1], t[2]], [f[0], t[1], t[2]], [f[0], t[1], f[2]]];
    else if (key === 'east') pts = [[t[0], f[1], t[2]], [t[0], f[1], f[2]], [t[0], t[1], f[2]], [t[0], t[1], t[2]]];
    else if (key === 'up') pts = [[f[0], t[1], t[2]], [t[0], t[1], t[2]], [t[0], t[1], f[2]], [f[0], t[1], f[2]]];
    else pts = [[f[0], f[1], f[2]], [t[0], f[1], f[2]], [t[0], f[1], t[2]], [f[0], f[1], t[2]]];
    return pts.map(p => rot(p, c.origin, c.rotation));
  }
  const sub = (a, b) => a.map((v, i) => v - b[i]);
  const cross = (a, b) => [a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]];
  const dot = (a, b) => a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
  const norm = a => { const l = Math.hypot(a[0], a[1], a[2]) || 1; return [a[0] / l, a[1] / l, a[2] / l]; };
  const allF = [];
  Cube.all.forEach(c => {
    for (const k of ['north', 'south', 'west', 'east', 'up', 'down']) {
      const uv = c.faces[k].uv;
      if (!uv) continue;
      const pts = facePts(c, k);
      const n = norm(cross(sub(pts[1], pts[0]), sub(pts[2], pts[1])));
      allF.push({ cube: c.name, key: k, pts, n });
    }
  });
  function overlapArea(A, B) {
    const n = A.n;
    const d = dot(n, A.pts[0]);
    for (const b of B.pts) { if (dot(n, b) - d > 1e-5) return 0; }
    const pn = Math.abs(n[0]) > 0.9 ? [0, 1, 0] : [1, 0, 0];
    const u = norm(cross(n, pn));
    const v = cross(n, u);
    const area = poly => { let s = 0; for (let i = 0; i < poly.length; i++) { const a = poly[i], b = poly[(i + 1) % poly.length]; s += a[0] * b[1] - b[0] * a[1]; } return s / 2; };
    let P = A.pts.map(p => [dot(p, u), dot(p, v)]);
    let Q = B.pts.map(p => [dot(p, u), dot(p, v)]);
    if (area(P) < 0) P = P.slice().reverse();
    if (area(Q) < 0) Q = Q.reverse();
    for (let i = 0; i < Q.length; i++) {
      const a = Q[i], b = Q[(i + 1) % Q.length];
      const ex = b[0] - a[0], ey = b[1] - a[1];
      const c0 = ey, c1 = -ex, c2 = ey * a[0] - ex * a[1];
      const out = [];
      for (let j = 0; j < P.length; j++) {
        const p = P[j], q = P[(j + 1) % P.length];
        const dp = c0 * p[0] + c1 * p[1] - c2;
        const dq = c0 * q[0] + c1 * q[1] - c2;
        if (dp <= 1e-6) out.push(p);
        if ((dp < 0 && dq > 0) || (dp > 0 && dq < 0)) {
          const t = dp / (dp - dq);
          out.push([p[0] + (q[0] - p[0]) * t, p[1] + (q[1] - p[1]) * t]);
        }
      }
      P = out;
      if (P.length < 3) return 0;
    }
    return Math.abs(area(P));
  }
  const hits = [];
  for (let i = 0; i < allF.length; i++) {
    for (let j = i + 1; j < allF.length; j++) {
      const A = allF[i], B = allF[j];
      if (A.cube === B.cube) continue;
      const nd = dot(A.n, B.n);
      if (Math.abs(nd) < 0.9999) continue;
      const dA = dot(A.n, A.pts[0]), dB = dot(A.n, B.pts[0]);
      if (Math.abs(dA - dB) > 1e-4) continue;
      const ar = overlapArea(A, B);
      if (ar > 1e-4) hits.push({ a: A.cube + '.' + A.key, b: B.cube + '.' + B.key, area: +ar.toFixed(3), sameFacing: nd > 0 });
    }
  }
  return { faces: allF.length, hits };
})()
