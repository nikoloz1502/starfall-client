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
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.util.BufferAllocator;
import net.minecraft.util.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import java.lang.reflect.Field;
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

	private static final RenderPipeline PIPELINE_MEDIA = RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
		.withLocation(Identifier.of(StarfallClient.MOD_ID, "pipeline/sky_media"))
		.withVertexShader(Identifier.of(StarfallClient.MOD_ID, "core/sky_shader"))
		.withFragmentShader(Identifier.of(StarfallClient.MOD_ID, "core/sky_media"))
		.withSampler("Sampler0")
		.withBlend(BlendFunction.TRANSLUCENT)
		.withDepthWrite(false)
		.withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
		.withCull(false)
		.withVertexFormat(VertexFormats.POSITION, VertexFormat.DrawMode.QUADS)
		.build();

	private static final RenderPipeline PIPELINE_MEDIA_OVER = RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
		.withLocation(Identifier.of(StarfallClient.MOD_ID, "pipeline/sky_media_over"))
		.withVertexShader(Identifier.of(StarfallClient.MOD_ID, "core/sky_shader_depth"))
		.withFragmentShader(Identifier.of(StarfallClient.MOD_ID, "core/sky_media"))
		.withSampler("Sampler0")
		.withBlend(BlendFunction.TRANSLUCENT)
		.withDepthWrite(false)
		.withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
		.withCull(false)
		.withVertexFormat(VertexFormats.POSITION, VertexFormat.DrawMode.QUADS)
		.build();

	private static final RenderPipeline PIPELINE_MEDIA_ADD = RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
		.withLocation(Identifier.of(StarfallClient.MOD_ID, "pipeline/sky_media_add"))
		.withVertexShader(Identifier.of(StarfallClient.MOD_ID, "core/sky_shader_depth"))
		.withFragmentShader(Identifier.of(StarfallClient.MOD_ID, "core/sky_media"))
		.withSampler("Sampler0")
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

	private static int irisReadFbo = 0;
	private static int irisDrawFbo = 0;

	/**
	 * Copies the real world depth buffer (depthtex0) from Iris's active WorldRenderingPipeline
	 * into Minecraft's main framebuffer depth texture so LEQUAL depth-testing accurately hides
	 * our sky behind ALL terrain, water, entities & hands (never shining through blocks!).
	 */
	private static boolean syncIrisDepthToMain(MinecraftClient mc) {
		try {
			int irisDepthTex = findIrisDepthTextureId();
			if (irisDepthTex <= 0) return false;
			Object mcDepthObj = mc.getFramebuffer().getDepthAttachment();
			int mcDepthTex = extractGlTextureId(mcDepthObj);
			if (mcDepthTex <= 0) return false;

			int w = mc.getFramebuffer().textureWidth;
			int h = mc.getFramebuffer().textureHeight;
			if (w <= 0 || h <= 0) return false;

			int prevRead = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
			int prevDraw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
			try {
				if (irisReadFbo == 0) irisReadFbo = GL30.glGenFramebuffers();
				if (irisDrawFbo == 0) irisDrawFbo = GL30.glGenFramebuffers();

				GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, irisReadFbo);
				GL30.glFramebufferTexture2D(GL30.GL_READ_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL11.GL_TEXTURE_2D, irisDepthTex, 0);

				GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, irisDrawFbo);
				GL30.glFramebufferTexture2D(GL30.GL_DRAW_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL11.GL_TEXTURE_2D, mcDepthTex, 0);

				if (GL30.glCheckFramebufferStatus(GL30.GL_READ_FRAMEBUFFER) == GL30.GL_FRAMEBUFFER_COMPLETE
					&& GL30.glCheckFramebufferStatus(GL30.GL_DRAW_FRAMEBUFFER) == GL30.GL_FRAMEBUFFER_COMPLETE) {
					GL30.glBlitFramebuffer(0, 0, w, h, 0, 0, w, h, GL11.GL_DEPTH_BUFFER_BIT, GL11.GL_NEAREST);
					return true;
				}
			} finally {
				GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevRead);
				GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevDraw);
			}
		} catch (Throwable ignored) {
		}
		return false;
	}

	private static int findIrisDepthTextureId() {
		try {
			Class<?> irisCls = Class.forName("net.irisshaders.iris.Iris");
			Object pm = irisCls.getMethod("getPipelineManager").invoke(null);
			if (pm == null) return 0;
			Object pipeline = pm.getClass().getMethod("getPipelineNullable").invoke(pm);
			if (pipeline == null) return 0;
			Object renderTargets = findFieldOrMethod(pipeline, "renderTargets", "getRenderTargets");
			if (renderTargets == null) return 0;
			Object depthTexObj = findFieldOrMethod(renderTargets, "depthTexture", "getDepthTexture");
			if (depthTexObj == null) return 0;
			return extractGlTextureId(depthTexObj);
		} catch (Throwable ignored) {
			return 0;
		}
	}

	private static Object findFieldOrMethod(Object obj, String fieldName, String methodName) {
		Class<?> c = obj.getClass();
		while (c != null && c != Object.class) {
			try {
				Method m = c.getDeclaredMethod(methodName);
				m.setAccessible(true);
				return m.invoke(obj);
			} catch (Throwable ignored) {
			}
			try {
				Field f = c.getDeclaredField(fieldName);
				f.setAccessible(true);
				return f.get(obj);
			} catch (Throwable ignored) {
			}
			c = c.getSuperclass();
		}
		return null;
	}

	private static int extractGlTextureId(Object texObj) {
		if (texObj == null) return 0;
		if (texObj instanceof Integer i) return i;
		String[] methods = {"getTextureId", "getGlId", "glId"};
		for (String name : methods) {
			Class<?> c = texObj.getClass();
			while (c != null && c != Object.class) {
				try {
					Method m = c.getDeclaredMethod(name);
					m.setAccessible(true);
					Object r = m.invoke(texObj);
					if (r instanceof Integer i && i > 0) return i;
				} catch (Throwable ignored) {
				}
				c = c.getSuperclass();
			}
		}
		String[] fields = {"glId", "textureId", "id"};
		for (String name : fields) {
			Class<?> c = texObj.getClass();
			while (c != null && c != Object.class) {
				try {
					Field f = c.getDeclaredField(name);
					f.setAccessible(true);
					Object r = f.get(texObj);
					if (r instanceof Integer i && i > 0) return i;
				} catch (Throwable ignored) {
				}
				c = c.getSuperclass();
			}
		}
		return 0;
	}

	/**
	 * Post-shader sky pass for Photon / Iris shaderpacks:
	 * Syncs Iris's true world depth buffer (depthtex0) into the main framebuffer first so
	 * LEQUAL depth test at far plane z = 0.999999 draws Starfall sky STRICTLY on sky pixels
	 * and NEVER bleeds through blocks, terrain, hands, water, or mobs!
	 */
	public static void renderPostShader() {
		if (!usePostShaderPass()) return;
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.world == null || mc.player == null) return;

		// When an external Iris/Photon shaderpack is active, its world depth lives inside Iris's RenderTargets;
		// blit it into mc.getFramebuffer() so depth testing actually occludes all blocks!
		if (isExternalShaderActive() && !syncIrisDepthToMain(mc)) {
			// Safety guard: never draw over blocks if Iris depth could not be synced!
			return;
		}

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

	private static Matrix4f buildColorMatrix(SkyModule sky) {
		int mode = sky.colorMode.get();
		if (mode <= 0) return new Matrix4f().zero();
		int c1 = sky.skyColor1.argb();
		int c2 = sky.skyColor2.argb();
		int c3 = sky.skyColor3.argb();
		int c4 = sky.skyColor4.argb();
		float strength = sky.colorStrength.getFloat() / 100f;
		return new Matrix4f(
			(c1 >> 16 & 255) / 255f, (c1 >> 8 & 255) / 255f, (c1 & 255) / 255f, (float) mode,
			(c2 >> 16 & 255) / 255f, (c2 >> 8 & 255) / 255f, (c2 & 255) / 255f, strength,
			(c3 >> 16 & 255) / 255f, (c3 >> 8 & 255) / 255f, (c3 & 255) / 255f, 0f,
			(c4 >> 16 & 255) / 255f, (c4 >> 8 & 255) / 255f, (c4 & 255) / 255f, 0f
		);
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

		boolean isMedia = sky.style.is(SkyModule.STYLE_CUSTOM_MEDIA);
		NativeImageBackedTexture mediaTex = isMedia ? CustomSkyMedia.currentTexture(mc, sky.speed.getFloat()) : null;
		RenderPipeline activePipe = pipeline;
		if (isMedia && mediaTex != null) {
			if (pipeline == PIPELINE_SHADER_ADD) activePipe = PIPELINE_MEDIA_ADD;
			else if (pipeline == PIPELINE_SHADER_OVER) activePipe = PIPELINE_MEDIA_OVER;
			else activePipe = PIPELINE_MEDIA;
		} else if (isMedia) {
			// Fallback to Cosmos while no custom photo/video is picked yet
			isMedia = false;
		}

		float time = ((System.nanoTime() - START) / 1_000_000_000f) % 7200f;
		try {
			ensureCube();
			GpuBufferSlice uniforms = RenderSystem.getDynamicUniforms().write(
				modelView,
				new Vector4f(time, isMedia ? 1 : sky.style.get(), alpha, night),
				new Vector3f(sky.hue.getFloat() / 360f, sky.speed.getFloat(), sunAngle),
				buildColorMatrix(sky));
			GpuTextureView color = mc.getFramebuffer().getColorAttachmentView();
			GpuTextureView depth = mc.getFramebuffer().getDepthAttachmentView();
			RenderSystem.ShapeIndexBuffer indices = RenderSystem.getSequentialBuffer(VertexFormat.DrawMode.QUADS);
			try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder()
				.createRenderPass(() -> "Starfall animated sky", color, OptionalInt.empty(), depth, OptionalDouble.empty())) {
				pass.setPipeline(activePipe);
				RenderSystem.bindDefaultUniforms(pass);
				if (isMedia && mediaTex != null) {
					pass.bindTexture("Sampler0", mediaTex.getGlTextureView(), mediaTex.getSampler());
				}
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
