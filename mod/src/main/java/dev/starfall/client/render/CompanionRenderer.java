package dev.starfall.client.render;

import dev.starfall.client.combat.CombatTracker;
import dev.starfall.client.cosmetics.Cosmetics;
import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.module.visual.CompanionModule;
import dev.starfall.client.util.Render;
import dev.starfall.client.util.Theme;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.util.math.MatrixStack.Entry;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Quaternionf;

/**
 * Depth-tested animated 3D voxel renderer for player companions:
 *   0 = Star Wisp, 1 = Mini Dragon, 2 = Cosmic Cat, 3 = Orbital Drone, 4 = Luminous Fairy, 5 = Astral Fox
 *
 * Uses entityCutoutNoCull (hardware depth-write enabled) for all solid voxel geometry so faces never disappear
 * or sort incorrectly from any camera angle, and entityTranslucent only for genuinely translucent details.
 * Ground companions use critically damped steering, smooth terrain height tracking, and frame-interpolated quadruped gait.
 */
public final class CompanionRenderer {
	private static final int FULL_BRIGHT = 15728880;

	private static Vec3d prevPos;
	private static Vec3d pos;
	private static Vec3d vel = Vec3d.ZERO;
	private static double smoothGroundY;
	private static float stepArc;
	private static float prevStepArc;
	private static float prevYaw;
	private static float yaw;
	private static float prevPitch;
	private static float pitch;
	private static float prevWalkPhase;
	private static float walkPhase;
	private static float prevMoveSpeed;
	private static float moveSpeed;
	private static float animTick;
	private static float spinTrick;
	private static float prevSpinTrick;
	private static float jumpHop;
	private static float jumpVel;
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

		boolean groundPet = m.walksOnGround() && !p.isGliding() && !p.isSubmergedInWater();
		double initialTy = groundPet ? findGroundY(w, tx, p.getY(), tz) : p.getY() + 1.05 + m.heightOffset.get();

		if (pos == null || pos.squaredDistanceTo(tx, initialTy, tz) > 144.0) {
			pos = prevPos = new Vec3d(tx, initialTy, tz);
			smoothGroundY = initialTy;
			vel = Vec3d.ZERO;
			yaw = prevYaw = p.getYaw();
			pitch = prevPitch = 0f;
			walkPhase = prevWalkPhase = 0f;
			moveSpeed = prevMoveSpeed = 0f;
			stepArc = prevStepArc = 0f;
			jumpHop = jumpVel = 0f;
			return;
		}

		// Jump & combat reactions
		if (m.reactions.on()) {
			boolean onGround = p.isOnGround();
			if (wasOnGround && !onGround && p.getVelocity().y > 0.12 && jumpHop <= 0.01f) {
				jumpVel = groundPet ? 0.19f : 0.16f;
			}
			wasOnGround = onGround;
			if (CombatTracker.sinceLastHit() < 320L && spinTrick <= 0.05f) {
				spinTrick = 1.0f;
			}
		} else {
			jumpHop = 0f;
			jumpVel = 0f;
		}

		// Parabolic soft hop instead of linear triangle jump
		if (jumpHop > 0f || jumpVel > 0f) {
			jumpHop += jumpVel;
			jumpVel -= 0.036f;
			if (jumpHop <= 0f) {
				jumpHop = 0f;
				jumpVel = 0f;
			}
		}

		prevSpinTrick = spinTrick;
		if (spinTrick > 0f) spinTrick = Math.max(0f, spinTrick - 0.055f);
		else if (ticks % 320 == 0 && moveSpeed < 0.04f && !groundPet) spinTrick = 0.75f;

		prevPos = pos;
		prevYaw = yaw;
		prevPitch = pitch;
		prevWalkPhase = walkPhase;
		prevMoveSpeed = moveSpeed;
		prevStepArc = stepArc;

		if (groundPet) {
			// Critically-damped smooth horizontal pursuit with gentle deadzone so ground pets glide naturally
			double dx = tx - pos.x;
			double dz = tz - pos.z;
			double horizDist = Math.hypot(dx, dz);

			double targetVx = 0.0;
			double targetVz = 0.0;
			if (horizDist > 0.18) {
				// Smooth speed ramp: slow stroll nearby, brisk trot when catching up
				double desiredSpeed = Math.min(0.42, (horizDist - 0.14) * 0.24);
				targetVx = (dx / horizDist) * desiredSpeed;
				targetVz = (dz / horizDist) * desiredSpeed;
			}

			// Smooth velocity blend (no bouncy spring oscillation)
			double accel = horizDist > 0.18 ? 0.24 : 0.30;
			double vx = vel.x + (targetVx - vel.x) * accel;
			double vz = vel.z + (targetVz - vel.z) * accel;
			if (Math.hypot(vx, vz) < 0.0025 && horizDist <= 0.22) {
				vx = 0.0;
				vz = 0.0;
			}

			double nextX = pos.x + vx;
			double nextZ = pos.z + vz;

			// Smooth terrain height tracking with a soft step-up arc over 1-block ledges
			double sampleGround = findGroundY(w, nextX, pos.y + 0.4, nextZ);
			double heightDelta = sampleGround - smoothGroundY;
			if (heightDelta > 0.25 && heightDelta <= 1.25 && stepArc < 0.05f) {
				stepArc = (float) Math.min(0.22, heightDelta * 0.22);
			}
			// Faster smoothly up/down without teleporting
			double yLerp = heightDelta > 0 ? 0.28 : 0.22;
			smoothGroundY += heightDelta * yLerp;
			if (Math.abs(sampleGround - smoothGroundY) < 0.004) smoothGroundY = sampleGround;
			stepArc *= 0.72f;
			if (stepArc < 0.003f) stepArc = 0f;

			double nextY = smoothGroundY + stepArc + jumpHop;
			vel = new Vec3d(vx, nextY - pos.y, vz);
			pos = new Vec3d(nextX, nextY, nextZ);

			double horiz = Math.hypot(vx, vz);
			float targetSpeed = (float) MathHelper.clamp(horiz * 5.8, 0.0, 1.0);
			moveSpeed += (targetSpeed - moveSpeed) * 0.22f;
			if (moveSpeed < 0.006f) moveSpeed = 0f;

			// Advance stride smoothly proportional to real ground distance traveled
			if (horiz > 0.004) {
				walkPhase += (float) Math.min(0.68, horiz * 3.15);
			}

			// Smooth heading turn along movement direction; relax toward player look when standing still
			float desiredYaw = horiz > 0.018
				? (float) Math.toDegrees(Math.atan2(-vx, vz))
				: p.getYaw();
			yaw = approachAngle(yaw, desiredYaw, horiz > 0.018 ? 0.20f : 0.08f);

			// Very subtle slope pitch for walking animals (max ±8 deg, never diving nose-first)
			float desiredPitch = (float) MathHelper.clamp(-vel.y * 16.0, -8.0, 8.0);
			pitch += (desiredPitch - pitch) * 0.18f;
		} else {
			// Flying / hovering companions: smooth damped floating follow
			double ty = p.getY() + 1.05 + m.heightOffset.get() + jumpHop;
			Vec3d target = new Vec3d(tx, ty, tz);
			Vec3d diff = target.subtract(pos);
			vel = vel.multiply(0.72).add(diff.multiply(0.13));
			pos = pos.add(vel);
			smoothGroundY = pos.y;
			stepArc = 0f;

			double horiz = Math.hypot(vel.x, vel.z);
			float targetSpeed = (float) MathHelper.clamp(horiz * 4.8, 0.0, 1.0);
			moveSpeed += (targetSpeed - moveSpeed) * 0.22f;
			walkPhase += (float) Math.min(0.9, horiz * 3.0 + 0.10);

			float desiredYaw = horiz > 0.03
				? (float) Math.toDegrees(Math.atan2(-vel.x, vel.z))
				: p.getYaw();
			yaw = approachAngle(yaw, desiredYaw, 0.18f);
			float desiredPitch = (float) MathHelper.clamp(-vel.y * 36.0, -22.0, 22.0);
			pitch += (desiredPitch - pitch) * 0.18f;
		}

		// Subtle companion particles
		if (m.particles.on() && ticks % 4 == 0) {
			spawnParticle(w, m.companion.get(), pos.x, pos.y + (groundPet ? 0.30 : 0.18), pos.z);
		}
	}

	private static double findGroundY(ClientWorld w, double x, double refY, double z) {
		int bx = (int) Math.floor(x);
		int bz = (int) Math.floor(z);
		int baseY = (int) Math.floor(refY);
		for (int dy = 2; dy >= -3; dy--) {
			BlockPos bp = new BlockPos(bx, baseY + dy, bz);
			var shape = w.getBlockState(bp).getCollisionShape(w, bp);
			if (!shape.isEmpty() && w.getBlockState(bp.up()).getCollisionShape(w, bp.up()).isEmpty()) {
				return bp.getY() + shape.getMax(net.minecraft.util.math.Direction.Axis.Y);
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
		if (m == null || !m.isEnabled() || mc.player == null || mc.world == null || pos == null || prevPos == null) return;
		if (!m.showFirstPerson.on() && mc.options.getPerspective().isFirstPerson()) return;

		float partial = mc.getRenderTickCounter().getTickProgress(false);
		Vec3d cam = context.worldState().cameraRenderState.pos;
		Vec3d worldPos = prevPos.lerp(pos, partial);
		Vec3d drawPos = worldPos.subtract(cam);
		// Prevent obstructing face if player walks directly into companion in 1st person
		if (mc.options.getPerspective().isFirstPerson() && drawPos.lengthSquared() < 0.20) return;

		float t = (animTick + partial) * 0.05f;
		float curYaw = approachAngle(prevYaw, yaw, partial);
		float curPitch = MathHelper.lerp(partial, prevPitch, pitch);
		float curWalk = MathHelper.lerp(partial, prevWalkPhase, walkPhase);
		float curSpeed = MathHelper.lerp(partial, prevMoveSpeed, moveSpeed);
		float curSpin = MathHelper.lerp(partial, prevSpinTrick, spinTrick);
		float trickSpin = curSpin > 0f ? (float) (Math.sin(curSpin * Math.PI) * Math.PI * 2.0) : 0f;

		boolean groundPet = m.walksOnGround();
		// Soft smooth gait bob + subtle body sway for ground pets; gentle float for flying pets
		float bob = groundPet
			? (float) (Math.pow(Math.abs(Math.sin(curWalk)), 1.4) * 0.036 * curSpeed)
			: (float) Math.sin(t * 2.3f) * 0.082f;
		float walkRoll = groundPet ? (float) Math.sin(curWalk) * 0.045f * curSpeed : 0f;
		float scale = m.size.getFloat();

		BlockPos lightPos = BlockPos.ofFloored(worldPos.x, worldPos.y + 0.35, worldPos.z);
		int light = WorldRenderer.getLightmapCoordinates(mc.world, lightPos);

		MatrixStack matrices = context.matrices();
		matrices.push();
		try {
			matrices.translate(drawPos.x, drawPos.y + bob, drawPos.z);
			matrices.multiply(new Quaternionf()
				.rotateY((float) Math.toRadians(-curYaw) + trickSpin)
				.rotateX((float) Math.toRadians(curPitch + (groundPet ? curSpeed * 3.5f : curSpeed * 8.0f)))
				.rotateZ(walkRoll));
			matrices.scale(scale, scale, scale);

			// Solid depth-writing layer prevents ANY face from disappearing at any camera angle!
			VertexConsumer solid = context.consumers().getBuffer(RenderLayers.entityCutoutNoCull(Cosmetics.white()));
			VertexConsumer trans = context.consumers().getBuffer(RenderLayers.entityTranslucent(Cosmetics.white()));
			switch (m.companion.get()) {
				case 0 -> drawStarWisp(solid, trans, matrices, t, light);
				case 1 -> drawMiniDragon(solid, matrices, t, curSpeed, light);
				case 2 -> drawCosmicCat(solid, matrices, t, curWalk, curSpeed, light);
				case 3 -> drawOrbitalDrone(solid, trans, matrices, t, light);
				case 4 -> drawLuminousFairy(solid, trans, matrices, t, light);
				default -> drawAstralFox(solid, matrices, t, curWalk, curSpeed, light);
			}
		} finally {
			matrices.pop();
		}
	}

	// =========================================================================
	// 0. STAR WISP — Glowing pulsar star core + orbiting twin crystal rings
	// =========================================================================
	private static void drawStarWisp(VertexConsumer solid, VertexConsumer trans, MatrixStack ms, float t, int light) {
		int accent = Theme.accent | 0xFF000000;
		int bright = Render.lerpColor(accent, 0xFFFFFFFF, 0.58f) | 0xFF000000;
		float pulse = 1.0f + 0.08f * (float) Math.sin(t * 4.2f);

		// Pulsing inner core (rotated diamond)
		ms.push();
		ms.translate(0, 0.28f, 0);
		ms.multiply(new Quaternionf().rotateY(t * 1.6f).rotateX(0.65f).rotateZ(0.65f));
		ms.scale(pulse, pulse, pulse);
		box(solid, ms.peek(), -0.105f, -0.105f, -0.105f, 0.105f, 0.105f, 0.105f, bright, FULL_BRIGHT);
		ms.pop();

		// Outer translucent halo crystal (translucent layer)
		ms.push();
		ms.translate(0, 0.28f, 0);
		ms.multiply(new Quaternionf().rotateY(-t * 1.1f).rotateX(0.35f));
		int haloCol = Render.withAlpha(accent, 175);
		box(trans, ms.peek(), -0.165f, -0.045f, -0.045f, 0.165f, 0.045f, 0.045f, haloCol, FULL_BRIGHT);
		box(trans, ms.peek(), -0.045f, -0.165f, -0.045f, 0.045f, 0.165f, 0.045f, haloCol, FULL_BRIGHT);
		box(trans, ms.peek(), -0.045f, -0.045f, -0.165f, 0.045f, 0.045f, 0.165f, haloCol, FULL_BRIGHT);
		ms.pop();

		// 6 orbiting cosmic shards
		for (int i = 0; i < 6; i++) {
			float a = t * 2.2f + i * (float) (Math.PI / 3.0);
			float r = 0.29f;
			float sx = (float) Math.cos(a) * r;
			float sz = (float) Math.sin(a) * r;
			float sy = 0.28f + (float) Math.sin(a * 2f + t) * 0.06f;
			int col = i % 2 == 0 ? 0xFFE6FAFF : accent;
			box(solid, ms.peek(), sx - 0.032f, sy - 0.032f, sz - 0.032f, sx + 0.032f, sy + 0.032f, sz + 0.032f, col, FULL_BRIGHT);
		}
	}

	// =========================================================================
	// 1. MINI DRAGON — Obsidian-violet dragon with articulated flapping wings & tail
	// =========================================================================
	private static void drawMiniDragon(VertexConsumer vc, MatrixStack ms, float t, float speed, int light) {
		int dark = 0xFF1A1426;
		int belly = 0xFF35284E;
		int ridge = 0xFFA45BFF;
		int eye = 0xFFFF5CE8;
		float flap = (float) Math.sin(t * (6.2f + speed * 5.0f)) * 0.54f;

		// Body + dorsal crest
		box(vc, ms.peek(), -0.11f, 0.18f, -0.18f, 0.11f, 0.34f, 0.16f, dark, light);
		box(vc, ms.peek(), -0.08f, 0.155f, -0.15f, 0.08f, 0.185f, 0.13f, belly, light);
		box(vc, ms.peek(), -0.025f, 0.34f, -0.14f, 0.025f, 0.39f, -0.06f, ridge, FULL_BRIGHT);
		box(vc, ms.peek(), -0.025f, 0.34f, -0.01f, 0.025f, 0.39f, 0.07f, ridge, FULL_BRIGHT);

		// Head + snout + horns + glowing eyes
		float headNod = (float) Math.sin(t * 2.4f) * 0.07f;
		ms.push();
		ms.translate(0, 0.31f, 0.18f);
		ms.multiply(new Quaternionf().rotateX(headNod));
		box(vc, ms.peek(), -0.095f, -0.07f, 0.0f, 0.095f, 0.09f, 0.16f, dark, light);
		box(vc, ms.peek(), -0.065f, -0.06f, 0.16f, 0.065f, 0.03f, 0.25f, belly, light);
		// Horns
		box(vc, ms.peek(), -0.082f, 0.09f, 0.01f, -0.044f, 0.175f, 0.05f, ridge, FULL_BRIGHT);
		box(vc, ms.peek(), 0.044f, 0.09f, 0.01f, 0.082f, 0.175f, 0.05f, ridge, FULL_BRIGHT);
		// Glowing eyes (slightly proud of head faces, zero Z-fighting)
		box(vc, ms.peek(), -0.101f, 0.01f, 0.08f, -0.094f, 0.05f, 0.14f, eye, FULL_BRIGHT);
		box(vc, ms.peek(), 0.094f, 0.01f, 0.08f, 0.101f, 0.05f, 0.14f, eye, FULL_BRIGHT);
		ms.pop();

		// Flapping articulated wings
		for (int side : new int[]{-1, 1}) {
			ms.push();
			ms.translate(side * 0.11f, 0.31f, 0.02f);
			ms.multiply(new Quaternionf().rotateZ(side * (0.24f + flap)));
			box(vc, ms.peek(), 0, -0.016f, -0.09f, side * 0.26f, 0.02f, 0.08f, dark, light);
			box(vc, ms.peek(), side * 0.03f, -0.01f, -0.15f, side * 0.25f, 0.012f, -0.09f, 0xFF5A2B9C, light);
			ms.translate(side * 0.25f, 0, 0);
			ms.multiply(new Quaternionf().rotateZ(side * (flap * 0.45f)));
			box(vc, ms.peek(), 0, -0.012f, -0.12f, side * 0.22f, 0.016f, 0.05f, 0xFF7B3CE0, light);
			ms.pop();
		}

		// Undulating 3-segment tail
		for (int i = 0; i < 3; i++) {
			float sway = (float) Math.sin(t * 4.2f - i * 0.9f) * 0.048f * (i + 1);
			float z0 = -0.18f - i * 0.11f;
			float sz = 0.062f - i * 0.013f;
			box(vc, ms.peek(), sway - sz, 0.23f - sz * 0.5f, z0 - 0.11f, sway + sz, 0.23f + sz, z0, i == 2 ? ridge : dark, i == 2 ? FULL_BRIGHT : light);
		}
	}

	// =========================================================================
	// 2. COSMIC CAT — Cute voxel kitten with smooth quadruped gait & breathing
	// =========================================================================
	private static void drawCosmicCat(VertexConsumer vc, MatrixStack ms, float t, float walk, float speed, int light) {
		int fur = 0xFF21263B;
		int furLight = 0xFF2E3654;
		int belly = 0xFFDCE6FA;
		int accent = 0xFF70D6FF;
		int nose = 0xFFFF9EC4;
		float breathe = (float) Math.sin(t * 2.6f) * 0.008f * (1f - speed * 0.7f);

		// Body + soft breathing chest
		box(vc, ms.peek(), -0.11f, 0.16f + breathe, -0.18f, 0.11f, 0.34f + breathe, 0.16f, fur, light);
		box(vc, ms.peek(), -0.08f, 0.148f + breathe, -0.14f, 0.08f, 0.165f + breathe, 0.15f, belly, light);
		// Subtle back stripe
		box(vc, ms.peek(), -0.04f, 0.34f + breathe, -0.12f, 0.04f, 0.352f + breathe, 0.08f, furLight, light);
		// Cosmic collar + front charm
		box(vc, ms.peek(), -0.116f, 0.21f + breathe, 0.11f, 0.116f, 0.26f + breathe, 0.168f, accent, FULL_BRIGHT);
		box(vc, ms.peek(), -0.025f, 0.185f + breathe, 0.166f, 0.025f, 0.225f + breathe, 0.182f, 0xFFFFE58A, FULL_BRIGHT);

		// Head + twitching ears + glowing eyes
		float earTwitch = (Math.sin(t * 1.7f) > 0.92f) ? 0.26f : 0f;
		float headLook = (float) Math.sin(t * 1.05f) * 0.16f * (1f - speed);
		float headBob = (float) Math.cos(walk * 2f) * 0.035f * speed;
		ms.push();
		ms.translate(0, 0.34f + breathe, 0.17f);
		ms.multiply(new Quaternionf().rotateY(headLook).rotateX(headBob));
		box(vc, ms.peek(), -0.105f, -0.07f, -0.02f, 0.105f, 0.11f, 0.17f, fur, light);
		box(vc, ms.peek(), -0.048f, -0.055f, 0.17f, 0.048f, 0.005f, 0.21f, belly, light);
		box(vc, ms.peek(), -0.02f, -0.015f, 0.21f, 0.02f, 0.01f, 0.222f, nose, light);
		// Glowing cyan eyes
		box(vc, ms.peek(), -0.082f, 0.015f, 0.17f, -0.035f, 0.06f, 0.18f, accent, FULL_BRIGHT);
		box(vc, ms.peek(), 0.035f, 0.015f, 0.17f, 0.082f, 0.06f, 0.18f, accent, FULL_BRIGHT);
		// Ears (outer fur + inner pink)
		ms.push();
		ms.translate(-0.065f, 0.11f, 0.05f);
		ms.multiply(new Quaternionf().rotateZ(earTwitch));
		box(vc, ms.peek(), -0.035f, 0, -0.025f, 0.035f, 0.075f, 0.025f, fur, light);
		box(vc, ms.peek(), -0.02f, 0.008f, 0.025f, 0.02f, 0.052f, 0.031f, nose, light);
		ms.pop();
		box(vc, ms.peek(), 0.03f, 0.11f, 0.025f, 0.10f, 0.185f, 0.075f, fur, light);
		box(vc, ms.peek(), 0.045f, 0.118f, 0.075f, 0.085f, 0.162f, 0.081f, nose, light);
		ms.pop();

		// 4 smoothly articulated paws (4-phase diagonal trot with soft foot lift)
		float[] legPhases = {0f, (float) Math.PI, (float) Math.PI + 0.35f, 0.35f};
		float[][] legPos = {{-0.072f, 0.105f}, {0.072f, 0.105f}, {-0.072f, -0.125f}, {0.072f, -0.125f}};
		for (int i = 0; i < 4; i++) {
			float ph = walk + legPhases[i];
			float swing = (float) Math.sin(ph) * 0.52f * speed;
			float lift = (float) Math.max(0.0, Math.cos(ph)) * 0.028f * speed;
			ms.push();
			ms.translate(legPos[i][0], 0.17f + lift, legPos[i][1]);
			ms.multiply(new Quaternionf().rotateX(swing));
			box(vc, ms.peek(), -0.031f, -0.17f, -0.031f, 0.031f, 0.0f, 0.031f, fur, light);
			box(vc, ms.peek(), -0.033f, -0.172f, -0.033f, 0.033f, -0.132f, 0.033f, belly, light);
			ms.pop();
		}

		// Gracefully swishing 2-joint curved tail
		ms.push();
		ms.translate(0, 0.28f + breathe, -0.18f);
		float wag = (float) Math.sin(t * 3.0f) * (0.34f + speed * 0.14f);
		ms.multiply(new Quaternionf().rotateY(wag).rotateX(-0.52f + speed * 0.12f));
		box(vc, ms.peek(), -0.025f, 0, -0.15f, 0.025f, 0.05f, 0, fur, light);
		ms.translate(0, 0.025f, -0.15f);
		ms.multiply(new Quaternionf().rotateY(wag * 0.6f).rotateX(-0.22f));
		box(vc, ms.peek(), -0.027f, -0.02f, -0.11f, 0.027f, 0.035f, 0.01f, accent, FULL_BRIGHT);
		ms.pop();
	}

	// =========================================================================
	// 3. ORBITAL DRONE — Sleek Starfall sci-fi hover drone with scanning eye & rotors
	// =========================================================================
	private static void drawOrbitalDrone(VertexConsumer solid, VertexConsumer trans, MatrixStack ms, float t, int light) {
		int shell = 0xFF1B2336;
		int plate = 0xFF2E3C5C;
		int glow = 0xFF4CF2FF;

		// Main chassis
		box(solid, ms.peek(), -0.14f, 0.19f, -0.14f, 0.14f, 0.35f, 0.14f, shell, light);
		box(solid, ms.peek(), -0.11f, 0.35f, -0.11f, 0.11f, 0.39f, 0.11f, plate, light);
		// Glowing scanner visor + moving pupil
		box(solid, ms.peek(), -0.10f, 0.24f, 0.14f, 0.10f, 0.31f, 0.155f, 0xFF0A1220, light);
		float scan = (float) Math.sin(t * 2.8f) * 0.055f;
		box(solid, ms.peek(), scan - 0.028f, 0.255f, 0.155f, scan + 0.028f, 0.295f, 0.168f, glow, FULL_BRIGHT);
		// Bottom thruster glow
		box(solid, ms.peek(), -0.06f, 0.155f, -0.06f, 0.06f, 0.19f, 0.06f, glow, FULL_BRIGHT);

		// Side stabilizer arms + spinning mini rotors
		for (int side : new int[]{-1, 1}) {
			box(solid, ms.peek(), side * 0.14f, 0.26f, -0.025f, side * 0.26f, 0.29f, 0.025f, plate, light);
			box(solid, ms.peek(), side * 0.24f, 0.29f, -0.02f, side * 0.28f, 0.315f, 0.02f, shell, light);
			ms.push();
			ms.translate(side * 0.26f, 0.32f, 0);
			ms.multiply(new Quaternionf().rotateY(t * 14f * side));
			box(trans, ms.peek(), -0.10f, -0.008f, -0.015f, 0.10f, 0.008f, 0.015f, 0xC09CEEFF, FULL_BRIGHT);
			box(trans, ms.peek(), -0.015f, -0.008f, -0.10f, 0.015f, 0.008f, 0.10f, 0xC09CEEFF, FULL_BRIGHT);
			ms.pop();
		}
	}

	// =========================================================================
	// 4. LUMINOUS FAIRY — Glowing spirit with 4 translucent fluttering wings & halo
	// =========================================================================
	private static void drawLuminousFairy(VertexConsumer solid, VertexConsumer trans, MatrixStack ms, float t, int light) {
		int body = 0xFFE2F5FF;
		int robe = 0xFF9EE8FF;
		int wing = 0xA8FFBDF0;
		int halo = 0xFFFFE680;
		float flap = (float) Math.sin(t * 11.2f) * 0.62f;

		// Head + tiny glowing body (solid depth-write!)
		box(solid, ms.peek(), -0.085f, 0.32f, -0.085f, 0.085f, 0.48f, 0.085f, body, FULL_BRIGHT);
		box(solid, ms.peek(), -0.055f, 0.38f, 0.085f, -0.025f, 0.42f, 0.095f, 0xFF1F2B50, light);
		box(solid, ms.peek(), 0.025f, 0.38f, 0.085f, 0.055f, 0.42f, 0.095f, 0xFF1F2B50, light);
		box(solid, ms.peek(), -0.065f, 0.16f, -0.055f, 0.065f, 0.32f, 0.055f, robe, FULL_BRIGHT);

		// Floating halo ring
		float hy = 0.54f + (float) Math.sin(t * 3.5f) * 0.02f;
		box(solid, ms.peek(), -0.08f, hy, -0.08f, 0.08f, hy + 0.02f, -0.055f, halo, FULL_BRIGHT);
		box(solid, ms.peek(), -0.08f, hy, 0.055f, 0.08f, hy + 0.02f, 0.08f, halo, FULL_BRIGHT);
		box(solid, ms.peek(), -0.08f, hy, -0.055f, -0.055f, hy + 0.02f, 0.055f, halo, FULL_BRIGHT);
		box(solid, ms.peek(), 0.055f, hy, -0.055f, 0.08f, hy + 0.02f, 0.055f, halo, FULL_BRIGHT);

		// 4 translucent fluttering wings
		for (int side : new int[]{-1, 1}) {
			ms.push();
			ms.translate(side * 0.06f, 0.29f, -0.055f);
			ms.multiply(new Quaternionf().rotateY(side * (-0.52f + flap)));
			box(trans, ms.peek(), 0, -0.02f, -0.008f, side * 0.22f, 0.13f, 0.008f, wing, FULL_BRIGHT);
			box(trans, ms.peek(), 0, -0.11f, -0.008f, side * 0.15f, -0.02f, 0.008f, 0x988CF0FF, FULL_BRIGHT);
			ms.pop();
		}
	}

	// =========================================================================
	// 5. ASTRAL FOX — Agile voxel fox with smooth quadruped gait & fluffy tail
	// =========================================================================
	private static void drawAstralFox(VertexConsumer vc, MatrixStack ms, float t, float walk, float speed, int light) {
		int fur = 0xFFE07A3A;
		int cream = 0xFFFFF2E2;
		int dark = 0xFF281C2E;
		int starTip = 0xFF9DE8FF;
		float breathe = (float) Math.sin(t * 2.4f) * 0.008f * (1f - speed * 0.7f);

		// Body
		box(vc, ms.peek(), -0.11f, 0.15f + breathe, -0.20f, 0.11f, 0.32f + breathe, 0.16f, fur, light);
		box(vc, ms.peek(), -0.085f, 0.138f + breathe, -0.15f, 0.085f, 0.155f + breathe, 0.165f, cream, light);

		// Head + pointed snout + ears
		float headBob = (float) Math.cos(walk * 2f) * 0.03f * speed;
		ms.push();
		ms.translate(0, 0.30f + breathe, 0.17f);
		ms.multiply(new Quaternionf().rotateY((float) Math.sin(t * 1.25f) * 0.18f * (1f - speed)).rotateX(headBob));
		box(vc, ms.peek(), -0.11f, -0.07f, -0.02f, 0.11f, 0.10f, 0.16f, fur, light);
		// Cheek fluff
		box(vc, ms.peek(), -0.114f, -0.07f, 0.06f, 0.114f, -0.008f, 0.162f, cream, light);
		box(vc, ms.peek(), -0.048f, -0.065f, 0.16f, 0.048f, 0.01f, 0.24f, cream, light);
		box(vc, ms.peek(), -0.024f, -0.015f, 0.24f, 0.024f, 0.015f, 0.258f, dark, light);
		// Glowing star eyes
		box(vc, ms.peek(), -0.085f, 0.01f, 0.162f, -0.045f, 0.05f, 0.172f, starTip, FULL_BRIGHT);
		box(vc, ms.peek(), 0.045f, 0.01f, 0.162f, 0.085f, 0.05f, 0.172f, starTip, FULL_BRIGHT);
		// Pointed ears
		box(vc, ms.peek(), -0.10f, 0.10f, 0.03f, -0.035f, 0.18f, 0.08f, fur, light);
		box(vc, ms.peek(), -0.095f, 0.18f, 0.035f, -0.04f, 0.205f, 0.075f, dark, light);
		box(vc, ms.peek(), 0.035f, 0.10f, 0.03f, 0.10f, 0.18f, 0.08f, fur, light);
		box(vc, ms.peek(), 0.04f, 0.18f, 0.035f, 0.095f, 0.205f, 0.075f, dark, light);
		ms.pop();

		// 4 smoothly animated paws (natural diagonal trot + foot lift)
		float[] legPhases = {0f, (float) Math.PI, (float) Math.PI + 0.38f, 0.38f};
		float[][] legPos = {{-0.072f, 0.105f}, {0.072f, 0.105f}, {-0.072f, -0.135f}, {0.072f, -0.135f}};
		for (int i = 0; i < 4; i++) {
			float ph = walk + legPhases[i];
			float swing = (float) Math.sin(ph) * 0.54f * speed;
			float lift = (float) Math.max(0.0, Math.cos(ph)) * 0.03f * speed;
			ms.push();
			ms.translate(legPos[i][0], 0.16f + lift, legPos[i][1]);
			ms.multiply(new Quaternionf().rotateX(swing));
			box(vc, ms.peek(), -0.031f, -0.16f, -0.031f, 0.031f, 0.0f, 0.031f, fur, light);
			box(vc, ms.peek(), -0.033f, -0.162f, -0.033f, 0.033f, -0.112f, 0.033f, dark, light);
			ms.pop();
		}

		// Big fluffy 2-segment wagging tail with luminous star tip
		ms.push();
		ms.translate(0, 0.23f + breathe, -0.20f);
		float wag = (float) Math.sin(t * 3.8f) * (0.36f + speed * 0.16f);
		ms.multiply(new Quaternionf().rotateY(wag).rotateX(0.14f - speed * 0.10f));
		box(vc, ms.peek(), -0.064f, -0.054f, -0.21f, 0.064f, 0.064f, 0.0f, fur, light);
		ms.translate(0, 0.005f, -0.21f);
		ms.multiply(new Quaternionf().rotateY(wag * 0.55f));
		box(vc, ms.peek(), -0.054f, -0.044f, -0.12f, 0.054f, 0.054f, 0.01f, cream, light);
		box(vc, ms.peek(), -0.034f, -0.024f, -0.165f, 0.034f, 0.034f, -0.115f, starTip, FULL_BRIGHT);
		ms.pop();
	}

	// =========================================================================
	// SHADED DEPTH-TESTED VOXEL BOX PRIMITIVE (entityCutoutNoCull / entityTranslucent)
	// =========================================================================
	private static int shade(int argb, float f) {
		int a = argb >>> 24;
		int r = Math.min(255, Math.round(((argb >> 16) & 255) * f));
		int g = Math.min(255, Math.round(((argb >> 8) & 255) * f));
		int b = Math.min(255, Math.round((argb & 255) * f));
		return (a << 24) | (r << 16) | (g << 8) | b;
	}

	private static void box(VertexConsumer q, Entry e, float x1, float y1, float z1, float x2, float y2, float z2, int c, int light) {
		float minX = Math.min(x1, x2), maxX = Math.max(x1, x2);
		float minY = Math.min(y1, y2), maxY = Math.max(y1, y2);
		float minZ = Math.min(z1, z2), maxZ = Math.max(z1, z2);
		boolean emissive = (light == FULL_BRIGHT);
		int top = emissive ? c : shade(c, 1.06f);
		int bot = emissive ? shade(c, 0.88f) : shade(c, 0.68f);
		int fb  = emissive ? shade(c, 0.97f) : shade(c, 0.92f);
		int lr  = emissive ? shade(c, 0.93f) : shade(c, 0.82f);

		// Bottom (-Y)
		quad(q, e, bot, light, 0, -1, 0, minX, minY, minZ, maxX, minY, minZ, maxX, minY, maxZ, minX, minY, maxZ);
		// Top (+Y)
		quad(q, e, top, light, 0, 1, 0, minX, maxY, minZ, minX, maxY, maxZ, maxX, maxY, maxZ, maxX, maxY, minZ);
		// North (-Z)
		quad(q, e, fb, light, 0, 0, -1, minX, minY, minZ, minX, maxY, minZ, maxX, maxY, minZ, maxX, minY, minZ);
		// South (+Z)
		quad(q, e, fb, light, 0, 0, 1, minX, minY, maxZ, maxX, minY, maxZ, maxX, maxY, maxZ, minX, maxY, maxZ);
		// West (-X)
		quad(q, e, lr, light, -1, 0, 0, minX, minY, minZ, minX, minY, maxZ, minX, maxY, maxZ, minX, maxY, minZ);
		// East (+X)
		quad(q, e, lr, light, 1, 0, 0, maxX, minY, minZ, maxX, maxY, minZ, maxX, maxY, maxZ, maxX, minY, maxZ);
	}

	private static void quad(VertexConsumer q, Entry e, int c, int light, float nx, float ny, float nz, float... v) {
		for (int i = 0; i < 12; i += 3) {
			q.vertex(e, v[i], v[i + 1], v[i + 2])
				.color(c)
				.texture(0.5f, 0.5f)
				.overlay(OverlayTexture.DEFAULT_UV)
				.light(light)
				.normal(e, nx, ny, nz);
		}
	}
}
