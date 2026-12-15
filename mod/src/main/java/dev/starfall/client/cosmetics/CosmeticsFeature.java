package dev.starfall.client.cosmetics;

import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.util.Render;
import java.util.Arrays;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.util.math.MatrixStack.Entry;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.RotationAxis;

public class CosmeticsFeature extends FeatureRenderer<PlayerEntityRenderState, PlayerEntityModel> {
   private static final float P = 0.0625F;
   private static final int FULL_BRIGHT = 15728880;
   private static final String[] HEART = new String[]{".x.x.", "xxxxx", "xxxxx", ".xxx.", "..x.."};
   private static final String[] SPARK = new String[]{"..x..", "..x..", "xxxxx", "..x..", "..x.."};
   private static final String[] SMALL = new String[]{".x.", "xxx", ".x."};
   private static final String[] NOTE = new String[]{"..xx", "..xx", "..x.", "..x.", "xxx.", "xxx."};
   private static final String[] FLAKE = new String[]{"x.x.x", ".xxx.", "xx.xx", ".xxx.", "x.x.x"};
   private static final String[] HEXAGRAM = new String[]{"...x...", "..x.x..", "xxxxxxx", ".x...x.", "xxxxxxx", "..x.x..", "...x..."};
   private static final int[][] LAG_PATTERNS = new int[][]{{1}, {2}, {3}, {4}, {1, 2}, {3, 4}, {1, 3}, {2, 4}, {1, 4}, {0}, {0, 1}, {2, 3}};
   private static final char[][][] SPRITES = new char[5][][];
   private static final float CELL = 0.85F;
   private static final float DEPTH = 0.5F;

   public CosmeticsFeature(FeatureRendererContext<PlayerEntityRenderState, PlayerEntityModel> context) {
      super(context);
   }

   public void render(MatrixStack matrices, OrderedRenderCommandQueue queue, int light, PlayerEntityRenderState state, float limbAngle, float limbDistance) {
      if (!state.invisible) {
         MinecraftClient mc = MinecraftClient.getInstance();
         if (mc.world != null) {
            Entity e = mc.world.getEntityById(state.id);
            if (e instanceof PlayerEntity player) {
               // wing skins: drawn here instead of the elytra (see SkinWings)
               if (state instanceof dev.starfall.client.skins.WingFlap wf && wf.starfall$flap()) {
                  String ws = dev.starfall.client.skins.WeaponSkins.skinOf(player.getEquippedStack(net.minecraft.entity.EquipmentSlot.CHEST));
                  if (ws != null) dev.starfall.client.skins.SkinWings.render(matrices, queue, light, ((PlayerEntityModel)this.getContextModel()).getRootPart(), ((PlayerEntityModel)this.getContextModel()).body, ws, player.isGliding() || player.getAbilities().flying);
               }
               if (!ModuleManager.OPTIMIZE.hideCosmetics(mc, player)) {
                  Cosmetics.Set set = Cosmetics.of(player);
                  if (set != null) {
                     RenderLayer layer = RenderLayers.entityTranslucent(Cosmetics.white());
                     float time = (float)(System.currentTimeMillis() % 3600000L) / 1000.0F;
                     if (set.hat() != 0) {
                        matrices.push();
                        ((PlayerEntityModel)this.getContextModel()).getRootPart().applyTransform(matrices);
                        ((PlayerEntityModel)this.getContextModel()).head.applyTransform(matrices);
                        int hat = set.hat();
                        int lt = hat != 3 && hat != 11 ? light : 15728880;
                        float hatTime = hat == 11 ? time + e.getId() % 97 * 1.37F : time;
                        queue.submitCustom(matrices, layer, (entry, vc) -> hat(vc, entry, hat, lt, hatTime));
                        matrices.pop();
                     }

                     if (set.aura() != 0) {
                        int aura = set.aura();
                        int density = ModuleManager.COSMETICS.auraDensity.get();
                        int seed = e.getId();
                        matrices.push();
                        ((PlayerEntityModel)this.getContextModel()).getRootPart().applyTransform(matrices);
                        queue.submitCustom(matrices, layer, (entry, vc) -> aura(vc, entry, aura, density, seed, light, time));
                        matrices.pop();
                     }

                     // an elytra (with or without a skin) takes the place of the accessory wings while it is worn
                     boolean elytra = dev.starfall.client.skins.WeaponSkins.kindOf(player.getEquippedStack(net.minecraft.entity.EquipmentSlot.CHEST)) == dev.starfall.client.skins.WeaponSkins.Kind.ELYTRA;
                     if (set.wings() != 0 && !elytra) {
                        matrices.push();
                        ((PlayerEntityModel)this.getContextModel()).getRootPart().applyTransform(matrices);
                        ((PlayerEntityModel)this.getContextModel()).body.applyTransform(matrices);
                        int wings = set.wings();
                        int lt = light;
                        boolean flying = player.isGliding() || player.getAbilities().flying;
                        float cycle = time * (flying ? 6.4F : 2.2F) + (e.getId() & 31) * 0.31F;
                        float flap = (float)Math.sin(cycle) * (flying ? 24.0F : 7.0F);
                        float stride = (float)Math.sin(limbAngle * 0.67F) * Math.min(6.0F, limbDistance * 7.0F);

                        for (int side = -1; side <= 1; side += 2) {
                           matrices.push();
                           matrices.translate(side * 1.0F * 0.0625F, 0.0625F, 0.15F);
                           matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * -((flying ? 48.0F : 23.0F) + flap) - stride));
                           matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * (flying ? 9.0F : 3.0F) + stride * 0.6F));
                           int s = side;
                           queue.submitCustom(matrices, layer, (entry, vc) -> wing(vc, entry, wings, s, lt, time));
                           matrices.pop();
                        }

                        matrices.pop();
                     }
                  }
               }
            }
         }
      }
   }

   private static void vertex(VertexConsumer vc, Entry e, float x, float y, float z, int color, int light, float nx, float ny, float nz) {
      vc.vertex(e, x, y, z).color(color).texture(0.5F, 0.5F).overlay(OverlayTexture.DEFAULT_UV).light(light).normal(e, nx, ny, nz);
   }

   private static int shade(int color, float k) {
      int a = color >>> 24;
      int r = Math.min(255, (int)((color >> 16 & 0xFF) * k));
      int g = Math.min(255, (int)((color >> 8 & 0xFF) * k));
      int b = Math.min(255, (int)((color & 0xFF) * k));
      return a << 24 | r << 16 | g << 8 | b;
   }

   private static final int[] SPIKES = {-4, -2, 0, 2, 4};
   private static final int[] GEMS = {-2084790, -13606688, -13582240, -5226272};
   private static final int[] HAT_STRIPES = {-9827316, -7729136, -6285288, -2570064};
   private static final int[] AURA_WARM = {16769126, 16753434, 16734746};
   private static final int[] AURA_COLD = {12124159, 6219519, 3127000};
   private static final int[] BULBS = {-50373, -12845206, -9925, -11698689};
   /** Face bits for {@link #box(VertexConsumer, Entry, float, float, float, float, float, float, int, int, int)}. */
   private static final int FACE_BOTTOM = 1, FACE_TOP = 2, ALL_FACES = 63;

   private static void box(VertexConsumer vc, Entry e, float x1, float y1, float z1, float x2, float y2, float z2, int color, int light) {
      box(vc, e, x1, y1, z1, x2, y2, z2, color, light, ALL_FACES);
   }

   private static void box(VertexConsumer vc, Entry e, float x1, float y1, float z1, float x2, float y2, float z2, int color, int light, int faces) {
      float a = Math.min(x1, x2) * 0.0625F;
      float d = Math.max(x1, x2) * 0.0625F;
      float b = Math.min(y1, y2) * 0.0625F;
      float f = Math.max(y1, y2) * 0.0625F;
      float c = Math.min(z1, z2) * 0.0625F;
      float g = Math.max(z1, z2) * 0.0625F;
      if ((faces & FACE_BOTTOM) != 0) quad(vc, e, a, b, c, d, b, c, d, b, g, a, b, g, shade(color, 1.12F), light, 0.0F, -1.0F, 0.0F);
      if ((faces & FACE_TOP) != 0) quad(vc, e, a, f, c, a, f, g, d, f, g, d, f, c, shade(color, 0.62F), light, 0.0F, 1.0F, 0.0F);
      quad(vc, e, a, b, c, a, f, c, d, f, c, d, b, c, shade(color, 0.92F), light, 0.0F, 0.0F, -1.0F);
      quad(vc, e, a, b, g, d, b, g, d, f, g, a, f, g, color, light, 0.0F, 0.0F, 1.0F);
      quad(vc, e, a, b, c, a, b, g, a, f, g, a, f, c, shade(color, 0.78F), light, -1.0F, 0.0F, 0.0F);
      quad(vc, e, d, b, c, d, f, c, d, f, g, d, b, g, shade(color, 0.86F), light, 1.0F, 0.0F, 0.0F);
   }

   private static void quad(
      VertexConsumer vc,
      Entry e,
      float x1,
      float y1,
      float z1,
      float x2,
      float y2,
      float z2,
      float x3,
      float y3,
      float z3,
      float x4,
      float y4,
      float z4,
      int color,
      int light,
      float nx,
      float ny,
      float nz
   ) {
      vertex(vc, e, x1, y1, z1, color, light, nx, ny, nz);
      vertex(vc, e, x2, y2, z2, color, light, nx, ny, nz);
      vertex(vc, e, x3, y3, z3, color, light, nx, ny, nz);
      vertex(vc, e, x4, y4, z4, color, light, nx, ny, nz);
   }

   private static void vox(VertexConsumer vc, Entry e, float x, float y, float z, int color, int light) {
      box(vc, e, x, y, z, x + 1.0F, y + 1.0F, z + 1.0F, color, light);
   }

   private static void ring(VertexConsumer vc, Entry e, int half, float y, float h, int color, int alt, int light) {
      for (int i = -half; i < half; i++) {
         int c = (i & 1) == 0 ? color : alt;
         box(vc, e, i, y, -half, i + 1, y + h, -half + 1, c, light);
         box(vc, e, i, y, half - 1, i + 1, y + h, half, c, light);
      }

      for (int i = -half + 1; i < half - 1; i++) {
         int c = (i & 1) == 0 ? alt : color;
         box(vc, e, -half, y, i, -half + 1, y + h, i + 1, c, light);
         box(vc, e, half - 1, y, i, half, y + h, i + 1, c, light);
      }
   }

   private static void hat(VertexConsumer vc, Entry e, int hat, int light, float time) {
      switch (hat) {
         case 1: {
            int black = -15066592;
            int dark = -15724524;
            box(vc, e, -6.0F, -9.0F, -6.0F, 6.0F, -8.0F, 6.0F, dark, light);
            box(vc, e, -4.0F, -16.0F, -4.0F, 4.0F, -9.0F, 4.0F, black, light);
            box(vc, e, -4.0F, -16.0F, -4.0F, -3.0F, -10.0F, -3.9F, -12961210, light);
            box(vc, e, -4.05F, -11.0F, -4.05F, 4.05F, -9.0F, 4.05F, -5036998, light);
            box(vc, e, -1.0F, -11.0F, -4.3F, 1.0F, -9.0F, -4.05F, -867792, light);
            box(vc, e, -0.4F, -10.4F, -4.4F, 0.4F, -9.6F, -4.3F, -8758768, light);
            break;
         }
         case 2: {
            int gold = -867792;
            int goldDark = -3631588;
            ring(vc, e, 5, -10.0F, 2.0F, gold, goldDark, light);
            int[] spikes = SPIKES;

            for (int sx : spikes) {
               float xx = sx - 0.5F;
               box(vc, e, xx, -12.0F, -5.0F, xx + 1.0F, -10.0F, -4.0F, gold, light);
               box(vc, e, xx, -12.0F, 4.0F, xx + 1.0F, -10.0F, 5.0F, gold, light);
               box(vc, e, -5.0F, -12.0F, xx, -4.0F, -10.0F, xx + 1.0F, gold, light);
               box(vc, e, 4.0F, -12.0F, xx, 5.0F, -10.0F, xx + 1.0F, gold, light);
            }

            int[] gems = GEMS;

            for (int i = 0; i < 4; i++) {
               int g = gems[i];
               switch (i) {
                  case 0:
                     box(vc, e, -0.5F, -13.0F, -5.1F, 0.5F, -12.0F, -4.1F, g, 15728880);
                     break;
                  case 1:
                     box(vc, e, -0.5F, -13.0F, 4.1F, 0.5F, -12.0F, 5.1F, g, 15728880);
                     break;
                  case 2:
                     box(vc, e, -5.1F, -13.0F, -0.5F, -4.1F, -12.0F, 0.5F, g, 15728880);
                     break;
                  default:
                     box(vc, e, 4.1F, -13.0F, -0.5F, 5.1F, -12.0F, 0.5F, g, 15728880);
               }
            }

            box(vc, e, -1.0F, -10.8F, -5.2F, 1.0F, -9.2F, -5.0F, -2084790, 15728880);
            break;
         }
         case 3: {
            float y = -12.0F + (float)Math.round(Math.sin(time * 2.0F) * 2.0) / 2.0F;
            int r = 5;

            for (int xx = -r; xx <= r; xx++) {
               for (int z = -r; z <= r; z++) {
                  double d = Math.sqrt(xx * xx + z * z);
                  if (!(d < r - 0.6) && !(d > r + 0.4)) {
                     boolean bright = (xx + z + (int)(time * 4.0F) & 3) == 0;
                     box(vc, e, xx - 0.5F, y, z - 0.5F, xx + 0.5F, y + 0.7F, z + 0.5F, bright ? -1 : -6528, light);
                  }
               }
            }
            break;
         }
         case 4: {
            int fur = -14013904;
            int pink = -877643;
            box(vc, e, -4.0F, -9.0F, -1.0F, -1.0F, -8.0F, 0.0F, fur, light);
            box(vc, e, -4.0F, -10.0F, -1.0F, -2.0F, -9.0F, 0.0F, fur, light);
            box(vc, e, -4.0F, -11.0F, -1.0F, -3.0F, -10.0F, 0.0F, fur, light);
            box(vc, e, -3.6F, -9.8F, -1.15F, -2.4F, -8.2F, -1.0F, pink, light);
            box(vc, e, 1.0F, -9.0F, -1.0F, 4.0F, -8.0F, 0.0F, fur, light);
            box(vc, e, 2.0F, -10.0F, -1.0F, 4.0F, -9.0F, 0.0F, fur, light);
            box(vc, e, 3.0F, -11.0F, -1.0F, 4.0F, -10.0F, 0.0F, fur, light);
            box(vc, e, 2.4F, -9.8F, -1.15F, 3.6F, -8.2F, -1.0F, pink, light);
            break;
         }
         case 5: {
            int brim = -13755579;
            int cone = -11916432;
            int band = -8699976;
            box(vc, e, -7.0F, -9.0F, -7.0F, 7.0F, -8.0F, 7.0F, brim, light);
            int size = 5;
            float y = -9.0F;
            float lean = 0.0F;

            for (int i = 0; i < 6; i++) {
               box(vc, e, -size, y - 2.0F, -size + lean, size, y, size + lean, i == 0 ? band : cone, light);
               y -= 2.0F;
               lean += 0.7F;
               size = Math.max(1, size - 1);
            }

            box(vc, e, -0.5F, -10.8F, -5.3F, 0.5F, -9.2F, -5.05F, -6528, 15728880);
            box(vc, e, -1.2F, -10.3F, -5.3F, 1.2F, -9.7F, -5.05F, -6528, 15728880);
            break;
         }
         case 6: {
            for (int s = -1; s <= 1; s += 2) {
               float xx = s * 3;
               int[] c = HAT_STRIPES;
               vox(vc, e, xx - 0.5F + s * 0, -9.0F, -0.5F, c[0], light);
               vox(vc, e, xx - 0.5F + s * 1, -10.0F, -0.5F, c[1], light);
               vox(vc, e, xx - 0.5F + s * 1.5F, -11.0F, -0.5F, c[2], light);
               box(vc, e, xx - 0.3F + s * 1.6F, -12.0F, -0.3F, xx + 0.3F + s * 1.6F, -11.0F, 0.3F, c[3], light);
            }
            break;
         }
         case 7: {
            int fur = -723206;
            int furShade = -2695962;
            int red = -3661778;
            int redDark = -6679006;
            box(vc, e, -4.6F, -10.0F, -4.6F, 4.6F, -8.0F, 4.6F, fur, light);
            ring(vc, e, 5, -10.0F, 2.0F, fur, furShade, light);
            float size = 4.2F;
            float y = -10.0F;
            float side = 0.0F;
            float back = 0.0F;

            for (int i = 0; i < 5; i++) {
               box(vc, e, -size + side, y - 1.6F, -size + back, size + side, y, size + back, i % 2 == 0 ? red : redDark, light);
               y--;
               back += 0.9F;
               side += 0.35F;
               size = Math.max(1.0F, size - 0.75F);
            }

            box(vc, e, side - 0.9F, y - 0.6F, back + 0.2F, side + 0.9F, y + 1.0F, back + 2.4F, red, light);
            box(vc, e, side - 0.7F, y + 0.6F, back + 2.0F, side + 0.7F, y + 2.2F, back + 3.4F, redDark, light);
            box(vc, e, side - 1.3F, y + 2.0F, back + 2.6F, side + 1.3F, y + 4.4F, back + 4.9F, fur, light);
            break;
         }
         case 8: {
            int glass = 1015863551;
            int rim = -2134904833;
            box(vc, e, -5.0F, -9.4F, -5.0F, 5.0F, -9.0F, 5.0F, glass, light);
            box(vc, e, -5.0F, -9.0F, -5.2F, 5.0F, 0.5F, -4.9F, glass, light);
            box(vc, e, -5.0F, -9.0F, 4.9F, 5.0F, 0.5F, 5.2F, glass, light);
            box(vc, e, -5.2F, -9.0F, -5.0F, -4.9F, 0.5F, 5.0F, glass, light);
            box(vc, e, 4.9F, -9.0F, -5.0F, 5.2F, 0.5F, 5.0F, glass, light);
            box(vc, e, -5.25F, 0.2F, -5.25F, 5.25F, 0.9F, 5.25F, rim, light);
            float gx = -4.5F + time * 3.0F % 12.0F;
            if (gx < 4.0F) {
               box(vc, e, gx, -8.5F, -5.3F, gx + 0.8F, -1.0F, -5.21F, -922746881, 15728880);
            }

            box(vc, e, -3.5F, -8.2F, -5.3F, -2.5F, -7.2F, -5.21F, -520093697, 15728880);
            break;
         }
         case 9: {
            float y0 = -11.0F + (float)Math.sin(time * 1.5) * 0.4F;
            int lit = -1;
            int shade = -2300682;
            box(vc, e, -4.5F, y0 - 1.5F, -2.5F, 4.5F, y0, 2.5F, shade, light);
            box(vc, e, -4.2F, y0 - 2.5F, -2.3F, 4.2F, y0 - 0.8F, 2.3F, lit, light);
            box(vc, e, -2.2F, y0 - 4.2F, -1.8F, 1.8F, y0 - 2.0F, 1.8F, lit, light);
            box(vc, e, 0.5F, y0 - 3.6F, -1.6F, 3.8F, y0 - 1.8F, 1.6F, lit, light);
            box(vc, e, -5.3F, y0 - 2.0F, -1.6F, -3.6F, y0 - 0.5F, 1.6F, lit, light);
            if (Math.sin(time * 3.0F) > -0.2) {
               float sy = y0 - 5.5F;
               box(vc, e, 3.2F, sy - 0.25F, -0.25F, 5.2F, sy + 0.25F, 0.25F, -3672, 15728880);
               box(vc, e, 3.95F, sy - 1.0F, -0.25F, 4.45F, sy + 1.0F, 0.25F, -3672, 15728880);
            }
            break;
         }
         case 10: {
            box(vc, e, -5.0F, -9.0F, -4.6F, 5.0F, 0.4F, 5.0F, -9541022, light);
            box(vc, e, -5.3F, -9.3F, -4.9F, 5.3F, -8.7F, 5.3F, -11054260, light);
            box(vc, e, -1.6F, -12.5F, -0.25F, -1.1F, -9.3F, 0.25F, -14013910, light);
            box(vc, e, 1.1F, -12.0F, -0.25F, 1.6F, -9.3F, 0.25F, -14013910, light);
            box(vc, e, -2.4F, -13.0F, -0.3F, -1.4F, -12.4F, 0.3F, -6645094, light);
            box(vc, e, 4.2F, -3.0F, -4.75F, 4.8F, -2.4F, -4.6F, -4673376, light);
            boolean smile = time % 9.0F > 7.6F;
            int frame = (int)(time * 14.0F);

            for (int yy = 0; yy < 6; yy++) {
               for (int xx = 0; xx < 7; xx++) {
                  int col;
                  if (smile) {
                     boolean eye = yy == 1 && (xx == 2 || xx == 4);
                     boolean mouth = yy == 3 && (xx == 1 || xx == 5) || yy == 4 && xx >= 2 && xx <= 4;
                     col = !eye && !mouth ? -2564908 : -15724528;
                  } else {
                     int v = 40 + (int)(noise(xx, yy, frame) * 200.0F);
                     col = 0xFF000000 | v << 16 | v << 8 | v;
                  }

                  box(vc, e, -4.2F + xx * 1.1F, -8.2F + yy * 1.05F, -4.75F, -3.1F + xx * 1.1F, -7.15F + yy * 1.05F, -4.62F, col, 15728880);
               }
            }
            break;
         }
         case 11: {
            lagHead(vc, e, time, light);
            break;
         }
         case 12: {
            int dark = -9746904;
            int mid = -8103372;
            int tip = -5207460;

            for (int s = -1; s <= 1; s += 2) {
               box(vc, e, s * 2.5F - 0.5F, -10.0F, -0.5F, s * 2.5F + 0.5F, -8.0F, 0.5F, dark, light);
               box(vc, e, s * 3.0F - 0.5F, -12.0F, -0.5F, s * 3.0F + 0.5F, -10.0F, 0.5F, mid, light);
               box(vc, e, s * 3.6F - 0.5F, -14.0F, -0.5F, s * 3.6F + 0.5F, -12.0F, 0.5F, mid, light);
               box(vc, e, s * 4.1F - 0.4F, -15.2F, -0.4F, s * 4.1F + 0.4F, -14.0F, 0.4F, tip, light);
               box(vc, e, s * 4.2F - 0.5F, -11.6F, -0.4F, s * 5.6F + 0.5F * s, -10.8F, 0.4F, mid, light);
               box(vc, e, s * 5.6F - 0.4F, -12.8F, -0.4F, s * 5.6F + 0.4F, -11.6F, 0.4F, tip, light);
               box(vc, e, s * 2.2F - 0.4F, -13.2F, -0.4F, s * 2.2F + 0.4F, -12.0F, 0.4F, tip, light);
            }

            float sw = (float)Math.sin(time * 4.0F) * 0.4F;
            box(vc, e, -0.7F + sw, -9.4F, -5.4F, 0.7F + sw, -8.0F, -4.8F, -867792, light);
            box(vc, e, -0.25F + sw, -8.2F, -5.5F, 0.25F + sw, -7.7F, -5.2F, -8758768, light);
            break;
         }
         case 13: {
            box(vc, e, -5.65F, -9.0F, -5.65F, 5.65F, -8.0F, 5.65F, -3218182, light);
            box(vc, e, -4.35F, -12.5F, -4.35F, 4.35F, -8.9F, 4.35F, -787713, light);
            box(vc, e, -4.42F, -10.0F, -4.42F, 4.42F, -9.05F, 4.42F, -14328914, light);

            for (int y = 0; y < HEXAGRAM.length; y++) {
               for (int x = 0; x < HEXAGRAM[y].length(); x++) {
                  if (HEXAGRAM[y].charAt(x) == 'x') {
                     float left = (x - 3.5F) * 0.3F;
                     float top = -12.3F + y * 0.3F;
                     box(vc, e, left, top, -4.47F, left + 0.3F, top + 0.3F, -4.34F, -14328914, light);
                  }
               }
            }
         }
      }
   }

   private static void lagHead(VertexConsumer vc, Entry e, float time, int light) {
      int win = (int)Math.floor(time / 60.0F);
      float start = 10.0F + noise(win, 77, 5) * 40.0F;
      float dur = 1.0F + noise(win, 78, 5);
      float local = time - win * 60.0F - start;
      if (local >= 0.0F && local < dur) {
         eyeHead(vc, e, local / dur * 1.5F);
      } else {
         float cyc = time % 3.7F;
         if (cyc < 0.45F || cyc > 2.1F && cyc < 2.25F) {
            int step = (int)(time * 12.0F);

            for (int copy = 0; copy < 2 && (copy != 1 || !(noise(step, 7, 3) < 0.5F)); copy++) {
               float jx = (noise(step, 1 + copy, 9) - 0.5F) * 3.0F;
               float jy = (noise(step, 2 + copy, 9) - 0.5F) * 2.0F;
               float jz = (noise(step, 3 + copy, 9) - 0.5F) * 2.0F;
               int alpha = copy == 0 ? 255 : 128;

               for (int i = 0; i < 2; i++) {
                  for (int j = 0; j < 2; j++) {
                     for (int k = 0; k < 2; k++) {
                        boolean magenta = (i + j + k) % 2 == 0;
                        int col = alpha << 24 | (magenta ? 16253148 : 0);
                        float x0 = -4.75F + i * 4.75F + jx;
                        float y0 = -8.75F + j * 4.75F + jy;
                        float z0 = -4.75F + k * 4.75F + jz;
                        box(vc, e, x0, y0, z0, x0 + 4.75F, y0 + 4.75F, z0 + 4.75F, col, magenta ? 15728880 : light);
                     }
                  }
               }
            }
         }
      }
   }

   private static void shape(VertexConsumer vc, Entry e, String[] rows, float cx, float cy, float cz, float ang, float px, int color, int light) {
      float ux = -((float)Math.sin(ang));
      float uz = (float)Math.cos(ang);
      int h = rows.length;
      int w = rows[0].length();

      for (int y = 0; y < h; y++) {
         for (int x = 0; x < w; x++) {
            if (rows[y].charAt(x) == 'x') {
               float ox = (x - w / 2.0F) * px;
               float oy = (y - h / 2.0F) * px;
               float bx = cx + ux * ox;
               float bz = cz + uz * ox;
               float by = cy + oy;
               box(vc, e, bx, by, bz, bx + px, by + px, bz + px, color, light);
            }
         }
      }
   }

   private static int withAlpha(int rgb, float a) {
      return Math.max(0, Math.min(255, (int)(a * 255.0F))) << 24 | rgb & 16777215;
   }

   private static void aura(VertexConsumer vc, Entry e, int aura, int density, int seed, int light, float time) {
      if (aura == 12) {
         lagBody(vc, e, time, light, seed);
      } else if (aura == 13) {
         fireworks(vc, e, time, seed);
      } else {
         int n = density == 0 ? 7 : (density == 2 ? 18 : 12);
         boolean rising = aura == 1 || aura == 2 || aura == 5 || aura == 6 || aura == 7 || aura == 9;
         boolean falling = aura == 4 || aura == 8 || aura == 11;
         float speed = aura != 2 && aura != 7 ? (aura == 9 ? 0.3F : 0.22F) : 0.55F;

         for (int i = 0; i < n; i++) {
            float h1 = noise(i, 1, aura + seed);
            float h2 = noise(i, 2, aura + seed);
            float h3 = noise(i, 3, aura + seed);
            float phase = (time * speed * (0.6F + 0.8F * h2) + h1) % 1.0F;
            float ang = (float)(h3 * Math.PI * 2.0 + time * 0.7 * (h1 > 0.5F ? 1 : -1));
            float r = 6.5F + h2 * 3.5F;
            float y = rising ? 24.0F - phase * 36.0F : (falling ? -12.0F + phase * 36.0F : -6.0F + h2 * 28.0F + (float)Math.sin(time + i) * 2.0F);
            float sway = falling ? (float)Math.sin(time * 2.0F + i) * 1.2F : 0.0F;
            float x = (float)Math.cos(ang) * r + sway;
            float z = (float)Math.sin(ang) * r;
            float fade = !rising && !falling ? 0.6F + 0.4F * (float)Math.sin(time * 2.0F + i * 1.7) : (float)Math.sin(phase * Math.PI);
            switch (aura) {
               case 1: {
                  shape(vc, e, HEART, x, y, z, ang, 0.45F, withAlpha(16731501, fade), light);
                  break;
               }
               case 2:
               case 7: {
                  int[] cols = aura == 2 ? AURA_WARM : AURA_COLD;

                  for (int k = 0; k < 3; k++) {
                     float s2x = (1.1F - k * 0.3F) * (1.0F - phase * 0.6F);
                     float fy = y - k * 0.9F;
                     float fx = x + (float)Math.sin(time * 9.0F + i + k) * 0.25F;
                     box(
                        vc,
                        e,
                        fx - s2x / 2.0F,
                        fy - s2x / 2.0F,
                        z - s2x / 2.0F,
                        fx + s2x / 2.0F,
                        fy + s2x / 2.0F,
                        z + s2x / 2.0F,
                        withAlpha(cols[k], fade),
                        15728880
                     );
                  }
                  break;
               }
               case 3: {
                  shape(vc, e, SPARK, x, y, z, ang, 0.3F, withAlpha(i % 3 == 0 ? 14267391 : (i % 3 == 1 ? 11562239 : 8019199), fade), 15728880);
                  break;
               }
               case 4: {
                  shape(vc, e, FLAKE, x, y, z, ang + time, 0.28F, withAlpha(15398655, fade), light);
                  break;
               }
               case 5: {
                  shape(vc, e, SPARK, x, y, z, ang, 0.3F, withAlpha(16774048, fade * (0.6F + 0.4F * (float)Math.sin(time * 6.0F + i))), 15728880);
                  break;
               }
               case 6: {
                  shape(vc, e, NOTE, x, y, z, ang, 0.35F, withAlpha(Render.hsv((h1 + time * 0.1F) % 1.0F, 0.8F, 1.0F), fade), light);
                  break;
               }
               case 8: {
                  float tilt = (float)Math.sin(time * 3.0F + i) * 0.4F;
                  box(vc, e, x - 0.6F, y - tilt, z - 0.3F, x + 0.6F, y + 0.4F - tilt, z + 0.3F, withAlpha(i % 2 == 0 ? 16758741 : 16748479, fade), light);
                  break;
               }
               case 9: {
                  float s2 = 0.8F + h2 * 0.8F;
                  box(vc, e, x - s2, y - s2, z - s2, x + s2, y + s2, z + s2, withAlpha(12578815, fade * 0.35F), light);
                  box(
                     vc,
                     e,
                     x - s2 * 0.7F,
                     y - s2 * 0.8F,
                     z - s2 * 0.7F,
                     x - s2 * 0.2F,
                     y - s2 * 0.3F,
                     z - s2 * 0.2F,
                     withAlpha(16777215, fade * 0.9F),
                     15728880
                  );
                  break;
               }
               case 10: {
                  shape(vc, e, SMALL, x, y, z, ang, 0.25F, withAlpha(16777215, fade * (0.4F + 0.6F * (float)Math.abs(Math.sin(time * 5.0F + i)))), 15728880);
                  break;
               }
               case 11: {
                  int v = 120 + (int)(h2 * 100.0F);
                  box(vc, e, x - 0.3F, y - 0.15F, z - 0.3F, x + 0.3F, y + 0.15F, z + 0.3F, withAlpha(v << 16 | v << 8 | v, fade), light);
                  if (noise(i, (int)(time * 8.0F), 5) > 0.93F) {
                     int g = 40 + (int)(noise(i, (int)(time * 14.0F), 6) * 200.0F);
                     box(vc, e, x - 0.6F, y - 0.6F, z - 0.6F, x + 0.6F, y + 0.6F, z + 0.6F, withAlpha(g << 16 | g << 8 | g, 0.9F), 15728880);
                  }
               }
               case 12:
               case 13:
               default: {
                  break;
               }
               case 14: {
                  shape(vc, e, HEXAGRAM, x, y, z, ang, 0.33F, withAlpha(i % 2 == 0 ? 4292574 : 14349567, fade), 15728880);
               }
            }
         }
      }
   }

   private static void lagBody(VertexConsumer vc, Entry e, float time, int light, int seed) {
      float[][] partsBox = new float[][]{
         {-4.0F, 0.0F, -2.0F, 4.0F, 12.0F, 2.0F},
         {-8.0F, 0.0F, -2.0F, -4.0F, 12.0F, 2.0F},
         {4.0F, 0.0F, -2.0F, 8.0F, 12.0F, 2.0F},
         {-4.0F, 12.0F, -2.0F, 0.0F, 24.0F, 2.0F},
         {0.0F, 12.0F, -2.0F, 4.0F, 24.0F, 2.0F}
      };
      float t = time + seed % 53 * 0.71F;
      int win = (int)Math.floor(t / 1.6F);
      if (!(noise(win, 41, 7) > 0.62F)) {
         float start = noise(win, 42, 7) * 1.0F;
         float dur = 0.2F + noise(win, 43, 7) * 0.35F;
         float local = t - win * 1.6F - start;
         if (!(local < 0.0F) && !(local > dur)) {
            int[] pattern = LAG_PATTERNS[(int)(noise(win, 44, 7) * LAG_PATTERNS.length) % LAG_PATTERNS.length];
            int step = (int)(time * 12.0F);

            for (int pi : pattern) {
               float[] b = partsBox[pi];
               float jx = (noise(step, pi, 21) - 0.5F) * 3.0F;
               float jy = (noise(step, pi, 22) - 0.5F) * 2.5F;
               float jz = (noise(step, pi, 23) - 0.5F) * 2.0F;
               checker(vc, e, b[0] + jx, b[1] + jy, b[2] + jz, b[3] + jx, b[4] + jy, b[5] + jz, 255, light);
               if (noise(step, pi, 24) > 0.6F) {
                  float gx = jx + (noise(step, pi, 25) - 0.5F) * 4.0F;
                  checker(vc, e, b[0] + gx, b[1] + jy, b[2] + jz, b[3] + gx, b[4] + jy, b[5] + jz, 112, light);
               }
            }
         }
      }
   }

   private static void checker(VertexConsumer vc, Entry e, float x0, float y0, float z0, float x1, float y1, float z1, int alpha, int light) {
      float inf = 0.5F;
      x0 -= inf;
      y0 -= inf;
      z0 -= inf;
      x1 += inf;
      y1 += inf;
      z1 += inf;
      int nx = Math.max(1, Math.round((x1 - x0) / 4.0F));
      int ny = Math.max(1, Math.round((y1 - y0) / 4.0F));
      int nz = Math.max(1, Math.round((z1 - z0) / 4.0F));
      float sx = (x1 - x0) / nx;
      float sy = (y1 - y0) / ny;
      float sz = (z1 - z0) / nz;

      for (int i = 0; i < nx; i++) {
         for (int j = 0; j < ny; j++) {
            for (int k = 0; k < nz; k++) {
               boolean m = (i + j + k) % 2 == 0;
               int col = alpha << 24 | (m ? 16253148 : 0);
               box(vc, e, x0 + i * sx, y0 + j * sy, z0 + k * sz, x0 + (i + 1) * sx, y0 + (j + 1) * sy, z0 + (k + 1) * sz, col, m ? 15728880 : light);
            }
         }
      }
   }

   private static void fireworks(VertexConsumer vc, Entry e, float time, int seed) {
      for (int slot = 0; slot < 3; slot++) {
         float period = 1.7F + slot * 0.35F;
         float tt = time + slot * 0.9F + seed % 5 * 0.21F;
         int cyc = (int)(tt / period);
         float prog = tt % period / period;
         if (!(prog > 0.8F)) {
            float q = prog / 0.8F;
            float ang = noise(cyc, slot, 31) * 6.2832F;
            float cx = (float)Math.cos(ang) * 6.0F;
            float cz = (float)Math.sin(ang) * 6.0F;
            float cy = -10.0F + noise(cyc, slot, 32) * 10.0F;
            int col = Render.hsv(noise(cyc, slot, 33), 0.75F, 1.0F) & 16777215;
            float rad = 4.5F * (float)Math.sqrt(q);

            for (int k = 0; k < 18; k++) {
               double fy = 1.0 - 2.0 * (k + 0.5) / 18.0;
               double rr = Math.sqrt(1.0 - fy * fy);
               double th = k * 2.39996;
               float px = cx + (float)(Math.cos(th) * rr) * rad;
               float py = cy + (float)fy * rad + q * q * 3.0F;
               float pz = cz + (float)(Math.sin(th) * rr) * rad;
               float s2 = 0.35F;
               box(vc, e, px - s2, py - s2, pz - s2, px + s2, py + s2, pz + s2, withAlpha(col, 1.0F - q), 15728880);
            }
         }
      }
   }

   private static void eyeHead(VertexConsumer vc, Entry e, float t) {
      float h = 4.75F;
      float top = -8.75F;
      float size = 2.0F * h;
      box(vc, e, -h, top, -h, h, top + size, h, -16448251, 15728880);
      float c = size / 8.0F;
      int look = t < 0.45F ? 0 : (t < 0.9F ? -1 : 1);
      boolean closed = t > 1.3F;

      for (int y = 0; y < 8; y++) {
         for (int x = 0; x < 8; x++) {
            float dx = x + 0.5F - 4.0F;
            float dy = y + 0.5F - 4.0F;
            boolean white = dx * dx / 14.0F + dy * dy / 7.0F <= 1.0F;
            if (white) {
               int col;
               if (closed) {
                  col = Math.abs(dy) < 0.6F ? -9826288 : -16448251;
               } else {
                  float ix = dx - look;
                  float d2 = ix * ix + dy * dy;
                  col = d2 <= 0.6F ? -16777216 : (d2 <= 2.6F ? -8776688 : -855830);
                  if (x == 4 + look && y == 2) {
                     col = -1;
                  }
               }

               if (col != -16448251) {
                  box(vc, e, -h + x * c, top + y * c, -h - 0.1F, -h + (x + 1) * c, top + (y + 1) * c, -h - 0.01F, col, 15728880);
               }
            }
         }
      }
   }

   private static float noise(int x, int y, int z) {
      int h = x * 374761393 + y * 668265263 + z * 1274126177;
      h = (h ^ h >>> 13) * 1274126177;
      return ((h ^ h >>> 16) & 16777215) / 1.6777216E7F;
   }

   private static void spinCube(VertexConsumer vc, Entry e, float cx, float cy, float cz, float half, float angle, boolean grass, int light) {
      float cos = (float)Math.cos(angle);
      float sin = (float)Math.sin(angle);
      float[][] faces = new float[][]{
         {-1.0F, -1.0F, -1.0F, 2.0F, 0.0F, 0.0F, 0.0F, 2.0F, 0.0F, 0.0F, 0.0F, -1.0F},
         {1.0F, -1.0F, 1.0F, -2.0F, 0.0F, 0.0F, 0.0F, 2.0F, 0.0F, 0.0F, 0.0F, 1.0F},
         {-1.0F, -1.0F, 1.0F, 0.0F, 0.0F, -2.0F, 0.0F, 2.0F, 0.0F, -1.0F, 0.0F, 0.0F},
         {1.0F, -1.0F, -1.0F, 0.0F, 0.0F, 2.0F, 0.0F, 2.0F, 0.0F, 1.0F, 0.0F, 0.0F},
         {-1.0F, -1.0F, 1.0F, 2.0F, 0.0F, 0.0F, 0.0F, 0.0F, -2.0F, 0.0F, -1.0F, 0.0F},
         {-1.0F, 1.0F, -1.0F, 2.0F, 0.0F, 0.0F, 0.0F, 0.0F, 2.0F, 0.0F, 1.0F, 0.0F}
      };

      for (int f = 0; f < 6; f++) {
         float[] d = faces[f];
         float shade = f == 4 ? 1.12F : (f == 5 ? 0.62F : (f < 2 ? 1.0F : 0.82F));

         for (int i = 0; i < 2; i++) {
            for (int j = 0; j < 2; j++) {
               int base = grass ? (f == 4 ? -10709444 : (j == 0 ? -10709444 : -9022408)) : ((i + j) % 2 == 0 ? -524068 : -16777216);
               int col = shade(base, shade);
               float[][] pts = new float[4][];
               float[][] uv = new float[][]{{i, j}, {i + 1, j}, {i + 1, j + 1}, {i, j + 1}};

               for (int k = 0; k < 4; k++) {
                  float lx = (d[0] + d[3] * uv[k][0] / 2.0F + d[6] * uv[k][1] / 2.0F) * half;
                  float ly = (d[1] + d[4] * uv[k][0] / 2.0F + d[7] * uv[k][1] / 2.0F) * half;
                  float lz = (d[2] + d[5] * uv[k][0] / 2.0F + d[8] * uv[k][1] / 2.0F) * half;
                  pts[k] = new float[]{(cx + lx * cos - lz * sin) * 0.0625F, (cy + ly) * 0.0625F, (cz + lx * sin + lz * cos) * 0.0625F};
               }

               float nx = d[9] * cos - d[11] * sin;
               float nz = d[9] * sin + d[11] * cos;
               int lt = grass ? light : 15728880;
               quad(
                  vc,
                  e,
                  pts[0][0],
                  pts[0][1],
                  pts[0][2],
                  pts[1][0],
                  pts[1][1],
                  pts[1][2],
                  pts[2][0],
                  pts[2][1],
                  pts[2][2],
                  pts[3][0],
                  pts[3][1],
                  pts[3][2],
                  col,
                  lt,
                  nx,
                  d[10],
                  nz
               );
               quad(
                  vc,
                  e,
                  pts[3][0],
                  pts[3][1],
                  pts[3][2],
                  pts[2][0],
                  pts[2][1],
                  pts[2][2],
                  pts[1][0],
                  pts[1][1],
                  pts[1][2],
                  pts[0][0],
                  pts[0][1],
                  pts[0][2],
                  col,
                  lt,
                  -nx,
                  -d[10],
                  -nz
               );
            }
         }
      }
   }

   private static int kindOf(int style) {
      return switch (style) {
         case 2, 4 -> 1;
         case 3 -> 2;
         default -> 0;
         case 8 -> 3;
         case 10 -> 4;
      };
   }

   private static char[][] sprite(int kind) {
      if (SPRITES[kind] == null) {
         SPRITES[kind] = build(kind);
      }

      return SPRITES[kind];
   }

   private static char[][] build(int kind) {
      int w = kind != 2 && kind != 3 ? (kind == 4 ? 20 : 24) : 22;
      int h = kind != 3 && kind != 4 ? (kind == 1 ? 22 : 23) : 19;
      char[][] g = new char[h][w];

      for (char[] row : g) {
         Arrays.fill(row, '.');
      }

      switch (kind) {
         case 0: {
            for (int xxx = 0; xxx < w; xxx++) {
               double f = xxx / (w - 1.0);
               int top = (int)Math.round(9.0 - 9.0 * Math.sin(f * Math.PI / 2.0));
               double scallop = Math.abs(Math.sin(Math.PI * (xxx + 0.5) / 4.0));
               double base = 17.0 - 3.0 * f;
               int bottom = Math.min(h - 1, (int)Math.round(base + 3.0 * scallop * (0.4 + 0.6 * f)));

               for (int y = top; y <= bottom; y++) {
                  int depth = y - top;
                  char ch = (char)(depth == 0 ? 104 : (depth <= 2 ? 97 : (y < base - 1.0 ? 98 : 99)));
                  if (ch == 'c' && xxx % 4 == 0) {
                     ch = 'e';
                  }

                  if (ch == 'b' && depth == 3 && xxx % 3 == 1) {
                     ch = 'e';
                  }

                  g[y][xxx] = ch;
               }
            }
            break;
         }
         case 1: {
            double[][] tips = new double[][]{{23.0, 0.0}, {21.0, 11.0}, {15.0, 18.0}, {7.0, 21.0}};
            double ry = 6.0;
            double[] ang = new double[4];
            double[] len = new double[4];

            for (int i = 0; i < 4; i++) {
               ang[i] = Math.atan2(tips[i][1] - ry, tips[i][0]);
               len[i] = Math.hypot(tips[i][0], tips[i][1] - ry);
            }

            for (int y = 0; y < h; y++) {
               for (int xx = 0; xx < w; xx++) {
                  double dx = xx + 0.5;
                  double dy = y + 0.5 - ry;
                  double r = Math.hypot(dx, dy);
                  double th = Math.atan2(dy, dx);
                  if (!(th < ang[0] - 0.06) && !(th > ang[3] + 0.06)) {
                     int i = 0;

                     while (i < 2 && th > ang[i + 1]) {
                        i++;
                     }

                     double u = Math.max(0.0, Math.min(1.0, (th - ang[i]) / (ang[i + 1] - ang[i])));
                     double lim = (len[i] + (len[i + 1] - len[i]) * u) * (1.0 - 0.28 * Math.sin(Math.PI * u));
                     if (!(r > lim + 0.3)) {
                        char ch = (char)(r < 5.0 ? 97 : 98);

                        for (double[] t : tips) {
                           double bx = t[0];
                           double by = t[1] - ry;
                           double k = Math.max(0.0, Math.min(1.0, (dx * bx + dy * by) / (bx * bx + by * by)));
                           if (Math.hypot(dx - bx * k, dy - by * k) < 0.62) {
                              ch = 'x';
                           }
                        }

                        g[y][xx] = ch;
                     }
                  }
               }
            }
            break;
         }
         case 2: {
            for (int y = 0; y < h; y++) {
               for (int x = 0; x < w; x++) {
                  double px = x + 0.5;
                  double py = y + 0.5;
                  boolean up = Math.pow((px - 11.0) / 10.5, 2.0) + Math.pow((py - 7.5) / 7.2, 2.0) <= 1.0;
                  boolean low = Math.pow((px - 8.0) / 7.0, 2.0) + Math.pow((py - 16.5) / 5.5, 2.0) <= 1.0;
                  if (up || low) {
                     double r = Math.hypot(px, py - 11.0);
                     char ch = (char)(r < 6.0 ? 97 : (r < 12.0 ? 98 : 99));
                     double th = Math.atan2(py - 11.0, px);

                     for (double va : new double[]{-0.62, -0.25, 0.18, 0.62}) {
                        if (Math.abs(th - va) * r < 0.45 && r > 2.0) {
                           ch = 'e';
                        }
                     }

                     double s1 = Math.hypot(px - 14.0, py - 6.5);
                     double s2 = Math.hypot(px - 9.0, py - 17.0);
                     if (s1 < 2.4 || s2 < 1.8) {
                        ch = 'd';
                     }

                     if (s1 < 1.1 || s2 < 0.8) {
                        ch = 'f';
                     }

                     g[y][x] = ch;
                  }
               }
            }
            break;
         }
         case 3: {
            double[][] puffs = new double[][]{
               {4.0, 11.0, 4.5}, {9.0, 7.0, 5.5}, {15.0, 6.5, 5.0}, {19.5, 9.5, 3.0}, {12.0, 12.5, 5.0}, {6.0, 14.0, 4.0}, {16.0, 13.0, 3.5}
            };

            for (int y = 0; y < h; y++) {
               for (int x = 0; x < w; x++) {
                  double px = x + 0.5;
                  double py = y + 0.5;

                  for (double[] c : puffs) {
                     double d = Math.hypot(px - c[0], py - c[1]);
                     if (!(d > c[2])) {
                        double rel = (py - c[1]) / c[2];
                        char ch = (char)(rel < -0.35 ? 104 : (rel > 0.45 ? 97 : 98));
                        if (g[y][x] == '.' || ch == 'h') {
                           g[y][x] = ch;
                        }
                     }
                  }
               }
            }

            for (int[] d : new int[][]{{8, 4}, {15, 3}, {12, 10}, {5, 12}, {18, 9}, {10, 15}}) {
               if (g[d[1]][d[0]] != '.') {
                  g[d[1]][d[0]] = 'd';
               }
            }
            break;
         }
         default: {
            for (int x = 0; x < w; x++) {
               int top = 7 - x / 3;
               int bottom = 17 - x / 5;

               for (int y = Math.max(0, top); y <= Math.min(h - 1, bottom); y++) {
                  g[y][x] = (char)((x / 2 + y / 2) % 2 == 0 ? 109 : 107);
               }
            }
         }
      }

      char[][] out = new char[h][];

      for (int y = 0; y < h; y++) {
         out[y] = (char[])g[y].clone();
      }

      for (int y = 0; y < h; y++) {
         for (int xxx = 0; xxx < w; xxx++) {
            if (g[y][xxx] != '.' && g[y][xxx] != 'x') {
               boolean edge = y == 0
                  || y == h - 1
                  || xxx == w - 1
                  || g[y - 1][xxx] == '.'
                  || g[y + 1][xxx] == '.'
                  || g[y][xxx + 1] == '.'
                  || xxx > 0 && g[y][xxx - 1] == '.';
               if (edge && kind != 4) {
                  out[y][xxx] = 'o';
               }
            }
         }
      }

      return out;
   }

   private static boolean glows(int style, char ch, int x, int y, float time) {
      return switch (style) {
         case 5 -> (x * 7 + y * 13 + (int)(time * 3.0F)) % 23 == 0;
         case 6, 9 -> true;
         case 7 -> Math.abs(x - (time * 10.0F % 44.0F - 10.0F) + y * 0.4F) < 1.2F;
         case 8 -> ch == 'd';
         case 10 -> ch == 'm';
         case 11 -> ch != 'o' && ch != 'h' && noise(x, y, 7) > 0.9F;
         default -> false;
      };
   }

   private static int wingColor(int style, char ch, int x, int y, float time) {
      switch (style) {
         case 1: {
            return switch (ch) {
               case 'a' -> -1183237;
               case 'b' -> -525825;
               default -> (x & 1) == 0 ? -1840649 : -2432269;
               case 'e' -> -4931362;
               case 'h' -> -1;
               case 'o' -> -6641972;
            };
         }
         case 2: {
            if (ch == 'o') {
               return -14023158;
            } else if (ch == 'x') {
               return -12973038;
            } else {
               if (ch == 'a') {
                  return -11923946;
               }

               return Render.lerpColor(-9563104, -7463894, (float)(0.5 + 0.5 * Math.sin(time * 2.5 + x * 0.35)));
            }
         }
         case 3: {
            switch (ch) {
               case 'd':
                  return -15724524;
               case 'e':
                  return -14277074;
               case 'f':
                  return -1;
               case 'o':
                  return -15329762;
               default:
                  float base = time * 0.06F + (ch == 'a' ? 0.0F : (ch == 'b' ? 0.08F : 0.16F)) + y * 0.01F;
                  return Render.hsv((base % 1.0F + 1.0F) % 1.0F, 0.75F, ch == 97 ? 0.85F : 1.0F);
            }
         }
         case 4: {
            return switch (ch) {
               case 'a' -> -13756600;
               case 'o' -> -15463900;
               case 'x' -> -3293717;
               default -> (x + y) % 3 == 0 ? Render.lerpColor(-10604916, -8764240, (float)(0.5 + 0.5 * Math.sin(time * 2.0F + x * 0.5))) : -11458950;
            };
         }
         case 5: {
            if (glows(5, ch, x, y, time) && ch != 'o') {
               return -251658241;
            }
            return switch (ch) {
               case 'a' -> -928454401;
               case 'b' -> -1194789633;
               default -> -1461125889;
               case 'e' -> -795813640;
               case 'h' -> -251658241;
               case 'o' -> -529479440;
            };
         }
         case 6:
         default: {
            if (ch == 'o') {
               return -5234680;
            } else if (ch == 'h') {
               return -3936;
            } else {
               if (ch == 'e') {
                  return -2074096;
               }

               float f = (float)(Math.sin(time * 9.0F + x * 1.3 + y * 0.9) * 0.5 + 0.5);
               int from = ch == 'a' ? -46576 : (ch == 'b' ? -30176 : -16336);
               int to = ch == 'a' ? -34280 : (ch == 'b' ? -16320 : -3936);
               return Render.lerpColor(from, to, f);
            }
         }
         case 7: {
            if (glows(7, ch, x, y, time)) {
               return -385875969;
            }
            return switch (ch) {
               case 'a' -> -1337937680;
               case 'b' -> -1872705281;
               default -> -2136938241;
               case 'e' -> -1056964609;
               case 'h' -> -251658241;
               case 'o' -> -534081576;
            };
         }
         case 8: {
            if (ch == 'd') {
               return Math.sin(time * 4.0F + x * 1.7 + y) > 0.2 ? -3672 : -591617;
            }
            return switch (ch) {
               case 'b' -> -591617;
               case 'h' -> -1;
               case 'o' -> -2300682;
               default -> Render.hsv((float)((0.55 + 0.15 * Math.sin(time * 0.5 + x * 0.1)) % 1.0), 0.18F, 1.0F);
            };
         }
         case 9: {
            if (ch == 'o') {
               return -15987700;
            } else {
               int frame = (int)(time * 14.0F);
               int v = 40 + (int)(noise(x, y, frame) * 200.0F);
               float glitch = noise(y, frame / 3, 5);
               if (glitch > 0.88F) {
                  return glitch > 0.94F
                     ? 0xFF000000 | Math.min(255, v + 60) << 16 | v / 3 << 8 | v / 3
                     : 0xFF000000 | v / 3 << 16 | Math.min(255, v + 40) << 8 | Math.min(255, v + 60);
               }

               return 0xFF000000 | v << 16 | v << 8 | v;
            }
         }
         case 10: {
            boolean grass = time % 7.0F < 1.1F;
            if (ch == 'm') {
               return grass ? -10709444 : -524068;
            }

            return grass ? -9022408 : -16777216;
         }
         case 11: {
            if (glows(11, ch, x, y, time)) {
               int[] bulbs = BULBS;
               int k = (int)(time * 2.0F + noise(x, y, 3) * 4.0F) & 3;
               return ((int)(time * 3.0F + x) & 1) == 0 ? bulbs[k] : shade(bulbs[k], 0.45F);
            }
            return switch (ch) {
               case 'a' -> -15445203;
               case 'b' -> -15309516;
               default -> -14976450;
               case 'e' -> -15778014;
               case 'h' -> -722689;
               case 'o' -> -16044518;
            };
         }
         case 12: {
            return switch (ch) {
               case 'a' -> -1707009;
               case 'b' -> -328193;
               default -> -9066520;
               case 'e' -> -13471539;
               case 'h' -> -1;
               case 'o' -> -14264668;
            };
         }
      }
   }

   private static void wing(VertexConsumer vc, Entry e, int style, int side, int light, float time) {
      char[][] g = sprite(kindOf(style));
      int h = g.length;
      int w = g[0].length;
      float curl = (float)(1.2 + Math.sin(time * 2.2) * 0.7);

      for (int x = 0; x < w; x++) {
         float f = x / (w - 1.0F);
         float zOff = (float)Math.sin(f * Math.PI / 2.0) * curl;
         float yOff = f * f * (float)Math.sin(time * 1.6 + 0.5) * 0.8F;

         for (int y = 0; y < h; y++) {
            char ch = g[y][x];
            if (ch != '.') {
               int color = wingColor(style, ch, x, y, time);
               float flutter = ch != 'c' && ch != 'e' ? 0.0F : (float)Math.sin(time * 5.0F + x * 0.7) * 0.12F;
               boolean front = ch == 'h' || ch == 'a';
               int faces = ALL_FACES;
               if (flutter == 0.0F) {
                  if (y > 0 && still(g[y - 1][x], front)) faces &= ~FACE_BOTTOM;
                  if (y + 1 < h && still(g[y + 1][x], front)) faces &= ~FACE_TOP;
               }
               float py = (y - 9) * 0.85F + yOff + flutter;
               float z0 = zOff + (front ? -0.1F : 0.0F);
               box(
                  vc,
                  e,
                  side * x * 0.85F,
                  py,
                  z0,
                  side * (x + 1) * 0.85F,
                  py + 0.85F,
                  z0 + (front ? 0.625F : 0.5F),
                  color,
                  glows(style, ch, x, y, time) ? 15728880 : light,
                  faces
               );
            }
         }
      }
   }

   /** A wing voxel that sits still (no flutter) at the given depth: it fully covers the face it shares. */
   private static boolean still(char ch, boolean front) {
      return ch != '.' && ch != 'c' && ch != 'e' && (ch == 'h' || ch == 'a') == front;
   }
}
