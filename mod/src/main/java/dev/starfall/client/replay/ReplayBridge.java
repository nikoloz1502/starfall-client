package dev.starfall.client.replay;

import com.google.gson.Gson;
import com.google.gson.JsonObject;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Talks to the real Replay Mod (https://github.com/ReplayMod/ReplayMod, GPL-3.0) through reflection, so Starfall works
 * with or without it. Clips: Replay Mod records the whole session; a clip is a copy of that recording in which
 * everything before the last N seconds is replayed instantly at 0:00, so it opens in Replay Mod as its own replay.
 */
public final class ReplayBridge {
	public interface Callback {
		void done(String message);
	}

	private static Boolean present;
	private static String applied = "";

	private ReplayBridge() {
	}

	public static boolean installed() {
		if (present == null) {
			try {
				Class.forName("com.replaymod.core.ReplayMod");
				present = Boolean.TRUE;
			} catch (Throwable t) {
				present = Boolean.FALSE;
			}
		}
		return present;
	}

	// ------------------------------------------------------------------ reflection helpers

	private static Object staticField(String cls, String name) throws Exception {
		return Class.forName(cls).getField(name).get(null);
	}

	private static Object call(Object target, String name, Object... args) throws Exception {
		for (Method m : target.getClass().getMethods()) {
			if (m.getName().equals(name) && m.getParameterTypes().length == args.length) return m.invoke(target, args);
		}
		throw new NoSuchMethodException(name);
	}

	private static Field field(Object target, String name, Class<?> type) {
		for (Class<?> c = target.getClass(); c != null; c = c.getSuperclass()) {
			for (Field f : c.getDeclaredFields()) {
				if ((name != null && f.getName().equals(name)) || (name == null && type != null && type.isAssignableFrom(f.getType()))) {
					f.setAccessible(true);
					return f;
				}
			}
		}
		return null;
	}

	private static Object get(Object target, String name, Class<?> type) throws Exception {
		Field f = field(target, name, type);
		if (f == null) throw new NoSuchFieldException(name != null ? name : String.valueOf(type));
		return f.get(target);
	}

	private static Object listener() {
		if (!installed()) return null;
		try {
			Object rec = staticField("com.replaymod.recording.ReplayModRecording", "instance");
			if (rec == null) return null;
			Object handler = call(rec, "getConnectionEventHandler");
			return handler == null ? null : call(handler, "getPacketListener");
		} catch (Throwable t) {
			return null;
		}
	}

	// ------------------------------------------------------------------ state

	public static boolean recording() {
		return listener() != null;
	}

	/** Length of the running recording in milliseconds (0 when not recording). */
	public static long durationMs() {
		Object l = listener();
		if (l == null) return 0;
		try {
			return ((Number) call(l, "getCurrentDuration")).longValue();
		} catch (Throwable t) {
			return 0;
		}
	}

	/** Starfall's replay options mapped onto Replay Mod's own settings; only written when they change. */
	public static void applySettings(boolean alwaysRecord, boolean indicator, boolean askName) {
		if (!installed()) return;
		String key = alwaysRecord + "," + indicator + "," + askName;
		if (key.equals(applied)) return;
		try {
			Object core = staticField("com.replaymod.core.ReplayMod", "instance");
			if (core == null) return;
			Object registry = call(core, "getSettingsRegistry");
			Class<?> s = Class.forName("com.replaymod.recording.Setting");
			boolean changed = false;
			if (alwaysRecord) {
				for (String name : new String[]{"RECORD_SINGLEPLAYER", "RECORD_SERVER", "AUTO_START_RECORDING"}) changed |= set(registry, s, name, true);
			}
			changed |= set(registry, s, "INDICATOR", indicator);
			changed |= set(registry, s, "RENAME_DIALOG", askName);
			if (changed) call(registry, "save");
			applied = key;
		} catch (Throwable ignored) {
			applied = key; // an incompatible Replay Mod version: do not retry every tick
		}
	}

	private static boolean set(Object registry, Class<?> settings, String name, boolean value) throws Exception {
		Field f;
		try {
			f = settings.getField(name);
		} catch (NoSuchFieldException e) {
			return false;
		}
		Object key = f.get(null);
		if (Boolean.valueOf(value).equals(call(registry, "get", key))) return false;
		call(registry, "set", key, value);
		return true;
	}

	public static void addMarker(String name) throws Exception {
		Object l = listener();
		if (l != null) call(l, "addMarker", name);
	}

	public static Path replayFolder() throws Exception {
		Object core = staticField("com.replaymod.core.ReplayMod", "instance");
		Object folders = core.getClass().getField("folders").get(core);
		return (Path) call(folders, "getReplayFolder");
	}

	/** All saved replays (full recordings and Starfall clips), newest first. */
	public static List<Path> replays() {
		List<Path> out = new ArrayList<Path>();
		if (!installed()) return out;
		try {
			File[] files = replayFolder().toFile().listFiles();
			if (files == null) return out;
			for (File f : files) if (f.isFile() && f.getName().endsWith(".mcpr")) out.add(f.toPath());
			Collections.sort(out, new Comparator<Path>() {
				public int compare(Path a, Path b) {
					return Long.compare(b.toFile().lastModified(), a.toFile().lastModified());
				}
			});
		} catch (Throwable ignored) {
		}
		return out;
	}

	public static boolean isClip(Path p) {
		return p.getFileName().toString().startsWith("Starfall clip");
	}

	/** Opens Replay Mod's replay viewer (main menu only). */
	public static void openViewer() throws Exception {
		Object replay = staticField("com.replaymod.replay.ReplayModReplay", "instance");
		Class<?> gui = Class.forName("com.replaymod.replay.gui.screen.GuiReplayViewer");
		Object screen = gui.getConstructor(replay.getClass()).newInstance(replay);
		call(screen, "display");
	}

	/** Starts watching a replay in Replay Mod (main menu only). */
	public static void watch(Path file) throws Exception {
		Object replay = staticField("com.replaymod.replay.ReplayModReplay", "instance");
		replay.getClass().getMethod("startReplay", File.class).invoke(replay, file.toFile());
	}

	// ------------------------------------------------------------------ clips

	/** Saves the last {@code seconds} of the running recording as its own replay; the callback runs on a worker thread. */
	public static void saveClip(final int seconds, final Callback callback) {
		final Object l = listener();
		if (l == null) {
			callback.done(installed() ? "Replay Mod сейчас не записывает — зайдите в мир (запись начнётся сама)" : "Replay Mod не установлен");
			return;
		}
		try {
			final long now = durationMs();
			final long cut = Math.max(0, now - seconds * 1000L);
			ExecutorService saver = (ExecutorService) get(l, null, ExecutorService.class);
			final Object packetOut = get(l, "packetOutputStream", null);
			Object replayFile = get(l, "replayFile", null);
			final File changed = (File) get(replayFile, "changedFiles", null);
			final JsonObject meta = new Gson().toJsonTree(get(l, "metaData", null)).getAsJsonObject();
			final Path snapshot = Files.createTempFile("starfall-clip", ".tmcpr");
			// on Replay Mod's own save thread: everything recorded so far is flushed, then copied while nothing writes
			saver.submit(new Callable<Void>() {
				public Void call() throws Exception {
					((OutputStream) get(packetOut, "out", null)).flush();
					Files.copy(new File(changed, "recording.tmcpr").toPath(), snapshot, StandardCopyOption.REPLACE_EXISTING);
					return null;
				}
			}).get(15, TimeUnit.SECONDS);
			Thread t = new Thread(new Runnable() {
				public void run() {
					try {
						Path file = writeClip(snapshot, changed, meta, now, cut);
						callback.done("Клип сохранён (" + (now - cut) / 1000 + " с): " + file.getFileName());
					} catch (Throwable e) {
						callback.done("Не удалось сохранить клип: " + e);
					} finally {
						try {
							Files.deleteIfExists(snapshot);
						} catch (Exception ignored) {
						}
					}
				}
			}, "Starfall replay clip");
			t.setDaemon(true);
			t.start();
		} catch (Throwable e) {
			callback.done("Не удалось сохранить клип: " + e);
		}
	}

	private static Path writeClip(Path snapshot, File changed, JsonObject meta, long now, long cut) throws Exception {
		String name = "Starfall clip " + new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss").format(new Date());
		Path target = replayFolder().resolve(name + ".mcpr");
		Path temp = replayFolder().resolve(name + ".mcpr.part");
		ZipOutputStream zip = new ZipOutputStream(new BufferedOutputStream(Files.newOutputStream(temp)));
		try {
			zip.putNextEntry(new ZipEntry("recording.tmcpr"));
			DataOutputStream out = new DataOutputStream(zip);
			DataInputStream in = new DataInputStream(new BufferedInputStream(Files.newInputStream(snapshot)));
			try {
				byte[] buf = new byte[1 << 16];
				while (true) {
					int time;
					try {
						time = in.readInt();
					} catch (EOFException end) {
						break;
					}
					int len = in.readInt();
					if (len < 0) break;
					if (buf.length < len) buf = new byte[len];
					in.readFully(buf, 0, len);
					if (time > now) break;
					// everything before the clip is applied instantly at 0:00 (world, entities, inventory as they were)
					out.writeInt((int) Math.max(0, time - cut));
					out.writeInt(len);
					out.write(buf, 0, len);
				}
			} catch (EOFException partialLastPacket) {
				// the copy ended inside a packet: the clip simply stops before it
			} finally {
				in.close();
			}
			out.flush();
			zip.closeEntry();

			meta.addProperty("duration", (int) (now - cut));
			meta.addProperty("date", System.currentTimeMillis() - (now - cut));
			meta.addProperty("customServerName", "Starfall clip");
			zip.putNextEntry(new ZipEntry("metaData.json"));
			zip.write(meta.toString().getBytes(StandardCharsets.UTF_8));
			zip.closeEntry();

			// resource packs and other extra files of the recording
			copyExtras(zip, changed, "");
		} finally {
			zip.close();
		}
		Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
		return target;
	}

	private static void copyExtras(ZipOutputStream zip, File dir, String prefix) throws Exception {
		File[] files = dir.listFiles();
		if (files == null) return;
		for (File f : files) {
			String entry = prefix + f.getName();
			if (f.isDirectory()) {
				copyExtras(zip, f, entry + "/");
				continue;
			}
			if (entry.startsWith("recording.tmcpr") || entry.equals("metaData.json") || entry.equals("markers.json") || entry.startsWith("thumb")) continue;
			zip.putNextEntry(new ZipEntry(entry));
			InputStream in = Files.newInputStream(f.toPath());
			try {
				byte[] buf = new byte[1 << 16];
				for (int n; (n = in.read(buf)) > 0; ) zip.write(buf, 0, n);
			} finally {
				in.close();
			}
			zip.closeEntry();
		}
	}
}
