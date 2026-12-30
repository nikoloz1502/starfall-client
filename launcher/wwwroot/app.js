"use strict";
/* ================================================================ bridge */
const $ = (s, r = document) => r.querySelector(s);
const $$ = (s, r = document) => [...r.querySelectorAll(s)];
const esc = s => String(s ?? "").replace(/[&<>"']/g, c => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
const HOST = window.chrome && window.chrome.webview;
const pending = new Map();
let seq = 0;

function api(method, args = {}) {
  if (!HOST) return MOCK(method, args);
  return new Promise((resolve, reject) => {
    const id = String(++seq);
    pending.set(id, { resolve, reject });
    HOST.postMessage({ id, method, args });
  });
}
function apiWithFiles(method, args, files) {
  if (!HOST) return Promise.resolve({ added: [], skipped: [] });
  return new Promise((resolve, reject) => {
    const id = String(++seq);
    pending.set(id, { resolve, reject });
    if (typeof HOST.postMessageWithAdditionalObjects === "function") {
      HOST.postMessageWithAdditionalObjects({ id, method, args }, files);
    } else {
      HOST.postMessage({ id, method, args });
    }
  });
}
window.addEventListener("dragover", e => e.preventDefault());
window.addEventListener("drop", e => e.preventDefault());
if (HOST) HOST.addEventListener("message", e => {
  const m = e.data;
  if (m.event === "progress") return onProgress(m.text, m.value);
  if (m.event === "game") return onGame(m);
  if (m.event === "admin") return onAdmin(m);
  if (m.event === "chat") { if (currentTab === "friends") loadFriends(); return; }
  const p = pending.get(m.id);
  if (!p) return;
  pending.delete(m.id);
  m.error ? p.reject(new Error(m.error)) : p.resolve(m.result);
});

function toast(text, err = false) {
  UiAudio.play(err ? "error" : "notice");
  const t = document.createElement("div");
  t.className = "toast" + (err ? " err" : "");
  t.textContent = text;
  $("#toasts").appendChild(t);
  setTimeout(() => { t.style.transition = "opacity .3s"; t.style.opacity = 0; setTimeout(() => t.remove(), 300); }, err ? 6000 : 3200);
}
function fail(e) {
  let msg = e && e.message || String(e);
  if (msg.startsWith("CF_BLOCKED|")) {
    // the author allows downloads only on curseforge.com: open the file page, the user downloads it there
    const [, url, folder, name] = msg.split("|");
    showBlocked(null, [{ url, folder, name, title: name }]);
    return;
  }
  if (msg === "NO_CF_KEY") msg = T("Введите ключ CurseForge в настройках");
  if (msg.startsWith("BANNED|")) {
    const [, until, ...reason] = msg.split("|");
    showBan({ until: +until, reason: reason.join("|") });
    return;
  }
  if (msg === "NO_ACCOUNT") { openAccounts(); msg = T("Сначала войдите в аккаунт"); }
  toast(T("Ошибка") + ": " + msg, true);
}

let progressTimer;
function onProgress(text, value) {
  $("#progress").classList.remove("hidden");
  $("#ptext").textContent = text;
  $("#pbar").style.width = Math.round(Math.max(0, Math.min(1, value)) * 100) + "%";
  clearTimeout(progressTimer);
  if (value >= 1) progressTimer = setTimeout(() => $("#progress").classList.add("hidden"), 1500);
}

/* ================================================================ state */
$("#sidebar").inert = true;
$("#content").inert = true;
let S = {};          // settings
let BUILDS = [];
let INFO = { releases: [], main: "", running: false };
const starredBuilds = (() => {
  try {
    const stored = JSON.parse(localStorage.getItem("starfall.favoriteBuilds") || "[]");
    return new Set(Array.isArray(stored) ? stored.filter(id => typeof id === "string") : []);
  } catch { return new Set(); }
})();
let favoritesOnly = false;

function sortedBuilds() {
  return [...BUILDS].sort((a, b) => Number(starredBuilds.has(b.id)) - Number(starredBuilds.has(a.id)));
}

function setBuildFavorite(id) {
  if (!BUILDS.some(build => build.id === id)) return;
  if (starredBuilds.has(id)) starredBuilds.delete(id); else starredBuilds.add(id);
  try { localStorage.setItem("starfall.favoriteBuilds", JSON.stringify([...starredBuilds])); } catch {}
  syncBuildPicker();
  updateBuildActions();
  if (currentTab === "builds") renderBuildList();
}

async function saveSettings(patch, quiet = true) {
  Object.assign(S, patch);
  storeUiPreferences(S);
  const clean = { ...S };
  for (const key of Object.keys(UI_DEFAULTS)) delete clean[key];
  delete clean.instancesResolved; delete clean.gameDir; delete clean.launcherVersion; delete clean.defaultRepo;
  try {
    await api("settings.set", clean);
    if (!quiet) toast(T("Сохранено"));
  } catch (e) { fail(e); }
}

/* ================================================================ styled themes: accent + live effects */
const THEME_ACCENT = Object.fromEntries(STUDIO_THEMES.map(t => [t.id, t.accent]));
const THEME_WALLPAPER = {dark:"space", midnight:"sunset", oled:"oled", graphite:"space", amethyst:"nebula", glass:"glass", aero:"aero", dreamcore:"dreamcore", weirdcore:"weirdcore", mcweird:"mcweird", newyear:"newyear", aurora:"aurora", sakura:"sakura", dune:"dune", glacier:"glacier"};
const PREVIOUS_WALLPAPER = {...THEME_WALLPAPER, midnight:"space", oled:"space", graphite:"space", amethyst:"space", glass:"space", sakura:"nebula", dune:"sunset", glacier:"space"};
const THEME_EMBLEMS = {dark:"✦", midnight:"☾", oled:"▪", graphite:"▤", amethyst:"◆", glass:"◇", aero:"◉", dreamcore:"✧", weirdcore:"⊙", mcweird:"▣", newyear:"❄", aurora:"≈", sakura:"✿", dune:"≋", glacier:"◈"};
const israelLook = () => S.IsraelMode === true;
const legacyCollection = () => !israelLook() && S.ThemePack === "legacy";
const activeTheme = () => israelLook() ? "israel" : legacyCollection() ? S.LegacyTheme : S.Theme;
const activeWallpaper = () => israelLook() ? "israel" : (legacyCollection() ? S.LegacyWallpaper : S.Wallpaper) || "space";
function themePatch(theme) {
  return legacyCollection()
    ? {LegacyTheme:theme, LegacyWallpaper:LEGACY_ACCENTS[theme] ? theme : "space"}
    : {Theme:theme, Wallpaper:THEME_WALLPAPER[theme] || "space"};
}
const SMOOTH_FONTS = {
  inter: 'Inter, "Segoe UI", system-ui, -apple-system, sans-serif',
  segoe: '"Segoe UI", system-ui, -apple-system, sans-serif',
  calibri: '"Calibri", "Segoe UI", system-ui, sans-serif',
  trebuchet: '"Trebuchet MS", "Segoe UI", system-ui, sans-serif',
  verdana: '"Verdana", "Segoe UI", system-ui, sans-serif',
  georgia: '"Georgia", Cambria, serif',
  consolas: '"Consolas", "Cascadia Mono", monospace',
  custom: '"StarfallCustomFont", Inter, "Segoe UI", system-ui, sans-serif'
};
let customFontLoaded = false;
function applyCustomFontFace(dataUrl) {
  let st = $("#sf-custom-font-style");
  if (!st) {
    st = document.createElement("style");
    st.id = "sf-custom-font-style";
    document.head.appendChild(st);
  }
  st.textContent = dataUrl ? `@font-face { font-family: "StarfallCustomFont"; src: url("${dataUrl}"); font-display: swap; }` : "";
  customFontLoaded = !!dataUrl;
}
async function ensureCustomFontLoaded() {
  if (customFontLoaded) return;
  try {
    const info = await api("settings.customFontData");
    if (info && info.dataUrl) {
      applyCustomFontFace(info.dataUrl);
      if (info.name && !S.CustomFontName) S.CustomFontName = info.name;
    }
  } catch {}
}

function applyLook() {
  const lang = S.Language === "auto" ? browserLanguage(navigator.language) : S.Language;
  LANG = lang;
  const root = document.documentElement;
  root.lang = lang;
  const theme = activeTheme() || "dark";
  const legacyArtwork = usesLegacyArtwork(theme, legacyCollection());
  root.dataset.theme = theme;
  root.dataset.themePack = legacyCollection() ? "legacy" : "modern";
  root.dataset.themeArtwork = legacyArtwork ? "legacy" : "modern";
  root.dataset.style = S.Style === "pixel" ? "pixel" : "smooth";
  if (S.Style !== "pixel") {
    const sfKey = S.SmoothFont || "inter";
    root.style.setProperty("--font-smooth", SMOOTH_FONTS[sfKey] || SMOOTH_FONTS.inter);
    if (sfKey === "custom") ensureCustomFontLoaded();
  }
  root.dataset.liquidGlass = (S.Style !== "pixel" && !legacyCollection() && (theme === "glass" || S.LiquidGlass !== false)) ? "on" : "off";
  root.dataset.nav = ["side", "icons", "icons-hover", "top"].includes(S.NavLayout) ? S.NavLayout : "side";
  root.dataset.minimal = String(!!S.MinimalMode);
  root.dataset.pixelShape = S.PixelButtonShape || "square";
  root.dataset.motion = S.ReduceMotion ? "reduce" : "full";
  root.dataset.lightweight = String(!!S.Lightweight);
  const themeAccent = legacyArtwork ? LEGACY_ACCENTS[theme] || S.Accent : THEME_ACCENT[theme];
  const gm = S.AccentMode || "single";
  const isGamma = !israelLook() && (gm === "gamma2" || gm === "gamma3" || gm === "gamma4");
  root.dataset.gamma = isGamma ? "on" : "off";
  if (isGamma) {
    const gCols = gm === "gamma2" ? [S.Gamma1 || "#5B8CFF", S.Gamma2 || "#B57BFF"]
      : gm === "gamma3" ? [S.Gamma1 || "#5B8CFF", S.Gamma2 || "#B57BFF", S.Gamma3 || "#FF6BD6"]
      : [S.Gamma1 || "#5B8CFF", S.Gamma2 || "#B57BFF", S.Gamma3 || "#FF6BD6", S.Gamma4 || "#4CF2BE"];
    root.style.setProperty("--accent", gCols[0]);
    root.style.setProperty("--accent-2", gCols[1]);
    root.style.setProperty("--accent-grad", `linear-gradient(135deg, ${gCols.join(", ")})`);
  } else {
    const singleAcc = israelLook() ? "#245dac" : (S.ThemeAccent !== false ? themeAccent : S.Accent) || "#86A9FF";
    root.style.setProperty("--accent", singleAcc);
    root.style.removeProperty("--accent-2");
    root.style.removeProperty("--accent-grad");
  }
  if (!israelLook() && S.CustomBgTint && S.ThemeTintColor) {
    const k = Math.max(10, Math.min(85, +(S.BgTintStrength ?? 35)));
    root.style.setProperty("--glass", `color-mix(in srgb, ${S.ThemeTintColor} ${k}%, rgba(13, 17, 28, 0.86))`);
    root.style.setProperty("--card", `color-mix(in srgb, ${S.ThemeTintColor} ${Math.round(k * 0.85)}%, rgba(24, 31, 48, 0.72))`);
  } else {
    root.style.removeProperty("--glass");
    root.style.removeProperty("--card");
  }
  root.style.setProperty("--radius", (S.Style === "pixel" ? 0 : (S.Radius ?? 12)) + "px");
  root.style.setProperty("--panel-alpha", ((S.PanelOpacity ?? 85) / 100).toFixed(2));
  const news = document.querySelector(".play-news");
  if (news) news.classList.toggle("hidden", S.ShowNews === false);
  $(".israel-chip").classList.toggle("hidden", !israelLook());
  const friendsIco = $(".tab[data-tab='friends'] .ico");
  if (friendsIco) {
    if (!friendsIco.dataset.defaultSvg) friendsIco.dataset.defaultSvg = friendsIco.innerHTML;
    if (israelLook()) friendsIco.textContent = "✡";
    else friendsIco.innerHTML = friendsIco.dataset.defaultSvg;
  }
  const accent = root.style.getPropertyValue("--accent");
  const rgb = accent.replace("#", "");
  const luminance = [0,2,4].map(i => parseInt(rgb.slice(i,i+2),16)/255).map(v => v <= .04045 ? v/12.92 : Math.pow((v+.055)/1.055,2.4));
  root.style.setProperty("--on-accent", luminance[0]*.2126+luminance[1]*.7152+luminance[2]*.0722 > .179 ? "#000000" : "#ffffff");
  applyI18n();
  $("#find-build").setAttribute("aria-label", T("Поиск сборок"));
  updateBuildActions();
  for (const tab of $$(".tab")) tab.setAttribute("aria-label", tab.querySelector("[data-t]").textContent);
  document.dispatchEvent(new Event("starfall:appearance"));
}

/* ================================================================ window */
$$("[data-win]").forEach(b => b.onclick = () => api("window." + b.dataset.win));
$("#drag").addEventListener("mousedown", e => { if (e.button === 0) api("window.drag"); });
$("#drag").addEventListener("dblclick", () => api("window.maximize"));
$(".brand").addEventListener("mousedown", e => { if (e.button === 0) api("window.drag"); });

/* ================================================================ tabs */
let currentTab = "play";
let navPillEl = null, navPillTimer = 0;
function ensureNavPill() {
  if (navPillEl) return navPillEl;
  const nav = $("#sidebar nav");
  if (!nav) return null;
  navPillEl = document.createElement("span");
  navPillEl.className = "nav-liquid-pill";
  navPillEl.setAttribute("aria-hidden", "true");
  nav.prepend(navPillEl);
  return navPillEl;
}
function updateNavPill(instant = false) {
  const pill = ensureNavPill();
  const active = $("#sidebar nav .tab.active");
  if (!pill || !active) return;
  if (instant) pill.style.transition = "none";
  const x = active.offsetLeft;
  const y = active.offsetTop;
  const w = active.offsetWidth;
  const h = active.offsetHeight;
  if (!instant && pill.classList.contains("ready")) {
    pill.classList.add("morphing");
    clearTimeout(navPillTimer);
    navPillTimer = setTimeout(() => pill.classList.remove("morphing"), 310);
  }
  pill.style.width = w + "px";
  pill.style.height = h + "px";
  pill.style.transform = `translate3d(${x}px, ${y}px, 0)`;
  pill.classList.add("ready");
  if (instant) {
    pill.getBoundingClientRect();
    pill.style.transition = "";
  }
}
window.addEventListener("resize", () => updateNavPill(true));
document.addEventListener("starfall:appearance", () => requestAnimationFrame(() => updateNavPill(true)));
(() => {
  const sb = $("#sidebar"), nav = $("#sidebar nav");
  if (sb && nav && typeof ResizeObserver !== "undefined") {
    new ResizeObserver(() => updateNavPill(true)).observe(nav);
  }
  if (sb) {
    sb.addEventListener("mouseenter", () => { updateNavPill(true); setTimeout(() => updateNavPill(true), 270); });
    sb.addEventListener("mouseleave", () => { updateNavPill(true); setTimeout(() => updateNavPill(true), 270); });
    sb.addEventListener("transitionend", () => updateNavPill(true));
  }
})();
requestAnimationFrame(() => updateNavPill(true));

$$(".tab").forEach(b => b.onclick = () => showTab(b.dataset.tab));
function showTab(name) {
  currentTab = name;
  $$(".tab").forEach(b => b.classList.toggle("active", b.dataset.tab === name));
  $$(".page").forEach(p => p.classList.toggle("active", p.id === "tab-" + name));
  updateNavPill(false);
  document.dispatchEvent(new Event("starfall:appearance"));
  if (name === "builds") renderBuilds();
  if (name === "friends") loadFriends();
  if (name === "settings") renderSettings();
  if (name === "skin") renderSkinPage();
  if (name === "play") refreshPlay();
}

/* ================================================================ play */
const NEWS = [
  ["Starfall 1.7.1.1 · лаунчер 1.9.3.1: день и ночь в счётчике, фикс Voxy", [
    ["Счётчик «День мира» теперь пишет «День 51» или «Ночь 51», как в обычном Minecraft. Рядом видно, сколько осталось до ночи или до рассвета", "The world day counter now says Day 51 or Night 51, like in vanilla. Next to it you see how long until night or dawn"],
    ["Старые часы в мире никуда не делись, их можно вернуть в настройках счётчика", "The old in-world clock is still there, switch it back in the counter settings"],
    ["Voxy и Sodium больше не ссорятся. Voxy работает только с Sodium до 0.8.12, а ставился самый новый. Теперь лаунчер сам ставит подходящий Sodium и, если надо, Iris. Старые файлы остаются выключенными в папке mods", "Voxy and Sodium no longer clash. Voxy only works with Sodium up to 0.8.12, but the newest one was installed. The launcher now puts the right Sodium, and Iris if needed, in place. The old files stay disabled in the mods folder"],
  ]],
  ["Starfall 1.7.1.0 · лаунчер 1.9.3.0: сервер друга, совладельцы и счётчик всех игроков", [
    ["В «Друзьях» видно, где играет друг: на каком сервере, в одиночке или в меню. Кнопка «Зайти к нему» сразу запускает игру на его сервер", "Friends now show where a friend plays: which server, singleplayer or the menu. The Join button starts the game straight on their server"],
    ["Если не хочешь, чтобы друзья видели сервер, выключи «Друзья видят, на каком сервере я играю» в настройках интерфейса клиента", "To hide your server from friends, turn off \"Friends see which server I play on\" in the client's interface settings"],
    ["Владелец может назначить ещё владельцев. Снять владельца нельзя никому, уйти с поста он может только сам", "The owner can name more owners. Nobody can remove an owner, only they can step down"],
    ["Счётчик в админке видит игроков всех версий, у которых включён чат, и показывает, кто сейчас в сети", "The admin counter now sees players of every version with the chat on and shows who is online"],
  ]],
  ["Лаунчер 1.9.2.0 — Видеофон на всех вкладках", [
    ["Видео как фон теперь работает ВЕЗДЕ в лаунчере (Играть, Сборки, Скин, Друзья, Музыка, Настройки и Админ-панель), а не только на главном экране — с лёгким прозрачным стеклом на всех вкладках", "Video wallpaper now plays across EVERY launcher tab (Play, Builds, Skin, Friends, Music, Settings & Admin) instead of only the home screen, with a clean translucent backdrop"],
  ]],
  ["Лаунчер 1.9.1.0: админка, баны и счётчик игроков", [
    ["Рядом с ником появилась кнопка со щитом. Её видит только владелец Starfall и те, кому он выдал админку", "A shield button next to your nickname. Only the Starfall owner and the admins they appoint can see it"],
    ["Админы могут банить игроков на час, день, неделю, месяц или навсегда. У забаненного не запускается игра и не работает чат в лаунчере", "Admins can ban players for an hour, a day, a week, a month or forever. A banned account cannot start the game or use the launcher chat"],
    ["В админке видно, сколько всего установок и сколько лаунчеров открыто прямо сейчас. Лаунчер отправляет только случайный номер, без ника. В настройках это можно выключить", "The admin panel shows how many installs there are and how many launchers are open now. Only a random number is sent, never your nickname, and you can turn it off in settings"],
    ["Каждая команда админа подписана его аккаунтом Minecraft, поэтому выдать себе админку или забанить кого-то от чужого имени не получится", "Every admin command is signed with the admin's Minecraft account, so nobody can make themselves admin or ban someone in another person's name"],
    ["В установщик вернулись версии для 1.16.5 и 1.8.9", "The 1.16.5 and 1.8.9 versions are back in the installer"],
  ]],
  ["Starfall 1.7.0.0 · лаунчер 1.9.0.0 — Глобальные фиксы багов, AppleSkin, Шахматы, Небо из фото/видео, Кастомные настройки и Discord RPC", [
    ["Исправлены все ключевые баги: выровнено Жидкое стекло на иконках сайдбара в лаунчере, убраны прямоугольники вместо ✦ и иконок в клиенте (добавлен fallback на minecraft:default), поправлен хват за рукоятку у всех 6 мечей Террарии и Колосса, подняты крылья элитр, развёрнут назад хвост волка, исправлено просвечивание неба с Photon-шейдером через синхронизацию Iris depth-буфера, и убраны ванильные звуки кликов Minecraft", "Fixed all key bugs: centered Liquid Glass pill on icon sidebar, eliminated □ tofu rectangles on icons with minecraft:default fallback, aligned hilt grip for all 6 Terraria swords & Colossus, raised elytra wing skins, flipped wolf tail backwards, fixed Photon sky bleed-through via Iris depth-buffer blit, and muted vanilla MC button clicks"],
    ["2D экранные питомцы получили квадратные тела в стиле Minecraft и интерактивное перетаскивание курсором с анимацией болтающихся лапок и гравитацией; 3D компаньоны получили режим «Всегда летать»", "2D Screen Mini-Pets now have Minecraft-style square bodies and can be grabbed & dragged by the cursor with dangling-kick animation & gravity; 3D Companions gained an Always Fly mode"],
    ["Модуль «Насыщение» переделан в стиль AppleSkin: золотые контуры насыщения поверх иконок голода, мигающий предпросмотр еды в руке и подсказки +Голод/+Насыщение в инвентаре", "Reworked Saturation into full AppleSkin style: golden saturation frames over hunger icons, pulsing held-food restoration preview, and inventory food tooltips"],
    ["Шейдер неба получил выбор своего цвета, 2/3/4-цветные градиентные гаммы (как в лаунчере) и возможность поставить СВОЁ ФОТО или ВИДЕО (.png/.jpg/.gif/.mp4) как небо!", "Sky Shader now supports custom color tinting, 2/3/4-color gradient gammas (matching the launcher), and setting your own photo or video (.png/.jpg/.gif/.mp4) as the sky!"],
    ["Добавлен любой цветовой оттенок для скинов оружия/крыльев и косметики, сильно расширена кастомизация Target HUD (5 стилей, цвета/гамма полосы HP, броня, дистанция, вспышка), добавлены кастомные настройки игры со свободной расстановкой иконок Drag & Drop", "Added custom color tinting for weapon/wing skins and cosmetics, deeply customizable Target HUD (5 styles, HP bar color/gamma, armor, distance, hit flash), and Custom Game Settings with Drag & Drop icon layout"],
    ["Добавлены полноценные Шахматы (игра против бота 3 сложностей и онлайн с другом по MQTT!) и Discord Rich Presence (показывает в Discord, что ты играешь со Starfall Client)", "Added full Chess mini-game (vs 3-level AI Bot and online vs Friends over MQTT) plus native Discord Rich Presence showing your Starfall Client activity"]]],
  ["Starfall 1.6.0.0 · лаунчер 1.8.0.0 — Реалистичный Iris-шейдер, Свои гаммы (2–4 цвета), Хотбар, Экранный питомец HD и Глобальный чат в лаунчере", [
    ["Разнообразные значки хотбара (7 стилей сердечек, брони, еды и пузырьков воздуха: Полоски, Классика HD, Кристаллы, Неон Кибер, Золотой Роял, Зимние ❄, Стеклянные) + анимированный Rainbow XP Bar (и ещё 4 стиля полосы опыта)", "Diverse Hotbar Icons (7 styles for hearts, armor, food & air: Bars, Classic HD, Crystals, Cyber Neon, Royal Gold, Winter ❄, Glass) + animated Rainbow XP Bar & 4 more XP bar styles"],
    ["Полностью новый реалистичный Iris-шейдерпак «Starfall-Realistic.zip» с настоящими динамическими тенями 2048×2048 (PCF 9-tap), живой отражающей водой с Френелем, объёмными облаками, SSAO, лучами солнца (Godrays), мокрым дождём и колыханием листвы", "Brand-new realistic Iris shaderpack Starfall-Realistic.zip featuring real 2048x2048 PCF dynamic shadows, Fresnel reflective water, volumetric clouds, SSAO, Godrays, wet rain speculars & waving foliage"],
    ["Своя цветовая палитра и 2/3/4-цветные градиентные гаммы + окрашивание тем и анимированных фонов в свой цвет — и в клиенте, и в лаунчере!", "Custom client & launcher color theming with 2-, 3-, and 4-color animated gradient gammas plus custom tinting for themes & animated backgrounds"],
    ["Полностью перерисован 2D экранный мини-питомец в плавном HD chibi-стиле (гладкие контуры, мимика, ушки, хвостик, сон Zzz и попкорн) + исправлено прилипание обводки и тени у Dynamic Island", "Completely redesigned the 2D Screen Mini-Pet with 2x anti-aliased HD chibi graphics + fixed Dynamic Island edge-snapping outline and shadow alignment"],
    ["Переделаны формы всех 6 мечей в стиле Террарии (каждый со своим уникальным силуэтом), 3D-меню перенесено в раздел «Интерфейс», Эмоции помечены как [Alpha], а в модуле «Оптимизация» добавлено точечное отключение отдельных эффектов игры", "Reshaped all 6 Terraria-inspired swords into distinct silhouettes, moved 3D Menu to Interface, marked Emotes as [Alpha], and added per-effect toggles in Optimization"],
    ["Исправлены фоны и темы: «Маяк» заменён на тёплый «Закат», убран «Графитовый цех», убраны пузыри из «Стеклянных волн» и кристаллы из «Туманности», исправлена путаница Dreamcore / Legacy, а иконка Starfall скруглена везде", "Fixed wallpapers & themes: replaced Lighthouse with Sunset, removed Graphite Foundry, removed bubbles from Glass Waves & crystals from Nebula, fixed Dreamcore/Legacy swap, and rounded the Starfall icon everywhere"],
    ["Крупное обновление лаунчера: Минималистичный режим, вкладки иконками и выезжающая при наведении панель, 5 форм кнопок в пиксельном режиме, SoundCloud в плеере, Drag & Drop модпаков из папок/других лаунчеров, окно прогресса при автообновлении и живой глобальный чат с друзьями и группами прямо в лаунчере!", "Major Launcher update: Minimalist mode, Icon-only & Hover-expanding sidebar, 5 Pixel Mode button shapes, SoundCloud support in the music player, Drag & Drop modpacks from folders/other launchers, auto-update download progress window, and real-time global Friends & Group Chat inside the launcher!"]]],
  ["Starfall 1.5.0.0 · лаунчер 1.7.0.0 — 2D-вид 3D-меню, Редактор щита, Шрифты, Экранный питомец, Новогодние скины и Глобальный чат с группами", [
    ["Новый вид 3D-меню «Как 2D-меню (Гладкое)»: теперь 3D-меню в мире рендерится как настоящее гладкое 2D-меню Starfall (скруглённые карточки, Liquid Glass, антиалиасинг 2× — переключаемо с классическим 3D-видом)", "New 2D-look 3D World Menu style: renders the exact sleek rounded-card & Liquid Glass 2D StarfallScreen on a crisp 2x anti-aliased 3D panel (toggleable with Classic 3D)"],
    ["Уменьшен 3D-кристалл в эффекте убийства «Раскол кристалла 3D», а все 6 классических питомцев-мобов (Крипер, Волк, Эндермен, Железный голем, Пчела, Аксолотль) теперь выглядят точь-в-точь как в игре с ванильными текстурами Minecraft", "Shrunk the 3D crystal in Crystal Shatter kill effect and rebuilt all 6 classic Minecraft mob companions (Creeper, Wolf, Enderman, Iron Golem, Bee, Axolotl) with exact vanilla textures & proportions"],
    ["Выбор гладкого шрифта (8 вариантов + загрузка собственного .ttf / .otf из Проводника без перезапуска!) добавлен и в клиенте, и в лаунчере — доступно только в стиле «Гладкий»", "Added Smooth Font selector (8 curated fonts + load any custom .ttf/.otf from Windows Explorer with live hot-swap!) in both Client and Launcher — strictly when Smooth style is enabled"],
    ["Пиксельный редактор щита (Скины → Щит → «Нарисовать свой щит»): рисуй из пикселей 12×22 что угодно (кисть, заливка, пипетка, зеркало X, отмена Ctrl+Z, RGB, шаблоны) и сразу надевай в игре", "Added an in-game 12x22 Pixel Shield Painter (Skins -> Shield -> Draw Your Shield) with pencil, flood fill, eyedropper, Mirror-X, Undo, RGB sliders, templates & instant 1-click equip"],
    ["Мини-питомец на экран (HUD → «Мини-питомец на экран»): 6 видов (Котёнок, Лисичка, Аксолотль, Панда, Пингвин, Мини-Крипер), которые гуляют по экрану, сидят, сворачиваются спать с Zzz и хрустят попкорном с крошками!", "Added an animated Screen Mini-Pet HUD with 6 cute variations (Kitten, Fox, Axolotl, Panda, Penguin, Mini Creeper) that walks, sits, curls up sleeping (Zzz), and eats popcorn with flying crumbs"],
    ["8 новых скинов на тотемы (Санта, Снеговик, Пульсар, Аметист, Феникс, Кибер, Дракон, Ледяное сердце) + полный новогодний зимний набор скинов на ВСЁ (мечи, топоры, кирки, лопаты, мотыги, копья, булава, трезубец, лук, арбалет, щит, броня, элитры и тотемы)", "Added 8 brand-new Totem skins plus a full Festive New Year / Winter skin set across ALL 14 item, weapon, tool, armor, shield & elytra categories"],
    ["Глобальный чат с друзьями и Групповые чаты (MQTT без /msg!): переписывайся с друзьями КОГДА УГОДНО (из главного меню, одиночки или между разными серверами), создавай группы с кодом SF-XXXX, приглашай друзей и общайся без ограничений", "Added always-on Global Friend Chat & Group Chats (pure MQTT, zero server /msg): chat anytime from Title Screen, Singleplayer, or across different servers, create groups with SF-XXXX codes, join by code & invite friends"]]],
  ["Starfall 1.4.9.0 · лаунчер 1.6.1.0 — Видимость скинов и питомцев друзей, Фикс шейдера Vanilla+ и Drag & Drop модов", [
    ["Теперь видны питомцы (компаньоны) друзей! Все 15 3D-компаньонов (включая Mini Me со скином друга, Мини-Пульсар, мобов Minecraft, Израильского компаньона и флаги Израиля) плавно ходят и летают рядом с друзьями — синхронизация идёт только через внешний MQTT без команд в чат", "Friends' companions are now visible! All 15 animated 3D pets (including Mini Me wearing your friend's skin, Mini Pulsar, Minecraft mobs, Israel companion & flags) follow them live over external MQTT with zero server chat messages"],
    ["Теперь видны скины оружия, брони, крыльев (элитр) И офлайн-скины персонажа друзей из лаунчера — с переключателями отправки и показа в модуле «Скины оружия и брони»", "Friends' weapon, armor, animated wing skins AND custom offline launcher player skins are now synced and visible live in multiplayer & LAN"],
    ["Исправлен встроенный GPU-шейдер «Ванильный шейдер (Starfall Vanilla+)» — убран конфликт сэмплирования Depth-буфера на OpenGL/Blaze3D, теперь шейдер гарантированно работает на всех видеокартах в 1 быстрый проход без потери FPS", "Fixed the built-in Starfall Vanilla+ GPU shader by removing the Blaze3D depth-buffer sampling conflict — now runs reliably on all GPUs in a single fast pass"],
    ["Исправлен и обновлён встроенный Iris-шейдерпак «Starfall-Vanilla-Plus.zip» (переведён на GLSL 330 compatibility, исправлен синтаксис профилей в shaders.properties и добавлены шейдеры руки/неба/линий + автоматическое обновление файла в shaderpacks/)", "Fixed & upgraded the bundled Starfall-Vanilla-Plus.zip Iris shaderpack (GLSL 330 compatibility, valid shaders.properties profiles, full hand/sky/basic passes & automatic updates in shaderpacks/)"],
    ["В лаунчере добавлен Drag & Drop для сборок: просто перетащи .jar моды, .zip ресурспаки или шейдерпаки (и даже папки!) из Проводника прямо в список или на вкладку «Моды» / «Ресурспаки» / «Шейдеры» (плюс кнопка «+ Выбрать с ПК»)", "Added native Drag & Drop in the launcher: drag .jar mods, .zip resourcepacks, or shaderpacks (and folders) straight into a build's list or subtab, plus a quick Browse button"]]],
  ["Starfall 1.4.8.0 · лаунчер 1.6.0.0 — Оптимизированный ванильный шейдер Starfall Vanilla+ (встроенный + Iris-пак)", [
    ["Создан и встроен ультра-оптимизированный ванильный шейдер «Starfall Vanilla+» (Визуал → Ванильный шейдер): сохраняет подлинный вайб и чёткость ванильного Minecraft, добавляя мягкие контактные тени (Depth AO), воздушную перспективу, деликатное тёплое свечение факелов и лавы (Bloom), золотой час и мягкие солнечные лучи — работает прямо в клиенте БЕЗ Iris с минимальной нагрузкой на FPS!", "Added the ultra-optimized Starfall Vanilla+ built-in GPU shader (Visual -> Vanilla Shader): preserves authentic vanilla Minecraft aesthetics & crisp textures while adding soft contact AO, aerial depth haze, gentle warm torch/lava bloom, golden hour & soft sun shafts — runs in 1 pass with negligible FPS cost and no Iris required!"],
    ["4 пресета ванильного настроения (Ваниль+, Трейлер Minecraft, Тёплый уют, Макс. FPS), 3 уровня оптимизации, живой предпросмотр прямо в мире и авто-пауза при включении стороннего Iris-шейдера", "4 vanilla mood presets (Vanilla+, Minecraft Trailer, Warm Cozy, Max FPS), 3 optimization tiers, live in-world preview & auto-pause when an external Iris shaderpack is active"],
    ["В клиент также встроен полноценный ультра-быстрый Iris/OptiFine шейдерпак «Starfall-Vanilla-Plus.zip» (с колыханием листвы и травы, живой прозрачной ванильной водой с бликами и отражением неба, тёплым светом факелов и высоким FPS без тяжёлых shadow map) — он автоматически устанавливается в папку shaderpacks/", "Also bundles & auto-installs the full high-FPS Iris/OptiFine shaderpack Starfall-Vanilla-Plus.zip into shaderpacks/ with gentle waving foliage, enhanced transparent vanilla water with sky reflections & sun speculars, warm torches & fast profiles"]]],
  ["Starfall 1.4.7.1 · лаунчер 1.5.9.1 — Срочный фикс антиспама серверов + Смена аккаунта по нику в главном меню", [
    ["Срочно убраны все автоматические /msg-команды из синхронизации 3D-меню и ядерных взрывов (которые на серверах с антирекламой могли вызывать автобан за рекламу) — вся синхронизация (включая LAN и публичные серверы) теперь работает исключительно через внешний MQTT мимо чата сервера", "Urgent server-safety fix: removed all automatic /msg commands from 3D menu & nuclear sync (which could trigger server anti-advertising auto-bans) — all sync now runs purely over external MQTT with zero server chat traffic"],
    ["В главном меню Minecraft (как в кастомном Starfall, так и в классическом) добавлена быстрая смена аккаунта: нажми на кнопку с ником в верхнем левом углу, введи любой ник (3–16 символов) и нажми Enter — сессия переключится мгновенно, с историей недавних ников и кнопкой возврата исходного аккаунта", "Added an instant nickname Account Switcher directly in the Minecraft Title Screen (both custom Starfall and vanilla): click your nickname badge at top-left, type any valid nickname and press Enter to switch immediately, with recent nicknames and 1-click restore"]]],
  ["Starfall 1.4.7.0 · лаунчер 1.5.9.0 — 3D-Меню в стиле 2D, 3D-Рука без лазера, Надёжная синхронизация LAN и Настройки друга", [
    ["Исправлена синхронизация ядерного взрыва и израильского десанта у друзей — теперь работает надёжно по двойному каналу (MQTT + Net) на любом сервере и в локальной сети (LAN / Radmin / Hamachi)", "Fixed 3D Nuclear Explosion & Israel Airplane Drop visibility for friends via dual-transport sync (MQTT + Net) working on both public servers and LAN worlds"],
    ["Исправлена инверсия при наведении на 3D-меню; лазер полностью заменён на вытягивающуюся 3D-руку с твоим скином и анимацией тычка при клике", "Fixed horizontal aim inversion on the 3D menu and replaced the laser with an extending 3D player arm wearing your skin with click-poke animation"],
    ["3D-меню полностью переработано в стиль 2D-меню Starfall (цвета темы, Жидкое Стекло, левый сайдбар, карточки с описанием, тумблерами ON/OFF, ★ и ⚙) и получило полноценный редактор всех настроек модулей прямо в 3D", "Redesigned 3D Menu to closely match the 2D StarfallScreen (theme colors, Liquid Glass sheen, sidebar, rich cards with ON/OFF pills, ★, ⚙) plus full in-3D module settings editing"],
    ["Управление меню друга теперь работает ТОЛЬКО пока у друга открыто меню: можно менять его модули и настройки прямо в его 3D-меню в мире ИЛИ нажать «Зайти» (или ПКМ), чтобы открыть полное 2D-окно его реальных настроек (закрывается само, когда друг закрывает меню)", "Friend menu editing now works ONLY while their menu is open: edit their real modules & settings directly in 3D or click Enter (or RMB) to open a full 2D editor that auto-closes when they close their menu"]]],
  ["Starfall 1.4.6.0 · лаунчер 1.5.8.0 — 3D-Меню в мире, Удалённое управление другом, Избранное, Компаньоны-мобы и Ядерный взрыв 3D", [
    ["Избранные функции везде в клиенте: звёздочка ★/☆ на каждой карточке и в настройках модуля, отдельная вкладка «★ Избранное», быстрая карточка избранного в меню паузы и раздел «★ Избр.» в 3D-меню", "Favorites everywhere: ★/☆ toggle on every module card & settings header, dedicated ★ Favorites tab, quick-toggle Pause Menu panel & ★ Fav tab in 3D World Menu"],
    ["5 вариантов расположения кнопок в меню клиента (Слева, Справа, Сверху, Снизу, Иконки слева) + быстрая кнопка переключения ⊞ прямо в шапке меню", "5 client menu button layouts (Left, Right, Top Tabs, Bottom Dock, Compact Icon Rail) + instant ⊞ layout switcher in the menu header"],
    ["3D-Меню в мире Minecraft: меню открывается прямо в 3D-пространстве и остаётся на месте, управляется правой рукой (переключается), масштабируется кнопками −/+, и при отходе на 2–3 блока издаёт щелчок и плавно растворяется", "In-World 3D Menu: opens anchored in 3D space, controlled with your right hand (toggleable), resizable via −/+ buttons, and dissolves smoothly with a click sound when you walk 2–3 blocks away"],
    ["Друзья видят твоё 3D-меню и обычное меню Minecraft (пауза, настройки, инвентарь и др.) вместе с курсором и нажатиями, а также могут в любой момент управлять твоим меню и модулями — кликами прямо по 3D-меню в мире или через Друзья → ⚡ Меню", "Friends see both your 3D Starfall menu and vanilla Minecraft menus with live cursor & clicks, and can remotely control your menus & modules anytime directly in 3D or via Friends -> ⚡ Menu"],
    ["6 классических компаньонов-мобов из Minecraft (Крипер, Волк, Эндермен, Железный голем, Пчела, Аксолотль) + режим Израиля: Израильский компаньон с гимном, развевающийся флаг Израиля у всех питомцев и 3D-эффект убийства с самолётом, десантом головой вперёд и ядерным взрывом", "6 classic Minecraft mob companions (Creeper, Wolf, Enderman, Iron Golem, Bee, Axolotl) + Israel Mode: singing Israel companion, waving Israel flags on all pets & 3D airplane head-first dive kill effect with nuclear explosion"],
    ["Новый 3D-эффект убийства «Ядерный удар 3D» с огромным ядерным грибом, ударной волной и громким звуком ядерного взрыва — виден друзьям, можно отдельно отключать отправку и показ", "New 3D Nuclear Strike kill effect with colossal mushroom cloud, shockwave & booming audio — synced with friends with separate share & view toggles"]]],
  ["Starfall 1.4.5.0 · лаунчер 1.5.7.0 — Item Physics, Небо с Photon, 3D-Эмоции, Хотбар, Портативный плеер и Каталог ресурспаков", [
    ["Добавлен модуль «Физика предметов (Item Physics)» — выброшенные предметы реалистично кувыркаются в воздухе и ложатся плашмя на поверхность блоков (настраиваемые размер, скорость вращения и покачивание в воде)", "Added Item Physics — dropped items tumble in mid-air and lie flat on block surfaces with configurable scale, spin speed & water bobbing"],
    ["Добавлена поддержка шейдера Photon / Iris для «Шейдера неба» — кастомное небо Starfall (Пульсар, Космос, Сияние и др.) теперь видно поверх шейдера с точным depth-тестом (режимы Перекрытие и Свечение)", "Added Photon / Iris shader compatibility for Starfall Sky Shader via far-plane depth-tested post-shader compositing"],
    ["Полностью переделаны Эмоции: настоящая иерархическая 3D-кинематика от таза (суставы больше не отрываются), 10 плавных keyframe-анимаций, новая Студия с живым 3D-превью игрока и режим Радиального Колеса", "Overhauled Emotes with true pelvis-pivot 3D kinematics, 10 keyframe choreographies, a live 3D player preview Studio & Radial Wheel mode"],
    ["Добавлены 7 стилей хотбара, вертикальная ориентация и свободное перетаскивание хотбара куда угодно в Редакторе HUD + 6 вариаций расположения кнопок в главном меню Minecraft", "Added 7 Hotbar styles, vertical orientation, free drag-anywhere in HUD Editor + 6 Title Screen button layouts"],
    ["Добавлен 3D-эффект убийства «Удар Шахеда 3D» с пикированием прямо в цель, мощным 3D-взрывом и громкими студийными HD-звуками", "Added 3D Delta-Wing Strike kill effect with terminal dive, massive 3D explosion & loud HD impact audio"],
    ["Встроенный плеер переделан в портативный перетаскиваемый виджет (без затемнения мира!) с авто-захватом треков и поддержкой Spotify, SoundCloud, YouTube Music и WAV", "Redesigned music player into a draggable portable widget with live Now Playing detection for Spotify, SoundCloud, YouTube Music & WAV"],
    ["Улучшен «Прицел» (9 форм, 5 пресетов, динамический разлёт, смена цвета на врагах/мобах, вспышка попадания и индикатор перезарядки) + добавлен встроенный каталог ресурспаков Modrinth & CurseForge прямо в окне «Пакеты ресурсов» с установкой и включением в 1 клик!", "Upgraded Crosshair (9 shapes, presets, dynamic spread, target colors, hit flash, cooldown arc) + added an in-game Modrinth & CurseForge Resource Pack Catalog right inside Resource Packs with 1-click install & apply"]]],
  ["Starfall 1.4.4.0 · лаунчер 1.5.6.0 — Mini Me, Пульсар, Motion Blur, Сетевые Эмоции и Новые Мини-игры", [
    ["Улучшены все 6 питомцев (более детализированные 3D-модели, моргание, крылья, блики) и добавлены 2 новых компаньона: «Mini Me (мой скин)» — миниатюрная копия твоего реального скина (повторяет эмоции!), и «Мини-Пульсар» с нейтронным ядром, джетами и аккреционным диском", "Upgraded all 6 companions with richer 3D detail and added 2 new companions: Mini Me (your own miniature Minecraft skin that mirrors your emotes!) and Mini Pulsar with neutron core, polar jets & accretion disk"],
    ["Добавлено настраиваемое GPU-размытие движения (Motion Blur): режимы «Поворот камеры», «Накопление (Шлейф)» и «Комбинированный», сила, сглаживание, число сэмплов и радиальное размытие при спринте", "Added configurable GPU Motion Blur (Camera Turn, Frame Trail, Combined modes) with strength, smoothness, samples, and sprint radial blur sliders"],
    ["Добавлен полный набор косметики Пульсара: «Пульсар (Корона)» на голову, светящиеся космические крылья «Пульсарные» и 3D-аура «Пульсар» с двумя вращающимися магнитными кольцами и прецессирующими лучами", "Added a full Pulsar Cosmetics set: Pulsar Crown hat, glowing Pulsar Wings, and 3D Pulsar Aura with dual counter-rotating magnetic rings & precessing jets"],
    ["Добавлена система эмоций (клавиша B / Инструменты → Эмоции) с синхронизацией в реальном времени — эмоции видят ВСЕ игроки со Starfall Client! Доступны 8 танцев и поз: Griddy, На шарнирах, Jumpstyle, Брейкданс, Сальто назад, Дэб, Приветствие и Левитация", "Added 8 procedural 3D Emotes (key B / Tools -> Emotes) synced live to ALL Starfall Client players: Griddy, Hinges, Jumpstyle, Breakdance, Backflip, Dab, Wave & Levitate"],
    ["Полностью переработаны все 6 мини-игр (Змейка, Блокопад, Слияние руд, Полёт пера, Сапёр, Морской бой): плавная 60-FPS интерполяция, частицы, всплывающие очки, мягкая тряска, звуки и аккуратная стилистика Minecraft", "Completely overhauled all 6 mini-games with silky 60-FPS interpolation, pixel particles, floating popups, smooth shake, sounds & crisp Minecraft-styled boards"]]],
  ["Starfall 1.4.3.0 · лаунчер 1.5.5.0 — Огромные Булавы, Трезубец Зевса и 6 Легендарных Мечей", [
    ["Добавлены 4 огромных детализированных 3D-скина булавы: «Мьёльнир Титана», «Молот Инферно», «Сокрушитель Бездны» и «Молот Серафима» (22–26 объёмных элементов на каждый)", "Added 4 colossal high-detail 3D mace skins: Titan Mjölnir, Infernal Maul, Void Crusher, and Seraphim Greatmace"],
    ["Добавлен огромный 3D-скин «Трезубец Зевса» на трезубец — 36 скульптурных элементов из мрамора, золота и зубцов-молний с отдельной позой замаха для броска и штормовым следом", "Added a colossal 36-element 3D Zeus Trident skin with eagle-wing guard, storm core, jagged lightning prongs, and dedicated throwing pose"],
    ["Добавлены 6 огромных легендарных 3D-мечей: «Апогей Призмы», «Клинок Гайи», «Радужный Кот» (с радужным лезвием и золотой головой кота), «Ярость Сверхновой», «Теневой Клык» и «Плазменный Импульс»", "Added 6 colossal legendary 3D greatsword skins: Prism Apogee, Gaia Blade, Rainbow Cat, Supernova Fury, Shadow Fang, and Plasma Pulse"]]],
  ["Starfall 1.4.2.0 · лаунчер 1.5.4.0 — 13 полностью живых анимированных стилизованных фонов", [
    ["Убраны статичные картинки — все 13 современных фонов перерисованы с нуля как живые 60-FPS стилизованные шейдер-сцены в едином графичном стиле Starfall точно по названиям: «Планета с кольцами» (вращающиеся кольца, луна на орбите и кометы), «Маяк» (полосатый маяк с вращающимся лучом), «Горизонт событий» (чёрная дыра на чистом OLED), «Графитовый цех» (движущийся кран, горн и искры), «Аметистовая туманность» (гранёные кристаллы и туманность), «Стеклянные волны» (жидкое стекло iOS 26), «Лестница в облака» (лестница в перспективе к светящейся арке), «Пустое поле» (лиминальное поле и качели), «Зимняя деревня» (домики, дым из труб, гирлянды и снег), «Северное сияние» (5 штор сияния и фьорд), «Цветение сакуры» (Фудзи, пагода, ветви и лепестки), «Песчаные дюны» (закатные барханы и ветер) и «Ледяная пещера» (гранёные ледяные своды и сосульки)", "Replaced static images with 13 brand-new 60-FPS live animated stylized GLSL scenes crafted in Starfall's signature graphic style matching every theme name"],
    ["Frutiger Aero («Холмы и пузыри») и Minecraft Weirdcore («Пиксельная равнина») сохранены без изменений, а мод снова стал лёгким (~2.3 МБ)", "Frutiger Aero and Minecraft Weirdcore remain unchanged, and the mod JAR is back to a super-lightweight ~2.3 MB"]]],
  ["Starfall 1.4.0.0 · лаунчер 1.5.2.0 — Новые фоны тем, 3D-скин «Колосс» и Кастомные 3D-эффекты", [
    ["Улучшены анимированные фоны всех тем в лаунчере и клиенте (Космос, Полночь, Графит, Туманность, Стекло, Dreamcore, Weirdcore, Aurora, Новогодняя, Sakura, Dune, Glacier) — Frutiger Aero и Minecraft Weirdcore сохранены без изменений", "Upgraded procedural animated wallpaper backgrounds for all themes in both launcher and client (keeping Frutiger Aero and Minecraft Weirdcore unchanged)"],
    ["Добавлен огромный 3D воксельный скин «Колосс» для Меча и Булавы — массивный кованый клинок с обмоткой, заклёпками и сияющим ядром", "Added a massive 3D voxel Colossus skin for both Sword and Mace with forged bevels, wrapped hilt, rivets and glowing core"],
    ["Полностью кастомные 3D-эффекты ударов (без ванильных частиц): Энерго-разрез 3D, Ударная волна 3D, Кристальный всплеск 3D, Удар Пульсара 3D, Плазменный разряд 3D и Разрыв Дракона 3D", "6 brand-new 100% custom 3D hit effects (zero vanilla particles): Slash Arc, Shockwave, Crystal Burst, Pulsar Flash, Plasma Arcs, and Dragon Claw"],
    ["Налёт дрона 3D 2.0 + 6 полностью кастомных 3D-эффектов убийств: Орбитальный удар 3D, Сингулярность 3D, Молния Зевса 3D, Раскол кристалла 3D, Вихрь сакуры 3D и Клинок с небес 3D", "Overhauled 3D Tactical Drone Airstrike 2.0 (sculpted rotors, laser designator, holographic target reticle, 2 glowing 3D missiles & custom volumetric 3D explosion) + 6 brand-new custom 3D kill effects"]]],
  ["Starfall 1.3.9.0 · лаунчер 1.5.1.0 — Глобальное Жидкое стекло, Конфиги, Новые звуки и Фикс крыльев", [
    ["Исправлен баг крыльев при взгляде вверх: теперь крылья используют реальную анимацию шага вместо наклона головы и больше никогда не крутятся и не багаются", "Fixed wings bugging when looking up: wings now use real limb-swing animation instead of head pitch"],
    ["Глобальный режим «Жидкое стекло (Liquid Glass)» на всех современных темах и по всему меню и лаунчеру (можно вкл/выкл в 1 клик)", "Global Apple iOS 26 Liquid Glass mode across all modern themes, full menu & launcher (with a toggle)"],
    ["Система конфигураций (⧉ Конфиги в меню Right Shift и меню паузы): создавай свои конфиги, переключайся в 1 клик, дублируй и делись через буфер обмена + 3 готовых пресета (PvP, Красивая графика, FPS Буст)", "Configuration Profiles manager (Configs in Right Shift & Pause menu): create, 1-click switch, overwrite, duplicate, clipboard import/export + starter presets"],
    ["Новые мягкие студийные звуки интерфейса в клиенте и лаунчере: Бархат, Стекло (Капля) и Механика (Lo-Fi)", "New velvety studio UI sound packs for both client and launcher: Velvet, Glass Droplet, and Mechanical Lo-Fi"],
    ["Улучшены палитры и акценты 11 тем (Тёмная, Полночь, OLED, Графит, Dreamcore, Weirdcore, Новогодняя, Aurora, Sakura, Dune, Glacier) и повышена детализация всех шапок и аур", "Refined palettes & accents for 11 themes and added richer 3D details to all hats and auras"]]],
  ["Starfall 1.3.8.0 · лаунчер 1.5.0.0 — Liquid Glass, 3D Крылья, Плавное меню и Фиксы", [
    ["Новое жидкое стекло как на iPhone (Apple iOS 26 Liquid Glass) в лаунчере и в клиенте с перетекающей стеклянной капсулой при переключении вкладок, кнопок и слотов хотбара", "Authentic Apple iOS 26 Liquid Glass in both launcher and client with fluid gliding glass capsule transitions across tabs, buttons, and hotbar slots"],
    ["Убрано затемнение по краям (виньетка) в лаунчере и в клиенте — обои и интерфейс теперь кристально чистые от края до края", "Removed edge darkening/vignettes across both launcher and client for edge-to-edge clarity"],
    ["Плавное кастомное меню паузы Minecraft (Esc) + плавная анимация наведения на всех классических кнопках игры", "Smooth custom Minecraft Pause Menu (Esc) plus fluid hover animations on all vanilla game buttons"],
    ["Полностью переработаны 3D-крылья и косметика: многослойное объёмное оперение с 3 суставами, когтистые крылья дракона/демона, двойные крылья бабочки, улучшенные шапки и полное исправление багов вращения крыльев под разными углами", "Overhauled 3D wings & cosmetics: 3-joint sculpted multi-layered feathers, clawed dragon/demon wings, double-lobed butterfly wings, higher-detail hats, and fixed all camera-angle rotation bugs"],
    ["Починен тотем «Мой скин» (убран Z-fighting 2-го слоя, починена загрузка онлайн/оффлайн-скинов и ориентация в руке), починены пропадающие грани у питомцев и сделана плавная ходьба для наземных компаньонов", "Fixed My Skin totem (zero 2nd-layer Z-fighting, reliable skin loading & hand orientation), fixed disappearing companion faces with Z-buffer rendering, and smoothed ground-companion walking"],
    ["Плавный переход обводки блоков (Block Outline): рамка мягко скользит с блока на блок вместо телепортации (с переключателем и скоростью в настройках)", "Smooth Block Outline gliding between blocks instead of snapping (with toggle and speed slider)"]]],
  ["Starfall 1.3.7.0 · лаунчер 1.4.9.0 — Пульсар, Компаньоны и Зачарование", [
    ["Два варианта расположения кнопок: в лаунчере (Сбоку / Сверху как раньше) и на титульном экране клиента (Сбоку / Вертикально)", "Two button layout modes: in the launcher (Sidebar / Top bar like before) and on the client title screen (Side / Vertical)"],
    ["6 новых коллекций скинов на оружие, инструменты и броню: Пульсар, Кибер, Сакура, Аметист, Императорский и Токсик", "6 new weapon, tool & armor skin collections: Pulsar, Cyber, Sakura, Amethyst, Royal, and Toxic"],
    ["Новый космический шейдер неба «Пульсар» с вращающейся нейтронной звездой, джетами и аккреционным диском", "New deep-space Pulsar sky shader featuring a spinning neutron star, twin relativistic jets and accretion disk"],
    ["Модуль «Цвет зачарования» (Glint): меняй цвет перелива зачарования на предметах и броне (палитра, оттенок, цвет темы, радуга, пульсар)", "Custom Enchantment Glint Color module: recolor the shimmering enchantment glint on items and armor (palette, hue, theme accent, rainbow, pulsar)"],
    ["Новый модуль «Компаньон»: 6 анимированных 3D-спутников (Звёздный дух, Мини-дракон, Котёнок, Дрон-спутник, Фея-огонёк, Астральный лис), которые всегда ходят и летают рядом", "New Companion module: 6 animated 3D companions (Star Wisp, Mini Dragon, Cosmic Cat, Orbital Drone, Luminous Fairy, Astral Fox) walking and flying beside you"]]],
  ["Starfall 1.3.6.0 · лаунчер 1.4.8.0 — Cosmic Redesign", [
    ["Полностью переработан дизайн лаунчера, клиента 1.21.11 и установщика в едином стиле космического премиум-минимализма", "Complete visual redesign of the launcher, 1.21.11 client and installer in a unified Cosmic Premium Minimalism aesthetic"],
    ["Новые векторные SVG-иконки, плавающая стеклянная панель запуска, объёмное освещение в студии скинов и скруглённое окно Windows 11", "Crisp custom SVG icons, floating glass Launch Deck, spotlight 3D skin studio, and native Windows 11 rounded window chrome"],
    ["Обновлены титульный экран, меню Right Shift, HUD-виджеты, Target HUD, Dynamic Island, хотбар, инвентарь и уведомления в Minecraft 1.21.11", "Upgraded title screen, Right Shift menu, HUD widgets, Target HUD, Dynamic Island, hotbar, inventory, and toasts in Minecraft 1.21.11"],
    ["Новый тёмный установщик StarfallSetup с живым звёздным небом, выбором ярлыка и плавным прогресс-баром", "New dark StarfallSetup installer with animated starfield header, shortcut options, and smooth progress bar"]]],
  ["Starfall 1.3.5.8 · лаунчер 1.4.7.8", [
    ["Трезубцы из скинов в руке теперь объёмные и того же размера, что обычный трезубец, а не огромная плоская картинка", "Trident skins are 3D in your hand now and the same size as a normal trident, not a huge flat picture"],
    ["Щиты из скинов больше не висят рядом с рукой: они сдвигались на полблока, теперь держатся как обычный щит", "Shield skins no longer float next to your hand: they were half a block off, now they sit like a normal shield"]]],
  ["Starfall 1.3.5.7 · лаунчер 1.4.7.7", [
    ["GPS из чата: напиши .gps X Y Z название (или .gps X Z название), и GPS поведёт туда. Знак ~ значит твою координату, .gps off выключает GPS. В чат сервера это не уходит", "GPS from chat: type .gps X Y Z name (or .gps X Z name) and the GPS leads you there. ~ means your own coordinate, .gps off turns the GPS off. Nothing is sent to the server chat"],
    ["Аксессуары и крылья больше не улетают вперёд на большой скорости с ресурспаками анимаций вроде Fresh Animations", "Accessories and wings no longer fly ahead of you at high speed with animation packs like Fresh Animations"]]],
  ["Starfall 1.3.5.6 · лаунчер 1.4.7.6", [
    ["Крылья из скинов стали объёмными, как предметы в игре, а не плоскими картинками", "Wing skins have depth now, like items in the game, instead of flat pictures"],
    ["Стоя крылья сложены за спиной и медленно дышат, в полёте раскрываются и машут волной от плеча к кончику. Переход между позами плавный, без рывков", "Standing, the wings fold behind your back and breathe slowly; flying, they open and beat in a wave from the shoulder to the tip. The pose changes smoothly, without jerks"]]],
  ["Starfall 1.3.5.5 · лаунчер 1.4.7.5", [
    ["Тотем «Мой скин» теперь объёмный: маленький персонаж из твоего скина с головой, телом, руками и ногами, со всех сторон, а не плоская картинка", "The My skin totem is 3D now: a little figure made from your skin, with head, body, arms and legs, seen from every side instead of a flat picture"],
    ["Крылья из скинов растут прямо из спины и машут по-настоящему: каждое крыло из четырёх частей, взмах идёт от плеча к кончику. Тень под крыльями убрана", "Wing skins grow right out of your back and really flap: each wing has four parts and the flap rolls from the shoulder to the tip. The shadow under the wings is gone"],
    ["Пока надеты элитры, крылья-аксессуар прячутся сами и возвращаются, когда элитры снимаешь", "Accessory wings hide while you wear an elytra and come back when you take it off"]]],
  ["Starfall 1.3.5.4 · лаунчер 1.4.7.4", [
    ["Новые скины со своей формой, а не просто перекраска: катана, двуручник, ядовитый кинжал, секира ярла, громовой молот, моргенштерн, длинный и костяной луки, живой арбалет, арбалет с прицелом, коралловый и громовой трезубцы", "New skins with their own shape, not just a recolor: katana, greatsword, venom dagger, jarl's axe, thunder hammer, morning star, longbow, bone bow, living crossbow, scoped crossbow, coral and thunder tridents"],
    ["Двуручник, секира, молоты и длинный лук в руке больше обычного. Многие скины теперь анимированы: руны и прожилки светятся, звёзды мерцают, по буре бегают молнии, по металлу проходит блик", "The greatsword, the axe, the hammers and the longbow are bigger in hand. Many skins are animated now: runes and veins glow, stars twinkle, lightning runs over Storm, light glides over metal"],
    ["Скины элитр стали настоящими крыльями с перьями или перепонками. Они больше элитр и машут, а в полёте сильнее. За стрелами и трезубцами из скина тянется след", "Elytra skins are real wings now, feathered or webbed. They are bigger than an elytra and flap, harder while flying. Arrows and tridents from a skinned weapon leave a trail"],
    ["Лаунчер сам предлагает обновиться: слева появится кнопка «Обновить лаунчер», он закроется, обновится и откроется снова. Ещё у Starfall появился свой сайт: nikoloz1502.github.io/starfall-client", "The launcher offers its own update: an Update launcher button appears on the left, it closes, updates and opens again. Starfall also has a website now: nikoloz1502.github.io/starfall-client"]]],
  ["Starfall 1.3.5.3 · лаунчер 1.4.7.3", [
    ["Скины стали заметнее отличаться от обычных предметов. Рыцарский теперь из тёмной синей стали с золотой полосой по клинку и синей рукоятью, а не как железный", "Skins now differ more from normal items. Knight is dark blue steel with a gold line along the blade and a blue grip, not like iron"],
    ["Солнце стало оранжево-белым с лучами и тёмно-красной рукоятью, а Изумруд по-настоящему зелёным, без голубого", "Sun is orange and white with rays and a dark red grip, and Emerald is truly green, without the blue"],
    ["Буря перекрашена в тёмно-синий, и на ней теперь много молний. Северный, Глубина и Бездна тоже перекрашены, чтобы не путались с железом, алмазом и незеритом", "Storm is dark blue now and covered in lightning. Northern, Deep and Void were changed too so they don't look like iron, diamond or netherite"]]],
  ["Starfall 1.3.5.2 · лаунчер 1.4.7.2", [
    ["Тотем «Мой скин» стал в полный рост, как настоящий персонаж: голова, туловище, ноги и руки до кистей, так что перчатки и рукава теперь видно", "The \"My skin\" totem is now full height like a real character: head, body, legs and arms down to the hands, so gloves and sleeves show"],
    ["С обратной стороны тотема теперь твоя спина из скина, а не то же самое лицо", "The back of the totem now shows your back from the skin, not the same front again"]]],
  ["Starfall 1.3.5.1 · лаунчер 1.4.7.1: скины на всё и HDR везде", [
    ["Скины переделаны: теперь они в форме обычных предметов, просто красивее и в двойном разрешении. Топор смотрит в ту же сторону, булава такая же большая, броня закрывает то же, что обычная", "Skins were redone: they keep the shape of normal items, just prettier and at double resolution. The axe faces the same way, the mace is as big, armor covers what normal armor covers"],
    ["Скин выбирается под материал: например, алмазному мечу один, незеритовому другой. Или сразу на все", "A skin is chosen per material, for example one for the diamond sword and another for the netherite one. Or one for all"],
    ["Скинов стало больше, и появились новые предметы: кирки, лопаты, мотыги, копья, трезубец, лук, арбалет, щит, элитры (крылья демона, ангела, дракона, феникса) и тотем", "More skins and new items: pickaxes, shovels, hoes, spears, trident, bow, crossbow, shield, elytra (demon, angel, dragon and phoenix wings) and the totem"],
    ["Тотем «Мой скин» собирается из твоего скина Minecraft. Так выглядит только твой тотем", "The \"My skin\" totem is built from your own Minecraft skin. Only your totem looks like that"],
    ["У скинов есть эффекты: искры при ударе, кольцо при ударе булавой с высоты, аура у брони и след от крыльев. Всё это видишь только ты, и всё можно выключить", "Skins have effects: sparks on hit, a ring for a mace smash, an armor aura and a wing trail. Only you see them and each can be turned off"],
    ["Кнопка HDR теперь есть у всех сборок, а не только у Fabric. HDR включается на Fabric, Quilt и NeoForge, а для 1.20.1 ещё и на Forge. Версии: 1.20, 1.20.1, 1.21, 1.21.1, 1.21.9, 1.21.10, 1.21.11 и 26.x", "The HDR button is now on every build. HDR works on Fabric, Quilt and NeoForge, and on Forge for 1.20.1. Versions: 1.20, 1.20.1, 1.21, 1.21.1, 1.21.9, 1.21.10, 1.21.11 and 26.x"]]],
  ["Starfall 1.3.5 · лаунчер 1.4.7: скины", [
    ["Появились скины для оружия и брони. Открой меню Starfall, Визуал, Скины оружия и брони, и выбери оружие, а потом скин", "Weapon and armor skins are here. Open the Starfall menu, Visual, Weapon & armor skins, pick a weapon and then a skin"],
    ["Шесть скинов для мечей, три для топоров, три для булавы и шесть комплектов брони. Для булавы есть Молот бури, северный боевой молот с рунами", "Six sword skins, three axe skins, three mace skins and six armor sets. The mace gets the Storm Hammer, a northern war hammer with runes"],
    ["Скин видишь только ты. Сам предмет, зачарования и урон не меняются", "Only you see the skin. The item, its enchantments and damage stay the same"],
    ["Все скины нарисованы с нуля для Starfall", "All skins were drawn from scratch for Starfall"]]],
  ["Starfall 1.3.4.5 · лаунчер 1.4.6.5", [
    ["Убрал списки серверов: в лаунчере больше нет вкладки Серверы, а в игре нет вкладки Популярные", "Removed the server lists: the launcher no longer has a Servers tab and the game has no Popular tab"],
    ["Сетевая игра снова выглядит как обычно, там только твои серверы", "Multiplayer looks like vanilla again, with only your own servers"]]],
  ["Starfall 1.3.4.4 · лаунчер 1.4.6.4", [
    ["Появились точки и GPS. Открой чат на T и нажми GPS справа: впиши название и координаты, и стрелка под прицелом поведёт тебя туда", "Waypoints and GPS. Open chat with T and press GPS on the right: type a name and coordinates, and an arrow under the crosshair leads you there"],
    ["Координаты в сообщениях чата теперь можно нажать. Сервер пишет, где появился маяк, нажимаешь на цифры, и GPS сразу стоит с названием Маяк", "Coordinates in chat messages are now clickable. A server says where a beacon spawned, you click the numbers and the GPS is set with the name Beacon"],
    ["Точки сохраняются для каждого сервера, над ними виден луч, а в списке Мои точки их можно переименовать, скрыть или удалить", "Waypoints are saved per server, have a beam above them, and can be renamed, hidden or deleted in My waypoints"],
    ["Исходный код Starfall теперь лежит на GitHub, его можно посмотреть и собрать самому", "Starfall source code is now on GitHub, you can read it and build it yourself"]]],
  ["Starfall 1.3.4.3 · лаунчер 1.4.6.3", [
    ["Серверов стало намного больше: было 27, теперь 89. PvP, бедварс, анархии, скайблок, выживание, тюрьмы и RPG", "Many more servers: 27 before, 89 now. PvP, BedWars, anarchy, skyblock, survival, prison and RPG"],
    ["Все адреса проверены, каждый сервер сейчас отвечает", "Every address was checked, each server answers right now"],
    ["Добавились турецкие серверы и кнопка Türkçe", "Turkish servers and a Türkçe button were added"],
    ["Список проверяется по 12 серверов за раз, сначала те, что видно на экране", "The list is checked 12 servers at a time, the ones on screen first"]]],
  ["Starfall 1.3.4.2 · лаунчер 1.4.6.2", [
    ["В PvP раскладке появились сеты. Можно сделать до восьми сетов, дать каждому своё название и настроить в нём свои клавиши", "The PvP layout now has sets. Make up to eight, give each a name and set its own keys"],
    ["Включаешь PvP раскладку, выбираешь сет слева в окне раскладки, и клавиши сразу работают по этому сету", "Turn on the PvP layout, pick a set on the left of the layout window, and the keys work by that set right away"],
    ["Старая раскладка никуда не делась, она стала первым сетом", "Your old layout is still there, it became the first set"]]],
  ["Starfall 1.3.4.1 · лаунчер 1.4.6.1", [
    ["В игре во вкладке Популярные серверы больше не наслаиваются друг на друга после смены языка", "In game, servers in the Popular tab no longer stack on top of each other after changing the language"],
    ["Кнопка языка теперь открывает список: выбираешь Русские и сразу видишь все русские серверы", "The language button now opens a list: pick Russian and you see all Russian servers right away"]]],
  ["Starfall 1.3.4 · лаунчер 1.4.6", [
    ["Появился HDR. В сборке нажимаешь кнопку HDR, лаунчер сам ставит HDR мод и шейдер Photon HDR", "HDR is here. Press the HDR button on a build and the launcher installs the HDR mod and the Photon HDR shader"],
    ["Экран не гаснет: HDR в Windows включается один раз, а в игре переключается без мигания. Если в Windows он выключен, лаунчер подскажет как включить", "No blackouts: HDR in Windows is turned on once, and in game it switches without blinking. If it is off in Windows, the launcher tells you how to turn it on"],
    ["F11 теперь делает полный экран без рамки, без смены разрешения и без чёрного экрана. Можно выключить в настройках Интерфейса", "F11 now makes a borderless fullscreen with no resolution change and no black screen. You can turn it off in Interface settings"],
    ["В меню Starfall появилась кнопка Настройки HDR, там яркость и пиковая яркость", "The Starfall menu has an HDR settings button with brightness and peak brightness"]]],
  ["Starfall 1.3.3 · лаунчер 1.4.5", [
    ["Пять новых языков: немецкий, французский, португальский, польский и турецкий. Украинский и испанский теперь переведены полностью", "Five new languages: German, French, Portuguese, Polish and Turkish. Ukrainian and Spanish are now fully translated"],
    ["Серверы разложены по языкам. Выбираешь Русские и видишь все популярные русские серверы", "Servers are sorted by language. Pick Russian and you see all the popular Russian servers"],
    ["Добавил серверы из Германии, Испании, Бразилии, Польши и Франции", "Added servers from Germany, Spain, Brazil, Poland and France"],
    ["В игре во вкладке Популярные тоже есть кнопка языка", "The in-game Popular tab has a language button too"],
    ["Маленькие фиксы теперь выходят с четвёртой цифрой, например 1.4.5.1, а большие обновления как раньше", "Small fixes now get a fourth number like 1.4.5.1, big updates stay as before"]]],
  ["Лаунчер 1.4.4", [
    ["Вкладка Серверы: популярные серверы с онлайном и пингом. Играть заходит сразу и не засоряет твой список, Добавить сохраняет сервер в сборку", "Servers tab: popular servers with player count and ping. Play joins right away without cluttering your list, Add saves the server to the build"],
    ["Замена тотема по кнопке: ставишь кнопку в PvP раскладке, жмёшь, и тотем из инвентаря встаёт в левую руку", "Totem swap key: set it in the PvP layout, press it and a totem from your inventory goes to the offhand"],
    ["Одно нажатие, один тотем. Тотемов нет, напишет что нет", "One press, one totem. If you have none, it tells you"]]],
  ["Starfall 1.3.1 · лаунчер 1.4.2", [
    ["Новый модуль PvP раскладка в разделе Бой: свои кнопки на слоты, левую руку и выброс", "New PvP layout module in Combat: your own keys for slots, offhand and drop"],
    ["В инвентаре всё как в майне, F кидает в левую руку, Q выбрасывает", "In the inventory keys work as in vanilla, F to offhand, Q to drop"],
    ["Кнопка для тотема: нажал один раз, тотем в левой руке", "Totem key: press once and a totem goes to your offhand"]]],
  ["Starfall 1.3.0 · лаунчер 1.4.1", [
    ["Всё из 1.2.6-1.2.11 и новый логотип в одной версии: музыка, Spotify, видеофон, Dynamic Island", "Everything from 1.2.6-1.2.11 plus the new logo: music, Spotify, video wallpaper, Dynamic Island"],
    ["CurseForge работает нормально, сборки на Forge и NeoForge запускаются", "CurseForge works properly, Forge and NeoForge packs launch"],
    ["Можно закинуть zip сборки с CurseForge. Если мод качается только с сайта, лаунчер покажет ссылку", "You can import a CurseForge zip. Site-only mods get a link"],
    ["Forge и NeoForge можно выбрать при создании сборки", "Forge and NeoForge can be picked when creating a build"],
    ["Кнопка Оптимизировать ставит Sodium, Lithium, FerriteCore и ещё несколько модов на фпс", "The Optimize button installs Sodium, Lithium, FerriteCore and a few more FPS mods"],
    ["Игра идёт ровнее, а лаунчер отдаёт память, пока ты играешь", "Smoother gameplay, and the launcher frees memory while you play"]]],
  ["Starfall 1.2.11", [["Мини-плеер на HUD, список музыки и файлы WAV в клиенте", "HUD mini player, music bookmarks and WAV playback in the client"]]],
  ["Starfall 1.2.10", [["Плеер Spotify в лаунчере и управление музыкой в клиенте", "Spotify player in the launcher and music controls in the client"],
    ["Новая анимация фона Израиля и эффект убийства «Налёт дрона»", "New Israel wallpaper animation and Drone strike kill effect"]]],
  ["Starfall 1.2.9", [["Обновление клиента из списка сборок, Sodium и новые языки", "Build-level client updates, Sodium and more languages"],
    ["Офлайн-скины, синхронизация косметики, свой звук и Dynamic Island", "Offline skins, outfit sync, custom sound and Dynamic Island"]]],
  ["Starfall 1.2.8", [["Свой видеофон на вкладке «Играть»", "Custom video wallpaper on the Play tab"]]],
  ["Starfall 1.2.7", [["Пять тем поменялись оформлением со своими версиями Legacy", "Five themes swapped designs with their Legacy versions"],
    ["Новые анимированные фоны Sakura и Dune", "New animated wallpapers for Sakura and Dune"],
    ["Лёгкий режим лаунчера и два профиля оптимизации клиента", "Lightweight launcher mode and two client performance profiles"]]],
  ["Starfall 1.2.6", [["Режим Израиля с рисованной панорамой и косметикой", "Israel mode with illustrated artwork and cosmetics"],
    ["Установщик находит существующую копию лаунчера", "Setup can update an existing launcher installation"]]],
  ["Starfall 1.2.5", [["Живые рисованные сцены с движением облаков, воды и света", "Live illustrated scenes with moving clouds, water and light"],
    ["Клиент обновляется в существующей сборке Minecraft", "Client updates in the existing Minecraft instance"]]],
  ["Starfall 1.2.4", [["Заметная анимация сцен и набор тем Legacy", "Animated scenes with visible motion and a Legacy theme collection"],
    ["Обновлённый гардероб и примерка косметики", "Updated wardrobe and cosmetic preview"]]],
  ["Starfall 1.2.3", [
    ["Темы снова опираются на оформление первых версий Starfall", "Themes return to the look of the first Starfall releases"],
    ["Новые сцены для Aero, Dreamcore, Weirdcore, новогодней и других тем", "New scenes for Aero, Dreamcore, Weirdcore, New Year and more"]]],
  ["Starfall 1.2.2", [
    ["Все 15 анимированных фонов переделаны", "All 15 animated backgrounds were replaced"],
    ["Избранные сборки, поиск, папка и логи на экране запуска", "Favorite builds, search, folder and logs on the Play screen"]]],
  ["Starfall 1.1.9 · лаунчер 1.3.9", [
    ["Новый логотип Starfall — сияющая звезда: в лаунчере, установщике и списке модов", "New Starfall logo, a glowing star: in the launcher, installer and mod list"]]],
  ["Starfall 1.1.8", [
    ["Аура MC Weirdcore: лагают отдельные руки и ноги, а не всё тело сразу", "MC Weirdcore aura: single arms and legs lag, not the whole body"],
    ["Глаз на «Лагающей голове» теперь поверх второго слоя скина", "The eye on the Lagging head now sits over the skin's second layer"]]],
  ["Лаунчер 1.3.7", [
    ["Мод в сборках обновляется сразу вместе с лаунчером", "Builds get the new mod together with the launcher"]]],
  ["Starfall 1.1.7", [["Глаз на «Лагающей голове» появляется в случайные моменты", "The eye on the Lagging head shows up at random moments"]]],
  ["Starfall 1.1.6", [
    ["Ауры рисует Starfall: пиксельные сердца, ноты, пузыри, фейерверки…", "Auras drawn by Starfall: pixel hearts, notes, bubbles, fireworks…"],
    ["«Лаг тела» и глаз на голове в стиле MC Weirdcore", "Body lag and the eye head in MC Weirdcore style"],
    ["Настоящие облака Minecraft в небе MC Weirdcore", "Real Minecraft clouds in the MC Weirdcore sky"]]],
  ["Starfall 1.1.5 · лаунчер 1.3.3", [
    ["3D-превью скина: крутите мышью, видны шляпа, крылья и аура", "3D skin preview: drag to turn, with hat, wings and aura"],
    ["Крылья шире и выше", "Wider, taller wings"],
    ["Небо без чёрного провала снизу, переключатель «Небо темы»", "No black void below the sky, a “Theme sky” switch"]]],
  ["Starfall 1.1.4", [
    ["Подробные анимированные крылья", "Detailed animated wings"],
    ["Косметика в стиле тем: шлем Aero, облачко, телевизор, оленьи рога…", "Theme cosmetics: Aero helmet, little cloud, TV head, antlers…"],
    ["Новые Dreamcore и Weirdcore, солнце-«пропавшая текстура» в MC Weirdcore", "Reworked Dreamcore and Weirdcore, missing-texture sun in MC Weirdcore"]]],
  ["Starfall 1.1.3 · лаунчер 1.4", [
    ["Анимированные небеса для каждой темы", "An animated sky for every theme"],
    ["Темы целиком меняют лаунчер: шрифты, кнопки, эффекты", "Themes restyle the whole launcher: fonts, buttons, effects"]]],
  ["Starfall 1.1.2 · лаунчер 1.3", [
    ["Темы Frutiger Aero, Dreamcore, Weirdcore, Minecraft Weirdcore и Новогодняя", "Frutiger Aero, Dreamcore, Weirdcore, Minecraft Weirdcore and New Year themes"],
    ["Косметику и значок ✦ видят все игроки Starfall, а не только друзья", "Every Starfall player sees your cosmetics and ✦ badge, not only friends"],
    ["Новогодняя шапка, вкладка «Скин» со сменой скина и плащами", "New Year hat, a Skin tab with skin and cape changing"]]],
  ["Starfall 1.1.1", [["Внутри Replay Mod: клип последних секунд на F8, просмотр и монтаж", "Replay Mod inside: clip of the last seconds on F8, viewer and editor"]]],
  ["Starfall 1.1.0", [["Руки: двигать только предметы, пустая рука остаётся обычной", "Hands: move held items only, the empty hand stays normal"]]],
  ["Starfall 1.0.9", [["Исправлена анимация удара; меню и HUD Starfall в 1.16.5 и 1.8.9", "Fixed the swing animation; Starfall menu and HUD on 1.16.5 and 1.8.9"]]],
  ["Starfall 1.0.8", [["Starfall для 1.16.5 и 1.8.9, пиксельная косметика из вокселей", "Starfall for 1.16.5 and 1.8.9, voxel pixel-art cosmetics"]]],
];
function renderNews() {
  $("#news-list").innerHTML = NEWS.map(([title, items]) =>
    `<h4>${esc(LANG !== "ru" ? title.replace("лаунчер", "launcher").replace("Лаунчер", "Launcher") : title)}</h4><ul>${items.map(t => `<li>${esc(LANG === "ru" ? t[0] : extraTranslation(t[1]))}</li>`).join("")}</ul>`).join("");
}

async function loadBuilds() {
  try { BUILDS = await api("builds.list") || []; } catch (e) { fail(e); BUILDS = []; }
  syncBuildPicker();
}

/** Keeps the Play tab's build list in step with BUILDS (new or deleted builds show up right away). */
function syncBuildPicker() {
  const pb = $("#pick-build");
  const keep = pb.value || S.MainBuild;
  pb.innerHTML = BUILDS.length
    ? sortedBuilds().map(b => `<option value="${esc(b.id)}">${starredBuilds.has(b.id) ? "★ " : ""}${esc(b.name)} · ${esc(b.minecraft)} ${esc(b.loader)}</option>`).join("")
    : `<option value="">${esc(T("Нет сборок"))}</option>`;
  const pick = BUILDS.find(b => b.id === keep) || BUILDS.find(b => b.isMain) || BUILDS[0];
  if (pick) pb.value = pick.id;
  updateBuildActions();
}

function updateBuildActions() {
  const id = $("#pick-build").value;
  const favorite = $("#play-favorite");
  const pinned = starredBuilds.has(id);
  const label = T(pinned ? "Убрать из избранного" : "Добавить в избранное");
  favorite.textContent = pinned ? "★" : "☆";
  favorite.title = label;
  favorite.setAttribute("aria-label", label);
  favorite.setAttribute("aria-pressed", String(pinned));
  for (const name of ["#play-favorite", "#play-folder", "#play-logs"]) $(name).disabled = !id;
}

$("#play-favorite").onclick = () => setBuildFavorite($("#pick-build").value);
for (const [button, method] of [["#play-folder","builds.open"], ["#play-logs","support.logs"]]) {
  $(button).onclick = () => {
    const id = $("#pick-build").value;
    if (id) api(method, {id}).catch(fail);
  };
}

async function refreshPlay() {
  try { INFO = await api("play.info"); } catch (e) { fail(e); }
  const pb = $("#pick-build"), pv = $("#pick-version");
  syncBuildPicker();
  const cur = BUILDS.find(b => b.id === pb.value);
  const rel = (INFO.releases || []).filter(r => !cur || r.minecraft === cur.minecraft);
  pv.innerHTML = `<option value="latest">${esc(T("Последняя"))}${rel[0] ? " (" + esc(rel[0].version) + ")" : ""}</option>` +
    rel.map(r => `<option value="${esc(r.version)}">${esc(r.version)} · MC ${esc(r.minecraft)}</option>`).join("");
  pv.value = rel.some(r => r.version === S.StarfallVersion) ? S.StarfallVersion : "latest";
  pv.disabled = !cur || !cur.starfall;
  updatePlayButton();
}

function updatePlayButton() {
  const b = BUILDS.find(x => x.id === $("#pick-build").value);
  const btn = $("#play");
  if (INFO.running) {
    $("#play-label").textContent = T("ИГРА ЗАПУЩЕНА");
    btn.classList.add("busy");
  } else if (!btn.dataset.launching) {
    $("#play-label").textContent = T("ИГРАТЬ");
    btn.classList.remove("busy");
  }
  const st = $("#play-status");
  if (!ACC.active) st.textContent = T("Сначала войдите в аккаунт");
  else if (b) st.textContent = b.starfall ? `Starfall ${b.starfall} · ${b.mods} ${T("модов")}` : T("Starfall не установлен");
  else st.textContent = "";
}

$("#pick-build").onchange = async () => {
  const id = $("#pick-build").value;
  if (!id) return;
  updateBuildActions();
  await api("builds.setMain", { id }).catch(fail);
  S.MainBuild = id;
  BUILDS.forEach(b => b.isMain = b.id === id);
  refreshPlay();
};
$("#pick-version").onchange = () => saveSettings({ StarfallVersion: $("#pick-version").value });

const updatingBuilds = new Set();
$("#play").onclick = async () => {
  const id = $("#pick-build").value;
  if (!id) { toast(T("Сначала создайте сборку"), true); return showTab("builds"); }
  if (updatingBuilds.has(id)) { toast(T("Дождись обновления клиента."), true); return; }
  if (!ACC.active) return openAccounts();
  const btn = $("#play");
  btn.dataset.launching = "1";
  btn.classList.add("busy");
  $("#play-label").textContent = T("ЗАПУСК...");
  try {
    const installed = await api("play.launch", { id });
    INFO.running = true;
    toast(T("Игра запускается…") + (installed ? " Starfall " + installed : ""));
  } catch (e) { fail(e); }
  delete btn.dataset.launching;
  updatePlayButton();
};

function onGame(m) {
  if (m.state === "running") INFO.running = true;
  if (m.state === "exited") {
    INFO.running = false;
    if (m.code !== 0) {
      const t = document.createElement("div");
      t.className = "toast err";
      t.innerHTML = `${esc(T("Игра закрылась с ошибкой (код"))} ${esc(m.code)}). <button class="link">${esc(T("Открыть логи"))}</button>`;
      $("button", t).onclick = () => api("builds.logs", { id: m.id });
      $("#toasts").appendChild(t);
      setTimeout(() => t.remove(), 15000);
    }
  }
  updatePlayButton();
}

/* ================================================================ accounts */
let ACC = { accounts: [], active: null };
async function loadAccounts() {
  try { ACC = await api("accounts.list"); } catch (e) { fail(e); }
  renderAccountCard();
}
function renderAccountCard() {
  const a = ACC.accounts.find(x => x.uuid === ACC.active);
  $("#acc-avatar").outerHTML = a ? avatar(a.name).replace('class="avatar"', 'class="avatar" id="acc-avatar"') : `<div class="avatar" id="acc-avatar" style="background:var(--line)">?</div>`;
  $("#acc-name").textContent = a ? a.name : T("Войти");
  $("#acc-type").textContent = a ? (a.type === "msa" ? T("Аккаунт Microsoft") : T("Офлайн")) : T("Аккаунты");
  refreshAdmin();
  if (currentTab === "play") updatePlayButton();
  if (currentTab === "skin") { SKIN.picked = null; SKIN.loaded = false; renderSkinPage(); }
}
$("#account").onclick = () => openAccounts();
function openAccounts() {
  const list = ACC.accounts.map(a => `
    <div class="accrow ${a.uuid === ACC.active ? "sel" : ""}" data-u="${esc(a.uuid)}">${avatar(a.name)}
      <div><div class="bname">${esc(a.name)}</div><div class="bmeta">${esc(a.type === "msa" ? T("Аккаунт Microsoft") : T("Офлайн"))}</div></div>
      <button class="btn small danger x">✕</button></div>`).join("");
  modal(`<h2>${esc(T("Аккаунты"))}</h2>
    <div class="acclist">${list || `<div class="hint">${esc(T("Нет аккаунтов"))}</div>`}</div>
    <button class="btn ms" id="acc-ms" style="width:100%"><svg width="12" height="12" viewBox="0 0 2 2" style="margin-right:8px;vertical-align:-1px"><rect width=".95" height=".95" fill="#f25022"/><rect x="1.05" width=".95" height=".95" fill="#7fba00"/><rect y="1.05" width=".95" height=".95" fill="#00a4ef"/><rect x="1.05" y="1.05" width=".95" height=".95" fill="#ffb900"/></svg>${esc(T("Войти через Microsoft"))}</button>
    ${ACC.accounts.some(a => a.uuid === ACC.active) ? `<button class="btn" id="acc-skin" style="width:100%;margin-top:8px">${esc(T("Сменить скин"))}</button>` : ""}
    <div class="section-title" style="margin-top:16px">${esc(T("Офлайн-аккаунт"))}</div>
    <div class="row gap"><input id="acc-off" maxlength="16" placeholder="${esc(T("Ник для офлайн-игры"))}" style="flex:1;min-width:0"><button class="btn" id="acc-off-add">${esc(T("Добавить"))}</button></div>
    <div class="hint">${esc(T("Офлайн-аккаунт работает в одиночной игре и на серверах без лицензии."))}</div>
    <div class="foot"><button class="btn" id="acc-close">${esc(T("Закрыть"))}</button></div>`);
  $("#acc-close").onclick = closeModal;
  if ($("#acc-skin")) $("#acc-skin").onclick = () => { closeModal(); showTab("skin"); };
  $$(".accrow").forEach(r => {
    r.onclick = async e => {
      if (e.target.closest(".x")) {
        ACC = await api("accounts.remove", { uuid: r.dataset.u }).catch(err => (fail(err), ACC));
      } else {
        ACC = await api("accounts.select", { uuid: r.dataset.u }).catch(err => (fail(err), ACC));
      }
      renderAccountCard(); openAccounts();
    };
  });
  $("#acc-ms").onclick = async () => {
    toast(T("Окно входа Microsoft открыто…"));
    try {
      ACC = await api("accounts.loginMicrosoft");
      renderAccountCard();
      const a = ACC.accounts.find(x => x.uuid === ACC.active);
      toast(T("Вход выполнен:") + " " + (a ? a.name : ""));
      closeModal();
    } catch (e) { fail(e); }
  };
  const addOff = async () => {
    try { ACC = await api("accounts.addOffline", { name: $("#acc-off").value }); renderAccountCard(); openAccounts(); } catch (e) { fail(e); }
  };
  $("#acc-off-add").onclick = addOff;
  $("#acc-off").onkeydown = e => { if (e.key === "Enter") addOff(); };
}

/* ================================================================ admins and bans */
let ADMIN = { role: null, canOp: false, ban: null };
let banShown = "";
async function refreshAdmin() {
  try { onAdmin(await api("admin.me")); } catch { onAdmin({ role: null }); }
}
function onAdmin(m) {
  ADMIN = { role: m.role || null, canOp: !!m.canOp, ban: m.ban || null };
  $("#admin-open").classList.toggle("hidden", !ADMIN.role);
  if (!ADMIN.role && $("#modal-box").classList.contains("admin-box")) closeModal();
  const key = ADMIN.ban ? ACC.active + ADMIN.ban.until + ADMIN.ban.reason : "";
  if (key && key !== banShown) showBan(ADMIN.ban);
  banShown = key;
}
const banTerm = until => until ? T("до") + " " + new Date(until).toLocaleString([], { day: "numeric", month: "long", year: "numeric", hour: "2-digit", minute: "2-digit" }) : T("навсегда");
function showBan(ban) {
  modal(`<h2>${esc(T("Этот аккаунт забанен в Starfall"))}</h2>
    <div style="color:var(--sub);line-height:1.6">${esc(T("Срок"))}: ${esc(banTerm(ban.until))}${ban.reason ? `<br>${esc(T("Причина"))}: ${esc(ban.reason)}` : ""}<br>${esc(T("Запуск игры и чат для него закрыты."))}</div>
    <div class="foot"><button class="btn" id="ban-ok">${esc(T("Понятно"))}</button></div>`);
  $("#ban-ok").onclick = closeModal;
}
$("#admin-open").onclick = () => openAdmin();
async function openAdmin() {
  let p;
  try { p = await api("admin.panel"); } catch (e) { return fail(e); }
  let loading = true;
  const isOpen = () => $("#modal-box").classList.contains("admin-box") && !$("#modal").classList.contains("hidden");
  const draw = () => {
    // what the user is typing survives a redraw
    const kept = Object.fromEntries($$("#modal-box.admin-box [data-keep]").map(x => [x.id, x.type === "checkbox" ? x.checked : x.value]));
    const focus = document.activeElement?.id;
    const person = (name, meta, button) => `<div class="accrow">${avatar(name)}<div><div class="bname">${esc(name)}</div><div class="bmeta">${esc(meta)}</div></div>${button}</div>`;
    modal(`<div class="admin-head"><h2>${esc(T("Админ"))}</h2><span class="bmeta" role="status">${esc(loading ? T("Обновляю…") : p.synced ? "" : T("Нет связи, показано последнее известное"))}</span></div>
      <div class="admin-stats">
        <div class="admin-stat"><b>${p.online.length}</b><span>${esc(T("в сети сейчас"))}</span></div>
        <div class="admin-stat"><b>${+p.seen}</b><span>${esc(T("всего видели"))}</span></div>
        <div class="admin-stat"><b>${p.downloads >= 0 ? +p.downloads : "?"}</b><span>${esc(T("скачали установщик"))}</span></div>
      </div>
      <div class="hint">${esc(T("Считаются все, у кого включён чат Starfall: лаунчер с 1.8.0.0 и клиент с 1.5.0.0, любая версия. «Всего видели» растёт, пока открыт лаунчер у кого-то из админов."))}</div>
      ${p.online.length ? `<div class="admin-online">${p.online.map(n => `<button class="chip" data-nick="${esc(n)}" title="${esc(T("Вписать в бан"))}">${esc(n)}</button>`).join("")}</div>` : ""}
      <div class="section-title">${esc(T("Админы"))}</div>
      ${p.canOp ? `<div class="admin-form"><input id="ad-op" data-keep maxlength="16" placeholder="${esc(T("Ник с лицензией"))}"><button class="btn" id="ad-op-go">${esc(T("Выдать опку"))}</button></div>
        ${p.role === "owner" ? `<label class="admin-check"><input type="checkbox" id="ad-canop" data-keep>${esc(T("Он тоже сможет выдавать опку другим"))}</label>` : ""}` : ""}
      ${p.root ? `<div class="admin-form"><input id="ad-own" data-keep maxlength="16" placeholder="${esc(T("Ник нового владельца"))}"><button class="btn" id="ad-own-go">${esc(T("Сделать владельцем"))}</button></div>
        <div class="hint">${esc(T("Владелец может всё то же, что и ты, кроме добавления владельцев. Снять владельца нельзя никому, даже тебе: уйти с поста он может только сам."))}</div>` : ""}
      <div class="acclist">${p.admins.map(a => person(a.name, a.owner ? T("Владелец") : T("Выдал") + " " + a.by + (a.canOp ? ". " + T("Может выдавать опку") : ""),
        a.self ? `<button class="btn small danger x" id="ad-retire">${esc(T("Уйти с поста"))}</button>` : a.owner || !a.mine || !p.canOp ? "" : `<button class="btn small danger x" data-deop="${esc(a.uuid)}">${esc(T("Забрать"))}</button>`)).join("")}</div>
      <div class="section-title">${esc(T("Баны"))}</div>
      <div class="admin-form"><input id="ad-ban" data-keep maxlength="16" placeholder="${esc(T("Ник"))}"><input id="ad-why" data-keep maxlength="120" placeholder="${esc(T("Причина"))}">
        <select id="ad-term" data-keep aria-label="${esc(T("Срок"))}">${[[0, "Навсегда"], [1, "1 час"], [24, "1 день"], [168, "7 дней"], [720, "30 дней"]].map(([h, n]) => `<option value="${h}">${esc(T(n))}</option>`).join("")}</select>
        <button class="btn" id="ad-ban-go">${esc(T("Забанить"))}</button></div>
      <div class="hint">${esc(T("Бан закрывает запуск игры и чат в этом лаунчере. Он действует на ник и на лицензию с этим ником."))}</div>
      <div class="acclist">${p.bans.map(b => person(b.name, [banTerm(b.until), b.reason, T("Выдал") + " " + b.by].filter(Boolean).join(". "),
        b.mine ? `<button class="btn small x" data-unban="${esc(b.key)}">${esc(T("Разбанить"))}</button>` : "")).join("") || `<div class="hint">${esc(T("Никто не забанен"))}</div>`}</div>
      <div class="foot"><button class="btn" id="ad-close">${esc(T("Закрыть"))}</button></div>`);
    $("#modal-box").classList.add("admin-box");
    for (const [id, v] of Object.entries(kept)) { const x = $("#" + id); if (x) x.type === "checkbox" ? x.checked = v : x.value = v; }
    if (focus && focus.startsWith("ad-")) $("#" + focus)?.focus();
    const run = async (method, args, done, clear = []) => {
      const box = $("#modal-box");
      if (box.classList.contains("busy")) return;
      box.classList.add("busy");
      try {
        p = await api(method, args);
        if (!p.admins) { onAdmin(p); toast(T(done)); return; } // no rights any more: the panel closes
        clear.forEach(id => { const x = $("#" + id); if (x) x.value = ""; });
        toast(T(done));
        if (isOpen()) draw();
      } catch (e) { fail(e); }
      box.classList.remove("busy");
    };
    const op = () => run("admin.op", { name: $("#ad-op").value, canOp: !!$("#ad-canop")?.checked }, "Опка выдана", ["ad-op"]);
    const ban = () => run("admin.ban", { name: $("#ad-ban").value, reason: $("#ad-why").value, hours: +$("#ad-term").value }, "Игрок забанен", ["ad-ban", "ad-why"]);
    if ($("#ad-op-go")) { $("#ad-op-go").onclick = op; $("#ad-op").onkeydown = e => { if (e.key === "Enter") op(); }; }
    $("#ad-ban-go").onclick = ban;
    $$("[data-deop]").forEach(b => b.onclick = () => run("admin.deop", { uuid: b.dataset.deop }, "Опка снята"));
    $$("[data-unban]").forEach(b => b.onclick = () => run("admin.unban", { key: b.dataset.unban }, "Бан снят"));
    if ($("#ad-retire")) $("#ad-retire").onclick = () => {
      const btn = $("#ad-retire");
      if (!btn.dataset.sure) {
        btn.dataset.sure = "1";
        btn.textContent = T("Точно? Вернуть может только первый владелец");
        setTimeout(() => { if (btn.isConnected) { delete btn.dataset.sure; btn.textContent = T("Уйти с поста"); } }, 5000);
        return;
      }
      run("admin.retire", {}, "Ты больше не владелец");
    };
    $$("[data-nick]").forEach(b => b.onclick = () => { $("#ad-ban").value = b.dataset.nick; $("#ad-why").focus(); });
    if ($("#ad-own-go")) {
      // permanent: the first click only asks, the second one within 5 seconds does it
      const own = () => {
        const btn = $("#ad-own-go"), name = $("#ad-own").value.trim();
        if (!name) return;
        if (btn.dataset.sure !== name) {
          btn.dataset.sure = name;
          btn.textContent = T("Точно? Это навсегда");
          btn.classList.add("danger");
          setTimeout(() => { if (btn.isConnected) { delete btn.dataset.sure; btn.textContent = T("Сделать владельцем"); btn.classList.remove("danger"); } }, 5000);
          return;
        }
        run("admin.addOwner", { name }, "Теперь он владелец", ["ad-own"]);
      };
      $("#ad-own-go").onclick = own;
    }
    $("#ad-close").onclick = closeModal;
  };
  draw();
  try { const fresh = await api("admin.panel", { fresh: true }); if (!$("#modal-box").classList.contains("busy")) p = fresh; } catch (e) { if (isOpen()) fail(e); }
  loading = false;
  if (isOpen()) draw();
}

/** Face of a skin (base + hat layer) drawn from the texture with CSS, pixel-sharp. */
function skinFace(url, size = 72) {
  if (!url) return `<div class="skinface empty" style="width:${size}px;height:${size}px">?</div>`;
  const k = size / 8, u = esc(url);
  return `<div class="skinface" style="width:${size}px;height:${size}px;background:url('${u}') ${-40 * k}px ${-8 * k}px / ${64 * k}px auto no-repeat, url('${u}') ${-8 * k}px ${-8 * k}px / ${64 * k}px auto no-repeat"></div>`;
}

const HATS = ["Нет", "Цилиндр", "Корона", "Нимб", "Кошачьи ушки", "Ведьмина шляпа", "Рожки", "Новогодняя шапка",
  "Стеклянный шлем (Aero)", "Облачко (Dreamcore)", "Телевизор (Weirdcore)", "Лагающая голова (MC Weirdcore)", "Оленьи рога", "Панама «Израиль»"];
const WINGS = ["Нет", "Ангельские", "Демонические", "Бабочка", "Драконьи", "Ледяные", "Огненные",
  "Стеклянные (Aero)", "Облачные (Dreamcore)", "Помехи (Weirdcore)", "Пропавшая текстура", "Ёлочные с гирляндой", "Крылья «Средиземноморье»"];
const AURAS = ["Нет", "Сердца", "Пламя", "Магия", "Снежинки", "Звёзды", "Ноты", "Души", "Вишня",
  "Пузыри (Aero)", "Блёстки (Dreamcore)", "Пепел и помехи (Weirdcore)", "Лаг тела (MC Weirdcore)", "Фейерверк", "Аура «Маген Давид»"];

const COSMETIC_HEXAGRAM = ["...x...", "..x.x..", "xxxxxxx", ".x...x.", "xxxxxxx", "..x.x..", "...x..."];

/** Front view of a Minecraft skin (both layers) drawn pixel-sharp on a canvas; cape shown behind when given. */
function drawSkin(canvas, url, slim, capeUrl) {
  const g = canvas.getContext("2d");
  g.imageSmoothingEnabled = false;
  g.clearRect(0, 0, canvas.width, canvas.height);
  const k = Math.floor(Math.min(canvas.width / 16, canvas.height / 32));
  const ox = Math.floor((canvas.width - 16 * k) / 2), oy = Math.floor((canvas.height - 32 * k) / 2);
  const part = (img, sx, sy, sw, sh, dx, dy, mirror) => {
    if (mirror) {
      g.save(); g.translate(ox + (dx + sw) * k, oy + dy * k); g.scale(-1, 1);
      g.drawImage(img, sx, sy, sw, sh, 0, 0, sw * k, sh * k); g.restore();
    } else g.drawImage(img, sx, sy, sw, sh, ox + dx * k, oy + dy * k, sw * k, sh * k);
  };
  const body = img => {
    const old = img.height < 64, aw = slim ? 3 : 4;
    part(img, 8, 8, 8, 8, 4, 0);                                      // head
    part(img, 20, 20, 8, 12, 4, 8);                                   // body
    part(img, 44, 20, aw, 12, 4 - aw, 8);                             // right arm
    old ? part(img, 44, 20, aw, 12, 12, 8, true) : part(img, 36, 52, aw, 12, 12, 8);
    part(img, 4, 20, 4, 12, 4, 20);                                   // right leg
    old ? part(img, 4, 20, 4, 12, 8, 20, true) : part(img, 20, 52, 4, 12, 8, 20);
    part(img, 40, 8, 8, 8, 4, 0);                                     // hat layer
    if (!old) {
      part(img, 20, 36, 8, 12, 4, 8);
      part(img, 44, 36, aw, 12, 4 - aw, 8);
      part(img, 52, 52, aw, 12, 12, 8);
      part(img, 4, 36, 4, 12, 4, 20);
      part(img, 4, 52, 4, 12, 8, 20);
    }
  };
  const load = src => new Promise(res => { if (!src) return res(null); const i = new Image(); i.onload = () => res(i); i.onerror = () => res(null); i.src = src; });
  Promise.all([load(url), load(capeUrl)]).then(([img, cape]) => {
    if (cape) { g.globalAlpha = .9; part(cape, 1, 1, 10, 16, 3, 8); g.globalAlpha = 1; }
    if (img) body(img);
    else {
      g.fillStyle = "rgba(255,255,255,.08)";
      [[4, 0, 8, 8], [4, 8, 8, 12], [0, 8, 4, 12], [12, 8, 4, 12], [4, 20, 4, 12], [8, 20, 4, 12]].forEach(([x, y, w, h]) => g.fillRect(ox + x * k, oy + y * k, w * k, h * k));
    }
  });
}

/* ---- wings: the same procedural sprites and colours as the game (CosmeticsFeature.java) ---- */
const WING_SPRITES = {};
const wingKind = st => st === 2 || st === 4 ? 1 : st === 3 ? 2 : st === 8 ? 3 : st === 10 ? 4 : 0;
function noise3(x, y, z) {
  let h = (Math.imul(x, 374761393) + Math.imul(y, 668265263) + Math.imul(z, 1274126177)) | 0;
  h = Math.imul(h ^ (h >>> 13), 1274126177);
  return ((h ^ (h >>> 16)) & 0xFFFFFF) / 16777216;
}
function wingSprite(kind) {
  if (WING_SPRITES[kind]) return WING_SPRITES[kind];
  const w = kind === 2 || kind === 3 ? 22 : kind === 4 ? 20 : 24, h = kind === 3 || kind === 4 ? 19 : kind === 1 ? 22 : 23;
  const g = Array.from({ length: h }, () => Array(w).fill("."));
  if (kind === 0) {
    for (let x = 0; x < w; x++) {
      const f = x / (w - 1), top = Math.round(9 - 9 * Math.sin(f * Math.PI / 2)), scallop = Math.abs(Math.sin(Math.PI * (x + .5) / 4)), base = 17 - 3 * f;
      const bottom = Math.min(h - 1, Math.round(base + 3 * scallop * (.4 + .6 * f)));
      for (let y = top; y <= bottom; y++) {
        const depth = y - top;
        let ch = depth === 0 ? "h" : depth <= 2 ? "a" : y < base - 1 ? "b" : "c";
        if (ch === "c" && x % 4 === 0) ch = "e";
        if (ch === "b" && depth === 3 && x % 3 === 1) ch = "e";
        g[y][x] = ch;
      }
    }
  } else if (kind === 1) {
    const tips = [[23, 0], [21, 11], [15, 18], [7, 21]], ry = 6;
    const ang = tips.map(([x, y]) => Math.atan2(y - ry, x)), len = tips.map(([x, y]) => Math.hypot(x, y - ry));
    for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) {
      const dx = x + .5, dy = y + .5 - ry, r = Math.hypot(dx, dy), th = Math.atan2(dy, dx);
      if (th < ang[0] - .06 || th > ang[3] + .06) continue;
      let i = 0; while (i < 2 && th > ang[i + 1]) i++;
      const u = Math.max(0, Math.min(1, (th - ang[i]) / (ang[i + 1] - ang[i])));
      const lim = (len[i] + (len[i + 1] - len[i]) * u) * (1 - .28 * Math.sin(Math.PI * u));
      if (r > lim + .3) continue;
      let ch = r < 5 ? "a" : "b";
      for (const [tx, ty] of tips) { const bx = tx, by = ty - ry, k = Math.max(0, Math.min(1, (dx * bx + dy * by) / (bx * bx + by * by))); if (Math.hypot(dx - bx * k, dy - by * k) < .62) ch = "x"; }
      g[y][x] = ch;
    }
  } else if (kind === 2) {
    for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) {
      const px = x + .5, py = y + .5;
      const up = ((px - 11) / 10.5) ** 2 + ((py - 7.5) / 7.2) ** 2 <= 1, low = ((px - 8) / 7) ** 2 + ((py - 16.5) / 5.5) ** 2 <= 1;
      if (!up && !low) continue;
      const r = Math.hypot(px, py - 11);
      let ch = r < 6 ? "a" : r < 12 ? "b" : "c";
      const th = Math.atan2(py - 11, px);
      for (const va of [-.62, -.25, .18, .62]) if (Math.abs(th - va) * r < .45 && r > 2) ch = "e";
      const s1 = Math.hypot(px - 14, py - 6.5), s2 = Math.hypot(px - 9, py - 17);
      if (s1 < 2.4 || s2 < 1.8) ch = "d";
      if (s1 < 1.1 || s2 < .8) ch = "f";
      g[y][x] = ch;
    }
  } else if (kind === 3) {
    const puffs = [[4, 11, 4.5], [9, 7, 5.5], [15, 6.5, 5], [19.5, 9.5, 3], [12, 12.5, 5], [6, 14, 4], [16, 13, 3.5]];
    for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) {
      const px = x + .5, py = y + .5;
      for (const [cx, cy, cr] of puffs) {
        if (Math.hypot(px - cx, py - cy) > cr) continue;
        const rel = (py - cy) / cr, ch = rel < -.35 ? "h" : rel > .45 ? "a" : "b";
        if (g[y][x] === "." || ch === "h") g[y][x] = ch;
      }
    }
    for (const [x, y] of [[8, 4], [15, 3], [12, 10], [5, 12], [18, 9], [10, 15]]) if (g[y][x] !== ".") g[y][x] = "d";
  } else {
    for (let x = 0; x < w; x++) { const top = 7 - Math.floor(x / 3), bottom = 17 - Math.floor(x / 5); for (let y = Math.max(0, top); y <= Math.min(h - 1, bottom); y++) g[y][x] = (Math.floor(x / 2) + Math.floor(y / 2)) % 2 === 0 ? "m" : "k"; }
  }
  const out = g.map(r => r.slice());
  for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) {
    if (g[y][x] === "." || g[y][x] === "x") continue;
    const edge = y === 0 || y === h - 1 || x === w - 1 || g[y - 1][x] === "." || g[y + 1][x] === "." || g[y][x + 1] === "." || (x > 0 && g[y][x - 1] === ".");
    if (edge && kind !== 4) out[y][x] = "o";
  }
  return (WING_SPRITES[kind] = out);
}
const argb = c => `rgba(${c >>> 16 & 255},${c >>> 8 & 255},${c & 255},${((c >>> 24) / 255).toFixed(3)})`;
const lerpC = (a, b, f) => {
  const m = (sh) => Math.round(((a >>> sh) & 255) + (((b >>> sh) & 255) - ((a >>> sh) & 255)) * f);
  return ((m(24) << 24) | (m(16) << 16) | (m(8) << 8) | m(0)) >>> 0;
};
const hsvC = (h, s, v) => { const i = Math.floor(h * 6), f = h * 6 - i, p = v * (1 - s), q = v * (1 - f * s), t = v * (1 - (1 - f) * s);
  const [r, g, b] = [[v, t, p], [q, v, p], [p, v, t], [p, q, v], [t, p, v], [v, p, q]][((i % 6) + 6) % 6];
  return (0xFF000000 | Math.round(r * 255) << 16 | Math.round(g * 255) << 8 | Math.round(b * 255)) >>> 0; };
function wingGlows(st, ch, x, y, t) {
  switch (st) {
    case 5: return ((x * 7 + y * 13 + Math.floor(t * 3)) % 23) === 0;
    case 6: case 9: return true;
    case 7: return Math.abs(x - ((t * 10) % 44 - 10) + y * .4) < 1.2;
    case 8: return ch === "d";
    case 10: return ch === "m";
    case 11: return ch !== "o" && ch !== "h" && noise3(x, y, 7) > .9;
  }
  return false;
}
function wingCol(st, ch, x, y, t) {
  switch (st) {
    case 1: return ({ o: 0xFF9AA6CC, h: 0xFFFFFFFF, a: 0xFFEDF1FB, b: 0xFFF7F9FF, e: 0xFFB4C0DE })[ch] ?? ((x & 1) === 0 ? 0xFFE3E9F7 : 0xFFDAE2F3);
    case 2: return ch === "o" ? 0xFF2A060A : ch === "x" ? 0xFF3A0C12 : ch === "a" ? 0xFF4A0E16 : lerpC(0xFF6E1420, 0xFF8E1C2A, .5 + .5 * Math.sin(t * 2.5 + x * .35));
    case 3: if (ch === "o") return 0xFF16161E; if (ch === "e") return 0xFF26262E; if (ch === "d") return 0xFF101014; if (ch === "f") return 0xFFFFFFFF;
      { const base = t * .06 + (ch === "a" ? 0 : ch === "b" ? .08 : .16) + y * .01; return hsvC(((base % 1) + 1) % 1, .75, ch === "a" ? .85 : 1); }
    case 4: return ch === "o" ? 0xFF140A24 : ch === "x" ? 0xFFCDBDEB : ch === "a" ? 0xFF2E1748 : (x + y) % 3 === 0 ? lerpC(0xFF5E2E8C, 0xFF7A44B0, .5 + .5 * Math.sin(t * 2 + x * .5)) : 0xFF51267A;
    case 5: if (wingGlows(5, ch, x, y, t) && ch !== "o") return 0xF0FFFFFF;
      return ({ o: 0xE070C8F0, h: 0xF0FFFFFF, a: 0xC8A8E8FF, b: 0xB8C8F4FF, e: 0xD090D8F8 })[ch] ?? 0xA8E8FCFF;
    case 7: if (wingGlows(7, ch, x, y, t)) return 0xE8FFFFFF;
      return ({ o: 0xE02A8FD8, h: 0xF0FFFFFF, a: 0xB040B0F0, b: 0x9060C8FF, e: 0xC0FFFFFF })[ch] ?? 0x80A0E8FF;
    case 8: if (ch === "d") return Math.sin(t * 4 + x * 1.7 + y) > .2 ? 0xFFFFF1A8 : 0xFFF6F8FF;
      return ({ o: 0xFFDCE4F6, h: 0xFFFFFFFF, b: 0xFFF6F8FF })[ch] ?? hsvC((.55 + .15 * Math.sin(t * .5 + x * .1)) % 1, .18, 1);
    case 9: { if (ch === "o") return 0xFF0C0C0C;
      const frame = Math.floor(t * 14), v = 40 + Math.floor(noise3(x, y, frame) * 200), gl = noise3(y, Math.floor(frame / 3), 5);
      if (gl > .88) return gl > .94 ? (0xFF000000 | Math.min(255, v + 60) << 16 | Math.floor(v / 3) << 8 | Math.floor(v / 3)) >>> 0 : (0xFF000000 | Math.floor(v / 3) << 16 | Math.min(255, v + 40) << 8 | Math.min(255, v + 60)) >>> 0;
      return (0xFF000000 | v << 16 | v << 8 | v) >>> 0; }
    case 10: { const grass = (t % 7) < 1.1; return ch === "m" ? (grass ? 0xFF5C963C : 0xFFF800DC) : (grass ? 0xFF765438 : 0xFF000000); }
    case 11: if (wingGlows(11, ch, x, y, t)) { const bulbs = [0xFFFF3B3B, 0xFF3BFF6A, 0xFFFFD93B, 0xFF4D7DFF], k = Math.floor(t * 2 + noise3(x, y, 3) * 4) & 3; return (Math.floor(t * 3 + x) & 1) === 0 ? bulbs[k] : lerpC(0xFF000000, bulbs[k], .45); }
      return ({ o: 0xFF0B2E1A, h: 0xFFF4F8FF, a: 0xFF14532D, b: 0xFF166534, e: 0xFF0F3F22 })[ch] ?? 0xFF1B7A3E;
    case 12: return ({o:0xFF2656A4, h:0xFFFFFFFF, a:0xFFE5F3FF, b:0xFFFAFDFF, e:0xFF3270CD})[ch] ?? 0xFF75A7E8;
    default: if (ch === "o") return 0xFFB02008; if (ch === "h") return 0xFFFFF0A0; if (ch === "e") return 0xFFE05A10;
      { const f = Math.sin(t * 9 + x * 1.3 + y * .9) * .5 + .5;
        return lerpC(ch === "a" ? 0xFFFF4A10 : ch === "b" ? 0xFFFF8A20 : 0xFFFFC030, ch === "a" ? 0xFFFF7A18 : ch === "b" ? 0xFFFFC040 : 0xFFFFF0A0, f); }
  }
}

/* ---- hats: the same boxes as the game (CosmeticsFeature.hat), in head space: x/z -4..4, y -8..0 (y down, front -z) ---- */
function hatBoxes(hat, t, B) {
  const ring = (half, y, h, c, alt) => {
    for (let i = -half; i < half; i++) { const cc = (i & 1) === 0 ? c : alt; B(i, y, -half, i + 1, y + h, -half + 1, cc); B(i, y, half - 1, i + 1, y + h, half, cc); }
    for (let i = -half + 1; i < half - 1; i++) { const cc = (i & 1) === 0 ? alt : c; B(-half, y, i, -half + 1, y + h, i + 1, cc); B(half - 1, y, i, half, y + h, i + 1, cc); }
  };
  const vox = (x, y, z, c) => B(x, y, z, x + 1, y + 1, z + 1, c);
  switch (hat) {
    case 1: B(-6, -9, -6, 6, -8, 6, 0xFF101014); B(-4, -16, -4, 4, -9, 4, 0xFF1A1A20); B(-4, -16, -4, -3, -10, -3.9, 0xFF3A3A46);
      B(-4.05, -11, -4.05, 4.05, -9, 4.05, 0xFFB3243A); B(-1, -11, -4.3, 1, -9, -4.05, 0xFFF2C230); B(-.4, -10.4, -4.4, .4, -9.6, -4.3, 0xFF7A5A10); break;
    case 2: { ring(5, -10, 2, 0xFFF2C230, 0xFFC8961C);
      for (const sx of [-4, -2, 0, 2, 4]) { const x = sx - .5; B(x, -12, -5, x + 1, -10, -4, 0xFFF2C230); B(x, -12, 4, x + 1, -10, 5, 0xFFF2C230); B(-5, -12, x, -4, -10, x + 1, 0xFFF2C230); B(4, -12, x, 5, -10, x + 1, 0xFFF2C230); }
      B(-.5, -13, -5.1, .5, -12, -4.1, 0xFFE0304A, 1); B(-.5, -13, 4.1, .5, -12, 5.1, 0xFF3060E0, 1); B(-5.1, -13, -.5, -4.1, -12, .5, 0xFF30C060, 1); B(4.1, -13, -.5, 5.1, -12, .5, 0xFFB040E0, 1);
      B(-1, -10.8, -5.2, 1, -9.2, -5, 0xFFE0304A, 1); break; }
    case 3: { const y = -12 + Math.round(Math.sin(t * 2) * 2) / 2;
      for (let x = -5; x <= 5; x++) for (let z = -5; z <= 5; z++) { const d = Math.hypot(x, z); if (d < 4.4 || d > 5.4) continue;
        B(x - .5, y, z - .5, x + .5, y + .7, z + .5, ((x + z + Math.floor(t * 4)) & 3) === 0 ? 0xFFFFFFFF : 0xFFFFE680, 1); } break; }
    case 4: B(-4, -9, -1, -1, -8, 0, 0xFF2A2A30); B(-4, -10, -1, -2, -9, 0, 0xFF2A2A30); B(-4, -11, -1, -3, -10, 0, 0xFF2A2A30); B(-3.6, -9.8, -1.15, -2.4, -8.2, -1, 0xFFF29BB5);
      B(1, -9, -1, 4, -8, 0, 0xFF2A2A30); B(2, -10, -1, 4, -9, 0, 0xFF2A2A30); B(3, -11, -1, 4, -10, 0, 0xFF2A2A30); B(2.4, -9.8, -1.15, 3.6, -8.2, -1, 0xFFF29BB5); break;
    case 5: { B(-7, -9, -7, 7, -8, 7, 0xFF2E1B45); let size = 5, y = -9, lean = 0;
      for (let i = 0; i < 6; i++) { B(-size, y - 2, -size + lean, size, y, size + lean, i === 0 ? 0xFF7B3FB8 : 0xFF4A2B70); y -= 2; lean += .7; size = Math.max(1, size - 1); }
      B(-.5, -10.8, -5.3, .5, -9.2, -5.05, 0xFFFFE680, 1); B(-1.2, -10.3, -5.3, 1.2, -9.7, -5.05, 0xFFFFE680, 1); break; }
    case 6: for (const sd of [-1, 1]) { const x = sd * 3, c = [0xFF6A0C0C, 0xFF8A1010, 0xFFA01818, 0xFFD8C8B0];
        vox(x - .5, -9, -.5, c[0]); vox(x - .5 + sd, -10, -.5, c[1]); vox(x - .5 + sd * 1.5, -11, -.5, c[2]); B(x - .3 + sd * 1.6, -12, -.3, x + .3 + sd * 1.6, -11, .3, c[3]); } break;
    case 7: { B(-4.6, -10, -4.6, 4.6, -8, 4.6, 0xFFF4F6FA); ring(5, -10, 2, 0xFFF4F6FA, 0xFFD6DCE6);
      let size = 4.2, y = -10, side = 0, back = 0;
      for (let i = 0; i < 5; i++) { B(-size + side, y - 1.6, -size + back, size + side, y, size + back, i % 2 === 0 ? 0xFFC8202E : 0xFF9A1622); y -= 1.6; back += .9; side += .35; size = Math.max(1, size - .75); }
      B(side - .9, y - .6, back + .2, side + .9, y + 1, back + 2.4, 0xFFC8202E); B(side - .7, y + .6, back + 2, side + .7, y + 2.2, back + 3.4, 0xFF9A1622); B(side - 1.3, y + 2, back + 2.6, side + 1.3, y + 4.4, back + 4.9, 0xFFF4F6FA); break; }
    case 8: { const gl = 0x3C8CD8FF; B(-5, -9.4, -5, 5, -9, 5, gl); B(-5, -9, -5.2, 5, .5, -4.9, gl); B(-5, -9, 4.9, 5, .5, 5.2, gl); B(-5.2, -9, -5, -4.9, .5, 5, gl); B(4.9, -9, -5, 5.2, .5, 5, gl);
      B(-5.25, .2, -5.25, 5.25, .9, 5.25, 0x80BFEFFF); const gx = -4.5 + ((t * 3) % 12); if (gx < 4) B(gx, -8.5, -5.3, gx + .8, -1, -5.21, 0xC8FFFFFF, 1); B(-3.5, -8.2, -5.3, -2.5, -7.2, -5.21, 0xE0FFFFFF, 1); break; }
    case 9: { const y0 = -11 + Math.sin(t * 1.5) * .4;
      B(-4.5, y0 - 1.5, -2.5, 4.5, y0, 2.5, 0xFFDCE4F6); B(-4.2, y0 - 2.5, -2.3, 4.2, y0 - .8, 2.3, 0xFFFFFFFF); B(-2.2, y0 - 4.2, -1.8, 1.8, y0 - 2, 1.8, 0xFFFFFFFF);
      B(.5, y0 - 3.6, -1.6, 3.8, y0 - 1.8, 1.6, 0xFFFFFFFF); B(-5.3, y0 - 2, -1.6, -3.6, y0 - .5, 1.6, 0xFFFFFFFF);
      if (Math.sin(t * 3) > -.2) { const sy = y0 - 5.5; B(3.2, sy - .25, -.25, 5.2, sy + .25, .25, 0xFFFFF1A8, 1); B(3.95, sy - 1, -.25, 4.45, sy + 1, .25, 0xFFFFF1A8, 1); } break; }
    case 10: { B(-5, -9, -4.6, 5, .4, 5, 0xFF6E6A62); B(-5.3, -9.3, -4.9, 5.3, -8.7, 5.3, 0xFF57534C); B(-1.6, -12.5, -.25, -1.1, -9.3, .25, 0xFF2A2A2A); B(1.1, -12, -.25, 1.6, -9.3, .25, 0xFF2A2A2A);
      B(-2.4, -13, -.3, -1.4, -12.4, .3, 0xFF9A9A9A); B(4.2, -3, -4.75, 4.8, -2.4, -4.6, 0xFFB8B0A0);
      const smile = (t % 9) > 7.6, frame = Math.floor(t * 14);
      for (let yy = 0; yy < 6; yy++) for (let xx = 0; xx < 7; xx++) {
        let col;
        if (smile) { const eye = yy === 1 && (xx === 2 || xx === 4), mouth = (yy === 3 && (xx === 1 || xx === 5)) || (yy === 4 && xx >= 2 && xx <= 4); col = eye || mouth ? 0xFF101010 : 0xFFD8DCD4; }
        else { const v = 40 + Math.floor(noise3(xx, yy, frame) * 200); col = (0xFF000000 | v << 16 | v << 8 | v) >>> 0; }
        B(-4.2 + xx * 1.1, -8.2 + yy * 1.05, -4.75, -3.1 + xx * 1.1, -7.15 + yy * 1.05, -4.62, col, 1);
      } break; }
    case 11: {
      const win = Math.floor(t / 60), start = 10 + noise3(win, 77, 5) * 40, dur = 1 + noise3(win, 78, 5), local = t - win * 60 - start;
      const eyeCyc = local / dur * 1.5;
      if (local >= 0 && local < dur) {
        B(-4.75, -8.75, -4.75, 4.75, .75, 4.75, 0xFF050505, 1);
        const c = 9.5 / 8, look = eyeCyc < .45 ? 0 : eyeCyc < .9 ? -1 : 1, closed = eyeCyc > 1.3;
        for (let y = 0; y < 8; y++) for (let x = 0; x < 8; x++) {
          const dx = x + .5 - 4, dy = y + .5 - 4;
          if (dx * dx / 14 + dy * dy / 7 > 1) continue;
          let col;
          if (closed) col = Math.abs(dy) < .6 ? 0xFF6A1010 : 0xFF050505;
          else { const ix = dx - look, d2 = ix * ix + dy * dy; col = d2 <= .6 ? 0xFF000000 : d2 <= 2.6 ? 0xFF7A1410 : 0xFFF2F0EA; if (x === 4 + look && y === 2) col = 0xFFFFFFFF; }
          if (col === 0xFF050505) continue;
          B(-4.75 + x * c, -8.75 + y * c, -4.85, -4.75 + (x + 1) * c, -8.75 + (y + 1) * c, -4.76, col, 1, true);
        }
        break;
      }
      const cyc = t % 3.7; if (!(cyc < .45 || (cyc > 2.1 && cyc < 2.25))) break;
      const step = Math.floor(t * 12);
      for (let copy = 0; copy < 2; copy++) {
        if (copy === 1 && noise3(step, 7, 3) < .5) break;
        const jx = (noise3(step, 1 + copy, 9) - .5) * 3, jy = (noise3(step, 2 + copy, 9) - .5) * 2, jz = (noise3(step, 3 + copy, 9) - .5) * 2, a = copy === 0 ? 0xFF : 0x80;
        for (let i = 0; i < 2; i++) for (let j = 0; j < 2; j++) for (let k = 0; k < 2; k++) {
          const mg = (i + j + k) % 2 === 0, x0 = -4.75 + i * 4.75 + jx, y0 = -8.75 + j * 4.75 + jy, z0 = -4.75 + k * 4.75 + jz;
          B(x0, y0, z0, x0 + 4.75, y0 + 4.75, z0 + 4.75, ((a << 24) | (mg ? 0xF800DC : 0)) >>> 0, mg ? 1 : 0);
        }
      } break; }
    case 12: { for (const sd of [-1, 1]) {
        B(sd * 2.5 - .5, -10, -.5, sd * 2.5 + .5, -8, .5, 0xFF6B4628); B(sd * 3 - .5, -12, -.5, sd * 3 + .5, -10, .5, 0xFF845A34); B(sd * 3.6 - .5, -14, -.5, sd * 3.6 + .5, -12, .5, 0xFF845A34);
        B(sd * 4.1 - .4, -15.2, -.4, sd * 4.1 + .4, -14, .4, 0xFFB08A5C); B(sd * 4.2 - .5, -11.6, -.4, sd * 5.6 + .5 * sd, -10.8, .4, 0xFF845A34);
        B(sd * 5.6 - .4, -12.8, -.4, sd * 5.6 + .4, -11.6, .4, 0xFFB08A5C); B(sd * 2.2 - .4, -13.2, -.4, sd * 2.2 + .4, -12, .4, 0xFFB08A5C); }
      const sw = Math.sin(t * 4) * .4; B(-.7 + sw, -9.4, -5.4, .7 + sw, -8, -4.8, 0xFFF2C230); B(-.25 + sw, -8.2, -5.5, .25 + sw, -7.7, -5.2, 0xFF7A5A10); break; }
    case 13: {
      B(-5.65,-9,-5.65,5.65,-8,5.65,0xFFCEE4FA);
      B(-4.35,-12.5,-4.35,4.35,-8.9,4.35,0xFFF3FAFF);
      B(-4.42,-10,-4.42,4.42,-9.05,4.42,0xFF255BAE);
      COSMETIC_HEXAGRAM.forEach((row,y) => Array.from(row).forEach((cell,x) => {
        if (cell === "x") B((x-3.5)*.3,-12.3+y*.3,-4.47,(x-2.5)*.3,-12+y*.3,-4.34,0xFF255BAE);
      }));
      break;
    }
  }
}

/* ---- auras: the same voxel auras as the game (CosmeticsFeature.aura), in model root space: y down, body 0..12 ---- */
const AURA_SHAPES = {
  heart: [".x.x.", "xxxxx", "xxxxx", ".xxx.", "..x.."], spark: ["..x..", "..x..", "xxxxx", "..x..", "..x.."],
  small: [".x.", "xxx", ".x."], note: ["..xx", "..xx", "..x.", "..x.", "xxx.", "xxx."], flake: ["x.x.x", ".xxx.", "xx.xx", ".xxx.", "x.x.x"],
};
function auraBoxes(aura, t, B) {
  const A = (rgb, a) => ((Math.max(0, Math.min(255, Math.floor(a * 255))) << 24) | (rgb & 0xFFFFFF)) >>> 0;
  const shape = (rows, cx, cy, cz, ang, px, color, glow) => {
    const ux = -Math.sin(ang), uz = Math.cos(ang), h = rows.length, w = rows[0].length;
    for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) {
      if (rows[y][x] !== "x") continue;
      const ox = (x - w / 2) * px, oy = (y - h / 2) * px, bx = cx + ux * ox, bz = cz + uz * ox, by = cy + oy;
      B(bx, by, bz, bx + px, by + px, bz + px, color, glow);
    }
  };
  const checker = (x0, y0, z0, x1, y1, z1, alpha) => {
    x0 -= .5; y0 -= .5; z0 -= .5; x1 += .5; y1 += .5; z1 += .5;
    const nx = Math.max(1, Math.round((x1 - x0) / 4)), ny = Math.max(1, Math.round((y1 - y0) / 4)), nz = Math.max(1, Math.round((z1 - z0) / 4));
    const sx = (x1 - x0) / nx, sy = (y1 - y0) / ny, sz = (z1 - z0) / nz;
    for (let i = 0; i < nx; i++) for (let j = 0; j < ny; j++) for (let k = 0; k < nz; k++) {
      const m = (i + j + k) % 2 === 0;
      B(x0 + i * sx, y0 + j * sy, z0 + k * sz, x0 + (i + 1) * sx, y0 + (j + 1) * sy, z0 + (k + 1) * sz, ((alpha << 24) | (m ? 0xF800DC : 0)) >>> 0, m ? 1 : 0);
    }
  };
  if (aura === 12) {
    // random parts lag: an arm, a leg, both arms, an arm and a leg, sometimes the body; never the head or everything
    const patterns = [[1], [2], [3], [4], [1, 2], [3, 4], [1, 3], [2, 4], [1, 4], [0], [0, 1], [2, 3]];
    const boxes = [[-4, 0, -2, 4, 12, 2], [-8, 0, -2, -4, 12, 2], [4, 0, -2, 8, 12, 2], [-4, 12, -2, 0, 24, 2], [0, 12, -2, 4, 24, 2]];
    const win = Math.floor(t / 1.6);
    if (noise3(win, 41, 7) > .62) return;
    const start = noise3(win, 42, 7), dur = .2 + noise3(win, 43, 7) * .35, local = t - win * 1.6 - start;
    if (local < 0 || local > dur) return;
    const step = Math.floor(t * 12);
    for (const pi of patterns[Math.floor(noise3(win, 44, 7) * patterns.length) % patterns.length]) {
      const b = boxes[pi], jx = (noise3(step, pi, 21) - .5) * 3, jy = (noise3(step, pi, 22) - .5) * 2.5, jz = (noise3(step, pi, 23) - .5) * 2;
      checker(b[0] + jx, b[1] + jy, b[2] + jz, b[3] + jx, b[4] + jy, b[5] + jz, 0xFF);
      if (noise3(step, pi, 24) > .6) { const gx = jx + (noise3(step, pi, 25) - .5) * 4; checker(b[0] + gx, b[1] + jy, b[2] + jz, b[3] + gx, b[4] + jy, b[5] + jz, 0x70); }
    }
    return;
  }
  if (aura === 13) {
    for (let slot = 0; slot < 3; slot++) {
      const period = 1.7 + slot * .35, tt = t + slot * .9, cyc = Math.floor(tt / period), prog = (tt % period) / period;
      if (prog > .8) continue;
      const q = prog / .8, ang = noise3(cyc, slot, 31) * 6.2832, cx = Math.cos(ang) * 6, cz = Math.sin(ang) * 6, cy = -10 + noise3(cyc, slot, 32) * 10;
      const col = hsvC(noise3(cyc, slot, 33), .75, 1) & 0xFFFFFF, rad = 4.5 * Math.sqrt(q);
      for (let k = 0; k < 18; k++) {
        const fy = 1 - 2 * (k + .5) / 18, rr = Math.sqrt(1 - fy * fy), th = k * 2.39996;
        const px = cx + Math.cos(th) * rr * rad, py = cy + fy * rad + q * q * 3, pz = cz + Math.sin(th) * rr * rad;
        B(px - .35, py - .35, pz - .35, px + .35, py + .35, pz + .35, A(col, 1 - q), 1);
      }
    }
    return;
  }
  const n = 12, rising = [1, 2, 5, 6, 7, 9].includes(aura), falling = [4, 8, 11].includes(aura);
  const speed = aura === 2 || aura === 7 ? .55 : aura === 9 ? .3 : .22;
  for (let i = 0; i < n; i++) {
    const h1 = noise3(i, 1, aura), h2 = noise3(i, 2, aura), h3 = noise3(i, 3, aura);
    const phase = (t * speed * (.6 + .8 * h2) + h1) % 1, ang = h3 * Math.PI * 2 + t * .7 * (h1 > .5 ? 1 : -1), r = 6.5 + h2 * 3.5;
    const y = rising ? 24 - phase * 36 : falling ? -12 + phase * 36 : -6 + h2 * 28 + Math.sin(t + i) * 2;
    const x = Math.cos(ang) * r + (falling ? Math.sin(t * 2 + i) * 1.2 : 0), z = Math.sin(ang) * r;
    const fade = rising || falling ? Math.sin(phase * Math.PI) : .6 + .4 * Math.sin(t * 2 + i * 1.7);
    switch (aura) {
      case 1: shape(AURA_SHAPES.heart, x, y, z, ang, .45, A(0xFF4D6D, fade)); break;
      case 2: case 7: { const cols = aura === 2 ? [0xFFE066, 0xFFA31A, 0xFF5A1A] : [0xB8FFFF, 0x5EE6FF, 0x2FB6D8];
        for (let k = 0; k < 3; k++) { const s2 = (1.1 - k * .3) * (1 - phase * .6), fy = y - k * .9, fx = x + Math.sin(t * 9 + i + k) * .25; B(fx - s2 / 2, fy - s2 / 2, z - s2 / 2, fx + s2 / 2, fy + s2 / 2, z + s2 / 2, A(cols[k], fade), 1); }
        break; }
      case 3: shape(AURA_SHAPES.spark, x, y, z, ang, .3, A([0xD9B3FF, 0xB06CFF, 0x7A5CFF][i % 3], fade), 1); break;
      case 4: shape(AURA_SHAPES.flake, x, y, z, ang + t, .28, A(0xEAF6FF, fade)); break;
      case 5: shape(AURA_SHAPES.spark, x, y, z, ang, .3, A(0xFFF3A0, fade * (.6 + .4 * Math.sin(t * 6 + i))), 1); break;
      case 6: shape(AURA_SHAPES.note, x, y, z, ang, .35, A(hsvC((h1 + t * .1) % 1, .8, 1), fade)); break;
      case 8: { const tilt = Math.sin(t * 3 + i) * .4; B(x - .6, y - tilt, z - .3, x + .6, y + .4 - tilt, z + .3, A(i % 2 === 0 ? 0xFFB7D5 : 0xFF8FBF, fade)); break; }
      case 9: { const s2 = .8 + h2 * .8; B(x - s2, y - s2, z - s2, x + s2, y + s2, z + s2, A(0xBFEFFF, fade * .35));
        B(x - s2 * .7, y - s2 * .8, z - s2 * .7, x - s2 * .2, y - s2 * .3, z - s2 * .2, A(0xFFFFFF, fade * .9), 1); break; }
      case 10: shape(AURA_SHAPES.small, x, y, z, ang, .25, A(0xFFFFFF, fade * (.4 + .6 * Math.abs(Math.sin(t * 5 + i)))), 1); break;
      case 11: { const v = 120 + Math.floor(h2 * 100); B(x - .3, y - .15, z - .3, x + .3, y + .15, z + .3, A(v << 16 | v << 8 | v, fade));
        if (noise3(i, Math.floor(t * 8), 5) > .93) { const gv = 40 + Math.floor(noise3(i, Math.floor(t * 14), 6) * 200); B(x - .6, y - .6, z - .6, x + .6, y + .6, z + .6, A(gv << 16 | gv << 8 | gv, .9), 1); }
        break; }
      case 14: shape(COSMETIC_HEXAGRAM, x, y, z, ang, .33, A(i % 2 ? 0xDAF4FF : 0x417FDE, fade), 1); break;
    }
  }
}

/**
 * The skin page preview: a small software 3D renderer. The player model is built from textured boxes exactly like
 * Minecraft's (both skin layers), plus the cape, the Starfall wings, hat and aura. Drag to turn it, double-click to
 * face it again.
 */
function startSkinPreview(canvas, state) {
  const g = canvas.getContext("2d");
  const imgs = {};
  const img = src => {
    if (!src) return null;
    if (!imgs[src]) { const i = new Image(); i.src = src; imgs[src] = i; }
    return imgs[src].complete && imgs[src].naturalWidth ? imgs[src] : null;
  };
  const wingCanvas = document.createElement("canvas");
  let last = -Infinity, drag = null, pending = 0;
  if (SKIN.yaw === undefined) { SKIN.yaw = .45; SKIN.pitch = .12; }
  canvas.style.cursor = "grab";
  canvas.onpointerdown = e => { drag = { x: e.clientX, y: e.clientY, yaw: SKIN.yaw, pitch: SKIN.pitch }; canvas.setPointerCapture(e.pointerId); canvas.style.cursor = "grabbing"; SKIN.touched = true; };
  canvas.onpointermove = e => { if (!drag) return; SKIN.yaw = drag.yaw + (e.clientX - drag.x) * .012; SKIN.pitch = Math.max(-.6, Math.min(.6, drag.pitch + (e.clientY - drag.y) * .006)); };
  canvas.onpointerup = canvas.onpointercancel = () => { drag = null; canvas.style.cursor = "grab"; };
  canvas.ondblclick = () => { SKIN.yaw = 0; SKIN.pitch = .08; SKIN.touched = true; };

  function wake() {
    if (!pending && !document.hidden && currentTab === "skin" && canvas.isConnected) {
      pending = requestAnimationFrame(frame);
    }
  }
  SKIN.resumePreview = wake;
  function frame(now) {
    pending = 0;
    if (!canvas.isConnected || currentTab !== "skin" || document.hidden) return;
    wake();
    if (now-last < (drag ? 16 : S.Lightweight ? 41 : 32)) return;
    const t = now / 1000;
    last = now;
    if (!SKIN.touched && !drag) SKIN.yaw = .45 + Math.sin(t * .4) * .35;
    const st = state(), cos = st.cos || {};
    const W = canvas.width, Hh = canvas.height, k = Math.min(W / 48, Hh / 50) * SKIN.zoom, cx = W / 2, cy = Hh * .6;
    const cyw = Math.cos(SKIN.yaw), syw = Math.sin(SKIN.yaw), cp = Math.cos(SKIN.pitch), spt = Math.sin(SKIN.pitch);
    const P = ([x, y, z]) => {
      const x1 = x * cyw + z * syw, z1 = -x * syw + z * cyw;
      const y2 = (y - 16) * cp - z1 * spt, z2 = (y - 16) * spt + z1 * cp;
      return [cx + x1 * k, cy - y2 * k, z2];
    };
    const faces = [];
    const add = (tl, tr, bl, opt) => {
      const a = P(tl), b = P(tr), c = P(bl), d = [b[0] + c[0] - a[0], b[1] + c[1] - a[1], b[2] + c[2] - a[2]];
      const cross = (b[0] - a[0]) * (c[1] - a[1]) - (b[1] - a[1]) * (c[0] - a[0]);
      if (!opt.both && cross < 0) return;
      faces.push({ a, b, c, d, z: (a[2] + b[2] + c[2] + d[2]) / 4 + (opt.bias || 0), ...opt });
    };
    // a box with its 6 faces; tex = [img, u, v, w, h, d, mirror] or color = ARGB int
    const box = (x0, y0, z0, x1, y1, z1, tex, color, glow, bias, only) => {
      const F = [
        ["front", [x0, y1, z1], [x1, y1, z1], [x0, y0, z1], 1],
        ["back", [x1, y1, z0], [x0, y1, z0], [x1, y0, z0], .8],
        ["right", [x0, y1, z0], [x0, y1, z1], [x0, y0, z0], .78],
        ["left", [x1, y1, z1], [x1, y1, z0], [x1, y0, z1], .86],
        ["top", [x0, y1, z0], [x1, y1, z0], [x0, y1, z1], 1.1],
        ["bottom", [x0, y0, z1], [x1, y0, z1], [x0, y0, z0], .6],
      ];
      for (const [name, tl, tr, bl, sh] of F) {
        if (only && name !== only) continue;
        if (tex) {
          const [im, u, v, w, h, d, mirror] = tex;
          const rects = { top: [u + d, v, w, d], bottom: [u + d + w, v, w, d], right: [u, v + d, d, h], front: [u + d, v + d, w, h], left: [u + d + w, v + d, d, h], back: [u + d + w + d, v + d, w, h] };
          let nm = name;
          if (mirror && (name === "right" || name === "left")) nm = name === "right" ? "left" : "right";
          add(tl, tr, bl, { img: im, src: rects[nm], shade: sh, mirror, bias });
        } else add(tl, tr, bl, { color, shade: sh, glow, bias });
      }
    };
    const skin = img(st.url), cape = img(st.capeUrl), slim = st.slim, aw = slim ? 3 : 4;
    // ---- body parts
    if (skin) {
      const old = skin.height < 64;
      const part = (x0, y0, z0, x1, y1, z1, u, v, w, h, d, mirror, inflate) => box(x0 - inflate, y0 - inflate, z0 - inflate, x1 + inflate, y1 + inflate, z1 + inflate, [skin, u, v, w, h, d, mirror], 0, 0, inflate ? .02 : 0);
      part(-4, 24, -4, 4, 32, 4, 0, 0, 8, 8, 8, 0, 0);
      part(-4, 12, -2, 4, 24, 2, 16, 16, 8, 12, 4, 0, 0);
      part(-4 - aw, 12, -2, -4, 24, 2, 40, 16, aw, 12, 4, 0, 0);
      old ? part(4, 12, -2, 4 + aw, 24, 2, 40, 16, aw, 12, 4, 1, 0) : part(4, 12, -2, 4 + aw, 24, 2, 32, 48, aw, 12, 4, 0, 0);
      part(-4, 0, -2, 0, 12, 2, 0, 16, 4, 12, 4, 0, 0);
      old ? part(0, 0, -2, 4, 12, 2, 0, 16, 4, 12, 4, 1, 0) : part(0, 0, -2, 4, 12, 2, 16, 48, 4, 12, 4, 0, 0);
      part(-4, 24, -4, 4, 32, 4, 32, 0, 8, 8, 8, 0, .5);
      if (!old) {
        part(-4, 12, -2, 4, 24, 2, 16, 32, 8, 12, 4, 0, .25);
        part(-4 - aw, 12, -2, -4, 24, 2, 40, 32, aw, 12, 4, 0, .25);
        part(4, 12, -2, 4 + aw, 24, 2, 48, 48, aw, 12, 4, 0, .25);
        part(-4, 0, -2, 0, 12, 2, 0, 32, 4, 12, 4, 0, .25);
        part(0, 0, -2, 4, 12, 2, 0, 48, 4, 12, 4, 0, .25);
      }
    } else {
      const c = 0x30FFFFFF;
      box(-4, 24, -4, 4, 32, 4, null, c); box(-4, 12, -2, 4, 24, 2, null, c); box(-4 - aw, 12, -2, -4, 24, 2, null, c); box(4, 12, -2, 4 + aw, 24, 2, null, c);
      box(-4, 0, -2, 0, 12, 2, null, c); box(0, 0, -2, 4, 12, 2, null, c);
    }
    // ---- cape: hangs from the shoulders, tilted back a little and swaying
    if (cape) {
      const tilt = .18 + Math.sin(t * 1.4) * .04, ct = Math.cos(tilt), stl = Math.sin(tilt);
      const C = (x0, y0, z0, x1, y1, z1) => [[x0, y1, z1], [x1, y1, z1], [x0, y0, z1], [x1, y1, z0], [x0, y1, z0], [x1, y0, z0], [x0, y1, z0], [x0, y1, z1], [x0, y0, z0], [x1, y1, z1], [x1, y1, z0], [x1, y0, z1], [x0, y1, z0], [x1, y1, z0], [x0, y1, z1], [x0, y0, z1], [x1, y0, z1], [x0, y0, z0]];
      const pts = C(-5, 8, -3, 5, 24, -2).map(p => { const dy = p[1] - 24, dz = p[2] + 2; return [p[0], 24 + dy * ct - dz * stl, -2 + dy * stl + dz * ct]; });
      const rects = [[1, 1, 10, 16], [12, 1, 10, 16], [0, 1, 1, 16], [11, 1, 1, 16], [1, 0, 10, 1], [11, 0, 10, 1]];
      const shades = [1, .8, .78, .86, 1.1, .6];
      for (let f = 0; f < 6; f++) add(pts[f * 3], pts[f * 3 + 1], pts[f * 3 + 2], { img: cape, src: rects[f], shade: shades[f] });
    }
    // ---- wings: the procedural sprite as a textured plane on each side, flapping
    const wings = cos.wings || 0;
    if (wings) {
      const sp = wingSprite(wingKind(wings)), wh = sp.length, ww = sp[0].length, cell = .85;
      if (wingCanvas.width !== ww || wingCanvas.height !== wh) { wingCanvas.width = ww; wingCanvas.height = wh; }
      const wg = wingCanvas.getContext("2d");
      wg.clearRect(0, 0, ww, wh);
      for (let y = 0; y < wh; y++) for (let x = 0; x < ww; x++) { const ch = sp[y][x]; if (ch === ".") continue; wg.fillStyle = argb(wingCol(wings, ch, x, y, t)); wg.fillRect(x, y, 1, 1); }
      const a = (28 + Math.sin(t * 2.2) * 9) * Math.PI / 180, ca = Math.cos(a), sa = Math.sin(a);
      for (const side of [-1, 1]) {
        const at = (x, y) => [-side * (1 + x * cell * ca), 24 - (1 + (y - 9) * cell), -(2.4 + x * cell * sa)];
        add(at(0, 0), at(ww, 0), at(0, wh), { img: wingCanvas, src: [0, 0, ww, wh], shade: 1, both: true, bias: -.05 });
      }
    }
    // ---- hat, in head space
    if (cos.hat) hatBoxes(cos.hat, t, (x0, y0, z0, x1, y1, z1, color, glow, decal) =>
      box(Math.min(-x0, -x1), 24 - Math.max(y0, y1), Math.min(-z0, -z1), Math.max(-x0, -x1), 24 - Math.min(y0, y1), Math.max(-z0, -z1), null, color, glow, decal ? 3 : .03, decal ? "front" : undefined));

    // ---- aura: voxels around the player, root space (y down, body top at 0) → model space
    if (cos.aura) auraBoxes(cos.aura, t, (x0, y0, z0, x1, y1, z1, color, glow) =>
      box(Math.min(-x0, -x1), 24 - Math.max(y0, y1), Math.min(-z0, -z1), Math.max(-x0, -x1), 24 - Math.min(y0, y1), Math.max(-z0, -z1), null, color, glow, .04));

    // ---- draw: far faces first
    g.setTransform(1, 0, 0, 1, 0, 0); g.clearRect(0, 0, W, Hh); g.imageSmoothingEnabled = false;
    faces.sort((p, q) => p.z - q.z);
    for (const f of faces) {
      let { a, b, c } = f;
      if (f.mirror) { const d = f.d; [a, b, c] = [b, a, d]; }
      if (f.img) {
        const [u, v, w, h] = f.src;
        g.setTransform((b[0] - a[0]) / w, (b[1] - a[1]) / w, (c[0] - a[0]) / h, (c[1] - a[1]) / h, a[0], a[1]);
        g.drawImage(f.img, u, v, w, h, -.02, -.02, w + .04, h + .04);
        if (f.shade < 1 && !f.bias && f.img !== wingCanvas) { g.fillStyle = `rgba(0,0,0,${(1 - f.shade) * .9})`; g.fillRect(0, 0, w, h); }
        g.setTransform(1, 0, 0, 1, 0, 0);
      } else {
        const col = f.color >>> 0, al = (col >>> 24) / 255, m = f.glow ? 1 : f.shade;
        const r = Math.min(255, Math.round((col >>> 16 & 255) * m)), gg = Math.min(255, Math.round((col >>> 8 & 255) * m)), bb = Math.min(255, Math.round((col & 255) * m));
        g.fillStyle = `rgba(${r},${gg},${bb},${al})`;
        g.beginPath(); g.moveTo(f.a[0], f.a[1]); g.lineTo(f.b[0], f.b[1]); g.lineTo(f.d[0], f.d[1]); g.lineTo(f.c[0], f.c[1]); g.closePath(); g.fill();
        if (al > .5) { g.strokeStyle = g.fillStyle; g.lineWidth = .6; g.stroke(); }
      }
    }
  }
  wake();
}

const SKIN = { info: null, picked: null, variant: "classic", busy: false, cos: null, loaded: false, zoom: 1, category: "hat", draft: null };
document.addEventListener("visibilitychange",() => SKIN.resumePreview?.());
const COSMETIC_OPTIONS = {hat:HATS, wings:WINGS, aura:AURAS};
const COSMETIC_TABS = [["hat", "Шляпы"], ["wings", "Крылья"], ["aura", "Ауры"]];
const cosmeticChoices = key => israelLook() ? COSMETIC_OPTIONS[key] : COSMETIC_OPTIONS[key].slice(0,-1);
const outfitSelection = (source, includeHidden = false) => Object.fromEntries(Object.keys(COSMETIC_OPTIONS).map(key => {
  const id = source?.[key];
  const count = COSMETIC_OPTIONS[key].length - (includeHidden || israelLook() ? 0 : 1);
  return [key, Number.isInteger(id) && id >= 0 && id < count ? id : 0];
}));

function readOutfits(key) {
  try {
    const slots = JSON.parse(localStorage.getItem(key) || "[]");
    return Array.from({length:3}, (_, i) => slots[i] ? outfitSelection(slots[i], true) : null);
  } catch { return [null, null, null]; }
}

async function renderSkinPage() {
  const root = $("#skin-page");
  const acc = ACC.accounts.find(x => x.uuid === ACC.active);
  const msa = acc && acc.type === "msa";
  const outfitKey = "starfall.wardrobe." + (acc?.uuid || "local");
  if (SKIN.owner !== outfitKey) {
    Object.assign(SKIN,{owner:outfitKey,draft:null,slot:0,info:null,cos:null,picked:null,loaded:false,busy:false,variant:"classic"});
  }
  const sameAccount = () => SKIN.owner === outfitKey && (ACC.active || null) === (acc?.uuid || null);
  const current = () => sameAccount() && currentTab === "skin";
  const draw = () => {
    if (!current()) return;
    const i = SKIN.info || {}, capes = i.capes || [], c = SKIN.cos || { hat: 0, wings: 0, aura: 0, builds: 0 };
    const activeCape = capes.find(x => x.active);
    const draft = SKIN.draft || outfitSelection(c);
    const slots = readOutfits(outfitKey);
    const tabs = COSMETIC_TABS.map(([key,label]) => `<button type="button" data-cos-tab="${key}" aria-pressed="${key===SKIN.category}" class="${key===SKIN.category ? "active" : ""}">${esc(T(label))}</button>`).join("");
    root.innerHTML = `
      <div class="sgroup skinview">
        <canvas id="skin-canvas" width="400" height="440"></canvas>
        <div class="bname" style="text-align:center;margin-top:8px">${esc(acc ? acc.name : T("Нет аккаунта"))}</div>
        <div class="hint" style="text-align:center">${esc(!acc ? T("Войдите в аккаунт слева внизу") : msa ? T("Аккаунт Microsoft") : T("Офлайн-аккаунт"))}</div>
        <div class="hint" style="text-align:center;margin-top:2px">${esc(T("Тяните мышью, чтобы повернуть · двойной клик — вид спереди"))}</div>
        <div class="row gap wardrobe-controls"><button class="btn small" id="skin-front">${esc(T("Спереди"))}</button><button class="btn small" id="skin-back">${esc(T("Сзади"))}</button>
          <input id="skin-zoom" type="range" min="0.65" max="1.18" step="0.01" value="${SKIN.zoom}" aria-label="${esc(T("Масштаб примерки"))}"></div>
      </div>
      <div class="skincol">
        <div class="sgroup"><h3>${esc(T("Скин"))}</h3>
          ${acc ? `
          <div class="hint" style="margin:0 0 10px">${esc(SKIN.picked ? T("Выбран файл: ") + SKIN.picked.name : !SKIN.loaded ? T("Загрузка…") : i.url ? T("Текущий скин аккаунта") : T("Стандартный скин"))}</div>
          <div class="row gap" style="margin-bottom:12px">
            <span class="hint" style="margin:0">${esc(T("Модель"))}</span>
            <div class="seg"><button data-var="classic" class="${SKIN.variant === "classic" ? "active" : ""}">${esc(T("Обычная (Стив)"))}</button><button data-var="slim" class="${SKIN.variant === "slim" ? "active" : ""}">${esc(T("Тонкая (Алекс)"))}</button></div>
          </div>
          <div class="row gap" style="flex-wrap:wrap">
            ${msa ? "" : '<input type="file" id="sk-offline-file" accept="image/png,.png" hidden>'}
            <button class="btn" id="sk-pick">${esc(T("Выбрать файл…"))}</button>
            <button class="btn accent" id="sk-up" ${SKIN.picked && !SKIN.busy ? "" : "disabled"}>${esc(T(SKIN.busy ? "Загрузка…" : "Установить скин"))}</button>
            <button class="btn" id="sk-reset" ${SKIN.busy ? "disabled" : ""}>${esc(T("Сбросить на стандартный"))}</button>
          </div>
          <div class="hint">${esc(T(msa ? "PNG 64×64 (или 64×32). Скин меняется на аккаунте Minecraft — его видят все игроки на любых серверах." : "PNG 64×64 или 64×32. Офлайн-скин виден у тебя в лаунчере и клиенте Starfall."))}</div>`
          : `<div class="hint">${esc(T("Сначала войдите в аккаунт"))}</div>`}
        </div>
        ${msa ? `<div class="sgroup"><h3>${esc(T("Плащ"))}</h3>
          ${capes.length ? `<div class="capes">
            <button class="cape ${activeCape ? "" : "sel"}" data-cape=""><span class="capeimg none">✕</span><span>${esc(T("Без плаща"))}</span></button>
            ${capes.map(x => `<button class="cape ${x.active ? "sel" : ""}" data-cape="${esc(x.id)}"><span class="capeimg" style="background-image:url('${esc(x.url)}')"></span><span>${esc(x.alias || T("Плащ"))}</span></button>`).join("")}
          </div>` : `<div class="hint" style="margin:0">${esc(T(SKIN.loaded ? "У аккаунта нет плащей. Плащи выдаёт Mojang (Migrator, Minecon, Vanilla и др.) — купить их нельзя." : "Загрузка…"))}</div>`}
        </div>` : ""}
        <div class="sgroup wardrobe"><h3>${esc(T("Гардероб Starfall"))}</h3>
          <div class="seg wardrobe-tabs">${tabs}</div>
          <div class="wardrobe-items">${cosmeticChoices(SKIN.category).map((name,id) => `<button type="button" class="btn small" data-cos-item="${id}" aria-pressed="${draft[SKIN.category]===id}">${esc(T(name))}</button>`).join("")}</div>
          ${israelLook() ? `<p class="sub">${esc(T("Для этих аксессуаров в игре включите «Режим Израиля» в настройках клиента."))}</p>` : ""}
          <div class="row gap wardrobe-actions"><button class="btn accent small" id="wear-outfit" ${SKIN.busy || !acc ? "disabled" : ""}>${esc(T("Надеть образ"))}</button><button class="btn small" id="clear-outfit">${esc(T("Снять всё"))}</button></div>
          <div class="row gap wardrobe-actions"><select id="outfit-slot" aria-label="${esc(T("Сохранённые образы"))}">${slots.map((value,i) => `<option value="${i}" ${i === (SKIN.slot || 0) ? "selected" : ""}>${esc(T("Образ"))} ${i+1}${value ? "" : " · " + esc(T("пусто"))}</option>`).join("")}</select>
            <button class="btn small" id="load-outfit" ${slots[SKIN.slot || 0] ? "" : "disabled"}>${esc(T("Примерить"))}</button><button class="btn small" id="save-outfit">${esc(T("Сохранить образ"))}</button></div>
          <div class="hint">${esc(T("Образ аккаунта автоматически надевается в клиенте Starfall 1.21.11."))}</div>
        </div>
      </div>`;
    startSkinPreview($("#skin-canvas"), () => ({ url: SKIN.picked ? SKIN.picked.dataUrl : (SKIN.info || {}).url, slim: SKIN.variant === "slim", capeUrl: (((SKIN.info || {}).capes || []).find(x => x.active) || {}).url, cos: outfitSelection(SKIN.draft || SKIN.cos) }));
    $("#skin-front").onclick = () => { SKIN.yaw = 0; SKIN.pitch = .08; SKIN.touched = true; };
    $("#skin-back").onclick = () => { SKIN.yaw = Math.PI; SKIN.pitch = .08; SKIN.touched = true; };
    $("#skin-zoom").oninput = e => { SKIN.zoom = +e.target.value; };
    $$('[data-cos-tab]',root).forEach(b => b.onclick = () => { SKIN.category = b.dataset.cosTab; draw(); });
    $$('[data-cos-item]',root).forEach(b => b.onclick = () => {
      SKIN.draft = {...draft, [SKIN.category]:+b.dataset.cosItem};
      $$('[data-cos-item]',root).forEach(item => item.setAttribute("aria-pressed", String(item===b)));
    });
    $("#clear-outfit").onclick = () => { SKIN.draft = outfitSelection(null); draw(); };
    $("#outfit-slot").onchange = e => { SKIN.slot = +e.target.value; $("#load-outfit").disabled = !slots[SKIN.slot]; };
    $("#load-outfit").onclick = () => { SKIN.draft = outfitSelection(slots[SKIN.slot || 0]); draw(); };
    $("#save-outfit").onclick = () => {
      slots[SKIN.slot || 0] = outfitSelection(SKIN.draft || c);
      try { localStorage.setItem(outfitKey, JSON.stringify(slots)); toast(T("Образ сохранён")); draw(); } catch(e) { fail(e); }
    };
    $("#wear-outfit").onclick = async () => {
      const value = outfitSelection(SKIN.draft || c);
      SKIN.busy = true; draw();
      try {
        await api("profile.cosmetics", {account:acc.uuid,...value});
        if (current()) { SKIN.cos = value; toast(T("Аксессуары сохранены")); }
      }
      catch (e) { fail(e); }
      finally { if (sameAccount()) { SKIN.busy = false; draw(); } }
    };
    $$("[data-var]", root).forEach(b => b.onclick = () => { SKIN.variant = b.dataset.var; draw(); });
    if ($("#sk-pick")) $("#sk-pick").onclick = async () => {
      if (!msa) { $("#sk-offline-file").click(); return; }
      try { const r = await api("accounts.pickSkin"); if (r && current()) { SKIN.picked = r; draw(); } } catch (e) { fail(e); }
    };
    if ($("#sk-offline-file")) $("#sk-offline-file").onchange = async e => {
      const file = e.target.files[0];
      if (!file) return;
      try {
        const dataUrl = await readOfflineSkin(file);
        if (!current()) return;
        SKIN.picked = {name:file.name,dataUrl};
        draw();
      } catch (error) { fail(error); }
    };
    if ($("#sk-up")) $("#sk-up").onclick = async () => {
      if (!SKIN.picked || SKIN.busy) return;
      SKIN.busy = true; draw();
      try {
        const info = msa ? await api("accounts.setSkin", { path: SKIN.picked.path, variant: SKIN.variant })
          : offlineSkinInfo(await api("profile.skin", {account:acc.uuid,png:SKIN.picked.dataUrl.split(",")[1],variant:SKIN.variant}));
        if (current()) { SKIN.info = info; SKIN.picked = null; toast(T("Скин установлен")); }
      }
      catch (e) { fail(e); }
      if (sameAccount()) { SKIN.busy = false; draw(); }
    };
    if ($("#sk-reset")) $("#sk-reset").onclick = async () => {
      if (SKIN.busy) return;
      SKIN.busy = true; draw();
      try {
        const info = msa ? await api("accounts.resetSkin") : offlineSkinInfo(await api("profile.skin", {account:acc.uuid}));
        if (current()) { SKIN.info = info; SKIN.picked = null; toast(T("Скин сброшен")); }
      }
      catch (e) { fail(e); }
      if (sameAccount()) { SKIN.busy = false; draw(); }
    };
    $$("[data-cape]", root).forEach(b => b.onclick = async () => {
      try { SKIN.info = await api("accounts.setCape", { id: b.dataset.cape }); toast(T(b.dataset.cape ? "Плащ надет" : "Плащ снят")); draw(); } catch (e) { fail(e); }
    });
  };
  draw();
  let profile;
  if (acc) {
    try { profile = await api("profile.get", {account:acc.uuid}); } catch (e) { fail(e); }
  }
  if (!current()) return;
  if (profile?.cosmetics) SKIN.cos = profile.cosmetics;
  else if (acc) {
    try { const cosmetics = await api("starfall.cosmetics"); if (current()) SKIN.cos = cosmetics; }
    catch { if (current()) SKIN.cos = null; }
  } else SKIN.cos = null;
  if (!current()) return;
  if (msa) {
    try {
      const info = await api("accounts.skinInfo");
      if (current()) { SKIN.info = info; SKIN.variant = info.variant || "classic"; }
    } catch (e) { if (current()) { fail(e); SKIN.info = null; } }
  } else {
    SKIN.info = offlineSkinInfo(profile);
    SKIN.variant = SKIN.info.variant;
  }
  if (!current()) return;
  SKIN.loaded = true;
  if (currentTab === "skin") draw();
}

function offlineSkinInfo(profile) {
  return {url:profile?.skin ? "data:image/png;base64," + profile.skin : "", variant:profile?.slim ? "slim" : "classic"};
}

async function readOfflineSkin(file) {
  if (!/\.png$/i.test(file.name) || file.size > 768 * 1024) throw new Error(T("Выберите PNG 64×64 или 64×32."));
  const bitmap = await createImageBitmap(file);
  try {
    if (bitmap.width !== 64 || ![32,64].includes(bitmap.height)) throw new Error(T("Выберите PNG 64×64 или 64×32."));
  } finally { bitmap.close(); }
  return new Promise((resolve,reject) => {
    const reader = new FileReader();
    reader.onerror = reject;
    reader.onload = () => resolve(reader.result);
    reader.readAsDataURL(new Blob([file],{type:"image/png"}));
  });
}

$("#check-updates").onclick = () => checkUpdates(false);
const UPDATE_REPO = "nikoloz1502/starfall-client";
const DISTRIBUTION_VERSION = "1.9.3.1";
let updateCheckRunning = false;
async function checkUpdates(quiet) {
  if (updateCheckRunning) return;
  updateCheckRunning = true;
  try {
    const r = await api("update.check");
    if (!r.configured) { if (!quiet) toast(T("Не указан репозиторий обновлений (Настройки → Обновления)"), true); return; }
    if (r.clients > 0) toast(T("Новых версий:") + " " + r.clients);
    showLauncherUpdate(r.launcher);
    if (r.launcher && !quiet) toast(T("Доступен новый лаунчер:") + " " + r.launcher);
    if (!r.clients && !quiet) toast(T("Нет новых версий клиента"));
    await refreshPlay();
  } catch (e) { if (!quiet) fail(e); }
  finally { updateCheckRunning = false; }
}

// a newer launcher: one button, the launcher closes, the installer updates it and starts it again
function showLauncherUpdate(version) {
  const box = $("#launcher-update");
  if (!version) { box.classList.add("hidden"); return; }
  $("#lu-text").textContent = T("Доступен новый лаунчер:") + " " + version;
  $("#lu-go").title = T("Лаунчер закроется, обновится и откроется снова");
  box.classList.remove("hidden");
}
$("#lu-go").onclick = async () => {
  const b = $("#lu-go");
  if (b.disabled) return;
  b.disabled = true;
  b.textContent = T("Скачиваю…");
  try {
    await api("update.applyLauncher");
    b.textContent = T("Перезапуск…");
  } catch (e) {
    b.disabled = false;
    b.textContent = T("Обновить лаунчер");
    fail(e);
  }
};

setInterval(() => {
  if (S.AutoUpdate && !document.hidden && !INFO.running && !$("#play").dataset.launching) checkUpdates(true);
}, 30 * 60 * 1000);

setInterval(async () => {
  if (currentTab !== "play" || document.hidden) return;
  try {
    const i = await api("play.info");
    if (i.running !== INFO.running || (i.releases || []).length !== (INFO.releases || []).length) { INFO = i; refreshPlay(); }
  } catch { }
}, 5000);

/* ================================================================ builds */
let selBuild = null, selSub = "mod";
let cat = { source: "modrinth", kind: "mod", query: "", offset: 0, hits: [], total: 0 };
const LOADER_ICON = { fabric: "F", quilt: "Q", forge: "⚒", neoforge: "N", vanilla: "V" };

async function renderBuilds(reload = true) {
  if (reload) await loadBuilds();
  if (selBuild && !BUILDS.some(b => b.id === selBuild)) selBuild = null;
  if (!selBuild && BUILDS.length) selBuild = (BUILDS.find(b => b.isMain) || BUILDS[0]).id;
  renderBuildList();
  renderBuildDetail();
}

function renderBuildList() {
  const search = $("#find-build").value.toLocaleLowerCase().trim().split(/\s+/).filter(Boolean);
  const matches = sortedBuilds().filter(build => {
    const target = `${build.name} ${build.minecraft} ${build.loader}`.toLocaleLowerCase();
    return (!favoritesOnly || starredBuilds.has(build.id)) && search.every(term => target.includes(term));
  });
  $("#build-list").innerHTML = matches.map((b, i) => `
    <div class="bcard ${b.id === selBuild ? "sel" : ""}" data-id="${esc(b.id)}" style="animation-delay:${i * 30}ms">
      <div class="bicon">${esc((b.name || "?")[0].toUpperCase())}</div>
      <div style="min-width:0">
        <div class="bname">${esc(b.name)} ${b.isMain ? `<span class="chip accent">${esc(T("Основная"))}</span>` : ""}</div>
        <div class="bmeta">${esc(b.minecraft)} · ${esc(b.loader)} · ${b.mods} ${esc(T("модов"))}</div>
      </div>
      <button class="build-star" type="button" aria-pressed="${starredBuilds.has(b.id)}" aria-label="${esc(T(starredBuilds.has(b.id) ? "Убрать из избранного" : "Добавить в избранное"))}">${starredBuilds.has(b.id) ? "★" : "☆"}</button>
    </div>`).join("") || `<div class="hint">${esc(T(BUILDS.length ? "Сборки не найдены" : "Нет сборок"))}</div>`;
  $$("#build-list .bcard").forEach(c => c.onclick = () => { selBuild = c.dataset.id; cat.offset = 0; cat.hits = []; renderBuilds(false); });
  $$("#build-list .build-star").forEach(button => button.onclick = event => {
    event.stopPropagation();
    setBuildFavorite(button.closest(".bcard").dataset.id);
  });
}

$("#find-build").addEventListener("input",renderBuildList);
$("#favorite-only").onclick = event => {
  favoritesOnly = !favoritesOnly;
  event.currentTarget.setAttribute("aria-pressed",String(favoritesOnly));
  renderBuildList();
};
// Drag & Drop modpacks (.mrpack, .zip, or entire build folders from other launchers!) straight onto the build list!
(() => {
  const col = $("#tab-builds .col-list");
  if (!col) return;
  col.addEventListener("dragover", e => { e.preventDefault(); col.classList.add("drag-over"); });
  col.addEventListener("dragleave", e => { if (!col.contains(e.relatedTarget)) col.classList.remove("drag-over"); });
  col.addEventListener("drop", async e => {
    e.preventDefault(); e.stopPropagation(); col.classList.remove("drag-over");
    const files = [...(e.dataTransfer?.files || [])];
    if (!files.length) return;
    onProgress(T("Импорт модпака…"), 0.25);
    try {
      const res = await apiWithFiles("builds.importDropped", {}, files);
      const ids = (res && res.imported) || [];
      onProgress(T("Готово"), 1);
      if (ids.length) {
        selBuild = ids[ids.length - 1];
        toast(T("Импортировано сборок") + ": " + ids.length);
        await loadBuilds(); renderBuilds();
        if (res.blocked && res.blocked.length) showBlocked(selBuild, res.blocked);
      } else {
        toast(T("Перетащите .mrpack, .zip или папку сборки с модами"), true);
      }
    } catch (err) { onProgress(T("Ошибка"), 1); fail(err); }
  });
})();

function renderBuildDetail() {
  const b = BUILDS.find(x => x.id === selBuild);
  const d = $("#build-detail");
  if (!b) { d.innerHTML = `<div class="empty">${esc(T("Выберите сборку слева или создайте новую"))}</div>`; return; }
  const subs = [["mod", "Моды", b.mods], ["resourcepack", "Ресурспаки", b.resourcepacks], ["shader", "Шейдеры", b.shaders], ["catalog", "Каталог", null]];
  d.innerHTML = `
    <div class="dhead">
      <div class="bicon">${esc((b.name || "?")[0].toUpperCase())}</div>
      <div>
        <div class="dtitle">${esc(b.name)}</div>
        <div class="bmeta">Minecraft ${esc(b.minecraft)} · ${esc(b.loader)} ${esc(b.loaderVersion || "")}${b.starfall ? " · Starfall " + esc(b.starfall) : ""}</div>
        <div class="bmeta">${esc(T("Последний запуск"))}: ${b.lastLaunch ? esc(new Date(b.lastLaunch).toLocaleString()) : esc(T("никогда"))}</div>
      </div>
      <div class="actions">
        <button class="btn accent small" id="b-play">▶ ${esc(T("Играть"))}</button>
        ${b.isMain ? "" : `<button class="btn small" id="b-main">${esc(T("Сделать основной"))}</button>`}
        <button class="btn small" id="b-open">${esc(T("Папка"))}</button>
        ${["fabric", "quilt", "forge", "neoforge"].includes(b.loader) ? `<button class="btn small" id="b-optimize" title="${esc(T("Sodium, Lithium, FerriteCore, ImmediatelyFast, Entity Culling, MoreCulling, Krypton"))}">⚡ ${esc(T("Оптимизировать"))}</button>` : ""}
        ${`<button class="btn small hdr-btn ${b.hdr ? "on" : ""}" id="b-hdr" title="${esc(T("HDR мод и шейдер Photon HDR. Заработает при следующем запуске игры"))}">HDR ${b.hdr ? "✓" : ""}</button>`}
        ${b.starfall ? `<button class="btn small" id="b-update" ${updatingBuilds.has(b.id) ? "disabled" : ""}>${esc(T(updatingBuilds.has(b.id) ? "Обновляю клиент…" : "Обновить клиент"))}</button>` : ""}
        <button class="btn small danger" id="b-del">${esc(T("Удалить"))}</button>
      </div>
    </div>
    <div class="subtabs">${subs.map(([k, n, c]) => `<button class="subtab ${selSub === k ? "active" : ""}" data-k="${k}">${esc(T(n))}${c != null ? ` <span class="chip">${c}</span>` : ""}</button>`).join("")}</div>
    <div class="dbody" id="dbody"></div>`;
  $$(".subtab", d).forEach(s => {
    s.onclick = () => { selSub = s.dataset.k; renderBuildDetail(); };
    if (s.dataset.k !== "catalog") {
      s.ondragover = e => { e.preventDefault(); e.stopPropagation(); s.classList.add("drag-over"); };
      s.ondragleave = () => s.classList.remove("drag-over");
      s.ondrop = async e => {
        e.preventDefault(); e.stopPropagation(); s.classList.remove("drag-over");
        const files = [...(e.dataTransfer?.files || [])];
        if (!files.length) return;
        await handleBuildDrop(b, s.dataset.k, files);
      };
    }
  });
  $("#b-play").onclick = async () => {
    // make sure a build created after the launcher started is in the Play list before selecting it
    if (![...$("#pick-build").options].some(o => o.value === b.id)) await loadBuilds();
    $("#pick-build").value = b.id;
    await $("#pick-build").onchange();
    $("#play").onclick();
  };
  if ($("#b-main")) $("#b-main").onclick = async () => { await api("builds.setMain", { id: b.id }).catch(fail); S.MainBuild = b.id; renderBuilds(); };
  $("#b-open").onclick = () => api("builds.open", { id: b.id }).catch(fail);
  if ($("#b-update")) $("#b-update").onclick = async e => {
    const button = e.currentTarget;
    if (updatingBuilds.has(b.id)) return;
    updatingBuilds.add(b.id);
    button.disabled = true;
    button.textContent = T("Обновляю клиент…");
    try {
      const version = await api("builds.updateStarfall",{id:b.id});
      toast(T(version === b.starfall ? "Нет новых версий клиента" : "Клиент обновлён") + " · " + version);
      await loadBuilds();
    } catch (error) { fail(error); }
    finally {
      updatingBuilds.delete(b.id);
      if (currentTab === "builds") await renderBuilds(false);
    }
  };
  if ($("#b-optimize")) $("#b-optimize").onclick = async e => {
    const button = e.currentTarget;
    button.disabled = true;
    button.textContent = "⚡ …";
    try {
      const r = await api("builds.optimize", { id: b.id });
      const added = (r && r.added) || [];
      toast(added.length ? T("Добавлено") + ": " + added.join(", ") : T("Все моды оптимизации уже стоят"));
      await loadBuilds();
    } catch (error) { fail(error); }
    finally { if (currentTab === "builds") await renderBuilds(false); }
  };
  if ($("#b-hdr")) $("#b-hdr").onclick = async e => {
    const button = e.currentTarget;
    button.disabled = true;
    button.textContent = "HDR …";
    try {
      const r = await api("builds.hdr", { id: b.id, on: !b.hdr });
      toast(T(r.on ? "HDR включён. Заработает при следующем запуске игры" : "HDR выключен"));
      if (r.on && !r.windowsEnabled) hdrHint(r.windowsSupported);
      await loadBuilds();
    } catch (error) { fail(error); }
    finally { if (currentTab === "builds") await renderBuilds(false); }
  };
  $("#b-del").onclick = () => confirmModal(T("Удалить сборку?"), `<b>${esc(b.name)}</b><br>${esc(T("Сборка будет перемещена в корзину."))}`, async () => {
    try { await api("builds.delete", { id: b.id }); toast(T("Удалено")); selBuild = null; renderBuilds(); } catch (e) { fail(e); }
  });
  selSub === "catalog" ? renderCatalog(b) : renderContent(b, selSub);
}

async function handleBuildDrop(b, kind, files) {
  try {
    const r = await apiWithFiles("builds.addFiles", { id: b.id, kind }, files);
    const added = (r && r.added) || [];
    const skipped = (r && r.skipped) || [];
    if (added.length) {
      toast(T("Добавлено") + ` (${added.length}): ` + added.slice(0, 3).join(", ") + (added.length > 3 ? "…" : ""));
      await loadBuilds();
      renderBuildList();
      refreshDetailCounters();
      if (selSub === kind && selBuild === b.id) renderContent(b, kind);
    }
    if (skipped.length) {
      const extHint = kind === "mod" ? ".jar" : ".zip";
      toast(T("Пропущено") + ` (${extHint}): ` + skipped.slice(0, 3).join(", "), true);
    }
  } catch (e) { fail(e); }
}

async function renderContent(b, kind) {
  const body = $("#dbody");
  let items = [];
  try { items = await api("builds.content", { id: b.id, kind }) || []; } catch (e) { fail(e); }
  if (selSub !== kind || selBuild !== b.id) return;
  const dropHint = kind === "mod"
    ? T("Перетащите сюда .jar файлы модов")
    : kind === "shader"
      ? T("Перетащите сюда .zip шейдерпаки или папки")
      : T("Перетащите сюда .zip ресурспаки или папки");
  const rowsHtml = items.length ? items.map(it => `
    <div class="citem ${it.enabled ? "" : "off"}" data-file="${esc(it.file)}">
      <button class="switch ${it.enabled ? "on" : ""}"></button>
      <span class="cname" title="${esc(it.name)}">${esc(it.name)}</span>
      <span class="bmeta">${it.size > 0 ? (it.size / 1048576).toFixed(1) + " MB" : T("папка")}</span>
      <button class="btn small danger x">✕</button>
    </div>`).join("") : `<div class="empty">${esc(T("Пусто — перетащите файлы прямо сюда"))}</div>`;

  body.innerHTML = `
    <div class="dropzone" id="content-dropzone">
      <span class="dz-text">⬇ ${esc(dropHint)}</span>
      <button class="btn small" id="dz-pick">+ ${esc(T("Выбрать с ПК"))}</button>
    </div>
    ${rowsHtml}`;

  $("#dz-pick", body).onclick = async () => {
    try {
      const r = await api("builds.pickFiles", { id: b.id, kind });
      const added = (r && r.added) || [];
      if (added.length) {
        toast(T("Добавлено") + ` (${added.length}): ` + added.slice(0, 3).join(", ") + (added.length > 3 ? "…" : ""));
        await loadBuilds();
        renderBuildList();
        refreshDetailCounters();
        renderContent(b, kind);
      }
    } catch (e) { fail(e); }
  };

  let dragDepth = 0;
  body.ondragenter = e => { e.preventDefault(); dragDepth++; body.classList.add("drag-over"); };
  body.ondragover = e => { e.preventDefault(); e.dataTransfer.dropEffect = "copy"; body.classList.add("drag-over"); };
  body.ondragleave = e => { e.preventDefault(); if (--dragDepth <= 0) { dragDepth = 0; body.classList.remove("drag-over"); } };
  body.ondrop = async e => {
    e.preventDefault(); e.stopPropagation();
    dragDepth = 0;
    body.classList.remove("drag-over");
    const files = [...(e.dataTransfer?.files || [])];
    if (!files.length) return;
    await handleBuildDrop(b, kind, files);
  };

  $$(".citem", body).forEach(row => {
    const file = row.dataset.file;
    $(".switch", row).onclick = async () => { try { await api("builds.toggle", { id: b.id, kind, file }); renderContent(b, kind); } catch (e) { fail(e); } };
    $(".x", row).onclick = async () => { try { await api("builds.remove", { id: b.id, kind, file }); await loadBuilds(); renderBuilds(false); } catch (e) { fail(e); } };
  });
}

function renderCatalog(b) {
  const body = $("#dbody");
  body.ondragenter = body.ondragover = body.ondragleave = body.ondrop = null;
  body.classList.remove("drag-over");
  const kinds = [["mod", "Моды"], ["resourcepack", "Ресурспаки"], ["shader", "Шейдеры"], ["modpack", "Сборки (модпаки)"]];
  body.innerHTML = `
    <div class="catbar">
      <div class="seg" id="seg-src">
        <button data-v="modrinth" class="${cat.source === "modrinth" ? "active" : ""}">Modrinth</button>
        <button data-v="curseforge" class="${cat.source === "curseforge" ? "active" : ""}">CurseForge</button>
      </div>
      <div class="seg" id="seg-kind">${kinds.map(([k, n]) => `<button data-v="${k}" class="${cat.kind === k ? "active" : ""}">${esc(T(n))}</button>`).join("")}</div>
      <input id="cat-q" placeholder="${esc(T("Поиск..."))}" value="${esc(cat.query)}">
      <button class="btn accent" id="cat-go">${esc(T("Найти"))}</button>
    </div>
    <div class="bmeta" style="margin-bottom:8px">Minecraft ${esc(b.minecraft)} · ${esc(b.loader)}</div>
    <div class="grid" id="cat-grid"></div>
    <div class="more" id="cat-more"></div>`;
  $$("#seg-src button").forEach(x => x.onclick = () => { cat.source = x.dataset.v; search(b, true); renderCatalogBar(); });
  $$("#seg-kind button").forEach(x => x.onclick = () => { cat.kind = x.dataset.v; search(b, true); renderCatalogBar(); });
  $("#cat-go").onclick = () => { cat.query = $("#cat-q").value; search(b, true); };
  $("#cat-q").onkeydown = e => { if (e.key === "Enter") { cat.query = e.target.value; search(b, true); } };
  if (cat.hits.length && cat.build === b.id) drawHits(b); else search(b, true);
}
function renderCatalogBar() {
  $$("#seg-src button").forEach(x => x.classList.toggle("active", x.dataset.v === cat.source));
  $$("#seg-kind button").forEach(x => x.classList.toggle("active", x.dataset.v === cat.kind));
}

let searchSeq = 0;
async function search(b, reset) {
  if (reset) { cat.offset = 0; cat.hits = []; }
  cat.build = b.id;
  const my = ++searchSeq;
  if (reset) $("#cat-grid").innerHTML = `<div class="hint">…</div>`;
  try {
    const r = await api("catalog.search", { source: cat.source, query: cat.query, kind: cat.kind, mc: b.minecraft, loader: b.loader, offset: cat.offset });
    if (my !== searchSeq) return;
    cat.hits = cat.hits.concat(r.hits || []);
    cat.total = r.total || 0;
    drawHits(b);
  } catch (e) {
    if (my !== searchSeq) return;
    const key = e.message === "NO_CF_KEY";
    $("#cat-grid").innerHTML = `<div class="hint">${esc(key ? T("Введите ключ CurseForge в настройках") : e.message)}</div>`;
    $("#cat-more").innerHTML = "";
  }
}
function fmtNum(n) { return n >= 1e6 ? (n / 1e6).toFixed(1) + "M" : n >= 1e3 ? (n / 1e3).toFixed(1) + "K" : String(n); }
function drawHits(b) {
  $("#cat-grid").innerHTML = cat.hits.map((h, i) => `
    <div class="proj" style="animation-delay:${(i % 24) * 15}ms">
      ${h.icon ? `<img src="${esc(h.icon)}" loading="lazy" alt="">` : `<div class="noimg"></div>`}
      <div style="min-width:0;flex:1">
        <div class="ptitle">${esc(h.title)}</div>
        <div class="pdesc">${esc(h.description)}</div>
        <div class="pfoot"><span>${esc(h.author || "")} · ${fmtNum(h.downloads || 0)} ${esc(T("загрузок"))}</span>
          <button class="btn small accent" data-i="${i}">${esc(T("Установить"))}</button></div>
      </div>
    </div>`).join("") || `<div class="hint">${esc(T("Пусто"))}</div>`;
  $$("#cat-grid [data-i]").forEach(btn => btn.onclick = () => install(b, cat.hits[+btn.dataset.i], btn));
  $("#cat-more").innerHTML = cat.hits.length < cat.total ? `<button class="btn" id="cat-more-btn">${esc(T("Ещё"))}</button>` : "";
  if ($("#cat-more-btn")) $("#cat-more-btn").onclick = () => { cat.offset = cat.hits.length; search(b, false); };
}
async function install(b, h, btn) {
  btn.disabled = true; btn.textContent = "…";
  try {
    const r = await api("catalog.install", { source: h.source, kind: cat.kind, build: b.id, project: h.id, title: h.title });
    btn.textContent = "✓";
    if (cat.kind === "modpack") {
      toast(T("Сборка создана") + ": " + h.title);
      selBuild = (r && r.id) || r;
      if (r && r.blocked && r.blocked.length) showBlocked(selBuild, r.blocked);
    }
    else toast(T("Установлено") + ": " + h.title);
    await loadBuilds();
    if (cat.kind === "modpack") renderBuilds(false);
    else { renderBuildList(); refreshDetailCounters(); } // keep the catalog results on screen
  } catch (e) { fail(e); btn.disabled = false; btn.textContent = T("Установить"); }
}
function refreshDetailCounters() {
  const b = BUILDS.find(x => x.id === selBuild);
  if (!b) return;
  const counts = { mod: b.mods, resourcepack: b.resourcepacks, shader: b.shaders };
  $$(".subtab").forEach(s => { const c = $(".chip", s); if (c && counts[s.dataset.k] != null) c.textContent = counts[s.dataset.k]; });
}

const SF_VERSIONS = [
  ["1.21.11", "полный клиент"], ["1.16.5", "ядро: HUD, зум, меню"], ["1.8.9", "ядро: HUD, зум, меню · PvP"],
];
const SODIUM_PROJECT = "AANobbMI";
$("#new-build").onclick = async () => {
  let kind = "starfall", versions = [];
  const draw = () => {
    const sf = kind === "starfall";
    modal(`<h2>${esc(T("Создать сборку"))}</h2>
      <div class="kinds">
        <button class="kind ${sf ? "sel" : ""}" data-kind="starfall"><b>✦ Starfall Client</b><span>${esc(T("Клиент с меню, HUD и косметикой"))}</span></button>
        <button class="kind ${sf ? "" : "sel"}" data-kind="vanilla"><b>${esc(T("Ванилла"))}</b><span>${esc(T("Чистый Minecraft или свои моды"))}</span></button>
      </div>
      <label class="field">${esc(T("Название"))}<input id="nb-name" value="${esc(sf ? "Starfall" : T("Моя сборка"))}"></label>
      ${sf ? `<label class="field">${esc(T("Версия"))}<select id="nb-mc">${SF_VERSIONS.map(([v, d]) => `<option value="${v}">${v} — ${esc(T(d))}</option>`).join("")}</select></label>
             <div class="hint">${esc(T("Загрузчик и Starfall ставятся сами: Fabric для 1.21.11 и 1.16.5, Legacy Fabric для 1.8.9."))}</div>
             <div class="hint">${esc(T("Настройки игры при создании: масштаб интерфейса 2, поле зрения 90°."))}</div>
             <label class="row gap" id="nb-sodium-row"><input id="nb-sodium" type="checkbox" checked> ${esc(T("Пакет оптимизации: Sodium, Lithium, FerriteCore и др."))}</label>`
         : `<label class="field">${esc(T("Версия Minecraft"))}<select id="nb-mc">${(versions.length ? versions : ["1.21.11"]).map(v => `<option ${v === "1.21.11" ? "selected" : ""}>${esc(v)}</option>`).join("")}</select></label>
            <label class="field">${esc(T("Загрузчик"))}<select id="nb-loader">
              <option value="vanilla">Vanilla</option><option value="fabric">Fabric</option><option value="forge">Forge</option><option value="neoforge">NeoForge</option><option value="quilt">Quilt</option><option value="legacyfabric">Legacy Fabric (1.13−)</option></select></label>`}
      <div class="foot"><button class="btn" id="nb-cancel">${esc(T("Отмена"))}</button><button class="btn accent" id="nb-ok">${esc(T("Создать"))}</button></div>`);
    $$(".kind").forEach(b => b.onclick = () => { kind = b.dataset.kind; draw(); });
    $("#nb-cancel").onclick = closeModal;
    if (sf) $("#nb-mc").onchange = () => {
      const version = $("#nb-mc").value;
      $("#nb-name").value = "Starfall " + version;
      $("#nb-sodium-row").classList.toggle("hidden", version === "1.8.9");
    };
    if (sf) $("#nb-name").value = "Starfall " + $("#nb-mc").value;
    $("#nb-ok").onclick = async () => {
      const args = { type: kind, name: $("#nb-name").value.trim() || "Build", minecraft: $("#nb-mc").value, loader: sf ? "" : $("#nb-loader").value };
      const sodium = sf && args.minecraft !== "1.8.9" && $("#nb-sodium").checked;
      closeModal();
      onProgress(T("Создать сборку") + "…", 0.1);
      try {
        selBuild = await api("builds.create", args);
        if (sodium) {
          try {
            await api("builds.optimize",{id:selBuild});
          } catch {
            toast(T("Сборка создана, но пакет оптимизации установить не удалось."),true);
          }
        }
        onProgress(T("Готово"), 1);
        toast(T("Сборка создана") + ": " + args.name);
        renderBuilds();
      } catch (e) { onProgress(T("Ошибка"), 1); fail(e); renderBuilds(); }
    };
  };
  draw();
  try { versions = await api("mc.versions"); } catch { }
};
$("#import-pack").onclick = async () => {
  try {
    const r = await api("catalog.importPack");
    const id = r && (r.id || r);
    if (id) {
      selBuild = id; toast(T("Сборка создана")); await loadBuilds(); renderBuilds();
      if (r.blocked && r.blocked.length) showBlocked(id, r.blocked);
    }
  } catch (e) { fail(e); }
};

/* ================================================================ CurseForge: files only on curseforge.com */
/** Lists files whose authors allow downloads only on the CurseForge site: open each page, download, then
 *  "Забрать из Загрузок" moves them from Downloads into the build (build = null: a single mod, no build yet known). */
function showBlocked(buildId, files) {
  let left = files.slice();
  const draw = () => {
    modal(`<h3>${esc(T("Скачайте вручную с CurseForge"))}</h3>
      <div class="hint">${esc(T("Авторы этих файлов разрешают скачивание только на сайте CurseForge. Откройте страницу, нажмите Download — файл попадёт в «Загрузки». Потом нажмите «Забрать из Загрузок»."))}</div>
      <div class="blocked-list" style="max-height:300px;overflow:auto;margin:10px 0">${left.map((f, i) =>
        `<div class="row gap" style="justify-content:space-between;padding:6px 0;border-bottom:1px solid rgba(127,127,127,.15)">
           <span style="overflow:hidden;text-overflow:ellipsis;white-space:nowrap">${esc(f.title || f.name)}</span>
           <button class="btn small" data-open="${i}">${esc(T("Открыть"))}</button></div>`).join("")}</div>
      <div class="foot">
        <button class="btn" id="bl-close">${esc(T("Закрыть"))}</button>
        ${buildId && left.length ? `<button class="btn" id="bl-all">${esc(T("Открыть все"))}</button><button class="btn accent" id="bl-pick">${esc(T("Забрать из Загрузок"))}</button>` : ""}
      </div>`);
    $$("[data-open]").forEach(b => b.onclick = () => api("open.url", { url: left[+b.dataset.open].url }));
    $("#bl-close").onclick = closeModal;
    if ($("#bl-all")) $("#bl-all").onclick = () => left.slice(0, 15).forEach(f => api("open.url", { url: f.url }));
    if ($("#bl-pick")) $("#bl-pick").onclick = async () => {
      try {
        const missing = await api("catalog.pickUp", { build: buildId, files: left });
        const got = left.length - (missing || []).length;
        left = missing || [];
        toast(got ? T("Добавлено файлов") + ": " + got : T("В «Загрузках» этих файлов пока нет"), !got);
        if (!left.length) { closeModal(); await loadBuilds(); renderBuilds(); } else draw();
      } catch (e) { fail(e); }
    };
  };
  draw();
}

/* ================================================================ modal */
function modal(html) { $("#modal-box").classList.remove("admin-box", "busy"); $("#modal-box").innerHTML = html; $("#modal").classList.remove("hidden"); }
function closeModal() { $("#modal").classList.add("hidden"); }
$("#modal").addEventListener("mousedown", e => { if (e.target.id === "modal") closeModal(); });
document.addEventListener("keydown", e => { if (e.key === "Escape") closeModal(); });
/** Windows HDR is off: the launcher never switches it (that blanks the screen), it only says how to turn it on once. */
function hdrHint(supported) {
  const text = supported
    ? T("Игра уже выводит HDR, но в Windows он сейчас выключен. Включи его один раз: Параметры, Система, Дисплей, HDR. Или нажми Win+Alt+B. Экран мигнёт только в этот момент. Потом HDR в Windows не выключай, в игре он работает без мигания.")
    : T("Этот монитор не поддерживает HDR в Windows. Мод поставлен, но картинка останется обычной.");
  modal(`<h2>${esc(T(supported ? "Включи HDR в Windows" : "Нет HDR"))}</h2><div style="color:var(--sub)">${esc(text)}</div>
    <div class="foot"><button class="btn accent" id="hdr-ok">${esc(T("Понятно"))}</button></div>`);
  $("#hdr-ok").onclick = closeModal;
}
function confirmModal(title, html, ok) {
  modal(`<h2>${esc(title)}</h2><div style="color:var(--sub)">${html}</div>
    <div class="foot"><button class="btn" id="cm-no">${esc(T("Отмена"))}</button><button class="btn accent" id="cm-yes">${esc(T("Удалить"))}</button></div>`);
  $("#cm-no").onclick = closeModal;
  $("#cm-yes").onclick = () => { closeModal(); ok(); };
}

/* ================================================================ friends & global group chat */
let FR = { friends: [], outgoing: [], incoming: [], chats: {}, groups: [], groupInvites: [], online: {}, connected: false, configFound: true };
let frMode = "friends", selFriend = null, selGroup = null;
const HUES = n => { let h = 0; for (const c of String(n || "")) h = (h * 31 + c.charCodeAt(0)) % 360; return h; };
const avatar = n => `<div class="avatar" style="background:hsl(${HUES(n)} 60% 45%)">${esc((String(n || "?")[0] || "?").toUpperCase())}</div>`;

async function loadFriends() {
  try { FR = await api("friends.get"); } catch (e) { fail(e); }
  renderFriends();
}
function findChatMsgs(name) {
  if (!FR.chats || !name) return [];
  const k = Object.keys(FR.chats).find(x => x.toLowerCase() === name.toLowerCase());
  return k ? (FR.chats[k] || []) : [];
}
/** Where an online friend plays, as a short line; the Join button needs a real server address. */
function friendWhere(n) {
  const w = FR.where && FR.where[n];
  if (!w) return "";
  return w.kind === "server" ? T("играет на") + " " + w.address : w.kind === "single" ? T("в одиночной игре") : w.kind === "lan" ? T("в сетевой игре") : T("в главном меню");
}
async function joinFriend(n) {
  const w = FR.where && FR.where[n];
  if (!w || w.kind !== "server") return;
  if (!ACC.active) return openAccounts();
  if (INFO.running) return toast(T("Игра уже запущена. Закрой её, чтобы зайти к другу"), true);
  const id = S.MainBuild;
  if (!id) { toast(T("Сначала создайте сборку"), true); return showTab("builds"); }
  toast(T("Захожу на") + " " + w.address + "…");
  try { await api("play.launch", { id, server: w.address }); INFO.running = true; } catch (e) { fail(e); }
}
function renderFriends() {
  const list = $("#friend-list");
  const inp = $("#friend-name");
  const addBtn = $("#friend-add");
  if (inp) inp.placeholder = frMode === "friends" ? T("Ник игрока...") : T("Название или код SF-...");
  if (addBtn) addBtn.textContent = frMode === "friends" ? T("Добавить") : T("Создать / Войти");

  let html = `<div class="seg" style="margin-bottom:10px;width:100%">
    <button data-frmode="friends" class="${frMode === "friends" ? "active" : ""}" style="flex:1">${esc(T("Друзья"))} (${(FR.friends || []).length})</button>
    <button data-frmode="groups" class="${frMode === "groups" ? "active" : ""}" style="flex:1">${esc(T("Группы"))} (${(FR.groups || []).length})</button>
  </div>`;

  if (frMode === "friends") {
    if ((FR.incoming || []).length) {
      html += `<div class="section-title">${esc(T("Входящие заявки"))}</div>` + FR.incoming.map(n => `
        <div class="fcard" data-inc="${esc(n)}">${avatar(n)}
          <div><div class="bname">${esc(n)}</div><div class="bmeta">${esc(T("хочет в друзья"))}</div></div>
          <div class="row gap"><button class="btn small accent acc-btn">✓</button><button class="btn small danger dec-btn">✕</button></div></div>`).join("");
    }
    html += `<div class="section-title">${esc(T("Друзья"))} · ${(FR.friends || []).length}</div>`;
    html += (FR.friends || []).length ? FR.friends.map(n => {
      const msgs = findChatMsgs(n);
      const on = FR.online && FR.online[n];
      return `
      <div class="fcard ${n === selFriend ? "sel" : ""}" data-n="${esc(n)}">${avatar(n)}
        <div><div class="bname">${on ? '<span style="color:#4cd97b">●</span> ' : ""}${esc(n)}</div>
        <div class="bmeta">${on && friendWhere(n) ? esc(friendWhere(n)) : msgs.length ? esc(((msgs.slice(-1)[0] || {}).t || "").slice(0, 32)) : (on ? esc(T("в сети · Starfall")) : esc(T("чат доступен всегда")))}</div></div>
        <button class="btn small danger x" title="${esc(T("Удалить из друзей"))}">✕</button></div>`;
    }).join("") : `<div class="hint">${esc(T("Пока нет друзей"))}</div>`;
    if ((FR.outgoing || []).length) {
      html += `<div class="section-title">${esc(T("Отправленные заявки"))}</div>` + FR.outgoing.map(n => `
        <div class="fcard" data-n="${esc(n)}" data-out="1">${avatar(n)}
          <div><div class="bname">${esc(n)}</div><div class="bmeta">${esc(T("ожидает принятия"))}</div></div>
          <button class="btn small danger x">✕</button></div>`).join("");
    }
  } else {
    if ((FR.groupInvites || []).length) {
      html += `<div class="section-title">${esc(T("Приглашения в группы"))}</div>` + FR.groupInvites.map(gi => `
        <div class="fcard" data-ginv="${esc(gi.code)}" data-gname="${esc(gi.name)}">${avatar("#")}
          <div><div class="bname">${esc(gi.name)}</div><div class="bmeta">${esc(T("от "))}${esc(gi.from)} · ${esc(gi.code)}</div></div>
          <button class="btn small accent join-inv-btn">${esc(T("Войти"))}</button></div>`).join("");
    }
    html += `<div class="section-title">${esc(T("Групповые чаты"))} · ${(FR.groups || []).length}</div>`;
    html += (FR.groups || []).length ? FR.groups.map(g => `
      <div class="fcard ${g.code === selGroup ? "sel" : ""}" data-g="${esc(g.code)}">${avatar("#")}
        <div><div class="bname"># ${esc(g.name)}</div><div class="bmeta">${esc(g.code)} · ${(g.members || []).length} уч.</div></div>
        <button class="btn small danger gx" title="${esc(T("Выйти из группы"))}">✕</button></div>`).join("")
      : `<div class="hint">${esc(T("Введите название (создать) или код SF-XXXX (войти)"))}</div>`;
  }

  list.innerHTML = html;
  $$("[data-frmode]", list).forEach(b => b.onclick = () => { frMode = b.dataset.frmode; renderFriends(); });
  $$("[data-inc]", list).forEach(c => {
    $(".acc-btn", c).onclick = async () => { try { await api("friends.accept", { name: c.dataset.inc }); loadFriends(); } catch (e) { fail(e); } };
    $(".dec-btn", c).onclick = async () => { try { await api("friends.decline", { name: c.dataset.inc }); loadFriends(); } catch (e) { fail(e); } };
  });
  $$(".fcard[data-n]", list).forEach(c => {
    c.onclick = e => { if (e.target.closest(".x")) return; if (!c.dataset.out) { selFriend = c.dataset.n; renderFriends(); } };
    $(".x", c).onclick = async () => { try { await api("friends.remove", { name: c.dataset.n }); if (selFriend === c.dataset.n) selFriend = null; loadFriends(); } catch (e) { fail(e); } };
  });
  $$("[data-ginv]", list).forEach(c => {
    $(".join-inv-btn", c).onclick = async () => {
      try { const g = await api("friends.joinGroup", { code: c.dataset.ginv, name: c.dataset.gname }); selGroup = g.code; loadFriends(); } catch (e) { fail(e); }
    };
  });
  $$(".fcard[data-g]", list).forEach(c => {
    c.onclick = e => { if (e.target.closest(".gx")) return; selGroup = c.dataset.g; renderFriends(); };
    $(".gx", c).onclick = async () => { try { await api("friends.leaveGroup", { code: c.dataset.g }); if (selGroup === c.dataset.g) selGroup = null; loadFriends(); } catch (e) { fail(e); } };
  });

  $("#friend-hint").innerHTML = FR.connected
    ? `<span style="color:#4cd97b">● ${esc(T("Глобальный чат подключён (работает везде!)"))}</span>`
    : `<span style="color:#ffb347">● ${esc(T("Подключение к бесплатному серверу чата…"))}</span>`;
  renderChat();
}
function renderChat() {
  const box = $("#friend-chat");
  if (frMode === "friends") {
    if (!selFriend) { box.innerHTML = `<div class="empty">${esc(T("Выберите друга слева — переписка работает всегда и на любом сервере!"))}</div>`; return; }
    const msgs = findChatMsgs(selFriend);
    const on = FR.online && FR.online[selFriend];
    box.innerHTML = `
      <div class="dhead">${avatar(selFriend)}<div style="flex:1;min-width:0"><div class="dtitle">${esc(selFriend)}</div><div class="bmeta">${on ? esc(friendWhere(selFriend) || T("в сети · Starfall")) : esc(T("глобальный чат активен"))}</div></div>
        ${on && FR.where?.[selFriend]?.kind === "server" ? `<button class="btn accent small" id="friend-join">${esc(T("Зайти к нему"))}</button>` : ""}</div>
      <div class="chat" id="chat">${msgs.length ? msgs.map(m => `<div class="bubble ${m.m ? "mine" : ""}">${esc(m.t)}<time>${m.at ? esc(new Date(m.at).toLocaleTimeString()) : ""}</time></div>`).join("") : `<div class="empty">${esc(T("Напишите первое сообщение!"))}</div>`}</div>
      <div class="row gap" style="padding:10px 0 0">
        <input id="chat-send-input" maxlength="200" placeholder="${esc(T("Написать сообщение…"))}" style="flex:1">
        <button class="btn accent" id="chat-send-btn">${esc(T("Отправить"))}</button>
      </div>`;
    const c = $("#chat"); c.scrollTop = c.scrollHeight;
    if ($("#friend-join")) $("#friend-join").onclick = () => joinFriend(selFriend);
    const doSend = async () => {
      const v = $("#chat-send-input").value.trim(); if (!v) return;
      $("#chat-send-input").value = "";
      try { await api("friends.send", { name: selFriend, text: v }); loadFriends(); } catch (e) { fail(e); }
    };
    $("#chat-send-btn").onclick = doSend;
    $("#chat-send-input").onkeydown = e => { if (e.key === "Enter") doSend(); };
  } else {
    const g = (FR.groups || []).find(x => x.code === selGroup);
    if (!g) { box.innerHTML = `<div class="empty">${esc(T("Создайте группу или выберите слева (код вида SF-XXXX)"))}</div>`; return; }
    const msgs = g.messages || [];
    box.innerHTML = `
      <div class="dhead">${avatar("#")}<div style="flex:1"><div class="dtitle"># ${esc(g.name)}</div><div class="bmeta">${esc(T("Код"))}: <b>${esc(g.code)}</b> · ${(g.members || []).length} уч.</div></div>
        <button class="btn small" id="grp-copy">${esc(T("Копировать код"))}</button>
        ${(FR.friends || []).length ? `<select id="grp-inv-sel" style="max-width:130px"><option value="">${esc(T("+ Пригласить…"))}</option>${FR.friends.map(f => `<option value="${esc(f)}">${esc(f)}</option>`).join("")}</select>` : ""}
      </div>
      <div class="chat" id="chat">${msgs.length ? msgs.map(m => `<div class="bubble ${m.m ? "mine" : ""}">${!m.m ? `<div style="font-size:11px;font-weight:700;color:var(--accent);margin-bottom:2px">${esc(m.s || "?")}</div>` : ""}${esc(m.t)}<time>${m.at ? esc(new Date(m.at).toLocaleTimeString()) : ""}</time></div>`).join("") : `<div class="empty">${esc(T("Отправьте код группы друзьям и начните общение!"))}</div>`}</div>
      <div class="row gap" style="padding:10px 0 0">
        <input id="chat-send-input" maxlength="200" placeholder="${esc(T("Сообщение в группу…"))}" style="flex:1">
        <button class="btn accent" id="chat-send-btn">${esc(T("Отправить"))}</button>
      </div>`;
    const c = $("#chat"); c.scrollTop = c.scrollHeight;
    $("#grp-copy").onclick = () => { navigator.clipboard?.writeText(g.code); toast(T("Код скопирован: ") + g.code); };
    if ($("#grp-inv-sel")) $("#grp-inv-sel").onchange = async e => {
      const f = e.target.value; if (!f) return; e.target.value = "";
      try { await api("friends.inviteGroup", { friend: f, code: g.code }); toast(T("Приглашение отправлено: ") + f); loadFriends(); } catch (err) { fail(err); }
    };
    const doSend = async () => {
      const v = $("#chat-send-input").value.trim(); if (!v) return;
      $("#chat-send-input").value = "";
      try { await api("friends.sendGroup", { code: g.code, text: v }); loadFriends(); } catch (e) { fail(e); }
    };
    $("#chat-send-btn").onclick = doSend;
    $("#chat-send-input").onkeydown = e => { if (e.key === "Enter") doSend(); };
  }
}
async function addFriend() {
  const val = $("#friend-name").value.trim();
  if (!val) return;
  try {
    if (frMode === "friends") {
      const n = await api("friends.request", { name: val });
      toast(T("Заявка отправлена:") + " " + n);
    } else if (/^(sf-)?[a-z0-9]{4,8}$/i.test(val) && val.toUpperCase().startsWith("SF-")) {
      const g = await api("friends.joinGroup", { code: val });
      selGroup = g.code;
      toast(T("Вы вошли в группу: ") + g.code);
    } else {
      const g = await api("friends.createGroup", { name: val });
      selGroup = g.code;
      toast(T("Группа создана! Код: ") + g.code);
    }
    $("#friend-name").value = "";
    loadFriends();
  } catch (e) { fail(e); }
}
$("#friend-add").onclick = addFriend;
$("#friend-name").onkeydown = e => { if (e.key === "Enter") addFriend(); };

/* ================================================================ settings */
const SUPPORT_EMAIL = "starfallsupport@gmail.com";
const ACCENTS = ["#5B8CFF", "#9B7BFF", "#FF5BD6", "#FF6B6B", "#FFB347", "#4CD97B", "#2ED3C6", "#FFFFFF"];
function renderSettings() {
  const sel = (key, opts, native = false) => `<select data-k="${key}">${opts.map(([v, n]) => `<option value="${esc(v)}" ${String(S[key]) === v ? "selected" : ""}>${esc(native && v !== "auto" ? n : T(n))}</option>`).join("")}</select>`;
  const sw = key => `<button class="switch ${S[key] ? "on" : ""}" data-sw="${key}"${key === "IsraelMode" ? ` role="switch" aria-label="${esc(T("Режим Израиля"))}" aria-checked="${!!S[key]}"` : ""}></button>`;
  const row = (lbl, ctl, desc = "") => `<div class="srow"><div><div class="lbl">${esc(T(lbl))}</div>${desc ? `<div class="desc">${desc}</div>` : ""}</div>${ctl}</div>`;
  const range = (key, min, max, step, fmt) => `<div class="row gap"><input type="range" data-r="${key}" min="${min}" max="${max}" step="${step}" value="${S[key]}"><b class="rv" style="width:52px;text-align:right">${fmt(S[key])}</b></div>`;
  const seg = (key, opts) => `<div class="seg">${opts.map(([v, n]) => `<button data-seg="${key}" data-v="${v}" class="${String(S[key]) === v ? "active" : ""}">${esc(T(n))}</button>`).join("")}</div>`;
  const custom = !ACCENTS.includes((S.Accent || "").toUpperCase());
  const legacy = legacyCollection();
  const themeKey = legacy ? "LegacyTheme" : "Theme";
  const wallpaperKey = legacy ? "LegacyWallpaper" : "Wallpaper";
  const themes = legacy ? LEGACY_THEME_IDS.map(id => STUDIO_THEMES.find(t => t.id === id)) : STUDIO_THEMES;
  const themeName = t => T(t.name) + (legacy ? " · Legacy" : "");
  const wallNames = new Map(legacy ? WALLS : LEGACY_WALLS);
  const walls = (legacy ? LEGACY_WALLS : WALLS).map(([id, name]) =>
    [id, SWAPPED_THEMES.has(id) ? wallNames.get(id) : name]);
  const israel = israelLook();
  $("#settings").innerHTML = `
    <div class="sgroup"><h3>${esc(T("Общие"))}</h3>
      ${row("Язык", sel("Language", [["auto", "Авто"], ["ru", "Русский"], ["en", "English"], ["uk", "Українська"], ["es", "Español"], ["de", "Deutsch"], ["fr", "Français"], ["pt", "Português"], ["pl", "Polski"], ["tr", "Türkçe"]], true))}
      ${row("Сворачивать при запуске игры", sw("CloseOnLaunch"))}
      ${row("Минималистичный режим", sw("MinimalMode"), esc(T("Компактный и простой вид лаунчера без лишних блоков")))}
      ${row("Показывать «Что нового»", sw("ShowNews"))}
    </div>
    <div class="sgroup appearance-settings" style="animation-delay:40ms"><h3>${esc(T("Внешний вид"))}</h3>
      ${row("Режим Израиля", sw("IsraelMode"), T("Бело-синяя тема и дополнительные аксессуары"))}
      ${israel ? "" : `
      ${row("Набор тем", seg("ThemePack", [["modern", "Новые"], ["legacy", "Legacy"]]))}
      ${row("Тема", sel(themeKey, themes.map(t => [t.id, themeName(t)])))}
      <div class="theme-gallery">${themes.map(t => `<button class="theme-card ${activeTheme() === t.id ? "selected" : ""}" data-theme-pick="${t.id}" aria-pressed="${activeTheme() === t.id}" style="--preview-bg:${t.bg};--preview-card:${t.card};--preview-accent:${usesLegacyArtwork(t.id, legacy) ? LEGACY_ACCENTS[t.id] || t.accent : t.accent}"><span class="theme-mini" aria-hidden="true"><i>${THEME_EMBLEMS[t.id]}</i><b></b><b></b></span><span>${esc(themeName(t))}</span></button>`).join("")}</div>
      ${row("Акцент темы", sw("ThemeAccent"))}
      ${row("Цветовая гамма", seg("AccentMode", [["single", "1 цвет"], ["gamma2", "2 цвета"], ["gamma3", "3 цвета"], ["gamma4", "4 цвета"]]), esc(T("Создайте свой цвет или переливающуюся гамму из 2, 3 или 4 цветов")))}
      ${(S.AccentMode || "single") === "single"
        ? row("Свой цвет акцента", `<div class="swatches">${ACCENTS.map(c => `<button data-acc="${c}" class="${(S.Accent || "").toUpperCase() === c ? "sel" : ""}" style="background:${c}"></button>`).join("")}<label class="picker ${custom ? "sel" : ""}" title="${esc(T("Свой цвет"))}"><input type="color" id="acc-custom" value="${esc(S.Accent || "#5B8CFF")}"></label></div>`)
        : row("Цвета гаммы", `<div class="gamma-pickers">
            <label>1 <input type="color" data-gamma-k="Gamma1" value="${esc(S.Gamma1 || "#5B8CFF")}"></label>
            <label>2 <input type="color" data-gamma-k="Gamma2" value="${esc(S.Gamma2 || "#B57BFF")}"></label>
            ${S.AccentMode === "gamma3" || S.AccentMode === "gamma4" ? `<label>3 <input type="color" data-gamma-k="Gamma3" value="${esc(S.Gamma3 || "#FF6BD6")}"></label>` : ""}
            ${S.AccentMode === "gamma4" ? `<label>4 <input type="color" data-gamma-k="Gamma4" value="${esc(S.Gamma4 || "#4CF2BE")}"></label>` : ""}
          </div>`)}
      ${row("Окрашивать тему и фон в свой цвет", sw("CustomBgTint"), esc(T("Тонирует панели темы и анимированный фон вашим цветом или гаммой")))}
      ${S.CustomBgTint ? row("Цвет тонирования темы и фона", `<div class="gamma-pickers"><label>${esc(T("Цвет"))} <input type="color" id="theme-tint-pick" value="${esc(S.ThemeTintColor || "#142240")}"></label></div>`) : ""}
      ${S.CustomBgTint ? row("Сила окрашивания", range("BgTintStrength", 10, 90, 5, v => v + "%")) : ""}
      `}
      ${row("Стиль", seg("Style", [["smooth", "Гладкий"], ["pixel", "Пиксельный"]]), esc(T("Как в клиенте: плавные формы или пиксели")))}
      ${S.Style === "pixel" ? row("Форма кнопок (Пиксели)", sel("PixelButtonShape", [["square", "Квадратные"], ["chamfer", "Скошенные углы"], ["stepped", "Ступенчатый пиксель"], ["crystal", "Кристалл (Заострённые)"], ["framed", "Двойная рамка"]]), esc(T("Разные формы кнопок в пиксельном режиме"))) : ""}
      ${S.Style === "pixel" ? "" : row("Шрифт (Гладкий)", sel("SmoothFont", [
        ["inter", "Inter (Стандарт)"],
        ["segoe", "Segoe UI (Чистый)"],
        ["calibri", "Calibri (Мягкий)"],
        ["trebuchet", "Trebuchet MS (Чёткий)"],
        ["verdana", "Verdana (Широкий)"],
        ["georgia", "Georgia (Книжный)"],
        ["consolas", "Consolas (Техно)"],
        ["custom", "Свой шрифт (.ttf / .otf)"]
      ]), esc(T("Доступно только в стиле «Гладкий»")))}
      ${S.Style === "pixel" ? "" : row("Свой шрифт из Проводника", `<button type="button" class="btn small" id="pick-custom-font">${esc(T("Загрузить (.ttf / .otf)…"))}</button>`, esc(S.CustomFontName ? (T("Загружен: ") + S.CustomFontName) : T("Выберите любой файл .ttf, .otf, .woff2 или .woff")))}
      ${S.Style === "pixel" || legacy ? "" : row("Жидкое стекло (Liquid Glass)", sw("LiquidGlass"), esc(T("Преломление iOS 26 и перетекающие кнопки на всех темах")))}
      ${row("Вкладки навигации", sel("NavLayout", [["side", "Сбоку (Обычная)"], ["icons", "Только иконки (Компакт)"], ["icons-hover", "Иконки (выезд при наведении)"], ["top", "Сверху (как раньше)"]]), esc(T("Компактные иконки, выезжающая при наведении панель или верхняя полоса")))}
      ${row("Прозрачность панелей", range("PanelOpacity", 30, 100, 5, v => v + "%"))}
      ${S.Style === "pixel" ? "" : row("Скругление углов", range("Radius", 0, 22, 1, v => v + "px"))}
    </div>
    <div class="sgroup audio-settings"><h3>${esc(T("Звуки интерфейса"))}</h3>
      ${row("Звуки интерфейса", sw("UiSounds"))}
      ${row("Звуковой набор", sel("UiSoundPack", [["soft", "Бархат"], ["crystal", "Стекло (Капля)"], ["retro", "Механика (Lo-Fi)"], ["custom", "Свой звук"]]))}
      ${row("Свой звук интерфейса", `<input type="file" id="custom-sound-file" accept="audio/*,.wav,.mp3,.ogg" hidden><button type="button" class="btn small" id="custom-sound-pick">${esc(T("Выбрать файл…"))}</button>`, '<span id="custom-sound-name" role="status"></span>')}
      ${row("Громкость", range("UiVolume", 0, 100, 5, v => v + "%"))}
      ${row("Звук навигации", sw("UiNavigation"))}
      ${row("Звук уведомлений", sw("UiNotifications"))}
      <button class="btn small" id="sound-preview">${esc(T("Прослушать"))}</button>
    </div>
    <div class="sgroup" style="animation-delay:60ms"><h3>${esc(T("Анимированный фон"))}</h3>
      ${row("Видео как фон", `<div class="video-wallpaper-actions">
        <input id="wallpaper-video-file" type="file" accept="video/*,.mp4,.webm" hidden>
        <button type="button" class="btn small" id="wallpaper-video-pick">${esc(T("Выбрать видео"))}</button>
        <button type="button" class="btn small" id="wallpaper-video-toggle" hidden></button>
        <button type="button" class="btn small" id="wallpaper-video-remove" hidden>${esc(T("Удалить видео"))}</button>
      </div>`, `<span id="wallpaper-video-name" class="video-wallpaper-name" role="status"></span>`)}
      <div class="walls">${(israel ? [["israel", "Израиль"]] : walls).map(([v, n]) => `<button class="wall ${activeWallpaper() === v ? "sel" : ""}" ${israel ? "disabled" : `data-wall="${v}"`}><canvas width="96" height="54" data-prev="${v}"></canvas><span>${esc(T(n))}</span></button>`).join("")}</div>
      ${row("Скорость анимации", range("AnimSpeed", 0.25, 2.5, 0.25, v => "×" + (+v).toFixed(2).replace(/\.?0+$/, "")))}
      ${row("Частицы и звёзды", seg("Particles", [["0", "Мало"], ["1", "Средне"], ["2", "Много"], ["3", "Максимум"]]))}
      ${row("Меньше анимаций", sw("ReduceMotion"), esc(T("Спокойный фон и без переходов")))}
      ${row("Лёгкий режим", sw("Lightweight"), esc(T("Меньше кадров фона и лёгкое размытие панелей")))}
    </div>
    <div class="sgroup" style="animation-delay:80ms"><h3>${esc(T("Игра"))}</h3>
      ${row("Память (ОЗУ)", `<div class="row gap"><input type="range" min="2048" max="16384" step="512" value="${S.MaxRamMb}" id="ram"><b id="ram-v" style="width:62px;text-align:right">${(S.MaxRamMb / 1024).toFixed(1)} GB</b></div>`)}
      ${row("Основная сборка", `<select data-k="MainBuild">${BUILDS.map(b => `<option value="${esc(b.id)}" ${b.id === S.MainBuild ? "selected" : ""}>${esc(b.name)}</option>`).join("")}</select>`)}
      ${row("Java", `<div class="row gap">${S.JavaPath ? `<button class="btn small" id="java-reset">${esc(T("Сбросить"))}</button>` : ""}<button class="btn small" id="pick-java">${esc(T("Выбрать"))}</button></div>`, esc(S.JavaPath || T("Авто (Java от Mojang)")))}
      ${row("Папка сборок", `<button class="btn small" id="pick-inst">${esc(T("Выбрать"))}</button>`, esc(S.instancesResolved || ""))}
      ${row("Файлы игры", "", esc(T("Версии, библиотеки, ресурсы и Java — общие для всех сборок")) + "<br>" + esc(S.gameDir || ""))}
    </div>
    <div class="sgroup" style="animation-delay:120ms"><h3>${esc(T("Обновления"))}</h3>
      ${row("Автообновление", sw("AutoUpdate"), esc(T("Клиент и лаунчер обновляются сами, когда выходит новая версия")))}
      ${row("Репозиторий GitHub", `<input data-in="UpdateRepo" value="${esc(S.UpdateRepo || "")}" placeholder="${esc(S.defaultRepo || "owner/repo")}">`, esc(T("Откуда брать релизы: владелец/репозиторий")))}
      ${row("Папка обновлений", `<button class="btn small" id="pick-upd">${esc(T("Выбрать"))}</button>`, esc(S.UpdateFolder))}
      ${row("Считать меня в числе игроков", sw("CountMe"), esc(T("Отправляется только случайный номер этой установки и время. Ника и аккаунта там нет")))}
      ${row("Проверить сейчас", `<button class="btn small" id="upd-now">${esc(T("Проверить"))}</button>`)}
    </div>
    <div class="sgroup" style="animation-delay:160ms"><h3>CurseForge</h3>
      ${row("Ключ CurseForge API", `<input type="password" data-in="CurseForgeKey" value="${esc(S.CurseForgeKey)}" placeholder="$2a$10$…">`, esc(T(CF_BUILTIN ? "Необязательно: в лаунчер уже встроен ключ. Свой ключ можно вписать сюда." : "Нужен для поиска на CurseForge. Modrinth работает без ключа.")) + ` <button class="link" id="cf-link">${esc(T("Получить ключ"))}</button>`)}
    </div>
    <div class="sgroup support" style="animation-delay:180ms"><h3>${esc(T("Поддержка"))}</h3>
      <div class="support-head">
        <img src="support.png" alt="">
        <div><div class="lbl">${esc(T("Что-то не работает? Напишите нам"))}</div>
          <button class="link mail" id="sup-copy-text" title="${esc(T("Скопировать"))}">${esc(SUPPORT_EMAIL)}</button></div>
      </div>
      <div class="row gap support-actions">
        <button class="btn accent small" id="sup-mail">✉ ${esc(T("Написать"))}</button>
        <button class="btn small" id="sup-copy">${esc(T("Скопировать адрес"))}</button>
        <button class="btn small" id="sup-logs">${esc(T("Открыть логи"))}</button>
      </div>
      <div class="desc">${esc(T("Опишите проблему и приложите файл starfall-launcher.log из папки логов сборки — так мы быстрее разберёмся."))}</div>
    </div>
    <div class="sgroup" style="animation-delay:200ms"><h3>${esc(T("О лаунчере"))}</h3>
      ${row("Версия", `<span class="chip accent">${DISTRIBUTION_VERSION}</span>`)}
      ${row("Папка данных", `<button class="btn small" id="data-dir">${esc(T("Открыть"))}</button>`, "%APPDATA%\\StarfallLauncher")}
    </div>`;
  const root = $("#settings");
  VideoWallpaper.bind(root);
  UiAudio.bind(root);
  $("#sound-preview").onclick = () => UiAudio.play("preview");
  $$("[data-theme-pick]", root).forEach(b => b.onclick = async () => {
    const theme = b.dataset.themePick;
    await saveSettings(themePatch(theme));
    applyLook(); renderSettings();
  });
  $$(".srow", root).forEach((row, i) => {
    const label = row.querySelector(".lbl");
    if (!label) return;
    label.id = "setting-label-" + i;
    row.querySelectorAll("input,select,button.switch").forEach(c => c.setAttribute("aria-labelledby", label.id));
  });
  $$(".switch", root).forEach(b => { b.setAttribute("role", "switch"); b.setAttribute("aria-checked", String(!!S[b.dataset.sw])); });
  $$("select[data-k]", root).forEach(s => s.onchange = async () => {
    const patch = s.dataset.k === themeKey ? themePatch(s.value) : { [s.dataset.k]: s.value };
    await saveSettings(patch);
    if (s.dataset.k === "UiSoundPack") UiAudio.preload();
    if (s.dataset.k === "MainBuild") BUILDS.forEach(b => b.isMain = b.id === s.value);
    applyLook(); renderSettings(); renderNews();
  });
  $$("[data-sw]", root).forEach(b => b.onclick = () => {
    const key = b.dataset.sw;
    saveSettings({ [key]: !S[key] });
    applyLook();
    if (key === "IsraelMode" || key === "CustomBgTint") { if (key === "IsraelMode") SKIN.draft = null; renderSettings(); return; }
    b.classList.toggle("on", !!S[key]);
    b.setAttribute("aria-checked", String(!!S[key]));
  });
  $$("[data-seg]", root).forEach(b => b.onclick = () => {
    const key = b.dataset.seg, v = key === "Particles" ? +b.dataset.v : b.dataset.v;
    saveSettings({ [key]: v }); applyLook(); renderSettings();
  });
  $$("[data-r]", root).forEach(r => {
    const key = r.dataset.r, out = r.parentElement.querySelector(".rv");
    r.oninput = () => {
      S[key] = +r.value;
      out.textContent = key === "AnimSpeed" ? "×" + (+r.value).toFixed(2).replace(/\.?0+$/, "") : r.value + (key === "Radius" ? "px" : "%");
      applyLook();
    };
    r.onchange = () => saveSettings({ [key]: +r.value });
  });
  $$("[data-wall]", root).forEach(b => b.onclick = () => {
    saveSettings({ [wallpaperKey]: b.dataset.wall, VideoWallpaper: false });
    $$("[data-wall]", root).forEach(x => x.classList.toggle("sel", x === b));
    document.dispatchEvent(new Event("starfall:appearance"));
  });
  $$("[data-acc]", root).forEach(b => b.onclick = () => { saveSettings({ Accent: b.dataset.acc, ThemeAccent: false }); applyLook(); renderSettings(); });
  const customAccent = $("#acc-custom");
  if (customAccent) {
    customAccent.oninput = e => { S.Accent = e.target.value.toUpperCase(); S.ThemeAccent = false; applyLook(); };
    customAccent.onchange = e => { saveSettings({ Accent: e.target.value.toUpperCase(), ThemeAccent: false }); renderSettings(); };
  }
  $$("[data-gamma-k]", root).forEach(inp => {
    const k = inp.dataset.gammaK;
    inp.oninput = e => { S[k] = e.target.value.toUpperCase(); S.ThemeAccent = false; applyLook(); };
    inp.onchange = e => { saveSettings({ [k]: e.target.value.toUpperCase(), ThemeAccent: false }); applyLook(); };
  });
  const tintPick = $("#theme-tint-pick");
  if (tintPick) {
    tintPick.oninput = e => { S.ThemeTintColor = e.target.value.toUpperCase(); applyLook(); };
    tintPick.onchange = e => { saveSettings({ ThemeTintColor: e.target.value.toUpperCase() }); applyLook(); };
  }
  $$("[data-in]", root).forEach(i => i.onchange = () => saveSettings({ [i.dataset.in]: i.value.trim() }, false));
  const ram = $("#ram");
  ram.oninput = () => $("#ram-v").textContent = (ram.value / 1024).toFixed(1) + " GB";
  ram.onchange = () => saveSettings({ MaxRamMb: +ram.value });
  $("#pick-java").onclick = async () => {
    const p = await api("settings.pickFile", { filter: "Java|javaw.exe;java.exe" }).catch(fail);
    if (p) { await saveSettings({ JavaPath: p }); renderSettings(); }
  };
  if ($("#java-reset")) $("#java-reset").onclick = async () => { await saveSettings({ JavaPath: "" }); renderSettings(); };
  $("#pick-inst").onclick = async () => {
    const p = await api("settings.pickFolder", { start: S.instancesResolved }).catch(fail);
    if (p) { await saveSettings({ InstancesDir: p }); await reloadSettings(); await loadBuilds(); renderSettings(); }
  };
  $("#pick-upd").onclick = async () => {
    const p = await api("settings.pickFolder", { start: S.UpdateFolder }).catch(fail);
    if (p) { await saveSettings({ UpdateFolder: p }); renderSettings(); }
  };
  if ($("#pick-custom-font")) $("#pick-custom-font").onclick = async () => {
    try {
      const res = await api("settings.pickFont");
      if (res && res.dataUrl) {
        applyCustomFontFace(res.dataUrl);
        S.SmoothFont = "custom";
        S.CustomFontName = res.name || "custom-font";
        applyLook();
        renderSettings();
        toast(T("Шрифт загружен: ") + S.CustomFontName);
      }
    } catch (e) { fail(e); }
  };
  $("#upd-now").onclick = () => checkUpdates(false);
  $("#cf-link").onclick = () => api("open.url", { url: "https://console.curseforge.com/" });
  $("#data-dir").onclick = () => api("settings.openDataFolder");
  const copyMail = async () => { try { await api("support.copy"); toast(T("Адрес скопирован") + ": " + SUPPORT_EMAIL); } catch (e) { fail(e); } };
  $("#sup-copy").onclick = copyMail;
  $("#sup-copy-text").onclick = copyMail;
  $("#sup-mail").onclick = async () => {
    try { await api("support.mail"); }
    catch (e) { copyMail(); toast(T("Почтовое приложение не найдено — адрес скопирован, напишите с любой почты"), true); }
  };
  $("#sup-logs").onclick = () => api("support.logs", { id: S.MainBuild }).catch(fail);
  BG.previews(root);
}
let CF_BUILTIN = false; // a CurseForge key is built into this launcher: no setup needed
async function reloadSettings() {
  try {
    S = {...await api("settings.get"), ...readUiPreferences()};
    try { CF_BUILTIN = !!(await api("catalog.cfReady")) && !S.CurseForgeKey; } catch { }
    if (!S.UpdateRepo?.trim()) await saveSettings({UpdateRepo: UPDATE_REPO});
    if (!S.ThemeWallpaperV2) {
      const theme = S.Theme || "dark";
      const wallpaper = (!S.Wallpaper || S.Wallpaper === PREVIOUS_WALLPAPER[theme]) ? THEME_WALLPAPER[theme] : S.Wallpaper;
      await saveSettings({Wallpaper: wallpaper || "space", ThemeWallpaperV2:true});
    }
  } catch (e) { fail(e); }
}

/* ================================================================ boot */
(async function boot() {
  await reloadSettings();
  applyLook();
  if (S.UiSounds) UiAudio.preload();
  renderNews();
  $("#sidefoot").textContent = "Starfall Launcher " + DISTRIBUTION_VERSION;
  await loadAccounts();
  await loadBuilds();
  await refreshPlay();
  $("#sidebar").inert = false;
  $("#content").inert = false;
  document.documentElement.dataset.ready = "true";
  if (S.AutoUpdate) checkUpdates(true);
  // friends badge: number of queued requests
  try { FR = await api("friends.get"); const n = FR.friends.length; if (n) { $("#friends-badge").textContent = n; $("#friends-badge").classList.remove("hidden"); } } catch { }
})();

/* ================================================================ mock (browser preview only) */
function MOCK(method, a) {
  const M = window.__mock || (window.__mock = {
    settings: { Language: "auto", Theme: "dark", Accent: "#5B8CFF", MaxRamMb: 4096, CloseOnLaunch: false, AutoUpdate: true, UpdateFolder: "C:\\Users\\you\\Desktop\\Starfall Client", UpdateRepo: "", CurseForgeKey: "", JavaPath: "", InstancesDir: "", MainBuild: "starfall client", StarfallVersion: "latest", Wallpaper: "space", Style: "smooth", AnimSpeed: 1, Particles: 2, PanelOpacity: 85, Radius: 12, ReduceMotion: false, ShowNews: true, instancesResolved: "C:\\Users\\you\\AppData\\Roaming\\StarfallLauncher\\instances", gameDir: "C:\\Users\\you\\AppData\\Roaming\\StarfallLauncher\\game", launcherVersion: "1.2.0", defaultRepo: "" },
    acc: { accounts: [], active: null },
    builds: [
      { id: "starfall client", name: "starfall client", minecraft: "1.21.11", loader: "fabric", loaderVersion: "0.18.1", mods: 9, resourcepacks: 1, shaders: 2, starfall: "1.0.7", lastLaunch: Date.now() - 3600e3, isMain: true },
      { id: "survival", name: "Survival+", minecraft: "1.21.4", loader: "fabric", loaderVersion: "0.16.10", mods: 42, resourcepacks: 3, shaders: 1, starfall: null, lastLaunch: null, isMain: false },
    ],
    friends: { where: { Steve_Pro: { kind: "server", address: "play.example.net" }, Alex2010: { kind: "single", address: "" } }, online: { Steve_Pro: true, Alex2010: true }, friends: ["Steve_Pro", "Alex2010", "NightFox"], outgoing: ["Builder_7"], chats: { Steve_Pro: [{ m: false, t: "го на сервер?", at: Date.now() - 6e5 }, { m: true, t: "иду, 5 минут", at: Date.now() - 5e5 }] }, configFound: true },
  });
  const ok = v => new Promise(r => setTimeout(() => r(JSON.parse(JSON.stringify(v))), 120));
  const a0 = () => Math.random().toString(16).slice(2);
  const argName = () => { if (!/^[A-Za-z0-9_]{3,16}$/.test(a.name || "")) throw new Error("Ник: 3–16 символов"); return a.name; };
  switch (method) {
    case "settings.get": return ok({ ...M.settings });
    case "settings.set": Object.assign(M.settings, a); return ok(null);
    case "builds.hdr": { const b = M.builds.find(x => x.id === a.id); b.hdr = !!a.on; return ok({ on: b.hdr, windowsSupported: true, windowsEnabled: false }); }
    case "builds.list": return ok(M.builds.map(b => ({ ...b, isMain: b.id === M.settings.MainBuild })));
    case "builds.create": {
      const id = "build-" + a0();
      M.builds.push({id,name:a.name,minecraft:a.minecraft,loader:a.loader || "fabric",mods:0,
        resourcepacks:0,shaders:0,starfall:a.type === "starfall" ? DISTRIBUTION_VERSION : null});
      return ok(id);
    }
    case "builds.updateStarfall": {
      const b = M.builds.find(b => b.id === a.id);
      if (b) b.starfall = DISTRIBUTION_VERSION;
      return ok(DISTRIBUTION_VERSION);
    }
    case "builds.setMain": M.settings.MainBuild = a.id; return ok(null);
    case "builds.content": return ok(Array.from({ length: a.kind === "mod" ? 9 : 2 }, (_, i) => ({ file: `${a.kind}-${i}.jar`, name: ["sodium", "lithium", "fabric-api", "starfall-client-1.0.7", "iris", "modmenu", "krypton", "ferritecore", "entityculling"][i] + ".jar", enabled: i !== 5, size: 1048576 * (i + 1) })));
    case "play.info": return ok({ releases: [{ version: DISTRIBUTION_VERSION, minecraft: "1.21.11" }, { version: "1.1.8", minecraft: "1.21.11" }, { version: "1.0.13", minecraft: "1.16.5" }, { version: "1.0.13", minecraft: "1.8.9" }], supported: ["1.21.11", "1.16.5", "1.8.9"], main: M.settings.MainBuild, running: false });
    case "play.checkUpdates": case "update.check": return ok({ clients: 0, launcher: null, configured: true });
    case "play.launch": return ok("1.0.7");
    case "servers.saved": return ok(M.saved || (M.saved = ["mc.hypixel.net"]));
    case "servers.add": (M.saved || (M.saved = [])).push(a.address); return ok(true);
    case "servers.ping": return a.address.includes("2b2t") ? Promise.reject(new Error("offline"))
      : ok({ online: 1000 + a.address.length * 731, max: 20000, motd: "§6§lСервер §f" + a.address + "\n§aЗаходи играть!", favicon: null, version: "Velocity 1.8-1.21", ping: 40 + a.address.length });
    case "mc.versions": return ok(["1.21.11", "1.21.10", "1.21.4", "1.20.1"]);
    case "catalog.search": return ok({ total: 30, hits: Array.from({ length: 12 }, (_, i) => ({ id: "p" + i, title: (a.kind === "shader" ? "Shader " : "Project ") + (a.offset + i + 1), description: "Описание проекта из каталога " + a.source + ", пример текста для превью.", icon: null, author: "author" + i, downloads: 123456 * (i + 1), source: a.source })) });
    case "catalog.install": return ok({});
    case "support.copy": case "support.logs": case "builds.open": return ok(null);
    case "support.mail": return Promise.reject(new Error("NO_MAIL_APP"));
    case "accounts.list": return ok(M.acc);
    case "admin.me": return ok(M.admin ? { role: M.admin.role, canOp: M.admin.canOp } : { role: null, ban: M.ban || null });
    case "admin.panel": return ok(M.admin);
    case "admin.op": M.admin.admins.push({ uuid: a0(), name: argName(), canOp: a.canOp, by: "Owner", mine: true }); return ok(M.admin);
    case "admin.deop": M.admin.admins = M.admin.admins.filter(x => x.uuid !== a.uuid); return ok(M.admin);
    case "admin.ban": M.admin.bans.unshift({ key: argName().toLowerCase(), name: a.name, reason: a.reason, until: a.hours ? Date.now() + a.hours * 3600e3 : 0, by: "Owner", mine: true }); return ok(M.admin);
    case "admin.addOwner": M.admin.admins.splice(1, 0, { uuid: a0(), name: argName(), owner: true }); return ok(M.admin);
    case "admin.unban": M.admin.bans = M.admin.bans.filter(x => x.key !== a.key); return ok(M.admin);
    case "accounts.skinInfo": return ok({ supported: true, url: null, variant: "classic", capes: [{ id: "c1", alias: "Migrator", url: null, active: false }] });
    case "accounts.setCape": return ok({ supported: true, url: null, variant: "classic", capes: [{ id: "c1", alias: "Migrator", url: null, active: !!a.id }] });
    case "starfall.cosmetics": return ok({ builds: 1, hat: 7, wings: 0, aura: 4 });
    case "starfall.setCosmetics": return ok(1);
    case "profile.get": case "profile.skin": case "profile.cosmetics": {
      const key = "starfall.mock.profile." + a.account;
      const profile = JSON.parse(localStorage.getItem(key) || "{}");
      if (method === "profile.skin") {
        profile.skin = a.png;
        profile.slim = a.variant === "slim";
      }
      if (method === "profile.cosmetics") profile.cosmetics = {hat:a.hat,wings:a.wings,aura:a.aura};
      if (method !== "profile.get") localStorage.setItem(key,JSON.stringify(profile));
      return ok(profile);
    }
    case "accounts.pickSkin": return ok(null);
    case "accounts.setSkin": case "accounts.resetSkin": return ok({ supported: true, url: null, variant: a.variant || "classic" });
    case "accounts.addOffline": { const a = { uuid: "u" + a0(), name: argName(), type: "offline" }; M.acc.accounts.push(a); M.acc.active = a.uuid; return ok(M.acc); }
    case "accounts.loginMicrosoft": { const a = { uuid: "m" + a0(), name: "Player_MS", type: "msa" }; M.acc.accounts.push(a); M.acc.active = a.uuid; return ok(M.acc); }
    case "accounts.select": M.acc.active = a.uuid; return ok(M.acc);
    case "accounts.remove": M.acc.accounts = M.acc.accounts.filter(x => x.uuid !== a.uuid); if (M.acc.active === a.uuid) M.acc.active = (M.acc.accounts[0] || {}).uuid || null; return ok(M.acc);
    case "friends.get": return ok(JSON.parse(JSON.stringify(M.friends)));
    case "friends.request": M.friends.outgoing.push(a.name); return ok(a.name);
    case "friends.remove": M.friends.friends = M.friends.friends.filter(n => n !== a.name); M.friends.outgoing = M.friends.outgoing.filter(n => n !== a.name); return ok(null);
    default: return ok(null);
  }
}

