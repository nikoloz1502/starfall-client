package dev.starfall.client.render;

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.util.math.MatrixStack.Entry;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.Vec3d;
import org.joml.Quaternionf;

public final class DroneKillFlight {
   private static final int DURATION = 15;
   private static final int TOP = -4537659;
   private static final int WING = -7826013;
   private static final int SHADE = -12169115;
   private static final int LIGHT = -19868;
   private final LivingEntity target;
   private final float strength;
   private final float size;
   private final Vec3d start;
   private Vec3d impact;
   private Vec3d previous;
   private Vec3d current;
   private Vec3d previousDirection;
   private Vec3d direction;
   private int age;

   public DroneKillFlight(LivingEntity target, LivingEntity viewer, float strength, boolean fromRight) {
      this.target = target;
      this.strength = strength;
      this.size = 0.9F + 0.27F * (float)Math.sqrt(strength);
      this.impact = center(target);
      Vec3d away = viewer == null ? Vec3d.ZERO : this.impact.subtract(viewer.getEntityPos()).multiply(1.0, 0.0, 1.0).normalize();
      if (away.lengthSquared() < 0.01) {
         away = new Vec3d(0.0, 0.0, 1.0);
      }

      double side = fromRight ? 3.1 : -3.1;
      this.start = this.impact.add(away.x * 2.8 - away.z * side, 4.3, away.z * 2.8 + away.x * side);
      this.previous = this.current = this.start;
      this.previousDirection = this.direction = this.impact.subtract(this.start).normalize();
   }

   private static Vec3d center(LivingEntity target) {
      return new Vec3d(target.getX(), target.getBodyY(0.58), target.getZ());
   }

   public boolean tick() {
      if (!this.target.isRemoved()) {
         this.impact = center(this.target);
      }

      if (++this.age >= 15) {
         return true;
      } else {
         this.previous = this.current;
         this.previousDirection = this.direction;
         double t = this.age / 15.0;
         this.current = this.start.lerp(this.impact, t * (0.66 + 0.34 * t));
         this.direction = this.current.subtract(this.previous).normalize();
         return false;
      }
   }

   public Vec3d tail() {
      return this.current.subtract(this.direction.multiply(0.48 * this.size));
   }

   public Vec3d impact() {
      return this.impact;
   }

   public float strength() {
      return this.strength;
   }

   public void render(WorldRenderContext context, float partial) {
      Vec3d camera = context.worldState().cameraRenderState.pos;
      Vec3d pos = this.previous.lerp(this.current, partial).subtract(camera);
      Vec3d dir = this.previousDirection.lerp(this.direction, partial).normalize();
      MatrixStack matrices = context.matrices();
      matrices.push();

      try {
         matrices.translate(pos.x, pos.y, pos.z);
         matrices.multiply(new Quaternionf().rotateY((float)Math.atan2(dir.x, dir.z)).rotateX((float)(-Math.asin(dir.y))));
         matrices.scale(this.size, this.size, this.size);
         Entry entry = matrices.peek();
         VertexConsumer mesh = context.consumers().getBuffer(RenderLayers.debugQuads());
         wing(mesh, entry, -1);
         wing(mesh, entry, 1);
         quad(mesh, entry, -4537659, -0.11F, 0.115F, -0.41F, -0.11F, 0.115F, 0.37F, 0.11F, 0.115F, 0.37F, 0.11F, 0.115F, -0.41F);
         quad(mesh, entry, -4537659, -0.11F, 0.115F, 0.37F, -0.052F, 0.055F, 0.57F, 0.052F, 0.055F, 0.57F, 0.11F, 0.115F, 0.37F);
         quad(mesh, entry, -12169115, 0.11F, -0.065F, -0.41F, 0.052F, -0.04F, 0.57F, -0.052F, -0.04F, 0.57F, -0.11F, -0.065F, -0.41F);
         quad(mesh, entry, -12169115, -0.11F, -0.065F, -0.41F, -0.052F, -0.04F, 0.57F, -0.11F, 0.115F, 0.37F, -0.11F, 0.115F, -0.41F);
         quad(mesh, entry, -12169115, 0.11F, 0.115F, -0.41F, 0.11F, 0.115F, 0.37F, 0.052F, -0.04F, 0.57F, 0.11F, -0.065F, -0.41F);
         quad(mesh, entry, -19868, -0.055F, -0.025F, -0.42F, -0.055F, 0.073F, -0.42F, 0.055F, 0.073F, -0.42F, 0.055F, -0.025F, -0.42F);
      } finally {
         matrices.pop();
      }
   }

   private static void wing(VertexConsumer mesh, Entry entry, int side) {
      float root = side * 0.095F;
      float tip = side * 0.65F;
      quad(mesh, entry, -7826013, root, 0.06F, 0.34F, tip, 0.035F, -0.27F, tip, 0.035F, -0.44F, root, 0.06F, -0.34F);
      quad(mesh, entry, -12169115, root, -0.005F, -0.34F, tip, -0.015F, -0.44F, tip, -0.015F, -0.27F, root, -0.005F, 0.34F);
      quad(mesh, entry, -12169115, tip, -0.015F, -0.44F, tip, 0.035F, -0.44F, tip, 0.035F, -0.27F, tip, -0.015F, -0.27F);
      quad(mesh, entry, -4537659, tip, 0.035F, -0.29F, tip, 0.035F, -0.42F, tip, 0.17F, -0.41F, tip, 0.17F, -0.37F);
   }

   private static void quad(VertexConsumer mesh, Entry entry, int color, float... vertices) {
      for (int i = 0; i < vertices.length; i += 3) {
         mesh.vertex(entry, vertices[i], vertices[i + 1], vertices[i + 2]).color(color);
      }
   }
}
