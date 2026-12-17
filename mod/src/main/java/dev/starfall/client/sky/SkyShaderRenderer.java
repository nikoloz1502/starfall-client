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
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.BufferAllocator;
import net.minecraft.util.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.lang.reflect.Method;
import java.util.OptionalDouble;
import java.util.OptionalInt;

/**
 * Draws a cube around the camera with a custom GLSL shader (assets/starfall/shaders/core/sky_shader.*).
 * Also supports Iris / Photon shaderpacks by rendering on the far depth plane (z = 0.999999)
 * with LEQUAL depth test right after Iris finishes its final composite pass, so Starfall skies
 * (Pulsar, Space, Aurora, etc.) remain visible even when Photon Shaders are active!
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

	private static final RenderPipeline PIPELINE_SHADER_OVER = RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
		.withLocation(Identifier.of(StarfallClient.MOD_ID, "pipeline/sky_shader_over"))
		.withVertexShader(Identifier.of(StarfallClient.MOD_ID, "core/sky_shader_depth"))
		.withFragmentShader(Identifier.of(StarfallClient.MOD_ID, "core/sky_shader"))
		.withBlend(BlendFunction.TRANSLUCENT)
		.withDepthWrite(false)
		.withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
		.withCull(false)
		.withVertexFormat(VertexFormats.POSITION, VertexFormat.DrawMode.QUADS)
		.build();

	private static final RenderPipeline PIPELINE_SHADER_ADD = RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
		.withLocation(Identifier.of(StarfallClient.MOD_ID, "pipeline/sky_shader_add"))
		.withVertexShader(Identifier.of(StarfallClient.MOD_ID, "core/sky_shader_depth"))
		.withFragmentShader(Identifier.of(StarfallClient.MOD_ID, "core/sky_shader"))
		.withBlend(BlendFunction.ADDITIVE)
		.withDepthWrite(false)
		.withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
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
	private static volatile float fogBlend;
	private static volatile float fogR, fogG, fogB;

	private static GpuBuffer cube;
	private static int indexCount;
	private static boolean failed;

	// Cached Iris API reflection handle (zero overhead if Iris is absent)
	private static boolean irisChecked;
	private static Object irisApi;
	private static Method irisInUse;
	private static long lastIrisPollMs;
	private static boolean cachedShaderActive;

	private static volatile int lastSkyColor = -1;
	private static volatile long lastSkyColorMs;

	private SkyShaderRenderer() {
	}

	/** Detects whether Iris (with Photon or any other shaderpack) is currently active. */
	public static boolean isExternalShaderActive() {
		long now = System.currentTimeMillis();
		if (now - lastIrisPollMs < 400L) return cachedShaderActive;
		lastIrisPollMs = now;
		if (!irisChecked) {
			irisChecked = true;
			if (FabricLoader.getInstance().isModLoaded("iris")) {
				try {
					Class<?> cls = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
					irisApi = cls.getMethod("getInstance").invoke(null);
					irisInUse = cls.getMethod("isShaderPackInUse");
				} catch (Throwable ignored) {
					irisApi = null;
					irisInUse = null;
				}
			}
		}
		if (irisApi != null && irisInUse != null) {
			try {
				cachedShaderActive = Boolean.TRUE.equals(irisInUse.invoke(irisApi));
				return cachedShaderActive;
			} catch (Throwable ignored) {
			}
		}
		cachedShaderActive = false;
		return false;
	}

	/** True when the post-world depth-tested pass should draw the Starfall sky over Photon/Iris. */
	public static boolean usePostShaderPass() {
		SkyModule sky = ModuleManager.SKY;
		if (sky == null || !sky.isEnabled() || failed) return false;
		int mode = sky.shaderCompat.get();
		if (mode == 2) return false; // only without shaders
		if (mode == 1) return true;  // always post-shader overlay
		return isExternalShaderActive(); // auto detect Iris / Photon
	}

	private static void ensureCube() {
		if (cube != null) return;
		try (BufferAllocator allocator = BufferAllocator.fixedSized(24 * VertexFormats.POSITION.getVertexSize())) {
			BufferBuilder b = new BufferBuilder(allocator, VertexFormat.DrawMode.QUADS, VertexFormats.POSITION);
			float s = SIZE;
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

	public static void tintFog(Vector4f fog) {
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

	public static boolean coversWholeSky() {
		return ModuleManager.SKY.isEnabled() && !failed;
	}

	public static volatile float sunAngle;

	public static boolean hidesSunAndMoon() {
		SkyModule sky = ModuleManager.SKY;
		int st = sky.style.get();
		return sky.isEnabled() && !failed && (st == 7 || st == 8 || st == 10);
	}

	/** Standard pre-world sky pass (used when no Iris/Photon shaderpack is overriding the sky). */
	public static void render(int skyColor) {
		lastSkyColor = skyColor;
		lastSkyColorMs = System.currentTimeMillis();
		if (usePostShaderPass()) return;
		renderInternal(skyColor, RenderSystem.getModelViewMatrix(), PIPELINE, 1.0f);
	}

	/**
	 * Post-shader sky pass for Photon / Iris shaderpacks:
	 * Runs right after Iris finishes its final composite pass into the main framebuffer,
	 * using LEQUAL depth test at far plane z = 0.999999 so terrain, hands, water & entities
	 * stay crisp in front while Starfall's sky shines seamlessly across the sky!
	 */
	public static void renderPostShader() {
		if (!usePostShaderPass()) return;
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.world == null || mc.player == null) return;

		Camera cam = mc.gameRenderer.getCamera();
		Matrix4f view = new Matrix4f()
			.rotateX((float) Math.toRadians(cam.getPitch()))
			.rotateY((float) Math.toRadians(cam.getYaw() + 180f));

		int skyColor = (System.currentTimeMillis() - lastSkyColorMs < 500L && lastSkyColor != -1)
			? lastSkyColor
			: estimateSkyColor(mc);

		SkyModule sky = ModuleManager.SKY;
		RenderPipeline pipe = sky.shaderBlend.is(1) ? PIPELINE_SHADER_ADD : PIPELINE_SHADER_OVER;
		float opacityMul = sky.shaderOpacity.getFloat() / 100f;
		renderInternal(skyColor, view, pipe, opacityMul);
	}

	private static int estimateSkyColor(MinecraftClient mc) {
		long time = mc.world.getTimeOfDay() % 24000L;
		// Day is ~0..12000, night is ~13000..23000
		float dayFactor;
		if (time < 12000L) dayFactor = 1f;
		else if (time < 13500L) dayFactor = 1f - (time - 12000L) / 1500f;
		else if (time < 22500L) dayFactor = 0f;
		else dayFactor = (time - 22500L) / 1500f;
		int v = Math.round(12 + dayFactor * 180);
		return (v << 16) | (v << 8) | Math.min(255, v + 30);
	}

	private static void renderInternal(int skyColor, Matrix4f modelView, RenderPipeline pipeline, float alphaScale) {
		SkyModule sky = ModuleManager.SKY;
		MinecraftClient mc = MinecraftClient.getInstance();
		if (!sky.isEnabled() || failed || mc.world == null) return;

		float r = (skyColor >> 16 & 255) / 255f, g = (skyColor >> 8 & 255) / 255f, bl = (skyColor & 255) / 255f;
		float luminance = 0.2126f * r + 0.7152f * g + 0.0722f * bl;
		float night = 1f - Math.min(1f, Math.max(0f, (luminance - 0.04f) / 0.5f));
		float alpha = (sky.intensity.getFloat() / 100f) * alphaScale;
		if (sky.nightOnly.on() && !sky.daySky()) alpha *= night;
		if (sky.rainFade.on()) alpha *= 1f - mc.world.getRainGradient(1f);
		updateFog(sky, alpha);
		if (alpha < 0.01f) return;

		float time = ((System.nanoTime() - START) / 1_000_000_000f) % 7200f;
		try {
			ensureCube();
			GpuBufferSlice uniforms = RenderSystem.getDynamicUniforms().write(
				modelView,
				new Vector4f(time, sky.style.get(), alpha, night),
				new Vector3f(sky.hue.getFloat() / 360f, sky.speed.getFloat(), sunAngle),
				new Matrix4f());
			GpuTextureView color = mc.getFramebuffer().getColorAttachmentView();
			GpuTextureView depth = mc.getFramebuffer().getDepthAttachmentView();
			RenderSystem.ShapeIndexBuffer indices = RenderSystem.getSequentialBuffer(VertexFormat.DrawMode.QUADS);
			try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder()
				.createRenderPass(() -> "Starfall animated sky", color, OptionalInt.empty(), depth, OptionalDouble.empty())) {
				pass.setPipeline(pipeline);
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
