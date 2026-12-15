package dev.starfall.client.voice;

import dev.starfall.client.social.Friends;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.PlayerListEntry;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Shared state between Starfall and the Simple Voice Chat plugin. This class never touches the voice chat API, so it
 * is safe to use when Simple Voice Chat is not installed; the plugin fills it in from the audio threads.
 */
public final class VoiceState {
	public enum Mic { NOT_INSTALLED, NOT_CONNECTED, DISABLED, MUTED, SILENT, TALKING, WHISPERING }

	/** Last packet time and loudness (0..1) per speaking player. */
	public record Talk(long time, float level, boolean whisper) {
	}

	public static final Map<UUID, Talk> TALKING = new ConcurrentHashMap<>();
	/** UUIDs of your friends on the current server, refreshed every tick (read from audio threads). */
	public static final Set<UUID> FRIEND_IDS = ConcurrentHashMap.newKeySet();
	public static volatile float ownLevel;
	public static volatile long ownLast;
	/** Set by the plugin: reads the microphone state from the voice chat API. */
	public static volatile Supplier<Mic> micState;
	public static volatile Runnable openSettings;

	private VoiceState() {
	}

	public static boolean installed() {
		return FabricLoader.getInstance().isModLoaded("voicechat");
	}

	public static Mic mic() {
		if (!installed()) return Mic.NOT_INSTALLED;
		Supplier<Mic> s = micState;
		if (s == null) return Mic.NOT_CONNECTED;
		try {
			return s.get();
		} catch (Throwable t) {
			return Mic.NOT_CONNECTED;
		}
	}

	/** Loudness of a PCM frame, 0..1 (RMS, scaled for speech). */
	public static float level(short[] pcm) {
		if (pcm == null || pcm.length == 0) return 0f;
		double sum = 0;
		for (short s : pcm) sum += (double) s * s;
		double rms = Math.sqrt(sum / pcm.length) / 32768.0;
		return (float) Math.min(1.0, rms * 6.0);
	}

	public static void tick(MinecraftClient mc) {
		long now = System.currentTimeMillis();
		TALKING.entrySet().removeIf(e -> now - e.getValue().time() > 400);
		FRIEND_IDS.clear();
		if (mc.getNetworkHandler() == null) return;
		for (PlayerListEntry e : mc.getNetworkHandler().getPlayerList()) {
			if (Friends.isFriend(e.getProfile().name())) FRIEND_IDS.add(e.getProfile().id());
		}
	}

	/** Speakers sorted loudest first, for the HUD. */
	public static List<Map.Entry<UUID, Talk>> speakers() {
		List<Map.Entry<UUID, Talk>> list = new ArrayList<>(TALKING.entrySet());
		list.sort((a, b) -> Float.compare(b.getValue().level(), a.getValue().level()));
		return list;
	}
}
