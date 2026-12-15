package dev.starfall.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.starfall.core.module.Module;
import dev.starfall.core.module.ModuleManager;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;

/** config/starfall.json — the same file layout as the 1.21.11 client. */
public final class Config {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	private Config() {
	}

	private static File file() {
		return new File(Sf.platform.configDir(), "starfall.json");
	}

	public static void load() {
		File f = file();
		if (!f.exists()) return;
		try (Reader r = new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8)) {
			JsonObject root = new JsonParser().parse(r).getAsJsonObject();
			JsonObject modules = root.has("modules") ? root.getAsJsonObject("modules") : new JsonObject();
			for (Module m : ModuleManager.all()) {
				if (modules.has(m.id)) m.fromJson(modules.getAsJsonObject(m.id));
			}
		} catch (Exception ignored) {
			// unreadable config: defaults
		}
	}

	public static void save() {
		File f = file();
		JsonObject root = new JsonObject();
		try (Reader r = new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8)) {
			root = new JsonParser().parse(r).getAsJsonObject(); // keep sections this version doesn't use yet
		} catch (Exception ignored) {
			// new file
		}
		JsonObject modules = new JsonObject();
		for (Module m : ModuleManager.all()) modules.add(m.id, m.toJson());
		root.add("modules", modules);
		try {
			f.getParentFile().mkdirs();
			try (Writer w = new OutputStreamWriter(new FileOutputStream(f), StandardCharsets.UTF_8)) {
				GSON.toJson(root, w);
			}
		} catch (Exception ignored) {
			// read-only folder
		}
	}
}
