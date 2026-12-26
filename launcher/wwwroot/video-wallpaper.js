"use strict";

const VideoWallpaper = (() => {
  const video = $("#video-bg");
  const reducedMotion = matchMedia("(prefers-reduced-motion: reduce)");
  const storageError = "Не удалось сохранить видео на этом компьютере.";
  const mediaError = "Не удалось открыть видео. Попробуй MP4 (H.264) или WebM.";
  const storage = new Promise((resolve, reject) => {
    const request = indexedDB.open("starfall-wallpaper", 1);
    request.onupgradeneeded = () => request.result.createObjectStore("videos");
    request.onsuccess = () => resolve(request.result);
    request.onerror = request.onblocked = () => reject(new Error(storageError));
  });
  let record = null;
  let currentUrl = "";
  let failed = false;
  let loaded = false;
  let changing = false;
  let playRequest = null;

  async function store(mode, action) {
    const db = await storage;
    return new Promise((resolve, reject) => {
      const transaction = db.transaction("videos", mode);
      const request = action(transaction.objectStore("videos"));
      transaction.oncomplete = () => resolve(request.result);
      transaction.onabort = transaction.onerror = () => reject(new Error(storageError));
    });
  }

  function visible(show) {
    document.documentElement.dataset.videoBg = show ? "on" : "off";
    if (video.hidden === !show) return;
    video.hidden = !show;
    document.dispatchEvent(new Event("starfall:video"));
  }

  function pause() {
    video.pause();
    playRequest = null;
  }

  function clearSource() {
    pause();
    visible(false);
    if (currentUrl) {
      video.removeAttribute("src");
      video.load();
      URL.revokeObjectURL(currentUrl);
      currentUrl = "";
    }
    failed = false;
  }

  function sync() {
    const useVideo = !!record && S.VideoWallpaper && !israelLook() && !document.hidden && !failed;
    if (!useVideo) {
      if (currentUrl && !S.VideoWallpaper) clearSource();
      else pause();
      visible(false);
      return;
    }
    video.muted = true;
    if (!currentUrl) {
      currentUrl = URL.createObjectURL(record.blob);
      video.preload = "auto";
      video.src = currentUrl;
      video.load();
    }
    const ready = video.readyState >= HTMLMediaElement.HAVE_CURRENT_DATA;
    visible(ready);
    if (S.ReduceMotion || reducedMotion.matches || !document.hasFocus()) {
      pause();
      return;
    }
    if (ready && video.paused && !playRequest) {
      const request = video.play();
      playRequest = request;
      request.catch(() => {}).finally(() => {
        if (playRequest === request) playRequest = null;
      });
    }
  }

  function validate(blob) {
    return new Promise((resolve, reject) => {
      const sample = document.createElement("video");
      const url = URL.createObjectURL(blob);
      const finish = valid => {
        clearTimeout(deadline);
        sample.onloadeddata = sample.onerror = null;
        sample.removeAttribute("src");
        sample.load();
        URL.revokeObjectURL(url);
        if (valid) resolve();
        else reject(new Error(mediaError));
      };
      const deadline = setTimeout(() => finish(false), 20000);
      sample.preload = "auto";
      sample.muted = true;
      sample.onloadeddata = () => finish(sample.videoWidth > 0);
      sample.onerror = () => finish(false);
      sample.src = url;
      sample.load();
    });
  }

  function refreshControls() {
    const name = $("#wallpaper-video-name");
    if (!name) return;
    const picker = $("#wallpaper-video-pick"), toggle = $("#wallpaper-video-toggle"), remove = $("#wallpaper-video-remove");
    picker.disabled = !loaded || changing;
    toggle.hidden = remove.hidden = !record;
    toggle.disabled = remove.disabled = changing;
    toggle.textContent = T(S.VideoWallpaper ? "Показать фон темы" : "Использовать видео");
    name.textContent = changing ? T("Проверяю видео…") : record
      ? record.name + " · " + T(S.VideoWallpaper && israelLook() ? "Видео приостановлено режимом Израиля" : "Видео сохранено на этом компьютере")
      : T("Выбери видео в формате MP4 или WebM. Оно будет играть без звука.");
  }

  async function change(action) {
    if (changing) return;
    changing = true;
    refreshControls();
    try { await action(); }
    catch (error) { toast(T(error?.message === mediaError ? mediaError : storageError), true); }
    finally {
      changing = false;
      refreshControls();
      sync();
    }
  }

  video.addEventListener("loadeddata", sync);
  video.addEventListener("canplay", sync);
  video.addEventListener("error", () => {
    if (!currentUrl) return;
    failed = true;
    visible(false);
  });
  document.addEventListener("starfall:appearance", () => {
    sync();
    refreshControls();
  });
  document.addEventListener("visibilitychange", sync);
  addEventListener("focus", sync);
  addEventListener("blur", sync);
  addEventListener("pagehide", pause);
  addEventListener("pageshow", sync);
  reducedMotion.addEventListener("change", sync);

  store("readonly", videos => videos.get("active")).then(saved => {
    if (saved?.blob instanceof Blob && typeof saved.name === "string") record = saved;
  }).catch(() => {}).finally(() => {
    loaded = true;
    refreshControls();
    sync();
  });

  return {
    covered: () => !video.hidden,
    bind(root) {
      const picker = $("#wallpaper-video-pick", root), file = $("#wallpaper-video-file", root);
      if (!picker || !file) return;
      picker.onclick = () => file.click();
      file.onchange = () => {
        const selected = file.files[0];
        file.value = "";
        if (!selected) return;
        change(async () => {
          const type = selected.type || (/\.webm$/i.test(selected.name) ? "video/webm" : "video/mp4");
          const next = {name:selected.name, blob:selected.type ? selected : selected.slice(0,selected.size,type)};
          await validate(next.blob);
          await store("readwrite", videos => videos.put(next,"active"));
          clearSource();
          record = next;
          await saveSettings({VideoWallpaper:true});
        });
      };
      $("#wallpaper-video-toggle", root).onclick = () => {
        if (failed) clearSource();
        saveSettings({VideoWallpaper:!S.VideoWallpaper});
        refreshControls();
        sync();
      };
      $("#wallpaper-video-remove", root).onclick = () => change(async () => {
        await store("readwrite", videos => videos.delete("active"));
        clearSource();
        record = null;
        await saveSettings({VideoWallpaper:false});
      });
      refreshControls();
    },
  };
})();
