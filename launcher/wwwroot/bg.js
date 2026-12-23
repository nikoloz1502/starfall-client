"use strict";

// Keep wallpaper identifiers stable so existing selections open the new artwork.
const WALLS = [
  ["space", "Планета с кольцами"], ["sunset", "Закат"], ["oled", "Горизонт событий"],
  ["nebula", "Туманность"], ["glass", "Стеклянные волны"],
  ["aero", "Холмы и пузыри"], ["dreamcore", "Лестница в облака"], ["weirdcore", "Пустое поле"],
  ["mcweird", "Пиксельная равнина"], ["newyear", "Зимняя деревня"], ["aurora", "Северное сияние"],
  ["sakura", "Цветение сакуры"], ["dune", "Песчаные дюны"], ["glacier", "Ледяная пещера"],
];

const BG = (() => {
  const canvas = $("#bg"), context = canvas.getContext("2d", {alpha:false});
  const reduced = matchMedia("(prefers-reduced-motion: reduce)");
  const previewCache = new Map();
  let elapsed = 2, previousTime = 0, lastPaint = -Infinity, previousKey = "", pending = 0;

  function level() { return Math.max(0, Math.min(3, +(S.Particles ?? 2))); }
  function wake() {
    if (!pending && !document.hidden) pending = requestAnimationFrame(frame);
  }
  function frame(now) {
    pending = 0;
    if (document.hidden) return;
    if (VideoWallpaper.covered()) {
      previousTime = 0;
      previousKey = "";
      return;
    }
    const still = !!S.ReduceMotion || reduced.matches
      || !$("#tab-play").classList.contains("active") || !document.hasFocus();
    const pixel = document.documentElement.dataset.style === "pixel";
    const lightweight = !!S.Lightweight;
    const scale = Math.min(pixel ? (lightweight ? .22 : .28) : (lightweight ? .55 : .75),
      1440/Math.max(1,canvas.clientWidth),900/Math.max(1,canvas.clientHeight));
    const width = Math.max(1, Math.floor(canvas.clientWidth * scale));
    const height = Math.max(1, Math.floor(canvas.clientHeight * scale));
    const mode = activeWallpaper();
    const legacy = usesLegacyArtwork(mode, legacyCollection());
    const accent = document.documentElement.style.getPropertyValue("--accent");
    const tintOn = !!S.CustomBgTint && !israelLook();
    const tintStr = Math.max(0, Math.min(100, +(S.BgTintStrength ?? 35))) / 100;
    const tintKey = tintOn ? `${S.AccentMode}:${S.ThemeTintColor}:${S.Gamma1}:${S.Gamma2}:${S.Gamma3}:${S.Gamma4}:${tintStr}` : "";
    const key = `${legacy}:${mode}:${width}:${height}:${level()}:${still}:${accent}:${Panoramas.revision()}:${tintKey}`;
    if (!still) {
      wake();
      if (previousTime) elapsed += Math.min(.10,(now-previousTime)/1000)*(+S.AnimSpeed || 1);
      previousTime = now;
    } else previousTime = 0;
    const interval = 1000/(lightweight ? 24 : 30);
    if (key === previousKey && (still || now-lastPaint<interval-1)) return;
    if (canvas.width !== width || canvas.height !== height) { canvas.width = width; canvas.height = height; }
    canvas.dataset.wallpaper = mode;
    canvas.dataset.collection = legacyCollection() ? "legacy" : "modern";
    canvas.dataset.artwork = legacy ? "legacy" : "modern";
    if (legacy) {
      context.save();
      LegacyPanoramas.paint(context,width,height,elapsed+18,mode,level(),accent,!still);
      context.restore();
    } else Panoramas.paint(context,width,height,elapsed,mode,level());
    if (tintOn && tintStr > 0.01) {
      context.save();
      context.globalCompositeOperation = "color";
      context.globalAlpha = Math.min(0.88, tintStr);
      const gm = S.AccentMode || "single";
      if (gm === "gamma2" || gm === "gamma3" || gm === "gamma4") {
        const grad = context.createLinearGradient(0, 0, width, height);
        const cols = gm === "gamma2" ? [S.Gamma1 || "#5B8CFF", S.Gamma2 || "#B57BFF"]
          : gm === "gamma3" ? [S.Gamma1 || "#5B8CFF", S.Gamma2 || "#B57BFF", S.Gamma3 || "#FF6BD6"]
          : [S.Gamma1 || "#5B8CFF", S.Gamma2 || "#B57BFF", S.Gamma3 || "#FF6BD6", S.Gamma4 || "#4CF2BE"];
        cols.forEach((c, i) => grad.addColorStop(i / Math.max(1, cols.length - 1), c));
        context.fillStyle = grad;
      } else {
        context.fillStyle = S.ThemeTintColor || accent || "#5B8CFF";
      }
      context.fillRect(0, 0, width, height);
      context.restore();
    }
    previousKey = key;
    lastPaint = now - Math.max(0,Math.min(interval,now-lastPaint-interval));
  }
  addEventListener("resize",wake);
  addEventListener("focus",wake);
  addEventListener("blur",wake);
  document.addEventListener("visibilitychange",wake);
  document.addEventListener("starfall:appearance",wake);
  document.addEventListener("starfall:video",wake);
  reduced.addEventListener("change",wake);
  Panoramas.ready().then(wake);
  wake();
  return {
    previews(root) {
      for(const preview of root.querySelectorAll("canvas[data-prev]")) {
        const mode = preview.dataset.prev;
        const legacy = usesLegacyArtwork(mode, legacyCollection());
        const accent = legacy ? document.documentElement.style.getPropertyValue("--accent") : "";
        const draw = () => {
          if (!preview.isConnected) return;
          const key = `${mode}:${legacy}:${accent}:${legacy ? 0 : Panoramas.revision()}`;
          let thumbnail = previewCache.get(key);
          if (!thumbnail) {
            thumbnail = document.createElement("canvas");
            thumbnail.width = preview.width;
            thumbnail.height = preview.height;
            const g = thumbnail.getContext("2d", {alpha:false});
            if (legacy) LegacyPanoramas.paint(g,thumbnail.width,thumbnail.height,24,mode,0,accent,true);
            else Panoramas.paint(g,thumbnail.width,thumbnail.height,4,mode,0);
            if (previewCache.size >= 48) previewCache.delete(previewCache.keys().next().value);
            previewCache.set(key,thumbnail);
          }
          preview.getContext("2d").drawImage(thumbnail,0,0);
        };
        draw();
        if (!legacy && !Panoramas.revision()) Panoramas.ready().then(draw);
      }
    },
  };
})();
