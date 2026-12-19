package dev.starfall.client.render;

import dev.starfall.client.cosmetics.Cosmetics;
import dev.starfall.client.util.Render;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.util.math.MatrixStack.Entry;
import net.minecraft.util.math.Vec3d;
import org.joml.Quaternionf;

import java.util.ArrayDeque;
import java.util.Iterator;

/**
 * Colossal 3D Nuclear Mushroom Cloud Explosion VFX (synced with friends when enabled!):
 *  - Blinding white flash core -> expanding fireball dome
 *  - Rising blazing mushroom stem + swirling toroidal fire/smoke cap
 *  - Wilson condensation ring + giant ground shockwave + radial embers
 */
public final class NuclearExplosion3D {
	private static final int FULL_BRIGHT = 15728880;
	private static final float DURATION_SEC = 4.6f;

	private static final class Blast {
		final Vec3d pos;
		final float scale;
		final long startNs;

		Blast(Vec3d pos, float scale) {
			this.pos = pos;
			this.scale = scale;
			this.startNs = System.nanoTime();
		}
	}

	private static final ArrayDeque<Blast> BLASTS = new ArrayDeque<>();

	private NuclearExplosion3D() {
	}

	public static void spawn(Vec3d pos, float scale) {
		if (BLASTS.size() >= 6) BLASTS.removeFirst();
		BLASTS.addLast(new Blast(pos, Math.max(0.5f, Math.min(3.5f, scale))));
	}

	public static void clear() {
		BLASTS.clear();
	}

	public static void render(WorldRenderContext ctx) {
		if (BLASTS.isEmpty()) return;
		long now = System.nanoTime();
		Vec3d cam = ctx.worldState().cameraRenderState.pos;
		VertexConsumer vc = ctx.consumers().getBuffer(RenderLayers.entityTranslucent(Cosmetics.white()));
		MatrixStack ms = ctx.matrices();

		Iterator<Blast> it = BLASTS.iterator();
		while (it.hasNext()) {
			Blast b = it.next();
			float age = (now - b.startNs) / 1e9f;
			if (age >= DURATION_SEC) {
				it.remove();
				continue;
			}
			renderBlast(vc, ms, cam, b, age);
		}
	}

	private static void renderBlast(VertexConsumer vc, MatrixStack ms, Vec3d cam, Blast b, float age) {
		float u = age / DURATION_SEC;
		float fade = u > 0.68f ? Math.max(0f, (1f - u) / 0.32f) : Math.min(1f, age / 0.08f);
		float s = b.scale;

		ms.push();
		try {
			ms.translate(b.pos.x - cam.x, b.pos.y - cam.y, b.pos.z - cam.z);

			// 1. Blinding initial flash core (0..0.55s)
			if (age < 0.60f) {
				float f = 1f - age / 0.60f;
				float fr = (1.6f + (1f - f) * 4.5f) * s;
				int fc = Render.withAlpha(0xFFFFFFFF, Math.round(235 * f));
				cube(vc, ms.peek(), 0, fr * 0.45f, 0, fr, fr * 0.9f, fr, fc);
			}

			// 2. Massive expanding ground shockwave ring
			if (age < 2.2f) {
				float sw = age / 2.2f;
				float r = (1.2f + (float) Math.pow(sw, 0.72) * 14.5f) * s;
				float swAlpha = (1f - sw) * (1f - sw);
				int sc1 = Render.withAlpha(0xFFFFD878, Math.round(215 * swAlpha));
				int sc2 = Render.withAlpha(0xFFFFFFFF, Math.round(180 * swAlpha));
				ring(vc, ms.peek(), 32, r, 0.65f * s, 0.14f, sc1);
				ring(vc, ms.peek(), 32, r * 0.92f, 0.25f * s, 0.22f, sc2);
			}

			// 3. Rising nuclear stem column (grows to ~13 blocks tall!)
			float rise = Render.easeOut(Math.min(1f, age / 1.55f));
			float stemH = (1.8f + rise * 11.2f) * s;
			int stemSegs = 8;
			for (int i = 0; i < stemSegs; i++) {
				float frac = i / (float) stemSegs;
				float y0 = frac * stemH;
				float y1 = ((i + 1) / (float) stemSegs) * stemH;
				float rad = (1.65f - frac * 0.65f + (float) Math.sin(frac * Math.PI) * 0.35f) * s * (0.65f + 0.35f * rise);
				int col = Render.lerpColor(0xFFFF7A26, 0xFF52443E, Math.min(1f, u * 1.15f + frac * 0.25f));
				int a = Math.round(fade * (210 - frac * 35));
				ms.push();
				ms.multiply(new Quaternionf().rotateY(age * 0.45f + i * 0.4f));
				cube(vc, ms.peek(), 0, (y0 + y1) * 0.5f, 0, rad, (y1 - y0) * 0.58f, rad, Render.withAlpha(col, a));
				ms.pop();
			}

			// 4. White Wilson condensation cloud ring around middle of stem!
			if (age > 0.18f && age < 2.9f) {
				float wt = (age - 0.18f) / 2.72f;
				float wr = (2.2f + Render.easeOut(wt) * 5.2f) * s;
				float wa = (float) Math.sin(wt * Math.PI);
				ring(vc, ms.peek(), 28, wr, 0.85f * s, stemH * 0.54f, Render.withAlpha(0xFFF2F6FF, Math.round(185 * wa)));
			}

			// 5. Colossal swirling toroidal mushroom cap (inner fireball + outer billowing fire/smoke lobes)
			float capY = stemH + 0.6f * s;
			float capR = (1.5f + rise * 4.4f) * s;
			float capH = (1.1f + rise * 2.2f) * s;

			// Blazing inner core of cap
			int coreCol = Render.lerpColor(0xFFFFF0A0, 0xFFFF5218, Math.min(1f, u * 1.35f));
			cube(vc, ms.peek(), 0, capY + capH * 0.25f, 0, capR * 0.72f, capH * 0.65f, capR * 0.72f, Render.withAlpha(coreCol, Math.round(230 * fade)));

			// 14 volumetric swirling lobes forming the iconic mushroom dome
			int lobes = 14;
			for (int i = 0; i < lobes; i++) {
				float ang = (float) (i * Math.PI * 2.0 / lobes) + age * 0.35f;
				float lx = (float) Math.cos(ang) * capR * 0.74f;
				float lz = (float) Math.sin(ang) * capR * 0.74f;
				float ly = capY + (float) Math.sin(ang * 2f + age * 1.8f) * 0.35f * s;
				float lr = (0.95f + 0.35f * (i % 3)) * (0.55f + 0.45f * rise) * s;
				int fire = i % 2 == 0 ? 0xFFFF8824 : 0xFFE8461E;
				int smoke = i % 2 == 0 ? 0xFF4C4646 : 0xFF332E30;
				int lc = Render.lerpColor(fire, smoke, Math.min(1f, u * 1.25f));
				cube(vc, ms.peek(), lx, ly, lz, lr, lr * 0.72f, lr, Render.withAlpha(lc, Math.round(210 * fade)));
			}

			// Upper dome crown above mushroom lobes
			int crownCol = Render.lerpColor(0xFFFFA838, 0xFF5A5252, Math.min(1f, u * 1.2f));
			cube(vc, ms.peek(), 0, capY + capH * 0.85f, 0, capR * 0.84f, capH * 0.52f, capR * 0.84f, Render.withAlpha(crownCol, Math.round(195 * fade)));

			// 6. Fiery radial debris embers shooting outward & arcing down
			for (int i = 0; i < 18; i++) {
				float a = i * 2.39996f;
				float spd = (3.8f + (i % 5) * 1.6f) * s;
				float ex = (float) Math.cos(a) * spd * age;
				float ez = (float) Math.sin(a) * spd * age;
				float ey = (3.5f + (i % 4) * 2.1f) * s * age - 4.2f * age * age;
				if (ey > 0.1f) {
					float es = 0.16f * s * fade;
					cube(vc, ms.peek(), ex, ey, ez, es, es, es, Render.withAlpha(0xFFFFD866, Math.round(240 * fade)));
				}
			}
		} finally {
			ms.pop();
		}
	}

	private static void ring(VertexConsumer vc, Entry e, int segs, float r, float thick, float y, int col) {
		float rIn = Math.max(0.05f, r - thick * 0.5f), rOut = r + thick * 0.5f;
		for (int i = 0; i < segs; i++) {
			float a0 = (float) (i * Math.PI * 2.0 / segs);
			float a1 = (float) ((i + 1) * Math.PI * 2.0 / segs);
			float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
			float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
			quad(vc, e, col, 0, 1, 0, c0 * rIn, y, s0 * rIn, c0 * rOut, y, s0 * rOut, c1 * rOut, y, s1 * rOut, c1 * rIn, y, s1 * rIn);
			quad(vc, e, col, 0, -1, 0, c1 * rIn, y, s1 * rIn, c1 * rOut, y, s1 * rOut, c0 * rOut, y, s0 * rOut, c0 * rIn, y, s0 * rIn);
		}
	}

	private static void cube(VertexConsumer vc, Entry e, float cx, float cy, float cz, float rx, float ry, float rz, int c) {
		float x1 = cx - rx, x2 = cx + rx, y1 = cy - ry, y2 = cy + ry, z1 = cz - rz, z2 = cz + rz;
		quad(vc, e, c, 0, -1, 0, x1, y1, z1, x2, y1, z1, x2, y1, z2, x1, y1, z2);
		quad(vc, e, c, 0, 1, 0, x1, y2, z1, x1, y2, z2, x2, y2, z2, x2, y2, z1);
		quad(vc, e, c, 0, 0, -1, x1, y1, z1, x1, y2, z1, x2, y2, z1, x2, y1, z1);
		quad(vc, e, c, 0, 0, 1, x1, y1, z2, x2, y1, z2, x2, y2, z2, x1, y2, z2);
		quad(vc, e, c, -1, 0, 0, x1, y1, z1, x1, y1, z2, x1, y2, z2, x1, y2, z1);
		quad(vc, e, c, 1, 0, 0, x2, y1, z1, x2, y2, z1, x2, y2, z2, x2, y1, z2);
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
