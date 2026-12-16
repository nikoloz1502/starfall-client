package dev.starfall.client.render;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderPipeline.Snippet;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.RenderSystem.ShapeIndexBuffer;
import com.mojang.blaze3d.textures.AddressMode;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.vertex.VertexFormat.DrawMode;
import dev.starfall.client.StarfallClient;
import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.module.client.InterfaceModule;
import dev.starfall.client.util.Theme;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.HashMap;
import java.util.Map;
import java.util.OptionalInt;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.GpuSampler;
import net.minecraft.client.gl.UniformType;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.stb.STBImage;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

public final class WallpaperRenderer {
   private static final long START = System.nanoTime();
   private static final RenderPipeline PIPELINE = pipeline(false);
   private static final RenderPipeline LEGACY_PIPELINE = pipeline(true);
   private static final RenderPipeline ART_PIPELINE = artPipeline();
   private static final Map<String, NativeImageBackedTexture> ART_CACHE = new HashMap<>();
   private static boolean failed;
   private static boolean legacyFailed;
   private static boolean artFailed;

   private static RenderPipeline pipeline(boolean legacy) {
      String name = legacy ? "legacy_wallpaper" : "wallpaper";
      return RenderPipeline.builder(new Snippet[0])
         .withUniform("DynamicTransforms", UniformType.UNIFORM_BUFFER)
         .withLocation(Identifier.of("starfall", "pipeline/" + name))
         .withVertexShader(Identifier.of("starfall", "core/wallpaper"))
         .withFragmentShader(Identifier.of("starfall", "core/" + name))
         .withoutBlend()
         .withDepthWrite(false)
         .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
         .withCull(false)
         .withVertexFormat(VertexFormats.POSITION, DrawMode.QUADS)
         .build();
   }

   private static RenderPipeline artPipeline() {
      return RenderPipeline.builder(new Snippet[0])
         .withUniform("DynamicTransforms", UniformType.UNIFORM_BUFFER)
         .withSampler("Sampler0")
         .withLocation(Identifier.of("starfall", "pipeline/wallpaper_art"))
         .withVertexShader(Identifier.of("starfall", "core/wallpaper"))
         .withFragmentShader(Identifier.of("starfall", "core/wallpaper_art"))
         .withoutBlend()
         .withDepthWrite(false)
         .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
         .withCull(false)
         .withVertexFormat(VertexFormats.POSITION, DrawMode.QUADS)
         .build();
   }

   private WallpaperRenderer() {
   }

   /** Maps modern wallpaper indices to bespoke illustrated artworks (Frutiger Aero=7, MC Weirdcore=10, Israel=19 stay procedural). */
   private static String artworkKey(int index) {
      return switch (index) {
         case 0, 5 -> "space";
         case 1 -> "aurora";
         case 2 -> "nebula";
         case 3, 15 -> "glass";
         case 4, 17 -> "dune";
         case 8 -> "dreamcore";
         case 9 -> "weirdcore";
         case 11 -> "newyear";
         case 12 -> "midnight";
         case 13 -> "oled";
         case 14 -> "graphite";
         case 16 -> "sakura";
         case 18 -> "glacier";
         default -> null;
      };
   }

   private static NativeImageBackedTexture loadArtwork(MinecraftClient mc, String key) {
      if (ART_CACHE.containsKey(key)) {
         return ART_CACHE.get(key);
      }
      Identifier resId = Identifier.of("starfall", "wallpapers/" + key + ".jpg");
      ByteBuffer encoded = null;
      ByteBuffer pixels = null;
      try (InputStream in = mc.getResourceManager().open(resId)) {
         byte[] bytes = in.readAllBytes();
         encoded = MemoryUtil.memAlloc(bytes.length);
         encoded.put(bytes).flip();
         try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer wb = stack.mallocInt(1);
            IntBuffer hb = stack.mallocInt(1);
            IntBuffer cb = stack.mallocInt(1);
            pixels = STBImage.stbi_load_from_memory(encoded, wb, hb, cb, 4);
            if (pixels == null) {
               throw new IllegalStateException("STBImage failed for " + key + ": " + STBImage.stbi_failure_reason());
            }
            int w = wb.get(0);
            int h = hb.get(0);
            NativeImage img = new NativeImage(w, h, false);
            int idx = 0;
            for (int y = 0; y < h; y++) {
               for (int x = 0; x < w; x++) {
                  int r = pixels.get(idx) & 0xFF;
                  int g = pixels.get(idx + 1) & 0xFF;
                  int b = pixels.get(idx + 2) & 0xFF;
                  int a = pixels.get(idx + 3) & 0xFF;
                  idx += 4;
                  img.setColorArgb(x, y, (a << 24) | (r << 16) | (g << 8) | b);
               }
            }
            NativeImageBackedTexture tex = new NativeImageBackedTexture(() -> "starfall_wallpaper_" + key, img);
            ART_CACHE.put(key, tex);
            return tex;
         }
      } catch (Throwable t) {
         StarfallClient.LOG.warn("Could not load artwork wallpaper '{}', falling back to shader", key, t);
         ART_CACHE.put(key, null);
         return null;
      } finally {
         if (pixels != null) {
            STBImage.stbi_image_free(pixels);
         }
         if (encoded != null) {
            MemoryUtil.memFree(encoded);
         }
      }
   }

   public static boolean render() {
      InterfaceModule ui = ModuleManager.INTERFACE;
      boolean legacy = ui.legacyWallpaperLook();
      int index = ui.selectedWallpaper();
      if (index == 6) {
         return false;
      }

      MinecraftClient mc = MinecraftClient.getInstance();
      float time = ui.animations.on() ? 4.0F + (float)(System.nanoTime() - START) / 1.0E9F * ui.wallpaperSpeed.getFloat() : 4.0F;
      float aspect = (float)mc.getWindow().getFramebufferWidth() / Math.max(1, mc.getWindow().getFramebufferHeight());
      int a = Theme.accent;
      float flags = (ui.wallpaperAccent.on() ? 1.0F : 0.0F) + (ui.smoothShapes.on() ? 0.0F : 4.0F);

      // Try bespoke illustrated artwork texture first for the 13 upgraded themes
      String artKey = (!legacy && !artFailed) ? artworkKey(index) : null;
      if (artKey != null) {
         NativeImageBackedTexture tex = loadArtwork(mc, artKey);
         if (tex != null && tex.getGlTextureView() != null) {
            try {
               GpuBufferSlice uniforms = RenderSystem.getDynamicUniforms()
                  .write(
                     new Matrix4f(),
                     new Vector4f(time, index, aspect, flags),
                     new Vector3f((a >> 16 & 0xFF) / 255.0F, (a >> 8 & 0xFF) / 255.0F, (a & 0xFF) / 255.0F),
                     new Matrix4f()
                  );
               GpuSampler sampler = RenderSystem.getSamplerCache()
                  .get(AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE, FilterMode.LINEAR, FilterMode.LINEAR, false);
               ShapeIndexBuffer indices = RenderSystem.getSequentialBuffer(DrawMode.QUADS);
               try (RenderPass pass = RenderSystem.getDevice()
                     .createCommandEncoder()
                     .createRenderPass(() -> "Starfall artwork wallpaper", mc.getFramebuffer().getColorAttachmentView(), OptionalInt.empty())) {
                  pass.setPipeline(ART_PIPELINE);
                  pass.bindTexture("Sampler0", tex.getGlTextureView(), sampler);
                  pass.setUniform("DynamicTransforms", uniforms);
                  pass.setVertexBuffer(0, FullscreenQuad.buffer());
                  pass.setIndexBuffer(indices.getIndexBuffer(FullscreenQuad.indexCount()), indices.getIndexType());
                  pass.drawIndexed(0, 0, FullscreenQuad.indexCount(), 1);
               }
               return true;
            } catch (Throwable t) {
               artFailed = true;
               StarfallClient.LOG.error("Artwork wallpaper pipeline failed, falling back to procedural shader", t);
            }
         }
      }

      if (legacy ? legacyFailed : failed) {
         return false;
      }

      try {
         GpuBufferSlice uniforms = RenderSystem.getDynamicUniforms()
            .write(
               new Matrix4f(),
               new Vector4f(time, index, aspect, flags),
               new Vector3f((a >> 16 & 0xFF) / 255.0F, (a >> 8 & 0xFF) / 255.0F, (a & 0xFF) / 255.0F),
               new Matrix4f()
            );
         ShapeIndexBuffer indices = RenderSystem.getSequentialBuffer(DrawMode.QUADS);
         try (RenderPass pass = RenderSystem.getDevice()
               .createCommandEncoder()
               .createRenderPass(() -> "Starfall wallpaper", mc.getFramebuffer().getColorAttachmentView(), OptionalInt.empty())) {
            pass.setPipeline(legacy ? LEGACY_PIPELINE : PIPELINE);
            pass.setUniform("DynamicTransforms", uniforms);
            pass.setVertexBuffer(0, FullscreenQuad.buffer());
            pass.setIndexBuffer(indices.getIndexBuffer(FullscreenQuad.indexCount()), indices.getIndexType());
            pass.drawIndexed(0, 0, FullscreenQuad.indexCount(), 1);
         }
         return true;
      } catch (Throwable t) {
         if (legacy) {
            legacyFailed = true;
         } else {
            failed = true;
         }
         StarfallClient.LOG.error("Wallpaper shader disabled after an error", t);
         return false;
      }
   }
}
