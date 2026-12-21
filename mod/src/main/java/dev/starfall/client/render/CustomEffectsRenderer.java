package dev.starfall.client.render;

import dev.starfall.client.cosmetics.Cosmetics;
import dev.starfall.client.util.Render;
import dev.starfall.client.util.Theme;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.util.math.MatrixStack.Entry;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.Vec3d;
import org.joml.Quaternionf;

/**
 * 100% custom procedural 3D VFX engine for Starfall Client (zero vanilla Minecraft particles).
 * Renders custom hit impacts, custom drone 3D explosions, orbital laser beams, 3D black-hole singularities,
 * procedural 3D branching lightning, shattering crystal prisms, 3D sakura vortices, and falling Sky Blades.
 */
public final class CustomEffectsRenderer {
	private static final int FULL_BRIGHT = 15728880;
	private static final List<VfxInstance> ACTIVE = new ArrayList<>();
	private static ClientWorld lastWorld;

	private CustomEffectsRenderer() {
	}

	public static void clear() {
		ACTIVE.clear();
	}

	// =========================================================================
	// PUBLIC SPAWN API — HIT EFFECTS (1..6) & KILL EFFECTS
	// =========================================================================

	/** Spawns a custom 3D hit effect at the target's hit position. */
	public static void spawnHit(int type, Vec3d pos, float scale) {
		if (type <= 0) return;
		if (ACTIVE.size() > 48) ACTIVE.remove(0);
		int accent = Theme.accent | 0xFF000000;
		switch (type) {
			case 1 -> ACTIVE.add(new HitSlash(pos, scale, accent));
			case 2 -> ACTIVE.add(new HitShockwave(pos, scale, accent));
			case 3 -> ACTIVE.add(new HitCrystal(pos, scale, accent));
			case 4 -> ACTIVE.add(new HitPulsar(pos, scale, accent));
			case 5 -> ACTIVE.add(new HitPlasma(pos, scale, accent));
			case 6 -> ACTIVE.add(new HitDragonClaw(pos, scale));
		}
	}

	/** Spawns the custom 3D drone explosion (fireball sphere, dual shockwaves, plasma pillar & flying debris). */
	public static void spawnDroneExplosion(Vec3d pos, float scale) {
		if (ACTIVE.size() > 48) ACTIVE.remove(0);
		ACTIVE.add(new KillDroneExplosion(pos, scale));
	}

	/** Spawns one of our 100%-custom 3D kill effects (0..5). */
	public static void spawnCustomKill(int kind, Vec3d pos, float scale) {
		if (ACTIVE.size() > 48) ACTIVE.remove(0);
		int accent = Theme.accent | 0xFF000000;
		switch (kind) {
			case 0 -> ACTIVE.add(new KillOrbitalBeam(pos, scale, accent));
			case 1 -> ACTIVE.add(new KillSingularity(pos, scale, accent));
			case 2 -> ACTIVE.add(new KillLightning3D(pos, scale, accent));
			case 3 -> ACTIVE.add(new KillCrystalShatter(pos, scale, accent));
			case 4 -> ACTIVE.add(new KillSakuraVortex(pos, scale));
			case 5 -> ACTIVE.add(new KillSkyBlade(pos, scale, accent));
		}
	}

	public static void render(WorldRenderContext context) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.world == null || mc.world != lastWorld) {
			ACTIVE.clear();
			lastWorld = mc.world;
			return;
		}
		if (ACTIVE.isEmpty()) return;

		long now = System.nanoTime();
		Vec3d cam = context.worldState().cameraRenderState.pos;
		MatrixStack ms = context.matrices();
		VertexConsumer solid = context.consumers().getBuffer(RenderLayers.entityCutoutNoCull(Cosmetics.white()));
		VertexConsumer trans = context.consumers().getBuffer(RenderLayers.entityTranslucent(Cosmetics.white()));

		Iterator<VfxInstance> it = ACTIVE.iterator();
		while (it.hasNext()) {
			VfxInstance fx = it.next();
			float age = (now - fx.startNs) / 1.0e9F;
			if (age >= fx.duration) {
				it.remove();
				continue;
			}
			float t = age / fx.duration;
			ms.push();
			try {
				ms.translate(fx.origin.x - cam.x, fx.origin.y - cam.y, fx.origin.z - cam.z);
				fx.render(solid, trans, ms, age, t);
			} finally {
				ms.pop();
			}
		}
	}

	// =========================================================================
	// BASE VFX INSTANCE & SHARED 3D DEBRIS PARTICLE
	// =========================================================================
	private abstract static class VfxInstance {
		final Vec3d origin;
		final float scale;
		final float duration;
		final long startNs = System.nanoTime();

		VfxInstance(Vec3d origin, float scale, float duration) {
			this.origin = origin;
			this.scale = scale;
			this.duration = duration;
		}

		abstract void render(VertexConsumer solid, VertexConsumer trans, MatrixStack ms, float age, float t);
	}

	private record Shard(float vx, float vy, float vz, float rx, float ry, float size, int col) {
	}

	private static List<Shard> makeShards(int count, float speedMin, float speedMax, float upBias, float szMin, float szMax, int c1, int c2) {
		ThreadLocalRandom r = ThreadLocalRandom.current();
		List<Shard> list = new ArrayList<>(count);
		for (int i = 0; i < count; i++) {
			double a = r.nextDouble() * Math.PI * 2.0;
			double el = (r.nextDouble() - 0.25) * Math.PI * 0.65;
			float sp = (float) r.nextDouble(speedMin, speedMax);
			float vx = (float) (Math.cos(a) * Math.cos(el)) * sp;
			float vy = (float) Math.sin(el) * sp + upBias;
			float vz = (float) (Math.sin(a) * Math.cos(el)) * sp;
			int col = Render.lerpColor(c1, c2, r.nextFloat()) | 0xFF000000;
			list.add(new Shard(vx, vy, vz, r.nextFloat() * 9f - 4.5f, r.nextFloat() * 9f - 4.5f, (float) r.nextDouble(szMin, szMax), col));
		}
		return list;
	}

	// =========================================================================
	// HIT EFFECT 1: 3D ENERGY SLASH ARC + TANGENTIAL SPARKS
	// =========================================================================
	private static final class HitSlash extends VfxInstance {
		final float yaw, roll;
		final int col;
		final List<Shard> sparks;

		HitSlash(Vec3d origin, float scale, int col) {
			super(origin, scale, 0.34F);
			ThreadLocalRandom r = ThreadLocalRandom.current();
			this.yaw = r.nextFloat() * 6.283F;
			this.roll = (r.nextBoolean() ? 1 : -1) * (0.35F + r.nextFloat() * 0.45F);
			this.col = col;
			this.sparks = makeShards(10, 1.8F, 4.2F, 0.6F, 0.025F, 0.055F, col, 0xFFFFFFFF);
		}

		@Override
		void render(VertexConsumer solid, VertexConsumer trans, MatrixStack ms, float age, float t) {
			float ease = 1f - (1f - t) * (1f - t);
			float fade = 1f - t * t;
			ms.push();
			ms.multiply(new Quaternionf().rotateY(yaw).rotateZ(roll));
			// Sweeping 3D luminous slash crescent
			int segs = 12;
			float radius = (0.55F + ease * 0.68F) * scale;
			float arcSpan = 2.4F;
			float startA = -arcSpan * 0.5F;
			for (int i = 0; i < segs; i++) {
				float f0 = i / (float) segs, f1 = (i + 1) / (float) segs;
				float a0 = startA + f0 * arcSpan;
				float a1 = startA + f1 * arcSpan;
				float w0 = (float) Math.sin(f0 * Math.PI) * 0.16F * scale * (1f - t * 0.5f);
				float w1 = (float) Math.sin(f1 * Math.PI) * 0.16F * scale * (1f - t * 0.5f);
				int cOuter = Render.withAlpha(col, Math.round(fade * 210));
				int cCore = Render.withAlpha(0xFFFFFFFF, Math.round(fade * 245));
				ribbonSeg(trans, ms.peek(), a0, a1, radius - w0, radius + w0, radius - w1, radius + w1, 0f, cOuter);
				ribbonSeg(trans, ms.peek(), a0, a1, radius - w0 * 0.38f, radius + w0 * 0.38f, radius - w1 * 0.38f, radius + w1 * 0.38f, 0.005f, cCore);
			}
			ms.pop();

			// Flying sparks
			for (Shard sh : sparks) {
				float x = sh.vx * age * scale;
				float y = (sh.vy * age - 4.2F * age * age) * scale;
				float z = sh.vz * age * scale;
				float sz = sh.size * (1f - t * 0.7f) * scale;
				box(solid, ms.peek(), x - sz, y - sz, z - sz, x + sz, y + sz, z + sz, sh.col);
			}
		}
	}

	// =========================================================================
	// HIT EFFECT 2: 3D DUAL SHOCKWAVE RING
	// =========================================================================
	private static final class HitShockwave extends VfxInstance {
		final int col;
		final float tiltX, tiltZ;

		HitShockwave(Vec3d origin, float scale, int col) {
			super(origin, scale, 0.38F);
			this.col = col;
			ThreadLocalRandom r = ThreadLocalRandom.current();
			this.tiltX = (r.nextFloat() - 0.5F) * 0.9F;
			this.tiltZ = (r.nextFloat() - 0.5F) * 0.9F;
		}

		@Override
		void render(VertexConsumer solid, VertexConsumer trans, MatrixStack ms, float age, float t) {
			float ease = 1f - (1f - t) * (1f - t);
			float fade = 1f - t;
			ms.multiply(new Quaternionf().rotateX(tiltX).rotateZ(tiltZ));
			float r1 = (0.18F + ease * 0.95F) * scale;
			ring3D(trans, ms.peek(), 18, r1, 0.075F * fade * scale, 0f, Render.withAlpha(col, Math.round(fade * 225)));
			ring3D(trans, ms.peek(), 18, r1 * 0.68F, 0.045F * fade * scale, 0f, Render.withAlpha(0xFFFFFFFF, Math.round(fade * 235)));
			float core = 0.22F * (1f - t) * scale;
			box(trans, ms.peek(), -core, -core, -core, core, core, core, Render.withAlpha(0xFFFFFFFF, Math.round(fade * 190)));
		}
	}

	// =========================================================================
	// HIT EFFECT 3: 3D CRYSTAL SHARDS BURST
	// =========================================================================
	private static final class HitCrystal extends VfxInstance {
		final List<Shard> shards;

		HitCrystal(Vec3d origin, float scale, int col) {
			super(origin, scale, 0.55F);
			this.shards = makeShards(12, 1.5F, 3.6F, 1.2F, 0.045F, 0.095F, col, 0xFFE6FAFF);
		}

		@Override
		void render(VertexConsumer solid, VertexConsumer trans, MatrixStack ms, float age, float t) {
			float shrink = 1f - t * t;
			for (Shard sh : shards) {
				ms.push();
				float x = sh.vx * age * scale;
				float y = (sh.vy * age - 5.2F * age * age) * scale;
				float z = sh.vz * age * scale;
				ms.translate(x, y, z);
				ms.multiply(new Quaternionf().rotateX(age * sh.rx).rotateY(age * sh.ry));
				float s = sh.size * shrink * scale;
				// Elongated crystal prism
				box(solid, ms.peek(), -s * 0.55F, -s * 1.4F, -s * 0.55F, s * 0.55F, s * 1.4F, s * 0.55F, sh.col);
				ms.pop();
			}
		}
	}

	// =========================================================================
	// HIT EFFECT 4: PULSAR STAR FLASH
	// =========================================================================
	private static final class HitPulsar extends VfxInstance {
		final int col;

		HitPulsar(Vec3d origin, float scale, int col) {
			super(origin, scale, 0.40F);
			this.col = col;
		}

		@Override
		void render(VertexConsumer solid, VertexConsumer trans, MatrixStack ms, float age, float t) {
			float ease = 1f - (1f - t) * (1f - t);
			float fade = 1f - t;
			ms.push();
			ms.multiply(new Quaternionf().rotateY(age * 6.5F).rotateZ(0.45F));
			float beamL = (0.4F + ease * 1.15F) * scale;
			float beamW = 0.048F * fade * scale;
			int beamCol = Render.withAlpha(col, Math.round(fade * 220));
			int coreCol = Render.withAlpha(0xFFFFFFFF, Math.round(fade * 250));
			box(trans, ms.peek(), -beamW, -beamL, -beamW, beamW, beamL, beamW, beamCol);
			box(trans, ms.peek(), -beamL * 0.65F, -beamW, -beamW, beamL * 0.65F, beamW, beamW, beamCol);
			box(trans, ms.peek(), -beamW, -beamW, -beamL * 0.65F, beamW, beamW, beamL * 0.65F, coreCol);
			ring3D(trans, ms.peek(), 16, (0.25F + ease * 0.72F) * scale, 0.05F * fade * scale, 0f, coreCol);
			ms.pop();
		}
	}

	// =========================================================================
	// HIT EFFECT 5: PLASMA LIGHTNING ARCS
	// =========================================================================
	private static final class HitPlasma extends VfxInstance {
		final int col;
		final float[][] dirs;

		HitPlasma(Vec3d origin, float scale, int col) {
			super(origin, scale, 0.32F);
			this.col = col;
			ThreadLocalRandom r = ThreadLocalRandom.current();
			this.dirs = new float[6][3];
			for (int i = 0; i < 6; i++) {
				double a = i * (Math.PI / 3.0) + r.nextDouble() * 0.4;
				double el = (r.nextDouble() - 0.5) * 1.4;
				dirs[i][0] = (float) (Math.cos(a) * Math.cos(el));
				dirs[i][1] = (float) Math.sin(el);
				dirs[i][2] = (float) (Math.sin(a) * Math.cos(el));
			}
		}

		@Override
		void render(VertexConsumer solid, VertexConsumer trans, MatrixStack ms, float age, float t) {
			float fade = 1f - t;
			float len = (0.35F + t * 0.75F) * scale;
			int c1 = Render.withAlpha(col, Math.round(fade * 235));
			int c2 = Render.withAlpha(0xFFFFFFFF, Math.round(fade * 250));
			for (int i = 0; i < dirs.length; i++) {
				float[] d = dirs[i];
				float mx = d[0] * len * 0.5F + (float) Math.sin(age * 42 + i * 2) * 0.14F * scale;
				float my = d[1] * len * 0.5F + (float) Math.cos(age * 38 + i) * 0.14F * scale;
				float mz = d[2] * len * 0.5F;
				beamSegment(trans, ms.peek(), 0, 0, 0, mx, my, mz, 0.028F * fade * scale, c2);
				beamSegment(trans, ms.peek(), mx, my, mz, d[0] * len, d[1] * len, d[2] * len, 0.022F * fade * scale, c1);
			}
		}
	}

	// =========================================================================
	// HIT EFFECT 6: DRAGON CLAW TRIPLE SLASH
	// =========================================================================
	private static final class HitDragonClaw extends VfxInstance {
		final float yaw;
		final List<Shard> embers;

		HitDragonClaw(Vec3d origin, float scale) {
			super(origin, scale, 0.42F);
			this.yaw = ThreadLocalRandom.current().nextFloat() * 6.283F;
			this.embers = makeShards(10, 1.5F, 3.4F, 0.9F, 0.025F, 0.055F, 0xFFFF3850, 0xFFB040FF);
		}

		@Override
		void render(VertexConsumer solid, VertexConsumer trans, MatrixStack ms, float age, float t) {
			float ease = 1f - (1f - t) * (1f - t);
			float fade = 1f - t * t;
			ms.push();
			ms.multiply(new Quaternionf().rotateY(yaw).rotateZ(0.58F));
			for (int k = -1; k <= 1; k++) {
				float yOff = k * 0.22F * scale;
				float halfLen = (0.35F + ease * 0.62F) * scale;
				float w = (0.048F - Math.abs(k) * 0.008F) * fade * scale;
				int c = Render.withAlpha(k == 0 ? 0xFFFF3A52 : 0xFFA438FF, Math.round(fade * 235));
				beamSegment(trans, ms.peek(), -halfLen, yOff, 0, halfLen, yOff, 0, w, c);
				beamSegment(trans, ms.peek(), -halfLen * 0.7F, yOff, 0, halfLen * 0.7F, yOff, 0, w * 0.42F, Render.withAlpha(0xFFFFE6D0, Math.round(fade * 245)));
			}
			ms.pop();
			for (Shard sh : embers) {
				float x = sh.vx * age * scale;
				float y = (sh.vy * age - 3.0F * age * age) * scale;
				float z = sh.vz * age * scale;
				float sz = sh.size * (1f - t * 0.65f) * scale;
				box(solid, ms.peek(), x - sz, y - sz, z - sz, x + sz, y + sz, z + sz, sh.col);
			}
		}
	}

	// =========================================================================
	// KILL EFFECT: CUSTOM 3D DRONE EXPLOSION (Fireball + Dual Shockwave + Plasma Pillar + Debris)
	// =========================================================================
	private static final class KillDroneExplosion extends VfxInstance {
		final List<Shard> debris;

		KillDroneExplosion(Vec3d origin, float scale) {
			super(origin, scale, 1.25F);
			this.debris = makeShards(26, 2.2F, 6.2F, 2.8F, 0.055F, 0.135F, 0xFFFF8822, 0xFF3A3E4C);
		}

		@Override
		void render(VertexConsumer solid, VertexConsumer trans, MatrixStack ms, float age, float t) {
			float ease = 1f - (1f - t) * (1f - t);
			float fade = Math.max(0f, 1f - t);

			// 1. Expanding volumetric 3D fireball core (nested rotated cubes approximating sphere)
			if (t < 0.72F) {
				float bt = t / 0.72F;
				float bf = 1f - bt * bt;
				float rOuter = (0.28F + (float) Math.sqrt(bt) * 1.45F) * scale;
				float rInner = rOuter * 0.62F;
				ms.push();
				ms.multiply(new Quaternionf().rotateY(age * 2.4F).rotateX(0.62F));
				box(trans, ms.peek(), -rOuter, -rOuter, -rOuter, rOuter, rOuter, rOuter, Render.withAlpha(0xFFFF4E18, Math.round(bf * 165)));
				ms.multiply(new Quaternionf().rotateZ(0.78F).rotateX(0.78F));
				box(trans, ms.peek(), -rOuter * 0.92F, -rOuter * 0.92F, -rOuter * 0.92F, rOuter * 0.92F, rOuter * 0.92F, rOuter * 0.92F, Render.withAlpha(0xFFFF8E28, Math.round(bf * 145)));
				box(trans, ms.peek(), -rInner, -rInner, -rInner, rInner, rInner, rInner, Render.withAlpha(0xFFFFF6C4, Math.round(bf * 225)));
				ms.pop();
			}

			// 2. Dual ground shockwave rings
			float sr1 = (0.35F + ease * 3.4F) * scale;
			ring3D(trans, ms.peek(), 28, sr1, 0.16F * fade * scale, -0.35F, Render.withAlpha(0xFFFFA038, Math.round(fade * 220)));
			ring3D(trans, ms.peek(), 24, sr1 * 0.68F, 0.10F * fade * scale, -0.30F, Render.withAlpha(0xFFFFFFFF, Math.round(fade * 200)));

			// 3. Ascending thermal plasma pillar
			if (t < 0.65F) {
				float pt = t / 0.65F;
				float pf = 1f - pt;
				float ph = (0.6F + pt * 3.6F) * scale;
				float pw = (0.32F * (1f - pt * 0.55F)) * scale;
				box(trans, ms.peek(), -pw, -0.3F, -pw, pw, ph, pw, Render.withAlpha(0xFFFF7A22, Math.round(pf * 135)));
				box(trans, ms.peek(), -pw * 0.45F, -0.3F, -pw * 0.45F, pw * 0.45F, ph * 0.85F, pw * 0.45F, Render.withAlpha(0xFFFFF4C8, Math.round(pf * 205)));
			}

			// 4. Ballistic 3D burning debris & metal shrapnel
			for (Shard sh : debris) {
				float x = sh.vx * age * scale;
				float y = Math.max(-0.42F, (sh.vy * age - 6.8F * age * age) * scale);
				float z = sh.vz * age * scale;
				float sz = sh.size * (1f - t * 0.55f) * scale;
				ms.push();
				ms.translate(x, y, z);
				ms.multiply(new Quaternionf().rotateX(age * sh.rx).rotateY(age * sh.ry));
				box(solid, ms.peek(), -sz, -sz * 0.7F, -sz, sz, sz * 0.7F, sz, sh.col);
				ms.pop();
			}
		}
	}

	// =========================================================================
	// KILL 0: ORBITAL LASER BEAM 3D
	// =========================================================================
	private static final class KillOrbitalBeam extends VfxInstance {
		final int col;
		final List<Shard> motes;

		KillOrbitalBeam(Vec3d origin, float scale, int col) {
			super(origin, scale, 1.35F);
			this.col = col;
			this.motes = makeShards(24, 0.8F, 2.6F, 3.6F, 0.045F, 0.10F, col, 0xFFFFFFFF);
		}

		@Override
		void render(VertexConsumer solid, VertexConsumer trans, MatrixStack ms, float age, float t) {
			float in = Math.min(1f, t * 7f);
			float out = t > 0.62F ? Math.max(0f, 1f - (t - 0.62F) / 0.38F) : 1f;
			float intensity = in * out;

			// Sky-high rotating double energy column
			float outerR = (0.48F * intensity + 0.06F * (float) Math.sin(age * 24f)) * scale;
			float innerR = outerR * 0.44F;
			ms.push();
			ms.multiply(new Quaternionf().rotateY(age * 3.8F));
			box(trans, ms.peek(), -outerR, 0f, -outerR, outerR, 28f, outerR, Render.withAlpha(col, Math.round(intensity * 155)));
			ms.multiply(new Quaternionf().rotateY(0.785F));
			box(trans, ms.peek(), -outerR * 0.85F, 0f, -outerR * 0.85F, outerR * 0.85F, 28f, outerR * 0.85F, Render.withAlpha(col, Math.round(intensity * 115)));
			box(trans, ms.peek(), -innerR, 0f, -innerR, innerR, 28f, innerR, Render.withAlpha(0xFFFFFFFF, Math.round(intensity * 235)));
			ms.pop();

			// 3 expanding concentric ground rings
			for (int i = 0; i < 3; i++) {
				float rt = (t * 1.4F + i * 0.25F) % 1.0F;
				float rf = (1f - rt) * out;
				ring3D(trans, ms.peek(), 26, (0.4F + rt * 3.2F) * scale, 0.14F * rf * scale, 0.08F + i * 0.08F, Render.withAlpha(i == 0 ? 0xFFFFFFFF : col, Math.round(rf * 215)));
			}

			// Rising orbital energy fragments
			for (Shard sh : motes) {
				float a = age * 3.4F + sh.rx;
				float r = (0.35F + t * 1.5F) * scale;
				float x = (float) Math.cos(a) * r;
				float z = (float) Math.sin(a) * r;
				float y = Math.abs(sh.vy) * age * scale;
				float sz = sh.size * out * scale;
				box(solid, ms.peek(), x - sz, y - sz, z - sz, x + sz, y + sz, z + sz, sh.col);
			}
		}
	}

	// =========================================================================
	// KILL 1: BLACK HOLE SINGULARITY 3D + SUPERNOVA COLLAPSE
	// =========================================================================
	private static final class KillSingularity extends VfxInstance {
		final int col;
		final List<Shard> stars;

		KillSingularity(Vec3d origin, float scale, int col) {
			super(origin, scale, 1.55F);
			this.col = col;
			this.stars = makeShards(28, 1.6F, 3.8F, 0.0F, 0.045F, 0.095F, col, 0xFFFFD890);
		}

		@Override
		void render(VertexConsumer solid, VertexConsumer trans, MatrixStack ms, float age, float t) {
			ms.translate(0, 1.05F, 0);
			if (t < 0.72F) {
				float p = t / 0.72F;
				float grow = Math.min(1f, p * 4.0F);
				float bhR = 0.36F * grow * scale;

				// Pitch-black event horizon core
				ms.push();
				ms.multiply(new Quaternionf().rotateY(age * 2.5F).rotateX(0.65F));
				box(solid, ms.peek(), -bhR, -bhR, -bhR, bhR, bhR, bhR, 0xFF04050A);
				ms.multiply(new Quaternionf().rotateZ(0.78F));
				box(solid, ms.peek(), -bhR * 0.94F, -bhR * 0.94F, -bhR * 0.94F, bhR * 0.94F, bhR * 0.94F, bhR * 0.94F, 0xFF04050A);
				ms.pop();

				// Tilted spinning glowing accretion disk
				ms.push();
				ms.multiply(new Quaternionf().rotateZ(0.32F).rotateY(age * 5.2F));
				ring3D(trans, ms.peek(), 26, (0.72F * grow) * scale, 0.16F * scale, 0f, Render.withAlpha(col, 215));
				ring3D(trans, ms.peek(), 26, (0.50F * grow) * scale, 0.09F * scale, 0f, Render.withAlpha(0xFFFFF4D0, 235));
				ms.pop();

				// Matter spiraling INWARD into the singularity
				for (Shard sh : stars) {
					float pull = 1f - p * 0.88F;
					float ang = age * 4.6F + sh.rx * 2.0F;
					float cos = (float) Math.cos(ang), sin = (float) Math.sin(ang);
					float sx = (sh.vx * cos - sh.vz * sin) * 0.65F * pull * scale;
					float sz = (sh.vx * sin + sh.vz * cos) * 0.65F * pull * scale;
					float sy = sh.vy * 0.45F * pull * scale;
					float s = sh.size * scale;
					box(solid, ms.peek(), sx - s, sy - s, sz - s, sx + s, sy + s, sz + s, sh.col);
				}
			} else {
				// Supernova collapse burst!
				float bt = (t - 0.72F) / 0.28F;
				float bf = 1f - bt;
				float r = (0.35F + bt * 3.4F) * scale;
				ring3D(trans, ms.peek(), 28, r, 0.18F * bf * scale, 0f, Render.withAlpha(col, Math.round(bf * 235)));
				ring3D(trans, ms.peek(), 24, r * 0.75F, 0.12F * bf * scale, 0f, Render.withAlpha(0xFFFFFFFF, Math.round(bf * 245)));
				float c = 0.65F * bf * scale;
				box(trans, ms.peek(), -c, -c, -c, c, c, c, Render.withAlpha(0xFFFFFFFF, Math.round(bf * 230)));
			}
		}
	}

	// =========================================================================
	// KILL 2: PROCEDURAL 3D BRANCHING LIGHTNING BOLT (Custom geometry!)
	// =========================================================================
	private static final class KillLightning3D extends VfxInstance {
		final int col;
		final float[][] mainPts;
		final float[][][] branches;

		KillLightning3D(Vec3d origin, float scale, int col) {
			super(origin, scale, 0.72F);
			this.col = col;
			ThreadLocalRandom r = ThreadLocalRandom.current();
			int segs = 12;
			this.mainPts = new float[segs + 1][3];
			for (int i = 0; i <= segs; i++) {
				float f = i / (float) segs;
				float jitter = (i == 0 || i == segs) ? 0f : 0.75F * scale;
				mainPts[i][0] = (r.nextFloat() - 0.5F) * jitter;
				mainPts[i][1] = f * 16.0F;
				mainPts[i][2] = (r.nextFloat() - 0.5F) * jitter;
			}
			this.branches = new float[4][4][3];
			for (int b = 0; b < 4; b++) {
				int startIdx = 2 + b * 2;
				float bx = mainPts[startIdx][0], by = mainPts[startIdx][1], bz = mainPts[startIdx][2];
				float dx = (r.nextFloat() - 0.5F) * 1.4F;
				float dz = (r.nextFloat() - 0.5F) * 1.4F;
				for (int k = 0; k < 4; k++) {
					branches[b][k][0] = bx + dx * k + (r.nextFloat() - 0.5F) * 0.35F;
					branches[b][k][1] = by - k * 1.05F;
					branches[b][k][2] = bz + dz * k + (r.nextFloat() - 0.5F) * 0.35F;
				}
			}
		}

		@Override
		void render(VertexConsumer solid, VertexConsumer trans, MatrixStack ms, float age, float t) {
			float flicker = (t < 0.25F || ((int) (age * 28f) & 1) == 0) ? 1.0F : 0.55F;
			float fade = (1f - t) * flicker;
			int outer = Render.withAlpha(col, Math.round(fade * 190));
			int core = Render.withAlpha(0xFFF0FAFF, Math.round(fade * 255));

			for (int i = 0; i < mainPts.length - 1; i++) {
				float[] a = mainPts[i], b = mainPts[i + 1];
				beamSegment(trans, ms.peek(), a[0], a[1], a[2], b[0], b[1], b[2], 0.16F * fade * scale, outer);
				beamSegment(trans, ms.peek(), a[0], a[1], a[2], b[0], b[1], b[2], 0.065F * fade * scale, core);
			}
			for (float[][] br : branches) {
				for (int k = 0; k < br.length - 1; k++) {
					beamSegment(trans, ms.peek(), br[k][0], br[k][1], br[k][2], br[k + 1][0], br[k + 1][1], br[k + 1][2], 0.055F * fade * scale, outer);
				}
			}
			// Ground electric shockwave
			ring3D(trans, ms.peek(), 24, (0.3F + t * 2.8F) * scale, 0.14F * fade * scale, 0.08F, core);
		}
	}

	// =========================================================================
	// KILL 3: 3D CRYSTAL PRISM SHATTER (compact, crisp proportions)
	// =========================================================================
	private static final class KillCrystalShatter extends VfxInstance {
		final int col;
		final List<Shard> shards;

		KillCrystalShatter(Vec3d origin, float scale, int col) {
			super(origin, scale, 1.25F);
			this.col = col;
			this.shards = makeShards(26, 1.15F, 3.2F, 1.55F, 0.036F, 0.082F, col, 0xFFE8FAFF);
		}

		@Override
		void render(VertexConsumer solid, VertexConsumer trans, MatrixStack ms, float age, float t) {
			if (t < 0.24F) {
				// Compact crystallizing diamond prism before shatter
				float p = t / 0.24F;
				float h = (0.48F * p) * scale;
				float w = (0.24F * p) * scale;
				ms.push();
				ms.translate(0, 0.72F, 0);
				ms.multiply(new Quaternionf().rotateY(age * 9f));
				box(trans, ms.peek(), -w, -h, -w, w, h, w, Render.withAlpha(col, 175));
				box(trans, ms.peek(), -w * 0.55F, -h * 1.15F, -w * 0.55F, w * 0.55F, h * 1.15F, w * 0.55F, Render.withAlpha(0xFFFFFFFF, 225));
				ms.pop();
			} else {
				float st = (t - 0.24F) / 0.76F;
				float sage = age - 0.24F * duration;
				float fade = 1f - st * st;
				ring3D(trans, ms.peek(), 22, (0.22F + st * 1.45F) * scale, 0.065F * fade * scale, 0.72F, Render.withAlpha(col, Math.round(fade * 215)));
				for (Shard sh : shards) {
					float x = sh.vx * sage * scale;
					float rawY = 0.95F + (sh.vy * sage - 6.4F * sage * sage) * scale;
					float y = rawY < 0.08F ? 0.08F + Math.abs(rawY - 0.08F) * 0.25F : rawY;
					float z = sh.vz * sage * scale;
					float s = sh.size * (1f - st * 0.55F) * scale;
					ms.push();
					ms.translate(x, y, z);
					ms.multiply(new Quaternionf().rotateX(sage * sh.rx).rotateY(sage * sh.ry));
					box(solid, ms.peek(), -s * 0.5F, -s * 1.5F, -s * 0.5F, s * 0.5F, s * 1.5F, s * 0.5F, sh.col);
					ms.pop();
				}
			}
		}
	}

	// =========================================================================
	// KILL 4: 3D SAKURA PETAL VORTEX
	// =========================================================================
	private static final class KillSakuraVortex extends VfxInstance {
		final List<Shard> petals;

		KillSakuraVortex(Vec3d origin, float scale) {
			super(origin, scale, 1.75F);
			this.petals = makeShards(34, 0.6F, 1.8F, 1.4F, 0.055F, 0.11F, 0xFFFF88C2, 0xFFFFE6F2);
		}

		@Override
		void render(VertexConsumer solid, VertexConsumer trans, MatrixStack ms, float age, float t) {
			float fade = 1f - t * t;
			ring3D(trans, ms.peek(), 24, (0.35F + t * 2.4F) * scale, 0.09F * fade * scale, 0.08F, Render.withAlpha(0xFFFF9AD0, Math.round(fade * 195)));
			for (int i = 0; i < petals.size(); i++) {
				Shard sh = petals.get(i);
				float a = age * 3.8F + i * 0.55F;
				float rad = (0.45F + t * 1.65F + (i % 4) * 0.14F) * scale;
				float x = (float) Math.cos(a) * rad;
				float z = (float) Math.sin(a) * rad;
				float y = (0.15F + age * (1.2F + (i % 5) * 0.32F)) * scale;
				float s = sh.size * (1f - t * 0.5F) * scale;
				ms.push();
				ms.translate(x, y, z);
				ms.multiply(new Quaternionf().rotateY(a).rotateX(age * sh.rx).rotateZ(age * sh.ry));
				// Thin graceful 3D blossom petal
				box(solid, ms.peek(), -s, -s * 0.18F, -s * 0.55F, s, s * 0.18F, s * 0.55F, sh.col);
				ms.pop();
			}
		}
	}

	// =========================================================================
	// KILL 5: SKY BLADE FINISHER 3D (Colossal greatsword falls from the sky!)
	// =========================================================================
	private static final class KillSkyBlade extends VfxInstance {
		final int col;
		final float yaw;
		final List<Shard> sparks;

		KillSkyBlade(Vec3d origin, float scale, int col) {
			super(origin, scale, 1.55F);
			this.col = col;
			this.yaw = ThreadLocalRandom.current().nextFloat() * 6.283F;
			this.sparks = makeShards(26, 2.0F, 5.5F, 2.2F, 0.045F, 0.105F, col, 0xFFFFE090);
		}

		@Override
		void render(VertexConsumer solid, VertexConsumer trans, MatrixStack ms, float age, float t) {
			float impactT = 0.20F;
			float drop = Math.min(1.0F, t / impactT);
			float yPos = (1.0F - drop * drop) * 9.5F;
			float fade = t > 0.72F ? Math.max(0f, 1f - (t - 0.72F) / 0.28F) : 1.0F;

			// Colossal 3D greatblade slamming point-down into the earth
			ms.push();
			ms.translate(0, yPos, 0);
			ms.multiply(new Quaternionf().rotateY(yaw));
			ms.scale(scale, scale, scale);
			int bladeDark = Render.withAlpha(0xFF1F222C, Math.round(fade * 255));
			int bladeEdge = Render.withAlpha(0xFFE4ECF8, Math.round(fade * 255));
			int runeGlow = Render.withAlpha(col, Math.round(fade * 245));
			VertexConsumer vc = fade >= 0.98F ? solid : trans;
			// Pointed tip & huge blade body
			box(vc, ms.peek(), -0.14F, 0.0F, -0.05F, 0.14F, 0.45F, 0.05F, bladeEdge);
			box(vc, ms.peek(), -0.26F, 0.45F, -0.08F, 0.26F, 2.85F, 0.08F, bladeDark);
			box(vc, ms.peek(), -0.36F, 0.45F, -0.045F, -0.26F, 2.85F, 0.045F, bladeEdge);
			box(vc, ms.peek(), 0.26F, 0.45F, -0.045F, 0.36F, 2.85F, 0.045F, bladeEdge);
			// Glowing rune spine
			box(trans, ms.peek(), -0.05F, 0.35F, -0.10F, 0.05F, 2.75F, 0.10F, runeGlow);
			// Heavy guard & grip
			box(vc, ms.peek(), -0.62F, 2.85F, -0.14F, 0.62F, 3.12F, 0.14F, 0xFF323642);
			box(vc, ms.peek(), -0.09F, 3.12F, -0.09F, 0.09F, 4.05F, 0.09F, 0xFF7B634E);
			box(vc, ms.peek(), -0.16F, 4.05F, -0.16F, 0.16F, 4.28F, 0.16F, 0xFF323642);
			ms.pop();

			// Impact shockwave & soaring sparks after blade hits the ground
			if (t >= impactT) {
				float it = (t - impactT) / (1f - impactT);
				float iage = age - impactT * duration;
				float ifa = 1f - it;
				ring3D(trans, ms.peek(), 28, (0.4F + (1f - (1f - it) * (1f - it)) * 3.6F) * scale, 0.18F * ifa * scale, 0.08F, Render.withAlpha(col, Math.round(ifa * 230)));
				ring3D(trans, ms.peek(), 24, (0.25F + it * 2.2F) * scale, 0.10F * ifa * scale, 0.12F, Render.withAlpha(0xFFFFFFFF, Math.round(ifa * 225)));
				for (Shard sh : sparks) {
					float x = sh.vx * iage * scale;
					float y = Math.max(0.05F, (sh.vy * iage - 5.8F * iage * iage) * scale);
					float z = sh.vz * iage * scale;
					float s = sh.size * ifa * scale;
					box(solid, ms.peek(), x - s, y - s, z - s, x + s, y + s, z + s, sh.col);
				}
			}
		}
	}

	// =========================================================================
	// LOW-LEVEL 3D GEOMETRY HELPERS (Full vertex format + normals + FULL_BRIGHT)
	// =========================================================================
	private static void ring3D(VertexConsumer vc, Entry e, int segs, float r, float thickness, float y, int col) {
		float rIn = Math.max(0.01F, r - thickness * 0.5F);
		float rOut = r + thickness * 0.5F;
		for (int i = 0; i < segs; i++) {
			float a0 = (float) (i * Math.PI * 2.0 / segs);
			float a1 = (float) ((i + 1) * Math.PI * 2.0 / segs);
			ribbonSeg(vc, e, a0, a1, rIn, rOut, rIn, rOut, y, col);
		}
	}

	private static void ribbonSeg(VertexConsumer vc, Entry e, float a0, float a1,
	                              float rIn0, float rOut0, float rIn1, float rOut1, float y, int col) {
		float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
		float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
		quad(vc, e, col, 0, 1, 0,
			c0 * rIn0, y, s0 * rIn0,
			c0 * rOut0, y, s0 * rOut0,
			c1 * rOut1, y, s1 * rOut1,
			c1 * rIn1, y, s1 * rIn1);
	}

	private static void beamSegment(VertexConsumer vc, Entry e, float x1, float y1, float z1, float x2, float y2, float z2, float r, int col) {
		// Crossed 3D ribbon beam so it looks volumetric from every camera angle
		quad(vc, e, col, 0, 0, 1, x1 - r, y1, z1, x1 + r, y1, z1, x2 + r, y2, z2, x2 - r, y2, z2);
		quad(vc, e, col, 1, 0, 0, x1, y1, z1 - r, x1, y1, z1 + r, x2, y2, z2 + r, x2, y2, z2 - r);
		quad(vc, e, col, 0, 1, 0, x1, y1 - r, z1, x1, y1 + r, z1, x2, y2 + r, z2, x2, y2 - r, z2);
	}

	private static void box(VertexConsumer vc, Entry e, float x1, float y1, float z1, float x2, float y2, float z2, int c) {
		float a = Math.min(x1, x2), d = Math.max(x1, x2);
		float b = Math.min(y1, y2), f = Math.max(y1, y2);
		float g = Math.min(z1, z2), h = Math.max(z1, z2);
		quad(vc, e, c, 0, -1, 0, a, b, g, d, b, g, d, b, h, a, b, h);
		quad(vc, e, c, 0, 1, 0, a, f, g, a, f, h, d, f, h, d, f, g);
		quad(vc, e, c, 0, 0, -1, a, b, g, a, f, g, d, f, g, d, b, g);
		quad(vc, e, c, 0, 0, 1, a, b, h, d, b, h, d, f, h, a, f, h);
		quad(vc, e, c, -1, 0, 0, a, b, g, a, b, h, a, f, h, a, f, g);
		quad(vc, e, c, 1, 0, 0, d, b, g, d, f, g, d, f, h, d, b, h);
	}

	private static void quad(VertexConsumer vc, Entry e, int c, float nx, float ny, float nz,
	                         float x1, float y1, float z1, float x2, float y2, float z2,
	                         float x3, float y3, float z3, float x4, float y4, float z4) {
		vc.vertex(e, x1, y1, z1).color(c).texture(0.5F, 0.5F).overlay(OverlayTexture.DEFAULT_UV).light(FULL_BRIGHT).normal(e, nx, ny, nz);
		vc.vertex(e, x2, y2, z2).color(c).texture(0.5F, 0.5F).overlay(OverlayTexture.DEFAULT_UV).light(FULL_BRIGHT).normal(e, nx, ny, nz);
		vc.vertex(e, x3, y3, z3).color(c).texture(0.5F, 0.5F).overlay(OverlayTexture.DEFAULT_UV).light(FULL_BRIGHT).normal(e, nx, ny, nz);
		vc.vertex(e, x4, y4, z4).color(c).texture(0.5F, 0.5F).overlay(OverlayTexture.DEFAULT_UV).light(FULL_BRIGHT).normal(e, nx, ny, nz);
	}
}
