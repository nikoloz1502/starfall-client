package dev.starfall.core.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import dev.starfall.core.util.L;

public class ModeSetting extends Setting<Integer> {
	public final String[] modes;

	public ModeSetting(String id, String name, int defaultIndex, String... modes) {
		super(id, name, defaultIndex);
		this.modes = modes;
	}

	/** The selected option, translated for display. */
	public String mode() {
		return L.t(modes[value]);
	}

	public boolean is(int index) {
		return value == index;
	}

	public void cycle(int dir) {
		value = Math.floorMod(value + dir, modes.length);
	}

	@Override
	public JsonElement toJson() {
		return new JsonPrimitive(value);
	}

	@Override
	public void fromJson(JsonElement element) {
		int v = element.getAsInt();
		value = v >= 0 && v < modes.length ? v : defaultValue;
	}
}
