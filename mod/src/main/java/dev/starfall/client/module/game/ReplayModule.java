package dev.starfall.client.module.game;

import dev.starfall.client.module.Category;
import dev.starfall.client.module.Module;
import dev.starfall.client.replay.Replay;
import dev.starfall.client.replay.ReplayBridge;
import dev.starfall.client.setting.ActionSetting;
import dev.starfall.client.setting.BoolSetting;
import dev.starfall.client.setting.SliderSetting;
import dev.starfall.client.util.L;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;

/** Replays through the real Replay Mod, plus Starfall extras: clips of the last seconds on a key, markers, options. */
public class ReplayModule extends Module {
	public final SliderSetting seconds = add(new SliderSetting("clip_seconds", "Длина клипа", 10, 300, 5, 30, " с"));
	public final BoolSetting always = add(new BoolSetting("always_record", "Всегда записывать (нужно для клипов)", true));
	public final BoolSetting indicator = add(new BoolSetting("indicator", "Значок записи на экране", true));
	public final BoolSetting askName = add(new BoolSetting("ask_name", "Спрашивать имя при сохранении записи", false));
	private final ActionSetting clip = add(new ActionSetting("save", "Клип последних секунд (F8)", "Сохранить", () -> Replay.saveClip(MinecraftClient.getInstance())));
	private final ActionSetting marker = add(new ActionSetting("marker", "Метка в записи", "Поставить", this::marker));
	private final ActionSetting viewer = add(new ActionSetting("viewer", "Просмотр и монтаж (Replay Mod)", "Открыть", ReplayModule::openViewer));

	public ReplayModule() {
		super("replay", "Повторы", "Replay Mod внутри Starfall: запись игры, клипы последних секунд (F8), просмотр, камера и рендер видео",
			Category.GAMEPLAY, true);
	}

	public void tick(MinecraftClient mc) {
		if (!isEnabled() || !ReplayBridge.installed()) return;
		ReplayBridge.applySettings(always.on(), indicator.on(), askName.on());
		if (keyBinding != null) {
			while (keyBinding.wasPressed()) {
				if (mc.player != null) Replay.saveClip(mc);
			}
		}
	}

	private void marker() {
		MinecraftClient mc = MinecraftClient.getInstance();
		try {
			if (!ReplayBridge.recording()) throw new IllegalStateException();
			ReplayBridge.addMarker("Starfall");
			if (mc.player != null) mc.inGameHud.setOverlayMessage(Text.literal(L.t("✦ Метка поставлена")), false);
		} catch (Exception e) {
			Replay.lastMessage = L.t(ReplayBridge.installed() ? "Replay Mod сейчас не записывает" : "Replay Mod не установлен");
		}
	}

	public static void openViewer() {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (!ReplayBridge.installed()) {
			Replay.lastMessage = L.t("Replay Mod не установлен");
			return;
		}
		if (mc.world != null) {
			Replay.lastMessage = L.t("Просмотр повторов — из главного меню (выйдите из мира)");
			if (mc.player != null) mc.inGameHud.setOverlayMessage(Text.literal("✦ " + Replay.lastMessage), false);
			return;
		}
		try {
			ReplayBridge.openViewer();
		} catch (Exception e) {
			Replay.lastMessage = L.t("Не удалось открыть Replay Mod: ") + e;
		}
	}
}
