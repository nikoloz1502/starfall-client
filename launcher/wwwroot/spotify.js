"use strict";

(() => {
  const spotifyOrigin = "https://open.spotify.com";
  const storageKey = "starfall.musicLink";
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
    // 1. Spotify URI or URL
    const uri = value.match(uriPattern);
    if (uri) {
      const [type, id] = uri.slice(1);
      return {
        provider: "spotify",
        url: `${spotifyOrigin}/${type}/${id}`,
        embed: `${spotifyOrigin}/embed/${type}/${id}`,
        height: type === "track" || type === "episode" ? "152" : "352",
        openLabel: T("Открыть Spotify")
      };
    }
    try {
      const url = new URL(value);
      if (url.username || url.password) return null;
      if (url.origin === spotifyOrigin) {
        const path = url.pathname.match(pathPattern);
        if (!path) return null;
        const [type, id] = path.slice(1);
        return {
          provider: "spotify",
          url: `${spotifyOrigin}/${type}/${id}`,
          embed: `${spotifyOrigin}/embed/${type}/${id}`,
          height: type === "track" || type === "episode" ? "152" : "352",
          openLabel: T("Открыть Spotify")
        };
      }
      // 2. SoundCloud URL (track, playlist/sets, artist, on.soundcloud.com)
      const host = url.hostname.toLowerCase();
      if (host === "soundcloud.com" || host === "www.soundcloud.com" || host === "m.soundcloud.com" || host === "on.soundcloud.com") {
        const cleanUrl = `https://${host === "m.soundcloud.com" ? "soundcloud.com" : host}${url.pathname}`;
        const accentHex = (getComputedStyle(document.documentElement).getPropertyValue("--accent") || "#7C9CFF").trim().replace("#", "");
        const isSet = url.pathname.includes("/sets/");
        return {
          provider: "soundcloud",
          url: cleanUrl,
          embed: `https://w.soundcloud.com/player/?url=${encodeURIComponent(cleanUrl)}&color=%23${encodeURIComponent(accentHex || "7C9CFF")}&auto_play=false&hide_related=true&show_comments=false&show_user=true&show_reposts=false&show_teaser=false&visual=true`,
          height: isSet ? "360" : "180",
          openLabel: T("Открыть SoundCloud")
        };
      }
      return null;
    } catch { return null; }
  }

  try { input.value = localStorage.getItem(storageKey) || localStorage.getItem("starfall.spotifyLink") || ""; } catch {}

  $("#spotify-form").addEventListener("submit", event => {
    event.preventDefault();
    const item = parse(input.value.trim());
    input.setAttribute("aria-invalid", String(!item));
    status.hidden = Boolean(item);
    if (!item) {
      status.textContent = T("Вставь ссылку на трек или плейлист из Spotify или SoundCloud.");
      input.focus();
      return;
    }
    try { localStorage.setItem(storageKey, item.url); } catch {}
    open.href = item.url;
    open.textContent = item.openLabel;
    const frame = document.createElement("iframe");
    frame.title = item.provider === "soundcloud" ? "SoundCloud" : "Spotify";
    frame.height = item.height;
    frame.allow = "autoplay; clipboard-write; encrypted-media; fullscreen; picture-in-picture";
    frame.setAttribute("sandbox", "allow-scripts allow-same-origin allow-popups allow-popups-to-escape-sandbox");
    frame.referrerPolicy = "no-referrer";
    frame.src = item.embed;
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
