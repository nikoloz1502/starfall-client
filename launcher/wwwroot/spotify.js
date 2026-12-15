"use strict";

(() => {
  const origin = "https://open.spotify.com";
  const storageKey = "starfall.spotifyLink";
  const input = $("#spotify-link");
  const status = $("#spotify-error");
  const player = $("#spotify-player");
  const open = $("#spotify-open");
  const stop = $("#spotify-stop");
  const itemPattern = "(track|album|playlist|artist|show|episode)";
  const idPattern = "([A-Za-z0-9]{22})";
  const uriPattern = new RegExp(`^spotify:${itemPattern}:${idPattern}$`);
  const pathPattern = new RegExp(`^/(?:intl-[a-zA-Z-]+/)?(?:embed/)?${itemPattern}/${idPattern}/?$`);

  function parse(value) {
    const uri = value.match(uriPattern);
    if (uri) return uri.slice(1);
    try {
      const url = new URL(value);
      if (url.origin !== origin || url.username || url.password) return null;
      const path = url.pathname.match(pathPattern);
      return path ? path.slice(1) : null;
    } catch { return null; }
  }

  try { input.value = localStorage.getItem(storageKey) || ""; } catch {}

  $("#spotify-form").addEventListener("submit", event => {
    event.preventDefault();
    const item = parse(input.value.trim());
    input.setAttribute("aria-invalid", String(!item));
    status.hidden = Boolean(item);
    if (!item) {
      status.textContent = T("Вставь ссылку из меню «Поделиться» в Spotify.");
      input.focus();
      return;
    }
    const [type, id] = item;
    const content = `${type}/${id}`;
    const url = `${origin}/${content}`;
    try { localStorage.setItem(storageKey, url); } catch {}
    open.href = url;
    const frame = document.createElement("iframe");
    frame.title = "Spotify";
    frame.height = type === "track" || type === "episode" ? "152" : "352";
    frame.allow = "autoplay; clipboard-write; encrypted-media; fullscreen; picture-in-picture";
    frame.setAttribute("sandbox", "allow-scripts allow-same-origin allow-popups allow-popups-to-escape-sandbox");
    frame.referrerPolicy = "no-referrer";
    frame.src = `${origin}/embed/${content}`;
    player.replaceChildren(frame);
    player.hidden = stop.hidden = false;
  });

  input.addEventListener("input", () => {
    input.removeAttribute("aria-invalid");
    status.hidden = true;
  });
  stop.addEventListener("click", () => {
    player.replaceChildren();
    player.hidden = stop.hidden = true;
    input.focus();
  });
  open.addEventListener("click", event => {
    if (!HOST) return;
    event.preventDefault();
    api("open.url", {url: open.href}).catch(fail);
  });
})();
