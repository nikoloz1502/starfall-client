package dev.starfall.client.render;

import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Duck interface implemented on ItemEntityRenderState + lightweight per-entity tumble physics cache.
 */
public interface ItemPhysicsState {
	boolean starfall$onGround();
	void starfall$setOnGround(boolean v);

	boolean starfall$inWater();
	void starfall$setInWater(boolean v);

	boolean starfall$isBlock();
	void starfall$setIsBlock(boolean v);

	float starfall$pitch();
	void starfall$setPitch(float v);

	float starfall$yaw();
	void starfall$setYaw(float v);

	float starfall$roll();
	void starfall$setRoll(float v);

	final class Tracker {
		private static final class Entry {
			float pitch;
			float roll;
			final float restYaw;
			final float spinSign;
			long lastNs;
			boolean init;

			Entry(int entityId) {
				int h = entityId * 0x45d9f3b;
				h = ((h >> 16) ^ h) * 0x45d9f3b;
				h = (h >> 16) ^ h;
				this.restYaw = ((h & 0xFFFF) / 65535f) * 360f;
				this.spinSign = (h & 1) == 0 ? 1f : -1f;
				this.lastNs = System.nanoTime();
			}
		}

		private static final Map<Integer, Entry> MAP = new ConcurrentHashMap<>();
		private static long lastPruneNs = System.nanoTime();

		private Tracker() {}

		public static void update(ItemPhysicsState state, int entityId, boolean onGround, boolean inWater, boolean isBlock, float spinSpeed, boolean layFlat) {
			long now = System.nanoTime();
			if (now - lastPruneNs > 5_000_000_000L) {
				lastPruneNs = now;
				Iterator<Map.Entry<Integer, Entry>> it = MAP.entrySet().iterator();
				while (it.hasNext()) {
					if (now - it.next().getValue().lastNs > 8_000_000_000L) it.remove();
				}
			}

			Entry e = MAP.computeIfAbsent(entityId, Entry::new);
			float dt = Math.min(0.05f, Math.max(0f, (now - e.lastNs) / 1_000_000_000f));
			e.lastNs = now;

			float targetPitch = (layFlat && !isBlock) ? 90f : 0f;
			if (!e.init) {
				e.init = true;
				e.pitch = onGround ? targetPitch : ((entityId * 53) % 360);
				e.roll = 0f;
			} else if (onGround) {
				// Smoothly settle onto the nearest flat resting orientation
				float snap = Math.round((e.pitch - targetPitch) / 180f) * 180f + targetPitch;
				float k = 1f - (float) Math.exp(-16f * dt);
				e.pitch += (snap - e.pitch) * k;
				e.roll += (0f - e.roll) * k;
			} else if (inWater) {
				float snap = Math.round((e.pitch - targetPitch) / 180f) * 180f + targetPitch;
				float k = 1f - (float) Math.exp(-6f * dt);
				e.pitch += (snap - e.pitch) * k;
				e.roll = (float) Math.sin(now * 2.5e-9 + entityId) * 9f;
			} else {
				// Tumble in mid-air
				e.pitch = (e.pitch + dt * 310f * spinSpeed * e.spinSign) % 360f;
				e.roll = (e.roll + dt * 115f * spinSpeed * -e.spinSign) % 360f;
			}

			state.starfall$setOnGround(onGround);
			state.starfall$setInWater(inWater);
			state.starfall$setIsBlock(isBlock);
			state.starfall$setPitch(e.pitch);
			state.starfall$setYaw(e.restYaw);
			state.starfall$setRoll(e.roll);
		}
	}
}
