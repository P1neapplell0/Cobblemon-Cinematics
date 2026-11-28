/* Shared drawing helpers, mainline-inspired graphic primitives, and preserved model playback. */
(() => {
'use strict';

const W = 1200, H = 675, TAU = Math.PI * 2;
const FONT = '"PingFang SC","Hiragino Sans GB","Microsoft YaHei",-apple-system,BlinkMacSystemFont,sans-serif';
const DISPLAY = '"Arial Black","Impact","PingFang SC","Microsoft YaHei",sans-serif';
const MONO = 'ui-monospace,SFMono-Regular,Menlo,Consolas,monospace';

const clamp = (v, a = 0, b = 1) => Math.max(a, Math.min(b, v));
const mix = (a, b, t) => a + (b - a) * t;
const sm = (a, b, v) => { const t = clamp((v - a) / (b - a)); return t * t * (3 - 2 * t); };
const out = v => 1 - (1 - clamp(v)) ** 3;
const outBack = v => { const x = clamp(v) - 1; return 1 + 2.70158 * x * x * x + 1.70158 * x * x; };
const inOut = v => { const x = clamp(v); return x < 0.5 ? 4 * x * x * x : 1 - ((-2 * x + 2) ** 3) / 2; };
const rnd = n => { const x = Math.sin(n * 127.1 + 311.7) * 43758.5453123; return x - Math.floor(x); };

function poly(c, pts, fill, stroke, width = 1) {
  c.beginPath();
  for (let i = 0; i < pts.length; i++) {
    if (i === 0) c.moveTo(pts[i][0], pts[i][1]);
    else c.lineTo(pts[i][0], pts[i][1]);
  }
  c.closePath();
  if (fill) { c.fillStyle = fill; c.fill(); }
  if (stroke) { c.strokeStyle = stroke; c.lineWidth = width; c.stroke(); }
}

function line(c, pts, col, w = 1, cap = 'round') {
  if (pts.length < 2) return;
  c.beginPath();
  c.moveTo(pts[0][0], pts[0][1]);
  for (let i = 1; i < pts.length; i++) c.lineTo(pts[i][0], pts[i][1]);
  c.strokeStyle = col;
  c.lineWidth = w;
  c.lineCap = cap;
  c.lineJoin = 'round';
  c.stroke();
}

function ellipse(c, x, y, rx, ry, rot, col, w = 1, fill = false) {
  if (rx <= 0 || ry <= 0) return;
  c.beginPath();
  c.ellipse(x, y, rx, ry, rot, 0, TAU);
  if (fill) { c.fillStyle = col; c.fill(); }
  else { c.strokeStyle = col; c.lineWidth = w; c.stroke(); }
}

function glow(c, x, y, r, col, alpha = 0.5, scaleY = 1) {
  if (r <= 0 || alpha <= 0) return;
  c.save();
  c.translate(x, y);
  c.scale(1, scaleY);
  const g = c.createRadialGradient(0, 0, 0, 0, 0, r);
  g.addColorStop(0, col);
  g.addColorStop(0.45, col + '66');
  g.addColorStop(1, col + '00');
  c.globalAlpha *= alpha;
  c.fillStyle = g;
  c.fillRect(-r, -r, r * 2, r * 2);
  c.restore();
}

function drawText(c, str, x, y, size, col, opt = {}) {
  c.save();
  c.font = `${opt.italic ? 'italic ' : ''}${opt.weight || 800} ${size}px ${opt.family || FONT}`;
  c.textAlign = opt.align || 'left';
  c.textBaseline = opt.baseline || 'alphabetic';
  if (opt.shadow) {
    c.shadowColor = opt.shadow;
    c.shadowBlur = opt.shadowBlur ?? 12;
    c.shadowOffsetX = opt.shadowX ?? 0;
    c.shadowOffsetY = opt.shadowY ?? 3;
  }
  if (opt.strokeCol) {
    c.strokeStyle = opt.strokeCol;
    c.lineWidth = opt.strokeWidth || 4;
    c.lineJoin = 'round';
    c.strokeText(str, x, y);
  }
  if (col) {
    c.fillStyle = col;
    c.fillText(str, x, y);
  }
  c.restore();
}

/* Iconic Pokémon Poké Ball silhouette emblem (Sword/Shield & Scarlet/Violet style) */
function pokeballEmblem(c, x, y, r, rot, col, alpha = 0.14) {
  c.save();
  c.translate(x, y);
  c.rotate(rot);
  c.globalAlpha *= alpha;
  c.fillStyle = col;
  // Upper arc
  c.beginPath();
  c.arc(0, 0, r, Math.PI + 0.12, -0.12, false);
  c.arc(0, 0, r * 0.42, -0.28, Math.PI + 0.28, true);
  c.closePath();
  c.fill();
  // Lower arc
  c.beginPath();
  c.arc(0, 0, r, 0.12, Math.PI - 0.12, false);
  c.arc(0, 0, r * 0.42, Math.PI - 0.28, 0.28, true);
  c.closePath();
  c.fill();
  // Center button
  c.beginPath();
  c.arc(0, 0, r * 0.25, 0, TAU);
  c.fill();
  c.restore();
}

/* 4-point diamond sparkle (BDSP / SV / Mega glint) */
function sparkle(c, x, y, r, col, alpha = 0.9, rot = 0) {
  if (r <= 0.5 || alpha <= 0.01) return;
  c.save();
  c.translate(x, y);
  c.rotate(rot);
  c.globalAlpha *= alpha;
  c.fillStyle = col;
  const k = r * 0.18;
  c.beginPath();
  c.moveTo(0, -r);
  c.quadraticCurveTo(k, -k, r, 0);
  c.quadraticCurveTo(k, k, 0, r);
  c.quadraticCurveTo(-k, k, -r, 0);
  c.quadraticCurveTo(-k, -k, 0, -r);
  c.closePath();
  c.fill();
  c.restore();
}

/* Sunburst / rotating god rays */
function sunRays(c, cx, cy, innerR, outerR, count, rot, colA, colB, alpha = 0.25) {
  c.save();
  c.translate(cx, cy);
  c.rotate(rot);
  c.globalAlpha *= alpha;
  for (let i = 0; i < count; i++) {
    const a0 = (i / count) * TAU;
    const spread = (TAU / count) * (i % 2 === 0 ? 0.34 : 0.22);
    const g = c.createRadialGradient(0, 0, innerR, 0, 0, outerR);
    const col = i % 2 === 0 ? colA : colB;
    g.addColorStop(0, col);
    g.addColorStop(0.65, col + '55');
    g.addColorStop(1, col + '00');
    c.fillStyle = g;
    c.beginPath();
    c.moveTo(Math.cos(a0 - spread * 0.3) * innerR, Math.sin(a0 - spread * 0.3) * innerR);
    c.lineTo(Math.cos(a0 - spread) * outerR, Math.sin(a0 - spread) * outerR);
    c.lineTo(Math.cos(a0 + spread) * outerR, Math.sin(a0 + spread) * outerR);
    c.lineTo(Math.cos(a0 + spread * 0.3) * innerR, Math.sin(a0 + spread * 0.3) * innerR);
    c.closePath();
    c.fill();
  }
  c.restore();
}

/* Manga focus speedlines radiating from screen edge toward center */
function focusSpeedlines(c, cx, cy, t, count, innerBase, col, alpha = 0.5, seed = 10) {
  c.save();
  c.globalAlpha *= alpha;
  for (let i = 0; i < count; i++) {
    const a = (i / count) * TAU + (rnd(i + seed) - 0.5) * 0.05;
    const pulse = Math.sin(t * 14 + rnd(i * 3 + seed) * TAU) * 35;
    const rIn = innerBase + rnd(i * 7 + seed) * 190 + pulse;
    const rOut = 920;
    const halfW = 0.004 + rnd(i * 11 + seed) * 0.011;
    c.fillStyle = col;
    c.beginPath();
    c.moveTo(cx + Math.cos(a) * rIn, cy + Math.sin(a) * rIn * 0.72);
    c.lineTo(cx + Math.cos(a - halfW) * rOut, cy + Math.sin(a - halfW) * rOut);
    c.lineTo(cx + Math.cos(a + halfW) * rOut, cy + Math.sin(a + halfW) * rOut);
    c.closePath();
    c.fill();
  }
  c.restore();
}

/* Faceted diamond / crystal shard with specular highlight */
function crystalShard(c, x, y, r, rot, colMain, colLight, colEdge, alpha = 0.9) {
  c.save();
  c.translate(x, y);
  c.rotate(rot);
  c.globalAlpha *= alpha;
  const pts = [
    [0, -r],
    [r * 0.62, -r * 0.22],
    [r * 0.44, r * 0.56],
    [0, r * 0.92],
    [-r * 0.48, r * 0.52],
    [-r * 0.64, -r * 0.2],
  ];
  poly(c, pts, colMain);
  // Top-left bright facet
  poly(c, [pts[0], [0, -r * 0.05], pts[5]], colLight);
  // Center-right prism facet
  poly(c, [pts[0], pts[1], [0, -r * 0.05]], '#ffffff68');
  // Lower shadow facet
  poly(c, [[0, -r * 0.05], pts[2], pts[3], pts[4]], '#0a163838');
  // Crisp outer edge + internal ridge
  poly(c, pts, null, colEdge, 1.5);
  line(c, [pts[5], [0, -r * 0.05], pts[1]], colEdge, 1.1);
  line(c, [pts[0], [0, -r * 0.05], pts[3]], '#ffffffaa', 1.0);
  c.restore();
}

/* Iconic Mega Evolution DNA Helix Emblem (XY/ORAS rainbow double-strand ring) */
function megaEmblem(c, cx, cy, r, t, alpha = 0.85) {
  c.save();
  c.translate(cx, cy);
  c.globalAlpha *= alpha;
  // Soft prismatic aura
  glow(c, 0, 0, r * 1.45, '#ff6fe8', 0.32);
  glow(c, 0, 0, r * 1.15, '#58f2ff', 0.28);

  // Outer faceted rainbow ring
  const segs = 36;
  for (let i = 0; i < segs; i++) {
    const a0 = (i / segs) * TAU + t * 0.35;
    const a1 = ((i + 1.08) / segs) * TAU + t * 0.35;
    const hue = (i * 10 + t * 55) % 360;
    c.beginPath();
    c.arc(0, 0, r, a0, a1);
    c.strokeStyle = `hsl(${hue}, 96%, 68%)`;
    c.lineWidth = r * 0.14;
    c.lineCap = 'butt';
    c.stroke();
  }
  // Inner crisp white ring
  ellipse(c, 0, 0, r * 0.84, r * 0.84, 0, '#ffffffcc', 2);

  // Classic curved DNA strand inside the ring
  const strandA = [], strandB = [];
  for (let i = 0; i <= 40; i++) {
    const f = i / 40;
    const y = mix(-r * 0.68, r * 0.68, f);
    const phase = f * Math.PI * 2.2 - t * 2.6;
    const amp = r * 0.36 * Math.sin(f * Math.PI);
    strandA.push([Math.sin(phase) * amp, y]);
    strandB.push([-Math.sin(phase) * amp, y]);
    if (i % 5 === 0 && i > 2 && i < 38) {
      line(c, [strandA[i], strandB[i]], 'rgba(255,255,255,0.65)', Math.max(1.5, r * 0.03));
    }
  }
  const gA = c.createLinearGradient(0, -r * 0.7, 0, r * 0.7);
  gA.addColorStop(0, '#ff5fd2'); gA.addColorStop(0.5, '#ffe866'); gA.addColorStop(1, '#50f5ff');
  const gB = c.createLinearGradient(0, -r * 0.7, 0, r * 0.7);
  gB.addColorStop(0, '#50f5ff'); gB.addColorStop(0.5, '#8aff7a'); gB.addColorStop(1, '#c07bff');
  line(c, strandA, gA, Math.max(3, r * 0.095));
  line(c, strandB, gB, Math.max(3, r * 0.095));
  c.restore();
}

/* Mainline Pokémon style angled nameplate banner */
function drawBanner(c, x, y, w, h, title, subtitle, opt = {}) {
  const alpha = opt.alpha ?? 1;
  if (alpha <= 0.01) return;
  const skew = opt.skew ?? 24;
  const accent = opt.accent || '#5cf6ff';
  const accent2 = opt.accent2 || accent;
  const bgA = opt.bgA || 'rgba(12, 18, 34, 0.92)';
  const bgB = opt.bgB || 'rgba(18, 28, 52, 0.86)';
  c.save();
  c.globalAlpha *= alpha;
  c.translate(x, y);

  const halfW = w / 2, halfH = h / 2;
  const pts = [
    [-halfW + skew, -halfH],
    [halfW, -halfH],
    [halfW - skew, halfH],
    [-halfW, halfH],
  ];

  // Drop shadow
  c.save();
  c.translate(0, 6);
  poly(c, pts, 'rgba(0,0,0,0.45)');
  c.restore();

  // Main body gradient
  const grad = c.createLinearGradient(-halfW, 0, halfW, 0);
  grad.addColorStop(0, bgA);
  grad.addColorStop(0.5, bgB);
  grad.addColorStop(1, bgA);
  poly(c, pts, grad);

  // Left vibrant accent wedge
  const wedgeW = opt.wedge || 14;
  poly(c, [
    [-halfW + skew, -halfH],
    [-halfW + skew + wedgeW, -halfH],
    [-halfW + wedgeW, halfH],
    [-halfW, halfH],
  ], accent);

  // Right subtle accent tail
  poly(c, [
    [halfW - 10, -halfH],
    [halfW, -halfH],
    [halfW - skew, halfH],
    [halfW - skew - 10, halfH],
  ], accent2);

  // Top luminous rim highlight
  const rim = c.createLinearGradient(-halfW, 0, halfW, 0);
  rim.addColorStop(0, accent);
  rim.addColorStop(0.5, '#ffffff');
  rim.addColorStop(1, accent2);
  line(c, [[-halfW + skew, -halfH], [halfW, -halfH]], rim, 2.5);
  line(c, [[-halfW, halfH], [halfW - skew, halfH]], accent + '88', 1.5);

  // Subtle decorative badge/icon on left if provided
  if (opt.icon) opt.icon(c, -halfW + skew + wedgeW + 26, 0);

  const textX = opt.icon ? 14 : 0;
  if (subtitle) {
    drawText(c, subtitle, textX, -halfH + 22, opt.subSize || 13, opt.subCol || accent, {
      align: 'center', weight: 800, family: MONO, shadow: 'rgba(0,0,0,0.65)', shadowBlur: 6
    });
    drawText(c, title, textX, halfH - 15, opt.titleSize || 30, '#ffffff', {
      align: 'center', weight: 900, strokeCol: 'rgba(6,10,20,0.75)', strokeWidth: 4, shadow: 'rgba(0,0,0,0.55)'
    });
  } else {
    drawText(c, title, textX, 10, opt.titleSize || 30, '#ffffff', {
      align: 'center', weight: 900, strokeCol: 'rgba(6,10,20,0.75)', strokeWidth: 4, shadow: 'rgba(0,0,0,0.55)'
    });
  }
  c.restore();
}

/* Preserved foreground models, player actions, Pokémon cries, and badge animation */
function drawForegroundModel(c, key, t, opt = {}, state = {}) {
  const models = window.CinematicModels;
  if (!models?.available) return;

  if (key === 'vsleft') {
    models.figure(c, 'lucario', t, { x: opt.x, y: 525, size: 10, yaw: 26, pitch: 7 });
    return;
  }
  if (key === 'trainer') {
    const swing = t >= 1 && t <= 1.45 ? Math.sin(((t - 1) / 0.8) * Math.PI) : 0;
    const pose = {
      right_arm: [-88 * Math.sin(Math.sqrt(swing) * Math.PI), -28 * swing, -8],
      left_arm: [0, 0, 5],
    };
    models.figure(c, 'skin', t, {
      x: opt.x, y: 528, size: 11.7, yaw: -22, pitch: 7, pose, ball: t < 1.45,
    });
    return;
  }
  if (key === 'wild') {
    const f = out((t - 0.08) / 0.68);
    models.figure(c, 'mewtwo', t, {
      x: 600 + (1 - f) * 430, y: 493, size: 7.9, yaw: -14, pitch: 5,
      tint: t < 0.8 ? [0.16, 0.22, 0.36] : [1, 1, 1],
    });
    return;
  }
  if (key === 'badge') {
    const icon = models.assets.badge?.image;
    if (!icon) return;
    const q = clamp((t - 0.18) / 0.82);
    const scale = Math.max(0, outBack(q));
    const sz = 204 * scale;
    c.save();
    c.imageSmoothingEnabled = false;
    c.translate(600, 311);
    c.rotate(((-16 * (1 - q)) + Math.sin(t / 0.42) * 0.8) * Math.PI / 180);
    // Warm golden drop glow behind the badge item
    c.shadowColor = 'rgba(255, 224, 110, 0.65)';
    c.shadowBlur = 24;
    c.drawImage(icon, -sz / 2, -sz / 2, sz, sz);
    c.restore();
    return;
  }

  // Gimmicks (mega, dynamax, zmove, tera): Player victory/reach pose -> Pokémon reveal & cry
  const retreat = sm(1.5, 2.02, t);
  const visibility = out(t / 0.52) * (1 - retreat);
  if (visibility > 0.008) {
    models.figure(c, 'skin', t, {
      x: 600,
      y: 480 + (1 - visibility) * 410,
      size: 10.2 * visibility,
      yaw: -17,
      pitch: 6,
      pose: { left_arm: [-170, 0, 0], right_arm: [30, 0, 30] },
    });
  }
  if (t < 2.02) return;

  const p = clamp((t - 2.02) / 0.62);
  const reveal = outBack(p);
  const pokemon = key === 'dynamax'
    ? (state.gmax ? 'gmax' : 'gengar')
    : key === 'zmove' ? 'pikachu'
    : key === 'tera' ? 'eevee'
    : 'mega';
  const baseScale = { mega: 8.5, gmax: 3.9, gengar: 13.4, pikachu: 13.3, eevee: 12.2 }[pokemon];
  const yaw = { mega: -18, gmax: -9, gengar: -14, pikachu: -15, eevee: -21 }[pokemon];
  const pulse = key === 'dynamax' ? 1 + Math.sin((t - 2.02) * 5.8) * 0.025 : 1;
  // Brief pure-white energy emergence tint right at reveal
  const emergeWhite = clamp(1 - (t - 2.02) / 0.22);
  const tint = emergeWhite > 0.05
    ? [1 + emergeWhite * 0.65, 1 + emergeWhite * 0.65, 1 + emergeWhite * 0.65]
    : [1, 1, 1];

  models.figure(c, pokemon, t - 2.02, {
    x: 600,
    y: pokemon === 'gmax' ? 494 : 487,
    size: baseScale * reveal * pulse,
    yaw,
    pitch: pokemon === 'gmax' ? -7 : 8,
    cry: t - 2.02,
    crown: key === 'tera',
    tint,
  });
}

window.CinematicFX = {
  W, H, TAU, FONT, DISPLAY, MONO,
  clamp, mix, sm, out, outBack, inOut, rnd,
  poly, line, ellipse, glow, drawText,
  pokeballEmblem, sparkle, sunRays, focusSpeedlines,
  crystalShard, megaEmblem, drawBanner, drawForegroundModel,
};
})();
