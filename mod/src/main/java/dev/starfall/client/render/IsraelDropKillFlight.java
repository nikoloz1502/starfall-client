package dev.starfall.client.render;

import dev.starfall.client.cosmetics.Cosmetics;
import dev.starfall.client.util.Render;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.util.math.MatrixStack.Entry;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;

/**
 * Israel Mode Kill Effect ("Израильский десант 3D"):
 *  - A blue-and-white 3D aircraft flies overhead across the sky
 *  - A 3D Israel character jumps out of the plane, flips head-first & rockets straight into the target!
 *  - On head-first impact, triggers a massive 3D Nuclear Mushroom Explosion + loud nuclear explosion sound!
 */
public final class IsraelDropKillFlight {
	private static final int FULL_BRIGHT = 15728880;
	private static final int JUMP_TICK = 10;
	private static final int IMPACT_TICK = 24;
	private static final int EXIT_TICK = 36;

	@Nullable
	private final LivingEntity target;
	private final float strength;
	private final Vec3d planeStart;
	private final Vec3d planeEnd;
	private final Vec3d dropPoint;
	private Vec3d impact;
	private Vec3d prevPlane, curPlane;
	private Vec3d prevDiver, curDiver;
	private int age;
	private boolean exploded;

	public IsraelDropKillFlight(@Nullable LivingEntity target, Vec3d fallbackPos, @Nullable LivingEntity viewer, float strength, boolean fromRight) {
		this.target = target;
		this.strength = strength;
		this.impact = target != null ? new Vec3d(target.getX(), target.getBodyY(0.5), target.getZ()) : fallbackPos;

		Vec3d dir = viewer == null ? new Vec3d(1, 0, 0)
			: this.impact.subtract(viewer.getEntityPos()).multiply(1, 0, 1).normalize();
		if (dir.lengthSquared() < 0.01) dir = new Vec3d(1, 0, 0);
		Vec3d side = new Vec3d(-dir.z, 0, dir.x).multiply(fromRight ? 1.0 : -1.0);

		this.dropPoint = this.impact.add(0, 11.5, 0);
		this.planeStart = this.dropPoint.add(side.multiply(-15.0));
		this.planeEnd = this.dropPoint.add(side.multiply(22.0));
		this.prevPlane = this.curPlane = this.planeStart;
		this.prevDiver = this.curDiver = this.dropPoint;
	}

	/** @return true on the exact head-first impact tick (caller triggers NuclearExplosion3D + nuke_boom.wav). */
	public boolean tick() {
		if (this.target != null && !this.target.isRemoved() && !this.exploded) {
			this.impact = new Vec3d(this.target.getX(), this.target.getBodyY(0.5), this.target.getZ());
		}
		this.age++;
		this.prevPlane = this.curPlane;
		this.prevDiver = this.curDiver;

		double pu = Math.min(1.0, this.age / (double) EXIT_TICK);
		this.curPlane = this.planeStart.lerp(this.planeEnd, pu);

		if (this.age == JUMP_TICK) {
			this.prevDiver = this.curDiver = this.curPlane.add(0, -0.5, 0);
		} else if (this.age > JUMP_TICK && this.age <= IMPACT_TICK) {
			double du = (this.age - JUMP_TICK) / (double) (IMPACT_TICK - JUMP_TICK);
			// Accelerate rapidly downward head-first!
			double accel = du * du * 0.72 + du * 0.28;
			this.curDiver = this.dropPoint.lerp(this.impact, accel);
		}

		if (this.age == IMPACT_TICK && !this.exploded) {
			this.exploded = true;
			return true;
		}
		return false;
	}

	public boolean isDone() {
		return this.age >= EXIT_TICK;
	}

	public Vec3d impact() {
		return this.impact;
	}

	public float strength() {
		return this.strength;
	}

	public void render(WorldRenderContext ctx, float partial) {
		Vec3d cam = ctx.worldState().cameraRenderState.pos;
		VertexConsumer solid = ctx.consumers().getBuffer(RenderLayers.entityCutoutNoCull(Cosmetics.white()));
		VertexConsumer trans = ctx.consumers().getBuffer(RenderLayers.entityTranslucent(Cosmetics.white()));
		MatrixStack ms = ctx.matrices();
		float tAge = this.age + partial;

		// 1. Blue-and-white 3D Airplane flying overhead
		Vec3d pPos = this.prevPlane.lerp(this.curPlane, partial);
		Vec3d pDir = this.planeEnd.subtract(this.planeStart).normalize();
		float fade = tAge > EXIT_TICK - 6f ? Math.max(0f, (EXIT_TICK - tAge) / 6f) : Math.min(1f, tAge / 3f);
		if (fade > 0.02f) {
			ms.push();
			Vec3d rel = pPos.subtract(cam);
			ms.translate(rel.x, rel.y, rel.z);
			ms.multiply(new Quaternionf().rotateY((float) Math.atan2(pDir.x, pDir.z)));
			ms.scale(1.45f, 1.45f, 1.45f);
			int alpha = Math.round(fade * 255);
			int white = Render.withAlpha(0xFFF6FAFF, alpha);
			int blue = Render.withAlpha(0xFF0052CC, alpha);
			int glass = Render.withAlpha(0xFF66D8FF, alpha);
			// Fuselage + cockpit + blue stripes
			box(solid, ms.peek(), -0.22f, -0.20f, -1.25f, 0.22f, 0.24f, 1.15f, white);
			box(solid, ms.peek(), -0.16f, -0.14f, 1.15f, 0.16f, 0.16f, 1.55f, white);
			box(solid, ms.peek(), -0.23f, 0.00f, -1.20f, 0.23f, 0.08f, 1.10f, blue);
			box(solid, ms.peek(), -0.14f, 0.08f, 0.95f, 0.14f, 0.22f, 1.32f, glass);
			// Main wings + blue tips + jet engines
			box(solid, ms.peek(), -1.75f, -0.04f, -0.28f, 1.75f, 0.05f, 0.36f, white);
			box(solid, ms.peek(), -1.76f, -0.045f, -0.28f, -1.42f, 0.055f, 0.34f, blue);
			box(solid, ms.peek(), 1.42f, -0.045f, -0.28f, 1.76f, 0.055f, 0.34f, blue);
			box(solid, ms.peek(), -0.82f, -0.20f, -0.10f, -0.58f, -0.02f, 0.42f, blue);
			box(solid, ms.peek(), 0.58f, -0.20f, -0.10f, 0.82f, -0.02f, 0.42f, blue);
			// Tail fin with blue stripe
			box(solid, ms.peek(), -0.68f, 0.02f, -1.22f, 0.68f, 0.08f, -0.90f, white);
			box(solid, ms.peek(), -0.04f, 0.20f, -1.24f, 0.04f, 0.82f, -0.82f, white);
			box(solid, ms.peek(), -0.05f, 0.44f, -1.16f, 0.05f, 0.64f, -0.92f, blue);
			// Twin contrails
			box(trans, ms.peek(), -0.74f, -0.12f, -2.4f, -0.66f, -0.06f, -0.10f, Render.withAlpha(0x88EBF6FF, alpha));
			box(trans, ms.peek(), 0.66f, -0.12f, -2.4f, 0.74f, -0.06f, -0.10f, Render.withAlpha(0x88EBF6FF, alpha));
			ms.pop();
		}

		// 2. Israel character diving HEAD-FIRST straight into the target (JUMP_TICK..IMPACT_TICK)
		if (tAge >= JUMP_TICK && tAge <= IMPACT_TICK) {
			Vec3d dPos = this.prevDiver.lerp(this.curDiver, partial);
			Vec3d dRel = dPos.subtract(cam);
			// Blue-white speed streak trailing upward
			Vec3d streakTop = dPos.add(0, 1.8, 0).subtract(cam);
			beam(trans, ms.peek(), (float) streakTop.x, (float) streakTop.y, (float) streakTop.z,
				(float) dRel.x, (float) dRel.y, (float) dRel.z, 0.12f, 0xA83399FF);
			beam(trans, ms.peek(), (float) streakTop.x, (float) streakTop.y, (float) streakTop.z,
				(float) dRel.x, (float) dRel.y, (float) dRel.z, 0.05f, 0xE0FFFFFF);

			ms.push();
			ms.translate(dRel.x, dRel.y, dRel.z);
			// Flip completely head-first downward (rotateX = PI) + heroic aerodynamic spin!
			ms.multiply(new Quaternionf().rotateX((float) Math.PI).rotateY(tAge * 0.65f));
			ms.scale(1.15f, 1.15f, 1.15f);

			int white = 0xFFF8FBFF, blue = 0xFF0052CC, skin = 0xFFF2C8A2, dark = 0xFF1D2434;
			// Head pointing straight into the ground (+Y in flipped space = downward!)
			box(solid, ms.peek(), -0.18f, 0.42f, -0.18f, 0.18f, 0.78f, 0.18f, skin);
			box(solid, ms.peek(), -0.14f, 0.76f, -0.14f, 0.14f, 0.84f, 0.14f, blue); // kippah on top of head!
			// Blue-and-white torso
			box(solid, ms.peek(), -0.20f, -0.06f, -0.11f, 0.20f, 0.42f, 0.11f, white);
			box(solid, ms.peek(), -0.21f, 0.26f, -0.12f, 0.21f, 0.34f, 0.12f, blue);
			box(solid, ms.peek(), -0.21f, 0.04f, -0.12f, 0.21f, 0.12f, 0.12f, blue);
			// Arms swept back aerodynamically like a torpedo
			box(solid, ms.peek(), -0.32f, -0.26f, -0.09f, -0.20f, 0.36f, 0.09f, white);
			box(solid, ms.peek(), 0.20f, -0.26f, -0.09f, 0.32f, 0.36f, 0.09f, white);
			// Legs trailing behind
			box(solid, ms.peek(), -0.16f, -0.52f, -0.09f, -0.02f, -0.06f, 0.09f, dark);
			box(solid, ms.peek(), 0.02f, -0.52f, -0.09f, 0.16f, -0.06f, 0.09f, dark);
			ms.pop();
		}
	}

	private static void beam(VertexConsumer vc, Entry e, float x1, float y1, float z1, float x2, float y2, float z2, float r, int col) {
		quad(vc, e, col, 0, 0, 1, x1 - r, y1, z1, x1 + r, y1, z1, x2 + r, y2, z2, x2 - r, y2, z2);
		quad(vc, e, col, 1, 0, 0, x1, y1, z1 - r, x1, y1, z1 + r, x2, y2, z2 + r, x2, y2, z2 - r);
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
		vc.vertex(e, x1, y1, z1).color(c).texture(0.5f, 0.5f).overlay(OverlayTexture.DEFAULT_UV).light(FULL_BRIGHT).normal(e, nx, ny, nz);
		vc.vertex(e, x2, y2, z2).color(c).texture(0.5f, 0.5f).overlay(OverlayTexture.DEFAULT_UV).light(FULL_BRIGHT).normal(e, nx, ny, nz);
		vc.vertex(e, x3, y3, z3).color(c).texture(0.5f, 0.5f).overlay(OverlayTexture.DEFAULT_UV).light(FULL_BRIGHT).normal(e, nx, ny, nz);
		vc.vertex(e, x4, y4, z4).color(c).texture(0.5f, 0.5f).overlay(OverlayTexture.DEFAULT_UV).light(FULL_BRIGHT).normal(e, nx, ny, nz);
	}
}
