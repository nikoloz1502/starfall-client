package dev.starfall.client.util;

/** Measures time between frames so animations run at the same speed at any FPS. */
public final class FrameTimer {
	private long last = System.nanoTime();
	private float delta;

	public float tick() {
		long now = System.nanoTime();
		delta = Math.min(0.1f, (now - last) / 1_000_000_000f);
		last = now;
		return delta;
	}

	public float delta() {
		return delta;
	}

	public float approach(float current, float target, float speed) {
		float next = current + (target - current) * Math.min(1f, delta * speed);
		return Math.abs(next - target) < 0.002f ? target : next;
	}
}
