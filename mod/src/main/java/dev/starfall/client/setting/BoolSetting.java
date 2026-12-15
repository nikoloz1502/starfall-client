package dev.starfall.client.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

public class BoolSetting extends Setting<Boolean> {
	public float anim;

	public BoolSetting(String id, String name, boolean defaultValue) {
		super(id, name, defaultValue);
		this.anim = defaultValue ? 1f : 0f;
	}

	public boolean on() {
		return value;
	}

	public void toggle() {
		value = !value;
	}

	@Override
	public JsonElement toJson() {
		return new JsonPrimitive(value);
	}

	@Override
	public void fromJson(JsonElement element) {
		value = element.getAsBoolean();
		anim = value ? 1f : 0f;
	}
}
