package dev.starfall.client.render;

import net.minecraft.client.MinecraftClient;
import net.minecraft.sound.SoundCategory;

import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.FloatControl;
import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.InputStream;

/**
 * Clean looping anthem player for the Israel Companion (plays hatikvah.wav with gentle pauses while active).
 */
public final class CompanionAnthemAudio {
	private static volatile boolean wantPlay;
	private static volatile float wantVol;
	private static Thread worker;
	private static volatile Clip activeClip;
	private static byte[] cachedBytes;

	private CompanionAnthemAudio() {
	}

	public static void update(boolean shouldSing, float sliderVol01) {
		MinecraftClient mc = MinecraftClient.getInstance();
		float master = mc != null ? mc.options.getSoundVolume(SoundCategory.MASTER) : 1.0f;
		float v = Math.max(0f, Math.min(1f, sliderVol01 * master));
		boolean active = shouldSing && v > 0.01f;
		wantVol = v;
		wantPlay = active;

		if (!active) {
			stopClip();
			return;
		}
		applyGain(activeClip, v);
		if (worker == null || !worker.isAlive()) {
			worker = new Thread(CompanionAnthemAudio::loop, "Starfall Companion Anthem");
			worker.setDaemon(true);
			worker.start();
		}
	}

	public static void stop() {
		wantPlay = false;
		stopClip();
	}

	private static void stopClip() {
		Clip c = activeClip;
		if (c != null) {
			try {
				c.stop();
				c.close();
			} catch (Throwable ignored) {
			}
			activeClip = null;
		}
	}

	private static void applyGain(Clip clip, float linear) {
		if (clip == null || !clip.isOpen()) return;
		try {
			if (clip.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
				FloatControl g = (FloatControl) clip.getControl(FloatControl.Type.MASTER_GAIN);
				float db = (float) (20.0 * Math.log10(Math.max(0.0001f, linear)));
				g.setValue(Math.max(g.getMinimum(), Math.min(g.getMaximum(), db)));
			}
		} catch (Throwable ignored) {
		}
	}

	private static void loop() {
		while (wantPlay) {
			try {
				if (cachedBytes == null) {
					try (InputStream is = CompanionAnthemAudio.class.getResourceAsStream("/assets/starfall/sounds/companion/hatikvah.wav")) {
						if (is == null) return;
						cachedBytes = is.readAllBytes();
					}
				}
				try (AudioInputStream ais = AudioSystem.getAudioInputStream(new BufferedInputStream(new ByteArrayInputStream(cachedBytes)))) {
					Clip clip = AudioSystem.getClip();
					clip.open(ais);
					activeClip = clip;
					applyGain(clip, wantVol);
					clip.start();
					while (wantPlay && clip.isOpen() && (clip.isRunning() || clip.getMicrosecondPosition() < 50_000L)) {
						applyGain(clip, wantVol);
						Thread.sleep(120);
					}
					clip.stop();
					clip.close();
					activeClip = null;
				}
				// Gentle 3-second breath between verses
				for (int i = 0; i < 30 && wantPlay; i++) Thread.sleep(100);
			} catch (Throwable t) {
				stopClip();
				return;
			}
		}
	}
}
