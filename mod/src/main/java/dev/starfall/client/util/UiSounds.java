package dev.starfall.client.util;

import dev.starfall.client.Config;
import dev.starfall.client.module.ModuleManager;
import dev.starfall.client.module.client.InterfaceModule;
import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.FloatControl;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.toast.SystemToast;
import net.minecraft.client.toast.SystemToast.Type;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

/**
 * Studio-quality velvety UI audio engine for Starfall Client.
 * Plays crisp 44.1 kHz HD WAV sound packs (soft velvet, liquid glass crystal, warm mechanical thock)
 * asynchronously with automatic caching and fallback to Minecraft's SoundManager.
 */
public final class UiSounds {
   private static final String[] PACKS = new String[]{"soft", "crystal", "retro"};
   private static final Path CUSTOM = FabricLoader.getInstance().getConfigDir().resolve("starfall-ui.wav");
   private static final Executor AUDIO = Executors.newSingleThreadExecutor(task -> {
      Thread thread = new Thread(task, "Starfall UI audio");
      thread.setDaemon(true);
      return thread;
   });
   private static final Map<String, Clip> HD_CACHE = new HashMap<>();
   private static Clip custom;
   private static long lastSound;

   private UiSounds() {
   }

   public static void click(boolean positive) {
      play("click", positive ? 1.0F : 0.94F, false);
   }

   public static void open() {
      if (ModuleManager.INTERFACE.soundNavigation.on()) {
         play("open", 1.0F, false);
      }
   }

   public static void close() {
      if (ModuleManager.INTERFACE.soundNavigation.on()) {
         play("close", 1.0F, false);
      }
   }

   public static void notification() {
      if (ModuleManager.INTERFACE.soundNotifications.on()) {
         play("notice", 1.0F, false);
      }
   }

   public static void preview() {
      play("preview", 1.0F, true);
   }

   public static void chooseCustom() {
      MinecraftClient client = MinecraftClient.getInstance();
      String selected = TinyFileDialogs.tinyfd_openFileDialog(L.t("Свой звук интерфейса (WAV)"), "", null, "WAV", false);
      if (selected != null) {
         AUDIO.execute(() -> {
            try {
               Path source = Path.of(selected);
               Clip next = loadClip(source);
               try {
                  Files.createDirectories(CUSTOM.getParent());
                  Files.copy(source, CUSTOM, StandardCopyOption.REPLACE_EXISTING);
               } catch (Exception ex) {
                  next.close();
                  throw ex;
               }
               if (custom != null) custom.close();
               custom = next;
               client.execute(() -> {
                  ModuleManager.INTERFACE.soundPack.set(PACKS.length);
                  Config.save();
                  preview();
               });
            } catch (Exception ex) {
               client.execute(() -> SystemToast.show(
                  client.getToastManager(), Type.PERIODIC_NOTIFICATION, Text.literal("Starfall"), Text.literal(L.t("Выберите короткий WAV-файл."))
               ));
            }
         });
      }
   }

   private static Clip loadClip(Path source) throws Exception {
      if (source.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".wav") && Files.size(source) <= 4000000L) {
         try (AudioInputStream data = AudioSystem.getAudioInputStream(source.toFile())) {
            if ((float) data.getFrameLength() > data.getFormat().getFrameRate() * 8.0F) {
               throw new IOException("Interface audio must be at most eight seconds");
            }
            Clip result = AudioSystem.getClip();
            try {
               result.open(data);
            } catch (Exception ex) {
               result.close();
               throw ex;
            }
            return result;
         }
      }
      throw new IOException("Unsupported interface audio");
   }

   private static void setVolume(Clip clip, float linearVolume) {
      if (clip.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
         FloatControl gain = (FloatControl) clip.getControl(FloatControl.Type.MASTER_GAIN);
         float v = Math.max(0.0001F, Math.min(1.0F, linearVolume));
         float db = (float) (20.0 * Math.log10(v));
         gain.setValue(Math.max(gain.getMinimum(), Math.min(gain.getMaximum(), db)));
      }
   }

   private static void playHdPack(MinecraftClient client, String pack, String cue, float volume, float pitch) {
      AUDIO.execute(() -> {
         try {
            if (volume <= 0.001F) return;
            String key = pack + "/" + cue;
            Clip clip = HD_CACHE.get(key);
            if (clip == null || !clip.isOpen()) {
               String resPath = "/assets/starfall/sounds/ui_hd/" + pack + "/" + cue + ".wav";
               try (InputStream raw = UiSounds.class.getResourceAsStream(resPath)) {
                  if (raw == null) {
                     client.execute(() -> playFallback(client, pack, cue, pitch, volume));
                     return;
                  }
                  try (AudioInputStream ais = AudioSystem.getAudioInputStream(new BufferedInputStream(raw))) {
                     clip = AudioSystem.getClip();
                     clip.open(ais);
                     HD_CACHE.put(key, clip);
                  }
               }
            }
            if (clip.isRunning()) clip.stop();
            setVolume(clip, volume);
            clip.setFramePosition(0);
            clip.start();
         } catch (Exception ex) {
            client.execute(() -> playFallback(client, pack, cue, pitch, volume));
         }
      });
   }

   private static void customSound(MinecraftClient client, String cue, float volume, float pitch) {
      AUDIO.execute(() -> {
         try {
            if (custom == null) custom = loadClip(CUSTOM);
            if (volume <= 0.001F) return;
            if (custom.isRunning()) custom.stop();
            setVolume(custom, volume);
            custom.setFramePosition(0);
            custom.start();
         } catch (Exception ex) {
            playHdPack(client, "soft", cue, volume, pitch);
         }
      });
   }

   private static void play(String cue, float pitch, boolean preview) {
      InterfaceModule ui = ModuleManager.INTERFACE;
      MinecraftClient mc = MinecraftClient.getInstance();
      if (mc != null && ui.sounds.on() && !(ui.soundVolume.get() <= 0.0)) {
         long now = System.nanoTime();
         if (preview || now - lastSound >= 45_000_000L) {
            lastSound = now;
            float vol = (ui.soundVolume.getFloat() * 0.01F) * mc.options.getSoundVolume(SoundCategory.MASTER);
            int pack = ui.soundPack.get();
            if (pack == PACKS.length) {
               customSound(mc, cue, vol, pitch);
            } else {
               String p = PACKS[Math.max(0, Math.min(PACKS.length - 1, pack))];
               playHdPack(mc, p, cue, vol, pitch);
            }
         }
      }
   }

   private static void playFallback(MinecraftClient client, String pack, String cue, float pitch, float volume) {
      SoundEvent sound = SoundEvent.of(Identifier.of("starfall", "ui." + pack + "." + cue));
      client.getSoundManager().play(PositionedSoundInstance.ui(sound, pitch, volume * 0.76F));
   }
}
