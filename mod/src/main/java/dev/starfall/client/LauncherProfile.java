package dev.starfall.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.starfall.client.cosmetics.Cosmetics;
import dev.starfall.client.mixin.PlayerSkinTextureInvoker;
import dev.starfall.client.module.ModuleManager;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Base64;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.entity.player.PlayerSkinType;
import net.minecraft.entity.player.SkinTextures;
import net.minecraft.util.Identifier;
import net.minecraft.util.AssetInfo.TextureAsset;
import net.minecraft.util.AssetInfo.TextureAssetInfo;

public final class LauncherProfile {
   private static final Identifier SKIN = Identifier.of("starfall", "dynamic/offline_skin");
   private static final TextureAsset SKIN_ASSET = new TextureAssetInfo(SKIN, SKIN);
   private static Path profile;
   private static BasicFileAttributes seen;
   private static String outfitRevision;
   private static String skinData;
   private static boolean slim;
   private static SkinTextures skin;
   private static int ticks;
   private static final Map<UUID, SkinTextures> REMOTE_SKINS = new ConcurrentHashMap<>();
   private static final Map<UUID, String> REMOTE_HASH = new ConcurrentHashMap<>();

   private LauncherProfile() {
   }

   public static void init(MinecraftClient client) {
      UUID id = client.getSession().getUuidOrNull();
      String appData = System.getenv("APPDATA");
      if (id != null && appData != null && !appData.isBlank()) {
         profile = Path.of(appData, "StarfallLauncher", "profiles", id.toString().replace("-", "") + ".json");
         refresh(client);
      }
   }

   public static void tick(MinecraftClient client) {
      if (profile != null && ++ticks % 40 == 0) {
         refresh(client);
      }
   }

   private static void refresh(MinecraftClient client) {
      try {
         if (Files.notExists(profile)) {
            if (skin != null) {
               client.getTextureManager().destroyTexture(SKIN);
            }

            skin = null;
            skinData = null;
            seen = null;
            outfitRevision = null;
            return;
         }

         BasicFileAttributes attrs = Files.readAttributes(profile, BasicFileAttributes.class);
         if (seen != null
            && attrs.size() == seen.size()
            && attrs.lastModifiedTime().equals(seen.lastModifiedTime())
            && attrs.creationTime().equals(seen.creationTime())) {
            return;
         }

         JsonObject json = JsonParser.parseString(Files.readString(profile)).getAsJsonObject();
         seen = attrs;
         apply(client, json);
      } catch (Exception var3) {
         StarfallClient.LOG.warn("Could not read the Starfall launcher profile: {}", var3.toString());
      }
   }

   static void apply(MinecraftClient client, JsonObject json) {
      if (json.has("cosmetics")) {
         JsonObject outfit = json.getAsJsonObject("cosmetics");
         String revision = outfit.get("revision").getAsString();
         if (!revision.equals(outfitRevision)) {
            Cosmetics.Set next = Cosmetics.decode(outfit.get("hat").getAsInt() + "," + outfit.get("wings").getAsInt() + "," + outfit.get("aura").getAsInt());
            if (next.hat() == Cosmetics.HATS.length - 1 || next.wings() == Cosmetics.WINGS.length - 1 || next.aura() == Cosmetics.AURAS.length - 1) {
               ModuleManager.INTERFACE.israelMode.set(true);
            }

            ModuleManager.COSMETICS.wear(next);
            ModuleManager.COSMETICS.showOwn.set(true);
            ModuleManager.COSMETICS.setEnabled(true);
            outfitRevision = revision;
         }
      }

      String png = json.has("skin") ? json.get("skin").getAsString() : null;
      boolean nextSlim = json.has("slim") && json.get("slim").getAsBoolean();
      if (!Objects.equals(png, skinData) || nextSlim != slim) {
         if (png == null) {
            if (skin != null) {
               client.getTextureManager().destroyTexture(SKIN);
            }

            skin = null;
            skinData = null;
         } else {
            try {
               NativeImage image = NativeImage.read(Base64.getDecoder().decode(png));
               NativeImage normalized = PlayerSkinTextureInvoker.starfall$remap(image, "local Starfall profile");
               if (normalized == null) {
                  return;
               }

               client.getTextureManager().registerTexture(SKIN, new NativeImageBackedTexture(() -> "Starfall offline skin", normalized));
               skin = SkinTextures.create(SKIN_ASSET, null, null, nextSlim ? PlayerSkinType.SLIM : PlayerSkinType.WIDE);
               skinData = png;
               slim = nextSlim;
            } catch (Exception var6) {
               StarfallClient.LOG.warn("Could not load the offline skin: {}", var6.toString());
            }
         }
      }
   }

   public static SkinTextures skin() {
      return skin;
   }

   /** Encodes local offline launcher skin for MQTT sharing ("1|base64png" or "0|base64png"), or null if absent/too large. */
   public static String encodeLocalSkin() {
      if (skinData == null || skinData.isEmpty() || skinData.length() > 24000) return null;
      return (slim ? "1|" : "0|") + skinData;
   }

   public static SkinTextures remoteSkin(UUID playerId) {
      return playerId == null ? null : REMOTE_SKINS.get(playerId);
   }

   public static void clearRemoteSkins() {
      MinecraftClient mc = MinecraftClient.getInstance();
      if (mc != null) {
         mc.execute(() -> {
            for (UUID id : REMOTE_SKINS.keySet()) {
               Identifier tid = Identifier.of("starfall", "dynamic/remote_skin_" + id.toString().replace("-", ""));
               try { mc.getTextureManager().destroyTexture(tid); } catch (Throwable ignored) {}
            }
            REMOTE_SKINS.clear();
            REMOTE_HASH.clear();
         });
      } else {
         REMOTE_SKINS.clear();
         REMOTE_HASH.clear();
      }
   }

   public static void setRemoteSkin(UUID playerId, String payload) {
      MinecraftClient mc = MinecraftClient.getInstance();
      if (playerId == null || mc == null) return;
      if (payload == null || payload.isEmpty()) {
         REMOTE_SKINS.remove(playerId);
         REMOTE_HASH.remove(playerId);
         return;
      }
      int sep = payload.indexOf('|');
      if (sep <= 0 || sep >= payload.length() - 1) return;
      boolean isSlim = "1".equals(payload.substring(0, sep));
      String pngB64 = payload.substring(sep + 1);
      String key = (isSlim ? "1:" : "0:") + pngB64.hashCode() + ":" + pngB64.length();
      if (key.equals(REMOTE_HASH.get(playerId))) return;
      REMOTE_HASH.put(playerId, key);

      mc.execute(() -> {
         try {
            byte[] bytes = Base64.getDecoder().decode(pngB64);
            NativeImage image = NativeImage.read(bytes);
            NativeImage normalized = PlayerSkinTextureInvoker.starfall$remap(image, "remote Starfall skin");
            if (normalized == null) return;
            Identifier tid = Identifier.of("starfall", "dynamic/remote_skin_" + playerId.toString().replace("-", ""));
            mc.getTextureManager().registerTexture(tid, new NativeImageBackedTexture(() -> "Starfall friend skin", normalized));
            TextureAsset asset = new TextureAssetInfo(tid, tid);
            REMOTE_SKINS.put(playerId, SkinTextures.create(asset, null, null, isSlim ? PlayerSkinType.SLIM : PlayerSkinType.WIDE));
         } catch (Throwable ignored) {
         }
      });
   }
}
