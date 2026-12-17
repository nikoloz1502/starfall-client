package dev.starfall.client.gui;

import dev.starfall.client.music.LocalMusic;
import dev.starfall.client.music.MusicLibrary;
import dev.starfall.client.music.SystemMedia;
import dev.starfall.client.util.FrameTimer;
import dev.starfall.client.util.L;
import dev.starfall.client.util.Render;
import dev.starfall.client.util.Smooth;
import dev.starfall.client.util.Theme;
import dev.starfall.client.util.UiSounds;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

/**
 * Portable Multi-Service Music Player (Spotify, SoundCloud, YouTube Music & local WAV):
 *  - Portable Compact Mode (default): draggable floating Liquid Glass player widget with zero world dimming,
 *    live Now Playing detection, animated equalizer, transport + volume controls & instant service launchers!
 *  - Expanded Library Mode: add & launch Spotify, SoundCloud, YouTube Music links or local WAV files.
 */
public final class MusicScreen extends Screen {
	private static boolean portableMode = true;
	private static float savedX = -1f, savedY = -1f;

	private final Screen parent;
	private final FrameTimer anim = new FrameTimer();
	private float openT;
	private float eqTime;
	private int winX, winY, winW, winH;
	private boolean dragging;
	private double grabX, grabY;

	private TextFieldWidget nameField;
	private TextFieldWidget linkField;
	private int page;
	private String status = "";

	public MusicScreen(Screen parent) {
		super(Text.literal("Музыка"));
		this.parent = parent;
	}

	@Override
	public boolean shouldPause() {
		return false;
	}

	@Override
	public void close() {
		UiSounds.close();
		client.setScreen(parent);
	}

	@Override
	public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
		// In portable mode, keep the world crystal clear (no dark dimming!)
		if (client.world == null) {
			super.renderBackground(context, mouseX, mouseY, delta);
		} else if (!portableMode) {
			context.fill(0, 0, width, height, 0x55000000);
		}
	}

	private void computeLayout() {
		winW = portableMode ? 276 : Math.min(404, width - 24);
		winH = portableMode ? 124 : Math.min(284, height - 24);
		if (savedX < 0 || savedY < 0) {
			winX = portableMode ? Math.max(12, width - winW - 14) : (width - winW) / 2;
			winY = portableMode ? 14 : (height - winH) / 2;
		} else {
			winX = Math.max(4, Math.min(width - winW - 4, Math.round(savedX * width)));
			winY = Math.max(4, Math.min(height - winH - 4, Math.round(savedY * height)));
		}
	}

	private int pageSize() {
		return Math.max(1, (winH - 142) / 22);
	}

	private int pageCount() {
		return Math.max(1, (MusicLibrary.entries().size() + pageSize() - 1) / pageSize());
	}

	@Override
	protected void init() {
		computeLayout();
		rebuildWidgets();
	}

	private void rebuildWidgets() {
		String savedName = nameField == null ? "" : nameField.getText();
		String savedLink = linkField == null ? "" : linkField.getText();
		clearChildren();
		nameField = null;
		linkField = null;

		if (portableMode) return; // Portable mode draws ultra-clean custom glass buttons directly!

		int x = winX + 12;
		int y = winY + 78;
		int w = winW - 24;
		int nameW = w / 4;
		int addW = 62;
		nameField = field("Название", x, y, nameW, 48, savedName);
		linkField = field("Ссылка Spotify / SoundCloud / YT Music", x + nameW + 4, y, w - nameW - addW - 8, 320, savedLink);
		control(L.t("Добавить"), x + w - addW, y, addW, this::saveLink);

		int btnW = (w - 12) / 4;
		control("Spotify", x, y + 24, btnW, () -> openService(MusicLibrary.spotifyHome(), "Spotify"));
		control("SoundCloud", x + btnW + 4, y + 24, btnW, () -> openService(MusicLibrary.soundCloudHome(), "SoundCloud"));
		control("YT Music", x + (btnW + 4) * 2, y + 24, btnW, () -> openService(MusicLibrary.youtubeMusicHome(), "YouTube Music"));
		control(L.t("+ WAV"), x + (btnW + 4) * 3, y + 24, w - (btnW + 4) * 3, this::chooseFile);

		page = Math.min(page, pageCount() - 1);
		List<MusicLibrary.Entry> entries = MusicLibrary.entries();
		MusicLibrary.Entry selected = MusicLibrary.selected();
		int start = page * pageSize();
		for (int i = start; i < Math.min(entries.size(), start + pageSize()); i++) {
			MusicLibrary.Entry entry = entries.get(i);
			int row = y + 60 + (i - start) * 22;
			String label = (entry.equals(selected) ? "♪ " : "") + entry.name() + " · " + entry.service().title;
			control(label, x, row, w - 25, () -> activate(entry));
			control("×", x + w - 21, row, 21, () -> {
				MusicLibrary.remove(entry);
				status = "";
				rebuildWidgets();
			}).setTooltip(Tooltip.of(Text.literal(L.t("Удалить"))));
		}

		if (pageCount() > 1) {
			int footer = winY + winH - 26;
			control("‹", x, footer, 24, () -> { page--; rebuildWidgets(); }).active = page > 0;
			control("›", x + w - 24, footer, 24, () -> { page++; rebuildWidgets(); }).active = page + 1 < pageCount();
		}
	}

	private ButtonWidget control(String label, int x, int y, int width, Runnable action) {
		String visible = textRenderer.trimToWidth(label, width - 6);
		ButtonWidget b = addDrawableChild(ButtonWidget.builder(Text.literal(visible), p -> {
			UiSounds.click(true);
			action.run();
		}).dimensions(x, y, width, 19).build());
		if (!visible.equals(label)) b.setTooltip(Tooltip.of(Text.literal(label)));
		return b;
	}

	private TextFieldWidget field(String label, int x, int y, int width, int length, String value) {
		Text caption = Text.literal(L.t(label));
		TextFieldWidget f = new TextFieldWidget(textRenderer, x, y, width, 19, caption);
		f.setPlaceholder(caption);
		f.setMaxLength(length);
		f.setText(value);
		return addDrawableChild(f);
	}

	@Override
	public void render(DrawContext ctx, int mx, int my, float delta) {
		Theme.update();
		anim.tick();
		openT = Math.min(1f, openT + anim.delta() * 5.2f);
		eqTime += anim.delta();
		float a = Render.easeOut(openT);

		SystemMedia.NowPlaying live = SystemMedia.nowPlaying();
		MusicLibrary.Entry selected = MusicLibrary.selected();
		MusicLibrary.Service activeSvc;
		String trackTitle;
		if (selected != null && selected.local() && LocalMusic.playing()) {
			activeSvc = MusicLibrary.Service.LOCAL;
			trackTitle = selected.name();
		} else if (live != null) {
			activeSvc = live.service();
			trackTitle = live.title();
		} else if (selected != null) {
			activeSvc = selected.service();
			trackTitle = selected.name();
		} else {
			activeSvc = MusicLibrary.Service.SPOTIFY;
			trackTitle = L.t("Запустите Spotify, SoundCloud или YT Music");
		}
		int svcColor = activeSvc.color();

		// Main Liquid Glass portable frame
		if (Theme.liquidGlass) {
			Smooth.rect(ctx, winX, winY, winW, winH, Render.mulAlpha(Render.withAlpha(Theme.BACKDROP, 148), a), 12f);
			Smooth.liquidGlass(ctx, winX, winY, winW, winH, 12f, a, svcColor);
			if (Theme.glow) Smooth.glow(ctx, winX, winY, winW, winH, svcColor, 0.25f * a, 12f);
		} else {
			Render.shadow(ctx, winX, winY, winW, winH, 8, a);
			Render.round(ctx, winX, winY, winW, winH, Render.mulAlpha(Render.withAlpha(Theme.BACKDROP, 232), a), 8);
			Render.roundOutline(ctx, winX, winY, winW, winH, Render.mulAlpha(Render.lerpColor(Theme.LINE, svcColor, 0.45f), a), 8);
		}

		// Top colored service accent hairline
		ctx.fill(winX + 12, winY + 1, winX + winW - 12, winY + 2, Render.mulAlpha(svcColor, a * 0.85f));

		// Header drag bar: Service badge + mode toggle + close
		int tagW = textRenderer.getWidth(activeSvc.title) + 12;
		Render.round(ctx, winX + 10, winY + 8, tagW, 14, Render.mulAlpha(Render.withAlpha(svcColor, 55), a), 5);
		Render.roundOutline(ctx, winX + 10, winY + 8, tagW, 14, Render.mulAlpha(Render.withAlpha(svcColor, 175), a), 5);
		ctx.drawText(textRenderer, activeSvc.title, winX + 16, winY + 11, Render.mulAlpha(svcColor, a), false);

		String modeLabel = portableMode ? L.t("☰ Список") : L.t("▣ Компакт");
		int modeW = textRenderer.getWidth(modeLabel) + 12;
		int closeX = winX + winW - 24;
		int modeX = closeX - modeW - 4;
		Panels.labeledButton(ctx, textRenderer, modeLabel, modeX, winY + 7, modeW, 16, mx, my, a);
		Panels.labeledButton(ctx, textRenderer, "×", closeX, winY + 7, 16, 16, mx, my, a);

		// Now Playing banner with live animated equalizer bars
		int npX = winX + 10, npY = winY + 27, npW = winW - 20;
		Render.round(ctx, npX, npY, npW, 24, Render.mulAlpha(0x60080C14, a), 6);
		for (int b = 0; b < 4; b++) {
			float hFrac = 0.25f + 0.75f * (float) Math.abs(Math.sin(eqTime * (4.2f + b * 1.1f) + b * 1.4f));
			int bh = Math.max(3, Math.round(12 * hFrac));
			int bx = npX + 8 + b * 4;
			ctx.fill(bx, npY + 18 - bh, bx + 2, npY + 18, Render.mulAlpha(svcColor, a));
		}
		String shownTitle = textRenderer.trimToWidth(trackTitle, npW - 34);
		ctx.drawTextWithShadow(textRenderer, shownTitle, npX + 28, npY + 8, Render.mulAlpha(Theme.TEXT, a));
		if (selected != null && selected.local() && LocalMusic.playing()) {
			int pw = Math.round((npW - 12) * LocalMusic.progress());
			ctx.fill(npX + 6, npY + 21, npX + 6 + pw, npY + 23, Render.mulAlpha(svcColor, a));
		}

		// Transport + Volume bar (always accessible in both Portable & Full modes!)
		int ty = winY + 55;
		int[] tBtns = transportRects(npX, ty, npW);
		String[] tLabels = {"⏮", "⏯", "⏭", "🔉", "🔊"};
		for (int i = 0; i < 5; i++) {
			int bx = tBtns[i * 2], bw = tBtns[i * 2 + 1];
			Panels.labeledButton(ctx, textRenderer, tLabels[i], bx, ty, bw, 18, mx, my, a);
		}

		if (portableMode) {
			// Quick launch pills for Spotify, SoundCloud & YouTube Music
			int sy = winY + 79;
			int sw = (npW - 8) / 3;
			drawServicePill(ctx, npX, sy, sw, 18, "Spotify", 0xFF1DB954, mx, my, a);
			drawServicePill(ctx, npX + sw + 4, sy, sw, 18, "SoundCloud", 0xFFFF5500, mx, my, a);
			drawServicePill(ctx, npX + (sw + 4) * 2, sy, npW - (sw + 4) * 2, 18, "YT Music", 0xFFFF2244, mx, my, a);

			String tip = !status.isEmpty() ? L.t(status) : L.t("Тяни за шапку · Пробел пауза · ← → трек · ↑ ↓ громкость");
			ctx.drawCenteredTextWithShadow(textRenderer, textRenderer.trimToWidth(tip, npW), winX + winW / 2, winY + 104, Render.mulAlpha(Theme.MUTED, a));
		} else {
			String hint = status.isEmpty() && LocalMusic.failed() ? L.t("Не удалось воспроизвести WAV") : L.t(status);
			if (hint.isEmpty()) {
				hint = MusicLibrary.entries().isEmpty()
					? L.t("Вставь ссылку Spotify, SoundCloud или YouTube Music — либо выбери WAV")
					: L.t("Сохранённые треки и плейлисты");
			}
			ctx.drawText(textRenderer, textRenderer.trimToWidth(hint, npW), winX + 12, winY + 126, Render.mulAlpha(Theme.SUBTEXT, a), false);
			if (pageCount() > 1) {
				ctx.drawCenteredTextWithShadow(textRenderer, (page + 1) + " / " + pageCount(), winX + winW / 2, winY + winH - 20, Render.mulAlpha(Theme.TEXT, a));
			}
		}

		super.render(ctx, mx, my, delta);
	}

	private int[] transportRects(int x, int y, int w) {
		int volW = 28;
		int gap = 4;
		int mainW = (w - volW * 2 - gap * 4) / 3;
		int x0 = x;
		int x1 = x0 + mainW + gap;
		int x2 = x1 + mainW + gap;
		int x3 = x2 + mainW + gap;
		int x4 = x3 + volW + gap;
		return new int[]{x0, mainW, x1, mainW, x2, mainW, x3, volW, x4, w - (x4 - x)};
	}

	private void drawServicePill(DrawContext ctx, int x, int y, int w, int h, String label, int col, int mx, int my, float a) {
		boolean hv = Render.inside(mx, my, x, y, w, h);
		int bg = hv ? Render.withAlpha(col, 95) : Render.withAlpha(col, 44);
		Render.round(ctx, x, y, w, h, Render.mulAlpha(bg, a), 5);
		Render.roundOutline(ctx, x, y, w, h, Render.mulAlpha(Render.withAlpha(col, hv ? 235 : 155), a), 5);
		ctx.drawCenteredTextWithShadow(textRenderer, label, x + w / 2, y + 5, Render.mulAlpha(hv ? 0xFFFFFFFF : Theme.TEXT, a));
	}

	@Override
	public boolean mouseClicked(Click click, boolean doubled) {
		double mx = click.x(), my = click.y();
		int closeX = winX + winW - 24;
		String modeLabel = portableMode ? L.t("☰ Список") : L.t("▣ Компакт");
		int modeW = textRenderer.getWidth(modeLabel) + 12;
		int modeX = closeX - modeW - 4;

		if (Render.inside(mx, my, closeX, winY + 7, 16, 16)) {
			close();
			return true;
		}
		if (Render.inside(mx, my, modeX, winY + 7, modeW, 16)) {
			UiSounds.click(true);
			portableMode = !portableMode;
			savedX = -1f;
			savedY = -1f;
			computeLayout();
			rebuildWidgets();
			return true;
		}

		// Transport + volume clicks
		int npX = winX + 10, npW = winW - 20, ty = winY + 55;
		int[] tBtns = transportRects(npX, ty, npW);
		SystemMedia.Command[] cmds = {
			SystemMedia.Command.PREVIOUS, SystemMedia.Command.TOGGLE, SystemMedia.Command.NEXT,
			SystemMedia.Command.VOL_DOWN, SystemMedia.Command.VOL_UP
		};
		for (int i = 0; i < 5; i++) {
			if (Render.inside(mx, my, tBtns[i * 2], ty, tBtns[i * 2 + 1], 18)) {
				UiSounds.click(true);
				media(cmds[i]);
				return true;
			}
		}

		if (portableMode) {
			int sy = winY + 79;
			int sw = (npW - 8) / 3;
			if (Render.inside(mx, my, npX, sy, sw, 18)) {
				UiSounds.click(true);
				openService(MusicLibrary.spotifyHome(), "Spotify");
				return true;
			}
			if (Render.inside(mx, my, npX + sw + 4, sy, sw, 18)) {
				UiSounds.click(true);
				openService(MusicLibrary.soundCloudHome(), "SoundCloud");
				return true;
			}
			if (Render.inside(mx, my, npX + (sw + 4) * 2, sy, npW - (sw + 4) * 2, 18)) {
				UiSounds.click(true);
				openService(MusicLibrary.youtubeMusicHome(), "YouTube Music");
				return true;
			}
		}

		// Drag window by header bar
		if (Render.inside(mx, my, winX, winY, winW, 26)) {
			dragging = true;
			grabX = mx - winX;
			grabY = my - winY;
			return true;
		}

		return super.mouseClicked(click, doubled);
	}

	@Override
	public boolean mouseDragged(Click click, double offsetX, double offsetY) {
		if (dragging) {
			winX = Math.max(4, Math.min(width - winW - 4, (int) Math.round(click.x() - grabX)));
			winY = Math.max(4, Math.min(height - winH - 4, (int) Math.round(click.y() - grabY)));
			savedX = winX / (float) Math.max(1, width);
			savedY = winY / (float) Math.max(1, height);
			if (!portableMode) rebuildWidgets();
			return true;
		}
		return super.mouseDragged(click, offsetX, offsetY);
	}

	@Override
	public boolean mouseReleased(Click click) {
		dragging = false;
		return super.mouseReleased(click);
	}

	@Override
	public boolean keyPressed(KeyInput input) {
		if (nameField != null && nameField.isFocused() || linkField != null && linkField.isFocused()) {
			return super.keyPressed(input);
		}
		switch (input.key()) {
			case GLFW.GLFW_KEY_SPACE -> { media(SystemMedia.Command.TOGGLE); return true; }
			case GLFW.GLFW_KEY_LEFT -> { media(SystemMedia.Command.PREVIOUS); return true; }
			case GLFW.GLFW_KEY_RIGHT -> { media(SystemMedia.Command.NEXT); return true; }
			case GLFW.GLFW_KEY_UP -> { media(SystemMedia.Command.VOL_UP); return true; }
			case GLFW.GLFW_KEY_DOWN -> { media(SystemMedia.Command.VOL_DOWN); return true; }
			default -> { return super.keyPressed(input); }
		}
	}

	private void openService(java.net.URI uri, String label) {
		status = SystemMedia.open(uri) ? "" : ("Не удалось открыть " + label);
	}

	private void saveLink() {
		if (linkField == null) return;
		if (MusicLibrary.parseLink(linkField.getText()) == null) {
			status = "Поддерживаются ссылки Spotify, SoundCloud и YouTube Music.";
		} else if (MusicLibrary.saveLink(nameField == null ? "" : nameField.getText(), linkField.getText())) {
			if (nameField != null) nameField.setText("");
			linkField.setText("");
			page = pageCount() - 1;
			status = "";
			rebuildWidgets();
		} else {
			status = "Список музыки заполнен";
		}
	}

	private void chooseFile() {
		String file = TinyFileDialogs.tinyfd_openFileDialog(L.t("Добавить WAV"), "", null, "WAV", false);
		if (file != null) {
			Path path = Path.of(file);
			if (!path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".wav")) {
				status = "Выбери файл WAV";
			} else if (MusicLibrary.saveFile(path)) {
				page = pageCount() - 1;
				status = "";
				rebuildWidgets();
			} else {
				status = "Список музыки заполнен";
			}
		}
	}

	private void activate(MusicLibrary.Entry entry) {
		if (entry.local()) {
			LocalMusic.play(entry);
		} else {
			if (!SystemMedia.open(entry.source())) {
				status = "Не удалось открыть " + entry.service().title;
				return;
			}
			LocalMusic.stop();
		}
		MusicLibrary.select(entry);
		status = "";
		rebuildWidgets();
	}

	private void media(SystemMedia.Command command) {
		MusicLibrary.Entry selection = MusicLibrary.selected();
		if (selection != null && selection.local()
			&& (command == SystemMedia.Command.TOGGLE || command == SystemMedia.Command.NEXT || command == SystemMedia.Command.PREVIOUS)) {
			if (command == SystemMedia.Command.TOGGLE) {
				if (!LocalMusic.toggle()) LocalMusic.play(selection);
				status = "";
			} else {
				List<MusicLibrary.Entry> local = MusicLibrary.entries().stream().filter(MusicLibrary.Entry::local).toList();
				if (!local.isEmpty()) {
					int offset = command == SystemMedia.Command.NEXT ? 1 : -1;
					int index = Math.floorMod(local.indexOf(selection) + offset, local.size());
					activate(local.get(index));
				}
			}
		} else {
			status = SystemMedia.send(command) ? "" : "Управление плеером недоступно";
		}
	}
}
