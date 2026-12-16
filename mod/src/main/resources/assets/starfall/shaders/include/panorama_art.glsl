// Starfall's stylized animated procedural scenes, shared by WebGL2 (launcher) and OpenGL 3.3 (Minecraft 1.21.11).
// p.x is centered and measured in screen heights. p.y runs from ground (0) to sky (1).
const float PI = 3.14159265;

float sfHash(vec2 p) {
    vec3 q = fract(vec3(p.xyx) * .1031);
    q += dot(q, q.yzx + 33.33);
    return fract((q.x + q.y) * q.z);
}
float sfNoise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3. - 2. * f);
    return mix(
        mix(sfHash(i), sfHash(i + vec2(1., 0.)), f.x),
        mix(sfHash(i + vec2(0., 1.)), sfHash(i + vec2(1., 1.)), f.x),
        f.y
    );
}
float sfFbm(vec2 p) {
    float v = 0., a = .52;
    mat2 rot = mat2(.8, -.6, .6, .8);
    for (int i = 0; i < 4; i++) {
        v += a * sfNoise(p);
        p = rot * p * 2.02 + vec2(7.3, 4.1);
        a *= .5;
    }
    return v;
}
mat2 sfRot(float a) {
    float c = cos(a), s = sin(a);
    return mat2(c, -s, s, c);
}
float sfDisk(vec2 p, vec2 center, float radius) {
    return 1. - smoothstep(radius - .0014, radius + .0014, length(p - center));
}
float sfRect(vec2 p, vec2 center, vec2 halfSize) {
    vec2 q = abs(p - center) - halfSize;
    return 1. - smoothstep(-.0012, .0012, max(q.x, q.y));
}
float sfRoundRect(vec2 p, vec2 center, vec2 halfSize, float r) {
    vec2 q = abs(p - center) - (halfSize - vec2(r));
    float d = length(max(q, vec2(0.))) + min(max(q.x, q.y), 0.) - r;
    return 1. - smoothstep(-.0012, .0012, d);
}
float sfLine(vec2 p, vec2 a, vec2 b, float w) {
    vec2 d = b - a;
    float h = clamp(dot(p - a, d) / max(dot(d, d), 1e-6), 0., 1.);
    return 1. - smoothstep(w, w + .0016, length(p - a - h * d));
}
float sfGlow(vec2 p, vec2 c, float r) {
    vec2 q = (p - c) / max(r, 1e-4);
    return exp(-3.5 * dot(q, q));
}
// Crisp anti-aliased trapezoid centered at bottom-middle c, bottom half-width wb, top half-width wt, height h
float sfTrap(vec2 p, vec2 c, float wb, float wt, float h) {
    vec2 q = p - c;
    float u = clamp(q.y / max(h, 1e-4), 0., 1.);
    float hw = mix(wb, wt, u);
    float dx = abs(q.x) - hw;
    float dy = max(-q.y, q.y - h);
    return 1. - smoothstep(-.0014, .0014, max(dx, dy));
}
// Crisp anti-aliased triangle
float sfTri(vec2 p, vec2 a, vec2 b, vec2 c) {
    vec2 e0 = b - a, e1 = c - b, e2 = a - c;
    vec2 v0 = p - a, v1 = p - b, v2 = p - c;
    vec2 pq0 = v0 - e0 * clamp(dot(v0, e0) / max(dot(e0, e0), 1e-6), 0., 1.);
    vec2 pq1 = v1 - e1 * clamp(dot(v1, e1) / max(dot(e1, e1), 1e-6), 0., 1.);
    vec2 pq2 = v2 - e2 * clamp(dot(v2, e2) / max(dot(e2, e2), 1e-6), 0., 1.);
    float s = sign(e0.x * e2.y - e0.y * e2.x);
    vec2 d = min(
        min(vec2(dot(pq0, pq0), s * (v0.x * e0.y - v0.y * e0.x)),
            vec2(dot(pq1, pq1), s * (v1.x * e1.y - v1.y * e1.x))),
        vec2(dot(pq2, pq2), s * (v2.x * e2.y - v2.y * e2.x))
    );
    float sd = -sqrt(d.x) * sign(d.y);
    return 1. - smoothstep(-.0014, .0014, sd);
}
vec3 sfSky(vec2 p, vec3 top, vec3 horizon, vec2 sun, vec3 light, float radius) {
    return mix(horizon, top, smoothstep(.12, 1.0, p.y)) + light * sfGlow(p, sun, radius);
}
float sfGround(vec2 p, float h, float a, float f, float id) {
    float edge = h + a * (sfNoise(vec2(p.x * f, id)) - .48) + a * .21 * sin(p.x * f * 1.6 + id);
    return 1. - smoothstep(edge - .0015, edge + .0015, p.y);
}
float sfCloud(vec2 d) {
    float cloud = sfDisk(d, vec2(-.077, 0.), .054);
    cloud = max(cloud, sfDisk(d, vec2(-.021, .011), .075));
    cloud = max(cloud, sfDisk(d, vec2(.049, .007), .061));
    cloud = max(cloud, sfDisk(d, vec2(.098, -.003), .042));
    return cloud * smoothstep(-.041, -.037, d.y);
}
vec3 sfCloudDeck(vec3 c, vec2 p, float a, float t, vec3 light, vec3 shade, float low, float variation) {
    for (int i = 0; i < 5; i++) {
        float n = float(i);
        float seed = sfHash(vec2(n, 4.));
        float cx = (fract(n * .231 + t * (.022 + seed * .014) / a) * 1.46 - .73) * a;
        vec2 d = (p - vec2(cx, low + seed * variation)) / vec2(.63 + .89 * seed, .63 + .62 * seed);
        d.x += d.y * .25 * (seed - .5);
        c = mix(c, mix(shade, light, smoothstep(-.045, .065, d.y)), sfCloud(d) * .95);
    }
    return c;
}
vec3 sfStarSky(vec3 c, vec2 p, float t, float density) {
    vec2 g = p * 54., id = floor(g);
    float rnd = sfHash(id);
    vec2 delta = fract(g) - vec2(sfHash(id + 7.), sfHash(id + 19.));
    float size = .030 + rnd * .038;
    float star = (1. - smoothstep(size, size + .055, length(delta))) * step(rnd, density);
    float pulse = .40 + .60 * pow(.5 + .5 * sin(t * (1.5 + rnd * 14.) + rnd * 70.), 1.6);
    vec3 tint = mix(vec3(.76, .88, 1.), vec3(1., .91, .80), sfHash(id + 31.));
    c += tint * star * pulse;
    // Crisp stylized 4-point sparkle hero stars
    vec2 g2 = p * 15., id2 = floor(g2);
    float r2 = sfHash(id2 + 53.);
    if (r2 < density * .26) {
        vec2 d2 = fract(g2) - (.22 + .56 * vec2(sfHash(id2 + 11.), sfHash(id2 + 29.)));
        float core = exp(-dot(d2, d2) * 280.);
        float crossH = exp(-abs(d2.y) * 125.) * exp(-abs(d2.x) * 15.);
        float crossV = exp(-abs(d2.x) * 125.) * exp(-abs(d2.y) * 15.);
        float tw = .55 + .45 * sin(t * (1.7 + r2 * 7.) + r2 * 40.);
        vec3 hc = mix(vec3(.74, .92, 1.), vec3(1., .86, .96), sfHash(id2 + 71.));
        c += hc * (core + (crossH + crossV) * .35) * tw * .85;
    }
    return c;
}
vec3 sfWater(vec2 p, float h, float t, vec3 deep, vec3 nearHorizon, float center, vec3 light) {
    float d = max(0., h - p.y);
    float perspective = .13 + sqrt(d) * 1.9;
    float phase = d * 96. - t * 3.0 + sin(p.x * (20. / perspective) + d * 42. + t * 1.3) * 1.5;
    float glint = pow(.5 + .5 * cos(phase), 9.);
    float pattern = .5 + .5 * sin(p.x * 18. + d * 12. + t * 1.2);
    float shaft = exp(-abs(p.x - center + .04 * sin(d * 25. - t * 1.6)) / (.07 + d * .70));
    return mix(nearHorizon, deep, smoothstep(0., .50, d)) + light * glint * (.14 + shaft * .78) * pattern;
}

// =========================================================================
// 1. SPACE: «Планета с кольцами» — Stylized ringed gas giant, orbiting moon & comets
// =========================================================================
vec3 sfSpace(vec2 p, float a, float t) {
    vec2 center = vec2(a * .16, .54);
    float R = .195;

    // Stylized deep indigo-violet gradient + drifting soft nebula ribbons
    vec3 c = sfSky(p, vec3(.018, .024, .085), vec3(.075, .055, .175), vec2(-a * .28, .28), vec3(.14, .18, .38), .95);
    float galY = (p.y - .46) - p.x * .30;
    float band = exp(-galY * galY * 9.0);
    float clouds = sfFbm(p * 3.2 + vec2(t * .025, -t * .012));
    c += mix(vec3(.14, .22, .48), vec3(.34, .16, .48), smoothstep(.3, .75, clouds)) * band * .55;

    // Gentle parallax drifting stars
    c = sfStarSky(c, p + vec2(t * .003, 0.), t, .30);

    // 3 stylized shooting comets streaking gracefully across the cosmos
    for (int i = 0; i < 3; i++) {
        float fi = float(i);
        float cyc = fract(t * (.11 + fi * .035) + fi * .37);
        vec2 head = vec2(-a * .55 + cyc * a * 1.15, .88 - fi * .14 - cyc * .28);
        vec2 tail = head - vec2(.16, -.042);
        float fade = sin(cyc * PI);
        c += vec3(.78, .92, 1.) * sfLine(p, tail, head, .0016) * fade * .85;
        c += vec3(.55, .86, 1.) * sfGlow(p, head, .028) * fade * .95;
    }

    // Ring plane coordinates (tilted -16 deg)
    vec2 q = p - center;
    vec2 rq = sfRot(-.28) * q;
    vec2 rp = vec2(rq.x, rq.y * 3.35);
    float ringR = length(rp);
    float ringPhi = atan(rp.y, rp.x);

    // Multi-band stylized icy rings with Cassini gap + animated orbiting glints
    float rOuter = smoothstep(R * 1.24, R * 1.28, ringR) * (1. - smoothstep(R * 2.28, R * 2.34, ringR));
    float cassini = 1. - smoothstep(.008, .018, abs(ringR - R * 1.84));
    float bands = .55 + .45 * sin(ringR * 170. + .6 * sin(ringPhi * 3. - t * .9));
    float orbitSpark = pow(.5 + .5 * cos(ringPhi * 4. - t * 1.1 + ringR * 18.), 6.);
    vec3 ringCol = mix(vec3(.48, .76, 1.), vec3(.88, .72, 1.), smoothstep(R * 1.26, R * 2.22, ringR));
    ringCol = mix(ringCol, vec3(1., .96, .92), orbitSpark * .55);
    float ringAlpha = rOuter * (1. - cassini * .78) * (.55 + .45 * bands);

    // Shadow of the planet cast onto the back side of the rings
    float shadowMask = 1. - smoothstep(.02, .12, rq.x) * step(0., rq.y) * smoothstep(R * .95, R * .65, abs(rq.y * 2.2));

    // Orbiting moon coordinates (smooth 3D-like elliptical orbit around planet!)
    float mAng = t * .42 + 1.1;
    vec2 mLocal = vec2(cos(mAng) * R * 2.05, sin(mAng) * R * .52);
    vec2 mPos = center + sfRot(.28) * mLocal;
    bool moonFront = sin(mAng) < 0.;
    float mRad = .034 + (moonFront ? .006 : -.004);

    // Back half of rings (behind planet)
    if (rq.y > 0.) {
        c = mix(c, ringCol * (.35 + .65 * shadowMask), ringAlpha * .88);
    }
    // Moon behind planet
    if (!moonFront) {
        float mm = sfDisk(p, mPos, mRad);
        c += vec3(.35, .58, .92) * sfGlow(p, mPos, .09) * .45;
        vec3 mCol = mix(vec3(.24, .32, .52), vec3(.86, .92, 1.), smoothstep(-.025, .025, -(p.x - mPos.x) + (p.y - mPos.y) * .4));
        c = mix(c, mCol, mm);
    }

    // Planet body (crisp stylized banded gas giant, rotating smoothly!)
    float pMask = sfDisk(q, vec2(0.), R);
    if (pMask > 0.001) {
        vec2 pq = sfRot(-.28) * (q / R);
        float lat = pq.y;
        float drift = t * .18;
        float wave = .04 * sin(pq.x * 5. + drift) + .025 * sin(pq.y * 14. - drift * 1.4);
        // Clean stylized graphic stripes (Kurzgesagt / Alto style!)
        float b1 = smoothstep(-.55, -.25, lat + wave);
        float b2 = smoothstep(-.12, .05, lat - wave * .8);
        float b3 = smoothstep(.22, .45, lat + wave * 1.1);
        vec3 pCol = vec3(.14, .22, .48);
        pCol = mix(pCol, vec3(.28, .48, .82), b1);
        pCol = mix(pCol, vec3(.58, .76, .98), b2 * (1. - b3));
        pCol = mix(pCol, vec3(.42, .36, .76), b3);
        // Stylized swirling storm oval gliding across planet face
        float stormX = mod(pq.x + 1.4 - drift * .35, 2.8) - 1.4;
        float storm = 1. - smoothstep(.14, .22, length(vec2((stormX) * .8, (pq.y + .18) * 1.9)));
        pCol = mix(pCol, vec3(.86, .74, 1.), storm * .65);
        // Crisp 2-tone stylized terminator shading + bright sunlit crescent rim
        vec2 lightDir = normalize(vec2(-.72, .52));
        float ndl = dot(pq, lightDir);
        float shade = mix(.18, 1.05, smoothstep(-.35, .42, ndl));
        float rim = pow(clamp(length(pq), 0., 1.), 3.2) * smoothstep(-.1, .8, ndl);
        pCol = pCol * shade + vec3(.55, .86, 1.) * rim * .65;
        c = mix(c, pCol, pMask);
    }
    // Atmospheric glow ring around planet
    c += vec3(.34, .68, 1.) * sfGlow(q, vec2(0.), R * 1.55) * .28 * (1. - pMask * .7);

    // Front half of rings (passing crisply IN FRONT of planet!)
    if (rq.y <= 0.) {
        c = mix(c, ringCol, ringAlpha * .94);
    }
    // Moon in front of planet
    if (moonFront) {
        float mm = sfDisk(p, mPos, mRad);
        c += vec3(.38, .64, 1.) * sfGlow(p, mPos, .10) * .50;
        vec3 mCol = mix(vec3(.24, .32, .52), vec3(.90, .95, 1.), smoothstep(-.025, .025, -(p.x - mPos.x) + (p.y - mPos.y) * .4));
        c = mix(c, mCol, mm);
    }

    // Subtle dark silhouette planetary horizon at bottom-left for depth
    c = mix(c, vec3(.018, .026, .062), sfGround(p, .065, .045, 2.4, 3.) * .92);
    return c;
}

// =========================================================================
// 2. OLED: «Горизонт событий» — Pure OLED black hole with live swirling accretion disk
// =========================================================================
vec3 sfOled(vec2 p, float a, float t) {
    vec2 center = vec2(a * .14, .50);
    float R = .142;
    vec2 q = p - center;
    float r = length(q);
    float ang = atan(q.y, q.x);

    // Pure pitch-black OLED void with subtle crisp stars
    vec3 c = vec3(0.);
    c = sfStarSky(c, p, t, .14) * smoothstep(R * 1.15, R * 2.4, r);

    // Soft distant blue-silver halo glow strictly around the black hole
    c += vec3(.06, .16, .30) * sfGlow(q, vec2(0.), .46);

    // Gravitationally lensed upper & lower luminous light arches (curving smoothly around the event horizon)
    float archBand = exp(-abs(r - R * 1.18) * 32.);
    float archSwirl = .65 + .35 * sin(ang * 3. - t * 2.2);
    float doppler = .72 + .42 * cos(ang + .55);
    c += mix(vec3(.32, .74, 1.), vec3(.95, .98, 1.), archBand) * archBand * archSwirl * doppler * .92;
    // Secondary crisp gold-white inner photon ring
    c += vec3(.92, .86, 1.) * exp(-abs(r - R * 1.03) * 95.) * 1.1;

    // Swirling tilted accretion disk (back half)
    vec2 dq = sfRot(-.22) * q;
    vec2 dp = vec2(dq.x, dq.y * 3.8);
    float dr = length(dp);
    float dPhi = atan(dp.y, dp.x);
    float diskMask = smoothstep(R * 1.08, R * 1.20, dr) * (1. - smoothstep(R * 2.85, R * 3.35, dr));
    float spiral1 = .5 + .5 * sin(dPhi * 3. - t * 2.4 + dr * 38.);
    float spiral2 = .5 + .5 * cos(dPhi * 5. - t * 3.6 + dr * 62.);
    float streaks = smoothstep(.18, .92, spiral1 * .65 + spiral2 * .35);
    float diskDoppler = .65 + .55 * smoothstep(.35, -.35, dq.x);
    vec3 diskCol = mix(vec3(.88, .96, 1.), vec3(.24, .64, 1.), smoothstep(R * 1.15, R * 2.25, dr));
    diskCol = mix(diskCol, vec3(1., .68, .36), smoothstep(R * 2.05, R * 3.05, dr) * .72);
    vec3 diskLight = diskCol * diskMask * (.32 + .95 * streaks) * diskDoppler;

    if (dq.y > 0.) c += diskLight;

    // Pure black Event Horizon shadow disc
    float hole = sfDisk(q, vec2(0.), R);
    c = mix(c, vec3(0.), hole);

    // Crisp front accretion disk passing across the event horizon
    if (dq.y <= 0.) {
        c = mix(c, c + diskLight * 1.15, smoothstep(0., .015, -dq.y));
    }
    return c;
}

// =========================================================================
// 3. MIDNIGHT: «Маяк» — Coastal cliff, iconic striped lighthouse, sweeping beam & moonlit sea
// =========================================================================
vec3 sfMidnight(vec2 p, float a, float t) {
    vec2 moon = vec2(a * .26, .79);
    float seaH = .34;
    vec3 c = sfSky(p, vec3(.012, .028, .092), vec3(.12, .24, .40), moon, vec3(.22, .34, .54), .60);
    c = sfStarSky(c, p, t, .26);

    // Stylized drifting midnight clouds
    c = sfCloudDeck(c, p, a, t * .45, vec3(.22, .36, .54), vec3(.06, .12, .24), .56, .26);

    // Crisp full moon with stylized craters
    c += vec3(.32, .52, .84) * sfGlow(p, moon, .20) * .58;
    float mDisk = sfDisk(p, moon, .068);
    vec3 mCol = vec3(.94, .97, 1.);
    mCol = mix(mCol, vec3(.74, .82, .94), sfDisk(p, moon + vec2(.022, -.018), .018) * .55);
    mCol = mix(mCol, vec3(.76, .84, .95), sfDisk(p, moon + vec2(-.020, .016), .012) * .45);
    mCol = mix(mCol, vec3(.78, .86, .96), sfDisk(p, moon + vec2(.006, .026), .009) * .35);
    c = mix(c, mCol, mDisk);

    // Animated moonlit ocean with layered rolling waves
    if (p.y < seaH) {
        c = sfWater(p, seaH, t, vec3(.010, .042, .098), vec3(.08, .22, .38), moon.x, vec3(.52, .78, 1.));
        // Subtle stylized rolling wave crests
        for (int w = 0; w < 3; w++) {
            float fw = float(w);
            float wy = seaH - .05 - fw * .095 + .012 * sin(p.x * (7. + fw * 3.) + t * (1.2 + fw * .4) + fw);
            float crest = exp(-abs(p.y - wy) * 140.) * (.35 + .35 * sin(p.x * 12. - t * 1.8));
            c += vec3(.42, .68, .92) * crest * .42;
        }
    }

    // Lighthouse position on left-center coastal cliff
    vec2 towerBase = vec2(-a * .18, .35);
    vec2 lantern = towerBase + vec2(0., .255);

    // Real 3D-perspective sweeping volumetric golden lighthouse beam!
    float sweep = sin(t * .92);
    float forwardFlash = exp(-sweep * sweep * 14.); // bright lens flare when beam faces viewer!
    // Right/left rotating beam cone
    vec2 ray = p - lantern;
    float beamDirX = sweep >= 0. ? 1. : -1.;
    float beamLen = max(.22, abs(sweep)) * 1.15;
    vec2 dir = normalize(vec2(beamDirX * max(.12, abs(sweep)), -.10 + .08 * cos(t * .92)));
    float along = dot(ray, dir);
    float perp = abs(ray.x * dir.y - ray.y * dir.x);
    float cone = (1. - smoothstep(.010, .028 + max(0., along) * .16, perp))
               * smoothstep(0., .03, along) * (1. - smoothstep(beamLen * .4, beamLen, along));
    c += vec3(1., .80, .42) * cone * .58;
    // Counter-beam (fainter opposite lens)
    float along2 = dot(ray, -dir);
    float cone2 = (1. - smoothstep(.010, .028 + max(0., along2) * .15, perp))
                * smoothstep(0., .03, along2) * (1. - smoothstep(beamLen * .35, beamLen * .85, along2));
    c += vec3(1., .76, .38) * cone2 * .32;

    // Warm beam reflection shimmering on ocean below
    if (p.y < seaH) {
        float beamWaterX = lantern.x + sweep * .48;
        c += vec3(1., .74, .34) * exp(-abs(p.x - beamWaterX) * 4.5) * smoothstep(0., seaH, p.y) * .22;
    }

    // Dramatic coastal rocky cliff silhouette
    float cliffY = .34 + .065 * exp(-pow((p.x - towerBase.x) * 3.8, 2.)) + .018 * sin(p.x * 16.) * exp(-abs(p.x - towerBase.x) * 3.);
    float cliff = (1. - smoothstep(cliffY - .0015, cliffY + .0015, p.y)) * (1. - smoothstep(.24, .44, p.x - towerBase.x));
    c = mix(c, vec3(.026, .048, .088), cliff);
    // Moonlit highlight edge on cliff
    c += vec3(.22, .38, .58) * exp(-abs(p.y - cliffY) * 95.) * (1. - smoothstep(.20, .38, p.x - towerBase.x)) * .45;

    // Iconic stylized tapered striped Lighthouse tower!
    float body = sfTrap(p, towerBase, .040, .024, .23);
    float stripe = step(.5, fract((p.y - towerBase.y) * 14.));
    vec3 towerCol = mix(vec3(.88, .91, .96), vec3(.78, .22, .24), stripe);
    // Lit on moon-facing right side, shaded navy on left
    float towerShade = mix(.38, 1.0, smoothstep(-.03, .025, p.x - towerBase.x));
    c = mix(c, towerCol * towerShade, body);

    // Keeper's cottage next to lighthouse with warm cozy lit window
    vec2 hut = towerBase + vec2(-.072, .016);
    c = mix(c, vec3(.08, .13, .22), sfRect(p, hut, vec2(.032, .024)));
    c = mix(c, vec3(.14, .20, .32), sfTrap(p, hut + vec2(0., .022), .038, .010, .022));
    c = mix(c, vec3(1., .78, .38), sfRect(p, hut + vec2(.006, 0.), vec2(.007, .009)));

    // Balcony gallery, glowing lantern room & conical roof spire
    c = mix(c, vec3(.05, .09, .16), sfRect(p, lantern + vec2(0., -.024), vec2(.033, .006)));
    c = mix(c, vec3(1., .90, .58), sfRect(p, lantern, vec2(.021, .018)));
    c = mix(c, vec3(.06, .10, .18), sfTrap(p, lantern + vec2(0., .018), .028, .002, .026));
    c = mix(c, vec3(.24, .34, .48), sfLine(p, lantern + vec2(0., .044), lantern + vec2(0., .060), .002));

    // Bright golden lens flare pulsing when the rotating beam sweeps past us
    c += vec3(1., .84, .48) * sfGlow(p, lantern, .09 + .07 * forwardFlash) * (.65 + .65 * forwardFlash);
    return c;
}

// =========================================================================
// 4. GRAPHITE: «Графитовый цех» — Rich stylized industrial forge hall, gantry crane & sparks
// =========================================================================
vec3 sfGraphite(vec2 p, float a, float t) {
    vec3 c = mix(vec3(.048, .056, .070), vec3(.115, .132, .158), smoothstep(0., 1., p.y));

    // Brushed titanium wall panels & subtle horizontal architectural seams
    float panel = .90 + .10 * smoothstep(.03, .16, fract(p.x * 4.5 + .5));
    float seam = 1. - .12 * (1. - smoothstep(.003, .008, abs(fract(p.y * 5.) - .5)));
    c *= panel * seam;

    // Far industrial wall silhouettes (silos, machinery bays, catwalk rail)
    c = mix(c, vec3(.062, .072, .088), sfRect(p, vec2(-a * .24, .36), vec2(.11, .16)));
    c = mix(c, vec3(.058, .068, .084), sfRect(p, vec2(a * .26, .39), vec2(.13, .19)));
    c = mix(c, vec3(.082, .094, .112), sfRect(p, vec2(0., .44), vec2(a, .012)));
    // Subtle glowing cyan industrial status displays on workshop wall
    c += vec3(.22, .68, .88) * sfGlow(p, vec2(-a * .24, .37), .06) * (.45 + .20 * sin(t * 2.1));
    c = mix(c, vec3(.34, .82, 1.), sfRect(p, vec2(-a * .24, .37), vec2(.028, .014)) * .72);
    c += vec3(.22, .68, .88) * sfGlow(p, vec2(a * .26, .41), .055) * (.45 + .20 * cos(t * 1.7));
    c = mix(c, vec3(.34, .82, 1.), sfRect(p, vec2(a * .26, .41), vec2(.024, .012)) * .68);

    // Volumetric diagonal skylight shafts pouring across the hall
    for (int s = 0; s < 4; s++) {
        float fs = float(s);
        float wx = -a * .34 + fs * a * .24;
        float sway = .018 * sin(t * .55 + fs);
        float shaftCoord = (p.x - wx + (p.y - .96) * .52 + sway);
        float shaft = exp(-shaftCoord * shaftCoord * 36.) * smoothstep(.18, .96, p.y);
        c += vec3(.28, .35, .45) * shaft * (.44 + .12 * sin(t * .8 + fs * 1.4));
        c = mix(c, vec3(.62, .74, .88), sfRect(p, vec2(wx, .95), vec2(.072, .024)) * .78);
    }

    // Steel roof truss & upper horizontal crane rail girder
    c = mix(c, vec3(.062, .072, .086), sfRect(p, vec2(0., .84), vec2(a, .020)));
    c = mix(c, vec3(.22, .26, .32), sfRect(p, vec2(0., .856), vec2(a, .0035)));
    float trussX = fract(p.x * 4.5);
    float strut1 = 1. - smoothstep(.022, .036, abs(trussX - (p.y - .84) * 7.5));
    float strut2 = 1. - smoothstep(.022, .036, abs((1. - trussX) - (p.y - .84) * 7.5));
    c = mix(c, vec3(.055, .064, .078), max(strut1, strut2) * step(.84, p.y) * step(p.y, .97));

    // Animated overhead gantry crane trolley gliding smoothly back & forth!
    float craneX = sin(t * .36) * a * .26;
    c = mix(c, vec3(.18, .22, .27), sfRect(p, vec2(craneX, .802), vec2(.068, .024)));
    c = mix(c, vec3(.34, .40, .48), sfRect(p, vec2(craneX, .818), vec2(.060, .005)));
    c = mix(c, vec3(.22, .26, .32), sfLine(p, vec2(craneX - .024, .78), vec2(craneX - .024, .60), .0024));
    c = mix(c, vec3(.22, .26, .32), sfLine(p, vec2(craneX + .024, .78), vec2(craneX + .024, .60), .0024));
    c = mix(c, vec3(.14, .17, .21), sfTrap(p, vec2(craneX, .545), .030, .042, .058));
    c += vec3(1., .56, .18) * sfGlow(p, vec2(craneX + .048, .825), .055) * (.55 + .45 * sin(t * 5.2));
    c = mix(c, vec3(1., .76, .32), sfDisk(p, vec2(craneX + .048, .825), .007));

    // Monumental architectural graphite support columns + diagonal knee braces
    for (int k = 0; k < 2; k++) {
        float side = k == 0 ? -1. : 1.;
        float colX = side * a * .41;
        c = mix(c, vec3(.048, .055, .068), sfRect(p, vec2(colX, .50), vec2(.055, .52)));
        c = mix(c, vec3(.24, .28, .35), sfRect(p, vec2(colX - side * .050, .50), vec2(.006, .52)));
        c = mix(c, vec3(.062, .072, .086), sfLine(p, vec2(colX - side * .045, .68), vec2(colX - side * .16, .84), .012));
    }

    // Workshop floor deck, heavy forge anvil silhouette & glowing molten hearth
    c = mix(c, vec3(.048, .056, .068), step(p.y, .20));
    c = mix(c, vec3(.20, .24, .30), sfRect(p, vec2(0., .20), vec2(a, .005)));
    vec2 forge = vec2(a * .10, .205);
    float forgePulse = .74 + .26 * sin(t * 2.8) * cos(t * 1.3);
    c += vec3(.98, .44, .14) * sfGlow(p, forge + vec2(0., .06), .42) * forgePulse * .78;
    // Forge furnace hood silhouette above hearth
    c = mix(c, vec3(.065, .075, .090), sfTrap(p, forge + vec2(0., .20), .16, .07, .14));
    c = mix(c, vec3(1., .70, .30), sfRoundRect(p, forge, vec2(.16, .013), .006));

    // 28 animated rising glowing welding sparks & forge embers
    for (int i = 0; i < 28; i++) {
        float fi = float(i), seed = sfHash(vec2(fi, 19.));
        float age = fract(seed + t * (.26 + seed * .28));
        float sx = forge.x + (sfHash(vec2(fi, 7.)) - .5) * .44 + (seed - .5) * age * .58 + sin(t * 2.5 + fi) * .025;
        float sy = .21 + age * (.40 + seed * .44) - age * age * .14;
        vec2 sp = vec2(sx, sy);
        vec2 vel = vec2((seed - .5) * .020, .026);
        c += mix(vec3(1., .46, .14), vec3(1., .88, .44), 1. - age) * sfLine(p, sp, sp - vel, .0017) * (1. - age) * .95;
    }
    return c;
}

// =========================================================================
// 5. NEBULA: «Аметистовая туманность» — Swirling amethyst clouds & bold faceted crystals
// =========================================================================
vec3 sfNebula(vec2 p, float a, float t) {
    vec3 c = sfSky(p, vec3(.032, .012, .086), vec3(.11, .036, .19), vec2(a * .12, .56), vec3(.24, .08, .34), .95);

    // Dual-layer flowing stylized amethyst nebula clouds
    float f1 = sfFbm(p * 2.5 + vec2(-t * .09, t * .04));
    float f2 = sfFbm(p * 5.0 + vec2(f1 * 1.5, -t * .11));
    float mask = smoothstep(.26, .84, f1 * .55 + f2 * .45);
    vec3 colA = vec3(.22, .18, .68);
    vec3 colB = vec3(.68, .20, .82);
    vec3 colC = vec3(.96, .56, .88);
    vec3 neb = mix(colA, colB, smoothstep(.28, .72, f1));
    neb = mix(neb, colC, smoothstep(.64, .92, f2) * .50);
    c += neb * mask * .82;

    // Flowing luminous cosmic energy ribbon
    float rib = sin(p.y * 11. + p.x * 4.0 + f1 * 3.6 - t * .85);
    c += vec3(.60, .30, .96) * pow(.5 + .5 * rib, 6.) * sfGlow(p, vec2(0., .54), .95) * .42;
    c = sfStarSky(c, p, t, .32);

    // Floating animated arcane crystal motes drifting gently upward
    for (int i = 0; i < 16; i++) {
        float fi = float(i), seed = sfHash(vec2(fi, 41.));
        float mx = (sfHash(vec2(fi, 13.)) - .5) * a * .92 + sin(t * .9 + fi) * .025;
        float my = fract(seed + t * (.05 + seed * .06)) * .88;
        float pulse = .55 + .45 * sin(t * 2.8 + fi * 1.7);
        c += vec3(.86, .62, 1.) * sfGlow(p, vec2(mx, my), .024) * pulse * .65;
        c = mix(c, vec3(1., .90, 1.), sfDisk(p, vec2(mx, my), .003 + seed * .003) * pulse);
    }

    // Bold faceted stylized Amethyst Crystal Clusters rising from bottom-left & bottom-right corners!
    for (int k = 0; k < 8; k++) {
        float fk = float(k);
        float side = k < 4 ? -1. : 1.;
        float idx = mod(fk, 4.);
        float cx = side * a * (.47 - idx * .068);
        float h = .38 - idx * .065 + .03 * sfHash(vec2(fk, 3.));
        float w = .072 - idx * .009;
        float tilt = -side * (.28 - idx * .09);
        vec2 cp = sfRot(tilt) * (p - vec2(cx, -.04));
        // Clean hexagonal prism crystal (vertical body + pointed pyramid cap, split into lit/shaded facets!)
        float capY = h * .72;
        float bodyL = sfTrap(cp, vec2(-w * .5, 0.), w * .5, w * .45, capY);
        float bodyR = sfTrap(cp, vec2(w * .5, 0.), w * .5, w * .45, capY);
        float capL = step(capY, cp.y) * step(cp.y, h) * step(-w * .95 * (1. - (cp.y - capY) / max(h - capY, .01)), cp.x) * step(cp.x, 0.);
        float capR = step(capY, cp.y) * step(cp.y, h) * step(0., cp.x) * step(cp.x, w * .95 * (1. - (cp.y - capY) / max(h - capY, .01)));
        float leftF = max(bodyL, capL);
        float rightF = max(bodyR, capR);
        float tipGlow = sfGlow(cp, vec2(0., h * .85), .095) * (.58 + .42 * sin(t * 2.0 + fk * 1.3));
        vec3 litCol = mix(vec3(.44, .18, .76), vec3(.94, .64, 1.), smoothstep(0., h, cp.y));
        vec3 darkCol = mix(vec3(.18, .06, .38), vec3(.54, .22, .78), smoothstep(0., h, cp.y));
        c = mix(c, litCol, leftF);
        c = mix(c, darkCol, rightF);
        // Bright specular center ridge & crystal bevel highlight
        c += vec3(1., .86, 1.) * sfLine(cp, vec2(0., .02), vec2(0., h), .0024) * .85;
        c += vec3(.86, .50, 1.) * tipGlow * .62;
    }
    return c;
}

// =========================================================================
// 6. GLASS: «Стеклянные волны» — Silky Apple iOS 26 Liquid Glass ribbons & lens spheres
// =========================================================================
vec3 sfGlass(vec2 p, float a, float t) {
    // Deep velvety Apple-studio gradient backdrop with slowly breathing luminous orbs
    vec3 c = mix(vec3(.028, .085, .22), vec3(.018, .042, .13), smoothstep(0., 1., p.y));
    c += vec3(.08, .44, .82) * sfGlow(p, vec2(-a * .30 + sin(t * .24) * .08, .78), .95);
    c += vec3(.42, .16, .74) * sfGlow(p, vec2(a * .32 - cos(t * .20) * .08, .22), .90);
    c += vec3(.08, .62, .68) * sfGlow(p, vec2(sin(t * .28) * .12, .50), .72) * .48;
    c += vec3(.86, .44, .68) * sfGlow(p, vec2(a * .14, .66 + cos(t * .25) * .06), .60) * .28;

    // 5 broad, sculptural translucent 3D liquid-glass ribbons (silky refractive body + crisp thin specular edge)
    for (int i = 0; i < 5; i++) {
        float fi = float(i);
        float wave = .16 + fi * .17
            + .095 * sin(p.x * (2.2 + fi * .15) + t * (.46 + fi * .06) + fi * 1.1)
            + .035 * cos(p.x * 4.4 - t * (.32 + fi * .04) + fi * 1.5)
            + p.x * (.14 - fi * .025);
        float d = p.y - wave;
        // Wide smooth translucent frosted glass ribbon body (brighter near top ridge, fading smoothly downward)
        float body = smoothstep(-.16, -.002, d) * (1. - smoothstep(.002, .055, d));
        float thickGrad = smoothstep(-.16, 0., d);
        vec3 glassCol = mix(vec3(.12, .52, .88), vec3(.62, .42, .96), fi * .22);
        glassCol = mix(glassCol, vec3(.34, .88, .94), .5 + .5 * sin(p.x * 1.8 + t * .38 + fi));
        glassCol = mix(glassCol, vec3(.98, .76, .88), smoothstep(.4, 1., thickGrad) * .24);
        c = mix(c, glassCol, body * (.28 + .32 * thickGrad));

        // Delicate razor-thin specular glass rim + subtle chromatic cyan/rose refraction halo
        float rim = exp(-abs(d) * 195.) * (.55 + .35 * sin(p.x * 4.5 + t * 1.2 + fi));
        float prismC = exp(-abs(d - .005) * 145.) * .35;
        float prismM = exp(-abs(d + .005) * 145.) * .35;
        c += vec3(.92, .97, 1.) * rim * .82;
        c += vec3(.28, .92, 1.) * prismC + vec3(1., .56, .88) * prismM;
    }

    // Floating translucent liquid-glass lens droplets drifting gently upward
    for (int j = 0; j < 7; j++) {
        float fj = float(j), seed = sfHash(vec2(fj, 33.));
        vec2 bc = vec2(
            (sfHash(vec2(fj, 8.)) - .5) * a * .85 + sin(t * .62 + fj) * .035,
            fract(seed + t * (.042 + seed * .028)) * 1.24 - .12
        );
        float br = .030 + seed * .036;
        vec2 bd = (p - bc) / br;
        float r = length(bd);
        if (r < 1.05) {
            float rim = (1. - smoothstep(.04, .14, abs(r - .95))) * .68;
            float specTop = exp(-26. * dot(bd - vec2(-.38, .44), bd - vec2(-.38, .44))) * .82;
            float specBot = exp(-20. * dot(bd - vec2(.34, -.40), bd - vec2(.34, -.40))) * .38;
            c = mix(c, c * 1.14 + vec3(.10, .18, .28), (1. - smoothstep(.92, 1.0, r)) * .22);
            c += vec3(.78, .96, 1.) * rim + vec3(1.) * specTop + vec3(.90, .74, 1.) * specBot;
        }
    }
    return c;
}

// =========================================================================
// UNTOUCHED: Frutiger Aero (style == 7)
// =========================================================================
vec3 sfAero(vec2 p, float a, float t) {
    vec2 sun = vec2(-a * .28, .84);
    vec3 c = sfSky(p, vec3(.117, .53, .81), vec3(.62, .85, .84), sun, vec3(.26, .25, .097), .49);
    c = mix(c, vec3(1., .97, .76), sfDisk(p, sun, .045));
    c = sfCloudDeck(c, p, a, t, vec3(.97, .996, 1.), vec3(.66, .83, .91), .60, .29);
    float hill = .30 + .07 * sin(p.x * 4.1 - .65) + .023 * sin(p.x * 9.5);
    float hill2 = .14 + .106 * sin(p.x * 3.2 - 2.3) + .021 * sin(p.x * 10.);
    c = mix(c, vec3(.64, .77, .46), sfGround(p, .34, .09, 8., 19.) * .74);
    float sunlit = sfNoise(vec2(p.x * 4.1 - t * .09, p.y * 15.5));
    c = mix(c, mix(vec3(.24, .60, .29), vec3(.54, .77, .38), smoothstep(.03, .40, p.y)) * (.85 + .21 * sunlit), 1. - smoothstep(hill - .0015, hill + .0015, p.y));
    c = mix(c, mix(vec3(.13, .38, .25), vec3(.44, .69, .35), smoothstep(.01, .28, p.y)) * (.89 + .15 * sunlit), 1. - smoothstep(hill2 - .0015, hill2 + .0015, p.y));
    c += vec3(.31, .52, .24) * exp(-abs(p.y - hill2) * 77.) * .50;
    for (int i = 0; i < 9; i++) {
        float ii = float(i), n = sfHash(vec2(ii, 9.));
        vec2 b = vec2((sfHash(vec2(ii, 2.)) - .5) * a + .02 * sin(t * 1.22 + ii), fract(n + t * (.088 + .038 * n)) * 1.24 - .12);
        vec2 d = (p - b) / (.018 + .039 * n);
        float r = length(d);
        if (r > 1.1) continue;
        vec3 rim = mix(vec3(.73, 1., .89), vec3(.95, .69, .90), smoothstep(-.7, .6, d.y));
        c = mix(c, rim, (1. - smoothstep(.054, .145, abs(r - 1.))) * .71);
        c += vec3(.65, .72, .72) * exp(-38. * dot(d - vec2(-.47, .55), d - vec2(-.47, .55))) * .71;
    }
    return c;
}

// =========================================================================
// 7. DREAMCORE: «Лестница в облака» — Monumental white staircase ascending into pastel clouds
// =========================================================================
vec3 sfDream(vec2 p, float a, float t) {
    vec2 sun = vec2(a * .12, .76);
    vec3 c = sfSky(p, vec3(.40, .58, .92), vec3(.98, .80, .88), sun, vec3(.28, .24, .26), .85);

    // Rotating ethereal golden god rays
    float ang = atan(p.y - sun.y, p.x - sun.x);
    float rays = pow(.5 + .5 * sin(ang * 12. + t * .25), 4.) * sfGlow(p, sun, .95);
    c += vec3(.32, .26, .28) * rays * .70;
    c = mix(c, vec3(1., .98, .92), sfDisk(p, sun, .072));
    c = sfStarSky(c, p, t, .12 * smoothstep(.55, .95, p.y));

    // Upper drifting sunlit pastel clouds
    c = sfCloudDeck(c, p, a, t * .55, vec3(1., .97, .98), vec3(.80, .78, .95), .56, .28);

    // Back billowing cloud sea at the base of the stairway
    float cloudSea1 = .26 + .045 * sin(p.x * 4.5 + t * .32) + .025 * cos(p.x * 9.2 - t * .25);
    c = mix(c, mix(vec3(.82, .74, .92), vec3(1., .93, .96), smoothstep(.08, .32, p.y)), 1. - smoothstep(cloudSea1 - .004, cloudSea1 + .004, p.y));

    // Glowing luminous Archway / Doorway waiting at the top of the clouds!
    vec2 portal = vec2(a * .12, .72);
    float pPulse = .78 + .22 * sin(t * 1.5);
    c += vec3(1., .92, .82) * sfGlow(p, portal, .22) * pPulse * .78;
    float archOuter = max(sfRect(p, portal - vec2(0., .018), vec2(.048, .052)), sfDisk(p, portal + vec2(0., .034), .048));
    float archInner = max(sfRect(p, portal - vec2(0., .018), vec2(.036, .048)), sfDisk(p, portal + vec2(0., .034), .036));
    c = mix(c, vec3(.88, .86, .96), archOuter);
    c = mix(c, vec3(1., .98, .92), archInner);

    // Monumental stylized Perspective White Marble Staircase curving gracefully up to the portal!
    for (int i = 15; i >= 0; i--) {
        float u = float(i) / 15.; // 0 = foreground bottom, 1 = top portal
        float cx = mix(-a * .08, portal.x, pow(u, .88)) + sin(u * PI) * .07;
        float sy = mix(.04, .655, pow(u, .82));
        float sw = mix(.22, .044, u);
        float sh = mix(.024, .009, u);
        // Shaded marble riser + bright sunlit top tread
        float riser = sfRect(p, vec2(cx, sy), vec2(sw, sh));
        float tread = sfRect(p, vec2(cx, sy + sh), vec2(sw * 1.03, sh * .38));
        vec3 riserCol = mix(vec3(.76, .74, .90), vec3(.90, .86, .96), u);
        vec3 treadCol = vec3(1., .98, .96);
        c = mix(c, riserCol, riser);
        c = mix(c, treadCol, tread);
        // Side marble railing posts along both edges of the stairs
        float postH = sh * 2.2;
        c = mix(c, vec3(.94, .92, .98), sfRect(p, vec2(cx - sw * .96, sy + postH * .5), vec2(.006 * (1. - u * .65), postH)));
        c = mix(c, vec3(.84, .82, .94), sfRect(p, vec2(cx + sw * .96, sy + postH * .5), vec2(.006 * (1. - u * .65), postH)));
    }

    // Front fluffy multi-lobed cumulus cloud banks drifting smoothly along the bottom of the stairs
    for (int k = 0; k < 5; k++) {
        float fk = float(k), seed = sfHash(vec2(fk, 14.));
        float cx = (fract(fk * .21 + t * .016) * 1.48 - .74) * a;
        float cy = .08 + .06 * seed;
        vec2 cd = (p - vec2(cx, cy)) / vec2(1.45 + .55 * seed, 1.30 + .45 * seed);
        float cl = sfCloud(cd);
        c = mix(c, mix(vec3(.86, .82, .95), vec3(1., .98, .99), smoothstep(-.04, .06, cd.y)), cl * .94);
    }

    // Floating dreamy golden sparkles rising near the staircase
    for (int s = 0; s < 12; s++) {
        float fs = float(s), seed = sfHash(vec2(fs, 51.));
        vec2 sp = vec2(portal.x + (seed - .5) * .65 + sin(t + fs) * .02, fract(seed + t * .07) * .85);
        c += vec3(1., .96, .88) * sfGlow(p, sp, .018) * (.5 + .5 * sin(t * 2.5 + fs));
    }
    return c;
}

// =========================================================================
// 8. WEIRDCORE: «Пустое поле» — Liminal rolling meadow, swaying grass & eerie dusk
// =========================================================================
vec3 sfWeird(vec2 p, float a, float t) {
    float horizon = .42;
    vec2 orb = vec2(a * .14, .62);

    // Surreal muted teal-sage to dusty twilight sky
    vec3 c = sfSky(p, vec3(.16, .24, .30), vec3(.58, .62, .54), orb, vec3(.18, .16, .14), .85);
    c = sfCloudDeck(c, p, a, t * .55, vec3(.78, .76, .68), vec3(.44, .50, .48), .52, .22);

    // Eerie surreal pale orb with double halo hanging quietly over the empty horizon
    c += vec3(.86, .88, .78) * sfGlow(p, orb, .22) * (.55 + .18 * sin(t * 1.3));
    c = mix(c, vec3(.96, .97, .90), sfDisk(p, orb, .048));
    float haloRing = 1. - smoothstep(.0015, .0045, abs(length(p - orb) - (.092 + .008 * sin(t * .9))));
    c = mix(c, vec3(.88, .90, .82), haloRing * .45);

    // Vast endless rolling empty field with animated wind-swept grass waves!
    float hillFar = horizon + .035 * sin(p.x * 2.4 + .6) + .014 * sin(p.x * 5.8);
    float hillNear = .26 + .042 * sin(p.x * 2.1 - 1.2) + .012 * cos(p.x * 4.5);
    float farMask = 1. - smoothstep(hillFar - .0016, hillFar + .0016, p.y);
    float nearMask = 1. - smoothstep(hillNear - .0016, hillNear + .0016, p.y);

    float grassWave = .5 + .5 * sin(p.x * 16. - t * 2.1 + p.y * 28. + sfNoise(p * 6.) * 2.2);
    vec3 farField = mix(vec3(.22, .34, .26), vec3(.42, .50, .36), smoothstep(.18, hillFar, p.y)) + vec3(.05, .07, .03) * grassWave;
    vec3 nearField = mix(vec3(.11, .20, .15), vec3(.32, .42, .28), smoothstep(0., hillNear, p.y)) + vec3(.06, .09, .04) * grassWave;
    c = mix(c, farField, farMask);
    c = mix(c, nearField, nearMask);
    // Soft liminal horizon mist band
    c = mix(c, vec3(.66, .70, .62), exp(-abs(p.y - hillFar) * 28.) * .42);

    // Receding minimalist line of lone wooden utility poles into the horizon
    vec2 prevPost = vec2(0.);
    for (int i = 0; i < 6; i++) {
        float fi = float(i), shrink = pow(.66, fi);
        float px = -a * .42 + fi * a * .105 * (1. - fi * .04);
        float base = mix(.16, hillFar - .01, fi / 5.);
        float top = base + .38 * shrink;
        float pole = sfLine(p, vec2(px, base), vec2(px, top), .0065 * shrink + .0008);
        pole = max(pole, sfLine(p, vec2(px - .045 * shrink, top - .022 * shrink), vec2(px + .045 * shrink, top - .022 * shrink), .003 * shrink));
        c = mix(c, vec3(.12, .16, .14), pole);
        vec2 curPost = vec2(px, top - .020 * shrink);
        if (i > 0 && p.x > prevPost.x && p.x < curPost.x) {
            float u = (p.x - prevPost.x) / max(curPost.x - prevPost.x, 1e-4);
            float wireY = mix(prevPost.y, curPost.y, u) - sin(u * PI) * .022 * shrink;
            c = mix(c, vec3(.14, .18, .16), 1. - smoothstep(.001, .0022, abs(p.y - wireY)));
        }
        prevPost = curPost;
    }

    // Lonely empty swing gently swaying by itself in the wind
    vec2 s = vec2(a * .24, .20);
    float sw = sin(t * 1.9) * .072;
    float frame = sfLine(p, s + vec2(-.085, 0.), s + vec2(-.055, .18), .0034);
    frame = max(frame, sfLine(p, s + vec2(.085, 0.), s + vec2(.055, .18), .0034));
    frame = max(frame, sfLine(p, s + vec2(-.055, .18), s + vec2(.055, .18), .0038));
    frame = max(frame, sfLine(p, s + vec2(-.028, .178), s + vec2(sw - .024, .038), .0016));
    frame = max(frame, sfLine(p, s + vec2(.028, .178), s + vec2(sw + .024, .038), .0016));
    c = mix(c, vec3(.12, .16, .14), frame);
    c = mix(c, vec3(.74, .28, .24), sfRect(p, s + vec2(sw, .036), vec2(.030, .005)));

    // Tasteful subtle analog dream-scanline pulse
    float scan = exp(-abs(p.y - fract(t * .26)) * 45.);
    return c * (.975 + .025 * cos(p.y * 620.)) + vec3(.08, .08, .07) * scan;
}

// =========================================================================
// UNTOUCHED: Minecraft Weirdcore (style == 10)
// =========================================================================
vec3 sfBlocks(vec2 p, float a, float t) {
    vec2 q = floor(p * 120.) / 120.;
    vec3 c = sfSky(q, vec3(.31, .41, .67), vec3(.67, .71, .82), vec2(.29 * a, .75), vec3(.037, .025, .06), .45);
    for (int i = 0; i < 5; i++) {
        float n = float(i);
        float x = (fract(.235 * n + t * (.071 + .014 * n) / a) * 1.36 - .68) * a;
        c = mix(c, vec3(.84, .86, .93), sfRect(q, vec2(x, .62 + n * .054), vec2(.109 + n * .017, .019)) * .82);
    }
    vec2 sun = q - vec2(.30 * a, .77 + .020 * sin(t * .90));
    float square = sfRect(sun, vec2(0.), vec2(.042));
    vec3 check = mod(floor(sun.x * 24.) + floor(sun.y * 24.), 2.) > 0.5 ? vec3(.76, .21, .68) : vec3(.11, .08, .15);
    c = mix(c, check, square);
    float x = floor((q.x + .6) * 19.) / 19.;
    float hills = .29 + .10 * floor(4. * sfNoise(vec2(x * 2., 5.))) / 4.;
    c = mix(c, vec3(.42, .51, .49), step(q.y, hills + .072));
    float top = .17 + .073 * floor(5. * sfNoise(vec2(x * 3., 2.))) / 5.;
    float tile = sfHash(floor(q * 39.));
    vec3 earth = mix(vec3(.22, .25, .19), vec3(.37, .33, .246), tile);
    c = mix(c, q.y > top - .028 ? mix(vec3(.26, .42, .25), vec3(.53, .63, .32), tile) : earth, step(q.y, top));
    vec2 trunk = vec2(a * .21, .29);
    c = mix(c, vec3(.28, .25, .20), sfRect(q, trunk, vec2(.025, .086)));
    float leaf = max(sfRect(q, trunk + vec2(0., .124), vec2(.122, .061)), sfRect(q, trunk + vec2(.024, .200), vec2(.077, .038)));
    c = mix(c, mix(vec3(.23, .36, .24), vec3(.52, .61, .33), tile), leaf);
    float fog = sfNoise(vec2(q.x * 4. - t * .63, q.y * 9.)) * exp(-abs(q.y - .285) * 18.);
    c = mix(c, vec3(.58, .67, .71), fog * .25);
    return c;
}

// =========================================================================
// 9. AURORA: «Северное сияние» — Living 5-curtain northern lights over Arctic fjord
// =========================================================================
vec3 sfAurora(vec2 p, float a, float t, float intensity) {
    float horizon = .30;
    vec3 c = sfSky(p, vec3(.008, .026, .078), vec3(.06, .18, .26), vec2(.20 * a, .50), vec3(.06, .18, .20), .95);
    c = sfStarSky(c, p, t, .34);

    // 5 lush animated aurora curtains with shimmering vertical light pillars
    for (int i = 0; i < 5; i++) {
        float fi = float(i);
        float wave = .46 + fi * .085
            + .085 * sin(p.x * (3.6 + fi * .4) + t * (.55 + fi * .10) + fi * 1.5)
            + .042 * sin(p.x * 7.8 - t * (.48 + fi * .06) + fi);
        float y = p.y - horizon;
        float sampleY = y > 0. ? p.y : horizon - y * .94;
        float d = sampleY - wave;
        float curtain = smoothstep(-.045, .004, d) * exp(-max(0., d) * 7.8);
        float rays = .45 + .55 * sin(p.x * (28. + fi * 6.) + sin(p.x * 8. - t * 1.3) * 1.8 + fi * 2.1);
        vec3 baseC = mix(vec3(.12, .96, .64), vec3(.18, .70, 1.), fi * .22);
        vec3 topC = mix(vec3(.48, .26, .95), vec3(.84, .30, .82), fi * .20);
        vec3 aurCol = mix(baseC, topC, smoothstep(.03, .22, d));
        c += aurCol * curtain * rays * (y > 0. ? .82 : .56) * intensity;
    }

    // Crisp stylized 3-layer snow-dusted jagged Arctic fjord mountains
    float mFar = horizon + .24 * abs(sin(p.x * 2.6 + .8)) * (.6 + .4 * sfNoise(vec2(p.x * 4., 2.))) + .02;
    float mMid = horizon + .18 * abs(sin(p.x * 3.8 - 1.1)) * (.65 + .35 * sfNoise(vec2(p.x * 6., 7.)));
    float farMask = (1. - smoothstep(mFar - .0016, mFar + .0016, p.y)) * smoothstep(horizon - .005, horizon + .005, p.y);
    float midMask = (1. - smoothstep(mMid - .0016, mMid + .0016, p.y)) * smoothstep(horizon - .005, horizon + .005, p.y);
    // Subtle moonlit snow ridge highlights on mountain peaks
    vec3 farCol = mix(vec3(.032, .085, .148), vec3(.16, .34, .44), smoothstep(mFar - .04, mFar, p.y) * .55);
    vec3 midCol = mix(vec3(.018, .052, .102), vec3(.14, .38, .42), smoothstep(mMid - .03, mMid, p.y) * .45);
    c = mix(c, farCol, farMask);
    c = mix(c, midCol, midMask);

    // Calm mirror fjord lake below reflecting the dancing aurora
    if (p.y < horizon) {
        vec3 water = sfWater(p, horizon, t, vec3(.010, .038, .082), vec3(.055, .165, .245), a * .06, vec3(.28, .82, .72));
        c = mix(c, water, .52);
    }

    // Silhouetted snowy Arctic pine trees along left & right lake banks
    for (int k = 0; k < 6; k++) {
        float fk = float(k);
        float side = k < 3 ? -1. : 1.;
        float px = side * a * (.46 - mod(fk, 3.) * .065);
        float py = horizon - .02 - mod(fk, 3.) * .018;
        float ph = .09 + sfHash(vec2(fk, 5.)) * .05;
        float pine = sfTri(p, vec2(px - .026, py), vec2(px, py + ph), vec2(px + .026, py));
        c = mix(c, vec3(.012, .036, .062), pine);
    }
    return c;
}

// =========================================================================
// 10. NEWYEAR: «Зимняя деревня» — Cozy snowy cottages, smoke, twinkling tree & 32 snowflakes
// =========================================================================
vec3 sfWinter(vec2 p, float a, float t) {
    vec3 c = sfAurora(p, a, t, .30);

    // Crisp golden-cream crescent moon
    vec2 moon = vec2(-a * .28, .80);
    c += vec3(.34, .48, .72) * sfGlow(p, moon, .20) * .52;
    float cres = sfDisk(p, moon, .052) * (1. - sfDisk(p, moon + vec2(.020, .010), .046));
    c = mix(c, vec3(1., .96, .84), cres);

    // Layered rolling snowy hills
    c = mix(c, vec3(.14, .24, .38), sfGround(p, .34, .11, 4.2, 38.));
    float hill = .22 + .035 * sin(p.x * 3.2 - .4) + .012 * cos(p.x * 7.);
    c = mix(c, mix(vec3(.24, .36, .52), vec3(.78, .86, .95), smoothstep(.02, .26, p.y)), 1. - smoothstep(hill - .0016, hill + .0016, p.y));

    // 4 cozy snow-roofed village cottages with warm glowing windows & rising chimney smoke!
    for (int i = 0; i < 4; i++) {
        float fi = float(i);
        float cx = -a * .34 + fi * a * .185 + (i >= 2 ? a * .12 : 0.);
        float cy = .215 + .028 * sin(cx * 3.2 - .4);
        float cw = .052 + .008 * mod(fi, 2.);
        float ch = .034 + .005 * mod(fi + 1., 2.);
        vec2 base = vec2(cx, cy);

        // Chimney + gently curling animated smoke puffs rising into night sky
        vec2 chim = base + vec2(cw * .52, ch + .036);
        c = mix(c, vec3(.18, .12, .14), sfRect(p, chim, vec2(.008, .018)));
        for (int s = 0; s < 3; s++) {
            float su = fract(t * .18 + float(s) * .33 + fi * .21);
            vec2 sp = chim + vec2(.018 * sin(su * 5. + t + fi) + su * .03, .016 + su * .11);
            c = mix(c, vec3(.78, .86, .96), sfGlow(p, sp, .014 + su * .020) * (1. - su) * .35);
        }

        // Warm cottage wall & thick snowy gabled roof
        c = mix(c, vec3(.16, .11, .14), sfRect(p, base, vec2(cw, ch)));
        float roof = sfTri(p, base + vec2(-cw * 1.18, ch - .002), base + vec2(0., ch + .056), base + vec2(cw * 1.18, ch - .002));
        c = mix(c, vec3(.88, .93, .98), roof);
        // Warm glowing windows casting golden light onto snow
        float flick = .88 + .12 * sin(t * 2.2 + fi * 1.9);
        float w1 = sfRect(p, base + vec2(-cw * .44, -.002), vec2(.009, .011));
        float w2 = sfRect(p, base + vec2(cw * .44, -.002), vec2(.009, .011));
        float door = sfRect(p, base + vec2(0., -ch * .35), vec2(.009, .017));
        c += vec3(1., .72, .28) * sfGlow(p, base, .09) * .28 * flick;
        c = mix(c, vec3(1., .80, .38) * flick, max(w1, w2));
        c = mix(c, vec3(.42, .22, .12), door);
    }

    // Hero festive Christmas Tree in the village square with animated twinkling lights & star topper!
    vec2 tree = vec2(a * .02, .19);
    c = mix(c, vec3(.22, .13, .10), sfRect(p, tree + vec2(0., .014), vec2(.010, .018)));
    for (int tL = 0; tL < 4; tL++) {
        float fl = float(tL);
        float ty = tree.y + .028 + fl * .058;
        float tw = .088 - fl * .016;
        float th = .095 - fl * .010;
        float tier = sfTri(p, vec2(tree.x - tw, ty), vec2(tree.x, ty + th), vec2(tree.x + tw, ty));
        c = mix(c, vec3(.06, .24, .18) + vec3(.018, .035, .028) * fl, tier);
        // 3 twinkling colored garland bulbs per tier
        for (int b = -1; b <= 1; b++) {
            float fb = float(b);
            vec2 bp = vec2(tree.x + fb * tw * .46, ty + th * (.30 + .12 * abs(fb)));
            float twink = .45 + .55 * sin(t * 3.6 + fl * 1.9 + fb * 2.4);
            vec3 bCol = mod(fl + fb + 3., 3.) < 1. ? vec3(1., .80, .28) : (mod(fl + fb + 3., 3.) < 2. ? vec3(1., .32, .38) : vec3(.38, .88, 1.));
            c += bCol * sfGlow(p, bp, .022) * twink * .85;
            c = mix(c, bCol, sfDisk(p, bp, .0045) * twink);
        }
    }
    // Glowing golden star topper
    vec2 starP = tree + vec2(0., .275);
    c += vec3(1., .90, .44) * sfGlow(p, starP, .048) * (.75 + .25 * sin(t * 4.2));
    c = mix(c, vec3(1., .96, .68), sfDisk(p, starP, .010));

    // Cozy village street lanterns casting warm golden halos
    for (int l = 0; l < 2; l++) {
        vec2 lp = vec2(tree.x + (l == 0 ? -.14 : .14), .185);
        c = mix(c, vec3(.08, .10, .14), sfLine(p, lp, lp + vec2(0., .065), .0024));
        c += vec3(1., .76, .34) * sfGlow(p, lp + vec2(0., .068), .058) * .62;
        c = mix(c, vec3(1., .92, .62), sfDisk(p, lp + vec2(0., .068), .0055));
    }

    // 32 multi-depth animated drifting snowflakes
    for (int i = 0; i < 32; i++) {
        float fi = float(i), seed = sfHash(vec2(fi, 24.));
        vec2 flake = vec2(
            (sfHash(vec2(fi, 5.)) - .5) * a + .045 * sin(fi + t * (.7 + seed * .5)),
            1.05 - fract(seed + t * (.075 + .14 * seed)) * 1.12
        );
        c = mix(c, vec3(.94, .98, 1.), sfDisk(p, flake, .0016 + seed * .0046) * (.45 + seed * .48));
    }
    return c;
}

// =========================================================================
// 11. SAKURA: «Цветение сакуры» — Japanese sunset, Mt. Fuji, pagoda, swaying trees & petals
// =========================================================================
float sfPetals(vec2 p, float t, float scale, float speed, float density) {
    vec2 grid = (p + vec2(-t * speed * .46, speed * t)) * scale;
    grid.x += .28 * sin(grid.y * .7 + t * .95);
    vec2 cell = floor(grid);
    float seed = sfHash(cell + vec2(scale, 17.));
    vec2 d = fract(grid) - (.22 + .56 * vec2(seed, sfHash(cell + 5.)));
    float tilt = t * (1.3 + seed) + seed * 16.;
    d = sfRot(tilt) * d;
    float flip = .42 + .58 * abs(cos(t * 2.1 + seed * 31.));
    return (1. - smoothstep(.045, .092, length(d * vec2(1., 1.9 / flip)))) * step(seed, density);
}
vec3 sfSakura(vec2 p, float a, float t) {
    vec2 sun = vec2(a * .12, .50);
    float lakeH = .24;
    vec3 c = sfSky(p, vec3(.28, .20, .52), vec3(1., .66, .74), sun, vec3(.28, .16, .14), .82);
    c = sfStarSky(c, p, t, .10 * smoothstep(.58, .96, p.y));
    c = sfCloudDeck(c, p, a, t * .38, vec3(1., .84, .86), vec3(.68, .44, .64), .62, .22);

    // Large glowing stylized Japanese sunset sun
    c += vec3(.34, .18, .22) * sfGlow(p, sun, .36);
    c = mix(c, vec3(1., .92, .84), sfDisk(p, sun, .105) * .90);

    // Iconic stylized Mount Fuji silhouette with snow-capped peak!
    vec2 fujiC = vec2(-a * .08, lakeH);
    float fuji = sfTrap(p, fujiC, .34, .052, .30);
    float snowLine = fujiC.y + .21 + .018 * sin(p.x * 36.);
    vec3 fujiCol = mix(vec3(.42, .24, .46), vec3(1., .88, .92), smoothstep(snowLine - .004, snowLine + .004, p.y));
    c = mix(c, fujiCol, fuji);

    // Layered misty mountain ridges
    c = mix(c, vec3(.52, .28, .48), sfGround(p, .34, .14, 5.2, 12.) * step(lakeH, p.y));
    c = mix(c, vec3(.34, .18, .38), sfGround(p, .28, .09, 7.5, 21.) * step(lakeH, p.y));

    // Calm rose-lit twilight lake reflecting the setting sun
    if (p.y < lakeH) {
        c = sfWater(p, lakeH, t, vec3(.22, .12, .30), vec3(.78, .46, .62), sun.x, vec3(1., .82, .78));
    }

    // Crisp silhouetted traditional 3-tier Japanese Pagoda on the right shore!
    vec2 pag = vec2(a * .22, lakeH + .005);
    c = mix(c, vec3(.16, .08, .22), sfRect(p, pag + vec2(0., .065), vec2(.022, .068)));
    for (int r = 0; r < 3; r++) {
        float fr = float(r);
        float ry = pag.y + .035 + fr * .038;
        float rw = .052 - fr * .009;
        c = mix(c, vec3(.14, .07, .20), sfTrap(p, vec2(pag.x, ry), rw, rw * .42, .016));
    }
    c = mix(c, vec3(.14, .07, .20), sfLine(p, pag + vec2(0., .125), pag + vec2(0., .165), .002));

    // Soft drifting pink twilight mist over lake
    float mist = exp(-pow((p.y - lakeH - .02 + .015 * sin(p.x * 4. - t * .6)) * 14., 2.));
    c = mix(c, vec3(1., .76, .84), mist * .34);

    // Distant background floating sakura petals
    c = mix(c, vec3(.98, .76, .88), sfPetals(p, t, 20., .075, .68) * .62);

    // Swaying stylized cherry blossom tree branches framing left & right edges (lush organic blossom clouds!)
    for (int i = 0; i < 2; i++) {
        float side = i == 0 ? -1. : 1.;
        float fi = float(i);
        float sway = .016 * sin(t * 1.25 + fi * 1.7);
        vec2 root = vec2(side * a * .54, -.04);
        vec2 bend = vec2(side * a * .45, .44);
        vec2 fork = vec2(side * a * .34 + sway * .5, .74);
        vec2 b1 = vec2(side * a * .12 + sway, .88);
        vec2 b2 = vec2(side * a * .18 + sway * .8, .68);
        float trunk = max(
            max(sfLine(p, root, bend, .026), sfLine(p, bend, fork, .018)),
            max(sfLine(p, fork, b1, .011), sfLine(p, fork, b2, .009))
        );
        c = mix(c, vec3(.20, .09, .21), trunk);
        // Lush organic sakura blossom canopy with rich layered petal shading
        vec2 crownC = vec2(side * a * .31 + sway, .82);
        vec2 crown = (p - crownC) / vec2(a * .27, .24);
        float pNoise = sfNoise(p * 28. + vec2(fi * 17., sin(t * .8 + fi) * .35));
        float pFine = sfNoise(p * 64. + vec2(fi * 11., cos(t * 1.1 + fi) * .25));
        float rim = length(crown) + .36 * (pNoise - .5) + .10 * sin(crown.x * 10. + crown.y * 5.);
        float cov = 1. - smoothstep(.88, 1.01, rim);
        vec3 petals = mix(vec3(.58, .22, .48), vec3(1., .70, .85), smoothstep(.18, .88, pFine * .62 + pNoise * .38 + crown.y * .18));
        petals = mix(petals, vec3(1., .90, .94), smoothstep(.60, .92, pNoise) * .65);
        c = mix(c, petals, cov);
    }

    // Foreground & mid-ground fluttering sakura petals
    c = mix(c, vec3(1., .74, .88), sfPetals(p, t, 11., .155, .82) * .92);
    c = mix(c, vec3(1., .92, .95), sfPetals(p + vec2(.15, .2), t, 7., .22, .56) * .88);
    return c;
}

// =========================================================================
// 12. DUNE: «Песчаные дюны» — Alto's Odyssey stylized layered golden dunes & wind plumes
// =========================================================================
vec3 sfDune(vec2 p, float a, float t) {
    vec2 sun = vec2(a * .22, .66);
    vec3 c = sfSky(p, vec3(.18, .12, .28), vec3(.98, .56, .30), sun, vec3(.28, .14, .06), .76);
    c = sfStarSky(c, p, t, .16 * smoothstep(.58, .96, p.y));

    // Crisp desert sun disc with soft warm halo
    c += vec3(.34, .18, .06) * sfGlow(p, sun, .44);
    c = mix(c, vec3(1., .91, .64), sfDisk(p, sun, .088));

    // 4 crisp stylized S-curve desert sand dunes with silky sunlit ridges & deep sunset shadows!
    float d1 = .42 + .072 * sin(p.x * 2.2 + .5) + .022 * cos(p.x * 4.8);
    float d2 = .31 + .080 * sin(p.x * 2.6 - 1.5) + .020 * sin(p.x * 5.2);
    float d3 = .20 + .070 * sin(p.x * 3.0 + 2.0) + .016 * cos(p.x * 6.0);
    float d4 = .09 + .050 * sin(p.x * 2.4 - .8);

    float s1 = smoothstep(-.75, .75, cos(p.x * 2.2 + .5));
    float s2 = smoothstep(-.75, .75, cos(p.x * 2.6 - 1.5));
    float s3 = smoothstep(-.75, .75, cos(p.x * 3.0 + 2.0));

    c = mix(c, mix(vec3(.56, .26, .30), vec3(.94, .60, .34), s1 * .65 + smoothstep(.22, d1, p.y) * .35), 1. - smoothstep(d1 - .0016, d1 + .0016, p.y));
    c = mix(c, mix(vec3(.44, .18, .24), vec3(.92, .54, .26), s2 * .60 + smoothstep(.10, d2, p.y) * .40), 1. - smoothstep(d2 - .0016, d2 + .0016, p.y));
    c += vec3(1., .78, .44) * exp(-abs(p.y - d2) * 135.) * .55;

    c = mix(c, mix(vec3(.30, .13, .20), vec3(.84, .46, .24), s3 * .55 + smoothstep(.0, d3, p.y) * .45), 1. - smoothstep(d3 - .0016, d3 + .0016, p.y));
    c += vec3(1., .70, .38) * exp(-abs(p.y - d3) * 140.) * .48;
    c = mix(c, mix(vec3(.20, .08, .15), vec3(.58, .28, .18), smoothstep(0., .16, p.y)), 1. - smoothstep(d4 - .0016, d4 + .0016, p.y));

    // Animated golden wind-blown sand plumes streaming off the dune crests
    for (int w = 0; w < 4; w++) {
        float fw = float(w);
        float wy = .16 + fw * .09 + .032 * sin(p.x * 3.2 - t * (.8 + fw * .15) + fw * 2.1);
        float band = exp(-abs(p.y - wy) * 34.) * (.45 + .55 * sin(p.x * 5. - t * 1.6 + fw));
        c += vec3(1., .74, .44) * band * .22;
    }

    // Animated glistening sand sparks carried horizontally by the desert wind
    vec2 grains = (p + vec2(-t * .26, -t * .014)) * vec2(18., 30.);
    vec2 cell = floor(grains);
    float seed = sfHash(cell);
    vec2 gd = (fract(grains) - vec2(seed, sfHash(cell + 9.))) * vec2(.38, 3.8);
    float sparks = (1. - smoothstep(.045, .12, length(gd))) * step(.34, seed);
    c += vec3(.42, .26, .10) * sparks * (1. - smoothstep(.16, .58, p.y));
    return c;
}

// =========================================================================
// 13. GLACIER: «Ледяная пещера» — Sharp crystalline cathedral ice cave, icicles & meltwater
// =========================================================================
vec3 sfGlacier(vec2 p, float a, float t) {
    vec2 opening = vec2(a * .05, .52);
    float poolH = .27;

    // Crisp Arctic twilight sky & distant snowy mountain visible through the cave entrance!
    vec3 c = sfSky(p, vec3(.025, .14, .32), vec3(.28, .72, .86), opening, vec3(.22, .56, .70), .58);
    c = sfStarSky(c, p, t, .26 * smoothstep(.52, .94, p.y));
    c = mix(c, vec3(.14, .44, .62), sfGround(p, .34, .09, 5.5, 4.) * step(poolH, p.y));

    // Luminous underground glacial meltwater pool reflecting the glowing blue arch
    if (p.y < poolH) {
        c = sfWater(p, poolH, t, vec3(.018, .11, .22), vec3(.18, .60, .78), opening.x, vec3(.62, .94, 1.));
    }

    // Animated turquoise caustic light bands dancing across the ice walls
    float caust1 = pow(.5 + .5 * sin(p.x * 18. + p.y * 26. + t * 2.1), 6.);
    float caust2 = pow(.5 + .5 * cos(p.x * 13. - p.y * 20. - t * 1.7), 6.);
    float caust = (caust1 + caust2) * .5;

    // 3 concentric sharp faceted cathedral ice cave arches framing the entrance!
    vec2 q = p - vec2(opening.x, poolH + .08);
    float ang = atan(q.y, q.x);
    float ellip = length(vec2(q.x * .72, max(0., q.y) * 1.18));
    // Crisp crystalline polygonal arch contour (zero blobby roundness!)
    float poly = .028 * abs(sin(ang * 4. + .5)) + .016 * abs(cos(ang * 7. - .3));

    float arch1 = smoothstep(.34 + poly, .346 + poly, ellip) * step(poolH - .01, p.y);
    float arch2 = smoothstep(.46 + poly * 1.2, .466 + poly * 1.2, ellip) * step(poolH - .03, p.y);
    float arch3 = smoothstep(.60 + poly * 1.4, .606 + poly * 1.4, ellip) * step(poolH - .05, p.y);

    float ribFacet = .5 + .5 * sin(floor(ang * 14.) * 1.7 + ellip * 12.);
    vec3 col1 = mix(vec3(.12, .50, .72), vec3(.34, .82, .94), ribFacet * .70) + vec3(.24, .74, .92) * caust * .42;
    vec3 col2 = mix(vec3(.05, .24, .44), vec3(.16, .52, .72), ribFacet * .65) + vec3(.18, .58, .78) * caust * .32;
    vec3 col3 = mix(vec3(.018, .08, .20), vec3(.07, .24, .44), ribFacet * .55) + vec3(.12, .42, .62) * caust * .22;

    c = mix(c, col1, arch1);
    c = mix(c, col2, arch2);
    c = mix(c, col3, arch3);
    // Razor-sharp translucent ice edge highlights on each arch rib
    c += vec3(.65, .96, 1.) * exp(-abs(ellip - (.34 + poly)) * 95.) * step(poolH, p.y) * .68;
    c += vec3(.44, .86, 1.) * exp(-abs(ellip - (.46 + poly * 1.2)) * 85.) * step(poolH, p.y) * .45;

    // 11 sculpted faceted hanging icicles along the upper cave ceiling
    for (int i = 0; i < 11; i++) {
        float fi = float(i), seed = sfHash(vec2(fi, 61.));
        float ix = -a * .44 + fi * a * .088;
        float topY = 1.02;
        float len = .16 + seed * .20 + .08 * abs(ix);
        float w = .020 + seed * .018;
        float leftF = step(topY - len, p.y) * step(p.y, topY) * step(-w * (p.y - (topY - len)) / max(len, .01), p.x - ix) * step(p.x - ix, 0.);
        float rightF = step(topY - len, p.y) * step(p.y, topY) * step(0., p.x - ix) * step(p.x - ix, w * (p.y - (topY - len)) / max(len, .01));
        vec3 icLit = mix(vec3(.48, .90, 1.), vec3(.90, .99, 1.), smoothstep(topY, topY - len, p.y));
        vec3 icDark = mix(vec3(.07, .26, .46), vec3(.24, .60, .80), smoothstep(topY, topY - len, p.y));
        c = mix(c, icLit, leftF * .92);
        c = mix(c, icDark, rightF * .92);
        float glint = pow(.5 + .5 * sin(t * 2.6 + fi * 1.9), 6.);
        c += vec3(.84, .99, 1.) * sfGlow(p, vec2(ix, topY - len), .026) * glint * .85;
    }

    // Floating frosty crystal sparkles drifting gently inside the cavern
    for (int s = 0; s < 14; s++) {
        float fs = float(s), seed = sfHash(vec2(fs, 77.));
        vec2 sp = vec2((sfHash(vec2(fs, 11.)) - .5) * a * .82 + sin(t * .8 + fs) * .02, fract(seed + t * .045) * .72 + .18);
        float tw = .45 + .55 * sin(t * 3.0 + fs * 2.1);
        c += vec3(.78, .97, 1.) * sfGlow(p, sp, .016) * tw * .60;
    }
    return c;
}

// =========================================================================
// UNTOUCHED: Israel Mode (style == 19)
// =========================================================================
float sfHexagram(vec2 p, vec2 center, float radius, float width) {
    vec2 q = p - center;
    vec2 a = vec2(0., radius), b = vec2(-.866 * radius, -.50 * radius), c = vec2(.866 * radius, -.50 * radius);
    float triangle = max(sfLine(q, a, b, width), max(sfLine(q, b, c, width), sfLine(q, c, a, width)));
    return max(triangle, max(sfLine(q, -a, -b, width), max(sfLine(q, -b, -c, width), sfLine(q, -c, -a, width))));
}
vec3 sfIsraelFlight(vec3 c, vec2 p, float a, float t, float index) {
    float time = mod(t + index * 2.15, 7.7 + index * .8);
    vec2 end = vec2(a * mix(-.075, .392, index), mix(.465, .487, index));
    vec2 start = vec2(a * mix(-.39, .53, index), mix(.89, .82, index));
    if (time < 3.4) {
        float u = time / 3.4;
        vec2 head = mix(start, end, u * (.62 + .38 * u));
        vec2 dir = normalize(end - start), side = vec2(-dir.y, dir.x);
        vec2 q = p - head;
        float x = dot(q, dir), y = abs(dot(q, side));
        if (x > -.24 && x < .045 && y < .061) {
            float opacity = smoothstep(.04, .40, time);
            for (int j = 0; j < 5; j++) {
                float fade = float(j) / 4.;
                vec2 puff = head - dir * (.047 + fade * .16) + side * sin(t * 4. + fade * 6.) * fade * .014;
                float haze = sfGlow(p, puff, .012 + fade * .018) * (.29 - .23 * fade);
                c = mix(c, vec3(.30, .39, .45), haze * opacity);
            }
            float hull = sfRect(vec2(x, y), vec2(-.008, 0.), vec2(.033, .008));
            float wings = step(-.032, x) * (1. - smoothstep(.0, .002, max(x - .022, y - .046 + max(0., x + .029) * .92)));
            c = mix(c, vec3(.123, .193, .275), max(hull, wings) * opacity);
            c = mix(c, vec3(.72, .80, .83), sfLine(p, head - dir * .022, head + dir * .028, .0014) * opacity * .82);
            c += vec3(.63, .25, .06) * sfGlow(p, head - dir * .040, .018) * opacity;
        }
    } else if (time < 5.35 && distance(p, end) < .29) {
        float s = time - 3.4;
        vec2 q = p - end;
        float heat = 1. - smoothstep(.05, .70, s);
        float ring = 1. - smoothstep(.0015, .007, abs(length(q) - (.021 + s * .193)));
        c += vec3(.90, .47, .14) * sfGlow(p, end, .057 + s * .06) * heat;
        c = mix(c, vec3(1., .72, .34), ring * heat * .44);
        for (int j = 0; j < 9; j++) {
            float n = float(j);
            float angle = n * 2.39996 + index;
            vec2 dir = vec2(cos(angle), sin(angle));
            float seed = sfHash(vec2(n, index));
            vec2 mote = end + dir * (.012 + s * (.068 + seed * .12)) - vec2(0., s * s * .028);
            c += vec3(1., .51, .12) * sfLine(p, mote - dir * .013, mote, .0023) * heat;
            vec2 puff = end + dir * (.016 + s * (.022 + seed * .032)) + vec2(0., s * .032);
            float smoke = smoothstep(0., .17, s) * (1. - smoothstep(.65, 1.95, s));
            c = mix(c, vec3(.23, .27, .32), sfGlow(p, puff, .019 + s * .023) * smoke * .21);
        }
        c = mix(c, vec3(1., .91, .73), sfDisk(p, end, .022 + s * .04) * heat * .94);
    }
    return c;
}
vec3 sfIsrael(vec2 p, float a, float t) {
    vec2 emblem = vec2(a * .176, .675 + .021 * sin(t * 1.32));
    vec3 c = sfSky(p, vec3(.316, .607, .85), vec3(.89, .93, .92), vec2(-a * .22, .64), vec3(.09, .064, .016), .73);
    c = sfCloudDeck(c, p, a, t * .88, vec3(.98, .98, .96), vec3(.65, .78, .88), .63, .26);
    float shore = .34 + .014 * sin(p.x * 6.);
    if (p.y < shore) c = sfWater(p, shore, t, vec3(.042, .221, .386), vec3(.29, .67, .73), emblem.x, vec3(.55, .44, .40));

    float coastal = 1. - smoothstep(.0, .018, abs(p.y - shore));
    c = mix(c, vec3(.73, .79, .73), coastal * .39);
    for (int i = 0; i < 7; i++) {
        float n = float(i), h = .018 + .033 * sfHash(vec2(n, 7.));
        vec2 x = vec2(a * (.25 + n * .033), .349 + h);
        c = mix(c, vec3(.66, .61, .48) + vec3(.22, .24, .25) * sfHash(vec2(n, 16.)), sfRect(p, x, vec2(.027, h)));
        c = mix(c, vec3(.88, .82, .68), sfRect(p, x + vec2(0., h), vec2(.030, .0034)));
    }

    for (int i = 0; i < 2; i++) {
        float n = float(i);
        float y = .55 + .25 * n + .047 * sin(p.x * 4.1 - t * 1.49 + n * .43) + .027 * sin(p.x * 2.6 + t * .97);
        float trail = 1. - smoothstep(.014, .023, abs(p.y - y));
        vec3 ribbon = mix(vec3(.09, .34, .65), vec3(.39, .66, .87), .45 + .45 * sin(p.x * 5.4 - t * 1.5 + n));
        c = mix(c, ribbon, trail * (.13 + .45 * sfGlow(p, vec2(a * .12, y), a * .68)));
        c += vec3(.13, .18, .22) * exp(-abs(p.y - y - .023) * 160.) * .41;
    }
    c = sfIsraelFlight(c, p, a, t, 0.);
    c = sfIsraelFlight(c, p, a, t, 1.);
    c += vec3(.075, .115, .16) * sfGlow(p, emblem, .252);
    c = mix(c, vec3(.95, .98, 1.), sfDisk(p, emblem, .104) * .96);
    c = mix(c, vec3(.60, .77, .89), 1. - smoothstep(.0012, .0039, abs(length(p - emblem) - .102)));
    c = mix(c, vec3(.06, .275, .578), sfHexagram(p, emblem, .073, .0040));
    return c;
}

vec3 paintStarfall(vec2 uv, float aspect, float t, int style) {
    vec2 p = vec2((uv.x - .5) * aspect, uv.y);
    vec3 c;
    if (style == 1) c = sfAurora(p, aspect, t, 1.);
    else if (style == 2) c = sfNebula(p, aspect, t);
    else if (style == 3 || style == 15) c = sfGlass(p, aspect, t);
    else if (style == 4 || style == 17) c = sfDune(p, aspect, t);
    else if (style == 7) c = sfAero(p, aspect, t);
    else if (style == 8) c = sfDream(p, aspect, t);
    else if (style == 9) c = sfWeird(p, aspect, t);
    else if (style == 10) c = sfBlocks(p, aspect, t);
    else if (style == 11) c = sfWinter(p, aspect, t);
    else if (style == 12) c = sfMidnight(p, aspect, t);
    else if (style == 13) c = sfOled(p, aspect, t);
    else if (style == 14) c = sfGraphite(p, aspect, t);
    else if (style == 16) c = sfSakura(p, aspect, t);
    else if (style == 18) c = sfGlacier(p, aspect, t);
    else if (style == 19) c = sfIsrael(p, aspect, t);
    else c = sfSpace(p, aspect, t);
    float paper = sfHash(floor(vec2(p.x * 530., p.y * 450.))) - .5;
    return clamp(c + paper * .014, 0., 1.);
}
