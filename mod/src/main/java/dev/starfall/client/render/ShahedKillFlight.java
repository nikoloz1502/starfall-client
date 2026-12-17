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
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.List;

/**
 * 3D Delta-Wing Loitering UAV ("Shahed") Kill Effect:
 *  - Sculpted 3D delta-wing airframe with tapered nose cone, twin vertical wingtip fins,
 *    rear pusher propeller spinning at high RPM, glowing exhaust & volumetric smoke contrail
 *  - Swoops in from high altitude and dives directly into the defeated mob/player
 *  - Detonates on direct contact with a massive 3D fireball + loud HD sound!
 */
public final class ShahedKillFlight {
	private static final int FULL_BRIGHT = 15728880;
	private static final int IMPACT_TICK = 24; // ~1.20s dive matching shahed_dive.wav

	private final LivingEntity target;
	private final float strength;
	private final float size;
	private final Vec3d start;
	private final Vec3d apex;
	private Vec3d impact;
	private Vec3d prevPos, curPos;
	private Vec3d prevDir, curDir;
	private final List<Vec3d> trail = new ArrayList<>();
	private int age;
	private boolean exploded;

	public ShahedKillFlight(LivingEntity target, LivingEntity viewer, float strength, boolean fromRight) {
		this.target = target;
		this.strength = strength;
		this.size = 1.05f + 0.25f * (float) Math.sqrt(strength);
		this.impact = center(target);

		Vec3d away = viewer == null ? Vec3d.ZERO : this.impact.subtract(viewer.getEntityPos()).multiply(1.0, 0.0, 1.0).normalize();
		if (away.lengthSquared() < 0.01) away = new Vec3d(0.0, 0.0, 1.0);
		double side = fromRight ? 9.5 : -9.5;
		// Starts high & distant, banks over into a steep terminal dive straight into the target
		this.start = this.impact.add(away.x * 11.0 - away.z * side, 12.5, away.z * 11.0 + away.x * side);
		this.apex = this.impact.add(away.x * 4.5 - away.z * (side * 0.35), 7.8, away.z * 4.5 + away.x * (side * 0.35));
		this.prevPos = this.curPos = this.start;
		this.prevDir = this.curDir = this.apex.subtract(this.start).normalize();
	}

	private static Vec3d center(LivingEntity target) {
		return new Vec3d(target.getX(), target.getBodyY(0.48), target.getZ());
	}

	/** @return true on the exact impact tick so caller triggers massive 3D explosion & loud boom sound. */
	public boolean tick() {
		if (!this.target.isRemoved() && !this.exploded) {
			this.impact = center(this.target);
		}
		this.age++;
		this.prevPos = this.curPos;
		this.prevDir = this.curDir;

		// Accelerate steeply into the terminal dive (ease-in curve)
		double raw = Math.min(1.0, this.age / (double) IMPACT_TICK);
		double u = raw * 0.55 + raw * raw * 0.45;
		double omt = 1.0 - u;
		this.curPos = this.start.multiply(omt * omt)
			.add(this.apex.multiply(2.0 * omt * u))
			.add(this.impact.multiply(u * u));

		Vec3d d = this.curPos.subtract(this.prevPos);
		if (d.lengthSquared() > 1e-6) this.curDir = d.normalize();

		this.trail.add(this.curPos);
		if (this.trail.size() > 18) this.trail.remove(0);

		if (this.age >= IMPACT_TICK && !this.exploded) {
			this.exploded = true;
			return true;
		}
		return false;
	}

	public boolean isDone() {
		return this.exploded;
	}

	public Vec3d impact() {
		return this.impact;
	}

	public float strength() {
		return this.strength;
	}

	public void render(WorldRenderContext context, float partial) {
		if (this.exploded) return;
		Vec3d cam = context.worldState().cameraRenderState.pos;
		Vec3d pos = this.prevPos.lerp(this.curPos, partial);
		Vec3d dir = this.prevDir.lerp(this.curDir, partial).normalize();
		float tAge = this.age + partial;
		float fadeIn = Math.min(1f, tAge / 2.5f);

		VertexConsumer solid = context.consumers().getBuffer(RenderLayers.entityCutoutNoCull(Cosmetics.white()));
		VertexConsumer trans = context.consumers().getBuffer(RenderLayers.entityTranslucent(Cosmetics.white()));
		MatrixStack ms = context.matrices();

		// 1. Faint white-gray engine smoke trail behind tail
		for (int i = 1; i < this.trail.size(); i++) {
			float frac = (float) i / this.trail.size();
			Vec3d p1 = this.trail.get(i - 1).subtract(cam);
			Vec3d p2 = this.trail.get(i).subtract(cam);
			int sc = Render.withAlpha(0xFFD6DCE4, Math.round(frac * 130 * fadeIn));
			beam(trans, ms.peek(), (float) p1.x, (float) p1.y, (float) p1.z, (float) p2.x, (float) p2.y, (float) p2.z, 0.045f + (1f - frac) * 0.05f, sc);
		}

		// 2. Red danger warning ring tightening on the target right before impact
		if (tAge > 4f) {
			ms.push();
			Vec3d imp = this.impact.subtract(cam);
			ms.translate(imp.x, imp.y - 0.42, imp.z);
			float prog = Math.min(1f, tAge / (float) IMPACT_TICK);
			float r = (1.6f - prog * 0.85f) * (float) Math.sqrt(strength);
			int warnCol = Render.withAlpha(0xFFFF3A28, Math.round((100 + 140 * prog) * (0.65f + 0.35f * (float) Math.sin(tAge * 1.8f))));
			ring(trans, ms.peek(), 24, r, 0.07f, warnCol);
			ms.pop();
		}

		// 3. Sculpted 3D Delta-Wing UAV Airframe
		ms.push();
		try {
			Vec3d rp = pos.subtract(cam);
			ms.translate(rp.x, rp.y, rp.z);
			float roll = (float) Math.sin((tAge / IMPACT_TICK) * Math.PI) * 0.28f;
			ms.multiply(new Quaternionf()
				.rotateY((float) Math.atan2(dir.x, dir.z))
				.rotateX((float) (-Math.asin(Math.max(-0.99, Math.min(0.99, dir.y)))))
				.rotateZ(roll));
			ms.scale(this.size, this.size, this.size);

			int alpha = Math.round(fadeIn * 255);
			int hull = Render.withAlpha(0xFFC8CCD2, alpha);       // light matte gray composite
			int shade = Render.withAlpha(0xFF9EA5AE, alpha);      // darker panel shading
			int dark = Render.withAlpha(0xFF2B3038, alpha);       // engine block / intakes / tips
			int nose = Render.withAlpha(0xFF3A3F48, alpha);       // dark warhead nose cone
			int stripe = Render.withAlpha(0xFFE04838, alpha);     // subtle warning band

			// Central tubular fuselage + tapered nose cone (+Z is forward!)
			box(solid, ms.peek(), -0.10f, -0.07f, -0.62f, 0.10f, 0.09f, 0.52f, hull);
			box(solid, ms.peek(), -0.075f, -0.055f, 0.52f, 0.075f, 0.07f, 0.78f, hull);
			box(solid, ms.peek(), -0.048f, -0.036f, 0.78f, 0.048f, 0.045f, 0.96f, nose);
			// Red fuselage band near nose
			box(solid, ms.peek(), -0.082f, -0.06f, 0.44f, 0.082f, 0.075f, 0.52f, stripe);

			// Iconic wide triangular delta wing (7 stepped tapered airfoil sections)
			int steps = 7;
			for (int i = 0; i < steps; i++) {
				float f0 = i / (float) steps;
				float f1 = (i + 1) / (float) steps;
				float z0 = -0.58f + f0 * 1.12f;
				float z1 = -0.58f + f1 * 1.12f;
				float halfSpan = 0.88f * (1f - f0 * 0.86f);
				int wCol = (i % 2 == 0) ? hull : shade;
				box(solid, ms.peek(), -halfSpan, -0.025f, z0, halfSpan, 0.028f, z1, wCol);
			}

			// Twin vertical wingtip stabilizer endplates (characteristic delta-wing silhouette)
			for (int s = -1; s <= 1; s += 2) {
				float wx = s * 0.86f;
				box(solid, ms.peek(), wx - 0.022f, -0.14f, -0.62f, wx + 0.022f, 0.24f, -0.26f, dark);
				box(solid, ms.peek(), wx - 0.018f, -0.08f, -0.26f, wx + 0.018f, 0.14f, -0.12f, shade);
			}

			// Rear 2-stroke engine cowling + hot exhaust glow + fast-spinning pusher propeller!
			box(solid, ms.peek(), -0.09f, -0.065f, -0.76f, 0.09f, 0.08f, -0.62f, dark);
			box(trans, ms.peek(), -0.04f, -0.02f, -0.84f, 0.04f, 0.04f, -0.74f, Render.withAlpha(0xFFFF9A38, Math.round(fadeIn * 210)));

			ms.push();
			ms.translate(0f, 0.008f, -0.79f);
			ms.multiply(new Quaternionf().rotateZ(tAge * 3.8f));
			box(solid, ms.peek(), -0.26f, -0.024f, -0.015f, 0.26f, 0.024f, 0.015f, dark);
			box(trans, ms.peek(), -0.27f, -0.065f, -0.008f, 0.27f, 0.065f, 0.008f, Render.withAlpha(0x70DCE6F2, alpha));
			ms.pop();
		} finally {
			ms.pop();
		}
	}

	private static void ring(VertexConsumer vc, Entry e, int segs, float r, float thick, int col) {
		float rIn = Math.max(0.01f, r - thick * 0.5f), rOut = r + thick * 0.5f;
		for (int i = 0; i < segs; i++) {
			float a0 = (float) (i * Math.PI * 2.0 / segs);
			float a1 = (float) ((i + 1) * Math.PI * 2.0 / segs);
			float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
			float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
			quad(vc, e, col, 0, 1, 0, c0 * rIn, 0, s0 * rIn, c0 * rOut, 0, s0 * rOut, c1 * rOut, 0, s1 * rOut, c1 * rIn, 0, s1 * rIn);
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
		vc.vertex(e, x1, y1, z1).color(c).texture(0.5F, 0.5F).overlay(OverlayTexture.DEFAULT_UV).light(FULL_BRIGHT).normal(e, nx, ny, nz);
		vc.vertex(e, x2, y2, z2).color(c).texture(0.5F, 0.5F).overlay(OverlayTexture.DEFAULT_UV).light(FULL_BRIGHT).normal(e, nx, ny, nz);
		vc.vertex(e, x3, y3, z3).color(c).texture(0.5F, 0.5F).overlay(OverlayTexture.DEFAULT_UV).light(FULL_BRIGHT).normal(e, nx, ny, nz);
		vc.vertex(e, x4, y4, z4).color(c).texture(0.5F, 0.5F).overlay(OverlayTexture.DEFAULT_UV).light(FULL_BRIGHT).normal(e, nx, ny, nz);
	}
}
