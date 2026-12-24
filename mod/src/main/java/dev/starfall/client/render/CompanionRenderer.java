package dev.starfall.client.render;

import dev.starfall.client.combat.CombatTracker;
import dev.starfall.client.cosmetics.Cosmetics;
import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.module.visual.CompanionModule;
import dev.starfall.client.util.Render;
import dev.starfall.client.util.Theme;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerEntity;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.util.math.MatrixStack.Entry;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.player.PlayerSkinType;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Quaternionf;

/**
 * High-detail depth-tested animated 3D companion renderer:
 *   0 = Star Wisp, 1 = Mini Dragon, 2 = Cosmic Cat, 3 = Orbital Drone,
 *   4 = Luminous Fairy, 5 = Astral Fox, 6 = Mini Me (own player skin!), 7 = Mini Pulsar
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

	/** Synced remote companion state per friend UUID (rendered smoothly beside each friend in the world!). */
	private static final class RemotePet {
		int kind;
		float scale = 1.0f;
		int side = 0;
		boolean israelFlag;
		int moveMode = 0;
		Vec3d pos, prevPos;
		Vec3d vel = Vec3d.ZERO;
		double smoothGroundY;
		float yaw, prevYaw, pitch, prevPitch;
		float walkPhase, prevWalkPhase, moveSpeed, prevMoveSpeed;
	}

	private static final Map<UUID, RemotePet> REMOTE_PETS = new ConcurrentHashMap<>();

	private CompanionRenderer() {
	}

	public static void setRemote(UUID playerId, String encoded) {
		if (playerId == null) return;
		if (encoded == null || encoded.isEmpty()) {
			REMOTE_PETS.remove(playerId);
			return;
		}
		String[] p = encoded.split(",");
		if (p.length < 4) {
			REMOTE_PETS.remove(playerId);
			return;
		}
		try {
			int k = Math.max(0, Math.min(14, Integer.parseInt(p[0])));
			float sc = Math.max(0.5f, Math.min(1.8f, Integer.parseInt(p[1]) / 100f));
			int sd = Math.max(0, Math.min(2, Integer.parseInt(p[2])));
			boolean isr = "1".equals(p[3]);
			int mm = p.length >= 5 ? Math.max(0, Math.min(2, Integer.parseInt(p[4]))) : 0;
			RemotePet rp = REMOTE_PETS.computeIfAbsent(playerId, u -> new RemotePet());
			rp.kind = k;
			rp.scale = sc;
			rp.side = sd;
			rp.israelFlag = isr;
			rp.moveMode = mm;
		} catch (NumberFormatException ignored) {
		}
	}

	public static void clearRemote() {
		REMOTE_PETS.clear();
	}

	public static void tick(MinecraftClient mc) {
		CompanionModule m = ModuleManager.COMPANION;
		ClientPlayerEntity p = mc.player;
		ClientWorld w = mc.world;
		if (w == null || p == null) {
			pos = prevPos = null;
			vel = Vec3d.ZERO;
			REMOTE_PETS.clear();
			CompanionAnthemAudio.stop();
			return;
		}
		if (!mc.isPaused()) {
			animTick += 1f;
			ticks++;
			if (m != null && m.showOthers.on() && !REMOTE_PETS.isEmpty()) {
				tickRemotePets(mc, w);
			}
		}
		if (m == null || !m.isEnabled()) {
			pos = prevPos = null;
			vel = Vec3d.ZERO;
			CompanionAnthemAudio.stop();
			return;
		}
		if (mc.isPaused()) {
			CompanionAnthemAudio.stop();
			return;
		}
		int effKind = m.effectiveKind();
		boolean israelOn = ModuleManager.INTERFACE.israelMode.on();
		boolean singing = israelOn && effKind == 14 && m.singAnthem.on();
		CompanionAnthemAudio.update(singing, m.anthemVolume.getFloat() / 100f);

		double rad = Math.toRadians(p.getYaw());
		double fwdX = -Math.sin(rad);
		double fwdZ = Math.cos(rad);
		double rightX = -fwdZ;
		double rightZ = fwdX;

		double dist = m.distance.get();
		double tx, tz;
		if (m.side.is(2)) {
			tx = p.getX() - fwdX * dist;
			tz = p.getZ() - fwdZ * dist;
		} else {
			double s = m.side.is(0) ? 1.0 : -1.0;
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
			double dx = tx - pos.x;
			double dz = tz - pos.z;
			double horizDist = Math.hypot(dx, dz);

			double targetVx = 0.0, targetVz = 0.0;
			if (horizDist > 0.18) {
				double desiredSpeed = Math.min(0.42, (horizDist - 0.14) * 0.24);
				targetVx = (dx / horizDist) * desiredSpeed;
				targetVz = (dz / horizDist) * desiredSpeed;
			}

			double accel = horizDist > 0.18 ? 0.24 : 0.30;
			double vx = vel.x + (targetVx - vel.x) * accel;
			double vz = vel.z + (targetVz - vel.z) * accel;
			if (Math.hypot(vx, vz) < 0.0025 && horizDist <= 0.22) {
				vx = 0.0;
				vz = 0.0;
			}

			double nextX = pos.x + vx;
			double nextZ = pos.z + vz;

			double sampleGround = findGroundY(w, nextX, pos.y + 0.4, nextZ);
			double heightDelta = sampleGround - smoothGroundY;
			if (heightDelta > 0.25 && heightDelta <= 1.25 && stepArc < 0.05f) {
				stepArc = (float) Math.min(0.22, heightDelta * 0.22);
			}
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
			if (horiz > 0.004) walkPhase += (float) Math.min(0.68, horiz * 3.15);

			float desiredYaw = horiz > 0.018 ? (float) Math.toDegrees(Math.atan2(-vx, vz)) : p.getYaw();
			yaw = approachAngle(yaw, desiredYaw, horiz > 0.018 ? 0.20f : 0.08f);
			float desiredPitch = (float) MathHelper.clamp(-vel.y * 16.0, -8.0, 8.0);
			pitch += (desiredPitch - pitch) * 0.18f;
		} else {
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

			float desiredYaw = horiz > 0.03 ? (float) Math.toDegrees(Math.atan2(-vel.x, vel.z)) : p.getYaw();
			yaw = approachAngle(yaw, desiredYaw, 0.18f);
			float desiredPitch = (float) MathHelper.clamp(-vel.y * 36.0, -22.0, 22.0);
			pitch += (desiredPitch - pitch) * 0.18f;
		}

		if (m.particles.on() && ticks % 4 == 0) {
			spawnParticle(w, effKind, pos.x, pos.y + (groundPet ? 0.32 : 0.24), pos.z);
		}
		if (singing && ticks % 14 == 0) {
			w.addParticleClient(ParticleTypes.NOTE, pos.x + (w.random.nextDouble() - 0.5) * 0.28, pos.y + 0.85, pos.z + (w.random.nextDouble() - 0.5) * 0.28, 0.62, 0.04, 0.0);
		}
	}

	private static double findGroundY(ClientWorld w, double x, double refY, double z) {
		int bx = (int) Math.floor(x), bz = (int) Math.floor(z), baseY = (int) Math.floor(refY);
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
		double ox = (w.random.nextDouble() - 0.5) * 0.24;
		double oy = (w.random.nextDouble() - 0.5) * 0.16;
		double oz = (w.random.nextDouble() - 0.5) * 0.24;
		switch (type) {
			case 0 -> w.addParticleClient(ticks % 8 == 0 ? ParticleTypes.END_ROD : new DustParticleEffect(Theme.accent & 0xFFFFFF, 0.65f), x + ox, y + oy, z + oz, 0, 0.015, 0);
			case 1 -> w.addParticleClient(ticks % 8 == 0 ? ParticleTypes.REVERSE_PORTAL : new DustParticleEffect(0xA64DFF, 0.65f), x + ox, y + oy, z + oz, 0, 0.01, 0);
			case 2 -> w.addParticleClient(new DustParticleEffect(0x88D8FF, 0.55f), x + ox, y + oy, z + oz, 0, 0.01, 0);
			case 3 -> w.addParticleClient(ticks % 8 == 0 ? ParticleTypes.ELECTRIC_SPARK : new DustParticleEffect(0x4AF4FF, 0.6f), x + ox, y + oy, z + oz, 0, -0.01, 0);
			case 4 -> w.addParticleClient(ticks % 8 == 0 ? ParticleTypes.END_ROD : new DustParticleEffect(0xFFB8EC, 0.65f), x + ox, y + oy, z + oz, 0, 0.02, 0);
			case 5 -> w.addParticleClient(new DustParticleEffect(0xFF9F5A, 0.55f), x + ox, y + oy, z + oz, 0, 0.01, 0);
			case 6 -> {
				if (moveSpeed > 0.25f) w.addParticleClient(new DustParticleEffect(Theme.accent & 0xFFFFFF, 0.5f), x + ox, y - 0.25, z + oz, 0, 0.01, 0);
			}
			case 7 -> w.addParticleClient(ticks % 8 == 0 ? ParticleTypes.ELECTRIC_SPARK : new DustParticleEffect(ticks % 12 == 0 ? 0xA855FF : 0x4CE8FF, 0.72f), x + ox, y + oy, z + oz, 0, 0.012, 0);
			case 8 -> w.addParticleClient(new DustParticleEffect(0x52C944, 0.55f), x + ox, y + oy, z + oz, 0, 0.01, 0);
			case 10 -> w.addParticleClient(ParticleTypes.PORTAL, x + ox, y + oy + 0.2, z + oz, (w.random.nextDouble() - 0.5) * 0.2, 0.02, (w.random.nextDouble() - 0.5) * 0.2);
			case 12 -> w.addParticleClient(new DustParticleEffect(0xFFE047, 0.5f), x + ox, y + oy, z + oz, 0, -0.01, 0);
			case 13 -> w.addParticleClient(new DustParticleEffect(0xFF9CD4, 0.55f), x + ox, y + oy, z + oz, 0, 0.01, 0);
			case 14 -> w.addParticleClient(new DustParticleEffect(ticks % 8 == 0 ? 0xFFFFFF : 0x0055CC, 0.6f), x + ox, y + oy, z + oz, 0, 0.015, 0);
		}
	}

	private static float approachAngle(float current, float target, float factor) {
		float delta = ((target - current + 540f) % 360f) - 180f;
		return current + delta * factor;
	}

	private static void tickRemotePets(MinecraftClient mc, ClientWorld w) {
		for (AbstractClientPlayerEntity pl : w.getPlayers()) {
			if (pl == mc.player) continue;
			RemotePet rp = REMOTE_PETS.get(pl.getUuid());
			if (rp == null) continue;

			double rad = Math.toRadians(pl.getYaw());
			double fwdX = -Math.sin(rad), fwdZ = Math.cos(rad);
			double rightX = -fwdZ, rightZ = fwdX;
			double dist = 1.25;
			double tx, tz;
			if (rp.side == 2) {
				tx = pl.getX() - fwdX * dist;
				tz = pl.getZ() - fwdZ * dist;
			} else {
				double s = rp.side == 0 ? 1.0 : -1.0;
				tx = pl.getX() + rightX * (dist * 0.85) * s - fwdX * (dist * 0.45);
				tz = pl.getZ() + rightZ * (dist * 0.85) * s - fwdZ * (dist * 0.45);
			}
			boolean rpGround = rp.moveMode == 1 ? false : (rp.moveMode == 2 ? true : CompanionModule.walksOnGround(rp.kind));
			boolean groundPet = rpGround && !pl.isGliding() && !pl.isSubmergedInWater();
			double ty = groundPet ? findGroundY(w, tx, pl.getY(), tz) : pl.getY() + 1.25;

			if (rp.pos == null || rp.pos.squaredDistanceTo(tx, ty, tz) > 144.0) {
				rp.pos = rp.prevPos = new Vec3d(tx, ty, tz);
				rp.smoothGroundY = ty;
				rp.vel = Vec3d.ZERO;
				rp.yaw = rp.prevYaw = pl.getYaw();
				rp.pitch = rp.prevPitch = 0f;
				rp.walkPhase = rp.prevWalkPhase = 0f;
				rp.moveSpeed = rp.prevMoveSpeed = 0f;
				continue;
			}

			rp.prevPos = rp.pos;
			rp.prevYaw = rp.yaw;
			rp.prevPitch = rp.pitch;
			rp.prevWalkPhase = rp.walkPhase;
			rp.prevMoveSpeed = rp.moveSpeed;

			if (groundPet) {
				double dx = tx - rp.pos.x, dz = tz - rp.pos.z;
				double hd = Math.hypot(dx, dz);
				double tvx = hd > 0.18 ? (dx / hd) * Math.min(0.42, (hd - 0.14) * 0.24) : 0.0;
				double tvz = hd > 0.18 ? (dz / hd) * Math.min(0.42, (hd - 0.14) * 0.24) : 0.0;
				double vx = rp.vel.x + (tvx - rp.vel.x) * 0.26;
				double vz = rp.vel.z + (tvz - rp.vel.z) * 0.26;
				double nx = rp.pos.x + vx, nz = rp.pos.z + vz;
				double sg = findGroundY(w, nx, rp.pos.y + 0.4, nz);
				rp.smoothGroundY += (sg - rp.smoothGroundY) * 0.26;
				rp.vel = new Vec3d(vx, rp.smoothGroundY - rp.pos.y, vz);
				rp.pos = new Vec3d(nx, rp.smoothGroundY, nz);
				double h = Math.hypot(vx, vz);
				rp.moveSpeed += ((float) MathHelper.clamp(h * 5.8, 0.0, 1.0) - rp.moveSpeed) * 0.22f;
				if (h > 0.004) rp.walkPhase += (float) Math.min(0.68, h * 3.15);
				float dyaw = h > 0.018 ? (float) Math.toDegrees(Math.atan2(-vx, vz)) : pl.getYaw();
				rp.yaw = approachAngle(rp.yaw, dyaw, 0.20f);
				rp.pitch += ((float) MathHelper.clamp(-rp.vel.y * 16.0, -8.0, 8.0) - rp.pitch) * 0.18f;
			} else {
				Vec3d diff = new Vec3d(tx, ty, tz).subtract(rp.pos);
				rp.vel = rp.vel.multiply(0.72).add(diff.multiply(0.13));
				rp.pos = rp.pos.add(rp.vel);
				double h = Math.hypot(rp.vel.x, rp.vel.z);
				rp.moveSpeed += ((float) MathHelper.clamp(h * 4.8, 0.0, 1.0) - rp.moveSpeed) * 0.22f;
				rp.walkPhase += (float) Math.min(0.9, h * 3.0 + 0.10);
				float dyaw = h > 0.03 ? (float) Math.toDegrees(Math.atan2(-rp.vel.x, rp.vel.z)) : pl.getYaw();
				rp.yaw = approachAngle(rp.yaw, dyaw, 0.18f);
				rp.pitch += ((float) MathHelper.clamp(-rp.vel.y * 36.0, -22.0, 22.0) - rp.pitch) * 0.18f;
			}
		}
	}

	public static void render(WorldRenderContext context) {
		CompanionModule m = ModuleManager.COMPANION;
		MinecraftClient mc = MinecraftClient.getInstance();
		if (m == null || mc.player == null || mc.world == null) return;

		float partial = mc.getRenderTickCounter().getTickProgress(false);
		Vec3d cam = context.worldState().cameraRenderState.pos;
		float t = (animTick + partial) * 0.05f;

		// 1. Render friends' synced companions!
		if (m.showOthers.on() && !REMOTE_PETS.isEmpty()) {
			for (AbstractClientPlayerEntity pl : mc.world.getPlayers()) {
				if (pl == mc.player || pl.isInvisible()) continue;
				RemotePet rp = REMOTE_PETS.get(pl.getUuid());
				if (rp == null || rp.pos == null || rp.prevPos == null) continue;
				Vec3d wp = rp.prevPos.lerp(rp.pos, partial);
				if (wp.squaredDistanceTo(cam) > 4096.0) continue;
				boolean gPet = rp.moveMode == 1 ? false : (rp.moveMode == 2 ? true : CompanionModule.walksOnGround(rp.kind));
				float curYaw = approachAngle(rp.prevYaw, rp.yaw, partial);
				float curPitch = MathHelper.lerp(partial, rp.prevPitch, rp.pitch);
				float curWalk = MathHelper.lerp(partial, rp.prevWalkPhase, rp.walkPhase);
				float curSpeed = MathHelper.lerp(partial, rp.prevMoveSpeed, rp.moveSpeed);
				renderPetModel(context, mc.world, pl, cam, wp, rp.kind, rp.scale, gPet, rp.israelFlag, t, curYaw, curPitch, curWalk, curSpeed, 0f);
			}
		}

		// 2. Render local player's own companion
		if (!m.isEnabled() || pos == null || prevPos == null) return;
		if (!m.showFirstPerson.on() && mc.options.getPerspective().isFirstPerson()) return;

		Vec3d worldPos = prevPos.lerp(pos, partial);
		if (mc.options.getPerspective().isFirstPerson() && worldPos.subtract(cam).lengthSquared() < 0.20) return;

		float curYaw = approachAngle(prevYaw, yaw, partial);
		float curPitch = MathHelper.lerp(partial, prevPitch, pitch);
		float curWalk = MathHelper.lerp(partial, prevWalkPhase, walkPhase);
		float curSpeed = MathHelper.lerp(partial, prevMoveSpeed, moveSpeed);
		float curSpin = MathHelper.lerp(partial, prevSpinTrick, spinTrick);
		float trickSpin = curSpin > 0f ? (float) (Math.sin(curSpin * Math.PI) * Math.PI * 2.0) : 0f;
		renderPetModel(context, mc.world, mc.player, cam, worldPos, m.effectiveKind(), m.size.getFloat(), m.walksOnGround(),
			ModuleManager.INTERFACE.israelMode.on(), t, curYaw, curPitch, curWalk, curSpeed, trickSpin);
	}

	private static void renderPetModel(WorldRenderContext context, ClientWorld world, AbstractClientPlayerEntity owner,
	                                   Vec3d cam, Vec3d worldPos, int kind, float scale, boolean groundPet, boolean israelFlag,
	                                   float t, float curYaw, float curPitch, float curWalk, float curSpeed, float trickSpin) {
		Vec3d drawPos = worldPos.subtract(cam);
		float bob = groundPet
			? (float) (Math.pow(Math.abs(Math.sin(curWalk)), 1.4) * 0.036 * curSpeed)
			: (float) Math.sin(t * 2.3f) * 0.082f;
		float walkRoll = groundPet ? (float) Math.sin(curWalk) * 0.042f * curSpeed : 0f;

		BlockPos lightPos = BlockPos.ofFloored(worldPos.x, worldPos.y + 0.35, worldPos.z);
		int light = WorldRenderer.getLightmapCoordinates(world, lightPos);

		MatrixStack matrices = context.matrices();
		matrices.push();
		try {
			matrices.translate(drawPos.x, drawPos.y + bob, drawPos.z);
			matrices.multiply(new Quaternionf()
				.rotateY((float) Math.toRadians(-curYaw) + trickSpin)
				.rotateX((float) Math.toRadians(curPitch + (groundPet ? curSpeed * 3.0f : curSpeed * 7.5f)))
				.rotateZ(walkRoll));
			matrices.scale(scale, scale, scale);

			VertexConsumer solid = context.consumers().getBuffer(RenderLayers.entityCutoutNoCull(Cosmetics.white()));
			VertexConsumer trans = context.consumers().getBuffer(RenderLayers.entityTranslucent(Cosmetics.white()));
			if (kind == 6) {
				drawMiniMe(context, owner, matrices, t, curWalk, curSpeed, light);
			} else {
				switch (kind) {
					case 0 -> drawStarWisp(solid, trans, matrices, t, light);
					case 1 -> drawMiniDragon(solid, trans, matrices, t, curSpeed, light);
					case 2 -> drawCosmicCat(solid, matrices, t, curWalk, curSpeed, light);
					case 3 -> drawOrbitalDrone(solid, trans, matrices, t, light);
					case 4 -> drawLuminousFairy(solid, trans, matrices, t, light);
					case 5 -> drawAstralFox(solid, matrices, t, curWalk, curSpeed, light);
					case 7 -> drawMiniPulsar(solid, trans, matrices, t);
					case 8 -> drawCreeper(context, matrices, t, curWalk, curSpeed, light);
					case 9 -> drawWolf(context, matrices, t, curWalk, curSpeed, light);
					case 10 -> drawEnderman(context, matrices, t, curWalk, curSpeed, light);
					case 11 -> drawIronGolem(context, matrices, t, curWalk, curSpeed, light);
					case 12 -> drawBee(context, matrices, t, light);
					case 13 -> drawAxolotl(context, matrices, t, curWalk, curSpeed, light);
					case 14 -> drawIsraelCompanion(solid, matrices, t, curWalk, curSpeed, light);
					default -> drawMiniPulsar(solid, trans, matrices, t);
				}
			}
			if (israelFlag && kind != 14) {
				drawIsraelFlag(solid, matrices, t, groundPet ? 0.36f : 0.24f, light);
			}
		} finally {
			matrices.pop();
		}
	}

	// =========================================================================
	// 0. STAR WISP (Upgraded) — Layered crystalline core, twin gyroscopic rings & halo
	// =========================================================================
	private static void drawStarWisp(VertexConsumer solid, VertexConsumer trans, MatrixStack ms, float t, int light) {
		int accent = Theme.accent | 0xFF000000;
		int bright = Render.lerpColor(accent, 0xFFFFFFFF, 0.65f) | 0xFF000000;
		int deep = Render.lerpColor(accent, 0xFF0B1028, 0.55f) | 0xFF000000;
		float pulse = 1.0f + 0.09f * (float) Math.sin(t * 4.4f);

		// Multi-layered crystalline core + glowing crown points
		ms.push();
		ms.translate(0, 0.30f, 0);
		ms.multiply(new Quaternionf().rotateY(t * 1.7f).rotateX(0.65f).rotateZ(0.65f));
		ms.scale(pulse, pulse, pulse);
		box(solid, ms.peek(), -0.095f, -0.095f, -0.095f, 0.095f, 0.095f, 0.095f, 0xFFFFFFFF, FULL_BRIGHT);
		box(solid, ms.peek(), -0.14f, -0.04f, -0.04f, 0.14f, 0.04f, 0.04f, bright, FULL_BRIGHT);
		box(solid, ms.peek(), -0.04f, -0.14f, -0.04f, 0.04f, 0.14f, 0.04f, bright, FULL_BRIGHT);
		box(solid, ms.peek(), -0.04f, -0.04f, -0.14f, 0.04f, 0.04f, 0.14f, bright, FULL_BRIGHT);
		ms.pop();

		// Counter-rotating gyroscopic crystalline rings
		for (int ring = 0; ring < 2; ring++) {
			ms.push();
			ms.translate(0, 0.30f, 0);
			ms.multiply(new Quaternionf()
				.rotateY(t * (ring == 0 ? 1.5f : -1.9f))
				.rotateX(ring == 0 ? 0.58f : -0.78f)
				.rotateZ(ring == 0 ? 0.25f : -0.45f));
			int rCol = ring == 0 ? Render.withAlpha(accent, 210) : Render.withAlpha(bright, 190);
			int segs = 12;
			float rad = ring == 0 ? 0.23f : 0.185f;
			for (int i = 0; i < segs; i++) {
				float a = i * (float) (Math.PI * 2.0 / segs);
				ms.push();
				ms.multiply(new Quaternionf().rotateY(a));
				box(trans, ms.peek(), rad - 0.015f, -0.014f, -0.055f, rad + 0.015f, 0.014f, 0.055f, rCol, FULL_BRIGHT);
				ms.pop();
			}
			ms.pop();
		}

		// 8 orbiting cosmic prism shards
		for (int i = 0; i < 8; i++) {
			float a = t * 2.1f + i * (float) (Math.PI / 4.0);
			float r = 0.31f + 0.025f * (float) Math.sin(t * 3f + i);
			float sx = (float) Math.cos(a) * r, sz = (float) Math.sin(a) * r;
			float sy = 0.30f + (float) Math.sin(a * 2f + t) * 0.07f;
			int col = i % 2 == 0 ? 0xFFF0FCFF : (i % 4 == 1 ? accent : deep);
			box(solid, ms.peek(), sx - 0.028f, sy - 0.042f, sz - 0.028f, sx + 0.028f, sy + 0.042f, sz + 0.028f, col, FULL_BRIGHT);
		}
	}

	// =========================================================================
	// 1. MINI DRAGON (Upgraded) — Armored obsidian-amethyst wyvern with 3-joint clawed wings
	// =========================================================================
	private static void drawMiniDragon(VertexConsumer vc, VertexConsumer trans, MatrixStack ms, float t, float speed, int light) {
		int dark = 0xFF171224;
		int scaleCol = 0xFF281E3D;
		int belly = 0xFF423166;
		int ridge = 0xFFB068FF;
		int glow = 0xFFFF66EC;
		float flap = (float) Math.sin(t * (6.2f + speed * 5.0f)) * 0.56f;

		// Sculpted torso, armored chest plates, ribs & glowing dorsal spine crystals
		box(vc, ms.peek(), -0.115f, 0.18f, -0.19f, 0.115f, 0.34f, 0.17f, dark, light);
		box(vc, ms.peek(), -0.095f, 0.21f, -0.15f, 0.095f, 0.355f, 0.13f, scaleCol, light);
		// Layered belly scales
		for (int b = 0; b < 3; b++) {
			float bz = -0.13f + b * 0.095f;
			box(vc, ms.peek(), -0.082f, 0.155f, bz, 0.082f, 0.185f, bz + 0.075f, belly, light);
		}
		// 4 dorsal amethyst spine spikes
		for (int s = 0; s < 4; s++) {
			float sz = -0.15f + s * 0.088f;
			float sh = 0.045f + (s == 1 || s == 2 ? 0.022f : 0f);
			box(vc, ms.peek(), -0.022f, 0.345f, sz, 0.022f, 0.345f + sh, sz + 0.052f, ridge, FULL_BRIGHT);
		}
		// Tucked hind claws
		for (int side : new int[]{-1, 1}) {
			box(vc, ms.peek(), side * 0.085f, 0.10f, -0.12f, side * 0.135f, 0.21f, -0.04f, dark, light);
			box(vc, ms.peek(), side * 0.085f, 0.08f, -0.05f, side * 0.135f, 0.115f, 0.01f, ridge, light);
		}

		// Articulated neck + sculpted horned dragon head + lower jaw + glowing eyes with brow ridges
		float headNod = (float) Math.sin(t * 2.4f) * 0.07f;
		ms.push();
		ms.translate(0, 0.31f, 0.17f);
		ms.multiply(new Quaternionf().rotateX(headNod));
		box(vc, ms.peek(), -0.068f, -0.045f, -0.03f, 0.068f, 0.065f, 0.06f, scaleCol, light);
		box(vc, ms.peek(), -0.098f, -0.065f, 0.04f, 0.098f, 0.10f, 0.19f, dark, light);
		// Upper snout & nostrils + articulated breathing lower jaw
		box(vc, ms.peek(), -0.068f, -0.025f, 0.19f, 0.068f, 0.055f, 0.295f, scaleCol, light);
		box(vc, ms.peek(), -0.055f, 0.045f, 0.255f, -0.028f, 0.068f, 0.285f, dark, light);
		box(vc, ms.peek(), 0.028f, 0.045f, 0.255f, 0.055f, 0.068f, 0.285f, dark, light);
		float jawOpen = 0.04f + 0.04f * (float) Math.sin(t * 3.1f);
		box(vc, ms.peek(), -0.058f, -0.068f - jawOpen * 0.2f, 0.18f, 0.058f, -0.028f - jawOpen * 0.2f, 0.28f, belly, light);
		// Swept double curved horns + cheek spikes
		for (int side : new int[]{-1, 1}) {
			box(vc, ms.peek(), side * 0.048f, 0.095f, 0.05f, side * 0.088f, 0.175f, 0.095f, ridge, FULL_BRIGHT);
			box(vc, ms.peek(), side * 0.062f, 0.165f, 0.01f, side * 0.094f, 0.225f, 0.055f, glow, FULL_BRIGHT);
			// Brow ridge & fierce glowing slit eye
			box(vc, ms.peek(), side * 0.094f, 0.052f, 0.10f, side * 0.108f, 0.074f, 0.18f, scaleCol, light);
			box(vc, ms.peek(), side * 0.095f, 0.014f, 0.11f, side * 0.104f, 0.054f, 0.17f, glow, FULL_BRIGHT);
			box(vc, ms.peek(), side * 0.102f, 0.022f, 0.132f, side * 0.108f, 0.046f, 0.150f, 0xFFFFFFFF, FULL_BRIGHT);
		}
		ms.pop();

		// 3-joint clawed bat wings with sculpted membrane ribs
		for (int side : new int[]{-1, 1}) {
			ms.push();
			ms.translate(side * 0.115f, 0.315f, 0.03f);
			ms.multiply(new Quaternionf().rotateZ(side * (0.22f + flap)));
			box(vc, ms.peek(), 0, -0.018f, -0.03f, side * 0.25f, 0.022f, 0.055f, dark, light);
			box(vc, ms.peek(), side * 0.22f, 0.018f, 0.03f, side * 0.26f, 0.065f, 0.075f, ridge, FULL_BRIGHT); // wing thumb claw
			box(trans, ms.peek(), side * 0.02f, -0.008f, -0.17f, side * 0.25f, 0.010f, -0.02f, 0xD2652CB4, light);
			ms.translate(side * 0.25f, 0, 0);
			ms.multiply(new Quaternionf().rotateZ(side * (flap * 0.50f)));
			box(vc, ms.peek(), 0, -0.015f, -0.02f, side * 0.24f, 0.018f, 0.045f, scaleCol, light);
			box(trans, ms.peek(), 0, -0.007f, -0.15f, side * 0.23f, 0.009f, -0.01f, 0xD28A42F5, FULL_BRIGHT);
			// Wingtip finger spar
			box(vc, ms.peek(), side * 0.21f, -0.010f, -0.16f, side * 0.25f, 0.012f, 0.02f, dark, light);
			ms.pop();
		}

		// Undulating 4-segment tail with glowing spade spearhead tip
		for (int i = 0; i < 4; i++) {
			float sway = (float) Math.sin(t * 4.2f - i * 0.85f) * 0.045f * (i + 1);
			float z0 = -0.19f - i * 0.105f;
			float sz = 0.060f - i * 0.011f;
			box(vc, ms.peek(), sway - sz, 0.24f - sz * 0.5f, z0 - 0.105f, sway + sz, 0.24f + sz, z0, i == 3 ? glow : dark, i == 3 ? FULL_BRIGHT : light);
			if (i < 3) {
				box(vc, ms.peek(), sway - 0.014f, 0.24f + sz, z0 - 0.075f, sway + 0.014f, 0.24f + sz + 0.032f, z0 - 0.025f, ridge, FULL_BRIGHT);
			} else {
				// Spade tip
				box(vc, ms.peek(), sway - 0.055f, 0.225f, z0 - 0.145f, sway + 0.055f, 0.255f, z0 - 0.075f, ridge, FULL_BRIGHT);
			}
		}
	}

	// =========================================================================
	// 2. COSMIC CAT (Upgraded) — Fluffy kitten with blinking eyes, whiskers, bell & plush tail
	// =========================================================================
	private static void drawCosmicCat(VertexConsumer vc, MatrixStack ms, float t, float walk, float speed, int light) {
		int fur = 0xFF1E243B;
		int furLight = 0xFF303A5C;
		int belly = 0xFFE8F0FF;
		int accent = 0xFF66DCFF;
		int nose = 0xFFFF9EC8;
		float breathe = (float) Math.sin(t * 2.6f) * 0.008f * (1f - speed * 0.7f);
		boolean blink = (t % 4.6f) > 4.46f;

		// Soft plush body, chest fluff, cosmic back stripe & star-bell collar
		box(vc, ms.peek(), -0.115f, 0.16f + breathe, -0.185f, 0.115f, 0.345f + breathe, 0.165f, fur, light);
		box(vc, ms.peek(), -0.090f, 0.148f + breathe, -0.145f, 0.090f, 0.172f + breathe, 0.175f, belly, light);
		box(vc, ms.peek(), -0.072f, 0.175f + breathe, 0.145f, 0.072f, 0.265f + breathe, 0.185f, belly, light); // chest tuft
		box(vc, ms.peek(), -0.045f, 0.345f + breathe, -0.14f, 0.045f, 0.358f + breathe, 0.10f, furLight, light);
		// Collar + glowing golden star charm
		box(vc, ms.peek(), -0.120f, 0.215f + breathe, 0.115f, 0.120f, 0.268f + breathe, 0.176f, accent, FULL_BRIGHT);
		box(vc, ms.peek(), -0.028f, 0.182f + breathe, 0.174f, 0.028f, 0.232f + breathe, 0.196f, 0xFFFFE67A, FULL_BRIGHT);

		// Expressive head + fluffy cheeks + whiskers + blinking eyes with specular glints
		float earTwitch = (Math.sin(t * 1.7f) > 0.92f) ? 0.28f : 0f;
		float headLook = (float) Math.sin(t * 1.05f) * 0.18f * (1f - speed);
		float headBob = (float) Math.cos(walk * 2f) * 0.035f * speed;
		ms.push();
		ms.translate(0, 0.345f + breathe, 0.175f);
		ms.multiply(new Quaternionf().rotateY(headLook).rotateX(headBob));
		box(vc, ms.peek(), -0.108f, -0.072f, -0.025f, 0.108f, 0.115f, 0.172f, fur, light);
		// Fluffy cheeks & forehead star marking
		box(vc, ms.peek(), -0.122f, -0.062f, 0.06f, 0.122f, 0.012f, 0.155f, furLight, light);
		box(vc, ms.peek(), -0.018f, 0.068f, 0.171f, 0.018f, 0.102f, 0.178f, accent, FULL_BRIGHT);
		box(vc, ms.peek(), -0.052f, -0.058f, 0.172f, 0.052f, 0.008f, 0.215f, belly, light);
		box(vc, ms.peek(), -0.022f, -0.016f, 0.214f, 0.022f, 0.010f, 0.228f, nose, light);
		// Cute whiskers
		for (int side : new int[]{-1, 1}) {
			box(vc, ms.peek(), side * 0.055f, -0.022f, 0.195f, side * 0.145f, -0.012f, 0.205f, belly, light);
			box(vc, ms.peek(), side * 0.055f, -0.044f, 0.195f, side * 0.138f, -0.034f, 0.205f, belly, light);
		}
		// Blinking big expressive cosmic eyes with white highlight
		if (!blink) {
			for (int side : new int[]{-1, 1}) {
				float ex1 = side < 0 ? -0.088f : 0.034f;
				float ex2 = side < 0 ? -0.034f : 0.088f;
				box(vc, ms.peek(), ex1, 0.012f, 0.172f, ex2, 0.068f, 0.181f, accent, FULL_BRIGHT);
				box(vc, ms.peek(), (ex1 + ex2) * 0.5f - 0.012f, 0.018f, 0.180f, (ex1 + ex2) * 0.5f + 0.012f, 0.056f, 0.185f, 0xFF0A1428, light);
				box(vc, ms.peek(), ex1 + 0.006f, 0.048f, 0.183f, ex1 + 0.022f, 0.064f, 0.188f, 0xFFFFFFFF, FULL_BRIGHT);
			}
		} else {
			box(vc, ms.peek(), -0.086f, 0.030f, 0.174f, -0.034f, 0.040f, 0.182f, 0xFF0D1426, light);
			box(vc, ms.peek(), 0.034f, 0.030f, 0.174f, 0.086f, 0.040f, 0.182f, 0xFF0D1426, light);
		}
		// Sculpted pointed ears (left twitches!)
		for (int side : new int[]{-1, 1}) {
			ms.push();
			ms.translate(side * 0.066f, 0.115f, 0.05f);
			if (side < 0) ms.multiply(new Quaternionf().rotateZ(earTwitch));
			box(vc, ms.peek(), -0.038f, 0, -0.028f, 0.038f, 0.065f, 0.028f, fur, light);
			box(vc, ms.peek(), -0.024f, 0.062f, -0.020f, 0.024f, 0.096f, 0.020f, furLight, light);
			box(vc, ms.peek(), -0.022f, 0.008f, 0.027f, 0.022f, 0.058f, 0.034f, nose, light);
			ms.pop();
		}
		ms.pop();

		// 4 smoothly articulated legs with cute white socks
		float[] legPhases = {0f, (float) Math.PI, (float) Math.PI + 0.35f, 0.35f};
		float[][] legPos = {{-0.074f, 0.105f}, {0.074f, 0.105f}, {-0.074f, -0.125f}, {0.074f, -0.125f}};
		for (int i = 0; i < 4; i++) {
			float ph = walk + legPhases[i];
			float swing = (float) Math.sin(ph) * 0.52f * speed;
			float lift = (float) Math.max(0.0, Math.cos(ph)) * 0.028f * speed;
			ms.push();
			ms.translate(legPos[i][0], 0.17f + lift, legPos[i][1]);
			ms.multiply(new Quaternionf().rotateX(swing));
			box(vc, ms.peek(), -0.032f, -0.17f, -0.032f, 0.032f, 0.0f, 0.032f, fur, light);
			box(vc, ms.peek(), -0.035f, -0.172f, -0.036f, 0.035f, -0.125f, 0.038f, belly, light);
			ms.pop();
		}

		// Plush 3-segment curved wagging tail with glowing cosmic tip
		ms.push();
		ms.translate(0, 0.285f + breathe, -0.185f);
		float wag = (float) Math.sin(t * 3.0f) * (0.34f + speed * 0.14f);
		ms.multiply(new Quaternionf().rotateY(wag).rotateX(-0.55f + speed * 0.12f));
		box(vc, ms.peek(), -0.028f, 0, -0.13f, 0.028f, 0.054f, 0, fur, light);
		ms.translate(0, 0.024f, -0.13f);
		ms.multiply(new Quaternionf().rotateY(wag * 0.6f).rotateX(-0.24f));
		box(vc, ms.peek(), -0.026f, -0.022f, -0.11f, 0.026f, 0.032f, 0.01f, furLight, light);
		ms.translate(0, 0.005f, -0.11f);
		ms.multiply(new Quaternionf().rotateY(wag * 0.5f).rotateX(-0.18f));
		box(vc, ms.peek(), -0.030f, -0.026f, -0.085f, 0.030f, 0.034f, 0.01f, accent, FULL_BRIGHT);
		ms.pop();
	}

	// =========================================================================
	// 3. ORBITAL DRONE (Upgraded) — Armored quad-rotor sci-fi sentinel with holo-ring
	// =========================================================================
	private static void drawOrbitalDrone(VertexConsumer solid, VertexConsumer trans, MatrixStack ms, float t, int light) {
		int shell = 0xFF182034;
		int plate = 0xFF324468;
		int trim = 0xFF5472A8;
		int glow = 0xFF4CF2FF;

		// Chamfered armored chassis & top radar dome
		box(solid, ms.peek(), -0.145f, 0.19f, -0.15f, 0.145f, 0.35f, 0.15f, shell, light);
		box(solid, ms.peek(), -0.12f, 0.35f, -0.12f, 0.12f, 0.395f, 0.12f, plate, light);
		box(solid, ms.peek(), -0.155f, 0.25f, -0.09f, 0.155f, 0.30f, 0.09f, trim, light);
		// Blinking telemetry antenna
		box(solid, ms.peek(), 0.06f, 0.395f, -0.05f, 0.078f, 0.495f, -0.032f, plate, light);
		boolean ping = Math.sin(t * 5.2f) > 0.2f;
		box(solid, ms.peek(), 0.052f, 0.495f, -0.058f, 0.086f, 0.525f, -0.024f, ping ? 0xFFFF5A78 : 0xFF551A28, FULL_BRIGHT);

		// Wide armored visor + sweeping KITT-style scanner eye
		box(solid, ms.peek(), -0.115f, 0.235f, 0.15f, 0.115f, 0.315f, 0.168f, 0xFF070E1A, light);
		float scan = (float) Math.sin(t * 3.1f) * 0.065f;
		box(solid, ms.peek(), scan - 0.032f, 0.252f, 0.166f, scan + 0.032f, 0.298f, 0.180f, glow, FULL_BRIGHT);
		box(solid, ms.peek(), scan - 0.014f, 0.264f, 0.178f, scan + 0.014f, 0.286f, 0.186f, 0xFFFFFFFF, FULL_BRIGHT);

		// Bottom ion thruster + translucent holographic projection ring
		box(solid, ms.peek(), -0.065f, 0.155f, -0.065f, 0.065f, 0.19f, 0.065f, glow, FULL_BRIGHT);
		ms.push();
		ms.translate(0, 0.11f, 0);
		ms.multiply(new Quaternionf().rotateY(t * 2.4f));
		box(trans, ms.peek(), -0.14f, -0.008f, -0.14f, 0.14f, 0.008f, -0.115f, 0x904CF2FF, FULL_BRIGHT);
		box(trans, ms.peek(), -0.14f, -0.008f, 0.115f, 0.14f, 0.008f, 0.14f, 0x904CF2FF, FULL_BRIGHT);
		box(trans, ms.peek(), -0.14f, -0.008f, -0.115f, -0.115f, 0.008f, 0.115f, 0x904CF2FF, FULL_BRIGHT);
		box(trans, ms.peek(), 0.115f, -0.008f, -0.115f, 0.14f, 0.008f, 0.115f, 0x904CF2FF, FULL_BRIGHT);
		ms.pop();

		// 4 diagonal quad-rotor arms with glowing shrouded spinning turbines!
		float[][] arms = {{-1, 1}, {1, 1}, {-1, -1}, {1, -1}};
		for (int i = 0; i < 4; i++) {
			float sx = arms[i][0], sz = arms[i][1];
			float rx = sx * 0.23f, rz = sz * 0.21f;
			box(solid, ms.peek(), Math.min(sx * 0.11f, rx), 0.265f, Math.min(sz * 0.11f, rz),
				Math.max(sx * 0.11f, rx), 0.292f, Math.max(sz * 0.11f, rz), plate, light);
			box(solid, ms.peek(), rx - 0.025f, 0.285f, rz - 0.025f, rx + 0.025f, 0.32f, rz + 0.025f, shell, light);
			ms.push();
			ms.translate(rx, 0.325f, rz);
			ms.multiply(new Quaternionf().rotateY(t * 16f * (i % 2 == 0 ? 1 : -1)));
			box(trans, ms.peek(), -0.088f, -0.007f, -0.014f, 0.088f, 0.007f, 0.014f, 0xC89CEEFF, FULL_BRIGHT);
			box(trans, ms.peek(), -0.014f, -0.007f, -0.088f, 0.014f, 0.007f, 0.088f, 0xC89CEEFF, FULL_BRIGHT);
			ms.pop();
		}
	}

	// =========================================================================
	// 4. LUMINOUS FAIRY (Upgraded) — Starlight spirit with flowing hair, wand & veined wings
	// =========================================================================
	private static void drawLuminousFairy(VertexConsumer solid, VertexConsumer trans, MatrixStack ms, float t, int light) {
		int skin = 0xFFFFF2FA;
		int hair = 0xFFFFB2EA;
		int robe = 0xFF8CE8FF;
		int robeDeep = 0xFF5CB8FF;
		int wing1 = 0xB8FFC4F4;
		int wing2 = 0xA88CF4FF;
		int halo = 0xFFFFE878;
		float flap = (float) Math.sin(t * 11.4f) * 0.62f;

		// Head + flowing hair locks + expressive sparkling eyes
		box(solid, ms.peek(), -0.088f, 0.33f, -0.088f, 0.088f, 0.495f, 0.088f, skin, FULL_BRIGHT);
		box(solid, ms.peek(), -0.096f, 0.43f, -0.096f, 0.096f, 0.505f, 0.094f, hair, FULL_BRIGHT); // hair crown
		box(solid, ms.peek(), -0.095f, 0.29f, -0.096f, 0.095f, 0.45f, -0.045f, hair, FULL_BRIGHT); // back hair flow
		box(solid, ms.peek(), -0.060f, 0.375f, 0.088f, -0.025f, 0.422f, 0.097f, 0xFF28346A, light);
		box(solid, ms.peek(), 0.025f, 0.375f, 0.088f, 0.060f, 0.422f, 0.097f, 0xFF28346A, light);
		box(solid, ms.peek(), -0.056f, 0.402f, 0.095f, -0.040f, 0.418f, 0.100f, 0xFFFFFFFF, FULL_BRIGHT);
		box(solid, ms.peek(), 0.028f, 0.402f, 0.095f, 0.044f, 0.418f, 0.100f, 0xFFFFFFFF, FULL_BRIGHT);

		// Layered starlight dress & tiny arms holding a glowing star wand!
		box(solid, ms.peek(), -0.062f, 0.21f, -0.052f, 0.062f, 0.33f, 0.052f, robe, FULL_BRIGHT);
		box(solid, ms.peek(), -0.082f, 0.14f, -0.068f, 0.082f, 0.215f, 0.068f, robeDeep, FULL_BRIGHT);
		box(solid, ms.peek(), 0.062f, 0.24f, -0.015f, 0.115f, 0.305f, 0.035f, skin, FULL_BRIGHT);
		box(solid, ms.peek(), 0.105f, 0.26f, 0.02f, 0.125f, 0.39f, 0.04f, halo, FULL_BRIGHT);
		box(solid, ms.peek(), 0.088f, 0.385f, 0.002f, 0.142f, 0.438f, 0.058f, 0xFFFFFFFF, FULL_BRIGHT);

		// Tilted rotating golden halo
		float hy = 0.555f + (float) Math.sin(t * 3.5f) * 0.02f;
		ms.push();
		ms.translate(0, hy, 0);
		ms.multiply(new Quaternionf().rotateY(t * 1.4f).rotateX(0.14f));
		box(solid, ms.peek(), -0.088f, 0, -0.088f, 0.088f, 0.022f, -0.062f, halo, FULL_BRIGHT);
		box(solid, ms.peek(), -0.088f, 0, 0.062f, 0.088f, 0.022f, 0.088f, halo, FULL_BRIGHT);
		box(solid, ms.peek(), -0.088f, 0, -0.062f, -0.062f, 0.022f, 0.062f, halo, FULL_BRIGHT);
		box(solid, ms.peek(), 0.062f, 0, -0.062f, 0.088f, 0.022f, 0.062f, halo, FULL_BRIGHT);
		ms.pop();

		// 4 iridescent layered butterfly wings
		for (int side : new int[]{-1, 1}) {
			ms.push();
			ms.translate(side * 0.062f, 0.295f, -0.055f);
			ms.multiply(new Quaternionf().rotateY(side * (-0.48f + flap)));
			box(trans, ms.peek(), 0, -0.01f, -0.008f, side * 0.25f, 0.15f, 0.008f, wing1, FULL_BRIGHT);
			box(trans, ms.peek(), side * 0.16f, 0.06f, -0.009f, side * 0.28f, 0.18f, 0.009f, 0xCCFFFFFF, FULL_BRIGHT);
			box(trans, ms.peek(), 0, -0.13f, -0.008f, side * 0.17f, -0.01f, 0.008f, wing2, FULL_BRIGHT);
			ms.pop();
		}
	}

	// =========================================================================
	// 5. ASTRAL FOX (Upgraded) — Plush scarf-fluffed fox with blinking eyes & 3-segment tail
	// =========================================================================
	private static void drawAstralFox(VertexConsumer vc, MatrixStack ms, float t, float walk, float speed, int light) {
		int fur = 0xFFE67C38;
		int furDeep = 0xFFC25B22;
		int cream = 0xFFFFF5E8;
		int dark = 0xFF24182C;
		int starTip = 0xFF8CEAFF;
		float breathe = (float) Math.sin(t * 2.4f) * 0.008f * (1f - speed * 0.7f);
		boolean blink = (t % 5.1f) > 4.96f;

		// Body + plush chest mane + back coat shading
		box(vc, ms.peek(), -0.112f, 0.15f + breathe, -0.205f, 0.112f, 0.325f + breathe, 0.165f, fur, light);
		box(vc, ms.peek(), -0.092f, 0.32f + breathe, -0.16f, 0.092f, 0.338f + breathe, 0.12f, furDeep, light);
		box(vc, ms.peek(), -0.092f, 0.138f + breathe, -0.15f, 0.092f, 0.165f + breathe, 0.178f, cream, light);
		box(vc, ms.peek(), -0.122f, 0.185f + breathe, 0.11f, 0.122f, 0.295f + breathe, 0.185f, cream, light); // fluffy neck ruff
		box(vc, ms.peek(), -0.025f, 0.165f + breathe, 0.184f, 0.025f, 0.215f + breathe, 0.202f, starTip, FULL_BRIGHT); // astral pendant

		// Head + fluffy cheeks + expressive blinking eyes + twitching pointed ears
		float headBob = (float) Math.cos(walk * 2f) * 0.03f * speed;
		ms.push();
		ms.translate(0, 0.305f + breathe, 0.175f);
		ms.multiply(new Quaternionf().rotateY((float) Math.sin(t * 1.25f) * 0.18f * (1f - speed)).rotateX(headBob));
		box(vc, ms.peek(), -0.112f, -0.072f, -0.025f, 0.112f, 0.105f, 0.165f, fur, light);
		box(vc, ms.peek(), -0.126f, -0.072f, 0.055f, 0.126f, -0.005f, 0.166f, cream, light);
		box(vc, ms.peek(), -0.050f, -0.068f, 0.165f, 0.050f, 0.012f, 0.248f, cream, light);
		box(vc, ms.peek(), -0.036f, 0.002f, 0.165f, 0.036f, 0.024f, 0.238f, fur, light);
		box(vc, ms.peek(), -0.025f, -0.015f, 0.246f, 0.025f, 0.016f, 0.265f, dark, light);
		if (!blink) {
			for (int side : new int[]{-1, 1}) {
				float ex1 = side < 0 ? -0.090f : 0.044f;
				float ex2 = side < 0 ? -0.044f : 0.090f;
				box(vc, ms.peek(), ex1, 0.008f, 0.165f, ex2, 0.056f, 0.174f, starTip, FULL_BRIGHT);
				box(vc, ms.peek(), ex1 + 0.008f, 0.036f, 0.173f, ex1 + 0.024f, 0.052f, 0.178f, 0xFFFFFFFF, FULL_BRIGHT);
			}
		} else {
			box(vc, ms.peek(), -0.088f, 0.025f, 0.167f, -0.044f, 0.035f, 0.175f, dark, light);
			box(vc, ms.peek(), 0.044f, 0.025f, 0.167f, 0.088f, 0.035f, 0.175f, dark, light);
		}
		for (int side : new int[]{-1, 1}) {
			box(vc, ms.peek(), side * 0.036f, 0.105f, 0.03f, side * 0.106f, 0.185f, 0.085f, fur, light);
			box(vc, ms.peek(), side * 0.044f, 0.182f, 0.036f, side * 0.096f, 0.215f, 0.078f, dark, light);
			box(vc, ms.peek(), side * 0.048f, 0.112f, 0.084f, side * 0.090f, 0.170f, 0.090f, cream, light);
		}
		ms.pop();

		// 4 agile legs with dark stockings & white tips
		float[] legPhases = {0f, (float) Math.PI, (float) Math.PI + 0.38f, 0.38f};
		float[][] legPos = {{-0.074f, 0.105f}, {0.074f, 0.105f}, {-0.074f, -0.138f}, {0.074f, -0.138f}};
		for (int i = 0; i < 4; i++) {
			float ph = walk + legPhases[i];
			float swing = (float) Math.sin(ph) * 0.54f * speed;
			float lift = (float) Math.max(0.0, Math.cos(ph)) * 0.03f * speed;
			ms.push();
			ms.translate(legPos[i][0], 0.16f + lift, legPos[i][1]);
			ms.multiply(new Quaternionf().rotateX(swing));
			box(vc, ms.peek(), -0.032f, -0.16f, -0.032f, 0.032f, 0.0f, 0.032f, fur, light);
			box(vc, ms.peek(), -0.034f, -0.162f, -0.034f, 0.034f, -0.105f, 0.034f, dark, light);
			box(vc, ms.peek(), -0.035f, -0.163f, -0.036f, 0.035f, -0.142f, 0.038f, cream, light);
			ms.pop();
		}

		// Ultra-plush 3-segment wagging fox tail with glowing star tip
		ms.push();
		ms.translate(0, 0.235f + breathe, -0.205f);
		float wag = (float) Math.sin(t * 3.8f) * (0.36f + speed * 0.16f);
		ms.multiply(new Quaternionf().rotateY(wag).rotateX(0.14f - speed * 0.10f));
		box(vc, ms.peek(), -0.068f, -0.058f, -0.19f, 0.068f, 0.068f, 0.0f, fur, light);
		ms.translate(0, 0.005f, -0.19f);
		ms.multiply(new Quaternionf().rotateY(wag * 0.55f));
		box(vc, ms.peek(), -0.062f, -0.052f, -0.14f, 0.062f, 0.062f, 0.01f, cream, light);
		ms.translate(0, 0.004f, -0.14f);
		ms.multiply(new Quaternionf().rotateY(wag * 0.50f));
		box(vc, ms.peek(), -0.042f, -0.036f, -0.095f, 0.042f, 0.042f, 0.01f, starTip, FULL_BRIGHT);
		ms.pop();
	}

	// =========================================================================
	// 6. MINI ME — Adorable miniature player wearing YOUR OWN Minecraft skin (with 2nd layers!)
	// =========================================================================
	private static void drawMiniMe(WorldRenderContext ctx, AbstractClientPlayerEntity player, MatrixStack ms, float t, float walk, float speed, int light) {
		var skin = player.getSkin();
		Identifier texId = skin.body().texturePath();
		boolean slim = skin.model() == PlayerSkinType.SLIM;

		VertexConsumer base = ctx.consumers().getBuffer(RenderLayers.entityCutoutNoCull(texId));
		VertexConsumer over = ctx.consumers().getBuffer(RenderLayers.entityTranslucent(texId));

		// Unit pixel size (~0.42x real player height, with slightly adorable 1.12x chibi head!)
		float u = 0.0255f;
		float armW = slim ? 3f * u : 4f * u;
		float armUvW = slim ? 3f : 4f;
		float legSwing = (float) Math.sin(walk) * 0.68f * speed;
		float armSwing = -legSwing * 0.85f;
		float idleArm = (float) Math.sin(t * 2.1f) * 0.06f;
		float headYaw = (float) Math.sin(t * 1.15f) * 0.22f * (1f - speed * 0.7f);
		float headPitch = (float) Math.sin(t * 1.7f) * 0.06f;

		// Check if local player is doing a Starfall Emote — Mini Me happily mirrors the dance!
		var emotePose = dev.starfall.client.emotes.Emotes.poseFor(player.getUuid(), t);
		float rLegX = legSwing, lLegX = -legSwing, rLegZ = 0f, lLegZ = 0f;
		float rArmX = armSwing, lArmX = -armSwing, rArmZ = 0.06f + idleArm, lArmZ = -0.06f - idleArm;
		float bodyY = 0f, bodyPitch = 0f, bodyYaw = 0f;
		if (emotePose != null) {
			rLegX = emotePose.rLegX; lLegX = emotePose.lLegX; rLegZ = emotePose.rLegZ; lLegZ = emotePose.lLegZ;
			rArmX = emotePose.rArmX; lArmX = emotePose.lArmX; rArmZ = emotePose.rArmZ; lArmZ = emotePose.lArmZ;
			headYaw = emotePose.headY; headPitch = emotePose.headX;
			bodyY = emotePose.bodyY * 0.42f; bodyPitch = emotePose.bodyPitch; bodyYaw = emotePose.bodyYaw;
		}

		ms.push();
		ms.translate(0, bodyY, 0);
		if (bodyYaw != 0f || bodyPitch != 0f) {
			ms.multiply(new Quaternionf().rotateY(bodyYaw).rotateX(bodyPitch));
		}

		// Right Leg (x = -2u, hip at y = 12u)
		ms.push();
		ms.translate(-2f * u, 12f * u, 0);
		ms.multiply(new Quaternionf().rotateX(rLegX).rotateZ(rLegZ));
		skinBox(base, ms.peek(), -2f * u, -12f * u, -2f * u, 4f * u, 12f * u, 4f * u, 0, 16, 4, 12, 4, light);
		skinBox(over, ms.peek(), -2.25f * u, -12.25f * u, -2.25f * u, 4.5f * u, 12.5f * u, 4.5f * u, 0, 32, 4, 12, 4, light);
		ms.pop();

		// Left Leg (x = +2u, hip at y = 12u)
		ms.push();
		ms.translate(2f * u, 12f * u, 0);
		ms.multiply(new Quaternionf().rotateX(lLegX).rotateZ(lLegZ));
		skinBox(base, ms.peek(), -2f * u, -12f * u, -2f * u, 4f * u, 12f * u, 4f * u, 16, 48, 4, 12, 4, light);
		skinBox(over, ms.peek(), -2.25f * u, -12.25f * u, -2.25f * u, 4.5f * u, 12.5f * u, 4.5f * u, 0, 48, 4, 12, 4, light);
		ms.pop();

		// Torso (y = 12u..24u)
		skinBox(base, ms.peek(), -4f * u, 12f * u, -2f * u, 8f * u, 12f * u, 4f * u, 16, 16, 8, 12, 4, light);
		skinBox(over, ms.peek(), -4.25f * u, 11.75f * u, -2.25f * u, 8.5f * u, 12.5f * u, 4.5f * u, 16, 32, 8, 12, 4, light);

		// Right Arm (shoulder at x = -4u - armW/2, y = 22u)
		ms.push();
		ms.translate(-4f * u - armW * 0.5f, 22f * u, 0);
		ms.multiply(new Quaternionf().rotateX(rArmX).rotateZ(rArmZ));
		skinBox(base, ms.peek(), -armW * 0.5f, -10f * u, -2f * u, armW, 12f * u, 4f * u, 40, 16, armUvW, 12, 4, light);
		skinBox(over, ms.peek(), -armW * 0.5f - 0.25f * u, -10.25f * u, -2.25f * u, armW + 0.5f * u, 12.5f * u, 4.5f * u, 40, 32, armUvW, 12, 4, light);
		ms.pop();

		// Left Arm (shoulder at x = +4u + armW/2, y = 22u)
		ms.push();
		ms.translate(4f * u + armW * 0.5f, 22f * u, 0);
		ms.multiply(new Quaternionf().rotateX(lArmX).rotateZ(lArmZ));
		skinBox(base, ms.peek(), -armW * 0.5f, -10f * u, -2f * u, armW, 12f * u, 4f * u, 32, 48, armUvW, 12, 4, light);
		skinBox(over, ms.peek(), -armW * 0.5f - 0.25f * u, -10.25f * u, -2.25f * u, armW + 0.5f * u, 12.5f * u, 4.5f * u, 48, 48, armUvW, 12, 4, light);
		ms.pop();

		// Head (slightly chibi 1.12x scale at y = 24u)
		ms.push();
		ms.translate(0, 24f * u, 0);
		ms.multiply(new Quaternionf().rotateY(headYaw).rotateX(headPitch));
		ms.scale(1.12f, 1.12f, 1.12f);
		skinBox(base, ms.peek(), -4f * u, 0, -4f * u, 8f * u, 8f * u, 8f * u, 0, 0, 8, 8, 8, light);
		skinBox(over, ms.peek(), -4.35f * u, -0.35f * u, -4.35f * u, 8.7f * u, 8.7f * u, 8.7f * u, 32, 0, 8, 8, 8, light);
		ms.pop();

		ms.pop();
	}

	// =========================================================================
	// 7. MINI PULSAR — Spinning neutron star with precessing twin relativistic jets & disk
	// =========================================================================
	private static void drawMiniPulsar(VertexConsumer solid, VertexConsumer trans, MatrixStack ms, float t) {
		float pulse = 1.0f + 0.12f * (float) Math.sin(t * 7.5f);
		ms.push();
		ms.translate(0, 0.34f, 0);

		// Fast-spinning incandescent neutron core
		ms.push();
		ms.multiply(new Quaternionf().rotateY(t * 5.2f).rotateX(t * 2.1f));
		ms.scale(pulse, pulse, pulse);
		box(solid, ms.peek(), -0.072f, -0.072f, -0.072f, 0.072f, 0.072f, 0.072f, 0xFFFFFFFF, FULL_BRIGHT);
		box(trans, ms.peek(), -0.105f, -0.105f, -0.105f, 0.105f, 0.105f, 0.105f, 0xB85EE8FF, FULL_BRIGHT);
		ms.pop();

		// Precessing magnetic axis: twin luminous relativistic polar jets!
		ms.push();
		ms.multiply(new Quaternionf().rotateY(t * 3.8f).rotateZ(0.46f));
		for (int dir : new int[]{-1, 1}) {
			// Inner white-cyan beam + outer plasma cone segments
			box(solid, ms.peek(), -0.018f, dir > 0 ? 0.07f : -0.44f, -0.018f, 0.018f, dir > 0 ? 0.44f : -0.07f, 0.018f, 0xFFE8FFFF, FULL_BRIGHT);
			box(trans, ms.peek(), -0.042f, dir > 0 ? 0.08f : -0.34f, -0.042f, 0.042f, dir > 0 ? 0.34f : -0.08f, 0.042f, 0xA83CE0FF, FULL_BRIGHT);
			box(trans, ms.peek(), -0.068f, dir > 0 ? 0.24f : -0.52f, -0.068f, 0.068f, dir > 0 ? 0.52f : -0.24f, 0.068f, 0x628A55FF, FULL_BRIGHT);
		}
		ms.pop();

		// Tilted multi-band swirling accretion disk
		ms.push();
		ms.multiply(new Quaternionf().rotateX(0.32f).rotateZ(-0.22f).rotateY(t * 2.8f));
		int segs = 16;
		for (int i = 0; i < segs; i++) {
			float a = i * (float) (Math.PI * 2.0 / segs);
			ms.push();
			ms.multiply(new Quaternionf().rotateY(a));
			int innerC = i % 2 == 0 ? 0xD872F4FF : 0xD848B8FF;
			int outerC = i % 2 == 0 ? 0xA88A55FF : 0x90C66BFF;
			box(trans, ms.peek(), 0.145f, -0.012f, -0.036f, 0.215f, 0.012f, 0.036f, innerC, FULL_BRIGHT);
			box(trans, ms.peek(), 0.225f, -0.008f, -0.052f, 0.315f, 0.008f, 0.052f, outerC, FULL_BRIGHT);
			ms.pop();
		}
		ms.pop();

		// 6 fast-orbiting photon energy motes
		for (int i = 0; i < 6; i++) {
			float a = t * 4.5f + i * (float) (Math.PI / 3.0);
			float r = 0.26f + 0.05f * (float) Math.sin(t * 3f + i);
			float px = (float) Math.cos(a) * r, pz = (float) Math.sin(a) * r;
			float py = (float) Math.sin(a * 2f) * 0.09f;
			box(solid, ms.peek(), px - 0.020f, py - 0.020f, pz - 0.020f, px + 0.020f, py + 0.020f, pz + 0.020f,
				i % 2 == 0 ? 0xFFFFFFFF : 0xFF5CEEFF, FULL_BRIGHT);
		}
		ms.pop();
	}

	// =========================================================================
	// 8..13: VANILLA-EXACT MINECRAFT MOB COMPANIONS (using REAL vanilla textures & UVs!)
	// =========================================================================

	private static final Identifier TEX_CREEPER = Identifier.ofVanilla("textures/entity/creeper/creeper.png");
	private static final Identifier TEX_WOLF = Identifier.ofVanilla("textures/entity/wolf/wolf.png");
	private static final Identifier TEX_WOLF_COLLAR = Identifier.ofVanilla("textures/entity/wolf/wolf_collar.png");
	private static final Identifier TEX_ENDERMAN = Identifier.ofVanilla("textures/entity/enderman/enderman.png");
	private static final Identifier TEX_ENDERMAN_EYES = Identifier.ofVanilla("textures/entity/enderman/enderman_eyes.png");
	private static final Identifier TEX_IRON_GOLEM = Identifier.ofVanilla("textures/entity/iron_golem/iron_golem.png");
	private static final Identifier TEX_BEE = Identifier.ofVanilla("textures/entity/bee/bee.png");
	private static final Identifier TEX_AXOLOTL = Identifier.ofVanilla("textures/entity/axolotl/axolotl_lucy.png");

	private static void drawCreeper(WorldRenderContext ctx, MatrixStack ms, float t, float walk, float spd, int light) {
		VertexConsumer q = ctx.consumers().getBuffer(RenderLayers.entityCutoutNoCull(TEX_CREEPER));
		float u = 0.026f; // exact Minecraft Creeper proportions (64x32 texture)
		float legSwing = (float) Math.sin(walk) * 0.65f * spd;
		// 4 legs (4x6x4, UV 0,16)
		for (int sx = -1; sx <= 1; sx += 2) {
			for (int sz = -1; sz <= 1; sz += 2) {
				ms.push();
				ms.translate(sx * 2f * u, 6f * u, sz * 4f * u);
				ms.multiply(new Quaternionf().rotateX((sx * sz > 0 ? legSwing : -legSwing)));
				texBox(q, ms.peek(), -2f * u, -6f * u, -2f * u, 4f * u, 6f * u, 4f * u, 64f, 32f, 0, 16, 4, 6, 4, light);
				ms.pop();
			}
		}
		// Torso (8x12x4, UV 16,16)
		texBox(q, ms.peek(), -4f * u, 6f * u, -2f * u, 8f * u, 12f * u, 4f * u, 64f, 32f, 16, 16, 8, 12, 4, light);
		// Head (8x8x8, UV 0,0)
		ms.push();
		ms.translate(0f, 18f * u, 0f);
		ms.multiply(new Quaternionf().rotateY((float) Math.sin(t * 1.3f) * 0.18f));
		texBox(q, ms.peek(), -4f * u, 0f, -4f * u, 8f * u, 8f * u, 8f * u, 64f, 32f, 0, 0, 8, 8, 8, light);
		ms.pop();
	}

	private static void drawWolf(WorldRenderContext ctx, MatrixStack ms, float t, float walk, float spd, int light) {
		VertexConsumer q = ctx.consumers().getBuffer(RenderLayers.entityCutoutNoCull(TEX_WOLF));
		float u = 0.028f; // exact Minecraft Wolf proportions (64x32 texture)
		float legSwing = (float) Math.sin(walk) * 0.68f * spd;
		// 4 legs (2x8x2, UV 0,18)
		float[] lx = {-2f, 2f, -2f, 2f};
		float[] lz = {-6f, -6f, 4f, 4f};
		for (int i = 0; i < 4; i++) {
			ms.push();
			ms.translate(lx[i] * u, 8f * u, lz[i] * u);
			ms.multiply(new Quaternionf().rotateX((i == 0 || i == 3 ? legSwing : -legSwing)));
			texBox(q, ms.peek(), -1f * u, -8f * u, -1f * u, 2f * u, 8f * u, 2f * u, 64f, 32f, 0, 18, 2, 8, 2, light);
			ms.pop();
		}
		// Back body (6x9x6 rotated 90deg along Z, UV 18,14)
		ms.push();
		ms.translate(0f, 10f * u, -2f * u);
		ms.multiply(new Quaternionf().rotateX((float) (Math.PI * 0.5)));
		texBox(q, ms.peek(), -3f * u, -4.5f * u, -3f * u, 6f * u, 9f * u, 6f * u, 64f, 32f, 18, 14, 6, 9, 6, light);
		ms.pop();
		// Upper mane (8x6x7 rotated 90deg along Z, UV 21,0)
		ms.push();
		ms.translate(0f, 10f * u, 4.5f * u);
		ms.multiply(new Quaternionf().rotateX((float) (Math.PI * 0.5)));
		texBox(q, ms.peek(), -4f * u, -3f * u, -3.5f * u, 8f * u, 6f * u, 7f * u, 64f, 32f, 21, 0, 8, 6, 7, light);
		ms.pop();
		// Red tamed collar overlay!
		VertexConsumer colVc = ctx.consumers().getBuffer(RenderLayers.entityTranslucent(TEX_WOLF_COLLAR));
		ms.push();
		ms.translate(0f, 10f * u, 4.5f * u);
		ms.multiply(new Quaternionf().rotateX((float) (Math.PI * 0.5)));
		texBoxColor(colVc, ms.peek(), -4.12f * u, -3.12f * u, -3.62f * u, 8.24f * u, 6.24f * u, 7.24f * u, 64f, 32f, 21, 0, 8, 6, 7, 0xFFE63939, light);
		ms.pop();
		// Wagging tail (2x8x2, UV 9,18) — points backwards (-Z) away from the body!
		ms.push();
		ms.translate(0f, 11f * u, -6.5f * u);
		ms.multiply(new Quaternionf().rotateX(1.12f).rotateZ((float) Math.sin(t * 7.2f) * 0.42f));
		texBox(q, ms.peek(), -1f * u, -8f * u, -1f * u, 2f * u, 8f * u, 2f * u, 64f, 32f, 9, 18, 2, 8, 2, light);
		ms.pop();
		// Head (6x6x4, UV 0,0) + snout (3x3x4, UV 0,10) + ears (2x2x1, UV 16,14)
		ms.push();
		ms.translate(0f, 10.5f * u, 8f * u);
		ms.multiply(new Quaternionf().rotateZ((float) Math.sin(t * 1.5f) * 0.14f));
		texBox(q, ms.peek(), -3f * u, -3f * u, -1f * u, 6f * u, 6f * u, 4f * u, 64f, 32f, 0, 0, 6, 6, 4, light);
		texBox(q, ms.peek(), -1.5f * u, -3f * u, 3f * u, 3f * u, 3f * u, 4f * u, 64f, 32f, 0, 10, 3, 3, 4, light);
		texBox(q, ms.peek(), -3f * u, 3f * u, 0f, 2f * u, 2f * u, 1f * u, 64f, 32f, 16, 14, 2, 2, 1, light);
		texBox(q, ms.peek(), 1f * u, 3f * u, 0f, 2f * u, 2f * u, 1f * u, 64f, 32f, 16, 14, 2, 2, 1, light);
		ms.pop();
	}

	private static void drawEnderman(WorldRenderContext ctx, MatrixStack ms, float t, float walk, float spd, int light) {
		VertexConsumer q = ctx.consumers().getBuffer(RenderLayers.entityCutoutNoCull(TEX_ENDERMAN));
		VertexConsumer eyes = ctx.consumers().getBuffer(RenderLayers.entityTranslucent(TEX_ENDERMAN_EYES));
		float u = 0.0175f; // exact tall Minecraft Enderman proportions (64x32 texture)
		float legSwing = (float) Math.sin(walk) * 0.55f * spd;
		// Long legs (2x30x2, UV 56,0)
		for (int s = -1; s <= 1; s += 2) {
			ms.push();
			ms.translate(s * 2f * u, 30f * u, 0f);
			ms.multiply(new Quaternionf().rotateX(s * legSwing));
			texBox(q, ms.peek(), -1f * u, -30f * u, -1f * u, 2f * u, 30f * u, 2f * u, 64f, 32f, 56, 0, 2, 30, 2, light);
			ms.pop();
		}
		// Torso (8x12x4, UV 32,16)
		texBox(q, ms.peek(), -4f * u, 30f * u, -2f * u, 8f * u, 12f * u, 4f * u, 64f, 32f, 32, 16, 8, 12, 4, light);
		// Long arms (2x30x2, UV 56,0)
		for (int s = -1; s <= 1; s += 2) {
			ms.push();
			ms.translate(s * 5f * u, 40f * u, 0f);
			ms.multiply(new Quaternionf().rotateX(-s * legSwing * 0.7f));
			texBox(q, ms.peek(), -1f * u, -28f * u, -1f * u, 2f * u, 30f * u, 2f * u, 64f, 32f, 56, 0, 2, 30, 2, light);
			ms.pop();
		}
		// Head (8x8x8, UV 0,0) + glowing vanilla Enderman eyes overlay!
		ms.push();
		ms.translate(0f, 42f * u, 0f);
		ms.multiply(new Quaternionf().rotateY((float) Math.sin(t * 1.2f) * 0.16f));
		texBox(q, ms.peek(), -4f * u, 0f, -4f * u, 8f * u, 8f * u, 8f * u, 64f, 32f, 0, 0, 8, 8, 8, light);
		texBox(eyes, ms.peek(), -4.08f * u, -0.08f * u, -4.08f * u, 8.16f * u, 8.16f * u, 8.16f * u, 64f, 32f, 0, 0, 8, 8, 8, FULL_BRIGHT);
		ms.pop();
	}

	private static void drawIronGolem(WorldRenderContext ctx, MatrixStack ms, float t, float walk, float spd, int light) {
		VertexConsumer q = ctx.consumers().getBuffer(RenderLayers.entityCutoutNoCull(TEX_IRON_GOLEM));
		float u = 0.0185f; // exact Minecraft Iron Golem proportions (128x128 texture)
		float legSwing = (float) Math.sin(walk) * 0.48f * spd;
		// Left & Right legs (6x16x5, UV 37,0 and 60,0)
		ms.push();
		ms.translate(-4.5f * u, 16f * u, 0f);
		ms.multiply(new Quaternionf().rotateX(legSwing));
		texBox(q, ms.peek(), -3f * u, -16f * u, -2.5f * u, 6f * u, 16f * u, 5f * u, 128f, 128f, 37, 0, 6, 16, 5, light);
		ms.pop();
		ms.push();
		ms.translate(4.5f * u, 16f * u, 0f);
		ms.multiply(new Quaternionf().rotateX(-legSwing));
		texBox(q, ms.peek(), -3f * u, -16f * u, -2.5f * u, 6f * u, 16f * u, 5f * u, 128f, 128f, 60, 0, 6, 16, 5, light);
		ms.pop();
		// Waist (9x5x6, UV 0,70) + Massive Chest with vines (18x12x11, UV 0,40)
		texBox(q, ms.peek(), -4.5f * u, 16f * u, -3f * u, 9f * u, 5f * u, 6f * u, 128f, 128f, 0, 70, 9, 5, 6, light);
		texBox(q, ms.peek(), -9f * u, 21f * u, -5.5f * u, 18f * u, 12f * u, 11f * u, 128f, 128f, 0, 40, 18, 12, 11, light);
		// Long Iron Arms (4x30x6, UV 60,21 & 60,58)
		ms.push();
		ms.translate(-11f * u, 31f * u, 0f);
		ms.multiply(new Quaternionf().rotateX(-legSwing * 0.7f));
		texBox(q, ms.peek(), -2f * u, -28f * u, -3f * u, 4f * u, 30f * u, 6f * u, 128f, 128f, 60, 21, 4, 30, 6, light);
		ms.pop();
		ms.push();
		ms.translate(11f * u, 31f * u, 0f);
		ms.multiply(new Quaternionf().rotateX(legSwing * 0.7f));
		texBox(q, ms.peek(), -2f * u, -28f * u, -3f * u, 4f * u, 30f * u, 6f * u, 128f, 128f, 60, 58, 4, 30, 6, light);
		ms.pop();
		// Head (8x10x8, UV 0,0) + Nose (2x4x2, UV 24,0)
		ms.push();
		ms.translate(0f, 33f * u, 2f * u);
		ms.multiply(new Quaternionf().rotateY((float) Math.sin(t * 1.1f) * 0.14f));
		texBox(q, ms.peek(), -4f * u, 0f, -4f * u, 8f * u, 10f * u, 8f * u, 128f, 128f, 0, 0, 8, 10, 8, light);
		texBox(q, ms.peek(), -1f * u, -2f * u, 4f * u, 2f * u, 4f * u, 2f * u, 128f, 128f, 24, 0, 2, 4, 2, light);
		ms.pop();
	}

	private static void drawBee(WorldRenderContext ctx, MatrixStack ms, float t, int light) {
		VertexConsumer q = ctx.consumers().getBuffer(RenderLayers.entityCutoutNoCull(TEX_BEE));
		VertexConsumer tr = ctx.consumers().getBuffer(RenderLayers.entityTranslucent(TEX_BEE));
		float u = 0.032f; // exact Minecraft Bee proportions (64x64 texture)
		// Body (7x7x10, UV 0,0)
		texBox(q, ms.peek(), -3.5f * u, -3.5f * u, -5f * u, 7f * u, 7f * u, 10f * u, 64f, 64f, 0, 0, 7, 7, 10, light);
		// Antennae (1x2x3, UV 2,0 & 2,3)
		texBox(q, ms.peek(), -2.5f * u, 1.5f * u, 5f * u, 1f * u, 2f * u, 3f * u, 64f, 64f, 2, 0, 1, 2, 3, light);
		texBox(q, ms.peek(), 1.5f * u, 1.5f * u, 5f * u, 1f * u, 2f * u, 3f * u, 64f, 64f, 2, 3, 1, 2, 3, light);
		// 3 pairs of little legs under body
		for (int i = -1; i <= 1; i++) {
			texBox(q, ms.peek(), -2.5f * u, -5.5f * u, (i * 2.5f) * u, 5f * u, 2f * u, 0.5f * u, 64f, 64f, 26, 1 + (i + 1) * 2, 5, 2, 1, light);
		}
		// Translucent flapping vanilla Bee wings!
		float flap = (float) Math.sin(t * 34f) * 0.62f;
		ms.push();
		ms.translate(-1.5f * u, 3.6f * u, 1.5f * u);
		ms.multiply(new Quaternionf().rotateZ(-(0.20f + flap)));
		texBox(tr, ms.peek(), -9f * u, 0f, -3f * u, 9f * u, 0.2f * u, 6f * u, 64f, 64f, 0, 18, 9, 0.2f, 6, light);
		ms.pop();
		ms.push();
		ms.translate(1.5f * u, 3.6f * u, 1.5f * u);
		ms.multiply(new Quaternionf().rotateZ(0.20f + flap));
		texBox(tr, ms.peek(), 0f, 0f, -3f * u, 9f * u, 0.2f * u, 6f * u, 64f, 64f, 0, 18, 9, 0.2f, 6, light);
		ms.pop();
	}

	private static void drawAxolotl(WorldRenderContext ctx, MatrixStack ms, float t, float walk, float spd, int light) {
		VertexConsumer q = ctx.consumers().getBuffer(RenderLayers.entityCutoutNoCull(TEX_AXOLOTL));
		float u = 0.025f; // exact Minecraft Axolotl proportions (64x64 texture)
		float w = (float) Math.sin(walk) * 0.55f * spd;
		// Body (8x4x10, UV 0,11)
		texBox(q, ms.peek(), -4f * u, 2f * u, -5f * u, 8f * u, 4f * u, 10f * u, 64f, 64f, 0, 11, 8, 4, 10, light);
		// Dorsal fin (0.3x4x9, UV 2,17)
		texBox(q, ms.peek(), -0.15f * u, 6f * u, -4.5f * u, 0.3f * u, 3f * u, 9f * u, 64f, 64f, 2, 17, 0.3f, 3, 9, light);
		// 4 legs (3x5x0.5, UV 2,13)
		for (int sx = -1; sx <= 1; sx += 2) {
			for (int sz = -1; sz <= 1; sz += 2) {
				ms.push();
				ms.translate(sx * 4f * u, 2.5f * u, sz * 3.5f * u);
				ms.multiply(new Quaternionf().rotateY(sx * sz * w));
				texBox(q, ms.peek(), sx > 0 ? 0f : -3f * u, -2.5f * u, -0.5f * u, 3f * u, 2.5f * u, 1f * u, 64f, 64f, 2, 13, 3, 5, 1, light);
				ms.pop();
			}
		}
		// Tail fin (0.3x5x12, UV 2,19)
		ms.push();
		ms.translate(0f, 4f * u, -5f * u);
		ms.multiply(new Quaternionf().rotateY((float) Math.sin(t * 6.5f) * 0.34f));
		texBox(q, ms.peek(), -0.15f * u, -2.5f * u, -12f * u, 0.3f * u, 5f * u, 12f * u, 64f, 64f, 2, 19, 0.3f, 5, 12, light);
		ms.pop();
		// Head (8x5x5, UV 0,1) + Top/Left/Right feathery gills (UV 3,37 / 0,40 / 11,40)
		ms.push();
		ms.translate(0f, 4f * u, 5f * u);
		ms.multiply(new Quaternionf().rotateY((float) Math.sin(t * 1.6f) * 0.14f));
		texBox(q, ms.peek(), -4f * u, -2.2f * u, 0f, 8f * u, 5f * u, 5f * u, 64f, 64f, 0, 1, 8, 5, 5, light);
		texBox(q, ms.peek(), -4f * u, 2.8f * u, 1.5f * u, 8f * u, 3f * u, 0.3f * u, 64f, 64f, 3, 37, 8, 3, 0.3f, light);
		texBox(q, ms.peek(), -7f * u, -2.2f * u, 1.5f * u, 3f * u, 7f * u, 0.3f * u, 64f, 64f, 0, 40, 3, 7, 0.3f, light);
		texBox(q, ms.peek(), 4f * u, -2.2f * u, 1.5f * u, 3f * u, 7f * u, 0.3f * u, 64f, 64f, 11, 40, 3, 7, 0.3f, light);
		ms.pop();
	}

	private static void drawIsraelCompanion(VertexConsumer q, MatrixStack ms, float t, float walk, float spd, int light) {
		int white = 0xFFF7FAFF, blue = 0xFF0052CC, skin = 0xFFF2C8A2, dark = 0xFF1D2434;
		float swing = (float) Math.sin(walk) * 0.58f * Math.max(0.15f, spd);
		float singBob = (float) Math.abs(Math.sin(t * 4.5f)) * 0.025f;
		for (int s = -1; s <= 1; s += 2) {
			ms.push();
			ms.translate(s * 0.055f, 0.26f, 0f);
			ms.multiply(new Quaternionf().rotateX(s * swing));
			box(q, ms.peek(), -0.042f, -0.26f, -0.042f, 0.042f, 0f, 0.042f, dark, light);
			ms.pop();
		}
		box(q, ms.peek(), -0.105f, 0.26f, -0.058f, 0.105f, 0.54f, 0.058f, white, light);
		box(q, ms.peek(), -0.108f, 0.45f, -0.061f, 0.108f, 0.49f, 0.061f, blue, light);
		box(q, ms.peek(), -0.108f, 0.30f, -0.061f, 0.108f, 0.34f, 0.061f, blue, light);
		ms.push();
		ms.translate(0.145f, 0.51f, 0f);
		ms.multiply(new Quaternionf().rotateX(-swing * 0.8f));
		box(q, ms.peek(), -0.04f, -0.23f, -0.04f, 0.04f, 0.02f, 0.04f, white, light);
		ms.pop();
		ms.push();
		ms.translate(-0.145f, 0.51f, 0f);
		ms.multiply(new Quaternionf().rotateX(-0.95f + (float) Math.sin(t * 3.2f) * 0.12f));
		box(q, ms.peek(), -0.04f, -0.23f, -0.04f, 0.04f, 0.02f, 0.04f, white, light);
		ms.translate(0f, -0.20f, 0.05f);
		ms.multiply(new Quaternionf().rotateX(0.95f));
		drawIsraelFlag(q, ms, t, 0f, light);
		ms.pop();
		ms.push();
		ms.translate(0f, 0.54f + singBob, 0f);
		ms.multiply(new Quaternionf().rotateZ((float) Math.sin(t * 2.2f) * 0.08f));
		box(q, ms.peek(), -0.10f, 0f, -0.10f, 0.10f, 0.20f, 0.10f, skin, light);
		box(q, ms.peek(), -0.075f, 0.195f, -0.075f, 0.075f, 0.228f, 0.075f, blue, light);
		box(q, ms.peek(), -0.058f, 0.095f, 0.098f, -0.026f, 0.128f, 0.108f, dark, light);
		box(q, ms.peek(), 0.026f, 0.095f, 0.098f, 0.058f, 0.128f, 0.108f, dark, light);
		float mouthH = 0.015f + (float) Math.abs(Math.sin(t * 6.0f)) * 0.022f;
		box(q, ms.peek(), -0.024f, 0.032f, 0.098f, 0.024f, 0.032f + mouthH, 0.108f, 0xFF7A2828, light);
		ms.pop();
	}

	/** Waving 3D Flag of Israel on a pole (mounted on EVERY pet when Israel Mode is enabled!). */
	public static void drawIsraelFlag(VertexConsumer q, MatrixStack ms, float t, float baseY, int light) {
		ms.push();
		ms.translate(0.11f, baseY, -0.04f);
		ms.multiply(new Quaternionf().rotateZ(-0.18f));
		box(q, ms.peek(), -0.012f, 0f, -0.012f, 0.012f, 0.44f, 0.012f, 0xFFDCE4F0, light);
		box(q, ms.peek(), -0.022f, 0.43f, -0.022f, 0.022f, 0.47f, 0.022f, 0xFFFFD84D, FULL_BRIGHT);
		int segs = 5;
		float segW = 0.072f;
		int white = 0xFFF8FBFF;
		int blue = 0xFF0052CC;
		for (int i = 0; i < segs; i++) {
			float x0 = 0.012f + i * segW;
			float x1 = x0 + segW;
			float wave = (float) Math.sin(t * 6.5f - i * 0.85f) * 0.026f * (i + 1) / segs;
			box(q, ms.peek(), x0, 0.22f, wave - 0.008f, x1, 0.42f, wave + 0.008f, white, FULL_BRIGHT);
			box(q, ms.peek(), x0, 0.378f, wave - 0.010f, x1, 0.402f, wave + 0.010f, blue, FULL_BRIGHT);
			box(q, ms.peek(), x0, 0.238f, wave - 0.010f, x1, 0.262f, wave + 0.010f, blue, FULL_BRIGHT);
			if (i == 2) {
				float cx = (x0 + x1) * 0.5f;
				float cy = 0.32f;
				box(q, ms.peek(), cx - 0.036f, cy - 0.022f, wave - 0.012f, cx + 0.036f, cy + 0.022f, wave + 0.012f, blue, FULL_BRIGHT);
				box(q, ms.peek(), cx - 0.018f, cy - 0.040f, wave - 0.012f, cx + 0.018f, cy + 0.040f, wave + 0.012f, blue, FULL_BRIGHT);
				box(q, ms.peek(), cx - 0.014f, cy - 0.014f, wave - 0.013f, cx + 0.014f, cy + 0.014f, wave + 0.013f, white, FULL_BRIGHT);
			}
		}
		ms.pop();
	}

	private static void skinBox(VertexConsumer q, Entry e,
			float x, float y, float z, float w, float h, float d,
			float u, float v, float uw, float uh, float ud, int light) {
		float x1 = x, x2 = x + w, y1 = y, y2 = y + h, z1 = z, z2 = z + d;
		float S = 64f;
		// Standard Minecraft player skin faces (+Z = front face, -Z = back face)
		// Front (+Z): (u + ud, v + ud) size (uw, uh)
		uvQuad(q, e, 0xFFFFFFFF, light, 0, 0, 1,
			x1, y2, z2, (u + ud) / S, (v + ud) / S,
			x1, y1, z2, (u + ud) / S, (v + ud + uh) / S,
			x2, y1, z2, (u + ud + uw) / S, (v + ud + uh) / S,
			x2, y2, z2, (u + ud + uw) / S, (v + ud) / S);
		// Back (-Z): (u + ud + uw + ud, v + ud) size (uw, uh)
		uvQuad(q, e, 0xFFEAEAEA, light, 0, 0, -1,
			x2, y2, z1, (u + ud + uw + ud) / S, (v + ud) / S,
			x2, y1, z1, (u + ud + uw + ud) / S, (v + ud + uh) / S,
			x1, y1, z1, (u + ud + uw + ud + uw) / S, (v + ud + uh) / S,
			x1, y2, z1, (u + ud + uw + ud + uw) / S, (v + ud) / S);
		// Right (-X): (u, v + ud) size (ud, uh)
		uvQuad(q, e, 0xFFDCDCDC, light, -1, 0, 0,
			x1, y2, z1, u / S, (v + ud) / S,
			x1, y1, z1, u / S, (v + ud + uh) / S,
			x1, y1, z2, (u + ud) / S, (v + ud + uh) / S,
			x1, y2, z2, (u + ud) / S, (v + ud) / S);
		// Left (+X): (u + ud + uw, v + ud) size (ud, uh)
		uvQuad(q, e, 0xFFDCDCDC, light, 1, 0, 0,
			x2, y2, z2, (u + ud + uw) / S, (v + ud) / S,
			x2, y1, z2, (u + ud + uw) / S, (v + ud + uh) / S,
			x2, y1, z1, (u + ud + uw + ud) / S, (v + ud + uh) / S,
			x2, y2, z1, (u + ud + uw + ud) / S, (v + ud) / S);
		// Top (+Y): (u + ud, v) size (uw, ud)
		uvQuad(q, e, 0xFFFFFFFF, light, 0, 1, 0,
			x1, y2, z1, (u + ud) / S, v / S,
			x1, y2, z2, (u + ud) / S, (v + ud) / S,
			x2, y2, z2, (u + ud + uw) / S, (v + ud) / S,
			x2, y2, z1, (u + ud + uw) / S, v / S);
		// Bottom (-Y): (u + ud + uw, v) size (uw, ud)
		uvQuad(q, e, 0xFFC4C4C4, light, 0, -1, 0,
			x1, y1, z2, (u + ud + uw) / S, (v + ud) / S,
			x1, y1, z1, (u + ud + uw) / S, v / S,
			x2, y1, z1, (u + ud + uw + uw) / S, v / S,
			x2, y1, z2, (u + ud + uw + uw) / S, (v + ud) / S);
	}

	private static void texBox(VertexConsumer q, Entry e, float x, float y, float z, float w, float h, float d,
	                           float tw, float th, float u, float v, float uw, float uh, float ud, int light) {
		texBoxColor(q, e, x, y, z, w, h, d, tw, th, u, v, uw, uh, ud, 0xFFFFFFFF, light);
	}

	private static void texBoxColor(VertexConsumer q, Entry e, float x, float y, float z, float w, float h, float d,
	                                float tw, float th, float u, float v, float uw, float uh, float ud, int tint, int light) {
		float x1 = x, y1 = y, z1 = z, x2 = x + w, y2 = y + h, z2 = z + d;
		int frontC = tint;
		int sideC = shade(tint, 0.88f);
		int botC = shade(tint, 0.78f);
		uvQuad(q, e, frontC, light, 0, 0, 1,
			x1, y2, z2, (u + ud) / tw, (v + ud) / th,
			x1, y1, z2, (u + ud) / tw, (v + ud + uh) / th,
			x2, y1, z2, (u + ud + uw) / tw, (v + ud + uh) / th,
			x2, y2, z2, (u + ud + uw) / tw, (v + ud) / th);
		uvQuad(q, e, sideC, light, 0, 0, -1,
			x2, y2, z1, (u + ud + uw + ud) / tw, (v + ud) / th,
			x2, y1, z1, (u + ud + uw + ud) / tw, (v + ud + uh) / th,
			x1, y1, z1, (u + ud + uw + ud + uw) / tw, (v + ud + uh) / th,
			x1, y2, z1, (u + ud + uw + ud + uw) / tw, (v + ud) / th);
		uvQuad(q, e, sideC, light, -1, 0, 0,
			x1, y2, z1, u / tw, (v + ud) / th,
			x1, y1, z1, u / tw, (v + ud + uh) / th,
			x1, y1, z2, (u + ud) / tw, (v + ud + uh) / th,
			x1, y2, z2, (u + ud) / tw, (v + ud) / th);
		uvQuad(q, e, sideC, light, 1, 0, 0,
			x2, y2, z2, (u + ud + uw) / tw, (v + ud) / th,
			x2, y1, z2, (u + ud + uw) / tw, (v + ud + uh) / th,
			x2, y1, z1, (u + ud + uw + ud) / tw, (v + ud + uh) / th,
			x2, y2, z1, (u + ud + uw + ud) / tw, (v + ud) / th);
		uvQuad(q, e, frontC, light, 0, 1, 0,
			x1, y2, z1, (u + ud) / tw, v / th,
			x1, y2, z2, (u + ud) / tw, (v + ud) / th,
			x2, y2, z2, (u + ud + uw) / tw, (v + ud) / th,
			x2, y2, z1, (u + ud + uw) / tw, v / th);
		uvQuad(q, e, botC, light, 0, -1, 0,
			x1, y1, z2, (u + ud + uw) / tw, (v + ud) / th,
			x1, y1, z1, (u + ud + uw) / tw, v / th,
			x2, y1, z1, (u + ud + uw + uw) / tw, v / th,
			x2, y1, z2, (u + ud + uw + uw) / tw, (v + ud) / th);
	}

	private static void uvQuad(VertexConsumer q, Entry e, int c, int light, float nx, float ny, float nz,
			float x1, float y1, float z1, float u1, float v1,
			float x2, float y2, float z2, float u2, float v2,
			float x3, float y3, float z3, float u3, float v3,
			float x4, float y4, float z4, float u4, float v4) {
		q.vertex(e, x1, y1, z1).color(c).texture(u1, v1).overlay(OverlayTexture.DEFAULT_UV).light(light).normal(e, nx, ny, nz);
		q.vertex(e, x2, y2, z2).color(c).texture(u2, v2).overlay(OverlayTexture.DEFAULT_UV).light(light).normal(e, nx, ny, nz);
		q.vertex(e, x3, y3, z3).color(c).texture(u3, v3).overlay(OverlayTexture.DEFAULT_UV).light(light).normal(e, nx, ny, nz);
		q.vertex(e, x4, y4, z4).color(c).texture(u4, v4).overlay(OverlayTexture.DEFAULT_UV).light(light).normal(e, nx, ny, nz);
	}

	// =========================================================================
	// SHADED DEPTH-TESTED VOXEL BOX PRIMITIVE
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

		quad(q, e, bot, light, 0, -1, 0, minX, minY, minZ, maxX, minY, minZ, maxX, minY, maxZ, minX, minY, maxZ);
		quad(q, e, top, light, 0, 1, 0, minX, maxY, minZ, minX, maxY, maxZ, maxX, maxY, maxZ, maxX, maxY, minZ);
		quad(q, e, fb, light, 0, 0, -1, minX, minY, minZ, minX, maxY, minZ, maxX, maxY, minZ, maxX, minY, minZ);
		quad(q, e, fb, light, 0, 0, 1, minX, minY, maxZ, maxX, minY, maxZ, maxX, maxY, maxZ, minX, maxY, maxZ);
		quad(q, e, lr, light, -1, 0, 0, minX, minY, minZ, minX, minY, maxZ, minX, maxY, maxZ, minX, maxY, minZ);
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
