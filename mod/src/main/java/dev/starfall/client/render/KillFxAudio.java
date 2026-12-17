package dev.starfall.client.render;

import net.minecraft.client.MinecraftClient;
import net.minecraft.sound.SoundCategory;

import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.FloatControl;
import javax.sound.sampled.LineEvent;
import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * High-impact HD WAV audio player for custom 3D kill effects (loud, clean, overlap-capable).
 */
public final class KillFxAudio {
	private static final ExecutorService EXEC = Executors.newCachedThreadPool(r -> {
		Thread t = new Thread(r, "Starfall KillFX Audio");
		t.setDaemon(true);
		return t;
	});
	private static final Map<String, byte[]> BYTES = new ConcurrentHashMap<>();

	private KillFxAudio() {}

	/** Plays a bundled WAV from /assets/starfall/sounds/killfx/<name>.wav at loud impact gain. */
	public static void play(String name, float effectVolume01, float boost) {
		MinecraftClient mc = MinecraftClient.getInstance();
		float master = mc != null ? mc.options.getSoundVolume(SoundCategory.MASTER) : 1.0f;
		// Keep shahed/strike effects noticeably loud and punchy even at default 40% effect slider
		float linear = Math.min(1.0f, Math.max(0.0f, (0.35f + effectVolume01 * 0.65f) * master * boost));
		if (linear <= 0.005f) return;

		EXEC.execute(() -> {
			try {
				byte[] data = BYTES.computeIfAbsent(name, KillFxAudio::loadBytes);
				if (data == null || data.length == 0) return;
				try (AudioInputStream ais = AudioSystem.getAudioInputStream(new BufferedInputStream(new ByteArrayInputStream(data)))) {
					Clip clip = AudioSystem.getClip();
					clip.open(ais);
					if (clip.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
						FloatControl gain = (FloatControl) clip.getControl(FloatControl.Type.MASTER_GAIN);
						float db = (float) (20.0 * Math.log10(Math.max(0.0001f, linear)));
						// Allow slight positive boost up to device max (+6 dB) when boost > 1
						if (boost > 1.0f) db += Math.min(6.0f, (boost - 1.0f) * 6.0f);
						gain.setValue(Math.max(gain.getMinimum(), Math.min(gain.getMaximum(), db)));
					}
					clip.addLineListener(ev -> {
						if (ev.getType() == LineEvent.Type.STOP) clip.close();
					});
					clip.start();
				}
			} catch (Throwable ignored) {
			}
		});
	}

	private static byte[] loadBytes(String name) {
		try (InputStream is = KillFxAudio.class.getResourceAsStream("/assets/starfall/sounds/killfx/" + name + ".wav")) {
			if (is == null) return new byte[0];
			return is.readAllBytes();
		} catch (Throwable t) {
			return new byte[0];
		}
	}
}
