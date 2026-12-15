package dev.starfall.core.module;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.starfall.core.setting.Setting;
import dev.starfall.core.util.L;

import java.util.ArrayList;
import java.util.List;

public abstract class Module {
	public final String id;
	public final String name;
	public final String description;
	public final Category category;
	public final List<Setting<?>> settings = new ArrayList<Setting<?>>();
	private final boolean enabledByDefault;
	private boolean enabled;
	/** GLFW key that activates the module (zoom, freelook, …), -1 = none; rebindable in its settings page. */
	public int key = -1;
	private int defaultKey = -1;
	public float anim;
	public float hover;

	protected Module(String id, String name, String description, Category category, boolean enabledByDefault) {
		this.id = id;
		this.name = name;
		this.description = description;
		this.category = category;
		this.enabledByDefault = enabledByDefault;
		this.enabled = enabledByDefault;
		this.anim = enabledByDefault ? 1f : 0f;
	}

	protected void defaultKey(int glfw) {
		key = defaultKey = glfw;
	}

	public boolean hasKey() {
		return defaultKey != -1 || key != -1;
	}

	public String label() {
		return L.t(name);
	}

	public String info() {
		return L.t(description);
	}

	protected <S extends Setting<?>> S add(S setting) {
		settings.add(setting);
		return setting;
	}

	public boolean isEnabled() {
		return enabled || !isToggleable();
	}

	public boolean isToggleable() {
		return true;
	}

	public void setEnabled(boolean enabled) {
		if (this.enabled == enabled) return;
		this.enabled = enabled;
		if (enabled) onEnable();
		else onDisable();
	}

	public void toggle() {
		setEnabled(!enabled);
	}

	protected void onEnable() {
	}

	protected void onDisable() {
	}

	/** Called every client tick, enabled or not. */
	public void onTick() {
	}

	public JsonObject toJson() {
		JsonObject o = new JsonObject();
		o.addProperty("enabled", enabled);
		if (hasKey()) o.addProperty("key", key);
		JsonObject s = new JsonObject();
		for (Setting<?> setting : settings) s.add(setting.id, setting.toJson());
		o.add("settings", s);
		return o;
	}

	public void fromJson(JsonObject o) {
		if (o.has("enabled")) {
			enabled = o.get("enabled").getAsBoolean();
			anim = enabled ? 1f : 0f;
		}
		if (o.has("key") && hasKey()) key = o.get("key").getAsInt();
		if (o.has("settings")) {
			JsonObject s = o.getAsJsonObject("settings");
			for (Setting<?> setting : settings) {
				JsonElement e = s.get(setting.id);
				if (e == null) continue;
				try {
					setting.fromJson(e);
				} catch (Exception ignored) {
					setting.reset();
				}
			}
		}
	}

	public void resetToDefaults() {
		setEnabled(enabledByDefault);
		key = defaultKey;
		for (Setting<?> setting : settings) setting.reset();
	}
}
