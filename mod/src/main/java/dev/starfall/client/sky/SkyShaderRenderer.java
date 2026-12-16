package dev.starfall.client.sky;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.starfall.client.StarfallClient;
import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.module.game.SkyModule;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.BufferAllocator;
import net.minecraft.util.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.OptionalDouble;
import java.util.OptionalInt;

/**
 * Draws a cube around the camera with a custom GLSL shader (assets/starfall/shaders/core/sky_shader.*).
 * The shader computes the sky from the view direction; parameters are passed through the
 * DynamicTransforms block (ColorModulator = time, style, alpha, night; ModelOffset = hue, speed).
 */
public final class SkyShaderRenderer {
	private static final float SIZE = 50f;
	private static final long START = System.nanoTime();

	private static final RenderPipeline PIPELINE = RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
		.withLocation(Identifier.of(StarfallClient.MOD_ID, "pipeline/sky_shader"))
		.withVertexShader(Identifier.of(StarfallClient.MOD_ID, "core/sky_shader"))
		.withFragmentShader(Identifier.of(StarfallClient.MOD_ID, "core/sky_shader"))
		.withBlend(BlendFunction.TRANSLUCENT)
		.withDepthWrite(false)
		.withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
		.withCull(false)
		.withVertexFormat(VertexFormats.POSITION, VertexFormat.DrawMode.QUADS)
		.build();

	/** Horizon colour of each full-sky style (aurora is an overlay and keeps vanilla fog). */
	private static final float[][] HORIZON = {
		null,
		{0.07f, 0.04f, 0.13f},
		{0.85f, 0.53f, 0.24f},
		{0.42f, 0.22f, 0.55f},
		{0.03f, 0.03f, 0.08f},
		null, null, null, null, null,
		{0.02f, 0.05f, 0.14f}
	};
	/** Blend factor and colour the fog should take on, updated each frame the sky is drawn. */
	private static volatile float fogBlend;
	private static volatile float fogR, fogG, fogB;

	private static GpuBuffer cube;
	private static int indexCount;
	private static boolean failed;

	private SkyShaderRenderer() {
	}

	private static void ensureCube() {
		if (cube != null) return;
		try (BufferAllocator allocator = BufferAllocator.fixedSized(24 * VertexFormats.POSITION.getVertexSize())) {
			BufferBuilder b = new BufferBuilder(allocator, VertexFormat.DrawMode.QUADS, VertexFormats.POSITION);
			float s = SIZE;
			// six faces of a cube centred on the camera
			quad(b, -s, -s, -s, s, -s, -s, s, s, -s, -s, s, -s);
			quad(b, -s, -s, s, -s, s, s, s, s, s, s, -s, s);
			quad(b, -s, -s, -s, -s, s, -s, -s, s, s, -s, -s, s);
			quad(b, s, -s, -s, s, -s, s, s, s, s, s, s, -s);
			quad(b, -s, s, -s, s, s, -s, s, s, s, -s, s, s);
			quad(b, -s, -s, -s, -s, -s, s, s, -s, s, s, -s, -s);
			try (BuiltBuffer built = b.end()) {
				indexCount = built.getDrawParameters().indexCount();
				cube = RenderSystem.getDevice().createBuffer(() -> "Starfall sky cube", GpuBuffer.USAGE_VERTEX, built.getBuffer());
			}
		}
	}

	private static void quad(BufferBuilder b, float... v) {
		for (int i = 0; i < 12; i += 3) b.vertex(v[i], v[i + 1], v[i + 2]);
	}

	private static void updateFog(SkyModule sky, float alpha) {
		float[] h = HORIZON[Math.min(sky.style.get(), HORIZON.length - 1)];
		if (h == null) {
			fogBlend = 0f;
			return;
		}
		float[] hsv = dev.starfall.client.util.Render.rgbToHsv(h[0], h[1], h[2]);
		int rgb = dev.starfall.client.util.Render.hsv(hsv[0] + sky.hue.getFloat() / 360f, hsv[1], hsv[2]);
		fogR = (rgb >> 16 & 255) / 255f;
		fogG = (rgb >> 8 & 255) / 255f;
		fogB = (rgb & 255) / 255f;
		fogBlend = Math.min(1f, alpha);
	}

	/** Pull vanilla's fog colour towards the custom sky's horizon so terrain and sky meet without a white band. */
	public static void tintFog(org.joml.Vector4f fog) {
		if (!ModuleManager.SKY.isEnabled()) {
			fogBlend = 0f;
			return;
		}
		float k = fogBlend;
		if (k <= 0.001f) return;
		fog.x += (fogR - fog.x) * k;
		fog.y += (fogG - fog.y) * k;
		fog.z += (fogB - fog.z) * k;
	}

	/** Opacity the sky layer was drawn with last frame. */
	private static float lastAlpha;

	/** With the Starfall sky on, the vanilla dark "void" below the horizon is simply not drawn (never painted black). */
	public static boolean coversWholeSky() {
		return ModuleManager.SKY.isEnabled() && !failed;
	}

	/** Sun rotation (radians) of the frame, from SkyRendering.renderCelestialBodies. */
	public static volatile float sunAngle;

	/** Weirdcore has no sun or moon; Minecraft weirdcore replaces them with missing-texture squares (drawn by the shader). */
	public static boolean hidesSunAndMoon() {
		SkyModule sky = ModuleManager.SKY;
		int st = sky.style.get();
		return sky.isEnabled() && !failed && (st == 7 || st == 8 || st == 10);
	}

	public static void render(int skyColor) {
		SkyModule sky = ModuleManager.SKY;
		MinecraftClient mc = MinecraftClient.getInstance();
		if (!sky.isEnabled() || failed || mc.world == null) return;

		float r = (skyColor >> 16 & 255) / 255f, g = (skyColor >> 8 & 255) / 255f, bl = (skyColor & 255) / 255f;
		float luminance = 0.2126f * r + 0.7152f * g + 0.0722f * bl;
		float night = 1f - Math.min(1f, Math.max(0f, (luminance - 0.04f) / 0.5f));
		float alpha = sky.intensity.getFloat() / 100f;
		if (sky.nightOnly.on() && !sky.daySky()) alpha *= night;
		if (sky.rainFade.on()) alpha *= 1f - mc.world.getRainGradient(1f);
		updateFog(sky, alpha);
		lastAlpha = alpha;
		if (alpha < 0.01f) return;

		float time = ((System.nanoTime() - START) / 1_000_000_000f) % 7200f;
		try {
			ensureCube();
			GpuBufferSlice uniforms = RenderSystem.getDynamicUniforms().write(
				RenderSystem.getModelViewMatrix(),
				new Vector4f(time, sky.style.get(), alpha, night),
				new Vector3f(sky.hue.getFloat() / 360f, sky.speed.getFloat(), sunAngle),
				new Matrix4f());
			GpuTextureView color = mc.getFramebuffer().getColorAttachmentView();
			GpuTextureView depth = mc.getFramebuffer().getDepthAttachmentView();
			RenderSystem.ShapeIndexBuffer indices = RenderSystem.getSequentialBuffer(VertexFormat.DrawMode.QUADS);
			try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder()
				.createRenderPass(() -> "Starfall animated sky", color, OptionalInt.empty(), depth, OptionalDouble.empty())) {
				pass.setPipeline(PIPELINE);
				RenderSystem.bindDefaultUniforms(pass);
				pass.setUniform("DynamicTransforms", uniforms);
				pass.setVertexBuffer(0, cube);
				pass.setIndexBuffer(indices.getIndexBuffer(indexCount), indices.getIndexType());
				pass.drawIndexed(0, 0, indexCount, 1);
			}
		} catch (Throwable t) {
			failed = true;
			StarfallClient.LOG.error("Sky shader disabled after an error", t);
		}
	}
}
