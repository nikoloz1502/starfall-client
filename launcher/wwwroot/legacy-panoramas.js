"use strict";
// Original Starfall 1.3.8 scenes, rendered by the current launcher frame loop.
const LegacyPanoramas = (() => {
  const H = i => { const x = Math.sin(i * 12.9898 + 78.233) * 43758.5453; return x - Math.floor(x); };
  const rgb = hex => { const n = parseInt(String(hex).replace("#", ""), 16) || 0x5b8cff; return [n >> 16 & 255, n >> 8 & 255, n & 255]; };
  const rgba = (c, a) => `rgba(${c[0]},${c[1]},${c[2]},${a})`;
  const mix = (a, b, t) => [a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t].map(Math.round);

  function stars(g, w, h, t, count, maxY = 1, speed = 0) {
    for (let i = 0; i < count; i++) {
      const layer = i % 3;
      let x = H(i) * w - t * speed * (layer + 1) * 4;
      x = ((x % w) + w) % w;
      const y = H(i + 999) * h * maxY;
      const tw = .45 + .55 * Math.abs(Math.sin(t * (0.6 + H(i + 7) * 1.8) + i));
      g.globalAlpha = tw * (0.5 + layer * 0.25);
      const s = layer === 2 ? 1.4 : layer === 1 ? 1 : .7;
      g.fillStyle = layer === 2 && i % 7 === 0 ? "#cfe0ff" : "#fff";
      g.fillRect(x, y, s, s);
    }
    g.globalAlpha = 1;
  }

  function shooting(g, w, h, t, n, color) {
    g.lineCap = "round";
    for (let k = 0; k < n; k++) {
      const period = 5 + H(k + 50) * 7, phase = ((t + H(k + 70) * period) % period) / period;
      if (phase > 0.25) continue;
      const p = phase / 0.25;
      const sx = (0.2 + H(k + 90 + Math.floor((t + H(k + 70) * period) / period)) * 1.0) * w, sy = -10 + H(k + 30) * h * 0.3;
      const x = sx - p * w * 0.45, y = sy + p * h * 0.35, len = Math.min(w, h) * 0.12;
      const gr = g.createLinearGradient(x, y, x + len, y - len * 0.75);
      gr.addColorStop(0, `rgba(255,255,255,${1 - p})`); gr.addColorStop(1, rgba(color, 0));
      g.strokeStyle = gr; g.lineWidth = Math.max(1, w / 700);
      g.beginPath(); g.moveTo(x, y); g.lineTo(x + len, y - len * 0.75); g.stroke();
    }
  }


  // ------------------------------------------------------------------ cumulus clouds: cached soft sprites with lit tops,
  // shaded undersides and a flat base, drawn once per size and palette and then just moved around
  const CLOUD_PAL = {
    day: { lit: "#ffffff", mid: "#f4f8fd", shade: "#c8d8ec", alpha: 1 },
    dream: { lit: "#ffffff", mid: "#fbfcff", shade: "#dfe4f6", alpha: .97 },
    sunset: { lit: "#ffd4a0", mid: "#f49a8c", shade: "#6c3a78", alpha: .95, below: true },
    weird: { lit: "#f4f5f2", mid: "#e3e6e3", shade: "#b7c0c4", alpha: .9 },
    night: { lit: "#56649a", mid: "#2a3560", shade: "#121a36", alpha: .75 },
  };
  const cloudCache = new Map();
  function cloudSprite(seed, cw, pal) {
    const key = seed + ":" + Math.round(cw / 8) + ":" + pal;
    let c = cloudCache.get(key);
    if (c) return c;
    if (cloudCache.size > 120) cloudCache.clear();
    const P = CLOUD_PAL[pal], ch = cw * .55, pad = cw * .12;
    c = document.createElement("canvas");
    c.width = Math.ceil(cw + pad * 2); c.height = Math.ceil(ch + pad * 2);
    const q = c.getContext("2d"), base = pad + ch * .92;
    const puffs = [];
    const n = 6 + Math.floor(H(seed) * 4);
    for (let i = 0; i < n; i++) {
      const f = (i + .5) / n, dome = Math.sin(f * Math.PI);
      const r = cw * (.1 + .12 * dome + H(seed * 13 + i) * .05);
      puffs.push([pad + cw * (.08 + f * .84) + (H(seed * 7 + i) - .5) * cw * .05, base - r * (.55 + dome * .6), r]);
    }
    puffs.push([pad + cw * (.35 + H(seed + 5) * .3), base - cw * .3, cw * .2]);
    const blob = (dy, scale) => { q.beginPath(); for (const [x, y, r] of puffs) { q.moveTo(x + r * scale, y + dy); q.arc(x, y + dy, r * scale, 0, Math.PI * 2); } q.fill(); };
    q.filter = `blur(${Math.max(1, cw * .012)}px)`;
    // underside
    q.fillStyle = P.shade; blob(0, 1);
    // body, lit from above (or from below at sunset)
    const gr = q.createLinearGradient(0, pad, 0, base);
    if (P.below) { gr.addColorStop(0, P.shade); gr.addColorStop(.55, P.mid); gr.addColorStop(1, P.lit); }
    else { gr.addColorStop(0, P.lit); gr.addColorStop(.6, P.mid); gr.addColorStop(1, P.shade); }
    q.fillStyle = gr; blob(P.below ? cw * .02 : -cw * .035, .93);
    // soft highlights on the brightest puffs
    q.filter = `blur(${Math.max(1, cw * .02)}px)`;
    q.globalAlpha = .55; q.fillStyle = P.lit;
    for (const [x, y, r] of puffs) { q.beginPath(); q.arc(x - r * .15, y + (P.below ? r * .35 : -r * .3), r * .45, 0, Math.PI * 2); q.fill(); }
    q.globalAlpha = 1; q.filter = "none";
    // flatten the base
    q.globalCompositeOperation = "destination-out";
    const cut = q.createLinearGradient(0, base - ch * .06, 0, base + ch * .05);
    cut.addColorStop(0, "rgba(0,0,0,0)"); cut.addColorStop(1, "rgba(0,0,0,1)");
    q.fillStyle = cut; q.fillRect(0, base - ch * .06, c.width, c.height);
    q.globalCompositeOperation = "source-over";
    cloudCache.set(key, c);
    return c;
  }
  /** A drifting cloud field: n clouds of width around size, in the band [y0, y1] of the canvas. */
  function cloudField(g, w, h, t, o, pal, n, size, y0, y1, speed, seed = 0) {
    for (let i = 0; i < n; i++) {
      const cw = size * (.6 + H(seed + i * 3.1) * .8), sp = cloudSprite(seed * 31 + i, cw, pal);
      const span = w + sp.width * 2;
      const x = ((H(seed + i * 7.7) * span + t * speed * (.6 + H(seed + i) * .8) * o.scale) % span) - sp.width;
      const y = h * (y0 + H(seed + i * 5.3) * (y1 - y0)) - sp.height / 2;
      g.globalAlpha = CLOUD_PAL[pal].alpha * (.8 + H(seed + i * 2.2) * .2);
      g.drawImage(sp, x, y);
    }
    g.globalAlpha = 1;
  }

  // ------------------------------------------------------------------ space: nebula, parallax stars, ringed planet, moon
  function space(g, w, h, t, o) {
    const sky = g.createLinearGradient(0, 0, w, h);
    sky.addColorStop(0, "#02030a"); sky.addColorStop(1, "#0a0c22");
    g.fillStyle = sky; g.fillRect(0, 0, w, h);
    g.globalCompositeOperation = "lighter";
    [[o.accent, .32, .25, .55], [[255, 80, 190], .7, .2, .4], [[60, 200, 255], .45, .75, .35]].forEach(([c, cx, cy, r], k) => {
      const x = w * (cx + .04 * Math.sin(t * .05 + k)), y = h * (cy + .05 * Math.cos(t * .04 + k * 2)), R = Math.max(w, h) * r;
      const gr = g.createRadialGradient(x, y, 0, x, y, R);
      gr.addColorStop(0, rgba(c, .22)); gr.addColorStop(1, rgba(c, 0));
      g.fillStyle = gr; g.fillRect(0, 0, w, h);
    });
    g.globalCompositeOperation = "source-over";
    stars(g, w, h, t, o.stars, 1, 0.6);

    // planet with drifting bands, a shadowed side and a ring
    const px = w * .78, py = h * .78, pr = Math.min(w, h) * .32;
    const base = mix(o.accent, [120, 70, 200], .35);
    const ring = (front) => {
      g.save(); g.translate(px, py); g.rotate(-0.35); g.scale(1, .28);
      g.beginPath(); g.arc(0, 0, pr * 1.75, front ? 0 : Math.PI, front ? Math.PI : Math.PI * 2);
      g.lineWidth = pr * .16; g.strokeStyle = rgba(mix(base, [255, 255, 255], .5), front ? .55 : .3); g.stroke();
      g.lineWidth = pr * .05; g.strokeStyle = rgba([255, 255, 255], front ? .35 : .15); g.beginPath(); g.arc(0, 0, pr * 1.55, front ? 0 : Math.PI, front ? Math.PI : Math.PI * 2); g.stroke();
      g.restore();
    };
    ring(false);
    const glow = g.createRadialGradient(px, py, pr * .9, px, py, pr * 1.35);
    glow.addColorStop(0, rgba(base, .45)); glow.addColorStop(1, rgba(base, 0));
    g.fillStyle = glow; g.fillRect(px - pr * 1.5, py - pr * 1.5, pr * 3, pr * 3);
    g.save(); g.beginPath(); g.arc(px, py, pr, 0, Math.PI * 2); g.clip();
    const body = g.createLinearGradient(px - pr, py - pr, px + pr, py + pr);
    body.addColorStop(0, rgba(mix(base, [255, 255, 255], .35), 1)); body.addColorStop(1, rgba(mix(base, [0, 0, 0], .5), 1));
    g.fillStyle = body; g.fillRect(px - pr, py - pr, pr * 2, pr * 2);
    for (let i = 0; i < 7; i++) {
      const by = py - pr + (i + .5) * pr * 2 / 7 + Math.sin(t * .3 + i) * pr * .03;
      g.fillStyle = rgba(i % 2 ? [255, 255, 255] : [0, 0, 0], .08 + .04 * Math.sin(t * .2 + i * 1.7));
      g.fillRect(px - pr, by, pr * 2, pr * (0.12 + .06 * H(i)));
    }
    const shade = g.createRadialGradient(px - pr * .45, py - pr * .45, pr * .2, px, py, pr * 1.1);
    shade.addColorStop(0, "rgba(0,0,0,0)"); shade.addColorStop(1, "rgba(0,0,12,.75)");
    g.fillStyle = shade; g.fillRect(px - pr, py - pr, pr * 2, pr * 2);
    g.restore();
    ring(true);
    // moon on an orbit
    const a = t * .12, mx = px + Math.cos(a) * pr * 2.3, my = py + Math.sin(a) * pr * .7 - pr * .2, mr = pr * .13;
    if (Math.sin(a) > -0.2 || Math.hypot(mx - px, my - py) > pr) {
      const mg = g.createRadialGradient(mx - mr * .4, my - mr * .4, 0, mx, my, mr);
      mg.addColorStop(0, "#e8ecf5"); mg.addColorStop(1, "#59607a");
      g.fillStyle = mg; g.beginPath(); g.arc(mx, my, mr, 0, Math.PI * 2); g.fill();
    }
    if (o.motion) shooting(g, w, h, t, 2 + o.level, o.accent);
  }

  // ------------------------------------------------------------------ sunset: moving sun, layered mountains, clouds, lake
  function ridge(x, seed, rough) {
    return Math.sin(x * .004 + seed) * .5 + Math.sin(x * .011 + seed * 2) * .25 * rough + Math.sin(x * .027 + seed * 3) * .1 * rough;
  }
  function sunset(g, w, h, t, o) {
    const horizon = h * .66;
    // sky: deep indigo → violet → magenta → coral → gold at the horizon
    const sky = g.createLinearGradient(0, 0, 0, horizon);
    sky.addColorStop(0, "#1b1446"); sky.addColorStop(.28, "#4a2470"); sky.addColorStop(.52, "#a8357c");
    sky.addColorStop(.74, "#f26b5b"); sky.addColorStop(.9, "#ffb15e"); sky.addColorStop(1, "#ffe39a");
    g.fillStyle = sky; g.fillRect(0, 0, w, horizon + 2);
    stars(g, w, h, t, Math.round(o.stars * .5), .28, 0);
    const sx = w * .58, sunR = Math.min(w, h) * .1, sunY = horizon - sunR * (.35 + .08 * Math.sin(t * .05));
    // crepuscular rays
    g.save(); g.globalCompositeOperation = "lighter";
    for (let i = 0; i < 9; i++) {
      const a = -Math.PI + (i + .5) / 9 * Math.PI + Math.sin(t * .05 + i) * .03, spread = .045 + H(i + 60) * .04;
      g.fillStyle = `rgba(255,190,120,${.05 + H(i + 70) * .05})`;
      g.beginPath(); g.moveTo(sx, sunY);
      g.lineTo(sx + Math.cos(a - spread) * w * 1.2, sunY + Math.sin(a - spread) * w * 1.2);
      g.lineTo(sx + Math.cos(a + spread) * w * 1.2, sunY + Math.sin(a + spread) * w * 1.2);
      g.closePath(); g.fill();
    }
    const corona = g.createRadialGradient(sx, sunY, sunR * .6, sx, sunY, sunR * 5);
    corona.addColorStop(0, "rgba(255,225,150,.75)"); corona.addColorStop(.3, "rgba(255,150,90,.25)"); corona.addColorStop(1, "rgba(255,90,90,0)");
    g.fillStyle = corona; g.fillRect(0, 0, w, horizon);
    g.restore();
    // the sun, cut by thin haze bands
    const sun = g.createLinearGradient(0, sunY - sunR, 0, sunY + sunR);
    sun.addColorStop(0, "#fff6c8"); sun.addColorStop(.6, "#ffc26a"); sun.addColorStop(1, "#ff7a3a");
    g.fillStyle = sun; g.beginPath(); g.arc(sx, sunY, sunR, 0, Math.PI * 2); g.fill();
    g.fillStyle = "rgba(242,107,91,.55)";
    for (let i = 0; i < 4; i++) g.fillRect(sx - sunR, sunY + sunR * (.15 + i * .2), sunR * 2, sunR * (.04 + i * .025));
    // clouds lit from below by the setting sun
    cloudField(g, w, h, t, o, "sunset", 4 + o.level, w * .2, .1, .42, 4, 7);
    // mountain ranges with haze between them
    const ranges = [[.5, "#8b3f86", "#c25c86", 14, .3], [.57, "#5c2a6e", "#8b3f86", 22, .6], [.63, "#341a4c", "#5c2a6e", 30, .9]];
    ranges.forEach(([base, top, bottom, amp, seed], li) => {
      const gr = g.createLinearGradient(0, h * (base - .1), 0, horizon + 4);
      gr.addColorStop(0, top); gr.addColorStop(1, bottom);
      g.fillStyle = gr; g.beginPath(); g.moveTo(0, horizon + 4);
      for (let x = 0; x <= w + 6; x += 5) g.lineTo(x, h * base - ridge(x + li * 400, seed * 7, .8 + li * .2) * amp * h / 200);
      g.lineTo(w, horizon + 4); g.closePath(); g.fill();
      const haze = g.createLinearGradient(0, horizon - h * .06, 0, horizon + 2);
      haze.addColorStop(0, "rgba(255,150,120,0)"); haze.addColorStop(1, `rgba(255,150,120,${.22 - li * .05})`);
      g.fillStyle = haze; g.fillRect(0, horizon - h * .06, w, h * .07);
    });
    // lake reflecting the sky, with the sun's glittering path
    const lake = g.createLinearGradient(0, horizon, 0, h);
    lake.addColorStop(0, "#f08a68"); lake.addColorStop(.18, "#a8357c"); lake.addColorStop(.6, "#3a1d5c"); lake.addColorStop(1, "#140c26");
    g.fillStyle = lake; g.fillRect(0, horizon + 3, w, h - horizon);
    for (let i = 0; i < 26; i++) {
      const f = i / 26, y = horizon + 5 + f * f * (h - horizon) * .95;
      const lw = sunR * (2.2 - f * 1.1) * (.55 + .45 * Math.sin(t * 2.2 + i * 1.7));
      g.fillStyle = `rgba(255,${215 - f * 80},${150 - f * 60},${.6 - f * .45})`;
      g.fillRect(sx - lw / 2 + Math.sin(t * 1.3 + i * 2.1) * sunR * .25, y, lw, Math.max(1, h / 260));
    }
    for (let i = 0; i < 40; i++) {
      const y = horizon + 6 + H(i + 300) * (h - horizon - 10), lw = w * (.02 + H(i + 310) * .06);
      g.fillStyle = `rgba(255,170,190,${.05 + .06 * Math.sin(t + i)})`;
      g.fillRect(H(i + 320) * w, y, lw, 1);
    }
    // the near shore with pine silhouettes
    g.fillStyle = "#12091f";
    g.beginPath(); g.moveTo(0, h);
    for (let x = 0; x <= w; x += 6) g.lineTo(x, h * (.93 - .03 * Math.sin(x / w * 4 + 1)));
    g.lineTo(w, h); g.closePath(); g.fill();
    for (let i = 0; i < 9; i++) {
      const tx = (i < 5 ? i * .045 + .01 : .78 + (i - 5) * .055) * w, ty = h * (.93 - .03 * Math.sin(tx / w * 4 + 1)), th = h * (.12 + H(i + 400) * .1), tw2 = th * .32;
      g.beginPath(); g.moveTo(tx, ty - th);
      for (let k = 1; k <= 5; k++) { const yy = ty - th + th * k / 5, ww = tw2 * k / 5; g.lineTo(tx + ww, yy); g.lineTo(tx + ww * .45, yy); }
      for (let k = 5; k >= 1; k--) { const yy = ty - th + th * k / 5, ww = tw2 * k / 5; g.lineTo(tx - ww * .45, yy); g.lineTo(tx - ww, yy); }
      g.closePath(); g.fill();
    }
    // a flock of birds and a few fireflies over the water
    if (o.motion) {
      for (let b = 0; b < 7; b++) {
        const period = 26, p = ((t + 3) % period) / period;
        const bx = -60 + p * (w + 120) + (b % 3) * 14 - b * 9, by = h * .3 + Math.sin(p * 9) * 10 + (b % 2) * 9 + b * 3, wing = Math.sin(t * 9 + b) * 3 + 4;
        g.strokeStyle = "rgba(30,10,40,.85)"; g.lineWidth = Math.max(1, w / 900);
        g.beginPath(); g.moveTo(bx - 6, by - wing); g.quadraticCurveTo(bx - 2, by - 1, bx, by); g.quadraticCurveTo(bx + 2, by - 1, bx + 6, by - wing); g.stroke();
      }
      for (let i = 0; i < 12; i++) {
        const fx = H(i + 500) * w, fy = h * (.82 + H(i + 510) * .1) + Math.sin(t + i) * 4, a = Math.max(0, Math.sin(t * 1.7 + i * 2));
        g.fillStyle = `rgba(255,230,140,${a})`; g.beginPath(); g.arc(fx, fy, Math.max(1, w / 700), 0, Math.PI * 2); g.fill();
      }
    }
  }

  // ------------------------------------------------------------------ aurora / starfall / nebula
  function aurora(g, w, h, t, o) {
    const sky = g.createLinearGradient(0, 0, 0, h);
    sky.addColorStop(0, "#05060c"); sky.addColorStop(1, "#0b1020");
    g.fillStyle = sky; g.fillRect(0, 0, w, h);
    stars(g, w, h, t, o.stars, 1, 0);
    g.globalCompositeOperation = "lighter";
    for (let k = 0; k < 3; k++) {
      const col = k === 1 ? [90, 255, 200] : k === 2 ? [190, 110, 255] : o.accent;
      g.beginPath();
      for (let x = 0; x <= w; x += 6) {
        const y = h * (.32 + k * .09) + Math.sin(x * .008 / o.scale + t * .5 + k * 2) * h * .07 + Math.sin(x * .021 / o.scale - t * .8 + k) * h * .025;
        x === 0 ? g.moveTo(x, y) : g.lineTo(x, y);
      }
      g.lineTo(w, h); g.lineTo(0, h); g.closePath();
      const gr = g.createLinearGradient(0, h * (.2 + k * .09), 0, h * (.75 + k * .05));
      gr.addColorStop(0, rgba(col, 0)); gr.addColorStop(.15, rgba(col, .28)); gr.addColorStop(1, rgba(col, 0));
      g.fillStyle = gr; g.fill();
    }
    g.globalCompositeOperation = "source-over";
    if (o.motion) shooting(g, w, h, t, 1 + o.level, o.accent);
  }
  function starfall(g, w, h, t, o) {
    const sky = g.createLinearGradient(0, 0, 0, h);
    sky.addColorStop(0, "#03040a"); sky.addColorStop(1, "#0d1226");
    g.fillStyle = sky; g.fillRect(0, 0, w, h);
    stars(g, w, h, t, o.stars * 1.5, 1, 0.3);
    if (o.motion) shooting(g, w, h, t, 5 + o.level * 4, o.accent);
  }
  function nebula(g, w, h, t, o) {
    g.fillStyle = "#07040f"; g.fillRect(0, 0, w, h);
    stars(g, w, h, t, o.stars, 1, 0.2);
    g.globalCompositeOperation = "lighter";
    [o.accent, [255, 90, 200], [80, 200, 255]].forEach((col, k) => {
      const x = w * (.5 + .3 * Math.sin(t * .13 + k * 2.1)), y = h * (.5 + .25 * Math.cos(t * .11 + k * 1.7)), r = Math.max(w, h) * (.35 + .05 * Math.sin(t * .3 + k));
      const gr = g.createRadialGradient(x, y, 0, x, y, r);
      gr.addColorStop(0, rgba(col, .32)); gr.addColorStop(1, rgba(col, 0));
      g.fillStyle = gr; g.fillRect(0, 0, w, h);
    });
    g.globalCompositeOperation = "source-over";
    if (o.motion) shooting(g, w, h, t, 1 + o.level, o.accent);
  }

  // ------------------------------------------------------------------ Frutiger Aero: glossy sky, green hills, bubbles
  function aero(g, w, h, t, o) {
    const sky = g.createLinearGradient(0, 0, 0, h);
    sky.addColorStop(0, "#1585ea"); sky.addColorStop(.65, "#8fd4ff"); sky.addColorStop(1, "#d8f3ff");
    g.fillStyle = sky; g.fillRect(0, 0, w, h);
    const sun = g.createRadialGradient(w * .2, h * .12, 0, w * .2, h * .12, Math.max(w, h) * .5);
    sun.addColorStop(0, "rgba(255,252,225,.85)"); sun.addColorStop(1, "rgba(255,252,225,0)");
    g.fillStyle = sun; g.fillRect(0, 0, w, h);
    cloudField(g, w, h, t, o, "day", 4 + o.level, w * .22, .08, .42, 5, 1);
    [[.74, .05, 2.2, "#7ad84a", "#3d9b25"], [.84, .06, 1.6, "#5cc735", "#257a14"]].forEach(([base, amp, fr, c1, c2], k) => {
      g.beginPath(); g.moveTo(0, h);
      for (let x = 0; x <= w; x += 4) g.lineTo(x, h * (base + amp * Math.sin(x / w * fr * Math.PI + k * 2)));
      g.lineTo(w, h); g.closePath();
      const gr = g.createLinearGradient(0, h * (base - amp), 0, h);
      gr.addColorStop(0, c1); gr.addColorStop(1, c2);
      g.fillStyle = gr; g.fill();
      g.strokeStyle = "rgba(255,255,255,.35)"; g.lineWidth = Math.max(1, w / 500); g.stroke();
    });
    g.globalCompositeOperation = "lighter";
    for (let k = 0; k < 3; k++) {
      g.beginPath();
      for (let x = 0; x <= w; x += 4) {
        const y = h * (.48 + k * .05) + Math.sin(x / w * (2.6 + k * .5) + t * (.25 + k * .07) + k) * h * .07;
        x === 0 ? g.moveTo(x, y) : g.lineTo(x, y);
      }
      g.strokeStyle = k === 1 ? "rgba(170,255,200,.55)" : "rgba(200,240,255,.5)";
      g.lineWidth = Math.max(1.5, h * (.006 - k * .0015));
      g.shadowColor = "rgba(180,255,230,.9)"; g.shadowBlur = h * .03;
      g.stroke();
    }
    g.shadowBlur = 0;
    const sx = w * .2, sy = h * .12;
    for (let k = 1; k <= 4; k++) {
      const fx = sx + (w * .6 - sx) * k * .28, fy = sy + (h * .62 - sy) * k * .28, fr = Math.min(w, h) * (.02 + k * .012);
      const fl = g.createRadialGradient(fx, fy, 0, fx, fy, fr);
      fl.addColorStop(0, "rgba(160,230,255,.0)"); fl.addColorStop(.7, "rgba(160,230,255,.14)"); fl.addColorStop(1, "rgba(160,230,255,0)");
      g.fillStyle = fl; g.beginPath(); g.arc(fx, fy, fr, 0, Math.PI * 2); g.fill();
    }
    for (let i = 0; i < 26 + o.level * 10; i++) {
      const tw = Math.max(0, Math.sin(t * (1 + H(i + 300) * 2) + i * 3));
      const x = H(i + 200) * w, y = H(i + 250) * h * .7, r = (1 + H(i) * 2) * o.scale * tw;
      g.fillStyle = `rgba(255,255,255,${.8 * tw})`;
      g.fillRect(x - r * 2, y - .5, r * 4, 1); g.fillRect(x - .5, y - r * 2, 1, r * 4);
    }
    g.globalCompositeOperation = "source-over";
    const n = 8 + o.level * 5;
    for (let i = 0; i < n; i++) {
      const r = Math.min(w, h) * (.02 + H(i + 40) * .045);
      const y = h * 1.15 - ((t * (12 + H(i + 60) * 18) * o.scale + H(i + 80) * h * 1.3) % (h * 1.3));
      const x = H(i + 20) * w + Math.sin(t * .6 + i) * r;
      g.strokeStyle = "rgba(255,255,255,.75)"; g.lineWidth = Math.max(1, r * .08);
      g.beginPath(); g.arc(x, y, r, 0, Math.PI * 2); g.stroke();
      const sh = g.createRadialGradient(x - r * .35, y - r * .4, 0, x - r * .35, y - r * .4, r * .55);
      sh.addColorStop(0, "rgba(255,255,255,.9)"); sh.addColorStop(1, "rgba(255,255,255,0)");
      g.fillStyle = sh; g.beginPath(); g.arc(x, y, r, 0, Math.PI * 2); g.fill();
    }
  }

  // ------------------------------------------------------------------ Dreamcore: overexposed summer sky, a staircase into the clouds
  function dreamcore(g, w, h, t, o) {
    const sky = g.createLinearGradient(0, 0, 0, h);
    sky.addColorStop(0, "#6fb2ff"); sky.addColorStop(.45, "#b4dcff"); sky.addColorStop(.7, "#eef8ff"); sky.addColorStop(1, "#ffffff");
    g.fillStyle = sky; g.fillRect(0, 0, w, h);
    const hz = h * .7;
    cloudField(g, w, h, t, o, "dream", 5 + o.level, w * .28, .06, .5, 2.5, 3);
    // the grass field with a bright haze on the horizon
    const field = g.createLinearGradient(0, hz, 0, h);
    field.addColorStop(0, "#c9f0a8"); field.addColorStop(.25, "#94d86c"); field.addColorStop(1, "#5aa646");
    g.fillStyle = field; g.fillRect(0, hz, w, h - hz);
    g.globalAlpha = .25;
    for (let i = 0; i < 160 + o.level * 80; i++) {
      const x = H(i + 500) * w, y = hz + Math.pow(H(i + 520), 1.6) * (h - hz), l = (2 + (y - hz) / (h - hz) * 7) * o.scale;
      g.strokeStyle = H(i) > .5 ? "#3f8a2e" : "#d8ffb8"; g.lineWidth = Math.max(1, o.scale * .8);
      g.beginPath(); g.moveTo(x, y); g.lineTo(x + Math.sin(t * 1.2 + i) * l * .3, y - l); g.stroke();
    }
    g.globalAlpha = 1;
    const haze = g.createLinearGradient(0, hz - h * .08, 0, hz + h * .1);
    haze.addColorStop(0, "rgba(255,255,255,0)"); haze.addColorStop(.5, "rgba(255,255,255,.85)"); haze.addColorStop(1, "rgba(255,255,255,0)");
    g.fillStyle = haze; g.fillRect(0, hz - h * .08, w, h * .18);
    // a white staircase climbing out of the grass into a cloud
    const steps = 11, sx0 = w * .7, sy0 = h * .9, sx1 = w * .86, sy1 = h * .3;
    for (let i = steps - 1; i >= 0; i--) {
      const f = i / steps, x = sx0 + (sx1 - sx0) * f, y = sy0 + (sy1 - sy0) * f, sw = w * .055 * (1 - f * .45), sh = (sy0 - sy1) / steps;
      g.globalAlpha = 1 - f * .55;
      g.fillStyle = "#e9eef8"; g.fillRect(x - sw / 2, y - sh * .35, sw, sh * 1.35);
      g.fillStyle = "#ffffff"; g.fillRect(x - sw / 2, y - sh * .35, sw, sh * .35);
    }
    g.globalAlpha = 1;
    { const sp = cloudSprite(99, w * .2, "dream"); g.drawImage(sp, sx1 - sp.width / 2, sy1 - sp.height * .62); }
    // a lone open door in the field, light pouring out
    const dw = h * .07, dh = h * .14, dx = w * .33, dy = hz + h * .07 - dh;
    const light = g.createRadialGradient(dx, dy + dh * .6, 0, dx, dy + dh * .6, dh * 1.6);
    light.addColorStop(0, "rgba(255,252,230,.9)"); light.addColorStop(1, "rgba(255,252,230,0)");
    g.fillStyle = light; g.fillRect(dx - dh * 1.6, dy - dh, dh * 3.2, dh * 3.2);
    g.fillStyle = "#fffef4"; g.fillRect(dx - dw / 2, dy, dw, dh);
    g.strokeStyle = "#f3c6d8"; g.lineWidth = Math.max(2, dw * .1); g.strokeRect(dx - dw / 2, dy, dw, dh);
    g.fillStyle = "#f8d4e4"; g.beginPath(); g.moveTo(dx + dw / 2, dy); g.lineTo(dx + dw * .95, dy + dh * .08); g.lineTo(dx + dw * .95, dy + dh * 1.02); g.lineTo(dx + dw / 2, dy + dh); g.closePath(); g.fill();
    // a pale daytime moon, floating light orbs and soft sparkles
    g.fillStyle = "rgba(255,255,255,.75)"; g.beginPath(); g.arc(w * .3, h * .16, h * .045, 0, Math.PI * 2); g.fill();
    g.fillStyle = "rgba(180,210,250,.35)"; g.beginPath(); g.arc(w * .3 + h * .015, h * .16 - h * .01, h * .04, 0, Math.PI * 2); g.fill();
    g.globalCompositeOperation = "lighter";
    for (let i = 0; i < 14 + o.level * 5; i++) {
      const x = (H(i + 800) * w + Math.sin(t * .2 + i) * 30 * o.scale), y = h * (.15 + H(i + 810) * .7) + Math.cos(t * .25 + i) * 20 * o.scale, r = (3 + H(i + 820) * 9) * o.scale;
      const orb = g.createRadialGradient(x, y, 0, x, y, r);
      orb.addColorStop(0, "rgba(255,255,255,.75)"); orb.addColorStop(1, "rgba(255,240,250,0)");
      g.fillStyle = orb; g.fillRect(x - r, y - r, r * 2, r * 2);
    }
    for (let i = 0; i < 20; i++) {
      const tw = Math.max(0, Math.sin(t * (.8 + H(i + 700)) + i * 2));
      const x = H(i + 710) * w, y = H(i + 720) * h * .65, r = (2 + H(i) * 3) * o.scale * tw;
      g.fillStyle = `rgba(255,255,255,${tw})`;
      g.fillRect(x - r * 2, y - .5, r * 4, 1.2); g.fillRect(x - .5, y - r * 2, 1.2, r * 4);
    }
    g.globalCompositeOperation = "source-over";
    // white dream vignette and bloom
    const v = g.createRadialGradient(w / 2, h * .45, Math.min(w, h) * .3, w / 2, h * .45, Math.max(w, h) * .8);
    v.addColorStop(0, "rgba(255,255,255,0)"); v.addColorStop(1, "rgba(255,255,255,.7)");
    g.fillStyle = v; g.fillRect(0, 0, w, h);
  }

  // ------------------------------------------------------------------ Weirdcore: a washed-out low-quality photo of an empty field,
  // power lines running to the horizon, a cryptic caption with an arrow, VHS noise
  const lowCanvas = document.createElement("canvas");
  function weirdcore(g, w, h, t, o) {
    const lw = Math.max(60, Math.round(w / 3)), lh = Math.max(34, Math.round(h / 3));
    if (lowCanvas.width !== lw || lowCanvas.height !== lh) { lowCanvas.width = lw; lowCanvas.height = lh; }
    const q = lowCanvas.getContext("2d");
    const sky = q.createLinearGradient(0, 0, 0, lh);
    sky.addColorStop(0, "#9fb8c9"); sky.addColorStop(.6, "#d9e3e6"); sky.addColorStop(1, "#eef0e6");
    q.fillStyle = sky; q.fillRect(0, 0, lw, lh);
    cloudField(q, lw, lh, t, { scale: 1 }, "weird", 4, lw * .22, .1, .4, .5, 5);
    const hz = lh * .62;
    const field = q.createLinearGradient(0, hz, 0, lh);
    field.addColorStop(0, "#a9b77a"); field.addColorStop(1, "#6f8a45");
    q.fillStyle = field; q.fillRect(0, hz, lw, lh - hz);
    q.fillStyle = "#7d8f6a"; q.fillRect(0, hz - 1, lw, 1.5);
    // a lone tree on the horizon
    q.fillStyle = "#4c5a3c"; q.fillRect(lw * .27, hz - lh * .09, 1.2, lh * .09);
    q.beginPath(); q.arc(lw * .27 + .6, hz - lh * .1, lh * .05, 0, Math.PI * 2); q.fill();
    // power poles getting smaller towards the vanishing point, with sagging wires between them
    const vx = lw * .78, vy = hz;
    let prev = null;
    for (let i = 0; i < 7; i++) {
      const f = Math.pow(.62, i), px = vx + (lw * -.42) * f, ph = lh * .62 * f, top = vy - ph + (lh - vy) * f * .55;
      const bottom = top + ph;
      q.fillStyle = "#3b3329"; q.fillRect(px, top, Math.max(1, 2.2 * f), ph);
      q.fillRect(px - 6 * f, top + ph * .06, 12 * f + 1, Math.max(1, 1.4 * f));
      if (prev) {
        q.strokeStyle = "rgba(40,36,30,.85)"; q.lineWidth = .6;
        for (const off of [-5, 5]) {
          q.beginPath(); q.moveTo(prev.x + off * prev.f, prev.top + prev.ph * .07);
          q.quadraticCurveTo((prev.x + px) / 2 + off * (prev.f + f) / 2, (prev.top + top) / 2 + 3 * prev.f + prev.ph * .07, px + off * f, top + ph * .07);
          q.stroke();
        }
      }
      prev = { x: px, top, ph, f };
    }
    // blocky "compressed" pixels + noise, then scale up without smoothing
    const seed = Math.floor(t * 10);
    for (let i = 0; i < 90 + o.level * 40; i++) {
      q.fillStyle = H(i + seed * 3.1) > .5 ? "rgba(255,255,255,.1)" : "rgba(0,0,0,.1)";
      q.fillRect(Math.floor(H(i * 2.7 + seed) * lw), Math.floor(H(i * 5.3 + seed) * lh), 1, 1);
    }
    g.imageSmoothingEnabled = false;
    g.drawImage(lowCanvas, 0, 0, w, h);
    g.imageSmoothingEnabled = true;
    // a swing set standing alone in the field, one seat swinging by itself
    { const bx = w * .58, by = h * .78, sw = w * .09, sh = h * .17;
      g.strokeStyle = "#5b5f63"; g.lineWidth = Math.max(2, w / 500);
      g.beginPath(); g.moveTo(bx - sw / 2 - sh * .25, by); g.lineTo(bx - sw / 2, by - sh); g.lineTo(bx - sw / 2 + sh * .25, by);
      g.moveTo(bx + sw / 2 - sh * .25, by); g.lineTo(bx + sw / 2, by - sh); g.lineTo(bx + sw / 2 + sh * .25, by);
      g.moveTo(bx - sw / 2, by - sh); g.lineTo(bx + sw / 2, by - sh); g.stroke();
      const swing = (x0, a) => {
        const ex = x0 + Math.sin(a) * sh * .72, ey = by - sh + Math.cos(a) * sh * .72;
        g.strokeStyle = "#3c3f42"; g.lineWidth = Math.max(1, w / 900);
        g.beginPath(); g.moveTo(x0 - sw * .08, by - sh); g.lineTo(ex - sw * .08, ey); g.moveTo(x0 + sw * .08, by - sh); g.lineTo(ex + sw * .08, ey); g.stroke();
        g.fillStyle = "#6b2a24"; g.fillRect(ex - sw * .11, ey, sw * .22, Math.max(2, h * .008));
      };
      swing(bx - sw * .22, Math.sin(t * 1.3) * .45);
      swing(bx + sw * .22, 0);
    }
    // faint chromatic fringe over the whole picture
    g.globalCompositeOperation = "lighter"; g.globalAlpha = .06;
    g.drawImage(lowCanvas, 2, 0, w, h);
    g.globalAlpha = 1; g.globalCompositeOperation = "source-over";
    const band = (t * .08 % 1) * h;
    g.fillStyle = "rgba(255,255,255,.07)"; g.fillRect(0, band, w, h * .025);
    g.fillStyle = "rgba(0,0,0,.05)";
    for (let y = 0; y < h; y += 3) g.fillRect(0, y, w, 1);
  }

  // ------------------------------------------------------------------ Minecraft weirdcore: empty blocky land, square sun
  function mcweird(g, w, h, t, o) {
    const sky = g.createLinearGradient(0, 0, 0, h);
    sky.addColorStop(0, "#5c80c8"); sky.addColorStop(1, "#b9cbe8");
    g.fillStyle = sky; g.fillRect(0, 0, w, h);
    const b = Math.max(3, Math.round(w / 48));
    const s = b * 3;
    g.fillStyle = "#fffbd0"; g.fillRect(Math.round(w * .74), Math.round(h * .16 + Math.sin(t * .02) * b), s, s);
    const cols = Math.ceil(w / b) + 1;
    for (let c = 0; c < cols; c++) {
      const far = Math.round(h * .52 / b - Math.floor(H(Math.floor(c / 3) + 300) * 4)) * b;
      g.fillStyle = "#7c9d8f"; g.fillRect(c * b, far, b, h - far);
    }
    for (let c = 0; c < cols; c++) {
      const top = Math.round(h * .64 / b - Math.floor(H(Math.floor(c / 2) + 100) * 3)) * b;
      for (let y = top; y < h; y += b) {
        const shade = .88 + H(c * 31 + y) * .12;
        const base = y === top ? [92, 150, 60] : [118, 84, 56];
        g.fillStyle = `rgb(${Math.round(base[0] * shade)},${Math.round(base[1] * shade)},${Math.round(base[2] * shade)})`;
        g.fillRect(c * b, y, b, b);
      }
    }
    for (let k = 0; k < 7; k++) {
      const cw = b * (4 + Math.floor(H(k + 400) * 6)), cx = ((H(k + 410) * w + t * 3 * o.scale) % (w + cw * 2)) - cw, cy = Math.round(h * (.06 + H(k + 420) * .22) / b) * b;
      g.fillStyle = "rgba(255,255,255,.92)"; g.fillRect(Math.round(cx / b) * b, cy, cw, b * 2);
      g.fillStyle = "rgba(220,228,240,.9)"; g.fillRect(Math.round(cx / b) * b, cy + b * 2, cw, b);
    }
    const tx = Math.round(w * .22 / b) * b, tTop = Math.round(h * .64 / b - Math.floor(H(Math.floor(tx / b / 2) + 100) * 3)) * b;
    g.fillStyle = "#6b4f2c"; g.fillRect(tx, tTop - b * 4, b, b * 4);
    for (let ly = 0; ly < 3; ly++) for (let lx = -2; lx <= 2; lx++) {
      if (ly === 2 && Math.abs(lx) === 2) continue;
      g.fillStyle = H(lx * 7 + ly * 13) > .5 ? "#3f7a2a" : "#356a22"; g.fillRect(tx + lx * b, tTop - b * (6 + ly) + b, b, b);
    }
    const mx = Math.round(w * .8 / b) * b, my = Math.round((h * .2 + Math.sin(t * .6) * b) / b) * b;
    for (let yy = 0; yy < 2; yy++) for (let xx = 0; xx < 2; xx++) { g.fillStyle = (xx + yy) % 2 ? "#f800dc" : "#000"; g.fillRect(mx + xx * b, my + yy * b, b, b); }
    const fog = g.createLinearGradient(0, h * .45, 0, h * .8);
    fog.addColorStop(0, "rgba(200,210,225,0)"); fog.addColorStop(.5, "rgba(200,210,225,.35)"); fog.addColorStop(1, "rgba(200,210,225,0)");
    g.fillStyle = fog; g.fillRect(0, 0, w, h);
    const seed = Math.floor(t * 10);
    for (let i = 0; i < 160 + o.level * 80; i++) {
      g.fillStyle = H(i + seed * 3.7) > .5 ? "rgba(255,255,255,.08)" : "rgba(0,0,0,.1)";
      g.fillRect(Math.floor(H(i * 2.3 + seed) * w), Math.floor(H(i * 4.1 + seed) * h), 1, 1);
    }
  }

  // ------------------------------------------------------------------ New Year: snow, garland, fireworks
  function newyear(g, w, h, t, o) {
    // night sky with an aurora, stars and a big moon
    const sky = g.createLinearGradient(0, 0, 0, h);
    sky.addColorStop(0, "#050a22"); sky.addColorStop(.5, "#0d1d4a"); sky.addColorStop(.8, "#243f78"); sky.addColorStop(1, "#33558f");
    g.fillStyle = sky; g.fillRect(0, 0, w, h);
    stars(g, w, h, t, Math.round(o.stars * .8), .6, 0);
    g.save(); g.globalCompositeOperation = "lighter";
    for (let k = 0; k < 2; k++) {
      g.beginPath();
      for (let x = 0; x <= w; x += 6) {
        const y = h * (.2 + k * .07) + Math.sin(x / w * 5 + t * .25 + k * 2) * h * .04 + Math.sin(x / w * 13 - t * .4) * h * .012;
        x === 0 ? g.moveTo(x, y) : g.lineTo(x, y);
      }
      g.lineTo(w, h * .55); g.lineTo(0, h * .55); g.closePath();
      const gr = g.createLinearGradient(0, h * (.12 + k * .07), 0, h * .5);
      gr.addColorStop(0, `rgba(${k ? "120,90,255" : "60,255,170"},0)`); gr.addColorStop(.12, `rgba(${k ? "120,90,255" : "60,255,170"},.16)`); gr.addColorStop(1, "rgba(60,255,170,0)");
      g.fillStyle = gr; g.fill();
    }
    g.restore();
    const mx = w * .3, my = h * .17, mr = Math.min(w, h) * .065;
    const halo = g.createRadialGradient(mx, my, mr, mx, my, mr * 4);
    halo.addColorStop(0, "rgba(210,225,255,.3)"); halo.addColorStop(1, "rgba(210,225,255,0)");
    g.fillStyle = halo; g.fillRect(mx - mr * 4, my - mr * 4, mr * 8, mr * 8);
    const mg = g.createRadialGradient(mx - mr * .3, my - mr * .3, mr * .2, mx, my, mr);
    mg.addColorStop(0, "#ffffff"); mg.addColorStop(1, "#d8e2f6");
    g.fillStyle = mg; g.beginPath(); g.arc(mx, my, mr, 0, Math.PI * 2); g.fill();
    g.fillStyle = "rgba(160,175,210,.45)";
    [[-.3, -.2, .2], [.3, .25, .14], [.1, -.4, .1], [-.2, .35, .12]].forEach(([dx, dy, r]) => { g.beginPath(); g.arc(mx + dx * mr, my + dy * mr, r * mr, 0, Math.PI * 2); g.fill(); });
    cloudField(g, w, h, t, o, "night", 3, w * .2, .08, .3, 2, 9);
    // fireworks now and then
    g.save(); g.globalCompositeOperation = "lighter";
    for (let k = 0; k < 2; k++) {
      const period = 5.5, tt = t + k * 2.7, cyc = Math.floor(tt / period), p = (tt % period) / period;
      if (p > .7) continue;
      const q = p / .7, cx = (.35 + H(cyc * 3 + k) * .4) * w, cy = (.1 + H(cyc * 5 + k) * .18) * h;
      const hue = Math.floor(H(cyc + k * 9) * 360), R = Math.min(w, h) * .13 * Math.sqrt(q);
      for (let i = 0; i < 26; i++) {
        const a = i / 26 * Math.PI * 2 + H(cyc + i) * .2;
        for (let tr = 0; tr < 3; tr++) {
          const rr = R * (1 - tr * .1), x = cx + Math.cos(a) * rr, y = cy + Math.sin(a) * rr + q * q * h * .04 + tr * 2;
          g.fillStyle = `hsla(${hue + tr * 15},95%,${70 - tr * 10}%,${(1 - q) * (1 - tr * .3)})`;
          g.fillRect(x, y, Math.max(1.5, w / 450) * (1 - tr * .25), Math.max(1.5, w / 450) * (1 - tr * .25));
        }
      }
    }
    g.restore();
    // distant snowy mountains
    g.fillStyle = "#5d7bb4";
    g.beginPath(); g.moveTo(0, h * .7);
    for (let x = 0; x <= w + 6; x += 5) g.lineTo(x, h * .6 - ridge(x, 11, 1) * h * .09);
    g.lineTo(w, h * .7); g.closePath(); g.fill();
    g.fillStyle = "rgba(240,246,255,.85)";
    for (let x = 0; x <= w; x += 5) { const y = h * .6 - ridge(x, 11, 1) * h * .09; if (y < h * .55) g.fillRect(x, y, 5, Math.max(2, (h * .55 - y) * .5)); }
    // forest of snowy pines on the hills
    const hill = x => h * (.72 - .035 * Math.sin(x / w * 5 + .7) - .02 * Math.sin(x / w * 11));
    g.fillStyle = "#c9d8f2"; g.beginPath(); g.moveTo(0, h);
    for (let x = 0; x <= w; x += 5) g.lineTo(x, hill(x));
    g.lineTo(w, h); g.closePath(); g.fill();
    const pine = (x, base, ph, dark, snow) => {
      g.fillStyle = dark;
      for (let k = 0; k < 4; k++) {
        const top = base - ph + ph * k * .22, bw = ph * (.16 + k * .08);
        g.beginPath(); g.moveTo(x, top); g.lineTo(x + bw, top + ph * .34); g.lineTo(x - bw, top + ph * .34); g.closePath(); g.fill();
      }
      g.fillStyle = snow;
      for (let k = 0; k < 4; k++) {
        const top = base - ph + ph * k * .22, bw = ph * (.16 + k * .08);
        g.beginPath(); g.moveTo(x, top); g.lineTo(x + bw * .55, top + ph * .17); g.lineTo(x - bw * .55, top + ph * .17); g.closePath(); g.fill();
      }
    };
    for (let i = 0; i < 26; i++) { const x = H(i + 40) * w, ph = h * (.05 + H(i + 41) * .04); pine(x, hill(x) + ph * .1, ph, "#1f3a4f", "rgba(235,243,255,.9)"); }
    // snowy foreground with soft blue shadows
    const ground = x => h * (.86 - .025 * Math.sin(x / w * 3 + 2));
    const sg = g.createLinearGradient(0, h * .8, 0, h);
    sg.addColorStop(0, "#f2f7ff"); sg.addColorStop(1, "#c4d4f0");
    g.fillStyle = sg; g.beginPath(); g.moveTo(0, h);
    for (let x = 0; x <= w; x += 5) g.lineTo(x, ground(x));
    g.lineTo(w, h); g.closePath(); g.fill();
    // cosy houses standing on the snow: snowy roofs, chimney smoke, warm windows
    [[.36, .13], [.5, .1], [.92, .12]].forEach(([fx, s2], k) => {
      const hw = w * s2 * .7, hh = hw * .62, hx = w * fx - hw / 2, hb = ground(w * fx) + hh * .08, hy = hb - hh;
      const spill = g.createRadialGradient(hx + hw / 2, hb, 0, hx + hw / 2, hb, hw * 1.2);
      spill.addColorStop(0, "rgba(255,190,100,.28)"); spill.addColorStop(1, "rgba(255,190,100,0)");
      g.fillStyle = spill; g.fillRect(hx - hw, hb - hw, hw * 3, hw * 2);
      g.fillStyle = "#6a3e2c"; g.fillRect(hx, hy, hw, hh);
      g.fillStyle = "#57301f"; for (let yy = hy + hh * .2; yy < hb; yy += hh * .2) g.fillRect(hx, yy, hw, Math.max(1, hh * .03));
      g.fillStyle = "#4a3a3a"; g.fillRect(hx + hw * .68, hy - hh * .55, hw * .12, hh * .45);
      g.fillStyle = "#3b2a2a"; g.beginPath(); g.moveTo(hx - hw * .12, hy + hh * .05); g.lineTo(hx + hw / 2, hy - hh * .62); g.lineTo(hx + hw * 1.12, hy + hh * .05); g.closePath(); g.fill();
      g.fillStyle = "#f6f9ff"; g.beginPath(); g.moveTo(hx - hw * .16, hy + hh * .02); g.lineTo(hx + hw / 2, hy - hh * .7); g.lineTo(hx + hw * 1.16, hy + hh * .02); g.lineTo(hx + hw * 1.1, hy + hh * .12); g.lineTo(hx + hw / 2, hy - hh * .52); g.lineTo(hx - hw * .1, hy + hh * .12); g.closePath(); g.fill();
      for (let i = 0; i < 5; i++) {
        const p = ((t * .25 + i / 5 + k * .3) % 1), sx2 = hx + hw * .74 + Math.sin(p * 6 + k) * hw * .08 + p * hw * .2, sy2 = hy - hh * .6 - p * hh * 1.4;
        g.fillStyle = `rgba(200,210,230,${.35 * (1 - p)})`; g.beginPath(); g.arc(sx2, sy2, hw * (.05 + p * .08), 0, Math.PI * 2); g.fill();
      }
      const flick = .85 + .15 * Math.sin(t * 3 + k * 2);
      [[.14, .3], [.56, .3]].forEach(([wx, wy]) => {
        const x0 = hx + hw * wx, y0 = hy + hh * wy, ww = hw * .26, wh = hh * .32;
        g.fillStyle = `rgba(255,${200 + 20 * flick},${110 * flick},1)`; g.fillRect(x0, y0, ww, wh);
        g.fillStyle = "#3b2418"; g.fillRect(x0 + ww / 2 - 1, y0, 2, wh); g.fillRect(x0, y0 + wh / 2 - 1, ww, 2);
        g.fillStyle = "#f6f9ff"; g.fillRect(x0 - 2, y0 + wh, ww + 4, Math.max(2, hh * .05));
      });
      g.fillStyle = "#3b2418"; g.fillRect(hx + hw * .42, hb - hh * .42, hw * .16, hh * .42);
    });
    // a snowman with a scarf
    { const sx = w * .24, sb = ground(w * .24), r = h * .045;
      g.fillStyle = "#ffffff"; [[0, r], [-r * 1.45, r * .72], [-r * 2.5, r * .5]].forEach(([dy, rr]) => { g.beginPath(); g.arc(sx, sb - r + dy, rr, 0, Math.PI * 2); g.fill(); });
      g.fillStyle = "rgba(160,180,220,.35)"; g.beginPath(); g.arc(sx + r * .25, sb - r + r * .2, r * .8, 0, Math.PI * 2); g.fill();
      g.fillStyle = "#222"; g.fillRect(sx - r * .5, sb - r * 3.35, r, r * .12); g.fillRect(sx - r * .32, sb - r * 3.9, r * .64, r * .55);
      g.fillRect(sx - r * .2, sb - r * 3.15, r * .08, r * .08); g.fillRect(sx + r * .12, sb - r * 3.15, r * .08, r * .08);
      g.fillStyle = "#ff8a1a"; g.beginPath(); g.moveTo(sx, sb - r * 3.02); g.lineTo(sx + r * .45, sb - r * 2.97); g.lineTo(sx, sb - r * 2.92); g.closePath(); g.fill();
      g.fillStyle = "#d62d3a"; g.fillRect(sx - r * .55, sb - r * 2.62, r * 1.1, r * .16); g.fillRect(sx + r * .25, sb - r * 2.55, r * .16, r * .55);
      g.fillStyle = "#222"; [0, .4, .8].forEach(d => { g.beginPath(); g.arc(sx, sb - r * 2.1 + d * r, r * .07, 0, Math.PI * 2); g.fill(); }); }
    // the big decorated fir tree
    const tx = w * .7, tb = ground(w * .7) + h * .01, th = h * .5;
    g.fillStyle = "#4a2c18"; g.fillRect(tx - th * .035, tb - th * .08, th * .07, th * .09);
    const tiers = 5;
    for (let k = 0; k < tiers; k++) {
      const top = tb - th * .08 - th * .92 + th * .92 * k / tiers * .82, bot = top + th * .92 / tiers * 1.55, bw = th * (.12 + k * .065);
      const gr = g.createLinearGradient(tx - bw, 0, tx + bw, 0);
      gr.addColorStop(0, "#0e3b22"); gr.addColorStop(.55, "#1b6b3a"); gr.addColorStop(1, "#0e3b22");
      g.fillStyle = gr; g.beginPath(); g.moveTo(tx, top);
      const teeth = 5 + k;
      g.lineTo(tx + bw, bot);
      for (let i = teeth; i >= 0; i--) { const xx = tx - bw + 2 * bw * i / teeth; g.lineTo(xx, bot + (i % 2 ? th * .015 : -th * .01)); }
      g.lineTo(tx - bw, bot); g.closePath(); g.fill();
      g.fillStyle = "rgba(244,249,255,.92)";
      g.beginPath(); g.moveTo(tx - bw, bot);
      for (let i = 0; i <= teeth; i++) { const xx = tx - bw + 2 * bw * i / teeth; g.lineTo(xx, bot - th * .012 - (i % 2 ? 0 : th * .008)); }
      g.lineTo(tx + bw, bot); g.lineTo(tx + bw * .9, bot - th * .028); g.lineTo(tx - bw * .9, bot - th * .028); g.closePath(); g.fill();
    }
    // spiral garland of chasing lights and shiny baubles
    const colors = ["#ff3b3b", "#ffd93b", "#3bff6a", "#4d7dff", "#ff5bd6"];
    for (let i = 0; i < 46; i++) {
      const f = i / 46, y = tb - th * .1 - th * .82 * (1 - f), half = th * (.05 + .38 * f) * .95, x = tx + Math.sin(f * 22) * half;
      const on = ((i - t * 9) % 6 + 6) % 6 < 2.2;
      const c = colors[i % 5];
      if (on) { const gl = g.createRadialGradient(x, y, 0, x, y, th * .03); gl.addColorStop(0, c); gl.addColorStop(1, "rgba(0,0,0,0)"); g.fillStyle = gl; g.globalAlpha = .7; g.fillRect(x - th * .03, y - th * .03, th * .06, th * .06); g.globalAlpha = 1; }
      g.fillStyle = on ? "#fff7d8" : c; g.globalAlpha = on ? 1 : .55;
      g.beginPath(); g.arc(x, y, Math.max(1.4, th * .007), 0, Math.PI * 2); g.fill(); g.globalAlpha = 1;
    }
    for (let i = 0; i < 16; i++) {
      const f = .15 + H(i + 900) * .8, y = tb - th * .1 - th * .82 * (1 - f), half = th * (.05 + .38 * f) * .7, x = tx + (H(i + 910) * 2 - 1) * half, r = th * (.014 + H(i) * .008);
      const bg2 = g.createRadialGradient(x - r * .35, y - r * .35, r * .1, x, y, r);
      bg2.addColorStop(0, "#ffffff"); bg2.addColorStop(.3, colors[(i + 2) % 5]); bg2.addColorStop(1, "rgba(0,0,0,.6)");
      g.fillStyle = bg2; g.beginPath(); g.arc(x, y + Math.sin(t * 1.5 + i) * r * .15, r, 0, Math.PI * 2); g.fill();
    }
    // the star on top, slowly turning, with rays
    const sy = tb - th * .08 - th * .93, sr = th * .045;
    g.save(); g.translate(tx, sy); g.globalCompositeOperation = "lighter";
    for (let i = 0; i < 8; i++) { g.rotate(Math.PI / 4); g.fillStyle = "rgba(255,220,120,.12)"; g.fillRect(-1, 0, 2, sr * (3 + Math.sin(t * 2 + i))); }
    const sglow = g.createRadialGradient(0, 0, 0, 0, 0, sr * 3);
    sglow.addColorStop(0, "rgba(255,230,140,.8)"); sglow.addColorStop(1, "rgba(255,230,140,0)");
    g.fillStyle = sglow; g.fillRect(-sr * 3, -sr * 3, sr * 6, sr * 6);
    g.globalCompositeOperation = "source-over"; g.rotate(Math.sin(t * .6) * .2);
    g.fillStyle = "#ffe07a"; g.beginPath();
    for (let k = 0; k < 10; k++) { const r = k % 2 ? sr * .45 : sr, a = -Math.PI / 2 + k * Math.PI / 5; g.lineTo(Math.cos(a) * r, Math.sin(a) * r); }
    g.closePath(); g.fill(); g.restore();
    // presents under the tree
    [[-.16, .07, "#d62d3a", "#ffd77a"], [.1, .06, "#2f6fdb", "#ffffff"], [-.03, .05, "#2a9d5c", "#ff3b3b"], [.2, .045, "#a24bd6", "#ffd77a"]].forEach(([dx, s2, c, rib]) => {
      const bw = th * s2, bx = tx + dx * th - bw / 2, by = tb - bw * .9;
      g.fillStyle = c; g.fillRect(bx, by, bw, bw * .9);
      g.fillStyle = rib; g.fillRect(bx + bw * .42, by, bw * .16, bw * .9); g.fillRect(bx, by + bw * .35, bw, bw * .14);
      g.beginPath(); g.ellipse(bx + bw * .38, by - bw * .08, bw * .14, bw * .08, -.5, 0, Math.PI * 2); g.ellipse(bx + bw * .62, by - bw * .08, bw * .14, bw * .08, .5, 0, Math.PI * 2); g.fill();
    });
    // glitter on the snow and falling snow in three depths
    for (let i = 0; i < 40; i++) {
      const tw = Math.max(0, Math.sin(t * 3 + i * 2.3));
      g.fillStyle = `rgba(255,255,255,${tw})`;
      g.fillRect(H(i + 950) * w, h * (.88 + H(i + 960) * .11), 1.5, 1.5);
    }
    g.fillStyle = "#fff";
    for (let layer = 0; layer < 3; layer++) {
      const n = (40 + o.level * 30) * (layer === 2 ? .3 : 1), sp = 12 + layer * 14, sz = (.8 + layer * 1.1) * o.scale;
      for (let i = 0; i < n; i++) {
        const y = ((H(i + layer * 100) * h + t * sp * (.7 + H(i + 5) * .6) * o.scale) % (h + 20)) - 10;
        const x = (H(i + layer * 100 + 3) * w + Math.sin(t * .7 + i) * 10 * o.scale * (layer + 1)) % w;
        g.globalAlpha = .45 + layer * .2;
        g.beginPath(); g.arc(x, y, Math.max(.8, sz), 0, Math.PI * 2); g.fill();
      }
    }
    g.globalAlpha = 1;
  }
  const SCENES = { space, sunset, aurora, stars: starfall, nebula, aero, dreamcore, weirdcore, mcweird, newyear };

  function opts(w, accent, level, motion) {

    return {
      accent: rgb(accent),
      level, stars: Math.round([50, 110, 180, 280][level] * Math.max(.4, w / 600)),
      motion, speedMul: 1, scale: w / 600,
    };
  }
  function draw(g, w, h, t, mode, level, accent, motion) {
    const o = opts(w, accent, level, motion);
    (SCENES[mode] || space)(g, w, h, t, o);
    const glow = g.createRadialGradient(w / 2, h * 1.15, 0, w / 2, h * 1.15, h * .9);
    glow.addColorStop(0, rgba(o.accent, mode === "sunset" ? .12 : ["aero", "dreamcore", "weirdcore", "mcweird", "newyear"].includes(mode) ? 0 : .3)); glow.addColorStop(1, rgba(o.accent, 0));
    g.fillStyle = glow; g.fillRect(0, 0, w, h);
  }

  return {paint: draw};
})();
