package dev.starfall.client.music;

import com.sun.jna.Native;
import com.sun.jna.Platform;
import com.sun.jna.platform.win32.User32;
import com.sun.jna.platform.win32.WinDef.DWORD;
import com.sun.jna.platform.win32.WinDef.HWND;
import com.sun.jna.platform.win32.WinDef.WORD;
import com.sun.jna.platform.win32.WinUser.INPUT;
import com.sun.jna.platform.win32.WinUser.KEYBDINPUT;
import org.jetbrains.annotations.Nullable;

import java.awt.Desktop;
import java.awt.Desktop.Action;
import java.io.IOException;
import java.net.URI;
import java.util.Locale;

/**
 * Windows media transport controller + zero-config live Now Playing detector
 * for Spotify, YouTube Music, and SoundCloud (apps & browsers).
 */
public final class SystemMedia {
	public static final boolean WINDOWS = Platform.isWindows();

	public record NowPlaying(String title, MusicLibrary.Service service) {
	}

	private static volatile NowPlaying detected;
	private static volatile long lastPollMs;
	private static volatile boolean polling;

	private SystemMedia() {
	}

	public static boolean send(Command command) {
		if (!WINDOWS) return false;
		try {
			INPUT[] pair = (INPUT[]) new INPUT().toArray(2);
			for (int i = 0; i < pair.length; i++) {
				INPUT input = pair[i];
				input.type = new DWORD(1L);
				input.input.setType(KEYBDINPUT.class);
				input.input.ki.wVk = new WORD(command.key);
				input.input.ki.dwFlags = new DWORD(i == 0 ? 1L : 3L);
			}
			return User32.INSTANCE.SendInput(new DWORD(pair.length), pair, pair[0].size()).intValue() == pair.length;
		} catch (LinkageError | RuntimeException e) {
			return false;
		}
	}

	public static boolean open(URI url) {
		try {
			if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Action.BROWSE)) {
				Desktop.getDesktop().browse(url);
				return true;
			}
			return false;
		} catch (RuntimeException | IOException e) {
			return false;
		}
	}

	/** Non-blocking live Now Playing query (refreshes asynchronously on Windows every 1.6s). */
	@Nullable
	public static NowPlaying nowPlaying() {
		if (!WINDOWS) return null;
		long now = System.currentTimeMillis();
		if (!polling && now - lastPollMs > 1600L) {
			polling = true;
			lastPollMs = now;
			Thread t = new Thread(SystemMedia::scanWindows, "Starfall Media Poll");
			t.setDaemon(true);
			t.start();
		}
		return detected;
	}

	private static void scanWindows() {
		try {
			NowPlaying[] found = new NowPlaying[1];
			char[] buf = new char[256];
			char[] clsBuf = new char[96];

			User32.INSTANCE.EnumWindows((HWND hwnd, com.sun.jna.Pointer data) -> {
				if (!User32.INSTANCE.IsWindowVisible(hwnd)) return true;
				int len = User32.INSTANCE.GetWindowText(hwnd, buf, buf.length);
				if (len <= 0) return true;
				String title = Native.toString(buf).trim();
				if (title.isEmpty()) return true;
				String low = title.toLowerCase(Locale.ROOT);

				// 1. YouTube Music (browser tab or PWA app)
				if (low.contains("youtube music")) {
					String clean = stripBrowserSuffix(title)
						.replace(" - YouTube Music", "")
						.replace(" | YouTube Music", "")
						.trim();
					if (!clean.isEmpty() && !clean.equalsIgnoreCase("YouTube Music")) {
						found[0] = new NowPlaying(clean, MusicLibrary.Service.YOUTUBE_MUSIC);
						return false;
					}
				}

				// 2. SoundCloud (browser tab or app)
				if (low.contains("soundcloud")) {
					String clean = stripBrowserSuffix(title)
						.replace(" | SoundCloud", "")
						.replace(" - SoundCloud", "")
						.replace(" on SoundCloud", "")
						.replace("Stream ", "")
						.trim();
					if (!clean.isEmpty() && !clean.equalsIgnoreCase("SoundCloud")) {
						found[0] = new NowPlaying(clean, MusicLibrary.Service.SOUNDCLOUD);
						return false;
					}
				}

				// 3. Spotify desktop window ("Artist - Track Title", class Chrome_WidgetWin_0 / _1)
				if (title.contains(" - ") && !low.contains("minecraft") && !low.contains("starfall")
					&& !low.contains("discord") && !low.contains("visual studio") && !low.contains("notepad")
					&& !low.contains("google chrome") && !low.contains("microsoft edge") && !low.contains("opera")
					&& !low.contains("firefox") && !low.contains("yandex") && !low.contains("brave")) {
					int clen = User32.INSTANCE.GetClassName(hwnd, clsBuf, clsBuf.length);
					String cls = clen > 0 ? Native.toString(clsBuf) : "";
					if (cls.startsWith("Chrome_WidgetWin")) {
						if (!title.equalsIgnoreCase("Spotify Premium") && !title.equalsIgnoreCase("Spotify Free")) {
							found[0] = new NowPlaying(title, MusicLibrary.Service.SPOTIFY);
							return false;
						}
					}
				}

				// 4. Spotify web player in browser ("Track • Artist - Spotify")
				if (low.contains("spotify") && (title.contains(" • ") || title.contains(" – ") || title.contains(" - "))) {
					String clean = stripBrowserSuffix(title)
						.replace(" - Spotify", "")
						.replace(" | Spotify", "")
						.trim();
					if (!clean.isEmpty() && !clean.toLowerCase(Locale.ROOT).startsWith("spotify")) {
						found[0] = new NowPlaying(clean, MusicLibrary.Service.SPOTIFY);
						return false;
					}
				}

				return true;
			}, null);

			detected = found[0];
		} catch (Throwable ignored) {
		} finally {
			polling = false;
		}
	}

	private static String stripBrowserSuffix(String s) {
		String[] suffixes = {
			" - Google Chrome", " - Microsoft\u200B Edge", " - Microsoft Edge", " — Mozilla Firefox",
			" - Opera", " - Opera GX", " - Brave", " - Яндекс Браузер", " - Yandex Browser", " - Vivaldi"
		};
		for (String suf : suffixes) {
			int idx = s.lastIndexOf(suf);
			if (idx > 0) return s.substring(0, idx);
		}
		return s;
	}

	public enum Command {
		PREVIOUS(177),
		TOGGLE(179),
		NEXT(176),
		VOL_DOWN(174),
		VOL_UP(175),
		MUTE(173);

		private final int key;

		Command(int key) {
			this.key = key;
		}
	}
}
