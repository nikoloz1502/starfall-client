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
import com.mojang.blaze3d.textures.TextureFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.starfall.client.StarfallClient;
import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.module.visual.ColorGradeModule;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.UniformType;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.OptionalInt;

/** Copies the rendered world and draws it back through the colour-grade shader (before the HUD is drawn). */
public final class ColorGradeRenderer {
	private static final RenderPipeline PIPELINE = RenderPipeline.builder()
		.withUniform("DynamicTransforms", UniformType.UNIFORM_BUFFER)
		.withSampler("InSampler")
		.withLocation(Identifier.of(StarfallClient.MOD_ID, "pipeline/color_grade"))
		.withVertexShader(Identifier.of(StarfallClient.MOD_ID, "core/color_grade"))
		.withFragmentShader(Identifier.of(StarfallClient.MOD_ID, "core/color_grade"))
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

	private ColorGradeRenderer() {
	}

	public static void render() {
		ColorGradeModule m = ModuleManager.COLOR_GRADE;
		if (!m.isEnabled() || failed) return;
		MinecraftClient mc = MinecraftClient.getInstance();
		Framebuffer fb = mc.getFramebuffer();
		try {
			int w = fb.textureWidth, h = fb.textureHeight;
			if (copy == null || copyW != w || copyH != h || copy.getFormat() != fb.getColorAttachment().getFormat()) {
				if (copyView != null) copyView.close();
				if (copy != null) copy.close();
				copy = RenderSystem.getDevice().createTexture(() -> "Starfall colour grade copy",
					GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING, fb.getColorAttachment().getFormat(), w, h, 1, 1);
				copyView = RenderSystem.getDevice().createTextureView(copy);
				copyW = w;
				copyH = h;
			}
			CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
			encoder.copyTextureToTexture(fb.getColorAttachment(), copy, 0, 0, 0, 0, 0, w, h);

			GpuBufferSlice uniforms = RenderSystem.getDynamicUniforms().write(new Matrix4f(),
				new Vector4f(m.saturation.getFloat() / 100f, m.contrast.getFloat() / 100f, m.brightness.getFloat() / 100f, m.vibrance.getFloat() / 100f),
				new Vector3f(m.vignette.getFloat() / 100f, m.warmth.getFloat() / 100f, 0f), new Matrix4f());
			RenderSystem.ShapeIndexBuffer indices = RenderSystem.getSequentialBuffer(VertexFormat.DrawMode.QUADS);
			try (RenderPass pass = encoder.createRenderPass(() -> "Starfall colour grade", fb.getColorAttachmentView(), OptionalInt.empty())) {
				pass.setPipeline(PIPELINE);
				pass.setUniform("DynamicTransforms", uniforms);
				pass.bindTexture("InSampler", copyView, RenderSystem.getSamplerCache().get(FilterMode.NEAREST));
				pass.setVertexBuffer(0, FullscreenQuad.buffer());
				pass.setIndexBuffer(indices.getIndexBuffer(FullscreenQuad.indexCount()), indices.getIndexType());
				pass.drawIndexed(0, 0, FullscreenQuad.indexCount(), 1);
			}
		} catch (Throwable t) {
			failed = true;
			StarfallClient.LOG.error("Colour grading disabled after an error", t);
		}
	}
}
