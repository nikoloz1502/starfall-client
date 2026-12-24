package dev.starfall.client.gui;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.starfall.client.render.WallpaperRenderer;
import dev.starfall.client.util.L;
import dev.starfall.client.util.Render;
import dev.starfall.client.util.Smooth;
import dev.starfall.client.util.Theme;
import dev.starfall.client.util.UiSounds;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.option.AccessibilityOptionsScreen;
import net.minecraft.client.gui.screen.option.ChatOptionsScreen;
import net.minecraft.client.gui.screen.option.ControlsOptionsScreen;
import net.minecraft.client.gui.screen.option.LanguageOptionsScreen;
import net.minecraft.client.gui.screen.option.OnlineOptionsScreen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.screen.option.SkinOptionsScreen;
import net.minecraft.client.gui.screen.option.SoundOptionsScreen;
import net.minecraft.client.gui.screen.option.VideoOptionsScreen;
import net.minecraft.client.gui.screen.pack.PackScreen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Custom Starfall Game Settings screen with draggable custom icon tiles!
 * Players can freely rearrange every Minecraft settings icon anywhere on screen (persisted in JSON),
 * adjust FOV inline, reset layout in 1 click, or open vanilla OptionsScreen anytime.
 */
public class StarfallOptionsScreen extends Screen {
	public static boolean showVanillaOnce = false;

	private static final Path LAYOUT_FILE = FabricLoader.getInstance().getConfigDir().resolve("starfall").resolve("options_layout.json");
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final int TILE_W = 86;
	private static final int TILE_H = 62;

	private final Screen parent;
	private final List<Tile> tiles = new ArrayList<>();
	private final Map<String, float[]> savedRelPos = new HashMap<>();

	private boolean editLayout = false;
	private Tile draggingTile = null;
	private float dragOffX, dragOffY;
	private boolean draggingFov = false;
	private long openNs = System.nanoTime();

	private static final class Tile {
		final String id;
		final String icon;
		final String label;
		final int accent;
		final Runnable action;
		float x, y;
		float hover;

		Tile(String id, String icon, String label, int accent, Runnable action) {
			this.id = id;
			this.icon = icon;
			this.label = label;
			this.accent = accent;
			this.action = action;
		}
	}

	public StarfallOptionsScreen(Screen parent) {
		super(Text.literal("Настройки игры"));
		this.parent = parent;
		loadLayout();
	}

	@Override
	protected void init() {
		super.init();
		openNs = System.nanoTime();
		tiles.clear();
		tiles.add(new Tile("video", "◈", L.t("Графика"), 0xFF5EA8FF,
			() -> client.setScreen(new VideoOptionsScreen(this, client, client.options))));
		tiles.add(new Tile("sounds", "♪", L.t("Музыка и звуки"), 0xFF7AE582,
			() -> client.setScreen(new SoundOptionsScreen(this, client.options))));
		tiles.add(new Tile("controls", "⌨", L.t("Управление"), 0xFFFFB84D,
			() -> client.setScreen(new ControlsOptionsScreen(this, client.options))));
		tiles.add(new Tile("packs", "❖", L.t("Ресурспаки"), 0xFFE378FF,
			() -> client.setScreen(new PackScreen(client.getResourcePackManager(),
				mgr -> { client.options.refreshResourcePacks(mgr); client.setScreen(this); },
				client.getResourcePackDir(), Text.translatable("resourcePack.title")))));
		tiles.add(new Tile("skin", "☺", L.t("Скин"), 0xFF58E6D9,
			() -> client.setScreen(new SkinOptionsScreen(this, client.options))));
		tiles.add(new Tile("language", "⚑", L.t("Язык"), 0xFF8AA8FF,
			() -> client.setScreen(new LanguageOptionsScreen(this, client.options, client.getLanguageManager()))));
		tiles.add(new Tile("chat", "✎", L.t("Чат"), 0xFFFF7AA2,
			() -> client.setScreen(new ChatOptionsScreen(this, client.options))));
		tiles.add(new Tile("access", "✦", L.t("Спец. возм."), 0xFFFFDF6B,
			() -> client.setScreen(new AccessibilityOptionsScreen(this, client.options))));
		tiles.add(new Tile("online", "⚡", L.t("Сетевые"), 0xFF66D1FF,
			() -> client.setScreen(new OnlineOptionsScreen(this, client.options))));
		tiles.add(new Tile("starfall", "★", "Starfall Client", Theme.accent,
			() -> client.setScreen(new StarfallScreen(this))));

		applyPositions();
		UiSounds.open();
	}

	private void applyPositions() {
		int cols = 5;
		int gap = 10;
		int gridW = cols * TILE_W + (cols - 1) * gap;
		int startX = (width - gridW) / 2;
		int startY = Math.max(82, (height - (2 * TILE_H + gap)) / 2 - 4);
		for (int i = 0; i < tiles.size(); i++) {
			Tile t = tiles.get(i);
			float[] rel = savedRelPos.get(t.id);
			if (rel != null) {
				t.x = Math.max(8, Math.min(width - TILE_W - 8, rel[0] * width));
				t.y = Math.max(66, Math.min(height - TILE_H - 42, rel[1] * height));
			} else {
				int col = i % cols;
				int row = i / cols;
				t.x = startX + col * (TILE_W + gap);
				t.y = startY + row * (TILE_H + gap);
			}
		}
	}

	private void loadLayout() {
		savedRelPos.clear();
		try {
			if (!Files.isRegularFile(LAYOUT_FILE)) return;
			JsonObject obj = JsonParser.parseString(Files.readString(LAYOUT_FILE, StandardCharsets.UTF_8)).getAsJsonObject();
			for (var e : obj.entrySet()) {
				if (e.getValue().isJsonArray() && e.getValue().getAsJsonArray().size() >= 2) {
					var arr = e.getValue().getAsJsonArray();
					savedRelPos.put(e.getKey(), new float[]{arr.get(0).getAsFloat(), arr.get(1).getAsFloat()});
				}
			}
		} catch (Throwable ignored) {
		}
	}

	private void saveLayout() {
		try {
			JsonObject obj = new JsonObject();
			for (Tile t : tiles) {
				var arr = new com.google.gson.JsonArray();
				arr.add(t.x / Math.max(1f, width));
				arr.add(t.y / Math.max(1f, height));
				obj.add(t.id, arr);
				savedRelPos.put(t.id, new float[]{t.x / Math.max(1f, width), t.y / Math.max(1f, height)});
			}
			Files.createDirectories(LAYOUT_FILE.getParent());
			Files.writeString(LAYOUT_FILE, GSON.toJson(obj), StandardCharsets.UTF_8);
		} catch (Throwable ignored) {
		}
	}

	private void resetLayout() {
		savedRelPos.clear();
		try { Files.deleteIfExists(LAYOUT_FILE); } catch (Throwable ignored) {}
		applyPositions();
		UiSounds.click(true);
	}

	@Override
	public void renderBackground(DrawContext ctx, int mx, int my, float delta) {
		if (client == null) return;
		if (client.world == null) {
			if (!WallpaperRenderer.render()) {
				ctx.fill(0, 0, width, height, Theme.BACKDROP);
			}
		} else {
			if (dev.starfall.client.module.ModuleManager.INTERFACE.blur.on() || Theme.liquidGlass) {
				this.applyBlur(ctx);
			}
			int dimAlpha = (int) (dev.starfall.client.module.ModuleManager.INTERFACE.dim.get() * 1.85);
			if (dimAlpha > 0) {
				ctx.fill(0, 0, width, height, Render.withAlpha(0x060A12, dimAlpha));
			}
		}
	}

	@Override
	public void render(DrawContext ctx, int mx, int my, float delta) {
		if (client == null) return;
		Theme.update();

		float open = Math.min(1f, (System.nanoTime() - openNs) / 1.8e8f);
		float alpha = 1f - (1f - open) * (1f - open);

		// Top bar: Title + FOV quick slider + Edit Layout + Reset + Disable Custom
		int topW = Math.min(width - 24, 520);
		int topX = (width - topW) / 2;
		int topY = 14;
		Panels.window(ctx, topX, topY, topW, 44, alpha);

		ctx.drawText(textRenderer, "✦ " + L.t("Настройки игры"), topX + 12, topY + 8, Render.mulAlpha(Theme.TEXT, alpha), true);
		int fovVal = client.options.getFov().getValue();
		String fovLabel = "FOV: " + fovVal + "°";
		ctx.drawText(textRenderer, fovLabel, topX + 12, topY + 25, Render.mulAlpha(Theme.SUBTEXT, alpha), false);

		int sx = topX + 76, sy = topY + 26, sw = 112, sh = 7;
		Render.round(ctx, sx, sy, sw, sh, Render.mulAlpha(0x66000000, alpha), 3);
		float fovFrac = Math.max(0f, Math.min(1f, (fovVal - 30f) / 80f));
		Render.round(ctx, sx, sy, Math.max(6, Math.round(sw * fovFrac)), sh, Render.mulAlpha(Theme.accent, alpha), 3);
		Render.round(ctx, sx + Math.round(sw * fovFrac) - 4, sy - 2, 8, sh + 4, Render.mulAlpha(0xFFFFFFFF, alpha), 4);

		// Top-right action pills
		int bx3 = topX + topW - 104;
		int bx2 = bx3 - 64;
		int bx1 = bx2 - 122;
		drawTopBtn(ctx, bx1, topY + 11, 118, 22, editLayout ? "✓ " + L.t("Готово") : "✎ " + L.t("Расставить иконки"), editLayout, mx, my, alpha);
		drawTopBtn(ctx, bx2, topY + 11, 60, 22, "↺ " + L.t("Сброс"), false, mx, my, alpha);
		drawTopBtn(ctx, bx3, topY + 11, 96, 22, L.t("Выкл. кастом"), false, mx, my, alpha);

		if (editLayout) {
			String hint = L.t("Перетаскивайте любые иконки настроек мышкой по экрану (привязка 8px) · Нажмите «Готово» для сохранения");
			ctx.drawCenteredTextWithShadow(textRenderer, hint, width / 2, height - 46, Render.mulAlpha(Theme.accent, alpha));
		}

		// Draw custom icon tiles!
		for (Tile t : tiles) {
			boolean over = Render.inside(mx, my, Math.round(t.x), Math.round(t.y), TILE_W, TILE_H);
			t.hover += ((over || draggingTile == t ? 1f : 0f) - t.hover) * 0.22f;
			int tx = Math.round(t.x);
			int ty = Math.round(t.y - t.hover * 2f);
			int r = Math.min(10, Math.max(4, Theme.radius));

			if (Theme.liquidGlass && Theme.smooth) {
				Smooth.liquidGlass(ctx, tx, ty, TILE_W, TILE_H, r, alpha, t.hover > 0.1f ? t.accent : Theme.accent);
			} else {
				Panels.buttonSmooth(ctx, tx, ty, TILE_W, TILE_H, t.hover, true, alpha);
			}
			if (editLayout) {
				int border = draggingTile == t ? Theme.accent : Render.withAlpha(t.accent, 145);
				Render.roundOutline(ctx, tx, ty, TILE_W, TILE_H, Render.mulAlpha(border, alpha), r);
			}

			// Icon badge
			int ib = 26;
			int ix = tx + (TILE_W - ib) / 2;
			int iy = ty + 9;
			int badgeBg = Render.withAlpha(t.accent, Math.round(42 + t.hover * 52));
			Render.round(ctx, ix, iy, ib, ib, Render.mulAlpha(badgeBg, alpha), 7);
			Render.roundOutline(ctx, ix, iy, ib, ib, Render.mulAlpha(Render.withAlpha(t.accent, 150), alpha), 7);
			ctx.drawCenteredTextWithShadow(textRenderer, t.icon, ix + ib / 2, iy + 9, Render.mulAlpha(0xFFFFFFFF, alpha));

			String lbl = textRenderer.trimToWidth(t.label, TILE_W - 8);
			ctx.drawCenteredTextWithShadow(textRenderer, lbl, tx + TILE_W / 2, ty + 42, Render.mulAlpha(Theme.TEXT, alpha));
		}

		// Bottom Back button
		int backW = 136, backH = 24;
		int backX = (width - backW) / 2, backY = height - 32;
		drawTopBtn(ctx, backX, backY, backW, backH, "← " + L.t("Назад"), false, mx, my, alpha);
	}

	private void drawTopBtn(DrawContext ctx, int x, int y, int w, int h, String label, boolean active, int mx, int my, float alpha) {
		boolean over = Render.inside(mx, my, x, y, w, h);
		Panels.button(ctx, x, y, w, h, over || active, true, alpha);
		if (active) Render.roundOutline(ctx, x, y, w, h, Render.mulAlpha(Theme.accent, alpha), Math.max(4, Theme.radius));
		ctx.drawCenteredTextWithShadow(textRenderer, textRenderer.trimToWidth(label, w - 6), x + w / 2, y + (h - 8) / 2, Render.mulAlpha(Theme.TEXT, alpha));
	}

	private void updateFov(double mx) {
		int topW = Math.min(width - 24, 520);
		int topX = (width - topW) / 2;
		int sx = topX + 76, sw = 112;
		float f = (float) Math.max(0.0, Math.min(1.0, (mx - sx) / sw));
		client.options.getFov().setValue(Math.round(30 + f * 80));
	}

	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		double mx = click.x();
		double my = click.y();
		int btn = click.button();

		int topW = Math.min(width - 24, 520);
		int topX = (width - topW) / 2;
		int topY = 14;
		int sx = topX + 76, sy = topY + 20, sw = 112, sh = 18;
		if (btn == 0 && Render.inside(mx, my, sx - 4, sy, sw + 8, sh)) {
			draggingFov = true;
			updateFov(mx);
			return true;
		}

		int bx3 = topX + topW - 104;
		int bx2 = bx3 - 64;
		int bx1 = bx2 - 122;
		if (btn == 0 && Render.inside(mx, my, bx1, topY + 11, 118, 22)) {
			editLayout = !editLayout;
			if (!editLayout) saveLayout();
			UiSounds.click(true);
			return true;
		}
		if (btn == 0 && Render.inside(mx, my, bx2, topY + 11, 60, 22)) {
			resetLayout();
			return true;
		}
		if (btn == 0 && Render.inside(mx, my, bx3, topY + 11, 96, 22)) {
			dev.starfall.client.module.ModuleManager.INTERFACE.customOptions.set(false);
			dev.starfall.client.Config.save();
			showVanillaOnce = true;
			UiSounds.click(true);
			client.setScreen(new OptionsScreen(parent, client.options));
			return true;
		}

		int backW = 136, backH = 24;
		int backX = (width - backW) / 2, backY = height - 32;
		if (btn == 0 && Render.inside(mx, my, backX, backY, backW, backH)) {
			close();
			return true;
		}

		// Tiles (topmost first)
		for (int i = tiles.size() - 1; i >= 0; i--) {
			Tile t = tiles.get(i);
			if (Render.inside(mx, my, Math.round(t.x), Math.round(t.y), TILE_W, TILE_H)) {
				if (editLayout || btn == 1) {
					draggingTile = t;
					dragOffX = (float) mx - t.x;
					dragOffY = (float) my - t.y;
					UiSounds.click(true);
					return true;
				}
				if (btn == 0) {
					UiSounds.click(true);
					t.action.run();
					return true;
				}
			}
		}
		return super.mouseClicked(click, doubled);
	}

	@Override
	public boolean mouseDragged(Click click, double dx, double dy) {
		if (draggingFov) {
			updateFov(click.x());
			return true;
		}
		if (draggingTile != null) {
			float nx = (float) click.x() - dragOffX;
			float ny = (float) click.y() - dragOffY;
			// Clean 8px snap grid
			nx = Math.round(nx / 8f) * 8f;
			ny = Math.round(ny / 8f) * 8f;
			draggingTile.x = Math.max(8, Math.min(width - TILE_W - 8, nx));
			draggingTile.y = Math.max(66, Math.min(height - TILE_H - 42, ny));
			return true;
		}
		return super.mouseDragged(click, dx, dy);
	}

	@Override
	public boolean mouseReleased(Click click) {
		if (draggingFov) {
			draggingFov = false;
			client.options.write();
			return true;
		}
		if (draggingTile != null) {
			draggingTile = null;
			saveLayout();
			return true;
		}
		return super.mouseReleased(click);
	}

	@Override
	public boolean keyPressed(KeyInput input) {
		if (input.key() == 256) {
			close();
			return true;
		}
		return super.keyPressed(input);
	}

	@Override
	public void close() {
		client.options.write();
		if (editLayout) saveLayout();
		UiSounds.close();
		client.setScreen(parent);
	}
}
