package dev.starfall.client.emotes;

import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.social.Presence;
import dev.starfall.client.util.L;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.Perspective;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Starfall Emotes engine:
 *  - 8 expressive procedural 3D body animations (Griddy, На шарнирах, Jumpstyle, Breakdance, Backflip, Dab, Wave, Levitate)
 *  - Synced in real time to ALL Starfall Client players on the same multiplayer server via {@link Presence}
 */
public final class Emotes {
	public record Def(String id, String name, String desc, String icon, float durationSec, boolean loop, boolean allowWalk) {
	}

	public static final class Pose {
		public float headX, headY, headZ;
		public float bodyPitch, bodyYaw, bodyRoll, bodyY;
		public float rArmX, rArmY, rArmZ;
		public float lArmX, lArmY, lArmZ;
		public float rLegX, rLegY, rLegZ;
		public float lLegX, lLegY, lLegZ;
	}

	public static final List<Def> ALL = List.of(
		new Def("griddy", "Griddy", "Культовый танец с шагами и очками руками", "✦", 0f, true, true),
		new Def("hinges", "На шарнирах", "Болтающиеся шарнирные руки, ноги и голова", "◈", 0f, true, false),
		new Def("jumpstyle", "Jumpstyle", "Энергичные прыжки и быстрые махи ногами", "⚡", 0f, true, false),
		new Def("breakdance", "Брейкданс", "Вращение на спине и мельница ногами", "◎", 0f, true, false),
		new Def("backflip", "Сальто назад", "Прыжок и чёткое сальто на 360°", "↻", 1.15f, false, false),
		new Def("dab", "Даб", "Резкий классический даб в такт", "↗", 2.4f, false, true),
		new Def("wave", "Приветствие", "Дружелюбный взмах рукой и наклон головы", "✋", 2.6f, false, true),
		new Def("levitate", "Левитация", "Парение в невесомости с космическим покачиванием", "✧", 0f, true, false)
	);

	private record Active(Def def, long startMs) {
	}

	private static final Map<UUID, Active> REMOTE = new ConcurrentHashMap<>();
	private static volatile Active local;
	private static Perspective savedPerspective;
	private static boolean switchedPerspective;

	private Emotes() {
	}

	@Nullable
	public static Def byId(@Nullable String id) {
		if (id == null || id.isEmpty()) return null;
		for (Def d : ALL) {
			if (d.id().equals(id)) return d;
		}
		return null;
	}

	@Nullable
	public static Def currentLocal() {
		return local == null ? null : local.def();
	}

	public static String encodeLocal() {
		Active a = local;
		if (a == null) return "";
		return a.def().id() + ":" + a.startMs();
	}

	public static void play(String id) {
		Def def = byId(id);
		if (def == null) {
			stop();
			return;
		}
		MinecraftClient mc = MinecraftClient.getInstance();
		local = new Active(def, System.currentTimeMillis());
		if (ModuleManager.EMOTES != null && ModuleManager.EMOTES.autoThirdPerson.on()
				&& mc.options != null && mc.options.getPerspective() == Perspective.FIRST_PERSON) {
			savedPerspective = Perspective.FIRST_PERSON;
			mc.options.setPerspective(Perspective.THIRD_PERSON_FRONT);
			switchedPerspective = true;
		}
		Presence.notifyEmoteChanged();
	}

	public static void stop() {
		if (local == null) return;
		local = null;
		restorePerspective();
		Presence.notifyEmoteChanged();
	}

	private static void restorePerspective() {
		if (switchedPerspective) {
			switchedPerspective = false;
			MinecraftClient mc = MinecraftClient.getInstance();
			if (mc.options != null && savedPerspective != null) {
				mc.options.setPerspective(savedPerspective);
			}
			savedPerspective = null;
		}
	}

	public static void setRemote(UUID id, @Nullable String emoteSpec) {
		if (id == null) return;
		if (emoteSpec == null || emoteSpec.isEmpty()) {
			REMOTE.remove(id);
			return;
		}
		String[] p = emoteSpec.split(":", 2);
		Def def = byId(p[0]);
		if (def == null) {
			REMOTE.remove(id);
			return;
		}
		long now = System.currentTimeMillis();
		long start = now;
		if (p.length == 2) {
			try {
				long parsed = Long.parseLong(p[1]);
				// Clamp against remote clock skew so one-shots still play cleanly
				if (Math.abs(now - parsed) < 60_000L) start = parsed;
			} catch (NumberFormatException ignored) {
			}
		}
		Active prev = REMOTE.get(id);
		if (prev != null && prev.def() == def && Math.abs(prev.startMs() - start) < 2500L) {
			return; // Keep smooth continuous animation phase
		}
		REMOTE.put(id, new Active(def, start));
	}

	public static void clearRemote() {
		REMOTE.clear();
	}

	public static void tick(MinecraftClient mc) {
		if (mc.player == null || mc.world == null) {
			if (local != null) {
				local = null;
				restorePerspective();
			}
			REMOTE.clear();
			return;
		}
		Active a = local;
		if (a != null) {
			float elapsed = (System.currentTimeMillis() - a.startMs()) / 1000f;
			if (!a.def().loop() && elapsed >= a.def().durationSec()) {
				stop();
				return;
			}
			if (ModuleManager.EMOTES != null && ModuleManager.EMOTES.cancelOnMove.on() && !a.def().allowWalk()) {
				boolean moved = mc.options.forwardKey.isPressed() || mc.options.backKey.isPressed()
					|| mc.options.leftKey.isPressed() || mc.options.rightKey.isPressed()
					|| mc.options.jumpKey.isPressed() || mc.player.isSneaking();
				if (moved && elapsed > 0.25f) {
					stop();
				}
			}
		}
	}

	/** Computes the animated humanoid pose for any player (local or remote Starfall user), or null if idle. */
	@Nullable
	public static Pose poseFor(UUID uuid, float fallbackTime) {
		if (uuid == null) return null;
		MinecraftClient mc = MinecraftClient.getInstance();
		if (ModuleManager.EMOTES == null || !ModuleManager.EMOTES.isEnabled()) return null;

		boolean isLocal = mc.player != null && uuid.equals(mc.player.getUuid());
		Active active;
		if (isLocal) {
			active = local;
		} else {
			if (!ModuleManager.EMOTES.showOthers.on()) return null;
			active = REMOTE.get(uuid);
		}
		if (active == null) return null;

		float t = Math.max(0f, (System.currentTimeMillis() - active.startMs()) / 1000f);
		if (!active.def().loop() && t >= active.def().durationSec()) {
			if (!isLocal) REMOTE.remove(uuid);
			return null;
		}

		// Smooth 0.15s blend-in so limbs glide cleanly into the dance
		float blend = Math.min(1f, t / 0.16f);
		if (!active.def().loop()) {
			float left = active.def().durationSec() - t;
			if (left < 0.18f) blend *= Math.max(0f, left / 0.18f);
		}

		Pose p = new Pose();
		switch (active.def().id()) {
			case "griddy" -> animGriddy(p, t);
			case "hinges" -> animHinges(p, t);
			case "jumpstyle" -> animJumpstyle(p, t);
			case "breakdance" -> animBreakdance(p, t);
			case "backflip" -> animBackflip(p, t / active.def().durationSec());
			case "dab" -> animDab(p, t);
			case "wave" -> animWave(p, t);
			case "levitate" -> animLevitate(p, t);
			default -> { return null; }
		}
		if (blend < 0.999f) {
			p.headX *= blend; p.headY *= blend; p.headZ *= blend;
			p.bodyPitch *= blend; p.bodyYaw *= blend; p.bodyRoll *= blend; p.bodyY *= blend;
			p.rArmX *= blend; p.rArmY *= blend; p.rArmZ *= blend;
			p.lArmX *= blend; p.lArmY *= blend; p.lArmZ *= blend;
			p.rLegX *= blend; p.rLegY *= blend; p.rLegZ *= blend;
			p.lLegX *= blend; p.lLegY *= blend; p.lLegZ *= blend;
		}
		return p;
	}

	// =========================================================================
	// 8 EXPRESSIVE PROCEDURAL EMOTE CHOREOGRAPHIES
	// =========================================================================

	/** 1. GRIDDY — Iconic bouncy crouch-steps + arms swinging back then "bino glasses" at eyes! */
	private static void animGriddy(Pose p, float t) {
		float beat = t * 7.8f;
		float step = (float) Math.sin(beat);
		float bounce = (float) Math.abs(Math.sin(beat));
		// Alternates between back-swing phase and iconic hands-to-eyes "bino" phase every 4 beats
		float binoPhase = 0.5f + 0.5f * (float) Math.sin(beat * 0.5f - 0.8f);
		float bino = smooth(binoPhase, 0.35f, 0.72f);

		p.bodyY = -0.06f + bounce * 0.14f;
		p.bodyPitch = 0.22f + bounce * 0.08f;
		p.bodyRoll = step * 0.14f;
		p.bodyYaw = step * 0.16f;

		p.headX = -0.10f + bounce * 0.18f;
		p.headY = -step * 0.18f;
		p.headZ = step * 0.16f;

		// Iconic alternating heel-kick stride
		p.rLegX = step * 0.82f;
		p.lLegX = -step * 0.82f;
		p.rLegZ = 0.08f + Math.max(0f, step) * 0.12f;
		p.lLegZ = -0.08f - Math.max(0f, -step) * 0.12f;

		// Swing arms back vs bring hands up in front of face with elbows flared out!
		float swingR = 0.85f + (float) Math.sin(beat * 2f) * 0.35f;
		float swingL = 0.85f - (float) Math.sin(beat * 2f) * 0.35f;
		p.rArmX = lerp(swingR, -1.95f + bounce * 0.18f, bino);
		p.lArmX = lerp(swingL, -1.95f + bounce * 0.18f, bino);
		p.rArmY = lerp(-0.18f, 0.55f, bino);
		p.lArmY = lerp(0.18f, -0.55f, bino);
		p.rArmZ = lerp(0.32f, 0.62f + bounce * 0.14f, bino);
		p.lArmZ = lerp(-0.32f, -0.62f - bounce * 0.14f, bino);
	}

	/** 2. НА ШАРНИРАХ — Loose rubber-jointed ragdoll puppet dance with springy phase-lag! */
	private static void animHinges(Pose p, float t) {
		float w = t * 5.6f;
		float sway = (float) Math.sin(w);
		float snap = (float) Math.sin(w * 2.0f);

		p.bodyY = -0.05f + Math.abs((float) Math.cos(w)) * 0.10f;
		p.bodyRoll = sway * 0.34f;
		p.bodyPitch = (float) Math.sin(w * 1.5f) * 0.24f;
		p.bodyYaw = (float) Math.cos(w * 0.75f) * 0.30f;

		// Delayed floppy puppet head
		p.headZ = (float) Math.sin(w - 0.85f) * 0.55f;
		p.headX = (float) Math.cos(w * 2.0f - 0.6f) * 0.38f;
		p.headY = (float) Math.sin(w * 0.9f - 0.4f) * 0.42f;

		// Arms flailing loosely on hinges out of phase
		p.rArmX = (float) Math.sin(w * 1.4f - 0.5f) * 1.45f - 0.45f;
		p.lArmX = (float) Math.cos(w * 1.4f + 0.3f) * 1.45f - 0.45f;
		p.rArmZ = 0.65f + (float) Math.sin(w * 2.1f) * 0.75f;
		p.lArmZ = -0.65f + (float) Math.cos(w * 2.1f) * 0.75f;
		p.rArmY = snap * 0.45f;
		p.lArmY = -snap * 0.45f;

		// Springy loose rubber legs kicking outward & forward
		p.rLegX = (float) Math.sin(w + 0.4f) * 0.72f;
		p.lLegX = (float) Math.sin(w + 0.4f + (float) Math.PI) * 0.72f;
		p.rLegZ = 0.20f + Math.max(0f, (float) Math.cos(w)) * 0.35f;
		p.lLegZ = -0.20f - Math.max(0f, -(float) Math.cos(w)) * 0.35f;
	}

	/** 3. JUMPSTYLE — Fast rhythmic vertical hops with sharp alternating front/back leg kicks! */
	private static void animJumpstyle(Pose p, float t) {
		float bpm = t * 9.2f; // crisp ~145 BPM hardstyle jump rhythm
		float hop = (float) Math.abs(Math.sin(bpm));
		float phase = (float) Math.sin(bpm * 0.5f);
		float kick = (float) Math.sin(bpm);

		p.bodyY = (float) Math.pow(hop, 0.75) * 0.34f;
		p.bodyPitch = 0.14f - hop * 0.10f;
		p.bodyYaw = phase * 0.28f;
		p.bodyRoll = kick * 0.12f;

		p.headX = -0.08f + hop * 0.14f;
		p.headY = -phase * 0.20f;

		// Signature Jumpstyle: sharp alternating forward high-kick + backward heel-kick!
		if (phase >= 0f) {
			p.rLegX = -1.15f * hop;
			p.lLegX = 0.85f * hop;
			p.rLegZ = 0.18f * hop;
			p.lLegZ = -0.10f;
		} else {
			p.lLegX = -1.15f * hop;
			p.rLegX = 0.85f * hop;
			p.lLegZ = -0.18f * hop;
			p.rLegZ = 0.10f;
		}

		// Energetic pumping arms counter-swinging with every jump
		p.rArmX = -0.95f + kick * 0.72f;
		p.lArmX = -0.95f - kick * 0.72f;
		p.rArmZ = 0.42f + hop * 0.28f;
		p.lArmZ = -0.42f - hop * 0.28f;
	}

	/** 4. BREAKDANCE — Spinning inverted windmill with wide scissoring legs! */
	private static void animBreakdance(Pose p, float t) {
		float spin = t * 6.8f;
		p.bodyY = -0.24f + (float) Math.abs(Math.sin(spin * 2f)) * 0.08f;
		p.bodyPitch = (float) Math.PI * 0.82f; // tilted inverted near the ground
		p.bodyYaw = spin;
		p.bodyRoll = (float) Math.sin(spin) * 0.22f;

		// Arms bracing and sweeping with the spin
		p.rArmX = -2.35f + (float) Math.sin(spin * 2f) * 0.35f;
		p.lArmX = -2.35f - (float) Math.sin(spin * 2f) * 0.35f;
		p.rArmZ = 0.55f + (float) Math.cos(spin * 2f) * 0.25f;
		p.lArmZ = -0.55f - (float) Math.cos(spin * 2f) * 0.25f;

		// Wide scissoring windmill legs
		p.rLegZ = 0.65f + (float) Math.sin(spin * 2f) * 0.28f;
		p.lLegZ = -0.65f + (float) Math.sin(spin * 2f) * 0.28f;
		p.rLegX = (float) Math.cos(spin * 2f) * 0.65f;
		p.lLegX = -(float) Math.cos(spin * 2f) * 0.65f;
	}

	/** 5. BACKFLIP — Crisp crouch -> launch -> full 360-degree backward flip -> landing! */
	private static void animBackflip(Pose p, float u) {
		u = Math.max(0f, Math.min(1f, u));
		if (u < 0.18f) {
			float k = u / 0.18f;
			p.bodyY = -0.18f * k;
			p.bodyPitch = 0.32f * k;
			p.rArmX = 0.95f * k;
			p.lArmX = 0.95f * k;
			p.rLegX = -0.45f * k;
			p.lLegX = -0.45f * k;
		} else if (u < 0.86f) {
			float f = (u - 0.18f) / 0.68f;
			float air = (float) Math.sin(f * Math.PI);
			p.bodyY = air * 0.92f;
			p.bodyPitch = (float) (-f * Math.PI * 2.0);
			float tuck = (float) Math.sin(f * Math.PI);
			p.rLegX = -1.25f * tuck;
			p.lLegX = -1.25f * tuck;
			p.rArmX = -2.1f * tuck;
			p.lArmX = -2.1f * tuck;
			p.rArmZ = 0.25f;
			p.lArmZ = -0.25f;
		} else {
			float k = 1f - (u - 0.86f) / 0.14f;
			p.bodyY = -0.14f * k;
			p.bodyPitch = 0.24f * k;
			p.rArmX = -0.65f * k;
			p.lArmX = -0.65f * k;
		}
	}

	/** 6. DAB — Sharp classic dab snap with subtle rhythm bounce! */
	private static void animDab(Pose p, float t) {
		float hold = Math.min(1f, t / 0.18f);
		float pulse = (float) Math.sin(t * 7f) * 0.04f;
		p.bodyY = -0.05f * hold + pulse;
		p.bodyYaw = -0.28f * hold;
		p.bodyPitch = 0.14f * hold;
		p.headX = 0.58f * hold;
		p.headY = 0.48f * hold;
		p.headZ = -0.22f * hold;
		// Right arm tucked across face
		p.rArmX = -1.78f * hold;
		p.rArmY = 0.88f * hold;
		p.rArmZ = 0.25f * hold;
		// Left arm extended straight up-outward
		p.lArmX = -2.35f * hold;
		p.lArmY = -0.22f * hold;
		p.lArmZ = -0.92f * hold;
		p.rLegZ = 0.14f * hold;
		p.lLegZ = -0.14f * hold;
	}

	/** 7. WAVE — Friendly expressive overhead wave! */
	private static void animWave(Pose p, float t) {
		float wave = (float) Math.sin(t * 10.5f);
		p.headZ = -0.18f + wave * 0.06f;
		p.headX = -0.08f;
		p.bodyRoll = -0.08f;
		p.rArmX = -2.65f;
		p.rArmZ = 0.42f + wave * 0.45f;
		p.lArmZ = -0.18f;
		p.lArmX = 0.12f;
	}

	/** 8. LEVITATE — Mystical floating zero-gravity meditation hover! */
	private static void animLevitate(Pose p, float t) {
		float hover = (float) Math.sin(t * 2.3f);
		p.bodyY = 0.42f + hover * 0.14f;
		p.bodyPitch = -0.10f + hover * 0.05f;
		p.headX = -0.16f + (float) Math.cos(t * 1.7f) * 0.06f;
		p.rArmX = -0.45f + hover * 0.12f;
		p.lArmX = -0.45f + hover * 0.12f;
		p.rArmZ = 0.68f + (float) Math.sin(t * 2.0f) * 0.12f;
		p.lArmZ = -0.68f - (float) Math.sin(t * 2.0f) * 0.12f;
		p.rLegX = -0.35f + hover * 0.08f;
		p.lLegX = -0.58f - hover * 0.08f;
		p.rLegZ = 0.16f;
		p.lLegZ = -0.16f;
	}

	private static float lerp(float a, float b, float t) {
		return a + (b - a) * t;
	}

	private static float smooth(float v, float lo, float hi) {
		float x = Math.max(0f, Math.min(1f, (v - lo) / (hi - lo)));
		return x * x * (3f - 2f * x);
	}

	public static String titleOf(Def d) {
		return L.t(d.name());
	}
}
