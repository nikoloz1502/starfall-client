package dev.starfall.client.render;

import dev.starfall.client.combat.CombatTracker;
import dev.starfall.client.markers.Markers;
import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.module.combat.HitboxModule;
import dev.starfall.client.module.visual.BlockOutlineModule;
import dev.starfall.client.util.Render;
import dev.starfall.client.util.Theme;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexRendering;
import net.minecraft.client.render.state.OutlineRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.util.math.MatrixStack.Entry;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;

public final class WorldOverlays {
   private static Box smoothOutlineBox;
   private static long lastOutlineNs;

   private WorldOverlays() {
   }

   public static void register() {
      WorldRenderEvents.BEFORE_BLOCK_OUTLINE.register(WorldOverlays::blockOutline);
      WorldRenderEvents.AFTER_ENTITIES.register(WorldOverlays::hitboxes);
      WorldRenderEvents.AFTER_ENTITIES.register(WorldOverlays::markerBeams);
      WorldRenderEvents.AFTER_ENTITIES.register(WorldOverlays::waypointBeams);
      WorldRenderEvents.AFTER_ENTITIES.register(ModuleManager.KILL_EFFECTS::renderFlights);
      WorldRenderEvents.AFTER_ENTITIES.register(CustomEffectsRenderer::render);
      WorldRenderEvents.AFTER_ENTITIES.register(NuclearExplosion3D::render);
      WorldRenderEvents.AFTER_ENTITIES.register(CompanionRenderer::render);
      WorldRenderEvents.AFTER_ENTITIES.register(WorldMenu3D::render);
   }

   private static boolean blockOutline(WorldRenderContext context, OutlineRenderState state) {
      BlockOutlineModule m = ModuleManager.BLOCK_OUTLINE;
      if (m.isEnabled() && state != null && !state.shape().isEmpty()) {
         Vec3d cam = context.worldState().cameraRenderState.pos;
         BlockPos pos = state.pos();
         int base = m.accent.on() ? Theme.accent : (m.chroma.on() ? Render.chroma(0.0F) : m.color.argb());
         int lineColor = Render.withAlpha(base, (int)Math.round(m.opacity.get() * 2.55));
         MatrixStack matrices = context.matrices();

         if (m.smooth.on()) {
            long now = System.nanoTime();
            double dt = lastOutlineNs == 0L ? 0.016 : Math.min(0.1, (now - lastOutlineNs) / 1.0e9);
            boolean gap = lastOutlineNs == 0L || (now - lastOutlineNs) > 180_000_000L;
            lastOutlineNs = now;

            Box target = state.shape().getBoundingBox().offset(pos.getX(), pos.getY(), pos.getZ());
            if (gap || smoothOutlineBox == null || smoothOutlineBox.getCenter().squaredDistanceTo(target.getCenter()) > 144.0) {
               smoothOutlineBox = target;
            } else {
               double k = 1.0 - Math.exp(-dt * m.smoothSpeed.get());
               smoothOutlineBox = new Box(
                  smoothOutlineBox.minX + (target.minX - smoothOutlineBox.minX) * k,
                  smoothOutlineBox.minY + (target.minY - smoothOutlineBox.minY) * k,
                  smoothOutlineBox.minZ + (target.minZ - smoothOutlineBox.minZ) * k,
                  smoothOutlineBox.maxX + (target.maxX - smoothOutlineBox.maxX) * k,
                  smoothOutlineBox.maxY + (target.maxY - smoothOutlineBox.maxY) * k,
                  smoothOutlineBox.maxZ + (target.maxZ - smoothOutlineBox.maxZ) * k
               );
            }

            double err = Math.abs(smoothOutlineBox.minX - target.minX) + Math.abs(smoothOutlineBox.minY - target.minY)
               + Math.abs(smoothOutlineBox.minZ - target.minZ) + Math.abs(smoothOutlineBox.maxX - target.maxX)
               + Math.abs(smoothOutlineBox.maxY - target.maxY) + Math.abs(smoothOutlineBox.maxZ - target.maxZ);

            // Once settled on a multi-box shape (stairs/fences), render exact voxel shape; while gliding, morph smoothly
            if (err < 0.003 && state.shape().getBoundingBoxes().size() > 1) {
               drawExactOutline(context, matrices, state.shape(), pos.getX() - cam.x, pos.getY() - cam.y, pos.getZ() - cam.z, base, lineColor, m);
            } else {
               Box rel = smoothOutlineBox.offset(-cam.x, -cam.y, -cam.z);
               if (m.fill.get() > 0.0) {
                  int fillColor = Render.withAlpha(base, (int)Math.round(m.fill.get() * 2.55));
                  VertexConsumer quads = context.consumers().getBuffer(RenderLayers.debugQuads());
                  box(quads, matrices.peek(), rel.minX - 0.002, rel.minY - 0.002, rel.minZ - 0.002, rel.maxX + 0.002, rel.maxY + 0.002, rel.maxZ + 0.002, fillColor);
               }
               VertexConsumer lines = context.consumers().getBuffer(RenderLayers.lines());
               VertexRendering.drawOutline(matrices, lines, VoxelShapes.cuboid(rel), 0.0, 0.0, 0.0, lineColor, m.width.getFloat());
            }
         } else {
            smoothOutlineBox = null;
            lastOutlineNs = 0L;
            drawExactOutline(context, matrices, state.shape(), pos.getX() - cam.x, pos.getY() - cam.y, pos.getZ() - cam.z, base, lineColor, m);
         }
         return false;
      } else {
         return true;
      }
   }

   private static void drawExactOutline(WorldRenderContext context, MatrixStack matrices, VoxelShape shape,
                                        double ox, double oy, double oz, int base, int lineColor, BlockOutlineModule m) {
      if (m.fill.get() > 0.0) {
         int fillColor = Render.withAlpha(base, (int)Math.round(m.fill.get() * 2.55));
         VertexConsumer quads = context.consumers().getBuffer(RenderLayers.debugQuads());
         Entry entry = matrices.peek();
         shape.forEachBox(
            (x1, y1, z1, x2, y2, z2) -> box(
               quads, entry, x1 + ox - 0.002, y1 + oy - 0.002, z1 + oz - 0.002, x2 + ox + 0.002, y2 + oy + 0.002, z2 + oz + 0.002, fillColor
            )
         );
      }
      VertexConsumer lines = context.consumers().getBuffer(RenderLayers.lines());
      VertexRendering.drawOutline(matrices, lines, shape, ox, oy, oz, lineColor, m.width.getFloat());
   }

   private static void hitboxes(WorldRenderContext context) {
      HitboxModule m = ModuleManager.HITBOX;
      MinecraftClient mc = MinecraftClient.getInstance();
      if (m.isEnabled() && mc.world != null && mc.player != null) {
         Vec3d cam = context.worldState().cameraRenderState.pos;
         float td = mc.getRenderTickCounter().getTickProgress(false);
         MatrixStack matrices = context.matrices();
         VertexConsumer lines = context.consumers().getBuffer(RenderLayers.lines());
         double range = m.range.get();
         float width = m.width.getFloat();
         LivingEntity target = CombatTracker.sinceLastHit() < 3000L ? CombatTracker.target() : null;

         for (Entity e : mc.world.getEntities()) {
            if (e != mc.player || !mc.options.getPerspective().isFirstPerson()) {
               boolean player = e instanceof PlayerEntity;
               boolean item = e instanceof ItemEntity;
               if ((player || e instanceof LivingEntity || item && m.items.on())
                  && (player || !(e instanceof LivingEntity) || m.mobs.on())
                  && !(e.squaredDistanceTo(cam) > range * range)) {
                  Vec3d lerp = e.getLerpedPos(td).subtract(e.getEntityPos());
                  Box box = e.getBoundingBox().offset(lerp.x - cam.x, lerp.y - cam.y, lerp.z - cam.z);
                  int color = e == target ? m.hitColor.argb() : (player ? m.playerColor.argb() : m.mobColor.argb());
                  VoxelShape shape = VoxelShapes.cuboid(box);
                  VertexRendering.drawOutline(matrices, lines, shape, 0.0, 0.0, 0.0, color, width);
                  if (m.look.on() && e instanceof LivingEntity) {
                     Vec3d eye = e.getLerpedPos(td).add(0.0, e.getStandingEyeHeight(), 0.0).subtract(cam);
                     Vec3d dir = e.getRotationVec(td).multiply(2.0);
                     Entry entry = matrices.peek();
                     Vec3d n = dir.normalize();
                     lines.vertex(entry, (float)eye.x, (float)eye.y, (float)eye.z)
                        .color(-10777345)
                        .normal(entry, (float)n.x, (float)n.y, (float)n.z)
                        .lineWidth(width);
                     lines.vertex(entry, (float)(eye.x + dir.x), (float)(eye.y + dir.y), (float)(eye.z + dir.z))
                        .color(-10777345)
                        .normal(entry, (float)n.x, (float)n.y, (float)n.z)
                        .lineWidth(width);
                  }
               }
            }
         }

         if (m.fill.on()) {
            VertexConsumer quads = context.consumers().getBuffer(RenderLayers.debugQuads());
            Entry entry = matrices.peek();

            for (Entity ex : mc.world.getEntities()) {
               if (ex instanceof LivingEntity
                  && (ex != mc.player || !mc.options.getPerspective().isFirstPerson())
                  && (ex instanceof PlayerEntity || m.mobs.on())
                  && !(ex.squaredDistanceTo(cam) > range * range)) {
                  Vec3d lerp = ex.getLerpedPos(td).subtract(ex.getEntityPos());
                  Box b = ex.getBoundingBox().offset(lerp.x - cam.x, lerp.y - cam.y, lerp.z - cam.z);
                  int c = Render.withAlpha(ex == target ? m.hitColor.argb() : (ex instanceof PlayerEntity ? m.playerColor.argb() : m.mobColor.argb()), 40);
                  box(quads, entry, b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ, c);
               }
            }
         }
      }
   }

   private static void markerBeams(WorldRenderContext context) {
      if (ModuleManager.MARKERS.isEnabled() && ModuleManager.MARKERS.beam.on()) {
         List<Markers.Marker> list = Markers.all();
         if (!list.isEmpty()) {
            Vec3d cam = context.worldState().cameraRenderState.pos;
            Entry entry = context.matrices().peek();
            VertexConsumer lines = context.consumers().getBuffer(RenderLayers.lines());

            for (Markers.Marker m : list) {
               float x = (float)(m.pos().x - cam.x);
               float y = (float)(m.pos().y - cam.y);
               float z = (float)(m.pos().z - cam.z);
               int c = Render.withAlpha(m.color(), 200);
               lines.vertex(entry, x, y - 0.5F, z).color(c).normal(entry, 0.0F, 1.0F, 0.0F).lineWidth(3.0F);
               lines.vertex(entry, x, y + 60.0F, z).color(Render.withAlpha(m.color(), 0)).normal(entry, 0.0F, 1.0F, 0.0F).lineWidth(3.0F);
            }
         }
      }
   }

   private static void waypointBeams(WorldRenderContext context) {
      List<dev.starfall.client.waypoints.Waypoints.Waypoint> list = dev.starfall.client.waypoints.Waypoints.beams();
      if (list.isEmpty()) return;
      Vec3d cam = context.worldState().cameraRenderState.pos;
      Entry entry = context.matrices().peek();
      VertexConsumer lines = context.consumers().getBuffer(RenderLayers.lines());
      dev.starfall.client.waypoints.Waypoints.Waypoint gps = dev.starfall.client.waypoints.Waypoints.gps();
      for (dev.starfall.client.waypoints.Waypoints.Waypoint w : list) {
         float x = (float)(w.x + 0.5 - cam.x);
         float y = (float)(w.y - cam.y);
         float z = (float)(w.z + 0.5 - cam.z);
         float width = w == gps ? 4.0F : 2.0F;
         lines.vertex(entry, x, y, z).color(Render.withAlpha(w.color, 220)).normal(entry, 0.0F, 1.0F, 0.0F).lineWidth(width);
         lines.vertex(entry, x, y + 120.0F, z).color(Render.withAlpha(w.color, 0)).normal(entry, 0.0F, 1.0F, 0.0F).lineWidth(width);
      }
   }

   private static void box(VertexConsumer q, Entry e, double x1, double y1, double z1, double x2, double y2, double z2, int c) {
      float a = (float)x1;
      float b = (float)y1;
      float d = (float)z1;
      float f = (float)x2;
      float g = (float)y2;
      float h = (float)z2;
      quad(q, e, c, a, b, d, f, b, d, f, b, h, a, b, h);
      quad(q, e, c, a, g, d, a, g, h, f, g, h, f, g, d);
      quad(q, e, c, a, b, d, a, g, d, f, g, d, f, b, d);
      quad(q, e, c, a, b, h, f, b, h, f, g, h, a, g, h);
      quad(q, e, c, a, b, d, a, b, h, a, g, h, a, g, d);
      quad(q, e, c, f, b, d, f, g, d, f, g, h, f, b, h);
   }

   private static void quad(VertexConsumer q, Entry e, int c, float... v) {
      for (int i = 0; i < 12; i += 3) {
         q.vertex(e, v[i], v[i + 1], v[i + 2]).color(c);
      }
   }
}
