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

/**
 * High-detail 3D Tactical Starfall Drone Airstrike (v2):
 *  - Depth-tested sculpted combat drone with twin spinning rotors, swept wings, canopy visor, glowing thruster & red laser designator
 *  - Rotating holographic 3D target lock reticle directly on the defeated enemy
 *  - Launches 2 glowing 3D micro-missiles with luminous trails before banking away
 *  - Triggers our custom 3D explosion VFX (zero vanilla particles required!)
 */
public final class DroneKillFlight {
	private static final int FULL_BRIGHT = 15728880;
	private static final int LAUNCH_TICK = 10;
	private static final int IMPACT_TICK = 18;
	private static final int EXIT_TICK = 28;

	private final LivingEntity target;
	private final float strength;
	private final float size;
	private final Vec3d start;
	private final Vec3d exitPoint;
	private Vec3d impact;
	private Vec3d prevDrone, curDrone;
	private Vec3d prevDir, curDir;
	private Vec3d missileLaunchPos;
	private int age;
	private boolean exploded;

	public DroneKillFlight(LivingEntity target, LivingEntity viewer, float strength, boolean fromRight) {
		this.target = target;
		this.strength = strength;
		this.size = 0.95F + 0.22F * (float) Math.sqrt(strength);
		this.impact = center(target);
		Vec3d away = viewer == null ? Vec3d.ZERO : this.impact.subtract(viewer.getEntityPos()).multiply(1.0, 0.0, 1.0).normalize();
		if (away.lengthSquared() < 0.01) away = new Vec3d(0.0, 0.0, 1.0);

		double side = fromRight ? 4.4 : -4.4;
		this.start = this.impact.add(away.x * 4.0 - away.z * side, 5.2, away.z * 4.0 + away.x * side);
		this.exitPoint = this.impact.add(-away.x * 4.8 + away.z * (side * 0.7), 6.5, -away.z * 4.8 - away.x * (side * 0.7));
		this.prevDrone = this.curDrone = this.start;
		this.prevDir = this.curDir = this.impact.subtract(this.start).normalize();
		this.missileLaunchPos = this.start;
	}

	private static Vec3d center(LivingEntity target) {
		return new Vec3d(target.getX(), target.getBodyY(0.5), target.getZ());
	}

	/** @return true when impact happens on this tick (caller plays sound & triggers custom 3D explosion). */
	public boolean tick() {
		if (!this.target.isRemoved() && !this.exploded) {
			this.impact = center(this.target);
		}
		this.age++;
		this.prevDrone = this.curDrone;
		this.prevDir = this.curDir;

		// Smooth swooping flight path: dive toward firing point above target, then climb out on a bank
		double u = Math.min(1.0, this.age / (double) EXIT_TICK);
		Vec3d firingApex = this.impact.add(0.0, 2.65, 0.0);
		// Quadratic Bezier curve through firingApex
		double omt = 1.0 - u;
		this.curDrone = this.start.multiply(omt * omt)
			.add(firingApex.multiply(2.0 * omt * u))
			.add(this.exitPoint.multiply(u * u));
		Vec3d delta = this.curDrone.subtract(this.prevDrone);
		if (delta.lengthSquared() > 1e-6) this.curDir = delta.normalize();

		if (this.age == LAUNCH_TICK) {
			this.missileLaunchPos = this.curDrone;
		}
		if (this.age == IMPACT_TICK && !this.exploded) {
			this.exploded = true;
			return true;
		}
		return false;
	}

	public boolean justLaunched() {
		return this.age == LAUNCH_TICK;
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

	public void render(WorldRenderContext context, float partial) {
		Vec3d cam = context.worldState().cameraRenderState.pos;
		Vec3d droneWorld = this.prevDrone.lerp(this.curDrone, partial);
		Vec3d dir = this.prevDir.lerp(this.curDir, partial).normalize();
		float tAge = this.age + partial;
		float fadeOut = tAge > EXIT_TICK - 5f ? Math.max(0f, (EXIT_TICK - tAge) / 5f) : Math.min(1f, tAge / 3f);

		VertexConsumer solid = context.consumers().getBuffer(RenderLayers.entityCutoutNoCull(Cosmetics.white()));
		VertexConsumer trans = context.consumers().getBuffer(RenderLayers.entityTranslucent(Cosmetics.white()));
		MatrixStack ms = context.matrices();

		// 1. Holographic 3D targeting reticle on the enemy until impact
		if (tAge < IMPACT_TICK) {
			ms.push();
			Vec3d imp = this.impact.subtract(cam);
			ms.translate(imp.x, imp.y - 0.42, imp.z);
			ms.multiply(new Quaternionf().rotateY(tAge * 0.24F));
			float lock = Math.min(1f, tAge / 6f);
			float r = (1.15F - lock * 0.35F) * (float) Math.sqrt(strength);
			int retCol = Render.withAlpha(0xFFFF3648, Math.round(215 * lock));
			ring(trans, ms.peek(), 24, r, 0.065F, retCol);
			// Crosshair ticks
			for (int k = 0; k < 4; k++) {
				ms.push();
				ms.multiply(new Quaternionf().rotateY(k * 1.5708F));
				box(trans, ms.peek(), r * 0.65F, 0f, -0.025F, r * 1.18F, 0.03F, 0.025F, retCol);
				ms.pop();
			}
			ms.pop();

			// Red laser designator beam from drone nose to target
			if (tAge < LAUNCH_TICK + 2) {
				ms.push();
				Vec3d p1 = droneWorld.subtract(cam);
				Vec3d p2 = this.impact.subtract(cam);
				beam(trans, ms.peek(), (float) p1.x, (float) p1.y, (float) p1.z, (float) p2.x, (float) p2.y, (float) p2.z, 0.022F, 0xCCFF2838);
				ms.pop();
			}
		}

		// 2. Twin glowing 3D micro-missiles streaking from drone to target (LAUNCH_TICK..IMPACT_TICK)
		if (tAge >= LAUNCH_TICK && tAge <= IMPACT_TICK) {
			float mt = (tAge - LAUNCH_TICK) / (float) (IMPACT_TICK - LAUNCH_TICK);
			Vec3d right = new Vec3d(-dir.z, 0, dir.x).normalize();
			for (int side = -1; side <= 1; side += 2) {
				Vec3d mStart = this.missileLaunchPos.add(right.multiply(side * 0.38 * this.size));
				Vec3d mPos = mStart.lerp(this.impact, mt * mt * 0.35 + mt * 0.65);
				Vec3d mTail = mStart.lerp(this.impact, Math.max(0.0, mt - 0.28));
				Vec3d mp = mPos.subtract(cam);
				Vec3d mtp = mTail.subtract(cam);
				beam(trans, ms.peek(), (float) mtp.x, (float) mtp.y, (float) mtp.z, (float) mp.x, (float) mp.y, (float) mp.z, 0.055F, 0xCCFF9028);
				beam(trans, ms.peek(), (float) mtp.x, (float) mtp.y, (float) mtp.z, (float) mp.x, (float) mp.y, (float) mp.z, 0.026F, 0xF0FFF4C8);
				ms.push();
				ms.translate(mp.x, mp.y, mp.z);
				box(solid, ms.peek(), -0.055F, -0.055F, -0.055F, 0.055F, 0.055F, 0.055F, 0xFFFFF0B8);
				ms.pop();
			}
		}

		// 3. Sculpted 3D Starfall Combat Drone with spinning rotors & jet plume
		ms.push();
		try {
			Vec3d pos = droneWorld.subtract(cam);
			ms.translate(pos.x, pos.y, pos.z);
			float bank = (float) Math.sin((tAge / EXIT_TICK) * Math.PI) * 0.35F;
			ms.multiply(new Quaternionf()
				.rotateY((float) Math.atan2(dir.x, dir.z))
				.rotateX((float) (-Math.asin(Math.max(-0.98, Math.min(0.98, dir.y)))))
				.rotateZ(bank));
			ms.scale(this.size, this.size, this.size);

			VertexConsumer bodyVc = fadeOut >= 0.95F ? solid : trans;
			int alpha = Math.round(fadeOut * 255);
			int hull = Render.withAlpha(0xFF20283A, alpha);
			int armor = Render.withAlpha(0xFF33425E, alpha);
			int dark = Render.withAlpha(0xFF111622, alpha);
			int visor = Render.withAlpha(0xFF4CF4FF, alpha);
			int navRed = Render.withAlpha(0xFFFF384C, alpha);
			int thruster = Render.withAlpha(0xFFFF9830, Math.round(fadeOut * 235));

			// Fuselage + armored upper spine + glowing scanner visor
			box(bodyVc, ms.peek(), -0.14F, -0.06F, -0.45F, 0.14F, 0.12F, 0.42F, hull);
			box(bodyVc, ms.peek(), -0.10F, 0.12F, -0.32F, 0.10F, 0.18F, 0.25F, armor);
			box(bodyVc, ms.peek(), -0.09F, -0.03F, 0.42F, 0.09F, 0.08F, 0.62F, dark);
			box(bodyVc, ms.peek(), -0.085F, 0.02F, 0.38F, 0.085F, 0.10F, 0.56F, visor);

			// Swept stealth wings + wingtip lights + underwing rocket pods + spinning rotors
			for (int s = -1; s <= 1; s += 2) {
				box(bodyVc, ms.peek(), s * 0.14F, 0.01F, -0.36F, s * 0.54F, 0.06F, 0.12F, armor);
				box(bodyVc, ms.peek(), s * 0.50F, 0.01F, -0.44F, s * 0.78F, 0.05F, -0.08F, hull);
				// Vertical stealth winglet
				box(bodyVc, ms.peek(), s * 0.74F, 0.04F, -0.42F, s * 0.79F, 0.22F, -0.22F, dark);
				box(bodyVc, ms.peek(), s * 0.74F, 0.18F, -0.38F, s * 0.80F, 0.24F, -0.26F, navRed);
				// Underwing missile pylon
				box(bodyVc, ms.peek(), s * 0.34F, -0.09F, -0.14F, s * 0.42F, 0.01F, 0.12F, dark);
				// Spinning turbo-rotor above wing
				ms.push();
				ms.translate(s * 0.46F, 0.09F, -0.12F);
				ms.multiply(new Quaternionf().rotateY(tAge * 1.65F * s));
				int rotCol = Render.withAlpha(0xBB9CEEFF, alpha);
				box(trans, ms.peek(), -0.20F, -0.008F, -0.025F, 0.20F, 0.008F, 0.025F, rotCol);
				box(trans, ms.peek(), -0.025F, -0.008F, -0.20F, 0.025F, 0.008F, 0.20F, rotCol);
				ms.pop();
			}

			// Glowing volumetric 3D jet afterburner exhaust plume
			float flameLen = 0.35F + 0.16F * (float) Math.sin(tAge * 3.5F);
			box(trans, ms.peek(), -0.065F, -0.02F, -0.45F - flameLen, 0.065F, 0.08F, -0.45F, thruster);
			box(trans, ms.peek(), -0.032F, 0.005F, -0.45F - flameLen * 0.65F, 0.032F, 0.055F, -0.45F, Render.withAlpha(0xFFFFF4C8, alpha));
		} finally {
			ms.pop();
		}
	}

	private static void ring(VertexConsumer vc, Entry e, int segs, float r, float thick, int col) {
		float rIn = Math.max(0.01F, r - thick * 0.5F), rOut = r + thick * 0.5F;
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
