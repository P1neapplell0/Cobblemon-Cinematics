/* Mainline Pokémon-inspired background, overlay, and transition renderers for all 7 cinematics. */
(() => {
'use strict';

const FX = window.CinematicFX;
const {
  W, H, TAU, FONT, DISPLAY, MONO,
  clamp, mix, sm, out, outBack, inOut, rnd,
  poly, line, ellipse, glow, drawText,
  pokeballEmblem, sparkle, sunRays, focusSpeedlines,
  crystalShard, megaEmblem, drawBanner, drawForegroundModel,
} = FX;

const SCENES = [
  {
    key: 'trainer', num: '01', en: 'TRAINER VS', cn: '训练师对决',
    dur: 2.5, still: 1.28, hit: 0.83, tail: 2.04,
    color: '#28c6ff', secondary: '#ff425b', base: '#0c2459',
    ref: '《剑／盾》《朱／紫》道馆战双色斜切 VS',
    note: '红蓝双色高对比竞技场斜切画幅、旋转精灵球底纹与高速速度线，保留左侧路卡利欧与右侧玩家持球挥手动画。',
    beats: [[0, '双侧斜切'], [0.83, 'VS 撞击'], [1.28, '持球挥手']],
  },
  {
    key: 'wild', num: '02', en: 'WILD ENCOUNTER', cn: '传说遭遇',
    dur: 2.5, still: 1.45, hit: 0.85, tail: 2.06,
    color: '#63ffd8', secondary: '#a77dff', base: '#120b2e',
    ref: '《阿尔宙斯》《心金魂银》传说宝可梦遇敌演出',
    note: '电影宽银幕黑边收束、星云念力涡旋与360°正作遇敌集中线；剪影揭晓瞬间触发水平眼神高光斩与对战对话框。',
    beats: [[0, '遇敌闪幕'], [0.85, '剪影揭晓'], [2.06, '转场入战']],
  },
  {
    key: 'badge', num: '03', en: 'BADGE GET!', cn: '徽章获得',
    dur: 5.2, still: 1.75, hit: 0.69, tail: 4.53,
    color: '#ffd966', secondary: '#5aa6ff', base: '#122454',
    ref: '《珍钻复刻》《剑／盾》道馆徽章荣耀礼赞',
    note: '皇家靛蓝至暖金天幕、16道旋转圣光柱、罗盘星芒纹章与飘落庆典彩纸，保留徽章弹入旋转与45°白金扫光。',
    beats: [[0, '圣光启幕'], [0.69, '扫光定格'], [4.53, '荣耀收尾']],
  },
  {
    key: 'mega', num: '04', en: 'MEGA EVOLUTION', cn: '超级进化',
    dur: 5.6, still: 2.75, hit: 2.02, tail: 5.04,
    color: '#ff70e0', secondary: '#52f0ff', base: '#160a2e',
    ref: '《X／Y》《ORAS》《传说 Z-A》七彩 DNA 进化之茧',
    note: '钥石七彩共鸣→虹光能量茧聚能→破茧棱镜碎裂与巨型彩虹 DNA 进化徽章，保留玩家伸手与超级路卡利欧骨骼吼叫。',
    beats: [[0.62, '钥石共鸣'], [2.02, '破茧绽放'], [2.19, '原版吼叫']],
  },
  {
    key: 'dynamax', num: '05', en: 'DYNAMAX / G-MAX', cn: '极巨化',
    dur: 5.6, still: 2.86, hit: 2.02, tail: 5.04,
    color: '#ff2e7e', secondary: '#ff8ec2', base: '#2c061c',
    ref: '《剑／盾》伽勒尔极巨风暴、冲天光柱与三朵极巨浮云',
    note: '赤红极巨巢穴光柱、体育场探照灯、透视能量点与三朵立体环绕洋红浮云；切换超极巨化叠加红黑 X 雷暴光环。',
    beats: [[0.62, '腕带充能'], [2.02, '红云降临'], [2.02, '原版吼叫']],
  },
  {
    key: 'zmove', num: '06', en: 'Z-POWER', cn: 'Z 招式',
    dur: 5.6, still: 2.88, hit: 2.02, tail: 5.04,
    color: '#ffe24d', secondary: '#ff8a1f', base: '#1a2452',
    ref: '《太阳／月亮》阿罗拉炽阳天际、Z 纯晶与燃系爆发',
    note: '阿罗拉晴空炽阳渐变、凌厉黄金 Z 字光轨劈写、立体 Z 徽标与电弧气场爆发，保留玩家动作与皮卡丘原版吼叫。',
    beats: [[0.62, 'Z 晶共鸣'], [2.02, '全力爆发'], [2.52, '原版吼叫']],
  },
  {
    key: 'tera', num: '07', en: 'TERASTALLIZATION', cn: '太晶化',
    dur: 5.6, still: 2.82, hit: 2.02, tail: 5.04,
    color: '#7efcff', secondary: '#c59bff', base: '#0a2244',
    ref: '《朱／紫》帕底亚水晶穹顶、钻石晶壳碎裂与棱镜色散',
    note: '多面体水晶折射空间、太晶珠充能→钻石光茧封存→24片棱镜晶壳崩裂与六角星芒光柱，保留伊布及原版太晶冠。',
    beats: [[0.62, '太晶充能'], [2.02, '晶壳碎裂'], [2.06, '原版吼叫']],
  },
];

/* --------------------------------------------------------------------------
 * 01. TRAINER VS — Sword/Shield & Scarlet/Violet Diagonal Arena Clash
 * -------------------------------------------------------------------------- */
function drawTrainerScene(c, s, t, state, thumb) {
  const enterL = out(t / 0.44);
  const enterR = out((t - 0.12) / 0.44);
  const exit = sm(s.tail, s.dur, t);
  const shiftL = (1 - enterL) * 760 + exit * 780;
  const shiftR = (1 - enterR) * 760 + exit * 780;
  const impact = Math.max(0, 1 - Math.abs(t - s.hit) / 0.16);

  // Dark stadium base behind panels during entrance/exit
  c.fillStyle = '#070b18';
  c.fillRect(0, 0, W, H);

  const seamTopX = 716;
  const seamBotX = 472;

  // --- LEFT SIDE (ALLY: Cobalt -> Electric Azure) ---
  c.save();
  c.translate(-shiftL, 0);
  c.beginPath();
  c.moveTo(-40, 0);
  c.lineTo(seamTopX, 0);
  c.lineTo(seamBotX, H);
  c.lineTo(-40, H);
  c.closePath();
  c.clip();

  const gL = c.createLinearGradient(0, 0, 680, H);
  gL.addColorStop(0, '#072a7a');
  gL.addColorStop(0.5, '#0f5be0');
  gL.addColorStop(1, '#22b8ff');
  c.fillStyle = gL;
  c.fillRect(-40, 0, 820, H);

  // Bold diagonal stadium bands (SwSh style)
  for (let i = -3; i < 10; i++) {
    const bx = i * 110 + ((t * 90) % 110);
    poly(c, [[bx, 0], [bx + 36, 0], [bx - 210, H], [bx - 246, H]], 'rgba(255,255,255,0.06)');
  }
  // Rotating Poké Ball emblem watermark
  pokeballEmblem(c, 285, 340, 235, t * 0.25 - 0.3, '#ffffff', 0.14);
  // Subtle halftone diamond grid on upper-left
  c.fillStyle = 'rgba(180, 240, 255, 0.12)';
  for (let gx = 30; gx < 560; gx += 34) {
    for (let gy = 55; gy < 270; gy += 34) {
      const sz = 4.2 * (1 - gx / 650);
      if (sz > 1) poly(c, [[gx, gy - sz], [gx + sz, gy], [gx, gy + sz], [gx - sz, gy]], 'rgba(220,248,255,0.16)');
    }
  }
  // High-speed diagonal anime speedlines
  for (let i = 0; i < 22; i++) {
    const sy = 40 + rnd(i * 13 + 7) * 590;
    const len = 180 + rnd(i * 19 + 3) * 320;
    const prog = (rnd(i * 5) + t * (1.2 + rnd(i) * 0.9)) % 1;
    const sx = mix(-200, 760, prog);
    line(c, [[sx - len, sy + len * 0.24], [sx, sy]], i % 4 === 0 ? '#ffffffaa' : '#7ae9ff66', i % 5 === 0 ? 4 : 1.6);
  }
  glow(c, 330, 380, 310, '#6ce6ff', 0.35);

  // Preserved left model (Lucario)
  drawForegroundModel(c, 'vsleft', t, { x: 325 }, state);
  c.restore();

  // --- RIGHT SIDE (OPPONENT: Deep Crimson -> Fiery Coral) ---
  c.save();
  c.translate(shiftR, 0);
  c.beginPath();
  c.moveTo(seamTopX + 8, 0);
  c.lineTo(W + 40, 0);
  c.lineTo(W + 40, H);
  c.lineTo(seamBotX + 8, H);
  c.closePath();
  c.clip();

  const gR = c.createLinearGradient(520, 0, W, H);
  gR.addColorStop(0, '#ff5238');
  gR.addColorStop(0.52, '#d1123f');
  gR.addColorStop(1, '#5c0725');
  c.fillStyle = gR;
  c.fillRect(440, 0, 820, H);

  for (let i = -2; i < 11; i++) {
    const bx = 460 + i * 110 - ((t * 90) % 110);
    poly(c, [[bx, 0], [bx + 36, 0], [bx - 210, H], [bx - 246, H]], 'rgba(255,255,255,0.06)');
  }
  pokeballEmblem(c, 920, 340, 235, -t * 0.25 + 0.3, '#ffffff', 0.14);
  for (let gx = 680; gx < 1170; gx += 34) {
    for (let gy = 400; gy < 630; gy += 34) {
      const sz = 4.2 * ((gx - 620) / 560);
      if (sz > 1) poly(c, [[gx, gy - sz], [gx + sz, gy], [gx, gy + sz], [gx - sz, gy]], 'rgba(255,220,210,0.16)');
    }
  }
  for (let i = 0; i < 22; i++) {
    const sy = 40 + rnd(i * 17 + 41) * 590;
    const len = 180 + rnd(i * 23 + 9) * 320;
    const prog = (rnd(i * 11) + t * (1.2 + rnd(i + 20) * 0.9)) % 1;
    const sx = mix(W + 200, 440, prog);
    line(c, [[sx + len, sy - len * 0.24], [sx, sy]], i % 4 === 0 ? '#ffffffaa' : '#ffba7a66', i % 5 === 0 ? 4 : 1.6);
  }
  glow(c, 885, 380, 310, '#ff8d6b', 0.35);

  // Preserved right model (Trainer holding & swinging Poké Ball)
  drawForegroundModel(c, 'trainer', t, { x: 878 }, state);
  c.restore();

  // --- CENTER DIAGONAL CLASH SEAM ---
  const seamVis = sm(0.2, 0.5, t) * (1 - exit);
  if (seamVis > 0.01) {
    c.save();
    c.globalAlpha *= seamVis;
    // Dark ink border + glowing white plasma seam
    poly(c, [[seamTopX - 8, 0], [seamTopX + 18, 0], [seamBotX + 18, H], [seamBotX - 8, H]], '#090d1a');
    line(c, [[seamTopX + 5, 0], [seamBotX + 5, H]], '#ffffff', 4 + impact * 8);
    // Crackling sparks along the clash seam
    for (let i = 0; i < 16; i++) {
      const f = (rnd(i * 9) + t * 0.9) % 1;
      const sx = mix(seamTopX + 5, seamBotX + 5, f) + (rnd(i * 31 + Math.floor(t * 24)) - 0.5) * 44;
      const sy = f * H;
      sparkle(c, sx, sy, 6 + rnd(i) * 10 + impact * 8, i % 2 ? '#80f4ff' : '#ffd27a', 0.9);
    }
    c.restore();
  }

  // --- CINEMATIC TOP/BOTTOM STADIUM TRIM BARS ---
  const barH = 38 * (1 - exit);
  c.fillStyle = '#080c17';
  c.fillRect(0, 0, W, barH);
  c.fillRect(0, H - barH, W, barH);
  line(c, [[0, barH], [seamTopX, barH]], '#38d2ff', 2.5);
  line(c, [[seamTopX, barH], [W, barH]], '#ff4d6d', 2.5);
  line(c, [[0, H - barH], [seamBotX, H - barH]], '#38d2ff', 2.5);
  line(c, [[seamBotX, H - barH], [W, H - barH]], '#ff4d6d', 2.5);

  // --- CENTER VS EMBLEM ---
  const vsProg = sm(0.45, 0.84, t);
  if (vsProg > 0.01 && exit < 0.95) {
    const scale = outBack(vsProg) * (1 + impact * 0.14) * (1 - exit * 0.4);
    const shakeX = !state.soft && impact > 0 ? Math.sin(t * 170) * impact * 7 : 0;
    c.save();
    c.translate(596 + shakeX, 336);
    c.globalAlpha *= sm(0.45, 0.62, t) * (1 - exit);

    // Impact horizontal flare & shockwave ring
    if (impact > 0.01) {
      glow(c, 0, 0, 290 * (1.2 - impact * 0.4), '#ffffff', impact * 0.65, 0.14);
      ellipse(c, 0, 0, (1 - impact) * 240 + 70, (1 - impact) * 240 + 70, 0, '#ffffff', 5 * impact);
    }
    c.scale(scale, scale);

    // Centered double-layered metallic badge shield aligned with diagonal seam
    poly(c, [[-72, -74], [124, -74], [72, 74], [-124, 74]], '#ffffff');
    poly(c, [[-66, -66], [114, -66], [66, 66], [-114, 66]], '#0b1020');
    // Blue/Red split accent bevels centered cleanly along x = mix(24, -24, t)
    poly(c, [[-66, -66], [24, -66], [-24, 66], [-114, 66]], '#168dff38');
    poly(c, [[24, -66], [114, -66], [66, 66], [-24, 66]], '#ff2c5538');

    const vsGrad = c.createLinearGradient(0, -44, 0, 44);
    vsGrad.addColorStop(0, '#ffffff');
    vsGrad.addColorStop(0.55, '#fff6cc');
    vsGrad.addColorStop(1, '#ffd04d');
    drawText(c, 'VS', 0, 34, 96, vsGrad, {
      align: 'center', italic: false, weight: 900, family: DISPLAY,
      strokeCol: '#090d1a', strokeWidth: 10, shadow: '#000000aa', shadowBlur: 16,
    });
    c.restore();
  }

  // --- NAMEPLATES ---
  if (!thumb) {
    const nameAlpha = sm(0.35, 0.65, t) * (1 - exit);
    const slide = (1 - out((t - 0.3) / 0.4)) * 60;
    drawBanner(c, 265 - slide, 588, 370, 66, '路卡利欧', 'CHALLENGER', {
      alpha: nameAlpha, accent: '#36d6ff', accent2: '#0f6bff',
      bgA: 'rgba(7, 20, 52, 0.92)', bgB: 'rgba(12, 38, 92, 0.88)',
      titleSize: 27, subSize: 11,
      icon: (ctx, ix, iy) => pokeballEmblem(ctx, ix, iy, 13, 0, '#5ce6ff', 0.9),
    });
    drawBanner(c, 935 + slide, 588, 370, 66, '训练师 Dev', 'GYM LEADER', {
      alpha: nameAlpha, accent: '#ff4865', accent2: '#ff9642',
      bgA: 'rgba(48, 8, 22, 0.92)', bgB: 'rgba(84, 16, 38, 0.88)',
      titleSize: 27, subSize: 11,
      icon: (ctx, ix, iy) => pokeballEmblem(ctx, ix, iy, 13, 0, '#ff8095', 0.9),
    });
  }
}

/* --------------------------------------------------------------------------
 * 02. WILD / LEGENDARY ENCOUNTER — Legends Arceus / HGSS / ORAS Focus Tension
 * -------------------------------------------------------------------------- */
function drawWildScene(c, s, t, state, thumb) {
  const exit = sm(s.tail, s.dur, t);
  const reveal = sm(0.76, 0.96, t);
  const flashPop = Math.max(0, 1 - Math.abs(t - s.hit) / 0.18);

  // Deep cosmic legendary nebula backdrop
  const bg = c.createRadialGradient(600, 320, 40, 600, 320, 760);
  bg.addColorStop(0, reveal > 0.1 ? '#1e4e6e' : '#1b1240');
  bg.addColorStop(0.42, '#1a1142');
  bg.addColorStop(0.78, '#0c0824');
  bg.addColorStop(1, '#04030d');
  c.fillStyle = bg;
  c.fillRect(0, 0, W, H);

  // Dimensional psychic rings pulsing behind Mewtwo
  c.save();
  for (let i = 0; i < 6; i++) {
    const phase = (i / 6 + t * 0.42) % 1;
    const rx = 90 + phase * 460;
    const ry = rx * 0.56;
    const alpha = (1 - phase) * (0.28 + reveal * 0.25) * (1 - exit);
    c.save();
    c.globalAlpha = alpha;
    ellipse(c, 600, 325, rx, ry, -0.08 + i * 0.05, i % 2 ? '#6bffda' : '#b788ff', 2.2);
    c.restore();
  }
  c.restore();

  // Rotating subtle mystic aurora rays
  sunRays(c, 600, 325, 60, 680, 12, t * 0.18, '#74ffd9', '#9b6eff', (0.12 + reveal * 0.14) * (1 - exit));

  // Classic Pokémon Encounter Manga Focus Speedlines around perimeter
  focusSpeedlines(c, 600, 325, t, 56, 290 - reveal * 45, '#d8fff4', (0.22 + reveal * 0.28) * (1 - exit), 42);
  focusSpeedlines(c, 600, 325, t * 1.3, 30, 340, '#a67dff', 0.22 * (1 - exit), 99);

  // Backlight halo behind legendary silhouette -> bright aura on reveal
  glow(c, 600, 330, 290, reveal > 0.3 ? '#69ffe0' : '#a86eff', 0.45 * (1 - exit));

  // Ground psychic shadow + subtle ripple beneath Mewtwo
  c.save();
  c.globalAlpha = 0.65 * (1 - exit);
  ellipse(c, 600, 492, 165, 28, 0, '#04030f', 1, true);
  ellipse(c, 600, 492, 185 + Math.sin(t * 5) * 8, 32, 0, '#6effdf88', 2);
  c.restore();

  // Preserved Mewtwo model & silhouette-to-full-color entrance
  drawForegroundModel(c, 'wild', t, { x: 600 }, state);

  // Legendary Eye-Glint Horizontal Slash at silhouette reveal (t = 0.85s)
  if (flashPop > 0.01) {
    c.save();
    c.globalAlpha = flashPop;
    const gy = 250;
    const slashG = c.createLinearGradient(0, gy - 36, 0, gy + 36);
    slashG.addColorStop(0, '#72ffe000');
    slashG.addColorStop(0.5, '#ffffff');
    slashG.addColorStop(1, '#72ffe000');
    c.fillStyle = slashG;
    c.fillRect(0, gy - 24 * flashPop, W, 48 * flashPop);
    sparkle(c, 600, gy, 95 * flashPop, '#ffffff', 0.95);
    c.restore();
  }

  // Floating psychic stardust motes
  for (let i = 0; i < 42; i++) {
    const a = rnd(i * 11 + 5) * TAU;
    const dist = (rnd(i * 7) * 460 + t * 90) % 540;
    const px = 600 + Math.cos(a) * dist;
    const py = 325 + Math.sin(a) * dist * 0.62;
    sparkle(c, px, py, 3 + rnd(i) * 5, i % 2 ? '#80ffe4' : '#d5b8ff', (1 - dist / 540) * 0.7 * (1 - exit));
  }

  // Opening Classic Encounter Double-Flash (0.00s - 0.28s)
  if (!state.soft && t < 0.28) {
    const f1 = Math.max(0, 1 - Math.abs(t - 0.06) / 0.06);
    const f2 = Math.max(0, 1 - Math.abs(t - 0.19) / 0.06);
    const fl = Math.max(f1, f2);
    if (fl > 0) {
      c.fillStyle = `rgba(235, 255, 250, ${fl * 0.55})`;
      c.fillRect(0, 0, W, H);
    }
  }

  // Cinematic Letterbox Bars snapping in
  const barIn = out(t / 0.35) * (1 - exit);
  const barH = 54 * barIn;
  c.fillStyle = '#05040d';
  c.fillRect(0, 0, W, barH);
  c.fillRect(0, H - barH, W, barH);
  line(c, [[0, barH], [W, barH]], '#6bffda55', 1.5);
  line(c, [[0, H - barH], [W, H - barH]], '#6bffda55', 1.5);

  // Mainline Encounter Dialog Banner
  if (!thumb) {
    const banA = sm(0.55, 0.92, t) * (1 - exit);
    drawBanner(c, 600, 578, 630, 72, '野生的 超梦 出现了！', 'LEGENDARY ENCOUNTER', {
      alpha: banA, accent: '#5effd5', accent2: '#b285ff',
      bgA: 'rgba(10, 12, 30, 0.94)', bgB: 'rgba(18, 22, 52, 0.92)',
      titleSize: 30, subSize: 12,
      icon: (ctx, ix, iy) => {
        poly(ctx, [[ix, iy - 16], [ix + 16, iy], [ix, iy + 16], [ix - 16, iy]], '#5effd5');
        drawText(ctx, '!', ix, iy + 8, 22, '#07131d', { align: 'center', weight: 900, family: DISPLAY });
      },
    });
  }
}

/* --------------------------------------------------------------------------
 * 03. BADGE GET! — BDSP / Sword & Shield Ceremonial Gym Hall Fanfare
 * -------------------------------------------------------------------------- */
function drawBadgeScene(c, s, t, state, thumb) {
  const enter = out(t / 0.55);
  const exit = sm(s.tail, s.dur, t);
  const vis = enter * (1 - exit);

  // Royal Navy -> Warm Champagne Gold ceremonial backdrop
  const bg = c.createRadialGradient(600, 311, 20, 600, 311, 740);
  bg.addColorStop(0, '#4f3b16');
  bg.addColorStop(0.36, '#1e2c5c');
  bg.addColorStop(0.75, '#0d183b');
  bg.addColorStop(1, '#070d24');
  c.fillStyle = bg;
  c.fillRect(0, 0, W, H);

  // Subtle royal velvet diagonal diamond lattice
  c.save();
  c.globalAlpha = 0.06 * vis;
  c.strokeStyle = '#ffdf85';
  c.lineWidth = 1;
  for (let i = -10; i < 24; i++) {
    const x = i * 75;
    line(c, [[x, 0], [x + 360, H]], '#ffdf85', 1);
    line(c, [[x + 360, 0], [x, H]], '#ffdf85', 1);
  }
  c.restore();

  // Iconic BDSP/SwSh Rotating 16-Ray Golden Sunburst
  sunRays(c, 600, 311, 30, 740, 16, t * 0.22, '#ffe582', '#ffad42', 0.34 * vis);
  sunRays(c, 600, 311, 50, 560, 8, -t * 0.14, '#ffffff', '#ffd366', 0.18 * vis);

  // Warm central sun radiance
  glow(c, 600, 311, 285 * enter, '#ffe58c', 0.55 * vis);

  // Ornate Ceremonial Crest Rings & Compass Star behind badge
  const ringScale = outBack(clamp((t - 0.08) / 0.72));
  c.save();
  c.translate(600, 311);
  c.scale(ringScale, ringScale);
  c.globalAlpha = vis;

  // Outer gilded ring with tick marks
  ellipse(c, 0, 0, 194, 194, 0, '#ffe38a99', 2.5);
  ellipse(c, 0, 0, 178, 178, 0, '#ffffff44', 1.2);
  ellipse(c, 0, 0, 142, 142, 0, '#ffd466aa', 2);

  // 24 rotating gold emblem ticks
  for (let i = 0; i < 24; i++) {
    const a = (i / 24) * TAU + t * 0.18;
    const r0 = i % 3 === 0 ? 154 : 164;
    const r1 = 176;
    line(c, [[Math.cos(a) * r0, Math.sin(a) * r0], [Math.cos(a) * r1, Math.sin(a) * r1]],
      i % 3 === 0 ? '#fff4bd' : '#ffcf5c88', i % 3 === 0 ? 3 : 1.5);
  }
  // 8-point compass star silhouette behind badge
  c.save();
  c.rotate(-t * 0.12);
  for (let i = 0; i < 8; i++) {
    const a = (i / 8) * TAU;
    const len = i % 2 === 0 ? 225 : 165;
    c.save();
    c.rotate(a);
    poly(c, [[0, -len], [10, -110], [0, -90], [-10, -110]], i % 2 === 0 ? '#ffe58855' : '#ffffff30');
    c.restore();
  }
  c.restore();
  c.restore();

  // Floating golden confetti petals & celebration sparkles
  for (let i = 0; i < 48; i++) {
    const seed = rnd(i * 19 + 3);
    const x = ((rnd(i * 7 + 11) * W) + Math.sin(t * 1.4 + i) * 35 + W) % W;
    const y = ((rnd(i * 13 + 2) * H) - t * (38 + seed * 42) + H * 10) % H;
    const alpha = (0.35 + Math.sin(t * 4 + i * 2) * 0.25) * vis;
    if (i % 3 === 0) {
      sparkle(c, x, y, 5 + seed * 8, i % 6 === 0 ? '#ffffff' : '#ffe37a', alpha);
    } else {
      c.save();
      c.translate(x, y);
      c.rotate(t * (1.2 + seed * 2) + i);
      c.scale(1, Math.cos(t * 3 + i));
      c.globalAlpha = alpha * 0.85;
      c.fillStyle = i % 4 === 0 ? '#fff7d6' : i % 4 === 1 ? '#ffd052' : '#7ec8ff';
      c.fillRect(-5, -2.5, 10, 5);
      c.restore();
    }
  }

  // Preserved Badge Item Model & Bounce/Tilt Animation
  drawForegroundModel(c, 'badge', t, {}, state);

  // Metallic 45° Glint Sweep across Badge (at hit = 0.69s and reprise at 2.85s)
  for (const startT of [s.hit, 2.85]) {
    const k = clamp((t - startT) / 0.68);
    if (k > 0 && k < 1) {
      c.save();
      c.globalAlpha = Math.sin(k * Math.PI) * 0.92 * vis;
      const gx = mix(460, 740, k);
      const gy = 311;
      c.beginPath();
      c.arc(600, 311, 132, 0, TAU);
      c.clip();
      poly(c, [[gx - 18, gy - 150], [gx + 16, gy - 150], [gx - 42, gy + 150], [gx - 76, gy + 150]], '#ffffffcc');
      c.restore();
      if (k > 0.35 && k < 0.78) {
        const sp = Math.sin(((k - 0.35) / 0.43) * Math.PI);
        sparkle(c, 652, 246, 48 * sp, '#ffffff', sp * vis);
        sparkle(c, 550, 368, 28 * sp, '#ffe582', sp * 0.85 * vis);
      }
    }
  }

  // Ceremonial Ribbon Banner
  if (!thumb) {
    const banA = sm(0.65, 1.15, t) * (1 - exit);
    const lift = (1 - out((t - 0.65) / 0.5)) * 22;
    drawBanner(c, 600, 566 + lift, 560, 76, '获得 雷鸣徽章', 'GYM BADGE GET!', {
      alpha: banA, accent: '#ffd966', accent2: '#ff9d3b',
      bgA: 'rgba(13, 25, 62, 0.94)', bgB: 'rgba(26, 44, 98, 0.92)',
      subCol: '#ffe68c', titleSize: 32, subSize: 13,
      icon: (ctx, ix, iy) => sparkle(ctx, ix, iy, 16, '#ffe582', 1),
    });
  }
}

/* --------------------------------------------------------------------------
 * 04. MEGA EVOLUTION — XY / ORAS / Legends Z-A Rainbow DNA Helix & Cocoon
 * -------------------------------------------------------------------------- */
function drawMegaHelix(c, t, s, front) {
  // Smooth rainbow double-helix wrapping behind (front=false) and in front of (front=true) character
  const build = sm(0.05, 0.45, t);
  const calm = 1 - 0.55 * sm(s.hit + 0.15, s.hit + 1.1, t);
  const exit = 1 - sm(s.tail, s.dur, t);
  const alpha = build * calm * exit;
  if (alpha <= 0.01) return;

  for (let strand = 0; strand < 2; strand++) {
    c.save();
    c.globalAlpha *= alpha;
    const pts = [];
    for (let i = 0; i <= 120; i++) {
      const f = i / 120;
      const ang = f * TAU * 1.6 - t * 4.2 + strand * Math.PI;
      const isFront = Math.cos(ang) > 0;
      if (isFront !== front) {
        if (pts.length > 1) strokeRainbowStrand(c, pts, t, strand, front);
        pts.length = 0;
        continue;
      }
      const pinch = 1 - 0.36 * sm(0.8, s.hit, t) + 0.35 * out((t - s.hit) / 0.5);
      const r = (135 + Math.sin(f * Math.PI) * 125) * pinch;
      const x = 600 + Math.sin(ang) * r;
      const y = 525 - f * 435 + Math.cos(ang) * 28;
      pts.push([x, y]);
      if (front && i % 15 === 0) sparkle(c, x, y, 7, '#ffffff', 0.85);
    }
    if (pts.length > 1) strokeRainbowStrand(c, pts, t, strand, front);
    c.restore();
  }
}

function strokeRainbowStrand(c, pts, t, strand, front) {
  const g = c.createLinearGradient(pts[0][0], pts[0][1], pts[pts.length - 1][0], pts[pts.length - 1][1]);
  const shift = strand * 180 + t * 90;
  g.addColorStop(0, `hsl(${(shift) % 360}, 95%, 66%)`);
  g.addColorStop(0.5, `hsl(${(shift + 90) % 360}, 95%, 72%)`);
  g.addColorStop(1, `hsl(${(shift + 180) % 360}, 95%, 68%)`);
  line(c, pts, g, front ? 8 : 3.5);
  if (front) line(c, pts, '#ffffffcc', 2.2);
}

function drawMegaScene(c, s, t, state, thumb) {
  const exit = sm(s.tail, s.dur, t);
  const vis = 1 - exit;
  const cocoonPhase = sm(1.35, 1.98, t) * (1 - sm(2.01, 2.15, t));
  const postReveal = sm(2.0, 2.32, t);
  const burst = clamp((t - s.hit) / 0.85);

  // Starlit cosmic indigo-violet arena
  const bg = c.createRadialGradient(600, 320, 30, 600, 320, 760);
  bg.addColorStop(0, postReveal > 0.2 ? '#3b1566' : '#241047');
  bg.addColorStop(0.48, '#170b33');
  bg.addColorStop(1, '#060412');
  c.fillStyle = bg;
  c.fillRect(0, 0, W, H);

  // Starfield twinkling
  for (let i = 0; i < 70; i++) {
    const sx = rnd(i * 11 + 3) * W;
    const sy = rnd(i * 17 + 9) * H;
    const tw = 0.25 + 0.55 * Math.abs(Math.sin(t * (1.5 + rnd(i) * 3) + i));
    c.fillStyle = i % 3 === 0 ? '#a8f6ff' : i % 3 === 1 ? '#ffc4f6' : '#ffffff';
    c.globalAlpha = tw * 0.7 * vis;
    c.fillRect(sx, sy, i % 5 === 0 ? 2.5 : 1.5, i % 5 === 0 ? 2.5 : 1.5);
  }
  c.globalAlpha = 1;

  // Prismatic aurora rays after cocoon burst
  if (postReveal > 0.01) {
    sunRays(c, 600, 330, 45, 760, 18, t * 0.28, '#ff73e5', '#54f4ff', 0.24 * postReveal * vis);
    sunRays(c, 600, 330, 80, 650, 12, -t * 0.2, '#ffe86b', '#87ff9e', 0.16 * postReveal * vis);
    // Iconic Mega DNA Crest hovering grandly behind Mega Lucario
    megaEmblem(c, 600, 316, 178 + Math.sin(t * 3) * 5, t, 0.38 * postReveal * vis);
  }

  // Stage platform (luminous rainbow ring floor)
  c.save();
  c.globalAlpha = 0.85 * vis;
  ellipse(c, 600, 492, 185, 30, 0, '#070414bb', 1, true);
  const fGrad = c.createLinearGradient(400, 492, 800, 492);
  fGrad.addColorStop(0, '#ff64d8');
  fGrad.addColorStop(0.35, '#ffe866');
  fGrad.addColorStop(0.68, '#55f6ff');
  fGrad.addColorStop(1, '#c07aff');
  ellipse(c, 600, 492, 185, 30, 0, fGrad, 3);
  ellipse(c, 600, 492, 232, 40, 0, '#ff88ef44', 1.5);
  c.restore();

  // Back half of rainbow double-helix
  drawMegaHelix(c, t, s, false);

  // Phase 1: Key Stone prism resonance around Player's raised left hand (t < 1.7s)
  if (t < 1.8) {
    const ksAlpha = sm(0.25, 0.72, t) * (1 - sm(1.45, 1.8, t));
    const kx = 548, ky = 225;
    glow(c, kx, ky, 110, '#ff73ea', 0.55 * ksAlpha);
    glow(c, kx, ky, 75, '#66f4ff', 0.5 * ksAlpha);
    for (let i = 0; i < 3; i++) {
      const rp = ((t * 1.4) + i / 3) % 1;
      ellipse(c, kx, ky, 15 + rp * 160, 15 + rp * 160, 0, i % 2 ? '#66f4ff' : '#ff7ce8', 2.5 * (1 - rp) * ksAlpha);
    }
    sparkle(c, kx, ky, 42 * ksAlpha, '#ffffff', 0.95);
  }

  // Preserved Player & Mega Lucario Model + Cry
  drawForegroundModel(c, 'mega', t, {}, state);

  // Phase 2: Luminous Mega Cocoon implosion (1.35s -> 2.02s)
  if (cocoonPhase > 0.01) {
    c.save();
    const rX = mix(170, 92, sm(1.35, 1.98, t)) + Math.sin(t * 45) * 4;
    const rY = rX * 1.32;
    glow(c, 600, 340, rY * 1.5, '#ff73ea', 0.5 * cocoonPhase);
    glow(c, 600, 340, rY * 1.15, '#5cf2ff', 0.55 * cocoonPhase);
    // Converging rainbow light streams
    for (let i = 0; i < 16; i++) {
      const a = (i / 16) * TAU + t * 1.6;
      const dist = mix(420, 75, sm(1.35, 1.98, t));
      line(c, [
        [600 + Math.cos(a) * (dist + 90), 340 + Math.sin(a) * (dist + 90) * 0.7],
        [600 + Math.cos(a) * dist, 340 + Math.sin(a) * dist * 0.7],
      ], `hsl(${(i * 24 + t * 180) % 360}, 98%, 72%)`, 3);
    }
    // Translucent cocoon shell + glowing Mega emblem inside
    const cg = c.createRadialGradient(585, 310, 10, 600, 340, rY);
    cg.addColorStop(0, '#ffffff');
    cg.addColorStop(0.5, '#ffd4faee');
    cg.addColorStop(0.85, '#68f2ffaa');
    cg.addColorStop(1, '#ff5fd800');
    c.globalAlpha = cocoonPhase * 0.92;
    ellipse(c, 600, 340, rX, rY, 0, cg, 1, true);
    megaEmblem(c, 600, 340, 56, t * 2, cocoonPhase);
    c.restore();
  }

  // Phase 3: Shattering Rainbow Prism Shards flying outward from cocoon burst
  if (burst > 0 && burst < 1) {
    const fade = 1 - burst;
    c.save();
    for (let i = 0; i < 22; i++) {
      const a = rnd(i * 19 + 4) * TAU;
      const spd = 220 + rnd(i * 7) * 440;
      const dist = out(burst) * spd;
      const sx = 600 + Math.cos(a) * dist;
      const sy = 330 + Math.sin(a) * dist * 0.68;
      const hue = (i * 22 + 280) % 360;
      crystalShard(c, sx, sy, (14 + rnd(i) * 18) * (0.5 + fade * 0.6), a + burst * 5,
        `hsla(${hue}, 95%, 68%, 0.85)`, '#ffffffbb', '#ffffff', fade);
    }
    // Rainbow shockwave ring
    ellipse(c, 600, 330, 60 + out(burst) * 460, 40 + out(burst) * 280, 0, '#ffffff', 5 * fade);
    c.restore();
  }

  // Front half of rainbow double-helix sweeping across Lucario
  drawMegaHelix(c, t, s, true);

  // Floating prismatic sparkles
  for (let i = 0; i < 36; i++) {
    const a = rnd(i * 23) * TAU + t * 0.2;
    const rad = 140 + ((rnd(i * 13) * 380 + t * 45) % 390);
    const sx = 600 + Math.cos(a) * rad;
    const sy = 330 + Math.sin(a) * rad * 0.62;
    sparkle(c, sx, sy, 4 + rnd(i) * 6, `hsl(${(i * 31 + t * 60) % 360}, 95%, 76%)`, 0.72 * vis);
  }

  if (!thumb) {
    const banA = sm(s.hit + 0.08, s.hit + 0.42, t) * vis;
    drawBanner(c, 600, 588, 540, 72, '超级路卡利欧', 'MEGA EVOLUTION', {
      alpha: banA, accent: '#ff70e0', accent2: '#54f2ff',
      bgA: 'rgba(18, 9, 38, 0.94)', bgB: 'rgba(34, 16, 68, 0.90)',
      titleSize: 30, subSize: 12,
      icon: (ctx, ix, iy) => megaEmblem(ctx, ix, iy, 17, t, 1),
    });
  }
}

/* --------------------------------------------------------------------------
 * 05. DYNAMAX / GIGANTAMAX — Sword/Shield Galar Crimson Storm & Floating Clouds
 * -------------------------------------------------------------------------- */
function drawDynamaxCloud(c, cx, cy, rx, ry, alpha = 0.9) {
  c.save();
  c.translate(cx, cy);
  c.globalAlpha *= alpha;
  // Soft outer crimson aura
  glow(c, 0, 0, rx * 1.4, '#ff1f75', 0.48, 0.55);
  // Layered volumetric lobes (classic SwSh flat-bottomed glowing red cloud)
  const g = c.createLinearGradient(0, -ry, 0, ry);
  g.addColorStop(0, '#ff9ec9');
  g.addColorStop(0.38, '#ff2674');
  g.addColorStop(0.82, '#99083e');
  g.addColorStop(1, '#3d031d');
  c.fillStyle = g;
  c.beginPath();
  c.ellipse(0, 0, rx, ry * 0.72, 0, 0, TAU);
  c.ellipse(-rx * 0.48, -ry * 0.14, rx * 0.56, ry * 0.66, 0, 0, TAU);
  c.ellipse(rx * 0.46, -ry * 0.12, rx * 0.54, ry * 0.62, 0, 0, TAU);
  c.ellipse(0, -ry * 0.34, rx * 0.52, ry * 0.64, 0, 0, TAU);
  c.fill();
  // Luminous hot-pink top rim highlight
  ellipse(c, 0, -ry * 0.25, rx * 0.72, ry * 0.28, 0, '#ffd4ea88', 1, true);
  c.restore();
}

function drawDynamaxScene(c, s, t, state, thumb) {
  const exit = sm(s.tail, s.dur, t);
  const vis = 1 - exit;
  const grow = out((t - s.hit) / 0.65);
  const skyRise = out(t / 0.65);
  const isGmax = !!state.gmax;

  // Galar Storm Sky: Dark Charcoal-Magenta -> Deep Crimson Horizon
  const sky = c.createLinearGradient(0, 0, 0, H);
  sky.addColorStop(0, '#12030e');
  sky.addColorStop(0.32, '#3a0624');
  sky.addColorStop(0.64, '#7d0a3c');
  sky.addColorStop(1, '#1a0410');
  c.fillStyle = sky;
  c.fillRect(0, 0, W, H);

  // Galar Stadium Giant Angled Searchlights sweeping the sky
  c.save();
  c.globalAlpha = 0.22 * vis;
  for (let i = 0; i < 4; i++) {
    const side = i < 2 ? 0 : 1;
    const baseX = side === 0 ? 110 + i * 110 : W - 110 - (i - 2) * 110;
    const sway = Math.sin(t * (0.9 + i * 0.25) + i * 2) * 140;
    const topX = (side === 0 ? 480 : 720) + sway;
    const beamG = c.createLinearGradient(baseX, H, topX, 0);
    beamG.addColorStop(0, '#ff4d94');
    beamG.addColorStop(1, '#ff4d9400');
    poly(c, [[baseX - 28, H], [baseX + 28, H], [topX + 95, 0], [topX - 95, 0]], beamG);
  }
  c.restore();

  // Towering Max Raid Sky Energy Pillar roaring up from the Power Spot
  const beamW = mix(70, isGmax ? 240 : 185, grow) + Math.sin(t * 14) * 10;
  const pillarG = c.createLinearGradient(600 - beamW, 0, 600 + beamW, 0);
  pillarG.addColorStop(0, '#ff146a00');
  pillarG.addColorStop(0.25, '#ff1f7555');
  pillarG.addColorStop(0.5, '#ffc4dfbb');
  pillarG.addColorStop(0.75, '#ff1f7555');
  pillarG.addColorStop(1, '#ff146a00');
  c.save();
  c.globalAlpha = (0.55 + grow * 0.35) * vis;
  c.fillStyle = pillarG;
  c.fillRect(600 - beamW, 0, beamW * 2, 510);
  c.restore();

  // Gigantamax Exclusive: Crimson X-Cross Pressure Aura behind G-Max Gengar
  if (isGmax && grow > 0.01) {
    c.save();
    c.globalAlpha = grow * 0.55 * vis;
    const xg = c.createRadialGradient(600, 320, 40, 600, 320, 540);
    xg.addColorStop(0, '#ff4d94cc');
    xg.addColorStop(0.55, '#d90d5488');
    xg.addColorStop(1, '#7a052e00');
    poly(c, [[150, 40], [270, 40], [1050, 600], [930, 600]], xg);
    poly(c, [[930, 40], [1050, 40], [270, 600], [150, 600]], xg);
    line(c, [[210, 40], [990, 600]], '#ffcae288', 4);
    line(c, [[990, 40], [210, 600]], '#ffcae288', 4);
    c.restore();
  }

  // Rolling Crimson Storm Cloud Bank across the upper horizon
  for (let i = 0; i < 11; i++) {
    const cx = 60 + i * 112 + Math.sin(t * 0.5 + i) * 18;
    const cy = 62 + Math.sin(i * 1.7) * 28 - (1 - skyRise) * 80;
    glow(c, cx, cy, 130 + rnd(i) * 55, i % 2 ? '#c40c52' : '#ff2e82', 0.42 * vis, 0.55);
  }

  // Perspective Galar Stadium Floor & Glowing Power Spot
  c.save();
  c.beginPath();
  c.rect(0, 415, W, H - 415);
  c.clip();
  const floorBg = c.createLinearGradient(0, 415, 0, H);
  floorBg.addColorStop(0, '#2a0518');
  floorBg.addColorStop(1, '#0d0208');
  c.fillStyle = floorBg;
  c.fillRect(0, 415, W, H - 415);
  // Perspective grid lines
  for (let j = -8; j <= 8; j++) {
    line(c, [[600 + j * 42, 415], [600 + j * 185, H + 40]], '#ff388840', 1.8);
  }
  for (let j = 1; j <= 6; j++) {
    const gy = 415 + j * j * 7.2;
    line(c, [[0, gy], [W, gy]], '#ff388838', 1.5);
  }
  // Glowing Power Spot vortex beneath the giant Pokémon
  const spotR = 140 + grow * 145;
  glow(c, 600, 496, spotR * 1.35, '#ff1e75', 0.65 * vis, 0.25);
  ellipse(c, 600, 496, spotR, spotR * 0.21, 0, '#ff85ba', 3.5);
  ellipse(c, 600, 496, spotR * 0.72, spotR * 0.15, 0, '#ffffffbb', 2);
  c.restore();

  // Preserved Player & Gengar / G-Max Gengar Model + Cry
  drawForegroundModel(c, 'dynamax', t, {}, state);

  // Iconic 3 Floating SwSh Dynamax Clouds orbiting above the Pokémon!
  const cloudVis = sm(1.85, 2.35, t) * vis;
  if (cloudVis > 0.01) {
    const orbitY = isGmax ? 128 : 158;
    const orbitRX = isGmax ? 175 : 138;
    const cloudDefs = [0, 1, 2].map(i => {
      const a = t * 1.35 + i * (TAU / 3);
      return {
        x: 600 + Math.cos(a) * orbitRX,
        y: orbitY + Math.sin(a) * 24,
        depth: Math.sin(a),
      };
    }).sort((a, b) => a.depth - b.depth);
    for (const cl of cloudDefs) {
      const sc = 0.84 + cl.depth * 0.18;
      drawDynamaxCloud(c, cl.x, cl.y, 68 * sc, 24 * sc, cloudVis * (0.78 + cl.depth * 0.2));
    }
  }

  // Crimson Storm Lightning Bolts crackling down the sides
  const boltCount = isGmax ? 5 : 3;
  for (let j = 0; j < boltCount; j++) {
    const cycle = (t * 2.4 + j * 0.73) % 1;
    if (cycle > 0.35) continue;
    const bAlpha = (1 - cycle / 0.35) * vis * (0.55 + grow * 0.4);
    const sideX = j % 2 === 0 ? 180 + rnd(j * 13) * 220 : 800 + rnd(j * 17) * 220;
    const pts = [[sideX, 50]];
    let bx = sideX, by = 50;
    for (let k = 1; k <= 5; k++) {
      bx += (rnd(j * 41 + k + Math.floor(t * 10)) - 0.5) * 95;
      by += 82;
      pts.push([bx, by]);
    }
    c.save();
    c.globalAlpha = bAlpha;
    line(c, pts, '#ff2678', 8);
    line(c, pts, '#ffe6f2', 2.4);
    c.restore();
  }

  // Rising crimson power embers
  for (let i = 0; i < 42; i++) {
    const ex = 140 + rnd(i * 17) * 920;
    const ey = ((rnd(i * 29) * H) - t * (120 + rnd(i) * 140) + H * 10) % H;
    const sz = 2.5 + rnd(i) * 4.5;
    c.fillStyle = i % 3 === 0 ? '#ffd6ea' : '#ff2e7e';
    c.globalAlpha = 0.7 * vis;
    c.fillRect(ex, ey, sz, sz * 2.8);
  }
  c.globalAlpha = 1;

  if (!thumb) {
    const banA = sm(s.hit + 0.08, s.hit + 0.42, t) * vis;
    drawBanner(c, 600, 588, 560, 72, isGmax ? '耿鬼 · 超极巨化' : '耿鬼 · 极巨化',
      isGmax ? 'GIGANTAMAX' : 'DYNAMAX', {
        alpha: banA, accent: '#ff2674', accent2: '#ff96c5',
        bgA: 'rgba(30, 5, 18, 0.94)', bgB: 'rgba(64, 10, 38, 0.92)',
        titleSize: 30, subSize: 12,
        icon: (ctx, ix, iy) => drawDynamaxCloud(ctx, ix, iy + 2, 16, 7, 1),
      });
  }
}

/* --------------------------------------------------------------------------
 * 06. Z-POWER — Sun/Moon Alolan Solar Horizon, Z-Crystal & Blazing Z Crest
 * -------------------------------------------------------------------------- */
function drawZCrystalIcon(c, x, y, r, rot, alpha = 1) {
  c.save();
  c.translate(x, y);
  c.rotate(rot);
  c.globalAlpha *= alpha;
  // Classic Alola diamond-shaped Z-Crystal
  const outer = [[0, -r], [r * 0.72, 0], [0, r], [-r * 0.72, 0]];
  const inner = [[0, -r * 0.56], [r * 0.4, 0], [0, r * 0.56], [-r * 0.4, 0]];
  poly(c, outer, '#ffb91f', '#fff7c2', 2);
  poly(c, [outer[0], outer[1], inner[1], inner[0]], '#ffe86b');
  poly(c, [outer[0], inner[0], inner[3], outer[3]], '#fff8b8');
  poly(c, inner, '#ffffffcc');
  c.restore();
}

function drawZMoveScene(c, s, t, state, thumb) {
  const exit = sm(s.tail, s.dur, t);
  const vis = 1 - exit;
  const traceP = out(t / 1.4);
  const post = sm(s.hit - 0.06, s.hit + 0.2, t);
  const burst = clamp((t - s.hit) / 0.75);

  // Alolan Radiant Sky: Deep Tropical Cobalt -> Solar Amber -> Blazing Gold
  const sky = c.createRadialGradient(600, 325, 30, 600, 325, 760);
  sky.addColorStop(0, post > 0.2 ? '#fff099' : '#c97816');
  sky.addColorStop(0.32, post > 0.2 ? '#e67810' : '#4a2e10');
  sky.addColorStop(0.7, '#162859');
  sky.addColorStop(1, '#08102b');
  c.fillStyle = sky;
  c.fillRect(0, 0, W, H);

  // Rotating Alolan Sunburst & Manga Super-Aura Speedlines after Z-Power burst
  sunRays(c, 600, 325, 50, 780, 16, t * 0.32, '#fff07c', '#ff941a', (0.24 + post * 0.28) * vis);
  if (post > 0.01) {
    focusSpeedlines(c, 600, 325, t * 1.4, 64, 240, '#fff7bd', 0.36 * post * vis, 77);
  }

  // Spinning Alolan Z-Crystal behind Player during charge phase (t < 2.0s)
  if (t < 2.08) {
    const cVis = sm(0.1, 0.5, t) * (1 - sm(1.65, 2.08, t));
    glow(c, 600, 290, 210, '#ffe359', 0.55 * cVis);
    drawZCrystalIcon(c, 600, 290, 96 + Math.sin(t * 7) * 6, Math.sin(t * 2.5) * 0.12, 0.65 * cVis);
    // Concentric Alolan golden energy rings
    for (let i = 0; i < 3; i++) {
      const rp = (t * 1.2 + i / 3) % 1;
      ellipse(c, 600, 310, 50 + rp * 340, 35 + rp * 230, 0, '#ffe466', 3 * (1 - rp) * cVis);
    }
  }

  // Dynamic Calligraphic Blazing "Z" Stroke (draws in 0..1.4s, explodes into 3D golden emblem at 2.02s!)
  const zPts = [[405, 148], [808, 148], [442, 466], [818, 466]];
  const seg = traceP * 3;
  const activePts = zPts.slice(0, Math.floor(seg) + 1);
  if (seg < 3) {
    const idx = Math.floor(seg);
    activePts.push([
      mix(zPts[idx][0], zPts[idx + 1][0], seg % 1),
      mix(zPts[idx][1], zPts[idx + 1][1], seg % 1),
    ]);
  }
  c.save();
  c.globalAlpha = (post > 0.1 ? 0.58 : 0.92) * vis;
  c.shadowColor = '#ffaa00';
  c.shadowBlur = post > 0.1 ? 36 : 18;
  line(c, activePts, '#4d1b00aa', post > 0.1 ? 34 : 22, 'square');
  line(c, activePts, '#ff7700', post > 0.1 ? 24 : 15, 'square');
  line(c, activePts, '#ffe852', post > 0.1 ? 14 : 9, 'square');
  line(c, activePts, '#ffffff', post > 0.1 ? 5 : 3.5, 'square');
  c.restore();

  // Glowing golden arena floor
  c.save();
  c.globalAlpha = 0.85 * vis;
  ellipse(c, 600, 492, 190, 30, 0, '#170d02aa', 1, true);
  ellipse(c, 600, 492, 190, 30, 0, '#ffe35c', 3);
  ellipse(c, 600, 492, 245, 42, 0, '#ff9d2e66', 1.8);
  c.restore();

  // Preserved Player & Pikachu Model + battle_cry
  drawForegroundModel(c, 'zmove', t, {}, state);

  // Foreground Crackling Electric-Gold & Cyan Thunder Arcs (after t = 2.02s)
  if (post > 0.01) {
    for (let j = 0; j < 8; j++) {
      const a = rnd(j * 17 + 101) * TAU + t * 0.55;
      const dx = Math.cos(a), dy = Math.sin(a);
      const pts = [[600 + dx * 105, 345 + dy * 70]];
      for (let k = 1; k <= 6; k++) {
        const jx = (rnd(j * 31 + k + Math.floor(t * 16)) - 0.5) * 68;
        const jy = (rnd(j * 23 + k + Math.floor(t * 16)) - 0.5) * 44;
        pts.push([600 + dx * (105 + k * 56) - dy * jx, 345 + dy * (70 + k * 28) + dx * jy]);
      }
      const arcAlpha = post * (0.45 + 0.55 * (1 - burst)) * vis;
      c.save();
      c.globalAlpha = arcAlpha;
      line(c, pts, j % 3 === 0 ? '#4ce8ff' : '#ff9900', 8);
      line(c, pts, '#fffbe0', 2.6);
      c.restore();
    }
    if (burst < 1) {
      ellipse(c, 600, 330, 50 + out(burst) * 480, 35 + out(burst) * 310, 0, '#fff5a8', 6 * (1 - burst));
    }
  }

  // Rising blazing golden sparks
  for (let i = 0; i < 40; i++) {
    const sx = 120 + rnd(i * 19) * 960;
    const sy = ((rnd(i * 11) * H) - t * (140 + rnd(i) * 160) + H * 10) % H;
    sparkle(c, sx, sy, 4 + rnd(i) * 7, i % 4 === 0 ? '#70f2ff' : '#ffe86b', 0.8 * vis);
  }

  if (!thumb) {
    const banA = sm(s.hit + 0.08, s.hit + 0.42, t) * vis;
    drawBanner(c, 600, 588, 540, 72, '皮卡丘 · Z 力量', 'Z-POWER UNLEASHED', {
      alpha: banA, accent: '#ffe14d', accent2: '#ff8a1f',
      bgA: 'rgba(22, 20, 48, 0.94)', bgB: 'rgba(56, 36, 14, 0.92)',
      subCol: '#ffeb85', titleSize: 30, subSize: 12,
      icon: (ctx, ix, iy) => drawZCrystalIcon(ctx, ix, iy, 16, 0, 1),
    });
  }
}

/* --------------------------------------------------------------------------
 * 07. TERASTALLIZATION — Scarlet/Violet Paldea Crystal Dome & Prism Shatter
 * -------------------------------------------------------------------------- */
function drawTeraScene(c, s, t, state, thumb) {
  const exit = sm(s.tail, s.dur, t);
  const vis = 1 - exit;
  const charge = out(t / 1.45);
  const encase = sm(1.42, 1.98, t) * (1 - sm(2.01, 2.12, t));
  const reveal = sm(1.98, 2.34, t);
  const shatter = clamp((t - s.hit) / 0.95);

  // Paldea Area Zero Luminous Crystal Cavern Backdrop
  const bg = c.createRadialGradient(600, 290, 20, 600, 320, 760);
  bg.addColorStop(0, reveal > 0.2 ? '#237ba8' : '#164d78');
  bg.addColorStop(0.45, '#0e2d5c');
  bg.addColorStop(0.82, '#081838');
  bg.addColorStop(1, '#040a1c');
  c.fillStyle = bg;
  c.fillRect(0, 0, W, H);

  // Translucent Geometric Crystal Facets tiling the cavern background
  c.save();
  c.globalAlpha = 0.2 * vis;
  for (let i = 0; i < 18; i++) {
    const cx = rnd(i * 17 + 5) * W;
    const cy = rnd(i * 23 + 11) * H;
    const r = 90 + rnd(i * 7) * 130;
    const rot = rnd(i * 13) * TAU + t * 0.04 * (i % 2 ? 1 : -1);
    const col = i % 3 === 0 ? '#7efcff44' : i % 3 === 1 ? '#d4a3ff38' : '#ffb8ec30';
    poly(c, [
      [cx + Math.cos(rot) * r, cy + Math.sin(rot) * r],
      [cx + Math.cos(rot + 1.55) * r * 0.72, cy + Math.sin(rot + 1.55) * r * 0.72],
      [cx + Math.cos(rot + 3.14) * r, cy + Math.sin(rot + 3.14) * r],
      [cx + Math.cos(rot + 4.7) * r * 0.72, cy + Math.sin(rot + 4.7) * r * 0.72],
    ], col, '#e8ffff44', 1);
  }
  c.restore();

  // Prismatic Light Pillar & Rainbow Dispersion Beams descending onto Eevee after reveal
  if (reveal > 0.01) {
    c.save();
    c.globalAlpha = reveal * 0.55 * vis;
    const cols = ['#7efcff', '#98b4ff', '#e0a3ff', '#ffa6e6', '#fff29c', '#82ffd4'];
    for (let i = 0; i < cols.length; i++) {
      const topX = 535 + i * 26;
      const botX = 270 + i * 130;
      const beamG = c.createLinearGradient(topX, 0, botX, 520);
      beamG.addColorStop(0, cols[i] + '00');
      beamG.addColorStop(0.3, cols[i] + '66');
      beamG.addColorStop(0.85, cols[i] + '22');
      beamG.addColorStop(1, cols[i] + '00');
      poly(c, [[topX - 18, 0], [topX + 18, 0], [botX + 60, 525], [botX - 60, 525]], beamG);
    }
    c.restore();
    sunRays(c, 600, 290, 40, 680, 12, t * 0.16, '#9efff8', '#dfb5ff', 0.22 * reveal * vis);
  }

  // Tera Starlight Hexagonal Crystal Seal Floor
  c.save();
  c.translate(600, 492);
  c.scale(1, 0.22);
  c.globalAlpha = 0.88 * vis;
  const sealR = 195 + reveal * 38;
  ellipse(c, 0, 0, sealR, sealR, 0, '#04122b99', 1, true);
  // Two counter-rotating crystal hexagons (classic Tera floor crest)
  for (let k = 0; k < 2; k++) {
    const pts = [];
    for (let i = 0; i < 6; i++) {
      const a = (i / 6) * TAU + t * (k === 0 ? 0.3 : -0.25) + k * (Math.PI / 6);
      pts.push([Math.cos(a) * sealR, Math.sin(a) * sealR]);
    }
    poly(c, pts, null, k === 0 ? '#9efff8' : '#ddb5ff', 5);
  }
  ellipse(c, 0, 0, sealR * 1.15, sealR * 1.15, 0, '#ffffff66', 2);
  c.restore();

  // Orbiting Floating Crystal Prisms (draw inward during encase, orbit gently after reveal)
  for (let i = 0; i < 16; i++) {
    const a = (i / 16) * TAU + t * 0.36;
    const baseR = mix(340, 235, charge) - encase * 120 + reveal * 55;
    const px = 600 + Math.cos(a) * (baseR + Math.sin(i * 2) * 24);
    const py = 318 + Math.sin(a) * baseR * 0.58;
    const sz = 14 + rnd(i * 7) * 20;
    const cMain = i % 3 === 0 ? '#84fff8aa' : i % 3 === 1 ? '#b8a8ffaa' : '#ffb8f0aa';
    crystalShard(c, px, py, sz, a + t * 0.5, cMain, '#ffffffcc', '#f0ffff', 0.78 * vis);
  }

  // Phase 1: Tera Orb gleaming near Player's raised arm (t < 1.7s)
  if (t < 1.75) {
    const oA = sm(0.25, 0.68, t) * (1 - sm(1.4, 1.75, t));
    glow(c, 548, 224, 95, '#96fff9', 0.6 * oA);
    crystalShard(c, 548, 224, 28, t * 1.4, '#8efff6cc', '#ffffff', '#ffffff', oA);
    sparkle(c, 548, 224, 48 * oA, '#ffffff', 0.95);
  }

  // Preserved Player & Eevee (with Normal Tera Crown) Model + Cry
  drawForegroundModel(c, 'tera', t, {}, state);

  // Phase 2: Faceted Diamond Crystal Shell encasing center right before shatter (1.42s -> 2.02s)
  if (encase > 0.01) {
    c.save();
    const r = mix(175, 138, sm(1.42, 1.98, t));
    glow(c, 600, 340, r * 1.65, '#a8fffb', 0.62 * encase);
    crystalShard(c, 600, 340, r, Math.sin(t * 20) * 0.03,
      'rgba(180, 252, 255, 0.62)', 'rgba(255, 255, 255, 0.85)', '#ffffff', encase * 0.95);
    // Glowing white fracture lines right before shattering
    const crack = sm(1.75, 1.99, t);
    if (crack > 0.01) {
      for (let i = 0; i < 6; i++) {
        const a = (i / 6) * TAU + 0.3;
        line(c, [[600, 340], [600 + Math.cos(a) * r * 0.95 * crack, 340 + Math.sin(a) * r * 0.95 * crack]], '#ffffff', 3.5);
      }
    }
    c.restore();
  }

  // Phase 3: 24 Prismatic Crystal Shards exploding outward on Tera Shatter (2.02s -> 2.95s)
  if (shatter > 0 && shatter < 1) {
    const fade = 1 - shatter;
    c.save();
    for (let i = 0; i < 24; i++) {
      const a = (i / 24) * TAU + (rnd(i * 11) - 0.5) * 0.25;
      const dist = out(shatter) * (240 + rnd(i * 19) * 390);
      const sx = 600 + Math.cos(a) * dist;
      const sy = 335 + Math.sin(a) * dist * 0.65;
      const cMain = i % 3 === 0 ? '#8cfff8cc' : i % 3 === 1 ? '#d4b0ffcc' : '#ffc2f0cc';
      crystalShard(c, sx, sy, (16 + rnd(i) * 24) * (0.45 + fade * 0.65), a + shatter * 6,
        cMain, '#ffffffdd', '#ffffff', fade);
    }
    // Diamond starburst flash
    sparkle(c, 600, 330, 210 * (1 - shatter), '#ffffff', fade * 0.9);
    c.restore();
  }

  // Delicate diamond glitter sparkles across the crystal field
  for (let i = 0; i < 44; i++) {
    const sx = 80 + rnd(i * 31 + 7) * 1040;
    const sy = 60 + rnd(i * 13 + 3) * 520;
    const tw = Math.pow(Math.max(0, Math.sin(t * (2.6 + rnd(i) * 3) + i * 1.9)), 3);
    sparkle(c, sx, sy, 6 + rnd(i) * 12, i % 3 === 0 ? '#ffffff' : i % 3 === 1 ? '#9efffa' : '#f2c4ff', tw * 0.95 * vis);
  }

  if (!thumb) {
    const banA = sm(s.hit + 0.08, s.hit + 0.42, t) * vis;
    drawBanner(c, 600, 588, 550, 72, '伊布 · 太晶化', 'TERASTALLIZATION', {
      alpha: banA, accent: '#80fff8', accent2: '#d59eff',
      bgA: 'rgba(10, 28, 58, 0.90)', bgB: 'rgba(26, 48, 92, 0.88)',
      subCol: '#b8fffa', titleSize: 30, subSize: 12,
      icon: (ctx, ix, iy) => crystalShard(ctx, ix, iy, 16, 0, '#88fff9', '#ffffff', '#ffffff', 1),
    });
  }
}

/* --------------------------------------------------------------------------
 * MASTER RENDER PIPELINE (Camera impact bump, impact flash, clean slash exit)
 * -------------------------------------------------------------------------- */
if (window.HallOfFameScene) {
  SCENES.push(window.HallOfFameScene.SCENE_DEF);
}

const DRAWERS = {
  trainer: drawTrainerScene,
  wild: drawWildScene,
  badge: drawBadgeScene,
  mega: drawMegaScene,
  dynamax: drawDynamaxScene,
  zmove: drawZMoveScene,
  tera: drawTeraScene,
  hall_of_fame: (c, s, t, state, thumb) => window.HallOfFameScene.drawHallOfFameScene(c, s, t, state, thumb),
};

function renderScene(canvas, scene, t, state = {}, thumb = false) {
  const c = canvas.getContext('2d');
  c.setTransform(canvas.width / W, 0, 0, canvas.height / H, 0, 0);
  c.globalAlpha = 1;
  c.globalCompositeOperation = 'source-over';

  // Crisp subtle camera shake on climax beat (Hall of Fame uses its own serene transitions)
  const isHof = scene.key === 'hall_of_fame';
  const bump = !isHof && !state.soft && !thumb ? Math.max(0, 1 - Math.abs(t - scene.hit) / 0.12) : 0;
  c.save();
  if (bump > 0) {
    const px = Math.sin(t * 210) * bump * 6;
    const py = Math.cos(t * 175) * bump * 4;
    c.translate(px, py);
  }

  DRAWERS[scene.key](c, scene, t, state, thumb);
  c.restore();

  if (!thumb && !isHof) {
    // Climax white impact flash (clean, brief, mainline feel)
    const flash = !state.soft ? Math.max(0, 1 - Math.abs(t - scene.hit) / 0.085) : 0;
    if (flash > 0.01) {
      const fCol = scene.key === 'dynamax' ? `rgba(255, 210, 232, ${flash * 0.36})`
        : scene.key === 'zmove' ? `rgba(255, 248, 200, ${flash * 0.42})`
        : `rgba(255, 255, 255, ${flash * 0.42})`;
      c.fillStyle = fCol;
      c.fillRect(0, 0, W, H);
    }

    // Mainline Diagonal Light-Blade Exit Wipe (replaces dull dark fade)
    const sweep = sm(scene.tail, scene.dur, t);
    if (sweep > 0.005) {
      const xx = mix(-280, W + 560, inOut(sweep));
      poly(c, [[xx - 130, 0], [xx, 0], [xx - 340, H], [xx - 470, H]], scene.color + 'cc');
      poly(c, [[xx - 45, 0], [xx - 12, 0], [xx - 352, H], [xx - 385, H]], '#ffffffcc');
      c.fillStyle = `rgba(6, 9, 18, ${sm(0.35, 1, sweep) * 0.88})`;
      c.fillRect(0, 0, W, H);
    }
  }
}

window.CinematicScenes = { SCENES, renderScene };
})();
