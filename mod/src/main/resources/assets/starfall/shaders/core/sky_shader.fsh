#version 330

#moj_import <minecraft:dynamictransforms.glsl>

// Starfall animated sky.
// ColorModulator: x = time (s), y = style, z = alpha, w = night factor
// ModelOffset:    x = hue shift (0..1), y = speed, z = sun angle (radians)

in vec3 viewDir;

out vec4 fragColor;

float hash13(vec3 p) {
    p = fract(p * 0.1031);
    p += dot(p, p.zyx + 31.32);
    return fract((p.x + p.y) * p.z);
}

float noise(vec3 x) {
    vec3 i = floor(x);
    vec3 f = fract(x);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(mix(hash13(i), hash13(i + vec3(1, 0, 0)), f.x),
                   mix(hash13(i + vec3(0, 1, 0)), hash13(i + vec3(1, 1, 0)), f.x), f.y),
               mix(mix(hash13(i + vec3(0, 0, 1)), hash13(i + vec3(1, 0, 1)), f.x),
                   mix(hash13(i + vec3(0, 1, 1)), hash13(i + vec3(1, 1, 1)), f.x), f.y), f.z);
}

float fbm(vec3 p) {
    float v = 0.0;
    float a = 0.5;
    for (int i = 0; i < 5; i++) {
        v += a * noise(p);
        p = p * 2.03 + vec3(1.7, 9.2, 3.1);
        a *= 0.5;
    }
    return v;
}

vec3 hsv2rgb(vec3 c) {
    vec3 p = abs(fract(c.xxx + vec3(0.0, 2.0 / 3.0, 1.0 / 3.0)) * 6.0 - 3.0);
    return c.z * mix(vec3(1.0), clamp(p - 1.0, 0.0, 1.0), c.y);
}

vec3 hueShift(vec3 c, float h) {
    const mat3 toYIQ = mat3(0.299, 0.596, 0.211, 0.587, -0.274, -0.523, 0.114, -0.322, 0.312);
    const mat3 toRGB = mat3(1.0, 1.0, 1.0, 0.956, -0.272, -1.106, 0.621, -0.647, 1.703);
    vec3 yiq = toYIQ * c;
    float a = h * 6.2831853;
    float cs = cos(a);
    float sn = sin(a);
    yiq.yz = mat2(cs, sn, -sn, cs) * yiq.yz;
    return toRGB * yiq;
}

// twinkling point stars on a direction grid
float stars(vec3 d, float t, float density, float scale) {
    vec3 p = d * scale;
    vec3 id = floor(p);
    float h = hash13(id);
    if (h > density) return 0.0;
    vec3 center = id + 0.5 + (vec3(hash13(id + 7.1), hash13(id + 3.7), hash13(id + 9.3)) - 0.5) * 0.6;
    float dist = length(p - center);
    float s = 1.0 - smoothstep(0.0, 0.16, dist);
    float tw = 0.55 + 0.45 * sin(t * (1.3 + h * 37.0) + h * 91.0);
    return s * tw;
}

vec4 aurora(vec3 d, float t) {
    if (d.y <= 0.0) return vec4(0.0);
    vec2 p = d.xz / (d.y + 0.12);
    vec3 col = vec3(0.0);
    float sum = 0.0;
    for (int i = 0; i < 5; i++) {
        float fi = float(i);
        float wave = fbm(vec3(p * 0.22 + vec2(0.0, fi * 3.1), t * 0.045 + fi));
        float height = 0.22 + fi * 0.075 + (wave - 0.5) * 0.3;
        float above = d.y - height;
        float curtain = exp(-abs(above) * (above > 0.0 ? 6.0 : 22.0));
        float streak = 0.35 + 0.65 * fbm(vec3(p.x * 2.5 + fi * 5.0, p.y * 0.3, t * 0.25));
        float k = curtain * streak;
        vec3 c = mix(vec3(0.15, 1.0, 0.55), vec3(0.55, 0.3, 1.0), clamp(fi / 4.0 + 0.25 * sin(t * 0.12 + fi), 0.0, 1.0));
        col += c * k;
        sum += k;
    }
    float a = clamp(sum * 1.15, 0.0, 1.0) * smoothstep(0.0, 0.1, d.y);
    vec3 c = col / max(sum, 1e-3);
    c += stars(d, t, 0.03, 140.0) * 0.8;
    return vec4(c, max(a, stars(d, t, 0.03, 140.0) * 0.8));
}

vec4 cosmos(vec3 d, float t) {
    vec3 p = d * 2.4;
    float n1 = fbm(p + vec3(t * 0.015, 0.0, 0.0));
    float n2 = fbm(p * 1.8 - vec3(0.0, t * 0.012, 0.0) + n1 * 1.5);
    vec3 neb = mix(vec3(0.02, 0.01, 0.06), vec3(0.42, 0.08, 0.55), smoothstep(0.35, 0.85, n2));
    neb = mix(neb, vec3(0.08, 0.42, 0.78), smoothstep(0.55, 0.95, n1) * 0.65);
    float band = exp(-pow(dot(d, normalize(vec3(0.35, 0.75, 0.55))) * 3.5, 2.0));
    neb += band * vec3(0.32, 0.28, 0.48) * fbm(d * 9.0);
    float s = stars(d, t, 0.06, 160.0) + stars(d, t * 0.7, 0.02, 60.0) * 1.4;
    neb += s * vec3(1.0, 0.95, 0.9);
    return vec4(neb, 0.97);
}

vec4 sunset(vec3 d, float t) {
    float y = d.y;
    vec3 low = vec3(1.0, 0.62, 0.28);
    vec3 mid = vec3(0.95, 0.36, 0.45);
    vec3 top = vec3(0.16, 0.12, 0.42);
    vec3 c = mix(low * 0.85, low, smoothstep(-0.2, 0.0, y));
    c = mix(c, mid, smoothstep(0.0, 0.22, y));
    c = mix(c, top, smoothstep(0.18, 0.85, y));
    vec2 p = d.xz / (y + 0.25);
    float clouds = smoothstep(0.48, 0.82, fbm(vec3(p.x * 0.9 + t * 0.04, p.y * 2.4, t * 0.01)));
    c = mix(c, vec3(1.0, 0.78, 0.66), clouds * 0.55 * smoothstep(0.02, 0.35, y));
    return vec4(c, 0.95);
}

vec4 neon(vec3 d, float t) {
    float n = fbm(d * 3.0 + vec3(0.0, t * 0.06, 0.0));
    float h = fract(n * 0.8 + d.y * 0.35 + t * 0.03);
    vec3 c = hsv2rgb(vec3(h, 0.65, 0.85));
    float lines = pow(abs(sin(d.y * 22.0 + n * 6.0 - t * 0.6)), 40.0);
    c += lines * 0.45;
    return vec4(c, 0.9);
}

vec4 starfall(vec3 d, float t) {
    vec3 c = vec3(0.01, 0.015, 0.05) + vec3(0.05, 0.03, 0.12) * fbm(d * 3.0 + t * 0.01);
    float a = 0.0;
    float s = stars(d, t, 0.07, 170.0) + stars(d, t, 0.03, 70.0) * 1.3;
    c += s * vec3(0.95, 0.95, 1.0);
    // meteors: each slot restarts every few seconds with a new random path
    for (int i = 0; i < 8; i++) {
        float fi = float(i);
        float period = 2.2 + fi * 0.55;
        float tt = t + fi * 1.37;
        float cycle = floor(tt / period);
        float local = fract(tt / period) * period;
        float life = 1.3;
        if (local > life) continue;
        float r1 = hash13(vec3(cycle, fi, 1.0));
        float r2 = hash13(vec3(cycle, fi, 2.0));
        float az = r1 * 6.2831853;
        float el = 0.35 + r2 * 0.45;
        vec3 start = normalize(vec3(cos(az) * cos(el), sin(el), sin(az) * cos(el)));
        vec3 dir = normalize(cross(start, vec3(0.0, 1.0, 0.0)) * (r1 > 0.5 ? 1.0 : -1.0) - vec3(0.0, 0.6, 0.0));
        float prog = local / life;
        vec3 head = normalize(start + dir * prog * 0.7);
        vec3 tail = normalize(start + dir * max(prog - 0.3, 0.0) * 0.7);
        vec3 ba = head - tail;
        vec3 pa = d - tail;
        float h = clamp(dot(pa, ba) / max(dot(ba, ba), 1e-5), 0.0, 1.0);
        float dist = length(pa - ba * h);
        float fade = smoothstep(0.0, 0.15, prog) * (1.0 - smoothstep(0.75, 1.0, prog));
        float glow = (exp(-dist * 700.0) + exp(-dist * 160.0) * 0.25) * h * h * fade;
        c += vec3(0.85, 0.9, 1.0) * glow * 2.5;
        a = max(a, glow);
    }
    return vec4(c, 0.97);
}


// ---------------------------------------------------------------- themed skies (5..9)

vec2 skyUV(vec3 d) {
    return vec2(atan(d.z, d.x) / 6.2831853 + 0.5, asin(clamp(d.y, -1.0, 1.0)) / 1.5707963);
}

vec4 aeroSky(vec3 d, float t) {
    // Frutiger Aero: glossy azure dome, a sun with soft flare rings, puffy shaded clouds, Vista swooshes, rising bubbles
    float y = d.y;
    vec3 c = mix(vec3(0.82, 0.96, 1.0), vec3(0.32, 0.72, 1.0), smoothstep(-0.05, 0.35, y));
    c = mix(c, vec3(0.05, 0.38, 0.92), smoothstep(0.3, 1.0, y));
    vec3 sunDir = normalize(vec3(0.45, 0.55, -0.7));
    float sd = max(dot(d, sunDir), 0.0);
    c += vec3(1.0, 0.98, 0.88) * (pow(sd, 900.0) * 3.0 + pow(sd, 60.0) * 0.45 + pow(sd, 8.0) * 0.18);
    float ring = abs(acos(clamp(sd, -1.0, 1.0)) - 0.22);
    c += vec3(0.6, 0.9, 1.0) * exp(-ring * 120.0) * 0.18;
    if (y > 0.0) {
        vec2 p = d.xz / (y + 0.12);
        float n = fbm(vec3(p * 0.35 + vec2(t * 0.012, 0.0), t * 0.005));
        float cloud = smoothstep(0.52, 0.68, n);
        float shade = smoothstep(0.52, 0.8, fbm(vec3(p * 0.35 + vec2(t * 0.012, 0.0) + vec2(0.04, 0.06), t * 0.005)));
        vec3 cc = mix(vec3(0.78, 0.88, 0.98), vec3(1.0), shade);
        c = mix(c, cc, cloud * smoothstep(0.0, 0.12, y) * 0.92);
    }
    vec2 uv = skyUV(d);
    for (int i = 0; i < 3; i++) {
        float fi = float(i);
        float band = 0.06 + fi * 0.045 + 0.035 * sin(uv.x * 18.85 + t * (0.15 + fi * 0.05) + fi * 2.0);
        float dist = abs(uv.y - band);
        vec3 sw = mix(vec3(0.55, 1.0, 0.75), vec3(0.6, 0.95, 1.0), fi / 2.0);
        c += sw * (exp(-dist * 260.0) * 0.55 + exp(-dist * 45.0) * 0.08);
    }
    vec2 g = vec2(uv.x * 48.0, uv.y * 14.0 - t * 0.12);
    vec2 id = floor(g);
    float h = hash13(vec3(id, 3.0));
    if (h < 0.22 && uv.y > 0.02) {
        vec2 f = fract(g) - 0.5 - (vec2(hash13(vec3(id, 5.0)), hash13(vec3(id, 7.0))) - 0.5) * 0.4;
        f.x *= 2.0;
        float r = 0.18 + h * 0.6;
        float dd = length(f);
        float rim = smoothstep(0.03, 0.0, abs(dd - r)) * 0.55;
        float shine = smoothstep(r * 0.4, 0.0, length(f - vec2(-r * 0.35, r * 0.35)));
        c += vec3(0.9, 0.98, 1.0) * (rim + shine * 0.7) * smoothstep(0.0, 0.1, uv.y);
    }
    return vec4(c, smoothstep(-0.25, -0.02, y) * 0.97);
}

vec4 dreamSky(vec3 d, float t) {
    // Dreamcore: an overexposed, impossibly bright summer sky: towering lit clouds, a soft white sun bloom,
    // a pale moon in daylight, faint stars that should not be visible and a faint rainbow
    float y = d.y;
    vec3 c = mix(vec3(1.0), vec3(0.74, 0.88, 1.0), smoothstep(-0.05, 0.25, y));
    c = mix(c, vec3(0.38, 0.64, 1.0), smoothstep(0.25, 1.0, y));
    vec3 sunDir = normalize(vec3(0.35, 0.7, -0.6));
    float sd = max(dot(d, sunDir), 0.0);
    c += vec3(1.0) * (pow(sd, 400.0) * 2.0 + pow(sd, 18.0) * 0.45 + pow(sd, 3.0) * 0.12);
    if (y > 0.0) {
        vec2 p = d.xz / (y + 0.16);
        vec3 q = vec3(p * 0.28 + vec2(t * 0.006, 0.0), 2.0);
        float n = fbm(q);
        float cloud = smoothstep(0.47, 0.6, n);
        float lit = smoothstep(0.42, 0.75, fbm(q + vec3(0.03, 0.05, 0.0)));
        c = mix(c, mix(vec3(0.82, 0.86, 0.95), vec3(1.0), lit), cloud * smoothstep(0.0, 0.12, y));
    }
    vec3 anti = normalize(vec3(-0.35, -0.2, 0.6));
    float ang = acos(clamp(dot(d, anti), -1.0, 1.0));
    float rb = (ang - 0.69) / 0.06;
    if (rb > 0.0 && rb < 1.0 && y > -0.02) c = mix(c, hsv2rgb(vec3(0.8 * (1.0 - rb), 0.35, 1.0)), 0.3 * sin(rb * 3.14159));
    vec3 moon = normalize(vec3(-0.5, 0.45, -0.6));
    float md = acos(clamp(dot(d, moon), -1.0, 1.0));
    c = mix(c, vec3(1.0), smoothstep(0.05, 0.045, md) * 0.65);
    c += vec3(1.0) * stars(d, t, 0.025, 110.0) * 0.55;
    c = mix(c, vec3(1.0), smoothstep(0.1, -0.05, y) * 0.6);
    return vec4(c, smoothstep(-0.25, -0.02, y) * 0.96);
}

vec4 weirdSky(vec3 d, float t) {
    // Weirdcore: a too-still, low-resolution, washed-out sky with a huge eye that wanders and blinks, VHS grain and tears
    vec2 uv = skyUV(d);
    vec2 q = floor(uv * vec2(360.0, 120.0)) / vec2(360.0, 120.0);
    vec3 c = mix(vec3(0.8, 0.83, 0.86), vec3(0.45, 0.58, 0.74), smoothstep(-0.05, 0.6, q.y));
    float n = fbm(vec3(q.x * 30.0, q.y * 8.0, t * 0.01));
    c = mix(c, vec3(0.92), smoothstep(0.55, 0.75, n) * 0.45 * step(0.0, q.y));
    float tear = step(0.985, hash13(vec3(floor(q.y * 60.0), floor(t * 6.0), 1.0)));
    c = mix(c, c.gbr * 1.1, tear * 0.6);
    c += (hash13(vec3(floor(uv * vec2(720.0, 240.0)), floor(t * 14.0))) - 0.5) * 0.1;
    c *= 0.93 + 0.07 * sin(q.y * 900.0);
    return vec4(c, smoothstep(-0.3, -0.05, d.y) * 0.97);
}

vec4 mcWeirdSky(vec3 d, float t) {
    // Minecraft weirdcore: a flat too-blue sky (the real Minecraft clouds float in front of it),
    // and a floating missing-texture square
    vec2 uv = skyUV(d);
    vec2 q = floor(uv * vec2(256.0, 90.0)) / vec2(256.0, 90.0);
    vec3 c = mix(vec3(0.75, 0.84, 1.0), vec3(0.47, 0.65, 1.0), smoothstep(-0.05, 0.5, q.y));
    float y = d.y;
    // the sun and the moon are replaced by missing-texture squares (magenta/black checker), moving like the real ones
    float ang = ModelOffset.z;
    vec3 sunDir = normalize(vec3(-sin(ang), cos(ang), 0.0));
    for (int k = 0; k < 2; k++) {
        vec3 dirC = k == 0 ? sunDir : -sunDir;
        if (dot(d, dirC) < 0.9) continue;
        vec3 ax = normalize(cross(dirC, vec3(0.0, 0.0, 1.0)));
        vec3 ay = cross(ax, dirC);
        vec2 lq = vec2(dot(d, ax), dot(d, ay)) / dot(d, dirC);
        float size = k == 0 ? 0.16 : 0.12;
        if (max(abs(lq.x), abs(lq.y)) < size) {
            float chk = mod(floor((lq.x + size) / size * 2.0) + floor((lq.y + size) / size * 2.0), 2.0);
            c = mix(vec3(0.0), vec3(0.97, 0.0, 0.86), chk);
        }
    }
    c += (hash13(vec3(floor(uv * vec2(512.0, 180.0)), floor(t * 10.0))) - 0.5) * 0.05;
    return vec4(c, smoothstep(-0.3, -0.02, d.y) * 0.97);
}

vec4 newYearSky(vec3 d, float t) {
    // New Year: a deep winter night with a faint green aurora, a big moon with halo, twinkling stars and fireworks
    float y = d.y;
    vec3 c = mix(vec3(0.05, 0.08, 0.2), vec3(0.01, 0.015, 0.07), smoothstep(-0.05, 0.7, y));
    if (y > 0.0) {
        vec2 p = d.xz / (y + 0.1);
        float band = exp(-abs(y - 0.35 - (fbm(vec3(p * 0.2, t * 0.03)) - 0.5) * 0.25) * 12.0);
        c += vec3(0.15, 0.8, 0.45) * band * 0.22 * fbm(vec3(p.x * 2.0, 0.0, t * 0.2));
    }
    vec3 moon = normalize(vec3(-0.35, 0.6, 0.72));
    float md = acos(clamp(dot(d, moon), -1.0, 1.0));
    c += vec3(0.9, 0.95, 1.0) * (smoothstep(0.075, 0.07, md) * (0.8 + 0.2 * fbm(d * 60.0)) + exp(-md * 14.0) * 0.16);
    c += stars(d, t, 0.06, 150.0) * vec3(0.95, 0.97, 1.0) + stars(d, t, 0.02, 60.0) * vec3(1.0, 0.9, 0.7);
    for (int i = 0; i < 6; i++) {
        float fi = float(i);
        float period = 3.0 + fi * 0.6;
        float tt = t + fi * 1.9;
        float cyc = floor(tt / period);
        float prog = fract(tt / period);
        float az = hash13(vec3(cyc, fi, 1.0)) * 6.2831853;
        float el = 0.3 + hash13(vec3(cyc, fi, 2.0)) * 0.4;
        vec3 ctr = normalize(vec3(cos(az) * cos(el), sin(el), sin(az) * cos(el)));
        vec3 col = hsv2rgb(vec3(hash13(vec3(cyc, fi, 3.0)), 0.75, 1.0));
        float ang = acos(clamp(dot(d, ctr), -1.0, 1.0));
        float r = 0.24 * sqrt(prog);
        vec3 side = normalize(cross(ctr, vec3(0.0, 1.0, 0.0)));
        vec3 upv = cross(side, ctr);
        vec2 local = vec2(dot(d, side), dot(d, upv) + prog * prog * 0.04);
        float glow = 0.0;
        for (int k = 0; k < 16; k++) {
            float a = float(k) / 16.0 * 6.2831853 + hash13(vec3(cyc, fi, float(k))) * 0.3;
            vec2 sp = vec2(cos(a), sin(a)) * r * (0.85 + 0.15 * hash13(vec3(fi, cyc, float(k))));
            float dd = length(local - sp);
            vec2 trail = local - sp * 0.82;
            glow += exp(-dd * 450.0) * 3.0 + exp(-dd * 80.0) * 0.45 + exp(-length(trail) * 220.0) * 0.6;
        }
        c += col * (glow + exp(-ang * 70.0) * 2.0 * (1.0 - smoothstep(0.0, 0.12, prog))) * (1.0 - prog * prog);
    }
    return vec4(c, smoothstep(-0.25, -0.02, y) * 0.97);
}

vec4 pulsarSky(vec3 d, float t) {
    // Deep cosmic space with a blazing spinning Pulsar neutron star, twin relativistic plasma jets, accretion disk and pulsing shockwaves
    vec3 p = d * 2.5;
    float n1 = fbm(p + vec3(t * 0.012, 0.0, 0.0));
    float n2 = fbm(p * 1.9 - vec3(0.0, t * 0.01, t * 0.008) + n1 * 1.3);
    vec3 col = mix(vec3(0.008, 0.012, 0.032), vec3(0.06, 0.04, 0.19), smoothstep(0.32, 0.85, n2));
    col = mix(col, vec3(0.02, 0.18, 0.38), smoothstep(0.52, 0.92, n1) * 0.65);

    // Galactic dust band
    float band = exp(-pow(dot(d, normalize(vec3(-0.35, 0.68, 0.64))) * 4.2, 2.0));
    col += band * vec3(0.14, 0.22, 0.42) * fbm(d * 8.5);

    // Multi-layer deep space starfield
    float s1 = stars(d, t, 0.075, 190.0);
    float s2 = stars(d, t * 0.8, 0.025, 78.0) * 1.45;
    float s3 = stars(d, t * 0.5, 0.01, 42.0) * 1.8;
    col += s1 * vec3(0.85, 0.93, 1.0) + s2 * vec3(1.0, 0.95, 0.9) + s3 * vec3(0.65, 0.92, 1.0);

    // Pulsar position in upper sky + local tangent basis
    vec3 center = normalize(vec3(0.28, 0.56, -0.78));
    vec3 right = normalize(cross(vec3(0.0, 1.0, 0.0), center));
    vec3 up = cross(center, right);
    float cosA = dot(d, center);
    if (cosA > -0.2) {
        vec2 lp = vec2(dot(d, right), dot(d, up)) / max(cosA, 0.28);
        float r = length(lp);

        // Tilted accretion disk ellipse
        float diskAng = 0.42;
        mat2 diskRot = mat2(cos(diskAng), -sin(diskAng), sin(diskAng), cos(diskAng));
        vec2 dp = diskRot * lp;
        vec2 ell = vec2(dp.x, dp.y * 4.6);
        float er = length(ell);
        float swirl = fbm(vec3(atan(ell.y, ell.x) * 2.2 - t * 1.8, er * 18.0, t * 0.35));
        float disk = exp(-abs(er - 0.145) * 32.0) * (0.65 + 0.55 * swirl) * smoothstep(0.03, 0.075, er);
        col += mix(vec3(0.18, 0.65, 1.0), vec3(0.75, 0.42, 1.0), clamp(er * 4.0, 0.0, 1.0)) * disk * 1.65;

        // Rotating twin relativistic plasma jets (pulsar lighthouse beams)
        float spin = t * 1.55;
        float jetTilt = 0.42 + 0.36 * sin(spin);
        vec2 jetDir = vec2(-sin(jetTilt), cos(jetTilt));
        float along = dot(lp, jetDir);
        float perp = abs(dot(lp, vec2(-jetDir.y, jetDir.x)));
        float pulseBeat = 0.72 + 0.28 * pow(0.5 + 0.5 * cos(spin * 2.0), 3.0);
        float spread = 0.008 + abs(along) * 0.075;
        float beamCore = exp(-pow(perp / spread, 2.0)) * exp(-abs(along) * 1.35);
        float beamHalo = exp(-pow(perp / (spread * 3.4), 2.0)) * exp(-abs(along) * 0.85);
        float jetEnergy = 0.75 + 0.25 * sin(abs(along) * 42.0 - t * 14.0);
        col += vec3(0.55, 0.96, 1.0) * beamCore * 2.4 * pulseBeat * jetEnergy;
        col += vec3(0.45, 0.48, 1.0) * beamHalo * 0.75 * pulseBeat;

        // Expanding electromagnetic pulse shockwave rings
        float wavePhase = fract(r * 4.2 - t * 0.55);
        float ring = exp(-pow((wavePhase - 0.5) * 14.0, 2.0)) * exp(-r * 3.2) * smoothstep(0.04, 0.14, r);
        col += vec3(0.32, 0.86, 1.0) * ring * 0.55 * pulseBeat;

        // Blazing neutron star core + diffraction cross spikes
        float core = exp(-r * 44.0) * 3.8 + exp(-r * 14.0) * 1.25 + exp(-r * 4.2) * 0.42;
        float spike = (exp(-abs(lp.x) * 140.0) * exp(-abs(lp.y) * 9.0) + exp(-abs(lp.y) * 140.0) * exp(-abs(lp.x) * 9.0)) * 0.75 * pulseBeat;
        col += mix(vec3(0.28, 0.82, 1.0), vec3(1.0, 0.99, 1.0), clamp(exp(-r * 22.0), 0.0, 1.0)) * core * pulseBeat;
        col += vec3(0.75, 0.95, 1.0) * spike;
    }

    return vec4(col, 0.98);
}

// ---------------------------------------------------------------- the lower half of the sphere (below the horizon)
// Every sky draws its own lower half instead of leaving a black void: never a stretched or mirrored copy of the top.
vec3 lowerSky(int style, vec3 d, float t) {
    float y = clamp(-d.y, 0.0, 1.0);             // 0 at the horizon, 1 straight down
    if (style == 0) {                              // aurora night: dark, with faint stars
        vec3 c = mix(vec3(0.03, 0.06, 0.1), vec3(0.005, 0.012, 0.035), smoothstep(0.0, 0.6, y));
        return c + stars(d, t, 0.03, 140.0) * 0.45;
    }
    if (style == 5) {                              // Frutiger Aero: a glossy sea of clouds far below, bright haze at the horizon
        vec2 p = d.xz / (y + 0.1);
        vec3 q = vec3(p * 0.26 + vec2(t * 0.01, 3.0), 7.0);
        float n = fbm(q), lit = fbm(q + vec3(0.04, 0.0, 0.05));
        vec3 sea = mix(vec3(0.3, 0.62, 0.94), vec3(0.97, 0.99, 1.0), smoothstep(0.44, 0.6, n));
        sea = mix(sea, vec3(1.0), smoothstep(0.5, 0.75, lit) * 0.4 * smoothstep(0.44, 0.6, n));
        return mix(vec3(0.86, 0.96, 1.0), sea, smoothstep(0.02, 0.22, y));
    }
    if (style == 6) {                              // Dreamcore: an endless soft white cloud floor with a pastel glow
        vec2 p = d.xz / (y + 0.12);
        vec3 q = vec3(p * 0.22 + vec2(t * 0.006, 9.0), 4.0);
        float n = fbm(q);
        vec3 floorC = mix(vec3(0.86, 0.84, 0.97), vec3(1.0), smoothstep(0.4, 0.62, n));
        floorC = mix(floorC, vec3(1.0, 0.9, 0.95), smoothstep(0.6, 0.8, fbm(q * 1.7)) * 0.35);
        return mix(vec3(1.0), floorC, smoothstep(0.03, 0.3, y));
    }
    if (style == 7) {                              // Weirdcore: a too-bright washed-out fog with grain, no ground at all
        vec2 uv = skyUV(d);
        vec2 q = floor(uv * vec2(360.0, 120.0)) / vec2(360.0, 120.0);
        vec3 c = mix(vec3(0.86, 0.88, 0.88), vec3(0.66, 0.7, 0.72), smoothstep(0.0, 0.8, -q.y));
        c += (hash13(vec3(floor(uv * vec2(720.0, 240.0)), floor(t * 14.0))) - 0.5) * 0.08;
        return c * (0.94 + 0.06 * sin(q.y * 900.0));
    }
    if (style == 8) {                              // Minecraft weirdcore: pale void fog
        vec2 uv = skyUV(d);
        vec2 q = floor(uv * vec2(256.0, 90.0)) / vec2(256.0, 90.0);
        vec3 c = mix(vec3(0.78, 0.86, 1.0), vec3(0.6, 0.7, 0.92), smoothstep(0.0, 0.7, -q.y));
        return c + (hash13(vec3(floor(uv * vec2(512.0, 180.0)), floor(t * 10.0))) - 0.5) * 0.04;
    }
    if (style == 9) {                              // New Year: deep winter night with a cold glow along the horizon
        vec3 c = mix(vec3(0.16, 0.25, 0.46), vec3(0.015, 0.03, 0.1), smoothstep(0.0, 0.45, y));
        return c + stars(d, t, 0.02, 120.0) * 0.35;
    }
    if (style == 10) {                             // Pulsar: deep cosmic void with faint cyan-indigo horizon glow & stars
        vec3 c = mix(vec3(0.02, 0.06, 0.16), vec3(0.005, 0.008, 0.024), smoothstep(0.0, 0.55, y));
        return c + stars(d, t, 0.04, 150.0) * 0.65;
    }
    return vec3(0.0);
}

void main() {
    vec3 d = normalize(viewDir);
    float t = ColorModulator.x * ModelOffset.y;
    int style = int(ColorModulator.y + 0.5);
    vec4 col;
    if (style == 0) col = aurora(d, t);
    else if (style == 1) col = cosmos(d, t);
    else if (style == 2) col = sunset(d, t);
    else if (style == 3) col = neon(d, t);
    else if (style == 5) col = aeroSky(d, t);
    else if (style == 6) col = dreamSky(d, t);
    else if (style == 7) col = weirdSky(d, t);
    else if (style == 8) col = mcWeirdSky(d, t);
    else if (style == 9) col = newYearSky(d, t);
    else if (style == 10) col = pulsarSky(d, t);
    else col = starfall(d, t);

    // fill the lower half: blend into each sky's own lower half across a narrow band at the horizon
    if ((style == 0 || style >= 5) && d.y < 0.06) {
        float k = smoothstep(-0.06, 0.04, d.y);
        vec3 lo = lowerSky(style, d, t);
        col = vec4(mix(lo, col.rgb, k * step(0.001, col.a)), mix(0.97, max(col.a, 0.0), k));
    }

    vec3 rgb = ModelOffset.x > 0.001 ? hueShift(col.rgb, ModelOffset.x) : col.rgb;

    // Custom sky color & 2/3/4-color gradient gamma passed via TextureMat!
    int colorMode = int(TextureMat[0].w + 0.5);
    float strength = clamp(TextureMat[1].w, 0.0, 1.0);
    if (colorMode >= 1 && strength > 0.01) {
        vec3 c1 = TextureMat[0].rgb;
        vec3 c2 = TextureMat[1].rgb;
        vec3 c3 = TextureMat[2].rgb;
        vec3 c4 = TextureMat[3].rgb;
        vec3 gc = c1;
        if (colorMode >= 2) {
            float p = fract(atan(d.z, d.x) / 6.2831853 + d.y * 0.55 + t * 0.045);
            if (colorMode == 2) {
                gc = mix(c1, c2, 0.5 - 0.5 * cos(p * 6.2831853));
            } else if (colorMode == 3) {
                float x = p * 3.0;
                gc = x < 1.0 ? mix(c1, c2, x) : (x < 2.0 ? mix(c2, c3, x - 1.0) : mix(c3, c1, x - 2.0));
            } else {
                float x = p * 4.0;
                gc = x < 1.0 ? mix(c1, c2, x) : (x < 2.0 ? mix(c2, c3, x - 1.0) : (x < 3.0 ? mix(c3, c4, x - 2.0) : mix(c4, c1, x - 3.0)));
            }
        }
        float lum = dot(rgb, vec3(0.299, 0.587, 0.114));
        vec3 recolored = gc * (0.20 + lum * 1.15) + vec3(pow(max(0.0, lum - 0.65), 2.0) * 1.4);
        rgb = mix(rgb, recolored, strength);
    }

    fragColor = vec4(clamp(rgb, 0.0, 1.0), clamp(col.a * ColorModulator.z, 0.0, 1.0));
}
