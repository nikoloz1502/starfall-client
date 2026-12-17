package dev.starfall.client.module.hud;

import dev.starfall.client.StarfallClient;
import dev.starfall.client.module.HudModule;
import dev.starfall.client.music.LocalMusic;
import dev.starfall.client.music.MusicLibrary;
import dev.starfall.client.music.SystemMedia;
import dev.starfall.client.setting.BoolSetting;
import dev.starfall.client.setting.ModeSetting;
import dev.starfall.client.util.L;
import dev.starfall.client.util.Render;
import dev.starfall.client.util.Theme;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.KeyBinding;

/**
 * Portable Now Playing HUD widget supporting live Spotify, SoundCloud, YouTube Music & WAV.
 */
public final class MusicHudModule extends HudModule {
	public final ModeSetting style = add(new ModeSetting("style", "Вид мини-плеера", 1, "Компактный", "Карточка с эквалайзером"));
	public final BoolSetting autoDetect = add(new BoolSetting("auto_detect", "Авто-захват Spotify / SoundCloud / YT Music", true));

	public MusicHudModule() {
		super("music_hud", "Мини-плеер", "Портативный виджет Spotify, SoundCloud, YouTube Music и WAV (клавиша F7)", true, 0.72F, 0.06F);
	}

	private boolean isCard() {
		return style.is(1);
	}

	@Override
	public int getWidth(boolean editor) {
		return isCard() ? 156 : 124;
	}

	@Override
	public int getHeight(boolean editor) {
		return isCard() ? 28 : 18;
	}

	@Override
	public void draw(DrawContext ctx, boolean editor) {
		int w = getWidth(editor), h = getHeight(editor);
		this.drawBackground(ctx, w, h);

		MusicLibrary.Entry selected = MusicLibrary.selected();
		SystemMedia.NowPlaying live = autoDetect.on() ? SystemMedia.nowPlaying() : null;

		MusicLibrary.Service svc;
		String name;
		if (selected != null && selected.local() && LocalMusic.playing()) {
			svc = MusicLibrary.Service.LOCAL;
			name = selected.name();
		} else if (live != null) {
			svc = live.service();
			name = live.title();
		} else if (selected != null) {
			svc = selected.service();
			name = selected.name();
		} else {
			svc = MusicLibrary.Service.SPOTIFY;
			name = editor ? "Starfall · Spotify / SC / YT" : L.t("Музыка");
		}

		int accent = svc.color();
		KeyBinding key = StarfallClient.musicKey;
		String hint = key != null && !key.isUnbound() ? key.getBoundKeyLocalizedText().getString() : "";

		if (isCard()) {
			// Service accent bar on left
			ctx.fill(2, 4, 4, h - 4, accent);

			// Live 3-bar equalizer
			double t = System.nanoTime() * 1e-9;
			boolean activeAudio = (live != null) || (selected != null && selected.local() && LocalMusic.playing()) || editor;
			for (int i = 0; i < 3; i++) {
				float f = activeAudio ? (0.28f + 0.72f * (float) Math.abs(Math.sin(t * (4.5 + i * 1.2) + i * 1.3))) : 0.25f;
				int bh = Math.max(2, Math.round(11 * f));
				int bx = 8 + i * 3;
				ctx.fill(bx, 18 - bh, bx + 2, 18, accent);
			}

			// Track title + service tag
			this.text(ctx, font().trimToWidth(name, w - 26), 21, 5, this.textColor(0.0F));
			this.text(ctx, svc.title, 21, 16, accent);
			if (!hint.isEmpty()) {
				int hw = font().getWidth(hint);
				this.text(ctx, hint, w - hw - 6, 16, Theme.SUBTEXT);
			}
			if (selected != null && selected.local() && LocalMusic.playing()) {
				int end = 6 + Math.round((w - 12) * LocalMusic.progress());
				ctx.fill(6, h - 2, end, h - 1, Render.withAlpha(accent, 210));
			}
		} else {
			int hintW = Math.min(34, font().getWidth(hint));
			int reserved = hintW == 0 ? 6 : hintW + 10;
			this.text(ctx, "♪", 5, 5, accent);
			this.text(ctx, font().trimToWidth(name, w - 18 - reserved), 16, 5, this.textColor(0.0F));
			if (hintW > 0) {
				this.text(ctx, font().trimToWidth(hint, hintW), w - hintW - 5, 5, Theme.SUBTEXT);
			}
			if (selected != null && selected.local() && LocalMusic.playing()) {
				int end = 5 + Math.round((w - 10) * LocalMusic.progress());
				if (end > 5) ctx.fill(5, 16, end, 17, Render.withAlpha(accent, 190));
			}
		}
	}
}
