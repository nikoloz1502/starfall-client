"use strict";
// UI-only preferences live in WebView storage: the 1.3.8 native host does not know these fields.
const UI_DEFAULTS = Object.freeze({UiSounds: true, UiVolume: 30, UiSoundPack: "soft", UiNavigation: true, UiNotifications: true, ThemeAccent: true, ThemeWallpaperV2: false, ThemePack: "modern", LegacyTheme: "dark", LegacyWallpaper: "space", IsraelMode: false, Lightweight: false, VideoWallpaper: false, NavLayout: "side", LiquidGlass: true});
function readUiPreferences() {
  try {
    const raw = JSON.parse(localStorage.getItem("starfall.studio.audio.v1") || "{}");
    const p = {...UI_DEFAULTS};
    for (const k of ["UiSounds", "UiNavigation", "UiNotifications", "ThemeAccent", "ThemeWallpaperV2", "IsraelMode", "Lightweight", "VideoWallpaper", "LiquidGlass"]) if (typeof raw[k] === "boolean") p[k] = raw[k];
    if (Number.isFinite(raw.UiVolume)) p.UiVolume = Math.max(0, Math.min(100, raw.UiVolume));
    if (["soft", "crystal", "retro", "custom"].includes(raw.UiSoundPack)) p.UiSoundPack = raw.UiSoundPack;
    if (raw.ThemePack === "legacy") p.ThemePack = "legacy";
    if (raw.NavLayout === "top" || raw.NavLayout === "side") p.NavLayout = raw.NavLayout;
    if (LEGACY_THEME_IDS.includes(raw.LegacyTheme)) p.LegacyTheme = raw.LegacyTheme;
    if (LEGACY_WALLS.some(([id]) => id === raw.LegacyWallpaper)) p.LegacyWallpaper = raw.LegacyWallpaper;
    return p;
  } catch { return {...UI_DEFAULTS}; }
}
function storeUiPreferences(settings) {
  const p = Object.fromEntries(Object.keys(UI_DEFAULTS).map(k => [k, settings[k] ?? UI_DEFAULTS[k]]));
  try { localStorage.setItem("starfall.studio.audio.v1", JSON.stringify(p)); } catch { /* Storage may be disabled by the host. */ }
}
const UiAudio = (() => {
  const clips = new Map();
  const lastPlay = new Map();
  const cues = ["click", "open", "close", "notice", "error", "preview"];
  const database = new Promise((resolve,reject) => {
    const open = indexedDB.open("starfall-interface-sound",1);
    open.onupgradeneeded = () => open.result.createObjectStore("sounds");
    open.onsuccess = () => resolve(open.result);
    open.onerror = open.onblocked = reject;
  });
  let custom = null, customUrl = "", customName = "";
  let selecting = false;
  async function access(mode, operation) {
    const db = await database;
    return new Promise((resolve,reject) => {
      const tx = db.transaction("sounds",mode), request = operation(tx.objectStore("sounds"));
      tx.oncomplete = () => resolve(request.result);
      tx.onerror = tx.onabort = reject;
    });
  }
  function install(sound) {
    if (custom) custom.pause();
    if (customUrl) URL.revokeObjectURL(customUrl);
    customName = sound?.name || "";
    customUrl = sound ? URL.createObjectURL(sound.blob) : "";
    custom = customUrl ? new Audio(customUrl) : null;
    const label = document.querySelector("#custom-sound-name");
    if (label) label.textContent = customName;
  }
  access("readonly",store => store.get("custom")).then(sound => { if (sound?.blob) install(sound); }).catch(() => {});
  function clipFor(pack, cue) {
    if (pack === "custom") {
      if (custom) return custom;
      pack = "soft";
    }
    const key = `${pack}/${cue}`;
    if (!clips.has(key)) {
      const clip = new Audio(`sounds/${key}.wav`);
      clip.preload = "auto";
      clips.set(key, clip);
    }
    return clips.get(key);
  }
  function preload() {
    const pack = S.UiSoundPack || "soft";
    for (const cue of cues) clipFor(pack, cue);
  }
  function bind(root) {
    const input = root.querySelector("#custom-sound-file");
    if (!input) return;
    const button = root.querySelector("#custom-sound-pick");
    root.querySelector("#custom-sound-name").textContent = customName;
    button.onclick = () => { if (!selecting) input.click(); };
    input.onchange = async () => {
      const blob = input.files[0];
      input.value = "";
      if (!blob || selecting) return;
      selecting = true;
      button.disabled = true;
      let url = "";
      try {
        url = URL.createObjectURL(blob);
        const sample = new Audio();
        await new Promise((resolve,reject) => {
          const timeout = setTimeout(reject,10000);
          sample.onloadeddata = () => { clearTimeout(timeout); resolve(); };
          sample.onerror = () => { clearTimeout(timeout); reject(); };
          sample.src = url;
        });
        const sound = {name:blob.name,blob};
        await access("readwrite",store => store.put(sound,"custom"));
        install(sound);
        await saveSettings({UiSoundPack:"custom"});
        renderSettings();
        play("preview");
      } catch { toast(T("Не удалось открыть аудиофайл."),true); }
      finally {
        if (url) URL.revokeObjectURL(url);
        selecting = false;
        button.disabled = false;
      }
    };
  }
  function play(kind = "click") {
    if (!S.UiSounds || !(S.UiVolume > 0)) return;
    if ((kind === "navigate" || kind === "close") && !S.UiNavigation) return;
    if (["notice", "error"].includes(kind) && !S.UiNotifications) return;
    const now = performance.now();
    if (now - (lastPlay.get(kind) ?? -Infinity) < 75) return;
    lastPlay.set(kind, now);
    try {
      const cue = kind === "navigate" ? "open" : cues.includes(kind) ? kind : "click";
      const clip = clipFor(S.UiSoundPack || "soft", cue);
      clip.volume = Math.min(1, Math.max(0, S.UiVolume / 100)) * .76;
      clip.currentTime = 0;
      clip.play().catch(() => {});
    } catch { /* Audio must never prevent a click or launch. */ }
  }
  document.addEventListener("click", e => {
    const b = e.target.closest("button");
    if (!b || b.disabled || b.id === "sound-preview" || b.dataset.sw === "UiSounds") return;
    play(b.matches(".tab, .theme-card") ? "navigate" : "click");
  });
  return {play, preload, bind};
})();
