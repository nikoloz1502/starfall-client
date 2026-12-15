package dev.starfall.client.replay;

import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.util.L;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;

import java.nio.file.Path;
import java.util.List;

/** Starfall's side of replays: everything is recorded and played by the real Replay Mod (see {@link ReplayBridge}). */
public final class Replay {
	/** Last result of a clip save, shown in the tools window. */
	public static volatile String lastMessage = "";

	private Replay() {
	}

	public static void tick(MinecraftClient mc) {
		ModuleManager.REPLAY.tick(mc);
	}

	public static void saveClip(MinecraftClient mc) {
		int seconds = (int) Math.round(ModuleManager.REPLAY.seconds.get());
		lastMessage = L.t("Сохраняю клип…");
		ReplayBridge.saveClip(seconds, message -> mc.execute(() -> {
			lastMessage = L.t(message);
			if (mc.player != null) mc.inGameHud.setOverlayMessage(Text.literal("✦ " + lastMessage), false);
		}));
	}

	public static List<Path> clips() {
		return ReplayBridge.replays();
	}
}
