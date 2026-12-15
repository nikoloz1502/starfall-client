package dev.starfall.client.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

public class ColorSetting extends Setting<Integer> {
	public static final int[] PALETTE = {
		0xFFFFFFFF, 0xFFB0B6C3, 0xFF5B8CFF, 0xFF4FD1C5, 0xFF5BE37D,
		0xFFFFD25B, 0xFFFF9A4D, 0xFFFF5B6E, 0xFFE05BFF, 0xFF9B7BFF
	};

	public final int[] palette;

	public ColorSetting(String id, String name, int defaultValue, int[] palette) {
		super(id, name, defaultValue);
		this.palette = palette;
	}

	public ColorSetting(String id, String name, int defaultValue) {
		this(id, name, defaultValue, PALETTE);
	}

	public int argb() {
		return value | 0xFF000000;
	}

	@Override
	public JsonElement toJson() {
		return new JsonPrimitive(value);
	}

	@Override
	public void fromJson(JsonElement element) {
		value = element.getAsInt();
	}
}
