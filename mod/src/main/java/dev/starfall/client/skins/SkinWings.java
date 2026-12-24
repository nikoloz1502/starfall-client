package dev.starfall.client.skins;

import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;

/**
 * Wing skins drawn instead of the elytra:
 *  - Per-entity smooth open/fold transition (never bugs out when multiple players or wardrobe previews render)
 *  - Clean positive winding & normals on BOTH left and right wings (no inverted faces at any camera angle)
 *  - Rolling 4-segment wing wave anchored cleanly to the upper back
 */
public final class SkinWings {
	private static final int SEGMENTS = 4, COLS = 20 / SEGMENTS, ROWS = 40, U0 = 72, V0 = 4;
	private static final float TX = 0.8f, TY = 0.55f, THICK = 0.5f;
	private static final int EDGE = 0xFFCBCBCB;

	private static final Map<String, Mask> MASKS = new HashMap<>();
	private static final Map<Integer, Float> OPEN_STATE = new HashMap<>();
	private static long lastFrameNs;

	private SkinWings() {
	}

	private record Mask(int w, int h, boolean[] solid) {
		boolean at(int u, int v) {
			return u >= 0 && v >= 0 && u < w && v < h && solid[v * w + u];
		}
	}

	private static Identifier texture(String skin) {
		return Identifier.of("starfall", "textures/entity/equipment/wings/wings_" + skin + ".png");
	}

	private static Mask mask(String skin) {
		return MASKS.computeIfAbsent(skin, s -> {
			try (InputStream in = MinecraftClient.getInstance().getResourceManager().open(texture(s)); NativeImage img = NativeImage.read(in)) {
				int w = img.getWidth(), h = img.getHeight();
				boolean[] solid = new boolean[w * h];
				for (int v = 0; v < h; v++)
					for (int u = 0; u < w; u++) solid[v * w + u] = (img.getColorArgb(u, v) >>> 24) >= 26;
				return new Mask(w, h, solid);
			} catch (Exception e) {
				return new Mask(128, 64, new boolean[128 * 64]);
			}
		});
	}

	public static void render(MatrixStack m, OrderedRenderCommandQueue queue, int light, ModelPart root, ModelPart body, String skin, boolean flying) {
		render(m, queue, light, root, body, skin, flying, 0);
	}

	public static void render(MatrixStack m, OrderedRenderCommandQueue queue, int light, ModelPart root, ModelPart body, String skin, boolean flying, int entityId) {
		long now = System.nanoTime();
		float dt = lastFrameNs == 0 ? 0.016f : Math.min(0.05f, (now - lastFrameNs) / 1.0e9f);
		lastFrameNs = now;
		if (OPEN_STATE.size() > 64) OPEN_STATE.clear();
		float prevOpen = OPEN_STATE.getOrDefault(entityId, flying ? 1f : 0f);
		float f = prevOpen + ((flying ? 1f : 0f) - prevOpen) * (1f - (float)Math.exp(-dt * 4.2));
		OPEN_STATE.put(entityId, f);

		float time = (float)(System.currentTimeMillis() % 3600000L) / 1000.0f;
		float phase = time * MathHelper.lerp(f, 1.8f, 6.2f) + (entityId & 31) * 0.41f;
		float sin = MathHelper.sin(phase);
		float yaw = MathHelper.lerp(f, 52f, 12f) + MathHelper.lerp(f, 4.5f, 26f) * sin;
		float roll = MathHelper.lerp(f, 10f, 3f);

		Mask mask = mask(skin);
		RenderLayer layer = RenderLayers.entityCutoutNoCull(texture(skin));
		m.push();
		root.applyTransform(m);
		body.applyTransform(m);
		for (int side = -1; side <= 1; side += 2) {
			m.push();
			m.translate(side * 1.5f / 16f, -3.6f / 16f, 2.2f / 16f);
			m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * -yaw));
			m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * -roll));
			for (int i = 0; i < SEGMENTS; i++) {
				if (i > 0) {
					float bend = MathHelper.lerp(f, 8.5f, 3f) + MathHelper.lerp(f, 2.5f, 14f) * MathHelper.sin(phase - 0.72f * i);
					m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * -bend));
				}
				int seg = i, s = side;
				queue.submitCustom(m, layer, (entry, vc) -> segment(vc, entry, mask, s, seg, light));
				m.translate(side * COLS * TX / 16f, 0, 0);
			}
			m.pop();
		}
		m.pop();
	}

	private static void segment(VertexConsumer vc, MatrixStack.Entry e, Mask mask, int side, int seg, int light) {
		float tw = mask.w(), th = mask.h(), p = 1 / 16f;
		int u0 = U0 + COLS * seg;
		float xStart = side > 0 ? 0f : -COLS * TX * p;
		float xEnd = side > 0 ? COLS * TX * p : 0f;
		float h = ROWS * TY * p, d = THICK * p;
		float uLeft = side > 0 ? u0 / tw : (u0 + COLS) / tw;
		float uRight = side > 0 ? (u0 + COLS) / tw : u0 / tw;
		float b0 = V0 / th, b1 = (V0 + ROWS) / th;

		// Front (-Z) and Back (+Z) with consistent outward normals regardless of wing side
		quad(vc, e, -1, light,
			xStart, 0, 0, uLeft, b0,
			xEnd, 0, 0, uRight, b0,
			xEnd, h, 0, uRight, b1,
			xStart, h, 0, uLeft, b1,
			0, 0, -1);
		quad(vc, e, -1, light,
			xStart, 0, d, uLeft, b0,
			xStart, h, d, uLeft, b1,
			xEnd, h, d, uRight, b1,
			xEnd, 0, d, uRight, b0,
			0, 0, 1);

		// Side thickness rims per solid texel (normalized xMin..xMax)
		for (int c = 0; c < COLS; c++) {
			for (int r = 0; r < ROWS; r++) {
				int u = u0 + c, v = V0 + r;
				if (!mask.at(u, v)) continue;
				float rx0 = side * c * TX * p, rx1 = side * (c + 1) * TX * p;
				float x0 = Math.min(rx0, rx1), x1 = Math.max(rx0, rx1);
				float y0 = r * TY * p, y1 = (r + 1) * TY * p;
				float cu = (u + 0.5f) / tw, cv = (v + 0.5f) / th;
				if (!mask.at(u, v - 1)) quad(vc, e, EDGE, light, x0, y0, 0, cu, cv, x1, y0, 0, cu, cv, x1, y0, d, cu, cv, x0, y0, d, cu, cv, 0, -1, 0);
				if (!mask.at(u, v + 1)) quad(vc, e, EDGE, light, x0, y1, 0, cu, cv, x0, y1, d, cu, cv, x1, y1, d, cu, cv, x1, y1, 0, cu, cv, 0, 1, 0);
				float outerX = side > 0 ? x1 : x0;
				float innerX = side > 0 ? x0 : x1;
				if (c == COLS - 1 || !mask.at(u + 1, v)) quad(vc, e, EDGE, light, outerX, y0, 0, cu, cv, outerX, y1, 0, cu, cv, outerX, y1, d, cu, cv, outerX, y0, d, cu, cv, side, 0, 0);
				if (c == 0 || !mask.at(u - 1, v)) quad(vc, e, EDGE, light, innerX, y0, 0, cu, cv, innerX, y1, 0, cu, cv, innerX, y1, d, cu, cv, innerX, y0, d, cu, cv, -side, 0, 0);
			}
		}
	}

	private static void quad(VertexConsumer vc, MatrixStack.Entry e, int color, int light,
			float x1, float y1, float z1, float u1, float v1, float x2, float y2, float z2, float u2, float v2,
			float x3, float y3, float z3, float u3, float v3, float x4, float y4, float z4, float u4, float v4,
			float nx, float ny, float nz) {
		vertex(vc, e, color, light, x1, y1, z1, u1, v1, nx, ny, nz);
		vertex(vc, e, color, light, x2, y2, z2, u2, v2, nx, ny, nz);
		vertex(vc, e, color, light, x3, y3, z3, u3, v3, nx, ny, nz);
		vertex(vc, e, color, light, x4, y4, z4, u4, v4, nx, ny, nz);
	}

	private static void vertex(VertexConsumer vc, MatrixStack.Entry e, int color, int light, float x, float y, float z, float u, float v, float nx, float ny, float nz) {
		int c = dev.starfall.client.module.ModuleManager.SKINS.applyTint(color);
		vc.vertex(e, x, y, z).color(c).texture(u, v).overlay(OverlayTexture.DEFAULT_UV).light(light).normal(e, nx, ny, nz);
	}
}
