package dev.starfall.client.render;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.starfall.client.StarfallClient;
import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.module.visual.VanillaShaderModule;
import dev.starfall.client.sky.SkyShaderRenderer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.UniformType;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.OptionalInt;

/**
 * Single-pass ultra-optimized Starfall Vanilla+ GPU shader renderer.
 * Reads world color + live depth buffer directly before HUD rendering with near-zero FPS overhead.
 */
public final class VanillaShaderRenderer {
	private static final RenderPipeline PIPELINE = RenderPipeline.builder()
		.withUniform("DynamicTransforms", UniformType.UNIFORM_BUFFER)
		.withSampler("InSampler")
		.withSampler("DepthSampler")
		.withLocation(Identifier.of(StarfallClient.MOD_ID, "pipeline/vanilla_plus"))
		.withVertexShader(Identifier.of(StarfallClient.MOD_ID, "core/color_grade"))
		.withFragmentShader(Identifier.of(StarfallClient.MOD_ID, "core/vanilla_plus"))
		.withoutBlend()
		.withDepthWrite(false)
		.withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
		.withCull(false)
		.withVertexFormat(VertexFormats.POSITION, VertexFormat.DrawMode.QUADS)
		.build();

	private static GpuTexture copy;
	private static GpuTextureView copyView;
	private static int copyW, copyH;
	private static boolean failed;

	private VanillaShaderRenderer() {
	}

	public static void render() {
		VanillaShaderModule m = ModuleManager.VANILLA_SHADER;
		if (m == null || !m.isEnabled() || failed) return;
		if (m.autoPauseIris.on() && SkyShaderRenderer.isExternalShaderActive()) return;

		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.world == null || mc.player == null) return;

		Framebuffer fb = mc.getFramebuffer();
		GpuTextureView depthView = fb.getDepthAttachmentView();
		if (depthView == null) return;

		try {
			int w = fb.textureWidth, h = fb.textureHeight;
			if (w <= 0 || h <= 0) return;
			if (copy == null || copyW != w || copyH != h || copy.getFormat() != fb.getColorAttachment().getFormat()) {
				if (copyView != null) copyView.close();
				if (copy != null) copy.close();
				copy = RenderSystem.getDevice().createTexture(() -> "Starfall vanilla+ copy",
					GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING,
					fb.getColorAttachment().getFormat(), w, h, 1, 1);
				copyView = RenderSystem.getDevice().createTextureView(copy);
				copyW = w;
				copyH = h;
			}

			CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
			encoder.copyTextureToTexture(fb.getColorAttachment(), copy, 0, 0, 0, 0, 0, w, h);

			// Compute celestial sun angle, golden hour & atmospheric sky color cheaply on CPU
			long dayTime = mc.world.getTimeOfDay() % 24000L;
			double angle = ((dayTime - 6000.0) / 24000.0) * Math.PI * 2.0; // 0 at noon (6000)
			float sunHeight = (float) Math.cos(angle); // +1 noon, 0 sunrise/sunset, -1 midnight
			float sunX = (float) -Math.sin(angle);
			float dusk = (float) Math.exp(-Math.pow((dayTime - 12550.0) / 850.0, 2.0));
			float dawn = (float) Math.exp(-Math.pow((dayTime - 23150.0) / 850.0, 2.0));
			float sunset = Math.min(1f, dusk + dawn);
			float rain = mc.world.getRainGradient(1.0f);

			// Dimension classification (0 = Overworld, 1 = Nether, 2 = End)
			float dimKind = 0f;
			if (mc.world.getRegistryKey() == World.NETHER) dimKind = 1f;
			else if (mc.world.getRegistryKey() == World.END) dimKind = 2f;

			// Approximate vanilla horizon sky color for aerial haze
			float dayF = MathHelper.clamp((sunHeight + 0.18f) / 0.42f, 0f, 1f);
			float skyR = MathHelper.lerp(dayF, 0.045f, 0.56f);
			float skyG = MathHelper.lerp(dayF, 0.060f, 0.73f);
			float skyB = MathHelper.lerp(dayF, 0.135f, 0.96f);
			if (rain > 0.01f) {
				float g = (skyR + skyG + skyB) * 0.30f;
				skyR = MathHelper.lerp(rain * 0.72f, skyR, g);
				skyG = MathHelper.lerp(rain * 0.72f, skyG, g * 1.03f);
				skyB = MathHelper.lerp(rain * 0.72f, skyB, g * 1.12f);
			}

			// Project sun direction onto screen UV [0..1] for soft light shafts
			Camera cam = mc.gameRenderer.getCamera();
			float partial = mc.getRenderTickCounter().getTickProgress(false);
			Vec3d look = mc.player.getRotationVec(partial).normalize();
			Vec3d up = new Vec3d(0.0, 1.0, 0.0);
			Vec3d right = look.crossProduct(up);
			if (right.lengthSquared() < 1e-4) right = new Vec3d(1.0, 0.0, 0.0);
			else right = right.normalize();
			Vec3d camUp = right.crossProduct(look).normalize();

			Vec3d sunDir = new Vec3d(sunX, sunHeight, 0.0).normalize();
			float sunDot = (float) look.dotProduct(sunDir);
			float sunFacing = (sunHeight > -0.15f && sunDot > 0.15f) ? MathHelper.clamp((sunDot - 0.15f) / 0.85f, 0f, 1f) : 0f;
			float sunScreenX = 0.5f + (float) (sunDir.dotProduct(right) / Math.max(0.35, sunDot)) * 0.45f;
			float sunScreenY = 0.5f + (float) (sunDir.dotProduct(camUp) / Math.max(0.35, sunDot)) * 0.55f;

			float farPlane = Math.max(64f, mc.options.getClampedViewDistance() * 16f);
			float quality = m.preset.is(3) ? 0f : (float) m.quality.get();
			float underWater = mc.player.isSubmergedInWater() ? 1f : 0f;

			Matrix4f packed = new Matrix4f(
				1f / w, 1f / h, 0.05f, farPlane,
				skyR, skyG, skyB, dimKind,
				sunScreenX, sunScreenY, sunFacing, quality,
				(float) m.preset.get(), m.goldenHour.getFloat() / 100f, underWater, 0f
			);

			GpuBufferSlice uniforms = RenderSystem.getDynamicUniforms().write(
				packed,
				new Vector4f(
					m.strength.getFloat() / 100f,
					m.bloom.getFloat() / 100f,
					m.fog.getFloat() / 100f,
					m.ao.getFloat() / 100f
				),
				new Vector3f(sunHeight, sunset, rain),
				new Matrix4f()
			);

			RenderSystem.ShapeIndexBuffer indices = RenderSystem.getSequentialBuffer(VertexFormat.DrawMode.QUADS);
			try (RenderPass pass = encoder.createRenderPass(() -> "Starfall vanilla+ shader", fb.getColorAttachmentView(), OptionalInt.empty())) {
				pass.setPipeline(PIPELINE);
				pass.setUniform("DynamicTransforms", uniforms);
				pass.bindTexture("InSampler", copyView, RenderSystem.getSamplerCache().get(FilterMode.LINEAR));
				pass.bindTexture("DepthSampler", depthView, RenderSystem.getSamplerCache().get(FilterMode.NEAREST));
				pass.setVertexBuffer(0, FullscreenQuad.buffer());
				pass.setIndexBuffer(indices.getIndexBuffer(FullscreenQuad.indexCount()), indices.getIndexType());
				pass.drawIndexed(0, 0, FullscreenQuad.indexCount(), 1);
			}
		} catch (Throwable t) {
			failed = true;
			StarfallClient.LOG.error("Starfall Vanilla+ shader disabled after an error", t);
		}
	}
}
