/* ================================================================ servers tab
   Popular servers like in LabyMod: "Играть" joins right away (the game does not put the server in your list),
   "Добавить" saves it to the build's server list. Status (online, ping, icon) comes from a live ping. */
const SERVERS = [
  { name: "FunTime", address: "play.funtime.su", tag: "Анархия", langs: ["ru", "en"] },
  { name: "ReallyWorld", address: "mc.reallyworld.ru", tag: "Анархия", langs: ["ru"] },
  { name: "SpookyTime", address: "mc.spookytime.net", tag: "Анархия", langs: ["ru"] },
  { name: "HolyWorld", address: "mc.holyworld.ru", tag: "Анархия", langs: ["ru"] },
  { name: "MineBlaze", address: "mc.mineblaze.ru", tag: "Выживание", langs: ["ru"] },
  { name: "DexLand", address: "mc.dexland.org", tag: "Мини-игры", langs: ["ru"] },
  { name: "MasedWorld", address: "mc.masedworld.net", tag: "Выживание", langs: ["ru"] },
  { name: "MineLand", address: "mc.mineland.net", tag: "Мини-игры", langs: ["ru"] },
  { name: "AresMine", address: "mc.aresmine.ru", tag: "Анархия", langs: ["ru"] },
  { name: "SaturnX", address: "mc.saturn-x.space", tag: "Анархия", langs: ["ru"] },
  { name: "TeslaCraft", address: "mc.teslacraft.ru", tag: "PvP", langs: ["ru"] },
  { name: "FP", address: "join.fpmc.pro", tag: "Выживание", langs: ["ru"] },
  { name: "MineLandy", address: "mc.minelandy.com", tag: "Анархия", langs: ["ru"] },
  { name: "LuckyDayz", address: "mc.luckydayz.ru", tag: "Выживание", langs: ["ru"] },
  { name: "SpotyMC", address: "mc.spotymc.ru", tag: "Анархия", langs: ["ru"] },
  { name: "Hypixel", address: "mc.hypixel.net", tag: "Мини-игры", langs: ["en"], licensed: true },
  { name: "Minemen Club", address: "minemen.club", tag: "PvP", langs: ["en"], licensed: true },
  { name: "Minehut", address: "minehut.com", tag: "Мини-игры", langs: ["en"], licensed: true },
  { name: "PikaNetwork", address: "play.pika-network.net", tag: "Мини-игры", langs: ["en"] },
  { name: "Complex Gaming", address: "hub.mc-complex.com", tag: "Выживание", langs: ["en"] },
  { name: "WildPrison", address: "play.wildprison.net", tag: "Тюрьма", langs: ["en"] },
  { name: "Minecadia", address: "play.minecadia.com", tag: "PvP", langs: ["en"], licensed: true },
  { name: "AkumaMC", address: "play.akumamc.net", tag: "Мини-игры", langs: ["en"] },
  { name: "Wynncraft", address: "play.wynncraft.com", tag: "RPG", langs: ["en"], licensed: true },
  { name: "ManaCube", address: "play.manacube.com", tag: "Скайблок", langs: ["en"] },
  { name: "2b2t", address: "2b2t.org", tag: "Анархия", langs: ["en"], licensed: true },
  { name: "CubeCraft", address: "play.cubecraft.net", tag: "Мини-игры", langs: ["en"], licensed: true },
  { name: "Hoplite", address: "hoplite.gg", tag: "PvP", langs: ["en"], licensed: true },
  { name: "JartexNetwork", address: "jartexnetwork.com", tag: "Мини-игры", langs: ["en"] },
  { name: "OPBlocks", address: "play.opblocks.com", tag: "Скайблок", langs: ["en"], licensed: true },
  { name: "FadeCloud", address: "fadecloud.com", tag: "Скайблок", langs: ["en"] },
  { name: "BlocksMC", address: "blocksmc.com", tag: "Мини-игры", langs: ["en"] },
  { name: "Cosmic Sky", address: "cosmicsky.com", tag: "Скайблок", langs: ["en"], licensed: true },
  { name: "MCC Island", address: "play.mccisland.net", tag: "Мини-игры", langs: ["en"], licensed: true },
  { name: "ExtremeCraft", address: "play.extremecraft.net", tag: "Выживание", langs: ["en"] },
  { name: "Stray", address: "stray.gg", tag: "PvP", langs: ["en"], licensed: true },
  { name: "Purple Prison", address: "purpleprison.net", tag: "Тюрьма", langs: ["en"], licensed: true },
  { name: "Applemc", address: "play.applemc.fun", tag: "Мини-игры", langs: ["en"] },
  { name: "Gamster", address: "gamster.org", tag: "Мини-игры", langs: ["en"] },
  { name: "Vortex Network", address: "play.vortexnetwork.net", tag: "Мини-игры", langs: ["en"] },
  { name: "EarthMC", address: "org.earthmc.net", tag: "Выживание", langs: ["en"], licensed: true },
  { name: "Lifesteal SMP", address: "play.lifestealsmp.com", tag: "Выживание", langs: ["en"] },
  { name: "Lemon Cloud", address: "play.lemoncloud.net", tag: "Выживание", langs: ["en"], licensed: true },
  { name: "MineSuperior", address: "play.minesuperior.com", tag: "Выживание", langs: ["en"] },
  { name: "PvP Legacy", address: "pvplegacy.net", tag: "PvP", langs: ["en"], licensed: true },
  { name: "Minewind", address: "minewind.com", tag: "Анархия", langs: ["en"] },
  { name: "Lifesteal Network", address: "lifesteal.net", tag: "Выживание", langs: ["en"], licensed: true },
  { name: "InvadedLands", address: "play.invadedlands.net", tag: "PvP", langs: ["en"], licensed: true },
  { name: "SaicoPvP", address: "play.saicopvp.com", tag: "PvP", langs: ["en"], licensed: true },
  { name: "Mineplex", address: "us.mineplex.com", tag: "Мини-игры", langs: ["en"], licensed: true },
  { name: "SkyBlock Network", address: "skyblock.net", tag: "Скайблок", langs: ["en"], licensed: true },
  { name: "Foxcraft", address: "play.foxcraft.net", tag: "Мини-игры", langs: ["en"] },
  { name: "9b9t", address: "9b9t.com", tag: "Анархия", langs: ["en"] },
  { name: "PvPWars", address: "play.pvpwars.net", tag: "PvP", langs: ["en"], licensed: true },
  { name: "Ghostly", address: "ghostly.live", tag: "PvP", langs: ["en"], licensed: true },
  { name: "Origin Realms", address: "play.originrealms.com", tag: "RPG", langs: ["en"], licensed: true },
  { name: "6b6t", address: "6b6t.org", tag: "Анархия", langs: ["en"] },
  { name: "Bedwars Practice", address: "bedwarspractice.club", tag: "PvP", langs: ["en"], licensed: true },
  { name: "PvP Land", address: "pvp.land", tag: "PvP", langs: ["en"], licensed: true },
  { name: "8b8t", address: "8b8t.me", tag: "Анархия", langs: ["en"] },
  { name: "Constantiam", address: "constantiam.net", tag: "Анархия", langs: ["en"], licensed: true },
  { name: "GrieferGames", address: "griefergames.net", tag: "Выживание", langs: ["de"] },
  { name: "GommeHD", address: "gommehd.net", tag: "Мини-игры", langs: ["de"], licensed: true },
  { name: "Cytooxien", address: "cytooxien.de", tag: "Мини-игры", langs: ["de"], licensed: true },
  { name: "Twerion", address: "mc.twerion.net", tag: "Мини-игры", langs: ["de"] },
  { name: "Timolia", address: "timolia.de", tag: "Мини-игры", langs: ["de"], licensed: true },
  { name: "Cubeside", address: "cubeside.de", tag: "Выживание", langs: ["de"], licensed: true },
  { name: "Universocraft", address: "mc.universocraft.com", tag: "Мини-игры", langs: ["es"] },
  { name: "HylexMC", address: "mc.hylexmc.net", tag: "Мини-игры", langs: ["es"] },
  { name: "MineLatino", address: "play.minelatino.com", tag: "Мини-игры", langs: ["es"] },
  { name: "LibreCraft", address: "mc.librecraft.com", tag: "Мини-игры", langs: ["es"] },
  { name: "Craftlandia", address: "jogar.craftlandia.com.br", tag: "Выживание", langs: ["pt"] },
  { name: "Mush", address: "jogar.mush.com.br", tag: "Мини-игры", langs: ["pt"] },
  { name: "BawMC", address: "bawmc.net", tag: "Мини-игры", langs: ["pt"] },
  { name: "MundoMC", address: "mundomc.net", tag: "Выживание", langs: ["pt"] },
  { name: "BrasilCraft", address: "jogarbrasilcraft.com", tag: "Выживание", langs: ["pt"] },
  { name: "Rapy.pl", address: "mc.rapy.pl", tag: "Выживание", langs: ["pl"] },
  { name: "CraftCube", address: "craftcube.pl", tag: "Мини-игры", langs: ["pl"] },
  { name: "Mineplay", address: "mineplay.pl", tag: "Мини-игры", langs: ["pl"] },
  { name: "Rinaorc", address: "mc.rinaorc.com", tag: "Мини-игры", langs: ["fr"] },
  { name: "Minemalia", address: "play.minemalia.com", tag: "Мини-игры", langs: ["fr"] },
  { name: "ZenitMC", address: "oyna.zenitmc.com", tag: "PvP", langs: ["tr"] },
  { name: "MC4FUN", address: "mp.mc4fun.net", tag: "Выживание", langs: ["tr"] },
  { name: "RebornCraft", address: "play.reborncraft.pw", tag: "Выживание", langs: ["tr"] },
  { name: "CraftLuna", address: "oyna.craftluna.com", tag: "Выживание", langs: ["tr"] },
  { name: "projects.gg", address: "mc.projects.gg", tag: "Выживание", langs: ["tr"] },
  { name: "Navelya", address: "play.navelya.net", tag: "PvP", langs: ["tr"] },
  { name: "Provanas", address: "play.provanas.com", tag: "Выживание", langs: ["tr"] },
  { name: "AtlantikMC", address: "oyna.atlantikmc.com", tag: "Выживание", langs: ["tr"] },
];
/** Server languages in chip order, named in their own language. */
const SERVER_LANGS = [["ru", "Русские"], ["en", "English"], ["de", "Deutsch"], ["es", "Español"], ["pt", "Português"], ["pl", "Polski"], ["fr", "Français"], ["tr", "Türkçe"]];
let srvLang = localStorage.getItem("starfall.serversLang") || "";
const srvStatus = {};   // address -> {online,max,motd,favicon,version,ping} | {error}
let srvSaved = new Set();
let srvPinged = 0;

const MC_COLORS = { 0: "#000", 1: "#00a", 2: "#0a0", 3: "#0aa", 4: "#a00", 5: "#a0a", 6: "#fa0", 7: "#aaa", 8: "#555", 9: "#55f",
  a: "#5f5", b: "#5ff", c: "#f55", d: "#f5f", e: "#ff5", f: "#fff" };
function motdHtml(text) {
  let out = "", color = null, bold = false, buf = "";
  const flush = () => {
    if (!buf) return;
    out += `<span style="${color ? `color:${color};` : ""}${bold ? "font-weight:700;" : ""}">${esc(buf)}</span>`;
    buf = "";
  };
  const s = String(text || "");
  for (let i = 0; i < s.length; i++) {
    if (s[i] !== "§" || i + 1 >= s.length) { buf += s[i]; continue; }
    flush();
    const c = s[i + 1].toLowerCase();
    if (c === "#" && /^[0-9a-f]{6}$/i.test(s.substr(i + 2, 6))) { color = "#" + s.substr(i + 2, 6); i += 7; continue; }
    if (MC_COLORS[c]) { color = MC_COLORS[c]; bold = false; }
    else if (c === "l") bold = true;
    else if (c === "r") { color = null; bold = false; }
    i++;
  }
  flush();
  return out.replace(/\n/g, "<br>");
}

function srvBuild() { return $("#srv-build").value; }

async function renderServers() {
  const pick = $("#srv-build");
  const list = typeof sortedBuilds === "function" ? sortedBuilds() : BUILDS;
  const keep = pick.value || localStorage.getItem("starfall.serversBuild") || (BUILDS.find(b => b.isMain) || {}).id || "";
  pick.innerHTML = list.map(b => `<option value="${esc(b.id)}">${esc(b.name)} · ${esc(b.minecraft)}</option>`).join("");
  if (list.some(b => b.id === keep)) pick.value = keep;
  await loadSaved();
  drawLangChips();
  drawServers();
  if (Date.now() - srvPinged > 60000) pingAll();
}

async function loadSaved() {
  srvSaved = new Set();
  if (!srvBuild()) return;
  try { (await api("servers.saved", { build: srvBuild() }) || []).forEach(a => srvSaved.add(String(a).toLowerCase())); } catch { }
}

function pingAll() {
  srvPinged = Date.now();
  // servers on screen first, at most 12 pings at a time (the list is long now)
  const shown = new Set(shownServers().map(([s]) => s));
  const queue = [...SERVERS.filter(s => shown.has(s)), ...SERVERS.filter(s => !shown.has(s))];
  const next = () => {
    const s = queue.shift();
    if (!s) return;
    api("servers.ping", { address: s.address })
      .then(r => { srvStatus[s.address] = r; })
      .catch(() => { srvStatus[s.address] = { error: true }; })
      .finally(() => { updateCard(s); next(); });
  };
  for (let i = 0; i < 12; i++) next();
}

function cardHtml(s, i, n = 0) {
  const st = srvStatus[s.address];
  const saved = srvSaved.has(s.address.toLowerCase());
  const icon = st && st.favicon ? `<img src="${esc(st.favicon)}" alt="">` : `<div class="noimg">${esc(s.name[0])}</div>`;
  const online = !st ? `<span class="srv-dot wait"></span>${esc(T("проверяю…"))}`
    : st.error ? `<span class="srv-dot off"></span>${esc(T("не отвечает"))}`
    : `<span class="srv-dot on"></span>${fmtNum(st.online)} ${esc(T("онлайн"))}${st.ping >= 0 ? ` · ${st.ping} ${esc(T("мс"))}` : ""}`;
  return `<div class="srv-card" data-srv="${i}" style="animation-delay:${Math.min(n, 20) * 20}ms">
    ${icon}
    <div class="srv-main">
      <div class="srv-head"><span class="ptitle">${esc(s.name)}</span><span class="srv-tag">${esc(T(s.tag))}</span>${s.licensed ? `<span class="srv-tag lic" title="${esc(T("Нужен лицензионный аккаунт"))}">${esc(T("Лицензия"))}</span>` : ""}</div>
      <div class="srv-motd">${st && st.motd ? motdHtml(st.motd) : `<span class="srv-addr">${esc(s.address)}</span>`}</div>
      <div class="srv-foot"><span>${online}</span>${st && st.version ? `<span class="srv-ver" title="${esc(st.version)}">${esc(st.version.replace(/§./g, "").slice(0, 32))}</span>` : ""}</div>
    </div>
    <div class="srv-actions">
      <button class="btn small accent" data-play="${i}">${esc(T("Играть"))}</button>
      <button class="btn small" data-add="${i}" ${saved ? "disabled" : ""}>${esc(saved ? T("В списке ✓") : T("Добавить"))}</button>
    </div>
  </div>`;
}

function shownServers() {
  return SERVERS.map((s, i) => [s, i]).filter(([s]) => srvLang === "all" || s.langs.includes(srvLang));
}

function drawLangChips() {
  if (!srvLang) srvLang = SERVER_LANGS.some(([c]) => c === LANG) ? LANG : "all"; // first visit: the launcher language
  const chip = (code, label) => `<button class="srv-chip${srvLang === code ? " on" : ""}" data-lang="${code}">${esc(label)}</button>`;
  $("#srv-langs").innerHTML = chip("all", T("Все")) + SERVER_LANGS.map(([c, l]) => chip(c, l)).join("");
  $$("#srv-langs [data-lang]").forEach(b => b.onclick = () => {
    srvLang = b.dataset.lang;
    localStorage.setItem("starfall.serversLang", srvLang);
    drawLangChips();
    drawServers();
  });
}

function drawServers() {
  $("#srv-grid").innerHTML = shownServers().map(([s, i], n) => cardHtml(s, i, n)).join("");
  bindCards($("#srv-grid"));
}

function updateCard(s) {
  const i = SERVERS.indexOf(s);
  const old = $(`#srv-grid [data-srv="${i}"]`);
  if (!old) return;
  const tmp = document.createElement("div");
  tmp.innerHTML = cardHtml(s, i);
  const card = tmp.firstElementChild;
  card.style.animation = "none";
  old.replaceWith(card);
  bindCards(card);
}

function bindCards(root) {
  $$("[data-play]", root).forEach(b => b.onclick = () => joinServer(SERVERS[+b.dataset.play], b));
  $$("[data-add]", root).forEach(b => b.onclick = () => addServer(SERVERS[+b.dataset.add], b));
}

function needBuild() {
  if (srvBuild()) return false;
  toast(T("Сначала создайте сборку"), true);
  showTab("builds");
  return true;
}

async function joinServer(s, btn) {
  if (needBuild()) return;
  const id = srvBuild();
  if (updatingBuilds.has(id)) { toast(T("Дождись обновления клиента."), true); return; }
  if (!ACC.active) return openAccounts();
  const label = btn.textContent;
  btn.disabled = true; btn.textContent = "…";
  try {
    await api("play.launch", { id, server: s.address });
    INFO.running = true;
    updatePlayButton();
    toast(T("Захожу на") + " " + s.name + "…");
  } catch (e) { fail(e); }
  btn.disabled = false; btn.textContent = label;
}

async function addServer(s, btn) {
  if (needBuild()) return;
  btn.disabled = true;
  try {
    const st = srvStatus[s.address];
    await api("servers.add", { build: srvBuild(), name: s.name, address: s.address, favicon: st && st.favicon || null });
    srvSaved.add(s.address.toLowerCase());
    btn.textContent = T("В списке ✓");
    toast(s.name + " " + T("добавлен в список серверов"));
  } catch (e) { fail(e); btn.disabled = false; }
}

function customServer() {
  const address = $("#srv-address").value.trim();
  if (!address) { toast(T("Введите адрес сервера"), true); $("#srv-address").focus(); return null; }
  return { name: address, address };
}

$("#srv-build").onchange = async () => {
  localStorage.setItem("starfall.serversBuild", srvBuild());
  await loadSaved();
  drawServers();
};
$("#srv-refresh").onclick = () => { for (const k in srvStatus) delete srvStatus[k]; drawServers(); pingAll(); };
$("#srv-play").onclick = () => { const s = customServer(); if (s) joinServer(s, $("#srv-play")); };
$("#srv-add").onclick = async () => {
  const s = customServer(), btn = $("#srv-add");
  if (!s) return;
  btn.disabled = true;
  try { srvStatus[s.address] = await api("servers.ping", { address: s.address }); } catch { }
  await addServer(s, btn);
  btn.disabled = false;
  btn.textContent = T("Добавить");
};
$("#srv-address").onkeydown = e => { if (e.key === "Enter") $("#srv-play").click(); };
