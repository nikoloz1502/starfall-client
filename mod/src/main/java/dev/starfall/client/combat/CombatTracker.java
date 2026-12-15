package dev.starfall.client.combat;

import dev.starfall.client.module.ModuleManager;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.ActionResult;
import org.jetbrains.annotations.Nullable;

public final class CombatTracker {
   private static final Map<Integer, CombatTracker.Tracked> TRACKED = new LinkedHashMap<>();
   private static ClientWorld world;
   @Nullable
   private static LivingEntity target;
   private static long lastHit;
   private static long lastKill;
   public static long lastHitMarker;
   public static long lastKillMarker;
   public static int streak;

   private CombatTracker() {
   }

   private static float health(LivingEntity e) {
      return Math.max(0.0F, e.getHealth()) + e.getAbsorptionAmount();
   }

   public static void register() {
      AttackEntityCallback.EVENT.register((AttackEntityCallback)(player, w, hand, entity, hit) -> {
         if (w.isClient() && player == MinecraftClient.getInstance().player && !player.isSpectator()) {
            onAttack(entity);
         }

         return ActionResult.PASS;
      });
   }

   private static void onAttack(Entity entity) {
      if (entity instanceof LivingEntity living && living.isAlive()) {
         MinecraftClient mc = MinecraftClient.getInstance();
         if (world != mc.world) {
            reset(mc.world);
         }

         CombatTracker.Tracked tracked = TRACKED.get(living.getId());
         if (tracked == null || tracked.entity != living) {
            if (TRACKED.size() >= 16) {
               TRACKED.remove(TRACKED.keySet().iterator().next());
            }

            tracked = new CombatTracker.Tracked(living);
            TRACKED.put(living.getId(), tracked);
         }

         target = living;
         lastHit = tracked.attacked = System.currentTimeMillis();
         tracked.pending = true;
         tracked.damageReported = false;
         tracked.crit = mc.player != null && mc.player.fallDistance > 0.0 && !mc.player.isOnGround() && !mc.player.isClimbing() && !mc.player.isTouchingWater();
      }
   }

   public static void tick(MinecraftClient mc) {
      if (mc.world != null && mc.player != null && world == mc.world) {
         long now = System.currentTimeMillis();
         Iterator<CombatTracker.Tracked> iterator = TRACKED.values().iterator();

         while (iterator.hasNext()) {
            CombatTracker.Tracked tracked = iterator.next();
            LivingEntity entity = tracked.entity;
            float hp = health(entity);
            float damage = tracked.health - hp;
            if (tracked.pending && now - tracked.attacked <= 1000L && (damage > 0.01F || entity.hurtTime > tracked.hurtTime)) {
               tracked.pending = false;
               lastHitMarker = now;
               tracked.confirmed = now;
               ModuleManager.HITMARKERS.onHit();
               ModuleManager.KILL_EFFECTS.onHit(entity);
            }

            if (damage > 0.01F && !tracked.damageReported && tracked.confirmed >= tracked.attacked && now - tracked.attacked <= 1500L) {
               ModuleManager.DAMAGE_NUMBERS.onDamage(damage, tracked.crit);
               tracked.damageReported = true;
            }

            if (now - tracked.attacked > 1000L) {
               tracked.pending = false;
            }

            tracked.health = hp;
            tracked.hurtTime = entity.hurtTime;
            if (!tracked.killed && tracked.confirmed > 0L && now - tracked.confirmed < 4000L && (entity.isDead() || entity.getHealth() <= 0.0F)) {
               tracked.killed = true;
               lastKillMarker = now;
               streak = now - lastKill < 15000L ? streak + 1 : 1;
               lastKill = now;
               ModuleManager.HITMARKERS.onKill();
               ModuleManager.KILL_EFFECTS.onKill(entity);
            }

            if (tracked.killed || entity.isRemoved() || now - tracked.attacked > 5000L) {
               iterator.remove();
            }
         }

         if (target != null && (target.isRemoved() || now - lastHit > 15000L)) {
            target = null;
         }

         if (now - lastKill > 15000L) {
            streak = 0;
         }
      } else {
         reset(mc.world);
      }
   }

   private static void reset(ClientWorld nextWorld) {
      TRACKED.clear();
      world = nextWorld;
      target = null;
      lastKillMarker = 0L;
      lastHitMarker = 0L;
      lastKill = 0L;
      lastHit = 0L;
      streak = 0;
   }

   @Nullable
   public static LivingEntity target() {
      return target;
   }

   public static long sinceLastHit() {
      return System.currentTimeMillis() - lastHit;
   }

   public static void simulateHit(LivingEntity entity) {
      onAttack(entity);
      CombatTracker.Tracked tracked = TRACKED.get(entity.getId());
      if (tracked != null) {
         tracked.pending = false;
         tracked.confirmed = lastHitMarker = System.currentTimeMillis();
         ModuleManager.HITMARKERS.onHit();
         ModuleManager.KILL_EFFECTS.onHit(entity);
      }
   }

   private static final class Tracked {
      final LivingEntity entity;
      float health;
      int hurtTime;
      long attacked;
      long confirmed;
      boolean pending;
      boolean crit;
      boolean killed;
      boolean damageReported;

      Tracked(LivingEntity entity) {
         this.entity = entity;
         this.health = CombatTracker.health(entity);
         this.hurtTime = entity.hurtTime;
      }
   }
}
