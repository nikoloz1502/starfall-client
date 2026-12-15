package dev.starfall.client.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

/** A keyboard key (GLFW code); -1 = not assigned. Edited on its own screen, not in the settings list. */
public class KeySetting extends Setting<Integer> {
	public KeySetting(String id, String name) {
		super(id, name, -1);
		visibleWhen(() -> false);
	}

	public boolean assigned() {
		return value >= 0;
	}

	@Override
	public JsonElement toJson() {
		return new JsonPrimitive(value);
	}

	@Override
	public void fromJson(JsonElement element) {
		try {
			value = element == null || element.isJsonNull() ? -1 : element.getAsInt();
		} catch (RuntimeException e) {
			value = -1;
		}
	}
}
