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
 * Starfall Skeletal Keyframe Emotes Engine v2:
 *  - True hierarchical pelvis-pivot kinematics (applied in PlayerEntityModelMixin so limbs NEVER detach!)
 *  - Smooth cubic-eased multi-keyframe choreographies (original copyright-free motion tracks)
 *  - Live 3D studio preview support (previewEmoteId) without broadcasting until clicked
 *  - Real-time multiplayer sync to ALL Starfall Client users via Presence
 */
public final class Emotes {
	public record Def(String id, String name, String desc, int color, float durationSec, boolean loop, boolean allowWalk) {
	}

	public static final class Pose {
		public float headX, headY, headZ;
		public float bodyPitch, bodyYaw, bodyRoll;
		public float bodyX, bodyY, bodyZ;
		public float rArmX, rArmY, rArmZ;
		public float lArmX, lArmY, lArmZ;
		public float rLegX, rLegY, rLegZ;
		public float lLegX, lLegY, lLegZ;
	}

	/** Compact keyframe row: [t, bodyY, bodyPitch, bodyYaw, bodyRoll, headX, headY, headZ, rArmX, rArmY, rArmZ, lArmX, lArmY, lArmZ, rLegX, rLegZ, lLegX, lLegZ] */
	private static final float[][] KF_GRIDDY = {
		// Beat 0: crouch forward, right heel out, arms swing back
		{0.00f, -0.09f, 0.24f,  0.14f,  0.08f, -0.14f, -0.12f,  0.10f,  0.95f, -0.18f,  0.28f,  0.65f,  0.15f, -0.22f, -0.68f,  0.12f,  0.58f, -0.06f},
		// Beat 1: bounce up, switch step, arms pump back-out
		{0.25f,  0.05f, 0.16f, -0.14f, -0.08f, -0.04f,  0.12f, -0.10f,  0.65f, -0.15f,  0.22f,  0.95f,  0.18f, -0.28f,  0.58f,  0.06f, -0.68f, -0.12f},
		// Beat 2: dip down, right step forward, bring hands up to "bino glasses" pose!
		{0.50f, -0.10f, 0.28f,  0.18f,  0.12f, -0.18f, -0.15f,  0.14f, -1.85f,  0.52f,  0.62f, -1.85f, -0.52f, -0.62f, -0.75f,  0.14f,  0.62f, -0.08f},
		// Beat 3: bounce up holding "bino" with swagger shoulder bob
		{0.75f,  0.06f, 0.18f, -0.18f, -0.12f, -0.06f,  0.15f, -0.14f, -1.96f,  0.58f,  0.74f, -1.96f, -0.58f, -0.74f,  0.62f,  0.08f, -0.75f, -0.14f},
		// Wrap smoothly back to beat 0
		{1.00f, -0.09f, 0.24f,  0.14f,  0.08f, -0.14f, -0.12f,  0.10f,  0.95f, -0.18f,  0.28f,  0.65f,  0.15f, -0.22f, -0.68f,  0.12f,  0.58f, -0.06f}
	};

	private static final float[][] KF_HINGES = {
		// Robotic pop-and-lock marionette wave across joints
		{0.00f, -0.04f,  0.06f,  0.28f,  0.26f,  0.18f, -0.32f,  0.42f, -1.55f,  0.30f,  1.15f,  0.55f, -0.25f, -0.45f, -0.42f,  0.26f,  0.32f, -0.14f},
		{0.20f,  0.04f, -0.14f,  0.12f, -0.24f, -0.22f,  0.36f, -0.44f,  0.65f, -0.25f,  0.40f, -1.65f, -0.35f, -1.20f,  0.38f,  0.16f, -0.52f, -0.28f},
		{0.42f, -0.11f,  0.22f, -0.32f,  0.30f,  0.32f,  0.42f,  0.38f, -0.85f,  0.75f,  1.45f, -0.85f, -0.75f, -1.45f, -0.55f,  0.36f, -0.55f, -0.36f},
		{0.62f,  0.05f, -0.10f, -0.18f, -0.30f, -0.28f, -0.38f, -0.42f, -2.15f, -0.20f,  0.55f,  0.85f,  0.30f, -0.95f,  0.52f,  0.12f, -0.62f, -0.22f},
		{0.82f, -0.08f,  0.16f,  0.24f,  0.18f,  0.24f,  0.20f,  0.35f,  0.75f,  0.35f,  0.95f, -2.05f,  0.20f, -0.60f, -0.48f,  0.24f,  0.48f, -0.24f},
		{1.00f, -0.04f,  0.06f,  0.28f,  0.26f,  0.18f, -0.32f,  0.42f, -1.55f,  0.30f,  1.15f,  0.55f, -0.25f, -0.45f, -0.42f,  0.26f,  0.32f, -0.14f}
	};

	private static final float[][] KF_JUMPSTYLE = {
		// Authentic 4-beat Jumpstyle footwork (front kick -> back tap -> switch -> high double hop)
		{0.00f,  0.00f,  0.10f,  0.16f,  0.08f, -0.05f, -0.12f,  0.06f, -0.75f,  0.15f,  0.38f, -1.15f, -0.15f, -0.46f, -0.98f,  0.12f,  0.25f, -0.08f},
		{0.125f, 0.24f,  0.02f,  0.22f, -0.06f,  0.06f, -0.16f, -0.04f, -1.25f,  0.22f,  0.55f, -0.55f, -0.10f, -0.35f,  0.88f,  0.14f, -0.35f, -0.12f},
		{0.25f,  0.00f,  0.12f, -0.16f, -0.08f, -0.05f,  0.12f, -0.06f, -1.15f,  0.15f,  0.46f, -0.75f, -0.15f, -0.38f,  0.25f,  0.08f, -0.98f, -0.12f},
		{0.375f, 0.26f,  0.02f, -0.22f,  0.06f,  0.06f,  0.16f,  0.04f, -0.55f,  0.10f,  0.35f, -1.25f, -0.22f, -0.55f, -0.35f,  0.12f,  0.88f, -0.14f},
		{0.50f,  0.02f,  0.14f,  0.30f,  0.12f, -0.08f, -0.22f,  0.08f, -1.45f,  0.30f,  0.65f,  0.45f, -0.15f, -0.40f, -1.18f,  0.22f,  0.72f, -0.10f},
		{0.625f, 0.30f, -0.04f,  0.00f,  0.00f,  0.10f,  0.00f,  0.00f, -0.40f,  0.00f,  0.75f, -0.40f,  0.00f, -0.75f, -0.65f,  0.28f, -0.65f, -0.28f},
		{0.75f,  0.02f,  0.14f, -0.30f, -0.12f, -0.08f,  0.22f, -0.08f,  0.45f,  0.15f,  0.40f, -1.45f, -0.30f, -0.65f,  0.72f,  0.10f, -1.18f, -0.22f},
		{0.875f, 0.24f,  0.04f, -0.12f,  0.04f,  0.04f,  0.08f,  0.00f, -1.05f,  0.10f,  0.48f, -1.05f, -0.10f, -0.48f,  0.65f,  0.15f, -0.45f, -0.15f},
		{1.00f,  0.00f,  0.10f,  0.16f,  0.08f, -0.05f, -0.12f,  0.06f, -0.75f,  0.15f,  0.38f, -1.15f, -0.15f, -0.46f, -0.98f,  0.12f,  0.25f, -0.08f}
	};

	private static final float[][] KF_VICTORY = {
		{0.00f,  0.00f, -0.06f,  0.00f,  0.00f, -0.14f,  0.00f,  0.00f, -2.55f,  0.12f,  0.38f, -2.55f, -0.12f, -0.38f, -0.12f,  0.12f, -0.12f, -0.12f},
		{0.25f,  0.26f, -0.12f,  0.24f,  0.10f, -0.22f, -0.15f,  0.12f, -2.95f,  0.20f,  0.55f, -2.25f, -0.18f, -0.30f, -0.58f,  0.20f,  0.35f, -0.14f},
		{0.50f, -0.06f,  0.12f,  0.00f,  0.00f,  0.06f,  0.00f,  0.00f, -1.45f,  0.32f,  0.65f, -1.45f, -0.32f, -0.65f, -0.22f,  0.16f, -0.22f, -0.16f},
		{0.75f,  0.26f, -0.12f, -0.24f, -0.10f, -0.22f,  0.15f, -0.12f, -2.25f,  0.18f,  0.30f, -2.95f, -0.20f, -0.55f,  0.35f,  0.14f, -0.58f, -0.20f},
		{1.00f,  0.00f, -0.06f,  0.00f,  0.00f, -0.14f,  0.00f,  0.00f, -2.55f,  0.12f,  0.38f, -2.55f, -0.12f, -0.38f, -0.12f,  0.12f, -0.12f, -0.12f}
	};

	private static final float[][] KF_CLAP = {
		{0.00f,  0.00f,  0.06f,  0.04f,  0.03f,  0.06f,  0.00f,  0.04f, -1.18f,  0.58f, -0.12f, -1.18f, -0.58f,  0.12f,  0.00f,  0.06f,  0.00f, -0.06f},
		{0.25f,  0.03f,  0.02f, -0.04f, -0.03f, -0.06f,  0.00f, -0.04f, -1.28f,  0.15f,  0.38f, -1.28f, -0.15f, -0.38f,  0.00f,  0.06f,  0.00f, -0.06f},
		{0.50f,  0.00f,  0.06f,  0.04f,  0.03f,  0.08f,  0.00f,  0.04f, -1.18f,  0.58f, -0.12f, -1.18f, -0.58f,  0.12f,  0.00f,  0.06f,  0.00f, -0.06f},
		{0.75f,  0.03f,  0.02f, -0.04f, -0.03f, -0.05f,  0.00f, -0.04f, -1.28f,  0.15f,  0.38f, -1.28f, -0.15f, -0.38f,  0.00f,  0.06f,  0.00f, -0.06f},
		{1.00f,  0.00f,  0.06f,  0.04f,  0.03f,  0.06f,  0.00f,  0.04f, -1.18f,  0.58f, -0.12f, -1.18f, -0.58f,  0.12f,  0.00f,  0.06f,  0.00f, -0.06f}
	};

	public static final List<Def> ALL = List.of(
		new Def("griddy", "Griddy", "Фирменный танец с переступами и жестом «очки»", 0xFF5CE882, 0f, true, true),
		new Def("hinges", "На шарнирах", "Шарнирный pop-and-lock танец-марионетка", 0xFF5FA8FF, 0f, true, false),
		new Def("jumpstyle", "Jumpstyle", "Чёткие 148 BPM прыжки и выбросы ног", 0xFFFF7A59, 0f, true, false),
		new Def("breakdance", "Брейкданс", "Переворот на руки и вращение-мельница 360°", 0xFFA86BFF, 0f, true, false),
		new Def("backflip", "Сальто назад", "Прыжок с группировкой и чистое сальто 360°", 0xFF4FE3D6, 1.12f, false, false),
		new Def("victory", "Победа", "Энергичные победные прыжки с кулаками вверх", 0xFFFFDF59, 0f, true, false),
		new Def("clap", "Аплодисменты", "Живые ритмичные хлопки в ладоши", 0xFFFFB259, 0f, true, true),
		new Def("dab", "Даб", "Резкий стильный даб с пружинящим битом", 0xFFFF5E97, 2.3f, false, true),
		new Def("wave", "Приветствие", "Дружелюбный взмах рукой и наклон головы", 0xFF7BE8FF, 2.5f, false, true),
		new Def("levitate", "Левитация", "Парение в невесомости в позе медитации", 0xFFC084FC, 0f, true, false)
	);

	private record Active(Def def, long startMs) {
	}

	private static final Map<UUID, Active> REMOTE = new ConcurrentHashMap<>();
	private static volatile Active local;
	private static Perspective savedPerspective;
	private static boolean switchedPerspective;

	/** Used exclusively by EmoteScreen's live 3D player preview without syncing over network. */
	private static volatile String previewEmoteId;
	private static volatile long previewStartMs;

	private Emotes() {
	}

	public static void setPreview(@Nullable String id) {
		if (id == null && previewEmoteId == null) return;
		if (id != null && id.equals(previewEmoteId)) return;
		previewEmoteId = id;
		previewStartMs = System.currentTimeMillis();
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
				if (Math.abs(now - parsed) < 60_000L) start = parsed;
			} catch (NumberFormatException ignored) {
			}
		}
		Active prev = REMOTE.get(id);
		if (prev != null && prev.def() == def && Math.abs(prev.startMs() - start) < 2500L) {
			return;
		}
		REMOTE.put(id, new Active(def, start));
	}

	public static void clearRemote() {
		REMOTE.clear();
	}

	public static void tick(MinecraftClient mc) {
		if (!(mc.currentScreen instanceof EmoteScreen)) {
			previewEmoteId = null;
		}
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

	/** Computes the live skeletal emote pose for any player (or preview in EmoteScreen). */
	@Nullable
	public static Pose poseFor(UUID uuid, float fallbackTime) {
		if (uuid == null) return null;
		MinecraftClient mc = MinecraftClient.getInstance();
		boolean isLocal = mc.player != null && uuid.equals(mc.player.getUuid());

		// If EmoteScreen is open and previewing an emote, render that preview on the local player model!
		if (isLocal && previewEmoteId != null && mc.currentScreen instanceof EmoteScreen) {
			Def pDef = byId(previewEmoteId);
			if (pDef != null) {
				float pt = Math.max(0f, (System.currentTimeMillis() - previewStartMs) / 1000f);
				if (!pDef.loop() && pDef.durationSec() > 0f) {
					pt = pt % (pDef.durationSec() + 0.35f);
					if (pt > pDef.durationSec()) pt = pDef.durationSec();
				}
				return computePose(pDef, pt, true);
			}
		}

		if (ModuleManager.EMOTES == null || !ModuleManager.EMOTES.isEnabled()) return null;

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
		return computePose(active.def(), t, false);
	}

	@Nullable
	private static Pose computePose(Def def, float t, boolean isPreview) {
		float blend = Math.min(1f, t / 0.14f);
		if (!def.loop() && def.durationSec() > 0f) {
			float left = def.durationSec() - t;
			if (left < 0.16f) blend *= Math.max(0f, left / 0.16f);
		}

		Pose p = new Pose();
		switch (def.id()) {
			case "griddy" -> sampleTrack(p, KF_GRIDDY, (t * 0.92f) % 1f);
			case "hinges" -> sampleTrack(p, KF_HINGES, (t * 0.76f) % 1f);
			case "jumpstyle" -> sampleTrack(p, KF_JUMPSTYLE, (t * 0.62f) % 1f);
			case "victory" -> sampleTrack(p, KF_VICTORY, (t * 1.15f) % 1f);
			case "clap" -> sampleTrack(p, KF_CLAP, (t * 1.45f) % 1f);
			case "breakdance" -> animBreakdance(p, t);
			case "backflip" -> animBackflip(p, def.durationSec() > 0f ? t / def.durationSec() : 0f);
			case "dab" -> animDab(p, t);
			case "wave" -> animWave(p, t);
			case "levitate" -> animLevitate(p, t);
			default -> { return null; }
		}

		if (!isPreview && blend < 0.999f) {
			float b = smooth01(blend);
			p.headX *= b; p.headY *= b; p.headZ *= b;
			p.bodyPitch *= b; p.bodyYaw *= b; p.bodyRoll *= b;
			p.bodyX *= b; p.bodyY *= b; p.bodyZ *= b;
			p.rArmX *= b; p.rArmY *= b; p.rArmZ *= b;
			p.lArmX *= b; p.lArmY *= b; p.lArmZ *= b;
			p.rLegX *= b; p.rLegY *= b; p.rLegZ *= b;
			p.lLegX *= b; p.lLegY *= b; p.lLegZ *= b;
		}
		return p;
	}

	/** Samples a smoothstep-interpolated multi-keyframe animation track. */
	private static void sampleTrack(Pose p, float[][] track, float u) {
		int idx = 0;
		for (int i = 0; i < track.length - 1; i++) {
			if (u >= track[i][0] && u <= track[i + 1][0]) {
				idx = i;
				break;
			}
		}
		float[] a = track[idx];
		float[] b = track[Math.min(track.length - 1, idx + 1)];
		float span = Math.max(0.0001f, b[0] - a[0]);
		float k = smooth01((u - a[0]) / span);

		p.bodyY = lerp(a[1], b[1], k);
		p.bodyPitch = lerp(a[2], b[2], k);
		p.bodyYaw = lerp(a[3], b[3], k);
		p.bodyRoll = lerp(a[4], b[4], k);
		p.headX = lerp(a[5], b[5], k);
		p.headY = lerp(a[6], b[6], k);
		p.headZ = lerp(a[7], b[7], k);
		p.rArmX = lerp(a[8], b[8], k);
		p.rArmY = lerp(a[9], b[9], k);
		p.rArmZ = lerp(a[10], b[10], k);
		p.lArmX = lerp(a[11], b[11], k);
		p.lArmY = lerp(a[12], b[12], k);
		p.lArmZ = lerp(a[13], b[13], k);
		p.rLegX = lerp(a[14], b[14], k);
		p.rLegZ = lerp(a[15], b[15], k);
		p.lLegX = lerp(a[16], b[16], k);
		p.lLegZ = lerp(a[17], b[17], k);
	}

	/** True inverted headspin / windmill breakdance using full pelvis hierarchy! */
	private static void animBreakdance(Pose p, float t) {
		float spin = t * 6.4f;
		p.bodyY = 0.08f + (float) Math.abs(Math.sin(spin * 2f)) * 0.06f;
		p.bodyPitch = (float) Math.PI * 0.92f;
		p.bodyYaw = spin;
		p.bodyRoll = (float) Math.sin(spin) * 0.14f;

		p.rArmX = -2.75f + (float) Math.sin(spin * 2f) * 0.22f;
		p.lArmX = -2.75f - (float) Math.sin(spin * 2f) * 0.22f;
		p.rArmZ = 0.42f + (float) Math.cos(spin * 2f) * 0.16f;
		p.lArmZ = -0.42f - (float) Math.cos(spin * 2f) * 0.16f;

		// Scissoring windmill legs
		p.rLegZ = 0.68f + (float) Math.sin(spin * 2f) * 0.28f;
		p.lLegZ = -0.68f + (float) Math.sin(spin * 2f) * 0.28f;
		p.rLegX = (float) Math.cos(spin * 2f) * 0.62f;
		p.lLegX = -(float) Math.cos(spin * 2f) * 0.62f;
	}

	/** Full 360-degree tucked backflip with clean crouch launch & cushioned landing. */
	private static void animBackflip(Pose p, float u) {
		u = Math.max(0f, Math.min(1f, u));
		if (u < 0.18f) {
			float k = smooth01(u / 0.18f);
			p.bodyY = -0.22f * k;
			p.bodyPitch = 0.36f * k;
			p.headX = -0.18f * k;
			p.rArmX = 1.05f * k;
			p.lArmX = 1.05f * k;
			p.rLegX = -0.52f * k;
			p.lLegX = -0.52f * k;
		} else if (u < 0.85f) {
			float f = (u - 0.18f) / 0.67f;
			float air = (float) Math.sin(f * Math.PI);
			p.bodyY = air * 1.05f;
			p.bodyPitch = (float) (-smooth01(f) * Math.PI * 2.0);
			float tuck = (float) Math.sin(f * Math.PI);
			p.rLegX = -1.35f * tuck;
			p.lLegX = -1.35f * tuck;
			p.rArmX = -2.15f * tuck;
			p.lArmX = -2.15f * tuck;
			p.rArmZ = 0.24f;
			p.lArmZ = -0.24f;
		} else {
			float k = 1f - smooth01((u - 0.85f) / 0.15f);
			p.bodyY = -0.18f * k;
			p.bodyPitch = 0.26f * k;
			p.rArmX = -0.70f * k;
			p.lArmX = -0.70f * k;
			p.rLegX = -0.30f * k;
			p.lLegX = -0.30f * k;
		}
	}

	private static void animDab(Pose p, float t) {
		float hold = smooth01(Math.min(1f, t / 0.14f));
		float beat = (float) Math.sin(t * 7.5f) * 0.035f;
		p.bodyY = -0.08f * hold + beat;
		p.bodyYaw = -0.28f * hold;
		p.bodyPitch = 0.16f * hold;
		p.bodyRoll = 0.10f * hold;
		p.headX = 0.56f * hold;
		p.headY = 0.45f * hold;
		p.headZ = -0.20f * hold;
		p.rArmX = -1.72f * hold;
		p.rArmY = 0.92f * hold;
		p.rArmZ = 0.22f * hold;
		p.lArmX = -2.42f * hold;
		p.lArmY = -0.18f * hold;
		p.lArmZ = -0.96f * hold;
		p.rLegZ = 0.16f * hold;
		p.lLegZ = -0.16f * hold;
	}

	private static void animWave(Pose p, float t) {
		float wave = (float) Math.sin(t * 10.2f);
		p.bodyRoll = -0.09f + wave * 0.025f;
		p.headZ = -0.16f + wave * 0.06f;
		p.headX = -0.06f;
		p.rArmX = -2.68f;
		p.rArmZ = 0.44f + wave * 0.48f;
		p.lArmZ = -0.18f;
		p.lArmX = 0.10f;
	}

	private static void animLevitate(Pose p, float t) {
		float hover = (float) Math.sin(t * 2.2f);
		p.bodyY = 0.46f + hover * 0.13f;
		p.bodyPitch = -0.08f + hover * 0.04f;
		p.headX = -0.14f + (float) Math.cos(t * 1.6f) * 0.05f;
		p.rArmX = -0.52f + hover * 0.10f;
		p.lArmX = -0.52f + hover * 0.10f;
		p.rArmZ = 0.62f + (float) Math.sin(t * 2.0f) * 0.10f;
		p.lArmZ = -0.62f - (float) Math.sin(t * 2.0f) * 0.10f;
		p.rLegX = -0.92f + hover * 0.06f;
		p.lLegX = -1.05f - hover * 0.06f;
		p.rLegZ = 0.42f;
		p.lLegZ = -0.42f;
		p.rLegY = -0.45f;
		p.lLegY = 0.45f;
	}

	private static float lerp(float a, float b, float t) {
		return a + (b - a) * t;
	}

	private static float smooth01(float x) {
		x = Math.max(0f, Math.min(1f, x));
		return x * x * (3f - 2f * x);
	}

	public static String titleOf(Def d) {
		return L.t(d.name());
	}
}
