package dev.starfall.client.music;

import com.sun.jna.Platform;
import com.sun.jna.platform.win32.User32;
import com.sun.jna.platform.win32.WinDef.DWORD;
import com.sun.jna.platform.win32.WinDef.WORD;
import com.sun.jna.platform.win32.WinUser.INPUT;
import com.sun.jna.platform.win32.WinUser.KEYBDINPUT;
import java.awt.Desktop;
import java.awt.Desktop.Action;
import java.io.IOException;
import java.net.URI;

public final class SystemMedia {
   private static final int EXTENDED_KEY = 1;
   private static final int KEY_UP = 2;
   public static final boolean WINDOWS = Platform.isWindows();

   private SystemMedia() {
   }

   public static boolean send(SystemMedia.Command command) {
      if (!WINDOWS) {
         return false;
      } else {
         try {
            INPUT[] pair = (INPUT[])new INPUT().toArray(2);

            for (int i = 0; i < pair.length; i++) {
               INPUT input = pair[i];
               input.type = new DWORD(1L);
               input.input.setType(KEYBDINPUT.class);
               input.input.ki.wVk = new WORD(command.key);
               input.input.ki.dwFlags = new DWORD(i == 0 ? 1L : 3L);
            }

            return User32.INSTANCE.SendInput(new DWORD(pair.length), pair, pair[0].size()).intValue() == pair.length;
         } catch (LinkageError | RuntimeException var4) {
            return false;
         }
      }
   }

   public static boolean open(URI url) {
      try {
         if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Action.BROWSE)) {
            Desktop.getDesktop().browse(url);
            return true;
         } else {
            return false;
         }
      } catch (RuntimeException | IOException var2) {
         return false;
      }
   }

   public static enum Command {
      PREVIOUS(177),
      TOGGLE(179),
      NEXT(176);

      private final int key;

      private Command(int key) {
         this.key = key;
      }
   }
}
