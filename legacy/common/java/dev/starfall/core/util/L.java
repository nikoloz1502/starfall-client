package dev.starfall.core.util;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.starfall.core.Sf;
import dev.starfall.core.module.ModuleManager;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/** Starfall UI language: texts are Russian in code; English comes from assets/starfall/lang/starfall_en.json. */
public final class L {
	private static final Map<String, String> EN = new HashMap<String, String>();
	private static boolean loaded;

	private L() {
	}

	private static void load() {
		loaded = true;
		try (InputStream in = L.class.getResourceAsStream("/assets/starfall/lang/starfall_en.json")) {
			if (in == null) return;
			JsonObject o = new JsonParser().parse(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
			for (Map.Entry<String, JsonElement> e : o.entrySet()) EN.put(e.getKey(), e.getValue().getAsString());
		} catch (Exception ignored) {
			// no English texts: Russian everywhere
		}
	}

	public static boolean english() {
		if (ModuleManager.INTERFACE == null) return false;
		int mode = ModuleManager.INTERFACE.language.get();
		if (mode == 1) return false;
		if (mode == 2) return true;
		String code = Sf.platform != null ? Sf.platform.gameLanguage() : "ru_ru";
		return !(code.startsWith("ru") || code.startsWith("uk") || code.startsWith("be") || code.startsWith("kk"));
	}

	/** Translate a Russian UI text to the selected language. */
	public static String t(String ru) {
		if (ru == null || ru.isEmpty() || !english()) return ru;
		if (!loaded) load();
		String en = EN.get(ru);
		if (en != null) return en;
		int i = ru.indexOf(": ");
		if (i > 0) {
			String a = EN.get(ru.substring(0, i)), b = EN.get(ru.substring(i + 2));
			if (a != null || b != null) return (a != null ? a : ru.substring(0, i)) + ": " + (b != null ? b : ru.substring(i + 2));
		}
		return ru;
	}
}
