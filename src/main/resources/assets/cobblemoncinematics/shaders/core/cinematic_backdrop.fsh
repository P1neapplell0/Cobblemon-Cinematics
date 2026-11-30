#version 150

uniform float SceneId;
uniform float Time;
uniform float Opacity;
uniform float Extra;

in vec2 texCoord0;

out vec4 fragColor;

const float PI = 3.14159265359;
const float TAU = 6.28318530718;
const vec2 VIEW = vec2(1200.0, 675.0);

float hash11(float n) {
    return fract(sin(n * 127.1 + 311.7) * 43758.5453123);
}

float hash21(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453123);
}

float sm(float a, float b, float v) {
    return smoothstep(a, b, v);
}

float easeOut3(float v) {
    float inv = 1.0 - clamp(v, 0.0, 1.0);
    return 1.0 - inv * inv * inv;
}

vec2 rot2(vec2 p, float a) {
    float c = cos(a);
    float s = sin(a);
    return vec2(c * p.x - s * p.y, s * p.x + c * p.y);
}

float sdSegment(vec2 p, vec2 a, vec2 b) {
    vec2 pa = p - a;
    vec2 ba = b - a;
    float h = clamp(dot(pa, ba) / max(dot(ba, ba), 0.0001), 0.0, 1.0);
    return length(pa - ba * h);
}

vec3 blendOver(vec3 dst, vec3 src, float a) {
    return mix(dst, src, clamp(a, 0.0, 1.0));
}

vec3 addGlow(vec3 col, vec2 p, vec2 c, float r, float scaleY, vec3 glowCol, float alpha) {
    if (r <= 0.5 || alpha <= 0.001) return col;
    vec2 d = p - c;
    d.y /= max(scaleY, 0.01);
    float dist = length(d) / r;
    if (dist >= 1.0) return col;
    float g = dist < 0.45
        ? mix(1.0, 0.40, dist / 0.45)
        : mix(0.40, 0.0, (dist - 0.45) / 0.55);
    return blendOver(col, glowCol, g * g * alpha + g * alpha * 0.35);
}

vec3 addRadialGlow(vec3 col, vec2 p, vec2 c, float r, float scaleY, vec3 glowCol, float alpha) {
    if (r <= 0.5 || alpha <= 0.001) return col;
    vec2 d = p - c;
    d.y /= max(scaleY, 0.01);
    float u = clamp(length(d) / r, 0.0, 1.0);
    float g = u < 0.45
        ? mix(1.0, 0.40, u / 0.45)
        : mix(0.40, 0.0, (u - 0.45) / 0.55);
    return col + glowCol * (g * alpha);
}

vec3 addSunRays(vec3 col, vec2 p, vec2 c, float innerR, float outerR, float count, float rot, vec3 colA, vec3 colB, float alpha) {
    if (alpha <= 0.001) return col;
    vec2 d = p - c;
    float r = length(d);
    if (r < innerR * 0.7 || r > outerR) return col;
    float ang = mod(atan(d.y, d.x) - rot + TAU * 4.0, TAU);
    float sector = TAU / count;
    float idx = floor(ang / sector);
    float local = fract(ang / sector) - 0.5;
    float isEven = 1.0 - mod(idx, 2.0);
    float halfSpread = mix(0.22, 0.34, isEven);
    float tR = clamp((r - innerR) / max(outerR - innerR, 1.0), 0.0, 1.0);
    float widthAtR = mix(halfSpread * 0.32, halfSpread, tR);
    float angMask = 1.0 - smoothstep(widthAtR * 0.72, widthAtR, abs(local));
    float radFade = smoothstep(innerR * 0.85, innerR * 1.15, r) * (tR < 0.65 ? mix(1.0, 0.33, tR / 0.65) : mix(0.33, 0.0, (tR - 0.65) / 0.35));
    vec3 rayCol = mix(colB, colA, isEven);
    return col + rayCol * (angMask * radFade * alpha);
}

vec3 addFocusSpeedlines(vec3 col, vec2 p, vec2 c, float t, float count, float innerBase, vec3 lineCol, float alpha, float seed) {
    if (alpha <= 0.001) return col;
    vec2 d = p - c;
    float r = length(d);
    if (r < innerBase * 0.45) return col;
    float ang = mod(atan(d.y, d.x) + TAU, TAU);
    float sector = TAU / count;
    float idx = floor(ang / sector);
    float jitter = (hash11(idx + seed) - 0.5) * 0.05;
    float local = (ang - (idx + 0.5) * sector) - jitter;
    float pulse = sin(t * 14.0 + hash11(idx * 3.0 + seed) * TAU) * 35.0;
    float rIn = innerBase + hash11(idx * 7.0 + seed) * 190.0 + pulse;
    // Slightly elliptical inner boundary matching preview (cy scale 0.72)
    float ellipR = length(vec2(d.x, d.y / 0.72));
    if (ellipR < rIn) return col;
    float tR = clamp((ellipR - rIn) / max(920.0 - rIn, 1.0), 0.0, 1.0);
    float halfW = (0.004 + hash11(idx * 11.0 + seed) * 0.011) * tR;
    float mask = 1.0 - smoothstep(halfW * 0.45, halfW + 0.0022, abs(local));
    return blendOver(col, lineCol, mask * alpha);
}

float pokeballMask(vec2 p, vec2 center, float r, float rot) {
    vec2 d = rot2(p - center, -rot);
    float len = length(d);
    float outer = 1.0 - smoothstep(r - 2.0, r + 2.0, len);
    float innerHole = smoothstep(r * 0.42 - 2.0, r * 0.42 + 2.0, len);
    float ring = outer * innerHole;
    // Horizontal belt gap
    float gap = smoothstep(r * 0.095 - 1.5, r * 0.095 + 1.5, abs(d.y));
    float centerBtn = 1.0 - smoothstep(r * 0.25 - 2.0, r * 0.25 + 2.0, len);
    return clamp(ring * gap + centerBtn, 0.0, 1.0);
}

float ellipseStroke(vec2 p, vec2 c, vec2 rad, float rot, float w) {
    vec2 d = rot2(p - c, -rot);
    vec2 q = d / max(rad, vec2(1.0));
    float dist = abs(length(q) - 1.0) * min(rad.x, rad.y);
    return 1.0 - smoothstep(w * 0.45, w * 0.5 + 1.6, dist);
}

float ellipseFill(vec2 p, vec2 c, vec2 rad) {
    vec2 q = (p - c) / max(rad, vec2(1.0));
    return 1.0 - smoothstep(1.0 - 2.0 / max(min(rad.x, rad.y), 2.0), 1.0 + 2.0 / max(min(rad.x, rad.y), 2.0), length(q));
}

/* ==========================================================================
 * 01. TRAINER VS — Sword/Shield & Scarlet/Violet Diagonal Arena Clash
 * ========================================================================== */
vec3 sceneTrainer(vec2 p, float t) {
    float enterL = easeOut3(t / 0.44);
    float enterR = easeOut3((t - 0.12) / 0.44);
    float exitP = sm(2.04, 2.50, t);
    float shiftL = (1.0 - enterL) * 760.0 + exitP * 780.0;
    float shiftR = (1.0 - enterR) * 760.0 + exitP * 780.0;

    vec3 col = vec3(0.027, 0.043, 0.094); // #070b18

    // --- LEFT PANEL (Cobalt -> Electric Azure) ---
    vec2 pL = vec2(p.x + shiftL, p.y);
    float seamXL = mix(716.0, 472.0, pL.y / 675.0);
    if (pL.x <= seamXL + 2.0) {
        float clipL = 1.0 - smoothstep(seamXL - 1.5, seamXL + 1.5, pL.x);
        // Diagonal linear gradient (0,0) -> (680, 675)
        float uL = clamp(dot(pL, vec2(680.0, 675.0)) / (680.0 * 680.0 + 675.0 * 675.0), 0.0, 1.0);
        vec3 sideL = uL < 0.5
            ? mix(vec3(0.027, 0.165, 0.478), vec3(0.059, 0.357, 0.878), uL * 2.0)
            : mix(vec3(0.059, 0.357, 0.878), vec3(0.133, 0.722, 1.000), (uL - 0.5) * 2.0);

        // Scrolling diagonal stadium bands
        float bandCoordL = pL.x + pL.y * (246.0 / 675.0) - mod(t * 90.0, 110.0);
        float bandL = step(mod(bandCoordL + 1100.0, 110.0), 36.0);
        sideL = blendOver(sideL, vec3(1.0), bandL * 0.06);

        // Rotating Poké Ball watermark
        float pbL = pokeballMask(pL, vec2(285.0, 340.0), 235.0, t * 0.25 - 0.3);
        sideL = blendOver(sideL, vec3(1.0), pbL * 0.14);

        // Subtle halftone diamond grid on upper-left
        if (pL.x > 20.0 && pL.x < 570.0 && pL.y > 45.0 && pL.y < 280.0) {
            vec2 gCell = mod(pL - vec2(30.0, 55.0) + 17.0, 34.0) - 17.0;
            float sz = 4.2 * (1.0 - pL.x / 650.0);
            if (sz > 1.0) {
                float dm = 1.0 - smoothstep(sz - 0.8, sz + 0.8, abs(gCell.x) + abs(gCell.y));
                sideL = blendOver(sideL, vec3(0.86, 0.97, 1.0), dm * 0.16);
            }
        }

        // High-speed diagonal anime speedlines
        for (int i = 0; i < 18; i++) {
            float fi = float(i);
            float sy = 40.0 + hash11(fi * 13.0 + 7.0) * 590.0;
            float len = 180.0 + hash11(fi * 19.0 + 3.0) * 320.0;
            float prog = fract(hash11(fi * 5.0) + t * (1.2 + hash11(fi) * 0.9));
            float sx = mix(-200.0, 760.0, prog);
            float d = sdSegment(pL, vec2(sx - len, sy + len * 0.24), vec2(sx, sy));
            float w = (mod(fi, 5.0) < 0.5) ? 2.2 : 0.9;
            float m = 1.0 - smoothstep(w, w + 1.2, d);
            vec3 lc = (mod(fi, 4.0) < 0.5) ? vec3(1.0) : vec3(0.48, 0.91, 1.0);
            float la = (mod(fi, 4.0) < 0.5) ? 0.65 : 0.40;
            sideL = blendOver(sideL, lc, m * la);
        }

        sideL = addRadialGlow(sideL, pL, vec2(330.0, 380.0), 310.0, 1.0, vec3(0.424, 0.902, 1.0), 0.35);
        col = mix(col, sideL, clipL);
    }

    // --- RIGHT PANEL (Deep Crimson -> Fiery Coral) ---
    vec2 pR = vec2(p.x - shiftR, p.y);
    float seamXR = mix(716.0, 472.0, pR.y / 675.0);
    if (pR.x >= seamXR - 2.0) {
        float clipR = smoothstep(seamXR - 1.5, seamXR + 1.5, pR.x);
        vec2 dpR = pR - vec2(540.0, 0.0);
        float uR = clamp(dot(dpR, vec2(660.0, 675.0)) / (660.0 * 660.0 + 675.0 * 675.0), 0.0, 1.0);
        vec3 sideR = uR < 0.48
            ? mix(vec3(1.0, 0.451, 0.341), vec3(0.902, 0.090, 0.239), uR / 0.48)
            : mix(vec3(0.902, 0.090, 0.239), vec3(0.388, 0.024, 0.122), (uR - 0.48) / 0.52);

        // Scrolling diagonal stadium bands
        float bandCoordR = pR.x + pR.y * (246.0 / 675.0) + mod(t * 90.0, 110.0);
        float bandR = step(mod(bandCoordR + 1100.0, 110.0), 36.0);
        sideR = blendOver(sideR, vec3(1.0), bandR * 0.06);

        // Rotating Poké Ball watermark
        float pbR = pokeballMask(pR, vec2(915.0, 335.0), 235.0, -t * 0.25 + 0.4);
        sideR = blendOver(sideR, vec3(1.0), pbR * 0.14);

        // Halftone diamond grid on lower-right
        if (pR.x > 630.0 && pR.x < 1190.0 && pR.y > 390.0 && pR.y < 640.0) {
            vec2 gCell = mod(pR - vec2(640.0, 400.0) + 17.0, 34.0) - 17.0;
            float sz = 4.2 * ((pR.x - 620.0) / 560.0);
            if (sz > 1.0) {
                float dm = 1.0 - smoothstep(sz - 0.8, sz + 0.8, abs(gCell.x) + abs(gCell.y));
                sideR = blendOver(sideR, vec3(1.0, 0.86, 0.82), dm * 0.16);
            }
        }

        // High-speed diagonal anime speedlines
        for (int i = 0; i < 18; i++) {
            float fi = float(i);
            float sy = 40.0 + hash11(fi * 17.0 + 41.0) * 590.0;
            float len = 180.0 + hash11(fi * 23.0 + 9.0) * 320.0;
            float prog = fract(hash11(fi * 11.0) + t * (1.2 + hash11(fi + 20.0) * 0.9));
            float sx = mix(1400.0, 440.0, prog);
            float d = sdSegment(pR, vec2(sx + len, sy - len * 0.24), vec2(sx, sy));
            float w = (mod(fi, 5.0) < 0.5) ? 2.2 : 0.9;
            float m = 1.0 - smoothstep(w, w + 1.2, d);
            vec3 lc = (mod(fi, 4.0) < 0.5) ? vec3(1.0) : vec3(1.0, 0.73, 0.48);
            float la = (mod(fi, 4.0) < 0.5) ? 0.65 : 0.40;
            sideR = blendOver(sideR, lc, m * la);
        }

        sideR = addRadialGlow(sideR, pR, vec2(885.0, 380.0), 310.0, 1.0, vec3(1.0, 0.553, 0.420), 0.35);
        col = mix(col, sideR, clipR);
    }

    return col;
}

/* ==========================================================================
 * 02. WILD / LEGENDARY ENCOUNTER — Legends Arceus / HGSS Cosmic Focus
 * ========================================================================== */
vec3 sceneWild(vec2 p, float t) {
    float exitP = sm(2.06, 2.50, t);
    float vis = 1.0 - exitP;
    float reveal = sm(0.76, 0.96, t);

    float r = length(p - vec2(600.0, 320.0));
    float u = clamp((r - 40.0) / 720.0, 0.0, 1.0);
    vec3 c0 = mix(vec3(0.106, 0.071, 0.251), vec3(0.118, 0.306, 0.431), reveal);
    vec3 c1 = vec3(0.102, 0.067, 0.259);
    vec3 c2 = vec3(0.047, 0.031, 0.141);
    vec3 c3 = vec3(0.016, 0.012, 0.051);
    vec3 col = u < 0.42
        ? mix(c0, c1, u / 0.42)
        : (u < 0.78 ? mix(c1, c2, (u - 0.42) / 0.36) : mix(c2, c3, (u - 0.78) / 0.22));

    // Dimensional psychic rings pulsing behind legendary
    for (int i = 0; i < 6; i++) {
        float fi = float(i);
        float phase = fract(fi / 6.0 + t * 0.42);
        float rx = 90.0 + phase * 460.0;
        float ry = rx * 0.56;
        float a = (1.0 - phase) * (0.28 + reveal * 0.25) * vis;
        float stroke = ellipseStroke(p, vec2(600.0, 325.0), vec2(rx, ry), -0.08 + fi * 0.05, 2.6);
        vec3 rc = (mod(fi, 2.0) > 0.5) ? vec3(0.42, 1.0, 0.855) : vec3(0.718, 0.533, 1.0);
        col = blendOver(col, rc, stroke * a);
    }

    // Rotating mystic aurora rays
    col = addSunRays(col, p, vec2(600.0, 325.0), 60.0, 680.0, 12.0, t * 0.18,
        vec3(0.455, 1.0, 0.851), vec3(0.608, 0.431, 1.0), (0.12 + reveal * 0.14) * vis);

    // Dual-layer classic Pokémon encounter manga focus speedlines
    col = addFocusSpeedlines(col, p, vec2(600.0, 325.0), t, 56.0, 290.0 - reveal * 45.0,
        vec3(0.847, 1.0, 0.957), (0.22 + reveal * 0.28) * vis, 42.0);
    col = addFocusSpeedlines(col, p, vec2(600.0, 325.0), t * 1.3, 30.0, 340.0,
        vec3(0.651, 0.490, 1.0), 0.22 * vis, 99.0);

    // Backlight halo behind legendary
    vec3 haloCol = mix(vec3(0.659, 0.431, 1.0), vec3(0.412, 1.0, 0.878), reveal);
    col = addRadialGlow(col, p, vec2(600.0, 330.0), 290.0, 1.0, haloCol, 0.45 * vis);

    // Ground psychic shadow + subtle ripple beneath legendary
    float shadow = ellipseFill(p, vec2(600.0, 492.0), vec2(165.0, 28.0));
    col = blendOver(col, vec3(0.016, 0.012, 0.059), shadow * 0.65 * vis);
    float ring = ellipseStroke(p, vec2(600.0, 492.0), vec2(185.0 + sin(t * 5.0) * 8.0, 32.0), 0.0, 2.4);
    col = blendOver(col, vec3(0.431, 1.0, 0.875), ring * 0.55 * vis);

    return col;
}

/* ==========================================================================
 * 03. BADGE GET! — BDSP / Sword & Shield Ceremonial Gym Hall Fanfare
 * ========================================================================== */
vec3 sceneBadge(vec2 p, float t) {
    float enter = easeOut3(t / 0.55);
    float vis = enter * (1.0 - sm(4.53, 5.20, t));

    float r = length(p - vec2(600.0, 311.0));
    float u = clamp((r - 20.0) / 720.0, 0.0, 1.0);
    vec3 c0 = vec3(0.310, 0.231, 0.086); // #4f3b16
    vec3 c1 = vec3(0.118, 0.173, 0.361); // #1e2c5c
    vec3 c2 = vec3(0.051, 0.094, 0.231); // #0d183b
    vec3 c3 = vec3(0.027, 0.051, 0.141); // #070d24
    vec3 col = u < 0.36
        ? mix(c0, c1, u / 0.36)
        : (u < 0.75 ? mix(c1, c2, (u - 0.36) / 0.39) : mix(c2, c3, (u - 0.75) / 0.25));

    // Subtle royal velvet diagonal diamond lattice
    float slope = 360.0 / 675.0;
    float d1 = abs(mod(p.x - p.y * slope + 750.0, 75.0) - 37.5);
    float d2 = abs(mod(p.x + p.y * slope + 750.0, 75.0) - 37.5);
    float lattice = max(1.0 - smoothstep(0.5, 1.8, d1), 1.0 - smoothstep(0.5, 1.8, d2));
    col = blendOver(col, vec3(1.0, 0.875, 0.522), lattice * 0.065 * vis);

    // Dual counter-rotating BDSP/SwSh golden sunburst rays
    col = addSunRays(col, p, vec2(600.0, 311.0), 30.0, 740.0, 16.0, t * 0.22,
        vec3(1.0, 0.898, 0.510), vec3(1.0, 0.678, 0.259), 0.36 * vis);
    col = addSunRays(col, p, vec2(600.0, 311.0), 50.0, 560.0, 8.0, -t * 0.14,
        vec3(1.0, 1.0, 1.0), vec3(1.0, 0.827, 0.400), 0.18 * vis);

    // Warm central sun radiance
    col = addRadialGlow(col, p, vec2(600.0, 311.0), 285.0 * max(enter, 0.05), 1.0,
        vec3(1.0, 0.898, 0.549), 0.55 * vis);

    return col;
}

/* ==========================================================================
 * 04. MEGA EVOLUTION — XY / ORAS / Legends Z-A Starlit Prismatic Arena
 * ========================================================================== */
vec3 sceneMega(vec2 p, float t) {
    float vis = 1.0 - sm(5.04, 5.60, t);
    float postReveal = sm(2.00, 2.32, t);

    float r = length(p - vec2(600.0, 320.0));
    float u = clamp((r - 30.0) / 730.0, 0.0, 1.0);
    vec3 c0 = mix(vec3(0.141, 0.063, 0.278), vec3(0.231, 0.082, 0.400), postReveal);
    vec3 c1 = vec3(0.090, 0.043, 0.200);
    vec3 c2 = vec3(0.024, 0.016, 0.071);
    vec3 col = u < 0.48
        ? mix(c0, c1, u / 0.48)
        : mix(c1, c2, (u - 0.48) / 0.52);

    // Crisp twinkling multi-color starfield
    vec2 cell = floor(p / 46.0);
    vec2 local = fract(p / 46.0);
    float h = hash21(cell);
    if (h > 0.62) {
        vec2 sp = vec2(hash21(cell + 17.3), hash21(cell + 43.1)) * 0.72 + 0.14;
        float dist = length((local - sp) * 46.0);
        float sz = (h > 0.88) ? 2.2 : 1.4;
        float star = 1.0 - smoothstep(sz * 0.35, sz + 0.8, dist);
        float tw = 0.25 + 0.55 * abs(sin(t * (1.5 + h * 3.0) + h * 25.0));
        vec3 sc = (h > 0.86) ? vec3(0.66, 0.965, 1.0) : ((h > 0.74) ? vec3(1.0, 0.77, 0.965) : vec3(1.0));
        col += sc * (star * tw * 0.75 * vis);
    }

    // Prismatic aurora rays after cocoon burst
    if (postReveal > 0.01) {
        col = addSunRays(col, p, vec2(600.0, 330.0), 45.0, 760.0, 18.0, t * 0.28,
            vec3(1.0, 0.451, 0.898), vec3(0.329, 0.957, 1.0), 0.26 * postReveal * vis);
        col = addSunRays(col, p, vec2(600.0, 330.0), 80.0, 650.0, 12.0, -t * 0.20,
            vec3(1.0, 0.910, 0.420), vec3(0.529, 1.0, 0.620), 0.18 * postReveal * vis);
    }

    // Luminous rainbow stage platform floor at (600, 492)
    float platFill = ellipseFill(p, vec2(600.0, 492.0), vec2(185.0, 30.0));
    col = blendOver(col, vec3(0.027, 0.016, 0.078), platFill * 0.72 * vis);

    float platRing = ellipseStroke(p, vec2(600.0, 492.0), vec2(185.0, 30.0), 0.0, 3.6);
    float rx = clamp((p.x - 400.0) / 400.0, 0.0, 1.0);
    vec3 rCol = rx < 0.35
        ? mix(vec3(1.0, 0.392, 0.847), vec3(1.0, 0.910, 0.400), rx / 0.35)
        : (rx < 0.68
            ? mix(vec3(1.0, 0.910, 0.400), vec3(0.333, 0.965, 1.0), (rx - 0.35) / 0.33)
            : mix(vec3(0.333, 0.965, 1.0), vec3(0.753, 0.478, 1.0), (rx - 0.68) / 0.32));
    col = blendOver(col, rCol, platRing * 0.88 * vis);

    float outerRing = ellipseStroke(p, vec2(600.0, 492.0), vec2(232.0, 40.0), 0.0, 2.0);
    col = blendOver(col, vec3(1.0, 0.533, 0.937), outerRing * 0.28 * vis);

    return col;
}

/* ==========================================================================
 * 05. DYNAMAX / GIGANTAMAX — Sword/Shield Galar Crimson Storm & Power Spot
 * ========================================================================== */
vec3 sceneDynamax(vec2 p, float t, float isGmax) {
    float vis = 1.0 - sm(5.04, 5.60, t);
    float grow = easeOut3((t - 2.02) / 0.65);
    float skyRise = easeOut3(t / 0.65);

    // 4-stop Galar Storm Sky vertical gradient
    float v = clamp(p.y / 675.0, 0.0, 1.0);
    vec3 s0 = vec3(0.071, 0.012, 0.055); // #12030e
    vec3 s1 = vec3(0.227, 0.024, 0.141); // #3a0624
    vec3 s2 = vec3(0.490, 0.039, 0.235); // #7d0a3c
    vec3 s3 = vec3(0.102, 0.016, 0.063); // #1a0410
    vec3 col = v < 0.32
        ? mix(s0, s1, v / 0.32)
        : (v < 0.64 ? mix(s1, s2, (v - 0.32) / 0.32) : mix(s2, s3, (v - 0.64) / 0.36));

    // 4 Giant Galar Stadium Angled Searchlights sweeping the sky
    for (int i = 0; i < 4; i++) {
        float fi = float(i);
        float isRight = step(2.0, fi);
        float baseX = mix(110.0 + fi * 110.0, 1090.0 - (fi - 2.0) * 110.0, isRight);
        float sway = sin(t * (0.9 + fi * 0.25) + fi * 2.0) * 140.0;
        float topX = mix(480.0, 720.0, isRight) + sway;
        float fracY = 1.0 - v; // 0 at bottom, 1 at top
        float centerX = mix(baseX, topX, fracY);
        float halfW = mix(28.0, 95.0, fracY);
        float beam = 1.0 - smoothstep(halfW * 0.65, halfW + 8.0, abs(p.x - centerX));
        col += vec3(1.0, 0.302, 0.580) * (beam * (1.0 - fracY) * 0.24 * vis);
    }

    // Towering Max Raid Sky Energy Pillar roaring up from Power Spot
    if (p.y <= 520.0) {
        float beamW = mix(70.0, mix(185.0, 240.0, isGmax), grow) + sin(t * 14.0) * 10.0;
        float dx = abs(p.x - 600.0) / max(beamW, 1.0);
        if (dx < 1.0) {
            float fadeY = 1.0 - smoothstep(475.0, 520.0, p.y);
            float core = exp(-dx * dx * 7.5);
            float sheath = (1.0 - smoothstep(0.18, 1.0, dx)) * 0.45;
            vec3 pCol = mix(vec3(1.0, 0.122, 0.459), vec3(1.0, 0.769, 0.875), core);
            col += pCol * ((core * 0.72 + sheath) * (0.55 + grow * 0.35) * fadeY * vis);
        }
    }

    // Gigantamax Exclusive: Volumetric Crimson X-Cross Pressure Aura
    if (isGmax > 0.5 && grow > 0.01) {
        float dA = sdSegment(p, vec2(210.0, 40.0), vec2(990.0, 600.0));
        float dB = sdSegment(p, vec2(990.0, 40.0), vec2(210.0, 600.0));
        float dMin = min(dA, dB);
        float radFade = 1.0 - smoothstep(40.0, 540.0, length(p - vec2(600.0, 320.0)));
        float wideX = (1.0 - smoothstep(26.0, 58.0, dMin)) * radFade;
        float coreX = (1.0 - smoothstep(1.5, 4.5, dMin)) * radFade;
        col = blendOver(col, vec3(0.95, 0.16, 0.48), wideX * grow * 0.55 * vis);
        col += vec3(1.0, 0.79, 0.89) * (coreX * grow * 0.52 * vis);
    }

    // Rolling Crimson Storm Cloud Bank across upper horizon
    for (int i = 0; i < 11; i++) {
        float fi = float(i);
        float cx = 60.0 + fi * 112.0 + sin(t * 0.5 + fi) * 18.0;
        float cy = 62.0 + sin(fi * 1.7) * 28.0 - (1.0 - skyRise) * 80.0;
        float rad = 130.0 + hash11(fi) * 55.0;
        vec3 cc = (mod(fi, 2.0) > 0.5) ? vec3(0.769, 0.047, 0.322) : vec3(1.0, 0.180, 0.510);
        col = addRadialGlow(col, p, vec2(cx, cy), rad, 0.55, cc, 0.34 * vis);
    }

    // Perspective Galar Stadium Floor & Glowing Power Spot (y >= 415)
    if (p.y >= 415.0) {
        float fy = clamp((p.y - 415.0) / 260.0, 0.0, 1.0);
        vec3 floorCol = mix(vec3(0.165, 0.020, 0.094), vec3(0.051, 0.008, 0.031), fy);
        col = mix(col, floorCol, smoothstep(415.0, 421.0, p.y));

        // Perspective radiating floor lines
        float denom = mix(42.0, 185.0, (p.y - 415.0) / 300.0);
        float gx = (p.x - 600.0) / max(denom, 1.0);
        if (abs(gx) <= 8.5) {
            float dLine = abs(fract(gx + 0.5) - 0.5) * denom;
            float lineM = 1.0 - smoothstep(0.8, 2.2, dLine);
            col = blendOver(col, vec3(1.0, 0.22, 0.53), lineM * 0.26 * vis);
        }
        // Horizontal receding grid lines: y = 415 + j*j*7.2
        float jVal = sqrt(max((p.y - 415.0) / 7.2, 0.0));
        float dH = abs(fract(jVal + 0.5) - 0.5) * 14.4 * max(jVal, 0.5);
        if (jVal >= 0.6 && jVal <= 6.4) {
            float hLine = 1.0 - smoothstep(0.8, 2.0, dH);
            col = blendOver(col, vec3(1.0, 0.22, 0.53), hLine * 0.22 * vis);
        }

        // Glowing Power Spot concentric rings at (600, 492)
        col = addRadialGlow(col, p, vec2(600.0, 492.0), 260.0, 0.26, vec3(1.0, 0.18, 0.52), (0.55 + grow * 0.35) * vis);
        float spotInner = ellipseStroke(p, vec2(600.0, 492.0), vec2(175.0 + grow * 35.0, 32.0 + grow * 6.0), 0.0, 3.8);
        float spotOuter = ellipseStroke(p, vec2(600.0, 492.0), vec2(235.0 + grow * 45.0, 44.0 + grow * 8.0), 0.0, 2.2);
        col = blendOver(col, vec3(1.0, 0.72, 0.86), spotInner * 0.82 * vis);
        col = blendOver(col, vec3(1.0, 0.25, 0.58), spotOuter * 0.52 * vis);
    }

    return col;
}

/* ==========================================================================
 * 06. Z-POWER — Sun/Moon Alolan Solar Horizon & Super-Aura Speedlines
 * ========================================================================== */
vec3 sceneZMove(vec2 p, float t) {
    float vis = 1.0 - sm(5.04, 5.60, t);
    float post = sm(1.96, 2.22, t);

    float r = length(p - vec2(600.0, 325.0));
    float u = clamp((r - 30.0) / 730.0, 0.0, 1.0);
    vec3 c0 = mix(vec3(0.788, 0.471, 0.086), vec3(1.000, 0.941, 0.600), post);
    vec3 c1 = mix(vec3(0.290, 0.180, 0.063), vec3(0.902, 0.471, 0.063), post);
    vec3 c2 = vec3(0.086, 0.157, 0.349);
    vec3 c3 = vec3(0.031, 0.063, 0.169);
    vec3 col = u < 0.32
        ? mix(c0, c1, u / 0.32)
        : (u < 0.70 ? mix(c1, c2, (u - 0.32) / 0.38) : mix(c2, c3, (u - 0.70) / 0.30));

    // Rotating Alolan Sunburst
    col = addSunRays(col, p, vec2(600.0, 325.0), 50.0, 780.0, 16.0, t * 0.32,
        vec3(1.0, 0.941, 0.486), vec3(1.0, 0.580, 0.102), (0.24 + post * 0.28) * vis);

    // Manga Super-Aura Speedlines after Z-Power burst
    if (post > 0.01) {
        col = addFocusSpeedlines(col, p, vec2(600.0, 325.0), t * 1.4, 64.0, 240.0,
            vec3(1.0, 0.969, 0.741), 0.36 * post * vis, 77.0);
    }

    // Glowing golden arena floor at (600, 492)
    float floorFill = ellipseFill(p, vec2(600.0, 492.0), vec2(190.0, 30.0));
    col = blendOver(col, vec3(0.090, 0.051, 0.008), floorFill * 0.65 * vis);
    float ring1 = ellipseStroke(p, vec2(600.0, 492.0), vec2(190.0, 30.0), 0.0, 3.5);
    float ring2 = ellipseStroke(p, vec2(600.0, 492.0), vec2(245.0, 42.0), 0.0, 2.0);
    col = blendOver(col, vec3(1.0, 0.890, 0.361), ring1 * 0.85 * vis);
    col = blendOver(col, vec3(1.0, 0.616, 0.180), ring2 * 0.40 * vis);

    return col;
}

/* ==========================================================================
 * 07. TERASTALLIZATION — Scarlet/Violet Paldea Crystal Cavern & Dispersion
 * ========================================================================== */
vec3 sceneTera(vec2 p, float t) {
    float vis = 1.0 - sm(5.04, 5.60, t);
    float reveal = sm(1.98, 2.34, t);

    float r = length(p - vec2(600.0, 290.0));
    float u = clamp((r - 20.0) / 740.0, 0.0, 1.0);
    vec3 c0 = mix(vec3(0.086, 0.302, 0.471), vec3(0.137, 0.482, 0.659), reveal);
    vec3 c1 = vec3(0.055, 0.176, 0.361);
    vec3 c2 = vec3(0.031, 0.094, 0.220);
    vec3 c3 = vec3(0.016, 0.039, 0.110);
    vec3 col = u < 0.45
        ? mix(c0, c1, u / 0.45)
        : (u < 0.82 ? mix(c1, c2, (u - 0.45) / 0.37) : mix(c2, c3, (u - 0.82) / 0.18));

    // Translucent Geometric Crystal Facets tiling the cavern background
    for (int i = 0; i < 16; i++) {
        float fi = float(i);
        vec2 c = vec2(hash11(fi * 17.0 + 5.0) * 1200.0, hash11(fi * 23.0 + 11.0) * 675.0);
        float rad = 90.0 + hash11(fi * 7.0) * 130.0;
        float rot = hash11(fi * 13.0) * TAU + t * 0.04 * (mod(fi, 2.0) > 0.5 ? 1.0 : -1.0);
        vec2 q = rot2(p - c, -rot);
        float d = abs(q.x) / rad + abs(q.y) / (rad * 0.72);
        if (d < 1.04) {
            float fillM = 1.0 - smoothstep(0.98, 1.01, d);
            float edgeM = (1.0 - smoothstep(0.0, 0.032, abs(d - 1.0)));
            float m3 = mod(fi, 3.0);
            vec3 fc = (m3 < 0.5) ? vec3(0.494, 0.988, 1.0)
                : ((m3 < 1.5) ? vec3(0.831, 0.639, 1.0) : vec3(1.0, 0.722, 0.925));
            col = blendOver(col, fc, fillM * 0.065 * vis);
            col = blendOver(col, vec3(0.91, 1.0, 1.0), edgeM * 0.08 * vis);
        }
    }

    // Prismatic Light Pillar & 6 Rainbow Dispersion Beams after reveal
    if (reveal > 0.01 && p.y <= 535.0) {
        vec3 beamCols[6];
        beamCols[0] = vec3(0.494, 0.988, 1.000);
        beamCols[1] = vec3(0.596, 0.706, 1.000);
        beamCols[2] = vec3(0.878, 0.639, 1.000);
        beamCols[3] = vec3(1.000, 0.651, 0.902);
        beamCols[4] = vec3(1.000, 0.949, 0.612);
        beamCols[5] = vec3(0.510, 1.000, 0.831);

        float fy = clamp(p.y / 525.0, 0.0, 1.0);
        float yProfile = smoothstep(0.0, 0.30, fy) * (1.0 - smoothstep(0.70, 1.0, fy));
        for (int i = 0; i < 6; i++) {
            float fi = float(i);
            float topX = 535.0 + fi * 26.0;
            float botX = 270.0 + fi * 130.0;
            float centerX = mix(topX, botX, fy);
            float halfW = mix(18.0, 60.0, fy);
            float bm = 1.0 - smoothstep(halfW * 0.55, halfW + 8.0, abs(p.x - centerX));
            col += beamCols[i] * (bm * yProfile * 0.32 * reveal * vis);
        }

        col = addSunRays(col, p, vec2(600.0, 290.0), 40.0, 680.0, 12.0, t * 0.16,
            vec3(0.620, 1.0, 0.973), vec3(0.875, 0.710, 1.0), 0.22 * reveal * vis);
    }

    return col;
}


/* ==========================================================================
 * 08. HALL OF FAME — Mainline Sanctuary Dome, Marble Floor & Type-Tinted Rays
 * Extra encoding:
 *   Extra < -1.5 : Act 3 Grand Finale (champagne gold cathedral + 20 extra rays)
 *   Extra < -0.5 : Act 1 Sanctuary Opening (royal sapphire-gold)
 *   Extra >= 0.0 : Act 2 Solo Spotlight, Extra = primary elemental type hue [0..1)
 * ========================================================================== */
vec3 hofHueToRgb(float h) {
    vec3 k = clamp(abs(mod(h * 6.0 + vec3(0.0, 4.0, 2.0), 6.0) - 3.0) - 1.0, 0.0, 1.0);
    return mix(vec3(0.32), k, 0.85);
}

vec3 sceneHallOfFame(vec2 p, float t, float extra) {
    bool isFinale = extra < -1.5;
    bool isOpen = extra < -0.5 && !isFinale;
    float intensity = isFinale ? 1.25 : (isOpen ? 1.05 : 0.95);

    vec3 accent = isFinale ? vec3(1.0, 0.855, 0.420)
        : (isOpen ? vec3(1.0, 0.855, 0.447) : mix(hofHueToRgb(fract(extra)), vec3(1.0), 0.16));
    vec3 tintCenter = isFinale ? vec3(0.106, 0.220, 0.486)
        : (isOpen ? vec3(0.090, 0.204, 0.451) : mix(vec3(0.082, 0.165, 0.380), accent * 0.38, 0.55));

    // Deep celestial cathedral radial gradient
    float r = length(p - vec2(600.0, 230.0));
    float u = clamp((r - 30.0) / 790.0, 0.0, 1.0);
    vec3 c1 = vec3(0.051, 0.102, 0.259);
    vec3 c2 = vec3(0.027, 0.051, 0.141);
    vec3 c3 = vec3(0.016, 0.027, 0.078);
    vec3 col = u < 0.46
        ? mix(tintCenter, c1, u / 0.46)
        : (u < 0.84 ? mix(c1, c2, (u - 0.46) / 0.38) : mix(c2, c3, (u - 0.84) / 0.16));

    // Warm champagne zenith glow & elemental center glow
    col = addRadialGlow(col, p, vec2(600.0, 120.0), 540.0, 0.55, vec3(1.0, 0.847, 0.478), 0.16 * intensity);
    col = addRadialGlow(col, p, vec2(600.0, 340.0), 480.0, 0.72, accent, 0.15 * intensity);

    // Cathedral dome rotating sunburst rays
    col = addSunRays(col, p, vec2(600.0, 195.0), 24.0, 880.0, 16.0, t * 0.055,
        vec3(1.0, 0.898, 0.612), vec3(1.0, 0.965, 0.839), 0.16 * intensity);
    col = addSunRays(col, p, vec2(600.0, 195.0), 18.0, 740.0, 8.0, -t * 0.035 + 0.2,
        accent, vec3(1.0, 0.886, 0.541), 0.11 * intensity);

    if (isFinale) {
        col = addSunRays(col, p, vec2(600.0, 290.0), 30.0, 940.0, 20.0, t * 0.065,
            vec3(1.0, 0.906, 0.620), vec3(0.455, 0.863, 1.0), 0.20);
    }

    // Twin marble-gold vertical sanctuary pillars on far left & right
    for (int s = 0; s < 2; s++) {
        float side = s == 0 ? -1.0 : 1.0;
        float px = 600.0 + side * 525.0;
        float dCol = abs(p.x - px);
        float glowBand = clamp(1.0 - dCol / 36.0, 0.0, 1.0);
        col = blendOver(col, vec3(1.0, 0.878, 0.549), glowBand * 0.12 * intensity);
        float edgeX = px - side * 14.0;
        float edgeLine = 1.0 - smoothstep(0.6, 1.8, abs(p.x - edgeX));
        col = blendOver(col, vec3(1.0, 0.902, 0.620), edgeLine * 0.18 * intensity);
    }

    // Perspective Sanctuary Marble Floor (y: 448..675)
    float floorTop = 448.0;
    if (p.y >= floorTop) {
        float fy = clamp((p.y - floorTop) / (675.0 - floorTop), 0.0, 1.0);
        vec3 floorCol = fy < 0.28
            ? mix(vec3(0.071, 0.133, 0.306), vec3(0.102, 0.180, 0.384), fy / 0.28)
            : mix(vec3(0.102, 0.180, 0.384), vec3(0.031, 0.055, 0.133), (fy - 0.28) / 0.72);
        float floorAlpha = fy < 0.28 ? mix(0.15, 0.62, fy / 0.28) : mix(0.62, 0.94, (fy - 0.28) / 0.72);
        col = blendOver(col, floorCol, floorAlpha);

        // Perspective radiating gold floor lines
        float lineMask = 0.0;
        for (int i = -7; i <= 7; i++) {
            float fi = float(i);
            float dSeg = sdSegment(p, vec2(600.0 + fi * 38.0, floorTop), vec2(600.0 + fi * 165.0, 695.0));
            lineMask = max(lineMask, 1.0 - smoothstep(0.55, 1.55, dSeg));
        }
        col = blendOver(col, vec3(1.0, 0.855, 0.502), lineMask * 0.14 * intensity);

        // Horizontal depth floor stripes
        for (int rIdx = 0; rIdx < 5; rIdx++) {
            float fr = float(rIdx);
            float ry = floorTop + pow((fr + 0.4) / 5.0, 1.55) * (675.0 - floorTop);
            float hMask = 1.0 - smoothstep(0.45, 1.35, abs(p.y - ry));
            col = blendOver(col, vec3(1.0, 0.871, 0.541), hMask * (0.08 + fr * 0.03) * intensity);
        }
    }

    // Subtle rising celestial stardust motes
    for (int i = 0; i < 24; i++) {
        float fi = float(i);
        float sx = hash11(fi * 19.0 + 5.0) * 1200.0;
        float sy = mod(hash11(fi * 31.0 + 3.0) * 675.0 - t * (16.0 + hash11(fi * 7.0) * 28.0) + 6750.0, 675.0);
        float tw = 0.35 + 0.65 * sin(t * (2.6 + hash11(fi * 11.0) * 3.0) + fi);
        float sz = 1.8 + hash11(fi * 13.0) * 3.2;
        float dDot = length(p - vec2(sx, sy));
        float mDot = 1.0 - smoothstep(sz * 0.4, sz * 1.4, dDot);
        vec3 dotCol = mod(fi, 3.0) < 0.5 ? vec3(1.0, 0.910, 0.620) : vec3(0.667, 0.878, 1.0);
        col += dotCol * (mDot * tw * 0.48 * intensity);
    }

    return col;
}

void main() {
    vec2 p = texCoord0 * VIEW;
    vec3 col;
    if (SceneId < 0.5) {
        col = sceneTrainer(p, Time);
    } else if (SceneId < 1.5) {
        col = sceneWild(p, Time);
    } else if (SceneId < 2.5) {
        col = sceneBadge(p, Time);
    } else if (SceneId < 3.5) {
        col = sceneMega(p, Time);
    } else if (SceneId < 4.5) {
        col = sceneDynamax(p, Time, Extra);
    } else if (SceneId < 5.5) {
        col = sceneZMove(p, Time);
    } else if (SceneId < 6.5) {
        col = sceneTera(p, Time);
    } else {
        col = sceneHallOfFame(p, Time, Extra);
    }
    fragColor = vec4(clamp(col, 0.0, 1.0), clamp(Opacity, 0.0, 1.0));
}
