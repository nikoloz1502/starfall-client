package dev.starfall.client.render;

import dev.starfall.client.combat.CombatTracker;
import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.module.visual.CompanionModule;
import dev.starfall.client.util.Render;
import dev.starfall.client.util.Theme;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.util.math.MatrixStack.Entry;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import org.joml.Quaternionf;

/**
 * Spring-physics + animated 3D voxel renderer for player companions:
 *   0 = Star Wisp, 1 = Mini Dragon, 2 = Cosmic Cat, 3 = Orbital Drone, 4 = Luminous Fairy, 5 = Astral Fox
 */
public final class CompanionRenderer {
	private static Vec3d prevPos;
	private static Vec3d pos;
	private static Vec3d vel = Vec3d.ZERO;
	private static float prevYaw;
	private static float yaw;
	private static float prevPitch;
	private static float pitch;
	private static float walkPhase;
	private static float moveSpeed;
	private static float animTick;
	private static float spinTrick;
	private static float jumpHop;
	private static boolean wasOnGround = true;
	private static int ticks;

	private CompanionRenderer() {
	}

	public static void tick(MinecraftClient mc) {
		CompanionModule m = ModuleManager.COMPANION;
		ClientPlayerEntity p = mc.player;
		ClientWorld w = mc.world;
		if (m == null || !m.isEnabled() || p == null || w == null) {
			pos = prevPos = null;
			vel = Vec3d.ZERO;
			return;
		}
		if (mc.isPaused()) return;
		ticks++;
		animTick += 1f;

		// Target anchor beside / behind the player
		double rad = Math.toRadians(p.getYaw());
		double fwdX = -Math.sin(rad);
		double fwdZ = Math.cos(rad);
		double rightX = -fwdZ;
		double rightZ = fwdX;

		double dist = m.distance.get();
		double tx, tz;
		if (m.side.is(2)) { // behind
			tx = p.getX() - fwdX * dist;
			tz = p.getZ() - fwdZ * dist;
		} else {
			double s = m.side.is(0) ? 1.0 : -1.0; // right or left
			tx = p.getX() + rightX * (dist * 0.85) * s - fwdX * (dist * 0.45);
			tz = p.getZ() + rightZ * (dist * 0.85) * s - fwdZ * (dist * 0.45);
		}

		double ty;
		boolean groundPet = m.walksOnGround() && !p.isGliding() && !p.isSubmergedInWater();
		if (groundPet) {
			double gy = findGroundY(w, tx, p.getY(), tz);
			ty = gy + 0.02 + Math.max(0.0, jumpHop);
		} else {
			ty = p.getY() + 1.05 + m.heightOffset.get();
		}

		Vec3d target = new Vec3d(tx, ty, tz);
		if (pos == null || pos.squaredDistanceTo(target) > 144.0) {
			pos = prevPos = target;
			vel = Vec3d.ZERO;
			yaw = prevYaw = p.getYaw();
			pitch = prevPitch = 0f;
			return;
		}

		// Jump & combat reactions
		if (m.reactions.on()) {
			boolean onGround = p.isOnGround();
			if (wasOnGround && !onGround && p.getVelocity().y > 0.12) {
				jumpHop = 0.55f;
			}
			wasOnGround = onGround;
			if (CombatTracker.sinceLastHit() < 320L && spinTrick <= 0.05f) {
				spinTrick = 1.0f;
			}
		} else {
			jumpHop = 0f;
		}
		if (jumpHop > 0f) jumpHop = Math.max(0f, jumpHop - 0.06f);
		if (spinTrick > 0f) spinTrick = Math.max(0f, spinTrick - 0.065f);
		else if (ticks % 260 == 0 && moveSpeed < 0.04f) spinTrick = 0.75f; // occasional playful spin while idle

		prevPos = pos;
		prevYaw = yaw;
		prevPitch = pitch;

		Vec3d diff = target.subtract(pos);
		double spring = groundPet ? 0.20 : 0.14;
		double damp = groundPet ? 0.62 : 0.70;
		vel = vel.multiply(damp).add(diff.multiply(spring));
		pos = pos.add(vel);

		double horiz = Math.hypot(vel.x, vel.z);
		moveSpeed = moveSpeed * 0.75f + (float) Math.min(1.0, horiz * 5.0) * 0.25f;
		walkPhase += (float) Math.min(1.1, horiz * 3.8 + (groundPet ? 0.0 : 0.12));

		float desiredYaw = horiz > 0.035
			? (float) Math.toDegrees(Math.atan2(-vel.x, vel.z))
			: p.getYaw();
		yaw = approachAngle(yaw, desiredYaw, 0.22f);
		float desiredPitch = (float) Math.max(-25.0, Math.min(25.0, -vel.y * 45.0));
		pitch = pitch + (desiredPitch - pitch) * 0.2f;

		// Subtle companion particles
		if (m.particles.on() && ticks % 4 == 0) {
			spawnParticle(w, m.companion.get(), pos.x, pos.y + (groundPet ? 0.35 : 0.15), pos.z);
		}
	}

	private static double findGroundY(ClientWorld w, double x, double refY, double z) {
		int bx = (int) Math.floor(x);
		int bz = (int) Math.floor(z);
		int baseY = (int) Math.floor(refY);
		for (int dy = 2; dy >= -3; dy--) {
			BlockPos bp = new BlockPos(bx, baseY + dy, bz);
			if (!w.getBlockState(bp).getCollisionShape(w, bp).isEmpty()
				&& w.getBlockState(bp.up()).getCollisionShape(w, bp.up()).isEmpty()) {
				return bp.getY() + w.getBlockState(bp).getCollisionShape(w, bp).getMax(net.minecraft.util.math.Direction.Axis.Y);
			}
		}
		return refY;
	}

	private static void spawnParticle(ClientWorld w, int type, double x, double y, double z) {
		double ox = (w.random.nextDouble() - 0.5) * 0.22;
		double oy = (w.random.nextDouble() - 0.5) * 0.15;
		double oz = (w.random.nextDouble() - 0.5) * 0.22;
		switch (type) {
			case 0 -> w.addParticleClient(ticks % 8 == 0 ? ParticleTypes.END_ROD : new DustParticleEffect(Theme.accent & 0xFFFFFF, 0.65f), x + ox, y + oy, z + oz, 0, 0.015, 0);
			case 1 -> w.addParticleClient(ticks % 8 == 0 ? ParticleTypes.REVERSE_PORTAL : new DustParticleEffect(0xA64DFF, 0.65f), x + ox, y + oy, z + oz, 0, 0.01, 0);
			case 2 -> w.addParticleClient(new DustParticleEffect(0x88D8FF, 0.55f), x + ox, y + oy, z + oz, 0, 0.01, 0);
			case 3 -> w.addParticleClient(ticks % 8 == 0 ? ParticleTypes.ELECTRIC_SPARK : new DustParticleEffect(0x4AF4FF, 0.6f), x + ox, y + oy, z + oz, 0, -0.01, 0);
			case 4 -> w.addParticleClient(ticks % 8 == 0 ? ParticleTypes.END_ROD : new DustParticleEffect(0xFFB8EC, 0.65f), x + ox, y + oy, z + oz, 0, 0.02, 0);
			default -> w.addParticleClient(new DustParticleEffect(0xFF9F5A, 0.55f), x + ox, y + oy, z + oz, 0, 0.01, 0);
		}
	}

	private static float approachAngle(float current, float target, float factor) {
		float delta = ((target - current + 540f) % 360f) - 180f;
		return current + delta * factor;
	}

	public static void render(WorldRenderContext context) {
		CompanionModule m = ModuleManager.COMPANION;
		MinecraftClient mc = MinecraftClient.getInstance();
		if (m == null || !m.isEnabled() || mc.player == null || pos == null || prevPos == null) return;
		if (!m.showFirstPerson.on() && mc.options.getPerspective().isFirstPerson()) return;

		float partial = mc.getRenderTickCounter().getTickProgress(false);
		Vec3d cam = context.worldState().cameraRenderState.pos;
		Vec3d drawPos = prevPos.lerp(pos, partial).subtract(cam);
		// Prevent obstructing face if player walks directly into companion in 1st person
		if (mc.options.getPerspective().isFirstPerson() && drawPos.lengthSquared() < 0.20) return;

		float t = (animTick + partial) * 0.05f;
		float curYaw = approachAngle(prevYaw, yaw, partial);
		float curPitch = prevPitch + (pitch - prevPitch) * partial;
		float trickSpin = spinTrick > 0f ? (float) (Math.sin(spinTrick * Math.PI) * Math.PI * 2.0) : 0f;
		float bob = m.walksOnGround()
			? (float) Math.abs(Math.sin(walkPhase * 1.4f)) * 0.06f * moveSpeed
			: (float) Math.sin(t * 2.4f) * 0.085f;
		float scale = m.size.getFloat();

		MatrixStack matrices = context.matrices();
		matrices.push();
		try {
			matrices.translate(drawPos.x, drawPos.y + bob, drawPos.z);
			matrices.multiply(new Quaternionf()
				.rotateY((float) Math.toRadians(-curYaw) + trickSpin)
				.rotateX((float) Math.toRadians(curPitch + moveSpeed * 8f)));
			matrices.scale(scale, scale, scale);

			VertexConsumer mesh = context.consumers().getBuffer(RenderLayers.debugQuads());
			switch (m.companion.get()) {
				case 0 -> drawStarWisp(mesh, matrices, t);
				case 1 -> drawMiniDragon(mesh, matrices, t);
				case 2 -> drawCosmicCat(mesh, matrices, t);
				case 3 -> drawOrbitalDrone(mesh, matrices, t);
				case 4 -> drawLuminousFairy(mesh, matrices, t);
				default -> drawAstralFox(mesh, matrices, t);
			}
		} finally {
			matrices.pop();
		}
	}

	// =========================================================================
	// 0. STAR WISP — Glowing pulsar star core + orbiting twin crystal rings
	// =========================================================================
	private static void drawStarWisp(VertexConsumer vc, MatrixStack ms, float t) {
		int accent = Theme.accent;
		int bright = Render.lerpColor(accent, 0xFFFFFFFF, 0.55f);
		float pulse = 1.0f + 0.08f * (float) Math.sin(t * 4.5f);

		// Pulsing inner core (rotated diamond)
		ms.push();
		ms.translate(0, 0.28f, 0);
		ms.multiply(new Quaternionf().rotateY(t * 1.6f).rotateX(0.65f).rotateZ(0.65f));
		ms.scale(pulse, pulse, pulse);
		box(vc, ms.peek(), -0.11f, -0.11f, -0.11f, 0.11f, 0.11f, 0.11f, bright, true);
		ms.pop();

		// Outer translucent halo crystal
		ms.push();
		ms.translate(0, 0.28f, 0);
		ms.multiply(new Quaternionf().rotateY(-t * 1.1f).rotateX(0.35f));
		box(vc, ms.peek(), -0.16f, -0.05f, -0.05f, 0.16f, 0.05f, 0.05f, Render.withAlpha(accent, 195), true);
		box(vc, ms.peek(), -0.05f, -0.16f, -0.05f, 0.05f, 0.16f, 0.05f, Render.withAlpha(accent, 195), true);
		box(vc, ms.peek(), -0.05f, -0.05f, -0.16f, 0.05f, 0.05f, 0.16f, Render.withAlpha(accent, 195), true);
		ms.pop();

		// 6 orbiting cosmic shards
		for (int i = 0; i < 6; i++) {
			float a = t * 2.2f + i * (float) (Math.PI / 3.0);
			float r = 0.29f;
			float sx = (float) Math.cos(a) * r;
			float sz = (float) Math.sin(a) * r;
			float sy = 0.28f + (float) Math.sin(a * 2f + t) * 0.06f;
			int col = i % 2 == 0 ? 0xFFE6FAFF : accent;
			box(vc, ms.peek(), sx - 0.032f, sy - 0.032f, sz - 0.032f, sx + 0.032f, sy + 0.032f, sz + 0.032f, col, true);
		}
	}

	// =========================================================================
	// 1. MINI DRAGON — Obsidian-violet dragon with articulated flapping wings & tail
	// =========================================================================
	private static void drawMiniDragon(VertexConsumer vc, MatrixStack ms, float t) {
		int dark = 0xFF1A1426;
		int belly = 0xFF33264A;
		int ridge = 0xFFA45BFF;
		int eye = 0xFFFF5CE8;
		float flap = (float) Math.sin(t * (6.5f + moveSpeed * 6f)) * 0.58f;

		// Body + dorsal crest
		box(vc, ms.peek(), -0.11f, 0.18f, -0.18f, 0.11f, 0.34f, 0.16f, dark, false);
		box(vc, ms.peek(), -0.08f, 0.16f, -0.15f, 0.08f, 0.19f, 0.13f, belly, false);
		box(vc, ms.peek(), -0.025f, 0.34f, -0.14f, 0.025f, 0.39f, -0.06f, ridge, true);
		box(vc, ms.peek(), -0.025f, 0.34f, -0.01f, 0.025f, 0.39f, 0.07f, ridge, true);

		// Head + snout + horns + glowing eyes
		float headNod = (float) Math.sin(t * 2.5f) * 0.08f;
		ms.push();
		ms.translate(0, 0.31f, 0.18f);
		ms.multiply(new Quaternionf().rotateX(headNod));
		box(vc, ms.peek(), -0.095f, -0.07f, 0.0f, 0.095f, 0.09f, 0.16f, dark, false);
		box(vc, ms.peek(), -0.065f, -0.06f, 0.15f, 0.065f, 0.03f, 0.25f, belly, false);
		// Horns
		box(vc, ms.peek(), -0.08f, 0.09f, 0.01f, -0.045f, 0.17f, 0.05f, ridge, true);
		box(vc, ms.peek(), 0.045f, 0.09f, 0.01f, 0.08f, 0.17f, 0.05f, ridge, true);
		// Glowing eyes
		box(vc, ms.peek(), -0.098f, 0.01f, 0.08f, -0.088f, 0.05f, 0.14f, eye, true);
		box(vc, ms.peek(), 0.088f, 0.01f, 0.08f, 0.098f, 0.05f, 0.14f, eye, true);
		ms.pop();

		// Flapping articulated wings
		for (int side : new int[]{-1, 1}) {
			ms.push();
			ms.translate(side * 0.11f, 0.31f, 0.02f);
			ms.multiply(new Quaternionf().rotateZ(side * (0.25f + flap)));
			box(vc, ms.peek(), 0, -0.015f, -0.09f, side * 0.26f, 0.02f, 0.09f, dark, false);
			box(vc, ms.peek(), side * 0.04f, -0.01f, -0.14f, side * 0.25f, 0.012f, -0.08f, 0xFF5A2B9C, false);
			// Outer wing tip
			ms.translate(side * 0.25f, 0, 0);
			ms.multiply(new Quaternionf().rotateZ(side * (flap * 0.45f)));
			box(vc, ms.peek(), 0, -0.012f, -0.12f, side * 0.22f, 0.016f, 0.05f, 0xFF7B3CE0, false);
			ms.pop();
		}

		// Undulating 3-segment tail
		for (int i = 0; i < 3; i++) {
			float sway = (float) Math.sin(t * 4.5f - i * 0.9f) * 0.05f * (i + 1);
			float z0 = -0.18f - i * 0.11f;
			float sz = 0.065f - i * 0.014f;
			box(vc, ms.peek(), sway - sz, 0.23f - sz * 0.5f, z0 - 0.11f, sway + sz, 0.23f + sz, z0, i == 2 ? ridge : dark, i == 2);
		}
	}

	// =========================================================================
	// 2. COSMIC CAT — Cute voxel kitten walking on ground with animated paws & tail
	// =========================================================================
	private static void drawCosmicCat(VertexConsumer vc, MatrixStack ms, float t) {
		int fur = 0xFF21263B;
		int belly = 0xFFDCE6FA;
		int accent = 0xFF70D6FF;
		int nose = 0xFFFF9EC4;
		float stride = (float) Math.sin(walkPhase * 1.9f) * 0.55f * moveSpeed;

		// Body
		box(vc, ms.peek(), -0.11f, 0.16f, -0.18f, 0.11f, 0.34f, 0.16f, fur, false);
		box(vc, ms.peek(), -0.08f, 0.155f, -0.14f, 0.08f, 0.18f, 0.15f, belly, false);
		// Cosmic collar
		box(vc, ms.peek(), -0.115f, 0.21f, 0.11f, 0.115f, 0.26f, 0.17f, accent, true);

		// Head + twitching ears + eyes
		float earTwitch = (Math.sin(t * 1.7f) > 0.92f) ? 0.28f : 0f;
		ms.push();
		ms.translate(0, 0.34f, 0.17f);
		ms.multiply(new Quaternionf().rotateY((float) Math.sin(t * 1.1f) * 0.18f * (1f - moveSpeed)));
		box(vc, ms.peek(), -0.105f, -0.07f, -0.02f, 0.105f, 0.11f, 0.17f, fur, false);
		box(vc, ms.peek(), -0.045f, -0.055f, 0.16f, 0.045f, 0.005f, 0.205f, belly, false);
		box(vc, ms.peek(), -0.02f, -0.015f, 0.20f, 0.02f, 0.01f, 0.215f, nose, false);
		// Glowing cyan eyes
		box(vc, ms.peek(), -0.08f, 0.015f, 0.168f, -0.035f, 0.06f, 0.178f, accent, true);
		box(vc, ms.peek(), 0.035f, 0.015f, 0.168f, 0.08f, 0.06f, 0.178f, accent, true);
		// Ears
		ms.push();
		ms.translate(-0.065f, 0.11f, 0.05f);
		ms.multiply(new Quaternionf().rotateZ(earTwitch));
		box(vc, ms.peek(), -0.035f, 0, -0.025f, 0.035f, 0.075f, 0.025f, fur, false);
		ms.pop();
		box(vc, ms.peek(), 0.03f, 0.11f, 0.025f, 0.10f, 0.185f, 0.075f, fur, false);
		ms.pop();

		// 4 animated legs
		float[][] legs = {{-0.075f, 0.11f, stride}, {0.075f, 0.11f, -stride}, {-0.075f, -0.13f, -stride}, {0.075f, -0.13f, stride}};
		for (float[] l : legs) {
			ms.push();
			ms.translate(l[0], 0.17f, l[1]);
			ms.multiply(new Quaternionf().rotateX(l[2]));
			box(vc, ms.peek(), -0.032f, -0.17f, -0.032f, 0.032f, 0.0f, 0.032f, fur, false);
			box(vc, ms.peek(), -0.034f, -0.172f, -0.034f, 0.034f, -0.13f, 0.034f, belly, false);
			ms.pop();
		}

		// Swishing curved tail
		ms.push();
		ms.translate(0, 0.28f, -0.18f);
		ms.multiply(new Quaternionf().rotateY((float) Math.sin(t * 3.4f) * 0.42f).rotateX(-0.55f));
		box(vc, ms.peek(), -0.026f, 0, -0.16f, 0.026f, 0.052f, 0, fur, false);
		box(vc, ms.peek(), -0.028f, 0.03f, -0.25f, 0.028f, 0.085f, -0.15f, accent, true);
		ms.pop();
	}

	// =========================================================================
	// 3. ORBITAL DRONE — Sleek Starfall sci-fi hover drone with scanning eye & rotors
	// =========================================================================
	private static void drawOrbitalDrone(VertexConsumer vc, MatrixStack ms, float t) {
		int shell = 0xFF1B2336;
		int plate = 0xFF2E3C5C;
		int glow = 0xFF4CF2FF;

		// Main octagonal-ish chassis
		box(vc, ms.peek(), -0.14f, 0.19f, -0.14f, 0.14f, 0.35f, 0.14f, shell, false);
		box(vc, ms.peek(), -0.11f, 0.35f, -0.11f, 0.11f, 0.39f, 0.11f, plate, false);
		// Glowing scanner visor + moving pupil
		box(vc, ms.peek(), -0.10f, 0.24f, 0.135f, 0.10f, 0.31f, 0.152f, 0xFF0A1220, false);
		float scan = (float) Math.sin(t * 2.8f) * 0.055f;
		box(vc, ms.peek(), scan - 0.028f, 0.255f, 0.148f, scan + 0.028f, 0.295f, 0.162f, glow, true);
		// Bottom thruster glow
		box(vc, ms.peek(), -0.06f, 0.16f, -0.06f, 0.06f, 0.19f, 0.06f, glow, true);

		// Side stabilizer arms + spinning mini rotors
		for (int side : new int[]{-1, 1}) {
			box(vc, ms.peek(), side * 0.14f, 0.26f, -0.025f, side * 0.26f, 0.29f, 0.025f, plate, false);
			ms.push();
			ms.translate(side * 0.26f, 0.31f, 0);
			ms.multiply(new Quaternionf().rotateY(t * 14f * side));
			box(vc, ms.peek(), -0.10f, -0.008f, -0.015f, 0.10f, 0.008f, 0.015f, 0xCC9CEEFF, true);
			box(vc, ms.peek(), -0.015f, -0.008f, -0.10f, 0.015f, 0.008f, 0.10f, 0xCC9CEEFF, true);
			ms.pop();
		}
	}

	// =========================================================================
	// 4. LUMINOUS FAIRY — Translucent spirit with 4 fluttering wings & golden halo
	// =========================================================================
	private static void drawLuminousFairy(VertexConsumer vc, MatrixStack ms, float t) {
		int body = 0xFFE2F5FF;
		int robe = 0xFF9EE8FF;
		int wing = 0xAAFFBDF0;
		int halo = 0xFFFFE680;
		float flap = (float) Math.sin(t * 11.5f) * 0.65f;

		// Head + tiny glowing body
		box(vc, ms.peek(), -0.085f, 0.32f, -0.085f, 0.085f, 0.48f, 0.085f, body, true);
		box(vc, ms.peek(), -0.055f, 0.38f, 0.082f, -0.025f, 0.42f, 0.092f, 0xFF1F2B50, false);
		box(vc, ms.peek(), 0.025f, 0.38f, 0.082f, 0.055f, 0.42f, 0.092f, 0xFF1F2B50, false);
		box(vc, ms.peek(), -0.065f, 0.16f, -0.055f, 0.065f, 0.32f, 0.055f, robe, true);

		// Floating halo ring
		float hy = 0.54f + (float) Math.sin(t * 3.5f) * 0.02f;
		box(vc, ms.peek(), -0.08f, hy, -0.08f, 0.08f, hy + 0.02f, -0.055f, halo, true);
		box(vc, ms.peek(), -0.08f, hy, 0.055f, 0.08f, hy + 0.02f, 0.08f, halo, true);
		box(vc, ms.peek(), -0.08f, hy, -0.055f, -0.055f, hy + 0.02f, 0.055f, halo, true);
		box(vc, ms.peek(), 0.055f, hy, -0.055f, 0.08f, hy + 0.02f, 0.055f, halo, true);

		// 4 fluttering wings
		for (int side : new int[]{-1, 1}) {
			ms.push();
			ms.translate(side * 0.06f, 0.29f, -0.05f);
			ms.multiply(new Quaternionf().rotateY(side * (-0.55f + flap)));
			box(vc, ms.peek(), 0, -0.02f, -0.01f, side * 0.22f, 0.13f, 0.01f, wing, true);
			box(vc, ms.peek(), 0, -0.11f, -0.01f, side * 0.15f, -0.02f, 0.01f, 0x998CF0FF, true);
			ms.pop();
		}
	}

	// =========================================================================
	// 5. ASTRAL FOX — Agile voxel fox with fluffy wagging tail & cosmic tips
	// =========================================================================
	private static void drawAstralFox(VertexConsumer vc, MatrixStack ms, float t) {
		int fur = 0xFFE07A3A;
		int cream = 0xFFFFF2E2;
		int dark = 0xFF281C2E;
		int starTip = 0xFF9DE8FF;
		float stride = (float) Math.sin(walkPhase * 2.0f) * 0.58f * moveSpeed;

		// Body
		box(vc, ms.peek(), -0.11f, 0.15f, -0.20f, 0.11f, 0.32f, 0.16f, fur, false);
		box(vc, ms.peek(), -0.085f, 0.145f, -0.15f, 0.085f, 0.18f, 0.165f, cream, false);

		// Head + pointed snout + ears
		ms.push();
		ms.translate(0, 0.30f, 0.17f);
		ms.multiply(new Quaternionf().rotateY((float) Math.sin(t * 1.3f) * 0.2f * (1f - moveSpeed)));
		box(vc, ms.peek(), -0.11f, -0.07f, -0.02f, 0.11f, 0.10f, 0.16f, fur, false);
		box(vc, ms.peek(), -0.112f, -0.07f, 0.06f, 0.112f, -0.005f, 0.162f, cream, false);
		box(vc, ms.peek(), -0.048f, -0.065f, 0.15f, 0.048f, 0.01f, 0.24f, cream, false);
		box(vc, ms.peek(), -0.024f, -0.015f, 0.235f, 0.024f, 0.015f, 0.255f, dark, false);
		// Eyes
		box(vc, ms.peek(), -0.085f, 0.01f, 0.158f, -0.045f, 0.05f, 0.168f, starTip, true);
		box(vc, ms.peek(), 0.045f, 0.01f, 0.158f, 0.085f, 0.05f, 0.168f, starTip, true);
		// Pointed ears
		box(vc, ms.peek(), -0.10f, 0.10f, 0.03f, -0.035f, 0.18f, 0.08f, fur, false);
		box(vc, ms.peek(), -0.095f, 0.16f, 0.035f, -0.04f, 0.195f, 0.075f, dark, false);
		box(vc, ms.peek(), 0.035f, 0.10f, 0.03f, 0.10f, 0.18f, 0.08f, fur, false);
		box(vc, ms.peek(), 0.04f, 0.16f, 0.035f, 0.095f, 0.195f, 0.075f, dark, false);
		ms.pop();

		// 4 animated legs
		float[][] legs = {{-0.075f, 0.11f, stride}, {0.075f, 0.11f, -stride}, {-0.075f, -0.14f, -stride}, {0.075f, -0.14f, stride}};
		for (float[] l : legs) {
			ms.push();
			ms.translate(l[0], 0.16f, l[1]);
			ms.multiply(new Quaternionf().rotateX(l[2]));
			box(vc, ms.peek(), -0.032f, -0.16f, -0.032f, 0.032f, 0.0f, 0.032f, fur, false);
			box(vc, ms.peek(), -0.034f, -0.162f, -0.034f, 0.034f, -0.11f, 0.034f, dark, false);
			ms.pop();
		}

		// Big fluffy wagging tail with luminous star tip
		ms.push();
		ms.translate(0, 0.23f, -0.20f);
		ms.multiply(new Quaternionf().rotateY((float) Math.sin(t * 4.2f) * 0.48f).rotateX(0.15f));
		box(vc, ms.peek(), -0.065f, -0.055f, -0.22f, 0.065f, 0.065f, 0.0f, fur, false);
		box(vc, ms.peek(), -0.055f, -0.045f, -0.32f, 0.055f, 0.055f, -0.21f, cream, false);
		box(vc, ms.peek(), -0.035f, -0.025f, -0.36f, 0.035f, 0.035f, -0.31f, starTip, true);
		ms.pop();
	}

	// =========================================================================
	// SHADED VOXEL BOX PRIMITIVE
	// =========================================================================
	private static int shade(int argb, float f) {
		int a = argb >>> 24;
		int r = Math.min(255, Math.round(((argb >> 16) & 255) * f));
		int g = Math.min(255, Math.round(((argb >> 8) & 255) * f));
		int b = Math.min(255, Math.round((argb & 255) * f));
		return (a << 24) | (r << 16) | (g << 8) | b;
	}

	private static void box(VertexConsumer q, Entry e, float x1, float y1, float z1, float x2, float y2, float z2, int c, boolean emissive) {
		float minX = Math.min(x1, x2), maxX = Math.max(x1, x2);
		float minY = Math.min(y1, y2), maxY = Math.max(y1, y2);
		float minZ = Math.min(z1, z2), maxZ = Math.max(z1, z2);
		int top = emissive ? c : shade(c, 1.08f);
		int bot = emissive ? shade(c, 0.85f) : shade(c, 0.62f);
		int fb = emissive ? shade(c, 0.96f) : shade(c, 0.90f);
		int lr = emissive ? shade(c, 0.92f) : shade(c, 0.78f);

		quad(q, e, bot, minX, minY, minZ, maxX, minY, minZ, maxX, minY, maxZ, minX, minY, maxZ);
		quad(q, e, top, minX, maxY, minZ, minX, maxY, maxZ, maxX, maxY, maxZ, maxX, maxY, minZ);
		quad(q, e, fb, minX, minY, minZ, minX, maxY, minZ, maxX, maxY, minZ, maxX, minY, minZ);
		quad(q, e, fb, minX, minY, maxZ, maxX, minY, maxZ, maxX, maxY, maxZ, minX, maxY, maxZ);
		quad(q, e, lr, minX, minY, minZ, minX, minY, maxZ, minX, maxY, maxZ, minX, maxY, minZ);
		quad(q, e, lr, maxX, minY, minZ, maxX, maxY, minZ, maxX, maxY, maxZ, maxX, minY, maxZ);
	}

	private static void quad(VertexConsumer q, Entry e, int c, float... v) {
		for (int i = 0; i < 12; i += 3) {
			q.vertex(e, v[i], v[i + 1], v[i + 2]).color(c);
		}
	}
}
