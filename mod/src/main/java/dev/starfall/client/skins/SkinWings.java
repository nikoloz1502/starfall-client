package dev.starfall.client.skins;

import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.state.BipedEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;

/**
 * Wing skins are drawn instead of the elytra: each wing is a chain of segments that starts at a fixed root on the
 * upper back. The root never moves; every next segment bends a little later than the one before it, so a flap rolls
 * along the wing from the shoulder to the tip. Gentle while standing, strong while flying.
 * The picture is the wing face of the skin's equipment texture (20 x 40 texels at (72, 4) of 128 x 64).
 */
public final class SkinWings {
	private static final int SEGMENTS = 4;
	private static final float TEXEL = 0.68f;                    // model pixels per texel
	private static final float SEG_W = 20f / SEGMENTS * TEXEL;   // width of one segment, model pixels
	private static final float HEIGHT = 40f * TEXEL;

	private SkinWings() {
	}

	public static void render(MatrixStack m, OrderedRenderCommandQueue queue, int light, BipedEntityRenderState state, ModelPart body, String skin) {
		RenderLayer layer = RenderLayers.entityCutoutNoCull(Identifier.of("starfall", "textures/entity/equipment/wings/wings_" + skin + ".png"));
		boolean fly = state.isGliding;
		float phase = state.age * (fly ? 0.36f : 0.1f);
		float spread = fly ? 64f : 24f, amp = fly ? 30f : 7f, lift = fly ? 6f : 14f;
		m.push();
		body.applyTransform(m);
		for (int side = -1; side <= 1; side += 2) {
			m.push();
			m.translate(side * 1.5f / 16f, 1.5f / 16f, 2.4f / 16f);   // the root: upper back, next to the spine
			m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * -(spread + amp * MathHelper.sin(phase))));
			m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * -lift));
			for (int i = 0; i < SEGMENTS; i++) {
				if (i > 0) {
					// the outer parts follow the inner ones with a delay and curl back a little
					float bend = amp * 0.45f * MathHelper.sin(phase - 0.8f * i) + (fly ? 3f : 7f);
					m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * -bend));
				}
				int seg = i, s = side;
				queue.submitCustom(m, layer, (entry, vc) -> segment(vc, entry, s, seg, light));
				m.translate(side * SEG_W / 16f, 0, 0);
			}
			m.pop();
		}
		m.pop();
	}

	private static void segment(VertexConsumer vc, MatrixStack.Entry e, int side, int seg, int light) {
		float u0 = (72 + 5f * seg) / 128f, u1 = (72 + 5f * (seg + 1)) / 128f, v0 = 4 / 64f, v1 = 44 / 64f;
		float w = side * SEG_W / 16f, h = HEIGHT / 16f;
		v(vc, e, 0, 0, u0, v0, light);
		v(vc, e, 0, h, u0, v1, light);
		v(vc, e, w, h, u1, v1, light);
		v(vc, e, w, 0, u1, v0, light);
	}

	private static void v(VertexConsumer vc, MatrixStack.Entry e, float x, float y, float u, float v, int light) {
		vc.vertex(e, x, y, 0).color(-1).texture(u, v).overlay(OverlayTexture.DEFAULT_UV).light(light).normal(e, 0, 0, 1);
	}
}
