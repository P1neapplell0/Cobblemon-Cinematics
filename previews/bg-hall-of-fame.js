/* 08. HALL OF FAME — Mainline Pokémon-inspired Champion Induction Ceremony (1~6 Party Dynamic). */
(() => {
'use strict';

const FX = window.CinematicFX;
const {
  W, H, TAU, FONT, DISPLAY, MONO,
  clamp, mix, sm, out, outBack, inOut, rnd,
  poly, line, ellipse, glow, drawText,
  pokeballEmblem, sparkle, sunRays,
} = FX;

/* Showcase party built from bundled Cobblemon 3D models (1~6 selectable in preview) */
const PARTY_PRESETS = [
  {
    model: 'lucario', cn: '路卡利欧', en: 'LUCARIO', level: 68, gender: '♂',
    types: [{ name: '格斗', col: '#e85d3f' }, { name: '钢', col: '#69b7d4' }],
    accent: '#42c4ff', accent2: '#ffd966', tintBg: '#10346e',
    soloSize: 7.3, soloY: 506, groupScale: 0.72, yaw: 24,
  },
  {
    model: 'gengar', cn: '耿鬼', en: 'GENGAR', level: 66, gender: '♂',
    types: [{ name: '幽灵', col: '#9566e8' }, { name: '毒', col: '#c858d6' }],
    accent: '#be84ff', accent2: '#ff70c8', tintBg: '#2b1354',
    soloSize: 9.2, soloY: 504, groupScale: 0.74, yaw: 22,
  },
  {
    model: 'pikachu', cn: '皮卡丘', en: 'PIKACHU', level: 65, gender: '♀',
    types: [{ name: '电', col: '#f7c92b' }],
    accent: '#ffe04d', accent2: '#ff962e', tintBg: '#4a3109',
    soloSize: 11.2, soloY: 504, groupScale: 0.78, yaw: 20,
  },
  {
    model: 'eevee', cn: '伊布', en: 'EEVEE', level: 64, gender: '♀',
    types: [{ name: '一般', col: '#d4b48c' }],
    accent: '#ffd89c', accent2: '#ff9e7d', tintBg: '#422918',
    soloSize: 12.2, soloY: 504, groupScale: 0.80, yaw: 22,
  },
  {
    model: 'mewtwo', cn: '超梦', en: 'MEWTWO', level: 70, gender: '—',
    types: [{ name: '超能力', col: '#ff6ca8' }],
    accent: '#b48cff', accent2: '#5cf5e0', tintBg: '#23134c',
    soloSize: 7.6, soloY: 506, groupScale: 0.72, yaw: 22,
  },
  {
    model: 'mega', cn: '超级路卡利欧', en: 'MEGA LUCARIO', level: 72, gender: '♂',
    types: [{ name: '格斗', col: '#e85d3f' }, { name: '钢', col: '#69b7d4' }],
    accent: '#5be6ff', accent2: '#ff74d8', tintBg: '#17255e',
    soloSize: 7.3, soloY: 508, groupScale: 0.72, yaw: 24,
  },
];

const OPEN_DUR = 2.60;
const SLOT_DUR = 2.40;
const FINALE_DUR = 5.00;
const TAIL_DUR = 0.72;

function getParty(count) {
  const n = clamp(Math.round(count || 6), 1, 6);
  return PARTY_PRESETS.slice(0, n);
}

function getMetrics(count) {
  const party = getParty(count);
  const n = party.length;
  const finaleStart = +(OPEN_DUR + n * SLOT_DUR).toFixed(2);
  const dur = +(finaleStart + FINALE_DUR).toFixed(2);
  const tail = +(dur - TAIL_DUR).toFixed(2);
  const still = +(finaleStart + 1.55).toFixed(2);
  const beats = [
    [0.0, '入殿启幕'],
    [1.15, '球台登录'],
  ];
  for (let i = 0; i < n; i++) {
    beats.push([+(OPEN_DUR + i * SLOT_DUR + 0.52).toFixed(2), `No.${i + 1} ${party[i].cn}`]);
  }
  beats.push([+(finaleStart + 0.75).toFixed(2), '冠军合影']);
  return { n, party, openDur: OPEN_DUR, slotDur: SLOT_DUR, finaleStart, finaleDur: FINALE_DUR, dur, tail, still, hit: finaleStart, beats };
}

/* --------------------------------------------------------------------------
 * Regal Hall of Fame Graphic Primitives (Laurel, Ribbon, Poké Ball Pip, Stage)
 * -------------------------------------------------------------------------- */
function drawLaurelWreath(c, cx, cy, r, col = '#ffd978', alpha = 0.75) {
  c.save();
  c.translate(cx, cy);
  c.globalAlpha *= alpha;
  for (const dir of [-1, 1]) {
    // Graceful curved stem
    c.beginPath();
    c.arc(0, 0, r, dir < 0 ? Math.PI * 0.62 : Math.PI * 0.38, dir < 0 ? Math.PI * 1.38 : -Math.PI * 0.38, dir > 0);
    c.strokeStyle = col;
    c.lineWidth = Math.max(2, r * 0.028);
    c.stroke();

    // Overlapping ceremonial leaves along the arc
    const leaves = 9;
    for (let i = 0; i < leaves; i++) {
      const f = i / (leaves - 1);
      const ang = dir < 0
        ? mix(Math.PI * 0.66, Math.PI * 1.34, f)
        : mix(Math.PI * 0.34, -Math.PI * 0.34, f);
      const lx = Math.cos(ang) * r;
      const ly = Math.sin(ang) * r;
      const leafLen = r * mix(0.19, 0.13, Math.abs(f - 0.45));
      const leafW = leafLen * 0.38;
      for (const side of [-1, 1]) {
        c.save();
        c.translate(lx, ly);
        c.rotate(ang + (dir < 0 ? Math.PI * 0.5 : -Math.PI * 0.5) + side * 0.56);
        c.beginPath();
        c.moveTo(0, 0);
        c.quadraticCurveTo(leafLen * 0.5, -leafW, leafLen, 0);
        c.quadraticCurveTo(leafLen * 0.5, leafW, 0, 0);
        c.fillStyle = side > 0 ? col : '#fff3c4';
        c.fill();
        c.restore();
      }
    }
  }
  c.restore();
}

function drawChampionRibbon(c, cx, cy, r, alpha = 1) {
  c.save();
  c.translate(cx, cy);
  c.globalAlpha *= alpha;
  // Twin swallowtail ribbons hanging down
  poly(c, [[-r * 0.52, r * 0.2], [-r * 0.12, r * 0.2], [-r * 0.26, r * 1.38], [-r * 0.48, r * 1.12], [-r * 0.72, r * 1.38]], '#d62e4e');
  poly(c, [[r * 0.12, r * 0.2], [r * 0.52, r * 0.2], [r * 0.72, r * 1.38], [r * 0.48, r * 1.12], [r * 0.26, r * 1.38]], '#b8203f');
  // Scalloped gold rosette medal
  const pts = [];
  const teeth = 16;
  for (let i = 0; i < teeth * 2; i++) {
    const a = (i / (teeth * 2)) * TAU;
    const rr = i % 2 === 0 ? r : r * 0.82;
    pts.push([Math.cos(a) * rr, Math.sin(a) * rr]);
  }
  poly(c, pts, '#f2b838', '#fff5cc', 1.6);
  ellipse(c, 0, 0, r * 0.66, r * 0.66, 0, '#132454', 1, true);
  ellipse(c, 0, 0, r * 0.66, r * 0.66, 0, '#ffe89a', 1.8, false);
  // Inner miniature Poké Ball crest
  pokeballEmblem(c, 0, 0, r * 0.44, 0, '#ffe896', 0.95);
  c.restore();
}

function drawPokeballPip(c, x, y, r, status, t) {
  // status: 'done' | 'active' | 'pending'
  c.save();
  c.translate(x, y);
  if (status === 'active') {
    const pulse = 1 + Math.sin(t * 9) * 0.14;
    glow(c, 0, 0, r * 2.5 * pulse, '#ffe478', 0.58);
    ellipse(c, 0, 0, r * 1.36 * pulse, r * 1.36 * pulse, 0, '#fff2b0', 1.8, false);
  } else if (status === 'done') {
    glow(c, 0, 0, r * 1.6, '#ffcf54', 0.3);
  }

  const alpha = status === 'pending' ? 0.26 : 1;
  c.globalAlpha *= alpha;
  // Upper half
  c.beginPath();
  c.arc(0, 0, r, Math.PI, TAU);
  c.closePath();
  c.fillStyle = status === 'active' ? '#ff5268' : status === 'done' ? '#f5c542' : '#536285';
  c.fill();
  // Lower half
  c.beginPath();
  c.arc(0, 0, r, 0, Math.PI);
  c.closePath();
  c.fillStyle = status === 'pending' ? '#2c3652' : '#fff8e8';
  c.fill();
  // Equatorial band & outline
  line(c, [[-r, 0], [r, 0]], '#0b1228', Math.max(2, r * 0.24));
  ellipse(c, 0, 0, r, r, 0, status === 'pending' ? '#6b7aa0' : '#0b1228', 1.6, false);
  // Center button
  ellipse(c, 0, 0, r * 0.34, r * 0.34, 0, '#0b1228', 1, true);
  ellipse(c, 0, 0, r * 0.20, r * 0.20, 0, status === 'active' ? '#fffce0' : '#ffffff', 1, true);
  c.restore();
}

function drawSanctuaryBackdrop(c, t, accent, tintBg, intensity = 1) {
  // Deep celestial cathedral gradient
  const bg = c.createRadialGradient(600, 230, 30, 600, 320, 820);
  bg.addColorStop(0, tintBg || '#193575');
  bg.addColorStop(0.46, '#0d1a42');
  bg.addColorStop(0.84, '#070d24');
  bg.addColorStop(1, '#040714');
  c.fillStyle = bg;
  c.fillRect(0, 0, W, H);

  // Subtle warm celestial gold zenith glow
  glow(c, 600, 120, 540, '#ffd87a', 0.16 * intensity, 0.55);
  if (accent) glow(c, 600, 340, 480, accent, 0.15 * intensity, 0.72);

  // Cathedral dome sunburst rays
  sunRays(c, 600, 195, 24, 880, 16, t * 0.055, '#ffe59c', '#fff6d6', 0.16 * intensity);
  sunRays(c, 600, 195, 18, 740, 8, -t * 0.035 + 0.2, accent || '#70d2ff', '#ffe28a', 0.11 * intensity);

  // Subtle marble-gold sanctuary pillars on far left & right
  c.save();
  for (const side of [-1, 1]) {
    const px = 600 + side * 525;
    const colG = c.createLinearGradient(px - 36, 0, px + 36, 0);
    colG.addColorStop(0, 'rgba(255, 224, 140, 0)');
    colG.addColorStop(0.5, `rgba(255, 224, 140, ${0.12 * intensity})`);
    colG.addColorStop(1, 'rgba(255, 224, 140, 0)');
    c.fillStyle = colG;
    c.fillRect(px - 36, 0, 72, H);
    line(c, [[px - side * 14, 0], [px - side * 14, H]], `rgba(255, 230, 158, ${0.18 * intensity})`, 1.5);
  }
  c.restore();

  // Perspective Sanctuary Marble Floor (y: 445..675)
  const floorTop = 448;
  const fg = c.createLinearGradient(0, floorTop, 0, H);
  fg.addColorStop(0, 'rgba(18, 34, 78, 0.15)');
  fg.addColorStop(0.28, 'rgba(26, 46, 98, 0.62)');
  fg.addColorStop(1, 'rgba(8, 14, 34, 0.94)');
  c.fillStyle = fg;
  c.fillRect(0, floorTop, W, H - floorTop);

  // Gold perspective radiating floor lines
  c.save();
  c.strokeStyle = `rgba(255, 218, 128, ${0.14 * intensity})`;
  c.lineWidth = 1.2;
  for (let i = -7; i <= 7; i++) {
    c.beginPath();
    c.moveTo(600 + i * 38, floorTop);
    c.lineTo(600 + i * 165, H + 20);
    c.stroke();
  }
  for (let r = 0; r < 5; r++) {
    const y = floorTop + Math.pow((r + 0.4) / 5, 1.55) * (H - floorTop);
    line(c, [[0, y], [W, y]], `rgba(255, 222, 138, ${(0.08 + r * 0.03) * intensity})`, 1);
  }
  c.restore();

  // Floating celestial gold stardust motes
  for (let i = 0; i < 42; i++) {
    const x = rnd(i * 19 + 5) * W;
    const y = ((rnd(i * 31 + 3) * H - t * (16 + rnd(i * 7) * 28)) % H + H) % H;
    const tw = 0.35 + 0.65 * Math.sin(t * (2.6 + rnd(i * 11) * 3) + i);
    const sz = 1.5 + rnd(i * 13) * 3.5;
    if (i % 4 === 0) {
      sparkle(c, x, y, sz * 2.1, i % 8 === 0 ? '#ffffff' : '#ffe89e', tw * 0.72 * intensity);
    } else {
      ellipse(c, x, y, sz, sz, 0, i % 3 === 0 ? `rgba(255,232,158,${tw * 0.55 * intensity})` : `rgba(170,224,255,${tw * 0.42 * intensity})`, 1, true);
    }
  }
}

function drawConfetti(c, t, count, alpha = 1) {
  if (alpha <= 0.01) return;
  const cols = ['#ffe47a', '#fff7d6', '#56d8ff', '#ff6b8b', '#c699ff', '#ffbe4d'];
  c.save();
  c.globalAlpha *= alpha;
  for (let i = 0; i < count; i++) {
    const speedY = 48 + rnd(i * 17) * 86;
    const drift = Math.sin(t * (1.8 + rnd(i * 5) * 1.6) + i) * 34;
    const x = (rnd(i * 29 + 1) * (W + 120) - 60 + drift + W + 120) % (W + 120) - 60;
    const y = ((rnd(i * 41 + 9) * (H + 160) + t * speedY) % (H + 160)) - 80;
    const rot = t * (2.2 + rnd(i * 11) * 3.2) * (i % 2 ? 1 : -1) + i;
    const rw = 5 + rnd(i * 3) * 6;
    const rh = 9 + rnd(i * 7) * 10;
    const flip = Math.cos(t * (3.5 + rnd(i * 13) * 3) + i * 1.7);
    c.save();
    c.translate(x, y);
    c.rotate(rot);
    c.scale(1, Math.max(0.22, Math.abs(flip)));
    c.fillStyle = cols[i % cols.length];
    c.fillRect(-rw / 2, -rh / 2, rw, rh);
    c.restore();
  }
  c.restore();
}

function drawGoldWipe(c, progress) {
  if (progress <= 0.004 || progress >= 0.996) return;
  const x = mix(-260, W + 460, inOut(progress));
  const peak = Math.sin(progress * Math.PI);
  c.save();
  poly(c, [[x - 210, 0], [x, 0], [x - 280, H], [x - 490, H]], `rgba(255, 214, 102, ${peak * 0.72})`);
  poly(c, [[x - 86, 0], [x - 20, 0], [x - 300, H], [x - 366, H]], `rgba(255, 252, 232, ${peak * 0.92})`);
  c.restore();
}

/* --------------------------------------------------------------------------
 * ACT 1: HALL OF FAME OPENING & POKÉ BALL REGISTRATION PEDESTAL
 * -------------------------------------------------------------------------- */
function drawActOpening(c, t, m, state, thumb) {
  const enter = out(t / 0.55);
  const exitWipe = sm(m.openDur - 0.30, m.openDur, t);

  drawSanctuaryBackdrop(c, t, '#ffda72', '#173473', 1.05);

  // Embossed Grand Poké Ball Emblem on the sanctuary floor
  c.save();
  c.translate(600, 520);
  c.scale(1, 0.28);
  pokeballEmblem(c, 0, 0, 320, t * 0.14, '#ffd978', 0.22 * enter);
  ellipse(c, 0, 0, 360, 360, 0, '#ffe49655', 4, false);
  c.restore();

  // Giant rotating Laurel & Sanctuary Seal behind title
  c.save();
  const crestScale = outBack(clamp((t - 0.18) / 0.75));
  c.translate(600, 266);
  c.scale(crestScale, crestScale);
  glow(c, 0, 0, 260, '#ffd872', 0.34);
  pokeballEmblem(c, 0, 0, 146, -t * 0.12, '#ffe596', 0.18);
  drawLaurelWreath(c, 0, 4, 186, '#ffd872', 0.72);
  ellipse(c, 0, 0, 166, 166, 0, '#ffe69e55', 2, false);
  c.restore();

  // Main Ceremonial Title ("HALL OF FAME / 欢迎登入名人堂")
  const titleIn = out((t - 0.28) / 0.52);
  if (titleIn > 0.01) {
    c.save();
    c.globalAlpha *= titleIn;
    const ty = mix(22, 0, titleIn);
    drawText(c, 'POKÉMON LEAGUE · SANCTUARY', 600, 178 + ty, 15, '#ffe89e', {
      align: 'center', weight: 800, family: MONO, shadow: '#050918', shadowBlur: 8,
    });
    const tg = c.createLinearGradient(0, 200, 0, 286);
    tg.addColorStop(0, '#ffffff');
    tg.addColorStop(0.52, '#fff2bc');
    tg.addColorStop(1, '#f0b63a');
    drawText(c, 'HALL OF FAME', 600, 264 + ty, 78, tg, {
      align: 'center', weight: 900, family: DISPLAY,
      strokeCol: '#121d42', strokeWidth: 9, shadow: 'rgba(255,212,96,0.55)', shadowBlur: 22,
    });
    // Crisp gold underline with central star
    const lineW = 240 * titleIn;
    line(c, [[600 - lineW, 284 + ty], [600 + lineW, 284 + ty]], '#ffe07d', 2.2);
    sparkle(c, 600, 284 + ty, 12, '#fff9db', 0.95);
    drawText(c, '欢 迎 登 入 名 人 堂', 600, 326 + ty, 30, '#ffffff', {
      align: 'center', weight: 900, strokeCol: '#0d1636', strokeWidth: 5, shadow: '#00000099', shadowBlur: 10,
    });
    c.restore();
  }

  // Iconic Mainline Poké Ball Registration Pedestal (1~6 Balls activating sequentially!)
  const n = m.n;
  const daisY = 508;
  const daisIn = out((t - 0.20) / 0.45);
  c.save();
  c.globalAlpha *= daisIn;
  // Curved glowing dais bar
  const barW = Math.max(260, n * 96 + 90);
  const bgP = c.createLinearGradient(600 - barW / 2, daisY, 600 + barW / 2, daisY);
  bgP.addColorStop(0, 'rgba(14, 28, 66, 0)');
  bgP.addColorStop(0.18, 'rgba(18, 36, 82, 0.88)');
  bgP.addColorStop(0.5, 'rgba(32, 56, 118, 0.95)');
  bgP.addColorStop(0.82, 'rgba(18, 36, 82, 0.88)');
  bgP.addColorStop(1, 'rgba(14, 28, 66, 0)');
  c.fillStyle = bgP;
  c.fillRect(600 - barW / 2, daisY - 36, barW, 72);
  line(c, [[600 - barW * 0.44, daisY - 36], [600 + barW * 0.44, daisY - 36]], '#ffe28a88', 2);
  line(c, [[600 - barW * 0.44, daisY + 36], [600 + barW * 0.44, daisY + 36]], '#ffe28a55', 1.5);

  const spacing = n === 1 ? 0 : Math.min(98, 490 / (n - 1));
  const startX = 600 - ((n - 1) * spacing) / 2;
  for (let i = 0; i < n; i++) {
    const bx = startX + i * spacing;
    const activateAt = 0.58 + i * 0.22;
    const activeP = clamp((t - activateAt) / 0.28);
    const pop = activeP > 0 ? outBack(activeP) : 0;
    const lit = t >= activateAt;

    // Upward golden registration beam shooting to celestial dome!
    if (lit) {
      const beamFade = clamp(1 - (t - activateAt) / 0.95) * 0.55 + 0.16;
      const bgBeam = c.createLinearGradient(bx, daisY, bx, 0);
      bgBeam.addColorStop(0, `rgba(255, 224, 118, ${beamFade})`);
      bgBeam.addColorStop(0.55, `rgba(116, 220, 255, ${beamFade * 0.45})`);
      bgBeam.addColorStop(1, 'rgba(255, 255, 255, 0)');
      c.fillStyle = bgBeam;
      c.fillRect(bx - 16, 0, 32, daisY);

      // Expanding impact ring on activation
      const ringP = clamp((t - activateAt) / 0.45);
      if (ringP < 1) {
        ellipse(c, bx, daisY, 20 + out(ringP) * 44, 10 + out(ringP) * 18, 0, '#fff5c2', 3 * (1 - ringP), false);
      }
    }

    // Pedestal socket ring
    ellipse(c, bx, daisY + 14, 28, 9, 0, lit ? '#ffe28a99' : '#6f85b844', 1.6, false);
    const r = lit ? mix(17, 21, pop) : 16;
    drawPokeballPip(c, bx, daisY - 2, r, lit ? 'active' : 'pending', t + i);
  }
  if (!thumb) {
    const regCount = Math.min(n, Math.max(0, Math.floor((t - 0.58) / 0.22) + 1));
    drawText(c, `正在记录冠军队伍数据 · PARTY ${regCount} / ${n}`, 600, daisY + 66, 15, '#ffe7a6', {
      align: 'center', weight: 700, family: MONO, shadow: '#050918', shadowBlur: 6,
    });
  }
  c.restore();

  // Pure ivory-gold opening entry flash (0..0.45s)
  const openFlash = clamp(1 - t / 0.45);
  if (openFlash > 0.01 && !state.soft) {
    c.fillStyle = `rgba(255, 249, 226, ${openFlash * 0.72})`;
    c.fillRect(0, 0, W, H);
  }

  drawGoldWipe(c, exitWipe);
}

/* --------------------------------------------------------------------------
 * ACT 2: INDIVIDUAL PARTY ROLL-CALL (1~6 Pokémon Solo Spotlight & Cry)
 * -------------------------------------------------------------------------- */
function drawActSolo(c, t, m, slotIdx, lt, state, thumb) {
  const models = window.CinematicModels;
  const p = m.party[slotIdx];
  const slotDur = m.slotDur;
  const enter = out(lt / 0.42);
  const wipeIn = clamp(lt / 0.22);
  const wipeOut = sm(slotDur - 0.24, slotDur, lt);

  // Background tinted harmoniously by the Pokémon's primary type color
  drawSanctuaryBackdrop(c, t, p.accent, p.tintBg, 0.95);

  // Iconic Mainline Diagonal Frosted Sash sweeping across the left-center stage
  c.save();
  const sashShift = (1 - enter) * -120;
  poly(c, [
    [90 + sashShift, 0], [585 + sashShift, 0],
    [435 + sashShift, H], [-60 + sashShift, H],
  ], 'rgba(255, 255, 255, 0.055)');
  line(c, [[585 + sashShift, 0], [435 + sashShift, H]], p.accent + '66', 2.5);
  line(c, [[597 + sashShift, 0], [447 + sashShift, H]], '#ffe59c44', 1.2);
  c.restore();

  // Giant Translucent Watermark Portrait drifting behind (Gen 3/4/7 Hall of Fame signature!)
  if (models?.available) {
    c.save();
    c.globalAlpha = 0.16 * enter * (1 - wipeOut * 0.7);
    const driftX = mix(240, 175, clamp(lt / slotDur));
    models.figure(c, p.model, lt, {
      x: driftX, y: p.soloY + 95,
      size: p.soloSize * 1.62,
      yaw: -p.yaw * 0.8, pitch: 4,
      tint: [1.18, 1.22, 1.38],
    });
    c.restore();
  }

  // Luminous Circular Hall of Fame Dais under the live Pokémon (x = 345, y = 510)
  const px = 345;
  const py = p.soloY;
  c.save();
  // Vertical soft sanctuary spotlight cone
  const cone = c.createLinearGradient(px, 0, px, py + 20);
  cone.addColorStop(0, 'rgba(255, 240, 185, 0.02)');
  cone.addColorStop(0.55, p.accent + '22');
  cone.addColorStop(1, 'rgba(255, 224, 128, 0.34)');
  poly(c, [[px - 105, 0], [px + 105, 0], [px + 205, py + 15], [px - 205, py + 15]], cone);

  // Rotating pedestal rings on the floor
  c.translate(px, py + 6);
  c.scale(1, 0.30);
  glow(c, 0, 0, 215, p.accent, 0.42 * enter);
  glow(c, 0, 0, 140, '#ffe89c', 0.48 * enter);
  pokeballEmblem(c, 0, 0, 148, t * 0.45, '#ffe394', 0.42 * enter);
  ellipse(c, 0, 0, 174, 174, 0, '#ffe594', 4.5, false);
  ellipse(c, 0, 0, 198, 198, 0, p.accent + '99', 2.5, false);
  c.restore();

  // Poké Ball Emergence Flash Ring at start of spotlight
  if (lt < 0.48) {
    const pop = clamp(lt / 0.48);
    glow(c, px, py - 140, 250 * (1 - pop * 0.35), '#fff8d6', (1 - pop) * 0.65);
    ellipse(c, px, py - 120, 40 + out(pop) * 210, 40 + out(pop) * 210, 0, '#ffffff', 4 * (1 - pop), false);
  }

  // Live 3D Pokémon Model with Original Cobblemon Cry!
  if (models?.available) {
    const spring = outBack(clamp(lt / 0.44));
    const emergeWhite = clamp(1 - lt / 0.24);
    const tint = emergeWhite > 0.04
      ? [1 + emergeWhite * 0.65, 1 + emergeWhite * 0.65, 1 + emergeWhite * 0.55]
      : [1, 1, 1];
    models.figure(c, p.model, lt, {
      x: px, y: py,
      size: p.soloSize * Math.max(0.01, spring),
      yaw: p.yaw + Math.sin(lt * 1.4) * 3.5,
      pitch: 6,
      cry: lt - 0.28,
      tint,
    });
  }

  // Ascending golden & elemental celebration sparks around the Pokémon
  for (let i = 0; i < 16; i++) {
    const a = rnd(i * 17 + slotIdx * 7) * TAU;
    const rad = 75 + rnd(i * 11) * 145;
    const sx = px + Math.cos(a + lt * 0.5) * rad;
    const sy = py - ((lt * (95 + rnd(i * 13) * 80) + rnd(i * 5) * 360) % 390);
    const sa = Math.sin(clamp((py - sy) / 390) * Math.PI);
    sparkle(c, sx, sy, 6 + rnd(i * 3) * 7, i % 2 === 0 ? '#fff0b3' : p.accent, sa * 0.85 * enter);
  }

  // --- RIGHT-SIDE OFFICIAL HALL OF FAME REGISTRATION CARD ---
  if (!thumb) {
    const cardIn = out(clamp((lt - 0.10) / 0.44));
    const cardSlide = (1 - cardIn) * 85;
    const cx = 612 + cardSlide;
    const cy = 122;
    const cw = 516;
    const ch = 430;
    const cut = 26;

    c.save();
    c.globalAlpha *= cardIn * (1 - wipeOut * 0.85);

    // Card shadow + beveled dark royal sapphire glass body
    const cardPts = [
      [cx + cut, cy], [cx + cw, cy],
      [cx + cw, cy + ch - cut], [cx + cw - cut, cy + ch],
      [cx, cy + ch], [cx, cy + cut],
    ];
    const cardGrad = c.createLinearGradient(cx, cy, cx + cw, cy + ch);
    cardGrad.addColorStop(0, 'rgba(11, 22, 54, 0.93)');
    cardGrad.addColorStop(0.55, 'rgba(16, 30, 68, 0.90)');
    cardGrad.addColorStop(1, 'rgba(9, 17, 42, 0.94)');
    poly(c, cardPts, cardGrad);

    // Top accent bar in Pokémon's elemental hue + gold trim
    poly(c, [[cx + cut, cy], [cx + cw, cy], [cx + cw, cy + 7], [cx + cut - 6, cy + 7]], p.accent);
    // Crisp champagne-gold bevel frame
    poly(c, cardPts, null, '#ffe082cc', 2.4);
    // Subtle inner filigree line
    poly(c, [
      [cx + cut + 6, cy + 12], [cx + cw - 10, cy + 12],
      [cx + cw - 10, cy + ch - cut - 6], [cx + cw - cut - 6, cy + ch - 10],
      [cx + 10, cy + ch - 10], [cx + 10, cy + cut + 6],
    ], null, 'rgba(255, 226, 138, 0.25)', 1);

    // Header: HALL OF FAME · NO. 01 / 06
    drawText(c, `HALL OF FAME  ·  NO. 0${slotIdx + 1} / 0${m.n}`, cx + 34, cy + 48, 13, '#ffe38a', {
      weight: 800, family: MONO,
    });

    // Party Poké Ball Registration Pips (top-right of card)
    for (let i = 0; i < m.n; i++) {
      const pipX = cx + cw - 34 - (m.n - 1 - i) * 28;
      const status = i < slotIdx ? 'done' : i === slotIdx ? 'active' : 'pending';
      drawPokeballPip(c, pipX, cy + 43, 9.5, status, t);
    }

    line(c, [[cx + 30, cy + 68], [cx + cw - 30, cy + 68]], 'rgba(255, 224, 130, 0.32)', 1.2);

    // Pokémon Name + Level + Gender
    drawText(c, p.cn, cx + 34, cy + 132, 44, '#ffffff', {
      weight: 900, strokeCol: '#070e24', strokeWidth: 5, shadow: p.accent + '66', shadowBlur: 14,
    });
    drawText(c, p.en, cx + 36, cy + 166, 15, p.accent, {
      weight: 800, family: MONO,
    });

    // Level & Gender badge on right
    const lvlX = cx + cw - 34;
    drawText(c, `Lv.${p.level}`, lvlX, cy + 130, 26, '#ffe89c', {
      align: 'right', weight: 900, family: MONO,
    });
    if (p.gender !== '—') {
      const gCol = p.gender === '♂' ? '#5ed4ff' : '#ff7ab8';
      drawText(c, p.gender, lvlX, cy + 164, 20, gCol, {
        align: 'right', weight: 900,
      });
    }

    // Elemental Type Pills
    let pillX = cx + 34;
    const pillY = cy + 190;
    for (const tp of p.types) {
      const pw = 88, ph = 28;
      poly(c, [[pillX + 8, pillY], [pillX + pw, pillY], [pillX + pw - 8, pillY + ph], [pillX, pillY + ph]], tp.col);
      poly(c, [[pillX + 8, pillY], [pillX + pw, pillY], [pillX + pw - 8, pillY + ph], [pillX, pillY + ph]], null, '#ffffff88', 1.2);
      drawText(c, tp.name, pillX + pw / 2, pillY + 20, 14, '#ffffff', {
        align: 'center', weight: 800, shadow: '#00000088', shadowBlur: 4,
      });
      pillX += pw + 12;
    }

    // Gold star divider
    const divY = cy + 244;
    line(c, [[cx + 30, divY], [cx + cw - 30, divY]], 'rgba(255, 224, 130, 0.35)', 1.2);
    sparkle(c, cx + cw / 2, divY, 9, '#ffe89e', 0.9);

    // Registration Dossier Details
    const rows = [
      ['训练师 / OT', 'Dev'],
      ['登录日期', '2026.12.01'],
      ['名人堂认证', 'LEAGUE CHAMPION PARTY'],
    ];
    rows.forEach(([k, v], rIdx) => {
      const ry = cy + 282 + rIdx * 34;
      drawText(c, k, cx + 36, ry, 13, '#9cb0d8', { weight: 700, family: MONO });
      drawText(c, v, cx + cw - 36, ry, 15, '#f6f8ff', { align: 'right', weight: 800, family: MONO });
    });

    // Bottom Champion Ribbon Seal Strip
    const sealY = cy + ch - 46;
    poly(c, [[cx + 22, sealY - 22], [cx + cw - 22, sealY - 22], [cx + cw - 30, sealY + 22], [cx + 14, sealY + 22]], 'rgba(255, 212, 92, 0.12)');
    line(c, [[cx + 22, sealY - 22], [cx + cw - 22, sealY - 22]], 'rgba(255, 218, 110, 0.45)', 1.2);
    drawChampionRibbon(c, cx + 56, sealY - 2, 16, 1);
    drawText(c, '名人堂冠军奖章', cx + 88, sealY - 2, 15, '#ffe89c', { weight: 900 });
    drawText(c, 'CHAMPION RIBBON AWARDED', cx + 88, sealY + 15, 11, '#b8c7e8', { weight: 700, family: MONO });

    c.restore();
  }

  // Incoming & outgoing golden sheen wipes
  if (wipeIn < 1) drawGoldWipe(c, 0.5 + wipeIn * 0.5);
  if (wipeOut > 0) drawGoldWipe(c, wipeOut * 0.5);
}

/* --------------------------------------------------------------------------
 * ACT 3: GRAND CHAMPION & FULL PARTY GROUP PORTRAIT (1~6 Dynamic Formation)
 * -------------------------------------------------------------------------- */
function getFinaleFormation(n) {
  // Returns { player: {x, y, size, yaw}, slots: [{x, y, scale, yaw, layer}] }
  // layer: 0 = behind player, 1 = mid flanking, 2 = foreground outer companions
  if (n === 1) {
    return {
      player: { x: 690, y: 520, size: 9.8, yaw: -16 },
      slots: [{ x: 465, y: 516, scale: 0.96, yaw: 18, layer: 1 }],
    };
  }
  if (n === 2) {
    return {
      player: { x: 600, y: 522, size: 9.6, yaw: -10 },
      slots: [
        { x: 375, y: 514, scale: 0.92, yaw: 20, layer: 1 },
        { x: 825, y: 514, scale: 0.92, yaw: -20, layer: 1 },
      ],
    };
  }
  if (n === 3) {
    return {
      player: { x: 600, y: 526, size: 9.4, yaw: -8 },
      slots: [
        { x: 355, y: 512, scale: 0.86, yaw: 22, layer: 1 },
        { x: 845, y: 512, scale: 0.86, yaw: -22, layer: 1 },
        { x: 600, y: 452, scale: 0.72, yaw: 4, layer: 0 },
      ],
    };
  }
  if (n === 4) {
    return {
      player: { x: 600, y: 526, size: 9.3, yaw: -8 },
      slots: [
        { x: 430, y: 472, scale: 0.76, yaw: 14, layer: 0 },
        { x: 770, y: 472, scale: 0.76, yaw: -14, layer: 0 },
        { x: 245, y: 524, scale: 0.86, yaw: 26, layer: 2 },
        { x: 955, y: 524, scale: 0.86, yaw: -26, layer: 2 },
      ],
    };
  }
  if (n === 5) {
    return {
      player: { x: 600, y: 528, size: 9.2, yaw: -8 },
      slots: [
        { x: 420, y: 468, scale: 0.72, yaw: 14, layer: 0 },
        { x: 780, y: 468, scale: 0.72, yaw: -14, layer: 0 },
        { x: 255, y: 520, scale: 0.82, yaw: 24, layer: 2 },
        { x: 945, y: 520, scale: 0.82, yaw: -24, layer: 2 },
        { x: 600, y: 444, scale: 0.68, yaw: 0, layer: 0 },
      ],
    };
  }
  // Full 6-Pokémon Championship Amphitheater (tiered V-formation with clear sightlines)
  return {
    player: { x: 600, y: 534, size: 9.2, yaw: -8 },
    slots: [
      { x: 448, y: 458, scale: 0.70, yaw: 14, layer: 0 },
      { x: 752, y: 458, scale: 0.70, yaw: -14, layer: 0 },
      { x: 342, y: 530, scale: 0.78, yaw: 18, layer: 2 },
      { x: 858, y: 530, scale: 0.78, yaw: -18, layer: 2 },
      { x: 174, y: 492, scale: 0.68, yaw: 26, layer: 1 },
      { x: 1026, y: 492, scale: 0.68, yaw: -26, layer: 1 },
    ],
  };
}

function drawActFinale(c, t, m, ft, state, thumb) {
  const models = window.CinematicModels;
  const enter = out(ft / 0.55);
  const exit = sm(m.finaleDur - TAIL_DUR, m.finaleDur, ft);
  const vis = 1 - exit;

  // Imperial Gold & Royal Sapphire Cathedral Finale Backdrop
  drawSanctuaryBackdrop(c, t, '#ffda6b', '#1b387c', 1.25);

  // Extra grand rotating cathedral sunbeams & Champion Laurel Crest behind team
  sunRays(c, 600, 290, 30, 940, 20, t * 0.065, '#ffe79e', '#74dcff', 0.20 * enter);
  c.save();
  c.translate(600, 296);
  glow(c, 0, 0, 340, '#ffe285', 0.30 * enter, 0.68);
  pokeballEmblem(c, 0, 0, 215, t * 0.12, '#ffe89e', 0.17 * enter);
  drawLaurelWreath(c, 0, 6, 268, '#ffd972', 0.52 * enter);
  c.restore();

  // Grand Curved Championship Amphitheater Platform
  c.save();
  c.translate(600, 524);
  c.scale(1, 0.22);
  glow(c, 0, 0, 560, '#ffe082', 0.32 * enter);
  ellipse(c, 0, 0, 520, 520, 0, 'rgba(20, 42, 96, 0.75)', 1, true);
  ellipse(c, 0, 0, 520, 520, 0, '#ffe28acc', 7, false);
  ellipse(c, 0, 0, 455, 455, 0, '#72dcff66', 3, false);
  pokeballEmblem(c, 0, 0, 340, -t * 0.08, '#ffe69c', 0.22 * enter);
  c.restore();

  // Dynamic 1~6 Party + Champion Formation in true back-to-front painter's order
  const form = getFinaleFormation(m.n);
  const drawPartySlot = (idx) => {
    if (!models?.available) return;
    const p = m.party[idx];
    const slot = form.slots[idx];
    const delay = 0.06 + idx * 0.07;
    const sp = outBack(clamp((ft - delay) / 0.48));
    if (sp <= 0.01) return;
    // Soft shadow disc on stage under each Pokémon
    ellipse(c, slot.x, slot.y + 4, 52 * slot.scale, 13 * slot.scale, 0, 'rgba(4, 8, 22, 0.55)', 1, true);
    models.figure(c, p.model, ft, {
      x: slot.x, y: slot.y,
      size: p.soloSize * slot.scale * sp,
      yaw: slot.yaw + Math.sin(ft * 1.1 + idx) * 2.5,
      pitch: 6,
      cry: ft - (0.52 + idx * 0.08),
    });
  };

  // Layer 0: Back-row Pokémon
  for (let i = 0; i < m.n; i++) if (form.slots[i].layer === 0) drawPartySlot(i);
  // Layer 1: Mid-flank Pokémon
  for (let i = 0; i < m.n; i++) if (form.slots[i].layer === 1) drawPartySlot(i);

  // Center Foreground: Champion Player Model (triumphant raised left arm + Poké Ball!)
  if (models?.available) {
    const pSpring = outBack(clamp((ft - 0.04) / 0.50));
    const wave = Math.sin(ft * 2.6) * 4;
    glow(c, form.player.x, form.player.y - 165, 195, '#ffe48c', 0.34 * enter);
    ellipse(c, form.player.x, form.player.y + 4, 56, 14, 0, 'rgba(4, 8, 22, 0.62)', 1, true);
    models.figure(c, 'skin', ft, {
      x: form.player.x, y: form.player.y,
      size: form.player.size * Math.max(0.01, pSpring),
      yaw: form.player.yaw + Math.sin(ft * 0.9) * 2.5,
      pitch: 5,
      ball: true,
      pose: {
        right_arm: [-142 + wave, -16, 18],
        left_arm: [-18, 0, -14],
      },
    });
  }

  // Layer 2: Foreground outer companion Pokémon
  for (let i = 0; i < m.n; i++) if (form.slots[i].layer === 2) drawPartySlot(i);

  // Celebratory Confetti Shower!
  drawConfetti(c, t, thumb ? 28 : 64, enter * vis);

  // Top Delicate Ceremonial Crest (compact at y = 46 so it never clips tall Pokémon!)
  if (!thumb) {
    const topIn = out(clamp((ft - 0.16) / 0.45)) * vis;
    c.save();
    c.globalAlpha *= topIn;
    const topW = 470;
    const topGrad = c.createLinearGradient(600 - topW / 2, 0, 600 + topW / 2, 0);
    topGrad.addColorStop(0, 'rgba(12, 24, 58, 0)');
    topGrad.addColorStop(0.2, 'rgba(12, 24, 58, 0.86)');
    topGrad.addColorStop(0.5, 'rgba(22, 42, 92, 0.92)');
    topGrad.addColorStop(0.8, 'rgba(12, 24, 58, 0.86)');
    topGrad.addColorStop(1, 'rgba(12, 24, 58, 0)');
    c.fillStyle = topGrad;
    c.fillRect(600 - topW / 2, 22, topW, 44);
    line(c, [[600 - topW * 0.42, 22], [600 + topW * 0.42, 22]], '#ffe38a88', 1.6);
    line(c, [[600 - topW * 0.42, 66], [600 + topW * 0.42, 66]], '#ffe38a88', 1.6);
    sparkle(c, 600 - 190, 44, 10, '#ffe694', 0.95);
    sparkle(c, 600 + 190, 44, 10, '#ffe694', 0.95);
    drawText(c, 'CONGRATULATIONS!  ·  恭喜登入名人堂', 600, 50, 17, '#fff2bc', {
      align: 'center', weight: 900, family: FONT, shadow: '#050918', shadowBlur: 8,
    });
    c.restore();

    // Bottom Grand Champion Commemorative Plaque (y = 564..646)
    const banIn = out(clamp((ft - 0.22) / 0.46)) * vis;
    const by = 566 + (1 - banIn) * 34;
    const bx = 138;
    const bw = 924;
    const bh = 78;
    const skew = 18;
    c.save();
    c.globalAlpha *= banIn;
    const bPts = [[bx + skew, by], [bx + bw, by], [bx + bw - skew, by + bh], [bx, by + bh]];
    const bGrad = c.createLinearGradient(bx, by, bx + bw, by + bh);
    bGrad.addColorStop(0, 'rgba(9, 18, 46, 0.95)');
    bGrad.addColorStop(0.5, 'rgba(18, 36, 82, 0.94)');
    bGrad.addColorStop(1, 'rgba(9, 18, 46, 0.95)');
    poly(c, bPts, bGrad);
    poly(c, [[bx + skew, by], [bx + skew + 12, by], [bx + 12, by + bh], [bx, by + bh]], '#ffd866');
    poly(c, [[bx + bw - 12, by], [bx + bw, by], [bx + bw - skew, by + bh], [bx + bw - skew - 12, by + bh]], '#ffd866');
    poly(c, bPts, null, '#ffe184cc', 2.2);

    // Left: Champion Ribbon Rosette
    drawChampionRibbon(c, bx + 62, by + bh / 2 - 2, 20, 1);

    // Center: Champion Name + Date + Party summary
    drawText(c, 'WELCOME TO THE HALL OF FAME  ·  2026.12.01', 600, by + 26, 12, '#ffe594', {
      align: 'center', weight: 800, family: MONO,
    });
    drawText(c, '冠军   Dev', 600, by + 62, 33, '#ffffff', {
      align: 'center', weight: 900, strokeCol: '#070e22', strokeWidth: 5, shadow: 'rgba(255,214,96,0.45)', shadowBlur: 10,
    });

    // Right: All N glowing gold Poké Ball icons
    const rightAnchor = bx + bw - 44;
    for (let i = 0; i < m.n; i++) {
      drawPokeballPip(c, rightAnchor - (m.n - 1 - i) * 26, by + bh / 2, 9, 'done', t);
    }
    c.restore();
  }

  // Fanfare pure white-gold burst flash on finale entry (0..0.42s)
  const burst = clamp(1 - ft / 0.42);
  if (burst > 0.01 && !state.soft) {
    c.fillStyle = `rgba(255, 250, 228, ${burst * 0.72})`;
    c.fillRect(0, 0, W, H);
  }

  // Dignified Ceremonial Warm Gold-Ivory Closing Fade (replaces battle slash for Hall of Fame)
  if (exit > 0.005 && !thumb) {
    const xx = mix(-260, W + 520, inOut(exit));
    poly(c, [[xx - 150, 0], [xx, 0], [xx - 290, H], [xx - 440, H]], 'rgba(255, 224, 128, 0.55)');
    poly(c, [[xx - 55, 0], [xx - 16, 0], [xx - 306, H], [xx - 345, H]], 'rgba(255, 252, 236, 0.85)');
    c.fillStyle = `rgba(6, 10, 24, ${sm(0.28, 1, exit) * 0.92})`;
    c.fillRect(0, 0, W, H);
  }
}

/* --------------------------------------------------------------------------
 * MASTER HALL OF FAME ROUTER
 * -------------------------------------------------------------------------- */
function drawHallOfFameScene(c, s, t, state, thumb) {
  const m = getMetrics(state.hofCount || 6);
  if (t < m.openDur) {
    drawActOpening(c, t, m, state, thumb);
  } else if (t < m.finaleStart) {
    const rel = t - m.openDur;
    const slotIdx = Math.min(m.n - 1, Math.floor(rel / m.slotDur));
    const lt = rel - slotIdx * m.slotDur;
    drawActSolo(c, t, m, slotIdx, lt, state, thumb);
  } else {
    drawActFinale(c, t, m, t - m.finaleStart, state, thumb);
  }
}

/* --------------------------------------------------------------------------
 * LIGHTWEIGHT WEB AUDIO CEREMONIAL SYNTH FOR HTML PREVIEW (OFFLINE, ZERO DEPS)
 * -------------------------------------------------------------------------- */
const HallOfFameAudio = (() => {
  let ctx = null;
  let lastT = -1;

  function ensure() {
    if (!ctx) {
      const AC = window.AudioContext || window.webkitAudioContext;
      if (AC) ctx = new AC();
    }
    if (ctx && ctx.state === 'suspended') ctx.resume().catch(() => {});
    return ctx;
  }

  function tone(freq, delay, dur, vol = 0.08, type = 'triangle') {
    const ac = ensure();
    if (!ac) return;
    const now = ac.currentTime + delay;
    const osc = ac.createOscillator();
    const gain = ac.createGain();
    osc.type = type;
    osc.frequency.setValueAtTime(freq, now);
    gain.gain.setValueAtTime(0.0001, now);
    gain.gain.exponentialRampToValueAtTime(vol, now + 0.025);
    gain.gain.exponentialRampToValueAtTime(0.0001, now + dur);
    osc.connect(gain);
    gain.connect(ac.destination);
    osc.start(now);
    osc.stop(now + dur + 0.02);
  }

  function chord(freqs, dur, vol = 0.06, stagger = 0.04) {
    freqs.forEach((f, i) => tone(f, i * stagger, dur, vol, i === 0 ? 'sine' : 'triangle'));
  }

  return {
    reset() { lastT = -1; },
    tick(t, partyCount, enabled) {
      if (!enabled) { lastT = t; return; }
      if (lastT < 0 || t < lastT) { lastT = t - 0.001; }
      const m = getMetrics(partyCount);
      const hit = (mark) => lastT < mark && t >= mark;

      // Opening warm sanctuary chord
      if (hit(0.04)) chord([261.63, 329.63, 392.00, 523.25], 1.5, 0.055, 0.055);
      // Poké Ball pedestal registration chimes (ascending pentatonic scale)
      const ballNotes = [523.25, 587.33, 659.25, 783.99, 880.00, 1046.50];
      for (let i = 0; i < m.n; i++) {
        if (hit(0.58 + i * 0.22)) tone(ballNotes[i % ballNotes.length], 0, 0.42, 0.075, 'sine');
      }
      // Individual Pokémon spotlight shimmer + heroic chord
      const soloRoots = [293.66, 329.63, 349.23, 392.00, 440.00, 493.88];
      for (let i = 0; i < m.n; i++) {
        const start = m.openDur + i * m.slotDur;
        if (hit(start + 0.04)) {
          const r = soloRoots[i % soloRoots.length];
          chord([r, r * 1.25, r * 1.5, r * 2], 1.15, 0.05, 0.035);
        }
      }
      // Grand Champion Finale Fanfare!
      if (hit(m.finaleStart + 0.02)) {
        chord([261.63, 329.63, 392.00, 523.25, 659.25, 783.99], 2.4, 0.052, 0.05);
      }
      lastT = t;
    },
  };
})();

const SCENE_DEF = {
  key: 'hall_of_fame',
  num: '08',
  en: 'HALL OF FAME',
  cn: '登入名人堂',
  ...getMetrics(6),
  color: '#ffd966',
  secondary: '#52d4ff',
  base: '#0d1a42',
  ref: '《绿宝石》《白金》《珍钻复刻》《剑／盾》冠军登入名人堂仪式',
  note: '三幕式正作名人堂礼赞：入殿球台逐颗登录 → 队伍 1~6 只宝可梦依次聚光、大画幅水印剪影与官方登录卡（播放原版骨骼吼叫）→ 冠军与全队动态阶梯合影及彩纸庆典。',
};

window.HallOfFameScene = {
  SCENE_DEF,
  PARTY_PRESETS,
  getMetrics,
  drawHallOfFameScene,
  audio: HallOfFameAudio,
};
})();
