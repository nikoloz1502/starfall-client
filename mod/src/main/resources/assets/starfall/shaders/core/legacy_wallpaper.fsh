#version 330

#moj_import <minecraft:dynamictransforms.glsl>

// Starfall animated menu wallpaper.
// ColorModulator: x = time, y = style, z = aspect ratio, w = accent mix (0/1)
// ModelOffset: accent colour

in vec2 uv;
vec2 sampleUv;

out vec4 fragColor;

float hash12(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

float noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash12(i), hash12(i + vec2(1, 0)), f.x), mix(hash12(i + vec2(0, 1)), hash12(i + vec2(1, 1)), f.x), f.y);
}

float fbm(vec2 p) {
    float v = 0.0;
    float a = 0.5;
    for (int i = 0; i < 5; i++) {
        v += a * noise(p);
        p = p * 2.02 + vec2(3.1, 1.7);
        a *= 0.5;
    }
    return v;
}

vec3 hsv2rgb(vec3 c) {
    vec3 p = abs(fract(c.xxx + vec3(0.0, 2.0 / 3.0, 1.0 / 3.0)) * 6.0 - 3.0);
    return c.z * mix(vec3(1.0), clamp(p - 1.0, 0.0, 1.0), c.y);
}

float starLayer(vec2 p, float t, float scale, float density) {
    vec2 g = p * scale;
    vec2 id = floor(g);
    float h = hash12(id);
    if (h > density) return 0.0;
    vec2 c = id + 0.5 + (vec2(hash12(id + 3.7), hash12(id + 8.1)) - 0.5) * 0.7;
    float d = length(g - c);
    float tw = 0.5 + 0.5 * sin(t * (1.0 + h * 30.0) + h * 70.0);
    return (1.0 - smoothstep(0.0, 0.12, d)) * tw;
}

vec3 stars(vec2 p, float t) {
    vec3 bg = mix(vec3(0.01, 0.015, 0.04), vec3(0.06, 0.04, 0.12), sampleUv.y);
    bg += vec3(0.12, 0.05, 0.2) * smoothstep(0.45, 0.9, fbm(p * 1.5 + vec2(t * 0.01, 0.0))) * 0.6;
    float s = starLayer(p + vec2(t * 0.004, 0.0), t, 60.0, 0.05) + starLayer(p + vec2(t * 0.008, 0.0), t, 30.0, 0.04) * 1.3;
    return bg + s * vec3(0.95, 0.95, 1.0);
}

vec3 aurora(vec2 p, float t) {
    vec3 c = mix(vec3(0.0, 0.02, 0.05), vec3(0.01, 0.05, 0.1), sampleUv.y);
    for (int i = 0; i < 4; i++) {
        float fi = float(i);
        float y = 0.55 + fi * 0.08 + (fbm(vec2(p.x * 0.8 + fi * 2.0, t * 0.05 + fi)) - 0.5) * 0.35;
        float band = exp(-abs(sampleUv.y - y) * (sampleUv.y > y ? 9.0 : 30.0));
        float streak = 0.4 + 0.6 * fbm(vec2(p.x * 6.0 + fi * 3.0, t * 0.2));
        vec3 col = mix(vec3(0.1, 1.0, 0.55), vec3(0.6, 0.3, 1.0), fi / 3.0);
        c += col * band * streak * 0.55;
    }
    c += starLayer(p, t, 50.0, 0.04) * 0.7;
    return c;
}

vec3 nebula(vec2 p, float t) {
    float n1 = fbm(p * 1.6 + vec2(t * 0.02, -t * 0.01));
    float n2 = fbm(p * 2.4 - vec2(0.0, t * 0.015) + n1 * 1.4);
    vec3 c = mix(vec3(0.02, 0.01, 0.06), vec3(0.45, 0.08, 0.55), smoothstep(0.35, 0.85, n2));
    c = mix(c, vec3(0.08, 0.42, 0.8), smoothstep(0.55, 0.95, n1) * 0.7);
    c += starLayer(p, t, 70.0, 0.06) * 0.9 + starLayer(p, t, 25.0, 0.03);
    return c;
}

vec3 waves(vec2 p, float t) {
    vec3 c = vec3(0.02, 0.02, 0.05);
    for (int i = 0; i < 6; i++) {
        float fi = float(i);
        float y = 0.2 + fi * 0.12 + sin(p.x * (2.0 + fi * 0.5) + t * (0.4 + fi * 0.1) + fi) * 0.05;
        float d = abs(sampleUv.y - y);
        vec3 col = hsv2rgb(vec3(fract(0.6 + fi * 0.07 + t * 0.02), 0.7, 1.0));
        c += col * (exp(-d * 120.0) * 0.9 + exp(-d * 18.0) * 0.12);
    }
    return c;
}

vec3 sunset(vec2 p, float t) {
    vec3 c = mix(vec3(1.0, 0.55, 0.25), vec3(0.85, 0.3, 0.45), smoothstep(0.0, 0.45, sampleUv.y));
    c = mix(c, vec3(0.12, 0.08, 0.32), smoothstep(0.4, 1.0, sampleUv.y));
    float sun = smoothstep(0.17, 0.15, length(vec2(p.x, sampleUv.y - 0.25)));
    c = mix(c, vec3(1.0, 0.85, 0.55), sun * (0.6 + 0.4 * step(0.0, sin(sampleUv.y * 80.0 - t))));
    float clouds = smoothstep(0.5, 0.8, fbm(vec2(p.x * 2.0 + t * 0.03, sampleUv.y * 6.0)));
    c = mix(c, vec3(1.0, 0.75, 0.7), clouds * 0.35 * smoothstep(0.3, 0.7, sampleUv.y));
    return c;
}

vec3 starfall(vec2 p, float t) {
    vec3 c = stars(p, t) * 0.9;
    for (int i = 0; i < 7; i++) {
        float fi = float(i);
        float period = 2.0 + fi * 0.6;
        float tt = t + fi * 1.3;
        float cyc = floor(tt / period);
        float prog = fract(tt / period) * period / 1.2;
        if (prog > 1.0) continue;
        vec2 start = vec2(hash12(vec2(cyc, fi)) * 1.6 - 0.3, 0.75 + hash12(vec2(fi, cyc)) * 0.3);
        start.x *= ColorModulator.z;
        vec2 dir = normalize(vec2(-0.8, -0.55));
        vec2 head = start + dir * prog * 0.8;
        vec2 tail = head - dir * 0.25 * min(prog * 3.0, 1.0);
        vec2 q = vec2(p.x + 0.5 * ColorModulator.z, sampleUv.y);
        vec2 ba = head - tail;
        float h = clamp(dot(q - tail, ba) / dot(ba, ba), 0.0, 1.0);
        float d = length(q - tail - ba * h);
        float fade = smoothstep(0.0, 0.1, prog) * (1.0 - smoothstep(0.8, 1.0, prog));
        c += vec3(0.85, 0.9, 1.0) * (exp(-d * 500.0) + exp(-d * 90.0) * 0.2) * h * h * fade * 1.6;
    }
    return c;
}


// ---------------------------------------------------------------- themed wallpapers

float circle(vec2 q, vec2 c, float r) {
    return length(q - c) - r;
}

vec3 aero(vec2 p, float t) {
    // Frutiger Aero: glossy sky, soft sun glow, green hills, rising bubbles
    vec3 c = mix(vec3(0.75, 0.93, 1.0), vec3(0.12, 0.55, 0.95), smoothstep(0.1, 1.0, sampleUv.y));
    c += vec3(1.0, 0.98, 0.85) * exp(-length(vec2(p.x + 0.35 * ColorModulator.z, sampleUv.y - 0.85)) * 3.0) * 0.6;
    float clouds = smoothstep(0.55, 0.8, fbm(vec2(p.x * 1.5 + t * 0.02, sampleUv.y * 3.0)));
    c = mix(c, vec3(1.0), clouds * 0.55 * smoothstep(0.35, 0.8, sampleUv.y));
    float hill1 = 0.22 + sin(p.x * 2.2 + 0.6) * 0.05 + sin(p.x * 5.0) * 0.015;
    float hill2 = 0.14 + sin(p.x * 1.6 + 2.0) * 0.06;
    if (sampleUv.y < hill1) c = mix(vec3(0.45, 0.85, 0.25), vec3(0.2, 0.6, 0.15), (hill1 - sampleUv.y) * 4.0);
    if (sampleUv.y < hill2) c = mix(vec3(0.35, 0.78, 0.2), vec3(0.12, 0.45, 0.1), (hill2 - sampleUv.y) * 4.0);
    c += vec3(1.0) * smoothstep(0.012, 0.0, abs(sampleUv.y - hill1)) * 0.25;
    vec2 q = vec2(p.x, sampleUv.y);
    for (int i = 0; i < 14; i++) {
        float fi = float(i);
        float r = 0.025 + hash12(vec2(fi, 1.0)) * 0.05;
        float speed = 0.03 + hash12(vec2(fi, 2.0)) * 0.05;
        vec2 ctr = vec2((hash12(vec2(fi, 3.0)) - 0.5) * ColorModulator.z + sin(t * 0.5 + fi) * 0.03, fract(hash12(vec2(fi, 4.0)) + t * speed) * 1.3 - 0.15);
        float d = circle(q, ctr, r);
        float rim = smoothstep(0.006, 0.0, abs(d)) * 0.7 + smoothstep(0.0, -r, d) * 0.08;
        float shine = smoothstep(r * 0.45, 0.0, length(q - ctr - vec2(-r * 0.35, r * 0.4)));
        c += vec3(0.85, 0.97, 1.0) * (rim + shine * 0.8);
    }
    return c;
}

vec3 dreamcore(vec2 p, float t) {
    // Dreamcore: an overexposed summer sky with big lit cumulus clouds over a bright grass field and a hazy horizon
    vec3 c = mix(vec3(1.0), vec3(0.76, 0.89, 1.0), smoothstep(0.22, 0.5, sampleUv.y));
    c = mix(c, vec3(0.42, 0.68, 1.0), smoothstep(0.48, 1.0, sampleUv.y));
    vec2 q = vec2(p.x * 1.2 + t * 0.008, sampleUv.y * 2.1);
    float n = fbm(q);
    float cloud = smoothstep(0.5, 0.6, n) * smoothstep(0.36, 0.62, sampleUv.y);
    float lit = smoothstep(0.45, 0.8, fbm(q + vec2(0.0, 0.06)));
    c = mix(c, mix(vec3(0.82, 0.87, 0.96), vec3(1.0), lit), cloud);
    float hz = 0.3;
    if (sampleUv.y < hz) {
        vec3 g = mix(vec3(0.34, 0.64, 0.27), vec3(0.74, 0.92, 0.56), sampleUv.y / hz);
        g += (hash12(floor(vec2(p.x * 260.0, sampleUv.y * 180.0))) - 0.5) * 0.07;
        float blade = step(0.86, hash12(floor(vec2(p.x * 140.0, sampleUv.y * 40.0 + sin(t + p.x * 20.0) * 0.3))));
        g = mix(g, vec3(0.86, 1.0, 0.72), blade * 0.25);
        c = g;
    }
    c = mix(c, vec3(1.0), exp(-abs(sampleUv.y - hz) * 35.0) * 0.85);
    return c;
}

vec3 weirdcore(vec2 p, float t) {
    // Weirdcore: a washed-out, low-quality photo of an empty field with power lines running to the horizon
    vec2 grid = vec2(150.0 * ColorModulator.z, 150.0);
    vec2 px = floor(sampleUv * grid) / grid;
    vec2 pp = vec2((px.x - 0.5) * ColorModulator.z, px.y);
    vec3 c = mix(vec3(0.93, 0.94, 0.9), vec3(0.62, 0.72, 0.79), smoothstep(0.3, 1.0, px.y));
    c = mix(c, vec3(0.96), smoothstep(0.55, 0.75, fbm(vec2(pp.x * 2.0 + t * 0.006, px.y * 5.0))) * 0.45 * step(0.4, px.y));
    float hz = 0.38;
    if (px.y < hz) c = mix(vec3(0.43, 0.54, 0.27), vec3(0.66, 0.71, 0.48), px.y / hz);
    if (abs(px.y - hz) < 0.004) c = vec3(0.5, 0.56, 0.42);
    // a lone tree
    vec2 tr = vec2(-0.38 * ColorModulator.z, hz);
    if (abs(pp.x - tr.x) < 0.004 && pp.y > hz && pp.y < hz + 0.06) c = vec3(0.3, 0.33, 0.24);
    if (length((pp - tr - vec2(0.0, 0.07)) * vec2(1.0, 1.2)) < 0.035) c = vec3(0.3, 0.36, 0.24);
    // power poles shrinking towards the vanishing point, wires sagging between them
    float vx = 0.3 * ColorModulator.z;
    float prevX = 0.0, prevTop = 0.0;
    for (int i = 0; i < 7; i++) {
        float f = pow(0.62, float(i));
        float x = vx - 0.55 * ColorModulator.z * f;
        float bottom = hz - 0.33 * f;
        float top = bottom + 0.62 * f;
        if (abs(pp.x - x) < 0.0045 * f + 0.0007 && pp.y > bottom && pp.y < top) c = vec3(0.22, 0.19, 0.15);
        if (abs(pp.y - (top - 0.03 * f)) < 0.003 * f + 0.0005 && abs(pp.x - x) < 0.035 * f) c = vec3(0.22, 0.19, 0.15);
        if (i > 0) {
            for (int k = -1; k <= 1; k += 2) {
                float ox = float(k) * 0.03;
                float x0 = prevX + ox * pow(0.62, float(i - 1)), x1 = x + ox * f;
                float u = (pp.x - x0) / (x1 - x0);
                if (u > 0.0 && u < 1.0) {
                    float y = mix(prevTop, top - 0.03 * f, u) - 0.02 * pow(0.62, float(i - 1)) * sin(3.14159 * u);
                    if (abs(pp.y - y) < 0.0016) c = vec3(0.18, 0.16, 0.14);
                }
            }
        }
        prevX = x;
        prevTop = top - 0.03 * f;
    }
    c += (hash12(floor(sampleUv * 420.0) + floor(t * 12.0)) - 0.5) * 0.1;
    c *= 0.93 + 0.07 * sin(sampleUv.y * 620.0);
    return c;
}

vec3 mcweirdcore(vec2 p, float t) {
    // Minecraft weirdcore: an empty blocky landscape under a too-still sky, square sun, fog and grain
    float res = 96.0;
    vec2 grid = vec2(res * ColorModulator.z, res);
    vec2 px = floor(sampleUv * grid) / grid;
    vec2 pp = vec2((px.x - 0.5) * ColorModulator.z, px.y - 0.5);
    vec3 c = mix(vec3(0.72, 0.8, 0.92), vec3(0.36, 0.5, 0.78), px.y);
    vec2 sun = vec2(0.35 * ColorModulator.z, 0.32 + sin(t * 0.02) * 0.02);
    if (max(abs(pp.x - sun.x), abs(pp.y - sun.y)) < 0.06) c = vec3(1.0, 0.98, 0.8);
    float column = floor(pp.x * 18.0);
    float ground = 0.34 + floor(noise(vec2(column * 0.35, 1.0)) * 4.0) / 40.0;
    float far = 0.42 + floor(noise(vec2(column * 0.2 + 9.0, 3.0)) * 5.0) / 50.0;
    if (px.y < far) c = mix(c, vec3(0.45, 0.6, 0.5), 0.55);
    if (px.y < ground) {
        c = px.y > ground - 3.0 / res ? vec3(0.38, 0.62, 0.25) : vec3(0.47, 0.33, 0.22);
        c *= 0.85 + 0.15 * hash12(floor(sampleUv * grid / 2.0));
    }
    c = mix(c, vec3(0.8, 0.84, 0.9), smoothstep(0.5, 0.0, abs(px.y - ground)) * 0.35);
    c += (hash12(floor(sampleUv * 300.0) + floor(t * 10.0)) - 0.5) * 0.08;
    return c;
}

vec3 garlandColor(float fi) {
    float k = fi - 4.0 * floor(fi / 4.0);
    if (k < 1.0) return vec3(1.0, 0.2, 0.2);
    if (k < 2.0) return vec3(0.2, 1.0, 0.3);
    if (k < 3.0) return vec3(1.0, 0.85, 0.2);
    return vec3(0.3, 0.5, 1.0);
}

vec3 newyear(vec2 p, float t) {
    // New Year night: deep sky, a soft aurora, stars, a big moon, fireworks, snowy mountains and pine-covered hills
    vec2 q = vec2(p.x, sampleUv.y);
    vec3 c = mix(vec3(0.2, 0.33, 0.56), vec3(0.02, 0.04, 0.13), smoothstep(0.1, 1.0, sampleUv.y));
    float aur = exp(-abs(sampleUv.y - 0.78 - sin(p.x * 2.5 + t * 0.2) * 0.04) * 18.0) * (0.5 + 0.5 * fbm(vec2(p.x * 3.0, t * 0.15)));
    c += vec3(0.15, 0.75, 0.5) * aur * 0.35;
    c += starLayer(p, t, 60.0, 0.05) * 0.8 * smoothstep(0.4, 0.8, sampleUv.y);
    vec2 mc = vec2(-0.3 * ColorModulator.z, 0.8);
    float md = length(q - mc);
    c += vec3(0.75, 0.82, 1.0) * exp(-md * 9.0) * 0.25;
    c = mix(c, mix(vec3(0.97, 0.98, 1.0), vec3(0.78, 0.83, 0.92), smoothstep(0.4, 0.8, fbm(q * 40.0))), smoothstep(0.062, 0.058, md));
    for (int i = 0; i < 3; i++) {
        float fi = float(i);
        float cyc = floor((t + fi * 2.1) / 4.5);
        float prog = fract((t + fi * 2.1) / 4.5);
        vec2 ctr = vec2((hash12(vec2(cyc, fi)) - 0.2) * ColorModulator.z * 0.6, 0.62 + hash12(vec2(fi, cyc)) * 0.25);
        vec3 col = hsv2rgb(vec3(hash12(vec2(cyc + 5.0, fi)), 0.7, 1.0));
        float rr = sqrt(prog) * 0.13;
        for (int k = 0; k < 16; k++) {
            float a = float(k) / 16.0 * 6.2832;
            vec2 spark = ctr + vec2(cos(a), sin(a)) * rr - vec2(0.0, prog * prog * 0.05);
            c += col * (exp(-length(q - spark) * 260.0) * 1.6 + exp(-length(q - spark * 0.92 - ctr * 0.08) * 500.0) * 0.6) * (1.0 - prog);
        }
    }
    float mtn = 0.42 + (noise(vec2(p.x * 3.0, 1.0)) - 0.5) * 0.12 + abs(sin(p.x * 4.0)) * 0.05;
    if (sampleUv.y < mtn) c = mix(vec3(0.33, 0.44, 0.66), vec3(0.93, 0.96, 1.0), smoothstep(mtn - 0.04, mtn, sampleUv.y));
    float hill = 0.3 + sin(p.x * 3.0 + 1.0) * 0.03 + sin(p.x * 9.0) * 0.01;
    if (sampleUv.y < hill) c = mix(vec3(0.7, 0.77, 0.9), vec3(0.86, 0.9, 0.98), (sampleUv.y - 0.15) / 0.15);
    for (int i = 0; i < 18; i++) {
        float fi = float(i);
        float x = (hash12(vec2(fi, 21.0)) - 0.5) * ColorModulator.z;
        float hh = 0.045 + hash12(vec2(fi, 22.0)) * 0.035;
        float base = 0.3 + sin(x * 3.0 + 1.0) * 0.03 + sin(x * 9.0) * 0.01 - 0.005;
        float yy = sampleUv.y - base;
        if (yy > 0.0 && yy < hh && abs(p.x - x) < (hh - yy) * 0.38) {
            float snowy = step(0.6, fract(yy / hh * 4.0));
            c = mix(vec3(0.1, 0.22, 0.24), vec3(0.88, 0.93, 1.0), snowy * 0.85);
        }
    }
    float ground = 0.16 + sin(p.x * 2.0 + 2.0) * 0.015;
    if (sampleUv.y < ground) c = mix(vec3(0.76, 0.83, 0.96), vec3(0.95, 0.97, 1.0), sampleUv.y / ground);
    return c;
}

float boxd(vec2 q, vec2 c, vec2 hs) {
    vec2 a = abs(q - c) - hs;
    return max(a.x, a.y);
}

vec3 aeroPlus(vec2 p, float t, vec3 c) {
    // Vista swooshes, lens flare chain and light sparkles over the Aero scene
    for (int i = 0; i < 3; i++) {
        float fi = float(i);
        float y = 0.36 + fi * 0.05 + sin(p.x * (1.4 + fi * 0.3) + t * (0.25 + fi * 0.07) + fi) * 0.06;
        float dd = abs(sampleUv.y - y);
        c += mix(vec3(0.6, 1.0, 0.8), vec3(0.75, 0.95, 1.0), fi * 0.5) * (exp(-dd * 220.0) * 0.6 + exp(-dd * 30.0) * 0.08);
    }
    vec2 sun = vec2(-0.35 * ColorModulator.z, 0.35);
    vec2 axis = -sun;
    for (int k = 1; k < 5; k++) {
        vec2 f = sun + axis * (float(k) * 0.38);
        float r = 0.02 + float(k) * 0.012;
        c += vec3(0.7, 0.95, 1.0) * smoothstep(r, r * 0.6, length(vec2(p.x, sampleUv.y - 0.5) - f)) * 0.08;
    }
    c += vec3(1.0) * starLayer(p + vec2(0.0, -t * 0.02), t, 45.0, 0.03) * 0.6;
    return c;
}

vec3 dreamPlus(vec2 p, float t, vec3 c) {
    vec2 q = vec2(p.x, sampleUv.y);
    // a white staircase climbing out of the grass into the clouds
    for (int i = 10; i >= 0; i--) {
        float f = float(i) / 10.0;
        vec2 sc = vec2((0.2 + 0.16 * f) * ColorModulator.z, 0.1 + 0.56 * f);
        vec2 hs = vec2(0.032 * (1.0 - f * 0.45), 0.026);
        float d = boxd(q, sc, hs);
        if (d < 0.0) c = mix(c, (q.y > sc.y + hs.y * 0.45) ? vec3(1.0) : vec3(0.9, 0.93, 0.98), 1.0 - f * 0.55);
    }
    vec2 top = vec2(0.36 * ColorModulator.z, 0.7);
    c = mix(c, vec3(1.0), smoothstep(0.09, 0.0, length((q - top) * vec2(0.8, 1.6))) * 0.95);
    // a lone open door in the field, glowing
    vec2 dc = vec2(-0.3 * ColorModulator.z, 0.25);
    float door = boxd(q, dc, vec2(0.025, 0.05));
    c += vec3(1.0, 0.97, 0.88) * exp(-max(door, 0.0) * 30.0) * 0.35;
    c = mix(c, vec3(1.0, 0.99, 0.94), step(door, 0.0));
    c = mix(c, vec3(0.95, 0.76, 0.85), smoothstep(0.004, 0.0, abs(door)) * 0.9);
    // a pale daytime moon, drifting light orbs and white sparkles
    c = mix(c, vec3(1.0), smoothstep(0.042, 0.038, length(q - vec2(-0.38 * ColorModulator.z, 0.84))) * 0.7);
    for (int i = 0; i < 10; i++) {
        float fi = float(i);
        vec2 o = vec2((hash12(vec2(fi, 3.0)) - 0.5) * ColorModulator.z + sin(t * 0.2 + fi) * 0.03, 0.2 + hash12(vec2(fi, 6.0)) * 0.7 + cos(t * 0.25 + fi) * 0.02);
        c += vec3(1.0) * exp(-length(q - o) * (40.0 + hash12(vec2(fi, 9.0)) * 60.0)) * 0.35;
    }
    c += vec3(1.0) * starLayer(p, t, 50.0, 0.04) * 0.8;
    // white dream vignette
    c = mix(c, vec3(1.0), smoothstep(0.45, 1.05, length((sampleUv - 0.5) * vec2(1.25, 1.0))) * 0.65);
    return c;
}

vec3 weirdPlus(vec2 p, float t, vec3 c) {
    // a swing set alone in the field, one seat swinging by itself, and a faint VHS tracking band
    vec2 q = vec2(p.x, sampleUv.y);
    vec2 base = vec2(0.12 * ColorModulator.z, 0.2);
    float sw = 0.07, sh = 0.13;
    for (int s = -1; s <= 1; s += 2) {
        vec2 topP = base + vec2(float(s) * sw * 0.5, sh);
        for (int k = -1; k <= 1; k += 2) {
            vec2 foot = base + vec2(float(s) * sw * 0.5 + float(k) * sh * 0.25, 0.0);
            vec2 ba = topP - foot, pa = q - foot;
            float hh = clamp(dot(pa, ba) / dot(ba, ba), 0.0, 1.0);
            c = mix(c, vec3(0.36, 0.37, 0.39), smoothstep(0.003, 0.0015, length(pa - ba * hh)));
        }
    }
    if (abs(q.y - (base.y + sh)) < 0.002 && abs(q.x - base.x) < sw * 0.5) c = vec3(0.36, 0.37, 0.39);
    for (int k = 0; k < 2; k++) {
        float a = k == 0 ? sin(t * 1.3) * 0.45 : 0.0;
        vec2 pivot = base + vec2((k == 0 ? -0.2 : 0.2) * sw, sh);
        vec2 seat = pivot + vec2(sin(a), -cos(a)) * sh * 0.72;
        vec2 ba = seat - pivot, pa = q - pivot;
        float hh = clamp(dot(pa, ba) / dot(ba, ba), 0.0, 1.0);
        c = mix(c, vec3(0.24, 0.25, 0.26), smoothstep(0.002, 0.001, length(pa - ba * hh)));
        if (abs(q.y - seat.y) < 0.003 && abs(q.x - seat.x) < 0.012) c = vec3(0.42, 0.17, 0.14);
    }
    float band = fract(t * 0.07);
    c = mix(c, c.brg + 0.06, smoothstep(0.02, 0.0, abs(sampleUv.y - band)) * 0.3);
    return c;
}

vec3 mcPlus(vec2 p, float t, vec3 c) {
    // blocky clouds, a lone oak tree and a floating missing-texture block
    float res = 96.0;
    vec2 grid = vec2(res * ColorModulator.z, res);
    vec2 px = floor(sampleUv * grid) / grid;
    vec2 pp = vec2((px.x - 0.5) * ColorModulator.z, px.y - 0.5);
    vec2 cp = floor(vec2(pp.x * 14.0 + t * 0.15, pp.y * 26.0));
    if (pp.y > 0.12 && pp.y < 0.38 && step(0.62, noise(vec2(cp.x * 0.45, cp.y * 0.9))) > 0.5) c = mix(c, vec3(0.97), 0.85);
    vec2 tr = vec2(-0.3 * ColorModulator.z, -0.1);
    if (abs(pp.x - tr.x) < 0.012 && pp.y > tr.y - 0.06 && pp.y < tr.y + 0.04) c = vec3(0.4, 0.29, 0.17);
    if (boxd(pp, tr + vec2(0.0, 0.07), vec2(0.05, 0.04)) < 0.0) c = mix(vec3(0.2, 0.45, 0.15), vec3(0.28, 0.55, 0.2), hash12(floor(sampleUv * grid / 2.0)));
    vec2 mb = vec2(0.12 * ColorModulator.z, 0.18 + sin(t * 0.5) * 0.01);
    vec2 m = pp - mb;
    if (max(abs(m.x), abs(m.y)) < 0.035) c = mix(vec3(0.0), vec3(0.97, 0.0, 0.86), mod(floor((m.x + 0.035) * 28.0) + floor((m.y + 0.035) * 28.0), 2.0));
    return c;
}

vec3 newYearPlus(vec2 p, float t, vec3 c) {
    // a decorated fir tree with snow on its tiers, chasing lights and a shining star; cosy houses with smoke; a snowman
    vec2 q = vec2(p.x - 0.32 * ColorModulator.z, sampleUv.y);
    float tb = 0.15;
    if (abs(q.x) < 0.01 && q.y > tb - 0.01 && q.y < tb + 0.04) c = vec3(0.3, 0.18, 0.1);
    for (int i = 0; i < 5; i++) {
        float fi = float(i);
        float bot = tb + 0.035 + fi * 0.075, top = bot + 0.11, bw = 0.12 - fi * 0.021;
        float yy = q.y - bot;
        float wv = bw * (1.0 - yy / (top - bot));
        float jag = 0.006 * step(0.5, fract(q.x * 60.0));
        if (yy > -jag && q.y < top && abs(q.x) < wv) {
            c = mix(vec3(0.04, 0.24, 0.13), vec3(0.09, 0.42, 0.21), smoothstep(-bw, bw * 0.4, -q.x));
            if (yy < 0.012 - jag) c = vec3(0.93, 0.96, 1.0);
        }
    }
    for (int i = 0; i < 26; i++) {
        float fi = float(i);
        float f = fi / 26.0;
        float y = tb + 0.04 + f * 0.36;
        float hw2 = (0.11 - f * 0.1);
        vec2 b = vec2(sin(f * 24.0) * hw2 * 0.9, y);
        float on = step(mod(fi - t * 8.0, 6.0), 2.2);
        c += garlandColor(fi) * smoothstep(0.006, 0.0, length(q - b)) * (0.35 + on);
        c += garlandColor(fi) * exp(-length(q - b) * 90.0) * 0.25 * on;
    }
    vec2 st = q - vec2(0.0, tb + 0.47);
    float ang = atan(st.y, st.x), rad = length(st);
    float star = rad - 0.018 * (0.55 + 0.45 * cos(ang * 5.0 + 1.5708));
    c = mix(c, vec3(1.0, 0.88, 0.45), smoothstep(0.003, 0.0, star));
    c += vec3(1.0, 0.85, 0.4) * exp(-rad * 30.0) * (0.35 + 0.1 * sin(t * 3.0));
    for (int g = 0; g < 3; g++) {
        float fg = float(g);
        vec2 gc = vec2(-0.08 + fg * 0.075, tb + 0.012);
        vec2 gq = q - gc;
        vec3 col = fg == 0.0 ? vec3(0.84, 0.18, 0.23) : fg == 1.0 ? vec3(0.18, 0.44, 0.86) : vec3(0.64, 0.3, 0.84);
        if (max(abs(gq.x), abs(gq.y)) < 0.016) c = (abs(gq.x) < 0.003 || abs(gq.y) < 0.003) ? vec3(1.0, 0.85, 0.48) : col;
    }
    for (int h = 0; h < 2; h++) {
        float fh = float(h);
        vec2 hc = vec2((-0.2 + fh * 0.19) * ColorModulator.z, 0.17);
        vec2 r = vec2(p.x, sampleUv.y) - hc;
        float hw = 0.06;
        c = mix(c, vec3(1.0, 0.75, 0.4), exp(-length(r * vec2(1.0, 2.0)) * 14.0) * 0.18);
        if (abs(r.x) < hw && r.y > -0.01 && r.y < 0.06) c = mix(vec3(0.4, 0.24, 0.17), vec3(0.34, 0.19, 0.13), step(0.5, fract(r.y * 60.0)));
        if (r.y >= 0.05 && r.y < 0.05 + (hw + 0.012 - abs(r.x)) * 0.85 && abs(r.x) < hw + 0.012) c = vec3(0.95, 0.97, 1.0);
        if (abs(r.x - 0.03) < 0.007 && r.y > 0.07 && r.y < 0.1) c = vec3(0.3, 0.25, 0.25);
        vec2 wv = vec2(abs(r.x) - 0.028, r.y - 0.028);
        if (max(abs(wv.x), abs(wv.y)) < 0.012) c = (abs(wv.x) < 0.0012 || abs(wv.y) < 0.0012) ? vec3(0.3, 0.18, 0.1) : vec3(1.0, 0.8, 0.38) * (0.85 + 0.15 * sin(t * 2.0 + fh));
        for (int k = 0; k < 4; k++) {
            float ph = fract(t * 0.2 + float(k) * 0.25 + fh * 0.3);
            vec2 sc = vec2(0.03 + sin(ph * 6.0 + fh) * 0.01 + ph * 0.02, 0.1 + ph * 0.12);
            c = mix(c, vec3(0.8, 0.84, 0.9), smoothstep(0.012 + ph * 0.012, 0.0, length(r - sc)) * 0.35 * (1.0 - ph));
        }
    }
    vec2 sm = vec2(p.x + 0.38 * ColorModulator.z, sampleUv.y);
    float body = min(length(sm - vec2(0.0, 0.18)) - 0.03, min(length(sm - vec2(0.0, 0.225)) - 0.022, length(sm - vec2(0.0, 0.258)) - 0.016));
    if (body < 0.0) c = mix(vec3(1.0), vec3(0.8, 0.85, 0.95), smoothstep(-0.03, 0.02, sm.x));
    if (abs(sm.y - 0.242) < 0.004 && abs(sm.x) < 0.02) c = vec3(0.84, 0.18, 0.23);
    if (length(sm - vec2(0.006, 0.26)) < 0.003 || length(sm - vec2(-0.006, 0.26)) < 0.003) c = vec3(0.05);
    if (sm.x > 0.0 && sm.x < 0.014 && abs(sm.y - 0.254 + sm.x * 0.1) < 0.002) c = vec3(1.0, 0.55, 0.1);
    if (abs(sm.x) < 0.012 && sm.y > 0.272 && sm.y < 0.29) c = vec3(0.08);
    if (abs(sm.x) < 0.018 && abs(sm.y - 0.272) < 0.002) c = vec3(0.08);
    for (int l = 0; l < 2; l++) {
        float fl = float(l);
        vec2 g = vec2(p.x * (24.0 + fl * 14.0) + sin(t * 0.6 + sampleUv.y * 5.0 + fl) * 0.6, (sampleUv.y + t * (0.05 + fl * 0.04)) * (24.0 + fl * 14.0));
        vec2 id = floor(g);
        if (hash12(id + fl * 31.0) < 0.3) c += vec3(1.0) * smoothstep(0.1, 0.0, length(fract(g) - 0.5)) * (0.6 + fl * 0.3);
    }
    return c;
}

void main() {
    vec2 resolution=vec2(182.0*ColorModulator.z,182.0);
    sampleUv=ColorModulator.w>=4.0 ? (floor(uv*resolution)+.5)/resolution : uv;
    float t = ColorModulator.x;
    int style = int(ColorModulator.y + 0.5);
    vec2 p = vec2((sampleUv.x - 0.5) * ColorModulator.z, sampleUv.y - 0.5);
    vec3 c;
    if (style == 0) c = stars(p, t);
    else if (style == 1) c = aurora(p, t);
    else if (style == 2) c = nebula(p, t);
    else if (style == 3) c = waves(p, t);
    else if (style == 4) c = sunset(p, t);
    else if (style == 7) c = aeroPlus(p, t, aero(p, t));
    else if (style == 8) c = dreamPlus(p, t, dreamcore(p, t));
    else if (style == 9) c = weirdPlus(p, t, weirdcore(p, t));
    else if (style == 10) c = mcPlus(p, t, mcweirdcore(p, t));
    else if (style == 11) c = newYearPlus(p, t, newyear(p, t));
    else c = starfall(p, t);
    if (mod(ColorModulator.w, 2.0) > 0.5) {
        float lum = dot(c, vec3(0.299, 0.587, 0.114));
        c = mix(c, ModelOffset * (lum * 1.6 + 0.04), 0.65);
    }
    float vig = smoothstep(1.2, 0.3, length((sampleUv - 0.5) * vec2(1.2, 1.0)));
    if (style == 8) vig = 1.0;
    fragColor = vec4(clamp(c * (0.55 + 0.45 * vig), 0.0, 1.0), 1.0);
}

