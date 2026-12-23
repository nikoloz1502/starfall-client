package dev.starfall.client.cosmetics;

import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.util.Render;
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

/**
 * High-detail 3D voxel cosmetics renderer for Starfall Client:
 *  - Sculpted multi-layered anatomical 3D wings (feathered, clawed dragon/demon, double-lobed butterfly, volumetric clouds)
 *  - Depth-tested solid rendering (entityCutoutNoCull) so wings & hats NEVER Z-fight, vanish, or flip inside-out at any angle
 *  - Symmetric articulated rolling-wave wing flap anchored cleanly to the player's upper back
 *  - Detailed multi-layered 3D hats and dynamic orbiting auras
 */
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
   private static final int[] SPIKES = {-4, -2, 0, 2, 4};
   private static final int[] GEMS = {0xFFE0305A, 0xFF305CE0, 0xFF30C470, 0xFFB040E0};
   private static final int[] HAT_STRIPES = {0xFF4B1218, 0xFF761B22, 0xFFA42428, 0xFFDC3A30};
   private static final int[] AURA_WARM = {16769126, 16753434, 16734746};
   private static final int[] AURA_COLD = {12124159, 6219519, 3127000};
   private static final int[] BULBS = {0xFFFF3B3B, 0xFF3BE07A, 0xFFFFD93B, 0xFF4DC4FF};

   public CosmeticsFeature(FeatureRendererContext<PlayerEntityRenderState, PlayerEntityModel> context) {
      super(context);
   }

   @Override
   public void render(MatrixStack matrices, OrderedRenderCommandQueue queue, int light, PlayerEntityRenderState state, float headYaw, float headPitch) {
      if (state.invisible) return;
      MinecraftClient mc = MinecraftClient.getInstance();
      if (mc.world == null) return;
      Entity e = mc.world.getEntityById(state.id);
      if (!(e instanceof PlayerEntity player)) return;

      PlayerEntityModel model = this.getContextModel();

      // Wing skins drawn instead of the elytra (local player + synced friends!)
      if (state instanceof dev.starfall.client.skins.WingFlap wf && wf.starfall$flap()) {
         String ws = dev.starfall.client.skins.WeaponSkins.skinOf(player.getUuid(), player.getEquippedStack(net.minecraft.entity.EquipmentSlot.CHEST));
         if (ws != null) {
            dev.starfall.client.skins.SkinWings.render(
               matrices, queue, light, model.getRootPart(), model.body, ws,
               player.isGliding() || player.getAbilities().flying, e.getId()
            );
         }
      }

      if (ModuleManager.OPTIMIZE.hideCosmetics(mc, player)) return;
      Cosmetics.Set set = Cosmetics.of(player);
      if (set == null) return;

      RenderLayer solidLayer = RenderLayers.entityCutoutNoCull(Cosmetics.white());
      RenderLayer transLayer = RenderLayers.entityTranslucent(Cosmetics.white());
      float time = (float)(System.currentTimeMillis() % 3600000L) / 1000.0F;

      boolean smoothRender = set.style() == 1;

      // 1. Hat
      if (set.hat() != 0) {
         matrices.push();
         model.getRootPart().applyTransform(matrices);
         model.head.applyTransform(matrices);
         int hat = set.hat();
         int lt = (hat == 3 || hat == 11 || hat == 13) ? FULL_BRIGHT : light;
         float hatTime = hat == 11 ? time + (e.getId() % 97) * 1.37F : time;
         RenderLayer hatLayer = (smoothRender || hat == 8 || hat == 11 || hat == 13) ? transLayer : solidLayer;
         queue.submitCustom(matrices, hatLayer, (entry, vc) -> {
            if (smoothRender) SmoothCosmeticsRenderer.renderHat(vc, entry, hat, lt, hatTime);
            else hat(vc, entry, hat, lt, hatTime);
         });
         matrices.pop();
      }

      // 2. Aura
      if (set.aura() != 0) {
         int aura = set.aura();
         int density = ModuleManager.COSMETICS.auraDensity.get();
         int seed = e.getId();
         matrices.push();
         model.getRootPart().applyTransform(matrices);
         queue.submitCustom(matrices, transLayer, (entry, vc) -> {
            if (smoothRender) SmoothCosmeticsRenderer.renderAura(vc, entry, aura, density, seed, light, time);
            else aura(vc, entry, aura, density, seed, light, time);
         });
         matrices.pop();
      }

      // 3. Sculpted 3D Wings (hidden when wearing elytra)
      boolean elytra = dev.starfall.client.skins.WeaponSkins.kindOf(player.getEquippedStack(net.minecraft.entity.EquipmentSlot.CHEST))
         == dev.starfall.client.skins.WeaponSkins.Kind.ELYTRA;
      if (set.wings() != 0 && !elytra) {
         int wings = set.wings();
         boolean translucentWing = (smoothRender || wings == 5 || wings == 7);
         RenderLayer wingLayer = translucentWing ? transLayer : solidLayer;
         boolean flying = player.isGliding() || player.getAbilities().flying;
         float phase = time * (flying ? 6.0F : 2.1F) + (e.getId() & 31) * 0.37F;
         float runMotion = Math.max(0.0F, Math.min(1.0F, state.limbSwingAmplitude));
         float limbPos = state.limbSwingAnimationProgress;
         // Smooth, strictly symmetric flap + gentle running sway (uses real limbSwing from state, NEVER headPitch!)
         float rootSweep = (flying ? 26.0F : 32.0F)
            + (float)Math.sin(phase) * (flying ? 26.0F : 7.5F)
            + runMotion * (6.0F + (float)Math.sin(limbPos * 0.66F) * 4.0F);
         float rootLift = (flying ? -8.0F : 5.0F) - (float)Math.cos(phase) * (flying ? 9.0F : 2.5F);
         float midBend = (flying ? 12.0F : 16.0F) + (float)Math.sin(phase - 0.75F) * (flying ? 16.0F : 4.5F);
         float tipBend = (flying ? 10.0F : 14.0F) + (float)Math.sin(phase - 1.45F) * (flying ? 14.0F : 4.0F);

         matrices.push();
         model.getRootPart().applyTransform(matrices);
         model.body.applyTransform(matrices);

         if (smoothRender) {
            queue.submitCustom(matrices, transLayer, (entry, vc) -> {
               MatrixStack tmp = new MatrixStack();
               tmp.peek().getPositionMatrix().set(entry.getPositionMatrix());
               tmp.peek().getNormalMatrix().set(entry.getNormalMatrix());
               SmoothCosmeticsRenderer.renderWingSide(tmp, vc, wings, -1, rootSweep, rootLift, midBend, tipBend, light, time);
               SmoothCosmeticsRenderer.renderWingSide(tmp, vc, wings, 1, rootSweep, rootLift, midBend, tipBend, light, time);
            });
            matrices.pop();
            return;
         }

         for (int side = -1; side <= 1; side += 2) {
            final int s = side;
            matrices.push();
            // Anchor cleanly to shoulder blades on the upper back
            matrices.translate(s * 1.55F * P, 1.85F * P, 2.20F * P);
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(s * -rootSweep));
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(s * rootLift));
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(flying ? 12.0F : 6.0F));

            renderWing3D(matrices, queue, wingLayer, wings, s, light, time, midBend, tipBend, flying);
            matrices.pop();
         }

         matrices.pop();
      }
   }

   // =========================================================================
   // SCULPTED 3D ANATOMICAL WINGS (Multi-jointed, layered feathers / bones / lobes)
   // =========================================================================
   private static void renderWing3D(MatrixStack m, OrderedRenderCommandQueue queue, RenderLayer layer,
                                    int style, int s, int light, float time,
                                    float midBend, float tipBend, boolean flying) {
      switch (style) {
         case 2, 4 -> renderMembraneWing(m, queue, layer, style, s, light, time, midBend, tipBend);
         case 3 -> renderButterflyWing(m, queue, layer, s, light, time, midBend);
         case 8 -> renderCloudWing(m, queue, layer, s, light, time, midBend, tipBend);
         case 9, 10 -> renderGlitchWing(m, queue, layer, style, s, light, time, midBend, tipBend);
         default -> renderFeatheredWing(m, queue, layer, style, s, light, time, midBend, tipBend, flying);
      }
   }

   /**
    * True 3-joint sculpted bird/angel wing:
    *   Joint 1 (Shoulder / Inner arm): strong arched leading edge + inner secondary feathers + plush shoulder coverts
    *   Joint 2 (Forearm / Mid-wing): arched upper crest + fanned secondary & median covert feather blades
    *   Joint 3 (Wingtip / Primary fan): sweeping long primary feathers splayed cleanly like real eagle/angel wings
    */
   private static void renderFeatheredWing(MatrixStack m, OrderedRenderCommandQueue queue, RenderLayer layer,
                                           int style, int s, int light, float time,
                                           float midBend, float tipBend, boolean flying) {
      // --- JOINT 1: SHOULDER (Inner section, 0..7.5 px) ---
      queue.submitCustom(m, layer, (e, vc) -> {
         // Sculpted arched shoulder bone & upper plumage crest
         for (int i = 0; i < 6; i++) {
            float x0 = i * 1.25F;
            float yArch = -1.2F - (float)Math.sin((i / 5.0) * 1.15) * 3.8F;
            int col = featherColor(style, 0, i, 6, time);
            int lt = featherLight(style, 0, i, time, light);
            boxS(vc, e, s, x0, yArch - 1.1F, -0.55F, x0 + 1.55F, yArch + 0.9F, 0.75F, col, lt);
            // Bright upper edge highlight
            int hi = featherColor(style, 3, i, 6, time);
            boxS(vc, e, s, x0 + 0.1F, yArch - 1.45F, -0.35F, x0 + 1.45F, yArch - 0.95F, 0.55F, hi, featherLight(style, 3, i, time, light));
         }
         // Inner secondary feathers (5 stepped overlapping blades)
         for (int i = 0; i < 5; i++) {
            float bx = 0.8F + i * 1.35F;
            float topY = -0.8F - (float)Math.sin((i / 4.0) * 1.0) * 3.0F;
            float len = 8.2F + i * 1.15F;
            float flutter = (float)Math.sin(time * 4.0F + i * 0.65F) * 0.16F;
            drawFeatherBlade(vc, e, s, bx, topY, 0.05F + (i & 1) * 0.12F, 1.45F, len, 0.58F,
               -0.08F - i * 0.025F, flutter, style, i, 14, time, light, false);
         }
         // Plush upper covert layer (shifted slightly in Z for real 3D relief)
         for (int i = 0; i < 4; i++) {
            float bx = 1.1F + i * 1.55F;
            float topY = -1.2F - (float)Math.sin((i / 3.0) * 1.0) * 2.8F;
            drawFeatherBlade(vc, e, s, bx, topY, -0.45F, 1.55F, 4.4F + i * 0.45F, 0.45F,
               -0.14F - i * 0.03F, 0f, style, i, 10, time, light, true);
         }
         if (style == 11) {
            drawHolidayBulbs(vc, e, s, 1.5F, 2.0F, 3, time);
         }
      });

      // --- JOINT 2: MID-WING (Forearm section, bends smoothly along the wave) ---
      m.push();
      m.translate(s * 7.2F * P, -3.9F * P, 0.25F * P);
      m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(s * -midBend));
      m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(s * (flying ? -4.0F : 6.0F)));

      queue.submitCustom(m, layer, (e, vc) -> {
         // Curved mid-wing leading arch (peaks gracefully then sweeps out)
         for (int i = 0; i < 6; i++) {
            float f = i / 5.0F;
            float x0 = i * 1.35F;
            float yArch = -1.4F * (float)Math.sin(f * Math.PI * 0.65) + f * 0.9F;
            int col = featherColor(style, 0, i + 6, 12, time);
            int lt = featherLight(style, 0, i + 6, time, light);
            boxS(vc, e, s, x0 - 0.2F, yArch - 0.95F, -0.50F, x0 + 1.55F, yArch + 0.85F, 0.70F, col, lt);
            int hi = featherColor(style, 3, i + 6, 12, time);
            boxS(vc, e, s, x0, yArch - 1.35F, -0.30F, x0 + 1.4F, yArch - 0.85F, 0.50F, hi, featherLight(style, 3, i + 6, time, light));
         }
         // Long mid-wing secondary feathers (5 rich overlapping blades)
         for (int i = 0; i < 5; i++) {
            float bx = 0.4F + i * 1.55F;
            float topY = -0.7F * (float)Math.sin((i / 4.0) * 1.8) + i * 0.2F;
            float len = 12.2F + i * 0.75F;
            float flutter = (float)Math.sin(time * 4.5F + (i + 5) * 0.7F) * 0.22F;
            drawFeatherBlade(vc, e, s, bx, topY, 0.08F + (i & 1) * 0.14F, 1.55F, len, 0.56F,
               -0.06F + i * 0.055F, flutter, style, i + 5, 14, time, light, false);
         }
         // Median coverts (layered in front and back for lush 3D thickness)
         for (int i = 0; i < 4; i++) {
            float bx = 0.7F + i * 1.8F;
            float topY = -0.8F + i * 0.15F;
            drawFeatherBlade(vc, e, s, bx, topY, -0.42F, 1.65F, 6.2F + i * 0.35F, 0.42F,
               -0.08F + i * 0.05F, 0f, style, i + 4, 10, time, light, true);
            drawFeatherBlade(vc, e, s, bx + 0.2F, topY + 0.3F, 0.48F, 1.55F, 5.4F + i * 0.3F, 0.36F,
               -0.06F + i * 0.05F, 0f, style, i + 5, 10, time, light, true);
         }
         if (style == 11) {
            drawHolidayBulbs(vc, e, s, 1.0F, 3.8F, 4, time + 1.1F);
         }
      });

      // --- JOINT 3: WINGTIP (Fanned long primary flight feathers!) ---
      m.push();
      m.translate(s * 7.8F * P, 0.4F * P, 0.15F * P);
      m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(s * -tipBend));
      m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(s * (flying ? -8.0F : 10.0F)));

      queue.submitCustom(m, layer, (e, vc) -> {
         // Splayed outer primary pinion feathers (6 iconic separated tapered tips!)
         float[] angles  = {-0.38F, -0.14F, 0.12F, 0.38F, 0.65F, 0.92F};
         float[] lengths = {12.5F,  14.2F,  13.8F, 12.2F, 10.2F, 8.0F};
         float[] yStarts = {-0.7F,  -0.2F,  0.6F,  1.6F,  2.8F,  4.1F};
         for (int i = 0; i < 6; i++) {
            float flutter = (float)Math.sin(time * 5.2F + i * 0.85F) * 0.28F;
            float zStagger = (i % 2 == 0 ? -0.18F : 0.16F) + i * 0.05F;
            drawSplayedPrimary(vc, e, s, 0.2F, yStarts[i], zStagger, lengths[i], 1.52F - i * 0.07F,
               angles[i], flutter, style, i + 9, time, light);
         }
         // Primary coverts hugging the wrist joint
         for (int i = 0; i < 3; i++) {
            drawSplayedPrimary(vc, e, s, -0.2F, -0.4F + i * 0.9F, -0.46F, 5.2F - i * 0.5F, 1.35F,
               -0.25F + i * 0.26F, 0f, style, i + 2, time, light);
         }
      });

      m.pop();
      m.pop();
   }

   /**
    * Draws a single 3D sculpted vertical/angled feather blade with a central shaft (rachis),
    * tapered vane, and subtle 3D camber.
    */
   private static void drawFeatherBlade(VertexConsumer vc, Entry e, int s,
                                        float bx, float by, float bz,
                                        float width, float length, float depth,
                                        float tiltX, float flutterZ,
                                        int style, int idx, int total, float time, int light, boolean covert) {
      int segs = covert ? 3 : 5;
      float segH = length / segs;
      for (int k = 0; k < segs; k++) {
         float t = k / (float)segs;
         // Smooth taper towards the tip of each feather
         float wFactor = k == segs - 1 ? 0.52F : (k == segs - 2 ? 0.80F : 1.0F);
         float curW = width * wFactor;
         float ox = bx + (k + 0.5F) * segH * tiltX + (width - curW) * 0.5F;
         float oy = by + k * segH;
         float oz = bz + t * t * (0.55F + flutterZ);
         float d = depth * (1.0F - t * 0.38F);

         int tier = covert ? 0 : (k == 0 ? 0 : (k < segs - 1 ? 1 : 2));
         int col = featherColor(style, tier, idx + k, total, time);
         int lt = featherLight(style, tier, idx + k, time, light);

         boxS(vc, e, s, ox, oy, oz - d * 0.5F, ox + curW, oy + segH + 0.08F, oz + d * 0.5F, col, lt);

         // Subtle raised feather shaft (rachis) along upper segments for realistic texture
         if (!covert && k < segs - 1) {
            int shaftCol = featherColor(style, 3, idx, total, time);
            float sx = ox + curW * 0.42F;
            boxS(vc, e, s, sx, oy, oz - d * 0.62F, sx + 0.26F, oy + segH, oz + d * 0.62F, shaftCol, lt);
         }
      }
   }

   /**
    * Draws a sweeping angled primary flight feather radiating outward from the wingtip joint.
    */
   private static void drawSplayedPrimary(VertexConsumer vc, Entry e, int s,
                                          float bx, float by, float bz,
                                          float length, float width, float angleRad,
                                          float flutterZ, int style, int idx, float time, int light) {
      int segs = 6;
      float step = length / segs;
      float dx = (float)Math.cos(angleRad);
      float dy = (float)Math.sin(angleRad);
      float px = -dy;
      float py = dx;

      for (int k = 0; k < segs; k++) {
         float f = k / (float)segs;
         float taper = (k == segs - 1) ? 0.42F : (k == segs - 2 ? 0.72F : (k == 0 ? 0.92F : 1.0F));
         float halfW = width * 0.5F * taper;
         float cx0 = bx + dx * (k * step);
         float cy0 = by + dy * (k * step);
         float cx1 = bx + dx * ((k + 1) * step + 0.12F);
         float cy1 = by + dy * ((k + 1) * step + 0.12F);
         float z0 = bz + f * f * (1.1F + flutterZ);
         float thick = 0.52F * (1.0F - f * 0.42F);

         int tier = k <= 1 ? 0 : (k <= 3 ? 1 : 2);
         int col = featherColor(style, tier, idx + k, 16, time);
         int lt = featherLight(style, tier, idx + k, time, light);

         prismS(vc, e, s,
            cx0 - px * halfW, cy0 - py * halfW,
            cx0 + px * halfW, cy0 + py * halfW,
            cx1 + px * (halfW * 0.88F), cy1 + py * (halfW * 0.88F),
            cx1 - px * (halfW * 0.88F), cy1 - py * (halfW * 0.88F),
            z0 - thick * 0.5F, z0 + thick * 0.5F, col, lt);
      }
   }

   /**
    * Sculpted 3D Demon (#2) and Dragon (#4) wings:
    * Articulated bone frame, curved upper wing-claw thumb, 4 radiating finger bones, and taut scalloped webbing.
    */
   private static void renderMembraneWing(MatrixStack m, OrderedRenderCommandQueue queue, RenderLayer layer,
                                          int style, int s, int light, float time,
                                          float midBend, float tipBend) {
      boolean dragon = (style == 4);
      int boneDark = dragon ? 0xFF181224 : 0xFF1D0A10;
      int boneLight = dragon ? 0xFF33264A : 0xFF421520;
      int clawCol = dragon ? 0xFFCDB8F0 : 0xFFDC3E4A;
      int webBase = dragon ? 0xFF2E1E4A : 0xFF56101E;
      int webMid  = dragon ? 0xFF582E96 : 0xFF8C1A2B;
      int webGlow = dragon ? 0xFF9E56FF : 0xFFE03A3A;

      // --- JOINT 1: SHOULDER BONE + INNER MEMBRANE ---
      queue.submitCustom(m, layer, (e, vc) -> {
         // Thick sculpted humerus bone sweeping up and out
         for (int i = 0; i < 6; i++) {
            float x0 = i * 1.35F;
            float y0 = -0.6F - i * 0.88F;
            boxS(vc, e, s, x0, y0 - 0.85F, -0.65F, x0 + 1.65F, y0 + 0.85F, 0.65F, (i & 1) == 0 ? boneDark : boneLight, light);
         }
         // Inner taut membrane stretched from back down to ribs
         for (int i = 0; i < 5; i++) {
            float x0 = 0.6F + i * 1.45F;
            float topY = -0.4F - i * 0.82F;
            float arch = (float)Math.sin((i / 4.0) * Math.PI) * 1.8F;
            float botY = 10.5F - arch;
            float pulse = (float)(0.5 + 0.5 * Math.sin(time * 2.4F + i * 0.5F));
            int col = Render.lerpColor(webBase, webMid, pulse * 0.55F);
            boxS(vc, e, s, x0, topY + 0.5F, -0.18F, x0 + 1.55F, botY, 0.24F, col, light);
            // Glowing vein rib along inner edge
            if (i == 2) {
               boxS(vc, e, s, x0 + 0.4F, topY + 1.0F, -0.26F, x0 + 0.85F, botY - 0.8F, 0.30F, webGlow, FULL_BRIGHT);
            }
         }
      });

      // --- JOINT 2: WING APEX (Clawed thumb + main spreading wing fingers & webbing) ---
      m.push();
      m.translate(s * 7.8F * P, -5.2F * P, 0.1F * P);
      m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(s * -midBend));
      m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(s * 4.0F));

      queue.submitCustom(m, layer, (e, vc) -> {
         // Sculpted wing-apex knuckle & curved claw spike pointing up-outward
         boxS(vc, e, s, -0.8F, -1.2F, -0.78F, 1.3F, 1.1F, 0.78F, boneDark, light);
         boxS(vc, e, s, 0.2F, -2.9F, -0.48F, 1.35F, -1.1F, 0.48F, boneLight, light);
         boxS(vc, e, s, 0.75F, -4.4F, -0.34F, 1.75F, -2.8F, 0.34F, clawCol, dragon ? FULL_BRIGHT : light);
         boxS(vc, e, s, 1.35F, -5.3F, -0.22F, 2.05F, -4.3F, 0.22F, clawCol, FULL_BRIGHT);

         // Leading bone out to Joint 3
         for (int i = 0; i < 6; i++) {
            float x0 = 0.8F + i * 1.4F;
            float y0 = -0.4F + i * 0.22F;
            boxS(vc, e, s, x0, y0 - 0.65F, -0.58F, x0 + 1.6F, y0 + 0.65F, 0.58F, boneDark, light);
         }

         // Two spreading finger ribs with scalloped webbing between them
         float[][] ribs = {{2.0F, 15.2F}, {8.8F, 14.5F}};
         for (int r = 0; r < ribs.length; r++) {
            float rx = ribs[r][0], ry = ribs[r][1];
            int steps = 7;
            for (int k = 0; k < steps; k++) {
               float f0 = k / (float)steps, f1 = (k + 1) / (float)steps;
               float cx0 = rx * f0, cy0 = ry * f0;
               float cx1 = rx * f1, cy1 = ry * f1;
               float thick = 0.45F * (1.0F - f0 * 0.45F);
               prismS(vc, e, s,
                  cx0 - 0.35F, cy0, cx0 + 0.35F, cy0,
                  cx1 + 0.30F, cy1, cx1 - 0.30F, cy1,
                  -thick, thick, boneDark, light);
            }
         }
         // Mid membrane panels with glowing edge pulse
         for (int i = 0; i < 6; i++) {
            float f = i / 5.0F;
            float x0 = 0.5F + i * 1.45F;
            float topY = 0.2F + i * 0.22F;
            float scallop = (float)Math.sin(f * Math.PI) * 2.8F;
            float botY = 14.2F - scallop;
            float pulse = (float)(0.5 + 0.5 * Math.sin(time * 2.8F + i * 0.6F));
            int col = Render.lerpColor(webBase, webMid, 0.35F + pulse * 0.45F);
            boxS(vc, e, s, x0, topY, -0.18F, x0 + 1.55F, botY, 0.24F, col, light);
            // Glowing lower border accent
            boxS(vc, e, s, x0, botY - 0.75F, -0.22F, x0 + 1.55F, botY, 0.28F, Render.lerpColor(webMid, webGlow, pulse), FULL_BRIGHT);
         }
      });

      // --- JOINT 3: OUTER WINGTIP PINION & CLAW ---
      m.push();
      m.translate(s * 8.6F * P, 0.8F * P, 0.1F * P);
      m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(s * -tipBend));
      m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(s * 8.0F));

      queue.submitCustom(m, layer, (e, vc) -> {
         // Tapered outer wing spar pointing far out & back
         for (int i = 0; i < 6; i++) {
            float x0 = i * 1.35F;
            float y0 = i * 0.72F;
            float h = 0.65F - i * 0.07F;
            boxS(vc, e, s, x0, y0 - h, -0.45F + i * 0.04F, x0 + 1.55F, y0 + h, 0.45F - i * 0.04F, i == 5 ? clawCol : boneDark, i == 5 ? FULL_BRIGHT : light);
         }
         // Sweeping outer triangular membrane with curved cutout
         for (int i = 0; i < 5; i++) {
            float f = i / 4.0F;
            float x0 = i * 1.45F;
            float topY = 0.3F + i * 0.72F;
            float botY = 12.2F * (1.0F - f * 0.62F) - (float)Math.sin(f * Math.PI) * 1.8F;
            if (botY > topY + 0.5F) {
               float pulse = (float)(0.5 + 0.5 * Math.sin(time * 3.0F + i * 0.7F));
               int col = Render.lerpColor(webMid, webGlow, pulse * 0.45F);
               boxS(vc, e, s, x0, topY, -0.15F, x0 + 1.55F, botY, 0.20F, col, light);
               boxS(vc, e, s, x0, botY - 0.65F, -0.18F, x0 + 1.55F, botY, 0.24F, webGlow, FULL_BRIGHT);
            }
         }
      });

      m.pop();
      m.pop();
   }

   /**
    * Double-lobed sculpted 3D Butterfly wings (#3):
    * Separate angled upper forewing & lower swallowtail hindwing with velvet black trim, raised veins, and glowing eye-spots.
    */
   private static void renderButterflyWing(MatrixStack m, OrderedRenderCommandQueue queue, RenderLayer layer,
                                           int s, int light, float time, float midBend) {
      int velvet = 0xFF14121D;
      int vein = 0xFF231F32;

      // Upper forewing (graceful sweeping oval lobe)
      m.push();
      m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(s * -8.0F));
      queue.submitCustom(m, layer, (e, vc) -> {
         for (int ix = 0; ix < 16; ix++) {
            float fx = ix / 15.0F;
            float topY = -8.5F * (float)Math.sin(fx * Math.PI * 0.78 + 0.15) - 0.6F;
            float botY = 3.2F - fx * 3.0F + (float)Math.sin(fx * Math.PI) * 1.6F;
            float zCurve = (float)Math.sin(fx * Math.PI * 0.65) * 0.9F;
            float hue = (time * 0.07F + fx * 0.28F) % 1.0F;
            int innerCol = Render.hsv((hue + 1.0F) % 1.0F, 0.76F, 0.96F) | 0xFF000000;
            int outerCol = Render.hsv(((hue + 0.12F) % 1.0F + 1.0F) % 1.0F, 0.82F, 1.0F) | 0xFF000000;

            float x0 = ix * 1.08F;
            // Velvet black top & bottom borders
            boxS(vc, e, s, x0, topY - 0.85F, zCurve - 0.28F, x0 + 1.18F, topY + 0.25F, zCurve + 0.28F, velvet, light);
            boxS(vc, e, s, x0, botY - 0.35F, zCurve - 0.26F, x0 + 1.18F, botY + 0.65F, zCurve + 0.26F, velvet, light);
            if (ix >= 14) {
               boxS(vc, e, s, x0, topY, zCurve - 0.28F, x0 + 1.18F, botY, zCurve + 0.28F, velvet, light);
            } else {
               float midY = (topY + botY) * 0.5F;
               boxS(vc, e, s, x0, topY + 0.2F, zCurve - 0.20F, x0 + 1.18F, midY, zCurve + 0.20F, outerCol, light);
               boxS(vc, e, s, x0, midY, zCurve - 0.20F, x0 + 1.18F, botY - 0.3F, zCurve + 0.20F, innerCol, light);
            }
            // Raised dark veins
            if (ix > 1 && ix < 14 && (ix == 4 || ix == 8 || ix == 11)) {
               boxS(vc, e, s, x0 + 0.3F, topY + 0.4F, zCurve - 0.27F, x0 + 0.65F, botY - 0.5F, zCurve + 0.27F, vein, light);
            }
         }
         // Sculpted luminous eye-spot on forewing
         boxS(vc, e, s, 9.6F, -5.0F, 0.45F, 12.6F, -2.0F, 1.12F, velvet, light);
         boxS(vc, e, s, 10.2F, -4.4F, 0.38F, 12.0F, -2.6F, 1.20F, 0xFF70E8FF, FULL_BRIGHT);
         boxS(vc, e, s, 10.7F, -3.9F, 0.32F, 11.4F, -3.2F, 1.26F, 0xFFFFFFFF, FULL_BRIGHT);
      });
      m.pop();

      // Lower hindwing (angled slightly back with elegant swallowtail!)
      m.push();
      m.translate(s * 0.5F * P, 2.2F * P, 0.45F * P);
      m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(s * -(midBend * 0.45F)));
      m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(s * 14.0F));
      queue.submitCustom(m, layer, (e, vc) -> {
         for (int ix = 0; ix < 11; ix++) {
            float fx = ix / 10.0F;
            float topY = -0.5F + fx * 1.0F;
            float botY = 7.4F * (float)Math.sin(fx * Math.PI * 0.85 + 0.2) + 2.0F;
            float zCurve = (float)Math.sin(fx * Math.PI * 0.6) * 0.65F;
            float hue = (time * 0.07F + 0.16F + fx * 0.22F) % 1.0F;
            int col = Render.hsv((hue + 1.0F) % 1.0F, 0.78F, 0.94F) | 0xFF000000;
            float x0 = ix * 1.02F;
            boxS(vc, e, s, x0, topY, zCurve - 0.18F, x0 + 1.12F, botY - 0.4F, zCurve + 0.18F, ix >= 9 ? velvet : col, light);
            boxS(vc, e, s, x0, botY - 0.55F, zCurve - 0.24F, x0 + 1.12F, botY + 0.45F, zCurve + 0.24F, velvet, light);
         }
         // Swallowtail streamer & lower eye-spot
         boxS(vc, e, s, 5.2F, 8.8F, 0.25F, 6.6F, 12.6F, 0.72F, velvet, light);
         boxS(vc, e, s, 5.5F, 12.2F, 0.28F, 6.4F, 14.0F, 0.70F, 0xFFFFB8F0, FULL_BRIGHT);
         boxS(vc, e, s, 4.4F, 3.2F, 0.20F, 6.6F, 5.4F, 0.85F, velvet, light);
         boxS(vc, e, s, 5.0F, 3.8F, 0.14F, 6.0F, 4.8F, 0.92F, 0xFFFFFFFF, FULL_BRIGHT);
      });
      m.pop();
   }

   /**
    * Volumetric 3D Dreamcore Cloud wings (#8):
    * Layered soft billowing cumulus puffs with pastel pearlescent tint & twinkling golden stars.
    */
   private static void renderCloudWing(MatrixStack m, OrderedRenderCommandQueue queue, RenderLayer layer,
                                       int s, int light, float time, float midBend, float tipBend) {
      int white = 0xFFFFFFFF;
      int pearl = 0xFFF2F6FF;
      int shadow = 0xFFD2DEFA;
      int star = 0xFFFFEE90;

      // Inner puffs
      queue.submitCustom(m, layer, (e, vc) -> {
         cloudPuff(vc, e, s, 2.5F, 1.5F, 0.0F, 3.0F, 2.5F, 1.4F, white, shadow, light);
         cloudPuff(vc, e, s, 5.6F, -1.6F, 0.2F, 3.6F, 3.0F, 1.65F, white, pearl, light);
         cloudPuff(vc, e, s, 5.2F, 3.4F, -0.15F, 2.8F, 2.4F, 1.3F, pearl, shadow, light);
         drawStarSpark(vc, e, s, 4.8F, -0.5F, 1.65F, time, star);
      });

      // Mid puffs
      m.push();
      m.translate(s * 7.8F * P, -1.5F * P, 0.2F * P);
      m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(s * -midBend));
      queue.submitCustom(m, layer, (e, vc) -> {
         cloudPuff(vc, e, s, 2.2F, -1.8F, 0.1F, 3.8F, 3.1F, 1.7F, white, pearl, light);
         cloudPuff(vc, e, s, 3.0F, 2.4F, -0.2F, 3.2F, 2.6F, 1.4F, pearl, shadow, light);
         cloudPuff(vc, e, s, 6.2F, -0.4F, 0.25F, 3.0F, 2.6F, 1.45F, white, pearl, light);
         drawStarSpark(vc, e, s, 3.5F, -2.5F, 1.65F, time + 1.3F, star);
      });

      // Outer wispy cloud tip
      m.push();
      m.translate(s * 7.4F * P, -0.4F * P, 0.2F * P);
      m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(s * -tipBend));
      queue.submitCustom(m, layer, (e, vc) -> {
         cloudPuff(vc, e, s, 1.6F, -0.6F, 0.0F, 2.5F, 2.1F, 1.25F, white, pearl, light);
         cloudPuff(vc, e, s, 4.2F, 0.8F, 0.1F, 1.8F, 1.5F, 0.95F, pearl, shadow, light);
         drawStarSpark(vc, e, s, 2.2F, -1.0F, 1.25F, time + 2.4F, star);
      });
      m.pop();
      m.pop();
   }

   private static void cloudPuff(VertexConsumer vc, Entry e, int s, float cx, float cy, float cz,
                                 float rx, float ry, float rz, int topCol, int botCol, int light) {
      boxS(vc, e, s, cx - rx, cy - ry * 0.72F, cz - rz * 0.72F, cx + rx, cy + ry * 0.72F, cz + rz * 0.72F, topCol, light);
      boxS(vc, e, s, cx - rx * 0.72F, cy - ry, cz - rz * 0.60F, cx + rx * 0.72F, cy + ry * 0.55F, cz + rz * 0.60F, topCol, light);
      boxS(vc, e, s, cx - rx * 0.82F, cy + ry * 0.25F, cz - rz * 0.65F, cx + rx * 0.82F, cy + ry * 0.92F, cz + rz * 0.65F, botCol, light);
      boxS(vc, e, s, cx - rx * 0.60F, cy - ry * 0.60F, cz - rz, cx + rx * 0.60F, cy + ry * 0.60F, cz + rz, topCol, light);
   }

   private static void drawStarSpark(VertexConsumer vc, Entry e, int s, float x, float y, float z, float time, int col) {
      float sc = 0.65F + 0.35F * (float)Math.sin(time * 4.5F);
      boxS(vc, e, s, x - 0.85F * sc, y - 0.22F * sc, z - 0.22F, x + 0.85F * sc, y + 0.22F * sc, z + 0.22F, col, FULL_BRIGHT);
      boxS(vc, e, s, x - 0.22F * sc, y - 0.85F * sc, z - 0.22F, x + 0.22F * sc, y + 0.85F * sc, z + 0.22F, col, FULL_BRIGHT);
   }

   /**
    * Weirdcore Static (#9) & Missing Texture (#10) sculpted 3D stepped-blade wings.
    */
   private static void renderGlitchWing(MatrixStack m, OrderedRenderCommandQueue queue, RenderLayer layer,
                                        int style, int s, int light, float time, float midBend, float tipBend) {
      boolean missing = (style == 10);
      int frame = (int)(time * 14.0F);
      boolean grass = missing && (time % 7.0F < 1.1F);

      queue.submitCustom(m, layer, (e, vc) -> {
         for (int i = 0; i < 6; i++) {
            float jz = (!missing && noise(i, frame, 3) > 0.85F) ? (noise(i, frame, 4) - 0.5F) * 1.8F : 0f;
            float x0 = i * 1.45F;
            float topY = -0.8F - i * 0.68F;
            float botY = 9.5F - i * 0.35F;
            int rows = 5;
            float rh = (botY - topY) / rows;
            for (int r = 0; r < rows; r++) {
               int col = glitchColor(missing, grass, i, r, frame);
               boxS(vc, e, s, x0, topY + r * rh, -0.45F + jz, x0 + 1.45F, topY + (r + 1) * rh, 0.45F + jz, col, FULL_BRIGHT);
            }
         }
      });

      m.push();
      m.translate(s * 8.4F * P, -3.5F * P, 0.1F * P);
      m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(s * -midBend));
      queue.submitCustom(m, layer, (e, vc) -> {
         for (int i = 0; i < 6; i++) {
            float jz = (!missing && noise(i + 7, frame, 3) > 0.82F) ? (noise(i + 7, frame, 5) - 0.5F) * 2.2F : 0f;
            float x0 = i * 1.55F;
            float topY = -0.6F + i * 0.35F;
            float botY = 11.2F - i * 0.7F;
            int rows = 5;
            float rh = (botY - topY) / rows;
            for (int r = 0; r < rows; r++) {
               int col = glitchColor(missing, grass, i + 6, r, frame);
               boxS(vc, e, s, x0, topY + r * rh, -0.42F + jz, x0 + 1.55F, topY + (r + 1) * rh, 0.42F + jz, col, FULL_BRIGHT);
            }
         }
      });

      m.push();
      m.translate(s * 8.8F * P, 1.2F * P, 0.1F * P);
      m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(s * -tipBend));
      queue.submitCustom(m, layer, (e, vc) -> {
         for (int i = 0; i < 4; i++) {
            float x0 = i * 1.5F;
            float topY = i * 0.8F;
            float botY = 7.4F - i * 0.9F;
            int col = glitchColor(missing, grass, i + 12, i, frame);
            boxS(vc, e, s, x0, topY, -0.35F, x0 + 1.4F, botY, 0.35F, col, FULL_BRIGHT);
         }
      });
      m.pop();
      m.pop();
   }

   private static int glitchColor(boolean missing, boolean grass, int x, int y, int frame) {
      if (missing) {
         boolean m = ((x + y) & 1) == 0;
         return grass ? (m ? 0xFF5CA844 : 0xFF765438) : (m ? 0xFFF800DC : 0xFF0A0A0D);
      }
      int v = 45 + (int)(noise(x, y, frame) * 195.0F);
      float g = noise(y, frame / 3, 5);
      if (g > 0.88F) {
         return g > 0.94F
            ? 0xFF000000 | Math.min(255, v + 65) << 16 | (v / 3) << 8 | (v / 3)
            : 0xFF000000 | (v / 3) << 16 | Math.min(255, v + 45) << 8 | Math.min(255, v + 70);
      }
      return 0xFF000000 | v << 16 | v << 8 | v;
   }

   private static void drawHolidayBulbs(VertexConsumer vc, Entry e, int s, float x0, float y0, int count, float time) {
      for (int i = 0; i < count; i++) {
         float bx = x0 + i * 2.1F;
         float by = y0 + (float)Math.sin(i * 1.4F) * 2.2F;
         int k = (int)(time * 2.2F + i) & 3;
         boolean lit = ((int)(time * 3.0F + i) & 1) == 0;
         int col = lit ? BULBS[k] : shade(BULBS[k], 0.48F);
         boxS(vc, e, s, bx - 0.45F, by - 0.45F, -0.82F, bx + 0.45F, by + 0.45F, -0.35F, col, lit ? FULL_BRIGHT : 15728880);
         boxS(vc, e, s, bx - 0.45F, by - 0.45F, 0.35F, bx + 0.45F, by + 0.45F, 0.82F, col, lit ? FULL_BRIGHT : 15728880);
      }
   }

   /**
    * Color palette for feathered 3D wings:
    * tier: 0 = upper/base plumage, 1 = mid blade, 2 = feather tip, 3 = luminous crest/shaft highlight
    */
   private static int featherColor(int style, int tier, int idx, int total, float time) {
      switch (style) {
         case 1 -> { // Angel: pearl-white, soft silver-blue shadow, warm golden crest
            return switch (tier) {
               case 0 -> (idx & 1) == 0 ? 0xFFF5F8FF : 0xFFEAF0FC;
               case 1 -> (idx & 1) == 0 ? 0xFFFFFFFF : 0xFFE6EDFA;
               case 2 -> 0xFFD0DDF4;
               default -> 0xFFFFF3C8; // warm golden leading-edge sheen
            };
         }
         case 5 -> { // Ice: translucent crystalline frost shards
            boolean glint = ((idx * 7 + (int)(time * 3.2F)) % 11) == 0;
            if (glint) return 0xECFFFFFF;
            return switch (tier) {
               case 0 -> 0xC89FE4FF;
               case 1 -> 0xB87CD4FF;
               case 2 -> 0xA8CCF4FF;
               default -> 0xE6E8FCFF;
            };
         }
         case 6 -> { // Fire: blazing ember gradient from crimson -> orange -> white-hot tips
            float f = (float)(Math.sin(time * 8.0F + idx * 0.9F) * 0.5 + 0.5);
            return switch (tier) {
               case 0 -> Render.lerpColor(0xFF8C1414, 0xFFD43010, f);
               case 1 -> Render.lerpColor(0xFFFF4D0A, 0xFFFF8C14, f);
               case 2 -> Render.lerpColor(0xFFFFB81C, 0xFFFFF078, f);
               default -> 0xFFFFE666;
            };
         }
         case 7 -> { // Glass (Aero): crystal refraction + sweeping white specular wave
            float wave = Math.abs((idx % 14) - ((time * 8.0F) % 24.0F - 4.0F));
            if (wave < 1.3F) return 0xECFFFFFF;
            return switch (tier) {
               case 0 -> 0xA2B8F0FF;
               case 1 -> 0x8A9CE4FF;
               case 2 -> 0x7AD8F6FF;
               default -> 0xDCFFFFFF;
            };
         }
         case 11 -> { // Holiday spruce pine wings with snow-dusted crest
            return switch (tier) {
               case 0 -> 0xFF164A2C;
               case 1 -> (idx & 1) == 0 ? 0xFF1D6238 : 0xFF15502C;
               case 2 -> 0xFF247542;
               default -> 0xFFF4FAFF; // snow-frosted upper arch
            };
         }
         case 12 -> { // Pulsar Cosmic Wings: deep indigo -> electric cyan -> radiant violet with pulsing starlight wave
            float wave = (float)(0.5 + 0.5 * Math.sin(time * 6.5F - idx * 0.65F));
            return switch (tier) {
               case 0 -> Render.lerpColor(0xFF1A1446, 0xFF3E268A, wave);
               case 1 -> Render.lerpColor(0xFF2878E8, 0xFF5CEEFF, wave);
               case 2 -> Render.lerpColor(0xFF9C54FF, 0xFFE6FAFF, wave);
               default -> wave > 0.72F ? 0xFFFFFFFF : 0xFF66F0FF;
            };
         }
         case 13 -> { // Mediterranean (white & azure blue)
            return switch (tier) {
               case 0 -> 0xFFF8FBFF;
               case 1 -> (idx & 1) == 0 ? 0xFF2B7CE6 : 0xFFEDF4FF;
               case 2 -> 0xFF1A5CC2;
               default -> 0xFFFFFFFF;
            };
         }
         default -> { return 0xFFFFFFFF; }
      }
   }

   private static int featherLight(int style, int tier, int idx, float time, int worldLight) {
      return switch (style) {
         case 6, 12 -> FULL_BRIGHT;
         case 5 -> (((idx * 7 + (int)(time * 3.2F)) % 11) == 0) ? FULL_BRIGHT : worldLight;
         case 7 -> (Math.abs((idx % 14) - ((time * 8.0F) % 24.0F - 4.0F)) < 1.3F) ? FULL_BRIGHT : worldLight;
         default -> (tier == 3 && style == 1) ? FULL_BRIGHT : worldLight;
      };
   }

   // =========================================================================
   // HIGH-DETAIL 3D VOXEL HATS (1..13)
   // =========================================================================
   private static void hat(VertexConsumer vc, Entry e, int hat, int light, float time) {
      switch (hat) {
         case 1 -> { // Detailed Gentleman Top Hat (curved brim, tall crown, satin ribbon, golden buckle & star pin)
            int black = 0xFF191A22;
            int dark = 0xFF111218;
            int sheen = 0xFF343848;
            int satin = 0xFFB82840;
            int gold = 0xFFF2C848;
            // Curved multi-tier brim
            box(vc, e, -6.2F, -8.9F, -6.2F, 6.2F, -8.1F, 6.2F, dark, light);
            box(vc, e, -6.5F, -9.2F, -4.6F, -5.8F, -8.4F, 4.6F, dark, light);
            box(vc, e, 5.8F, -9.2F, -4.6F, 6.5F, -8.4F, 4.6F, dark, light);
            // Tapered silk crown + top lip
            box(vc, e, -4.0F, -15.6F, -4.0F, 4.0F, -8.9F, 4.0F, black, light);
            box(vc, e, -4.25F, -16.4F, -4.25F, 4.25F, -15.4F, 4.25F, black, light);
            // Silk sheen stripe
            box(vc, e, -4.06F, -15.4F, -3.4F, -3.3F, -11.0F, -2.5F, sheen, light);
            // Satin ribbon + golden ornate buckle
            box(vc, e, -4.18F, -11.0F, -4.18F, 4.18F, -9.0F, 4.18F, satin, light);
            box(vc, e, -1.2F, -11.15F, -4.45F, 1.2F, -8.95F, -4.15F, gold, light);
            box(vc, e, -0.55F, -10.55F, -4.55F, 0.55F, -9.55F, -4.40F, dark, light);
            // Small cosmic star pin on the right side
            box(vc, e, 4.18F, -12.6F, -0.45F, 4.45F, -11.7F, 0.45F, gold, FULL_BRIGHT);
         }
         case 2 -> { // Royal Jeweled Crown (velvet cap, gold band, sculpted prongs, bezel-mounted glowing gems)
            int gold = 0xFFF4C844;
            int goldDark = 0xFFC89422;
            int velvet = 0xFF7A142E;
            // Inner royal velvet cap
            box(vc, e, -4.1F, -11.2F, -4.1F, 4.1F, -8.4F, 4.1F, velvet, light);
            box(vc, e, -3.2F, -12.0F, -3.2F, 3.2F, -11.0F, 3.2F, velvet, light);
            // Golden lower & upper band trim
            ring(vc, e, 5, -10.0F, 2.0F, gold, goldDark, light);
            box(vc, e, -5.15F, -8.6F, -5.15F, 5.15F, -8.0F, 5.15F, goldDark, light);
            // Sculpted spires
            for (int sx : SPIKES) {
               float xx = sx - 0.55F;
               float h = sx == 0 ? 3.2F : (Math.abs(sx) == 4 ? 2.4F : 2.0F);
               box(vc, e, xx, -10.0F - h, -5.05F, xx + 1.1F, -10.0F, -4.05F, gold, light);
               box(vc, e, xx, -10.0F - h, 4.05F, xx + 1.1F, -10.0F, 5.05F, gold, light);
               box(vc, e, -5.05F, -10.0F - h, xx, -4.05F, -10.0F, xx + 1.1F, gold, light);
               box(vc, e, 4.05F, -10.0F - h, xx, 5.05F, -10.0F, xx + 1.1F, gold, light);
            }
            // Faceted glowing gems atop central spires
            box(vc, e, -0.55F, -14.2F, -5.15F, 0.55F, -13.1F, -4.05F, GEMS[0], FULL_BRIGHT);
            box(vc, e, -0.55F, -14.2F, 4.05F, 0.55F, -13.1F, 5.15F, GEMS[1], FULL_BRIGHT);
            box(vc, e, -5.15F, -14.2F, -0.55F, -4.05F, -13.1F, 0.55F, GEMS[2], FULL_BRIGHT);
            box(vc, e, 4.05F, -14.2F, -0.55F, 5.15F, -13.1F, 0.55F, GEMS[3], FULL_BRIGHT);
            // Front royal brooch bezel + ruby
            box(vc, e, -1.25F, -10.75F, -5.28F, 1.25F, -8.85F, -5.0F, goldDark, light);
            box(vc, e, -0.85F, -10.35F, -5.42F, 0.85F, -9.25F, -5.18F, GEMS[0], FULL_BRIGHT);
         }
         case 3 -> { // Radiant Double-Ring Halo + 4 Orbiting Light Sparks
            float y = -12.2F + (float)Math.sin(time * 2.2F) * 0.65F;
            int segments = 20;
            float r = 4.9F;
            for (int i = 0; i < segments; i++) {
               double a = (i / (double)segments) * Math.PI * 2.0 + time * 0.8;
               float cx = (float)Math.cos(a) * r;
               float cz = (float)Math.sin(a) * r;
               boolean shimmer = ((i + (int)(time * 6.0F)) & 3) == 0;
               int col = shimmer ? 0xFFFFFFFF : 0xFFFFE472;
               box(vc, e, cx - 0.65F, y, cz - 0.65F, cx + 0.65F, y + 0.72F, cz + 0.65F, col, FULL_BRIGHT);
            }
            // 4 tiny orbiting celestial motes
            for (int i = 0; i < 4; i++) {
               double a = -time * 1.9 + i * (Math.PI / 2.0);
               float sx = (float)Math.cos(a) * 6.2F;
               float sz = (float)Math.sin(a) * 6.2F;
               float sy = y + (float)Math.sin(time * 3.5 + i) * 0.55F;
               box(vc, e, sx - 0.35F, sy - 0.35F, sz - 0.35F, sx + 0.35F, sy + 0.35F, sz + 0.35F, 0xFFFFF8D0, FULL_BRIGHT);
            }
         }
         case 4 -> { // Sculpted Fluffy Cat Ears (inner pink ear, white fur tuft, tiny golden ring piercing)
            int fur = 0xFF232530;
            int furHi = 0xFF363A4D;
            int pink = 0xFFFF98BE;
            int tuft = 0xFFF2F5FF;
            for (int s = -1; s <= 1; s += 2) {
               // Base -> mid -> pointed tip (3D sculpted depth)
               boxS(vc, e, s, 1.0F, -9.2F, -1.2F, 4.3F, -8.0F, 0.4F, fur, light);
               boxS(vc, e, s, 1.5F, -10.4F, -1.0F, 4.2F, -9.1F, 0.35F, fur, light);
               boxS(vc, e, s, 2.2F, -11.5F, -0.85F, 4.0F, -10.3F, 0.25F, furHi, light);
               boxS(vc, e, s, 2.9F, -12.3F, -0.65F, 3.8F, -11.4F, 0.1F, furHi, light);
               // Inner pink shell & white ear tuft
               boxS(vc, e, s, 1.85F, -10.3F, -1.28F, 3.55F, -8.35F, -0.95F, pink, light);
               boxS(vc, e, s, 1.4F, -9.0F, -1.36F, 2.3F, -8.2F, -1.05F, tuft, light);
            }
            // Tiny golden ear ring on left ear
            box(vc, e, 4.1F, -10.5F, -0.85F, 4.65F, -9.6F, -0.15F, 0xFFFFD858, FULL_BRIGHT);
         }
         case 5 -> { // Enchanted Witch Hat (wide scalloped brim, folded crooked spire, glowing star charm)
            int brim = 0xFF2B2142;
            int cone = 0xFF3E2D60;
            int band = 0xFF8C42DC;
            int gold = 0xFFFFD95C;
            box(vc, e, -7.2F, -8.9F, -7.2F, 7.2F, -8.0F, 7.2F, brim, light);
            box(vc, e, -7.7F, -8.5F, -5.0F, 7.7F, -7.8F, 5.0F, brim, light);
            box(vc, e, -5.0F, -8.5F, -7.7F, 5.0F, -7.8F, 7.7F, brim, light);
            float size = 4.8F;
            float y = -8.9F;
            float leanZ = 0.0F;
            float leanX = 0.0F;
            for (int i = 0; i < 6; i++) {
               box(vc, e, -size + leanX, y - 2.0F, -size + leanZ, size + leanX, y, size + leanZ, i == 0 ? band : cone, light);
               y -= 1.85F;
               leanZ += 0.85F;
               leanX += (i >= 3 ? 0.45F : 0.12F);
               size = Math.max(0.85F, size - 0.78F);
            }
            // Front enchanted buckle + floating golden star at tip
            box(vc, e, -1.2F, -10.8F, -5.15F, 1.2F, -9.0F, -4.82F, gold, FULL_BRIGHT);
            box(vc, e, -0.5F, -10.3F, -5.22F, 0.5F, -9.5F, -5.0F, 0xFF5618A8, FULL_BRIGHT);
            float sy = y - 0.4F + (float)Math.sin(time * 3.0F) * 0.4F;
            box(vc, e, leanX - 0.85F, sy - 0.25F, leanZ - 0.25F, leanX + 0.85F, sy + 0.25F, leanZ + 0.25F, gold, FULL_BRIGHT);
            box(vc, e, leanX - 0.25F, sy - 0.85F, leanZ - 0.25F, leanX + 0.25F, sy + 0.85F, leanZ + 0.25F, gold, FULL_BRIGHT);
         }
         case 6 -> { // Sculpted Curved Ridged Demon Horns (sweeping outward, upward & backward with crimson tips)
            for (int s = -1; s <= 1; s += 2) {
               float[][] pts = {
                  {2.6F, -8.8F, -1.6F, 1.15F},
                  {3.5F, -10.1F, -1.2F, 1.00F},
                  {4.3F, -11.5F, -0.5F, 0.86F},
                  {4.6F, -13.0F, 0.4F, 0.70F},
                  {4.2F, -14.3F, 1.3F, 0.52F},
                  {3.6F, -15.3F, 2.0F, 0.34F}
               };
               for (int i = 0; i < pts.length; i++) {
                  float cx = pts[i][0], cy = pts[i][1], cz = pts[i][2], r = pts[i][3];
                  int col = HAT_STRIPES[Math.min(HAT_STRIPES.length - 1, i * HAT_STRIPES.length / pts.length)];
                  int lt = i >= 4 ? FULL_BRIGHT : light;
                  boxS(vc, e, s, cx - r, cy - r, cz - r, cx + r, cy + r, cz + r, col, lt);
                  // Subtle horn ridge ring on alternating segments
                  if (i > 0 && i < 4 && (i & 1) == 1) {
                     boxS(vc, e, s, cx - r - 0.14F, cy - 0.28F, cz - r - 0.14F, cx + r + 0.14F, cy + 0.28F, cz + r + 0.14F, 0xFF28080D, light);
                  }
               }
            }
         }
         case 7 -> { // Holiday Santa Hat (plush multi-layered fur cuff, velvet droop, gold star clasp & fluffy pom-pom)
            int fur = 0xFFF7FAFF;
            int furShade = 0xFFD9E1EE;
            int red = 0xFFD02232;
            int redDark = 0xFF9C1422;
            int gold = 0xFFFFD866;
            box(vc, e, -4.75F, -10.1F, -4.75F, 4.75F, -8.0F, 4.75F, fur, light);
            ring(vc, e, 5, -10.1F, 2.1F, fur, furShade, light);
            // Fluffy fur bumps along front & sides
            for (int i = -4; i <= 4; i += 2) {
               box(vc, e, i - 0.6F, -9.8F, -5.25F, i + 0.6F, -8.2F, -4.75F, fur, light);
               box(vc, e, i - 0.6F, -9.8F, 4.75F, i + 0.6F, -8.2F, 5.25F, furShade, light);
            }
            // Golden festive star clasp
            box(vc, e, -0.75F, -9.6F, -5.45F, 0.75F, -8.5F, -5.15F, gold, FULL_BRIGHT);
            float size = 4.25F, y = -10.1F, side = 0.0F, back = 0.0F;
            for (int i = 0; i < 5; i++) {
               box(vc, e, -size + side, y - 1.65F, -size + back, size + side, y, size + back, (i & 1) == 0 ? red : redDark, light);
               y -= 1.05F;
               back += 0.92F;
               side += 0.36F;
               size = Math.max(1.0F, size - 0.75F);
            }
            box(vc, e, side - 0.95F, y - 0.6F, back + 0.2F, side + 0.95F, y + 1.0F, back + 2.4F, red, light);
            box(vc, e, side - 0.75F, y + 0.6F, back + 2.0F, side + 0.75F, y + 2.2F, back + 3.4F, redDark, light);
            // Fluffy layered 3D pom-pom
            box(vc, e, side - 1.45F, y + 1.9F, back + 2.5F, side + 1.45F, y + 4.4F, back + 5.0F, fur, light);
            box(vc, e, side - 1.1F, y + 1.55F, back + 2.85F, side + 1.1F, y + 4.75F, back + 4.65F, fur, light);
            box(vc, e, side - 1.75F, y + 2.3F, back + 2.9F, side + 1.75F, y + 4.0F, back + 4.6F, furShade, light);
         }
         case 8 -> { // Detailed Aero Glass Helmet (domed bubble visor, chrome collar, LED status & rising micro-bubbles)
            int glass = 0x3898ECFF;
            int glassHi = 0x70D8FAFF;
            int rim = 0xA8C8F2FF;
            int chrome = 0xD8E8F8FF;
            box(vc, e, -4.95F, -9.65F, -4.95F, 4.95F, -9.0F, 4.95F, glassHi, light);
            box(vc, e, -4.2F, -10.1F, -4.2F, 4.2F, -9.65F, 4.2F, glass, light);
            box(vc, e, -5.0F, -9.1F, -5.25F, 5.0F, 0.5F, -4.9F, glass, light);
            box(vc, e, -5.0F, -9.1F, 4.9F, 5.0F, 0.5F, 5.25F, glass, light);
            box(vc, e, -5.25F, -9.1F, -5.0F, -4.9F, 0.5F, 5.0F, glass, light);
            box(vc, e, 4.9F, -9.1F, -5.0F, 5.25F, 0.5F, 5.0F, glass, light);
            // Metallic collar ring + glowing aqua indicator
            box(vc, e, -5.35F, 0.15F, -5.35F, 5.35F, 0.95F, 5.35F, rim, light);
            box(vc, e, -5.45F, 0.35F, -5.45F, 5.45F, 0.72F, 5.45F, chrome, light);
            box(vc, e, 4.8F, -0.1F, -2.5F, 5.55F, 0.6F, -1.2F, 0xFF3BF5C8, FULL_BRIGHT);
            // Sweeping glass specular reflection + corner catchlight
            float gx = -4.5F + (time * 3.0F % 12.0F);
            if (gx < 4.0F) {
               box(vc, e, gx, -8.5F, -5.34F, gx + 0.85F, -1.0F, -5.25F, 0xC8FFFFFF, FULL_BRIGHT);
            }
            box(vc, e, -3.9F, -8.5F, -5.34F, -2.5F, -7.2F, -5.25F, 0xE6FFFFFF, FULL_BRIGHT);
            box(vc, e, -2.2F, -8.1F, -5.34F, -1.6F, -7.5F, -5.25F, 0xB8FFFFFF, FULL_BRIGHT);
         }
         case 9 -> { // Detailed Dreamcore Cloud Hat (multi-puff cumulus + pastel underglow + crescent moon & twin stars)
            float y0 = -11.0F + (float)Math.sin(time * 1.5) * 0.45F;
            int lit = 0xFFFFFFFF;
            int soft = 0xFFEEF4FF;
            int under = 0xFFCCD9F8;
            int moon = 0xFFFFF0A6;
            box(vc, e, -4.8F, y0 - 1.4F, -2.8F, 4.8F, y0 + 0.1F, 2.8F, under, light);
            box(vc, e, -4.4F, y0 - 2.7F, -2.5F, 4.4F, y0 - 0.8F, 2.5F, lit, light);
            box(vc, e, -2.5F, y0 - 4.6F, -2.1F, 2.1F, y0 - 2.0F, 2.1F, lit, light);
            box(vc, e, 0.5F, y0 - 3.9F, -1.9F, 4.1F, y0 - 1.7F, 1.9F, soft, light);
            box(vc, e, -5.6F, y0 - 2.3F, -1.8F, -3.5F, y0 - 0.4F, 1.8F, soft, light);
            box(vc, e, 3.4F, y0 - 2.1F, -1.6F, 5.4F, y0 - 0.5F, 1.6F, lit, light);
            // Floating miniature golden crescent & twinkling star
            float sy = y0 - 5.6F + (float)Math.sin(time * 2.8F) * 0.35F;
            box(vc, e, 3.2F, sy - 0.25F, -0.25F, 5.2F, sy + 0.25F, 0.25F, moon, FULL_BRIGHT);
            box(vc, e, 3.95F, sy - 1.0F, -0.25F, 4.45F, sy + 1.0F, 0.25F, moon, FULL_BRIGHT);
            float my = y0 - 5.1F + (float)Math.cos(time * 2.4F) * 0.35F;
            box(vc, e, -4.6F, my - 1.0F, -0.25F, -3.8F, my + 0.8F, 0.25F, moon, FULL_BRIGHT);
            box(vc, e, -3.8F, my - 1.1F, -0.25F, -3.0F, my - 0.55F, 0.25F, moon, FULL_BRIGHT);
            box(vc, e, -3.8F, my + 0.35F, -0.25F, -3.0F, my + 0.9F, 0.25F, moon, FULL_BRIGHT);
         }
         case 10 -> { // Detailed Weirdcore Retro CRT TV Head (bezel, tuning dials, speaker grille, V-antenna tips & power LED)
            box(vc, e, -5.1F, -9.0F, -4.6F, 5.1F, 0.4F, 5.1F, 0xFF6E6A62, light);
            box(vc, e, -5.4F, -9.4F, -4.95F, 5.4F, -8.65F, 5.4F, 0xFF55514A, light);
            // Front recessed bezel + tuning dials + glowing power LED
            box(vc, e, -4.6F, -8.55F, -4.85F, 3.8F, -1.2F, -4.55F, 0xFF282622, light);
            box(vc, e, 4.05F, -7.8F, -4.92F, 4.85F, -6.95F, -4.55F, 0xFF9E988A, light);
            box(vc, e, 4.05F, -6.4F, -4.92F, 4.85F, -5.55F, -4.55F, 0xFF9E988A, light);
            box(vc, e, 4.2F, -2.5F, -4.90F, 4.75F, -1.95F, -4.58F, 0xFFFF4858, FULL_BRIGHT);
            // Side speaker vent slats
            for (int v = 0; v < 4; v++) {
               box(vc, e, 5.05F, -7.4F + v * 1.4F, -2.5F, 5.22F, -6.8F + v * 1.4F, 2.5F, 0xFF2E2C28, light);
            }
            // V-antennas with metallic tips
            box(vc, e, -1.65F, -13.0F, -0.25F, -1.15F, -9.35F, 0.25F, 0xFF2A2A2A, light);
            box(vc, e, 1.15F, -12.4F, -0.25F, 1.65F, -9.35F, 0.25F, 0xFF2A2A2A, light);
            box(vc, e, -1.9F, -13.6F, -0.5F, -0.9F, -12.8F, 0.5F, 0xFFC2C4C8, light);
            box(vc, e, 0.9F, -13.0F, -0.5F, 1.9F, -12.2F, 0.5F, 0xFFC2C4C8, light);
            boolean smile = time % 9.0F > 7.6F;
            int frame = (int)(time * 14.0F);
            for (int yy = 0; yy < 6; yy++) {
               for (int xx = 0; xx < 7; xx++) {
                  int col;
                  if (smile) {
                     boolean eye = yy == 1 && (xx == 2 || xx == 4);
                     boolean mouth = (yy == 3 && (xx == 1 || xx == 5)) || (yy == 4 && xx >= 2 && xx <= 4);
                     col = (!eye && !mouth) ? 0xFFD8DCD4 : 0xFF101010;
                  } else {
                     int v = 40 + (int)(noise(xx, yy, frame) * 200.0F);
                     col = 0xFF000000 | v << 16 | v << 8 | v;
                  }
                  box(vc, e, -4.3F + xx * 1.1F, -8.25F + yy * 1.08F, -4.90F, -3.2F + xx * 1.1F, -7.17F + yy * 1.08F, -4.75F, col, FULL_BRIGHT);
               }
            }
         }
         case 11 -> lagHead(vc, e, time, light);
         case 12 -> { // Detailed Reindeer Antlers + Festive Ribbon & Golden Bell
            int dark = 0xFF6B4828;
            int mid = 0xFF845B34;
            int tip = 0xFFB08A5C;
            for (int s = -1; s <= 1; s += 2) {
               boxS(vc, e, s, 2.0F, -10.2F, -0.55F, 3.1F, -8.0F, 0.55F, dark, light);
               boxS(vc, e, s, 2.5F, -12.2F, -0.50F, 3.55F, -10.0F, 0.50F, mid, light);
               boxS(vc, e, s, 3.1F, -14.2F, -0.45F, 4.1F, -12.0F, 0.45F, mid, light);
               boxS(vc, e, s, 3.6F, -15.6F, -0.38F, 4.45F, -14.1F, 0.38F, tip, light);
               // Outer branch
               boxS(vc, e, s, 3.4F, -11.7F, -0.42F, 5.9F, -10.8F, 0.42F, mid, light);
               boxS(vc, e, s, 5.2F, -13.4F, -0.38F, 6.0F, -11.6F, 0.38F, tip, light);
               // Inner forward tine
               boxS(vc, e, s, 1.9F, -13.6F, -1.2F, 2.7F, -12.0F, -0.25F, tip, light);
            }
            float sw = (float)Math.sin(time * 4.0F) * 0.45F;
            box(vc, e, -1.6F, -9.3F, -5.05F, 1.6F, -8.4F, -4.55F, 0xFFC8202E, light);
            box(vc, e, -0.75F + sw, -9.4F, -5.55F, 0.75F + sw, -7.9F, -4.85F, 0xFFF2C848, light);
            box(vc, e, -0.28F + sw, -8.1F, -5.65F, 0.28F + sw, -7.55F, -5.2F, 0xFF7A5A10, light);
         }
         case 13 -> { // Pulsar Crown (orbiting miniature neutron star, tilted precessing jets & accretion halo)
            float cy = -13.6F + (float)Math.sin(time * 2.6F) * 0.55F;
            // Subtle dark-indigo brow circlet with cyan pulsar gem
            ring(vc, e, 5, -9.3F, 1.1F, 0xFF1A1C3C, 0xFF2F3872, FULL_BRIGHT);
            box(vc, e, -0.85F, -9.8F, -5.25F, 0.85F, -8.0F, -4.75F, 0xFF5EE8FF, FULL_BRIGHT);
            // Glowing incandescent neutron star core hovering above crown
            float pulse = 1.0F + 0.14F * (float)Math.sin(time * 7.5F);
            float r = 1.25F * pulse;
            box(vc, e, -r, cy - r, -r, r, cy + r, r, 0xFFFFFFFF, FULL_BRIGHT);
            box(vc, e, -r * 1.45F, cy - r * 1.45F, -r * 1.45F, r * 1.45F, cy + r * 1.45F, r * 1.45F, 0x904CE6FF, FULL_BRIGHT);
            // Precessing twin polar jets sweeping in a tilted cone!
            float jAng = time * 3.8F;
            float jx = (float)Math.cos(jAng) * 0.55F;
            float jz = (float)Math.sin(jAng) * 0.55F;
            for (int dir = -1; dir <= 1; dir += 2) {
               for (int k = 1; k <= 5; k++) {
                  float d = k * 1.05F * dir;
                  float px = jx * d, py = cy + d * 0.82F, pz = jz * d;
                  float w = 0.28F + k * 0.11F;
                  int col = k <= 2 ? 0xE6E8FFFF : (k <= 4 ? 0xAA4CE6FF : 0x669C5CFF);
                  box(vc, e, px - w, py - w, pz - w, px + w, py + w, pz + w, col, FULL_BRIGHT);
               }
            }
            // Fast-spinning tilted accretion ring around the neutron star
            int segs = 16;
            for (int i = 0; i < segs; i++) {
               float a = (float)(i * Math.PI * 2.0 / segs) + time * 2.8F;
               float rx = (float)Math.cos(a) * 4.8F;
               float rz = (float)Math.sin(a) * 4.8F;
               float ry = cy + rx * 0.24F + rz * 0.14F;
               int col = (i & 1) == 0 ? 0xD85CEEFF : 0xC0A464FF;
               box(vc, e, rx - 0.45F, ry - 0.30F, rz - 0.45F, rx + 0.45F, ry + 0.30F, rz + 0.45F, col, FULL_BRIGHT);
            }
         }
         case 14 -> { // Israel Bucket Hat
            box(vc, e, -5.65F, -9.0F, -5.65F, 5.65F, -8.0F, 5.65F, 0xFFCEE4FA, light);
            box(vc, e, -4.35F, -12.5F, -4.35F, 4.35F, -8.9F, 4.35F, 0xFFF3FBFF, light);
            box(vc, e, -4.42F, -10.0F, -4.42F, 4.42F, -9.05F, 4.42F, 0xFF255CEE, light);
            for (int y = 0; y < HEXAGRAM.length; y++) {
               for (int x = 0; x < HEXAGRAM[y].length(); x++) {
                  if (HEXAGRAM[y].charAt(x) == 'x') {
                     float left = (x - 3.5F) * 0.3F;
                     float top = -12.3F + y * 0.3F;
                     box(vc, e, left, top, -4.47F, left + 0.3F, top + 0.3F, -4.34F, 0xFF255CEE, light);
                  }
               }
            }
         }
      }
   }

   // =========================================================================
   // AURAS & GLITCH EFFECTS
   // =========================================================================
   private static void lagHead(VertexConsumer vc, Entry e, float time, int light) {
      int win = (int)Math.floor(time / 60.0F);
      float start = 10.0F + noise(win, 77, 5) * 40.0F;
      float dur = 1.0F + noise(win, 78, 5);
      float local = time - win * 60.0F - start;
      if (local >= 0.0F && local < dur) {
         eyeHead(vc, e, local / dur * 1.5F);
      } else {
         float cyc = time % 3.7F;
         if (cyc < 0.45F || (cyc > 2.1F && cyc < 2.25F)) {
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
                        box(vc, e, x0, y0, z0, x0 + 4.75F, y0 + 4.75F, z0 + 4.75F, col, magenta ? FULL_BRIGHT : light);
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
      return Math.max(0, Math.min(255, (int)(a * 255.0F))) << 24 | rgb & 0xFFFFFF;
   }

   private static void aura(VertexConsumer vc, Entry e, int aura, int density, int seed, int light, float time) {
      if (aura == 12) {
         lagBody(vc, e, time, light, seed);
      } else if (aura == 13) {
         fireworks(vc, e, time, seed);
      } else if (aura == 14) {
         pulsarAura(vc, e, time, density);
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
               case 1 -> { // Sculpted 3D Heart + glossy corner highlight
                  float pulse = 0.92F + 0.14F * (float)Math.sin(time * 5.0F + i);
                  shape(vc, e, HEART, x, y, z, ang, 0.44F * pulse, withAlpha(0xFF4D88, fade), light);
                  box(vc, e, x - 0.5F, y - 0.6F, z - 0.3F, x - 0.1F, y - 0.2F, z + 0.1F, withAlpha(0xFFD6E8, fade * 0.9F), FULL_BRIGHT);
               }
               case 2, 7 -> { // Layered 4-tier Flame / Soul wisps + rising embers
                  int[] cols = aura == 2 ? AURA_WARM : AURA_COLD;
                  for (int k = 0; k < 4; k++) {
                     float s2x = (1.22F - k * 0.25F) * (1.0F - phase * 0.55F);
                     float fy = y - k * 0.85F;
                     float fx = x + (float)Math.sin(time * 8.5F + i + k * 0.8F) * 0.30F;
                     int col = k == 0 ? (aura == 2 ? 0xFFFFF4B8 : 0xFFE6FCFF) : cols[Math.min(cols.length - 1, k - 1)];
                     box(vc, e, fx - s2x * 0.5F, fy - s2x * 0.5F, z - s2x * 0.5F, fx + s2x * 0.5F, fy + s2x * 0.5F, z + s2x * 0.5F, withAlpha(col, fade), FULL_BRIGHT);
                  }
               }
               case 3 -> { // Rotating 3D Arcane Crystal + orbiting micro-spark
                  int mainCol = i % 3 == 0 ? 0xD9B8FF : (i % 3 == 1 ? 0x90E4FF : 0x7A68FF);
                  shape(vc, e, SPARK, x, y, z, ang + time * 1.4F, 0.32F, withAlpha(mainCol, fade), FULL_BRIGHT);
                  box(vc, e, x - 0.32F, y - 0.32F, z - 0.32F, x + 0.32F, y + 0.32F, z + 0.32F, withAlpha(0xFFFFFF, fade * 0.9F), FULL_BRIGHT);
               }
               case 4 -> { // Crystalline 3D Snowflake with luminous diamond center
                  shape(vc, e, FLAKE, x, y, z, ang + time * 1.2F, 0.30F, withAlpha(0xE8F6FF, fade), light);
                  box(vc, e, x - 0.28F, y - 0.28F, z - 0.28F, x + 0.28F, y + 0.28F, z + 0.28F, withAlpha(0xFFFFFF, fade), FULL_BRIGHT);
               }
               case 5 -> { // 3D Celestial Star + radiant twin halo
                  float tw = fade * (0.65F + 0.35F * (float)Math.sin(time * 6.0F + i));
                  shape(vc, e, SPARK, x, y, z, ang, 0.34F, withAlpha(0xFFEA8A, tw), FULL_BRIGHT);
                  shape(vc, e, SMALL, x, y, z, ang + 1.57F, 0.26F, withAlpha(0xFFFFFF, tw), FULL_BRIGHT);
               }
               case 6 -> { // Luminous 3D Music Note with colorful shimmer
                  int nc = Render.hsv((h1 + time * 0.12F) % 1.0F, 0.78F, 1.0F);
                  shape(vc, e, NOTE, x, y, z, ang, 0.36F, withAlpha(nc, fade), FULL_BRIGHT);
               }
               case 8 -> { // Graceful 3D Sakura Blossom Petal with pale tip
                  float tilt = (float)Math.sin(time * 3.2F + i) * 0.45F;
                  int pCol = i % 2 == 0 ? 0xFFB8DA : 0xFF9AC8;
                  box(vc, e, x - 0.72F, y - tilt, z - 0.32F, x + 0.52F, y + 0.42F - tilt, z + 0.32F, withAlpha(pCol, fade), light);
                  box(vc, e, x + 0.35F, y - tilt * 0.8F, z - 0.22F, x + 0.82F, y + 0.28F - tilt * 0.8F, z + 0.22F, withAlpha(0xFFF0F8, fade), light);
               }
               case 9 -> { // Glassy Aero 3D Bubble with twin specular reflections
                  float s2 = 0.85F + h2 * 0.82F;
                  box(vc, e, x - s2, y - s2, z - s2, x + s2, y + s2, z + s2, withAlpha(0xBCEEFF, fade * 0.34F), light);
                  box(vc, e, x - s2 * 0.72F, y - s2 * 0.82F, z - s2 * 0.72F, x - s2 * 0.18F, y - s2 * 0.28F, z - s2 * 0.18F, withAlpha(0xFFFFFF, fade * 0.92F), FULL_BRIGHT);
                  box(vc, e, x + s2 * 0.35F, y + s2 * 0.38F, z + s2 * 0.35F, x + s2 * 0.72F, y + s2 * 0.72F, z + s2 * 0.72F, withAlpha(0xD4F8FF, fade * 0.65F), FULL_BRIGHT);
               }
               case 10 -> { // Dreamcore Starlight Glints + pastel floating sparkles
                  float tw = fade * (0.45F + 0.55F * (float)Math.abs(Math.sin(time * 5.0F + i)));
                  int dc = (i % 3 == 0) ? 0xFFFFFF : (i % 3 == 1 ? 0xFFE8FA : 0xD4EEFF);
                  shape(vc, e, SMALL, x, y, z, ang, 0.28F, withAlpha(dc, tw), FULL_BRIGHT);
               }
               case 11 -> {
                  int v = 120 + (int)(h2 * 100.0F);
                  box(vc, e, x - 0.32F, y - 0.16F, z - 0.32F, x + 0.32F, y + 0.16F, z + 0.32F, withAlpha(v << 16 | v << 8 | v, fade), light);
                  if (noise(i, (int)(time * 8.0F), 5) > 0.93F) {
                     int g = 40 + (int)(noise(i, (int)(time * 14.0F), 6) * 200.0F);
                     box(vc, e, x - 0.65F, y - 0.65F, z - 0.65F, x + 0.65F, y + 0.65F, z + 0.65F, withAlpha(g << 16 | g << 8 | g, 0.9F), FULL_BRIGHT);
                  }
               }
               case 15 -> shape(vc, e, HEXAGRAM, x, y, z, ang, 0.33F, withAlpha(i % 2 == 0 ? 4292574 : 14349567, fade), FULL_BRIGHT);
            }
         }
      }
   }

   private static void pulsarAura(VertexConsumer vc, Entry e, float time, int density) {
      int segs = density == 0 ? 16 : (density == 2 ? 28 : 22);
      // 2 tilted counter-rotating luminous magnetic accretion rings around the player
      for (int ring = 0; ring < 2; ring++) {
         float rad = ring == 0 ? 11.2F : 13.8F;
         float tiltX = ring == 0 ? 0.38F : -0.34F;
         float tiltZ = ring == 0 ? -0.22F : 0.28F;
         float spin = time * (ring == 0 ? 2.2F : -1.7F);
         for (int i = 0; i < segs; i++) {
            float a = (float)(i * Math.PI * 2.0 / segs) + spin;
            float cx = (float)Math.cos(a) * rad;
            float cz = (float)Math.sin(a) * rad;
            float cy = 11.5F + cx * tiltX + cz * tiltZ;
            float pulse = 0.55F + 0.45F * (float)Math.sin(a * 3.0F - time * 4.5F);
            int col = ring == 0
               ? withAlpha(Render.lerpColor(0x38B8FF, 0xE6FFFF, pulse), 0.72F)
               : withAlpha(Render.lerpColor(0x7C48FF, 0xFF88F4, pulse), 0.62F);
            float sz = 0.45F + 0.25F * pulse;
            box(vc, e, cx - sz, cy - sz * 0.55F, cz - sz, cx + sz, cy + sz * 0.55F, cz + sz, col, FULL_BRIGHT);
         }
      }
      // Twin precessing pulsar energy beam sparks sweeping vertically
      float jAng = time * 2.6F;
      float jx = (float)Math.cos(jAng) * 4.2F;
      float jz = (float)Math.sin(jAng) * 4.2F;
      for (int k = 0; k < 8; k++) {
         float frac = ((k / 8.0F) + time * 0.85F) % 1.0F;
         float py = 23.0F - frac * 34.0F;
         float spread = 0.6F + Math.abs(frac - 0.5F) * 2.4F;
         float fade = (float)Math.sin(frac * Math.PI);
         box(vc, e, jx * spread - 0.45F, py - 0.45F, jz * spread - 0.45F, jx * spread + 0.45F, py + 0.45F, jz * spread + 0.45F, withAlpha(0x70F0FF, fade * 0.85F), FULL_BRIGHT);
         box(vc, e, -jx * spread - 0.45F, py - 0.45F, -jz * spread - 0.45F, -jx * spread + 0.45F, py + 0.45F, -jz * spread + 0.45F, withAlpha(0xD28CFF, fade * 0.85F), FULL_BRIGHT);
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
         if (local >= 0.0F && local <= dur) {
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
      x0 -= 0.5F; y0 -= 0.5F; z0 -= 0.5F;
      x1 += 0.5F; y1 += 0.5F; z1 += 0.5F;
      int nx = Math.max(1, Math.round((x1 - x0) / 4.0F));
      int ny = Math.max(1, Math.round((y1 - y0) / 4.0F));
      int nz = Math.max(1, Math.round((z1 - z0) / 4.0F));
      float sx = (x1 - x0) / nx, sy = (y1 - y0) / ny, sz = (z1 - z0) / nz;
      for (int i = 0; i < nx; i++)
         for (int j = 0; j < ny; j++)
            for (int k = 0; k < nz; k++) {
               boolean m = (i + j + k) % 2 == 0;
               int col = alpha << 24 | (m ? 16253148 : 0);
               box(vc, e, x0 + i * sx, y0 + j * sy, z0 + k * sz, x0 + (i + 1) * sx, y0 + (j + 1) * sy, z0 + (k + 1) * sz, col, m ? FULL_BRIGHT : light);
            }
   }

   private static void fireworks(VertexConsumer vc, Entry e, float time, int seed) {
      for (int slot = 0; slot < 3; slot++) {
         float period = 1.7F + slot * 0.35F;
         float tt = time + slot * 0.9F + seed % 5 * 0.21F;
         int cyc = (int)(tt / period);
         float prog = tt % period / period;
         if (prog <= 0.8F) {
            float q = prog / 0.8F;
            float ang = noise(cyc, slot, 31) * 6.2832F;
            float cx = (float)Math.cos(ang) * 6.0F;
            float cz = (float)Math.sin(ang) * 6.0F;
            float cy = -10.0F + noise(cyc, slot, 32) * 10.0F;
            int col = Render.hsv(noise(cyc, slot, 33), 0.75F, 1.0F) & 0xFFFFFF;
            float rad = 4.5F * (float)Math.sqrt(q);
            for (int k = 0; k < 18; k++) {
               double fy = 1.0 - 2.0 * (k + 0.5) / 18.0;
               double rr = Math.sqrt(1.0 - fy * fy);
               double th = k * 2.39996;
               float px = cx + (float)(Math.cos(th) * rr) * rad;
               float py = cy + (float)fy * rad + q * q * 3.0F;
               float pz = cz + (float)(Math.sin(th) * rr) * rad;
               box(vc, e, px - 0.35F, py - 0.35F, pz - 0.35F, px + 0.35F, py + 0.35F, pz + 0.35F, withAlpha(col, 1.0F - q), FULL_BRIGHT);
            }
         }
      }
   }

   private static void eyeHead(VertexConsumer vc, Entry e, float t) {
      float h = 4.75F, top = -8.75F, size = 2.0F * h;
      box(vc, e, -h, top, -h, h, top + size, h, 0xFF050505, FULL_BRIGHT);
      float c = size / 8.0F;
      int look = t < 0.45F ? 0 : (t < 0.9F ? -1 : 1);
      boolean closed = t > 1.3F;
      for (int y = 0; y < 8; y++) {
         for (int x = 0; x < 8; x++) {
            float dx = x + 0.5F - 4.0F, dy = y + 0.5F - 4.0F;
            if (dx * dx / 14.0F + dy * dy / 7.0F <= 1.0F) {
               int col;
               if (closed) col = Math.abs(dy) < 0.6F ? 0xFF6A1050 : 0xFF050505;
               else {
                  float ix = dx - look;
                  float d2 = ix * ix + dy * dy;
                  col = d2 <= 0.6F ? 0xFF000000 : (d2 <= 2.6F ? 0xFF7A1440 : 0xFFF2F0EA);
                  if (x == 4 + look && y == 2) col = 0xFFFFFFFF;
               }
               if (col != 0xFF050505) {
                  box(vc, e, -h + x * c, top + y * c, -h - 0.1F, -h + (x + 1) * c, top + (y + 1) * c, -h - 0.01F, col, FULL_BRIGHT);
               }
            }
         }
      }
   }

   // =========================================================================
   // GEOMETRY PRIMITIVES (Properly ordered vertices & normals on BOTH sides)
   // =========================================================================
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

   private static void boxS(VertexConsumer vc, Entry e, int side, float x1, float y1, float z1, float x2, float y2, float z2, int color, int light) {
      box(vc, e, side * x1, y1, z1, side * x2, y2, z2, color, light);
   }

   private static void box(VertexConsumer vc, Entry e, float x1, float y1, float z1, float x2, float y2, float z2, int color, int light) {
      float a = Math.min(x1, x2) * P;
      float d = Math.max(x1, x2) * P;
      float b = Math.min(y1, y2) * P;
      float f = Math.max(y1, y2) * P;
      float c = Math.min(z1, z2) * P;
      float g = Math.max(z1, z2) * P;
      quad(vc, e, a, b, c, d, b, c, d, b, g, a, b, g, shade(color, 1.08F), light, 0.0F, -1.0F, 0.0F);
      quad(vc, e, a, f, c, a, f, g, d, f, g, d, f, c, shade(color, 0.72F), light, 0.0F, 1.0F, 0.0F);
      quad(vc, e, a, b, c, a, f, c, d, f, c, d, b, c, shade(color, 0.94F), light, 0.0F, 0.0F, -1.0F);
      quad(vc, e, a, b, g, d, b, g, d, f, g, a, f, g, color, light, 0.0F, 0.0F, 1.0F);
      quad(vc, e, a, b, c, a, b, g, a, f, g, a, f, c, shade(color, 0.84F), light, -1.0F, 0.0F, 0.0F);
      quad(vc, e, d, b, c, d, f, c, d, f, g, d, b, g, shade(color, 0.88F), light, 1.0F, 0.0F, 0.0F);
   }

   /**
    * Draws an extruded 3D quad-prism in the XY plane (from z0 to z1), mirrored cleanly by {@code side}.
    * Ideal for splayed angled primary feathers and diagonal wing bones without inverted normals.
    */
   private static void prismS(VertexConsumer vc, Entry e, int side,
                              float ax, float ay, float bx, float by, float cx, float cy, float dx, float dy,
                              float z0, float z1, int color, int light) {
      float x1 = side * ax * P, y1 = ay * P;
      float x2 = side * bx * P, y2 = by * P;
      float x3 = side * cx * P, y3 = cy * P;
      float x4 = side * dx * P, y4 = dy * P;
      float za = Math.min(z0, z1) * P;
      float zb = Math.max(z0, z1) * P;

      // Front (-Z) and Back (+Z)
      quad(vc, e, x1, y1, za, x2, y2, za, x3, y3, za, x4, y4, za, shade(color, 0.94F), light, 0, 0, -1);
      quad(vc, e, x1, y1, zb, x4, y4, zb, x3, y3, zb, x2, y2, zb, color, light, 0, 0, 1);
      // Four perimeter side edges
      quad(vc, e, x1, y1, za, x2, y2, za, x2, y2, zb, x1, y1, zb, shade(color, 0.84F), light, 0, -1, 0);
      quad(vc, e, x2, y2, za, x3, y3, za, x3, y3, zb, x2, y2, zb, shade(color, 0.78F), light, side, 0, 0);
      quad(vc, e, x3, y3, za, x4, y4, za, x4, y4, zb, x3, y3, zb, shade(color, 0.96F), light, 0, 1, 0);
      quad(vc, e, x4, y4, za, x1, y1, za, x1, y1, zb, x4, y4, zb, shade(color, 0.88F), light, -side, 0, 0);
   }

   private static void quad(VertexConsumer vc, Entry e,
                            float x1, float y1, float z1,
                            float x2, float y2, float z2,
                            float x3, float y3, float z3,
                            float x4, float y4, float z4,
                            int color, int light, float nx, float ny, float nz) {
      vertex(vc, e, x1, y1, z1, color, light, nx, ny, nz);
      vertex(vc, e, x2, y2, z2, color, light, nx, ny, nz);
      vertex(vc, e, x3, y3, z3, color, light, nx, ny, nz);
      vertex(vc, e, x4, y4, z4, color, light, nx, ny, nz);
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

   private static float noise(int x, int y, int z) {
      int h = x * 374761393 + y * 668265263 + z * 1274126177;
      h = (h ^ h >>> 13) * 1274126177;
      return ((h ^ h >>> 16) & 16777215) / 1.6777216E7F;
   }
}
