package dev.starfall.client.module;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.starfall.client.setting.Setting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public abstract class Module {
	public final String id;
	public final String name;
	public final String description;
	public final Category category;
	public final List<Setting<?>> settings = new ArrayList<>();
	private final boolean enabledByDefault;
	private boolean enabled;
	public boolean favorite;
	@Nullable
	public KeyBinding keyBinding;
	/** 0..1, used by the menu for the toggle animation. */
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

	/** Name translated for display. */
	public String label() {
		return dev.starfall.client.util.L.t(name);
	}

	/** Description translated for display. */
	public String info() {
		return dev.starfall.client.util.L.t(description);
	}

	protected <S extends Setting<?>> S add(S setting) {
		settings.add(setting);
		return setting;
	}

	public boolean isEnabled() {
		return enabled || !isToggleable();
	}

	/** Modules that are always on (like the interface settings) have no switch. */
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
	public void onTick(MinecraftClient mc) {
	}

	public JsonObject toJson() {
		JsonObject o = new JsonObject();
		o.addProperty("enabled", enabled);
		if (favorite) o.addProperty("favorite", true);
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
		favorite = o.has("favorite") && o.get("favorite").getAsBoolean();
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
		for (Setting<?> setting : settings) setting.reset();
	}
}
