package dev.starfall.core.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonNull;

/** A button row in the settings page; it runs an action and stores nothing. */
public class ActionSetting extends Setting<Boolean> {
	public final String button;
	private final Runnable action;

	public ActionSetting(String id, String name, String button, Runnable action) {
		super(id, name, false);
		this.button = button;
		this.action = action;
	}

	public void run() {
		action.run();
	}

	@Override
	public JsonElement toJson() {
		return JsonNull.INSTANCE;
	}

	@Override
	public void fromJson(JsonElement element) {
	}
}
