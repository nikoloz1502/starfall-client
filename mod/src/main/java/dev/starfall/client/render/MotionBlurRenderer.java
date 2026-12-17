package dev.starfall.client.render;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.AddressMode;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.starfall.client.StarfallClient;
import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.module.visual.MotionBlurModule;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.GpuSampler;
import net.minecraft.client.gl.UniformType;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.OptionalInt;

/**
 * GPU post-processing Motion Blur pass (runs on the world framebuffer before HUD/menus are drawn).
 * Supports directional camera-velocity blur, frame-accumulation blur, and combined ultra mode.
 */
public final class MotionBlurRenderer {
	private static final RenderPipeline PIPELINE = RenderPipeline.builder()
		.withUniform("DynamicTransforms", UniformType.UNIFORM_BUFFER)
		.withSampler("InSampler")
		.withSampler("PrevSampler")
		.withLocation(Identifier.of(StarfallClient.MOD_ID, "pipeline/motion_blur"))
		.withVertexShader(Identifier.of(StarfallClient.MOD_ID, "core/color_grade"))
		.withFragmentShader(Identifier.of(StarfallClient.MOD_ID, "core/motion_blur"))
		.withoutBlend()
		.withDepthWrite(false)
		.withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
		.withCull(false)
		.withVertexFormat(VertexFormats.POSITION, VertexFormat.DrawMode.QUADS)
		.build();

	private static GpuTexture currTex, prevTex;
	private static GpuTextureView currView, prevView;
	private static int texW, texH;
	private static boolean hasPrev;
	private static boolean failed;

	private static float lastYaw, lastPitch;
	private static boolean hasAngles;
	private static float smoothVx, smoothVy;
	private static long lastFrameNs;
	private static int frameCounter;

	private MotionBlurRenderer() {
	}

	public static void reset() {
		hasPrev = false;
		hasAngles = false;
		smoothVx = smoothVy = 0f;
	}

	public static void render() {
		MotionBlurModule m = ModuleManager.MOTION_BLUR;
		if (m == null || !m.isEnabled() || failed) {
			hasPrev = false;
			hasAngles = false;
			return;
		}
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.world == null || mc.player == null) {
			reset();
			return;
		}
		if (m.disableInGui.on() && mc.currentScreen != null) {
			reset();
			return;
		}

		Framebuffer fb = mc.getFramebuffer();
		try {
			int w = fb.textureWidth, h = fb.textureHeight;
			if (w <= 0 || h <= 0) return;
			if (currTex == null || texW != w || texH != h || currTex.getFormat() != fb.getColorAttachment().getFormat()) {
				if (currView != null) currView.close();
				if (currTex != null) currTex.close();
				if (prevView != null) prevView.close();
				if (prevTex != null) prevTex.close();
				int usage = GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING;
				currTex = RenderSystem.getDevice().createTexture(() -> "Starfall motion blur curr", usage, fb.getColorAttachment().getFormat(), w, h, 1, 1);
				currView = RenderSystem.getDevice().createTextureView(currTex);
				prevTex = RenderSystem.getDevice().createTexture(() -> "Starfall motion blur prev", usage, fb.getColorAttachment().getFormat(), w, h, 1, 1);
				prevView = RenderSystem.getDevice().createTextureView(prevTex);
				texW = w;
				texH = h;
				hasPrev = false;
			}

			long now = System.nanoTime();
			float dt = lastFrameNs == 0L ? 0.016f : MathHelper.clamp((now - lastFrameNs) / 1.0e9f, 0.001f, 0.08f);
			lastFrameNs = now;

			var cam = mc.gameRenderer.getCamera();
			float curYaw = cam.getYaw();
			float curPitch = cam.getPitch();
			if (!hasAngles) {
				lastYaw = curYaw;
				lastPitch = curPitch;
				hasAngles = true;
			}
			float dyaw = MathHelper.wrapDegrees(curYaw - lastYaw);
			float dpitch = curPitch - lastPitch;
			lastYaw = curYaw;
			lastPitch = curPitch;

			// Convert angular rate to normalized UV velocity
			float strength = m.strength.getFloat() / 100f;
			float rawVx = MathHelper.clamp(dyaw * 0.0022f * strength, -0.08f, 0.08f);
			float rawVy = MathHelper.clamp(-dpitch * 0.0022f * strength, -0.08f, 0.08f);

			float decayRate = 28f - 20f * (m.smoothness.getFloat() / 100f); // higher smoothness -> longer silky tail
			float k = 1f - (float) Math.exp(-dt * decayRate);
			smoothVx += (rawVx - smoothVx) * k;
			smoothVy += (rawVy - smoothVy) * k;

			int mode = m.mode.get();
			float velX = mode == 1 ? 0f : smoothVx;
			float velY = mode == 1 ? 0f : smoothVy;

			float sprintRad = 0f;
			if (mode != 1 && m.sprintRadial.get() > 0.0) {
				double hSpeed = Math.hypot(mc.player.getVelocity().x, mc.player.getVelocity().z);
				if (mc.player.isSprinting() || hSpeed > 0.24) {
					float spFactor = (float) MathHelper.clamp((hSpeed - 0.16) * 3.5, 0.0, 1.0);
					sprintRad = spFactor * (m.sprintRadial.getFloat() / 100f) * strength * 0.065f;
				}
			}

			float accumMix = 0f;
			if (hasPrev) {
				if (mode == 1) {
					accumMix = MathHelper.clamp(strength * 0.80f, 0.08f, 0.84f);
				} else if (mode == 2) {
					accumMix = MathHelper.clamp(strength * 0.44f, 0.05f, 0.52f);
				}
			}

			CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
			encoder.copyTextureToTexture(fb.getColorAttachment(), currTex, 0, 0, 0, 0, 0, w, h);
			if (!hasPrev) {
				encoder.copyTextureToTexture(fb.getColorAttachment(), prevTex, 0, 0, 0, 0, 0, w, h);
				hasPrev = true;
			}

			// Skip pass only when standing completely still in pure directional mode
			boolean active = (Math.hypot(velX, velY) > 0.0005f || sprintRad > 0.0005f || accumMix > 0.005f);
			if (active) {
				GpuBufferSlice uniforms = RenderSystem.getDynamicUniforms().write(
					new Matrix4f(),
					new Vector4f(velX, velY, sprintRad, accumMix),
					new Vector3f(m.samples.getFloat(), strength, (frameCounter++ & 255) / 255f),
					new Matrix4f()
				);
				GpuSampler linear = RenderSystem.getSamplerCache()
					.get(AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE, FilterMode.LINEAR, FilterMode.LINEAR, false);
				RenderSystem.ShapeIndexBuffer indices = RenderSystem.getSequentialBuffer(VertexFormat.DrawMode.QUADS);
				try (RenderPass pass = encoder.createRenderPass(() -> "Starfall motion blur", fb.getColorAttachmentView(), OptionalInt.empty())) {
					pass.setPipeline(PIPELINE);
					pass.setUniform("DynamicTransforms", uniforms);
					pass.bindTexture("InSampler", currView, linear);
					pass.bindTexture("PrevSampler", prevView, linear);
					pass.setVertexBuffer(0, FullscreenQuad.buffer());
					pass.setIndexBuffer(indices.getIndexBuffer(FullscreenQuad.indexCount()), indices.getIndexType());
					pass.drawIndexed(0, 0, FullscreenQuad.indexCount(), 1);
				}
			}

			// Store blended frame for next frame's accumulation mode
			if (mode != 0) {
				encoder.copyTextureToTexture(fb.getColorAttachment(), prevTex, 0, 0, 0, 0, 0, w, h);
			}
		} catch (Throwable t) {
			failed = true;
			StarfallClient.LOG.error("Motion blur disabled after an error", t);
		}
	}
}
