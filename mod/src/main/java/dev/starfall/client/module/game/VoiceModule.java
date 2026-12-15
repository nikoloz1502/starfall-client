package dev.starfall.client.module.game;

import dev.starfall.client.module.Category;
import dev.starfall.client.module.HudModule;
import dev.starfall.client.setting.ActionSetting;
import dev.starfall.client.setting.BoolSetting;
import dev.starfall.client.setting.ModeSetting;
import dev.starfall.client.setting.SliderSetting;
import dev.starfall.client.social.Friends;
import dev.starfall.client.social.Toasts;
import dev.starfall.client.util.L;
import dev.starfall.client.util.Render;
import dev.starfall.client.util.Theme;
import dev.starfall.client.voice.VoiceState;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.PlayerSkinDrawer;
import net.minecraft.client.network.PlayerListEntry;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Starfall's layer over Simple Voice Chat: a themed "who is talking" panel with voice levels and your mic state,
 * voice effects for your microphone, mic boost, noise gate, incoming volume and a friends-only mode.
 */
public class VoiceModule extends HudModule {
	private static final int W = 150, ROW = 18;

	public final ModeSetting effect = add(new ModeSetting("effect", "Эффект голоса", 0, "Нет", "Робот", "Высокий голос", "Низкий голос",
		"Рация", "Эхо", "Пещера", "Монстр"));
	public final SliderSetting micGain = add(new SliderSetting("mic_gain", "Усиление микрофона", 50, 300, 5, 100, "%"));
	public final SliderSetting gate = add(new SliderSetting("gate", "Порог шума (0 = выкл)", 0, 100, 5, 0, "%"));
	public final SliderSetting incoming = add(new SliderSetting("incoming", "Громкость голосов", 25, 300, 5, 100, "%"));
	public final BoolSetting friendsOnly = add(new BoolSetting("friends_only", "Слышать только друзей", false));
	public final BoolSetting showSelf = add(new BoolSetting("show_self", "Свой микрофон в панели", true));
	public final BoolSetting showOthers = add(new BoolSetting("show_others", "Показывать, кто говорит", true));
	private final ActionSetting openSvc = add(new ActionSetting("open_svc", "Настройки Simple Voice Chat", "Открыть", () -> {
		Runnable r = VoiceState.openSettings;
		if (r != null) r.run();
		else Toasts.push(L.t("Голосовой чат"), L.t("Simple Voice Chat не установлен"));
	}));

	public VoiceModule() {
		super("voice", "Голосовой чат", "Оформление и эффекты для Simple Voice Chat: кто говорит, эффекты голоса, громкость",
			Category.GAMEPLAY, true, 0.005f, 0.78f);
	}

	private List<Map.Entry<UUID, VoiceState.Talk>> rows(boolean editor) {
		return showOthers.on() ? VoiceState.speakers() : List.of();
	}

	@Override
	public boolean shouldRender() {
		VoiceState.Mic mic = VoiceState.mic();
		if (mic == VoiceState.Mic.NOT_INSTALLED) return false;
		return showSelf.on() || !rows(false).isEmpty();
	}

	@Override
	public int getWidth(boolean editor) {
		return W;
	}

	@Override
	public int getHeight(boolean editor) {
		int n = rows(editor).size();
		if (editor && n == 0) n = 2;
		return 6 + (showSelf.on() ? ROW : 0) + n * ROW;
	}

	private static String micText(VoiceState.Mic mic) {
		return switch (mic) {
			case NOT_INSTALLED -> L.t("Simple Voice Chat не установлен");
			case NOT_CONNECTED -> L.t("Нет связи с голосовым чатом");
			case DISABLED -> L.t("Голосовой чат выключен");
			case MUTED -> L.t("Микрофон выключен");
			case SILENT -> L.t("Микрофон: тишина");
			case TALKING -> L.t("Вы говорите");
			case WHISPERING -> L.t("Вы шепчете");
		};
	}

	@Override
	public void draw(DrawContext ctx, boolean editor) {
		int h = getHeight(editor);
		drawBackground(ctx, W, h);
		Render.round(ctx, 0, 0, 2, h, Theme.accent, 0);
		int y = 3;
		if (showSelf.on()) {
			VoiceState.Mic mic = VoiceState.mic();
			boolean talking = mic == VoiceState.Mic.TALKING || mic == VoiceState.Mic.WHISPERING;
			int dot = switch (mic) {
				case TALKING, WHISPERING -> 0xFF5BE37D;
				case SILENT -> Theme.accent;
				case MUTED, DISABLED -> 0xFFFF5B6E;
				default -> 0xFF8C93A3;
			};
			// mic pill with pulsing ring while talking
			float pulse = talking ? 0.5f + 0.5f * (float) Math.sin(System.currentTimeMillis() / 120.0) : 0f;
			Render.round(ctx, 6, y + 3, 10, 10, Render.withAlpha(dot, talking ? 0x60 : 0x30), 5);
			Render.round(ctx, 8 - Math.round(pulse), y + 5 - Math.round(pulse), 6 + Math.round(pulse * 2), 6 + Math.round(pulse * 2), dot, 4);
			String t = editor && mic == VoiceState.Mic.NOT_INSTALLED ? L.t("Вы говорите") : micText(mic);
			text(ctx, font().trimToWidth(t, W - 60), 21, y + 5, textColor(0));
			if (effect.get() != 0) {
				String fx = effect.mode();
				text(ctx, fx, W - 6 - font().getWidth(fx), y + 5, Render.withAlpha(Theme.accent, 0xFF));
			}
			y += ROW;
		}
		List<Map.Entry<UUID, VoiceState.Talk>> list = rows(editor);
		if (editor && list.isEmpty()) {
			drawRow(ctx, y, null, "Steve", 0.6f, false, true);
			drawRow(ctx, y + ROW, null, "Alex", 0.3f, true, false);
			return;
		}
		for (Map.Entry<UUID, VoiceState.Talk> e : list) {
			PlayerListEntry entry = mc().getNetworkHandler() != null ? mc().getNetworkHandler().getPlayerListEntry(e.getKey()) : null;
			String name = entry != null ? entry.getProfile().name() : e.getKey().toString().substring(0, 8);
			drawRow(ctx, y, entry, name, e.getValue().level(), e.getValue().whisper(), Friends.isFriend(name));
			y += ROW;
		}
	}

	private void drawRow(DrawContext ctx, int y, PlayerListEntry entry, String name, float level, boolean whisper, boolean friend) {
		if (entry != null) PlayerSkinDrawer.draw(ctx, entry.getSkinTextures(), 6, y + 2, 12);
		else Render.round(ctx, 6, y + 2, 12, 12, Theme.LINE, 2);
		String shown = (Friends.usesStarfall(name) ? "✦ " : "") + name + (whisper ? L.t(" (шёпот)") : "");
		text(ctx, font().trimToWidth(shown, W - 70), 22, y + 4, friend ? Theme.accent : textColor(0));
		// voice level: five bars that light up with loudness
		int bx = W - 34;
		for (int i = 0; i < 5; i++) {
			int bh = 3 + i * 2;
			boolean on = level * 5.5f > i;
			Render.round(ctx, bx + i * 6, y + 13 - bh, 4, bh, on ? Render.lerpColor(0xFF5BE37D, 0xFFFFD25B, i / 4f) : 0x40FFFFFF, 1);
		}
	}
}
