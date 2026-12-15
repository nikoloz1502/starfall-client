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
 * Wing skins are drawn instead of the elytra. Each wing is a chain of four segments that starts at a fixed root on the
 * upper back: the root never moves, every next segment bends a little later than the one before it, so a flap rolls
 * from the shoulder to the tip. Standing, the wings are folded behind the back and breathe slowly; flying, they open
 * and beat. The pose changes smoothly between the two. Segments have a little thickness, like item models.
 * The picture is the wing face of the skin's equipment texture (20 x 40 texels at (72, 4) of 128 x 64).
 */
public final class SkinWings {
	private static final int SEGMENTS = 4, COLS = 20 / SEGMENTS, ROWS = 40, U0 = 72, V0 = 4;
	private static final float TX = 0.8f, TY = 0.55f, THICK = 0.45f;   // model pixels per texel, thickness
	private static final int EDGE = 0xFFBFBFBF;                        // edges are a bit darker

	private static final Map<String, Mask> MASKS = new HashMap<>();
	private static float open, phase;   // 0 folded .. 1 open; flap phase (radians)
	private static long last;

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
		long now = System.nanoTime();
		float dt = last == 0 ? 0 : Math.min(0.1f, (now - last) / 1.0e9f);
		last = now;
		open += ((flying ? 1 : 0) - open) * (1 - (float)Math.exp(-dt * 3.0));
		phase = (phase + dt * MathHelper.lerp(open, 1.6f, 6.5f)) % (MathHelper.PI * 200);
		float f = open, sin = MathHelper.sin(phase);
		float yaw = MathHelper.lerp(f, 58, 8) + MathHelper.lerp(f, 4, 30) * sin;
		float roll = MathHelper.lerp(f, 12, 4);

		Mask mask = mask(skin);
		RenderLayer layer = RenderLayers.entityCutoutNoCull(texture(skin));
		m.push();
		root.applyTransform(m);   // resource packs like Fresh Animations move and tilt the whole model through the root
		body.applyTransform(m);
		for (int side = -1; side <= 1; side += 2) {
			m.push();
			m.translate(side * 1.5f / 16f, 1f / 16f, 2.2f / 16f);   // the root: upper back, next to the spine
			m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * -yaw));
			m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * -roll));
			for (int i = 0; i < SEGMENTS; i++) {
				if (i > 0) {
					float bend = MathHelper.lerp(f, 9, 2) + MathHelper.lerp(f, 3, 16) * MathHelper.sin(phase - 0.75f * i);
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
		float w = side * COLS * TX * p, h = ROWS * TY * p, d = THICK * p;
		float a0 = u0 / tw, a1 = (u0 + COLS) / tw, b0 = V0 / th, b1 = (V0 + ROWS) / th;
		// the two faces
		quad(vc, e, -1, light, 0, 0, 0, a0, b0, w, 0, 0, a1, b0, w, h, 0, a1, b1, 0, h, 0, a0, b1, 0, 0, -1);
		quad(vc, e, -1, light, 0, 0, d, a0, b0, w, 0, d, a1, b0, w, h, d, a1, b1, 0, h, d, a0, b1, 0, 0, 1);
		// the edges, one texel at a time, where the neighbour is see-through or the segment ends
		for (int c = 0; c < COLS; c++)
			for (int r = 0; r < ROWS; r++) {
				int u = u0 + c, v = V0 + r;
				if (!mask.at(u, v)) continue;
				float x0 = side * c * TX * p, x1 = side * (c + 1) * TX * p, y0 = r * TY * p, y1 = (r + 1) * TY * p;
				float cu = (u + 0.5f) / tw, cv = (v + 0.5f) / th;
				if (!mask.at(u, v - 1)) quad(vc, e, EDGE, light, x0, y0, 0, cu, cv, x1, y0, 0, cu, cv, x1, y0, d, cu, cv, x0, y0, d, cu, cv, 0, -1, 0);
				if (!mask.at(u, v + 1)) quad(vc, e, EDGE, light, x0, y1, 0, cu, cv, x1, y1, 0, cu, cv, x1, y1, d, cu, cv, x0, y1, d, cu, cv, 0, 1, 0);
				if (c == COLS - 1 || !mask.at(u + 1, v)) quad(vc, e, EDGE, light, x1, y0, 0, cu, cv, x1, y1, 0, cu, cv, x1, y1, d, cu, cv, x1, y0, d, cu, cv, side, 0, 0);
				if (c == 0 || !mask.at(u - 1, v)) quad(vc, e, EDGE, light, x0, y0, 0, cu, cv, x0, y1, 0, cu, cv, x0, y1, d, cu, cv, x0, y0, d, cu, cv, -side, 0, 0);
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
		vc.vertex(e, x, y, z).color(color).texture(u, v).overlay(OverlayTexture.DEFAULT_UV).light(light).normal(e, nx, ny, nz);
	}
}
