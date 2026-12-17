package dev.starfall.client.music;

import java.nio.file.Path;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.FloatControl;
import javax.sound.sampled.SourceDataLine;
import javax.sound.sampled.FloatControl.Type;

public final class LocalMusic {
   private static final Executor AUDIO = Executors.newSingleThreadExecutor(task -> {
      Thread worker = new Thread(task, "Starfall music");
      worker.setDaemon(true);
      return worker;
   });
   private static LocalMusic.Playback current;

   private LocalMusic() {
   }

   public static void play(MusicLibrary.Entry entry) {
      stop();
      LocalMusic.Playback playback = new LocalMusic.Playback(Path.of(entry.source()));
      current = playback;
      AUDIO.execute(playback::stream);
   }

   public static boolean toggle() {
      if (current != null && !current.finished) {
         current.pause(!current.paused);
         return true;
      } else {
         return false;
      }
   }

   public static void stop() {
      if (current != null) {
         current.cancel();
         current = null;
      }
   }

   public static boolean failed() {
      return current != null && current.failed;
   }

   public static boolean playing() {
      return current != null && !current.finished && !current.paused && !current.stopped && !current.failed;
   }

   public static float progress() {
      if (current != null && current.frames > 0L) {
         SourceDataLine line = current.line;
         if (line != null) {
            return Math.clamp((float)line.getLongFramePosition() / (float)current.frames, 0.0F, 1.0F);
         } else {
            return current.finished && !current.failed ? 1.0F : 0.0F;
         }
      } else {
         return 0.0F;
      }
   }

   private static final class Playback {
      private final Path file;
      private volatile boolean paused;
      private volatile boolean stopped;
      private volatile boolean finished;
      private volatile boolean failed;
      private volatile long frames;
      private volatile SourceDataLine line;

      private Playback(Path file) {
         this.file = file;
      }

      private synchronized void pause(boolean paused) {
         this.paused = paused;
         this.notifyAll();
      }

      private synchronized void cancel() {
         this.stopped = true;
         this.notifyAll();
      }

      private void stream() {
         if (!this.stopped) {
            try (AudioInputStream input = AudioSystem.getAudioInputStream(this.file.toFile())) {
               AudioFormat source = input.getFormat();
               if (source.getChannels() < 1 || source.getChannels() > 2 || source.getSampleRate() < 8000.0F || source.getSampleRate() > 96000.0F) {
                  throw new IllegalArgumentException("Unsupported Wave sample rate or channels");
               }

               AudioFormat pcm = new AudioFormat(source.getSampleRate(), 16, source.getChannels(), true, false);

               try (
                  AudioInputStream decoded = AudioSystem.getAudioInputStream(pcm, input);
                  SourceDataLine output = AudioSystem.getSourceDataLine(pcm);
               ) {
                  int frameSize = pcm.getFrameSize();
                  int bufferSize = Math.round(pcm.getSampleRate() / 20.0F) * frameSize;
                  output.open(pcm, bufferSize * 2);
                  this.line = output;
                  if (output.isControlSupported(Type.MASTER_GAIN)) {
                     FloatControl gain = (FloatControl)output.getControl(Type.MASTER_GAIN);
                     gain.setValue(Math.clamp(-9.0F, gain.getMinimum(), gain.getMaximum()));
                  }

                  this.frames = decoded.getFrameLength();
                  byte[] buffer = new byte[bufferSize];
                  output.start();

                  while (this.awaitPlayback()) {
                     int length = decoded.read(buffer);
                     if (length < 0) {
                        break;
                     }

                     if (length > 0) {
                        output.write(buffer, 0, length);
                     }
                  }

                  if (!this.stopped) {
                     output.drain();
                  }
               }
            } catch (Exception var25) {
               this.failed = !this.stopped;
            } finally {
               this.finished = true;
               this.line = null;
            }
         }
      }

      private synchronized boolean awaitPlayback() throws InterruptedException {
         while (this.paused && !this.stopped) {
            this.wait();
         }

         return !this.stopped;
      }
   }
}
