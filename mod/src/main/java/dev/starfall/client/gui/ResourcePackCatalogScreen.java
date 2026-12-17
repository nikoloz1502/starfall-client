package dev.starfall.client.gui;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.starfall.client.music.SystemMedia;
import dev.starfall.client.util.L;
import dev.starfall.client.util.Render;
import dev.starfall.client.util.Theme;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.input.KeyInput;
import net.minecraft.resource.ResourcePackManager;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * In-Game Resource Pack Catalog for Modrinth & CurseForge:
 * Browse, search, filter, download directly into resourcepacks/, and enable/apply live in 1 click!
 */
public final class ResourcePackCatalogScreen extends StarfallWindow {
	private static final String USER_AGENT = "StarfallClient/1.4.5.0 (https://github.com/nikoloz1502/starfall-client)";
	private static final String MC_VERSION = "1.21.11";
	private static final String[] SOURCES = {"Все (MR + CF)", "Modrinth", "CurseForge"};
	private static final String[] SORTS = {"Популярные", "Скачивания", "Новые"};
	private static final String[] TAGS = {"PvP", "16x", "32x", "3D", "FPS", "UI"};

	private static final HttpClient HTTP = HttpClient.newBuilder()
		.connectTimeout(Duration.ofSeconds(10))
		.followRedirects(HttpClient.Redirect.NORMAL)
		.build();
	private static final ExecutorService NET = Executors.newCachedThreadPool(r -> {
		Thread t = new Thread(r, "Starfall PackCatalog");
		t.setDaemon(true);
		return t;
	});

	/** Remembers downloaded filename per pack key (e.g. "mr:abc123" -> "Faithful.zip"). */
	private static final Map<String, String> INSTALLED_MAP = new ConcurrentHashMap<>();
	private static final Map<String, Float> DOWNLOAD_PROGRESS = new ConcurrentHashMap<>();
	private static volatile String cachedCfKey;
	private static volatile boolean cfKeyLoaded;

	public record PackItem(
		String key,
		String platform, // "MR" or "CF"
		String projectId,
		String slug,
		String title,
		String author,
		String summary,
		long downloads,
		@Nullable String directDownloadUrl,
		@Nullable String directFileName,
		String pageUrl
	) {
		int accentColor() {
			return "MR".equals(platform) ? 0xFF1BD96A : 0xFFF16436;
		}
	}

	private TextFieldWidget searchField;
	private int sourceIdx = 0; // 0 = All, 1 = Modrinth, 2 = CurseForge
	private int sortIdx = 0;
	private int page = 0;
	private int scroll = 0;
	private volatile boolean loading;
	private volatile String statusMsg = "";
	private volatile List<PackItem> results = List.of();
	private int requestSeq = 0;

	public ResourcePackCatalogScreen(@Nullable Screen parent) {
		super(parent, "Каталог ресурспаков · Modrinth & CurseForge");
	}

	@Override
	protected int prefWidth() {
		return 528;
	}

	@Override
	protected int prefHeight() {
		return 340;
	}

	@Override
	protected void initContent() {
		String prev = searchField != null ? searchField.getText() : "";
		clearChildren();
		int x = contentX(), y = contentY(), w = contentW();
		searchField = new TextFieldWidget(textRenderer, x, y, w - 118, 18, Text.literal(L.t("Поиск")));
		searchField.setPlaceholder(Text.literal(L.t("Поиск ресурспаков (например: PvP, 16x, Faithful, 3D)...")));
		searchField.setMaxLength(80);
		searchField.setText(prev);
		addDrawableChild(searchField);
		indexExistingFiles();
		if (results.isEmpty() && !loading) {
			fetchCatalog();
		}
	}

	private void indexExistingFiles() {
		if (client == null) return;
		try {
			Path dir = client.getResourcePackDir();
			if (!Files.isDirectory(dir)) return;
			try (var stream = Files.list(dir)) {
				stream.filter(p -> p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".zip")).forEach(p -> {
					String fn = p.getFileName().toString();
					INSTALLED_MAP.putIfAbsent("file:" + fn.toLowerCase(Locale.ROOT), fn);
				});
			}
		} catch (Exception ignored) {
		}
	}

	@Nullable
	private String findInstalledFile(PackItem item) {
		String known = INSTALLED_MAP.get(item.key());
		if (known != null && client != null && Files.exists(client.getResourcePackDir().resolve(known))) {
			return known;
		}
		if (item.directFileName() != null && client != null && Files.exists(client.getResourcePackDir().resolve(item.directFileName()))) {
			INSTALLED_MAP.put(item.key(), item.directFileName());
			return item.directFileName();
		}
		// Fuzzy match by slug or sanitized title in resourcepacks/
		if (client != null) {
			String slugLow = item.slug().toLowerCase(Locale.ROOT).replace("-", "").replace("_", "");
			if (slugLow.length() >= 4) {
				for (String fn : INSTALLED_MAP.values()) {
					String fnClean = fn.toLowerCase(Locale.ROOT).replace("-", "").replace("_", "").replace(" ", "");
					if (fnClean.contains(slugLow) && Files.exists(client.getResourcePackDir().resolve(fn))) {
						INSTALLED_MAP.put(item.key(), fn);
						return fn;
					}
				}
			}
		}
		return null;
	}

	private boolean isPackEnabled(@Nullable String fileName) {
		if (fileName == null || client == null) return false;
		String id = "file/" + fileName;
		return client.getResourcePackManager().getEnabledIds().contains(id);
	}

	private void fetchCatalog() {
		final int seq = ++requestSeq;
		final String query = searchField == null ? "" : searchField.getText().trim();
		final int src = sourceIdx;
		final int srt = sortIdx;
		final int pg = page;
		loading = true;
		scroll = 0;
		statusMsg = L.t("Загрузка каталога...");

		NET.execute(() -> {
			List<PackItem> mr = new ArrayList<>();
			List<PackItem> cf = new ArrayList<>();
			String err = "";

			if (src == 0 || src == 1) {
				try {
					mr = searchModrinth(query, srt, pg, src == 0 ? 12 : 20);
				} catch (Exception e) {
					err = "Modrinth: " + e.getMessage();
				}
			}
			if (src == 0 || src == 2) {
				try {
					cf = searchCurseForge(query, srt, pg, src == 0 ? 12 : 20);
				} catch (Exception e) {
					if (err.isEmpty()) err = "CurseForge: " + e.getMessage();
				}
			}

			List<PackItem> merged = new ArrayList<>();
			if (src == 0) {
				int max = Math.max(mr.size(), cf.size());
				for (int i = 0; i < max; i++) {
					if (i < mr.size()) merged.add(mr.get(i));
					if (i < cf.size()) merged.add(cf.get(i));
				}
			} else if (src == 1) {
				merged.addAll(mr);
			} else {
				merged.addAll(cf);
			}

			final String finalErr = err;
			final boolean cfEmpty = cf.isEmpty();
			MinecraftClient mc = MinecraftClient.getInstance();
			mc.execute(() -> {
				if (seq != requestSeq) return;
				loading = false;
				results = merged;
				if (merged.isEmpty()) {
					statusMsg = finalErr.isEmpty() ? L.t("Ничего не найдено — попробуйте другой запрос") : finalErr;
				} else {
					statusMsg = L.t("Найдено: ") + merged.size() + (src == 0 && cfEmpty ? L.t(" (CurseForge недоступен без ключа)") : "");
				}
			});
		});
	}

	private static List<PackItem> searchModrinth(String query, int sortIdx, int page, int limit) throws Exception {
		String idx = switch (sortIdx) {
			case 1 -> "downloads";
			case 2 -> "newest";
			default -> "relevance";
		};
		String facets = URLEncoder.encode("[[\"project_type:resourcepack\"]]", StandardCharsets.UTF_8);
		String q = URLEncoder.encode(query, StandardCharsets.UTF_8);
		String url = "https://api.modrinth.com/v2/search?facets=" + facets
			+ "&index=" + idx + "&limit=" + limit + "&offset=" + (page * limit)
			+ (query.isEmpty() ? "" : "&query=" + q);

		String body = httpGet(url, null);
		JsonObject root = JsonParser.parseString(body).getAsJsonObject();
		JsonArray hits = root.getAsJsonArray("hits");
		List<PackItem> out = new ArrayList<>();
		if (hits == null) return out;

		for (JsonElement el : hits) {
			JsonObject o = el.getAsJsonObject();
			String id = str(o, "project_id");
			String slug = str(o, "slug");
			String title = str(o, "title");
			String author = str(o, "author");
			String desc = str(o, "description");
			long dl = o.has("downloads") && !o.get("downloads").isJsonNull() ? o.get("downloads").getAsLong() : 0L;
			out.add(new PackItem("mr:" + id, "MR", id, slug, title, author, desc, dl, null, null,
				"https://modrinth.com/resourcepack/" + slug));
		}
		return out;
	}

	private static List<PackItem> searchCurseForge(String query, int sortIdx, int page, int limit) throws Exception {
		int sortField = switch (sortIdx) {
			case 1 -> 6; // TotalDownloads
			case 2 -> 3; // LastUpdated
			default -> 2; // Popularity
		};
		String q = URLEncoder.encode(query, StandardCharsets.UTF_8);
		String params = "gameId=432&classId=12&sortField=" + sortField + "&sortOrder=desc&pageSize=" + limit
			+ "&index=" + (page * limit) + (query.isEmpty() ? "" : "&searchFilter=" + q);

		String key = loadCurseForgeKey();
		String body;
		if (key != null && !key.isEmpty()) {
			body = httpGet("https://api.curseforge.com/v1/mods/search?" + params, Map.of("x-api-key", key));
		} else {
			// Zero-config public CurseForge proxy API (no user key required!)
			body = httpGet("https://api.curse.tools/v1/cf/mods/search?" + params, null);
		}

		JsonObject root = JsonParser.parseString(body).getAsJsonObject();
		JsonArray data = root.getAsJsonArray("data");
		List<PackItem> out = new ArrayList<>();
		if (data == null) return out;

		for (JsonElement el : data) {
			JsonObject o = el.getAsJsonObject();
			String id = str(o, "id");
			String slug = str(o, "slug");
			String title = str(o, "name");
			String summary = str(o, "summary");
			long dl = o.has("downloadCount") && !o.get("downloadCount").isJsonNull() ? o.get("downloadCount").getAsLong() : 0L;
			String author = "";
			if (o.has("authors") && o.get("authors").isJsonArray() && !o.getAsJsonArray("authors").isEmpty()) {
				author = str(o.getAsJsonArray("authors").get(0).getAsJsonObject(), "name");
			}
			String pageUrl = "https://www.curseforge.com/minecraft/texture-packs/" + slug;
			if (o.has("links") && o.get("links").isJsonObject()) {
				String wu = str(o.getAsJsonObject("links"), "websiteUrl");
				if (!wu.isEmpty()) pageUrl = wu;
			}

			// Pick best file from latestFiles (preferring 1.21.11 / 1.21.*)
			String dlUrl = null;
			String fn = null;
			if (o.has("latestFiles") && o.get("latestFiles").isJsonArray()) {
				JsonArray files = o.getAsJsonArray("latestFiles");
				JsonObject best = pickBestCfFile(files);
				if (best != null) {
					String du = str(best, "downloadUrl");
					String fileName = str(best, "fileName");
					if (!du.isEmpty()) dlUrl = du;
					if (!fileName.isEmpty()) fn = sanitizeFileName(fileName);
				}
			}
			out.add(new PackItem("cf:" + id, "CF", id, slug, title, author, summary, dl, dlUrl, fn, pageUrl));
		}
		return out;
	}

	@Nullable
	private static JsonObject pickBestCfFile(JsonArray files) {
		JsonObject best = null;
		int bestScore = -1;
		for (JsonElement fe : files) {
			if (!fe.isJsonObject()) continue;
			JsonObject f = fe.getAsJsonObject();
			int sc = 0;
			String du = str(f, "downloadUrl");
			if (!du.isEmpty()) sc += 10;
			if (f.has("gameVersions") && f.get("gameVersions").isJsonArray()) {
				for (JsonElement gv : f.getAsJsonArray("gameVersions")) {
					String v = gv.getAsString();
					if (v.equals(MC_VERSION)) sc += 100;
					else if (v.startsWith("1.21")) sc += 40;
					else if (v.startsWith("1.20")) sc += 15;
				}
			}
			if (sc > bestScore) {
				bestScore = sc;
				best = f;
			}
		}
		return best;
	}

	private static String loadCurseForgeKey() {
		if (cfKeyLoaded) return cachedCfKey;
		cfKeyLoaded = true;
		try {
			String appData = System.getenv("APPDATA");
			if (appData != null) {
				Path p = Path.of(appData, "StarfallLauncher", "settings.json");
				if (Files.exists(p)) {
					JsonObject o = JsonParser.parseString(Files.readString(p, StandardCharsets.UTF_8)).getAsJsonObject();
					if (o.has("CurseForgeKey") && !o.get("CurseForgeKey").isJsonNull()) {
						cachedCfKey = o.get("CurseForgeKey").getAsString().trim();
					}
				}
			}
		} catch (Exception ignored) {
		}
		return cachedCfKey;
	}

	private void installPack(PackItem item, boolean autoEnable) {
		if (DOWNLOAD_PROGRESS.containsKey(item.key())) return;
		DOWNLOAD_PROGRESS.put(item.key(), 0.01f);
		statusMsg = L.t("Скачивание: ") + item.title() + "...";

		NET.execute(() -> {
			try {
				String url = item.directDownloadUrl();
				String fileName = item.directFileName();

				if ("MR".equals(item.platform())) {
					String[] resolved = resolveModrinthFile(item.projectId());
					url = resolved[0];
					fileName = resolved[1];
				} else if (url == null || url.isEmpty()) {
					// CurseForge author disabled direct 3rd-party download -> open browser page
					DOWNLOAD_PROGRESS.remove(item.key());
					MinecraftClient.getInstance().execute(() -> {
						SystemMedia.open(URI.create(item.pageUrl()));
						statusMsg = L.t("Автор закрыл прямое скачивание — страница открыта в браузере");
					});
					return;
				}

				if (url == null || url.isEmpty()) {
					throw new IllegalStateException("Файл ресурспака не найден");
				}
				if (fileName == null || fileName.isEmpty()) {
					fileName = sanitizeFileName(item.slug() + ".zip");
				}
				if (!fileName.toLowerCase(Locale.ROOT).endsWith(".zip")) {
					fileName += ".zip";
				}

				Path packDir = MinecraftClient.getInstance().getResourcePackDir();
				Files.createDirectories(packDir);
				Path target = packDir.resolve(fileName);
				Path part = packDir.resolve(fileName + ".part");

				HttpRequest req = HttpRequest.newBuilder(URI.create(url))
					.timeout(Duration.ofSeconds(30))
					.header("User-Agent", USER_AGENT)
					.GET().build();
				HttpResponse<InputStream> resp = HTTP.send(req, HttpResponse.BodyHandlers.ofInputStream());
				if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
					throw new IllegalStateException("HTTP " + resp.statusCode());
				}
				long total = resp.headers().firstValueAsLong("content-length").orElse(-1L);
				try (InputStream in = resp.body(); OutputStream out = Files.newOutputStream(part)) {
					byte[] buf = new byte[16384];
					long readTotal = 0;
					int n;
					while ((n = in.read(buf)) >= 0) {
						out.write(buf, 0, n);
						readTotal += n;
						if (total > 0) {
							DOWNLOAD_PROGRESS.put(item.key(), Math.min(0.99f, (float) readTotal / (float) total));
						} else {
							DOWNLOAD_PROGRESS.put(item.key(), 0.5f);
						}
					}
				}
				Files.move(part, target, StandardCopyOption.REPLACE_EXISTING);

				final String finalFn = fileName;
				INSTALLED_MAP.put(item.key(), finalFn);
				INSTALLED_MAP.put("file:" + finalFn.toLowerCase(Locale.ROOT), finalFn);
				DOWNLOAD_PROGRESS.remove(item.key());

				MinecraftClient mc = MinecraftClient.getInstance();
				mc.execute(() -> {
					mc.getResourcePackManager().scanPacks();
					if (autoEnable) {
						togglePack(finalFn, true);
						statusMsg = L.t("Установлен и включён: ") + item.title();
					} else {
						statusMsg = L.t("Скачан в resourcepacks: ") + finalFn;
					}
				});
			} catch (Exception e) {
				DOWNLOAD_PROGRESS.remove(item.key());
				MinecraftClient.getInstance().execute(() -> statusMsg = L.t("Ошибка загрузки: ") + e.getMessage());
			}
		});
	}

	private static String[] resolveModrinthFile(String projectId) throws Exception {
		String body = httpGet("https://api.modrinth.com/v2/project/" + projectId + "/version", null);
		JsonArray versions = JsonParser.parseString(body).getAsJsonArray();
		JsonObject bestVer = null;
		int bestScore = -1;

		for (JsonElement ve : versions) {
			JsonObject v = ve.getAsJsonObject();
			int sc = 0;
			if (v.has("game_versions") && v.get("game_versions").isJsonArray()) {
				for (JsonElement gv : v.getAsJsonArray("game_versions")) {
					String s = gv.getAsString();
					if (s.equals(MC_VERSION)) sc += 100;
					else if (s.startsWith("1.21")) sc += 50;
					else if (s.startsWith("1.20")) sc += 20;
				}
			}
			if (sc > bestScore) {
				bestScore = sc;
				bestVer = v;
			}
		}
		if (bestVer == null && !versions.isEmpty()) bestVer = versions.get(0).getAsJsonObject();
		if (bestVer == null) throw new IllegalStateException("Нет доступных версий");

		JsonArray files = bestVer.getAsJsonArray("files");
		JsonObject chosen = null;
		for (JsonElement fe : files) {
			JsonObject f = fe.getAsJsonObject();
			if (chosen == null || (f.has("primary") && f.get("primary").getAsBoolean())) {
				chosen = f;
			}
		}
		if (chosen == null) throw new IllegalStateException("Файл не найден");
		return new String[]{str(chosen, "url"), sanitizeFileName(str(chosen, "filename"))};
	}

	/** Enables or disables a downloaded pack in Minecraft's ResourcePackManager and reloads resources live! */
	private void togglePack(String fileName, boolean enable) {
		if (client == null) return;
		ResourcePackManager mgr = client.getResourcePackManager();
		mgr.scanPacks();
		String id = "file/" + fileName;
		if (!mgr.hasProfile(id)) {
			statusMsg = L.t("Пак не найден в списке Minecraft: ") + fileName;
			return;
		}
		List<String> enabled = new ArrayList<>(mgr.getEnabledIds());
		enabled.remove(id);
		if (enable) enabled.add(id); // Add on top so it takes priority!
		mgr.setEnabledProfiles(enabled);

		// Persist to options.txt so Minecraft remembers it across restarts
		Set<String> opt = new LinkedHashSet<>(mgr.getEnabledIds());
		client.options.resourcePacks.clear();
		client.options.resourcePacks.addAll(opt);
		client.options.write();
		client.reloadResources();
		statusMsg = (enable ? L.t("Включён: ") : L.t("Выключен: ")) + fileName;
	}

	private static String httpGet(String url, @Nullable Map<String, String> headers) throws Exception {
		HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url))
			.timeout(Duration.ofSeconds(12))
			.header("User-Agent", USER_AGENT)
			.header("Accept", "application/json")
			.GET();
		if (headers != null) headers.forEach(b::header);
		HttpResponse<String> resp = HTTP.send(b.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
		if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
			throw new IllegalStateException("HTTP " + resp.statusCode());
		}
		return resp.body();
	}

	private static String str(JsonObject o, String k) {
		return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : "";
	}

	private static String sanitizeFileName(String raw) {
		String s = raw.replaceAll("[^a-zA-Z0-9._\\- ]", "_").trim();
		return s.isEmpty() ? "resourcepack.zip" : s;
	}

	private static String fmtDownloads(long d) {
		if (d >= 1_000_000) return String.format(Locale.ROOT, "%.1fM", d / 1_000_000.0);
		if (d >= 1_000) return String.format(Locale.ROOT, "%.1fK", d / 1_000.0);
		return String.valueOf(d);
	}

	private int listTop() {
		return contentY() + 62;
	}

	private int listHeight() {
		return contentH() - 84;
	}

	private int rowH() {
		return 40;
	}

	@Override
	protected void renderContent(DrawContext ctx, int mx, int my, float delta, float a) {
		int x = contentX(), y = contentY(), w = contentW();

		// Search button + Refresh
		Panels.labeledButton(ctx, textRenderer, L.t("Найти"), x + w - 112, y + 1, 56, 17, mx, my, a);
		Panels.labeledButton(ctx, textRenderer, L.t("Сброс"), x + w - 52, y + 1, 52, 17, mx, my, a);

		// Row 2: Source tabs + Sort switcher
		int ty = y + 23;
		int tabW = 86;
		for (int i = 0; i < SOURCES.length; i++) {
			int tx = x + i * (tabW + 4);
			boolean active = sourceIdx == i;
			int col = i == 1 ? 0xFF1BD96A : (i == 2 ? 0xFFF16436 : Theme.accent);
			drawTab(ctx, tx, ty, tabW, 16, L.t(SOURCES[i]), active, col, mx, my, a);
		}
		String sortTxt = L.t("Сорт: ") + L.t(SORTS[sortIdx]);
		int sortW = Math.max(106, textRenderer.getWidth(sortTxt) + 14);
		Panels.labeledButton(ctx, textRenderer, sortTxt, x + w - sortW, ty, sortW, 16, mx, my, a);

		// Row 3: Quick tag pills + status
		int tagY = y + 43;
		int tagX = x;
		for (String tag : TAGS) {
			int tw = textRenderer.getWidth(tag) + 12;
			boolean hv = Render.inside(mx, my, tagX, tagY, tw, 13);
			Render.round(ctx, tagX, tagY, tw, 13, Render.mulAlpha(hv ? Theme.CARD_HOVER : Theme.CARD, a), 4);
			Render.roundOutline(ctx, tagX, tagY, tw, 13, Render.mulAlpha(hv ? Theme.accent : Theme.LINE, a * 0.7f), 4);
			ctx.drawCenteredTextWithShadow(textRenderer, tag, tagX + tw / 2, tagY + 3, Render.mulAlpha(hv ? Theme.accent : Theme.SUBTEXT, a));
			tagX += tw + 4;
		}
		if (!statusMsg.isEmpty()) {
			int maxW = Math.max(40, x + w - tagX - 4);
			String st = textRenderer.trimToWidth(statusMsg, maxW);
			ctx.drawText(textRenderer, st, x + w - textRenderer.getWidth(st), tagY + 3, Render.mulAlpha(Theme.SUBTEXT, a), false);
		}

		// Scrollable results list
		int ly = listTop(), lh = listHeight();
		Render.round(ctx, x, ly, w, lh, Render.mulAlpha(0x45090D16, a), 5);
		ctx.enableScissor(x, ly, x + w, ly + lh);

		List<PackItem> list = results;
		int rh = rowH();
		int maxScroll = Math.max(0, list.size() * (rh + 4) - lh + 6);
		if (scroll > maxScroll) scroll = maxScroll;

		for (int i = 0; i < list.size(); i++) {
			PackItem item = list.get(i);
			int ry = ly + 3 + i * (rh + 4) - scroll;
			if (ry + rh < ly || ry > ly + lh) continue;

			int rx = x + 3, rw = w - 6;
			boolean hv = Render.inside(mx, my, rx, ry, rw, rh) && my >= ly && my <= ly + lh;
			Render.roundT(ctx, rx, ry, rw, rh, Render.mulAlpha(hv ? Theme.CARD_HOVER : Theme.CARD, a));
			Render.roundOutline(ctx, rx, ry, rw, rh, Render.mulAlpha(hv ? item.accentColor() : Theme.LINE, a * (hv ? 0.85f : 0.5f)), 5);

			// Platform badge (MR / CF)
			int badgeCol = item.accentColor();
			Render.round(ctx, rx + 6, ry + 6, 28, 28, Render.mulAlpha(Render.withAlpha(badgeCol, 48), a), 5);
			Render.roundOutline(ctx, rx + 6, ry + 6, 28, 28, Render.mulAlpha(Render.withAlpha(badgeCol, 180), a), 5);
			ctx.drawCenteredTextWithShadow(textRenderer, item.platform(), rx + 20, ry + 16, Render.mulAlpha(badgeCol, a));

			// Title + Author + Downloads
			int textX = rx + 40;
			int btnAreaW = 128;
			int textMaxW = rw - 46 - btnAreaW;
			ctx.drawTextWithShadow(textRenderer, textRenderer.trimToWidth(item.title(), textMaxW), textX, ry + 6, Render.mulAlpha(Theme.TEXT, a));
			String meta = (item.author().isEmpty() ? "" : item.author() + " · ") + "↓ " + fmtDownloads(item.downloads());
			ctx.drawText(textRenderer, textRenderer.trimToWidth(meta, textMaxW), textX, ry + 17, Render.mulAlpha(badgeCol, a * 0.9f), false);
			ctx.drawText(textRenderer, textRenderer.trimToWidth(item.summary(), textMaxW), textX, ry + 27, Render.mulAlpha(Theme.SUBTEXT, a), false);

			// Action buttons on right
			Float prog = DOWNLOAD_PROGRESS.get(item.key());
			int bx = rx + rw - btnAreaW + 4;
			int by = ry + 11;
			if (prog != null) {
				int pw = btnAreaW - 10;
				Render.round(ctx, bx, by, pw, 18, Render.mulAlpha(0x800B101A, a), 4);
				int fw = Math.max(4, Math.round(pw * prog));
				Render.round(ctx, bx, by, fw, 18, Render.mulAlpha(Render.withAlpha(badgeCol, 175), a), 4);
				ctx.drawCenteredTextWithShadow(textRenderer, Math.round(prog * 100) + "%", bx + pw / 2, by + 5, Render.mulAlpha(0xFFFFFFFF, a));
			} else {
				String installedFn = findInstalledFile(item);
				if (installedFn != null) {
					boolean active = isPackEnabled(installedFn);
					int bw = btnAreaW - 10;
					String lbl = active ? L.t("✓ Активен (Выкл)") : L.t("▶ Поставить");
					drawActionBtn(ctx, bx, by, bw, 18, lbl, active ? 0xFF5CE882 : Theme.accent, mx, my, ly, ly + lh, a);
				} else if ("CF".equals(item.platform()) && (item.directDownloadUrl() == null || item.directDownloadUrl().isEmpty())) {
					drawActionBtn(ctx, bx, by, btnAreaW - 10, 18, L.t("↗ Открыть CF"), 0xFFF16436, mx, my, ly, ly + lh, a);
				} else {
					int mainW = btnAreaW - 34;
					drawActionBtn(ctx, bx, by, mainW, 18, L.t("Поставить"), badgeCol, mx, my, ly, ly + lh, a);
					drawActionBtn(ctx, bx + mainW + 4, by, 20, 18, "↓", Theme.LINE, mx, my, ly, ly + lh, a);
				}
			}
		}

		if (loading && list.isEmpty()) {
			ctx.drawCenteredTextWithShadow(textRenderer, L.t("Загружаем ресурспаки с Modrinth и CurseForge..."), x + w / 2, ly + lh / 2 - 4, Render.mulAlpha(Theme.accent, a));
		}

		ctx.disableScissor();

		// Footer pagination + Open folder
		int fy = ly + lh + 5;
		Panels.labeledButton(ctx, textRenderer, L.t("‹ Назад"), x, fy, 64, 16, mx, my, a);
		ctx.drawCenteredTextWithShadow(textRenderer, L.t("Страница ") + (page + 1), x + w / 2, fy + 4, Render.mulAlpha(Theme.SUBTEXT, a));
		Panels.labeledButton(ctx, textRenderer, L.t("Дальше ›"), x + w - 68, fy, 68, 16, mx, my, a);
	}

	private void drawTab(DrawContext ctx, int x, int y, int w, int h, String label, boolean active, int col, int mx, int my, float a) {
		boolean hv = Render.inside(mx, my, x, y, w, h);
		int bg = active ? Render.withAlpha(col, 68) : (hv ? Theme.CARD_HOVER : Theme.CARD);
		Render.round(ctx, x, y, w, h, Render.mulAlpha(bg, a), 5);
		Render.roundOutline(ctx, x, y, w, h, Render.mulAlpha(active ? col : (hv ? Theme.accent : Theme.LINE), a), 5);
		ctx.drawCenteredTextWithShadow(textRenderer, label, x + w / 2, y + 4, Render.mulAlpha(active ? 0xFFFFFFFF : Theme.TEXT, a));
	}

	private void drawActionBtn(DrawContext ctx, int x, int y, int w, int h, String label, int col, int mx, int my, int clipTop, int clipBot, float a) {
		boolean hv = Render.inside(mx, my, x, y, w, h) && my >= clipTop && my <= clipBot;
		int bg = Render.withAlpha(col, hv ? 120 : 60);
		Render.round(ctx, x, y, w, h, Render.mulAlpha(bg, a), 4);
		Render.roundOutline(ctx, x, y, w, h, Render.mulAlpha(Render.withAlpha(col, hv ? 245 : 165), a), 4);
		ctx.drawCenteredTextWithShadow(textRenderer, label, x + w / 2, y + 5, Render.mulAlpha(0xFFFFFFFF, a));
	}

	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		if (super.mouseClicked(click, doubled)) return true;
		double mx = click.x(), my = click.y();
		int x = contentX(), y = contentY(), w = contentW();

		if (Render.inside(mx, my, x + w - 112, y + 1, 56, 17)) {
			click();
			page = 0;
			fetchCatalog();
			return true;
		}
		if (Render.inside(mx, my, x + w - 52, y + 1, 52, 17)) {
			click();
			if (searchField != null) searchField.setText("");
			page = 0;
			fetchCatalog();
			return true;
		}

		// Source tabs
		int ty = y + 23;
		int tabW = 86;
		for (int i = 0; i < SOURCES.length; i++) {
			if (Render.inside(mx, my, x + i * (tabW + 4), ty, tabW, 16)) {
				click();
				sourceIdx = i;
				page = 0;
				fetchCatalog();
				return true;
			}
		}
		// Sort button
		String sortTxt = L.t("Сорт: ") + L.t(SORTS[sortIdx]);
		int sortW = Math.max(106, textRenderer.getWidth(sortTxt) + 14);
		if (Render.inside(mx, my, x + w - sortW, ty, sortW, 16)) {
			click();
			sortIdx = (sortIdx + 1) % SORTS.length;
			page = 0;
			fetchCatalog();
			return true;
		}

		// Quick tag pills
		int tagY = y + 43, tagX = x;
		for (String tag : TAGS) {
			int tw = textRenderer.getWidth(tag) + 12;
			if (Render.inside(mx, my, tagX, tagY, tw, 13)) {
				click();
				if (searchField != null) searchField.setText(tag);
				page = 0;
				fetchCatalog();
				return true;
			}
			tagX += tw + 4;
		}

		// Pagination
		int ly = listTop(), lh = listHeight(), fy = ly + lh + 5;
		if (Render.inside(mx, my, x, fy, 64, 16) && page > 0) {
			click();
			page--;
			fetchCatalog();
			return true;
		}
		if (Render.inside(mx, my, x + w - 68, fy, 68, 16)) {
			click();
			page++;
			fetchCatalog();
			return true;
		}

		// Row button clicks
		if (my >= ly && my <= ly + lh) {
			List<PackItem> list = results;
			int rh = rowH();
			for (int i = 0; i < list.size(); i++) {
				PackItem item = list.get(i);
				int ry = ly + 3 + i * (rh + 4) - scroll;
				if (ry + rh < ly || ry > ly + lh) continue;
				int rx = x + 3, rw = w - 6;
				int btnAreaW = 128;
				int bx = rx + rw - btnAreaW + 4;
				int by = ry + 11;
				if (DOWNLOAD_PROGRESS.containsKey(item.key())) continue;

				String installedFn = findInstalledFile(item);
				if (installedFn != null) {
					if (Render.inside(mx, my, bx, by, btnAreaW - 10, 18)) {
						click();
						togglePack(installedFn, !isPackEnabled(installedFn));
						return true;
					}
				} else if ("CF".equals(item.platform()) && (item.directDownloadUrl() == null || item.directDownloadUrl().isEmpty())) {
					if (Render.inside(mx, my, bx, by, btnAreaW - 10, 18)) {
						click();
						SystemMedia.open(URI.create(item.pageUrl()));
						return true;
					}
				} else {
					int mainW = btnAreaW - 34;
					if (Render.inside(mx, my, bx, by, mainW, 18)) {
						click();
						installPack(item, true);
						return true;
					}
					if (Render.inside(mx, my, bx + mainW + 4, by, 20, 18)) {
						click();
						installPack(item, false);
						return true;
					}
				}
			}
		}
		return false;
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
		int maxScroll = Math.max(0, results.size() * (rowH() + 4) - listHeight() + 6);
		scroll = Math.max(0, Math.min(maxScroll, scroll - (int) (verticalAmount * 26.0)));
		return true;
	}

	@Override
	public boolean keyPressed(KeyInput input) {
		if ((input.key() == GLFW.GLFW_KEY_ENTER || input.key() == GLFW.GLFW_KEY_KP_ENTER) && searchField != null && searchField.isFocused()) {
			page = 0;
			fetchCatalog();
			return true;
		}
		return super.keyPressed(input);
	}
}
