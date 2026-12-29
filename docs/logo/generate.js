// Chaosglotze logo generator.  Run: node generate.js
// A is a 24x24 character grid, B and C are vector layer lists. All output files are rebuilt from here.
const fs = require('fs'), path = require('path');
const { chromium } = require('playwright');
const OUT = __dirname, BG = '#0D0F14', FG = '#EEF2F4';
const FONT = path.join(__dirname, '../../app/src/main/res/font/space_grotesk.ttf');

/* ---------- A: pixel lucky cat ---------- */
// '.' = transparent. 'k' = same dark as 'K', but lying on mint (play triangle).
const PALETTE = {
  W: FG,        // fur
  S: '#9FB0BC', // shade
  M: '#4DE8A5', // mint
  D: '#22A574', // dark mint (tile edge)
  P: '#FF8A73', // coral: ears, nose, collar
  G: '#FFC94D', // gold bell
  K: BG,
};
const CAT = `
................MMMMMMM.
...............MMMkMMMMM
...............MMMkkMMMM
..W........W...MMMkkkMMM
.WWW......WWW..MMMkkkkMM
.WPWW....WWPW..MMMkkkMMM
.WPPWWWWWWPPW..MMMkkMMMM
WWWWWWWWWWWWWW.MMMkMMMMM
WWWWWWWWWWWWWW..DWWDWWD.
WWKKWWWWWWKKWW..WWWWWWW.
WWKKWWWWWWKKWW..WWWWWWW.
WPWWWWPPWWWWPW..WWWWWW..
WWWWWKWWKWWWWW..WWWWW...
.WWWWWKKWWWWW...WWWWW...
..PPPPPPPPPP...WWWWWW...
..WWWWGGWWWWWWWWWWWW....
.WWWWWGGWWWWWWWWWWW.....
.WWWWWWWWWWWWWWWW.......
.WWWWWWWWWWWW.....WW....
WWWWWWWWWWWWWW.....WW...
WWWWWWWWWWWWWW.....WW...
WWSWWWWWWWWSWW....WWW...
WWSWWWSSWWWSWWWWWWWW....
.WWWWW..WWWWWWWWWWW.....`;
function pixelLayers(src) {
  const rows = src.trim().split('\n'), N = 24;
  rows.forEach((r, i) => { if (rows.length !== N || r.length !== N || /[^.WSMDPGKk]/.test(r)) throw Error(`row ${i}: "${r}" (${r.length})`); });
  // Fur and mint are laid solid under their details, so scaling never opens hairline seams.
  const under = { W: 'WSPGK', M: 'MDk', K: 'Kk' };
  return ['W', 'M', 'S', 'D', 'P', 'G', 'K'].map(c => ({ fill: PALETTE[c], d: trace(rows, under[c] || c) })).filter(l => l.d);
}
// Trace all cells in `chars` as merged polygons (holes run the other way round).
function trace(rows, chars) {
  const on = (x, y) => rows[y] && rows[y][x] && chars.includes(rows[y][x]);
  const from = new Map();
  const edge = (x1, y1, x2, y2) => { const k = x1 + ',' + y1; from.has(k) ? from.get(k).push([x2, y2]) : from.set(k, [[x2, y2]]); };
  rows.forEach((r, y) => [...r].forEach((_, x) => {
    if (!on(x, y)) return;
    if (!on(x, y - 1)) edge(x, y, x + 1, y);
    if (!on(x + 1, y)) edge(x + 1, y, x + 1, y + 1);
    if (!on(x, y + 1)) edge(x + 1, y + 1, x, y + 1);
    if (!on(x - 1, y)) edge(x, y + 1, x, y);
  }));
  let d = '';
  while (from.size) {
    const k0 = from.keys().next().value; let k = k0; const pts = [];
    do {
      const [x, y] = k.split(',').map(Number); pts.push([x, y]);
      const l = from.get(k), n = l.pop(); if (!l.length) from.delete(k);
      k = n.join(',');
    } while (k !== k0);
    const c = pts.filter((p, i) => { const a = pts.at(i - 1), b = pts[(i + 1) % pts.length]; return !((a[0] === p[0] && p[0] === b[0]) || (a[1] === p[1] && p[1] === b[1])); });
    d += `M${c[0]}`; c.slice(1).forEach((p, i) => { d += p[1] === c[i][1] ? `H${p[0]}` : `V${p[1]}`; }); d += 'Z';
  }
  return d;
}

/* ---------- B: comic TV with a staring play eye ---------- */
const circle = (x, y, r) => `M${x - r},${y}a${r},${r} 0 1,1 ${2 * r},0a${r},${r} 0 1,1 ${-2 * r},0Z`;
function comicLayers() {
  const Y = '#FFD02E', O = '#F58A1F', C = '#3CCBFF', R = '#FF5A4F';
  const body = 'M9,33Q46,25 87,29Q92,55 86,79Q48,87 12,81Q4,58 9,33Z';
  const feet = 'M20,78L16,89L25,89L32,78ZM66,78L73,88L82,87L79,75Z';
  const antL = 'M45,30L40,18L30,21L18,9', antR = 'M53,30L59,17L69,20L80,8';
  const dots = [];
  for (let r = 0; r < 2; r++) for (let i = 0; i < 3; i++) dots.push(circle(72.5 + i * 5, 68 + r * 5, 1.5));
  return [
    // off-white sticker rim keeps the ink outline visible on the dark background
    { stroke: FG, w: 11, d: body }, { stroke: FG, w: 10, d: feet },
    { stroke: FG, w: 5, d: antL + antR },
    { fill: R, d: circle(18, 9, 6.5) + circle(80, 8, 6.5) },
    { fill: O, stroke: BG, w: 4, d: feet },
    { fill: Y, stroke: BG, w: 4.5, d: body },
    { fill: O, d: 'M10.3,69Q47,77 86.6,67Q86,73 84.2,77Q48,84.5 13.8,79Q11.2,74 10.3,69Z' },
    // eye bulging out of the picture tube
    { fill: '#FFFFFF', stroke: BG, w: 4.5, d: circle(41, 54, 26) },
    { fill: C, stroke: BG, w: 3, d: circle(42, 57, 18.5) },
    { fill: BG, stroke: BG, w: 3, d: 'M36,47.5L36,67.5L53.5,57.5Z' },
    // heavy lid
    { fill: O, stroke: BG, w: 4, d: 'M16.5,46Q20,28 41,28Q62,28 65.5,46Q41,33 16.5,46Z' },
    { fill: BG, d: circle(78, 42, 5) + circle(78, 55.5, 5) },
    { fill: BG, d: dots.join('') },
  ];
}

/* ---------- C: glitching CRT whose play symbol doubles as a shell prompt ---------- */
// Units of 4 (= 1 px at 24 px): 5 scanlines of 12 with gaps of 4 form the tube.
function glitchLayers() {
  const V = '#7C5CFF', L = '#C8FF3D';
  const shift = [0, -8, 0, 4, 0]; // horizontal sync error per scanline
  const bar = (i, dx) => {
    const y = 16 + i * 16, l = 8 + dx, r = 88 + dx;
    if (i === 0) return `M${l + 6},${y}H${r - 6}L${r},${y + 6}V${y + 12}H${l}V${y + 6}Z`;
    if (i === 4) return `M${l},${y}H${r}V${y + 6}L${r - 6},${y + 12}H${l + 6}L${l},${y + 6}Z`;
    return `M${l},${y}H${r}V${y + 12}H${l}Z`;
  };
  // The triangle runs through the gaps: one solid shape, torn along the scanlines.
  const x0 = 30, cy = 54, h = 28, edge = y => +(x0 + 46 * (1 - Math.abs(y - cy) / h)).toFixed(1);
  const slice = (y1, y2, dx) => `M${x0 + dx},${y1}H${edge(y1) + dx}` + (y1 < cy && y2 > cy ? `L${edge(cy) + dx},${cy}` : '') + `L${edge(y2) + dx},${y2}H${x0 + dx}Z`;
  return [
    { stroke: FG, w: 5, d: 'M30,3L46,16L62,3' }, // antenna
    { fill: V, d: shift.map((dx, i) => bar(i, dx)).join('') },
    { fill: L, d: slice(26, 46, shift[1]) + slice(46, 62, 0) + slice(62, 82, shift[3]) },
    { fill: FG, d: 'M60,80H80V92H60Z' }, // cursor
  ];
}

const ART = {
  a: { vp: 24, accent: PALETTE.M, crisp: true, layers: pixelLayers(CAT) },
  b: { vp: 96, accent: '#FFD02E', layers: comicLayers() },
  c: { vp: 96, accent: '#C8FF3D', layers: glitchLayers() },
};

const svg = (id, attr = '') => {
  const { vp, crisp, layers } = ART[id];
  return `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 ${vp} ${vp}"${crisp ? ' shape-rendering="crispEdges"' : ''}${attr}>\n` +
    layers.map(l => `<path fill="${l.fill || 'none'}"${l.stroke ? ` stroke="${l.stroke}" stroke-width="${l.w}" stroke-linejoin="round" stroke-linecap="round"` : ''} d="${l.d}"/>`).join('\n') + '\n</svg>\n';
};
const vector = (id, dp, vp, g) => {
  const a = '\n        android:';
  return `<?xml version="1.0" encoding="utf-8"?>
<!-- Generated by chaosglotze-logo/generate.js (variant ${id}) -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="${dp}dp"
    android:height="${dp}dp"
    android:viewportWidth="${vp}"
    android:viewportHeight="${vp}">
` + (g ? `    <group${a}scaleX="${g.s}"${a}scaleY="${g.s}"${a}translateX="${g.tx}"${a}translateY="${g.ty}">\n` : '') +
    ART[id].layers.map(l => '    <path' + (l.fill ? `${a}fillColor="${l.fill}"` : '') +
      (l.stroke ? `${a}strokeColor="${l.stroke}"${a}strokeWidth="${l.w}"${a}strokeLineJoin="round"${a}strokeLineCap="round"` : '') +
      `${a}pathData="${l.d}" />`).join('\n') + `\n${g ? '    </group>\n' : ''}</vector>\n`;
};

(async () => {
  const browser = await chromium.launch();
  const page = await browser.newPage();
  const shot = async (html, w, h, file) => {
    await page.setViewportSize({ width: w, height: h });
    await page.setContent(`<style>@font-face{font-family:B;src:url(data:font/ttf;base64,${fs.readFileSync(FONT, 'base64')});font-weight:300 700}
      *{margin:0;box-sizing:border-box}body{background:${BG};color:${FG};font:700 20px B;width:${w}px;height:${h}px;position:relative;overflow:hidden}svg{display:block}</style>${html}`);
    await page.evaluate(() => document.fonts.ready);
    if (file) await page.screenshot({ path: file });
  };
  // Largest placement inside the 66 dp safe circle, measured on the rendered pixels.
  const safeGroup = async id => {
    const vp = ART[id].vp;
    const pts = await page.evaluate(async ({ s, vp }) => {
      const im = new Image(); im.src = 'data:image/svg+xml,' + encodeURIComponent(s); await im.decode();
      const n = 480, c = Object.assign(document.createElement('canvas'), { width: n, height: n }), x = c.getContext('2d');
      x.drawImage(im, 0, 0, n, n); const d = x.getImageData(0, 0, n, n).data, out = [];
      for (let r = 0; r < n; r++) { let a = -1, b; for (let q = 0; q < n; q++) if (d[(r * n + q) * 4 + 3] > 8) { if (a < 0) a = q; b = q; }
        if (a >= 0) out.push([a, r], [b + 1, r], [a, r + 1], [b + 1, r + 1]); }
      return out.map(p => p.map(v => v * vp / n));
    }, { s: svg(id, ' width="480" height="480"'), vp });
    let best = { r: 1e9 };
    for (let x = vp * .3; x < vp * .7; x += vp / 200) for (let y = vp * .3; y < vp * .7; y += vp / 200) {
      const r = Math.max(...pts.map(p => Math.hypot(p[0] - x, p[1] - y))); if (r < best.r) best = { r, x, y };
    }
    const k = 24 / vp, s = Math.floor(32.9 / best.r / k * 40) / 40 * k;
    return { s: +s.toFixed(5), tx: +(54 - best.x * s).toFixed(2), ty: +(54 - best.y * s).toFixed(2) };
  };
  const at = (id, s, x, y) => `<div style="position:absolute;left:${x}px;top:${y}px">${svg(id, ` width="${s}" height="${s}"`)}</div>`;
  let sheet = '', masks = '';
  await shot('', 100, 100);
  for (const [i, id] of Object.keys(ART).entries()) {
    const x = 40 + i * 580, dir = path.join(OUT, 'android', id), g = await safeGroup(id);
    fs.mkdirSync(dir, { recursive: true });
    fs.writeFileSync(path.join(OUT, `variant-${id}.svg`), svg(id));
    fs.writeFileSync(path.join(dir, 'ic_logo.xml'), vector(id, 48, ART[id].vp));
    fs.writeFileSync(path.join(dir, 'ic_launcher_foreground.xml'), vector(id, 108, 108, g));
    console.log(id, 'launcher', g);
    sheet += `<div style="position:absolute;left:${x}px;top:24px;font-size:36px">${id.toUpperCase()}</div>` +
      at(id, 512, x, 88) + at(id, 96, x, 650) + at(id, 48, x + 136, 698) + at(id, 24, x + 224, 722);
    // Debug only (--check): foreground at 4 px/dp with 72 dp circle mask and 66 dp safe circle.
    masks += `<svg style="position:absolute;left:${i * 440}px" width="432" height="432" viewBox="0 0 108 108"><rect width="108" height="108" fill="#345"/><circle cx="54" cy="54" r="36" fill="${BG}"/><g transform="translate(${g.tx} ${g.ty}) scale(${g.s})">${svg(id).replace(/<\/?svg[^>]*>/g, '')}</g><circle cx="54" cy="54" r="33" fill="none" stroke="red" stroke-width=".4"/></svg>`;
  }
  await shot(sheet, 1752, 786, path.join(OUT, 'overview.png'));
  const check = process.argv[2] === '--check' && process.argv[3];
  if (check) await shot(masks, 1312, 432, path.join(check, 'masks.png'));
  for (const id of Object.keys(ART)) {
    await shot(at(id, 240, 212, 18) + `<div id="t" style="position:absolute;left:0;width:640px;text-align:center;top:270px;line-height:68px;letter-spacing:-.03em;white-space:nowrap;font-size:72px">Chaos<span style="color:${ART[id].accent}">glotze</span></div>`,
      640, 360, path.join(OUT, 'android', id, 'banner.png'));
    console.log(id, 'banner text right edge', await page.evaluate(() => document.getElementById('t').getBoundingClientRect().right));
  }
  await browser.close();
})();
