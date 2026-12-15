package dev.starfall.client.voice;

/**
 * Voice changer for your own microphone (48 kHz mono 16-bit frames). Runs on the voice chat's microphone thread
 * and keeps its own filter state between frames.
 */
public final class VoiceEffects {
	private static final int RATE = 48000;

	// pitch shifter: delay line read by two crossfaded taps moving at a different speed
	private static final int PITCH_BUF = 4096, WINDOW = 1920;
	private final float[] pitchBuf = new float[PITCH_BUF];
	private int writePos;
	private double readOffset;

	private final float[] echoBuf = new float[RATE]; // up to 1 s
	private int echoPos;

	private double ringPhase;
	private float hpPrevIn, hpPrevOut, lpPrev;
	private long noiseSeed = 0x2545F4914F6CDD1DL;

	/** effect: 0 none, 1 robot, 2 high, 3 low, 4 radio, 5 echo, 6 cave, 7 monster. */
	public void process(short[] pcm, int effect, float gain, float gate) {
		float level = VoiceState.level(pcm);
		boolean gated = gate > 0 && level < gate;
		for (int i = 0; i < pcm.length; i++) {
			float s = gated ? 0f : pcm[i] / 32768f;
			s *= gain;
			s = switch (effect) {
				case 1 -> robot(s);
				case 2 -> pitch(s, 1.45);
				case 3 -> pitch(s, 0.72);
				case 4 -> radio(s);
				case 5 -> echo(s, RATE / 4, 0.42f, 0.5f);
				case 6 -> echo(s, RATE / 9, 0.62f, 0.45f);
				case 7 -> softClip(pitch(s, 0.6) * 1.8f);
				default -> s;
			};
			pcm[i] = (short) Math.max(-32768, Math.min(32767, Math.round(softClip(s) * 32767f)));
		}
	}

	private float robot(float s) {
		ringPhase += 2 * Math.PI * 70.0 / RATE;
		if (ringPhase > 2 * Math.PI) ringPhase -= 2 * Math.PI;
		return (float) (s * (0.35 + 0.65 * Math.sin(ringPhase))) * 1.4f;
	}

	private float pitch(float s, double ratio) {
		pitchBuf[writePos] = s;
		readOffset += 1.0 - ratio; // how far the read head drifts from the write head per sample
		if (readOffset < 0) readOffset += WINDOW;
		if (readOffset >= WINDOW) readOffset -= WINDOW;
		double d1 = readOffset, d2 = (readOffset + WINDOW / 2.0) % WINDOW;
		float a = tap(d1), b = tap(d2);
		// triangular crossfade so each tap is silent when it wraps around
		float w1 = (float) (1 - Math.abs(d1 / WINDOW * 2 - 1));
		float w2 = 1 - w1;
		writePos = (writePos + 1) % PITCH_BUF;
		return a * w1 + b * w2;
	}

	private float tap(double delay) {
		double pos = writePos - delay - 1;
		while (pos < 0) pos += PITCH_BUF;
		int i0 = (int) pos;
		float frac = (float) (pos - i0);
		float x0 = pitchBuf[i0 % PITCH_BUF], x1 = pitchBuf[(i0 + 1) % PITCH_BUF];
		return x0 + (x1 - x0) * frac;
	}

	private float radio(float s) {
		// band-pass ~300-3400 Hz (one-pole high-pass + low-pass), crunch and a little hiss
		float hp = 0.96f * (hpPrevOut + s - hpPrevIn);
		hpPrevIn = s;
		hpPrevOut = hp;
		lpPrev += 0.35f * (hp - lpPrev);
		noiseSeed ^= noiseSeed << 13;
		noiseSeed ^= noiseSeed >>> 7;
		noiseSeed ^= noiseSeed << 17;
		float noise = ((noiseSeed & 0xFFFF) / 65535f - 0.5f) * 0.012f;
		return softClip(lpPrev * 2.6f) * 0.8f + noise;
	}

	private float echo(float s, int delay, float feedback, float mix) {
		int readPos = (echoPos - delay + echoBuf.length) % echoBuf.length;
		float delayed = echoBuf[readPos];
		echoBuf[echoPos] = s + delayed * feedback;
		echoPos = (echoPos + 1) % echoBuf.length;
		return s + delayed * mix;
	}

	private static float softClip(float x) {
		if (x > 1f) return 1f - 0.0001f;
		if (x < -1f) return -1f + 0.0001f;
		return x - x * x * x / 3f * 0.3f;
	}
}
